package com.hyper.enhanced.data.api

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostConfigJsonCodecTest {

    private val expectedKeys: Set<String> = setOf(
        "globalEnabled",
        "systemMasterEnabled",
        "systemMediaVolumeStepsEnabled",
        "systemMediaVolumeSteps",
        "systemMediaVolumeSyncControlCenter",
        "calendarMasterEnabled",
        "xiaoAiMasterEnabled",
        "deskClockMasterEnabled",
        "passkeyMasterEnabled",
        "superLyricMasterEnabled",
        "superLyricSystemServiceEnabled",
        "superLyricDisabledApps",
        "superLyricLogLevel",
        "superLyricDexKitCacheVersion",
        "settingsMasterEnabled",
        "settingsShowGoogleEntry",
        "miuiHomeMasterEnabled",
        "miuiHomeFixPredictiveBack",
        "miuiHomePredictiveBackDistanceDp",
        "miuiHomePredictiveBackCurvePercent",
        "securityCenterMasterEnabled",
        "securityCenterRestoreNetworkAssistant",
        "contactsMasterEnabled",
        "contactsBlockBusinessHallAds",
        "contactsDisableOfflineConfig",
        "fanqieMasterEnabled",
        "fanqieBlockAds",
        "fanqiePurifyUi",
        "fanqieUnlockLocalVip",
        "fanqieAntiDetect",
        "calendarInjectIcsImport",
        "calendarInjectPresets",
        "calendarInjectExport",
        "xiaoAiReviveAcademicImport",
        "xiaoAiTakeoverCourseReminder",
        "xiaoAiHideMusicAds",
        "xiaoAiCustomMusicSources",
        "xiaoAiMusicIncludePackages",
        "xiaoAiMusicExcludePackages",
        "deskClockInjectAlarmControl",
        "deskClockShowManagedAlarmHint",
        "passkeySystemServer",
        "passkeySettings",
        "passkeySecurityCenter",
        "passkeyScanner",
        "hostVerboseLogEnabled",
        "hostVerboseLogExpiresAtMs",
        "systemUiMasterEnabled",
        "sysUiIconIgnoreSysSettings",
        "sysUiIconPrivacyPromptMode",
        "sysUiIconPositionMode",
        "sysUiIconPositionCustom",
        "sysUiIconPositionReorder",
        "sysUiIconSlotNoSim",
        "sysUiIconSlotAirplane",
        "sysUiIconSlotWifi",
        "sysUiIconSlotHotspot",
        "sysUiIconSlotVpn",
        "sysUiIconSlotNetSpeed",
        "sysUiIconSlotBluetooth",
        "sysUiIconSlotBluetoothBattery",
        "sysUiIconSlotHandleBattery",
        "sysUiIconSlotNfc",
        "sysUiIconSlotHeadset",
        "sysUiIconSlotLocation",
        "sysUiIconSlotWirelessHeadset",
        "sysUiIconSlotPhone",
        "sysUiIconSlotPad",
        "sysUiIconSlotPc",
        "sysUiIconSlotSoundBoxGroup",
        "sysUiIconSlotStereo",
        "sysUiIconSlotSoundBoxScreen",
        "sysUiIconSlotSoundBox",
        "sysUiIconSlotTv",
        "sysUiIconSlotGlasses",
        "sysUiIconSlotCar",
        "sysUiIconSlotCamera",
        "sysUiIconSlotDistCompute",
        "sysUiIconSlotAlarmClock",
        "sysUiIconSlotZen",
        "sysUiIconSlotVolume",
        "sysUiIconSlotSecondSpace",
        "sysUiIconCompoundMode",
        "sysUiIconCompoundAlarm",
        "sysUiIconCompoundZen",
        "sysUiIconCompoundLocation",
        "sysUiIconCompoundVolume",
        "sysUiIconCompoundPriority",
        "sysUiIconLeftContainerMode",
        "sysUiIconLeftExtBlockList",
        "sysUiIconLeftCompoundIcon",
        "sysUiIconLeftLocation",
        "sysUiIconLeftAlarmClock",
        "sysUiIconLeftZen",
        "sysUiIconLeftVolume",
        "sysUiIconLeftHotspot",
        "sysUiIconLeftNetSpeed",
        "sysUiBatteryStyleBar",
        "sysUiBatteryStyleCc",
        "sysUiBatteryHideChargeOut",
        "sysUiBatteryPercentMarkStyle",
        "sysUiBatteryCustomPadding",
        "sysUiBatteryPaddingStartDp",
        "sysUiBatteryPaddingEndDp",
        "sysUiBatteryCustomPercentInSize",
        "sysUiBatteryPercentInSizeDp",
        "sysUiBatteryCustomPercentOutSize",
        "sysUiBatteryPercentOutSizeDp",
        "sysUiIconHideSimAuto",
        "sysUiIconHideSimOne",
        "sysUiIconHideSimTwo",
        "sysUiIconHideCellularActivity",
        "sysUiIconHideCellularType",
        "sysUiIconHideCellularVoWifi",
        "sysUiIconHideCellularVolte",
        "sysUiIconHideCellularVolteNoService",
        "sysUiIconHideCellularSpeechHd",
        "sysUiIconHideCellularRoamGlobal",
        "sysUiIconHideCellularLargeRoam",
        "sysUiIconHideCellularSmallRoam",
        "sysUiIconHideWifiActivity",
        "sysUiIconWifiActivityRight",
        "sysUiIconHideWifiUnavailable",
        "sysUiIconWifiStandardMode",
        "sysUiIconWifiStandardMap",
        "sysUiIconWifiCustomPadding",
        "sysUiIconWifiPaddingStartDp",
        "sysUiIconWifiPaddingEndDp",
        "sysUiStackedMobileEnabled",
        "sysUiStackedMobileIconSlot",
        "sysUiStackedMobileTypeSlot",
        "sysUiSingleMobileSim1Slot",
        "sysUiSingleMobileSim2Slot",
        "sysUiStackedSvgSingleStyle",
        "sysUiStackedSvgStackedStyle",
        "sysUiStackedAlphaFg",
        "sysUiStackedAlphaBg",
        "sysUiStackedAlphaError",
        "sysUiStackedScale",
        "sysUiSingleSignalWidthDp",
        "sysUiStackedSignalWidthDp",
        "sysUiStackedPaddingStartDp",
        "sysUiStackedPaddingEndDp",
        "sysUiStackedLargeTypeHideDisconnect",
        "sysUiStackedLargeTypeHideWifi",
        "sysUiStackedLargeTypeSizeDp",
        "sysUiStackedLargeTypeWidthDp",
        "sysUiStackedLargeTypePaddingStartDp",
        "sysUiStackedLargeTypePaddingEndDp",
        "sysUiStackedLargeTypeVOffsetDp",
        "sysUiStackedSmallTypeShowOnStacked",
        "sysUiStackedSmallTypeShowOnSingle",
        "sysUiStackedSmallTypeShowRoaming",
        "sysUiStackedSmallTypeSizeDp",
        "sysUiCustomWifiEnabled",
        "sysUiCustomWifiIconSlot",
        "sysUiCustomWifiSvgStyle",
        "sysUiCustomWifiAlphaFg",
        "sysUiCustomWifiAlphaBg",
        "sysUiCustomWifiScale",
        "sysUiCustomWifiWidthDp",
        "sysUiCustomWifiPaddingStartDp",
        "sysUiCustomWifiPaddingEndDp",
        "sysUiNetSpeedMode",
        "sysUiNetSpeedUnitMode",
        "sysUiNetSpeedRefreshSeconds",
        "sysUiNetSpeedScale",
        "sysUiNetSpeedCustomNumberWeight",
        "sysUiNetSpeedNumberWeight",
        "sysUiNetSpeedCustomUnitWeight",
        "sysUiNetSpeedUnitWeight",
        "sysUiNetSpeedCustomSeparateWeight",
        "sysUiNetSpeedSeparateWeight",
        "sysUiStackedSvgSingleCustom",
        "sysUiStackedSvgStackedCustom",
        "sysUiCustomWifiSvgCustom",
        "coolapkMasterEnabled",
        "coolapkRemoveSplashAds",
        "coolapkRemoveFeedSponsor",
        "coolapkRemoveReplySponsor",
        "coolapkRemoveDetailSponsor",
        "coolapkRemoveRelatedData",
        "coolapkRemoveSameTopicFeed",
        "coolapkRemoveTopicDeviceRecommend",
        "coolapkRemoveAutoComment",
        "coolapkRemoveSearchHotWords",
        "coolapkRemoveSearchHotRankings",
        "coolapkBlockSelfUpdate",
        "coolapkHiddenBottomNavMask",
        "bilibiliMasterEnabled",
        "bilibiliRemoveSplashAds",
        "bilibiliRemoveFeedAds",
        "bilibiliRemoveDynamicSearchAds",
        "bilibiliRemovePlayerDetailAds",
        "intentResolverMasterEnabled",
        "intentResolverBypassAppLinkVerify",
        "intentResolverBypassForceMiAppStore",
        "intentResolverStripTrackingParams",
        "intentResolverBypassWakePath",
        "intentResolverHiddenSharePackages",
        "intentResolverHiddenOpenPackages",
        "intentResolverAllowProtectedSchemes",
        "intentResolverSchemeRules",
        "intentResolverUiHideMiShare",
        "intentResolverUiHideDirectShare",
        "intentResolverUiHideResolverRecommend",
        "intentResolverUiHideTapShare",
        "intentResolverUiDisableMiAppStoreIntercept",
        "intentResolverUiUseAospStyle",
        "intentResolverUiExpandAllApps",
        "intentResolverUiDisableAutoLaunchSingle",
        "intentResolverUiShowTargetPackageInfo",
        "intentResolverUiShowIntentDebugBanner",
        "intentResolverUiPinnedPackages"
    )

    private fun JSONObject.keysSet(): Set<String> = keys().asSequence().toSet()
    private fun JSONArray.toStringList(): List<String> = (0 until length()).map { getString(it) }

    @Test
    fun defaultPreferences_emitExact214KeysWithExpectedValues() {
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(ModulePreferences()))
        assertEquals(214, expectedKeys.size)
        assertEquals(expectedKeys, json.keysSet())

        assertTrue(json.getBoolean("globalEnabled"))
        assertTrue(json.getBoolean("systemMasterEnabled"))
        assertFalse(json.getBoolean("systemMediaVolumeStepsEnabled"))
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, json.getInt("systemMediaVolumeSteps"))
        assertFalse(json.getBoolean("systemMediaVolumeSyncControlCenter"))

        assertTrue(json.getBoolean("calendarMasterEnabled"))
        assertTrue(json.getBoolean("xiaoAiMasterEnabled"))
        assertTrue(json.getBoolean("deskClockMasterEnabled"))
        assertTrue(json.getBoolean("passkeyMasterEnabled"))
        assertTrue(json.getBoolean("superLyricMasterEnabled"))
        assertTrue(json.getBoolean("superLyricSystemServiceEnabled"))
        assertEquals(emptyList<String>(), json.getJSONArray("superLyricDisabledApps").toStringList())
        assertEquals(0, json.getInt("superLyricLogLevel"))
        assertEquals(0, json.getInt("superLyricDexKitCacheVersion"))
        assertTrue(json.getBoolean("settingsMasterEnabled"))
        assertFalse(json.getBoolean("settingsShowGoogleEntry"))
        assertTrue(json.getBoolean("miuiHomeMasterEnabled"))
        assertTrue(json.getBoolean("miuiHomeFixPredictiveBack"))
        assertEquals(DEFAULT_PREDICTIVE_BACK_DISTANCE_DP, json.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT, json.getInt("miuiHomePredictiveBackCurvePercent"))
        assertTrue(json.getBoolean("securityCenterMasterEnabled"))
        assertTrue(json.getBoolean("securityCenterRestoreNetworkAssistant"))
        assertTrue(json.getBoolean("contactsMasterEnabled"))
        assertTrue(json.getBoolean("contactsBlockBusinessHallAds"))
        assertTrue(json.getBoolean("contactsDisableOfflineConfig"))
        assertTrue(json.getBoolean("fanqieMasterEnabled"))
        assertTrue(json.getBoolean("fanqieBlockAds"))
        assertTrue(json.getBoolean("fanqiePurifyUi"))
        assertTrue(json.getBoolean("fanqieUnlockLocalVip"))
        assertTrue(json.getBoolean("fanqieAntiDetect"))
        assertTrue(json.getBoolean("calendarInjectIcsImport"))
        assertTrue(json.getBoolean("calendarInjectPresets"))
        assertTrue(json.getBoolean("calendarInjectExport"))
        assertTrue(json.getBoolean("xiaoAiReviveAcademicImport"))
        assertTrue(json.getBoolean("xiaoAiTakeoverCourseReminder"))
        assertTrue(json.getBoolean("xiaoAiHideMusicAds"))
        assertTrue(json.getBoolean("xiaoAiCustomMusicSources"))
        assertEquals(emptyList<String>(), json.getJSONArray("xiaoAiMusicIncludePackages").toStringList())
        assertEquals(emptyList<String>(), json.getJSONArray("xiaoAiMusicExcludePackages").toStringList())
        assertTrue(json.getBoolean("deskClockInjectAlarmControl"))
        assertTrue(json.getBoolean("deskClockShowManagedAlarmHint"))
        assertTrue(json.getBoolean("passkeySystemServer"))
        assertTrue(json.getBoolean("passkeySettings"))
        assertTrue(json.getBoolean("passkeySecurityCenter"))
        assertTrue(json.getBoolean("passkeyScanner"))
    }

    @Test
    fun globalDisabled_gatesAllSubFlagsWhilePreservingRawMasters() {
        val prefs = ModulePreferences(
            globalEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSyncControlCenter = true,
            settingsShowGoogleEntry = true
        )
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertEquals(expectedKeys, json.keysSet())
        assertFalse(json.getBoolean("globalEnabled"))
        assertTrue(json.getBoolean("systemMasterEnabled"))
        assertFalse(json.getBoolean("passkeyMasterEnabled"))
        assertFalse(json.getBoolean("superLyricMasterEnabled"))

        val gatedSubFlags = listOf(
            "systemMediaVolumeStepsEnabled",
            "systemMediaVolumeSyncControlCenter",
            "superLyricSystemServiceEnabled",
            "settingsShowGoogleEntry",
            "miuiHomeFixPredictiveBack",
            "securityCenterRestoreNetworkAssistant",
            "contactsBlockBusinessHallAds",
            "contactsDisableOfflineConfig",
            "fanqieBlockAds",
            "fanqiePurifyUi",
            "fanqieUnlockLocalVip",
            "fanqieAntiDetect",
            "calendarInjectIcsImport",
            "calendarInjectPresets",
            "calendarInjectExport",
            "xiaoAiReviveAcademicImport",
            "xiaoAiTakeoverCourseReminder",
            "xiaoAiHideMusicAds",
            "xiaoAiCustomMusicSources",
            "deskClockInjectAlarmControl",
            "deskClockShowManagedAlarmHint",
            "passkeySystemServer",
            "passkeySettings",
            "passkeySecurityCenter",
            "passkeyScanner",
            "hostVerboseLogEnabled",
            "sysUiIconIgnoreSysSettings",
            "sysUiStackedMobileEnabled",
            "sysUiCustomWifiEnabled",
            "coolapkRemoveSplashAds",
            "coolapkRemoveFeedSponsor",
            "coolapkRemoveReplySponsor",
            "bilibiliRemoveSplashAds",
            "bilibiliRemoveFeedAds",
            "bilibiliRemoveDynamicSearchAds",
            "bilibiliRemovePlayerDetailAds"
        )
        gatedSubFlags.forEach { key ->
            assertFalse("Expected $key false when globalEnabled=false", json.getBoolean(key))
        }
        assertEquals(
            setOf(
                "intentResolverBypassAppLinkVerify",
                "intentResolverBypassForceMiAppStore",
                "intentResolverStripTrackingParams",
                "intentResolverBypassWakePath",
                "intentResolverAllowProtectedSchemes",
                "intentResolverUiHideMiShare",
                "intentResolverUiHideDirectShare",
                "intentResolverUiHideResolverRecommend",
                "intentResolverUiHideTapShare",
                "intentResolverUiDisableMiAppStoreIntercept",
                "intentResolverUiUseAospStyle",
                "intentResolverUiExpandAllApps",
                "intentResolverUiDisableAutoLaunchSingle",
                "intentResolverUiShowTargetPackageInfo",
                "intentResolverUiShowIntentDebugBanner"
            ).all { !json.getBoolean(it) },
            true
        )
        assertEquals(0, json.getJSONArray("intentResolverHiddenSharePackages").length())
        assertEquals(0, json.getJSONArray("intentResolverHiddenOpenPackages").length())
        assertEquals(0, json.getJSONArray("intentResolverSchemeRules").length())
        assertEquals(0, json.getJSONArray("intentResolverUiPinnedPackages").length())
        assertEquals(0, json.getInt("coolapkHiddenBottomNavMask"))
        assertEquals(0L, json.getLong("hostVerboseLogExpiresAtMs"))
    }

    @Test
    fun coolapkBottomNavMaskSanitizesAllPagesHidden() {
        val invalidMask = 27 // HOME | DIGITAL | DISCOVERY | MINE (all 4 pages hidden)
        assertEquals(0, HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(invalidMask))
        assertEquals(0, HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(31))
        assertEquals(4, HostConfigJsonCodec.sanitizeCoolApkBottomNavMask(4)) // POST action only
    }

    @Test
    fun crossScopeAggregatesSanitizationAndSorting_matchBaseline() {
        val prefs = ModulePreferences(
            systemMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSteps = 42,
            systemMediaVolumeSyncControlCenter = true,
            superLyricSystemServiceEnabled = true,
            superLyricDisabledApps = HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET,
            superLyricLogLevel = 99,
            superLyricDexKitCacheVersion = -5,
            miuiHomePredictiveBackDistanceDp = 9999,
            miuiHomePredictiveBackCurvePercent = -10,
            xiaoAiMusicIncludePackages = setOf("pkg.c", "pkg.a"),
            xiaoAiMusicExcludePackages = setOf("pkg.z", "pkg.b")
        )
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertFalse(json.getBoolean("systemMediaVolumeStepsEnabled"))
        assertFalse(json.getBoolean("systemMediaVolumeSyncControlCenter"))
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, json.getInt("systemMediaVolumeSteps"))
        assertFalse(json.getBoolean("passkeySystemServer"))
        assertTrue(json.getBoolean("passkeyMasterEnabled"))
        assertFalse(json.getBoolean("superLyricSystemServiceEnabled"))
        assertFalse(json.getBoolean("superLyricMasterEnabled"))
        assertEquals(3, json.getInt("superLyricLogLevel"))
        assertEquals(0, json.getInt("superLyricDexKitCacheVersion"))
        assertEquals(MAX_PREDICTIVE_BACK_DISTANCE_DP, json.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(MIN_PREDICTIVE_BACK_CURVE_PERCENT, json.getInt("miuiHomePredictiveBackCurvePercent"))
        assertEquals(listOf("pkg.a", "pkg.c"), json.getJSONArray("xiaoAiMusicIncludePackages").toStringList())
        assertEquals(listOf("pkg.b", "pkg.z"), json.getJSONArray("xiaoAiMusicExcludePackages").toStringList())

        val nativeHomeKeys = setOf(
            "globalEnabled",
            "miuiHomeMasterEnabled",
            "miuiHomeFixPredictiveBack",
            "miuiHomePredictiveBackDistanceDp",
            "miuiHomePredictiveBackCurvePercent"
        )
        assertTrue(json.keysSet().containsAll(nativeHomeKeys))

        val oneMusicLeft = prefs.copy(
            superLyricDisabledApps = HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.drop(1).toSet()
        )
        assertTrue(JSONObject(HostConfigJsonCodec.buildHookConfigJson(oneMusicLeft)).getBoolean("superLyricMasterEnabled"))
    }

    @Test
    fun featureLevelMasterSwitches_doNotInterfereOnSharedHostPackages() {
        val passkeyOff = ModulePreferences(
            passkeyMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            settingsShowGoogleEntry = true,
            securityCenterRestoreNetworkAssistant = true,
            superLyricSystemServiceEnabled = true
        )
        val passkeyOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(passkeyOff))
        assertFalse(passkeyOffJson.getBoolean("passkeyMasterEnabled"))
        assertFalse(passkeyOffJson.getBoolean("passkeySystemServer"))
        assertFalse(passkeyOffJson.getBoolean("passkeySettings"))
        assertFalse(passkeyOffJson.getBoolean("passkeySecurityCenter"))
        assertFalse(passkeyOffJson.getBoolean("passkeyScanner"))
        assertTrue(passkeyOffJson.getBoolean("systemMediaVolumeStepsEnabled"))
        assertTrue(passkeyOffJson.getBoolean("settingsShowGoogleEntry"))
        assertTrue(passkeyOffJson.getBoolean("securityCenterRestoreNetworkAssistant"))
        assertTrue(passkeyOffJson.getBoolean("superLyricSystemServiceEnabled"))

        val tweaksOff = ModulePreferences(
            systemTweaksMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            settingsShowGoogleEntry = true,
            passkeySystemServer = true,
            passkeySettings = true
        )
        val tweaksOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(tweaksOff))
        assertFalse(tweaksOffJson.getBoolean("systemMediaVolumeStepsEnabled"))
        assertFalse(tweaksOffJson.getBoolean("settingsShowGoogleEntry"))
        assertTrue(tweaksOffJson.getBoolean("passkeySystemServer"))
        assertTrue(tweaksOffJson.getBoolean("passkeySettings"))

        val purifyOff = ModulePreferences(
            systemPurifyMasterEnabled = false,
            securityCenterRestoreNetworkAssistant = true,
            contactsBlockBusinessHallAds = true,
            xiaoAiHideMusicAds = true,
            xiaoAiCustomMusicSources = true,
            xiaoAiReviveAcademicImport = true,
            xiaoAiTakeoverCourseReminder = true
        )
        val purifyOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(purifyOff))
        assertFalse(purifyOffJson.getBoolean("securityCenterRestoreNetworkAssistant"))
        assertFalse(purifyOffJson.getBoolean("contactsBlockBusinessHallAds"))
        assertFalse(purifyOffJson.getBoolean("xiaoAiHideMusicAds"))
        assertFalse(purifyOffJson.getBoolean("xiaoAiCustomMusicSources"))
        assertTrue(purifyOffJson.getBoolean("xiaoAiReviveAcademicImport"))
        assertTrue(purifyOffJson.getBoolean("xiaoAiTakeoverCourseReminder"))

        val scheduleOff = ModulePreferences(
            scheduleMasterEnabled = false,
            calendarInjectIcsImport = true,
            xiaoAiReviveAcademicImport = true,
            deskClockInjectAlarmControl = true,
            xiaoAiHideMusicAds = true,
            xiaoAiCustomMusicSources = true
        )
        val scheduleOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(scheduleOff))
        assertFalse(scheduleOffJson.getBoolean("calendarInjectIcsImport"))
        assertFalse(scheduleOffJson.getBoolean("xiaoAiReviveAcademicImport"))
        assertFalse(scheduleOffJson.getBoolean("deskClockInjectAlarmControl"))
        assertTrue(scheduleOffJson.getBoolean("xiaoAiHideMusicAds"))
        assertTrue(scheduleOffJson.getBoolean("xiaoAiCustomMusicSources"))
    }

    @Test
    fun intentResolverProtectedSchemesAreFilteredUnlessExplicitlyUnlocked() {
        val baseRules = mapOf(
            "tel" to SchemeRuleEntry("tel", SchemeRuleAction.BLOCK_EXTERNAL),
            "taobao" to SchemeRuleEntry("taobao", SchemeRuleAction.FORCE_CHOOSER)
        )
        val locked = ModulePreferences(
            globalEnabled = true,
            intentResolver = IntentResolverPrefs(
                intentResolverMasterEnabled = true,
                allowProtectedSystemSchemes = false,
                schemeRules = baseRules
            )
        )
        val lockedArr = JSONObject(HostConfigJsonCodec.buildHookConfigJson(locked))
            .getJSONArray("intentResolverSchemeRules")
        assertEquals(1, lockedArr.length())
        assertEquals("taobao", lockedArr.getJSONObject(0).getString("scheme"))

        val unlocked = locked.withIntentResolver(locked.intentResolver.copy(allowProtectedSystemSchemes = true))
        val unlockedArr = JSONObject(HostConfigJsonCodec.buildHookConfigJson(unlocked))
            .getJSONArray("intentResolverSchemeRules")
        assertEquals(2, unlockedArr.length())
    }

    @Test
    fun intentResolverUiPinnedPackagesPreserveOrderAndRespectThreeLayerGate() {
        val prefs = ModulePreferences(
            globalEnabled = true,
            intentResolver = IntentResolverPrefs(
                intentResolverMasterEnabled = true,
                uiHideMiShare = true,
                uiShowIntentDebugBanner = true,
                uiPinnedPackages = listOf("com.zeta", "com.alpha", " com.zeta ", "com.beta", " ")
            )
        )
        val enabledJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertTrue(enabledJson.getBoolean("intentResolverUiHideMiShare"))
        assertTrue(enabledJson.getBoolean("intentResolverUiShowIntentDebugBanner"))
        assertFalse(enabledJson.getBoolean("intentResolverUiHideDirectShare"))
        assertEquals(
            listOf("com.zeta", "com.alpha", "com.beta"),
            enabledJson.getJSONArray("intentResolverUiPinnedPackages").toStringList()
        )

        val masterOffJson = JSONObject(
            HostConfigJsonCodec.buildHookConfigJson(
                prefs.withIntentResolver(prefs.intentResolver.copy(intentResolverMasterEnabled = false))
            )
        )
        assertFalse(masterOffJson.getBoolean("intentResolverUiHideMiShare"))
        assertFalse(masterOffJson.getBoolean("intentResolverUiShowIntentDebugBanner"))
        assertEquals(0, masterOffJson.getJSONArray("intentResolverUiPinnedPackages").length())

        val globalOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs.copy(globalEnabled = false)))
        assertFalse(globalOffJson.getBoolean("intentResolverUiHideMiShare"))
        assertEquals(0, globalOffJson.getJSONArray("intentResolverUiPinnedPackages").length())
    }

    @Test
    fun networkSpeedAndCustomSvg_respectThreeLayerGateAndBounds() {
        val sampleSvg = "<svg viewBox=\"0 0 20 20\"><path id=\"signal_1\" d=\"M0 0H1V1Z\"/></svg>"
        val oversizedSvg = "x".repeat(SystemUiIconsPrefs.MAX_CUSTOM_SVG_LENGTH + 1)
        val prefs = ModulePreferences(
            globalEnabled = true,
            systemUiIcons = SystemUiIconsPrefs(
                systemUiMasterEnabled = true,
                netSpeedMode = 3,
                netSpeedUnitMode = 2,
                netSpeedRefreshSeconds = 2,
                netSpeedScale = 1.25f,
                netSpeedCustomNumberWeight = true,
                netSpeedNumberWeight = 700,
                netSpeedCustomUnitWeight = true,
                netSpeedUnitWeight = 500,
                netSpeedCustomSeparateWeight = true,
                netSpeedSeparateWeight = 820,
                stackedSvgSingleCustom = sampleSvg,
                stackedSvgStackedCustom = oversizedSvg,
                customWifiSvgCustom = sampleSvg
            )
        )
        val enabledJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertEquals(3, enabledJson.getInt("sysUiNetSpeedMode"))
        assertEquals(2, enabledJson.getInt("sysUiNetSpeedUnitMode"))
        assertEquals(2, enabledJson.getInt("sysUiNetSpeedRefreshSeconds"))
        assertEquals(1.25, enabledJson.getDouble("sysUiNetSpeedScale"), 0.001)
        assertTrue(enabledJson.getBoolean("sysUiNetSpeedCustomNumberWeight"))
        assertEquals(700, enabledJson.getInt("sysUiNetSpeedNumberWeight"))
        assertTrue(enabledJson.getBoolean("sysUiNetSpeedCustomUnitWeight"))
        assertEquals(500, enabledJson.getInt("sysUiNetSpeedUnitWeight"))
        assertTrue(enabledJson.getBoolean("sysUiNetSpeedCustomSeparateWeight"))
        assertEquals(820, enabledJson.getInt("sysUiNetSpeedSeparateWeight"))
        assertEquals(sampleSvg, enabledJson.getString("sysUiStackedSvgSingleCustom"))
        assertEquals("", enabledJson.getString("sysUiStackedSvgStackedCustom"))
        assertEquals(sampleSvg, enabledJson.getString("sysUiCustomWifiSvgCustom"))

        val gateOff = JSONObject(
            HostConfigJsonCodec.buildHookConfigJson(
                prefs.withSystemUiIcons(prefs.systemUiIcons.copy(systemUiMasterEnabled = false))
            )
        )
        assertEquals(0, gateOff.getInt("sysUiNetSpeedMode"))
        assertEquals(0, gateOff.getInt("sysUiNetSpeedUnitMode"))
        assertEquals(0, gateOff.getInt("sysUiNetSpeedRefreshSeconds"))
        assertEquals(1.0, gateOff.getDouble("sysUiNetSpeedScale"), 0.001)
        assertFalse(gateOff.getBoolean("sysUiNetSpeedCustomNumberWeight"))
        assertFalse(gateOff.getBoolean("sysUiNetSpeedCustomUnitWeight"))
        assertFalse(gateOff.getBoolean("sysUiNetSpeedCustomSeparateWeight"))
        assertEquals("", gateOff.getString("sysUiStackedSvgSingleCustom"))
        assertEquals("", gateOff.getString("sysUiCustomWifiSvgCustom"))
    }
}
