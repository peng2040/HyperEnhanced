package com.hyper.enhanced.ui.preview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.resolveFeedbackTimeoutMillis
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CalendarImportSummary
import com.hyper.enhanced.data.api.CombinedImportSummary
import com.hyper.enhanced.data.api.DiagnosticsExportFormat
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HmaOssBackupEntry
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssPresetCache
import com.hyper.enhanced.data.api.HmaOssScopeEntry
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.data.api.HmaOssTemplate
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.PifBackupEntry
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.PixelBetaCandidate
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SmartAlarmConfigModel
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.data.api.XiaoAiImportSummary
import com.hyper.enhanced.data.template.TemplateDataStore
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.HyperAppTheme
import com.hyper.enhanced.design.disableSystemBarContrastEnforced
import com.hyper.enhanced.ui.debug.DebugBridgeSheetTarget
import com.hyper.enhanced.ui.debug.DebugFloatingTrigger
import com.hyper.enhanced.ui.debug.HyperDebugDrawer
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.model.toDesignThemeConfig
import com.hyper.enhanced.ui.shell.sheets.CalendarExportBottomSheet
import com.hyper.enhanced.ui.shell.sheets.CalendarPresetsBottomSheet
import com.hyper.enhanced.ui.shell.sheets.ClassAlarmControlBottomSheet
import com.hyper.enhanced.ui.shell.sheets.IcsImportBottomSheet
import com.hyper.enhanced.ui.shell.sheets.IcsSchedulePreviewSummary
import com.hyper.enhanced.ui.shell.shell.HyperEnhancedRoot
import kotlinx.coroutines.delay

/**
 * Pure UI preview shell (`com.hyper.enhanced.ui`).
 * Zero NDK, zero Xposed, zero Root/libsu, zero DexKit, zero `:data:local`.
 * Safe to install side-by-side with the production `com.hyper.enhanced` APK.
 */
class PreviewMainActivity : ComponentActivity() {

    private val store by lazy {
        TemplateDataStore(initialScenario = TemplateDebugScenario.ALL_ACTIVE)
    }

