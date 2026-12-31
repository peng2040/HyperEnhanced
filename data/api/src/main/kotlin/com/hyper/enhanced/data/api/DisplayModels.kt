package com.hyper.enhanced.data.api

import com.hyper.enhanced.contract.HookHealthState

/**
 * Pure UI-facing environment snapshot decoupling :ui:* from :core:root EnvironmentStatus.
 */
data class HostEnvironmentSnapshot(
    val androidVersion: String = "",
    val sdkInt: Int = 35,
    val hyperOsVersion: String = "HyperOS",
    val kernelSuRootGranted: Boolean = false,
    val lsposedActive: Boolean = false,
    val xiaoAiInstalled: Boolean = false,
    val calendarInstalled: Boolean = false,
    val deskClockInstalled: Boolean = false,
    val xiaoAiVersion: String = "",
    val calendarVersion: String = "",
    val deskClockVersion: String = "",
    val settingsVersion: String = "",
    val miuiHomeVersion: String = "",
    val securityCenterVersion: String = "",
    val scannerVersion: String = "",
    val contactsVersion: String = "",
    val intentResolverVersion: String = "",
    val standaloneHyperPasskeyInstalled: Boolean = false,
    val standaloneHyperPasskeyVersion: String = "",
    val standaloneSuperLyricInstalled: Boolean = false,
    val standaloneSuperLyricVersion: String = "",
    val standaloneHyperHelperInstalled: Boolean = false,
    val standaloneHyperHelperVersion: String = "",
    val fanqieInstalled: Boolean = false,
    val fanqieVersion: String = "",
    val standaloneFanqieHookInstalled: Boolean = false,
    val standaloneFanqieHookVersion: String = "",
    val installedSuperLyricMusicVersions: Map<String, String> = emptyMap(),
    val lsposedScopes: Set<String>? = null,
    val scopeHookHealth: Map<String, Boolean> = emptyMap(),
    val scopeHookPartial: Map<String, Boolean> = emptyMap(),
    val scopeHookErrors: Map<String, String> = emptyMap(),
    val hyperOsRustRuntimeActive: Boolean = false,
    val hyperOsRustRuntimeVersion: String = "",
    val hyosSpawnerPresent: Boolean = false,
    val zygiskStatus: ZygiskStatusView = ZygiskStatusView(),
    val coolapkInstalled: Boolean = false,
    val coolapkVersion: String = "",
    val standaloneCoolApkPurifierInstalled: Boolean = false,
    val standaloneCoolApkPurifierVersion: String = "",
    val bilibiliInstalled: Boolean = false,
    val bilibiliVersion: String = "",
    val standaloneBilibiliInnocentLabInstalled: Boolean = false,
    val standaloneBilibiliInnocentLabVersion: String = "",
    val standaloneFuckBiliAdsInstalled: Boolean = false,
    val standaloneFuckBiliAdsVersion: String = "",
    val standaloneBiliRoamingInstalled: Boolean = false,
    val standaloneBiliRoamingVersion: String = ""
)

// ==================== Calendar display models ====================

data class CalendarAccountItem(
    val id: Long,
    val accountName: String,
    val accountType: String,
    val displayName: String,
    val isPrimary: Boolean,
    val color: Int = 0xFF2563EB.toInt(),
    val eventCount: Int = 0,
    val isManagedCollection: Boolean = false
)

data class CalendarCollectionItem(
    val calendarId: Long,
    val collectionKey: String,
    val displayName: String,
    val color: Int,
    val eventCount: Int
)

data class CalendarPresetItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultColor: Int,
    val onlineIcsUrl: String? = null
)

data class CalendarImportSummary(
    val success: Boolean,
    val calendarId: Long,
    val calendarDisplayName: String,
    val insertedCount: Int,
    val replacedCount: Int,
    val reminderMinutes: Int,
    val errorMessage: String? = null
)

data class XiaoAiImportSummary(
    val success: Boolean,
    val importedCount: Int = 0,
    val tableName: String = "",
    val message: String = "",
    val errorMessage: String? = null
)

data class CombinedImportSummary(
    val scheduleName: String,
    val courseCount: Int,
    val calendarResult: CalendarImportSummary?,
    val xiaoAiResult: XiaoAiImportSummary?
)

object CalendarPalette {
    const val KEY_HISTORY_TODAY = "preset_history_today"
    const val KEY_CN_HOLIDAYS = "preset_cn_holidays"
    const val KEY_CN_LUNAR_SOLAR = "preset_cn_lunar_solar"

