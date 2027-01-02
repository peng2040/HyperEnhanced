package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SchemeRuleAction
import com.hyper.enhanced.data.api.SchemeRuleEntry
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class SchemeListFilter(val label: String) {
    ALL("全部"),
    USER_APPS("用户应用"),
    CONFIGURED("已配置"),
    PROTECTED("系统核心")
}

internal enum class SchemeListSort(val label: String) {
    CONFIGURED_FIRST("已配置优先"),
    SCHEME_ASC("按协议名"),
    TARGET_COUNT_DESC("按目标数")
}

private val SCHEME_FILTERS = SchemeListFilter.entries
private val SCHEME_SORTS = SchemeListSort.entries
private val CALLER_PICKER_FILTERS = listOf(
    AppListFilter.USER,
    AppListFilter.SYSTEM,
    AppListFilter.SELECTED,
    AppListFilter.ALL
)
private val CALLER_PICKER_SORTS = listOf(
    AppListSort.SELECTED_FIRST,
    AppListSort.NAME_ASC,
    AppListSort.PACKAGE_ASC
)

private enum class CallerPickerTarget {
    BLOCKED,
    ALLOWED
}

internal fun filterAndSortSchemes(
    items: List<RegisteredSchemeItem>,
    rules: Map<String, SchemeRuleEntry>,
    allowProtectedSystemSchemes: Boolean,
    filter: SchemeListFilter,
    sort: SchemeListSort,
    query: String
): List<RegisteredSchemeItem> {
    val rawQuery = query.trim().lowercase()
    val normalizedSchemeQuery = rawQuery.removeSuffix("://").removeSuffix(":")

    val filtered = items.filter { item ->
        val rule = rules[item.scheme]
        val action = rule?.action ?: SchemeRuleAction.ALLOW
        val isConfigured = action != SchemeRuleAction.ALLOW
        val matchesFilter = when (filter) {
            SchemeListFilter.ALL -> true
            SchemeListFilter.USER_APPS -> item.targets.any { !it.isSystemApp }
            SchemeListFilter.CONFIGURED -> isConfigured
            SchemeListFilter.PROTECTED -> item.isProtectedSystem
        }
        if (!matchesFilter) return@filter false
        if (rawQuery.isEmpty()) return@filter true

        val isProtectedLocked = item.isProtectedSystem && !allowProtectedSystemSchemes
        val badgeLabel = schemeActionBadgeLabel(action, isProtectedLocked)
        val schemeLower = item.scheme.lowercase()

        schemeLower.contains(rawQuery) ||
            (normalizedSchemeQuery.isNotEmpty() && schemeLower.contains(normalizedSchemeQuery)) ||
            item.targets.any { t ->
                t.appLabel.lowercase().contains(rawQuery) ||
                    t.packageName.lowercase().contains(rawQuery) ||
                    t.activityName.lowercase().contains(rawQuery)
            } ||
            action.label.lowercase().contains(rawQuery) ||
            badgeLabel.lowercase().contains(rawQuery) ||
            (rule != null && rule.pinnedTargetPackage.lowercase().contains(rawQuery))
    }

    fun isConfigured(item: RegisteredSchemeItem): Boolean {
        val rule = rules[item.scheme]
        return rule != null && rule.action != SchemeRuleAction.ALLOW
    }

    fun targetPackageCount(item: RegisteredSchemeItem): Int =
        item.targets.distinctBy { it.packageName }.size

    return when (sort) {
        SchemeListSort.CONFIGURED_FIRST -> filtered.sortedWith(
            compareByDescending<RegisteredSchemeItem> { isConfigured(it) }
                .thenBy { it.isProtectedSystem }
                .thenBy { it.scheme.lowercase() }
        )
        SchemeListSort.SCHEME_ASC -> filtered.sortedWith(
            compareBy { it.scheme.lowercase() }
        )
        SchemeListSort.TARGET_COUNT_DESC -> filtered.sortedWith(
            compareByDescending<RegisteredSchemeItem> { targetPackageCount(it) }
                .thenByDescending { isConfigured(it) }
                .thenBy { it.scheme.lowercase() }
        )
    }
}

