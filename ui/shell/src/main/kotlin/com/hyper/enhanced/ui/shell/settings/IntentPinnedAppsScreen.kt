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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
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

@Composable
fun IntentPinnedAppsScreen(
    prefs: ModulePreferences,
    onScanApps: suspend () -> List<FilterableAppItem>,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = searchQuery.isNotEmpty()) {
        searchQuery = ""
    }

    val appsState by produceState<List<FilterableAppItem>?>(initialValue = null, key1 = onScanApps) {
        value = runCatching { onScanApps() }.getOrDefault(emptyList())
    }

    val irPrefs = prefs.intentResolver
    val pinnedList = irPrefs.uiPinnedPackages
    val pinnedSet = remember(pinnedList) { pinnedList.toSet() }
    val appByPkg = remember(appsState) { appsState.orEmpty().associateBy { it.packageName } }
    val normalizedQuery = searchQuery.trim().lowercase()

    val candidateApps = remember(appsState, pinnedSet, normalizedQuery) {
        appsState.orEmpty()
            .filter { it.packageName !in pinnedSet }
            .filter {
                normalizedQuery.isEmpty() ||
                    it.label.lowercase().contains(normalizedQuery) ||
                    it.packageName.lowercase().contains(normalizedQuery)
            }
            .sortedWith(
                compareBy<FilterableAppItem> { it.isSystemApp }
                    .thenBy { it.label.lowercase() }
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
                            onClick = { showClearDialog = true },
                            enabled = pinnedList.isNotEmpty()
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "清空置顶列表",
                                tint = if (pinnedList.isNotEmpty()) {
                                    MiuixTheme.colorScheme.onBackground
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                )
            }
        ) { paddingValues ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + 8.dp,
                    bottom = paddingValues.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "pinned_intro") {
                    HyperCeilerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "已置顶 ${pinnedList.size} 个应用",
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "置顶列表按此处顺序优先排在系统分享面板与打开方式最前面，并覆盖系统默认的笔记/小爱/互传插队排序。未添加任何应用时不启用置顶 Hook。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                if (pinnedList.isNotEmpty()) {
                    item(key = "pinned_header") {
                        HyperSmallTitle(text = "当前置顶顺序")
                    }
                    item(key = "pinned_list_card") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            pinnedList.forEachIndexed { index, pkg ->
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        SmallOrderActionButton(
                                            text = "↑",
                                            enabled = index > 0,
                                            bg = neutralBadgeBg,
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
                                            enabled = index < pinnedList.lastIndex,
                                            bg = neutralBadgeBg,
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
                                            enabled = true,
                                            bg = neutralBadgeBg,
                                            onClick = {
                                                haptics.tick()
                                                updatePinned(pinnedList.filterNot { it == pkg })
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "add_header") {
                    HyperSmallTitle(text = "添加应用")
                }

                item(key = "pinned_search") {
                    InputField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onSearch = { focusManager.clearFocus() },
                        expanded = false,
                        onExpandedChange = {},
                        label = "搜索应用名或包名",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = if (normalizedQuery.isEmpty()) "全部可用应用均已置顶" else "未找到匹配的应用",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else {
                    item(key = "pinned_candidates_card") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            candidateApps.forEach { app ->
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
                    colors = ButtonDefaults.textButtonColorsPrimary(),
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
            contentDescription = label,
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
                contentDescription = pkg,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SmallOrderActionButton(
    text: String,
    enabled: Boolean,
    bg: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.04f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = if (enabled) {
                MiuixTheme.colorScheme.onSurface
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
            }
        )
    }
}
