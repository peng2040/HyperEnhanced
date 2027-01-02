package com.hyper.enhanced.mcp

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.hyper.enhanced.logging.HyperLog

/**
 * Standard Android local music dispatcher invoked by MCP tools (zero deprecated APIs).
 */
object XiaoAiMcpLocalMusicDispatcher {
    private const val TAG = "XiaoAiMcpMusic"

    fun play(
        context: Context,
        targetPackage: String?,
        query: String,
        song: String,
        artist: String,
        availableApps: () -> List<McpMusicAppItem>
    ): McpMusicPlayOutcome {
        val resolvedPkg = resolveTargetPackage(targetPackage, availableApps)
            ?: return McpMusicPlayOutcome(
                dispatched = false,
                targetPackage = "",
                strategy = "none",
                message = "未找到可用的本地自定义音乐播放器"
            )
        val effectiveQuery = buildEffectiveQuery(query, song, artist)
        if (effectiveQuery.isBlank()) {
            return resume(context, resolvedPkg, availableApps)
        }

        val appCtx = context.applicationContext ?: context
        val pm = appCtx.packageManager
        val focus = when {
            song.isNotBlank() -> MediaStore.Audio.Media.ENTRY_CONTENT_TYPE
            artist.isNotBlank() -> MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE
            else -> "vnd.android.cursor.item/*"
        }
        val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            setPackage(resolvedPkg)
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, focus)
            putExtra(SearchManager.QUERY, effectiveQuery)
            if (song.isNotBlank()) putExtra(MediaStore.EXTRA_MEDIA_TITLE, song)
            if (artist.isNotBlank()) putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val canResolveSearch = runCatching {
            pm.resolveActivity(searchIntent, PackageManager.ResolveInfoFlags.of(0L)) != null
        }.getOrDefault(false)

        if (canResolveSearch) {
            return try {
                appCtx.startActivity(searchIntent)
                McpMusicPlayOutcome(
                    dispatched = true,
                    targetPackage = resolvedPkg,
                    strategy = "play_from_search",
                    message = "已向 $resolvedPkg 发送搜索播放指令：$effectiveQuery"
                )
            } catch (t: Throwable) {
                HyperLog.e(TAG, "play_from_search failed for $resolvedPkg: ${t.message}", t)
                McpMusicPlayOutcome(
                    dispatched = false,
                    targetPackage = resolvedPkg,
                    strategy = "play_from_search",
                    message = "拉起搜索播放失败：${t.message.orEmpty()}"
                )
            }
        }

        return launchAppFallback(appCtx, resolvedPkg, "fallback_launch", "目标应用未声明搜索播放 Activity，已拉起应用：$resolvedPkg")
    }

    fun resume(
        context: Context,
        targetPackage: String?,
        availableApps: () -> List<McpMusicAppItem>
    ): McpMusicPlayOutcome {
        val resolvedPkg = resolveTargetPackage(targetPackage, availableApps)
            ?: return McpMusicPlayOutcome(
                dispatched = false,
                targetPackage = "",
                strategy = "none",
                message = "未找到可用的本地自定义音乐播放器"
            )
        val appCtx = context.applicationContext ?: context
        if (sendMediaPlayBroadcast(appCtx, resolvedPkg)) {
            return McpMusicPlayOutcome(
                dispatched = true,
                targetPackage = resolvedPkg,
                strategy = "media_button_play",
                message = "已向 $resolvedPkg 发送续播按键广播"
            )
        }
        return launchAppFallback(appCtx, resolvedPkg, "fallback_launch", "已拉起音乐应用：$resolvedPkg")
    }

    private fun resolveTargetPackage(
        requested: String?,
        availableApps: () -> List<McpMusicAppItem>
    ): String? {
        val apps = runCatching { availableApps() }.getOrDefault(emptyList())
        val trimmed = requested?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            return trimmed.takeIf { pkg -> apps.any { it.packageName == pkg } }
        }
        return apps.firstOrNull()?.packageName
    }

    private fun buildEffectiveQuery(query: String, song: String, artist: String): String {
        val s = song.trim()
        val a = artist.trim()
        val q = query.trim()
        return when {
            s.isNotEmpty() && a.isNotEmpty() -> if (s.contains(a, ignoreCase = true)) s else "$a $s"
            s.isNotEmpty() -> s
            a.isNotEmpty() -> a
            else -> q
        }
    }

    private fun sendMediaPlayBroadcast(context: Context, targetPkg: String): Boolean {
        return try {
            val probe = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(targetPkg)
            val receivers = context.packageManager.queryBroadcastReceivers(
                probe,
                PackageManager.ResolveInfoFlags.of(0L)
            )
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
        } catch (t: Throwable) {
            HyperLog.e(TAG, "MEDIA_PLAY broadcast failed ($targetPkg): ${t.message}", t)
            false
        }
    }

    private fun launchAppFallback(
        context: Context,
        targetPkg: String,
        strategy: String,
        successMessage: String
    ): McpMusicPlayOutcome {
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(targetPkg)
        }.getOrNull() ?: return McpMusicPlayOutcome(
            dispatched = false,
            targetPackage = targetPkg,
            strategy = strategy,
            message = "未找到 $targetPkg 的启动入口"
        )
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            McpMusicPlayOutcome(
                dispatched = true,
                targetPackage = targetPkg,
                strategy = strategy,
                message = successMessage
            )
        } catch (t: Throwable) {
            HyperLog.e(TAG, "Launch fallback failed ($targetPkg): ${t.message}", t)
            McpMusicPlayOutcome(
                dispatched = false,
                targetPackage = targetPkg,
                strategy = strategy,
                message = "启动 $targetPkg 失败：${t.message.orEmpty()}"
            )
        }
    }
}
