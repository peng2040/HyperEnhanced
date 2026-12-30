package com.hyper.enhanced.xiaoai.hook

import com.hyper.enhanced.logging.LogRedactor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal data class MusicRouteTraceRecord(
    val timestampMs: Long,
    val channel: String,
    val trackSummary: String,
    val targetPackage: String,
    val reason: String
)

/**
 * 脱敏小爱点歌路由命中轨迹异步记录器。
 *
 * 严格保持非阻塞：热路径仅做内存环缓冲写入，磁盘写盘（同目录 `.tmp` + `renameTo`）
 * 一律合并防抖并交由独立低优先级守护线程异步落盘。
 * 保持 Hook 轨与 Domain 轨零交叉：通过独占路径 [TRACE_FILE_PATH] 供主进程只读解析。
 */
internal class XiaoAiMusicRouteTraceRecorder(
    private val traceFile: File = File(TRACE_FILE_PATH),
    private val maxEntries: Int = MAX_ENTRIES,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val asyncWrite: Boolean = true
) {

    private val lock = Any()
    private val ring = ArrayDeque<MusicRouteTraceRecord>(maxEntries)
    private val flushScheduled = AtomicBoolean(false)

    private val writerExecutor by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "he-xiaoai-trace-writer").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }

    fun recordHit(
        channel: String,
        targetPackage: String,
        request: MusicPlayRequest? = null,
        reason: String = "redirect_default_custom"
    ) {
        val summary = buildRedactedTrackSummary(request)
        val entry = MusicRouteTraceRecord(
            timestampMs = clockMs(),
            channel = sanitizeSegment(channel, 40),
            trackSummary = summary,
            targetPackage = sanitizeSegment(targetPackage, 80),
            reason = sanitizeSegment(reason, 64)
        )
        synchronized(lock) {
            while (ring.size >= maxEntries) {
                ring.removeFirst()
            }
            ring.addLast(entry)
        }
        scheduleFlush()
    }

    fun snapshot(): List<MusicRouteTraceRecord> = synchronized(lock) {
        ring.toList().asReversed()
    }

    fun serializeSnapshotJson(): String {
        val entries = snapshot()
        val arr = JSONArray()
        for (item in entries) {
            arr.put(
                JSONObject()
                    .put("timestampMs", item.timestampMs)
                    .put("channel", item.channel)
                    .put("trackSummary", item.trackSummary)
                    .put("targetPackage", item.targetPackage)
                    .put("reason", item.reason)
            )
        }
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("updatedAtMs", clockMs())
            .put("entries", arr)
            .toString()
    }

    private fun scheduleFlush() {
        if (!asyncWrite) {
            flushNow()
            return
        }
        if (!flushScheduled.compareAndSet(false, true)) return
        runCatching {
            writerExecutor.execute {
                try {
                    flushScheduled.set(false)
                    flushNow()
                } catch (_: Throwable) {
                    // Fail-Open: tracing must never destabilize host process
                }
            }
        }.onFailure {
            flushScheduled.set(false)
        }
    }

    internal fun flushNow() {
        val payload = serializeSnapshotJson()
        val parent = traceFile.parentFile
        val tmpFile = File(parent, "${traceFile.name}.${System.nanoTime()}.tmp")
        try {
            parent?.mkdirs()
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(traceFile)) {
                traceFile.writeText(payload, Charsets.UTF_8)
                try {
                    tmpFile.delete()
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
            try {
                tmpFile.delete()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val MAX_ENTRIES = 20
        const val TRACE_FILE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_xiaoai_music_trace.json"

        const val CHANNEL_LLM_MEDIA_TOOL = "LLM_MEDIA_TOOL"
        const val CHANNEL_CLASSIC_AUTO_PLAY = "CLASSIC_AUTO_PLAY"
        const val CHANNEL_PLAYBACK_CONTROLLER = "PLAYBACK_CONTROLLER"
        const val CHANNEL_SET_AUDIO_SOURCE = "SET_AUDIO_SOURCE"
        const val CHANNEL_SONG_LIST = "SONG_LIST"
        const val CHANNEL_MUSIC_PLAY_HELPER = "MUSIC_PLAY_HELPER"

        private const val MAX_TRACK_SUMMARY_CHARS = 48

        internal fun buildRedactedTrackSummary(request: MusicPlayRequest?): String {
            if (request == null) return "<resume>"
            val song = request.song.trim()
            val artist = request.artist.trim()
            val album = request.album.trim()
            val raw = when {
                artist.isNotEmpty() && song.isNotEmpty() -> "$artist · $song"
                song.isNotEmpty() -> song
                artist.isNotEmpty() -> artist
                album.isNotEmpty() -> album
                else -> XiaoAiMusicQueryExtractor.buildSearchQuery(request).ifBlank { "<resume>" }
            }
            return sanitizeSegment(raw, MAX_TRACK_SUMMARY_CHARS).ifBlank { "<resume>" }
        }

        private fun sanitizeSegment(raw: String, maxChars: Int): String {
            if (raw.isBlank()) return ""
            val singleLine = raw.replace('\n', ' ').replace('\r', ' ').trim()
            return LogRedactor.redactPayload(singleLine, maxChars)
        }
    }
}
