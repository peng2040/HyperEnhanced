package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberUpdatedState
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
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Reset
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val MUSIC_SOURCE_FILTERS = listOf(
    AppListFilter.USER,
    AppListFilter.SYSTEM,
    AppListFilter.SELECTED,
    AppListFilter.ALL
)
private val MUSIC_SOURCE_SORTS = listOf(
    AppListSort.SELECTED_FIRST,
    AppListSort.NAME_ASC,
    AppListSort.PACKAGE_ASC
)

@Composable
fun XiaoAiMusicSourcesScreen(
    prefs: ModulePreferences,
    onScanApps: suspend () -> List<MusicAppCandidate>,
    onInvalidateScanCache: () -> Unit = {},
    onBack: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var selectedFilterName by rememberSaveable { mutableStateOf(AppListFilter.USER.name) }
    var selectedSortName by rememberSaveable { mutableStateOf(AppListSort.SELECTED_FIRST.name) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showResetDialog by remember { mutableStateOf(false) }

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

    val appsState by produceState<List<MusicAppCandidate>?>(
        initialValue = null,
        key1 = onScanApps,
        key2 = refreshToken
    ) {
        value = null
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val latestPrefs by rememberUpdatedState(prefs)
    val latestOnUpdatePrefs by rememberUpdatedState(onUpdatePrefs)

    LaunchedEffect(appsState) {
        val scanned = appsState ?: return@LaunchedEffect
        val autoSet = scanned.asSequence().filter { it.autoDetected }.map { it.packageName }.toSet()
        val currentPrefs = latestPrefs
        val cleanedInclude = currentPrefs.xiaoAiMusicIncludePackages - autoSet
        if (cleanedInclude.size != currentPrefs.xiaoAiMusicIncludePackages.size) {
            latestOnUpdatePrefs(currentPrefs.copy(xiaoAiMusicIncludePackages = cleanedInclude))
        }
    }

    val hasManualOverrides =
        prefs.xiaoAiMusicIncludePackages.isNotEmpty() || prefs.xiaoAiMusicExcludePackages.isNotEmpty()

    val filteredAutoApps = remember(appsState, debouncedQuery) {
        val list = appsState.orEmpty().filter { it.autoDetected }
        val q = debouncedQuery.trim().lowercase()
        if (q.isEmpty()) list
        else list.filter {
            it.label.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q)
        }
    }
    val filteredOtherApps = remember(appsState, selectedFilter, selectedSort, debouncedQuery, prefs.xiaoAiMusicIncludePackages) {
        val others = appsState.orEmpty().filter { !it.autoDetected }
        filterAndSortApps(
            items = others,
            filter = selectedFilter,
            sort = selectedSort,
            query = debouncedQuery,
            labelSelector = { it.label },
            packageSelector = { it.packageName },
            isSystemSelector = { it.isSystemApp },
            isSelectedSelector = { it.packageName in prefs.xiaoAiMusicIncludePackages }
        )
    }

    val smallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "本地音乐播放源",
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
                            filters = MUSIC_SOURCE_FILTERS,
                            selectedFilter = selectedFilter,
                            onSelectFilter = { selectedFilterName = it.name },
                            filterLabel = { if (it == AppListFilter.SELECTED) "已启用" else it.label },
                            sorts = MUSIC_SOURCE_SORTS,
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
                        item(key = "intro") {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (hasManualOverrides) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "已手动补充 ${prefs.xiaoAiMusicIncludePackages.size} · 排除 ${prefs.xiaoAiMusicExcludePackages.size}",
                                                style = MiuixTheme.textStyles.footnote1,
                                                fontWeight = FontWeight.Medium,
                                                color = MiuixTheme.colorScheme.onSurface
                                            )
                                            CompactIconActionButton(
                                                symbol = MiuixIcons.Symbol.Reset,
                                                contentDescription = "恢复默认识别名单",
                                                tint = MiuixTheme.colorScheme.primary,
                                                onClick = {
                                                    haptics.tap()
                                                    showResetDialog = true
                                                }
                                            )
                                        }
                                    }
                                    Text(
                                        text = "自动识别声明了 MediaSessionService、MediaBrowserService 或音频播放能力的本机应用（如 MD3music），官方 5 家合作应用仍由超级小爱原生列表管理。调整后将自动同步配置，重启超级小爱即可生效。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }

                    if (isFilterOrSortActive || isSearchExpanded || searchQuery.isNotBlank()) {
                        item(key = "music_filter_strip") {
                            val filterText = if (selectedFilter == AppListFilter.SELECTED) "已启用" else selectedFilter.label
                            val summaryText = buildList {
                                add("匹配 ${filteredOtherApps.size} 项")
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
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                if (appsState == null) {
                    item(key = "loading") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "正在扫描本机已安装应用…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else {
                    item(key = "auto_title") {
                        SmallTitle(
                            text = "已自动识别的音乐应用 · ${filteredAutoApps.size}",
                            insideMargin = smallTitleMargin
                        )
                    }
                    item(key = "auto_card") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            if (filteredAutoApps.isEmpty()) {
                                Text(
                                    text = if (debouncedQuery.trim().isEmpty()) {
                                        "未自动识别到其他音乐应用，可在下方列表中手动勾选补充"
                                    } else {
                                        "未找到匹配的自动识别音乐应用"
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    filteredAutoApps.forEach { app ->
                                        val checked = app.packageName !in prefs.xiaoAiMusicExcludePackages
                                        MusicSourceAppRow(
                                            candidate = app,
                                            checked = checked,
                                            onToggle = { enable ->
                                                val nextExclude = if (enable) {
                                                    prefs.xiaoAiMusicExcludePackages - app.packageName
                                                } else {
                                                    prefs.xiaoAiMusicExcludePackages + app.packageName
                                                }
                                                onUpdatePrefs(
                                                    prefs.copy(
                                                        xiaoAiMusicExcludePackages = nextExclude,
                                                        xiaoAiMusicIncludePackages = prefs.xiaoAiMusicIncludePackages - app.packageName
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    item(key = "other_title") {
                        SmallTitle(
                            text = "其他已安装应用 · ${filteredOtherApps.size}",
                            insideMargin = smallTitleMargin
                        )
                    }
                    if (filteredOtherApps.isEmpty()) {
                        item(key = "other_empty") {
                            val canReset = searchQuery.isNotBlank() || selectedFilter != AppListFilter.ALL
                            EmptyFilterResultCard(
                                message = if (selectedFilter == AppListFilter.SELECTED && prefs.xiaoAiMusicIncludePackages.isEmpty()) {
                                    "当前尚未手动勾选其他应用"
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
                            items = filteredOtherApps,
                            key = { _, app -> app.packageName },
                            dividerStartPadding = 70.dp
                        ) { _, app ->
                            val checked = app.packageName in prefs.xiaoAiMusicIncludePackages
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                MusicSourceAppRow(
                                    candidate = app,
                                    checked = checked,
                                    onToggle = { enable ->
                                        val nextInclude = if (enable) {
                                            prefs.xiaoAiMusicIncludePackages + app.packageName
                                        } else {
                                            prefs.xiaoAiMusicIncludePackages - app.packageName
                                        }
                                        onUpdatePrefs(
                                            prefs.copy(
                                                xiaoAiMusicIncludePackages = nextInclude,
                                                xiaoAiMusicExcludePackages = prefs.xiaoAiMusicExcludePackages - app.packageName
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        OverlayDialog(
            show = showResetDialog,
            title = "恢复默认识别名单？",
            summary = "将清空所有手动补充与排除记录，恢复为自动识别到的本机音乐应用列表。",
            onDismissRequest = { showResetDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showResetDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认恢复",
                    colors = hyperDestructiveTextButtonColors(),
                    onClick = {
                        showResetDialog = false
                        haptics.confirm()
                        onUpdatePrefs(
                            prefs.copy(
                                xiaoAiMusicIncludePackages = emptySet(),
                                xiaoAiMusicExcludePackages = emptySet()
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MusicSourceAppRow(
    candidate: MusicAppCandidate,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val iconBitmap = rememberShellAppIconBitmap(candidate.packageName)
    val handleToggle: (Boolean) -> Unit = { enabled ->
        haptics.tick()
        onToggle(enabled)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = handleToggle
            )
            .padding(start = 4.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(neutralBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Music1,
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
                text = candidate.label,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = candidate.packageName,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = handleToggle
        )
    }
}