    private val previewBuildInfo = AppBuildInfo(
        versionName = "1.1.0-ui-preview",
        versionCode = 1L,
        buildChannel = "preview",
        isPrivateBuild = false
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.disableSystemBarContrastEnforced()
        super.onCreate(savedInstanceState)

        setContent {
            val prefs by store.preferences.collectAsState()
            val env by store.status.collectAsState()
            val diagnostics by store.diagnostics.collectAsState()
            val schedulePreview by store.schedulePreview.collectAsState()
            val alarmSummary by store.alarmSummary.collectAsState()
            val collections by store.collections.collectAsState()
            val calendarAccounts by store.calendarAccounts.collectAsState()

            var feedbackBanner by remember { mutableStateOf<FeedbackBannerMessage?>(null) }
            var showDebugDrawer by remember { mutableStateOf(false) }
            var hmaOssState by remember {
                mutableStateOf(
                    HmaOssStateView(
                        probed = true,
                        moduleInstalled = true,
                        moduleVersion = "oss-179 (Template)",
                        appInstalled = true,
                        workMode = 1,
                        managerUid = 10318,
                        runtimeDir = "/data/misc/hide_my_applist_preview",
                        configPresent = true,
                        config = HmaOssConfigModel(
                            templates = mapOf(
                                HmaOssConfigModel.DEFAULT_TEMPLATE_NAME to HmaOssTemplate(
                                    isWhitelist = false,
                                    appList = listOf("com.resukisu.resukisu", "com.hyper.enhanced", "bin.mt.plus")
                                )
                            ),
                            scope = mapOf(
                                "com.eg.android.AlipayGphone" to HmaOssScopeEntry(
                                    applyTemplates = listOf(HmaOssConfigModel.DEFAULT_TEMPLATE_NAME)
                                )
                            )
                        ),
                        presets = HmaOssPresetCache(
                            categories = mapOf(
                                "root_apps" to listOf("com.resukisu.resukisu"),
                                "xposed" to listOf("com.hyper.enhanced", "com.lidesheng.hyperlyric"),
                                "sus_apps" to listOf("bin.mt.plus", "bin.mt.termex")
                            )
                        ),
                        backups = listOf(
                            HmaOssBackupEntry("config_20270102_134000.json", 1280L, 1798868400L)
                        )
                    )
                )
            }
            var pifState by remember {
                mutableStateOf(
                    PifStateView(
                        probed = true,
                        filePresent = true,
                        config = PifConfigModel(
                            fingerprint = "google/stallion_beta/stallion:CANARY/ZP11.260918.007/16484274:user/release-keys",
                            manufacturer = "Google",
                            model = "Pixel 10a",
                            securityPatch = "2026-10-05",
                            deviceInitialSdkInt = "35"
                        ),
                        backups = listOf(
                            PifBackupEntry("pif_20270102_135500.prop", 309L, 1798869300L)
                        )
                    )
                )
            }
            var previewFloatingVisible by remember { mutableStateOf(true) }
            var activeBridgeSheet by remember { mutableStateOf<DebugBridgeSheetTarget?>(null) }
            var mockImportReport by remember { mutableStateOf<CombinedImportSummary?>(null) }
            var mockAlarmConfig by remember(alarmSummary) {
                mutableStateOf(alarmSummary?.config ?: SmartAlarmConfigModel())
            }
            var mockSheetStatus by remember { mutableStateOf<String?>(null) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedbackBanner = FeedbackBannerMessage(text = message, isError = isError)
            }

            val accessibilityManager = LocalAccessibilityManager.current
            LaunchedEffect(feedbackBanner?.id) {
                val current = feedbackBanner ?: return@LaunchedEffect
                val baseMs = resolveFeedbackTimeoutMillis(current.text, current.isError)
                val timeoutMs = accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = baseMs,
                    containsIcons = true,
                    containsText = true,
                    containsControls = true
                ) ?: baseMs
                delay(timeoutMs)
                if (feedbackBanner?.id == current.id) {
                    feedbackBanner = null
                }
            }

            val shellActions = remember(store) {
                object : HostShellActions {
                    override fun onRefreshEnv() {
                        store.appendMockLog("INFO", "PreviewShell", "模拟刷新环境状态")
                        showFeedback("已刷新模板环境状态")
                    }

                    override fun onGrantPermissionsRoot() {
                        showFeedback("预览模式：已模拟补齐系统权限（无需真实权限）")
                    }

                    override fun onUpdatePrefs(updated: ModulePreferences) {
                        val old = store.load()
                        if (old.showDebugFloatingButton != updated.showDebugFloatingButton) {
                            previewFloatingVisible = updated.showDebugFloatingButton
                        }
                        store.save(updated, old)
                    }

                    override fun onRestartHostApp(packageName: String, displayName: String) {
                        store.appendMockLog("INFO", "PreviewShell", "模拟强停宿主 $packageName")
                        showFeedback("预览模式：已模拟重启「$displayName」")
                    }

                    override fun onRestartRegularScopes() {
                        store.appendMockLog("INFO", "PreviewShell", "模拟重启常规作用域")
                        showFeedback("预览模式：已模拟重启常规作用域")
                    }

                    override fun onRestartSystemUi() {
                        store.appendMockLog("INFO", "PreviewShell", "模拟重启 SystemUI")
                        showFeedback("预览模式：已模拟重启 SystemUI")
                    }

                    override fun onRebootDevice() {
                        store.appendMockLog("WARN", "PreviewShell", "模拟冷重启设备")
                        showFeedback("预览模式：已拦截冷重启指令")
                    }

                    override fun onExitApp() {
                        finish()
                    }

                    override fun onShowFeedback(message: String, isError: Boolean) {
                        showFeedback(message, isError)
                    }

                    override fun onDismissFeedback() {
                        feedbackBanner = null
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

                    override suspend fun onProbeSuperLyric(): SuperLyricProbeSnapshot = store.probe()

                    override suspend fun onScanMusicApps(): List<MusicAppCandidate> = store.scanLaunchableApps()

                    override suspend fun onScanRegisteredSchemes(): List<RegisteredSchemeItem> = store.scanRegisteredSchemes()

                    override suspend fun onScanFilterableApps(): List<FilterableAppItem> = store.scanFilterableApps()

                    override fun onOpenDebugDrawer() {
                        showDebugDrawer = true
                    }

                    override fun onRefreshDiagnostics() {
                        store.appendMockLog("INFO", "PreviewShell", "模拟刷新完整诊断快照")
                        showFeedback("已刷新模板诊断矩阵与日志")
                    }

                    override fun onCopyText(label: String, text: String) {
                        copyToClipboard(text)
                        showFeedback("已复制：$label")
                    }

                    override fun onClearLogBuffer(reason: String) {
                        store.clearLogsWithAudit(source = "ui_settings", reason = reason)
                        showFeedback("已清空日志缓冲并写入脱敏留痕记录")
                    }

                    override fun onExportDiagnosticsBundle(format: DiagnosticsExportFormat) {
                        val snap = store.diagnostics.value
                        val payload = when (format) {
                            DiagnosticsExportFormat.JSON -> snap.redactedBundleJson.ifBlank { snap.redactedReportText }
                            DiagnosticsExportFormat.MARKDOWN -> snap.redactedBundleMarkdown.ifBlank { snap.redactedReportText }
                        }
                        copyToClipboard(payload)
                        val label = if (format == DiagnosticsExportFormat.JSON) "JSON" else "Markdown"
                        store.appendMockLog("INFO", "DebugAction", "模拟 SAF 导出脱敏诊断包 format=$label")
                        showFeedback("预览模式：已模拟导出 $label 脱敏诊断包并复制至剪贴板")
                    }

                    override suspend fun onFetchHostLogcat(
                        tags: List<String>,
                        maxLines: Int,
                        minLevel: String
                    ): List<LogEntryView> {
                        val existing = store.diagnostics.value.hostLogcatLines
                        val filtered = if (tags.isEmpty()) existing else existing.filter { line ->
                            tags.any { tag -> line.tag.equals(tag, ignoreCase = true) }
                        }
                        return filtered.takeLast(maxLines)
                    }

                    override fun onForceResyncAllHostConfigs() {
                        store.appendMockLog("INFO", "DebugAction", "模拟强制重推全部已安装宿主配置（CE/DE/System）")
                        showFeedback("预览模式：已模拟重推全部宿主配置")
                    }

                    override fun onResetUnitCircuitBreaker(unitId: String) {
                        store.resetUnitCircuitBreaker(unitId)
                        showFeedback("已重置单元「$unitId」熔断状态，重启宿主后恢复")
                    }

                    override fun onClearDexKitCache(targetPackage: String) {
                        store.appendMockLog("INFO", "DebugAction", "模拟清理 DexKit 分桶缓存 target=$targetPackage")
                        showFeedback("预览模式：已清理 DexKit 分桶缓存")
                    }

                    override suspend fun onRunAlarmDryRun(dateIso: String?): AlarmDryRunResultView? {
                        store.appendMockLog("INFO", "DebugAction", "模拟执行课表闹钟 Dry-Run 预演")
                        return store.diagnostics.value.alarmDryRunPreview ?: AlarmDryRunResultView(
                            targetDateIso = dateIso ?: "2026-03-02",
                            morningSummary = "07:20 早课闹钟 · 提前 40 分钟（高等数学 08:00）",
                            noonSummary = "13:35 午休闹钟 · 提前 25 分钟（数据结构 14:00）",
                            countdownSummary = "上课前 30 分钟展示实时倒计时（只读预演）"
                        )
                    }

                    override fun onRefreshHmaOss() {
                        showFeedback("预览模式：已刷新 HMA-OSS 模板状态")
                    }

                    override fun onSaveHmaOssConfig(config: HmaOssConfigModel) {
                        hmaOssState = hmaOssState.copy(config = config, configPresent = true)
                        showFeedback("预览模式：已更新内存 HMA-OSS 配置")
                    }

                    override fun onRestoreHmaOssBackup(backupName: String) {
                        showFeedback("预览模式：已模拟恢复备份 $backupName")
                    }

                    override fun onExportHmaOssConfigJson(jsonContent: String) {
                        copyToClipboard(jsonContent)
                        showFeedback("预览模式：已将 HMA-OSS JSON 复制到剪贴板")
                    }

                    override fun onRequestImportHmaOssConfigJson(onLoaded: (String) -> Unit) {
                        showFeedback("预览模式：请使用正式包通过文件选择器导入 JSON")
                    }

                    override fun onRefreshPif() {
                        showFeedback("预览模式：已刷新 PIF 模板状态")
                    }

                    override fun onSavePifConfig(
                        targetPath: String,
                        config: PifConfigModel,
                        format: PifFormat
                    ) {
                        pifState = pifState.copy(targetPath = targetPath, format = format, config = config, filePresent = true)
                        showFeedback("预览模式：已更新内存 PIF 配置")
                    }

                    override fun onRestorePifBackup(targetPath: String, backupName: String) {
                        showFeedback("预览模式：已模拟恢复 PIF 备份 $backupName")
                    }

                    override fun onFetchPixelBetaCandidates() {
                        pifState = pifState.copy(
                            fetchedCandidates = listOf(
                                PixelBetaCandidate(
                                    model = "Pixel 10a (Template)",
                                    device = "stallion",
                                    product = "stallion_beta",
                                    buildId = "ZP11.260918.007",
                                    fingerprint = "google/stallion_beta/stallion:CANARY/ZP11.260918.007/16484274:user/release-keys",
                                    securityPatch = "2026-10-05",
                                    channelLabel = "Android 17 Canary"
                                )
                            )
                        )
                    }

                    override fun onRestartGmsUnstable() {
                        showFeedback("预览模式：已模拟重启 com.google.android.gms.unstable")
                    }

                    override fun onExportPifText(suggestedFileName: String, content: String) {
                        copyToClipboard(content)
                        showFeedback("预览模式：已将 $suggestedFileName 复制到剪贴板")
                    }

                    override fun onRequestImportPifText(onLoaded: (String) -> Unit) {
                        showFeedback("预览模式：请使用正式包通过文件选择器导入 PIF 文件")
                    }
                }
            }

            val designConfig = remember(prefs) { prefs.toDesignThemeConfig() }

            Box(modifier = Modifier.fillMaxSize()) {
                HyperEnhancedRoot(
                    env = env,
                    lsposedFramework = "LSPosed API 102 (Template)",
                    prefs = prefs,
                    buildInfo = previewBuildInfo,
                    actions = shellActions,
                    appIconProvider = null,
                    feedbackBanner = feedbackBanner,
                    diagnostics = diagnostics,
                    hmaOssState = hmaOssState,
                    pifState = pifState
                )

                HyperAppTheme(config = designConfig, applySystemBars = false) {
                    if (previewFloatingVisible && !showDebugDrawer && activeBridgeSheet == null) {
                        DebugFloatingTrigger(
                            label = "调试",
                            onClick = { showDebugDrawer = true },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 16.dp, bottom = 92.dp)
                        )
                    }

                    if (showDebugDrawer) {
                        HyperDebugDrawer(
                            diagnostics = diagnostics,
                            debugController = store,
                            onDismiss = { showDebugDrawer = false },
                            onCopyRedactedReport = { report ->
                                copyToClipboard(report)
                                showFeedback("已复制脱敏诊断报告")
                            },
                            onOpenBridgeSheet = { target ->
                                mockImportReport = null
                                mockSheetStatus = null
                                activeBridgeSheet = target
                            },
                            floatingTriggerVisible = previewFloatingVisible,
                            onToggleFloatingTrigger = { visible ->
                                previewFloatingVisible = visible
                                store.save(prefs.copy(showDebugFloatingButton = visible), prefs)
                            },
                            onResetUnitCircuitBreaker = { unitId ->
                                store.resetUnitCircuitBreaker(unitId)
                                showFeedback("已重置单元「$unitId」熔断状态")
                            }
                        )
                    }

                    val sampleSummary = remember(schedulePreview) {
                        val sched = schedulePreview
                        if (sched != null) {
                            IcsSchedulePreviewSummary(
                                name = sched.name,
                                courseCount = sched.courses.size,
                                rawEventCount = sched.rawEvents.size,
                                semesterStartDate = sched.semesterStartDate,
                                sectionCount = sched.sectionSlots.size
                            )
                        } else {
                            IcsSchedulePreviewSummary(
                                name = "2026 春季课表（模板）",
                                courseCount = 12,
                                rawEventCount = 48,
                                semesterStartDate = "2026-02-23",
                                sectionCount = 15
                            )
                        }
                    }

                    when (activeBridgeSheet) {
                        DebugBridgeSheetTarget.ICS_IMPORT,
                        DebugBridgeSheetTarget.XIAOAI_IMPORT -> {
                            val mode = if (activeBridgeSheet == DebugBridgeSheetTarget.XIAOAI_IMPORT) {
                                "xiaoai_import"
                            } else {
                                "chooser"
                            }
                            IcsImportBottomSheet(
                                mode = mode,
                                schedule = sampleSummary,
                                initialEnableReminder = prefs.enableModuleReminder,
                                importing = false,
                                report = mockImportReport,
                                onDismiss = { activeBridgeSheet = null },
                                onRepickFile = {
                                    mockImportReport = null
                                    showFeedback("预览模式：已模拟重新选择 .ics 文件")
                                },
                                onConfirm = { name, toCal, toXiaoAi, _, _ ->
                                    mockImportReport = CombinedImportSummary(
                                        scheduleName = name,
                                        courseCount = sampleSummary.courseCount,
                                        calendarResult = if (toCal) {
                                            CalendarImportSummary(
                                                success = true,
                                                calendarId = 101L,
                                                calendarDisplayName = name,
                                                insertedCount = sampleSummary.rawEventCount,
                                                replacedCount = 0,
                                                reminderMinutes = 15
                                            )
                                        } else null,
                                        xiaoAiResult = if (toXiaoAi) {
                                            XiaoAiImportSummary(
                                                success = true,
                                                importedCount = sampleSummary.courseCount,
                                                tableName = name
                                            )
                                        } else null
                                    )
                                    showFeedback("预览模式：已模拟导入「$name」")
                                }
                            )
                        }

                        DebugBridgeSheetTarget.CALENDAR_PRESETS -> {
                            CalendarPresetsBottomSheet(
                                collections = collections,
                                busyKey = null,
                                statusMessage = mockSheetStatus,
                                onImportPreset = { preset ->
                                    val next = collections + CalendarCollectionItem(
                                        calendarId = System.currentTimeMillis(),
                                        collectionKey = preset.key,
                                        displayName = preset.title,
                                        color = preset.defaultColor,
                                        eventCount = 24
                                    )
                                    store.updateSchedulePreview(schedulePreview, alarmSummary, next)
                                    mockSheetStatus = "预览模式：已模拟导入预设「${preset.title}」"
                                },
                                onImportOnlineUrl = { url, customName, colorInt ->
                                    val title = customName.ifBlank { "在线订阅" }
                                    val next = collections + CalendarCollectionItem(
                                        calendarId = System.currentTimeMillis(),
                                        collectionKey = "sub_${url.hashCode()}",
                                        displayName = title,
                                        color = colorInt,
                                        eventCount = 18
                                    )
                                    store.updateSchedulePreview(schedulePreview, alarmSummary, next)
                                    mockSheetStatus = "预览模式：已模拟订阅「$title」"
                                },
                                onDeleteCollection = { col ->
                                    val next = collections.filterNot { it.calendarId == col.calendarId }
                                    store.updateSchedulePreview(schedulePreview, alarmSummary, next)
                                    mockSheetStatus = "预览模式：已模拟删除「${col.displayName}」"
                                },
                                onDismiss = { activeBridgeSheet = null }
                            )
                        }

                        DebugBridgeSheetTarget.CALENDAR_EXPORT -> {
                            CalendarExportBottomSheet(
                                calendars = calendarAccounts,
                                exporting = false,
                                statusMessage = mockSheetStatus,
                                onSelectCalendar = { cal ->
                                    mockSheetStatus = "预览模式：已模拟导出「${cal.displayName}」(.ics)"
                                    showFeedback("已模拟导出「${cal.displayName}」")
                                },
                                onDismiss = { activeBridgeSheet = null }
                            )
                        }

                        DebugBridgeSheetTarget.CLASS_ALARM_CONTROL -> {
                            ClassAlarmControlBottomSheet(
                                config = mockAlarmConfig,
                                preview = alarmSummary,
                                syncing = false,
                                statusMessage = mockSheetStatus,
                                onConfigChange = { mockAlarmConfig = it },
                                onSyncNow = {
                                    mockSheetStatus = "预览模式：已模拟同步早课/午休闹钟与实时倒计时"
                                    showFeedback("已模拟同步课表闹钟")
                                },
                                onDisableAll = {
                                    mockAlarmConfig = mockAlarmConfig.copy(
                                        morningEnabled = false,
                                        noonEnabled = false,
                                        countdownEnabled = false
                                    )
                                    mockSheetStatus = "预览模式：已模拟关闭全部托管闹钟与倒计时"
                                },
                                onDismiss = { activeBridgeSheet = null }
                            )
                        }

                        null -> Unit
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
