package com.hyper.enhanced

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.FeedbackBannerMessage
import com.hyper.enhanced.ui.HyperEnhancedRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        val repo = HyperEnhancedRepository(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            val lsposedActive by HyperEnhancedApp.lsposedActive.collectAsStateWithLifecycle()
            val lsposedFramework by HyperEnhancedApp.lsposedFramework.collectAsStateWithLifecycle()
            val lsposedScopes by HyperEnhancedApp.lsposedScopes.collectAsStateWithLifecycle()

            var env by remember { mutableStateOf<EnvironmentStatus?>(null) }
            var prefs by remember { mutableStateOf(repo.loadPreferences()) }
            val latestPrefs by rememberUpdatedState(prefs)
            var feedback by remember { mutableStateOf<FeedbackBannerMessage?>(null) }
            var hostSyncJob by remember { mutableStateOf<Job?>(null) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedback = FeedbackBannerMessage(text = message, isError = isError)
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
                env = repo.probeEnvironment(lsposedActive, HyperEnhancedApp.refreshLsposedScopes())
                repo.syncHookConfigToHosts(latestPrefs)
            }

            HyperEnhancedRoot(
                env = env,
                lsposedFramework = lsposedFramework,
                prefs = prefs,
                feedbackBanner = feedback,
                onDismissFeedback = { feedback = null },
                onShowFeedback = { msg, isError -> showFeedback(msg, isError) },
                onRefreshEnv = {
                    scope.launch {
                        val probed = repo.probeEnvironment(lsposedActive, HyperEnhancedApp.refreshLsposedScopes())
                        env = probed
                        val synced = repo.syncHookConfigToHosts(latestPrefs)
                        val summary = when {
                            probed.kernelSuRootGranted && probed.lsposedActive ->
                                if (synced) "环境已刷新 · KSU + LSPosed 已就绪，配置已同步" else "环境已刷新 · KSU + LSPosed 已就绪"
                            probed.kernelSuRootGranted -> "环境已刷新 · KernelSU 已授权（等待 LSPosed 激活）"
                            else -> "环境已刷新 · 当前为基础模式（未获取 Root）"
                        }
                        showFeedback(summary)
                    }
                },
                onGrantPermissionsRoot = {
                    scope.launch {
                        val ok = repo.grantAllPermissionsViaRoot()
                        if (ok) {
                            showFeedback("已通过 KernelSU 补齐日历 / 通知 / 精准闹钟权限")
                        } else {
                            requestMissingStandardPermissions()
                        }
                        env = repo.probeEnvironment(lsposedActive, HyperEnhancedApp.refreshLsposedScopes())
                    }
                },
                onUpdatePrefs = { updated ->
                    val oldPrefs = prefs
                    val hookChanged = repo.hasHookConfigChanged(oldPrefs, updated)
                    val nonThemeChanged = repo.hasNonThemeConfigChanged(oldPrefs, updated)
                    prefs = updated
                    repo.savePreferences(updated)
                    if (hookChanged) {
                        hostSyncJob?.cancel()
                        hostSyncJob = HyperEnhancedApp.appScope.launch {
                            delay(250L)
                            val latest = repo.loadPreferences()
                            val synced = repo.syncHookConfigToHosts(latest)
                            withContext(Dispatchers.Main) {
                                if (synced) {
                                    showFeedback("设置已保存并同步到宿主，重启对应应用生效")
                                } else {
                                    showFeedback("设置已保存（宿主配置未能同步，请检查 Root）", isError = true)
                                }
                            }
                        }
                    } else if (nonThemeChanged) {
                        showFeedback("本地偏好已保存")
                    }
                },
                onRestartHostApp = { pkg, appName ->
                    scope.launch {
                        val ok = repo.restartHostPackage(pkg)
                        if (ok) {
                            showFeedback("已停止「$appName」作用域进程，下次打开立即生效")
                        } else {
                            showFeedback("重启「$appName」失败：未获取 KernelSU Root 权限", isError = true)
                        }
                    }
                },
                onRestartHostPackages = { pkgs, label ->
                    scope.launch {
                        val count = repo.restartPackages(pkgs)
                        if (count >= 0) {
                            showFeedback("已停止「$label」（共 $count 个作用域进程）")
                        } else {
                            showFeedback("重启「$label」失败：未获取 KernelSU Root 权限", isError = true)
                        }
                    }
                },
                onRestartRegularScopes = {
                    scope.launch {
                        val count = repo.restartRegularScopes()
                        if (count >= 0) {
                            showFeedback("已重启常规作用域（共停止 $count 个进程）")
                        } else {
                            showFeedback("重启常规作用域失败：未获取 KernelSU Root 权限", isError = true)
                        }
                    }
                },
                onRestartSystemUi = {
                    scope.launch {
                        val ok = repo.restartSystemUi()
                        if (ok) {
                            showFeedback("正在重启系统界面（SystemUI）")
                        } else {
                            showFeedback("重启 SystemUI 失败：未获取 KernelSU Root 权限", isError = true)
                        }
                    }
                },
                onRebootDevice = {
                    scope.launch {
                        val ok = repo.rebootDevice()
                        if (ok) {
                            showFeedback("正在冷重启手机...")
                        } else {
                            showFeedback("冷重启失败：未获取 KernelSU Root 权限", isError = true)
                        }
                    }
                },
                onExitApp = { finish() }
            )
        }
    }
}
