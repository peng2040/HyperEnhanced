package com.hyper.enhanced.data.local

import android.content.Context
import android.content.SharedPreferences
import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.BilibiliPrefs
import com.hyper.enhanced.data.api.CoolApkPrefs
import com.hyper.enhanced.data.api.DEFAULT_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.IntentResolverPrefs
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.PreferencesDataSource
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.ics.ImportDedupMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Handles the one-time migration from legacy `passkey_master_enabled` / `superlyric_master_enabled`
 * keys into the split per-host master keys (`system_master_enabled`, `security_center_master_enabled`,
 * `scanner_master_enabled`).
 */
object LegacyPreferencesMigration {

    const val KEY_SYSTEM_MASTER = "system_master_enabled"
    const val KEY_SECURITY_CENTER_MASTER = "security_center_master_enabled"
    const val KEY_SCANNER_MASTER = "scanner_master_enabled"
    const val KEY_LEGACY_PASSKEY_MASTER = "passkey_master_enabled"
    const val KEY_LEGACY_SUPERLYRIC_MASTER = "superlyric_master_enabled"
    const val KEY_PASSKEY_SYSTEM_SERVER = "passkey_system_server"
    const val KEY_PASSKEY_SETTINGS = "passkey_settings"
    const val KEY_SUPERLYRIC_SYSTEM_SERVICE = "superlyric_system_service_enabled"
    const val KEY_SUPERLYRIC_DISABLED_APPS = "superlyric_disabled_apps"

    data class MigratedSlice(
        val systemMasterEnabled: Boolean,
        val securityCenterMasterEnabled: Boolean,
        val scannerMasterEnabled: Boolean,
        val passkeySystemServer: Boolean,
        val passkeySettings: Boolean,
        val superLyricSystemServiceEnabled: Boolean,
        val superLyricDisabledApps: Set<String>
    )

    fun readAndMigrateIfNeeded(prefs: SharedPreferences): MigratedSlice {
        val legacyPasskeyMaster = prefs.getBoolean(KEY_LEGACY_PASSKEY_MASTER, true)
        val legacySuperLyricMaster = prefs.getBoolean(KEY_LEGACY_SUPERLYRIC_MASTER, true)
        val needsMigration = !prefs.contains(KEY_SYSTEM_MASTER)
        val rawPasskeySystemServer = prefs.getBoolean(KEY_PASSKEY_SYSTEM_SERVER, true)
        val rawPasskeySettings = prefs.getBoolean(KEY_PASSKEY_SETTINGS, true)
        val rawSuperLyricSystem = prefs.getBoolean(KEY_SUPERLYRIC_SYSTEM_SERVICE, true)
        val rawSuperLyricDisabled = prefs.getStringSet(KEY_SUPERLYRIC_DISABLED_APPS, null)?.toSet() ?: emptySet()

        if (!needsMigration) {
            return MigratedSlice(
                systemMasterEnabled = prefs.getBoolean(KEY_SYSTEM_MASTER, true),
                securityCenterMasterEnabled = prefs.getBoolean(KEY_SECURITY_CENTER_MASTER, true),
                scannerMasterEnabled = prefs.getBoolean(KEY_SCANNER_MASTER, true),
                passkeySystemServer = rawPasskeySystemServer,
                passkeySettings = rawPasskeySettings,
                superLyricSystemServiceEnabled = rawSuperLyricSystem,
                superLyricDisabledApps = rawSuperLyricDisabled
            )
        }

        val systemMasterEnabled = legacyPasskeyMaster || legacySuperLyricMaster
        val securityCenterMasterEnabled = legacyPasskeyMaster
        val scannerMasterEnabled = legacyPasskeyMaster
        val passkeySystemServer = if (!legacyPasskeyMaster) false else rawPasskeySystemServer
        val passkeySettings = if (!legacyPasskeyMaster) false else rawPasskeySettings
        val superLyricSystemServiceEnabled = if (!legacySuperLyricMaster) false else rawSuperLyricSystem
        val superLyricDisabledApps = if (!legacySuperLyricMaster) {
            rawSuperLyricDisabled + HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES
        } else {
            rawSuperLyricDisabled
        }

        prefs.edit()
            .putBoolean(KEY_SYSTEM_MASTER, systemMasterEnabled)
            .putBoolean(KEY_SECURITY_CENTER_MASTER, securityCenterMasterEnabled)
            .putBoolean(KEY_SCANNER_MASTER, scannerMasterEnabled)
            .putBoolean(KEY_PASSKEY_SYSTEM_SERVER, passkeySystemServer)
            .putBoolean(KEY_PASSKEY_SETTINGS, passkeySettings)
            .putBoolean(KEY_SUPERLYRIC_SYSTEM_SERVICE, superLyricSystemServiceEnabled)
            .putStringSet(KEY_SUPERLYRIC_DISABLED_APPS, HashSet(superLyricDisabledApps))
            .apply()

        return MigratedSlice(
            systemMasterEnabled = systemMasterEnabled,
            securityCenterMasterEnabled = securityCenterMasterEnabled,
            scannerMasterEnabled = scannerMasterEnabled,
            passkeySystemServer = passkeySystemServer,
            passkeySettings = passkeySettings,
            superLyricSystemServiceEnabled = superLyricSystemServiceEnabled,
            superLyricDisabledApps = superLyricDisabledApps
        )
    }
}

