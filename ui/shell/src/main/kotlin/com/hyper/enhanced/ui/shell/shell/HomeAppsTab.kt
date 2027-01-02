package com.hyper.enhanced.ui.shell.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperHeroIconKind
import com.hyper.enhanced.design.HyperHeroWatermarkIcon
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import com.hyper.enhanced.ui.shell.settings.ActiveFilterStatusStrip
import com.hyper.enhanced.ui.shell.settings.ExpandableTopSearchBar
import com.hyper.enhanced.ui.shell.settings.HyperSlidingTabRow
import com.hyper.enhanced.ui.shell.settings.TopBarSearchAndFilterActions
import com.hyper.enhanced.ui.shell.model.HealthCheckTarget
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.HostAppEntry
import com.hyper.enhanced.ui.shell.model.ScopeDiagnostic
import com.hyper.enhanced.ui.shell.model.SystemFeatureEntry
import com.hyper.enhanced.ui.shell.model.SystemFeatureGroup
import com.hyper.enhanced.ui.shell.model.SystemFeatureIds
import com.hyper.enhanced.ui.shell.model.buildSystemFeatureEntries
import com.hyper.enhanced.ui.shell.model.countBilibiliActiveFeatures
import com.hyper.enhanced.ui.shell.model.countCoolApkActiveFeatures
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

private val CompactSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)
private val HOME_SEGMENTS = listOf("系统功能", "第三方应用")

private enum class HomeFilterMode(
    val menuLabel: String
) {
    ALL("全部"),
    ENABLED("已开启"),
    ABNORMAL("异常"),
    DISABLED("未开启");

    fun matches(state: HookBadgeState): Boolean = when (this) {
        ALL -> true
        ENABLED -> state == HookBadgeState.ACTIVE || state == HookBadgeState.PARTIAL
        ABNORMAL -> state == HookBadgeState.FAILED || state == HookBadgeState.PARTIAL
        DISABLED -> state == HookBadgeState.DISABLED
    }
}

private enum class HomeSortMode(
    val menuLabel: String
) {
    DEFAULT("默认分组"),
    STATUS("状态优先"),
    NAME("名称 A-Z")
}

private fun HookBadgeState.sortRank(): Int = when (this) {
    HookBadgeState.FAILED -> 0
    HookBadgeState.PARTIAL -> 1
    HookBadgeState.ACTIVE -> 2
    HookBadgeState.DISABLED -> 3
}

private fun List<SystemFeatureEntry>.applyFilterAndSort(
    filterMode: HomeFilterMode,
    sortMode: HomeSortMode
): List<SystemFeatureEntry> {
    val filtered = filter { filterMode.matches(it.badgeState) }
    return when (sortMode) {
        HomeSortMode.DEFAULT -> filtered
        HomeSortMode.STATUS -> filtered.sortedWith(
            compareBy<SystemFeatureEntry> { it.badgeState.sortRank() }
                .thenBy { it.displayName.lowercase() }
        )
        HomeSortMode.NAME -> filtered.sortedBy { it.displayName.lowercase() }
    }
}

private fun List<HostAppEntry>.applyAppFilterAndSort(
    filterMode: HomeFilterMode,
    sortMode: HomeSortMode
): List<HostAppEntry> {
    val filtered = filter { filterMode.matches(it.badgeState) }
    return when (sortMode) {
        HomeSortMode.DEFAULT -> filtered
        HomeSortMode.STATUS -> filtered.sortedWith(
            compareBy<HostAppEntry> { it.badgeState.sortRank() }
                .thenBy { it.displayName.lowercase() }
        )
        HomeSortMode.NAME -> filtered.sortedBy { it.displayName.lowercase() }
    }
}

@Composable
internal fun HyperSmallTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = CompactSmallTitleMargin
    )
}

private enum class PowerMenuAction(
    val title: String,
    val summary: String,
    val dialogTitle: String,
    val dialogSummary: String,
    val confirmLabel: String
) {
    RESTART_REGULAR_SCOPES(
        title = "重启常规作用域",
        summary = "不含 SystemUI 与系统框架",
        dialogTitle = "确认重启常规作用域？",
        dialogSummary = "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫、通讯录与拨号、番茄小说、酷安、哔哩哔哩及已安装的超级歌词音乐应用进程，使最新配置生效（不含 SystemUI 与系统框架）。",
        confirmLabel = "确认重启"
    ),
    RESTART_SYSTEM_UI(
        title = "重启 SystemUI",
        summary = "快速重启系统界面",
        dialogTitle = "确认重启系统界面？",
        dialogSummary = "将重启 SystemUI 进程，屏幕会短暂黑屏并在数秒内自动恢复，无需冷重启。",
        confirmLabel = "确认重启"
    ),
    REBOOT_DEVICE(
        title = "冷重启",
        summary = "重启手机以使系统框架生效",
        dialogTitle = "确认冷重启手机？",
        dialogSummary = "将立即重启设备以使系统框架（system_server）作用域生效，请确保未保存的工作已妥善保存。",
        confirmLabel = "立即重启"
    )
}

