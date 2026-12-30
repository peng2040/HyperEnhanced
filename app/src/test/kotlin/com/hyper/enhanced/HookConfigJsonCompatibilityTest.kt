package com.hyper.enhanced

import com.hyper.enhanced.data.api.DEFAULT_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Locks down the exact JSON schema and gating semantics of `hyper_enhanced_hook_config.json`
 * written by [HostConfigOrchestrator] via [HostConfigJsonCodec] and consumed by Kotlin hooks
 * as well as native C++ `native-runtime/src/main/cpp/targets/miuihome/home_runtime.cpp`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HookConfigJsonCompatibilityTest {

    private val expectedKeys: Set<String> = setOf(
        HostCatalogRegistry.HookJsonKeys.GLOBAL_ENABLED,
        "systemMasterEnabled",
        "systemMediaVolumeStepsEnabled",
        "systemMediaVolumeSteps",
        "systemMediaVolumeSyncControlCenter",
        "calendarMasterEnabled",
        "xiaoAiMasterEnabled",
        "deskClockMasterEnabled",
        HostCatalogRegistry.HookJsonKeys.PASSKEY_MASTER_ENABLED,
        HostCatalogRegistry.HookJsonKeys.SUPERLYRIC_MASTER_ENABLED,
        HostCatalogRegistry.HookJsonKeys.SUPERLYRIC_SYSTEM_SERVICE_ENABLED,
        HostCatalogRegistry.HookJsonKeys.SUPERLYRIC_DISABLED_APPS,
        HostCatalogRegistry.HookJsonKeys.SUPERLYRIC_LOG_LEVEL,
        HostCatalogRegistry.HookJsonKeys.SUPERLYRIC_DEXKIT_CACHE_VERSION,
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
        HostCatalogRegistry.HookJsonKeys.FANQIE_MASTER_ENABLED,
        HostCatalogRegistry.HookJsonKeys.FANQIE_BLOCK_ADS,
        HostCatalogRegistry.HookJsonKeys.FANQIE_PURIFY_UI,
        HostCatalogRegistry.HookJsonKeys.FANQIE_UNLOCK_LOCAL_VIP,
        HostCatalogRegistry.HookJsonKeys.FANQIE_ANTI_DETECT,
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
        HostCatalogRegistry.HookJsonKeys.PASSKEY_SYSTEM_SERVER,
        HostCatalogRegistry.HookJsonKeys.PASSKEY_SETTINGS,
        HostCatalogRegistry.HookJsonKeys.PASSKEY_SECURITY_CENTER,
        HostCatalogRegistry.HookJsonKeys.PASSKEY_SCANNER,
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
    fun defaultPreferences_emitExact45KeysWithExpectedTypesAndValues() {
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(ModulePreferences()))

        assertEquals(214, expectedKeys.size)
        assertEquals(expectedKeys, json.keysSet())

        assertTrue(json.get("globalEnabled") is Boolean && json.getBoolean("globalEnabled"))
        assertTrue(json.get("systemMasterEnabled") is Boolean && json.getBoolean("systemMasterEnabled"))
        assertTrue(json.get("systemMediaVolumeStepsEnabled") is Boolean && !json.getBoolean("systemMediaVolumeStepsEnabled"))
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, json.getInt("systemMediaVolumeSteps"))
        assertTrue(json.get("systemMediaVolumeSyncControlCenter") is Boolean && !json.getBoolean("systemMediaVolumeSyncControlCenter"))

        assertTrue(json.getBoolean("calendarMasterEnabled"))
        assertTrue(json.getBoolean("xiaoAiMasterEnabled"))
        assertTrue(json.getBoolean("deskClockMasterEnabled"))
        assertTrue(json.getBoolean("passkeyMasterEnabled"))
        assertTrue(json.getBoolean("superLyricMasterEnabled"))
        assertTrue(json.getBoolean("settingsMasterEnabled"))
        assertTrue(json.getBoolean("miuiHomeMasterEnabled"))
        assertTrue(json.getBoolean("securityCenterMasterEnabled"))
        assertTrue(json.getBoolean("contactsMasterEnabled"))
        assertTrue(json.getBoolean("fanqieMasterEnabled"))

        assertTrue(json.getBoolean("superLyricSystemServiceEnabled"))
        assertEquals(emptyList<String>(), json.getJSONArray("superLyricDisabledApps").toStringList())
        assertEquals(0, json.getInt("superLyricLogLevel"))
        assertEquals(0, json.getInt("superLyricDexKitCacheVersion"))

        assertFalse(json.getBoolean("settingsShowGoogleEntry"))

        assertTrue(json.getBoolean("miuiHomeFixPredictiveBack"))
        assertEquals(DEFAULT_PREDICTIVE_BACK_DISTANCE_DP, json.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT, json.getInt("miuiHomePredictiveBackCurvePercent"))

        assertTrue(json.getBoolean("securityCenterRestoreNetworkAssistant"))
        assertTrue(json.getBoolean("contactsBlockBusinessHallAds"))
        assertTrue(json.getBoolean("contactsDisableOfflineConfig"))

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
    fun globalDisabled_gatesAllEffectiveSubFlagsWhilePreservingRawMasters() {
        val prefs = ModulePreferences(
            globalEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSyncControlCenter = true,
            settingsShowGoogleEntry = true,
            miuiHomeFixPredictiveBack = true,
            securityCenterRestoreNetworkAssistant = true,
            contactsBlockBusinessHallAds = true,
            contactsDisableOfflineConfig = true,
            fanqieBlockAds = true,
            fanqiePurifyUi = true,
            fanqieUnlockLocalVip = true,
            fanqieAntiDetect = true,
            calendarInjectIcsImport = true,
            calendarInjectPresets = true,
            calendarInjectExport = true,
            xiaoAiReviveAcademicImport = true,
            xiaoAiTakeoverCourseReminder = true,
            xiaoAiHideMusicAds = true,
            xiaoAiCustomMusicSources = true,
            deskClockInjectAlarmControl = true,
            deskClockShowManagedAlarmHint = true,
            passkeySystemServer = true,
            passkeySettings = true,
            passkeySecurityCenter = true,
            passkeyScanner = true,
            superLyricSystemServiceEnabled = true
        )
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertEquals(expectedKeys, json.keysSet())

        assertFalse(json.getBoolean("globalEnabled"))
        assertTrue(json.getBoolean("systemMasterEnabled"))
        assertTrue(json.getBoolean("calendarMasterEnabled"))
        assertTrue(json.getBoolean("xiaoAiMasterEnabled"))
        assertTrue(json.getBoolean("deskClockMasterEnabled"))
        assertTrue(json.getBoolean("settingsMasterEnabled"))
        assertTrue(json.getBoolean("miuiHomeMasterEnabled"))
        assertTrue(json.getBoolean("securityCenterMasterEnabled"))
        assertTrue(json.getBoolean("contactsMasterEnabled"))
        assertTrue(json.getBoolean("fanqieMasterEnabled"))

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
            "passkeyScanner"
        )
        gatedSubFlags.forEach { key ->
            assertFalse("Expected $key to be false when globalEnabled=false", json.getBoolean(key))
        }
    }

    @Test
    fun masterSwitchesAndDerivedAggregates_followExactCrossScopeGating() {
        val noSystem = ModulePreferences(
            systemMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSyncControlCenter = true,
            superLyricSystemServiceEnabled = true,
            superLyricDisabledApps = HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.toSet()
        )
        val noSystemJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(noSystem))
        assertFalse(noSystemJson.getBoolean("systemMediaVolumeStepsEnabled"))
        assertFalse(noSystemJson.getBoolean("systemMediaVolumeSyncControlCenter"))
        assertFalse(noSystemJson.getBoolean("passkeySystemServer"))
        assertTrue(noSystemJson.getBoolean("passkeyMasterEnabled"))
        assertFalse(noSystemJson.getBoolean("superLyricSystemServiceEnabled"))
        assertFalse(noSystemJson.getBoolean("superLyricMasterEnabled"))

        val oneMusicLeft = noSystem.copy(
            superLyricDisabledApps = HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.drop(1).toSet()
        )
        val oneMusicJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(oneMusicLeft))
        assertTrue(oneMusicJson.getBoolean("superLyricMasterEnabled"))
        assertFalse(oneMusicJson.getBoolean("superLyricSystemServiceEnabled"))

        val allPasskeyOff = ModulePreferences(
            systemMasterEnabled = false,
            settingsMasterEnabled = false,
            securityCenterMasterEnabled = false,
            scannerMasterEnabled = false
        )
        val allPasskeyOffJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(allPasskeyOff))
        assertFalse(allPasskeyOffJson.getBoolean("passkeyMasterEnabled"))
        assertFalse(allPasskeyOffJson.getBoolean("passkeySystemServer"))
        assertFalse(allPasskeyOffJson.getBoolean("passkeySettings"))
        assertFalse(allPasskeyOffJson.getBoolean("passkeySecurityCenter"))
        assertFalse(allPasskeyOffJson.getBoolean("passkeyScanner"))

        val individualMastersOff = ModulePreferences(
            calendarMasterEnabled = false,
            xiaoAiMasterEnabled = false,
            deskClockMasterEnabled = false,
            settingsMasterEnabled = false,
            settingsShowGoogleEntry = true,
            miuiHomeMasterEnabled = false,
            securityCenterMasterEnabled = false,
            contactsMasterEnabled = false,
            fanqieMasterEnabled = false
        )
        val offJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(individualMastersOff))
        assertFalse(offJson.getBoolean("calendarInjectIcsImport"))
        assertFalse(offJson.getBoolean("calendarInjectPresets"))
        assertFalse(offJson.getBoolean("calendarInjectExport"))
        assertFalse(offJson.getBoolean("xiaoAiReviveAcademicImport"))
        assertFalse(offJson.getBoolean("xiaoAiTakeoverCourseReminder"))
        assertFalse(offJson.getBoolean("xiaoAiHideMusicAds"))
        assertFalse(offJson.getBoolean("xiaoAiCustomMusicSources"))
        assertFalse(offJson.getBoolean("deskClockInjectAlarmControl"))
        assertFalse(offJson.getBoolean("deskClockShowManagedAlarmHint"))
        assertFalse(offJson.getBoolean("settingsShowGoogleEntry"))
        assertFalse(offJson.getBoolean("miuiHomeFixPredictiveBack"))
        assertFalse(offJson.getBoolean("securityCenterRestoreNetworkAssistant"))
        assertFalse(offJson.getBoolean("contactsBlockBusinessHallAds"))
        assertFalse(offJson.getBoolean("contactsDisableOfflineConfig"))
        assertFalse(offJson.getBoolean("fanqieBlockAds"))
        assertFalse(offJson.getBoolean("fanqiePurifyUi"))
        assertFalse(offJson.getBoolean("fanqieUnlockLocalVip"))
        assertFalse(offJson.getBoolean("fanqieAntiDetect"))
    }

    @Test
    fun numericSanitizationSortingAndNativeHomeKeys_areLocked() {
        val prefs = ModulePreferences(
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSteps = 42,
            systemMediaVolumeSyncControlCenter = true,
            superLyricLogLevel = 99,
            superLyricDexKitCacheVersion = -5,
            superLyricDisabledApps = setOf("z.pkg", "a.pkg", "m.pkg"),
            miuiHomePredictiveBackDistanceDp = 9999,
            miuiHomePredictiveBackCurvePercent = -10,
            xiaoAiMusicIncludePackages = setOf("pkg.c", "pkg.a"),
            xiaoAiMusicExcludePackages = setOf("pkg.z", "pkg.b")
        )
        val highJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(prefs))
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, highJson.getInt("systemMediaVolumeSteps"))
        assertTrue(highJson.getBoolean("systemMediaVolumeStepsEnabled"))
        assertTrue(highJson.getBoolean("systemMediaVolumeSyncControlCenter"))
        assertEquals(3, highJson.getInt("superLyricLogLevel"))
        assertEquals(0, highJson.getInt("superLyricDexKitCacheVersion"))
        assertEquals(listOf("a.pkg", "m.pkg", "z.pkg"), highJson.getJSONArray("superLyricDisabledApps").toStringList())
        assertEquals(MAX_PREDICTIVE_BACK_DISTANCE_DP, highJson.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(MIN_PREDICTIVE_BACK_CURVE_PERCENT, highJson.getInt("miuiHomePredictiveBackCurvePercent"))
        assertEquals(listOf("pkg.a", "pkg.c"), highJson.getJSONArray("xiaoAiMusicIncludePackages").toStringList())
        assertEquals(listOf("pkg.b", "pkg.z"), highJson.getJSONArray("xiaoAiMusicExcludePackages").toStringList())

        val lowPrefs = prefs.copy(
            systemMediaVolumeSteps = 150,
            superLyricLogLevel = -3,
            miuiHomePredictiveBackDistanceDp = 1,
            miuiHomePredictiveBackCurvePercent = 9999
        )
        val lowJson = JSONObject(HostConfigJsonCodec.buildHookConfigJson(lowPrefs))
        assertEquals(150, lowJson.getInt("systemMediaVolumeSteps"))
        assertEquals(0, lowJson.getInt("superLyricLogLevel"))
        assertEquals(MIN_PREDICTIVE_BACK_DISTANCE_DP, lowJson.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(MAX_PREDICTIVE_BACK_CURVE_PERCENT, lowJson.getInt("miuiHomePredictiveBackCurvePercent"))

        val nativeHomeKeys = setOf(
            "globalEnabled",
            "miuiHomeMasterEnabled",
            "miuiHomeFixPredictiveBack",
            "miuiHomePredictiveBackDistanceDp",
            "miuiHomePredictiveBackCurvePercent"
        )
        assertTrue(lowJson.keysSet().containsAll(nativeHomeKeys))
    }
}
