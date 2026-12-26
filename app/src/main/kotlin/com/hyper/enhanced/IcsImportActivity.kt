package com.hyper.enhanced

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.hyper.enhanced.ui.FeedbackBannerMessage
import com.hyper.enhanced.ui.HyperAppTheme
import com.hyper.enhanced.ui.HyperFeedbackPillOverlay
import com.hyper.enhanced.ui.IcsImportBottomSheet
import com.hyper.enhanced.ui.NativePickerSheetFrame
import com.hyper.enhanced.ui.disableSystemBarContrastEnforced
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

class IcsImportActivity : ComponentActivity() {

    private var activeBridgeMode by mutableStateOf(MODE_CHOOSER)
    private var activeIncomingUri by mutableStateOf<Uri?>(null)
    private var intentNonce by mutableIntStateOf(0)
    @Volatile
    private var isActivityBusy: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.disableSystemBarContrastEnforced()

        if (!applyIncomingIntent(intent)) {
            finish()
            return
        }
        val repo = HyperEnhancedRepository(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            var prefs by remember(intentNonce) { mutableStateOf(repo.loadPreferences()) }

            val bridgeMode = activeBridgeMode
            var selectedUriString by rememberSaveable(intentNonce) {
                mutableStateOf(activeIncomingUri?.toString())
            }
            var parseRequestId by rememberSaveable(intentNonce) { mutableIntStateOf(0) }
            var schedule by remember(intentNonce) { mutableStateOf<CourseScheduleModel?>(null) }
            var parseError by remember(intentNonce) { mutableStateOf<String?>(null) }
            var importing by remember(intentNonce) { mutableStateOf(false) }
            var report by remember(intentNonce) { mutableStateOf<CombinedImportReport?>(null) }

            var collections by remember(intentNonce) { mutableStateOf<List<CalendarCollectionInfo>>(emptyList()) }
            var readableCalendars by remember(intentNonce) { mutableStateOf<List<CalendarAccountInfo>>(emptyList()) }
            var smartAlarmConfig by remember(intentNonce) { mutableStateOf(repo.loadSmartAlarmConfig()) }
            var smartAlarmPreview by remember(intentNonce) { mutableStateOf<SmartAlarmSyncResult?>(null) }
            var busyKey by remember(intentNonce) { mutableStateOf<String?>(null) }
            var sheetStatus by remember(intentNonce) { mutableStateOf<String?>(null) }
            var pendingExportCalId by rememberSaveable { mutableLongStateOf(-1L) }
            var pendingExportCalName by rememberSaveable { mutableStateOf("") }
            var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
            var feedback by remember { mutableStateOf<FeedbackBannerMessage?>(null) }
            val isBusy = importing || busyKey != null
            var pickerLaunched by rememberSaveable(intentNonce) { mutableStateOf(false) }

            SideEffect {
                isActivityBusy = isBusy
            }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedback = FeedbackBannerMessage(text = message, isError = isError)
            }

            LaunchedEffect(feedback?.id) {
                val current = feedback ?: return@LaunchedEffect
                delay(2400L)
                if (feedback?.id == current.id) {
                    feedback = null
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val action = pendingActionAfterPermission
                pendingActionAfterPermission = null
                if (results.isNotEmpty() && results.values.all { it }) {
                    action?.invoke()
                } else {
                    sheetStatus = "已拒绝所需系统权限，操作未执行"
                    showFeedback("需要授予日历或通知权限才能继续", isError = true)
                }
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
                if (pendingActionAfterPermission != null) return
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
                    schedule = null
                    parseError = null
                    report = null
                    selectedUriString = uri.toString()
                    parseRequestId++
                } else if (schedule == null) {
                    finish()
                }
            }

