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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.HyperAppTheme
import com.hyper.enhanced.design.disableSystemBarContrastEnforced
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.ui.debug.DebugFloatingTrigger
import com.hyper.enhanced.ui.debug.HyperDebugDrawer
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.model.toDesignThemeConfig
import com.hyper.enhanced.ui.shell.shell.HyperEnhancedRoot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
            val latestPrefs by rememberUpdatedState(prefs)
            var feedback by remember { mutableStateOf<FeedbackBannerMessage?>(null) }
            var showDiagnosticsDrawer by remember { mutableStateOf(false) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedback = FeedbackBannerMessage(text = message, isError = isError)
            }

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

            LaunchedEffect(feedback?.id) {
                val current = feedback ?: return@LaunchedEffect
                delay(2600L)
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
                        HyperLog.setSuperLyricLogLevel(updated.superLyricLogLevel)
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
                }
            }

            val designConfig = remember(prefs) { prefs.toDesignThemeConfig() }

            Box(modifier = Modifier.fillMaxSize()) {
                HyperEnhancedRoot(
                    env = env,
                    lsposedFramework = lsposedFramework,
                    prefs = prefs,
                    buildInfo = AppCompositionRoot.buildInfo,
                    actions = actions,
                    appIconProvider = AppCompositionRoot.appIconCache,
                    feedbackBanner = feedback
                )

                if (BuildConfig.DEBUG) {
                    HyperAppTheme(config = designConfig) {
                        if (!showDiagnosticsDrawer) {
                            DebugFloatingTrigger(
                                label = "诊断",
                                onClick = {
                                    scope.launch {
                                        val refreshedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: lsposedScopes
                                        val (probedEnv, probedDiag) = AppCompositionRoot.probeEnvironmentAndDiagnostics(
                                            lsposedActive = lsposedActive,
                                            lsposedScopes = refreshedScopes
                                        )
                                        env = probedEnv
                                        diagnostics = probedDiag
                                        showDiagnosticsDrawer = true
                                    }
                                },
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
                                onDismiss = { showDiagnosticsDrawer = false },
                                onCopyRedactedReport = { report ->
                                    copyToClipboard(report)
                                    showFeedback("已复制脱敏诊断报告")
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val manager = getSystemService(ClipboardManager::class.java)
        manager?.setPrimaryClip(ClipData.newPlainText("HyperEnhanced Diagnostics", text))
    }
}
