package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.AuditEntryView
import com.hyper.enhanced.data.api.DiagnosticsExportFormat
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HostConfigSyncItemView
import com.hyper.enhanced.data.api.HostHealthRowView
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.UnitHealthDetailView
import com.hyper.enhanced.data.api.XiaoAiRouteTraceEntry
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import com.hyper.enhanced.logging.DebugActionAudit
import com.hyper.enhanced.logging.DebugActionSource
import com.hyper.enhanced.logging.HostVerboseLogPolicy
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.ui.shell.model.DEVELOPER_LOG_TAGS
import com.hyper.enhanced.ui.shell.model.HostShellActions
import com.hyper.enhanced.ui.shell.model.isPublicStableChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DEV_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
private val MAIN_LOG_LEVEL_LABELS = listOf("Info · 常规", "Warn · 告警", "Error · 错误", "Debug · 详细")
private val LOG_LEVEL_FILTERS = listOf("ALL" to "全部", "D" to "D", "I" to "I", "W" to "W", "E" to "E")
private val DevSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

private enum class LogSourceTab(val label: String) {
    MAIN("主进程"),
    AUDIT("Root 审计"),
    HOST_LOGCAT("宿主 logcat")
}

@Composable
internal fun DeveloperOptionsScreen(
    prefs: ModulePreferences,
    diagnostics: DiagnosticsViewSnapshot,
    buildInfo: AppBuildInfo,
    actions: HostShellActions,
    initialTag: String = "",
    initialSection: Int = 0,
    onBack: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    var activeSection by rememberSaveable(initialSection) { mutableIntStateOf(initialSection.coerceIn(0, 1)) }
    var activeLogSource by rememberSaveable { mutableStateOf(LogSourceTab.MAIN) }
    var selectedLevel by rememberSaveable { mutableStateOf("ALL") }
    var selectedTag by rememberSaveable(initialTag) { mutableStateOf(initialTag.trim()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var auditDeniedOnly by rememberSaveable { mutableStateOf(false) }
    var pauseAutoScroll by rememberSaveable { mutableStateOf(false) }

    var fetchedHostLogcat by remember { mutableStateOf<List<LogEntryView>?>(null) }
    var fetchingLogcat by remember { mutableStateOf(false) }
    var dryRunOverride by remember { mutableStateOf<AlarmDryRunResultView?>(null) }
    var runningDryRun by remember { mutableStateOf(false) }

    var showVerboseDurationDialog by remember { mutableStateOf(false) }
    var showClearBufferDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showResyncConfirmDialog by remember { mutableStateOf(false) }
    var showClearDexKitDialog by remember { mutableStateOf(false) }
    var showHideDevDialog by remember { mutableStateOf(false) }
    var pendingResetCircuitUnitId by remember { mutableStateOf<String?>(null) }

    var configJsonExpanded by rememberSaveable { mutableStateOf(false) }
    var dexKitExpanded by rememberSaveable { mutableStateOf(false) }
    var xiaoAiTraceExpanded by rememberSaveable { mutableStateOf(false) }
    var alarmDryRunExpanded by rememberSaveable { mutableStateOf(false) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(prefs.hostVerboseLogEnabled, prefs.hostVerboseLogExpiresAtMs) {
        if (prefs.hostVerboseLogEnabled && prefs.hostVerboseLogExpiresAtMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                if (nowMs >= prefs.hostVerboseLogExpiresAtMs) break
                delay(1_000L)
            }
        } else {
            nowMs = System.currentTimeMillis()
        }
    }

    val verboseEval = remember(prefs.hostVerboseLogEnabled, prefs.hostVerboseLogExpiresAtMs, nowMs) {
        HostVerboseLogPolicy.evaluate(
            enabled = prefs.hostVerboseLogEnabled,
            expiresAtMs = prefs.hostVerboseLogExpiresAtMs,
            nowMs = nowMs
        )
    }

    BackHandler(enabled = searchQuery.isNotEmpty()) {
        searchQuery = ""
    }

    val hostLogcatLines = fetchedHostLogcat ?: diagnostics.hostLogcatLines
    val normalizedQuery = searchQuery.trim().lowercase()

    val filteredMainLogs = remember(diagnostics.logEntries, selectedLevel, selectedTag, normalizedQuery) {
        diagnostics.logEntries
            .takeLast(500)
            .filter { entry ->
                matchesLevelFilter(entry.level, selectedLevel) &&
                    matchesTagFilter(entry.tag, selectedTag) &&
                    matchesLogQuery(entry, normalizedQuery)
            }
    }

    val filteredAuditEntries = remember(diagnostics.auditEntries, auditDeniedOnly, selectedTag, normalizedQuery) {
        diagnostics.auditEntries
            .takeLast(100)
            .filter { entry ->
                val passesDenied = !auditDeniedOnly || !entry.allowed || entry.detail.contains("-403")
                val passesTag = selectedTag.isEmpty() ||
                    selectedTag.equals("RootGateway", ignoreCase = true) ||
                    entry.callerId.contains(selectedTag, ignoreCase = true) ||
                    entry.target.contains(selectedTag, ignoreCase = true) ||
                    entry.action.contains(selectedTag, ignoreCase = true)
                val passesQuery = normalizedQuery.isEmpty() ||
                    entry.callerId.lowercase().contains(normalizedQuery) ||
                    entry.action.lowercase().contains(normalizedQuery) ||
                    entry.target.lowercase().contains(normalizedQuery) ||
                    entry.detail.lowercase().contains(normalizedQuery)
                passesDenied && passesTag && passesQuery
            }
    }

    val filteredHostLogcat = remember(hostLogcatLines, selectedLevel, selectedTag, normalizedQuery) {
        hostLogcatLines.filter { entry ->
            matchesLevelFilter(entry.level, selectedLevel) &&
                matchesTagFilter(entry.tag, selectedTag) &&
                matchesLogQuery(entry, normalizedQuery)
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    LaunchedEffect(activeSection, activeLogSource, filteredMainLogs.size, filteredAuditEntries.size, filteredHostLogcat.size, pauseAutoScroll, normalizedQuery) {
        if (activeSection == 0 && !pauseAutoScroll && normalizedQuery.isEmpty()) {
            val count = when (activeLogSource) {
                LogSourceTab.MAIN -> filteredMainLogs.size
                LogSourceTab.AUDIT -> filteredAuditEntries.size
                LogSourceTab.HOST_LOGCAT -> filteredHostLogcat.size
            }
            if (count > 0 && listState.layoutInfo.totalItemsCount > 0) {
                val targetIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                listState.scrollToItem(targetIndex)
            }
        }
    }

    fun copyFilteredLogs() {
        val text = when (activeLogSource) {
            LogSourceTab.MAIN -> filteredMainLogs.joinToString("\n") { formatLogEntryLine(it) }
            LogSourceTab.AUDIT -> filteredAuditEntries.joinToString("\n") { formatAuditEntryLine(it) }
            LogSourceTab.HOST_LOGCAT -> filteredHostLogcat.joinToString("\n") { formatLogEntryLine(it) }
        }
        if (text.isBlank()) {
            actions.onShowFeedback("当前筛选结果为空", true)
        } else {
            actions.onCopyText("筛选日志", text)
        }
    }

    fun fetchHostLogcatNow() {
        if (fetchingLogcat) return
        fetchingLogcat = true
        val tags = if (selectedTag.isNotEmpty() && selectedTag in DEVELOPER_LOG_TAGS) {
            listOf(selectedTag)
        } else {
            DEVELOPER_LOG_TAGS
        }
        val level = if (selectedLevel == "ALL") "I" else selectedLevel
        scope.launch {
            val result = runCatching {
                actions.onFetchHostLogcat(tags = tags, maxLines = 120, minLevel = level)
            }.getOrNull()
            fetchingLogcat = false
            if (result != null) {
                fetchedHostLogcat = result
                DebugActionAudit.logAction(
                    source = DebugActionSource.UI_SETTINGS,
                    action = "fetch_host_logcat",
                    target = tags.joinToString(","),
                    result = "lines=${result.size}"
                )
                actions.onShowFeedback("已拉取 ${result.size} 条脱敏宿主 logcat", false)
            } else {
                actions.onShowFeedback("宿主 logcat 抓取失败或被策略拒绝", true)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "开发者选项",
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
                                actions.onRefreshDiagnostics()
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "刷新诊断数据",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                actions.onOpenDebugDrawer()
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Layers,
                                contentDescription = "打开诊断抽屉",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "section_switcher") {
                    SegmentedModeSwitcher(
                        labels = listOf("统一日志", "诊断矩阵"),
                        selectedIndex = activeSection,
                        onSelect = { idx ->
                            haptics.tick()
                            activeSection = idx
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
                }

                if (activeSection == 0) {
                    item(key = "log_policy_title") {
                        SmallTitle(text = "日志级别与宿主详细日志", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "log_policy_card") {
                        val safeMainLevel = prefs.mainLogLevel.coerceIn(0, MAIN_LOG_LEVEL_LABELS.lastIndex)
                        val verboseSummary = when {
                            verboseEval.active ->
                                "开启中 · 剩余 ${HostVerboseLogPolicy.formatRemaining(verboseEval.remainingMs)} 自动回落"
                            verboseEval.expired ->
                                "已过期并自动回落为常规级别，可重新开启"
                            else ->
                                "默认关闭，开启时需选 30 分钟或 2 小时自动回落防刷屏"
                        }
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            OverlayDropdownPreference(
                                title = "主进程日志级别",
                                summary = "实时控制主进程与通用日志输出粒度",
                                items = MAIN_LOG_LEVEL_LABELS,
                                selectedIndex = safeMainLevel,
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                onSelectedIndexChange = { idx ->
                                    haptics.tick()
                                    HyperLog.setLogLevelIndex(idx)
                                    DebugActionAudit.logAction(
                                        source = DebugActionSource.UI_SETTINGS,
                                        action = "set_main_log_level",
                                        target = "main_process",
                                        paramsSummary = "level=$idx"
                                    )
                                    actions.onUpdatePrefs(
                                        prefs.copy(
                                            mainLogLevel = idx,
                                            superLyricLogLevel = idx
                                        )
                                    )
                                }
                            )
                            HyperSwitchPreference(
                                title = "宿主详细日志",
                                summary = verboseSummary,
                                checked = verboseEval.active,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        showVerboseDurationDialog = true
                                    } else {
                                        DebugActionAudit.logAction(
                                            source = DebugActionSource.UI_SETTINGS,
                                            action = "disable_host_verbose_log",
                                            target = "hosts"
                                        )
                                        actions.onUpdatePrefs(
                                            prefs.copy(
                                                hostVerboseLogEnabled = false,
                                                hostVerboseLogExpiresAtMs = 0L
                                            )
                                        )
                                        actions.onShowFeedback("已关闭宿主详细日志并回落至常规级别", false)
                                    }
                                }
                            )
                        }
                    }

                    item(key = "log_source_title") {
                        SmallTitle(text = "三源日志查看", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "log_source_tabs") {
                        SegmentedModeSwitcher(
                            labels = listOf(
                                "主进程 · ${diagnostics.logEntries.size}",
                                "Root 审计 · ${diagnostics.auditEntries.size}",
                                "宿主 logcat · ${hostLogcatLines.size}"
                            ),
                            selectedIndex = activeLogSource.ordinal,
                            onSelect = { idx ->
                                haptics.tick()
                                activeLogSource = LogSourceTab.entries[idx]
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        )
                    }

                    item(key = "log_filters_card") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                InputField(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    onSearch = { focusManager.clearFocus() },
                                    expanded = false,
                                    onExpandedChange = {},
                                    label = "按关键字、Tag 或消息筛选",
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (activeLogSource == LogSourceTab.AUDIT) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterPillChip(
                                            label = if (auditDeniedOnly) "仅看 -403 与失败 · 已开启" else "仅看 -403 与失败",
                                            selected = auditDeniedOnly,
                                            onClick = {
                                                haptics.tick()
                                                auditDeniedOnly = !auditDeniedOnly
                                            }
                                        )
                                        if (selectedTag.isNotEmpty()) {
                                            FilterPillChip(
                                                label = "清除 Tag：$selectedTag",
                                                selected = true,
                                                onClick = {
                                                    haptics.tick()
                                                    selectedTag = ""
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LOG_LEVEL_FILTERS.forEach { (code, label) ->
                                            FilterPillChip(
                                                label = label,
                                                selected = selectedLevel == code,
                                                onClick = {
                                                    haptics.tick()
                                                    selectedLevel = code
                                                }
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterPillChip(
                                        label = "全部 Tag",
                                        selected = selectedTag.isEmpty(),
                                        onClick = {
                                            haptics.tick()
                                            selectedTag = ""
                                        }
                                    )
                                    DEVELOPER_LOG_TAGS.forEach { tag ->
                                        FilterPillChip(
                                            label = tag,
                                            selected = selectedTag.equals(tag, ignoreCase = true),
                                            onClick = {
                                                haptics.tick()
                                                selectedTag = if (selectedTag.equals(tag, ignoreCase = true)) "" else tag
                                            }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ActionCapsuleChip(
                                        label = if (pauseAutoScroll) "继续自动滚动" else "暂停自动滚动",
                                        highlighted = pauseAutoScroll,
                                        onClick = {
                                            haptics.tick()
                                            pauseAutoScroll = !pauseAutoScroll
                                        }
                                    )
                                    ActionCapsuleChip(
                                        label = "复制筛选结果",
                                        onClick = {
                                            haptics.confirm()
                                            copyFilteredLogs()
                                        }
                                    )
                                    if (activeLogSource == LogSourceTab.MAIN) {
                                        ActionCapsuleChip(
                                            label = "清空缓冲",
                                            onClick = {
                                                haptics.tap()
                                                showClearBufferDialog = true
                                            }
                                        )
                                    }
                                    if (activeLogSource == LogSourceTab.HOST_LOGCAT) {
                                        ActionCapsuleChip(
                                            label = if (fetchingLogcat) "抓取中…" else "拉取白名单 logcat",
                                            highlighted = true,
                                            onClick = {
                                                haptics.tap()
                                                fetchHostLogcatNow()
                                            }
                                        )
                                    }
                                    ActionCapsuleChip(
                                        label = "导出诊断包",
                                        highlighted = true,
                                        onClick = {
                                            haptics.tap()
                                            showExportDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    when (activeLogSource) {
                        LogSourceTab.MAIN -> {
                            if (filteredMainLogs.isEmpty()) {
                                item(key = "main_logs_empty") {
                                    EmptyHintCard("暂无匹配的主进程脱敏日志（点击右上角刷新或放宽筛选条件）")
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredMainLogs,
                                    key = { idx, entry -> "main_${idx}_${entry.timestampMs}" }
                                ) { _, entry ->
                                    LogEntryCardRow(
                                        entry = entry,
                                        isDark = isDark,
                                        onClick = {
                                            haptics.tap()
                                            actions.onCopyText("单条日志", formatLogEntryLine(entry))
                                        }
                                    )
                                }
                            }
                        }

                        LogSourceTab.AUDIT -> {
                            if (filteredAuditEntries.isEmpty()) {
                                item(key = "audit_logs_empty") {
                                    EmptyHintCard("暂无匹配的 RootGateway 审计记录")
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredAuditEntries,
                                    key = { idx, entry -> "audit_${idx}_${entry.timestampMs}" }
                                ) { _, entry ->
                                    AuditEntryCardRow(
                                        entry = entry,
                                        isDark = isDark,
                                        onClick = {
                                            haptics.tap()
                                            actions.onCopyText("Root 审计记录", formatAuditEntryLine(entry))
                                        }
                                    )
                                }
                            }
                        }

                        LogSourceTab.HOST_LOGCAT -> {
                            if (filteredHostLogcat.isEmpty()) {
                                item(key = "host_logcat_empty") {
                                    EmptyHintCard("点击上方「拉取白名单 logcat」按需只读抓取受策略保护的宿主脱敏日志片段")
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredHostLogcat,
                                    key = { idx, entry -> "hc_${idx}_${entry.timestampMs}" }
                                ) { _, entry ->
                                    LogEntryCardRow(
                                        entry = entry,
                                        isDark = isDark,
                                        onClick = {
                                            haptics.tap()
                                            actions.onCopyText("宿主 logcat", formatLogEntryLine(entry))
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(key = "dev_controls_title") {
                        SmallTitle(text = "调试控件与入口", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "dev_controls_card") {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            HyperSwitchPreference(
                                title = "显示右下角调试悬浮按钮",
                                summary = "在主界面右下角展示调试悬浮胶囊；关闭后仍可从设置页随时拉起诊断抽屉",
                                checked = prefs.showDebugFloatingButton,
                                onCheckedChange = { enabled ->
                                    DebugActionAudit.logAction(
                                        source = DebugActionSource.UI_SETTINGS,
                                        action = "toggle_floating_trigger",
                                        target = "ui",
                                        paramsSummary = "enabled=$enabled"
                                    )
                                    actions.onUpdatePrefs(prefs.copy(showDebugFloatingButton = enabled))
                                }
                            )
                            ArrowPreference(
                                title = "拉起诊断抽屉",
                                summary = "独立于悬浮按钮，随时打开完整健康诊断或模板调试抽屉",
                                onClick = {
                                    haptics.tap()
                                    actions.onOpenDebugDrawer()
                                }
                            )
                            ArrowPreference(
                                title = "导出脱敏诊断包",
                                summary = "零存储权限，经系统文件选择器导出 JSON 或 Markdown 格式诊断报告",
                                onClick = {
                                    haptics.tap()
                                    showExportDialog = true
                                }
                            )
                            if (isPublicStableChannel(buildInfo)) {
                                ArrowPreference(
                                    title = "隐藏开发者选项",
                                    summary = "关闭设置页入口并停用悬浮调试按钮，后续可在关于页连点版本号重新解锁",
                                    onClick = {
                                        haptics.tap()
                                        showHideDevDialog = true
                                    }
                                )
                            } else {
                                ArrowPreference(
                                    title = "重置开发者调试偏好",
                                    summary = "恢复默认日志级别、关闭宿主详细日志与悬浮按钮",
                                    onClick = {
                                        haptics.tap()
                                        showHideDevDialog = true
                                    }
                                )
                            }
                        }
                    }

                    item(key = "zygisk_title") {
                        SmallTitle(text = "Zygisk 后端探针与作用域差异", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "zygisk_card") {
                        ZygiskAndScopeCard(
                            zygisk = diagnostics.zygiskStatus,
                            missingScopes = diagnostics.missingScopes,
                            conflictModules = diagnostics.conflictModules,
                            rustRuntimeActive = diagnostics.rustRuntimeActive,
                            rustRuntimeVersion = diagnostics.rustRuntimeVersion,
                            isDark = isDark
                        )
                    }

                    item(key = "unit_matrix_title") {
                        val unitCount = diagnostics.hostRows.sumOf { if (it.units.isNotEmpty()) it.units.size else 1 }
                        SmallTitle(text = "单元健康与性能矩阵 · $unitCount", insideMargin = DevSmallTitleMargin)
                    }
                    if (diagnostics.hostRows.isEmpty()) {
                        item(key = "unit_matrix_empty") {
                            EmptyHintCard("暂无宿主健康与性能采样数据")
                        }
                    } else {
                        itemsIndexed(
                            items = diagnostics.hostRows,
                            key = { idx, row -> "matrix_${idx}_${row.packageName}" }
                        ) { _, row ->
                            HostPerformanceMatrixCard(
                                row = row,
                                isDark = isDark,
                                onRequestResetCircuit = { unitId ->
                                    haptics.tap()
                                    pendingResetCircuitUnitId = unitId
                                }
                            )
                        }
                    }

                    item(key = "config_sync_title") {
                        SmallTitle(text = "脱敏配置审查与同步", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "config_sync_card") {
                        ConfigPreviewAndSyncCard(
                            redactedConfigJson = diagnostics.redactedConfigJson,
                            syncResults = diagnostics.syncResults,
                            expanded = configJsonExpanded,
                            isDark = isDark,
                            onToggleExpand = {
                                haptics.tap()
                                configJsonExpanded = !configJsonExpanded
                            },
                            onCopyConfig = {
                                haptics.confirm()
                                val text = diagnostics.redactedConfigJson.ifBlank { diagnostics.redactedReportText }
                                actions.onCopyText("脱敏配置快照", text)
                            },
                            onForceResync = {
                                haptics.tap()
                                showResyncConfirmDialog = true
                            }
                        )
                    }

                    item(key = "troubleshoot_title") {
                        SmallTitle(text = "专项排障工具", insideMargin = DevSmallTitleMargin)
                    }
                    item(key = "troubleshoot_dexkit") {
                        CollapsibleTroubleshootCard(
                            title = "DexKit 分桶缓存管理",
                            subtitle = "按宿主版本分桶缓存 · 当前版本代际 ${prefs.superLyricDexKitCacheVersion}",
                            expanded = dexKitExpanded,
                            onToggle = {
                                haptics.tap()
                                dexKitExpanded = !dexKitExpanded
                            }
                        ) {
                            Text(
                                text = "清理缓存后将在下次启动对应宿主时于后台有界线程自动重建特征索引，不阻塞应用主线程。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                text = "清理全部 DexKit 分桶缓存",
                                onClick = {
                                    haptics.tap()
                                    showClearDexKitDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    item(key = "troubleshoot_xiaoai") {
                        CollapsibleTroubleshootCard(
                            title = "小爱音乐路由命中轨迹",
                            subtitle = "最近记录 · ${diagnostics.xiaoAiRouteTraces.size} 条",
                            expanded = xiaoAiTraceExpanded,
                            onToggle = {
                                haptics.tap()
                                xiaoAiTraceExpanded = !xiaoAiTraceExpanded
                            }
                        ) {
                            if (diagnostics.xiaoAiRouteTraces.isEmpty()) {
                                Text(
                                    text = "暂无语音点歌路由命中记录",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    diagnostics.xiaoAiRouteTraces.takeLast(12).forEach { trace ->
                                        XiaoAiTraceItemView(trace = trace)
                                    }
                                }
                            }
                        }
                    }
                    item(key = "troubleshoot_alarm_dryrun") {
                        val activeDryRun = dryRunOverride ?: diagnostics.alarmDryRunPreview
                        CollapsibleTroubleshootCard(
                            title = "课表闹钟与倒计时预演",
                            subtitle = activeDryRun?.let { "预演日期 · ${it.targetDateIso}" } ?: "只读 Dry-Run 计算，绝不写入系统时钟",
                            expanded = alarmDryRunExpanded,
                            onToggle = {
                                haptics.tap()
                                alarmDryRunExpanded = !alarmDryRunExpanded
                            }
                        ) {
                            if (activeDryRun != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "目标日期：${activeDryRun.targetDateIso}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "早课计划：${activeDryRun.morningSummary}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Text(
                                        text = "午休计划：${activeDryRun.noonSummary}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    Text(
                                        text = "实时倒计时：${activeDryRun.countdownSummary}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    activeDryRun.warnings.forEach { warn ->
                                        Text(
                                            text = "· $warn",
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "尚未执行 Dry-Run 预演，点击下方按钮执行只读推演。",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                text = if (runningDryRun) "正在计算只读预演…" else "立即执行只读 Dry-Run 预演",
                                enabled = !runningDryRun,
                                onClick = {
                                    haptics.tap()
                                    runningDryRun = true
                                    scope.launch {
                                        val res = runCatching { actions.onRunAlarmDryRun(null) }.getOrNull()
                                        runningDryRun = false
                                        if (res != null) {
                                            dryRunOverride = res
                                            actions.onShowFeedback("已完成 ${res.targetDateIso} 闹钟只读预演", false)
                                        } else {
                                            actions.onShowFeedback("暂无课表数据或预演服务不可用", true)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Dialog: Host verbose log auto-fallback duration picker (30m / 2h)
        OverlayDialog(
            show = showVerboseDurationDialog,
            title = "开启宿主详细日志",
            summary = "为避免宿主进程持续刷屏，详细日志到期后会自动回落至常规级别，请选择有效时长：",
            onDismissRequest = { showVerboseDurationDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HostVerboseLogPolicy.DurationOption.entries.forEach { option ->
                    TextButton(
                        text = "${option.label} 后自动回落",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            haptics.confirm()
                            showVerboseDurationDialog = false
                            val expiresAt = HostVerboseLogPolicy.computeExpiresAtMs(
                                enabled = true,
                                duration = option
                            )
                            DebugActionAudit.logAction(
                                source = DebugActionSource.UI_SETTINGS,
                                action = "enable_host_verbose_log",
                                target = "hosts",
                                paramsSummary = "duration=${option.key}"
                            )
                            actions.onUpdatePrefs(
                                prefs.copy(
                                    hostVerboseLogEnabled = true,
                                    hostVerboseLogExpiresAtMs = expiresAt
                                )
                            )
                            actions.onShowFeedback("已开启宿主详细日志，${option.label}后自动回落", false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TextButton(
                    text = "取消",
                    onClick = { showVerboseDurationDialog = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Dialog: Clear log buffer with audit trail
        OverlayDialog(
            show = showClearBufferDialog,
            title = "清空主进程日志缓冲？",
            summary = "将清空当前 500 条内存日志缓冲，并在首条自动写入脱敏「日志缓冲已清空」审计留痕记录。",
            onDismissRequest = { showClearBufferDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showClearBufferDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认清空",
                    colors = hyperDestructiveTextButtonColors(),
                    onClick = {
                        haptics.confirm()
                        showClearBufferDialog = false
                        actions.onClearLogBuffer("ui_developer_options")
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dialog: Export redacted diagnostics bundle via SAF
        OverlayDialog(
            show = showExportDialog,
            title = "导出脱敏诊断包",
            summary = "全程通过系统文件选择器导出，零存储权限；内容默认经 LogRedactor 脱敏。",
            onDismissRequest = { showExportDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    text = "导出为标准 JSON 诊断包",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        haptics.confirm()
                        showExportDialog = false
                        actions.onExportDiagnosticsBundle(DiagnosticsExportFormat.JSON)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    text = "导出为可读 Markdown 报告",
                    onClick = {
                        haptics.confirm()
                        showExportDialog = false
                        actions.onExportDiagnosticsBundle(DiagnosticsExportFormat.MARKDOWN)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    text = "取消",
                    onClick = { showExportDialog = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Dialog: Force resync all installed host configs
        OverlayDialog(
            show = showResyncConfirmDialog,
            title = "强制重推全部宿主配置？",
            summary = "将重新把当前有效配置 JSON 原子同步至系统框架与全部已安装宿主的 CE / DE 目录。",
            onDismissRequest = { showResyncConfirmDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showResyncConfirmDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "立即重推",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        haptics.confirm()
                        showResyncConfirmDialog = false
                        actions.onForceResyncAllHostConfigs()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dialog: Clear bucketed DexKit cache
        OverlayDialog(
            show = showClearDexKitDialog,
            title = "清理 DexKit 分桶缓存？",
            summary = "将递增缓存代际并清理现有特征索引，下次启动目标应用时于后台线程自动重建。",
            onDismissRequest = { showClearDexKitDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showClearDexKitDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认清理",
                    colors = hyperDestructiveTextButtonColors(),
                    onClick = {
                        haptics.confirm()
                        showClearDexKitDialog = false
                        actions.onUpdatePrefs(
                            prefs.copy(superLyricDexKitCacheVersion = prefs.superLyricDexKitCacheVersion + 1)
                        )
                        actions.onClearDexKitCache("all")
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dialog: Reset circuit breaker for a unit
        val targetUnitId = pendingResetCircuitUnitId
        OverlayDialog(
            show = targetUnitId != null,
            title = "重置单元熔断状态？",
            summary = "将重置单元「${targetUnitId.orEmpty()}」的连续异常熔断计数；重置后请重启对应宿主应用以重新挂载 Hook。",
            onDismissRequest = { pendingResetCircuitUnitId = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingResetCircuitUnitId = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认重置",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val unitId = pendingResetCircuitUnitId
                        pendingResetCircuitUnitId = null
                        if (unitId != null) {
                            haptics.confirm()
                            actions.onResetUnitCircuitBreaker(unitId)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dialog: Hide / reset developer options
        OverlayDialog(
            show = showHideDevDialog,
            title = if (isPublicStableChannel(buildInfo)) "隐藏开发者选项？" else "重置开发者调试偏好？",
            summary = if (isPublicStableChannel(buildInfo)) {
                "隐藏后将关闭右下角悬浮调试按钮并返回设置页，可在关于页连点版本号 7 次重新解锁。"
            } else {
                "将重置主进程日志级别为 Info、关闭宿主详细日志并隐藏悬浮调试按钮。"
            },
            onDismissRequest = { showHideDevDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showHideDevDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = if (isPublicStableChannel(buildInfo)) "确认隐藏" else "确认重置",
                    colors = hyperDestructiveTextButtonColors(),
                    onClick = {
                        haptics.confirm()
                        showHideDevDialog = false
                        val hidePublic = isPublicStableChannel(buildInfo)
                        HyperLog.setLogLevelIndex(0)
                        actions.onUpdatePrefs(
                            prefs.copy(
                                developerOptionsUnlocked = false,
                                showDebugFloatingButton = false,
                                mainLogLevel = 0,
                                superLyricLogLevel = 0,
                                hostVerboseLogEnabled = false,
                                hostVerboseLogExpiresAtMs = 0L
                            )
                        )
                        if (hidePublic) {
                            actions.onShowFeedback("已隐藏开发者选项", false)
                            onBack()
                        } else {
                            actions.onShowFeedback("已重置开发者调试偏好", false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SegmentedModeSwitcher(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .springPressClickable(scaleDown = 0.96f) { onSelect(idx) }
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MiuixTheme.colorScheme.primary else Color.Transparent
                    )
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FilterPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer
    val fg = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .springPressClickable(scaleDown = 0.93f, onClick = onClick)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun ActionCapsuleChip(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (highlighted) MiuixTheme.colorScheme.primaryContainer else MiuixTheme.colorScheme.secondaryContainer
    val fg = if (highlighted) MiuixTheme.colorScheme.onPrimaryContainer else MiuixTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .springPressClickable(scaleDown = 0.93f, onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyHintCard(text: String) {
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp)
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

@Composable
private fun LogEntryCardRow(
    entry: LogEntryView,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ts = remember(entry.timestampMs) {
        if (entry.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(entry.timestampMs)) else "--:--:--"
    }
    val (badgeBg, badgeFg) = levelColors(entry.level, isDark)
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HyperStatusBadge(
                    text = entry.level.take(1).uppercase(),
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
                Text(
                    text = entry.tag,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = ts,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            Text(
                text = entry.message,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun AuditEntryCardRow(
    entry: AuditEntryView,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ts = remember(entry.timestampMs) {
        if (entry.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(entry.timestampMs)) else "--:--:--"
    }
    val isDenied = !entry.allowed || entry.detail.contains("-403")
    val (bg, fg) = if (isDenied) {
        if (isDark) Color(0xFF3F1D21) to Color(0xFFFF8A90) else Color(0xFFFDECEE) to Color(0xFFC62828)
    } else {
        if (isDark) Color(0xFF1D3D27) to Color(0xFF4ADE80) else Color(0xFFE6F4EA) to Color(0xFF1E7E34)
    }
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HyperStatusBadge(
                    text = if (isDenied) "拒绝" else "允许",
                    containerColor = bg,
                    contentColor = fg
                )
                Text(
                    text = "${entry.callerId} → ${entry.action}",
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = ts,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            Text(
                text = buildString {
                    append("target=${entry.target}")
                    if (entry.detail.isNotBlank()) {
                        append(" · ${entry.detail}")
                    }
                },
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (isDenied) fg else MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun ZygiskAndScopeCard(
    zygisk: ZygiskStatusView,
    missingScopes: List<String>,
    conflictModules: Map<String, String>,
    rustRuntimeActive: Boolean,
    rustRuntimeVersion: String,
    isDark: Boolean
) {
    val (zBg, zFg, zLabel) = when (zygisk.state) {
        ZygiskStatusModel.ACTIVE -> Triple(
            if (isDark) Color(0xFF1D3D27) else Color(0xFFE6F4EA),
            if (isDark) Color(0xFF4ADE80) else Color(0xFF1E7E34),
            "在线"
        )
        ZygiskStatusModel.VERSION_MISMATCH -> Triple(
            if (isDark) Color(0xFF362814) else Color(0xFFFFF4E2),
            if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309),
            "版本不匹配"
        )
        ZygiskStatusModel.ERROR -> Triple(
            if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE),
            if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828),
            "异常"
        )
        ZygiskStatusModel.NOT_INSTALLED -> Triple(
            if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
            if (isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF6B7280),
            "未安装"
        )
    }

    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "KernelSU Zygisk 后端探针",
                    style = MiuixTheme.textStyles.headline2,
                    fontWeight = FontWeight.SemiBold
                )
                HyperStatusBadge(text = zLabel, containerColor = zBg, contentColor = zFg)
            }
            Text(
                text = buildString {
                    append("版本：${zygisk.moduleVersion.ifBlank { "-" }}")
                    if (zygisk.apiVersion > 0) append(" · API v${zygisk.apiVersion}")
                    if (zygisk.loadedTargets.isNotEmpty()) {
                        append(" · 已加载目标：${zygisk.loadedTargets.joinToString("、")}")
                    }
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            if (!zygisk.error.isNullOrBlank()) {
                Text(
                    text = "探针错误：${zygisk.error}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                )
            }
            Text(
                text = "Rust Runtime：${if (rustRuntimeActive) rustRuntimeVersion.ifBlank { "在线" } else "未检测到"}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Text(
                text = if (missingScopes.isEmpty()) {
                    "LSPosed 作用域比对：全部追踪宿主均已勾选"
                } else {
                    "缺失作用域：${missingScopes.joinToString("、")}"
                },
                style = MiuixTheme.textStyles.footnote1,
                color = if (missingScopes.isEmpty()) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                }
            )
            if (conflictModules.isNotEmpty()) {
                Text(
                    text = "冲突独立模块：${conflictModules.entries.joinToString("；") { "${it.key} (${it.value})" }}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309)
                )
            }
        }
    }
}

@Composable
private fun HostPerformanceMatrixCard(
    row: HostHealthRowView,
    isDark: Boolean,
    onRequestResetCircuit: (String) -> Unit
) {
    val (bg, fg) = devHealthColors(row.state, isDark)
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${row.displayName}（${row.packageName}）",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(
                                when (row.inScope) {
                                    true -> "作用域已勾"
                                    false -> "作用域缺失"
                                    null -> "作用域未知"
                                }
                            )
                            if (row.versionLabel.isNotBlank()) append(" · ${row.versionLabel}")
                            if (row.initCostMs != null) append(" · 耗时 ${row.initCostMs}ms")
                            if ((row.slowCalls ?: 0) > 0) append(" · 慢调用 ${row.slowCalls}")
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (row.circuitBroken) {
                        HyperStatusBadge(
                            text = "已熔断",
                            containerColor = if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE),
                            contentColor = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                        )
                    }
                    HyperStatusBadge(text = row.state.name, containerColor = bg, contentColor = fg)
                }
            }

            if (row.units.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.units.forEach { unit ->
                        UnitHealthRowItem(
                            unit = unit,
                            isDark = isDark,
                            onResetCircuit = { onRequestResetCircuit(unit.unitId) }
                        )
                    }
                }
            } else {
                if (row.circuitBroken) {
                    ActionCapsuleChip(
                        label = "重置熔断 · ${row.packageName}",
                        highlighted = true,
                        onClick = { onRequestResetCircuit(row.packageName) }
                    )
                }
                row.errors.forEach { err ->
                    Text(
                        text = "· $err",
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitHealthRowItem(
    unit: UnitHealthDetailView,
    isDark: Boolean,
    onResetCircuit: () -> Unit
) {
    val (uBg, uFg) = devHealthColors(unit.state, isDark)
    val ts = remember(unit.timestampMs) {
        if (unit.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(unit.timestampMs)) else "-"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = unit.unitId,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            HyperStatusBadge(text = unit.state.name, containerColor = uBg, contentColor = uFg)
        }
        Text(
            text = buildString {
                append("key=${unit.healthKey} · 更新 $ts")
                if (unit.initCostMs != null) append(" · init=${unit.initCostMs}ms")
                if (unit.slowCalls != null) append(" · slow=${unit.slowCalls}")
                if (unit.circuitBroken == true) append(" · circuitBroken=true")
            },
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        if (!unit.error.isNullOrBlank()) {
            Text(
                text = "error: ${unit.error}",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
            )
        }
        if (unit.circuitBroken == true) {
            ActionCapsuleChip(
                label = "一键重置熔断",
                highlighted = true,
                onClick = onResetCircuit
            )
        }
    }
}

@Composable
private fun ConfigPreviewAndSyncCard(
    redactedConfigJson: String,
    syncResults: List<HostConfigSyncItemView>,
    expanded: Boolean,
    isDark: Boolean,
    onToggleExpand: () -> Unit,
    onCopyConfig: () -> Unit,
    onForceResync: () -> Unit
) {
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "脱敏配置 JSON 预览",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (syncResults.isEmpty()) "点击展开只读配置快照" else "最近同步 ${syncResults.size} 项（成功 ${syncResults.count { it.success }}）",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Symbol(
                    symbol = if (expanded) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = redactedConfigJson.ifBlank { "暂无脱敏配置快照" },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    if (syncResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            syncResults.forEach { item ->
                                Text(
                                    text = "${if (item.success) "✓" else "✕"} [${item.storageType}] ${item.target}" +
                                        if (item.message.isNotBlank()) " · ${item.message}" else "",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (item.success) {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    } else {
                                        if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = "复制脱敏配置",
                    onClick = onCopyConfig,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "强制重推宿主配置",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = onForceResync,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CollapsibleTroubleshootCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                Symbol(
                    symbol = if (expanded) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun XiaoAiTraceItemView(trace: XiaoAiRouteTraceEntry) {
    val ts = remember(trace.timestampMs) {
        if (trace.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(trace.timestampMs)) else "--:--:--"
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "$ts [${trace.channel}] → ${trace.targetPackage}",
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface
        )
        Text(
            text = buildString {
                append(trace.trackSummary)
                if (trace.reason.isNotBlank()) append(" · ${trace.reason}")
            },
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

private fun matchesLevelFilter(entryLevel: String, selectedLevel: String): Boolean {
    if (selectedLevel == "ALL") return true
    return entryLevel.trim().startsWith(selectedLevel, ignoreCase = true)
}

private fun matchesTagFilter(entryTag: String, selectedTag: String): Boolean {
    if (selectedTag.isEmpty()) return true
    return entryTag.contains(selectedTag, ignoreCase = true)
}

private fun matchesLogQuery(entry: LogEntryView, normalizedQuery: String): Boolean {
    if (normalizedQuery.isEmpty()) return true
    return entry.tag.lowercase().contains(normalizedQuery) ||
        entry.level.lowercase().contains(normalizedQuery) ||
        entry.message.lowercase().contains(normalizedQuery)
}

private fun formatLogEntryLine(entry: LogEntryView): String {
    val ts = if (entry.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(entry.timestampMs)) else "--:--:--"
    return "$ts [${entry.level}] ${entry.tag}: ${entry.message}"
}

private fun formatAuditEntryLine(entry: AuditEntryView): String {
    val ts = if (entry.timestampMs > 0L) DEV_TIME_FORMAT.format(Instant.ofEpochMilli(entry.timestampMs)) else "--:--:--"
    val status = if (entry.allowed) "ALLOW" else "DENY"
    return "$ts [$status] ${entry.callerId} -> ${entry.action}(${entry.target}) ${entry.detail}".trim()
}

private fun levelColors(level: String, isDark: Boolean): Pair<Color, Color> = when (level.take(1).uppercase()) {
    "E", "F" -> if (isDark) Color(0xFF3F1D21) to Color(0xFFFF8A90) else Color(0xFFFDECEE) to Color(0xFFC62828)
    "W" -> if (isDark) Color(0xFF362814) to Color(0xFFF5B94C) else Color(0xFFFFF4E2) to Color(0xFFB45309)
    "I" -> if (isDark) Color(0xFF1D3D27) to Color(0xFF4ADE80) else Color(0xFFE6F4EA) to Color(0xFF1E7E34)
    else -> if (isDark) Color.White.copy(alpha = 0.10f) to Color.White.copy(alpha = 0.75f) else Color.Black.copy(alpha = 0.06f) to Color(0xFF4B5563)
}

private fun devHealthColors(state: HookHealthState, isDark: Boolean): Pair<Color, Color> = when (state) {
    HookHealthState.OK -> if (isDark) Color(0xFF1D3D27) to Color(0xFF4ADE80) else Color(0xFFE6F4EA) to Color(0xFF1E7E34)
    HookHealthState.PARTIAL -> if (isDark) Color(0xFF362814) to Color(0xFFF5B94C) else Color(0xFFFFF4E2) to Color(0xFFB45309)
    HookHealthState.FAILED -> if (isDark) Color(0xFF3F1D21) to Color(0xFFFF8A90) else Color(0xFFFDECEE) to Color(0xFFC62828)
    HookHealthState.UNKNOWN -> if (isDark) Color.White.copy(alpha = 0.10f) to Color.White.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.06f) to Color(0xFF6B7280)
}
