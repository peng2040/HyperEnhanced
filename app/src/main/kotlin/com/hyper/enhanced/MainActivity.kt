package com.hyper.enhanced

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.HyperEnhancedRoot
import kotlinx.coroutines.launch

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

            var env by remember { mutableStateOf<EnvironmentStatus?>(null) }
            var prefs by remember { mutableStateOf(repo.loadPreferences()) }
            var reminderConfig by remember { mutableStateOf(repo.loadReminderConfig()) }
            var pendingSchedule by remember { mutableStateOf<CourseScheduleModel?>(null) }
            var importing by remember { mutableStateOf(false) }
            var lastReport by remember { mutableStateOf<CombinedImportReport?>(null) }

            var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val granted = results.values.count { it }
                Toast.makeText(
                    this@MainActivity,
                    "已授予 $granted/${results.size} 项系统权限",
                    Toast.LENGTH_SHORT
                ).show()
                val action = pendingActionAfterPermission
                pendingActionAfterPermission = null
                action?.invoke()
            }

            fun missingPermissions(needCalendar: Boolean, needNotifications: Boolean): List<String> {
                return buildList {
                    if (needCalendar) {
                        add(Manifest.permission.READ_CALENDAR)
                        add(Manifest.permission.WRITE_CALENDAR)
                    }
                    if (needNotifications) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            }

            fun requestMissingStandardPermissions() {
                val needed = missingPermissions(needCalendar = true, needNotifications = true)
                if (needed.isNotEmpty()) {
                    permissionLauncher.launch(needed.toTypedArray())
                } else {
                    Toast.makeText(this@MainActivity, "日历与通知权限已全部授予", Toast.LENGTH_SHORT).show()
                }
            }

            fun ensurePermissionsThen(
                needCalendar: Boolean,
                needNotifications: Boolean,
                onReady: () -> Unit
            ) {
                val needed = missingPermissions(needCalendar, needNotifications)
                if (needed.isEmpty()) {
                    onReady()
                    return
                }
                if (env?.kernelSuRootGranted == true) {
                    scope.launch {
                        repo.grantAllPermissionsViaRoot()
                        onReady()
                    }
                } else {
                    pendingActionAfterPermission = onReady
                    permissionLauncher.launch(needed.toTypedArray())
                }
            }

            LaunchedEffect(lsposedActive) {
                env = repo.probeEnvironment(lsposedActive)
            }

            val filePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        repo.parseUri(uri)
                            .onSuccess { schedule ->
                                pendingSchedule = schedule
                                lastReport = null
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    this@MainActivity,
                                    "解析 .ics 失败：${err.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }
            }

            HyperEnhancedRoot(
                env = env,
                lsposedFramework = lsposedFramework,
                prefs = prefs,
                reminderConfig = reminderConfig,
                pendingSchedule = pendingSchedule,
                importing = importing,
                lastReport = lastReport,
                onPickIcsFile = {
                    filePicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                },
                onRefreshEnv = {
                    scope.launch { env = repo.probeEnvironment(lsposedActive) }
                },
                onGrantPermissionsRoot = {
                    scope.launch {
                        val ok = repo.grantAllPermissionsViaRoot()
                        if (ok) {
                            Toast.makeText(
                                this@MainActivity,
                                "已通过 KernelSU 补齐日历 / 通知 / 精准闹钟权限",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            requestMissingStandardPermissions()
                        }
                        env = repo.probeEnvironment(lsposedActive)
                    }
                },
                onUpdatePrefs = { updated ->
                    val enablingReminder = !prefs.enableModuleReminder && updated.enableModuleReminder
                    prefs = updated
                    repo.savePreferences(updated)
                    reminderConfig = repo.loadReminderConfig()
                    if (enablingReminder) {
                        ensurePermissionsThen(needCalendar = false, needNotifications = true) {}
                    }
                },
                onSendTestReminder = {
                    ensurePermissionsThen(needCalendar = false, needNotifications = true) {
                        repo.sendTestReminder()
                        Toast.makeText(this@MainActivity, "已发送测试课前提醒通知", Toast.LENGTH_SHORT).show()
                    }
                },
                onClearReminders = {
                    reminderConfig = repo.clearReminders()
                    Toast.makeText(this@MainActivity, "已清空提醒排程", Toast.LENGTH_SHORT).show()
                },
                onClosePreview = {
                    pendingSchedule = null
                    reminderConfig = repo.loadReminderConfig()
                },
                onConfirmImport = { toCalendar, toXiaoAi, enableReminder, leadMinutes, dedupMode ->
                    val schedule = pendingSchedule ?: return@HyperEnhancedRoot
                    ensurePermissionsThen(
                        needCalendar = toCalendar,
                        needNotifications = enableReminder
                    ) {
                        importing = true
                        scope.launch {
                            val report = repo.executeImport(
                                schedule = schedule,
                                toCalendar = toCalendar,
                                toXiaoAi = toXiaoAi,
                                enableReminder = enableReminder,
                                leadMinutes = leadMinutes,
                                dedupMode = dedupMode
                            )
                            lastReport = report
                            reminderConfig = repo.loadReminderConfig()
                            importing = false
                            Toast.makeText(this@MainActivity, "导入流程已完成", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }
    }
}
