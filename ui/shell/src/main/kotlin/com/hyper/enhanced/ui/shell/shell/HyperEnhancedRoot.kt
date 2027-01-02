package com.hyper.enhanced.ui.shell.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.CURRENT_LEGAL_AGREEMENT_VERSION
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.LocalAppIconProvider
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.design.FeedbackBannerMessage
import com.hyper.enhanced.design.HyperAppTheme
import com.hyper.enhanced.design.HyperFeedbackPillOverlay
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.model.HyperRoute
import com.hyper.enhanced.ui.shell.model.SystemFeatureIds
import com.hyper.enhanced.ui.shell.model.computeEnabledFeatureCount
import com.hyper.enhanced.ui.shell.model.navigateToPackage
import com.hyper.enhanced.ui.shell.model.popSafe
import com.hyper.enhanced.ui.shell.model.pushUnique
import com.hyper.enhanced.ui.shell.model.toDesignThemeConfig
import com.hyper.enhanced.ui.shell.sections.sysui.SystemUiIconDetailScreen
import com.hyper.enhanced.ui.shell.sections.sysui.SystemUiIconPositionScreen
import com.hyper.enhanced.ui.shell.settings.AboutScreen
import com.hyper.enhanced.ui.shell.settings.DeveloperOptionsScreen
import com.hyper.enhanced.ui.shell.settings.FingerprintCalibrationScreen
import com.hyper.enhanced.ui.shell.settings.HmaOssScopeManagerScreen
import com.hyper.enhanced.ui.shell.settings.HmaOssTemplateEditorScreen
import com.hyper.enhanced.ui.shell.settings.IntentFilterAppsScreen
import com.hyper.enhanced.ui.shell.settings.IntentPinnedAppsScreen
import com.hyper.enhanced.ui.shell.settings.OnboardingFlowScreen
import com.hyper.enhanced.ui.shell.settings.PifEditorScreen
import com.hyper.enhanced.ui.shell.settings.SchemeManagerScreen
import com.hyper.enhanced.ui.shell.settings.SystemlessBackendScreen
import com.hyper.enhanced.ui.shell.settings.ThemeSettingsScreen
import com.hyper.enhanced.ui.shell.settings.XiaoAiMusicSourcesScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.PrivacySecurity
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@Composable
fun HyperEnhancedRoot(
    env: HostEnvironmentSnapshot?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    buildInfo: AppBuildInfo,
    actions: HostShellActions,
    appIconProvider: LocalAppIconProvider? = null,
    feedbackBanner: FeedbackBannerMessage? = null,
    diagnostics: DiagnosticsViewSnapshot = DiagnosticsViewSnapshot(),
    systemlessBackend: SystemlessBackendView = SystemlessBackendView(),
    hmaOssState: HmaOssStateView = HmaOssStateView(),
    pifState: PifStateView = PifStateView()
) {
    val haptics = rememberHyperHaptics()
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    val navBackStack = rememberNavBackStack<HyperRoute>(HyperRoute.Main)
    val isOnRootRoute by remember(navBackStack) { derivedStateOf { navBackStack.size <= 1 } }
    var replayOnboarding by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val navItems = remember {
        listOf(
            HyperNavTab("主页", MiuixIcons.Symbol.HomeScreen),
            HyperNavTab("隐藏", MiuixIcons.Symbol.PrivacySecurity),
            HyperNavTab("设置", MiuixIcons.Symbol.Settings),
            HyperNavTab("关于", MiuixIcons.Symbol.Info)
        )
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(pagerState.currentPage) }
    var isTabNavigating by remember { mutableStateOf(false) }
    var tabNavJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(pagerState.currentPage, isTabNavigating) {
        if (!isTabNavigating && selectedTab != pagerState.currentPage) {
            selectedTab = pagerState.currentPage
        }
    }
    fun navigateToTab(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, navItems.lastIndex)
        if (clamped == selectedTab && pagerState.currentPage == clamped) return
        tabNavJob?.cancel()
        selectedTab = clamped
        isTabNavigating = true
        tabNavJob = coroutineScope.launch {
            val myJob = coroutineContext.job
            try {
                pagerState.springAnimateToPage(clamped)
            } finally {
                if (tabNavJob == myJob) {
                    isTabNavigating = false
                    if (pagerState.currentPage != clamped) {
                        selectedTab = pagerState.currentPage
                    }
                }
            }
        }
    }

    val isOnHomeTab = selectedTab == 0
    val enabledFeatureCount = remember(prefs, env) { computeEnabledFeatureCount(prefs, env) }
    val designConfig = remember(prefs) { prefs.toDesignThemeConfig() }

    CompositionLocalProvider(LocalShellAppIconProvider provides appIconProvider) {
        HyperAppTheme(config = designConfig) {
            Scaffold(
                modifier = Modifier.fillMaxSize()
            ) { _ ->
                val needsLegalAcceptance = !prefs.isLegalUpToDate
                val showOnboarding = needsLegalAcceptance || !prefs.onboardingCompleted || replayOnboarding
                Box(modifier = Modifier.fillMaxSize()) {
                    if (showOnboarding) {
                        BackHandler(enabled = replayOnboarding && !needsLegalAcceptance && prefs.onboardingCompleted) {
                            replayOnboarding = false
                        }
                        OnboardingFlowScreen(
                            requireLegalAgreement = needsLegalAcceptance,
                            isFirstPartyOnly = buildInfo.isFirstPartyOnly,
                            isLegalUpdateOnly = needsLegalAcceptance && prefs.onboardingCompleted,
                            onGrantPermissionsRoot = {
                                haptics.confirm()
                                actions.onGrantPermissionsRoot()
                            },
                            onExitApp = actions::onExitApp,
                            onAcceptLegal = {
                                actions.onUpdatePrefs(
                                    prefs.copy(
                                        legalAccepted = true,
                                        legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION
                                    )
                                )
                            },
                            onCompleteOnboarding = {
                                replayOnboarding = false
                                if (needsLegalAcceptance || !prefs.onboardingCompleted) {
                                    actions.onUpdatePrefs(
                                        prefs.copy(
                                            legalAccepted = true,
                                            legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                                            onboardingCompleted = true
                                        )
                                    )
                                }
                            }
                        )
                    } else {
                        val navCornerRadius = rememberNavSystemCornerRadius()
                        val navBackdropColor = MiuixTheme.colorScheme.background
                        val navEffects = remember(navCornerRadius, navBackdropColor) {
                            NavDisplayEffects(
                                enableCornerClip = true,
                                cornerClipRadius = navCornerRadius,
                                cornerClipMode = NavCornerClipMode.Leading,
                                dimAmount = 0.5f,
                                blockInputDuringTransition = false,
                                backdropColor = navBackdropColor
                            )
                        }
                        val swipeBackDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
                            NavSwipeDirection.RightToLeft
                        } else {
                            NavSwipeDirection.LeftToRight
                        }
                        NavDisplay(
                            backStack = navBackStack,
                            modifier = Modifier.fillMaxSize(),
                            onBack = { navBackStack.popSafe() },
                            transition = NavTransitions.MiuixDefault,
                            effects = navEffects
                        ) {
                            entry<HyperRoute.Main>(swipeDismiss = NavSwipeDirection.None) {
                                BackHandler(enabled = isOnHomeTab && searchQuery.isNotEmpty()) {
                                    searchQuery = ""
                                }
                                BackHandler(enabled = !isOnHomeTab) {
                                    navigateToTab(0)
                                }
                                val navBackdrop = rememberLayerBackdrop()
                                val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                                val bottomNavPadding = navBarInset + 86.dp
                                val isAboutActiveProvider = remember(pagerState) {
                                    { pagerState.settledPage == 3 && !pagerState.isScrollInProgress }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MiuixTheme.colorScheme.background)
                                ) {
                                    val pagerContainerModifier = if (prefs.enableBlur) {
                                        Modifier
                                            .fillMaxSize()
                                            .layerBackdrop(navBackdrop)
                                    } else {
                                        Modifier.fillMaxSize()
                                    }
                                    Box(modifier = pagerContainerModifier) {
                                        HorizontalPager(
                                            state = pagerState,
                                            userScrollEnabled = false,
                                            modifier = Modifier.fillMaxSize(),
                                            beyondViewportPageCount = 3
                                        ) { tab ->
                                            when (tab) {
                                                0 -> HomeAppsTab(
                                                    env = env,
                                                    lsposedFramework = lsposedFramework,
                                                    prefs = prefs,
                                                    searchQuery = searchQuery,
                                                    onSearchQueryChange = { searchQuery = it },
                                                    bottomNavPadding = bottomNavPadding,
                                                    onRefreshEnv = {
                                                        haptics.tap()
                                                        actions.onRefreshEnv()
                                                    },
                                                    onToggleGlobalEnabled = { enabled ->
                                                        haptics.tick()
                                                        actions.onUpdatePrefs(prefs.copy(globalEnabled = enabled))
                                                    },
                                                    onOpenSystemFeature = { featureId ->
                                                        if (featureId == SystemFeatureIds.FINGERPRINT_CALIBRATION) {
                                                            navBackStack.pushUnique(HyperRoute.FingerprintCalibration)
                                                        } else {
                                                            navBackStack.pushUnique(HyperRoute.SystemFeature(featureId))
                                                        }
                                                    },
                                                    onOpenHostApp = { pkg ->
                                                        navBackStack.pushUnique(HyperRoute.HostApp(pkg))
                                                    },
                                                    onRestartRegularScopes = {
                                                        haptics.confirm()
                                                        actions.onRestartRegularScopes()
                                                    },
                                                    onRestartSystemUi = {
                                                        haptics.confirm()
                                                        actions.onRestartSystemUi()
                                                    },
                                                    onRebootDevice = {
                                                        haptics.confirm()
                                                        actions.onRebootDevice()
                                                    },
                                                    isFirstPartyOnly = buildInfo.isFirstPartyOnly
                                                )
                                                1 -> EnvironmentHideTab(
                                                    hmaOssState = hmaOssState,
                                                    pifState = pifState,
                                                    isActiveTab = pagerState.currentPage == 1,
                                                    bottomNavPadding = bottomNavPadding,
                                                    onRefresh = actions::onRefreshHmaOss,
                                                    onSaveConfig = actions::onSaveHmaOssConfig,
                                                    onRestoreBackup = actions::onRestoreHmaOssBackup,
                                                    onExportConfigJson = actions::onExportHmaOssConfigJson,
                                                    onRequestImportConfigJson = actions::onRequestImportHmaOssConfigJson,
                                                    onOpenTemplateEditor = { name ->
                                                        navBackStack.pushUnique(HyperRoute.HmaOssTemplateEditor(name))
                                                    },
                                                    onOpenScopeManager = {
                                                        navBackStack.pushUnique(HyperRoute.HmaOssScopeManager)
                                                    },
                                                    onRefreshPif = actions::onRefreshPif,
                                                    onSavePifConfig = actions::onSavePifConfig,
                                                    onRestorePifBackup = actions::onRestorePifBackup,
                                                    onFetchPixelBetaCandidates = actions::onFetchPixelBetaCandidates,
                                                    onRestartGmsUnstable = actions::onRestartGmsUnstable,
                                                    onExportPifText = actions::onExportPifText,
                                                    onRequestImportPifText = actions::onRequestImportPifText,
                                                    onReadClipboardText = actions::onReadClipboardText,
                                                    onOpenPifEditor = {
                                                        navBackStack.pushUnique(HyperRoute.PifEditor)
                                                    },
                                                    onShowFeedback = actions::onShowFeedback
                                                )
                                                2 -> SettingsTab(
                                                    prefs = prefs,
                                                    env = env,
                                                    buildInfo = buildInfo,
                                                    bottomNavPadding = bottomNavPadding,
                                                    systemlessBackend = systemlessBackend,
                                                    onOpenThemeSettings = {
                                                        haptics.tap()
                                                        navBackStack.pushUnique(HyperRoute.ThemeSettings)
                                                    },
                                                    onOpenSystemlessBackend = {
                                                        haptics.tap()
                                                        navBackStack.pushUnique(HyperRoute.SystemlessBackend)
                                                    },
                                                    onOpenDeveloperOptions = {
                                                        haptics.tap()
                                                        navBackStack.pushUnique(HyperRoute.DeveloperOptions())
                                                    },
                                                    onOpenDebugDrawer = {
                                                        haptics.tap()
                                                        actions.onOpenDebugDrawer()
                                                    },
                                                    onGrantPermissionsRoot = {
                                                        haptics.confirm()
                                                        actions.onGrantPermissionsRoot()
                                                    }
                                                )
                                                else -> AboutScreen(
                                                    buildInfo = buildInfo,
                                                    enableMonet = prefs.enableMonet,
                                                    dynamicLogoShowTrack = prefs.dynamicLogoShowTrack,
                                                    dynamicLogoOpacityPercent = prefs.dynamicLogoOpacityPercent,
                                                    isActiveTabProvider = isAboutActiveProvider,
                                                    bottomNavPadding = bottomNavPadding,
                                                    onOpenUrl = actions::onOpenUrl,
                                                    onOpenOnboarding = { replayOnboarding = true },
                                                    developerOptionsUnlocked = prefs.developerOptionsUnlocked,
                                                    onUnlockDeveloperOptions = {
                                                        if (!prefs.developerOptionsUnlocked) {
                                                            actions.onUpdatePrefs(prefs.copy(developerOptionsUnlocked = true))
                                                        }
                                                    },
                                                    onShowFeedback = actions::onShowFeedback
                                                )
                                            }
                                        }
                                    }

                                    HyperBottomNavigationBar(
                                        items = navItems,
                                        selectedIndex = selectedTab,
                                        homeBadgeCount = if (prefs.showNavBadge) enabledFeatureCount else 0,
                                        backdrop = navBackdrop,
                                        enableBlur = prefs.enableBlur,
                                        enableLiquidGlass = prefs.enableLiquidGlass,
                                        onSelect = { targetIndex ->
                                            if (targetIndex != selectedTab) {
                                                haptics.tick()
                                                navigateToTab(targetIndex)
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                }
                            }
                            entry<HyperRoute.SystemFeature>(swipeDismiss = swipeBackDirection) { route ->
                                SystemFeatureDetailScreen(
                                    featureId = route.featureId,
                                    env = env,
                                    prefs = prefs,
                                    onProbeSuperLyric = actions::onProbeSuperLyric,
                                    onBack = { navBackStack.popSafe() },
                                    onRefreshEnv = {
                                        haptics.tap()
                                        actions.onRefreshEnv()
                                    },
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onRebootDevice = {
                                        haptics.confirm()
                                        actions.onRebootDevice()
                                    },
                                    onRestartSystemUi = {
                                        haptics.confirm()
                                        actions.onRestartSystemUi()
                                    },
                                    onOpenDeveloperLogs = { tag ->
                                        haptics.tap()
                                        navBackStack.pushUnique(
                                            HyperRoute.DeveloperOptions(
                                                initialTag = tag,
                                                initialSection = 0
                                            )
                                        )
                                    },
                                    onOpenXiaoAiMusicSources = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.XiaoAiMusicSources)
                                    },
                                    onOpenSchemeManager = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SchemeManager)
                                    },
                                    onOpenIntentFilterApps = { mode ->
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.IntentFilterApps(mode))
                                    },
                                    onOpenIntentPinnedApps = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.IntentPinnedApps)
                                    },
                                    onOpenSystemUiIconDetail = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SystemUiIconDetail)
                                    },
                                    onOpenSystemUiIconPosition = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SystemUiIconPosition)
                                    },
                                    onNavigateToRoute = { targetRoute ->
                                        haptics.tap()
                                        navBackStack.navigateToPackage(targetRoute)
                                    },
                                    isFirstPartyOnly = buildInfo.isFirstPartyOnly,
                                    onGetXiaoAiMcpState = actions::onGetXiaoAiMcpState,
                                    onToggleXiaoAiMcpService = actions::onToggleXiaoAiMcpService,
                                    onCopyXiaoAiMcpConfigJson = actions::onCopyXiaoAiMcpConfigJson,
                                    onRotateXiaoAiMcpToken = actions::onRotateXiaoAiMcpToken,
                                    onSyncXiaoAiMcpViaRoot = actions::onSyncXiaoAiMcpViaRoot,
                                    onConfirmRestartApp = { pkg, name ->
                                        haptics.confirm()
                                        actions.onRestartHostApp(pkg, name)
                                    }
                                )
                            }
                            entry<HyperRoute.HostApp>(swipeDismiss = swipeBackDirection) { route ->
                                HostAppDetailScreen(
                                    packageName = route.packageName,
                                    env = env,
                                    prefs = prefs,
                                    onProbeSuperLyric = actions::onProbeSuperLyric,
                                    onBack = { navBackStack.popSafe() },
                                    onRefreshEnv = {
                                        haptics.tap()
                                        actions.onRefreshEnv()
                                    },
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onGetXiaoAiMcpState = actions::onGetXiaoAiMcpState,
                                    onToggleXiaoAiMcpService = actions::onToggleXiaoAiMcpService,
                                    onCopyXiaoAiMcpConfigJson = actions::onCopyXiaoAiMcpConfigJson,
                                    onRotateXiaoAiMcpToken = actions::onRotateXiaoAiMcpToken,
                                    onSyncXiaoAiMcpViaRoot = actions::onSyncXiaoAiMcpViaRoot,
                                    onRebootDevice = {
                                        haptics.confirm()
                                        actions.onRebootDevice()
                                    },
                                    onRestartSystemUi = {
                                        haptics.confirm()
                                        actions.onRestartSystemUi()
                                    },
                                    onOpenDeveloperLogs = { tag ->
                                        haptics.tap()
                                        navBackStack.pushUnique(
                                            HyperRoute.DeveloperOptions(
                                                initialTag = tag,
                                                initialSection = 0
                                            )
                                        )
                                    },
                                    onOpenXiaoAiMusicSources = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.XiaoAiMusicSources)
                                    },
                                    onOpenSystemUiIconDetail = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SystemUiIconDetail)
                                    },
                                    onOpenSystemUiIconPosition = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SystemUiIconPosition)
                                    },
                                    isFirstPartyOnly = buildInfo.isFirstPartyOnly,
                                    onNavigateToHostApp = { targetPkg ->
                                        haptics.tap()
                                        navBackStack.navigateToPackage(HyperRoute.HostApp(targetPkg))
                                    },
                                    onConfirmRestartApp = { pkg, name ->
                                        haptics.confirm()
                                        actions.onRestartHostApp(pkg, name)
                                    }
                                )
                            }
                            entry<HyperRoute.ThemeSettings>(swipeDismiss = swipeBackDirection) {
                                ThemeSettingsScreen(
                                    prefs = prefs,
                                    onBack = { navBackStack.popSafe() },
                                    onUpdatePrefs = actions::onUpdatePrefs
                                )
                            }
                            entry<HyperRoute.SystemlessBackend>(swipeDismiss = swipeBackDirection) {
                                SystemlessBackendScreen(
                                    state = systemlessBackend,
                                    onBack = { navBackStack.popSafe() },
                                    onRefresh = actions::onRefreshSystemlessBackend,
                                    onApplyMounts = {
                                        haptics.confirm()
                                        actions.onApplySystemlessMounts()
                                    }
                                )
                            }
                            entry<HyperRoute.FingerprintCalibration>(swipeDismiss = swipeBackDirection) {
                                FingerprintCalibrationScreen(
                                    state = systemlessBackend,
                                    onBack = { navBackStack.popSafe() },
                                    onOpenBackendSettings = {
                                        haptics.tap()
                                        navBackStack.pushUnique(HyperRoute.SystemlessBackend)
                                    },
                                    onRefresh = actions::onRefreshSystemlessBackend,
                                    onCreateProfile = { name ->
                                        haptics.confirm()
                                        actions.onCreateFpProfile(name)
                                    },
                                    onActivateProfile = { profileId ->
                                        haptics.confirm()
                                        actions.onActivateFpProfile(profileId)
                                    },
                                    onDeleteProfile = { profileId ->
                                        haptics.confirm()
                                        actions.onDeleteFpProfile(profileId)
                                    },
                                    onLaunchCalibration = {
                                        haptics.confirm()
                                        actions.onLaunchFpCalibration()
                                    },
                                    onSyncCalibration = {
                                        haptics.confirm()
                                        actions.onSyncFpCalibration()
                                    },
                                    onClearRuntimeCache = {
                                        haptics.confirm()
                                        actions.onClearFpRuntimeCache()
                                    },
                                    onRollbackToFactory = {
                                        haptics.confirm()
                                        actions.onRollbackFpToFactory()
                                    }
                                )
                            }
                            entry<HyperRoute.XiaoAiMusicSources>(swipeDismiss = swipeBackDirection) {
                                XiaoAiMusicSourcesScreen(
                                    prefs = prefs,
                                    onScanApps = actions::onScanMusicApps,
                                    onInvalidateScanCache = actions::onInvalidateAppScanCache,
                                    onBack = { navBackStack.popSafe() },
                                    onUpdatePrefs = actions::onUpdatePrefs
                                )
                            }
                            entry<HyperRoute.SchemeManager>(swipeDismiss = swipeBackDirection) {
                                SchemeManagerScreen(
                                    prefs = prefs,
                                    onScanSchemes = actions::onScanRegisteredSchemes,
                                    onScanApps = actions::onScanFilterableApps,
                                    onInvalidateCache = actions::onInvalidateAppScanCache,
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.IntentFilterApps>(swipeDismiss = swipeBackDirection) { route ->
                                IntentFilterAppsScreen(
                                    mode = route.mode,
                                    prefs = prefs,
                                    onScanApps = actions::onScanFilterableApps,
                                    onInvalidateScanCache = actions::onInvalidateAppScanCache,
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.IntentPinnedApps>(swipeDismiss = swipeBackDirection) {
                                IntentPinnedAppsScreen(
                                    prefs = prefs,
                                    onScanApps = actions::onScanFilterableApps,
                                    onInvalidateScanCache = actions::onInvalidateAppScanCache,
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.SystemUiIconDetail>(swipeDismiss = swipeBackDirection) {
                                SystemUiIconDetailScreen(
                                    prefs = prefs,
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onRestartSystemUi = {
                                        haptics.confirm()
                                        actions.onRestartSystemUi()
                                    },
                                    onShowFeedback = actions::onShowFeedback,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.SystemUiIconPosition>(swipeDismiss = swipeBackDirection) {
                                SystemUiIconPositionScreen(
                                    prefs = prefs,
                                    onUpdatePrefs = actions::onUpdatePrefs,
                                    onShowFeedback = actions::onShowFeedback,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.DeveloperOptions>(swipeDismiss = swipeBackDirection) { route ->
                                DeveloperOptionsScreen(
                                    prefs = prefs,
                                    diagnostics = diagnostics,
                                    buildInfo = buildInfo,
                                    actions = actions,
                                    initialTag = route.initialTag,
                                    initialSection = route.initialSection,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.HmaOssTemplateEditor>(swipeDismiss = swipeBackDirection) { route ->
                                HmaOssTemplateEditorScreen(
                                    templateName = route.templateName,
                                    config = hmaOssState.config,
                                    onScanApps = actions::onScanFilterableApps,
                                    onInvalidateScanCache = actions::onInvalidateAppScanCache,
                                    onSaveConfig = actions::onSaveHmaOssConfig,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.HmaOssScopeManager>(swipeDismiss = swipeBackDirection) {
                                HmaOssScopeManagerScreen(
                                    config = hmaOssState.config,
                                    onScanApps = actions::onScanFilterableApps,
                                    onInvalidateScanCache = actions::onInvalidateAppScanCache,
                                    onSaveConfig = actions::onSaveHmaOssConfig,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                            entry<HyperRoute.PifEditor>(swipeDismiss = swipeBackDirection) {
                                PifEditorScreen(
                                    state = pifState,
                                    onSaveConfig = actions::onSavePifConfig,
                                    onBack = { navBackStack.popSafe() }
                                )
                            }
                        }
                    }

                    val feedbackBottomOffset = when {
                        showOnboarding -> 92.dp
                        isOnRootRoute -> 96.dp
                        else -> 24.dp
                    }
                    HyperFeedbackPillOverlay(
                        feedbackBanner = feedbackBanner,
                        onDismiss = actions::onDismissFeedback,
                        bottomOffset = feedbackBottomOffset,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