    val COLLECTION_PALETTE: List<Pair<String, Int>> = listOf(
        "钴蓝" to 0xFF2563EB.toInt(),
        "翠绿" to 0xFF059669.toInt(),
        "琥珀" to 0xFFD97706.toInt(),
        "绛紫" to 0xFF7C3AED.toInt(),
        "玫红" to 0xFFDB2777.toInt(),
        "青碧" to 0xFF0891B2.toInt()
    )

    val DEFAULT_COLOR: Int = COLLECTION_PALETTE.first().second

    val BUILT_IN_PRESETS: List<CalendarPresetItem> = listOf(
        CalendarPresetItem(
            key = KEY_HISTORY_TODAY,
            title = "历史上的今天",
            subtitle = "全年精选中文历史大事件，按年循环，独立子日历可随时一键删除",
            badge = "内置精选",
            defaultColor = 0xFFD97706.toInt()
        ),
        CalendarPresetItem(
            key = KEY_CN_HOLIDAYS,
            title = "中国法定节假日与调休",
            subtitle = "优先拉取在线最新放假安排，离线自动回退 2026–2027 精选库",
            badge = "在线+离线",
            defaultColor = 0xFFDB2777.toInt(),
            onlineIcsUrl = "https://calendars.icloud.com/holidays/cn_zh.ics"
        ),
        CalendarPresetItem(
            key = KEY_CN_LUNAR_SOLAR,
            title = "传统农历节日与二十四节气",
            subtitle = "独立合订集便于导出或分享（注：小米日历设置已自带基础节气显示，按需导入）",
            badge = "2026–2027",
            defaultColor = 0xFF059669.toInt()
        )
    )
}

// ==================== Smart alarm & countdown display models ====================

enum class AlarmSlotModel {
    MORNING,
    NOON
}

data class SmartAlarmConfigModel(
    val morningEnabled: Boolean = true,
    val morningLeadMinutes: Int = 40,
    val noonEnabled: Boolean = true,
    val noonLeadMinutes: Int = 25,
    val countdownEnabled: Boolean = true,
    val countdownLeadMinutes: Int = 30,
    val dismissedCountdownCourseId: String = "",
    val dismissedCountdownCourseIds: Set<String> = emptySet(),
    val lastSyncedMorningDate: String = "",
    val lastSyncedMorningTime: String = "",
    val morningSuppressedDate: String = "",
    val lastSyncedNoonDate: String = "",
    val lastSyncedNoonTime: String = "",
    val noonSuppressedDate: String = "",
    val lastSyncSummary: String = "",
    val lastSyncEpochMillis: Long = 0L
)

data class SmartAlarmPlanItem(
    val slot: AlarmSlotModel,
    val targetDateIso: String,
    val shouldEnable: Boolean,
    val suppressedByUser: Boolean,
    val timeText: String,
    val triggerEpochMillis: Long,
    val label: String,
    val courseTitle: String?,
    val courseStartTimeText: String?,
    val reason: String
)

data class ActiveCountdownModel(
    val courseId: String,
    val title: String,
    val location: String,
    val teacher: String,
    val startEpochMillis: Long,
    val startTimeText: String,
    val remainingMinutes: Int
)

data class CountdownPreviewModel(
    val shouldShow: Boolean,
    val active: ActiveCountdownModel?,
    val nextTriggerEpochMillis: Long?,
    val statusText: String
)

data class SmartAlarmSyncSummary(
    val success: Boolean,
    val sourceLabel: String,
    val tableName: String,
    val morningPlan: SmartAlarmPlanItem,
    val noonPlan: SmartAlarmPlanItem,
    val nextRolloverEpochMillis: Long,
    val countdown: CountdownPreviewModel,
    val config: SmartAlarmConfigModel,
    val summaryMessage: String,
    val errorMessage: String? = null
)

// ==================== Music & SuperLyric display models ====================

data class MusicAppCandidate(
    val packageName: String,
    val label: String,
    val versionCode: Int,
    val versionName: String,
    val autoDetected: Boolean,
    val isSystemApp: Boolean
)

data class SuperLyricApiAppItem(
    val packageName: String,
    val label: String,
    val apiVersion: Int
)

data class SuperLyricProbeSnapshot(
    val online: Boolean,
    val title: String,
    val summary: String,
    val apiVersion: Int = 0,
    val currentTrackTitle: String? = null,
    val currentLineCount: Int = 0,
    val currentPublisher: String? = null,
    val apiApps: List<SuperLyricApiAppItem> = emptyList()
)

data class InstalledAppSummary(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean = false
)

// ==================== Diagnostics & debug view models ====================

enum class ZygiskStatusModel {
    NOT_INSTALLED,
    ACTIVE,
    VERSION_MISMATCH,
    ERROR
}

