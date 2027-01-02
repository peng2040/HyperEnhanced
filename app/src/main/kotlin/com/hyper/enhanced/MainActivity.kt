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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.api.HmaOssConfigCodec
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.XiaoAiMcpUiState
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.disableSystemBarContrastEnforced
import com.hyper.enhanced.design.resolveFeedbackTimeoutMillis
import com.hyper.enhanced.logging.DebugActionAudit
import com.hyper.enhanced.logging.DebugActionSource
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.shell.HyperEnhancedRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            var systemlessBackend by remember { mutableStateOf(SystemlessBackendView()) }
            var hmaOssState by remember { mutableStateOf(HmaOssStateView()) }
            var pifState by remember { mutableStateOf(PifStateView()) }
            var pendingHmaExportJson by remember { mutableStateOf<String?>(null) }
            var pendingHmaImportCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingPifExportText by remember { mutableStateOf<String?>(null) }
            var pendingPifImportCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            val latestPrefs by rememberUpdatedState(prefs)
            var feedback by remember { mutableStateOf<FeedbackBannerMessage?>(null) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedback = FeedbackBannerMessage(text = message, isError = isError)
            }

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
                val (probedEnv, _) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                    lsposedActive = lsposedActive,
                    lsposedScopes = refreshedScopes
                )
                env = probedEnv
                orchestrator.syncHookConfigToHosts(latestPrefs)
            }

            val actions = remember(orchestrator, prefsSource, lsposedActive, lsposedScopes) {
                object : HostShellActions {
                    override fun onRefreshEnv() {
                        scope.launch {
                            val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                            val (probedEnv, _) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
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
                            val (probedEnv, _) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                lsposedActive = lsposedActive,
                                lsposedScopes = refreshedScopes
                            )
                            env = probedEnv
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

                    override fun onCopyText(label: String, text: String) {
                        copyToClipboard(text, label)
                        showFeedback("已复制$label")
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

            Box(modifier = Modifier.fillMaxSize()) {
                HyperEnhancedRoot(
                    env = env,
                    lsposedFramework = lsposedFramework,
                    prefs = prefs,
                    buildInfo = AppCompositionRoot.buildInfo,
                    actions = actions,
                    appIconProvider = AppCompositionRoot.appIconCache,
                    feedbackBanner = feedback,
                    systemlessBackend = systemlessBackend,
                    hmaOssState = hmaOssState,
                    pifState = pifState
                )
            }
        }
    }

    private fun copyToClipboard(text: String, label: String = "HyperEnhanced") {
        val manager = getSystemService(ClipboardManager::class.java)
        manager?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
