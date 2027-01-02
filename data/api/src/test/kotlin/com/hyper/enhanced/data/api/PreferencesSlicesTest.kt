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
            legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
            onboardingCompleted = true,
            developerOptionsUnlocked = true,
            showDebugFloatingButton = true,
            mainLogLevel = 2,
            hostVerboseLogEnabled = true,
            hostVerboseLogExpiresAtMs = 1_900_000_000_000L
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
            onboarding = original.onboarding,
            developer = original.developer,
            systemUiIcons = original.systemUiIcons,
            coolapk = CoolApkPrefs(coolapkMasterEnabled = false, coolapkHiddenBottomNavMask = 8),
            bilibili = BilibiliPrefs(bilibiliMasterEnabled = false, bilibiliRemoveFeedAds = false)
        )
        assertEquals(original.copy(
            coolapk = CoolApkPrefs(coolapkMasterEnabled = false, coolapkHiddenBottomNavMask = 8),
            bilibili = BilibiliPrefs(bilibiliMasterEnabled = false, bilibiliRemoveFeedAds = false)
        ), rebuilt)

        val legacyPrefs = OnboardingPrefs(legalAccepted = true, legalAcceptedVersion = 1)
        assertFalse(legacyPrefs.isLegalUpToDate)
        val currentPrefs = OnboardingPrefs(
            legalAccepted = true,
            legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION
        )
        assertTrue(currentPrefs.isLegalUpToDate)
        assertEquals(CURRENT_LEGAL_AGREEMENT_VERSION, rebuilt.legalAcceptedVersion)

        val sysUi = SystemUiIconsPrefs(
            systemUiMasterEnabled = true,
            stackedMobileEnabled = true,
            customWifiEnabled = true,
            batteryStyleBar = 2,
            netSpeedMode = 4,
            netSpeedUnitMode = 2,
            netSpeedRefreshSeconds = 1,
            netSpeedScale = 1.2f,
            netSpeedCustomNumberWeight = true,
            netSpeedNumberWeight = 720,
            netSpeedCustomUnitWeight = true,
            netSpeedUnitWeight = 540,
            netSpeedCustomSeparateWeight = true,
            netSpeedSeparateWeight = 680,
            stackedSvgSingleCustom = "<svg viewBox=\"0 0 20 20\"><path id=\"signal_1\" d=\"M0 0H1V1Z\"/></svg>",
            stackedSvgStackedCustom = "<svg viewBox=\"0 0 20 20\"><path id=\"signal_1_1\" d=\"M0 0H1V1Z\"/></svg>",
            customWifiSvgCustom = "<svg viewBox=\"0 0 20 20\"><path id=\"wifi_1\" d=\"M0 0H1V1Z\"/></svg>"
        )
        val roundTripped = SystemUiIconsPrefs.fromStorageJson(SystemUiIconsPrefs.toStorageJson(sysUi))
        assertEquals(sysUi, roundTripped)
        assertEquals(3, roundTripped.activeGroupCount())

        val netSpeedOnly = SystemUiIconsPrefs(netSpeedMode = 2)
        assertEquals(1, netSpeedOnly.activeGroupCount())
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
        assertTrue(HostCatalogRegistry.PKG_SYSTEMUI in HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES)
        assertFalse(HostCatalogRegistry.PKG_SYSTEMUI in HostCatalogRegistry.REGULAR_RESTART_PACKAGES)
        assertTrue(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_MIUI_HOME))
        assertTrue(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_COOLAPK))
        assertTrue(HostCatalogRegistry.isForceStoppable(HostCatalogRegistry.PKG_BILIBILI))
        assertTrue(HostCatalogRegistry.PKG_COOLAPK in HostCatalogRegistry.REGULAR_RESTART_PACKAGES)
        assertTrue(HostCatalogRegistry.PKG_BILIBILI in HostCatalogRegistry.REGULAR_RESTART_PACKAGES)
        assertFalse(HostCatalogRegistry.PKG_COOLAPK in HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES)
        assertFalse(HostCatalogRegistry.PKG_BILIBILI in HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES)
        assertEquals(6, CalendarPalette.COLLECTION_PALETTE.size)
        assertEquals(3, CalendarPalette.BUILT_IN_PRESETS.size)
    }

    @Test
    fun intentResolverPrefsStorageRoundTripAndActiveCount() {
        val original = IntentResolverPrefs(
            intentResolverMasterEnabled = true,
            bypassAppLinkVerify = true,
            stripTrackingParams = true,
            hiddenSharePackages = setOf("com.miui.mishare.connectivity"),
            schemeRules = mapOf(
                "taobao" to SchemeRuleEntry("taobao", SchemeRuleAction.BLOCK_EXTERNAL),
                "bilibili" to SchemeRuleEntry(
                    "bilibili",
                    SchemeRuleAction.BY_CALLER,
                    blockedCallers = setOf("com.bad.app")
                )
            ),
            uiHideMiShare = true,
            uiShowIntentDebugBanner = true,
            uiPinnedPackages = listOf("com.zeta", "com.alpha", "com.beta")
        )
        val restored = IntentResolverPrefs.fromStorageJson(IntentResolverPrefs.toStorageJson(original))
        assertEquals(original, restored)
        assertEquals(listOf("com.zeta", "com.alpha", "com.beta"), restored.uiPinnedPackages)
        assertEquals(7, restored.activeFeatureCount())
        assertEquals(2, restored.configuredSchemeRuleCount())
        assertTrue(restored.hasSystemSideActiveFeatures())
        assertTrue(restored.hasUiSideActiveFeatures())

        val uiOnly = IntentResolverPrefs(intentResolverMasterEnabled = true, uiHideDirectShare = true)
        assertFalse(uiOnly.hasSystemSideActiveFeatures())
        assertTrue(uiOnly.hasUiSideActiveFeatures())
        assertEquals(1, uiOnly.activeFeatureCount())

        val sysOnly = IntentResolverPrefs(intentResolverMasterEnabled = true, bypassWakePathChecker = true)
        assertTrue(sysOnly.hasSystemSideActiveFeatures())
        assertFalse(sysOnly.hasUiSideActiveFeatures())
        assertEquals(1, sysOnly.activeFeatureCount())
    }
}
