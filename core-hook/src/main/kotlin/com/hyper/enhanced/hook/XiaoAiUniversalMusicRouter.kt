package com.hyper.enhanced.hook

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.hyper.enhanced.xiaoai.MusicPlayRequest
import com.hyper.enhanced.xiaoai.XiaoAiMusicQueryExtractor
import java.util.concurrent.Executors

internal class XiaoAiUniversalMusicRouter(
    private val logInfo: (String) -> Unit,
    private val logError: (String, Throwable?) -> Unit
) {

    private val dispatchExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "he-xiaoai-music-router").apply { isDaemon = true }
    }

    fun playQuery(context: Context, targetPkg: String, request: MusicPlayRequest): Boolean {
        val appCtx = context.applicationContext ?: context
        unmuteMusicStream(appCtx)
        val searchQuery = XiaoAiMusicQueryExtractor.buildSearchQuery(request)
        if (searchQuery.isBlank()) {
            return resumeOrStart(appCtx, targetPkg)
        }
        val extras = buildSearchExtras(request, searchQuery)

        // Strategy 1: Hot MediaSession playFromSearch (background, zero foreground interruption)
        val activeController = findActiveMediaController(appCtx, targetPkg)
        if (activeController != null) {
            val sent = runCatching {
                activeController.transportControls.playFromSearch(searchQuery, extras)
                logInfo("Dispatched playFromSearch to active session $targetPkg: q=$searchQuery")
                true
            }.onFailure { t ->
                logError("Active session playFromSearch failed ($targetPkg): ${t.message}", t)
            }.getOrDefault(false)
            if (sent) return true
        }

        // Strategy 2: Standard MEDIA_PLAY_FROM_SEARCH Activity
        val pm = appCtx.packageManager
        val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage(targetPkg)
            putExtras(extras)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canResolveSearchActivity = runCatching {
            pm.resolveActivity(searchIntent, 0) != null
        }.getOrDefault(false)
        if (canResolveSearchActivity) {
            val launched = runCatching {
                appCtx.startActivity(searchIntent)
                logInfo("Launched MEDIA_PLAY_FROM_SEARCH activity for $targetPkg: q=$searchQuery")
                true
            }.onFailure { t ->
                logError("Failed to start MEDIA_PLAY_FROM_SEARCH ($targetPkg): ${t.message}", t)
            }.getOrDefault(false)
            if (launched) return true
        }

        // Strategy 3: Cold launch target app (ensures Flutter/Media3 engine boots), then wait for MediaSession
        val launchIntent = runCatching { pm.getLaunchIntentForPackage(targetPkg) }.getOrNull()
        if (launchIntent == null) {
            logError("No launch intent found for $targetPkg", null)
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = runCatching {
            appCtx.startActivity(launchIntent)
            true
        }.onFailure { t ->
            logError("Failed to cold-launch $targetPkg: ${t.message}", t)
        }.getOrDefault(false)
        if (!started) return false

        logInfo("Cold-launched $targetPkg; scheduling playFromSearch once MediaSession is ready: q=$searchQuery")
        dispatchExecutor.execute {
            waitAndSendPlayFromSearch(appCtx, targetPkg, searchQuery, extras)
        }
        return true
    }

    fun resumeOrStart(context: Context, targetPkg: String): Boolean {
        val appCtx = context.applicationContext ?: context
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
            if (sent) return true
        }

        // 2. Targeted ACTION_MEDIA_BUTTON receiver (works headless for MD3music)
        if (sendMediaPlayKeyToPackage(appCtx, targetPkg)) {
            logInfo("Dispatched KEYCODE_MEDIA_PLAY broadcast to $targetPkg")
            return true
        }

        // 3. Fallback: launch app and nudge play() once MediaSession appears
        val launchIntent = runCatching { appCtx.packageManager.getLaunchIntentForPackage(targetPkg) }.getOrNull()
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = runCatching {
            appCtx.startActivity(launchIntent)
            true
        }.onFailure { t ->
            logError("Failed to launch $targetPkg for resume: ${t.message}", t)
        }.getOrDefault(false)
        if (!started) return false

        dispatchExecutor.execute {
            val deadline = SystemClock.elapsedRealtime() + 4000L
            while (SystemClock.elapsedRealtime() < deadline) {
                val controller = findActiveMediaController(appCtx, targetPkg)
                if (controller != null) {
                    runCatching { Thread.sleep(400L) }
                    runCatching { controller.transportControls.play() }
                    return@execute
                }
                runCatching { Thread.sleep(250L) }
            }
        }
        return true
    }

    private fun waitAndSendPlayFromSearch(
        appCtx: Context,
        targetPkg: String,
        searchQuery: String,
        extras: Bundle
    ) {
        val deadline = SystemClock.elapsedRealtime() + 6000L
        while (SystemClock.elapsedRealtime() < deadline) {
            val controller = findActiveMediaController(appCtx, targetPkg)
            if (controller != null) {
                // Allow Flutter/MethodChannel handlers a brief settle window after session registration
                runCatching { Thread.sleep(600L) }
                val ok = runCatching {
                    val refreshed = findActiveMediaController(appCtx, targetPkg) ?: controller
                    refreshed.transportControls.playFromSearch(searchQuery, extras)
                    logInfo("Delivered deferred playFromSearch to $targetPkg: q=$searchQuery")
                    true
                }.onFailure { t ->
                    logError("Deferred playFromSearch failed ($targetPkg): ${t.message}", t)
                }.getOrDefault(false)
                if (ok) return
            }
            runCatching { Thread.sleep(250L) }
        }
        // Final fallback for simple local players without MediaSession search support
        sendMediaPlayKeyToPackage(appCtx, targetPkg)
        logInfo("MediaSession wait timed out for $targetPkg; sent fallback MEDIA_PLAY key")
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
            val receivers = context.packageManager.queryBroadcastReceivers(probe, 0)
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
}
