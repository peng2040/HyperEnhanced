package com.hyper.enhanced.data.api

import com.hyper.enhanced.ics.ImportDedupMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesSlicesTest {

    @Test
    fun roundTripThroughAll9DomainSlices_preservesEveryField() {
        val original = ModulePreferences(
            globalEnabled = false,
            systemMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSteps = 75,
            systemMediaVolumeSyncControlCenter = false,
            calendarMasterEnabled = false,
            xiaoAiMasterEnabled = false,
            deskClockMasterEnabled = false,
            securityCenterMasterEnabled = false,
            securityCenterRestoreNetworkAssistant = false,
            scannerMasterEnabled = false,
            contactsMasterEnabled = false,
            contactsBlockBusinessHallAds = false,
            contactsDisableOfflineConfig = false,
            passkeyMasterEnabled = false,
            superLyricMasterEnabled = false,
            superLyricSystemServiceEnabled = false,
            superLyricDisabledApps = setOf("com.spotify.music"),
            superLyricLogLevel = 3,
            superLyricDexKitCacheVersion = 7,
            settingsMasterEnabled = false,
            settingsShowGoogleEntry = true,
            miuiHomeMasterEnabled = false,
            miuiHomeFixPredictiveBack = false,
            miuiHomePredictiveBackDistanceDp = 320,
            miuiHomePredictiveBackCurvePercent = 240,
            fanqieMasterEnabled = false,
            fanqieBlockAds = false,
            fanqiePurifyUi = false,
            fanqieUnlockLocalVip = false,
            fanqieAntiDetect = false,
            importToCalendar = false,
            importToXiaoAi = false,
            enableModuleReminder = false,
            leadMinutes = 25,
            dedupMode = ImportDedupMode.APPEND,
            calendarInjectIcsImport = false,
            calendarInjectPresets = false,
            calendarInjectExport = false,
            xiaoAiReviveAcademicImport = false,
            xiaoAiTakeoverCourseReminder = false,
            xiaoAiHideMusicAds = false,
            xiaoAiCustomMusicSources = false,
            xiaoAiMusicIncludePackages = setOf("com.example.music"),
            xiaoAiMusicExcludePackages = setOf("com.example.bad"),
            deskClockInjectAlarmControl = false,
            deskClockShowManagedAlarmHint = false,
            passkeySystemServer = false,
            passkeySettings = false,
            passkeySecurityCenter = false,
            passkeyScanner = false,
            themeMode = AppThemeMode.DARK,
            enableMonet = false,
            monetKeyColorIndex = 5,
            monetPaletteStyle = 2,
            monetColorSpec = 1,
            enableBlur = false,
            enableLiquidGlass = false,
            dynamicLogoShowTrack = false,
            dynamicLogoOpacityPercent = 60,
            uiScalePercent = 95,
            showNavBadge = false,
            legalAccepted = true,
            onboardingCompleted = true
        )

        val rebuilt = ModulePreferences.fromSlices(
            global = original.global,
            systemTweaks = original.systemTweaks,
            schedule = original.schedule,
            passkey = original.passkey,
            superLyric = original.superLyric,
            home = original.home,
            fanqie = original.fanqie,
            theme = original.theme,
            onboarding = original.onboarding
        )
        assertEquals(original, rebuilt)
    }

    @Test
    fun changeDetectors_distinguishThemeFromHookAndNonTheme() {
        val base = ModulePreferences()
        val themeOnly = base.withTheme(base.theme.copy(themeMode = AppThemeMode.DARK, uiScalePercent = 105))
        assertFalse(HostConfigJsonCodec.hasHookConfigChanged(base, themeOnly))
        assertFalse(HostConfigJsonCodec.hasNonThemeConfigChanged(base, themeOnly))

        val leadChanged = base.withSchedule(base.schedule.copy(leadMinutes = 30))
        assertFalse(HostConfigJsonCodec.hasHookConfigChanged(base, leadChanged))
        assertTrue(HostConfigJsonCodec.hasNonThemeConfigChanged(base, leadChanged))

        val homeChanged = base.withHome(base.home.copy(miuiHomePredictiveBackDistanceDp = 300))
        assertTrue(HostConfigJsonCodec.hasHookConfigChanged(base, homeChanged))
        assertFalse(HostConfigJsonCodec.hasNonThemeConfigChanged(base, homeChanged))
    }

    @Test
    fun hostCatalogRegistry_contains14UniqueMusicAppsAndCoreHosts() {
        assertEquals(14, HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS.size)
        assertEquals(14, HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET.size)
        assertFalse(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_SYSTEM))
        assertFalse(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_SYSTEMUI))
        assertTrue(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_MIUI_HOME))
        assertEquals(6, CalendarPalette.COLLECTION_PALETTE.size)
        assertEquals(3, CalendarPalette.BUILT_IN_PRESETS.size)
    }
}
