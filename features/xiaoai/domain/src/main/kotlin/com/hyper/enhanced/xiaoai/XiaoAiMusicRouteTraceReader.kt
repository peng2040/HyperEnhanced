package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.logging.LogRedactor
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 脱敏后的小爱语音点歌路由命中轨迹单条记录。
 * 与 `:data:api` 中的 `XiaoAiRouteTraceEntry` 保持字段 1:1 对齐，
 * 供主 App 开发者选项与 `hectl xiaoai trace` 只读展示。
 */
data class XiaoAiRouteTraceRecord(
    val timestampMs: Long,
    val channel: String,
    val trackSummary: String,
    val targetPackage: String,
    val reason: String = ""
)

/**
 * 只读读取小爱宿主独占轨迹文件（[XiaoAiFeatureManifest.PATH_MUSIC_ROUTE_TRACE]）。
 * Hook 轨异步原子写入该文件，Domain 轨经 [ScopedStoragePort] 只读解析，保持双轨零交叉。
 */
object XiaoAiMusicRouteTraceReader {

    const val MAX_ENTRIES = 20
    private const val MAX_SUMMARY_CHARS = 64
    private const val MAX_REASON_CHARS = 64
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun readRecentTraces(
        storagePort: ScopedStoragePort,
        limit: Int = MAX_ENTRIES
    ): List<XiaoAiRouteTraceRecord> {
        val safeLimit = limit.coerceIn(1, MAX_ENTRIES)
        val res = storagePort.readScopedFile(XiaoAiFeatureManifest.SLOT_MUSIC_ROUTE_TRACE)
        if (!res.isSuccess || res.stdout.isEmpty()) return emptyList()
        val raw = res.stdout.joinToString("\n").trim()
        if (raw.isEmpty()) return emptyList()
        return parseTraceJson(raw, safeLimit)
    }

    fun parseTraceJson(
        rawJson: String,
        limit: Int = MAX_ENTRIES
    ): List<XiaoAiRouteTraceRecord> {
        val safeLimit = limit.coerceIn(1, MAX_ENTRIES)
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val rootElement = json.parseToJsonElement(rawJson)
            val entriesArray: JsonArray = when (rootElement) {
                is JsonArray -> rootElement
                is JsonObject -> rootElement["entries"]?.jsonArray ?: JsonArray(emptyList())
                else -> JsonArray(emptyList())
            }
            entriesArray.mapNotNull { element ->
                val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
                val ts = obj["timestampMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val channel = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val targetPkg = obj["targetPackage"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (channel.isEmpty() && targetPkg.isEmpty()) return@mapNotNull null
                val rawSummary = obj["trackSummary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawReason = obj["reason"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                XiaoAiRouteTraceRecord(
                    timestampMs = ts.coerceAtLeast(0L),
                    channel = sanitizeField(channel, 40),
                    trackSummary = sanitizeField(rawSummary, MAX_SUMMARY_CHARS),
                    targetPackage = sanitizeField(targetPkg, 80),
                    reason = sanitizeField(rawReason, MAX_REASON_CHARS)
                )
            }
                .sortedByDescending { it.timestampMs }
                .take(safeLimit)
        }.getOrDefault(emptyList())
    }

    fun formatSummaryText(
        records: List<XiaoAiRouteTraceRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (records.isEmpty()) return "暂无小爱点歌路由命中轨迹"
        return buildString {
            for ((idx, rec) in records.withIndex()) {
                val timeStr = if (rec.timestampMs > 0L) {
                    Instant.ofEpochMilli(rec.timestampMs).atZone(zoneId).format(TIME_FMT)
                } else {
                    "--:--:--"
                }
                append("[$timeStr] ${rec.channel} -> ${rec.targetPackage}")
                if (rec.trackSummary.isNotBlank()) {
                    append(" | ${rec.trackSummary}")
                }
                if (rec.reason.isNotBlank()) {
                    append(" (${rec.reason})")
                }
                if (idx < records.lastIndex) append('\n')
            }
        }
    }

    private fun sanitizeField(raw: String, maxChars: Int): String {
        if (raw.isBlank()) return ""
        val singleLine = raw.replace('\n', ' ').replace('\r', ' ').trim()
        return LogRedactor.redactPayload(singleLine, maxChars)
    }
}
