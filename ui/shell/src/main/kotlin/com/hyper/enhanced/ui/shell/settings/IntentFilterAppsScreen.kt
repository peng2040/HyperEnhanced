package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val FILTER_APP_TABS = listOf(
    AppListFilter.USER,
    AppListFilter.SYSTEM,
    AppListFilter.SELECTED,
    AppListFilter.ALL
)
private val FILTER_APP_SORTS = listOf(
    AppListSort.SELECTED_FIRST,
    AppListSort.NAME_ASC,
    AppListSort.PACKAGE_ASC
)

@Composable
fun IntentFilterAppsScreen(
    mode: String,
    prefs: ModulePreferences,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onInvalidateScanCache: () -> Unit = {},
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isShareMode = mode != "open"
    val title = if (isShareMode) "分享面板屏蔽目标" else "打开方式屏蔽目标"
    val description = if (isShareMode) {
        "开启开关的应用将从系统分享面板（SEND / SENDTO / SEND_MULTIPLE）候选列表中隐藏，修改后重启系统框架生效。"
    } else {
        "开启开关的应用将从系统打开方式（ACTION_VIEW）候选列表中隐藏，修改后重启系统框架生效。"
    }

    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var selectedFilterName by rememberSaveable { mutableStateOf(AppListFilter.USER.name) }
    var selectedSortName by rememberSaveable { mutableStateOf(AppListSort.SELECTED_FIRST.name) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }

    val selectedFilter = runCatching { AppListFilter.valueOf(selectedFilterName) }.getOrDefault(AppListFilter.USER)
    val selectedSort = runCatching { AppListSort.valueOf(selectedSortName) }.getOrDefault(AppListSort.SELECTED_FIRST)
    val debouncedQuery = rememberDebouncedQuery(searchQuery)
    val isFilterOrSortActive = selectedFilter != AppListFilter.USER || selectedSort != AppListSort.SELECTED_FIRST

    val closeSearch = {
        focusManager.clearFocus()
        if (searchQuery.isNotEmpty()) searchQuery = ""
        isSearchExpanded = false
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) isSearchExpanded = true
    }

    BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty()) {
        closeSearch()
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
    val selectedSet = if (isShareMode) irPrefs.hiddenSharePackages else irPrefs.hiddenOpenPackages

    val filteredApps = remember(appsState, selectedFilter, selectedSort, debouncedQuery, selectedSet) {
        filterAndSortApps(
            items = appsState.orEmpty(),
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { it.packageName in selectedSet }
        )
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = title,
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
                        TopBarSearchAndFilterActions(
                            isSearchExpanded = isSearchExpanded,
                            onToggleSearch = {
                                if (isSearchExpanded) closeSearch() else isSearchExpanded = true
                            },
                            filters = FILTER_APP_TABS,
                            selectedFilter = selectedFilter,
                            onSelectFilter = { selectedFilterName = it.name },
                            filterLabel = { if (it == AppListFilter.SELECTED) "已屏蔽" else it.label },
                            sorts = FILTER_APP_SORTS,
                            selectedSort = selectedSort,
                            onSelectSort = { selectedSortName = it.name },
                            sortLabel = { it.label },
                            isFilterOrSortActive = isFilterOrSortActive,
                            onBeforeFilterAction = { focusManager.clearFocus() }
                        )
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

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
            ) {
                ExpandableTopSearchBar(
                    expanded = isSearchExpanded,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearch = { focusManager.clearFocus() },
                    onClose = closeSearch,
                    placeholder = "搜索应用名或包名"
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(
                        top = 8.dp,
                        bottom = paddingValues.calculateBottomPadding() + 28.dp
                    )
                ) {
                    if (!isSearchExpanded) {
                        item(key = "filter_intro") {
                            HyperCard(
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
                                            text = "已屏蔽 ${selectedSet.size} 个应用",
                                            style = MiuixTheme.textStyles.headline2,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.onSurface
                                        )
                                        if (selectedSet.isNotEmpty()) {
                                            CompactIconActionButton(
                                                symbol = MiuixIcons.Symbol.Delete,
                                                contentDescription = "清空屏蔽列表",
                                                isDestructive = true,
                                                onClick = {
                                                    haptics.tap()
                                                    showClearDialog = true
                                                }
                                            )
                                        }
                                    }
                                    Text(
                                        text = description,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }

                    if (isFilterOrSortActive || isSearchExpanded || searchQuery.isNotBlank()) {
                        item(key = "filter_status_strip") {
                            val filterText = if (selectedFilter == AppListFilter.SELECTED) "已屏蔽" else selectedFilter.label
                            val summaryText = buildList {
                                add("匹配 ${filteredApps.size} 项")
                                if (selectedFilter != AppListFilter.USER) add("筛选：$filterText")
                                if (selectedSort != AppListSort.SELECTED_FIRST) add("排序：${selectedSort.label}")
                            }.joinToString(" · ")
                            ActiveFilterStatusStrip(
                                summaryText = summaryText,
                                showReset = isFilterOrSortActive || searchQuery.isNotBlank(),
                                onReset = {
                                    searchQuery = ""
                                    selectedFilterName = AppListFilter.USER.name
                                    selectedSortName = AppListSort.SELECTED_FIRST.name
                                }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }

                if (appsState == null) {
                    item(key = "filter_loading") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "正在扫描本机可过滤应用…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else if (filteredApps.isEmpty()) {
                    item(key = "filter_empty") {
                        val canReset = searchQuery.isNotBlank() || selectedFilter != AppListFilter.ALL
                        EmptyFilterResultCard(
                            message = if (selectedFilter == AppListFilter.SELECTED && selectedSet.isEmpty()) {
                                "当前尚未屏蔽任何应用"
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
                        items = filteredApps,
                        key = { _, app -> app.packageName }
                    ) { _, app ->
                        val blocked = app.packageName in selectedSet
                        val iconBitmap = rememberShellAppIconBitmap(app.packageName)
                        val toggleBlock: (Boolean) -> Unit = { shouldBlock ->
                            haptics.tick()
                            val next = selectedSet.toMutableSet().apply {
                                if (shouldBlock) add(app.packageName) else remove(app.packageName)
                            }
                            val updatedIr = if (isShareMode) {
                                irPrefs.copy(hiddenSharePackages = next)
                            } else {
                                irPrefs.copy(hiddenOpenPackages = next)
                            }
                            onUpdatePrefs(prefs.withIntentResolver(updatedIr))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = blocked,
                                    role = Role.Switch,
                                    onValueChange = toggleBlock
                                )
                                .padding(start = 16.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (iconBitmap != null) {
                                Image(
                                    bitmap = iconBitmap,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                            Switch(
                                checked = blocked,
                                onCheckedChange = toggleBlock
                            )
                        }
                    }
                }
            }
            }
        }

        OverlayDialog(
            show = showClearDialog,
            title = "清空全部屏蔽项？",
            summary = "将清空「$title」中的全部 ${selectedSet.size} 个应用，恢复系统默认显示。",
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
                        val updatedIr = if (isShareMode) {
                            irPrefs.copy(hiddenSharePackages = emptySet())
                        } else {
                            irPrefs.copy(hiddenOpenPackages = emptySet())
                        }
                        onUpdatePrefs(prefs.withIntentResolver(updatedIr))
                        haptics.confirm()
                        onShowFeedback("已清空屏蔽列表", false)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
