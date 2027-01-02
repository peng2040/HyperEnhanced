package com.hyper.enhanced.data.api

import com.hyper.enhanced.ics.ImportDedupMode

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

const val DEFAULT_MEDIA_VOLUME_STEPS = 30
val SUPPORTED_MEDIA_VOLUME_STEPS: List<Int> = listOf(15, 25, 30, 50, 75, 150)
const val DEFAULT_PREDICTIVE_BACK_DISTANCE_DP = 280
const val MIN_PREDICTIVE_BACK_DISTANCE_DP = 120
const val MAX_PREDICTIVE_BACK_DISTANCE_DP = 412
const val DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT = 180
const val MIN_PREDICTIVE_BACK_CURVE_PERCENT = 100
const val MAX_PREDICTIVE_BACK_CURVE_PERCENT = 300

data class GlobalPrefs(
    val globalEnabled: Boolean = true
)

data class SystemTweaksPrefs(
    val systemMasterEnabled: Boolean = true,
    val systemTweaksMasterEnabled: Boolean = true,
    val systemPurifyMasterEnabled: Boolean = true,
    val systemMediaVolumeStepsEnabled: Boolean = false,
    val systemMediaVolumeSteps: Int = DEFAULT_MEDIA_VOLUME_STEPS,
    val systemMediaVolumeSyncControlCenter: Boolean = true,
    val settingsMasterEnabled: Boolean = true,
    val settingsShowGoogleEntry: Boolean = false,
    val securityCenterMasterEnabled: Boolean = true,
    val securityCenterRestoreNetworkAssistant: Boolean = true,
    val scannerMasterEnabled: Boolean = true,
    val contactsMasterEnabled: Boolean = true,
    val contactsBlockBusinessHallAds: Boolean = true,
    val contactsDisableOfflineConfig: Boolean = true
)

data class SchedulePrefs(
    val scheduleMasterEnabled: Boolean = true,
    val calendarMasterEnabled: Boolean = true,
    val xiaoAiMasterEnabled: Boolean = true,
    val deskClockMasterEnabled: Boolean = true,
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
    val deskClockShowManagedAlarmHint: Boolean = true
)

data class PasskeyPrefs(
    val passkeyMasterEnabled: Boolean = true,
    val passkeySystemServer: Boolean = true,
    val passkeySettings: Boolean = true,
    val passkeySecurityCenter: Boolean = true,
    val passkeyScanner: Boolean = true
)

data class SuperLyricPrefs(
    val superLyricMasterEnabled: Boolean = true,
    val superLyricSystemServiceEnabled: Boolean = true,
    val superLyricDisabledApps: Set<String> = emptySet(),
    val superLyricLogLevel: Int = 0,
    val superLyricDexKitCacheVersion: Int = 0
)

data class HomePrefs(
    val miuiHomeMasterEnabled: Boolean = true,
    val miuiHomeFixPredictiveBack: Boolean = true,
    val miuiHomePredictiveBackDistanceDp: Int = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP,
    val miuiHomePredictiveBackCurvePercent: Int = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
)

data class FanqiePrefs(
    val fanqieMasterEnabled: Boolean = true,
    val fanqieBlockAds: Boolean = true,
    val fanqiePurifyUi: Boolean = true,
    val fanqieUnlockLocalVip: Boolean = true,
    val fanqieAntiDetect: Boolean = true
)

data class ThemePrefs(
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
    val showNavBadge: Boolean = true
)

const val CURRENT_LEGAL_AGREEMENT_VERSION = 2

data class OnboardingPrefs(
    val legalAccepted: Boolean = false,
    val legalAcceptedVersion: Int = 0,
    val onboardingCompleted: Boolean = false
) {
    val isLegalUpToDate: Boolean
        get() = legalAccepted && legalAcceptedVersion >= CURRENT_LEGAL_AGREEMENT_VERSION
}