@Composable
fun SchemeManagerScreen(
    prefs: ModulePreferences,
    onScanSchemes: suspend () -> List<RegisteredSchemeItem>,
    onScanApps: suspend () -> List<FilterableAppItem> = { emptyList() },
    onInvalidateCache: () -> Unit = {},
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var selectedFilterName by rememberSaveable { mutableStateOf(SchemeListFilter.ALL.name) }
    var selectedSortName by rememberSaveable { mutableStateOf(SchemeListSort.CONFIGURED_FIRST.name) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var editingItem by remember { mutableStateOf<RegisteredSchemeItem?>(null) }

    val selectedFilter = runCatching { SchemeListFilter.valueOf(selectedFilterName) }
        .getOrDefault(SchemeListFilter.ALL)
    val selectedSort = runCatching { SchemeListSort.valueOf(selectedSortName) }
        .getOrDefault(SchemeListSort.CONFIGURED_FIRST)
    val debouncedQuery = rememberDebouncedQuery(searchQuery)
    val isFilterOrSortActive = selectedFilter != SchemeListFilter.ALL || selectedSort != SchemeListSort.CONFIGURED_FIRST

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

    val schemesState by produceState<List<RegisteredSchemeItem>?>(
        initialValue = null,
        key1 = onScanSchemes,
        key2 = refreshToken
    ) {
        value = null
        if (refreshToken == 0) {
            delay(260L)
        }
        value = runCatching { onScanSchemes() }.getOrDefault(emptyList())
    }

    val irPrefs = prefs.intentResolver
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    val filteredSchemes = remember(
        schemesState,
        debouncedQuery,
        selectedFilter,
        selectedSort,
        irPrefs.schemeRules,
        irPrefs.allowProtectedSystemSchemes
    ) {
        filterAndSortSchemes(
            items = schemesState.orEmpty(),
            rules = irPrefs.schemeRules,
            allowProtectedSystemSchemes = irPrefs.allowProtectedSystemSchemes,
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "全注册 Scheme 管控",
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
                            filters = SCHEME_FILTERS,
                            selectedFilter = selectedFilter,
                            onSelectFilter = { selectedFilterName = it.name },
                            filterLabel = { it.label },
                            sorts = SCHEME_SORTS,
                            selectedSort = selectedSort,
                            onSelectSort = { selectedSortName = it.name },
                            sortLabel = { it.label },
                            isFilterOrSortActive = isFilterOrSortActive,
                            onBeforeFilterAction = { focusManager.clearFocus() }
                        )
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onInvalidateCache()
                                refreshToken++
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "重新扫描",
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
                    placeholder = "搜索协议名、应用名、包名或策略"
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
                        item(key = "scheme_summary_card") {
                            val total = schemesState?.size
                            val configured = irPrefs.configuredSchemeRuleCount()
                            val isUnlocked = irPrefs.allowProtectedSystemSchemes
                            val lockHint = if (isUnlocked) {
                                "已解锁受保护的系统核心 Scheme，修改前请确认影响。"
                            } else {
                                "受保护的系统核心 Scheme 已锁定，防止误拦截影响通话、安装与文件打开。"
                            }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                insideMargin = PaddingValues(16.dp),
                                style = if (isUnlocked) HyperCardSurfaceStyle.Danger else HyperCardSurfaceStyle.Standard
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (total == null) "正在扫描本机已注册 Scheme…" else "已扫描 $total 个协议 · 已配置 $configured 条规则",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isUnlocked) {
                                            if (isDark) Color(0xFFFF8A90) else Color(0xFFB71C1C)
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = lockHint,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }

                    if (isFilterOrSortActive || isSearchExpanded || searchQuery.isNotBlank()) {
                        item(key = "scheme_filter_strip") {
                            val summaryText = buildList {
                                add("匹配 ${filteredSchemes.size} 项")
                                if (selectedFilter != SchemeListFilter.ALL) add("筛选：${selectedFilter.label}")
                                if (selectedSort != SchemeListSort.CONFIGURED_FIRST) add("排序：${selectedSort.label}")
                            }.joinToString(" · ")
                            ActiveFilterStatusStrip(
                                summaryText = summaryText,
                                showReset = isFilterOrSortActive || searchQuery.isNotBlank(),
                                onReset = {
                                    searchQuery = ""
                                    selectedFilterName = SchemeListFilter.ALL.name
                                    selectedSortName = SchemeListSort.CONFIGURED_FIRST.name
                                }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }

                if (schemesState == null) {
                    item(key = "scheme_loading") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "正在读取系统包解析表…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else if (filteredSchemes.isEmpty()) {
                    item(key = "scheme_empty") {
                        val canReset = searchQuery.isNotBlank() || selectedFilter != SchemeListFilter.ALL
                        val emptyMessage = if (searchQuery.isBlank()) {
                            when (selectedFilter) {
                                SchemeListFilter.USER_APPS -> "暂无包含用户应用的 Scheme 协议"
                                SchemeListFilter.CONFIGURED -> "当前暂无已配置管控规则"
                                SchemeListFilter.PROTECTED -> "暂无受保护的系统核心 Scheme"
                                SchemeListFilter.ALL -> "未扫描到已注册的 Scheme 协议"
                            }
                        } else {
                            "未找到匹配的 Scheme 协议"
                        }
                        EmptyFilterResultCard(
                            message = emptyMessage,
                            showReset = canReset,
                            onReset = {
                                searchQuery = ""
                                selectedFilterName = SchemeListFilter.ALL.name
                            }
                        )
                    }
                } else {
                    groupedCardItemsIndexed(
                        items = filteredSchemes,
                        key = { _, item -> "scheme_${item.scheme}" },
                        contentType = "scheme_row",
                        dividerStartPadding = 16.dp
                    ) { _, item ->
                        val rule = irPrefs.schemeRules[item.scheme]
                        val action = rule?.action ?: SchemeRuleAction.ALLOW
                        val (badgeBg, badgeFg, badgeText) = schemeActionBadge(
                            action = action,
                            isProtectedLocked = item.isProtectedSystem && !irPrefs.allowProtectedSystemSchemes,
                            isDark = isDark
                        )
                        val appNames = item.targets
                            .map { it.appLabel }
                            .distinct()
                            .take(3)
                            .joinToString("、")
                        val extraCount = item.targets.map { it.packageName }.distinct().size - 3
                        val summary = buildString {
                            if (appNames.isNotEmpty()) {
                                append(appNames)
                                if (extraCount > 0) append(" 等 ${extraCount + 3} 个应用")
                            } else {
                                append("无已解析目标")
                            }
                            if (action == SchemeRuleAction.PIN_TARGET && rule != null && rule.pinnedTargetPackage.isNotBlank()) {
                                append(" · 默认：${rule.pinnedTargetPackage}")
                            }
                        }
                        ArrowPreference(
                            title = "${item.scheme}://",
                            summary = summary,
                            endActions = {
                                HyperStatusBadge(
                                    text = badgeText,
                                    containerColor = badgeBg,
                                    contentColor = badgeFg,
                                    modifier = Modifier.widthIn(min = 56.dp)
                                )
                            },
                            onClick = {
                                if (item.isProtectedSystem && !irPrefs.allowProtectedSystemSchemes) {
                                    haptics.reject()
                                    onShowFeedback("核心系统 Scheme 已锁定，请先在上一页解锁", true)
                                } else {
                                    haptics.tap()
                                    editingItem = item
                                }
                            }
                        )
                    }
                }
            }
            }
        }

        val currentEditing = editingItem
        if (currentEditing != null) {
            SchemeRuleEditorDialog(
                item = currentEditing,
                initialRule = irPrefs.schemeRules[currentEditing.scheme] ?: SchemeRuleEntry(currentEditing.scheme),
                onScanApps = onScanApps,
                onDismiss = { editingItem = null },
                onSave = { nextRule ->
                    val nextRules = irPrefs.schemeRules.toMutableMap()
                    if (nextRule.action == SchemeRuleAction.ALLOW) {
                        nextRules.remove(currentEditing.scheme)
                    } else {
                        nextRules[currentEditing.scheme] = nextRule
                    }
                    onUpdatePrefs(prefs.withIntentResolver(irPrefs.copy(schemeRules = nextRules)))
                    editingItem = null
                    haptics.confirm()
                    onShowFeedback("已保存 ${currentEditing.scheme}:// 管控规则", false)
                }
            )
        }
    }
}