/**
 * SharedPreferences-backed implementation of [PreferencesDataSource] preserving 100% of
 * existing `"hyper_enhanced_prefs"` keys and clamping rules.
 */
class SharedPrefsDataSource(
    context: Context,
    prefsName: String = PREFS_NAME,
    private val onReminderSettingsChanged: ((enabled: Boolean, leadMinutes: Int) -> Unit)? = null
) : PreferencesDataSource {

    private val prefs: SharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val _preferences = MutableStateFlow(loadInternal())

    override val preferences: StateFlow<ModulePreferences> = _preferences.asStateFlow()

    override fun load(): ModulePreferences {
        val loaded = loadInternal()
        _preferences.value = loaded
        return loaded
    }

    override fun save(updated: ModulePreferences, old: ModulePreferences?) {
        prefs.edit()
            .putBoolean("global_enabled", updated.globalEnabled)
            .putBoolean("system_master_enabled", updated.systemMasterEnabled)
            .putBoolean("system_media_volume_steps_enabled", updated.systemMediaVolumeStepsEnabled)
            .putInt(
                "system_media_volume_steps",
                HostConfigJsonCodec.sanitizeMediaVolumeSteps(updated.systemMediaVolumeSteps)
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
                HostConfigJsonCodec.coercePredictiveBackDistanceDp(updated.miuiHomePredictiveBackDistanceDp)
            )
            .putInt(
                "miui_home_predictive_back_curve_percent",
                HostConfigJsonCodec.coercePredictiveBackCurvePercent(updated.miuiHomePredictiveBackCurvePercent)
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
            .putInt("legal_accepted_version", updated.legalAcceptedVersion)
            .putBoolean("onboarding_completed", updated.onboardingCompleted)
            .putBoolean("dev_options_unlocked", updated.developerOptionsUnlocked)
            .putBoolean("dev_show_debug_floating_button", updated.showDebugFloatingButton)
            .putInt("dev_main_log_level", updated.mainLogLevel.coerceIn(0, 3))
            .putBoolean("dev_host_verbose_log_enabled", updated.hostVerboseLogEnabled)
            .putLong("dev_host_verbose_log_expires_at_ms", updated.hostVerboseLogExpiresAtMs.coerceAtLeast(0L))
            .putString("sysui_icons_prefs_json", SystemUiIconsPrefs.toStorageJson(updated.systemUiIcons))
            .putBoolean("coolapk_master_enabled", updated.coolapk.coolapkMasterEnabled)
            .putBoolean("coolapk_remove_splash_ads", updated.coolapk.coolapkRemoveSplashAds)
            .putBoolean("coolapk_remove_feed_sponsor", updated.coolapk.coolapkRemoveFeedSponsor)
            .putBoolean("coolapk_remove_reply_sponsor", updated.coolapk.coolapkRemoveReplySponsor)
            .putBoolean("coolapk_remove_detail_sponsor", updated.coolapk.coolapkRemoveDetailSponsor)
            .putBoolean("coolapk_remove_related_data", updated.coolapk.coolapkRemoveRelatedData)
            .putBoolean("coolapk_remove_same_topic_feed", updated.coolapk.coolapkRemoveSameTopicFeed)
            .putBoolean("coolapk_remove_topic_device_recommend", updated.coolapk.coolapkRemoveTopicDeviceRecommend)
            .putBoolean("coolapk_remove_auto_comment", updated.coolapk.coolapkRemoveAutoComment)
            .putBoolean("coolapk_remove_search_hot_words", updated.coolapk.coolapkRemoveSearchHotWords)
            .putBoolean("coolapk_remove_search_hot_rankings", updated.coolapk.coolapkRemoveSearchHotRankings)
            .putBoolean("coolapk_block_self_update", updated.coolapk.coolapkBlockSelfUpdate)
            .putInt(
                "coolapk_hidden_bottom_nav_mask",
                HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(updated.coolapk.coolapkHiddenBottomNavMask)
            )
            .putBoolean("bilibili_master_enabled", updated.bilibili.bilibiliMasterEnabled)
            .putBoolean("bilibili_remove_splash_ads", updated.bilibili.bilibiliRemoveSplashAds)
            .putBoolean("bilibili_remove_feed_ads", updated.bilibili.bilibiliRemoveFeedAds)
            .putBoolean("bilibili_remove_dynamic_search_ads", updated.bilibili.bilibiliRemoveDynamicSearchAds)
            .putBoolean("bilibili_remove_player_detail_ads", updated.bilibili.bilibiliRemovePlayerDetailAds)
            .putBoolean("feature_system_tweaks_master_enabled", updated.systemTweaksMasterEnabled)
            .putBoolean("feature_system_purify_master_enabled", updated.systemPurifyMasterEnabled)
            .putBoolean("feature_schedule_master_enabled", updated.scheduleMasterEnabled)
            .putBoolean("feature_intent_resolver_master_enabled", updated.intentResolver.intentResolverMasterEnabled)
            .putString("intent_resolver_prefs_json", IntentResolverPrefs.toStorageJson(updated.intentResolver))
            .apply()

        _preferences.value = updated.copy(
            systemMediaVolumeSteps = HostConfigJsonCodec.sanitizeMediaVolumeSteps(updated.systemMediaVolumeSteps),
            superLyricLogLevel = updated.superLyricLogLevel.coerceIn(0, 3),
            superLyricDexKitCacheVersion = updated.superLyricDexKitCacheVersion.coerceAtLeast(0),
            miuiHomePredictiveBackDistanceDp = HostConfigJsonCodec.coercePredictiveBackDistanceDp(
                updated.miuiHomePredictiveBackDistanceDp
            ),
            miuiHomePredictiveBackCurvePercent = HostConfigJsonCodec.coercePredictiveBackCurvePercent(
                updated.miuiHomePredictiveBackCurvePercent
            ),
            leadMinutes = updated.leadMinutes.coerceIn(1, 180),
            monetKeyColorIndex = updated.monetKeyColorIndex.coerceIn(0, 7),
            monetPaletteStyle = updated.monetPaletteStyle.coerceAtLeast(0),
            monetColorSpec = updated.monetColorSpec.coerceIn(0, 1),
            dynamicLogoOpacityPercent = updated.dynamicLogoOpacityPercent.coerceIn(0, 100),
            uiScalePercent = updated.uiScalePercent.coerceIn(85, 110),
            mainLogLevel = updated.mainLogLevel.coerceIn(0, 3),
            hostVerboseLogExpiresAtMs = updated.hostVerboseLogExpiresAtMs.coerceAtLeast(0L),
            coolapk = updated.coolapk.copy(
                coolapkHiddenBottomNavMask = HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(
                    updated.coolapk.coolapkHiddenBottomNavMask
                )
            )
        )

        if (HostConfigJsonCodec.hasReminderConfigChanged(old, updated)) {
            onReminderSettingsChanged?.invoke(updated.enableModuleReminder, updated.leadMinutes.coerceIn(1, 180))
        }
    }

    private fun loadInternal(): ModulePreferences {
        val modeName = prefs.getString("dedup_mode", ImportDedupMode.REPLACE_BY_UID_OR_SOURCE.name)
        val mode = runCatching { ImportDedupMode.valueOf(modeName.orEmpty()) }
            .getOrDefault(ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
        val themeModeName = prefs.getString("theme_mode", AppThemeMode.SYSTEM.name)
        val themeMode = runCatching { AppThemeMode.valueOf(themeModeName.orEmpty()) }
            .getOrDefault(AppThemeMode.SYSTEM)
        val migrated = LegacyPreferencesMigration.readAndMigrateIfNeeded(prefs)
        val legacyPasskeyMaster = prefs.getBoolean(LegacyPreferencesMigration.KEY_LEGACY_PASSKEY_MASTER, true)
        val legacySuperLyricMaster = prefs.getBoolean(LegacyPreferencesMigration.KEY_LEGACY_SUPERLYRIC_MASTER, true)

        return ModulePreferences(
            globalEnabled = prefs.getBoolean("global_enabled", true),
            systemMasterEnabled = migrated.systemMasterEnabled,
            systemMediaVolumeStepsEnabled = prefs.getBoolean("system_media_volume_steps_enabled", false),
            systemMediaVolumeSteps = HostConfigJsonCodec.sanitizeMediaVolumeSteps(
                prefs.getInt("system_media_volume_steps", DEFAULT_MEDIA_VOLUME_STEPS)
            ),
            systemMediaVolumeSyncControlCenter = prefs.getBoolean("system_media_volume_sync_control_center", true),
            calendarMasterEnabled = prefs.getBoolean("cal_master_enabled", true),
            xiaoAiMasterEnabled = prefs.getBoolean("xiaoai_master_enabled", true),
            deskClockMasterEnabled = prefs.getBoolean("deskclock_master_enabled", true),
            securityCenterMasterEnabled = migrated.securityCenterMasterEnabled,
            securityCenterRestoreNetworkAssistant = prefs.getBoolean("security_center_restore_network_assistant", true),
            scannerMasterEnabled = migrated.scannerMasterEnabled,
            contactsMasterEnabled = prefs.getBoolean("contacts_master_enabled", true),
            contactsBlockBusinessHallAds = prefs.getBoolean("contacts_block_business_hall_ads", true),
            contactsDisableOfflineConfig = prefs.getBoolean("contacts_disable_offline_config", true),
            passkeyMasterEnabled = legacyPasskeyMaster,
            superLyricMasterEnabled = legacySuperLyricMaster,
            superLyricSystemServiceEnabled = migrated.superLyricSystemServiceEnabled,
            superLyricDisabledApps = migrated.superLyricDisabledApps,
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
            passkeySystemServer = migrated.passkeySystemServer,
            passkeySettings = migrated.passkeySettings,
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
            legalAcceptedVersion = prefs.getInt(
                "legal_accepted_version",
                if (prefs.getBoolean("legal_accepted", false)) 1 else 0
            ),
            onboardingCompleted = prefs.getBoolean("onboarding_completed", false),
            developerOptionsUnlocked = prefs.getBoolean("dev_options_unlocked", false),
            showDebugFloatingButton = prefs.getBoolean("dev_show_debug_floating_button", false),
            mainLogLevel = prefs.getInt("dev_main_log_level", 0).coerceIn(0, 3),
            hostVerboseLogEnabled = prefs.getBoolean("dev_host_verbose_log_enabled", false),
            hostVerboseLogExpiresAtMs = prefs.getLong("dev_host_verbose_log_expires_at_ms", 0L).coerceAtLeast(0L),
            systemUiIcons = SystemUiIconsPrefs.fromStorageJson(prefs.getString("sysui_icons_prefs_json", null)),
            coolapk = CoolApkPrefs(
                coolapkMasterEnabled = prefs.getBoolean("coolapk_master_enabled", true),
                coolapkRemoveSplashAds = prefs.getBoolean("coolapk_remove_splash_ads", true),
                coolapkRemoveFeedSponsor = prefs.getBoolean("coolapk_remove_feed_sponsor", true),
                coolapkRemoveReplySponsor = prefs.getBoolean("coolapk_remove_reply_sponsor", true),
                coolapkRemoveDetailSponsor = prefs.getBoolean("coolapk_remove_detail_sponsor", false),
                coolapkRemoveRelatedData = prefs.getBoolean("coolapk_remove_related_data", false),
                coolapkRemoveSameTopicFeed = prefs.getBoolean("coolapk_remove_same_topic_feed", false),
                coolapkRemoveTopicDeviceRecommend = prefs.getBoolean("coolapk_remove_topic_device_recommend", false),
                coolapkRemoveAutoComment = prefs.getBoolean("coolapk_remove_auto_comment", false),
                coolapkRemoveSearchHotWords = prefs.getBoolean("coolapk_remove_search_hot_words", false),
                coolapkRemoveSearchHotRankings = prefs.getBoolean("coolapk_remove_search_hot_rankings", false),
                coolapkBlockSelfUpdate = prefs.getBoolean("coolapk_block_self_update", false),
                coolapkHiddenBottomNavMask = HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(
                    prefs.getInt("coolapk_hidden_bottom_nav_mask", 0)
                )
            ),
            bilibili = BilibiliPrefs(
                bilibiliMasterEnabled = prefs.getBoolean("bilibili_master_enabled", true),
                bilibiliRemoveSplashAds = prefs.getBoolean("bilibili_remove_splash_ads", true),
                bilibiliRemoveFeedAds = prefs.getBoolean("bilibili_remove_feed_ads", true),
                bilibiliRemoveDynamicSearchAds = prefs.getBoolean("bilibili_remove_dynamic_search_ads", true),
                bilibiliRemovePlayerDetailAds = prefs.getBoolean("bilibili_remove_player_detail_ads", true)
            ),
            systemTweaksMasterEnabled = prefs.getBoolean("feature_system_tweaks_master_enabled", true),
            systemPurifyMasterEnabled = prefs.getBoolean("feature_system_purify_master_enabled", true),
            scheduleMasterEnabled = prefs.getBoolean("feature_schedule_master_enabled", true),
            intentResolver = IntentResolverPrefs.fromStorageJson(
                raw = prefs.getString("intent_resolver_prefs_json", null),
                legacyMasterEnabled = prefs.getBoolean("feature_intent_resolver_master_enabled", false)
            )
        )
    }

    companion object {
        const val PREFS_NAME = "hyper_enhanced_prefs"
    }
}
