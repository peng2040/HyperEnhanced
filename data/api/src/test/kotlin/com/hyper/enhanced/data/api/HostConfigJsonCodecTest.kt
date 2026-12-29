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
        "passkeyScanner"
    )

    private fun JSONObject.keysSet(): Set<String> = keys().asSequence().toSet()
    private fun JSONArray.toStringList(): List<String> = (0 until length()).map { getString(it) }

    @Test
    fun defaultPreferences_emitExact45KeysWithExpectedValues() {
        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(ModulePreferences()))
        assertEquals(45, expectedKeys.size)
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
            "passkeyScanner"
        )
        gatedSubFlags.forEach { key ->
            assertFalse("Expected $key false when globalEnabled=false", json.getBoolean(key))
        }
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
}
