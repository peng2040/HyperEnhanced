package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val PINNED_CANDIDATE_FILTERS = listOf(
    AppListFilter.USER,
    AppListFilter.SYSTEM,
    AppListFilter.ALL
)
private val PINNED_CANDIDATE_SORTS = listOf(
    AppListSort.NAME_ASC,
    AppListSort.PACKAGE_ASC
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IntentPinnedAppsScreen(
    prefs: ModulePreferences,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onInvalidateScanCache: () -> Unit = {},
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilterName by rememberSaveable { mutableStateOf(AppListFilter.USER.name) }
    var selectedSortName by rememberSaveable { mutableStateOf(AppListSort.NAME_ASC.name) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }

    val selectedFilter = runCatching { AppListFilter.valueOf(selectedFilterName) }
        .getOrDefault(AppListFilter.USER)
        .let { if (it in PINNED_CANDIDATE_FILTERS) it else AppListFilter.USER }
    val selectedSort = runCatching { AppListSort.valueOf(selectedSortName) }
        .getOrDefault(AppListSort.NAME_ASC)
        .let { if (it in PINNED_CANDIDATE_SORTS) it else AppListSort.NAME_ASC }
    val debouncedQuery = rememberDebouncedQuery(searchQuery)

    BackHandler(enabled = searchQuery.isNotEmpty()) {
        searchQuery = ""
    }

    val appsState by produceState<List<FilterableAppItem>?>(
        initialValue = null,
        key1 = onScanApps,
        key2 = refreshToken
    ) {
        value = null
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val irPrefs = prefs.intentResolver
    val pinnedList = irPrefs.uiPinnedPackages
    val pinnedSet = remember(pinnedList) { pinnedList.toSet() }
    val appByPkg = remember(appsState) { appsState.orEmpty().associateBy { it.packageName } }

    val candidateApps = remember(appsState, pinnedSet, selectedFilter, selectedSort, debouncedQuery) {
        val unpinned = appsState.orEmpty().filter { it.packageName !in pinnedSet }
        filterAndSortApps(
            items = unpinned,
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { false }
        )
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

    fun updatePinned(next: List<String>) {
        onUpdatePrefs(prefs.withIntentResolver(irPrefs.copy(uiPinnedPackages = next)))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "置顶应用排序",
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Back,
                                contentDescription = "返回",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onInvalidateScanCache()
                                refreshToken++
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "重新扫描应用",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                )
            }
        ) { paddingValues ->
            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress) {
                    focusManager.clearFocus()
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
                    .imePadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = paddingValues.calculateBottomPadding() + 28.dp
                )
            ) {
                item(key = "pinned_intro") {
                    HyperCeilerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "已置顶 ${pinnedList.size} 个应用",
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                if (pinnedList.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showClearDialog = true }
                                            .semantics(mergeDescendants = true) { role = Role.Button }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "清空",
                                            style = MiuixTheme.textStyles.footnote1,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "置顶列表按此处顺序优先排在系统分享面板与打开方式最前面，并覆盖系统默认的笔记/小爱/互传插队排序。未添加任何应用时不启用置顶 Hook。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (pinnedList.isNotEmpty()) {
                    item(key = "pinned_header") {
                        HyperSmallTitle(text = "当前置顶顺序")
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    groupedCardItemsIndexed(
                        items = pinnedList,
                        key = { _, pkg -> "pinned_$pkg" },
                        contentType = "pinned_row",
                        dividerStartPadding = 72.dp
                    ) { index, pkg ->
                        val item = appByPkg[pkg]
                        val label = item?.label ?: pkg
                        val iconBitmap = rememberShellAppIconBitmap(pkg)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.primary
                            )
                            AppIconBadge(
                                pkg = pkg,
                                label = label,
                                iconBitmap = iconBitmap,
                                neutralBadgeBg = neutralBadgeBg
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MiuixTheme.textStyles.headline2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = pkg,
                                    style = MiuixTheme.textStyles.footnote1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallOrderActionButton(
                                    text = "↑",
                                    accessibilityLabel = "上移 $label",
                                    enabled = index > 0,
                                    bg = neutralBadgeBg,
                                    isDark = isDark,
                                    onClick = {
                                        haptics.tick()
                                        val next = pinnedList.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index - 1, moved)
                                        updatePinned(next)
                                    }
                                )
                                SmallOrderActionButton(
                                    text = "↓",
                                    accessibilityLabel = "下移 $label",
                                    enabled = index < pinnedList.lastIndex,
                                    bg = neutralBadgeBg,
                                    isDark = isDark,
                                    onClick = {
                                        haptics.tick()
                                        val next = pinnedList.toMutableList()
                                        val moved = next.removeAt(index)
                                        next.add(index + 1, moved)
                                        updatePinned(next)
                                    }
                                )
                                SmallOrderActionButton(
                                    text = "移除",
                                    accessibilityLabel = "移除 $label",
                                    enabled = true,
                                    bg = neutralBadgeBg,
                                    isDark = isDark,
                                    isDestructive = true,
                                    onClick = {
                                        haptics.tick()
                                        updatePinned(pinnedList.filterNot { it == pkg })
                                    }
                                )
                            }
                        }
                    }
                    item(key = "pinned_spacer") {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                item(key = "add_header") {
                    HyperSmallTitle(text = "添加应用")
                    Spacer(modifier = Modifier.height(6.dp))
                }

                stickyHeader(key = "pinned_filter_bar") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.background)
                    ) {
                        AppListFilterBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSearch = { focusManager.clearFocus() },
                            filters = PINNED_CANDIDATE_FILTERS,
                            selectedFilter = selectedFilter,
                            onSelectFilter = {
                                haptics.tick()
                                selectedFilterName = it.name
                            },
                            sorts = PINNED_CANDIDATE_SORTS,
                            selectedSort = selectedSort,
                            onSelectSort = {
                                haptics.tick()
                                selectedSortName = it.name
                            },
                            resultCount = candidateApps.size,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                if (appsState == null) {
                    item(key = "pinned_loading") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "正在扫描本机可排序应用…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else if (candidateApps.isEmpty()) {
                    item(key = "pinned_empty") {
                        val canReset = searchQuery.isNotBlank() || selectedFilter != AppListFilter.ALL
                        EmptyFilterResultCard(
                            message = if (debouncedQuery.trim().isEmpty()) {
                                "当前分类下暂无可添加应用"
                            } else {
                                "未找到匹配的应用"
                            },
                            showReset = canReset,
                            onReset = {
                                searchQuery = ""
                                selectedFilterName = AppListFilter.ALL.name
                            }
                        )
                    }
                } else {
                    groupedCardItemsIndexed(
                        items = candidateApps,
                        key = { _, app -> "cand_${app.packageName}" },
                        contentType = "candidate_row"
                    ) { _, app ->
                        val iconBitmap = rememberShellAppIconBitmap(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick()
                                    updatePinned(pinnedList + app.packageName)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                pkg = app.packageName,
                                label = app.label,
                                iconBitmap = iconBitmap,
                                neutralBadgeBg = neutralBadgeBg
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = app.label,
                                    style = MiuixTheme.textStyles.headline2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = app.packageName,
                                    style = MiuixTheme.textStyles.footnote1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(neutralBadgeBg)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "置顶",
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = showClearDialog,
            title = "清空全部置顶应用？",
            summary = "将清空全部 ${pinnedList.size} 个置顶应用，恢复系统默认排序。",
            onDismissRequest = { showClearDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showClearDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认清空",
                    colors = hyperDestructiveTextButtonColors(),
                    onClick = {
                        showClearDialog = false
                        updatePinned(emptyList())
                        haptics.confirm()
                        onShowFeedback("已清空置顶应用列表", false)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AppIconBadge(
    pkg: String,
    label: String,
    iconBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    neutralBadgeBg: Color
) {
    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap,
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(neutralBadgeBg),
            contentAlignment = Alignment.Center
        ) {
            Symbol(
                symbol = MiuixIcons.Symbol.Link,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SmallOrderActionButton(
    text: String,
    accessibilityLabel: String,
    enabled: Boolean,
    bg: Color,
    isDark: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor = when {
        !enabled -> bg.copy(alpha = 0.06f)
        isDestructive -> if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE)
        else -> bg
    }
    val textColor = when {
        !enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
        isDestructive -> if (isDark) Color(0xFFFF9AA0) else Color(0xFFB71C1C)
        else -> MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = accessibilityLabel
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(containerColor)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
        }
    }
}