            val createExportDoc = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/calendar")
            ) { outputUri ->
                val targetId = pendingExportCalId
                val targetName = pendingExportCalName
                pendingExportCalId = -1L
                pendingExportCalName = ""
                if (outputUri != null && targetId > 0L) {
                    busyKey = "export"
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                repo.exportCalendarToUri(targetId, targetName, outputUri)
                            }
                            result
                                .onSuccess { count ->
                                    sheetStatus = "已导出「$targetName」（共 $count 条日程）"
                                    showFeedback("导出成功（$count 条日程）")
                                }
                                .onFailure { err ->
                                    sheetStatus = "导出失败：${err.message}"
                                }
                        } finally {
                            busyKey = null
                        }
                    }
                }
            }

            // Trigger initial native SAF picker or data load per bridge mode
            LaunchedEffect(bridgeMode, intentNonce) {
                prefs = repo.loadPreferences()
                when (bridgeMode) {
                    MODE_CALENDAR_IMPORT, MODE_XIAOAI_IMPORT -> {
                        if (selectedUriString == null && !pickerLaunched) {
                            pickerLaunched = true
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
                    }
                    else -> {
                        if (selectedUriString == null && !pickerLaunched) {
                            pickerLaunched = true
                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                        }
                    }
                }
            }

            // Automatically cancel stale preview requests when user adjusts switches/steppers rapidly
            LaunchedEffect(bridgeMode, intentNonce, smartAlarmConfig) {
                if (bridgeMode == MODE_CLASS_ALARM_CONTROL) {
                    smartAlarmPreview = repo.previewSmartAlarms(smartAlarmConfig)
                }
            }

            LaunchedEffect(selectedUriString, parseRequestId, intentNonce) {
                val uriStr = selectedUriString ?: return@LaunchedEffect
                val uri = Uri.parse(uriStr)
                repo.parseUri(uri)
                    .onSuccess {
                        schedule = it
                        parseError = null
                    }
                    .onFailure {
                        schedule = null
                        parseError = it.message ?: "无法解析 .ics 文件"
                    }
            }

            HyperAppTheme(prefs = prefs) {
                Box(modifier = Modifier.fillMaxSize()) {
                when (bridgeMode) {
                    MODE_CALENDAR_PRESETS -> {
                        CalendarPresetsBottomSheet(
                            collections = collections,
                            busyKey = busyKey,
                            statusMessage = sheetStatus,
                            onImportPreset = { spec ->
                                if (isBusy) return@CalendarPresetsBottomSheet
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    if (isBusy) return@ensurePermissionsThen
                                    busyKey = spec.key
                                    scope.launch {
                                        try {
                                            val (res, note) = withContext(Dispatchers.IO) {
                                                repo.importBuiltInPreset(spec)
                                            }
                                            collections = repo.listManagedCollections()
                                            sheetStatus = if (res.success) {
                                                "$note（共写入 ${res.insertedCount} 条日程）"
                                            } else {
                                                res.errorMessage ?: "预设导入失败"
                                            }
                                        } finally {
                                            busyKey = null
                                        }
                                    }
                                }
                            },
                            onImportOnlineUrl = { url, customName, colorInt ->
                                if (isBusy) return@CalendarPresetsBottomSheet
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    if (isBusy) return@ensurePermissionsThen
                                    busyKey = "online_sub"
                                    scope.launch {
                                        try {
                                            val res = withContext(Dispatchers.IO) {
                                                repo.importOnlineSubscription(url, customName, colorInt)
                                            }
                                            res.onSuccess { imp ->
                                                collections = repo.listManagedCollections()
                                                sheetStatus = if (imp.success) {
                                                    "已订阅「${imp.calendarDisplayName}」（${imp.insertedCount} 条日程）"
                                                } else imp.errorMessage
                                            }.onFailure { err ->
                                                sheetStatus = "拉取失败：${err.message}"
                                            }
                                        } finally {
                                            busyKey = null
                                        }
                                    }
                                }
                            },
                            onDeleteCollection = { col ->
                                if (isBusy) return@CalendarPresetsBottomSheet
                                ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                    if (isBusy) return@ensurePermissionsThen
                                    busyKey = "del_${col.calendarId}"
                                    scope.launch {
                                        try {
                                            val ok = withContext(Dispatchers.IO) {
                                                repo.deleteManagedCollection(col.calendarId)
                                            }
                                            collections = repo.listManagedCollections()
                                            sheetStatus = if (ok) "已彻底删除合订集「${col.displayName}」" else "删除失败"
                                        } finally {
                                            busyKey = null
                                        }
                                    }
                                }
                            },
                            onDismiss = { if (!isBusy) finish() }
                        )
                    }

                    MODE_CALENDAR_EXPORT -> {
                        CalendarExportBottomSheet(
                            calendars = readableCalendars,
                            exporting = busyKey == "export",
                            statusMessage = sheetStatus,
                            onSelectCalendar = { cal ->
                                if (isBusy) return@CalendarExportBottomSheet
                                pendingExportCalId = cal.id
                                pendingExportCalName = cal.displayName
                                val safeName = cal.displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "calendar" }
                                createExportDoc.launch("$safeName.ics")
                            },
                            onDismiss = { if (!isBusy) finish() }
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
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        repo.saveSmartAlarmConfig(updated)
                                    }
                                }
                            },
                            onSyncNow = {
                                if (isBusy) return@ClassAlarmControlBottomSheet
                                ensurePermissionsThen(
                                    needCalendar = false,
                                    needNotifications = smartAlarmConfig.countdownEnabled
                                ) {
                                    if (isBusy) return@ensurePermissionsThen
                                    busyKey = "smart_alarm"
                                    scope.launch {
                                        try {
                                            val res = withContext(Dispatchers.IO) {
                                                repo.saveSmartAlarmConfig(smartAlarmConfig)
                                                repo.syncSmartAlarms(forceManual = true)
                                            }
                                            smartAlarmConfig = res.config
                                            smartAlarmPreview = res
                                            sheetStatus = if (res.success) {
                                                "已生效：${res.summaryMessage}"
                                            } else {
                                                res.errorMessage ?: "同步失败"
                                            }
                                        } finally {
                                            busyKey = null
                                        }
                                    }
                                }
                            },
                            onDisableAll = {
                                if (isBusy) return@ClassAlarmControlBottomSheet
                                busyKey = "smart_alarm"
                                scope.launch {
                                    try {
                                        val res = withContext(Dispatchers.IO) {
                                            repo.disableAllSmartAlarms()
                                        }
                                        smartAlarmConfig = res.config
                                        smartAlarmPreview = res
                                        sheetStatus = if (res.success) {
                                            "已关闭全部课表闹钟与实时上课倒计时"
                                        } else {
                                            res.errorMessage ?: "关闭失败"
                                        }
                                    } finally {
                                        busyKey = null
                                    }
                                }
                            },
                            onDismiss = { if (!isBusy) finish() }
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
                                    onDismiss = { if (!isBusy) finish() },
                                    onRepickFile = {
                                        if (!isBusy) {
                                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                                        }
                                    },
                                    onConfirm = { customName, toCal, toXiaoAi, enableRem, colorInt ->
                                        if (isBusy) return@IcsImportBottomSheet
                                        ensurePermissionsThen(
                                            needCalendar = toCal,
                                            needNotifications = enableRem
                                        ) {
                                            if (isBusy) return@ensurePermissionsThen
                                            importing = true
                                            scope.launch {
                                                try {
                                                    val renamed = parsed.copy(name = customName)
                                                    val res = withContext(Dispatchers.IO) {
                                                        repo.executeImport(
                                                            schedule = renamed,
                                                            toCalendar = toCal,
                                                            toXiaoAi = toXiaoAi,
                                                            enableReminder = enableRem,
                                                            leadMinutes = prefs.leadMinutes,
                                                            dedupMode = prefs.dedupMode,
                                                            collectionColor = colorInt,
                                                            targetExistingXiaoAiTable = false
                                                        )
                                                    }
                                                    report = res
                                                    val calOk = res.calendarResult?.success
                                                    val xaOk = res.xiaoAiResult?.success
                                                    val results = listOfNotNull(calOk, xaOk)
                                                    if (bridgeMode == MODE_XIAOAI_IMPORT && xaOk == true) {
                                                        showFeedback("已写入「$customName」，正在返回小爱课程表自动同步")
                                                        delay(1100L)
                                                        finish()
                                                    } else if (results.isNotEmpty() && results.all { it }) {
                                                        showFeedback("导入已完成")
                                                    } else if (results.any { it }) {
                                                        showFeedback("部分导入失败，请查看详情", isError = true)
                                                    } else {
                                                        showFeedback("导入失败，请查看原因后重试", isError = true)
                                                    }
                                                } finally {
                                                    importing = false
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
                            selectedUriString != null -> {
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
                HyperFeedbackPillOverlay(
                    feedbackBanner = feedback,
                    onDismiss = { feedback = null },
                    bottomOffset = 80.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (isActivityBusy) return
        if (applyIncomingIntent(intent)) {
            setIntent(intent)
        }
    }

    private fun applyIncomingIntent(intent: Intent?): Boolean {
        val action = intent?.action
        val isExternalFileIntent = action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND
        if (isExternalFileIntent) {
            activeBridgeMode = MODE_CHOOSER
            activeIncomingUri = extractIncomingUri(intent)
            intentNonce++
            return true
        }
        val requestedMode = intent?.getStringExtra(EXTRA_BRIDGE_MODE) ?: MODE_CHOOSER
        if (requestedMode != MODE_CHOOSER) {
            val caller = launchedFromPackage ?: callingPackage ?: referrer?.host
            if (caller == null || caller !in TRUSTED_BRIDGE_CALLERS) {
                return false
            }
        }
        activeBridgeMode = requestedMode
        activeIncomingUri = extractIncomingUri(intent)
        intentNonce++
        return true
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

        private val TRUSTED_BRIDGE_CALLERS = setOf(
            "com.android.calendar",
            "com.miui.voiceassist",
            "com.android.deskclock",
            "com.hyper.enhanced",
            "com.android.systemui",
            "android"
        )
    }
}
