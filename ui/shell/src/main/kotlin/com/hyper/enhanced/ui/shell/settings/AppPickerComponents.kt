package com.hyper.enhanced.ui.shell.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.springAnimateToPage

enum class AppListFilter(val label: String) {
    USER("用户应用"),
    SYSTEM("系统应用"),
    SELECTED("已启用"),
    ALL("全部")
}

enum class AppListSort(val label: String) {
    SELECTED_FIRST("已选优先"),
    NAME_ASC("按名称"),
    PACKAGE_ASC("按包名")
}

internal fun <T> filterAndSortApps(
    items: List<T>,
    filter: AppListFilter,
    sort: AppListSort,
    query: String,
    labelSelector: (T) -> String,
    packageSelector: (T) -> String,
    isSystemSelector: (T) -> Boolean,
    isSelectedSelector: (T) -> Boolean
): List<T> {
    val q = query.trim().lowercase()
    val filtered = items.filter { item ->
        val matchesFilter = when (filter) {
            AppListFilter.USER -> !isSystemSelector(item)
            AppListFilter.SYSTEM -> isSystemSelector(item)
            AppListFilter.SELECTED -> isSelectedSelector(item)
            AppListFilter.ALL -> true
        }
        if (!matchesFilter) return@filter false
        if (q.isEmpty()) return@filter true
        labelSelector(item).lowercase().contains(q) ||
            packageSelector(item).lowercase().contains(q)
    }
    return when (sort) {
        AppListSort.SELECTED_FIRST -> filtered.sortedWith(
            compareByDescending<T> { isSelectedSelector(it) }
                .thenBy { labelSelector(it).lowercase() }
                .thenBy { packageSelector(it) }
        )
        AppListSort.NAME_ASC -> filtered.sortedWith(
            compareBy<T> { labelSelector(it).lowercase() }
                .thenBy { packageSelector(it) }
        )
        AppListSort.PACKAGE_ASC -> filtered.sortedWith(
            compareBy<T> { packageSelector(it).lowercase() }
                .thenBy { labelSelector(it).lowercase() }
        )
    }
}

@Composable
internal fun rememberDebouncedQuery(query: String, delayMs: Long = 180L): String {
    var debounced by remember { mutableStateOf(query) }
    LaunchedEffect(query, delayMs) {
        if (query.isEmpty()) {
            debounced = ""
        } else {
            delay(delayMs)
            debounced = query
        }
    }
    return debounced
}

