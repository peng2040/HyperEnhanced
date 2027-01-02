package com.hyper.enhanced.ui.shell.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.HyperCard
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
                        .clickable {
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
