package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssScopeEntry
import com.hyper.enhanced.data.api.HmaOssTemplate
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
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
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val HMA_APP_TABS = listOf(
    AppListFilter.USER,
    AppListFilter.SYSTEM,
    AppListFilter.SELECTED,
    AppListFilter.ALL
)
private val HMA_APP_SORTS = listOf(
    AppListSort.SELECTED_FIRST,
    AppListSort.NAME_ASC,
    AppListSort.PACKAGE_ASC
)

@Composable
internal fun HmaOssTemplateEditorScreen(
    templateName: String,
    config: HmaOssConfigModel,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onInvalidateScanCache: () -> Unit,
    onSaveConfig: (HmaOssConfigModel) -> Unit,
    onBack: () -> Unit
) {
    val initialTemplate = config.templates[templateName] ?: HmaOssTemplate(isWhitelist = false)
    val initialSet = remember(initialTemplate) { initialTemplate.appList.toSet() }
    var draftSet by remember(templateName, initialTemplate) { mutableStateOf(initialSet) }
    var draftWhitelist by remember(templateName, initialTemplate) { mutableStateOf(initialTemplate.isWhitelist) }
    val hasUnsavedChanges by remember(initialSet, initialTemplate) {
        derivedStateOf { draftSet != initialSet || draftWhitelist != initialTemplate.isWhitelist }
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
    var showExitDialog by remember { mutableStateOf(false) }
    var pendingSwitchTemplate by remember { mutableStateOf<String?>(null) }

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

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    val requestBack: () -> Unit = {
        if (isSearchExpanded || searchQuery.isNotEmpty()) {
            closeSearch()
        } else if (hasUnsavedChanges) {
            showExitDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty() || hasUnsavedChanges, onBack = requestBack)

    val appsState by produceState<List<FilterableAppItem>?>(
        initialValue = null,
        key1 = onScanApps,
        key2 = refreshToken
    ) {
        value = null
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val filteredApps = remember(appsState, selectedFilter, selectedSort, debouncedQuery, draftSet) {
        filterAndSortApps(
            items = appsState.orEmpty(),
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { it.packageName in draftSet }
        )
    }

    fun saveAndExit() {
        val nextTpl = HmaOssTemplate(
            isWhitelist = draftWhitelist,
            appList = draftSet.toList().sorted()
        )
        onSaveConfig(config.copy(templates = config.templates + (templateName to nextTpl)))
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = templateName,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = requestBack) {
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
                        filters = HMA_APP_TABS,
                        selectedFilter = selectedFilter,
                        onSelectFilter = { selectedFilterName = it.name },
                        filterLabel = { it.label },
                        sorts = HMA_APP_SORTS,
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
                            contentDescription = "刷新应用列表",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    TopBarSaveIconButton(
                        enabled = hasUnsavedChanges,
                        onClick = {
                            haptics.confirm()
                            saveAndExit()
                        }
                    )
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
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isFilterOrSortActive || isSearchExpanded || searchQuery.isNotBlank()) {
                    item(key = "hma_tpl_filter_strip") {
                        val summaryText = buildList {
                            add("匹配 ${filteredApps.size} 项")
                            if (selectedFilter != AppListFilter.USER) add("筛选：${selectedFilter.label}")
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
                    }
                }

            item {
                HyperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "白名单模式",
                        summary = "已选 ${draftSet.size} 个应用",
                        checked = draftWhitelist,
                        onCheckedChange = {
                            haptics.tick()
                            draftWhitelist = it
                        }
                    )
                }
            }

            when {
                appsState == null -> item {
                    HmaAppMessageCard("正在扫描本机应用...")
                }
                filteredApps.isEmpty() -> item {
                    EmptyFilterResultCard(
                        message = "当前筛选条件下无匹配应用",
                        showReset = searchQuery.isNotEmpty() || selectedFilter != AppListFilter.ALL,
                        onReset = {
                            searchQuery = ""
                            selectedFilterName = AppListFilter.ALL.name
                        }
                    )
                }
                else -> groupedCardItemsIndexed(
                    items = filteredApps,
                    key = { _, item -> item.packageName }
                ) { _, item ->
                    val checked = item.packageName in draftSet
                    HmaAppToggleRow(
                        item = item,
                        checked = checked,
                        subtitle = item.packageName,
                        onCheckedChange = { next ->
                            haptics.tick()
                            draftSet = if (next) draftSet + item.packageName else draftSet - item.packageName
                        }
                    )
                }
            }
        }
        }
    }

    OverlayDialog(
        show = showExitDialog,
        title = "保存未提交的更改",
        summary = "当前模板列表尚未保存，是否保存后退出？",
        onDismissRequest = { showExitDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "保存并退出",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    haptics.confirm()
                    showExitDialog = false
                    saveAndExit()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "放弃更改",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    haptics.reject()
                    showExitDialog = false
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "取消",
                onClick = { showExitDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }
}

@Composable
internal fun HmaOssScopeManagerScreen(
    config: HmaOssConfigModel,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onInvalidateScanCache: () -> Unit,
    onSaveConfig: (HmaOssConfigModel) -> Unit,
    onBack: () -> Unit
) {
    val templateNames = remember(config.templates) { config.templates.keys.sorted() }
    var targetTemplate by remember(templateNames) {
        mutableStateOf(templateNames.firstOrNull().orEmpty())
    }
    val initialChecked = remember(config.scope, targetTemplate) {
        if (targetTemplate.isEmpty()) {
            emptySet()
        } else {
            config.scope.filterValues { targetTemplate in it.applyTemplates }.keys.toSet()
        }
    }
    var draftChecked by remember(initialChecked) { mutableStateOf(initialChecked) }
    val hasUnsavedChanges by remember(initialChecked) { derivedStateOf { draftChecked != initialChecked } }

    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var selectedFilterName by rememberSaveable { mutableStateOf(AppListFilter.USER.name) }
    var selectedSortName by rememberSaveable { mutableStateOf(AppListSort.SELECTED_FIRST.name) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showExitDialog by remember { mutableStateOf(false) }
    var pendingSwitchTemplate by remember { mutableStateOf<String?>(null) }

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

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    val requestBack: () -> Unit = {
        if (isSearchExpanded || searchQuery.isNotEmpty()) {
            closeSearch()
        } else if (hasUnsavedChanges) {
            showExitDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty() || hasUnsavedChanges, onBack = requestBack)

    val appsState by produceState<List<FilterableAppItem>?>(
        initialValue = null,
        key1 = onScanApps,
        key2 = refreshToken
    ) {
        value = null
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val filteredApps = remember(appsState, selectedFilter, selectedSort, debouncedQuery, draftChecked) {
        filterAndSortApps(
            items = appsState.orEmpty(),
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { it.packageName in draftChecked }
        )
    }

    fun saveAndExit() {
        if (targetTemplate.isEmpty()) {
            onBack()
            return
        }
        val nextScope = config.scope.toMutableMap()
        val touchedPkgs = (initialChecked + draftChecked).distinct()
        for (pkg in touchedPkgs) {
            val existing = nextScope[pkg] ?: HmaOssScopeEntry()
            val updatedTemplates = if (pkg in draftChecked) {
                (existing.applyTemplates + targetTemplate).distinct().sorted()
            } else {
                existing.applyTemplates.filterNot { it == targetTemplate }
            }
            nextScope[pkg] = existing.copy(applyTemplates = updatedTemplates)
        }
        onSaveConfig(config.copy(scope = nextScope))
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "批量管理作用域",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = requestBack) {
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
                        filters = HMA_APP_TABS,
                        selectedFilter = selectedFilter,
                        onSelectFilter = { selectedFilterName = it.name },
                        filterLabel = { it.label },
                        sorts = HMA_APP_SORTS,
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
                            contentDescription = "刷新应用列表",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    TopBarSaveIconButton(
                        enabled = hasUnsavedChanges && targetTemplate.isNotEmpty(),
                        onClick = {
                            haptics.confirm()
                            saveAndExit()
                        }
                    )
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
                onQueryChange = { searchQuery = it },
                onSearch = { focusManager.clearFocus() },
                onClose = closeSearch,
                placeholder = "搜索目标应用或包名"
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isFilterOrSortActive || isSearchExpanded || searchQuery.isNotBlank()) {
                    item(key = "hma_scope_filter_strip") {
                        val summaryText = buildList {
                            add("匹配 ${filteredApps.size} 项")
                            if (selectedFilter != AppListFilter.USER) add("筛选：${selectedFilter.label}")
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
                    }
                }

            if (templateNames.isEmpty()) {
                item {
                    HmaAppMessageCard("请先在「隐藏」页创建一个隐藏模板，再为其绑定目标作用域应用。")
                }
            } else {
                item {
                    HyperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "当前绑定的模板",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                templateNames.forEach { name ->
                                    val selected = name == targetTemplate
                                    TextButton(
                                        text = name,
                                        colors = if (selected) {
                                            ButtonDefaults.textButtonColorsPrimary()
                                        } else {
                                            ButtonDefaults.textButtonColors()
                                        },
                                        onClick = {
                                            if (name == targetTemplate) return@TextButton
                                            haptics.tick()
                                            if (hasUnsavedChanges) {
                                                pendingSwitchTemplate = name
                                            } else {
                                                targetTemplate = name
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    )
                                }
                            }
                            Text(
                                text = "已为「$targetTemplate」启用 ${draftChecked.size} 个目标应用",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                when {
                    appsState == null -> item {
                        HmaAppMessageCard("正在扫描本机应用...")
                    }
                    filteredApps.isEmpty() -> item {
                        EmptyFilterResultCard(
                            message = "当前筛选条件下无匹配应用",
                            showReset = searchQuery.isNotEmpty() || selectedFilter != AppListFilter.ALL,
                            onReset = {
                                searchQuery = ""
                                selectedFilterName = AppListFilter.ALL.name
                            }
                        )
                    }
                    else -> groupedCardItemsIndexed(
                        items = filteredApps,
                        key = { _, item -> item.packageName }
                    ) { _, item ->
                        val checked = item.packageName in draftChecked
                        HmaAppToggleRow(
                            item = item,
                            checked = checked,
                            subtitle = item.packageName,
                            onCheckedChange = { next ->
                                haptics.tick()
                                draftChecked = if (next) draftChecked + item.packageName else draftChecked - item.packageName
                            }
                        )
                    }
                }
            }
        }
        }
    }

    OverlayDialog(
        show = showExitDialog,
        title = "保存未提交的更改",
        summary = "当前作用域批量勾选尚未保存，是否保存后退出？",
        onDismissRequest = { showExitDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "保存并退出",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    haptics.confirm()
                    showExitDialog = false
                    saveAndExit()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "放弃更改",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    haptics.reject()
                    showExitDialog = false
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "取消",
                onClick = { showExitDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }

    val switchTarget = pendingSwitchTemplate
    OverlayDialog(
        show = switchTarget != null,
        title = "切换绑定模板",
        summary = "当前模板「$targetTemplate」有未保存的勾选改动，切换到「${switchTarget.orEmpty()}」将放弃这些改动，确定继续吗？",
        onDismissRequest = { pendingSwitchTemplate = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingSwitchTemplate = null },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "放弃并切换",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    val next = switchTarget ?: return@TextButton
                    haptics.reject()
                    pendingSwitchTemplate = null
                    targetTemplate = next
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }
}

@Composable
private fun HmaAppToggleRow(
    item: FilterableAppItem,
    checked: Boolean,
    subtitle: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val iconBitmap = rememberShellAppIconBitmap(item.packageName)
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.label.take(1).ifEmpty { "A" },
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.primary
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.label.ifBlank { item.packageName },
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun HmaAppMessageCard(text: String) {
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
