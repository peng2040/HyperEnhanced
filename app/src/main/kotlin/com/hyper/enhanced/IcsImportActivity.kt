package com.hyper.enhanced

import android.Manifest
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.contract.BridgeRoute
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CombinedImportSummary
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.HyperAppTheme
import com.hyper.enhanced.design.HyperFeedbackPillOverlay
import com.hyper.enhanced.design.NativePickerSheetFrame
import com.hyper.enhanced.design.disableSystemBarContrastEnforced
import com.hyper.enhanced.design.resolveFeedbackTimeoutMillis
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ui.shell.model.toDesignThemeConfig
import com.hyper.enhanced.ui.shell.sheets.CalendarExportBottomSheet
import com.hyper.enhanced.ui.shell.sheets.CalendarPresetsBottomSheet
import com.hyper.enhanced.ui.shell.sheets.ClassAlarmControlBottomSheet
import com.hyper.enhanced.ui.shell.sheets.IcsImportBottomSheet
import com.hyper.enhanced.ui.shell.sheets.IcsSchedulePreviewSummary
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
        AppCompositionRoot.init(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            var prefs by remember(intentNonce) { mutableStateOf(AppCompositionRoot.prefsDataSource.load()) }

            val bridgeMode = activeBridgeMode
            var selectedUriString by rememberSaveable(intentNonce) {
                mutableStateOf(activeIncomingUri?.toString())
            }
            var parseRequestId by rememberSaveable(intentNonce) { mutableIntStateOf(0) }
            var schedule by remember(intentNonce) { mutableStateOf<CourseScheduleModel?>(null) }
            var parseError by remember(intentNonce) { mutableStateOf<String?>(null) }
            var importing by remember(intentNonce) { mutableStateOf(false) }
            var report by remember(intentNonce) { mutableStateOf<CombinedImportSummary?>(null) }

            var collections by remember(intentNonce) { mutableStateOf<List<CalendarCollectionItem>>(emptyList()) }
            var readableCalendars by remember(intentNonce) { mutableStateOf<List<CalendarAccountItem>>(emptyList()) }
            var smartAlarmConfig by remember(intentNonce) { mutableStateOf(AppCompositionRoot.loadSmartAlarmConfig()) }
            var smartAlarmPreview by remember(intentNonce) { mutableStateOf<SmartAlarmSyncSummary?>(null) }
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
                    val rootOk = AppCompositionRoot.hostConfigOrchestrator.grantAllPermissionsViaRoot()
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
                                AppCompositionRoot.exportCalendarToUri(targetId, targetName, outputUri)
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

            LaunchedEffect(bridgeMode, intentNonce) {
                prefs = AppCompositionRoot.prefsDataSource.load()
                when (bridgeMode) {
                    BridgeRoute.MODE_CALENDAR_IMPORT, BridgeRoute.MODE_XIAOAI_IMPORT -> {
                        if (selectedUriString == null && !pickerLaunched) {
                            pickerLaunched = true
                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                        }
                    }
                    BridgeRoute.MODE_CALENDAR_PRESETS -> {
                        ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                            scope.launch { collections = AppCompositionRoot.listManagedCollections() }
                        }
                    }
                    BridgeRoute.MODE_CALENDAR_EXPORT -> {
                        ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                            scope.launch { readableCalendars = AppCompositionRoot.listAllReadableCalendars() }
                        }
                    }
                    BridgeRoute.MODE_CLASS_ALARM_CONTROL -> {
                        smartAlarmConfig = AppCompositionRoot.loadSmartAlarmConfig()
                    }
                    else -> {
                        if (selectedUriString == null && !pickerLaunched) {
                            pickerLaunched = true
                            openIcsPicker.launch(arrayOf("text/calendar", "application/octet-stream", "*/*"))
                        }
                    }
                }
            }

            LaunchedEffect(bridgeMode, intentNonce, smartAlarmConfig) {
                if (bridgeMode == BridgeRoute.MODE_CLASS_ALARM_CONTROL) {
                    smartAlarmPreview = AppCompositionRoot.previewSmartAlarms(smartAlarmConfig)
                }
            }

            LaunchedEffect(selectedUriString, parseRequestId, intentNonce) {
                val uriStr = selectedUriString ?: return@LaunchedEffect
                val uri = Uri.parse(uriStr)
                AppCompositionRoot.parseIcsUri(uri)
                    .onSuccess {
                        schedule = it
                        parseError = null
                    }
                    .onFailure {
                        schedule = null
                        parseError = it.message ?: "无法解析 .ics 文件"
                    }
            }

            val designConfig = remember(prefs) { prefs.toDesignThemeConfig() }

            HyperAppTheme(config = designConfig) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (bridgeMode) {
                        BridgeRoute.MODE_CALENDAR_PRESETS -> {
                            CalendarPresetsBottomSheet(
                                collections = collections,
                                busyKey = busyKey,
                                statusMessage = sheetStatus,
                                onImportPreset = { preset ->
                                    if (isBusy) return@CalendarPresetsBottomSheet
                                    ensurePermissionsThen(needCalendar = true, needNotifications = false) {
                                        if (isBusy) return@ensurePermissionsThen
                                        busyKey = preset.key
                                        scope.launch {
                                            try {
                                                val (res, note) = withContext(Dispatchers.IO) {
                                                    AppCompositionRoot.importBuiltInPreset(preset)
                                                }
                                                collections = AppCompositionRoot.listManagedCollections()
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
                                                    AppCompositionRoot.importOnlineSubscription(url, customName, colorInt)
                                                }
                                                res.onSuccess { imp ->
                                                    collections = AppCompositionRoot.listManagedCollections()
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
                                                    AppCompositionRoot.deleteManagedCollection(col.calendarId)
                                                }
                                                collections = AppCompositionRoot.listManagedCollections()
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

                        BridgeRoute.MODE_CALENDAR_EXPORT -> {
                            CalendarExportBottomSheet(
                                calendars = readableCalendars,
                                exporting = busyKey == "export",
                                statusMessage = sheetStatus,
                                onSelectCalendar = { cal ->
                                    if (isBusy) return@CalendarExportBottomSheet
                                    pendingExportCalId = cal.id
                                    pendingExportCalName = cal.displayName
                                    val safeName = cal.displayName
                                        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                                        .ifBlank { "calendar" }
                                    createExportDoc.launch("$safeName.ics")
                                },
                                onDismiss = { if (!isBusy) finish() }
                            )
                        }

                        BridgeRoute.MODE_CLASS_ALARM_CONTROL -> {
                            ClassAlarmControlBottomSheet(
                                config = smartAlarmConfig,
                                preview = smartAlarmPreview,
                                syncing = busyKey == "smart_alarm",
                                statusMessage = sheetStatus,
                                onConfigChange = { updated ->
                                    smartAlarmConfig = updated
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            AppCompositionRoot.saveSmartAlarmConfig(updated)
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
                                                    AppCompositionRoot.saveSmartAlarmConfig(smartAlarmConfig)
                                                    AppCompositionRoot.syncSmartAlarms(forceManual = true)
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
                                                AppCompositionRoot.disableAllSmartAlarms()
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
                                    val summary = remember(parsed) {
                                        IcsSchedulePreviewSummary(
                                            name = parsed.name,
                                            courseCount = parsed.courses.size,
                                            rawEventCount = parsed.rawEvents.size,
                                            semesterStartDate = parsed.semesterStartDate,
                                            sectionCount = parsed.sectionSlots.size
                                        )
                                    }
                                    IcsImportBottomSheet(
                                        mode = bridgeMode,
                                        schedule = summary,
                                        initialEnableReminder = prefs.enableModuleReminder,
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
                                                            AppCompositionRoot.executeImport(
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
                                                        if (bridgeMode == BridgeRoute.MODE_XIAOAI_IMPORT && xaOk == true) {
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
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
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
                        modifier = Modifier.align(Alignment.BottomCenter)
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
        val requestedMode = intent?.getStringExtra(BridgeRoute.EXTRA_MODE) ?: MODE_CHOOSER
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

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: intent.data
            }
            else -> intent.data
        }
    }

    companion object {
        const val EXTRA_BRIDGE_MODE = BridgeRoute.EXTRA_MODE
        const val MODE_CHOOSER = "chooser"
        const val MODE_CALENDAR_IMPORT = BridgeRoute.MODE_CALENDAR_IMPORT
        const val MODE_CALENDAR_PRESETS = BridgeRoute.MODE_CALENDAR_PRESETS
        const val MODE_CALENDAR_EXPORT = BridgeRoute.MODE_CALENDAR_EXPORT
        const val MODE_XIAOAI_IMPORT = BridgeRoute.MODE_XIAOAI_IMPORT
        const val MODE_CLASS_ALARM_CONTROL = BridgeRoute.MODE_CLASS_ALARM_CONTROL

        private val TRUSTED_BRIDGE_CALLERS = setOf(
            "com.android.calendar",
            "com.miui.voiceassist",
            "com.android.deskclock",
            "com.hyper.enhanced",
            "io.github.peng2040.hyperenhanced",
            "com.android.systemui",
            "android"
        )
    }
}
