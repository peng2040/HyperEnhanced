package com.hyper.enhanced

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.calendar.CalendarAccountInfo
import com.hyper.enhanced.calendar.CalendarCollectionInfo
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.reminder.SmartAlarmSyncResult
import com.hyper.enhanced.ui.CalendarExportBottomSheet
import com.hyper.enhanced.ui.CalendarPresetsBottomSheet
import com.hyper.enhanced.ui.ClassAlarmControlBottomSheet
import com.hyper.enhanced.ui.IcsImportBottomSheet
import com.hyper.enhanced.ui.NativePickerSheetFrame
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class IcsImportActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false

        val incomingUri = extractIncomingUri(intent)
        val bridgeMode = intent?.getStringExtra(EXTRA_BRIDGE_MODE) ?: MODE_CHOOSER
        val repo = HyperEnhancedRepository(applicationContext)

        setContent {
            val themeController = remember { ThemeController(ColorSchemeMode.MonetSystem) }
            val scope = rememberCoroutineScope()
            val prefs = remember { repo.loadPreferences() }

            var selectedUri by remember { mutableStateOf(incomingUri) }
            var schedule by remember { mutableStateOf<CourseScheduleModel?>(null) }
            var parseError by remember { mutableStateOf<String?>(null) }
            var importing by remember { mutableStateOf(false) }
            var report by remember { mutableStateOf<CombinedImportReport?>(null) }

            var collections by remember { mutableStateOf<List<CalendarCollectionInfo>>(emptyList()) }
            var readableCalendars by remember { mutableStateOf<List<CalendarAccountInfo>>(emptyList()) }
            var smartAlarmConfig by remember { mutableStateOf(repo.loadSmartAlarmConfig()) }
            var smartAlarmPreview by remember { mutableStateOf<SmartAlarmSyncResult?>(null) }
            var busyKey by remember { mutableStateOf<String?>(null) }
            var sheetStatus by remember { mutableStateOf<String?>(null) }
            var pendingExportTarget by remember { mutableStateOf<CalendarAccountInfo?>(null) }
            var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                val action = pendingActionAfterPermission
                pendingActionAfterPermission = null
                action?.invoke()
            }

            fun ensurePermissionsThen(
                needCalendar: Boolean,
                needNotifications: Boolean,
                onReady: () -> Unit
            ) {
                val needed = buildList {
                    if (needCalendar) {
                        add(Manifest.permission.READ_CALENDAR)
                        add(Manifest.permission.WRITE_CALENDAR)
                    }
                    if (needNotifications) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (needed.isEmpty()) {
                    onReady()
                    return
                }
                scope.launch {
                    val rootOk = repo.grantAllPermissionsViaRoot()
                    if (rootOk) {
                        onReady()
                    } else {
                        pendingActionAfterPermission = onReady
                        permissionLauncher.launch(needed.toTypedArray())
                    }
                }
            }

            val openIcsPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    selectedUri = uri
                    parseError = null
                    report = null
                } else if (schedule == null) {
                    finish()
                }
            }

            val createExportDoc = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/calendar")
            ) { outputUri ->
                val target = pendingExportTarget
                pendingExportTarget = null
                if (outputUri != null && target != null) {
                    busyKey = "export"
                    scope.launch {
                        repo.exportCalendarToUri(target.id, target.displayName, outputUri)
                            .onSuccess { count ->
                                sheetStatus = "已导出「${target.displayName}」（共 $count 条日程）"
                                Toast.makeText(this@IcsImportActivity, "导出成功（$count 条日程）", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { err ->
                                sheetStatus = "导出失败：${err.message}"
                            }
                        busyKey = null
                    }
                }
            }

            // Trigger initial native SAF picker or data load per bridge mode
            LaunchedEffect(bridgeMode) {
                when (bridgeMode) {
                    MODE_CALENDAR_IMPORT, MODE_XIAOAI_IMPORT -> {
                        if (selectedUri == null) {
                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                        }
                    }
                    MODE_CALENDAR_PRESETS -> {
                        ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                            scope.launch { collections = repo.listManagedCollections() }
                        }
                    }
                    MODE_CALENDAR_EXPORT -> {
                        ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                            scope.launch { readableCalendars = repo.listAllReadableCalendars() }
                        }
                    }
                    MODE_CLASS_ALARM_CONTROL -> {
                        smartAlarmConfig = repo.loadSmartAlarmConfig()
                        smartAlarmPreview = repo.previewSmartAlarms(smartAlarmConfig)
                    }
                    else -> {
                        if (selectedUri == null) {
                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                        }
                    }
                }
            }

            LaunchedEffect(selectedUri) {
                val uri = selectedUri ?: return@LaunchedEffect
                repo.parseUri(uri)
                    .onSuccess { schedule = it }
                    .onFailure { parseError = it.message ?: "无法解析 .ics 文件" }
            }

            MiuixTheme(controller = themeController) {
                when (bridgeMode) {
                    MODE_CALENDAR_PRESETS -> {
                        CalendarPresetsBottomSheet(
                            collections = collections,
                            busyKey = busyKey,
                            statusMessage = sheetStatus,
                            onImportPreset = { spec ->
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    busyKey = spec.key
                                    scope.launch {
                                        val (res, note) = repo.importBuiltInPreset(spec)
                                        collections = repo.listManagedCollections()
                                        sheetStatus = if (res.success) {
                                            "$note（共写入 ${res.insertedCount} 条日程）"
                                        } else {
                                            res.errorMessage ?: "预设导入失败"
                                        }
                                        busyKey = null
                                    }
                                }
                            },
                            onImportOnlineUrl = { url, customName, colorInt ->
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    busyKey = "online_sub"
                                    scope.launch {
                                        repo.importOnlineSubscription(url, customName, colorInt)
                                            .onSuccess { res ->
                                                collections = repo.listManagedCollections()
                                                sheetStatus = if (res.success) {
                                                    "已订阅「${res.calendarDisplayName}」（${res.insertedCount} 条日程）"
                                                } else res.errorMessage
                                            }
                                            .onFailure { err ->
                                                sheetStatus = "拉取失败：${err.message}"
                                            }
                                        busyKey = null
                                    }
                                }
                            },
                            onDeleteCollection = { col ->
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    busyKey = "del_${col.calendarId}"
                                    scope.launch {
                                        val ok = repo.deleteManagedCollection(col.calendarId)
                                        collections = repo.listManagedCollections()
                                        sheetStatus = if (ok) "已彻底删除合订集「${col.displayName}」" else "删除失败"
                                        busyKey = null
                                    }
                                }
                            },
                            onDismiss = { finish() }
                        )
                    }

                    MODE_CALENDAR_EXPORT -> {
                        CalendarExportBottomSheet(
                            calendars = readableCalendars,
                            exporting = busyKey == "export",
                            statusMessage = sheetStatus,
                            onSelectCalendar = { cal ->
                                pendingExportTarget = cal
                                val safeName = cal.displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "calendar" }
                                createExportDoc.launch("$safeName.ics")
                            },
                            onDismiss = { finish() }
                        )
                    }

                    MODE_CLASS_ALARM_CONTROL -> {
                        ClassAlarmControlBottomSheet(
                            config = smartAlarmConfig,
                            preview = smartAlarmPreview,
                            syncing = busyKey == "smart_alarm",
                            statusMessage = sheetStatus,
                            onConfigChange = { updated ->
                                smartAlarmConfig = updated
                                repo.saveSmartAlarmConfig(updated)
                                scope.launch {
                                    smartAlarmPreview = repo.previewSmartAlarms(updated)
                                }
                            },
                            onSyncNow = {
                                ensurePermissionsThen(
                                    needCalendar = false,
                                    needNotifications = smartAlarmConfig.countdownEnabled
                                ) {
                                    busyKey = "smart_alarm"
                                    scope.launch {
                                        repo.saveSmartAlarmConfig(smartAlarmConfig)
                                        val res = repo.syncSmartAlarms(forceManual = true)
                                        smartAlarmConfig = res.config
                                        smartAlarmPreview = res
                                        sheetStatus = if (res.success) {
                                            "已生效：${res.summaryMessage}"
                                        } else {
                                            res.errorMessage ?: "同步失败"
                                        }
                                        busyKey = null
                                    }
                                }
                            },
                            onDisableAll = {
                                busyKey = "smart_alarm"
                                scope.launch {
                                    val res = repo.disableAllSmartAlarms()
                                    smartAlarmConfig = res.config
                                    smartAlarmPreview = res
                                    sheetStatus = if (res.success) {
                                        "已关闭全部课表闹钟与实时上课倒计时"
                                    } else {
                                        res.errorMessage ?: "关闭失败"
                                    }
                                    busyKey = null
                                }
                            },
                            onDismiss = { finish() }
                        )
                    }

                    else -> {
                        val parsed = schedule
                        when {
                            parsed != null -> {
                                IcsImportBottomSheet(
                                    mode = bridgeMode,
                                    schedule = parsed,
                                    initialPrefs = prefs,
                                    importing = importing,
                                    report = report,
                                    onDismiss = { finish() },
                                    onRepickFile = {
                                        openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                                    },
                                    onConfirm = { customName, toCal, toXiaoAi, enableRem, colorInt, targetExistingXiaoAi ->
                                        ensurePermissionsThen(
                                            needCalendar = toCal,
                                            needNotifications = enableRem
                                        ) {
                                            importing = true
                                            scope.launch {
                                                val renamed = parsed.copy(name = customName)
                                                val res = repo.executeImport(
                                                    schedule = renamed,
                                                    toCalendar = toCal,
                                                    toXiaoAi = toXiaoAi,
                                                    enableReminder = enableRem,
                                                    leadMinutes = prefs.leadMinutes,
                                                    dedupMode = prefs.dedupMode,
                                                    collectionColor = colorInt,
                                                    targetExistingXiaoAiTable = targetExistingXiaoAi
                                                )
                                                report = res
                                                importing = false
                                                if (bridgeMode == MODE_XIAOAI_IMPORT && res.xiaoAiResult?.success == true) {
                                                    Toast.makeText(
                                                        this@IcsImportActivity,
                                                        "已写入「$customName」，正在返回小爱课程表自动同步",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    finish()
                                                } else {
                                                    Toast.makeText(this@IcsImportActivity, "导入已完成", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            parseError != null -> {
                                NativePickerSheetFrame(
                                    title = "解析 .ics 失败",
                                    subtitle = parseError,
                                    onDismiss = { finish() }
                                ) {
                                    TextButton(
                                        text = "重新选择文件",
                                        onClick = {
                                            parseError = null
                                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            selectedUri != null -> {
                                NativePickerSheetFrame(
                                    title = "正在解析 .ics 文件...",
                                    onDismiss = { finish() }
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 12.dp)) {
                                        Text(
                                            text = "正在读取课程、作息与日程事件...",
                                            style = MiuixTheme.textStyles.body2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.data
            }
            else -> intent.data
        }
    }

    companion object {
        const val EXTRA_BRIDGE_MODE = "he_bridge_mode"
        const val MODE_CHOOSER = "chooser"
        const val MODE_CALENDAR_IMPORT = "calendar_import"
        const val MODE_CALENDAR_PRESETS = "calendar_presets"
        const val MODE_CALENDAR_EXPORT = "calendar_export"
        const val MODE_XIAOAI_IMPORT = "xiaoai_import"
        const val MODE_CLASS_ALARM_CONTROL = "class_alarm_control"
    }
}