data class CoolApkPrefs(
    val coolapkMasterEnabled: Boolean = true,
    val coolapkRemoveSplashAds: Boolean = true,
    val coolapkRemoveFeedSponsor: Boolean = true,
    val coolapkRemoveReplySponsor: Boolean = true,
    val coolapkRemoveDetailSponsor: Boolean = false,
    val coolapkRemoveRelatedData: Boolean = false,
    val coolapkRemoveSameTopicFeed: Boolean = false,
    val coolapkRemoveTopicDeviceRecommend: Boolean = false,
    val coolapkRemoveAutoComment: Boolean = false,
    val coolapkRemoveSearchHotWords: Boolean = false,
    val coolapkRemoveSearchHotRankings: Boolean = false,
    val coolapkBlockSelfUpdate: Boolean = false,
    val coolapkHiddenBottomNavMask: Int = 0
)

data class BilibiliPrefs(
    val bilibiliMasterEnabled: Boolean = true,
    val bilibiliRemoveSplashAds: Boolean = true,
    val bilibiliRemoveFeedAds: Boolean = true,
    val bilibiliRemoveDynamicSearchAds: Boolean = true,
    val bilibiliRemovePlayerDetailAds: Boolean = true
)

data class DeveloperPrefs(
    val developerOptionsUnlocked: Boolean = false,
    val showDebugFloatingButton: Boolean = false,
    val mainLogLevel: Int = 0,
    val hostVerboseLogEnabled: Boolean = false,
    val hostVerboseLogExpiresAtMs: Long = 0L
)

