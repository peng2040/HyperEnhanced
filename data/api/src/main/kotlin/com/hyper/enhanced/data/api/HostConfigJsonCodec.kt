package com.hyper.enhanced.data.api

import com.hyper.enhanced.data.api.HostCatalogRegistry.HookJsonKeys
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single codec responsible for serializing [ModulePreferences] into the exact 45-key
 * `hyper_enhanced_hook_config.json` payload consumed by Kotlin hooks and native
 * `home_runtime.cpp` (5 keys: globalEnabled, miuiHomeMasterEnabled, miuiHomeFixPredictiveBack,
 * miuiHomePredictiveBackDistanceDp, miuiHomePredictiveBackCurvePercent).
 */
object HostConfigJsonCodec {

    fun sanitizeMediaVolumeSteps(steps: Int): Int =
        if (steps in SUPPORTED_MEDIA_VOLUME_STEPS) steps else DEFAULT_MEDIA_VOLUME_STEPS

    fun coercePredictiveBackDistanceDp(dp: Int): Int =
        dp.coerceIn(MIN_PREDICTIVE_BACK_DISTANCE_DP, MAX_PREDICTIVE_BACK_DISTANCE_DP)

    fun coercePredictiveBackCurvePercent(percent: Int): Int =
        percent.coerceIn(MIN_PREDICTIVE_BACK_CURVE_PERCENT, MAX_PREDICTIVE_BACK_CURVE_PERCENT)

