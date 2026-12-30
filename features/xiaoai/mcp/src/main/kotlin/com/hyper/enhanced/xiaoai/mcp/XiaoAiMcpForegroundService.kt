package com.hyper.enhanced.xiaoai.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.xiaoai.XiaoAiMusicSourceScanner

/**
 * Local foreground service hosting the loopback MCP server on `127.0.0.1:28765/mcp`.
 */
class XiaoAiMcpForegroundService : Service() {

    @Volatile
    private var serverEngine: XiaoAiMcpServerEngine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServerAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                ensureNotificationChannel()
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
                startServerIfNeeded()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        serverEngine?.stop()
        serverEngine = null
        isServiceRunning = false
        super.onDestroy()
    }

    private fun startServerIfNeeded() {
        if (serverEngine?.isRunning == true) return
        val token = XiaoAiMcpConfig.getOrCreateBearerToken(this)
        val provider = toolProviderFactory?.invoke(applicationContext) ?: buildFallbackProvider(applicationContext)
        val engine = XiaoAiMcpServerEngine(
            port = XiaoAiMcpConfig.FIXED_PORT,
            bearerToken = token,
            toolProvider = provider
        )
        try {
            engine.start()
            serverEngine = engine
            isServiceRunning = true
        } catch (t: Throwable) {
            isServiceRunning = false
            HyperLog.e(TAG, "Failed to start MCP foreground server: ${t.message}", t)
            stopSelf()
        }
    }

    private fun buildFallbackProvider(appCtx: Context): XiaoAiMcpToolProvider {
        val listApps: () -> List<McpMusicAppItem> = {
            XiaoAiMusicSourceScanner.scanEffectiveCustomMusicApps(
                context = appCtx,
                includePackages = emptySet(),
                excludePackages = emptySet()
            ).map { app ->
                McpMusicAppItem(
                    packageName = app.packageName,
                    label = app.label,
                    versionName = app.versionName,
                    autoDetected = app.autoDetected
                )
            }
        }
        return DefaultXiaoAiMcpToolProvider(
            listApps = listApps,
            playAction = { query, song, artist, pkg ->
                XiaoAiMcpLocalMusicDispatcher.play(
                    context = appCtx,
                    targetPackage = pkg,
                    query = query,
                    song = song,
                    artist = artist,
                    availableApps = listApps
                )
            },
            resumeAction = { pkg ->
                XiaoAiMcpLocalMusicDispatcher.resume(
                    context = appCtx,
                    targetPackage = pkg,
                    availableApps = listApps
                )
            }
        )
    }

    private fun stopServerAndSelf() {
        serverEngine?.stop()
        serverEngine = null
        isServiceRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "超级小爱本机 MCP 服务",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "仅监听本机回环 127.0.0.1:${XiaoAiMcpConfig.FIXED_PORT}，为超级小爱提供本地增强工具"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("HyperEnhanced MCP 运行中")
            .setContentText("本机监听 127.0.0.1:${XiaoAiMcpConfig.FIXED_PORT}/mcp")
            .setOngoing(true)
            .build()

    companion object {
        private const val TAG = "XiaoAiMcpService"
        private const val CHANNEL_ID = "he_xiaoai_mcp"
        private const val NOTIFICATION_ID = 41091

        const val ACTION_START = "com.hyper.enhanced.action.START_XIAOAI_MCP"
        const val ACTION_STOP = "com.hyper.enhanced.action.STOP_XIAOAI_MCP"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        private var toolProviderFactory: ((Context) -> XiaoAiMcpToolProvider)? = null

        fun setToolProviderFactory(factory: ((Context) -> XiaoAiMcpToolProvider)?) {
            toolProviderFactory = factory
        }

        fun start(context: Context) {
            val intent = Intent(context, XiaoAiMcpForegroundService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, XiaoAiMcpForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