@Composable
internal fun HomeAppsTab(
    env: HostEnvironmentSnapshot?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    bottomNavPadding: Dp,
    systemListState: LazyListState = rememberLazyListState(),
    thirdPartyListState: LazyListState = rememberLazyListState(),
    onRefreshEnv: () -> Unit,
    onToggleGlobalEnabled: (Boolean) -> Unit,
    onOpenSystemFeature: (String) -> Unit,
    onOpenHostApp: (String) -> Unit,
    onRestartRegularScopes: () -> Unit,
    onRestartSystemUi: () -> Unit,
    onRebootDevice: () -> Unit,
    isFirstPartyOnly: Boolean = false
) {
    val scrollBehavior = MiuixScrollBehavior()
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    var pendingPowerAction by remember { mutableStateOf<PowerMenuAction?>(null) }
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var filterMode by rememberSaveable { mutableStateOf(HomeFilterMode.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(HomeSortMode.DEFAULT) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    val effectiveSegment = if (isFirstPartyOnly) 0 else selectedSegment.coerceIn(0, 1)
    val isSearching = searchQuery.trim().isNotEmpty()
    val isFilterOrSortActive = filterMode != HomeFilterMode.ALL || sortMode != HomeSortMode.DEFAULT
    val activeListState = systemListState

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) {
            isSearchExpanded = true
        }
    }

    val closeSearch = {
        focusManager.clearFocus()
        if (searchQuery.isNotEmpty()) {
            onSearchQueryChange("")
        }
        isSearchExpanded = false
    }
    val openSystemFeature: (String) -> Unit = { featureId ->
        haptics.tap()
        onOpenSystemFeature(featureId)
    }
    val openHostApp: (String) -> Unit = { packageName ->
        haptics.tap()
        onOpenHostApp(packageName)
    }

    BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty()) {
        closeSearch()
    }

    LaunchedEffect(activeListState.isScrollInProgress) {
        if (activeListState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    val powerMenuEntry = remember {
        DropdownEntry(
            items = PowerMenuAction.entries.map { action ->
                DropdownItem(
                    text = action.title,
                    summary = action.summary,
                    onClick = { pendingPowerAction = action }
                )
            }
        )
    }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val globalEnabled = prefs.globalEnabled
    val rootGranted = env?.kernelSuRootGranted == true
    val lsposedActive = env?.lsposedActive == true
    val fullyActive = globalEnabled && env != null && rootGranted && lsposedActive
    val partialActive = globalEnabled && env != null && !fullyActive && (rootGranted || lsposedActive)
    val notActive = globalEnabled && env != null && !fullyActive && !partialActive

    val homeIconKind = when {
        !globalEnabled -> HyperHeroIconKind.DISABLED
        env == null -> HyperHeroIconKind.LOADING
        fullyActive -> HyperHeroIconKind.OK
        partialActive -> HyperHeroIconKind.PARTIAL
        else -> HyperHeroIconKind.FAILED
    }

    val heroContainer by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFF3F1D21)
            notActive -> Color(0xFFFDECEE)
            fullyActive && isDark -> Color(0xFF1B3824)
            fullyActive -> Color(0xFFE6F4EA)
            partialActive && isDark -> Color(0xFF362814)
            partialActive -> Color(0xFFFFF4E2)
            else -> MiuixTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(280),
        label = "heroContainerColor"
    )
    val heroTitleColor by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFFFECED)
            notActive -> Color(0xFF5F1418)
            fullyActive && isDark -> Color(0xFFF4F8F5)
            fullyActive -> Color(0xFF123821)
            partialActive && isDark -> Color(0xFFFAF4EA)
            partialActive -> Color(0xFF4A3008)
            else -> MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "heroTitleColor"
    )
    val heroSubContent by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFE5B5B9)
            notActive -> Color(0xFF8C2D32)
            fullyActive && isDark -> Color(0xFFC4D6CA)
            fullyActive -> Color(0xFF41634E)
            partialActive && isDark -> Color(0xFFD6C8B4)
            partialActive -> Color(0xFF755A32)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroSubContentColor"
    )
    val heroBadgeColor by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFFF6B73)
            notActive -> Color(0xFFD93025)
            fullyActive && isDark -> Color(0xFF30C45A)
            fullyActive -> Color(0xFF28A745)
            partialActive && isDark -> Color(0xFFE0A03B)
            partialActive -> Color(0xFFC87D14)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroBadgeColor"
    )
    val heroStatusBadgeBg by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0x38FF6B73)
            notActive -> Color(0x21D93025)
            fullyActive && isDark -> Color(0x3830C45A)
            fullyActive -> Color(0x2428A745)
            partialActive && isDark -> Color(0x38E0A03B)
            partialActive -> Color(0x26C87D14)
            isDark -> Color(0x339A9AA0)
            else -> Color(0x246E6E73)
        },
        animationSpec = tween(280),
        label = "heroStatusBadgeBg"
    )
    val heroStatusBadgeText by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFFF9AA0)
            notActive -> Color(0xFFB71C1C)
            fullyActive && isDark -> Color(0xFF6CE38C)
            fullyActive -> Color(0xFF145E26)
            partialActive && isDark -> Color(0xFFF4C16B)
            partialActive -> Color(0xFF7A4700)
            isDark -> Color(0xFFC2C2C8)
            else -> Color(0xFF55555A)
        },
        animationSpec = tween(280),
        label = "heroStatusBadgeText"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = if (fullyActive || notActive) 1.02f else if (partialActive) 0.98f else 0.94f,
        animationSpec = HyperMotion.SnappySpring,
        label = "heroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = when {
            (fullyActive || notActive) && isDark -> 0.90f
            fullyActive || notActive -> 0.86f
            partialActive && isDark -> 0.86f
            partialActive -> 0.82f
            !globalEnabled -> 0.52f
            else -> 0.55f
        },
        animationSpec = HyperMotion.EffectSpring,
        label = "heroWatermarkAlpha"
    )

    val systemFeatures = remember(env, prefs) {
        buildSystemFeatureEntries(env, prefs)
    }

    val superLyricInstalledVersions = remember(env) {
        env?.installedSuperLyricMusicVersions.orEmpty()
    }
    val fanqieActive = if (globalEnabled && prefs.fanqieMasterEnabled) {
        listOf(
            prefs.fanqieBlockAds,
            prefs.fanqiePurifyUi,
            prefs.fanqieUnlockLocalVip,
            prefs.fanqieAntiDetect
        ).count { it }
    } else 0
    val coolapkActive = if (globalEnabled && prefs.coolapk.coolapkMasterEnabled) {
        countCoolApkActiveFeatures(prefs.coolapk)
    } else 0
    val bilibiliActive = if (globalEnabled && prefs.bilibili.bilibiliMasterEnabled) {
        countBilibiliActiveFeatures(prefs.bilibili)
    } else 0

    val (thirdPartyPurifyApps, thirdPartyMusicApps) = remember(
        env,
        globalEnabled,
        isFirstPartyOnly,
        prefs.superLyricDisabledApps,
        fanqieActive,
        coolapkActive,
        bilibiliActive,
        superLyricInstalledVersions
    ) {
        if (isFirstPartyOnly) return@remember emptyList<HostAppEntry>() to emptyList<HostAppEntry>()

        fun ScopeDiagnostic.toRowBadgeState(): HookBadgeState =
            if (badgeState == HookBadgeState.FAILED && isPartial) HookBadgeState.PARTIAL else badgeState

        val fanqieDiag = diagnoseAppScopes(env, fanqieActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_FANQIE)))
        val coolapkDiag = diagnoseAppScopes(env, coolapkActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_COOLAPK)))
        val bilibiliDiag = diagnoseAppScopes(env, bilibiliActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_BILIBILI)))

        val purifyList = buildList {
            if (env == null || env.fanqieInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_FANQIE,
                        displayName = "番茄小说",
                        subtitle = HostCatalogRegistry.PKG_FANQIE,
                        verifiedVersion = "7.4.3.32",
                        installedVersion = env?.fanqieVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.fanqieInstalled ?: true,
                        keywords = "番茄 番茄小说 小说 去广告 开屏 阅读器 听书 净化 vip 反检测 fanqie dragon read",
                        badgeText = "$fanqieActive/4",
                        badgeState = fanqieDiag.toRowBadgeState(),
                        failureSummary = fanqieDiag.shortSummary
                    )
                )
            }
            if (env == null || env.coolapkInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_COOLAPK,
                        displayName = "酷安",
                        subtitle = HostCatalogRegistry.PKG_COOLAPK,
                        verifiedVersion = "16.6.1 ~ 16.7.5",
                        installedVersion = env?.coolapkVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.coolapkInstalled ?: true,
                        keywords = "酷安 coolapk market 去广告 开屏 信息流 赞助 评论区 推广 热搜 热榜 屏蔽更新 底部导航 purifier",
                        badgeText = "$coolapkActive/12",
                        badgeState = coolapkDiag.toRowBadgeState(),
                        failureSummary = coolapkDiag.shortSummary
                    )
                )
            }
            if (env == null || env.bilibiliInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_BILIBILI,
                        displayName = "哔哩哔哩",
                        subtitle = HostCatalogRegistry.PKG_BILIBILI,
                        verifiedVersion = "7.x ~ 8.x",
                        installedVersion = env?.bilibiliVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.bilibiliInstalled ?: true,
                        keywords = "哔哩哔哩 b站 bilibili danmaku bili 去广告 开屏 信息流 动态 搜索 播放页 详情页 完播 推广",
                        badgeText = "$bilibiliActive/4",
                        badgeState = bilibiliDiag.toRowBadgeState(),
                        failureSummary = bilibiliDiag.shortSummary
                    )
                )
            }
        }

        val musicList = HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS
            .filter { it.packageName in superLyricInstalledVersions }
            .sortedBy { it.displayName.lowercase() }
            .mapNotNull { spec ->
                val installedVer = superLyricInstalledVersions[spec.packageName] ?: return@mapNotNull null
                val active = if (globalEnabled && spec.packageName !in prefs.superLyricDisabledApps) 1 else 0
                val diag = diagnoseAppScopes(env, active, listOf(HealthCheckTarget(spec.packageName)))
                HostAppEntry(
                    packageName = spec.packageName,
                    displayName = spec.displayName,
                    subtitle = spec.packageName,
                    verifiedVersion = "SuperLyric 4.2",
                    installedVersion = installedVer,
                    installed = true,
                    keywords = "${spec.displayName} ${spec.packageName} 超级歌词 superlyric 歌词 ${spec.acquireMode.label}",
                    badgeText = "$active/1",
                    badgeState = diag.toRowBadgeState(),
                    failureSummary = diag.shortSummary
                )
            }

        purifyList to musicList
    }

    val normalizedQuery = searchQuery.trim().lowercase()
    val filteredSystemFeatures = remember(systemFeatures, normalizedQuery, filterMode, sortMode) {
        val byQuery = if (normalizedQuery.isEmpty()) systemFeatures
        else systemFeatures.filter { entry ->
            entry.displayName.lowercase().contains(normalizedQuery) ||
                entry.subtitle.lowercase().contains(normalizedQuery) ||
                entry.group.title.lowercase().contains(normalizedQuery) ||
                entry.keywords.lowercase().contains(normalizedQuery) ||
                entry.scopePackages.any { it.lowercase().contains(normalizedQuery) }
        }
        byQuery.applyFilterAndSort(filterMode, sortMode)
    }
    val filteredPurifyApps = remember(thirdPartyPurifyApps, normalizedQuery, filterMode, sortMode) {
        val byQuery = if (normalizedQuery.isEmpty()) thirdPartyPurifyApps
        else thirdPartyPurifyApps.filter { app ->
            app.displayName.lowercase().contains(normalizedQuery) ||
                app.packageName.lowercase().contains(normalizedQuery) ||
                app.subtitle.lowercase().contains(normalizedQuery) ||
                app.keywords.lowercase().contains(normalizedQuery)
        }
        byQuery.applyAppFilterAndSort(filterMode, sortMode)
    }
    val filteredMusicApps = remember(thirdPartyMusicApps, normalizedQuery, filterMode, sortMode) {
        val byQuery = if (normalizedQuery.isEmpty()) thirdPartyMusicApps
        else thirdPartyMusicApps.filter { app ->
            app.displayName.lowercase().contains(normalizedQuery) ||
                app.packageName.lowercase().contains(normalizedQuery) ||
                app.subtitle.lowercase().contains(normalizedQuery) ||
                app.keywords.lowercase().contains(normalizedQuery)
        }
        byQuery.applyAppFilterAndSort(filterMode, sortMode)
    }

    val groupedSystemFeatures = remember(filteredSystemFeatures) {
        SystemFeatureGroup.entries.mapNotNull { group ->
            val items = filteredSystemFeatures.filter { it.group == group }
            if (items.isEmpty()) null else group to items
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "HyperEnhanced",
                    scrollBehavior = scrollBehavior,
                    actions = {
                        TopBarSearchAndFilterActions(
                            isSearchExpanded = isSearchExpanded,
                            onToggleSearch = {
                                if (isSearchExpanded) closeSearch() else isSearchExpanded = true
                            },
                            filters = HomeFilterMode.entries,
                            selectedFilter = filterMode,
                            onSelectFilter = { filterMode = it },
                            filterLabel = { it.menuLabel },
                            sorts = HomeSortMode.entries,
                            selectedSort = sortMode,
                            onSelectSort = { sortMode = it },
                            sortLabel = { it.menuLabel },
                            isFilterOrSortActive = isFilterOrSortActive,
                            onBeforeFilterAction = { focusManager.clearFocus() }
                        )
                        OverlayIconDropdownMenu(
                            entry = powerMenuEntry,
                            renderInRootScaffold = false
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Power,
                                    contentDescription = "电源与重启菜单",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                ExpandableTopSearchBar(
                    expanded = isSearchExpanded,
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    onSearch = { focusManager.clearFocus() },
                    onClose = closeSearch,
                    placeholder = if (isFirstPartyOnly) "搜索功能" else "搜索功能或应用"
                )

                LazyColumn(
                    state = activeListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(
                        top = 8.dp,
                        bottom = bottomNavPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isSearchExpanded) {
                        item(key = "home_hero_card") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        cornerRadius = 20.dp,
                        colors = CardDefaults.defaultColors(color = heroContainer),
                        pressFeedbackType = PressFeedbackType.Sink
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .heightIn(min = 82.dp)
                                .clipToBounds()
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .springPressClickable(
                                        scaleDown = 0.985f,
                                        onClick = onRefreshEnv
                                    )
                                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                            ) {
                                val lspApi = remember(lsposedFramework) {
                                    Regex("""API\s*(\d+)""", RegexOption.IGNORE_CASE)
                                        .find(lsposedFramework)?.groupValues?.getOrNull(1) ?: "102"
                                }
                                val heroTitle = when {
                                    !globalEnabled -> "已停用"
                                    env == null -> "检测中"
                                    fullyActive -> "已激活"
                                    partialActive -> "部分激活"
                                    else -> "未激活"
                                }
                                val heroStatusLabel = when {
                                    !globalEnabled -> "未工作"
                                    env == null -> null
                                    fullyActive -> "工作中"
                                    partialActive -> "已受限"
                                    else -> "已停止"
                                }
                                val heroSubtitle = when {
                                    env == null -> "正在检测运行环境"
                                    rootGranted && lsposedActive -> "ROOT · LSPosed API $lspApi"
                                    rootGranted -> "LSPosed 未激活"
                                    lsposedActive -> "ROOT 未授权"
                                    else -> "ROOT 与 LSPosed 未就绪"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = heroTitle,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = heroTitleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!heroStatusLabel.isNullOrBlank()) {
                                        HyperStatusBadge(
                                            text = heroStatusLabel,
                                            containerColor = heroStatusBadgeBg,
                                            contentColor = heroStatusBadgeText
                                        )
                                    }
                                }
                                Text(
                                    text = heroSubtitle,
                                    style = MiuixTheme.textStyles.body2,
                                    color = heroSubContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .fillMaxHeight()
                                    .springPressClickable(scaleDown = 0.92f) {
                                        onToggleGlobalEnabled(!globalEnabled)
                                    }
                            ) {
                                HyperHeroWatermarkIcon(
                                    kind = homeIconKind,
                                    tint = heroBadgeColor,
                                    scale = watermarkScale,
                                    alpha = watermarkAlpha,
                                    contentDescription = if (globalEnabled) "关闭模块总开关" else "开启模块总开关",
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                )
                            }
                        }
                    }
                    }
                }

                if (!isFirstPartyOnly && !isSearching && !isSearchExpanded) {
                    item(key = "home_segment_tabs") {
                        HyperSlidingTabRow(
                            tabs = HOME_SEGMENTS,
                            selectedIndex = effectiveSegment,
                            onSelect = { index -> selectedSegment = index },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        )
                    }
                }

                if (isFilterOrSortActive) {
                    item(key = "home_active_filter_strip") {
                        val activeLabel = listOfNotNull(
                            if (filterMode != HomeFilterMode.ALL) "筛选：${filterMode.menuLabel}" else null,
                            if (sortMode != HomeSortMode.DEFAULT) "排序：${sortMode.menuLabel}" else null
                        ).joinToString(" · ")
                        ActiveFilterStatusStrip(
                            summaryText = activeLabel,
                            showReset = true,
                            onReset = {
                                filterMode = HomeFilterMode.ALL
                                sortMode = HomeSortMode.DEFAULT
                            }
                        )
                    }
                }

                if (isSearching) {
                    if (groupedSystemFeatures.isEmpty() && filteredPurifyApps.isEmpty() && filteredMusicApps.isEmpty()) {
                        item(key = "home_search_empty") {
                            HomeEmptyFilterCard(
                                message = if (isFilterOrSortActive) "当前搜索和筛选条件下无匹配项" else "未找到匹配的功能或应用",
                                showReset = true,
                                resetLabel = if (isFilterOrSortActive) "重置" else "清空搜索",
                                        onReset = {
                                            haptics.tick()
                                            onSearchQueryChange("")
                                            filterMode = HomeFilterMode.ALL
                                            sortMode = HomeSortMode.DEFAULT
                                        }
                            )
                        }
                    } else if (sortMode != HomeSortMode.DEFAULT) {
                        val sortedTitle = if (sortMode == HomeSortMode.STATUS) "按状态排序" else "按名称排序"
                        if (filteredSystemFeatures.isNotEmpty()) {
                            item(key = "search_sys_sorted_title") { HyperSmallTitle(text = "系统功能 · $sortedTitle") }
                            item(key = "search_sys_sorted_card") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    filteredSystemFeatures.forEach { feature ->
                                        SystemFeatureRow(
                                            entry = feature,
                                            onClick = { openSystemFeature(feature.featureId) }
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredPurifyApps.isNotEmpty()) {
                            item(key = "search_purify_title") { HyperSmallTitle(text = "应用净化") }
                            item(key = "search_purify_card") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    filteredPurifyApps.forEach { app ->
                                        HostAppRow(
                                            entry = app,
                                            onClick = { openHostApp(app.packageName) }
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredMusicApps.isNotEmpty()) {
                            item(key = "search_music_title") { HyperSmallTitle(text = "超级歌词音乐应用") }
                            item(key = "search_music_card") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    filteredMusicApps.forEach { app ->
                                        HostAppRow(
                                            entry = app,
                                            onClick = { openHostApp(app.packageName) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        groupedSystemFeatures.forEach { (group, items) ->
                            item(key = "search_sys_title_${group.name}") {
                                HyperSmallTitle(text = group.title)
                            }
                            item(key = "search_sys_card_${group.name}") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    items.forEach { feature ->
                                        SystemFeatureRow(
                                            entry = feature,
                                            onClick = { openSystemFeature(feature.featureId) }
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredPurifyApps.isNotEmpty()) {
                            item(key = "search_purify_title") { HyperSmallTitle(text = "应用净化") }
                            item(key = "search_purify_card") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    filteredPurifyApps.forEach { app ->
                                        HostAppRow(
                                            entry = app,
                                            onClick = { openHostApp(app.packageName) }
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredMusicApps.isNotEmpty()) {
                            item(key = "search_music_title") { HyperSmallTitle(text = "超级歌词音乐应用") }
                            item(key = "search_music_card") {
                                HyperCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    filteredMusicApps.forEach { app ->
                                        HostAppRow(
                                            entry = app,
                                            onClick = { openHostApp(app.packageName) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "home_segment_content") {
                        AnimatedContent(
                            targetState = effectiveSegment,
                            transitionSpec = {
                                val direction = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(animationSpec = HyperMotion.SpatialSpring) { width ->
                                    direction * (width / 8)
                                } + fadeIn(animationSpec = HyperMotion.EffectSpring)) togetherWith
                                    (slideOutHorizontally(animationSpec = HyperMotion.SpatialSpring) { width ->
                                        -direction * (width / 8)
                                    } + fadeOut(animationSpec = HyperMotion.EffectSpring)) using null
                            },
                            label = "homeSegmentTransition"
                        ) { segment ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (segment == 0) {
                                    if (filteredSystemFeatures.isEmpty()) {
                                        HomeEmptyFilterCard(
                                            message = "当前条件下暂无匹配的系统功能",
                                            showReset = isFilterOrSortActive,
                                            onReset = {
                                                haptics.tick()
                                                filterMode = HomeFilterMode.ALL
                                                sortMode = HomeSortMode.DEFAULT
                                            }
                                        )
                                    } else if (sortMode != HomeSortMode.DEFAULT) {
                                        val sortedTitle = if (sortMode == HomeSortMode.STATUS) "按状态排序" else "按名称排序"
                                        HyperSmallTitle(text = sortedTitle)
                                        HyperCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp)
                                        ) {
                                            filteredSystemFeatures.forEach { feature ->
                                                SystemFeatureRow(
                                                    entry = feature,
                                                    onClick = { openSystemFeature(feature.featureId) }
                                                )
                                            }
                                        }
                                    } else {
                                        groupedSystemFeatures.forEach { (group, items) ->
                                            HyperSmallTitle(text = group.title)
                                            HyperCard(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp)
                                            ) {
                                                items.forEach { feature ->
                                                    SystemFeatureRow(
                                                        entry = feature,
                                                        onClick = { openSystemFeature(feature.featureId) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    if (filteredPurifyApps.isEmpty() && filteredMusicApps.isEmpty()) {
                                        HomeEmptyFilterCard(
                                            message = if (isFilterOrSortActive && (thirdPartyPurifyApps.isNotEmpty() || thirdPartyMusicApps.isNotEmpty())) {
                                                "当前条件下暂无匹配的第三方应用"
                                            } else {
                                                "未检测到已适配的第三方应用或音乐播放器"
                                            },
                                            showReset = isFilterOrSortActive && (thirdPartyPurifyApps.isNotEmpty() || thirdPartyMusicApps.isNotEmpty()),
                                            onReset = {
                                                haptics.tick()
                                                filterMode = HomeFilterMode.ALL
                                                sortMode = HomeSortMode.DEFAULT
                                            }
                                        )
                                    } else {
                                        if (filteredPurifyApps.isNotEmpty()) {
                                            HyperSmallTitle(text = "应用净化")
                                            HyperCard(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp)
                                            ) {
                                                filteredPurifyApps.forEach { app ->
                                                    HostAppRow(
                                                        entry = app,
                                                        onClick = { openHostApp(app.packageName) }
                                                    )
                                                }
                                            }
                                        }
                                        if (filteredMusicApps.isNotEmpty()) {
                                            HyperSmallTitle(text = "超级歌词音乐应用")
                                            HyperCard(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp)
                                            ) {
                                                filteredMusicApps.forEach { app ->
                                                    HostAppRow(
                                                        entry = app,
                                                        onClick = { openHostApp(app.packageName) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        val activePower = pendingPowerAction
        OverlayDialog(
            show = activePower != null,
            title = activePower?.dialogTitle.orEmpty(),
            summary = if (activePower == PowerMenuAction.RESTART_REGULAR_SCOPES && isFirstPartyOnly) {
                "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫及通讯录与拨号进程，使最新配置生效（不含 SystemUI 与系统框架）。"
            } else {
                activePower?.dialogSummary.orEmpty()
            },
            onDismissRequest = { pendingPowerAction = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingPowerAction = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = activePower?.confirmLabel ?: "确认",
                    colors = if (activePower == PowerMenuAction.REBOOT_DEVICE) {
                        hyperDestructiveTextButtonColors()
                    } else {
                        hyperWarningTonalTextButtonColors()
                    },
                    onClick = {
                        val action = pendingPowerAction
                        pendingPowerAction = null
                        if (action == PowerMenuAction.REBOOT_DEVICE) {
                            haptics.reject()
                        } else if (action != null) {
                            haptics.confirm()
                        }
                        when (action) {
                            PowerMenuAction.RESTART_REGULAR_SCOPES -> onRestartRegularScopes()
                            PowerMenuAction.RESTART_SYSTEM_UI -> onRestartSystemUi()
                            PowerMenuAction.REBOOT_DEVICE -> onRebootDevice()
                            null -> Unit
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HomeEmptyFilterCard(
    message: String,
    showReset: Boolean,
    onReset: () -> Unit,
    resetLabel: String = "重置筛选"
) {
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f)
            )
            if (showReset) {
                Spacer(modifier = Modifier.width(12.dp))
                TextButton(
                    text = resetLabel,
                    onClick = onReset
                )
            }
        }
    }
}

@Composable
private fun SystemFeatureRow(
    entry: SystemFeatureEntry,
    onClick: () -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

    val isWarningOrFailed = (entry.badgeState == HookBadgeState.FAILED || entry.badgeState == HookBadgeState.PARTIAL) &&
        !entry.failureSummary.isNullOrBlank()
    val summaryText = if (isWarningOrFailed) entry.failureSummary.orEmpty() else entry.subtitle
    val summaryColor = when (entry.badgeState) {
        HookBadgeState.FAILED -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        HookBadgeState.PARTIAL -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        else -> BasicComponentDefaults.summaryColor()
    }

    val isHighRisk = entry.featureId == SystemFeatureIds.FINGERPRINT_CALIBRATION
    val highRiskRowBg = if (isDark) Color(0xFF2E171A) else Color(0xFFFDF0F1)
    val highRiskIconBg = if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE)
    val highRiskFg = if (isDark) Color(0xFFFF8A90) else Color(0xFFB71C1C)

    val (badgeBg, badgeFg) = badgeColors(entry.badgeState, isDark)
    val iconTint = when {
        isHighRisk -> highRiskFg
        entry.isPlaceholder -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        else -> MiuixTheme.colorScheme.primary
    }

    ArrowPreference(
        modifier = if (isHighRisk) Modifier.background(highRiskRowBg) else Modifier,
        title = entry.displayName,
        summary = summaryText,
        summaryColor = summaryColor,
        startAction = {
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isHighRisk) highRiskIconBg else neutralBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Symbol(
                    symbol = entry.symbol,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        endActions = {
            if (isHighRisk) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HyperStatusBadge(
                        text = "高风险",
                        containerColor = highRiskIconBg,
                        contentColor = highRiskFg
                    )
                    HyperStatusBadge(
                        text = entry.badgeText,
                        containerColor = badgeBg,
                        contentColor = badgeFg,
                        modifier = Modifier.widthIn(min = 42.dp)
                    )
                }
            } else {
                HyperStatusBadge(
                    text = entry.badgeText,
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                    modifier = Modifier.widthIn(min = 42.dp)
                )
            }
        },
        onClick = onClick
    )
}

@Composable
private fun HostAppRow(
    entry: HostAppEntry,
    onClick: () -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val iconBitmap = if (entry.customSymbol == null) rememberShellAppIconBitmap(entry.packageName) else null

    val isWarningOrFailed = (entry.badgeState == HookBadgeState.FAILED || entry.badgeState == HookBadgeState.PARTIAL) &&
        !entry.failureSummary.isNullOrBlank()
    val summaryText = if (isWarningOrFailed) entry.failureSummary.orEmpty() else entry.subtitle
    val summaryColor = when (entry.badgeState) {
        HookBadgeState.FAILED -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        HookBadgeState.PARTIAL -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        else -> BasicComponentDefaults.summaryColor()
    }

    val (badgeBg, badgeFg) = badgeColors(entry.badgeState, isDark)

    ArrowPreference(
        title = entry.displayName,
        summary = summaryText,
        summaryColor = summaryColor,
        startAction = {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(neutralBadgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Symbol(
                        symbol = entry.customSymbol ?: MiuixIcons.Symbol.Key,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        endActions = {
            HyperStatusBadge(
                text = entry.badgeText,
                containerColor = badgeBg,
                contentColor = badgeFg,
                modifier = Modifier.widthIn(min = 42.dp)
            )
        },
        onClick = onClick
    )
}

private fun badgeColors(state: HookBadgeState, isDark: Boolean): Pair<Color, Color> = when (state) {
    HookBadgeState.ACTIVE -> if (isDark) {
        Color(0xFF1D3D27) to Color(0xFF4ADE80)
    } else {
        Color(0xFFE6F4EA) to Color(0xFF145E26)
    }
    HookBadgeState.PARTIAL -> if (isDark) {
        Color(0xFF362814) to Color(0xFFF5B94C)
    } else {
        Color(0xFFFFF4E2) to Color(0xFFB45309)
    }
    HookBadgeState.DISABLED -> if (isDark) {
        Color.White.copy(alpha = 0.10f) to Color.White.copy(alpha = 0.60f)
    } else {
        Color.Black.copy(alpha = 0.06f) to Color(0xFF525866)
    }
    HookBadgeState.FAILED -> if (isDark) {
        Color(0xFF3F1D21) to Color(0xFFFF8A90)
    } else {
        Color(0xFFFDECEE) to Color(0xFFC62828)
    }
}