@Composable
internal fun TopBarSaveIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescription: String = "保存"
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val activeBg = MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.12f)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        backgroundColor = if (enabled) activeBg else Color.Unspecified,
        cornerRadius = 22.dp,
        minHeight = 44.dp,
        minWidth = 44.dp
    ) {
        Symbol(
            symbol = MiuixIcons.Symbol.Ok,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onBackground.copy(alpha = 0.32f)
            },
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
internal fun CompactIconActionButton(
    symbol: VariableSymbol,
    contentDescription: String,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    tint: Color? = null,
    containerColor: Color? = null,
    onClick: () -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val resolvedBg = when {
        !enabled -> neutralBg.copy(alpha = 0.05f)
        containerColor != null -> containerColor
        isDestructive -> if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE)
        else -> neutralBg
    }
    val resolvedTint = when {
        !enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.40f)
        tint != null -> tint
        isDestructive -> if (isDark) Color(0xFFFF9AA0) else Color(0xFFB71C1C)
        else -> MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .springPressClickable(
                enabled = enabled,
                scaleDown = 0.90f,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(resolvedBg),
            contentAlignment = Alignment.Center
        ) {
            Symbol(
                symbol = symbol,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun HyperSlidingTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHyperHaptics()
    val backdrop = rememberLayerBackdrop()
    GlassSegmentedTabRow(
        tabs = tabs,
        selectedIndex = selectedIndex,
        onSelect = { index ->
            if (index != selectedIndex) {
                haptics.tick()
                onSelect(index)
            }
        },
        backdrop = backdrop,
        surfaceAlpha = 0f,
        shadow = null,
        modifier = modifier
    )
}

@Stable
internal class SyncedTabPager(
    val pagerState: PagerState,
    val selectedIndex: Int,
    val selectTab: (Int) -> Unit
)

@Composable
internal fun rememberSyncedTabPager(
    pageCount: Int,
    initialPage: Int = 0
): SyncedTabPager {
    val safeCount = pageCount.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )
    var selectedIndex by rememberSaveable { mutableIntStateOf(pagerState.currentPage) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHyperHaptics()
    var isProgrammatic by remember { mutableStateOf(false) }
    var navJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(pagerState.currentPage, isProgrammatic) {
        if (!isProgrammatic && selectedIndex != pagerState.currentPage) {
            selectedIndex = pagerState.currentPage
            haptics.tick()
        }
    }

    val selectTab = remember(pagerState, safeCount, scope) {
        { targetIndex: Int ->
            val clamped = targetIndex.coerceIn(0, safeCount - 1)
            if (clamped != selectedIndex || pagerState.currentPage != clamped) {
                navJob?.cancel()
                selectedIndex = clamped
                isProgrammatic = true
                navJob = scope.launch {
                    val myJob = coroutineContext.job
                    try {
                        pagerState.springAnimateToPage(clamped)
                    } finally {
                        if (navJob == myJob) {
                            isProgrammatic = false
                            if (pagerState.currentPage != clamped) {
                                selectedIndex = pagerState.currentPage
                            }
                        }
                    }
                }
            }
        }
    }

    return SyncedTabPager(
        pagerState = pagerState,
        selectedIndex = selectedIndex.coerceIn(0, safeCount - 1),
        selectTab = selectTab
    )
}

@Composable
internal fun <F, S> TopBarSearchAndFilterActions(
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    filters: List<F>,
    selectedFilter: F,
    onSelectFilter: (F) -> Unit,
    filterLabel: (F) -> String,
    sorts: List<S>,
    selectedSort: S,
    onSelectSort: (S) -> Unit,
    sortLabel: (S) -> String,
    isFilterOrSortActive: Boolean,
    onBeforeFilterAction: () -> Unit = {}
) {
    val haptics = rememberHyperHaptics()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val activeActionBg = MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.12f)

    val filterMenuEntry = remember(filters, selectedFilter, filterLabel) {
        DropdownEntry(
            items = filters.map { item ->
                DropdownItem(
                    text = filterLabel(item),
                    selected = item == selectedFilter,
                    onClick = {
                        haptics.tick()
                        onBeforeFilterAction()
                        onSelectFilter(item)
                    }
                )
            }
        )
    }
    val sortMenuEntry = remember(sorts, selectedSort, sortLabel) {
        DropdownEntry(
            items = sorts.map { item ->
                DropdownItem(
                    text = sortLabel(item),
                    selected = item == selectedSort,
                    onClick = {
                        haptics.tick()
                        onBeforeFilterAction()
                        onSelectSort(item)
                    }
                )
            }
        )
    }
    val menuEntries = remember(filterMenuEntry, sortMenuEntry, sorts) {
        if (sorts.size > 1) listOf(filterMenuEntry, sortMenuEntry) else listOf(filterMenuEntry)
    }

    IconButton(
        onClick = {
            haptics.tap()
            onToggleSearch()
        },
        backgroundColor = if (isSearchExpanded) activeActionBg else Color.Unspecified,
        cornerRadius = 22.dp,
        minHeight = 44.dp,
        minWidth = 44.dp
    ) {
        Symbol(
            symbol = MiuixIcons.Symbol.Search,
            contentDescription = if (isSearchExpanded) "收起搜索" else "搜索",
            tint = if (isSearchExpanded) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.size(21.dp)
        )
    }
    OverlayIconDropdownMenu(
        entries = menuEntries,
        renderInRootScaffold = false,
        collapseOnSelection = true,
        backgroundColor = if (isFilterOrSortActive) activeActionBg else Color.Unspecified,
        cornerRadius = 22.dp,
        minHeight = 44.dp,
        minWidth = 44.dp
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Symbol(
                symbol = MiuixIcons.Symbol.Filter,
                contentDescription = if (isFilterOrSortActive) "筛选与排序，已启用" else "筛选与排序",
                tint = if (isFilterOrSortActive) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp)
            )
            if (isFilterOrSortActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
internal fun ExpandableTopSearchBar(
    expanded: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHyperHaptics()
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        SearchBar(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            inputField = {
                InputField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSearch = { onSearch() },
                    expanded = expanded,
                    onExpandedChange = { next ->
                        if (!next) onClose()
                    },
                    label = placeholder
                )
            },
            outsideEndAction = {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                        .padding(end = 8.dp)
                        .clip(CircleShape)
                        .springPressClickable(
                            scaleDown = 0.90f,
                            onHaptic = { haptics.tap() }
                        ) {
                            onClose()
                        }
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "关闭搜索"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Close1,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            expanded = expanded,
            onExpandedChange = { next ->
                if (!next) onClose()
            }
        ) {}
    }
}

@Composable
internal fun ActiveFilterStatusStrip(
    summaryText: String,
    showReset: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHyperHaptics()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val stripBg = MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(stripBg)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = summaryText,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary
            )
        }
        if (showReset) {
            CompactIconActionButton(
                symbol = MiuixIcons.Symbol.Reset,
                contentDescription = "重置筛选与排序",
                tint = MiuixTheme.colorScheme.primary,
                onClick = {
                    haptics.tick()
                    onReset()
                }
            )
        }
    }
}

