package com.hyper.enhanced.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.hyper.enhanced.HyperEnhancedApp
import com.hyper.enhanced.calendar.CalendarAccountInfo
import com.hyper.enhanced.calendar.CalendarCollectionInfo
import com.hyper.enhanced.calendar.CalendarIcsExporter
import com.hyper.enhanced.calendar.CalendarImportResult
import com.hyper.enhanced.calendar.CalendarImporter
import com.hyper.enhanced.calendar.CalendarPresetSpec
import com.hyper.enhanced.calendar.CalendarPresetsCatalog
import com.hyper.enhanced.calendar.OnlineIcsFetcher
import com.hyper.enhanced.fanqie.FanqieConstants
import com.hyper.enhanced.ics.CourseScheduleMapper
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.passkey.PasskeyConstants
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.DeskClockAlarmSyncer
import com.hyper.enhanced.reminder.ReminderStore
import com.hyper.enhanced.reminder.SmartAlarmSyncResult
import com.hyper.enhanced.reminder.SmartClassAlarmConfig
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.root.RootAction
import com.hyper.enhanced.root.RootCaller
import com.hyper.enhanced.root.RootRouter
import com.hyper.enhanced.superlyric.SuperLyricConstants
import com.hyper.enhanced.xiaoai.XiaoAiCourseImporter
import com.hyper.enhanced.xiaoai.XiaoAiImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

internal const val DEFAULT_MEDIA_VOLUME_STEPS = 30
internal val SUPPORTED_MEDIA_VOLUME_STEPS: List<Int> = listOf(15, 25, 30, 50, 75, 150)
internal const val DEFAULT_PREDICTIVE_BACK_DISTANCE_DP = 280
internal const val MIN_PREDICTIVE_BACK_DISTANCE_DP = 120
internal const val MAX_PREDICTIVE_BACK_DISTANCE_DP = 412
internal const val DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT = 180
internal const val MIN_PREDICTIVE_BACK_CURVE_PERCENT = 100
internal const val MAX_PREDICTIVE_BACK_CURVE_PERCENT = 300

data class ModulePreferences(
    val globalEnabled: Boolean = true,
    val systemMasterEnabled: Boolean = true,
    val systemMediaVolumeStepsEnabled: Boolean = false,
    val systemMediaVolumeSteps: Int = DEFAULT_MEDIA_VOLUME_STEPS,
    val systemMediaVolumeSyncControlCenter: Boolean = true,
    val calendarMasterEnabled: Boolean = true,
    val xiaoAiMasterEnabled: Boolean = true,
    val deskClockMasterEnabled: Boolean = true,
    val securityCenterMasterEnabled: Boolean = true,
    val securityCenterRestoreNetworkAssistant: Boolean = true,
    val scannerMasterEnabled: Boolean = true,
    val contactsMasterEnabled: Boolean = true,
    val contactsBlockBusinessHallAds: Boolean = true,
    val contactsDisableOfflineConfig: Boolean = true,
    val passkeyMasterEnabled: Boolean = true,
    val superLyricMasterEnabled: Boolean = true,
    val superLyricSystemServiceEnabled: Boolean = true,
    val superLyricDisabledApps: Set<String> = emptySet(),
    val superLyricLogLevel: Int = 0,
    val superLyricDexKitCacheVersion: Int = 0,
    val settingsMasterEnabled: Boolean = true,
    val settingsShowGoogleEntry: Boolean = false,
    val miuiHomeMasterEnabled: Boolean = true,
    val miuiHomeFixPredictiveBack: Boolean = true,
    val miuiHomePredictiveBackDistanceDp: Int = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP,
    val miuiHomePredictiveBackCurvePercent: Int = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT,
    val fanqieMasterEnabled: Boolean = true,
    val fanqieBlockAds: Boolean = true,
    val fanqiePurifyUi: Boolean = true,
    val fanqieUnlockLocalVip: Boolean = true,
    val fanqieAntiDetect: Boolean = true,
    val importToCalendar: Boolean = true,
    val importToXiaoAi: Boolean = true,
    val enableModuleReminder: Boolean = true,
    val leadMinutes: Int = 15,
    val dedupMode: ImportDedupMode = ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
    val calendarInjectIcsImport: Boolean = true,
    val calendarInjectPresets: Boolean = true,
    val calendarInjectExport: Boolean = true,
    val xiaoAiReviveAcademicImport: Boolean = true,
    val xiaoAiTakeoverCourseReminder: Boolean = true,
    val xiaoAiHideMusicAds: Boolean = true,
    val xiaoAiCustomMusicSources: Boolean = true,
    val xiaoAiMusicIncludePackages: Set<String> = emptySet(),
    val xiaoAiMusicExcludePackages: Set<String> = emptySet(),
    val deskClockInjectAlarmControl: Boolean = true,
    val deskClockShowManagedAlarmHint: Boolean = true,
    val passkeySystemServer: Boolean = true,
    val passkeySettings: Boolean = true,
    val passkeySecurityCenter: Boolean = true,
    val passkeyScanner: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val enableMonet: Boolean = true,
    val monetKeyColorIndex: Int = 0,
    val monetPaletteStyle: Int = 0,
    val monetColorSpec: Int = 0,
    val enableBlur: Boolean = true,
    val enableLiquidGlass: Boolean = true,
    val dynamicLogoShowTrack: Boolean = true,
    val dynamicLogoOpacityPercent: Int = 85,
    val uiScalePercent: Int = 100,
    val showNavBadge: Boolean = true,
    val legalAccepted: Boolean = false,
    val onboardingCompleted: Boolean = false
)