private fun splitPackageTokens(raw: String): Set<String> =
    raw.split(',', '\n', ';', ' ')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

@Composable
private fun SchemeRuleEditorDialog(
    item: RegisteredSchemeItem,
    initialRule: SchemeRuleEntry,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onDismiss: () -> Unit,
    onSave: (SchemeRuleEntry) -> Unit
) {
    var selectedAction by remember(item.scheme) { mutableStateOf(initialRule.action) }
    var pinnedPkg by remember(item.scheme) { mutableStateOf(initialRule.pinnedTargetPackage) }
    val blockedState = rememberTextFieldState(initialRule.blockedCallers.sorted().joinToString("\n"))
    val allowedState = rememberTextFieldState(initialRule.allowedCallers.sorted().joinToString("\n"))
    var showManualInputs by remember(item.scheme) { mutableStateOf(false) }
    var activePickerTarget by remember(item.scheme) { mutableStateOf<CallerPickerTarget?>(null) }

    val distinctTargets = remember(item) {
        item.targets.distinctBy { it.packageName }
    }
    val blockedCount = splitPackageTokens(blockedState.text.toString()).size
    val allowedCount = splitPackageTokens(allowedState.text.toString()).size

    OverlayDialog(
        show = activePickerTarget == null,
        title = "配置 ${item.scheme}://",
        summary = "选择该协议在外部唤起时的默认管控策略",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SchemeRuleAction.entries.forEach { action ->
                val isSelected = selectedAction == action
                val bgColor = if (isSelected) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MiuixTheme.colorScheme.surfaceContainerHigh
                }
                val fgColor = if (isSelected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurface
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable {
                            selectedAction = action
                            if (action == SchemeRuleAction.PIN_TARGET && pinnedPkg.isBlank()) {
                                pinnedPkg = distinctTargets.firstOrNull()?.packageName.orEmpty()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = action.label,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = fgColor
                    )
                }
            }

            if (selectedAction == SchemeRuleAction.PIN_TARGET && distinctTargets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "选择默认目标应用",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                distinctTargets.forEach { target ->
                    val active = pinnedPkg == target.packageName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else Color.Transparent
                            )
                            .clickable { pinnedPkg = target.packageName }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.appLabel,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(
                                text = target.packageName,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        if (active) {
                            Text(
                                text = "已选",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (selectedAction == SchemeRuleAction.BY_CALLER) {
                Spacer(modifier = Modifier.height(4.dp))
                CallerSelectionSummaryRow(
                    title = "禁止来源应用",
                    count = blockedCount,
                    onOpenPicker = { activePickerTarget = CallerPickerTarget.BLOCKED }
                )
                CallerSelectionSummaryRow(
                    title = "仅允许来源应用",
                    count = allowedCount,
                    emptyHint = "留空表示不启用白名单",
                    onOpenPicker = { activePickerTarget = CallerPickerTarget.ALLOWED }
                )
                Text(
                    text = if (showManualInputs) "收起手动编辑包名" else "展开手动编辑包名",
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showManualInputs = !showManualInputs }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                if (showManualInputs) {
                    Text(
                        text = "禁止来源包名（逗号或换行分隔）",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    TextField(
                        state = blockedState,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "仅允许来源包名（留空表示不启用白名单）",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    TextField(
                        state = allowedState,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "保存",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    onSave(
                        SchemeRuleEntry(
                            scheme = item.scheme,
                            action = selectedAction,
                            pinnedTargetPackage = if (selectedAction == SchemeRuleAction.PIN_TARGET) pinnedPkg.trim() else "",
                            blockedCallers = if (selectedAction == SchemeRuleAction.BY_CALLER) splitPackageTokens(blockedState.text.toString()) else emptySet(),
                            allowedCallers = if (selectedAction == SchemeRuleAction.BY_CALLER) splitPackageTokens(allowedState.text.toString()) else emptySet()
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    val pickerTarget = activePickerTarget
    if (pickerTarget != null) {
        val isBlockedPicker = pickerTarget == CallerPickerTarget.BLOCKED
        val currentState = if (isBlockedPicker) blockedState else allowedState
        val initialSelected = remember(pickerTarget, currentState.text.toString()) {
            splitPackageTokens(currentState.text.toString())
        }
        CallerAppPickerDialog(
            title = if (isBlockedPicker) "选择禁止来源应用" else "选择仅允许来源应用",
            initialSelected = initialSelected,
            onScanApps = onScanApps,
            onDismiss = { activePickerTarget = null },
            onConfirm = { picked ->
                val formatted = picked.sorted().joinToString("\n")
                currentState.edit {
                    replace(0, length, formatted)
                }
                activePickerTarget = null
            }
        )
    }
}

@Composable
private fun CallerSelectionSummaryRow(
    title: String,
    count: Int,
    emptyHint: String = "未选择任何应用",
    onOpenPicker: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onOpenPicker)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = if (count > 0) "已选 $count 个应用" else emptyHint,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        Text(
            text = "选择应用",
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.primary
        )
    }
}

@Composable
private fun CallerAppPickerDialog(
    title: String,
    initialSelected: Set<String>,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AppListFilter.USER) }
    var selectedSort by remember { mutableStateOf(AppListSort.SELECTED_FIRST) }
    var draftSelected by remember(initialSelected) { mutableStateOf(initialSelected) }
    val debouncedQuery = rememberDebouncedQuery(searchQuery)

    val appsState by produceState<List<FilterableAppItem>?>(initialValue = null, key1 = onScanApps) {
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val filtered = remember(appsState, selectedFilter, selectedSort, debouncedQuery, draftSelected) {
        filterAndSortApps(
            items = appsState.orEmpty(),
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { it.packageName in draftSelected }
        )
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

    OverlayDialog(
        show = true,
        title = title,
        summary = "已选 ${draftSelected.size} 个应用",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppListFilterBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSearch = { focusManager.clearFocus() },
                filters = CALLER_PICKER_FILTERS,
                selectedFilter = selectedFilter,
                onSelectFilter = {
                    haptics.tick()
                    selectedFilter = it
                },
                sorts = CALLER_PICKER_SORTS,
                selectedSort = selectedSort,
                onSelectSort = {
                    haptics.tick()
                    selectedSort = it
                },
                resultCount = filtered.size,
                selectedFilterLabelOverride = "已选",
                modifier = Modifier.fillMaxWidth()
            )
            when {
                appsState == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "正在扫描本机应用…",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
                filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedFilter == AppListFilter.SELECTED && draftSelected.isEmpty()) {
                                "尚未选择任何应用"
                            } else {
                                "未找到匹配的应用"
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = 120.dp, max = 320.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { it.packageName },
                            contentType = { "caller_picker_row" }
                        ) { app ->
                            val checked = app.packageName in draftSelected
                            val iconBitmap = rememberShellAppIconBitmap(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        draftSelected = if (checked) {
                                            draftSelected - app.packageName
                                        } else {
                                            draftSelected + app.packageName
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(neutralBadgeBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Symbol(
                                            symbol = MiuixIcons.Symbol.Link,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = app.label,
                                        style = MiuixTheme.textStyles.body2,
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
                                    checked = checked,
                                    onCheckedChange = { shouldSelect ->
                                        haptics.tick()
                                        draftSelected = if (shouldSelect) {
                                            draftSelected + app.packageName
                                        } else {
                                            draftSelected - app.packageName
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确定",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onConfirm(draftSelected) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun schemeActionBadgeLabel(
    action: SchemeRuleAction,
    isProtectedLocked: Boolean
): String {
    if (isProtectedLocked && action == SchemeRuleAction.ALLOW) {
        return "已保护"
    }
    return when (action) {
        SchemeRuleAction.ALLOW -> "放行"
        SchemeRuleAction.BLOCK_EXTERNAL -> "禁止"
        SchemeRuleAction.FORCE_CHOOSER -> "询问"
        SchemeRuleAction.PIN_TARGET -> "指定"
        SchemeRuleAction.BY_CALLER -> "按来源"
    }
}

private fun schemeActionBadge(
    action: SchemeRuleAction,
    isProtectedLocked: Boolean,
    isDark: Boolean
): Triple<Color, Color, String> {
    val label = schemeActionBadgeLabel(action, isProtectedLocked)
    if (isProtectedLocked && action == SchemeRuleAction.ALLOW) {
        return if (isDark) {
            Triple(Color(0xFF362814), Color(0xFFF5B94C), label)
        } else {
            Triple(Color(0xFFFFF4E2), Color(0xFFB45309), label)
        }
    }
    return when (action) {
        SchemeRuleAction.ALLOW -> if (isDark) {
            Triple(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.60f), label)
        } else {
            Triple(Color.Black.copy(alpha = 0.06f), Color(0xFF6B7280), label)
        }
        SchemeRuleAction.BLOCK_EXTERNAL -> if (isDark) {
            Triple(Color(0xFF3F1D21), Color(0xFFFF8A90), label)
        } else {
            Triple(Color(0xFFFDECEE), Color(0xFFC62828), label)
        }
        SchemeRuleAction.FORCE_CHOOSER -> if (isDark) {
            Triple(Color(0xFF362814), Color(0xFFF5B94C), label)
        } else {
            Triple(Color(0xFFFFF4E2), Color(0xFFB45309), label)
        }
        SchemeRuleAction.PIN_TARGET -> if (isDark) {
            Triple(Color(0xFF1D3D27), Color(0xFF4ADE80), label)
        } else {
            Triple(Color(0xFFE6F4EA), Color(0xFF1E7E34), label)
        }
        SchemeRuleAction.BY_CALLER -> if (isDark) {
            Triple(Color(0xFF1E2F4A), Color(0xFF7DB4FF), label)
        } else {
            Triple(Color(0xFFE8F1FE), Color(0xFF1A56DB), label)
        }
    }
}
