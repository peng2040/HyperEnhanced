package com.hyper.enhanced.xiaoai.hook

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import java.lang.reflect.Method
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 非阻塞通用音乐路由派发器。
 *
 * 所有 `AudioManager` / `MediaSessionManager` / `PackageManager` IPC 与冷启动等待重试
 * 一律在有界低优先级后台线程池执行，严禁阻塞小爱主线程或指令回调线程。
 */
internal class XiaoAiUniversalMusicRouter(
    private val logInfo: (String) -> Unit,
    private val logError: (String, Throwable?) -> Unit
) {

    @Volatile
    private var hostClassLoader: ClassLoader? = null

    @Volatile
    private var cachedIntentWrapperResolved: Boolean = false

    @Volatile
    private var cachedStartActivitySafely: Method? = null

    fun attachHostClassLoader(classLoader: ClassLoader) {
        if (hostClassLoader !== classLoader) {
            hostClassLoader = classLoader
            cachedIntentWrapperResolved = false
            cachedStartActivitySafely = null
        }
    }

    private val threadCounter = AtomicInteger(1)
    private val dispatchSeq = AtomicLong(0L)
    private val dispatchExecutor by lazy {
        Executors.newFixedThreadPool(MAX_DISPATCH_THREADS) { runnable ->
            Thread(runnable, "he-xiaoai-music-router-${threadCounter.getAndIncrement()}").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }
    }

    fun playQuery(context: Context, targetPkg: String, request: MusicPlayRequest): Boolean {
        val safePkg = targetPkg.trim()
        if (safePkg.isEmpty()) return false
        val appCtx = context.applicationContext ?: context
        val searchQuery = XiaoAiMusicQueryExtractor.buildSearchQuery(request)
        if (searchQuery.isBlank()) {
            return resumeOrStart(appCtx, safePkg)
        }
        val mySeq = dispatchSeq.incrementAndGet()
        val extras = buildSearchExtras(request, searchQuery)

        return runCatching {
            dispatchExecutor.execute {
                executePlayQueryAsync(appCtx, safePkg, searchQuery, extras, mySeq)
            }
            true
        }.onFailure { t ->
            logError("Failed to enqueue async playQuery ($safePkg): ${t.message}", t)
        }.getOrDefault(false)
    }

    fun resumeOrStart(context: Context, targetPkg: String): Boolean {
        val safePkg = targetPkg.trim()
        if (safePkg.isEmpty()) return false
        val appCtx = context.applicationContext ?: context
        val mySeq = dispatchSeq.incrementAndGet()

        return runCatching {
            dispatchExecutor.execute {
                executeResumeOrStartAsync(appCtx, safePkg, mySeq)
            }
            true
        }.onFailure { t ->
            logError("Failed to enqueue async resumeOrStart ($safePkg): ${t.message}", t)
        }.getOrDefault(false)
    }

    private fun executePlayQueryAsync(
        appCtx: Context,
        targetPkg: String,
        searchQuery: String,
        extras: Bundle,
        mySeq: Long
    ) {
        if (dispatchSeq.get() != mySeq) return
        unmuteMusicStream(appCtx)

        // Strategy 1: Hot MediaSession playFromSearch (background, zero foreground interruption)
        val activeController = findActiveMediaController(appCtx, targetPkg)
        if (activeController != null) {
            val beforeSig = capturePlaybackSignature(activeController)
            val sent = runCatching {
                activeController.transportControls.playFromSearch(searchQuery, extras)
                logInfo("Dispatched playFromSearch to active session $targetPkg")
                true
            }.onFailure { t ->
                logError("Active session playFromSearch failed ($targetPkg): ${t.message}", t)
            }.getOrDefault(false)
            if (sent) {
                verifyHotSessionOrFallback(appCtx, targetPkg, searchQuery, extras, beforeSig, mySeq)
                return
            }
        }

        // Strategy 2: Standard MEDIA_PLAY_FROM_SEARCH Activity
        if (tryStartSearchActivity(appCtx, targetPkg, extras)) {
            return
        }

        // Strategy 3: Cold launch target app (ensures Flutter/Media3 engine boots), then wait & retry playFromSearch
        if (!coldLaunchTargetApp(appCtx, targetPkg)) {
            return
        }
        logInfo("Cold-launched $targetPkg; scheduling playFromSearch with retry")
        waitAndDeliverPlayFromSearch(appCtx, targetPkg, searchQuery, extras, mySeq)
    }

    private fun executeResumeOrStartAsync(
        appCtx: Context,
        targetPkg: String,
        mySeq: Long
    ) {
        if (dispatchSeq.get() != mySeq) return
        unmuteMusicStream(appCtx)

        // 1. Active session direct play
        val activeController = findActiveMediaController(appCtx, targetPkg)
        if (activeController != null) {
            val sent = runCatching {
                activeController.transportControls.play()
                logInfo("Resumed active MediaSession for $targetPkg")
                true
            }.onFailure { t ->
                logError("Active session play() failed ($targetPkg): ${t.message}", t)
            }.getOrDefault(false)
            if (sent) return
        }

        // 2. Targeted ACTION_MEDIA_BUTTON receiver (works headless for MD3music) with fallback launch check
        if (sendMediaPlayKeyToPackage(appCtx, targetPkg)) {
            logInfo("Dispatched KEYCODE_MEDIA_PLAY broadcast to $targetPkg")
            if (!sleepInterruptibly(1500L, mySeq)) return
            if (findActiveMediaController(appCtx, targetPkg) != null) return
            logInfo("MEDIA_PLAY broadcast did not bring up active session for $targetPkg; falling back to launch")
            if (!coldLaunchTargetApp(appCtx, targetPkg)) return
            waitAndPlayActiveSession(appCtx, targetPkg, mySeq)
            return
        }

        // 3. Fallback: launch app and nudge play() once MediaSession appears
        if (!coldLaunchTargetApp(appCtx, targetPkg)) {
            return
        }
        waitAndPlayActiveSession(appCtx, targetPkg, mySeq)
    }

    private fun waitAndPlayActiveSession(appCtx: Context, targetPkg: String, mySeq: Long) {
        val deadline = SystemClock.elapsedRealtime() + 4000L
        while (SystemClock.elapsedRealtime() < deadline) {
            if (dispatchSeq.get() != mySeq) return
            val controller = findActiveMediaController(appCtx, targetPkg)
            if (controller != null) {
                if (!sleepInterruptibly(400L, mySeq)) return
                runCatching { controller.transportControls.play() }
                return
            }
            if (!sleepInterruptibly(250L, mySeq)) return
        }
    }

    private fun verifyHotSessionOrFallback(
        appCtx: Context,
        targetPkg: String,
        searchQuery: String,
        extras: Bundle,
        beforeSig: String,
        mySeq: Long
    ) {
        if (!sleepInterruptibly(1600L, mySeq)) return
        val refreshed = findActiveMediaController(appCtx, targetPkg)
        if (isPlaybackProgressing(beforeSig, refreshed)) {
            return
        }
        logInfo("Hot playFromSearch showed no state change for $targetPkg; falling back to foreground dispatch")
        if (tryStartSearchActivity(appCtx, targetPkg, extras)) {
            return
        }
        if (coldLaunchTargetApp(appCtx, targetPkg)) {
            waitAndDeliverPlayFromSearch(appCtx, targetPkg, searchQuery, extras, mySeq)
        }
    }

    private fun waitAndDeliverPlayFromSearch(
        appCtx: Context,
        targetPkg: String,
        searchQuery: String,
        extras: Bundle,
        mySeq: Long
    ) {
        val deadline = SystemClock.elapsedRealtime() + 9000L
        while (SystemClock.elapsedRealtime() < deadline) {
            if (dispatchSeq.get() != mySeq) return
            val controller = findActiveMediaController(appCtx, targetPkg)
            if (controller != null) {
                // Allow Flutter/MethodChannel handlers to finish registering after MediaSession appears
                if (!sleepInterruptibly(800L, mySeq)) return
                repeat(3) { attempt ->
                    if (dispatchSeq.get() != mySeq) return
                    val refreshed = findActiveMediaController(appCtx, targetPkg) ?: controller
                    val beforeSig = capturePlaybackSignature(refreshed)
                    val sent = runCatching {
                        refreshed.transportControls.playFromSearch(searchQuery, extras)
                        logInfo("Delivered playFromSearch (attempt=${attempt + 1}) to $targetPkg")
                        true
                    }.onFailure { t ->
                        logError("playFromSearch attempt ${attempt + 1} failed ($targetPkg): ${t.message}", t)
                    }.getOrDefault(false)
                    if (sent) {
                        if (!sleepInterruptibly(1400L, mySeq)) return
                        val after = findActiveMediaController(appCtx, targetPkg) ?: refreshed
                        if (isPlaybackProgressing(beforeSig, after)) {
                            return
                        }
                    } else {
                        if (!sleepInterruptibly(600L, mySeq)) return
                    }
                }
                logInfo("playFromSearch retries exhausted without confirmed playback change for $targetPkg")
                return
            }
            if (!sleepInterruptibly(250L, mySeq)) return
        }
        // Do NOT send KEYCODE_MEDIA_PLAY on timeout: that would play an unrelated previous track
        logInfo("MediaSession wait timed out for $targetPkg; aborted without playing stale track")
    }

    private fun tryStartSearchActivity(
        appCtx: Context,
        targetPkg: String,
        extras: Bundle
    ): Boolean {
        val pm = appCtx.packageManager
        val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage(targetPkg)
            putExtras(extras)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canResolve = runCatching {
            pm.resolveActivity(searchIntent, PackageManager.ResolveInfoFlags.of(0L)) != null
        }.getOrDefault(false)
        if (!canResolve) return false
        val started = startActivitySafely(appCtx, searchIntent)
        if (started) {
            logInfo("Launched MEDIA_PLAY_FROM_SEARCH activity for $targetPkg")
        }
        return started
    }

    private fun coldLaunchTargetApp(appCtx: Context, targetPkg: String): Boolean {
        val launchIntent = runCatching { appCtx.packageManager.getLaunchIntentForPackage(targetPkg) }.getOrNull()
        if (launchIntent == null) {
            logError("No launch intent found for $targetPkg", null)
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startActivitySafely(appCtx, launchIntent)
    }

    private fun resolveStartActivitySafelyMethod(): Method? {
        if (cachedIntentWrapperResolved) return cachedStartActivitySafely
        val cl = hostClassLoader ?: return null
        val resolved = runCatching {
            val wrapperCls = cl.loadClass("com.xiaomi.voiceassistant.instruction.utils.IntentUtilsWrapper")
            wrapperCls.getDeclaredMethod(
                "startActivitySafely",
                Intent::class.java,
                Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }
        }.getOrNull()
        cachedStartActivitySafely = resolved
        cachedIntentWrapperResolved = true
        return resolved
    }

    private fun startActivitySafely(appCtx: Context, intent: Intent): Boolean {
        val wrapperMethod = resolveStartActivitySafelyMethod()
        if (wrapperMethod != null) {
            val wrappedOk = runCatching {
                wrapperMethod.invoke(null, intent, false)
                true
            }.getOrDefault(false)
            if (wrappedOk) return true
        }
        return runCatching {
            appCtx.startActivity(intent)
            true
        }.onFailure { t ->
            logError("Failed to start activity safely (${intent.`package`}): ${t.message}", t)
        }.getOrDefault(false)
    }

    private fun sleepInterruptibly(delayMs: Long, mySeq: Long): Boolean {
        var remaining = delayMs
        while (remaining > 0L) {
            if (dispatchSeq.get() != mySeq) return false
            val step = remaining.coerceAtMost(150L)
            runCatching { Thread.sleep(step) }
            remaining -= step
        }
        return dispatchSeq.get() == mySeq
    }

    private fun capturePlaybackSignature(controller: MediaController?): String {
        if (controller == null) return "none"
        val state = controller.playbackState
        val metadata = controller.metadata
        val sCode = state?.state ?: -1
        val updateTs = state?.lastPositionUpdateTime ?: 0L
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        return "$sCode|$updateTs|$title|$artist"
    }

    private fun isPlaybackProgressing(beforeSig: String, controller: MediaController?): Boolean {
        if (controller == null) return false
        val stateCode = controller.playbackState?.state ?: -1
        if (stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING) {
            if (beforeSig == "none" || !beforeSig.startsWith("$stateCode|")) {
                return true
            }
        }
        return capturePlaybackSignature(controller) != beforeSig
    }

    private fun findActiveMediaController(context: Context, targetPkg: String): MediaController? {
        return runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return null
            val sessions = manager.getActiveSessions(null)
            sessions.firstOrNull { it.packageName == targetPkg }
        }.getOrNull()
    }

    private fun buildSearchExtras(request: MusicPlayRequest, searchQuery: String): Bundle {
        val focus = when {
            request.song.isNotBlank() -> MediaStore.Audio.Media.ENTRY_CONTENT_TYPE
            request.artist.isNotBlank() -> MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE
            request.album.isNotBlank() -> MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE
            else -> "vnd.android.cursor.item/*"
        }
        return Bundle().apply {
            putString(MediaStore.EXTRA_MEDIA_FOCUS, focus)
            putString(SearchManager.QUERY, searchQuery)
            if (request.song.isNotBlank()) putString(MediaStore.EXTRA_MEDIA_TITLE, request.song)
            if (request.artist.isNotBlank()) putString(MediaStore.EXTRA_MEDIA_ARTIST, request.artist)
            if (request.album.isNotBlank()) putString(MediaStore.EXTRA_MEDIA_ALBUM, request.album)
        }
    }

    private fun sendMediaPlayKeyToPackage(context: Context, targetPkg: String): Boolean {
        return runCatching {
            val probe = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(targetPkg)
            val receivers = context.packageManager.queryBroadcastReceivers(probe, PackageManager.ResolveInfoFlags.of(0L))
            val info = receivers.firstOrNull()?.activityInfo ?: return false
            val component = ComponentName(info.packageName, info.name)
            val now = SystemClock.uptimeMillis()
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                val intent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    this.component = component
                    putExtra(
                        Intent.EXTRA_KEY_EVENT,
                        KeyEvent(now, now, action, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
                    )
                }
                context.sendBroadcast(intent)
            }
            true
        }.getOrDefault(false)
    }

    private fun unmuteMusicStream(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * 0.2f).toInt().coerceAtLeast(1), 0)
            }
        }
    }

    private companion object {
        const val MAX_DISPATCH_THREADS = 2
    }
}
