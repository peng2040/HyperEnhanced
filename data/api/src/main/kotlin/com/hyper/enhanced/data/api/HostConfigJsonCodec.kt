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

    fun sanitizeCoolApkBottomNavMask(mask: Int): Int {
        val masked = mask and COOLAPK_NAV_ALL_BITS
        return if ((masked and COOLAPK_NAV_PAGE_BITS) == COOLAPK_NAV_PAGE_BITS) 0 else masked
    }

    private const val COOLAPK_NAV_ALL_BITS = 31
    private const val COOLAPK_NAV_PAGE_BITS = 27

    fun buildHookConfigJsonObject(updated: ModulePreferences): JSONObject {
        val systemOk = updated.globalEnabled && updated.systemMasterEnabled
        val tweaksOk = updated.globalEnabled && updated.systemTweaksMasterEnabled
        val purifyOk = updated.globalEnabled && updated.systemPurifyMasterEnabled
        val scheduleOk = updated.globalEnabled && updated.scheduleMasterEnabled
        val passkeyOk = updated.globalEnabled && updated.passkeyMasterEnabled
        val superLyricOk = updated.globalEnabled && updated.superLyricMasterEnabled
        val calOk = updated.globalEnabled && updated.calendarMasterEnabled
        val xiaoAiOk = updated.globalEnabled && updated.xiaoAiMasterEnabled
        val clockOk = updated.globalEnabled && updated.deskClockMasterEnabled
        val settingsOk = updated.globalEnabled && updated.settingsMasterEnabled
        val homeOk = updated.globalEnabled && updated.miuiHomeMasterEnabled
        val secOk = updated.globalEnabled && updated.securityCenterMasterEnabled
        val scannerOk = updated.globalEnabled && updated.scannerMasterEnabled
        val contactsOk = updated.globalEnabled && updated.contactsMasterEnabled
        val fanqieOk = updated.globalEnabled && updated.fanqieMasterEnabled
        val effPasskeySystem = systemOk && passkeyOk && updated.passkeySystemServer
        val effPasskeySettings = settingsOk && passkeyOk && updated.passkeySettings
        val effPasskeySecurity = secOk && passkeyOk && updated.passkeySecurityCenter
        val effPasskeyScanner = scannerOk && passkeyOk && updated.passkeyScanner
        val anyPasskeyActive = effPasskeySystem || effPasskeySettings || effPasskeySecurity || effPasskeyScanner
        val effSuperLyricSystem = systemOk && superLyricOk && updated.superLyricSystemServiceEnabled
        val anyMusicActive = updated.globalEnabled && HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.any {
            it !in updated.superLyricDisabledApps
        }
        val anySuperLyricActive = effSuperLyricSystem || anyMusicActive
        val sanitizedMediaVolumeSteps = sanitizeMediaVolumeSteps(updated.systemMediaVolumeSteps)

        val obj = JSONObject()
            .put(HookJsonKeys.GLOBAL_ENABLED, updated.globalEnabled)
            .put(HookJsonKeys.SYSTEM_MASTER_ENABLED, updated.systemMasterEnabled)
            .put(HookJsonKeys.SYSTEM_MEDIA_VOLUME_STEPS_ENABLED, systemOk && tweaksOk && updated.systemMediaVolumeStepsEnabled)
            .put(HookJsonKeys.SYSTEM_MEDIA_VOLUME_STEPS, sanitizedMediaVolumeSteps)
            .put(
                HookJsonKeys.SYSTEM_MEDIA_VOLUME_SYNC_CONTROL_CENTER,
                systemOk && tweaksOk && updated.systemMediaVolumeStepsEnabled && updated.systemMediaVolumeSyncControlCenter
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
            .put(HookJsonKeys.SETTINGS_SHOW_GOOGLE_ENTRY, settingsOk && tweaksOk && updated.settingsShowGoogleEntry)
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
                secOk && purifyOk && updated.securityCenterRestoreNetworkAssistant
            )
            .put(HookJsonKeys.CONTACTS_MASTER_ENABLED, updated.contactsMasterEnabled)
            .put(HookJsonKeys.CONTACTS_BLOCK_BUSINESS_HALL_ADS, contactsOk && purifyOk && updated.contactsBlockBusinessHallAds)
            .put(HookJsonKeys.CONTACTS_DISABLE_OFFLINE_CONFIG, contactsOk && purifyOk && updated.contactsDisableOfflineConfig)
            .put(HookJsonKeys.FANQIE_MASTER_ENABLED, updated.fanqieMasterEnabled)
            .put(HookJsonKeys.FANQIE_BLOCK_ADS, fanqieOk && updated.fanqieBlockAds)
            .put(HookJsonKeys.FANQIE_PURIFY_UI, fanqieOk && updated.fanqiePurifyUi)
            .put(HookJsonKeys.FANQIE_UNLOCK_LOCAL_VIP, fanqieOk && updated.fanqieUnlockLocalVip)
            .put(HookJsonKeys.FANQIE_ANTI_DETECT, fanqieOk && updated.fanqieAntiDetect)
            .put(HookJsonKeys.CALENDAR_INJECT_ICS_IMPORT, calOk && scheduleOk && updated.calendarInjectIcsImport)
            .put(HookJsonKeys.CALENDAR_INJECT_PRESETS, calOk && scheduleOk && updated.calendarInjectPresets)
            .put(HookJsonKeys.CALENDAR_INJECT_EXPORT, calOk && scheduleOk && updated.calendarInjectExport)
            .put(HookJsonKeys.XIAOAI_REVIVE_ACADEMIC_IMPORT, xiaoAiOk && scheduleOk && updated.xiaoAiReviveAcademicImport)
            .put(HookJsonKeys.XIAOAI_TAKEOVER_COURSE_REMINDER, xiaoAiOk && scheduleOk && updated.xiaoAiTakeoverCourseReminder)
            .put(HookJsonKeys.XIAOAI_HIDE_MUSIC_ADS, xiaoAiOk && purifyOk && updated.xiaoAiHideMusicAds)
            .put(HookJsonKeys.XIAOAI_CUSTOM_MUSIC_SOURCES, xiaoAiOk && purifyOk && updated.xiaoAiCustomMusicSources)
            .put(
                HookJsonKeys.XIAOAI_MUSIC_INCLUDE_PACKAGES,
                JSONArray(updated.xiaoAiMusicIncludePackages.sorted())
            )
            .put(
                HookJsonKeys.XIAOAI_MUSIC_EXCLUDE_PACKAGES,
                JSONArray(updated.xiaoAiMusicExcludePackages.sorted())
            )
            .put(HookJsonKeys.DESKCLOCK_INJECT_ALARM_CONTROL, clockOk && scheduleOk && updated.deskClockInjectAlarmControl)
            .put(HookJsonKeys.DESKCLOCK_SHOW_MANAGED_ALARM_HINT, clockOk && scheduleOk && updated.deskClockShowManagedAlarmHint)
            .put(HookJsonKeys.PASSKEY_SYSTEM_SERVER, effPasskeySystem)
            .put(HookJsonKeys.PASSKEY_SETTINGS, effPasskeySettings)
            .put(HookJsonKeys.PASSKEY_SECURITY_CENTER, effPasskeySecurity)
            .put(HookJsonKeys.PASSKEY_SCANNER, effPasskeyScanner)
            .put(HookJsonKeys.HOST_VERBOSE_LOG_ENABLED, updated.globalEnabled && updated.hostVerboseLogEnabled)
            .put(
                HookJsonKeys.HOST_VERBOSE_LOG_EXPIRES_AT_MS,
                if (updated.globalEnabled && updated.hostVerboseLogEnabled) {
                    updated.hostVerboseLogExpiresAtMs.coerceAtLeast(0L)
                } else {
                    0L
                }
            )
        val sysUiOk = updated.globalEnabled && updated.systemUiIcons.systemUiMasterEnabled
        val coolapk = updated.coolapk
        val coolapkOk = updated.globalEnabled && coolapk.coolapkMasterEnabled
        val bili = updated.bilibili
        val biliOk = updated.globalEnabled && bili.bilibiliMasterEnabled
        val ir = updated.intentResolver
        val irOk = updated.globalEnabled && ir.intentResolverMasterEnabled
        writeSystemUiIconsInto(obj, updated.systemUiIcons, effectiveEnabled = sysUiOk)
        obj
            .put(HookJsonKeys.COOLAPK_MASTER_ENABLED, coolapk.coolapkMasterEnabled)
            .put(HookJsonKeys.COOLAPK_REMOVE_SPLASH_ADS, coolapkOk && coolapk.coolapkRemoveSplashAds)
            .put(HookJsonKeys.COOLAPK_REMOVE_FEED_SPONSOR, coolapkOk && coolapk.coolapkRemoveFeedSponsor)
            .put(HookJsonKeys.COOLAPK_REMOVE_REPLY_SPONSOR, coolapkOk && coolapk.coolapkRemoveReplySponsor)
            .put(HookJsonKeys.COOLAPK_REMOVE_DETAIL_SPONSOR, coolapkOk && coolapk.coolapkRemoveDetailSponsor)
            .put(HookJsonKeys.COOLAPK_REMOVE_RELATED_DATA, coolapkOk && coolapk.coolapkRemoveRelatedData)
            .put(HookJsonKeys.COOLAPK_REMOVE_SAME_TOPIC_FEED, coolapkOk && coolapk.coolapkRemoveSameTopicFeed)
            .put(HookJsonKeys.COOLAPK_REMOVE_TOPIC_DEVICE_RECOMMEND, coolapkOk && coolapk.coolapkRemoveTopicDeviceRecommend)
            .put(HookJsonKeys.COOLAPK_REMOVE_AUTO_COMMENT, coolapkOk && coolapk.coolapkRemoveAutoComment)
            .put(HookJsonKeys.COOLAPK_REMOVE_SEARCH_HOT_WORDS, coolapkOk && coolapk.coolapkRemoveSearchHotWords)
            .put(HookJsonKeys.COOLAPK_REMOVE_SEARCH_HOT_RANKINGS, coolapkOk && coolapk.coolapkRemoveSearchHotRankings)
            .put(HookJsonKeys.COOLAPK_BLOCK_SELF_UPDATE, coolapkOk && coolapk.coolapkBlockSelfUpdate)
            .put(
                HookJsonKeys.COOLAPK_HIDDEN_BOTTOM_NAV_MASK,
                if (coolapkOk) sanitizeCoolApkBottomNavMask(coolapk.coolapkHiddenBottomNavMask) else 0
            )
            .put(HookJsonKeys.BILIBILI_MASTER_ENABLED, bili.bilibiliMasterEnabled)
            .put(HookJsonKeys.BILIBILI_REMOVE_SPLASH_ADS, biliOk && bili.bilibiliRemoveSplashAds)
            .put(HookJsonKeys.BILIBILI_REMOVE_FEED_ADS, biliOk && bili.bilibiliRemoveFeedAds)
            .put(HookJsonKeys.BILIBILI_REMOVE_DYNAMIC_SEARCH_ADS, biliOk && bili.bilibiliRemoveDynamicSearchAds)
            .put(HookJsonKeys.BILIBILI_REMOVE_PLAYER_DETAIL_ADS, biliOk && bili.bilibiliRemovePlayerDetailAds)
            .put(HookJsonKeys.INTENT_RESOLVER_MASTER_ENABLED, ir.intentResolverMasterEnabled)
            .put(HookJsonKeys.INTENT_RESOLVER_BYPASS_APP_LINK_VERIFY, irOk && ir.bypassAppLinkVerify)
            .put(HookJsonKeys.INTENT_RESOLVER_BYPASS_FORCE_MI_APP_STORE, irOk && ir.bypassForceMiAppStore)
            .put(HookJsonKeys.INTENT_RESOLVER_STRIP_TRACKING_PARAMS, irOk && ir.stripTrackingParams)
            .put(HookJsonKeys.INTENT_RESOLVER_BYPASS_WAKE_PATH, irOk && ir.bypassWakePathChecker)
            .put(
                HookJsonKeys.INTENT_RESOLVER_HIDDEN_SHARE_PACKAGES,
                if (irOk) JSONArray(ir.hiddenSharePackages.map { it.trim() }.filter { it.isNotEmpty() }.sorted()) else JSONArray()
            )
            .put(
                HookJsonKeys.INTENT_RESOLVER_HIDDEN_OPEN_PACKAGES,
                if (irOk) JSONArray(ir.hiddenOpenPackages.map { it.trim() }.filter { it.isNotEmpty() }.sorted()) else JSONArray()
            )
            .put(HookJsonKeys.INTENT_RESOLVER_ALLOW_PROTECTED_SCHEMES, irOk && ir.allowProtectedSystemSchemes)
            .put(
                HookJsonKeys.INTENT_RESOLVER_SCHEME_RULES,
                if (irOk) IntentResolverPrefs.rulesToJsonArray(ir.schemeRules, ir.allowProtectedSystemSchemes) else JSONArray()
            )
            .put(HookJsonKeys.INTENT_RESOLVER_UI_HIDE_MISHARE, irOk && ir.uiHideMiShare)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_HIDE_DIRECT_SHARE, irOk && ir.uiHideDirectShare)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_HIDE_RESOLVER_RECOMMEND, irOk && ir.uiHideResolverRecommend)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_HIDE_TAP_SHARE, irOk && ir.uiHideTapShare)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_DISABLE_MI_APP_STORE_INTERCEPT, irOk && ir.uiDisableMiAppStoreIntercept)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_USE_AOSP_STYLE, irOk && ir.uiUseAospStyle)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_EXPAND_ALL_APPS, irOk && ir.uiExpandAllApps)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_DISABLE_AUTO_LAUNCH_SINGLE, irOk && ir.uiDisableAutoLaunchSingle)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_SHOW_TARGET_PACKAGE_INFO, irOk && ir.uiShowTargetPackageInfo)
            .put(HookJsonKeys.INTENT_RESOLVER_UI_SHOW_INTENT_DEBUG_BANNER, irOk && ir.uiShowIntentDebugBanner)
            .put(
                HookJsonKeys.INTENT_RESOLVER_UI_PINNED_PACKAGES,
                if (irOk) JSONArray(IntentResolverPrefs.normalizeOrderedList(ir.uiPinnedPackages)) else JSONArray()
            )
        return obj
    }

    internal fun writeSystemUiIconsInto(
        target: JSONObject,
        prefs: SystemUiIconsPrefs,
        effectiveEnabled: Boolean
    ): JSONObject = target
        .put(HookJsonKeys.SYSTEMUI_MASTER_ENABLED, prefs.systemUiMasterEnabled)
        .put(HookJsonKeys.SYSUI_ICON_IGNORE_SYS_SETTINGS, effectiveEnabled && prefs.ignoreSysSettings)
        .put(HookJsonKeys.SYSUI_ICON_PRIVACY_PROMPT_MODE, if (effectiveEnabled) prefs.privacyPromptMode.coerceIn(0, 2) else 0)
        .put(HookJsonKeys.SYSUI_ICON_POSITION_MODE, if (effectiveEnabled) prefs.iconPositionMode.coerceIn(0, 2) else 0)
        .put(HookJsonKeys.SYSUI_ICON_POSITION_CUSTOM, JSONArray(prefs.iconPositionCustom))
        .put(HookJsonKeys.SYSUI_ICON_POSITION_REORDER, effectiveEnabled && prefs.iconPositionReorder)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_NO_SIM, if (effectiveEnabled) prefs.slotNoSim.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_AIRPLANE, if (effectiveEnabled) prefs.slotAirplane.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_WIFI, if (effectiveEnabled) prefs.slotWifi.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_HOTSPOT, if (effectiveEnabled) prefs.slotHotspot.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_VPN, if (effectiveEnabled) prefs.slotVpn.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_NET_SPEED, if (effectiveEnabled) prefs.slotNetSpeed.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_BLUETOOTH, if (effectiveEnabled) prefs.slotBluetooth.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_BLUETOOTH_BATTERY, if (effectiveEnabled) prefs.slotBluetoothBattery.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_HANDLE_BATTERY, if (effectiveEnabled) prefs.slotHandleBattery.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_NFC, if (effectiveEnabled) prefs.slotNfc.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_HEADSET, if (effectiveEnabled) prefs.slotHeadset.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_LOCATION, if (effectiveEnabled) prefs.slotLocation.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_WIRELESS_HEADSET, if (effectiveEnabled) prefs.slotWirelessHeadset.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_PHONE, if (effectiveEnabled) prefs.slotPhone.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_PAD, if (effectiveEnabled) prefs.slotPad.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_PC, if (effectiveEnabled) prefs.slotPc.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_SOUND_BOX_GROUP, if (effectiveEnabled) prefs.slotSoundBoxGroup.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_STEREO, if (effectiveEnabled) prefs.slotStereo.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_SOUND_BOX_SCREEN, if (effectiveEnabled) prefs.slotSoundBoxScreen.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_SOUND_BOX, if (effectiveEnabled) prefs.slotSoundBox.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_TV, if (effectiveEnabled) prefs.slotTv.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_GLASSES, if (effectiveEnabled) prefs.slotGlasses.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_CAR, if (effectiveEnabled) prefs.slotCar.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_CAMERA, if (effectiveEnabled) prefs.slotCamera.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_DIST_COMPUTE, if (effectiveEnabled) prefs.slotDistCompute.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_ALARM_CLOCK, if (effectiveEnabled) prefs.slotAlarmClock.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_ZEN, if (effectiveEnabled) prefs.slotZen.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_VOLUME, if (effectiveEnabled) prefs.slotVolume.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_SLOT_SECOND_SPACE, if (effectiveEnabled) prefs.slotSecondSpace.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_COMPOUND_MODE, if (effectiveEnabled) prefs.compoundIconMode.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_ICON_COMPOUND_ALARM, effectiveEnabled && prefs.compoundIconAlarm)
        .put(HookJsonKeys.SYSUI_ICON_COMPOUND_ZEN, effectiveEnabled && prefs.compoundIconZen)
        .put(HookJsonKeys.SYSUI_ICON_COMPOUND_LOCATION, effectiveEnabled && prefs.compoundIconLocation)
        .put(HookJsonKeys.SYSUI_ICON_COMPOUND_VOLUME, effectiveEnabled && prefs.compoundIconVolume)
        .put(
            HookJsonKeys.SYSUI_ICON_COMPOUND_PRIORITY,
            prefs.compoundIconPriority.ifBlank { SystemUiIconsPrefs.COMPOUND_ICON_PRIORITY_DEFAULT }
        )
        .put(HookJsonKeys.SYSUI_ICON_LEFT_CONTAINER_MODE, if (effectiveEnabled) prefs.leftContainerMode.coerceIn(0, 2) else 0)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_EXT_BLOCK_LIST, prefs.leftExtBlockList)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_COMPOUND_ICON, effectiveEnabled && prefs.leftCompoundIcon)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_LOCATION, effectiveEnabled && prefs.leftLocation)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_ALARM_CLOCK, effectiveEnabled && prefs.leftAlarmClock)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_ZEN, effectiveEnabled && prefs.leftZen)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_VOLUME, effectiveEnabled && prefs.leftVolume)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_HOTSPOT, effectiveEnabled && prefs.leftHotspot)
        .put(HookJsonKeys.SYSUI_ICON_LEFT_NET_SPEED, effectiveEnabled && prefs.leftNetSpeed)
        .put(HookJsonKeys.SYSUI_BATTERY_STYLE_BAR, if (effectiveEnabled) prefs.batteryStyleBar.coerceIn(0, 6) else 0)
        .put(HookJsonKeys.SYSUI_BATTERY_STYLE_CC, if (effectiveEnabled) prefs.batteryStyleCc.coerceIn(0, 6) else 0)
        .put(HookJsonKeys.SYSUI_BATTERY_HIDE_CHARGE_OUT, effectiveEnabled && prefs.batteryHideChargeOut)
        .put(HookJsonKeys.SYSUI_BATTERY_PERCENT_MARK_STYLE, if (effectiveEnabled) prefs.batteryPercentMarkStyle.coerceIn(0, 2) else 0)
        .put(HookJsonKeys.SYSUI_BATTERY_CUSTOM_PADDING, effectiveEnabled && prefs.batteryCustomPadding)
        .put(HookJsonKeys.SYSUI_BATTERY_PADDING_START_DP, prefs.batteryPaddingStartDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_BATTERY_PADDING_END_DP, prefs.batteryPaddingEndDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_BATTERY_CUSTOM_PERCENT_IN_SIZE, effectiveEnabled && prefs.batteryCustomPercentInSize)
        .put(HookJsonKeys.SYSUI_BATTERY_PERCENT_IN_SIZE_DP, prefs.batteryPercentInSizeDp.coerceIn(4f, 24f).toDouble())
        .put(HookJsonKeys.SYSUI_BATTERY_CUSTOM_PERCENT_OUT_SIZE, effectiveEnabled && prefs.batteryCustomPercentOutSize)
        .put(HookJsonKeys.SYSUI_BATTERY_PERCENT_OUT_SIZE_DP, prefs.batteryPercentOutSizeDp.coerceIn(4f, 24f).toDouble())
        .put(HookJsonKeys.SYSUI_ICON_HIDE_SIM_AUTO, effectiveEnabled && prefs.hideSimAuto)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_SIM_ONE, effectiveEnabled && prefs.hideSimOne)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_SIM_TWO, effectiveEnabled && prefs.hideSimTwo)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_ACTIVITY, effectiveEnabled && prefs.hideCellularActivity)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_TYPE, effectiveEnabled && prefs.hideCellularType)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_VO_WIFI, effectiveEnabled && prefs.hideCellularVoWifi)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_VOLTE, effectiveEnabled && prefs.hideCellularVolte)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_VOLTE_NO_SERVICE, effectiveEnabled && prefs.hideCellularVolteNoService)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_SPEECH_HD, effectiveEnabled && prefs.hideCellularSpeechHd)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_ROAM_GLOBAL, effectiveEnabled && prefs.hideCellularRoamGlobal)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_LARGE_ROAM, effectiveEnabled && prefs.hideCellularLargeRoam)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_CELLULAR_SMALL_ROAM, effectiveEnabled && prefs.hideCellularSmallRoam)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_WIFI_ACTIVITY, effectiveEnabled && prefs.hideWifiActivity)
        .put(HookJsonKeys.SYSUI_ICON_WIFI_ACTIVITY_RIGHT, effectiveEnabled && prefs.wifiActivityRight)
        .put(HookJsonKeys.SYSUI_ICON_HIDE_WIFI_UNAVAILABLE, effectiveEnabled && prefs.hideWifiUnavailable)
        .put(HookJsonKeys.SYSUI_ICON_WIFI_STANDARD_MODE, if (effectiveEnabled) prefs.wifiStandardMode.coerceIn(0, 3) else 0)
        .put(
            HookJsonKeys.SYSUI_ICON_WIFI_STANDARD_MAP,
            prefs.wifiStandardMap.ifBlank { SystemUiIconsPrefs.WIFI_STANDARD_MAP_DEFAULT }
        )
        .put(HookJsonKeys.SYSUI_ICON_WIFI_CUSTOM_PADDING, effectiveEnabled && prefs.wifiCustomPadding)
        .put(HookJsonKeys.SYSUI_ICON_WIFI_PADDING_START_DP, prefs.wifiPaddingStartDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_ICON_WIFI_PADDING_END_DP, prefs.wifiPaddingEndDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_MOBILE_ENABLED, effectiveEnabled && prefs.stackedMobileEnabled)
        .put(HookJsonKeys.SYSUI_STACKED_MOBILE_ICON_SLOT, if (effectiveEnabled) prefs.stackedMobileIconSlot.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_STACKED_MOBILE_TYPE_SLOT, if (effectiveEnabled) prefs.stackedMobileTypeSlot.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_SINGLE_MOBILE_SIM1_SLOT, if (effectiveEnabled) prefs.singleMobileSim1Slot.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_SINGLE_MOBILE_SIM2_SLOT, if (effectiveEnabled) prefs.singleMobileSim2Slot.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_STACKED_SVG_SINGLE_STYLE, if (effectiveEnabled) prefs.stackedSvgSingleStyle.coerceIn(0, 3) else 0)
        .put(HookJsonKeys.SYSUI_STACKED_SVG_STACKED_STYLE, if (effectiveEnabled) prefs.stackedSvgStackedStyle.coerceIn(0, 3) else 0)
        .put(HookJsonKeys.SYSUI_STACKED_ALPHA_FG, prefs.stackedAlphaFg.coerceIn(0f, 1f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_ALPHA_BG, prefs.stackedAlphaBg.coerceIn(0f, 1f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_ALPHA_ERROR, prefs.stackedAlphaError.coerceIn(0f, 1f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_SCALE, prefs.stackedScale.coerceIn(0.5f, 1.5f).toDouble())
        .put(
            HookJsonKeys.SYSUI_SINGLE_SIGNAL_WIDTH_DP,
            prefs.singleSignalWidthDp.coerceAtMost(SystemUiIconsPrefs.MAX_SIGNAL_WIDTH_DP).toDouble()
        )
        .put(
            HookJsonKeys.SYSUI_STACKED_SIGNAL_WIDTH_DP,
            prefs.stackedSignalWidthDp.coerceAtMost(SystemUiIconsPrefs.MAX_SIGNAL_WIDTH_DP).toDouble()
        )
        .put(HookJsonKeys.SYSUI_STACKED_PADDING_START_DP, prefs.stackedPaddingStartDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_PADDING_END_DP, prefs.stackedPaddingEndDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_HIDE_DISCONNECT, effectiveEnabled && prefs.stackedLargeTypeHideDisconnect)
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_HIDE_WIFI, effectiveEnabled && prefs.stackedLargeTypeHideWifi)
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_SIZE_DP, prefs.stackedLargeTypeSizeDp.coerceIn(4f, 28f).toDouble())
        .put(
            HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_WIDTH_DP,
            prefs.stackedLargeTypeWidthDp.coerceAtMost(SystemUiIconsPrefs.MAX_SIGNAL_WIDTH_DP).toDouble()
        )
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_PADDING_START_DP, prefs.stackedLargeTypePaddingStartDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_PADDING_END_DP, prefs.stackedLargeTypePaddingEndDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_LARGE_TYPE_V_OFFSET_DP, prefs.stackedLargeTypeVOffsetDp.coerceIn(-16f, 16f).toDouble())
        .put(HookJsonKeys.SYSUI_STACKED_SMALL_TYPE_SHOW_ON_STACKED, effectiveEnabled && prefs.stackedSmallTypeShowOnStacked)
        .put(HookJsonKeys.SYSUI_STACKED_SMALL_TYPE_SHOW_ON_SINGLE, effectiveEnabled && prefs.stackedSmallTypeShowOnSingle)
        .put(HookJsonKeys.SYSUI_STACKED_SMALL_TYPE_SHOW_ROAMING, effectiveEnabled && prefs.stackedSmallTypeShowRoaming)
        .put(HookJsonKeys.SYSUI_STACKED_SMALL_TYPE_SIZE_DP, prefs.stackedSmallTypeSizeDp.coerceIn(3f, 20f).toDouble())
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_ENABLED, effectiveEnabled && prefs.customWifiEnabled)
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_ICON_SLOT, if (effectiveEnabled) prefs.customWifiIconSlot.coerceIn(0, 4) else 1)
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_SVG_STYLE, if (effectiveEnabled) prefs.customWifiSvgStyle.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_ALPHA_FG, prefs.customWifiAlphaFg.coerceIn(0f, 1f).toDouble())
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_ALPHA_BG, prefs.customWifiAlphaBg.coerceIn(0f, 1f).toDouble())
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_SCALE, prefs.customWifiScale.coerceIn(0.5f, 1.5f).toDouble())
        .put(
            HookJsonKeys.SYSUI_CUSTOM_WIFI_WIDTH_DP,
            prefs.customWifiWidthDp.coerceAtMost(SystemUiIconsPrefs.MAX_SIGNAL_WIDTH_DP).toDouble()
        )
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_PADDING_START_DP, prefs.customWifiPaddingStartDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_CUSTOM_WIFI_PADDING_END_DP, prefs.customWifiPaddingEndDp.coerceIn(0f, 32f).toDouble())
        .put(HookJsonKeys.SYSUI_NET_SPEED_MODE, if (effectiveEnabled) prefs.netSpeedMode.coerceIn(0, 4) else 0)
        .put(HookJsonKeys.SYSUI_NET_SPEED_UNIT_MODE, if (effectiveEnabled) prefs.netSpeedUnitMode.coerceIn(0, 2) else 0)
        .put(HookJsonKeys.SYSUI_NET_SPEED_REFRESH_SECONDS, if (effectiveEnabled) prefs.netSpeedRefreshSeconds.coerceIn(0, 6) else 0)
        .put(HookJsonKeys.SYSUI_NET_SPEED_SCALE, if (effectiveEnabled) prefs.netSpeedScale.coerceIn(0.5f, 1.5f).toDouble() else 1.0)
        .put(HookJsonKeys.SYSUI_NET_SPEED_CUSTOM_NUMBER_WEIGHT, effectiveEnabled && prefs.netSpeedCustomNumberWeight)
        .put(HookJsonKeys.SYSUI_NET_SPEED_NUMBER_WEIGHT, prefs.netSpeedNumberWeight.coerceIn(1, 1000))
        .put(HookJsonKeys.SYSUI_NET_SPEED_CUSTOM_UNIT_WEIGHT, effectiveEnabled && prefs.netSpeedCustomUnitWeight)
        .put(HookJsonKeys.SYSUI_NET_SPEED_UNIT_WEIGHT, prefs.netSpeedUnitWeight.coerceIn(1, 1000))
        .put(HookJsonKeys.SYSUI_NET_SPEED_CUSTOM_SEPARATE_WEIGHT, effectiveEnabled && prefs.netSpeedCustomSeparateWeight)
        .put(HookJsonKeys.SYSUI_NET_SPEED_SEPARATE_WEIGHT, prefs.netSpeedSeparateWeight.coerceIn(1, 1000))
        .put(
            HookJsonKeys.SYSUI_STACKED_SVG_SINGLE_CUSTOM,
            if (effectiveEnabled && prefs.stackedSvgSingleCustom.length <= SystemUiIconsPrefs.MAX_CUSTOM_SVG_LENGTH) {
                prefs.stackedSvgSingleCustom
            } else ""
        )
        .put(
            HookJsonKeys.SYSUI_STACKED_SVG_STACKED_CUSTOM,
            if (effectiveEnabled && prefs.stackedSvgStackedCustom.length <= SystemUiIconsPrefs.MAX_CUSTOM_SVG_LENGTH) {
                prefs.stackedSvgStackedCustom
            } else ""
        )
        .put(
            HookJsonKeys.SYSUI_CUSTOM_WIFI_SVG_CUSTOM,
            if (effectiveEnabled && prefs.customWifiSvgCustom.length <= SystemUiIconsPrefs.MAX_CUSTOM_SVG_LENGTH) {
                prefs.customWifiSvgCustom
            } else ""
        )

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
            old.passkeyScanner != new.passkeyScanner ||
            old.hostVerboseLogEnabled != new.hostVerboseLogEnabled ||
            old.hostVerboseLogExpiresAtMs != new.hostVerboseLogExpiresAtMs ||
            old.systemUiIcons != new.systemUiIcons ||
            old.coolapk != new.coolapk ||
            old.bilibili != new.bilibili ||
            old.systemTweaksMasterEnabled != new.systemTweaksMasterEnabled ||
            old.systemPurifyMasterEnabled != new.systemPurifyMasterEnabled ||
            old.scheduleMasterEnabled != new.scheduleMasterEnabled ||
            old.intentResolver != new.intentResolver
    }
}
