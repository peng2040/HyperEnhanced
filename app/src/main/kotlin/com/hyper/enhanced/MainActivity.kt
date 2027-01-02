package com.hyper.enhanced

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.DiagnosticsExportFormat
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HmaOssConfigCodec
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.XiaoAiMcpUiState
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.HyperAppTheme
import com.hyper.enhanced.design.disableSystemBarContrastEnforced
import com.hyper.enhanced.design.resolveFeedbackTimeoutMillis
import com.hyper.enhanced.logging.DebugActionAudit
import com.hyper.enhanced.logging.DebugActionSource
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.platform.diagnostics.DiagnosticsBundleFormat
import com.hyper.enhanced.ui.debug.DebugFloatingTrigger
import com.hyper.enhanced.ui.debug.HyperDebugDrawer
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.model.isDeveloperOptionsVisible
import com.hyper.enhanced.ui.shell.model.toDesignThemeConfig
import com.hyper.enhanced.ui.shell.shell.HyperEnhancedRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.disableSystemBarContrastEnforced()
        AppCompositionRoot.init(applicationContext)

        val prefsSource = AppCompositionRoot.prefsDataSource
        val orchestrator = AppCompositionRoot.hostConfigOrchestrator

        setContent {
            val scope = rememberCoroutineScope()
            val lsposedActive by HyperEnhancedApp.lsposedActive.collectAsStateWithLifecycle()
            val lsposedFramework by HyperEnhancedApp.lsposedFramework.collectAsStateWithLifecycle()
            val lsposedScopes by HyperEnhancedApp.lsposedScopes.collectAsStateWithLifecycle()
            val prefs by prefsSource.preferences.collectAsStateWithLifecycle()

            var env by remember { mutableStateOf<HostEnvironmentSnapshot?>(null) }
            var diagnostics by remember { mutableStateOf(DiagnosticsViewSnapshot()) }
            var systemlessBackend by remember { mutableStateOf(SystemlessBackendView()) }
            var hmaOssState by remember { mutableStateOf(HmaOssStateView()) }
            var pifState by remember { mutableStateOf(PifStateView()) }
            var pendingHmaExportJson by remember { mutableStateOf<String?>(null) }
            var pendingHmaImportCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingPifExportText by remember { mutableStateOf<String?>(null) }
            var pendingPifImportCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            val latestPrefs by rememberUpdatedState(prefs)
            var feedback by remember { mutableStateOf<FeedbackBannerMessage?>(null) }
            var showDiagnosticsDrawer by remember { mutableStateOf(false) }
            var pendingExportPayload by remember { mutableStateOf<Pair<DiagnosticsExportFormat, String>?>(null) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedback = FeedbackBannerMessage(text = message, isError = isError)
            }

            fun writeExportPayloadToUri(uri: Uri?) {
                val payload = pendingExportPayload
                pendingExportPayload = null
                if (uri == null || payload == null) return
                val (fmt, content) = payload
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(content.toByteArray(Charsets.UTF_8))
                                out.flush()
                            } ?: error("无法写入目标文件")
                        }
                    }
                    if (result.isSuccess) {
                        DebugActionAudit.logAction(
                            source = DebugActionSource.UI_SETTINGS,
                            action = "export_diagnostics_bundle",
                            target = fmt.name,
                            paramsSummary = "bytes=${content.toByteArray(Charsets.UTF_8).size}"
                        )
                        showFeedback("已导出脱敏诊断包（${fmt.name}）")
                    } else {
                        DebugActionAudit.logAction(
                            source = DebugActionSource.UI_SETTINGS,
                            action = "export_diagnostics_bundle",
                            target = fmt.name,
                            result = "ERR:${result.exceptionOrNull()?.message}",
                            exitCode = 1
                        )
                        showFeedback("导出诊断包失败：${result.exceptionOrNull()?.message.orEmpty()}", isError = true)
                    }
                }
            }

            val exportJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json"),
                onResult = ::writeExportPayloadToUri
            )
            val exportMarkdownLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/markdown"),
                onResult = ::writeExportPayloadToUri
            )
            val exportHmaConfigLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                val json = pendingHmaExportJson
                pendingHmaExportJson = null
                if (uri == null || json == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(json.toByteArray(Charsets.UTF_8))
                                out.flush()
                            } ?: error("无法写入目标文件")
                        }
                    }
                    if (res.isSuccess) {
                        showFeedback("已导出 HMA-OSS 配置 JSON")
                    } else {
                        showFeedback("导出失败：${res.exceptionOrNull()?.message.orEmpty()}", isError = true)
                    }
                }
            }
            val importHmaConfigLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val callback = pendingHmaImportCallback
                pendingHmaImportCallback = null
                if (uri == null || callback == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { input ->
                                input.bufferedReader(Charsets.UTF_8).readText()
                            } ?: error("无法读取所选文件")
                        }
                    }
                    val text = res.getOrNull()
                    if (text != null) {
                        callback(text)
                    } else {
                        showFeedback("读取配置失败：${res.exceptionOrNull()?.message.orEmpty()}", isError = true)
                    }
                }
            }
            val exportPifLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("*/*")
            ) { uri ->
                val text = pendingPifExportText
                pendingPifExportText = null
                if (uri == null || text == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(text.toByteArray(Charsets.UTF_8))
                                out.flush()
                            } ?: error("无法写入目标文件")
                        }
                    }
                    if (res.isSuccess) {
                        showFeedback("已导出 PIF 配置")
                    } else {
                        showFeedback("导出失败：${res.exceptionOrNull()?.message.orEmpty()}", isError = true)
                    }
                }
            }
            val importPifLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val callback = pendingPifImportCallback
                pendingPifImportCallback = null
                if (uri == null || callback == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { input ->
                                input.bufferedReader(Charsets.UTF_8).readText()
                            } ?: error("无法读取所选文件")
                        }
                    }
                    val text = res.getOrNull()
                    if (text != null) {
                        callback(text)
                    } else {
                        showFeedback("读取 PIF 文件失败：${res.exceptionOrNull()?.message.orEmpty()}", isError = true)
                    }
                }
            }

            fun isHmaOssAppInstalled(): Boolean = runCatching {
                packageManager.getPackageInfo(
                    HmaOssConfigCodec.PACKAGE_HMA_OSS,
                    PackageManager.PackageInfoFlags.of(0L)
                )
                true
            }.getOrDefault(false)

            DisposableEffect(orchestrator) {
                orchestrator.setHostSyncListener { synced ->
                    if (synced) {
                        showFeedback("设置已保存并同步到宿主，重启对应应用生效")
                    } else {
                        showFeedback("设置已保存（宿主配置未能同步，请检查 Root）", isError = true)
                    }
                }
                onDispose {
                    orchestrator.setHostSyncListener(null)
                }
            }

            val accessibilityManager = LocalAccessibilityManager.current
            LaunchedEffect(feedback?.id) {
                val current = feedback ?: return@LaunchedEffect
                val baseMs = resolveFeedbackTimeoutMillis(current.text, current.isError)
                val timeoutMs = accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = baseMs,
                    containsIcons = true,
                    containsText = true,
                    containsControls = true
                ) ?: baseMs
                delay(timeoutMs)
                if (feedback?.id == current.id) {
                    feedback = null
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val granted = results.values.count { it }
                showFeedback(
                    message = "已授予 $granted/${results.size} 项系统权限",
                    isError = granted < results.size
                )
            }

            fun requestMissingStandardPermissions() {
                val needed = listOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                    Manifest.permission.POST_NOTIFICATIONS
                ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (needed.isNotEmpty()) {
                    permissionLauncher.launch(needed.toTypedArray())
                } else {
                    showFeedback("日历与通知权限已全部授予")
                }
            }

            LaunchedEffect(lsposedActive, lsposedScopes) {
                val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                    lsposedActive = lsposedActive,
                    lsposedScopes = refreshedScopes
                )
                env = probedEnv
                diagnostics = probedDiag
                orchestrator.syncHookConfigToHosts(latestPrefs)
            }

            val actions = remember(orchestrator, prefsSource, lsposedActive, lsposedScopes) {
                object : HostShellActions {
                    override fun onRefreshEnv() {
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
                            diagnostics = probedDiag
                            val synced = orchestrator.syncHookConfigToHosts(latestPrefs)
                            val summary = when {
                                probedEnv.kernelSuRootGranted && probedEnv.lsposedActive ->
                                    if (synced) "环境已刷新 · KSU + LSPosed 已就绪，配置已同步" else "环境已刷新 · KSU + LSPosed 已就绪"
                                probedEnv.kernelSuRootGranted -> "环境已刷新 · KernelSU 已授权（等待 LSPosed 激活）"
                                else -> "环境已刷新 · 当前为基础模式（未获取 Root）"
                            }
                            showFeedback(summary)
                        }
                    }

                    override fun onGrantPermissionsRoot() {
                        scope.launch {
                            val ok = orchestrator.grantAllPermissionsViaRoot()
                            if (ok) {
                                showFeedback("已通过 KernelSU 补齐日历 / 通知 / 精准闹钟权限")
                            } else {
                                requestMissingStandardPermissions()
                            }
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
                            diagnostics = probedDiag
                        }
                    }

                    override fun onUpdatePrefs(updated: ModulePreferences) {
                        val oldPrefs = latestPrefs
                        val hookChanged = prefsSource.hasHookConfigChanged(oldPrefs, updated)
                        val nonThemeChanged = prefsSource.hasNonThemeConfigChanged(oldPrefs, updated)
                        prefsSource.save(updated, oldPrefs)
                        HyperLog.setLogLevelIndex(updated.mainLogLevel)
                        if (oldPrefs.developerOptionsUnlocked != updated.developerOptionsUnlocked ||
                            oldPrefs.showDebugFloatingButton != updated.showDebugFloatingButton ||
                            oldPrefs.mainLogLevel != updated.mainLogLevel ||
                            oldPrefs.hostVerboseLogEnabled != updated.hostVerboseLogEnabled
                        ) {
                            DebugActionAudit.logAction(
                                source = DebugActionSource.UI_SETTINGS,
                                action = "update_developer_prefs",
                                target = "developer",
                                paramsSummary = DebugActionAudit.formatParams(
                                    mapOf(
                                        "unlocked" to updated.developerOptionsUnlocked,
                                        "floatingBtn" to updated.showDebugFloatingButton,
                                        "logLevel" to updated.mainLogLevel,
                                        "hostVerbose" to updated.hostVerboseLogEnabled
                                    )
                                )
                            )
                        }
                        if (hookChanged) {
                            orchestrator.scheduleHostConfigSync()
                        } else if (nonThemeChanged) {
                            showFeedback("本地偏好已保存")
                        }
                    }

                    override fun onRestartHostApp(packageName: String, displayName: String) {
                        scope.launch {
                            val ok = orchestrator.restartHostPackage(packageName)
                            if (ok) {
                                showFeedback("已停止「$displayName」作用域进程，下次打开立即生效")
                            } else {
                                showFeedback("重启「$displayName」失败：未获取 KernelSU Root 权限", isError = true)
                            }
                        }
                    }

                    override fun onRestartRegularScopes() {
                        scope.launch {
                            val count = orchestrator.restartRegularScopes()
                            if (count >= 0) {
                                showFeedback("已重启常规作用域（共停止 $count 个进程）")
                            } else {
                                showFeedback("重启常规作用域失败：未获取 KernelSU Root 权限", isError = true)
                            }
                        }
                    }

                    override fun onRestartSystemUi() {
                        scope.launch {
                            val ok = orchestrator.restartSystemUi()
                            if (ok) {
                                showFeedback("正在重启系统界面（SystemUI）")
                            } else {
                                showFeedback("重启 SystemUI 失败：未获取 KernelSU Root 权限", isError = true)
                            }
                        }
                    }

                    override fun onRebootDevice() {
                        scope.launch {
                            val ok = orchestrator.rebootDevice()
                            if (ok) {
                                showFeedback("正在冷重启手机...")
                            } else {
                                showFeedback("冷重启失败：未获取 KernelSU Root 权限", isError = true)
                            }
                        }
                    }

                    override fun onExitApp() {
                        finish()
                    }

                    override fun onShowFeedback(message: String, isError: Boolean) {
                        showFeedback(message, isError)
                    }

                    override fun onDismissFeedback() {
                        feedback = null
                    }

                    override fun onOpenUrl(url: String) {
                        val opened = runCatching {
                            startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }.isSuccess
                        if (!opened) {
                            showFeedback("无法打开链接：$url", isError = true)
                        }
                    }

                    override suspend fun onProbeSuperLyric(): SuperLyricProbeSnapshot =
                        AppCompositionRoot.superLyricProbeSource.probe()

                    override suspend fun onScanMusicApps(): List<MusicAppCandidate> =
                        AppCompositionRoot.musicAppScanner.scanLaunchableApps()

                    override fun onOpenDebugDrawer() {
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
                            diagnostics = probedDiag
                            showDiagnosticsDrawer = true
                            DebugActionAudit.logAction(
                                source = DebugActionSource.UI_SETTINGS,
                                action = "open_debug_drawer",
                                target = "HyperDebugDrawer"
                            )
                        }
                    }

                    override fun onRefreshDiagnostics() {
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
                            diagnostics = probedDiag
                            showFeedback("诊断信息已刷新")
                        }
                    }

                    override fun onCopyText(label: String, text: String) {
                        copyToClipboard(text, label)
                        showFeedback("已复制$label")
                    }

                    override fun onClearLogBuffer(reason: String) {
                        AppCompositionRoot.clearMainLogsWithAudit(
                            source = DebugActionSource.UI_SETTINGS,
                            reason = reason
                        )
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (_, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            diagnostics = probedDiag
                            showFeedback("日志缓冲已清空（已保留审计记录）")
                        }
                    }

                    override fun onExportDiagnosticsBundle(format: DiagnosticsExportFormat) {
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val bundleFmt = when (format) {
                                DiagnosticsExportFormat.JSON -> DiagnosticsBundleFormat.JSON
                                DiagnosticsExportFormat.MARKDOWN -> DiagnosticsBundleFormat.MARKDOWN
                            }
                            val content = AppCompositionRoot.buildDiagnosticsBundle(
                                format = bundleFmt,
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            pendingExportPayload = format to content
                            val stamp = Instant.now().epochSecond
                            if (format == DiagnosticsExportFormat.JSON) {
                                exportJsonLauncher.launch("hyper-enhanced-diag-$stamp.json")
                            } else {
                                exportMarkdownLauncher.launch("hyper-enhanced-diag-$stamp.md")
                            }
                        }
                    }

                    override suspend fun onFetchHostLogcat(
                        tags: List<String>,
                        maxLines: Int,
                        minLevel: String
                    ): List<LogEntryView> {
                        val started = System.currentTimeMillis()
                        val result = AppCompositionRoot.readScopedHostLogcat(
                            tags = tags.toSet(),
                            maxLines = maxLines,
                            minLevel = minLevel
                        )
                        val dur = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                        return result.fold(
                            onSuccess = { lines ->
                                DebugActionAudit.logAction(
                                    source = DebugActionSource.UI_SETTINGS,
                                    action = "fetch_host_logcat",
                                    target = tags.joinToString(","),
                                    paramsSummary = "lines=${lines.size} level=$minLevel",
                                    durationMs = dur
                                )
                                val now = System.currentTimeMillis()
                                lines.map { line ->
                                    LogEntryView(
                                        timestampMs = now,
                                        level = minLevel,
                                        tag = tags.firstOrNull().orEmpty().ifBlank { "logcat" },
                                        message = line
                                    )
                                }
                            },
                            onFailure = { tr ->
                                val msg = tr.message.orEmpty()
                                DebugActionAudit.logDenied(
                                    source = DebugActionSource.UI_SETTINGS,
                                    action = "fetch_host_logcat",
                                    target = tags.joinToString(","),
                                    reason = msg,
                                    durationMs = dur
                                )
                                showFeedback(msg.ifBlank { "抓取宿主 logcat 失败" }, isError = true)
                                emptyList()
                            }
                        )
                    }

                    override fun onForceResyncAllHostConfigs() {
                        scope.launch {
                            val started = System.currentTimeMillis()
                            val ok = orchestrator.syncHookConfigToHosts(latestPrefs)
                            DebugActionAudit.logAction(
                                source = DebugActionSource.UI_SETTINGS,
                                action = "force_resync_configs",
                                target = "all",
                                result = if (ok) "OK" else "FAIL",
                                exitCode = if (ok) 0 else 1,
                                durationMs = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                            )
                            showFeedback(
                                if (ok) "已重推全部已安装宿主配置" else "重推配置失败：请检查 Root 授权",
                                isError = !ok
                            )
                        }
                    }

                    override fun onResetUnitCircuitBreaker(unitId: String) {
                        DebugActionAudit.logAction(
                            source = DebugActionSource.UI_SETTINGS,
                            action = "reset_circuit_breaker",
                            target = unitId,
                            result = "REQUESTED"
                        )
                        showFeedback("已记录重置熔断请求（$unitId），请重启对应宿主应用生效")
                    }

                    override fun onClearDexKitCache(targetPackage: String) {
                        val oldPrefs = latestPrefs
                        val updated = oldPrefs.copy(superLyricDexKitCacheVersion = oldPrefs.superLyricDexKitCacheVersion + 1)
                        prefsSource.save(updated, oldPrefs)
                        orchestrator.scheduleHostConfigSync()
                        DebugActionAudit.logAction(
                            source = DebugActionSource.UI_SETTINGS,
                            action = "clear_dexkit_cache",
                            target = targetPackage,
                            paramsSummary = "cacheVersion=${updated.superLyricDexKitCacheVersion}"
                        )
                        showFeedback("已递增 DexKit 缓存版本，重启「$targetPackage」后自动重扫")
                    }

                    override suspend fun onRunAlarmDryRun(dateIso: String?): AlarmDryRunResultView? {
                        val started = System.currentTimeMillis()
                        val result = AppCompositionRoot.dryRunSmartAlarmsForDate(dateIso)
                        DebugActionAudit.logAction(
                            source = DebugActionSource.UI_SETTINGS,
                            action = "reminder_dry_run",
                            target = dateIso ?: "today",
                            result = if (result.isSuccess) "OK" else "ERR:${result.exceptionOrNull()?.message}",
                            exitCode = if (result.isSuccess) 0 else 1,
                            durationMs = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                        )
                        return result.getOrElse { tr ->
                            showFeedback("课表闹钟预演失败：${tr.message.orEmpty()}", isError = true)
                            null
                        }
                    }

                    override suspend fun onScanRegisteredSchemes(): List<RegisteredSchemeItem> =
                        AppCompositionRoot.scanRegisteredSchemes()

                    override suspend fun onScanFilterableApps(): List<FilterableAppItem> =
                        AppCompositionRoot.scanFilterableApps()

                    override fun onInvalidateAppScanCache() {
                        AppCompositionRoot.invalidateAppScanCaches()
                    }

                    override fun onGetXiaoAiMcpState(): XiaoAiMcpUiState =
                        AppCompositionRoot.getXiaoAiMcpUiState()

                    override fun onToggleXiaoAiMcpService(enabled: Boolean) {
                        AppCompositionRoot.setXiaoAiMcpServiceEnabled(enabled)
                        showFeedback(
                            if (enabled) {
                                "已启动本机 MCP 服务（127.0.0.1:28765/mcp）"
                            } else {
                                "已停止本机 MCP 服务"
                            }
                        )
                    }

                    override fun onCopyXiaoAiMcpConfigJson() {
                        val jsonText = AppCompositionRoot.buildXiaoAiMcpImportJson()
                        copyToClipboard(jsonText, "HyperEnhanced MCP Config")
                        showFeedback("已复制 MCP 配置 JSON，请打开小爱「设置 → MCP 服务 → +」粘贴导入")
                    }

                    override fun onRotateXiaoAiMcpToken(): XiaoAiMcpUiState =
                        AppCompositionRoot.rotateXiaoAiMcpToken()

                    override suspend fun onSyncXiaoAiMcpViaRoot(): String =
                        AppCompositionRoot.syncXiaoAiMcpToVoiceAssistViaRoot()

                    override fun onRefreshSystemlessBackend() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val updated = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.refreshState()
                            }
                            systemlessBackend = updated
                        }
                    }

                    override fun onApplySystemlessMounts() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.applyAllMounts()
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onCreateFpProfile(name: String) {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.createFpProfile(name)
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onActivateFpProfile(profileId: String) {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.activateFpProfile(profileId)
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onDeleteFpProfile(profileId: String) {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.deleteFpProfile(profileId)
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onLaunchFpCalibration() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.launchFpCalibration()
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onSyncFpCalibration() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.syncFpCalibration()
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onClearFpRuntimeCache() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.clearFpRuntimeCache()
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onRollbackFpToFactory() {
                        scope.launch {
                            systemlessBackend = systemlessBackend.copy(isBusy = true, error = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.systemlessBackendController.rollbackFpToFactory()
                            }
                            systemlessBackend = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onRefreshHmaOss() {
                        scope.launch {
                            hmaOssState = hmaOssState.copy(loading = true, lastError = null)
                            val installed = isHmaOssAppInstalled()
                            val refreshed = withContext(Dispatchers.IO) {
                                AppCompositionRoot.hmaOssController.refreshState(installed)
                            }
                            hmaOssState = refreshed
                        }
                    }

                    override fun onSaveHmaOssConfig(config: HmaOssConfigModel) {
                        scope.launch {
                            hmaOssState = hmaOssState.copy(isBusy = true, lastError = null)
                            val installed = isHmaOssAppInstalled()
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.hmaOssController.saveConfig(config, installed)
                            }
                            hmaOssState = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onRestoreHmaOssBackup(backupName: String) {
                        scope.launch {
                            hmaOssState = hmaOssState.copy(isBusy = true, lastError = null)
                            val installed = isHmaOssAppInstalled()
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.hmaOssController.restoreBackup(backupName, installed)
                            }
                            hmaOssState = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onExportHmaOssConfigJson(jsonContent: String) {
                        pendingHmaExportJson = jsonContent
                        exportHmaConfigLauncher.launch("hma-oss-config.json")
                    }

                    override fun onRequestImportHmaOssConfigJson(onLoaded: (String) -> Unit) {
                        pendingHmaImportCallback = onLoaded
                        importHmaConfigLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }

                    override fun onRefreshPif() {
                        scope.launch {
                            pifState = pifState.copy(loading = true, lastError = null)
                            val refreshed = withContext(Dispatchers.IO) {
                                AppCompositionRoot.pifController.refreshState(pifState.fetchedCandidates)
                            }
                            pifState = refreshed
                        }
                    }

                    override fun onSavePifConfig(
                        targetPath: String,
                        config: PifConfigModel,
                        format: PifFormat
                    ) {
                        scope.launch {
                            pifState = pifState.copy(isBusy = true, lastError = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.pifController.saveConfig(
                                    targetPath = targetPath,
                                    model = config,
                                    format = format,
                                    previousCandidates = pifState.fetchedCandidates
                                )
                            }
                            pifState = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onRestorePifBackup(targetPath: String, backupName: String) {
                        scope.launch {
                            pifState = pifState.copy(isBusy = true, lastError = null)
                            val outcome = withContext(Dispatchers.IO) {
                                AppCompositionRoot.pifController.restoreBackup(
                                    targetPath = targetPath,
                                    backupName = backupName,
                                    previousCandidates = pifState.fetchedCandidates
                                )
                            }
                            pifState = outcome.state
                            showFeedback(outcome.message, isError = !outcome.ok)
                        }
                    }

                    override fun onFetchPixelBetaCandidates() {
                        scope.launch {
                            pifState = pifState.copy(fetchingOnline = true, lastError = null)
                            val result = withContext(Dispatchers.IO) {
                                AppCompositionRoot.pifController.fetchLatestPixelBetaCandidates()
                            }
                            if (result.isSuccess) {
                                val list = result.getOrThrow()
                                pifState = pifState.copy(fetchingOnline = false, fetchedCandidates = list)
                                showFeedback("已从 Google 官方页面拉取 ${list.size} 条 Pixel Beta 指纹")
                            } else {
                                val msg = "在线拉取失败：${result.exceptionOrNull()?.message.orEmpty()}"
                                pifState = pifState.copy(fetchingOnline = false, lastError = msg)
                                showFeedback(msg, isError = true)
                            }
                        }
                    }

                    override fun onRestartGmsUnstable() {
                        scope.launch {
                            val (ok, msg) = withContext(Dispatchers.IO) {
                                AppCompositionRoot.pifController.restartGmsUnstable()
                            }
                            showFeedback(msg, isError = !ok)
                        }
                    }

                    override fun onExportPifText(suggestedFileName: String, content: String) {
                        pendingPifExportText = content
                        exportPifLauncher.launch(suggestedFileName)
                    }

                    override fun onRequestImportPifText(onLoaded: (String) -> Unit) {
                        pendingPifImportCallback = onLoaded
                        importPifLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
                    }

                    override fun onReadClipboardText(): String? {
                        val cm = getSystemService(ClipboardManager::class.java) ?: return null
                        return cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString()
                    }
                }
            }

            val designConfig = remember(prefs) { prefs.toDesignThemeConfig() }
            val devOptionsVisible = isDeveloperOptionsVisible(AppCompositionRoot.buildInfo, prefs)

            Box(modifier = Modifier.fillMaxSize()) {
                HyperEnhancedRoot(
                    env = env,
                    lsposedFramework = lsposedFramework,
                    prefs = prefs,
                    buildInfo = AppCompositionRoot.buildInfo,
                    actions = actions,
                    appIconProvider = AppCompositionRoot.appIconCache,
                    feedbackBanner = feedback,
                    diagnostics = diagnostics,
                    systemlessBackend = systemlessBackend,
                    hmaOssState = hmaOssState,
                    pifState = pifState
                )

                if (devOptionsVisible) {
                    HyperAppTheme(config = designConfig, applySystemBars = false) {
                        if (prefs.showDebugFloatingButton && !showDiagnosticsDrawer) {
                            DebugFloatingTrigger(
                                label = "诊断",
                                onClick = { actions.onOpenDebugDrawer() },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .navigationBarsPadding()
                                    .padding(end = 16.dp, bottom = 92.dp)
                            )
                        }

                        if (showDiagnosticsDrawer) {
                            HyperDebugDrawer(
                                diagnostics = diagnostics,
                                debugController = null,
                                floatingTriggerVisible = prefs.showDebugFloatingButton,
                                onToggleFloatingTrigger = { visible ->
                                    actions.onUpdatePrefs(latestPrefs.copy(showDebugFloatingButton = visible))
                                },
                                onResetUnitCircuitBreaker = { unitId ->
                                    actions.onResetUnitCircuitBreaker(unitId)
                                },
                                onDismiss = { showDiagnosticsDrawer = false },
                                onCopyRedactedReport = { report ->
                                    copyToClipboard(report, "HyperEnhanced Diagnostics")
                                    showFeedback("已复制脱敏诊断报告")
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun copyToClipboard(text: String, label: String = "HyperEnhanced") {
        val manager = getSystemService(ClipboardManager::class.java)
        manager?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