    fun buildHookConfigJsonObject(updated: ModulePreferences): JSONObject {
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
        val anyMusicActive = updated.globalEnabled && HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.any {
            it !in updated.superLyricDisabledApps
        }
        val anySuperLyricActive = effSuperLyricSystem || anyMusicActive
        val sanitizedMediaVolumeSteps = sanitizeMediaVolumeSteps(updated.systemMediaVolumeSteps)

        return JSONObject()
            .put(HookJsonKeys.GLOBAL_ENABLED, updated.globalEnabled)
            .put(HookJsonKeys.SYSTEM_MASTER_ENABLED, updated.systemMasterEnabled)
            .put(HookJsonKeys.SYSTEM_MEDIA_VOLUME_STEPS_ENABLED, systemOk && updated.systemMediaVolumeStepsEnabled)
            .put(HookJsonKeys.SYSTEM_MEDIA_VOLUME_STEPS, sanitizedMediaVolumeSteps)
            .put(
                HookJsonKeys.SYSTEM_MEDIA_VOLUME_SYNC_CONTROL_CENTER,
                systemOk && updated.systemMediaVolumeStepsEnabled && updated.systemMediaVolumeSyncControlCenter
            )
            .put(HookJsonKeys.CALENDAR_MASTER_ENABLED, updated.calendarMasterEnabled)
            .put(HookJsonKeys.XIAOAI_MASTER_ENABLED, updated.xiaoAiMasterEnabled)
            .put(HookJsonKeys.DESKCLOCK_MASTER_ENABLED, updated.deskClockMasterEnabled)
            .put(HookJsonKeys.PASSKEY_MASTER_ENABLED, anyPasskeyActive)
            .put(HookJsonKeys.SUPERLYRIC_MASTER_ENABLED, anySuperLyricActive)
            .put(HookJsonKeys.SUPERLYRIC_SYSTEM_SERVICE_ENABLED, effSuperLyricSystem)
            .put(HookJsonKeys.SUPERLYRIC_DISABLED_APPS, JSONArray(updated.superLyricDisabledApps.sorted()))
            .put(HookJsonKeys.SUPERLYRIC_LOG_LEVEL, updated.superLyricLogLevel.coerceIn(0, 3))
            .put(HookJsonKeys.SUPERLYRIC_DEXKIT_CACHE_VERSION, updated.superLyricDexKitCacheVersion.coerceAtLeast(0))
            .put(HookJsonKeys.SETTINGS_MASTER_ENABLED, updated.settingsMasterEnabled)
            .put(HookJsonKeys.SETTINGS_SHOW_GOOGLE_ENTRY, settingsOk && updated.settingsShowGoogleEntry)
            .put(HookJsonKeys.MIUI_HOME_MASTER_ENABLED, updated.miuiHomeMasterEnabled)
            .put(HookJsonKeys.MIUI_HOME_FIX_PREDICTIVE_BACK, homeOk && updated.miuiHomeFixPredictiveBack)
            .put(
                HookJsonKeys.MIUI_HOME_PREDICTIVE_BACK_DISTANCE_DP,
                coercePredictiveBackDistanceDp(updated.miuiHomePredictiveBackDistanceDp)
            )
            .put(
                HookJsonKeys.MIUI_HOME_PREDICTIVE_BACK_CURVE_PERCENT,
                coercePredictiveBackCurvePercent(updated.miuiHomePredictiveBackCurvePercent)
            )
            .put(HookJsonKeys.SECURITY_CENTER_MASTER_ENABLED, updated.securityCenterMasterEnabled)
            .put(
                HookJsonKeys.SECURITY_CENTER_RESTORE_NETWORK_ASSISTANT,
                secOk && updated.securityCenterRestoreNetworkAssistant
            )
            .put(HookJsonKeys.CONTACTS_MASTER_ENABLED, updated.contactsMasterEnabled)
            .put(HookJsonKeys.CONTACTS_BLOCK_BUSINESS_HALL_ADS, contactsOk && updated.contactsBlockBusinessHallAds)
            .put(HookJsonKeys.CONTACTS_DISABLE_OFFLINE_CONFIG, contactsOk && updated.contactsDisableOfflineConfig)
            .put(HookJsonKeys.FANQIE_MASTER_ENABLED, updated.fanqieMasterEnabled)
            .put(HookJsonKeys.FANQIE_BLOCK_ADS, fanqieOk && updated.fanqieBlockAds)
            .put(HookJsonKeys.FANQIE_PURIFY_UI, fanqieOk && updated.fanqiePurifyUi)
            .put(HookJsonKeys.FANQIE_UNLOCK_LOCAL_VIP, fanqieOk && updated.fanqieUnlockLocalVip)
            .put(HookJsonKeys.FANQIE_ANTI_DETECT, fanqieOk && updated.fanqieAntiDetect)
            .put(HookJsonKeys.CALENDAR_INJECT_ICS_IMPORT, calOk && updated.calendarInjectIcsImport)
            .put(HookJsonKeys.CALENDAR_INJECT_PRESETS, calOk && updated.calendarInjectPresets)
            .put(HookJsonKeys.CALENDAR_INJECT_EXPORT, calOk && updated.calendarInjectExport)
            .put(HookJsonKeys.XIAOAI_REVIVE_ACADEMIC_IMPORT, xiaoAiOk && updated.xiaoAiReviveAcademicImport)
            .put(HookJsonKeys.XIAOAI_TAKEOVER_COURSE_REMINDER, xiaoAiOk && updated.xiaoAiTakeoverCourseReminder)
            .put(HookJsonKeys.XIAOAI_HIDE_MUSIC_ADS, xiaoAiOk && updated.xiaoAiHideMusicAds)
            .put(HookJsonKeys.XIAOAI_CUSTOM_MUSIC_SOURCES, xiaoAiOk && updated.xiaoAiCustomMusicSources)
            .put(
                HookJsonKeys.XIAOAI_MUSIC_INCLUDE_PACKAGES,
                JSONArray(updated.xiaoAiMusicIncludePackages.sorted())
            )
            .put(
                HookJsonKeys.XIAOAI_MUSIC_EXCLUDE_PACKAGES,
                JSONArray(updated.xiaoAiMusicExcludePackages.sorted())
            )
            .put(HookJsonKeys.DESKCLOCK_INJECT_ALARM_CONTROL, clockOk && updated.deskClockInjectAlarmControl)
            .put(HookJsonKeys.DESKCLOCK_SHOW_MANAGED_ALARM_HINT, clockOk && updated.deskClockShowManagedAlarmHint)
            .put(HookJsonKeys.PASSKEY_SYSTEM_SERVER, effPasskeySystem)
            .put(HookJsonKeys.PASSKEY_SETTINGS, effPasskeySettings)
            .put(HookJsonKeys.PASSKEY_SECURITY_CENTER, effPasskeySecurity)
            .put(HookJsonKeys.PASSKEY_SCANNER, effPasskeyScanner)
    }

    fun buildHookConfigJson(updated: ModulePreferences): String =
        buildHookConfigJsonObject(updated).toString()

    fun hasNonThemeConfigChanged(old: ModulePreferences, new: ModulePreferences): Boolean {
        return old.importToCalendar != new.importToCalendar ||
            old.importToXiaoAi != new.importToXiaoAi ||
            old.enableModuleReminder != new.enableModuleReminder ||
            old.leadMinutes != new.leadMinutes ||
            old.dedupMode != new.dedupMode
    }

    fun hasReminderConfigChanged(old: ModulePreferences?, new: ModulePreferences): Boolean {
        return old == null ||
            old.enableModuleReminder != new.enableModuleReminder ||
            old.leadMinutes != new.leadMinutes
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
}
