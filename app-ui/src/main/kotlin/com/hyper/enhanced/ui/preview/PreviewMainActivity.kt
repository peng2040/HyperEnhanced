package com.hyper.enhanced.ui.preview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CalendarImportSummary
import com.hyper.enhanced.data.api.CombinedImportSummary
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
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
        enableEdgeToEdge()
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
            var activeBridgeSheet by remember { mutableStateOf<DebugBridgeSheetTarget?>(null) }
            var mockImportReport by remember { mutableStateOf<CombinedImportSummary?>(null) }
            var mockAlarmConfig by remember(alarmSummary) {
                mutableStateOf(alarmSummary?.config ?: SmartAlarmConfigModel())
            }
            var mockSheetStatus by remember { mutableStateOf<String?>(null) }

            fun showFeedback(message: String, isError: Boolean = false) {
                feedbackBanner = FeedbackBannerMessage(text = message, isError = isError)
            }

            LaunchedEffect(feedbackBanner?.id) {
                if (feedbackBanner != null) {
                    delay(2600L)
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
                        store.save(updated, store.load())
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
                    feedbackBanner = feedbackBanner
                )

                HyperAppTheme(config = designConfig) {
                    if (!showDebugDrawer && activeBridgeSheet == null) {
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
