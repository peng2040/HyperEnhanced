package com.hyper.enhanced.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.xiaoai.LocalMusicAppCandidate
import com.hyper.enhanced.xiaoai.XiaoAiMusicSourceScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun XiaoAiMusicSourcesScreen(
    prefs: ModulePreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = searchQuery.isNotEmpty()) {
        searchQuery = ""
    }

    val appsState by produceState<List<LocalMusicAppCandidate>?>(initialValue = null, key1 = context) {
        value = withContext(Dispatchers.IO) {
            runCatching { XiaoAiMusicSourceScanner.scanLaunchableApps(context) }
                .getOrDefault(emptyList())
        }
    }

    // Silently prune redundant include entries for apps that have become auto-detected
    LaunchedEffect(appsState) {
        val scanned = appsState ?: return@LaunchedEffect
        val autoSet = scanned.asSequence().filter { it.autoDetected }.map { it.packageName }.toSet()
        val cleanedInclude = prefs.xiaoAiMusicIncludePackages - autoSet
        if (cleanedInclude.size != prefs.xiaoAiMusicIncludePackages.size) {
            onUpdatePrefs(prefs.copy(xiaoAiMusicIncludePackages = cleanedInclude))
        }
    }

    val hasManualOverrides =
        prefs.xiaoAiMusicIncludePackages.isNotEmpty() || prefs.xiaoAiMusicExcludePackages.isNotEmpty()

    val normalizedQuery = searchQuery.trim().lowercase()
    val filteredAutoApps = remember(appsState, normalizedQuery) {
        val list = appsState.orEmpty().filter { it.autoDetected }
        if (normalizedQuery.isEmpty()) list
        else list.filter {
            it.label.lowercase().contains(normalizedQuery) ||
                it.packageName.lowercase().contains(normalizedQuery)
        }
    }
    val filteredOtherApps = remember(appsState, normalizedQuery, prefs.xiaoAiMusicIncludePackages) {
        val list = appsState.orEmpty().filter { !it.autoDetected }
        val matched = if (normalizedQuery.isEmpty()) list
        else list.filter {
            it.label.lowercase().contains(normalizedQuery) ||
                it.packageName.lowercase().contains(normalizedQuery)
        }
        matched.sortedWith(
            compareByDescending<LocalMusicAppCandidate> { it.packageName in prefs.xiaoAiMusicIncludePackages }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
        )
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val groupedFillColor = if (isDark) Color(0x1FFFFFFF) else Color(0xFFFFFFFF)
    val groupedDividerColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val groupedBorderColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0x0E000000)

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
                        IconButton(
                            onClick = { showResetDialog = true },
                            enabled = hasManualOverrides
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "恢复默认识别名单",
                                tint = if (hasManualOverrides) {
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
                    start = 16.dp,
                    end = 16.dp,
                    top = paddingValues.calculateTopPadding() + 8.dp,
                    bottom = paddingValues.calculateBottomPadding() + 28.dp
                )
            ) {
                item(key = "intro") {
                    HyperCeilerCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = "自动识别声明了 MediaSessionService、MediaBrowserService 或音频播放能力的本机应用（如 MD3music），官方 5 家合作应用仍由超级小爱原生列表管理。调整后将自动同步配置，重启超级小爱即可生效。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                item(key = "search") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hyperCeilerInputSurface(cornerRadius = 24.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Search,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "搜索应用名或包名",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MiuixTheme.textStyles.body2.copy(
                                    color = MiuixTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.SearchBoxClear,
                                contentDescription = "清除搜索",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (appsState == null) {
                    item(key = "loading") {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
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
                        SmallTitle(text = "已自动识别的音乐应用 · ${filteredAutoApps.size}")
                    }
                    item(key = "auto_card") {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            if (filteredAutoApps.isEmpty()) {
                                Text(
                                    text = if (normalizedQuery.isEmpty()) {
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
                                            onToggleWithHaptics = { enable ->
                                                haptics.tick()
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
                        SmallTitle(text = "其他已安装应用 · ${filteredOtherApps.size}")
                    }
                    if (filteredOtherApps.isEmpty()) {
                        item(key = "other_empty") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Text(
                                    text = "未找到匹配的应用",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    } else {
                        val lastIdx = filteredOtherApps.lastIndex
                        itemsIndexed(
                            items = filteredOtherApps,
                            key = { _, app -> app.packageName }
                        ) { index, app ->
                            val isFirst = index == 0
                            val isLast = index == lastIdx
                            val shape = RoundedCornerShape(
                                topStart = if (isFirst) 16.dp else 0.dp,
                                topEnd = if (isFirst) 16.dp else 0.dp,
                                bottomStart = if (isLast) 16.dp else 0.dp,
                                bottomEnd = if (isLast) 16.dp else 0.dp
                            )
                            val checked = app.packageName in prefs.xiaoAiMusicIncludePackages
                            val topBorderBrush = Brush.verticalGradient(
                                colors = if (isDark) {
                                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
                                } else {
                                    listOf(Color.White.copy(alpha = 0.90f), Color(0x0E000000))
                                }
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(groupedFillColor, shape)
                                    .then(
                                        if (isFirst && isLast) {
                                            Modifier.border(0.75.dp, topBorderBrush, shape)
                                        } else {
                                            Modifier.border(0.5.dp, groupedBorderColor, shape)
                                        }
                                    )
                                    .padding(
                                        start = 14.dp,
                                        end = 14.dp,
                                        top = if (isFirst) 6.dp else 0.dp,
                                        bottom = if (isLast) 6.dp else 0.dp
                                    )
                            ) {
                                MusicSourceAppRow(
                                    candidate = app,
                                    checked = checked,
                                    onToggleWithHaptics = { enable ->
                                        haptics.tick()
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
                                if (!isLast) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 56.dp, end = 4.dp)
                                            .height(0.5.dp)
                                            .background(groupedDividerColor)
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
                    colors = ButtonDefaults.textButtonColorsPrimary(),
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
    candidate: LocalMusicAppCandidate,
    checked: Boolean,
    onToggleWithHaptics: (Boolean) -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val iconBitmap = rememberAppIconBitmap(candidate.packageName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onToggleWithHaptics
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = candidate.label,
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
            onCheckedChange = null
        )
    }
}
