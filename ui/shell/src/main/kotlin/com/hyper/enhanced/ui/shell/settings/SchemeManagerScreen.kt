package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.IntentResolverPrefs
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SchemeRuleAction
import com.hyper.enhanced.data.api.SchemeRuleEntry
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SCHEME_FILTER_TABS = listOf("全部", "已配置", "系统核心")

@Composable
fun SchemeManagerScreen(
    prefs: ModulePreferences,
    onScanSchemes: suspend () -> List<RegisteredSchemeItem>,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var editingItem by remember { mutableStateOf<RegisteredSchemeItem?>(null) }

    BackHandler(enabled = searchQuery.isNotEmpty()) {
        searchQuery = ""
    }

    val schemesState by produceState<List<RegisteredSchemeItem>?>(
        initialValue = null,
        key1 = onScanSchemes,
        key2 = refreshToken
    ) {
        value = null
        value = runCatching { onScanSchemes() }.getOrDefault(emptyList())
    }

    val irPrefs = prefs.intentResolver
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    val filteredSchemes = remember(schemesState, searchQuery, selectedTab, irPrefs.schemeRules) {
        val raw = schemesState.orEmpty()
        val byTab = when (selectedTab) {
            1 -> raw.filter { item ->
                val rule = irPrefs.schemeRules[item.scheme]
                rule != null && rule.action != SchemeRuleAction.ALLOW
            }
            2 -> raw.filter { it.isProtectedSystem }
            else -> raw
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byTab
        else byTab.filter { item ->
            item.scheme.lowercase().contains(q) ||
                item.targets.any { t ->
                    t.appLabel.lowercase().contains(q) ||
                        t.packageName.lowercase().contains(q) ||
                        t.activityName.lowercase().contains(q)
                }
        }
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
                        IconButton(
                            onClick = {
                                haptics.tap()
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
                item(key = "scheme_summary_card") {
                    val total = schemesState?.size
                    val configured = irPrefs.configuredSchemeRuleCount()
                    val lockHint = if (irPrefs.allowProtectedSystemSchemes) {
                        "已解锁受保护的系统核心 Scheme，修改前请确认影响。"
                    } else {
                        "受保护的系统核心 Scheme 已锁定，防止误拦截影响通话、安装与文件打开。"
                    }
                    HyperCeilerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (total == null) "正在扫描本机已注册 Scheme…" else "已扫描 $total 个协议 · 已配置 $configured 条规则",
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = lockHint,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }

                item(key = "scheme_search") {
                    InputField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onSearch = { focusManager.clearFocus() },
                        expanded = false,
                        onExpandedChange = {},
                        label = "搜索协议名、应用名或包名",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
                }

                item(key = "scheme_tabs") {
                    TabRowWithContour(
                        tabs = SCHEME_FILTER_TABS,
                        selectedTabIndex = selectedTab,
                        onTabSelected = { selectedTab = it },
                        maxWidth = 180.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
                }

                if (schemesState == null) {
                    item(key = "scheme_loading") {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "未找到匹配的 Scheme 协议",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else {
                    item(key = "scheme_list_card") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            filteredSchemes.forEach { item ->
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
                                    if (action == SchemeRuleAction.PIN_TARGET && !rule?.pinnedTargetPackage.isNullOrBlank()) {
                                        append(" · 默认：${rule?.pinnedTargetPackage}")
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
        }

        val currentEditing = editingItem
        if (currentEditing != null) {
            SchemeRuleEditorDialog(
                item = currentEditing,
                initialRule = irPrefs.schemeRules[currentEditing.scheme] ?: SchemeRuleEntry(currentEditing.scheme),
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

@Composable
private fun SchemeRuleEditorDialog(
    item: RegisteredSchemeItem,
    initialRule: SchemeRuleEntry,
    onDismiss: () -> Unit,
    onSave: (SchemeRuleEntry) -> Unit
) {
    var selectedAction by remember(item.scheme) { mutableStateOf(initialRule.action) }
    var pinnedPkg by remember(item.scheme) { mutableStateOf(initialRule.pinnedTargetPackage) }
    val blockedState = rememberTextFieldState(initialRule.blockedCallers.sorted().joinToString("\n"))
    val allowedState = rememberTextFieldState(initialRule.allowedCallers.sorted().joinToString("\n"))

    val distinctTargets = remember(item) {
        item.targets.distinctBy { it.packageName }
    }

    OverlayDialog(
        show = true,
        title = "配置 ${item.scheme}://",
        summary = "选择该协议在外部唤起时的默认管控策略",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    val splitTokens = { raw: String ->
                        raw.split(',', '\n', ';', ' ')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .toSet()
                    }
                    onSave(
                        SchemeRuleEntry(
                            scheme = item.scheme,
                            action = selectedAction,
                            pinnedTargetPackage = if (selectedAction == SchemeRuleAction.PIN_TARGET) pinnedPkg.trim() else "",
                            blockedCallers = if (selectedAction == SchemeRuleAction.BY_CALLER) splitTokens(blockedState.text.toString()) else emptySet(),
                            allowedCallers = if (selectedAction == SchemeRuleAction.BY_CALLER) splitTokens(allowedState.text.toString()) else emptySet()
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun schemeActionBadge(
    action: SchemeRuleAction,
    isProtectedLocked: Boolean,
    isDark: Boolean
): Triple<Color, Color, String> {
    if (isProtectedLocked && action == SchemeRuleAction.ALLOW) {
        return if (isDark) {
            Triple(Color(0xFF362814), Color(0xFFF5B94C), "已保护")
        } else {
            Triple(Color(0xFFFFF4E2), Color(0xFFB45309), "已保护")
        }
    }
    return when (action) {
        SchemeRuleAction.ALLOW -> if (isDark) {
            Triple(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.60f), "放行")
        } else {
            Triple(Color.Black.copy(alpha = 0.06f), Color(0xFF6B7280), "放行")
        }
        SchemeRuleAction.BLOCK_EXTERNAL -> if (isDark) {
            Triple(Color(0xFF3F1D21), Color(0xFFFF8A90), "禁止")
        } else {
            Triple(Color(0xFFFDECEE), Color(0xFFC62828), "禁止")
        }
        SchemeRuleAction.FORCE_CHOOSER -> if (isDark) {
            Triple(Color(0xFF362814), Color(0xFFF5B94C), "询问")
        } else {
            Triple(Color(0xFFFFF4E2), Color(0xFFB45309), "询问")
        }
        SchemeRuleAction.PIN_TARGET -> if (isDark) {
            Triple(Color(0xFF1D3D27), Color(0xFF4ADE80), "指定")
        } else {
            Triple(Color(0xFFE6F4EA), Color(0xFF1E7E34), "指定")
        }
        SchemeRuleAction.BY_CALLER -> if (isDark) {
            Triple(Color(0xFF1E2F4A), Color(0xFF7DB4FF), "按来源")
        } else {
            Triple(Color(0xFFE8F1FE), Color(0xFF1A56DB), "按来源")
        }
    }
}