/**
 * Aggregated snapshot of all module preferences across domain slices.
 * Preserves 1:1 field semantics with the legacy HyperEnhancedRepository.ModulePreferences.
 */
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
    val legalAcceptedVersion: Int = 0,
    val onboardingCompleted: Boolean = false,
    val developerOptionsUnlocked: Boolean = false,
    val showDebugFloatingButton: Boolean = false,
    val mainLogLevel: Int = 0,
    val hostVerboseLogEnabled: Boolean = false,
    val hostVerboseLogExpiresAtMs: Long = 0L,
    val systemUiIcons: SystemUiIconsPrefs = SystemUiIconsPrefs(),
    val coolapk: CoolApkPrefs = CoolApkPrefs(),
    val bilibili: BilibiliPrefs = BilibiliPrefs(),
    val systemTweaksMasterEnabled: Boolean = true,
    val systemPurifyMasterEnabled: Boolean = true,
    val scheduleMasterEnabled: Boolean = true,
    val intentResolver: IntentResolverPrefs = IntentResolverPrefs()
) {
    val intentResolverMasterEnabled: Boolean
        get() = intentResolver.intentResolverMasterEnabled

    val global: GlobalPrefs
        get() = GlobalPrefs(globalEnabled = globalEnabled)

    val systemTweaks: SystemTweaksPrefs
        get() = SystemTweaksPrefs(
            systemMasterEnabled = systemMasterEnabled,
            systemTweaksMasterEnabled = systemTweaksMasterEnabled,
            systemPurifyMasterEnabled = systemPurifyMasterEnabled,
            systemMediaVolumeStepsEnabled = systemMediaVolumeStepsEnabled,
            systemMediaVolumeSteps = systemMediaVolumeSteps,
            systemMediaVolumeSyncControlCenter = systemMediaVolumeSyncControlCenter,
            settingsMasterEnabled = settingsMasterEnabled,
            settingsShowGoogleEntry = settingsShowGoogleEntry,
            securityCenterMasterEnabled = securityCenterMasterEnabled,
            securityCenterRestoreNetworkAssistant = securityCenterRestoreNetworkAssistant,
            scannerMasterEnabled = scannerMasterEnabled,
            contactsMasterEnabled = contactsMasterEnabled,
            contactsBlockBusinessHallAds = contactsBlockBusinessHallAds,
            contactsDisableOfflineConfig = contactsDisableOfflineConfig
        )

    val schedule: SchedulePrefs
        get() = SchedulePrefs(
            scheduleMasterEnabled = scheduleMasterEnabled,
            calendarMasterEnabled = calendarMasterEnabled,
            xiaoAiMasterEnabled = xiaoAiMasterEnabled,
            deskClockMasterEnabled = deskClockMasterEnabled,
            importToCalendar = importToCalendar,
            importToXiaoAi = importToXiaoAi,
            enableModuleReminder = enableModuleReminder,
            leadMinutes = leadMinutes,
            dedupMode = dedupMode,
            calendarInjectIcsImport = calendarInjectIcsImport,
            calendarInjectPresets = calendarInjectPresets,
            calendarInjectExport = calendarInjectExport,
            xiaoAiReviveAcademicImport = xiaoAiReviveAcademicImport,
            xiaoAiTakeoverCourseReminder = xiaoAiTakeoverCourseReminder,
            xiaoAiHideMusicAds = xiaoAiHideMusicAds,
            xiaoAiCustomMusicSources = xiaoAiCustomMusicSources,
            xiaoAiMusicIncludePackages = xiaoAiMusicIncludePackages,
            xiaoAiMusicExcludePackages = xiaoAiMusicExcludePackages,
            deskClockInjectAlarmControl = deskClockInjectAlarmControl,
            deskClockShowManagedAlarmHint = deskClockShowManagedAlarmHint
        )

    val passkey: PasskeyPrefs
        get() = PasskeyPrefs(
            passkeyMasterEnabled = passkeyMasterEnabled,
            passkeySystemServer = passkeySystemServer,
            passkeySettings = passkeySettings,
            passkeySecurityCenter = passkeySecurityCenter,
            passkeyScanner = passkeyScanner
        )

    val superLyric: SuperLyricPrefs
        get() = SuperLyricPrefs(
            superLyricMasterEnabled = superLyricMasterEnabled,
            superLyricSystemServiceEnabled = superLyricSystemServiceEnabled,
            superLyricDisabledApps = superLyricDisabledApps,
            superLyricLogLevel = superLyricLogLevel,
            superLyricDexKitCacheVersion = superLyricDexKitCacheVersion
        )

    val home: HomePrefs
        get() = HomePrefs(
            miuiHomeMasterEnabled = miuiHomeMasterEnabled,
            miuiHomeFixPredictiveBack = miuiHomeFixPredictiveBack,
            miuiHomePredictiveBackDistanceDp = miuiHomePredictiveBackDistanceDp,
            miuiHomePredictiveBackCurvePercent = miuiHomePredictiveBackCurvePercent
        )

    val fanqie: FanqiePrefs
        get() = FanqiePrefs(
            fanqieMasterEnabled = fanqieMasterEnabled,
            fanqieBlockAds = fanqieBlockAds,
            fanqiePurifyUi = fanqiePurifyUi,
            fanqieUnlockLocalVip = fanqieUnlockLocalVip,
            fanqieAntiDetect = fanqieAntiDetect
        )

    val theme: ThemePrefs
        get() = ThemePrefs(
            themeMode = themeMode,
            enableMonet = enableMonet,
            monetKeyColorIndex = monetKeyColorIndex,
            monetPaletteStyle = monetPaletteStyle,
            monetColorSpec = monetColorSpec,
            enableBlur = enableBlur,
            enableLiquidGlass = enableLiquidGlass,
            dynamicLogoShowTrack = dynamicLogoShowTrack,
            dynamicLogoOpacityPercent = dynamicLogoOpacityPercent,
            uiScalePercent = uiScalePercent,
            showNavBadge = showNavBadge
        )

    val isLegalUpToDate: Boolean
        get() = legalAccepted && legalAcceptedVersion >= CURRENT_LEGAL_AGREEMENT_VERSION

    val onboarding: OnboardingPrefs
        get() = OnboardingPrefs(
            legalAccepted = legalAccepted,
            legalAcceptedVersion = legalAcceptedVersion,
            onboardingCompleted = onboardingCompleted
        )

    val developer: DeveloperPrefs
        get() = DeveloperPrefs(
            developerOptionsUnlocked = developerOptionsUnlocked,
            showDebugFloatingButton = showDebugFloatingButton,
            mainLogLevel = mainLogLevel,
            hostVerboseLogEnabled = hostVerboseLogEnabled,
            hostVerboseLogExpiresAtMs = hostVerboseLogExpiresAtMs
        )

    fun withGlobal(slice: GlobalPrefs): ModulePreferences = copy(
        globalEnabled = slice.globalEnabled
    )

    fun withSystemTweaks(slice: SystemTweaksPrefs): ModulePreferences = copy(
        systemMasterEnabled = slice.systemMasterEnabled,
        systemTweaksMasterEnabled = slice.systemTweaksMasterEnabled,
        systemPurifyMasterEnabled = slice.systemPurifyMasterEnabled,
        systemMediaVolumeStepsEnabled = slice.systemMediaVolumeStepsEnabled,
        systemMediaVolumeSteps = slice.systemMediaVolumeSteps,
        systemMediaVolumeSyncControlCenter = slice.systemMediaVolumeSyncControlCenter,
        settingsMasterEnabled = slice.settingsMasterEnabled,
        settingsShowGoogleEntry = slice.settingsShowGoogleEntry,
        securityCenterMasterEnabled = slice.securityCenterMasterEnabled,
        securityCenterRestoreNetworkAssistant = slice.securityCenterRestoreNetworkAssistant,
        scannerMasterEnabled = slice.scannerMasterEnabled,
        contactsMasterEnabled = slice.contactsMasterEnabled,
        contactsBlockBusinessHallAds = slice.contactsBlockBusinessHallAds,
        contactsDisableOfflineConfig = slice.contactsDisableOfflineConfig
    )

    fun withIntentResolver(slice: IntentResolverPrefs): ModulePreferences = copy(
        intentResolver = slice
    )

    fun withSchedule(slice: SchedulePrefs): ModulePreferences = copy(
        scheduleMasterEnabled = slice.scheduleMasterEnabled,
        calendarMasterEnabled = slice.calendarMasterEnabled,
        xiaoAiMasterEnabled = slice.xiaoAiMasterEnabled,
        deskClockMasterEnabled = slice.deskClockMasterEnabled,
        importToCalendar = slice.importToCalendar,
        importToXiaoAi = slice.importToXiaoAi,
        enableModuleReminder = slice.enableModuleReminder,
        leadMinutes = slice.leadMinutes,
        dedupMode = slice.dedupMode,
        calendarInjectIcsImport = slice.calendarInjectIcsImport,
        calendarInjectPresets = slice.calendarInjectPresets,
        calendarInjectExport = slice.calendarInjectExport,
        xiaoAiReviveAcademicImport = slice.xiaoAiReviveAcademicImport,
        xiaoAiTakeoverCourseReminder = slice.xiaoAiTakeoverCourseReminder,
        xiaoAiHideMusicAds = slice.xiaoAiHideMusicAds,
        xiaoAiCustomMusicSources = slice.xiaoAiCustomMusicSources,
        xiaoAiMusicIncludePackages = slice.xiaoAiMusicIncludePackages,
        xiaoAiMusicExcludePackages = slice.xiaoAiMusicExcludePackages,
        deskClockInjectAlarmControl = slice.deskClockInjectAlarmControl,
        deskClockShowManagedAlarmHint = slice.deskClockShowManagedAlarmHint
    )

    fun withPasskey(slice: PasskeyPrefs): ModulePreferences = copy(
        passkeyMasterEnabled = slice.passkeyMasterEnabled,
        passkeySystemServer = slice.passkeySystemServer,
        passkeySettings = slice.passkeySettings,
        passkeySecurityCenter = slice.passkeySecurityCenter,
        passkeyScanner = slice.passkeyScanner
    )

    fun withSuperLyric(slice: SuperLyricPrefs): ModulePreferences = copy(
        superLyricMasterEnabled = slice.superLyricMasterEnabled,
        superLyricSystemServiceEnabled = slice.superLyricSystemServiceEnabled,
        superLyricDisabledApps = slice.superLyricDisabledApps,
        superLyricLogLevel = slice.superLyricLogLevel,
        superLyricDexKitCacheVersion = slice.superLyricDexKitCacheVersion
    )

    fun withHome(slice: HomePrefs): ModulePreferences = copy(
        miuiHomeMasterEnabled = slice.miuiHomeMasterEnabled,
        miuiHomeFixPredictiveBack = slice.miuiHomeFixPredictiveBack,
        miuiHomePredictiveBackDistanceDp = slice.miuiHomePredictiveBackDistanceDp,
        miuiHomePredictiveBackCurvePercent = slice.miuiHomePredictiveBackCurvePercent
    )

    fun withFanqie(slice: FanqiePrefs): ModulePreferences = copy(
        fanqieMasterEnabled = slice.fanqieMasterEnabled,
        fanqieBlockAds = slice.fanqieBlockAds,
        fanqiePurifyUi = slice.fanqiePurifyUi,
        fanqieUnlockLocalVip = slice.fanqieUnlockLocalVip,
        fanqieAntiDetect = slice.fanqieAntiDetect
    )

    fun withTheme(slice: ThemePrefs): ModulePreferences = copy(
        themeMode = slice.themeMode,
        enableMonet = slice.enableMonet,
        monetKeyColorIndex = slice.monetKeyColorIndex,
        monetPaletteStyle = slice.monetPaletteStyle,
        monetColorSpec = slice.monetColorSpec,
        enableBlur = slice.enableBlur,
        enableLiquidGlass = slice.enableLiquidGlass,
        dynamicLogoShowTrack = slice.dynamicLogoShowTrack,
        dynamicLogoOpacityPercent = slice.dynamicLogoOpacityPercent,
        uiScalePercent = slice.uiScalePercent,
        showNavBadge = slice.showNavBadge
    )

    fun withOnboarding(slice: OnboardingPrefs): ModulePreferences = copy(
        legalAccepted = slice.legalAccepted,
        legalAcceptedVersion = slice.legalAcceptedVersion,
        onboardingCompleted = slice.onboardingCompleted
    )

    fun withDeveloper(slice: DeveloperPrefs): ModulePreferences = copy(
        developerOptionsUnlocked = slice.developerOptionsUnlocked,
        showDebugFloatingButton = slice.showDebugFloatingButton,
        mainLogLevel = slice.mainLogLevel,
        hostVerboseLogEnabled = slice.hostVerboseLogEnabled,
        hostVerboseLogExpiresAtMs = slice.hostVerboseLogExpiresAtMs
    )

    fun withSystemUiIcons(slice: SystemUiIconsPrefs): ModulePreferences = copy(
        systemUiIcons = slice
    )

    fun withCoolApk(slice: CoolApkPrefs): ModulePreferences = copy(
        coolapk = slice
    )

    fun withBilibili(slice: BilibiliPrefs): ModulePreferences = copy(
        bilibili = slice
    )

    companion object {
        fun fromSlices(
            global: GlobalPrefs = GlobalPrefs(),
            systemTweaks: SystemTweaksPrefs = SystemTweaksPrefs(),
            schedule: SchedulePrefs = SchedulePrefs(),
            passkey: PasskeyPrefs = PasskeyPrefs(),
            superLyric: SuperLyricPrefs = SuperLyricPrefs(),
            home: HomePrefs = HomePrefs(),
            fanqie: FanqiePrefs = FanqiePrefs(),
            theme: ThemePrefs = ThemePrefs(),
            onboarding: OnboardingPrefs = OnboardingPrefs(),
            developer: DeveloperPrefs = DeveloperPrefs(),
            systemUiIcons: SystemUiIconsPrefs = SystemUiIconsPrefs(),
            coolapk: CoolApkPrefs = CoolApkPrefs(),
            bilibili: BilibiliPrefs = BilibiliPrefs(),
            intentResolver: IntentResolverPrefs = IntentResolverPrefs()
        ): ModulePreferences = ModulePreferences()
            .withGlobal(global)
            .withSystemTweaks(systemTweaks)
            .withSchedule(schedule)
            .withPasskey(passkey)
            .withSuperLyric(superLyric)
            .withHome(home)
            .withFanqie(fanqie)
            .withTheme(theme)
            .withOnboarding(onboarding)
            .withDeveloper(developer)
            .withSystemUiIcons(systemUiIcons)
            .withCoolApk(coolapk)
            .withBilibili(bilibili)
            .withIntentResolver(intentResolver)
    }
}