@Composable
internal fun <F, S> ListFilterSortBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    filters: List<F>,
    selectedFilter: F,
    onSelectFilter: (F) -> Unit,
    filterLabel: (F) -> String,
    sorts: List<S>,
    selectedSort: S,
    onSelectSort: (S) -> Unit,
    sortLabel: (S) -> String,
    resultCount: Int,
    searchPlaceholder: String,
    tabMaxWidth: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val tabLabels = remember(filters, filterLabel) {
        filters.map(filterLabel)
    }
    val selectedTabIndex = filters.indexOf(selectedFilter).coerceAtLeast(0)
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val chipBg = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        InputField(
            query = query,
            onQueryChange = onQueryChange,
            onSearch = { onSearch() },
            expanded = false,
            onExpandedChange = {},
            label = searchPlaceholder,
            modifier = Modifier.fillMaxWidth()
        )
        TabRowWithContour(
            tabs = tabLabels,
            selectedTabIndex = selectedTabIndex,
            onTabSelected = { idx ->
                filters.getOrNull(idx)?.let(onSelectFilter)
            },
            maxWidth = tabMaxWidth,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "当前匹配 $resultCount 项",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            if (sorts.size > 1) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .springPressClickable(scaleDown = 0.94f) {
                            val currentIdx = sorts.indexOf(selectedSort).coerceAtLeast(0)
                            onSelectSort(sorts[(currentIdx + 1) % sorts.size])
                        }
                        .semantics(mergeDescendants = true) { role = Role.Button },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(chipBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "排序：${sortLabel(selectedSort)}",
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

@Composable
internal fun AppListFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    filters: List<AppListFilter>,
    selectedFilter: AppListFilter,
    onSelectFilter: (AppListFilter) -> Unit,
    sorts: List<AppListSort>,
    selectedSort: AppListSort,
    onSelectSort: (AppListSort) -> Unit,
    resultCount: Int,
    selectedFilterLabelOverride: String? = null,
    searchPlaceholder: String = "搜索应用名或包名",
    modifier: Modifier = Modifier
) {
    val labelProvider = remember(selectedFilterLabelOverride) {
        { filter: AppListFilter ->
            if (filter == AppListFilter.SELECTED && !selectedFilterLabelOverride.isNullOrBlank()) {
                selectedFilterLabelOverride
            } else {
                filter.label
            }
        }
    }
    ListFilterSortBar(
        query = query,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
        filters = filters,
        selectedFilter = selectedFilter,
        onSelectFilter = onSelectFilter,
        filterLabel = labelProvider,
        sorts = sorts,
        selectedSort = selectedSort,
        onSelectSort = onSelectSort,
        sortLabel = { it.label },
        resultCount = resultCount,
        searchPlaceholder = searchPlaceholder,
        modifier = modifier
    )
}

/**
 * Virtualized grouped card list items using [LazyListScope.itemsIndexed] with segmented
 * rounded corners and hairline dividers matching `HyperCard`.
 */
internal fun <T> LazyListScope.groupedCardItemsIndexed(
    items: List<T>,
    key: (index: Int, item: T) -> Any,
    contentType: Any = "grouped_card_row",
    horizontalPadding: Dp = 12.dp,
    dividerStartPadding: Dp = 64.dp,
    itemContent: @Composable (index: Int, item: T) -> Unit
) {
    val lastIdx = items.lastIndex
    itemsIndexed(
        items = items,
        key = key,
        contentType = { _, _ -> contentType }
    ) { index, item ->
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val fillColor = MiuixTheme.colorScheme.surfaceContainer
        val dividerColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
        val isFirst = index == 0
        val isLast = index == lastIdx
        val shape = RoundedCornerShape(
            topStart = if (isFirst) 16.dp else 0.dp,
            topEnd = if (isFirst) 16.dp else 0.dp,
            bottomStart = if (isLast) 16.dp else 0.dp,
            bottomEnd = if (isLast) 16.dp else 0.dp
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .clip(shape)
                .background(fillColor, shape)
                .padding(
                    top = if (isFirst) 4.dp else 0.dp,
                    bottom = if (isLast) 4.dp else 0.dp
                )
        ) {
            itemContent(index, item)
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = dividerStartPadding, end = 16.dp)
                        .height(0.5.dp)
                        .background(dividerColor)
                )
            }
        }
    }
}

@Composable
internal fun EmptyFilterResultCard(
    message: String,
    showReset: Boolean,
    onReset: () -> Unit,
    resetLabel: String = "重置筛选",
    modifier: Modifier = Modifier
) {
    HyperCard(
        modifier = modifier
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