data class ZygiskStatusView(
    val state: ZygiskStatusModel = ZygiskStatusModel.NOT_INSTALLED,
    val moduleVersion: String = "",
    val apiVersion: Int = 0,
    val expectedApiVersion: Int? = null,
    val active: Boolean = false,
    val loadedTargets: List<String> = emptyList(),
    val runtimes: List<String> = emptyList(),
    val timestampMs: Long = 0L,
    val error: String? = null
)

data class UnitHealthDetailView(
    val unitId: String,
    val healthKey: String,
    val state: HookHealthState,
    val timestampMs: Long = 0L,
    val initCostMs: Long? = null,
    val slowCalls: Int? = null,
    val circuitBroken: Boolean? = null,
    val error: String? = null
)

data class HostConfigSyncItemView(
    val target: String,
    val storageType: String,
    val success: Boolean,
    val timestampMs: Long = 0L,
    val message: String = ""
)

data class XiaoAiMcpUiState(
    val running: Boolean = false,
    val endpointUrl: String = "http://127.0.0.1:28765/mcp",
    val maskedToken: String = ""
)

data class XiaoAiRouteTraceEntry(
    val timestampMs: Long,
    val channel: String,
    val trackSummary: String,
    val targetPackage: String,
    val reason: String = ""
)

data class AlarmDryRunResultView(
    val targetDateIso: String,
    val morningSummary: String,
    val noonSummary: String,
    val countdownSummary: String,
    val warnings: List<String> = emptyList()
)

enum class DiagnosticsExportFormat {
    JSON,
    MARKDOWN
}

data class AuditEntryView(
    val timestampMs: Long,
    val callerId: String,
    val action: String,
    val target: String,
    val allowed: Boolean,
    val detail: String = ""
)

data class LogEntryView(
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val message: String
)

data class HostHealthRowView(
    val packageName: String,
    val displayName: String,
    val state: HookHealthState,
    val inScope: Boolean?,
    val versionLabel: String = "",
    val errors: List<String> = emptyList(),
    val initCostMs: Long? = null,
    val slowCalls: Int? = null,
    val circuitBroken: Boolean = false,
    val units: List<UnitHealthDetailView> = emptyList()
)

data class DiagnosticsViewSnapshot(
    val capturedAtMs: Long = 0L,
    val hostRows: List<HostHealthRowView> = emptyList(),
    val missingScopes: List<String> = emptyList(),
    val rootGranted: Boolean = false,
    val lsposedActive: Boolean = false,
    val rustRuntimeActive: Boolean = false,
    val rustRuntimeVersion: String = "",
    val auditEntries: List<AuditEntryView> = emptyList(),
    val logEntries: List<LogEntryView> = emptyList(),
    val redactedReportText: String = "",
    val zygiskStatus: ZygiskStatusView = ZygiskStatusView(),
    val conflictModules: Map<String, String> = emptyMap(),
    val redactedConfigJson: String = "",
    val hostLogcatLines: List<LogEntryView> = emptyList(),
    val syncResults: List<HostConfigSyncItemView> = emptyList(),
    val xiaoAiRouteTraces: List<XiaoAiRouteTraceEntry> = emptyList(),
    val alarmDryRunPreview: AlarmDryRunResultView? = null,
    val redactedBundleJson: String = "",
    val redactedBundleMarkdown: String = ""
)

// ==================== HE-systemless-API & FP calibration view models ====================

data class SystemlessMountEntryView(
    val id: String,
    val mode: String,
    val target: String,
    val enabled: Boolean,
    val active: Boolean,
    val status: String,
    val fsType: String = "",
    val error: String = ""
)

data class FpCalibrationProfileView(
    val id: String,
    val name: String,
    val hasCaliData: Boolean = false,
    val caliSizeBytes: Long = 0L,
    val updatedAtMs: Long = 0L,
    val isActive: Boolean = false
)

data class SystemlessBackendView(
    val moduleInstalled: Boolean = false,
    val moduleId: String = "",
    val moduleName: String = "",
    val moduleVersion: String = "",
    val moduleVersionCode: Int = 0,
    val zygisk: ZygiskStatusView = ZygiskStatusView(),
    val mountEntries: List<SystemlessMountEntryView> = emptyList(),
    val mountStatusTsMs: Long = 0L,
    val fpSensorVendor: String = "",
    val fpCaliState: String = "",
    val fpCaliSha256: String = "",
    val fpOverlayActive: Boolean = false,
    val fpProfiles: List<FpCalibrationProfileView> = emptyList(),
    val activeFpProfileId: String = "",
    val isBusy: Boolean = false,
    val error: String? = null,
    val fpMetaParseError: String? = null
) {
    val isGoodixUltrasonicSupported: Boolean
        get() = fpSensorVendor.startsWith("goodix_us", ignoreCase = true)
}