data class CombinedImportReport(
    val scheduleName: String,
    val courseCount: Int,
    val calendarResult: CalendarImportResult?,
    val xiaoAiResult: XiaoAiImportResult?
)

class HyperEnhancedRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
    private val reminderStore = ReminderStore(context)

    fun loadPreferences(): ModulePreferences {
        val modeName = prefs.getString("dedup_mode", ImportDedupMode.REPLACE_BY_UID_OR_SOURCE.name)
        val mode = runCatching { ImportDedupMode.valueOf(modeName.orEmpty()) }
            .getOrDefault(ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
        val themeModeName = prefs.getString("theme_mode", AppThemeMode.SYSTEM.name)
        val themeMode = runCatching { AppThemeMode.valueOf(themeModeName.orEmpty()) }
            .getOrDefault(AppThemeMode.SYSTEM)
        val legacyPasskeyMaster = prefs.getBoolean("passkey_master_enabled", true)
        val legacySuperLyricMaster = prefs.getBoolean("superlyric_master_enabled", true)
        val needsMigration = !prefs.contains("system_master_enabled")
        val rawPasskeySystemServer = prefs.getBoolean("passkey_system_server", true)
        val rawPasskeySettings = prefs.getBoolean("passkey_settings", true)
        val rawSuperLyricSystem = prefs.getBoolean("superlyric_system_service_enabled", true)
        val rawSuperLyricDisabled = prefs.getStringSet("superlyric_disabled_apps", null)?.toSet() ?: emptySet()
        val systemMasterEnabled: Boolean
        val securityCenterMasterEnabled: Boolean
        val scannerMasterEnabled: Boolean
        val passkeySystemServer: Boolean
        val passkeySettings: Boolean
        val superLyricSystemServiceEnabled: Boolean
        val superLyricDisabledApps: Set<String>
        if (needsMigration) {
            systemMasterEnabled = legacyPasskeyMaster || legacySuperLyricMaster
            securityCenterMasterEnabled = legacyPasskeyMaster
            scannerMasterEnabled = legacyPasskeyMaster
            passkeySystemServer = if (!legacyPasskeyMaster) false else rawPasskeySystemServer
            passkeySettings = if (!legacyPasskeyMaster) false else rawPasskeySettings
            superLyricSystemServiceEnabled = if (!legacySuperLyricMaster) false else rawSuperLyricSystem
            superLyricDisabledApps = if (!legacySuperLyricMaster) {
                rawSuperLyricDisabled + HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES
            } else {
                rawSuperLyricDisabled
            }
            prefs.edit()
                .putBoolean("system_master_enabled", systemMasterEnabled)
                .putBoolean("security_center_master_enabled", securityCenterMasterEnabled)
                .putBoolean("scanner_master_enabled", scannerMasterEnabled)
                .putBoolean("passkey_system_server", passkeySystemServer)
                .putBoolean("passkey_settings", passkeySettings)
                .putBoolean("superlyric_system_service_enabled", superLyricSystemServiceEnabled)
                .putStringSet("superlyric_disabled_apps", HashSet(superLyricDisabledApps))
                .apply()
        } else {
            systemMasterEnabled = prefs.getBoolean("system_master_enabled", true)
            securityCenterMasterEnabled = prefs.getBoolean("security_center_master_enabled", true)
            scannerMasterEnabled = prefs.getBoolean("scanner_master_enabled", true)
            passkeySystemServer = rawPasskeySystemServer
            passkeySettings = rawPasskeySettings
            superLyricSystemServiceEnabled = rawSuperLyricSystem
            superLyricDisabledApps = rawSuperLyricDisabled
        }
        return ModulePreferences(
            globalEnabled = prefs.getBoolean("global_enabled", true),
            systemMasterEnabled = systemMasterEnabled,
            systemMediaVolumeStepsEnabled = prefs.getBoolean("system_media_volume_steps_enabled", false),
            systemMediaVolumeSteps = prefs.getInt("system_media_volume_steps", DEFAULT_MEDIA_VOLUME_STEPS)
                .let { if (it in SUPPORTED_MEDIA_VOLUME_STEPS) it else DEFAULT_MEDIA_VOLUME_STEPS },
            systemMediaVolumeSyncControlCenter = prefs.getBoolean("system_media_volume_sync_control_center", true),
            calendarMasterEnabled = prefs.getBoolean("cal_master_enabled", true),
            xiaoAiMasterEnabled = prefs.getBoolean("xiaoai_master_enabled", true),
            deskClockMasterEnabled = prefs.getBoolean("deskclock_master_enabled", true),
            securityCenterMasterEnabled = securityCenterMasterEnabled,
            securityCenterRestoreNetworkAssistant = prefs.getBoolean("security_center_restore_network_assistant", true),
            scannerMasterEnabled = scannerMasterEnabled,
            contactsMasterEnabled = prefs.getBoolean("contacts_master_enabled", true),
            contactsBlockBusinessHallAds = prefs.getBoolean("contacts_block_business_hall_ads", true),
            contactsDisableOfflineConfig = prefs.getBoolean("contacts_disable_offline_config", true),
            passkeyMasterEnabled = legacyPasskeyMaster,
            superLyricMasterEnabled = legacySuperLyricMaster,
            superLyricSystemServiceEnabled = superLyricSystemServiceEnabled,
            superLyricDisabledApps = superLyricDisabledApps,
            superLyricLogLevel = prefs.getInt("superlyric_log_level", 0).coerceIn(0, 3),
            superLyricDexKitCacheVersion = prefs.getInt("superlyric_dexkit_cache_version", 0).coerceAtLeast(0),
            settingsMasterEnabled = prefs.getBoolean("settings_master_enabled", true),
            settingsShowGoogleEntry = prefs.getBoolean("settings_show_google_entry", false),
            miuiHomeMasterEnabled = prefs.getBoolean("miui_home_master_enabled", true),
            miuiHomeFixPredictiveBack = prefs.getBoolean("miui_home_fix_predictive_back", true),
            miuiHomePredictiveBackDistanceDp = prefs.getInt(
                "miui_home_predictive_back_distance_dp",
                DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
            ).coerceIn(MIN_PREDICTIVE_BACK_DISTANCE_DP, MAX_PREDICTIVE_BACK_DISTANCE_DP),
            miuiHomePredictiveBackCurvePercent = prefs.getInt(
                "miui_home_predictive_back_curve_percent",
                DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
            ).coerceIn(MIN_PREDICTIVE_BACK_CURVE_PERCENT, MAX_PREDICTIVE_BACK_CURVE_PERCENT),
            fanqieMasterEnabled = prefs.getBoolean("fanqie_master_enabled", true),
            fanqieBlockAds = prefs.getBoolean("fanqie_block_ads", true),
            fanqiePurifyUi = prefs.getBoolean("fanqie_purify_ui", true),
            fanqieUnlockLocalVip = prefs.getBoolean("fanqie_unlock_local_vip", true),
            fanqieAntiDetect = prefs.getBoolean("fanqie_anti_detect", true),
            importToCalendar = prefs.getBoolean("import_calendar", true),
            importToXiaoAi = prefs.getBoolean("import_xiaoai", true),
            enableModuleReminder = prefs.getBoolean("enable_reminder", true),
            leadMinutes = prefs.getInt("lead_minutes", 15).coerceIn(1, 180),
            dedupMode = mode,
            calendarInjectIcsImport = prefs.getBoolean("cal_inject_ics_import", true),
            calendarInjectPresets = prefs.getBoolean("cal_inject_presets", true),
            calendarInjectExport = prefs.getBoolean("cal_inject_export", true),
            xiaoAiReviveAcademicImport = prefs.getBoolean("xiaoai_revive_academic_import", true),
            xiaoAiTakeoverCourseReminder = prefs.getBoolean("xiaoai_takeover_course_reminder", true),
            xiaoAiHideMusicAds = prefs.getBoolean("xiaoai_hide_music_ads", true),
            xiaoAiCustomMusicSources = prefs.getBoolean("xiaoai_custom_music_sources", true),
            xiaoAiMusicIncludePackages = prefs.getStringSet("xiaoai_music_include_pkgs", null)?.toSet() ?: emptySet(),
            xiaoAiMusicExcludePackages = prefs.getStringSet("xiaoai_music_exclude_pkgs", null)?.toSet() ?: emptySet(),
            deskClockInjectAlarmControl = prefs.getBoolean("deskclock_inject_alarm_control", true),
            deskClockShowManagedAlarmHint = prefs.getBoolean("deskclock_show_managed_alarm_hint", true),
            passkeySystemServer = passkeySystemServer,
            passkeySettings = passkeySettings,
            passkeySecurityCenter = prefs.getBoolean("passkey_security_center", true),
            passkeyScanner = prefs.getBoolean("passkey_scanner", true),
            themeMode = themeMode,
            enableMonet = prefs.getBoolean("enable_monet", true),
            monetKeyColorIndex = prefs.getInt("monet_key_color_index", 0).coerceIn(0, 7),
            monetPaletteStyle = prefs.getInt("monet_palette_style", 0).coerceAtLeast(0),
            monetColorSpec = prefs.getInt("monet_color_spec", 0).coerceIn(0, 1),
            enableBlur = prefs.getBoolean("enable_blur", true),
            enableLiquidGlass = prefs.getBoolean("enable_liquid_glass", true),
            dynamicLogoShowTrack = prefs.getBoolean("dynamic_logo_show_track", true),
            dynamicLogoOpacityPercent = prefs.getInt("dynamic_logo_opacity_percent", 85).coerceIn(0, 100),
            uiScalePercent = prefs.getInt("ui_scale_percent", 100).coerceIn(85, 110),
            showNavBadge = prefs.getBoolean("show_nav_badge", true),
            legalAccepted = prefs.getBoolean("legal_accepted", false),
            onboardingCompleted = prefs.getBoolean("onboarding_completed", false)
        )
    }

    fun savePreferences(updated: ModulePreferences, oldPrefs: ModulePreferences? = null) {
        prefs.edit()
            .putBoolean("global_enabled", updated.globalEnabled)
            .putBoolean("system_master_enabled", updated.systemMasterEnabled)
            .putBoolean("system_media_volume_steps_enabled", updated.systemMediaVolumeStepsEnabled)
            .putInt(
                "system_media_volume_steps",
                if (updated.systemMediaVolumeSteps in SUPPORTED_MEDIA_VOLUME_STEPS) {
                    updated.systemMediaVolumeSteps
                } else {
                    DEFAULT_MEDIA_VOLUME_STEPS
                }
            )
            .putBoolean("system_media_volume_sync_control_center", updated.systemMediaVolumeSyncControlCenter)
            .putBoolean("cal_master_enabled", updated.calendarMasterEnabled)
            .putBoolean("xiaoai_master_enabled", updated.xiaoAiMasterEnabled)
            .putBoolean("deskclock_master_enabled", updated.deskClockMasterEnabled)
            .putBoolean("security_center_master_enabled", updated.securityCenterMasterEnabled)
            .putBoolean("security_center_restore_network_assistant", updated.securityCenterRestoreNetworkAssistant)
            .putBoolean("scanner_master_enabled", updated.scannerMasterEnabled)
            .putBoolean("contacts_master_enabled", updated.contactsMasterEnabled)
            .putBoolean("contacts_block_business_hall_ads", updated.contactsBlockBusinessHallAds)
            .putBoolean("contacts_disable_offline_config", updated.contactsDisableOfflineConfig)
            .putBoolean("passkey_master_enabled", updated.passkeyMasterEnabled)
            .putBoolean("superlyric_master_enabled", updated.superLyricMasterEnabled)
            .putBoolean("superlyric_system_service_enabled", updated.superLyricSystemServiceEnabled)
            .putStringSet("superlyric_disabled_apps", HashSet(updated.superLyricDisabledApps))
            .putInt("superlyric_log_level", updated.superLyricLogLevel.coerceIn(0, 3))
            .putInt("superlyric_dexkit_cache_version", updated.superLyricDexKitCacheVersion.coerceAtLeast(0))
            .putBoolean("settings_master_enabled", updated.settingsMasterEnabled)
            .putBoolean("settings_show_google_entry", updated.settingsShowGoogleEntry)
            .putBoolean("miui_home_master_enabled", updated.miuiHomeMasterEnabled)
            .putBoolean("miui_home_fix_predictive_back", updated.miuiHomeFixPredictiveBack)
            .putInt(
                "miui_home_predictive_back_distance_dp",
                updated.miuiHomePredictiveBackDistanceDp.coerceIn(
                    MIN_PREDICTIVE_BACK_DISTANCE_DP,
                    MAX_PREDICTIVE_BACK_DISTANCE_DP
                )
            )
            .putInt(
                "miui_home_predictive_back_curve_percent",
                updated.miuiHomePredictiveBackCurvePercent.coerceIn(
                    MIN_PREDICTIVE_BACK_CURVE_PERCENT,
                    MAX_PREDICTIVE_BACK_CURVE_PERCENT
                )
            )
            .putBoolean("fanqie_master_enabled", updated.fanqieMasterEnabled)
            .putBoolean("fanqie_block_ads", updated.fanqieBlockAds)
            .putBoolean("fanqie_purify_ui", updated.fanqiePurifyUi)
            .putBoolean("fanqie_unlock_local_vip", updated.fanqieUnlockLocalVip)
            .putBoolean("fanqie_anti_detect", updated.fanqieAntiDetect)
            .putBoolean("import_calendar", updated.importToCalendar)
            .putBoolean("import_xiaoai", updated.importToXiaoAi)
            .putBoolean("enable_reminder", updated.enableModuleReminder)
            .putInt("lead_minutes", updated.leadMinutes.coerceIn(1, 180))
            .putString("dedup_mode", updated.dedupMode.name)
            .putBoolean("cal_inject_ics_import", updated.calendarInjectIcsImport)
            .putBoolean("cal_inject_presets", updated.calendarInjectPresets)
            .putBoolean("cal_inject_export", updated.calendarInjectExport)
            .putBoolean("xiaoai_revive_academic_import", updated.xiaoAiReviveAcademicImport)
            .putBoolean("xiaoai_takeover_course_reminder", updated.xiaoAiTakeoverCourseReminder)
            .putBoolean("xiaoai_hide_music_ads", updated.xiaoAiHideMusicAds)
            .putBoolean("xiaoai_custom_music_sources", updated.xiaoAiCustomMusicSources)
            .putStringSet("xiaoai_music_include_pkgs", HashSet(updated.xiaoAiMusicIncludePackages))
            .putStringSet("xiaoai_music_exclude_pkgs", HashSet(updated.xiaoAiMusicExcludePackages))
            .putBoolean("deskclock_inject_alarm_control", updated.deskClockInjectAlarmControl)
            .putBoolean("deskclock_show_managed_alarm_hint", updated.deskClockShowManagedAlarmHint)
            .putBoolean("passkey_system_server", updated.passkeySystemServer)
            .putBoolean("passkey_settings", updated.passkeySettings)
            .putBoolean("passkey_security_center", updated.passkeySecurityCenter)
            .putBoolean("passkey_scanner", updated.passkeyScanner)
            .putString("theme_mode", updated.themeMode.name)
            .putBoolean("enable_monet", updated.enableMonet)
            .putInt("monet_key_color_index", updated.monetKeyColorIndex.coerceIn(0, 7))
            .putInt("monet_palette_style", updated.monetPaletteStyle.coerceAtLeast(0))
            .putInt("monet_color_spec", updated.monetColorSpec.coerceIn(0, 1))
            .putBoolean("enable_blur", updated.enableBlur)
            .putBoolean("enable_liquid_glass", updated.enableLiquidGlass)
            .putBoolean("dynamic_logo_show_track", updated.dynamicLogoShowTrack)
            .putInt("dynamic_logo_opacity_percent", updated.dynamicLogoOpacityPercent.coerceIn(0, 100))
            .putInt("ui_scale_percent", updated.uiScalePercent.coerceIn(85, 110))
            .putBoolean("show_nav_badge", updated.showNavBadge)
            .putBoolean("legal_accepted", updated.legalAccepted)
            .putBoolean("onboarding_completed", updated.onboardingCompleted)
            .apply()
        val reminderChanged = oldPrefs == null ||
            oldPrefs.enableModuleReminder != updated.enableModuleReminder ||
            oldPrefs.leadMinutes != updated.leadMinutes
        if (reminderChanged) {
            val appCtx = context.applicationContext
            HyperEnhancedApp.appScope.launch {
                reminderStore.updateSettings(updated.enableModuleReminder, updated.leadMinutes)
                ClassReminderScheduler.rescheduleNext(appCtx)
            }
        }
    }

    fun hasNonThemeConfigChanged(old: ModulePreferences, new: ModulePreferences): Boolean {
        return old.importToCalendar != new.importToCalendar ||
            old.importToXiaoAi != new.importToXiaoAi ||
            old.enableModuleReminder != new.enableModuleReminder ||
            old.leadMinutes != new.leadMinutes ||
            old.dedupMode != new.dedupMode
    }

    fun hasHookConfigChanged(old: ModulePreferences, new: ModulePreferences): Boolean {
        return old.globalEnabled != new.globalEnabled ||
            old.systemMasterEnabled != new.systemMasterEnabled ||
            old.systemMediaVolumeStepsEnabled != new.systemMediaVolumeStepsEnabled ||
            old.systemMediaVolumeSteps != new.systemMediaVolumeSteps ||
            old.systemMediaVolumeSyncControlCenter != new.systemMediaVolumeSyncControlCenter ||
            old.calendarMasterEnabled != new.calendarMasterEnabled ||
            old.xiaoAiMasterEnabled != new.xiaoAiMasterEnabled ||
            old.deskClockMasterEnabled != new.deskClockMasterEnabled ||
            old.securityCenterMasterEnabled != new.securityCenterMasterEnabled ||
            old.securityCenterRestoreNetworkAssistant != new.securityCenterRestoreNetworkAssistant ||
            old.scannerMasterEnabled != new.scannerMasterEnabled ||
            old.contactsMasterEnabled != new.contactsMasterEnabled ||
            old.contactsBlockBusinessHallAds != new.contactsBlockBusinessHallAds ||
            old.contactsDisableOfflineConfig != new.contactsDisableOfflineConfig ||
            old.passkeyMasterEnabled != new.passkeyMasterEnabled ||
            old.superLyricMasterEnabled != new.superLyricMasterEnabled ||
            old.superLyricSystemServiceEnabled != new.superLyricSystemServiceEnabled ||
            old.superLyricDisabledApps != new.superLyricDisabledApps ||
            old.superLyricLogLevel != new.superLyricLogLevel ||
            old.superLyricDexKitCacheVersion != new.superLyricDexKitCacheVersion ||
            old.settingsMasterEnabled != new.settingsMasterEnabled ||
            old.settingsShowGoogleEntry != new.settingsShowGoogleEntry ||
            old.miuiHomeMasterEnabled != new.miuiHomeMasterEnabled ||
            old.miuiHomeFixPredictiveBack != new.miuiHomeFixPredictiveBack ||
            old.miuiHomePredictiveBackDistanceDp != new.miuiHomePredictiveBackDistanceDp ||
            old.miuiHomePredictiveBackCurvePercent != new.miuiHomePredictiveBackCurvePercent ||
            old.fanqieMasterEnabled != new.fanqieMasterEnabled ||
            old.fanqieBlockAds != new.fanqieBlockAds ||
            old.fanqiePurifyUi != new.fanqiePurifyUi ||
            old.fanqieUnlockLocalVip != new.fanqieUnlockLocalVip ||
            old.fanqieAntiDetect != new.fanqieAntiDetect ||
            old.calendarInjectIcsImport != new.calendarInjectIcsImport ||
            old.calendarInjectPresets != new.calendarInjectPresets ||
            old.calendarInjectExport != new.calendarInjectExport ||
            old.xiaoAiReviveAcademicImport != new.xiaoAiReviveAcademicImport ||
            old.xiaoAiTakeoverCourseReminder != new.xiaoAiTakeoverCourseReminder ||
            old.xiaoAiHideMusicAds != new.xiaoAiHideMusicAds ||
            old.xiaoAiCustomMusicSources != new.xiaoAiCustomMusicSources ||
            old.xiaoAiMusicIncludePackages != new.xiaoAiMusicIncludePackages ||
            old.xiaoAiMusicExcludePackages != new.xiaoAiMusicExcludePackages ||
            old.deskClockInjectAlarmControl != new.deskClockInjectAlarmControl ||
            old.deskClockShowManagedAlarmHint != new.deskClockShowManagedAlarmHint ||
            old.passkeySystemServer != new.passkeySystemServer ||
            old.passkeySettings != new.passkeySettings ||
            old.passkeySecurityCenter != new.passkeySecurityCenter ||
            old.passkeyScanner != new.passkeyScanner
    }

    suspend fun syncHookConfigToHosts(updated: ModulePreferences): Boolean = hostConfigMutex.withLock {
        if (!RootRouter.isRootGranted(RootCaller.APP_REPOSITORY)) return@withLock false
        val json = buildHookConfigJson(updated)
        val pm = context.packageManager
        val installedTargets = listOf(
            HyperOsEnvironment.PKG_SYSTEMUI,
            HyperOsEnvironment.PKG_MIUI_HOME,
            HyperOsEnvironment.PKG_CALENDAR,
            HyperOsEnvironment.PKG_XIAOAI,
            HyperOsEnvironment.PKG_DESKCLOCK,
            HyperOsEnvironment.PKG_SETTINGS,
            HyperOsEnvironment.PKG_SECURITY_CENTER,
            HyperOsEnvironment.PKG_XIAOMI_SCANNER,
            HyperOsEnvironment.PKG_CONTACTS,
            HyperOsEnvironment.PKG_FANQIE
        ).plus(HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES)
            .filter { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess ||
                    RootRouter.dispatch(
                        RootAction.CheckHostDataDirPresent(pkg),
                        RootCaller.APP_REPOSITORY
                    ).isSuccess
            }
        val sysOk = RootRouter.dispatch(
            RootAction.WriteSystemHookConfig(content = json),
            RootCaller.APP_REPOSITORY
        ).isSuccess
        var pkgsOk = true
        for (pkg in installedTargets) {
            val includeDe = pkg in RootRouter.DE_CONFIG_HOST_PACKAGES
            val writeOk = RootRouter.dispatch(
                RootAction.WriteHostHookConfig(
                    targetPackage = pkg,
                    content = json,
                    includeDeviceProtected = includeDe
                ),
                RootCaller.APP_REPOSITORY
            ).isSuccess
            if (!writeOk) {
                pkgsOk = false
            }
        }
        sysOk && pkgsOk
    }

    suspend fun restartHostPackage(packageName: String): Boolean {
        if (packageName == HyperOsEnvironment.PKG_SYSTEM || packageName == "com.android.systemui") return false
        if (!RootRouter.isRootGranted(RootCaller.APP_REPOSITORY)) return false
        // Force-stop host scope cleanly without hijacking foreground focus away from HyperEnhanced
        return RootRouter.dispatch(
            RootAction.ForceStopHostPackage(packageName),
            RootCaller.APP_REPOSITORY
        ).isSuccess
    }

    suspend fun restartPackages(packages: List<String>): Int {
        if (!RootRouter.isRootGranted(RootCaller.APP_REPOSITORY)) return -1
        val pm = context.packageManager
        val targets = packages
            .distinct()
            .filter { it != HyperOsEnvironment.PKG_SYSTEM && it != "com.android.systemui" }
            .filter { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess ||
                    RootRouter.dispatch(
                        RootAction.CheckHostDataDirPresent(pkg),
                        RootCaller.APP_REPOSITORY
                    ).isSuccess
            }
        var stopped = 0
        for (pkg in targets) {
            if (RootRouter.dispatch(RootAction.ForceStopHostPackage(pkg), RootCaller.APP_REPOSITORY).isSuccess) {
                stopped++
            }
        }
        return stopped
    }

    suspend fun restartRegularScopes(): Int {
        return restartPackages(
            listOf(
                HyperOsEnvironment.PKG_MIUI_HOME,
                HyperOsEnvironment.PKG_CALENDAR,
                HyperOsEnvironment.PKG_XIAOAI,
                HyperOsEnvironment.PKG_DESKCLOCK,
                HyperOsEnvironment.PKG_SETTINGS,
                HyperOsEnvironment.PKG_SECURITY_CENTER,
                HyperOsEnvironment.PKG_XIAOMI_SCANNER,
                HyperOsEnvironment.PKG_CONTACTS,
                HyperOsEnvironment.PKG_FANQIE
            ) + HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES
        )
    }

    suspend fun restartSystemUi(): Boolean {
        if (!RootRouter.isRootGranted(RootCaller.APP_REPOSITORY)) return false
        return RootRouter.dispatch(RootAction.RestartSystemUi, RootCaller.APP_REPOSITORY).isSuccess
    }

    suspend fun rebootDevice(): Boolean {
        if (!RootRouter.isRootGranted(RootCaller.APP_REPOSITORY)) return false
        return RootRouter.dispatch(RootAction.RebootDevice, RootCaller.APP_REPOSITORY).isSuccess
    }

    fun loadSmartAlarmConfig(): SmartClassAlarmConfig = reminderStore.loadSmartAlarmConfig()

    fun saveSmartAlarmConfig(config: SmartClassAlarmConfig) {
        reminderStore.saveSmartAlarmConfig(config)
    }

    suspend fun previewSmartAlarms(configOverride: SmartClassAlarmConfig? = null): SmartAlarmSyncResult {
        return DeskClockAlarmSyncer.previewPlan(context, configOverride)
    }

    suspend fun syncSmartAlarms(forceManual: Boolean = true): SmartAlarmSyncResult {
        return DeskClockAlarmSyncer.syncToDeskClock(context, forceManual = forceManual)
    }

    suspend fun disableAllSmartAlarms(): SmartAlarmSyncResult {
        return DeskClockAlarmSyncer.disableAllManagedAlarms(context)
    }

    suspend fun probeEnvironment(
        lsposedActive: Boolean,
        lsposedScopes: Set<String>? = null
    ): EnvironmentStatus {
        return HyperOsEnvironment.probe(context, lsposedActive, lsposedScopes)
    }

    suspend fun grantAllPermissionsViaRoot(): Boolean {
        return RootRouter.dispatch(
            RootAction.GrantSelfPermissions(context.packageName),
            RootCaller.APP_REPOSITORY
        ).isSuccess
    }

    suspend fun parseUri(uri: Uri): Result<CourseScheduleModel> = withContext(Dispatchers.IO) {
        runCatching {
            val maxBytes = 5 * 1024 * 1024
            val declaredSize = resolveFileSize(uri)
            if (declaredSize != null && declaredSize > maxBytes) {
                error(".ics 文件超过 5 MB 限制")
            }
            val fileName = resolveDisplayName(uri)?.removeSuffix(".ics")?.removeSuffix(".ICS")
                ?.takeIf { it.isNotBlank() } ?: "导入课程表"
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    if (total > maxBytes) error(".ics 文件超过 5 MB 限制")
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: error("无法读取所选 .ics 文件内容")
            val content = String(bytes, Charsets.UTF_8)
            CourseScheduleMapper.parseToSchedule(content, fallbackName = fileName)
        }
    }

    suspend fun executeImport(
        schedule: CourseScheduleModel,
        toCalendar: Boolean,
        toXiaoAi: Boolean,
        enableReminder: Boolean,
        leadMinutes: Int,
        dedupMode: ImportDedupMode,
        collectionColor: Int = CalendarImporter.COLLECTION_PALETTE.first().second,
        targetExistingXiaoAiTable: Boolean = false
    ): CombinedImportReport = withContext(Dispatchers.IO) {
        val calResult = if (toCalendar) {
            CalendarImporter.importSchedule(
                context = context,
                schedule = schedule,
                dedupMode = dedupMode,
                reminderMinutes = leadMinutes,
                collectionColor = collectionColor
            )
        } else null

        val xiaoAiResult = if (toXiaoAi) {
            XiaoAiCourseImporter.importSchedule(
                schedule = schedule,
                targetExistingTable = targetExistingXiaoAiTable
            )
        } else null

        reminderStore.mergeFromSchedule(
            schedule = schedule,
            dedupMode = dedupMode,
            enabled = enableReminder,
            leadMinutes = leadMinutes
        )
        if (enableReminder) {
            val smartCfg = reminderStore.loadSmartAlarmConfig()
            if (smartCfg.morningEnabled || smartCfg.noonEnabled) {
                runCatching { DeskClockAlarmSyncer.syncToDeskClock(context, forceManual = false) }
            }
        }

        CombinedImportReport(
            scheduleName = schedule.name,
            courseCount = schedule.courses.size,
            calendarResult = calResult,
            xiaoAiResult = xiaoAiResult
        )
    }

    suspend fun listManagedCollections(): List<CalendarCollectionInfo> {
        return CalendarImporter.listManagedCollections(context)
    }

    suspend fun listAllReadableCalendars(): List<CalendarAccountInfo> {
        return CalendarImporter.listAllReadableCalendars(context)
    }

    suspend fun deleteManagedCollection(calendarId: Long): Boolean {
        return CalendarImporter.deleteCollection(context, calendarId)
    }

    suspend fun importBuiltInPreset(spec: CalendarPresetSpec): Pair<CalendarImportResult, String> {
        val (events, note) = CalendarPresetsCatalog.loadPresetEvents(spec, preferOnline = true)
        val res = CalendarImporter.importEventsAsCollection(
            context = context,
            collectionKey = spec.key,
            displayName = spec.title,
            colorInt = spec.defaultColor,
            events = events,
            reminderMinutes = 0,
            replaceExisting = true
        )
        return res to note
    }

    suspend fun importOnlineSubscription(
        url: String,
        customName: String?,
        colorInt: Int
    ): Result<CalendarImportResult> {
        return OnlineIcsFetcher.fetchEvents(url).map { (parsedName, events) ->
            val finalName = customName?.takeIf { it.isNotBlank() } ?: parsedName
            CalendarImporter.importEventsAsCollection(
                context = context,
                collectionKey = "sub_${url.trim().hashCode().toUInt()}",
                displayName = finalName,
                colorInt = colorInt,
                events = events,
                reminderMinutes = 0,
                replaceExisting = true
            )
        }
    }

    suspend fun exportCalendarToUri(
        calendarId: Long,
        calendarName: String,
        outputUri: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        val result = CalendarIcsExporter.exportCalendarToIcs(context, calendarId, calendarName).mapCatching { (ics, count) ->
            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                out.write(ics.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("无法写入目标导出文件")
            count
        }
        if (result.isFailure) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, outputUri) }
        }
        result
    }

    fun scheduleHostConfigSync() {
        val appCtx = context.applicationContext
        pendingSyncJob?.cancel()
        pendingSyncJob = HyperEnhancedApp.appScope.launch {
            delay(250L)
            val repo = HyperEnhancedRepository(appCtx)
            val latest = repo.loadPreferences()
            val synced = repo.syncHookConfigToHosts(latest)
            withContext(Dispatchers.Main) {
                hostSyncListener?.invoke(synced)
            }
        }
    }

    companion object {
        private val hostConfigMutex = Mutex()

        @Volatile
        private var pendingSyncJob: Job? = null

        @Volatile
        private var hostSyncListener: ((Boolean) -> Unit)? = null

        fun setHostSyncListener(listener: ((Boolean) -> Unit)?) {
            hostSyncListener = listener
        }

        internal fun buildHookConfigJson(updated: ModulePreferences): String {
            val systemOk = updated.globalEnabled && updated.systemMasterEnabled
            val calOk = updated.globalEnabled && updated.calendarMasterEnabled
            val xiaoAiOk = updated.globalEnabled && updated.xiaoAiMasterEnabled
            val clockOk = updated.globalEnabled && updated.deskClockMasterEnabled
            val settingsOk = updated.globalEnabled && updated.settingsMasterEnabled
            val homeOk = updated.globalEnabled && updated.miuiHomeMasterEnabled
            val secOk = updated.globalEnabled && updated.securityCenterMasterEnabled
            val scannerOk = updated.globalEnabled && updated.scannerMasterEnabled
            val contactsOk = updated.globalEnabled && updated.contactsMasterEnabled
            val fanqieOk = updated.globalEnabled && updated.fanqieMasterEnabled
            val effPasskeySystem = systemOk && updated.passkeySystemServer
            val effPasskeySettings = settingsOk && updated.passkeySettings
            val effPasskeySecurity = secOk && updated.passkeySecurityCenter
            val effPasskeyScanner = scannerOk && updated.passkeyScanner
            val anyPasskeyActive = effPasskeySystem || effPasskeySettings || effPasskeySecurity || effPasskeyScanner
            val effSuperLyricSystem = systemOk && updated.superLyricSystemServiceEnabled
            val anyMusicActive = updated.globalEnabled && HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES.any {
                it !in updated.superLyricDisabledApps
            }
            val anySuperLyricActive = effSuperLyricSystem || anyMusicActive
            val sanitizedMediaVolumeSteps = if (updated.systemMediaVolumeSteps in SUPPORTED_MEDIA_VOLUME_STEPS) {
                updated.systemMediaVolumeSteps
            } else {
                DEFAULT_MEDIA_VOLUME_STEPS
            }
            return JSONObject()
                .put(PasskeyConstants.KEY_GLOBAL_ENABLED, updated.globalEnabled)
                .put("systemMasterEnabled", updated.systemMasterEnabled)
                .put("systemMediaVolumeStepsEnabled", systemOk && updated.systemMediaVolumeStepsEnabled)
                .put("systemMediaVolumeSteps", sanitizedMediaVolumeSteps)
                .put(
                    "systemMediaVolumeSyncControlCenter",
                    systemOk && updated.systemMediaVolumeStepsEnabled && updated.systemMediaVolumeSyncControlCenter
                )
                .put("calendarMasterEnabled", updated.calendarMasterEnabled)
                .put("xiaoAiMasterEnabled", updated.xiaoAiMasterEnabled)
                .put("deskClockMasterEnabled", updated.deskClockMasterEnabled)
                .put(PasskeyConstants.KEY_PASSKEY_MASTER, anyPasskeyActive)
                .put(SuperLyricConstants.KEY_MASTER_ENABLED, anySuperLyricActive)
                .put(SuperLyricConstants.KEY_SYSTEM_SERVICE_ENABLED, effSuperLyricSystem)
                .put(SuperLyricConstants.KEY_DISABLED_APPS, JSONArray(updated.superLyricDisabledApps.sorted()))
                .put(SuperLyricConstants.KEY_LOG_LEVEL, updated.superLyricLogLevel.coerceIn(0, 3))
                .put(SuperLyricConstants.KEY_DEXKIT_CACHE_VERSION, updated.superLyricDexKitCacheVersion.coerceAtLeast(0))
                .put("settingsMasterEnabled", updated.settingsMasterEnabled)
                .put("settingsShowGoogleEntry", settingsOk && updated.settingsShowGoogleEntry)
                .put("miuiHomeMasterEnabled", updated.miuiHomeMasterEnabled)
                .put("miuiHomeFixPredictiveBack", homeOk && updated.miuiHomeFixPredictiveBack)
                .put(
                    "miuiHomePredictiveBackDistanceDp",
                    updated.miuiHomePredictiveBackDistanceDp.coerceIn(
                        MIN_PREDICTIVE_BACK_DISTANCE_DP,
                        MAX_PREDICTIVE_BACK_DISTANCE_DP
                    )
                )
                .put(
                    "miuiHomePredictiveBackCurvePercent",
                    updated.miuiHomePredictiveBackCurvePercent.coerceIn(
                        MIN_PREDICTIVE_BACK_CURVE_PERCENT,
                        MAX_PREDICTIVE_BACK_CURVE_PERCENT
                    )
                )
                .put("securityCenterMasterEnabled", updated.securityCenterMasterEnabled)
                .put("securityCenterRestoreNetworkAssistant", secOk && updated.securityCenterRestoreNetworkAssistant)
                .put("contactsMasterEnabled", updated.contactsMasterEnabled)
                .put("contactsBlockBusinessHallAds", contactsOk && updated.contactsBlockBusinessHallAds)
                .put("contactsDisableOfflineConfig", contactsOk && updated.contactsDisableOfflineConfig)
                .put(FanqieConstants.KEY_MASTER_ENABLED, updated.fanqieMasterEnabled)
                .put(FanqieConstants.KEY_BLOCK_ADS, fanqieOk && updated.fanqieBlockAds)
                .put(FanqieConstants.KEY_PURIFY_UI, fanqieOk && updated.fanqiePurifyUi)
                .put(FanqieConstants.KEY_UNLOCK_LOCAL_VIP, fanqieOk && updated.fanqieUnlockLocalVip)
                .put(FanqieConstants.KEY_ANTI_DETECT, fanqieOk && updated.fanqieAntiDetect)
                .put("calendarInjectIcsImport", calOk && updated.calendarInjectIcsImport)
                .put("calendarInjectPresets", calOk && updated.calendarInjectPresets)
                .put("calendarInjectExport", calOk && updated.calendarInjectExport)
                .put("xiaoAiReviveAcademicImport", xiaoAiOk && updated.xiaoAiReviveAcademicImport)
                .put("xiaoAiTakeoverCourseReminder", xiaoAiOk && updated.xiaoAiTakeoverCourseReminder)
                .put("xiaoAiHideMusicAds", xiaoAiOk && updated.xiaoAiHideMusicAds)
                .put("xiaoAiCustomMusicSources", xiaoAiOk && updated.xiaoAiCustomMusicSources)
                .put("xiaoAiMusicIncludePackages", JSONArray(updated.xiaoAiMusicIncludePackages.sorted()))
                .put("xiaoAiMusicExcludePackages", JSONArray(updated.xiaoAiMusicExcludePackages.sorted()))
                .put("deskClockInjectAlarmControl", clockOk && updated.deskClockInjectAlarmControl)
                .put("deskClockShowManagedAlarmHint", clockOk && updated.deskClockShowManagedAlarmHint)
                .put(PasskeyConstants.KEY_SYSTEM_SERVER, effPasskeySystem)
                .put(PasskeyConstants.KEY_SETTINGS, effPasskeySettings)
                .put(PasskeyConstants.KEY_SECURITY_CENTER, effPasskeySecurity)
                .put(PasskeyConstants.KEY_SCANNER, effPasskeyScanner)
                .toString()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun resolveFileSize(uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
        }.getOrNull()
    }
}
