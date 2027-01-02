/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper IconDetailPage (https://github.com/HowieHChen/XiaomiHelper)
 */
package com.hyper.enhanced.ui.shell.sections.sysui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.R
import com.hyper.enhanced.ui.shell.settings.CompactIconActionButton
import com.hyper.enhanced.ui.shell.settings.HyperSlidingTabRow
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

private enum class SvgImportTarget { SINGLE, STACKED, WIFI }

private val DETAIL_TABS = listOf("移动网络", "WLAN", "实时网速", "电池")
private val SLOT_VISIBILITY_OPTIONS = listOf("默认", "全部显示", "仅状态栏", "仅控制中心", "隐藏")
private val BATTERY_STYLE_OPTIONS = listOf("默认", "仅图标", "数字在内", "顶部细线", "数字在外", "仅数字", "隐藏")
private val BATTERY_PERCENT_MARK_OPTIONS = listOf("默认", "数字风格", "隐藏百分号")
private val WIFI_STANDARD_OPTIONS = listOf("默认", "隐藏世代标", "仅 Wi-Fi 6 及以上", "自定义映射")
private val STACKED_SVG_STYLES = listOf(0 to "HyperOS 3", 1 to "iOS 26", 3 to "iOS 27", 2 to "自定义 SVG")
private val CUSTOM_WIFI_SVG_STYLES = listOf(0 to "HyperOS 3", 1 to "iOS 26", 3 to "iOS 27", 4 to "HyperOS 2", 2 to "自定义 SVG")
private val NET_SPEED_STYLE_OPTIONS = listOf(
    "系统默认",
    "双排显示（无箭头）",
    "双排显示（↑ / ↓）",
    "双排显示（实心 ▲ / ▼）",
    "双排显示（空心 △ / ▽）"
)
private val NET_SPEED_UNIT_OPTIONS = listOf("简短（K / M）", "带 B（KB / MB）", "完整（KB/s / MB/s）")
private val NET_SPEED_REFRESH_OPTIONS = listOf("系统默认（4 秒）", "1 秒", "2 秒", "3 秒", "4 秒", "5 秒", "6 秒")
private val DetailTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

@Composable
fun SystemUiIconDetailScreen(
    prefs: ModulePreferences,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onRestartSystemUi: () -> Unit,
    onShowFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var pendingSvgTarget by remember { mutableStateOf<SvgImportTarget?>(null) }

    val committedIcons = prefs.systemUiIcons
    val systemUiEnabled = prefs.globalEnabled && committedIcons.systemUiMasterEnabled

    // Local preview copy updates immediately during slider drags without spamming preference writes.
    var previewIcons by remember(committedIcons) { mutableStateOf(committedIcons) }
    var pendingClearSvgTarget by remember { mutableStateOf<SvgImportTarget?>(null) }

    fun commit(transform: (SystemUiIconsPrefs) -> SystemUiIconsPrefs) {
        val next = transform(committedIcons)
        previewIcons = next
        onUpdatePrefs(prefs.withSystemUiIcons(next))
    }

    fun previewOnly(transform: (SystemUiIconsPrefs) -> SystemUiIconsPrefs) {
        previewIcons = transform(previewIcons)
    }

    val svgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingSvgTarget
        pendingSvgTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult

        val rawText = readBoundedSvgText(context, uri, SystemUiIconsPrefs.MAX_CUSTOM_SVG_LENGTH)
        if (rawText == null) {
            onShowFeedback("读取失败：文件为空、无权限或超过 64 KB 上限", true)
            return@rememberLauncherForActivityResult
        }

        when (target) {
            SvgImportTarget.SINGLE -> {
                if (!SysUiSvgPreviewRenderer.validateSingleSignalSvg(rawText)) {
                    onShowFeedback("SVG 格式不符合要求：缺少 signal_1..4 图层 ID 或无法解析", true)
                } else {
                    commit { it.copy(stackedSvgSingleCustom = rawText, stackedSvgSingleStyle = 2) }
                    haptics.confirm()
                    onShowFeedback("已导入单卡自定义 SVG，重启 SystemUI 生效", false)
                }
            }
            SvgImportTarget.STACKED -> {
                if (!SysUiSvgPreviewRenderer.validateStackedSignalSvg(rawText)) {
                    onShowFeedback("SVG 格式不符合要求：缺少 signal_1_1..signal_2_4 图层 ID 或无法解析", true)
                } else {
                    commit { it.copy(stackedSvgStackedCustom = rawText, stackedSvgStackedStyle = 2) }
                    haptics.confirm()
                    onShowFeedback("已导入双排自定义 SVG，重启 SystemUI 生效", false)
                }
            }
            SvgImportTarget.WIFI -> {
                if (SysUiSvgPreviewRenderer.validateWifiSignalSvg(rawText) == null) {
                    onShowFeedback("SVG 格式不符合要求：需包含连续的 wifi_1..wifi_N（1~4）图层 ID", true)
                } else {
                    commit { it.copy(customWifiSvgCustom = rawText, customWifiSvgStyle = 2) }
                    haptics.confirm()
                    onShowFeedback("已导入 Wi-Fi 自定义 SVG，重启 SystemUI 生效", false)
                }
            }
        }
    }

    fun launchSvgImport(target: SvgImportTarget) {
        pendingSvgTarget = target
        svgPickerLauncher.launch(arrayOf("image/svg+xml", "text/xml", "application/xml", "*/*"))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "状态栏图标详细设置",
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
                        IconButton(onClick = { showRestartDialog = true }) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "重启 SystemUI",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
            ) {
                // Sticky dual-state live status bar preview + tab row
                SystemUiLivePreviewCard(
                    icons = previewIcons,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                HyperSlidingTabRow(
                    tabs = DETAIL_TABS,
                    selectedIndex = selectedTab,
                    onSelect = { index -> selectedTab = index },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = selectedTab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(animationSpec = HyperMotion.SpatialSpring) { width ->
                            direction * (width / 8)
                        } + fadeIn(animationSpec = HyperMotion.EffectSpring)) togetherWith
                            (slideOutHorizontally(animationSpec = HyperMotion.SpatialSpring) { width ->
                                -direction * (width / 8)
                            } + fadeOut(animationSpec = HyperMotion.EffectSpring)) using
                            SizeTransform(clip = false)
                    },
                    label = "sysUiIconDetailTabTransition"
                ) { tab ->
                    val tabListState = rememberLazyListState()
                    LazyColumn(
                        state = tabListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = paddingValues.calculateBottomPadding() + 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (tab) {
                            0 -> mobileTabContent(
                                icons = previewIcons,
                                enabled = systemUiEnabled,
                                onImportSvg = ::launchSvgImport,
                                onRequestClearSvg = { pendingClearSvgTarget = it },
                                onPreview = ::previewOnly,
                                onCommit = ::commit
                            )
                            1 -> wlanTabContent(
                                icons = previewIcons,
                                enabled = systemUiEnabled,
                                onImportSvg = ::launchSvgImport,
                                onRequestClearSvg = { pendingClearSvgTarget = it },
                                onPreview = ::previewOnly,
                                onCommit = ::commit
                            )
                            2 -> netSpeedTabContent(
                                icons = previewIcons,
                                enabled = systemUiEnabled,
                                onPreview = ::previewOnly,
                                onCommit = ::commit
                            )
                            else -> batteryTabContent(
                                icons = previewIcons,
                                enabled = systemUiEnabled,
                                onPreview = ::previewOnly,
                                onCommit = ::commit
                            )
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = showRestartDialog,
            title = "确认重启系统界面？",
            summary = "将重启 SystemUI 进程以应用状态栏图标变更，屏幕会短暂闪烁并在数秒内自动恢复。",
            onDismissRequest = { showRestartDialog = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showRestartDialog = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认重启",
                    colors = hyperWarningTonalTextButtonColors(),
                    onClick = {
                        showRestartDialog = false
                        haptics.confirm()
                        onRestartSystemUi()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val clearTarget = pendingClearSvgTarget
        val clearLabel = when (clearTarget) {
            SvgImportTarget.SINGLE -> "单卡"
            SvgImportTarget.STACKED -> "双排"
            SvgImportTarget.WIFI -> "Wi-Fi"
            null -> ""
        }
        OverlayDialog(
            show = clearTarget != null,
            title = "清除${clearLabel}自定义 SVG？",
            summary = "将清除已导入的${clearLabel}自定义 SVG 内容，并切换回默认样式。",
            onDismissRequest = { pendingClearSvgTarget = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingClearSvgTarget = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认清除",
                    colors = hyperWarningTonalTextButtonColors(),
                    onClick = {
                        val target = pendingClearSvgTarget
                        pendingClearSvgTarget = null
                        when (target) {
                            SvgImportTarget.SINGLE -> commit {
                                it.copy(
                                    stackedSvgSingleCustom = "",
                                    stackedSvgSingleStyle = if (it.stackedSvgSingleStyle == 2) 0 else it.stackedSvgSingleStyle
                                )
                            }
                            SvgImportTarget.STACKED -> commit {
                                it.copy(
                                    stackedSvgStackedCustom = "",
                                    stackedSvgStackedStyle = if (it.stackedSvgStackedStyle == 2) 0 else it.stackedSvgStackedStyle
                                )
                            }
                            SvgImportTarget.WIFI -> commit {
                                it.copy(
                                    customWifiSvgCustom = "",
                                    customWifiSvgStyle = if (it.customWifiSvgStyle == 2) 0 else it.customWifiSvgStyle
                                )
                            }
                            null -> Unit
                        }
                        if (target != null) {
                            haptics.confirm()
                            onShowFeedback("已清除${clearLabel}自定义 SVG", false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.mobileTabContent(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onImportSvg: (SvgImportTarget) -> Unit,
    onRequestClearSvg: (SvgImportTarget) -> Unit,
    onPreview: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit,
    onCommit: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    item(key = "mobile_master_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_stat_sys_stacked_icon),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .size(26.dp)
                )
                HyperSwitchPreference(
                    title = "双排信号图标美化",
                    summary = "使用内置矢量样式替换单卡与双卡堆叠信号格，并实时联动上方状态栏预览",
                    checked = icons.stackedMobileEnabled,
                    enabled = enabled,
                    insideMargin = PaddingValues(start = 10.dp, top = 16.dp, end = 24.dp, bottom = 16.dp),
                    onCheckedChange = { v -> onCommit { it.copy(stackedMobileEnabled = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (!icons.stackedMobileEnabled) {
        item(key = "native_mobile_title") {
            SmallTitle(text = "原生移动网络图标细节", insideMargin = DetailTitleMargin)
        }
        item(key = "native_mobile_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                HyperSwitchPreference("自动隐藏无服务 SIM", checked = icons.hideSimAuto, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideSimAuto = v) } })
                HyperSwitchPreference("隐藏 SIM 1 信号", checked = icons.hideSimOne, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideSimOne = v) } })
                HyperSwitchPreference("隐藏 SIM 2 信号", checked = icons.hideSimTwo, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideSimTwo = v) } })
                HyperSwitchPreference("隐藏移动网络活动箭头", checked = icons.hideCellularActivity, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularActivity = v) } })
                HyperSwitchPreference("隐藏网络类型角标", checked = icons.hideCellularType, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularType = v) } })
                HyperSwitchPreference("隐藏 VoWiFi 图标", checked = icons.hideCellularVoWifi, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularVoWifi = v) } })
                HyperSwitchPreference("隐藏 VoLTE 图标", checked = icons.hideCellularVolte, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularVolte = v) } })
                HyperSwitchPreference("无服务时隐藏 VoLTE", checked = icons.hideCellularVolteNoService, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularVolteNoService = v) } })
                HyperSwitchPreference("隐藏 HD 高清通话图标", checked = icons.hideCellularSpeechHd, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularSpeechHd = v) } })
                HyperSwitchPreference("隐藏全局漫游图标", checked = icons.hideCellularRoamGlobal, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularRoamGlobal = v) } })
                HyperSwitchPreference("隐藏大漫游标", checked = icons.hideCellularLargeRoam, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularLargeRoam = v) } })
                HyperSwitchPreference("隐藏小漫游标", checked = icons.hideCellularSmallRoam, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideCellularSmallRoam = v) } })
            }
        }
    } else {
        item(key = "stacked_style_title") {
            SmallTitle(text = "信号样式与几何", insideMargin = DetailTitleMargin)
        }
        item(key = "stacked_style_card") {
            val singleIdx = STACKED_SVG_STYLES.indexOfFirst { it.first == icons.stackedSvgSingleStyle }.coerceAtLeast(0)
            val dualIdx = STACKED_SVG_STYLES.indexOfFirst { it.first == icons.stackedSvgStackedStyle }.coerceAtLeast(0)
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                OverlayDropdownPreference(
                    title = "单卡信号样式",
                    items = STACKED_SVG_STYLES.map { it.second },
                    selectedIndex = singleIdx,
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = STACKED_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        onCommit { it.copy(stackedSvgSingleStyle = style) }
                    }
                )
                OverlayDropdownPreference(
                    title = "双排信号样式",
                    items = STACKED_SVG_STYLES.map { it.second },
                    selectedIndex = dualIdx,
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = STACKED_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        onCommit { it.copy(stackedSvgStackedStyle = style) }
                    }
                )
                if (icons.stackedSvgSingleStyle == 2 || icons.stackedSvgSingleCustom.isNotBlank()) {
                    ArrowPreference(
                        title = "导入单卡自定义 .svg 文件",
                        summary = svgSummary(icons.stackedSvgSingleCustom, "需包含 signal_1..signal_4 图层"),
                        enabled = enabled,
                        endActions = {
                            if (icons.stackedSvgSingleCustom.isNotBlank()) {
                                CompactIconActionButton(
                                    symbol = MiuixIcons.Symbol.Delete,
                                    contentDescription = "清除单卡自定义 SVG",
                                    isDestructive = true,
                                    enabled = enabled,
                                    onClick = { onRequestClearSvg(SvgImportTarget.SINGLE) }
                                )
                            }
                        },
                        onClick = { onImportSvg(SvgImportTarget.SINGLE) }
                    )
                }
                if (icons.stackedSvgStackedStyle == 2 || icons.stackedSvgStackedCustom.isNotBlank()) {
                    ArrowPreference(
                        title = "导入双排自定义 .svg 文件",
                        summary = svgSummary(icons.stackedSvgStackedCustom, "需包含 signal_1_1..signal_2_4 图层"),
                        enabled = enabled,
                        endActions = {
                            if (icons.stackedSvgStackedCustom.isNotBlank()) {
                                CompactIconActionButton(
                                    symbol = MiuixIcons.Symbol.Delete,
                                    contentDescription = "清除双排自定义 SVG",
                                    isDestructive = true,
                                    enabled = enabled,
                                    onClick = { onRequestClearSvg(SvgImportTarget.STACKED) }
                                )
                            }
                        },
                        onClick = { onImportSvg(SvgImportTarget.STACKED) }
                    )
                }
                LiveFloatSliderRow(
                    title = "信号图标缩放比例",
                    value = icons.stackedScale,
                    defaultValue = 1.0f,
                    valueRange = 0.6f..1.4f,
                    unit = "×",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedScale = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedScale = v) } }
                )
                LiveWidthSliderRow(
                    title = "单卡信号宽度",
                    value = icons.singleSignalWidthDp,
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(singleSignalWidthDp = v) } },
                    onCommit = { v -> onCommit { it.copy(singleSignalWidthDp = v) } }
                )
                LiveWidthSliderRow(
                    title = "双排信号宽度",
                    value = icons.stackedSignalWidthDp,
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedSignalWidthDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedSignalWidthDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "信号前景不透明度",
                    value = icons.stackedAlphaFg,
                    defaultValue = 1.0f,
                    valueRange = 0.2f..1.0f,
                    unit = "",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedAlphaFg = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedAlphaFg = v) } }
                )
                LiveFloatSliderRow(
                    title = "信号底格不透明度",
                    value = icons.stackedAlphaBg,
                    defaultValue = 0.4f,
                    valueRange = 0.1f..1.0f,
                    unit = "",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedAlphaBg = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedAlphaBg = v) } }
                )
                LiveFloatSliderRow(
                    title = "无信号不透明度",
                    value = icons.stackedAlphaError,
                    defaultValue = 0.2f,
                    valueRange = 0.05f..1.0f,
                    unit = "",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedAlphaError = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedAlphaError = v) } }
                )
                LiveFloatSliderRow(
                    title = "信号左侧边距",
                    value = icons.stackedPaddingStartDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedPaddingStartDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedPaddingStartDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "信号右侧边距",
                    value = icons.stackedPaddingEndDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedPaddingEndDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedPaddingEndDp = v) } }
                )
            }
        }

        item(key = "stacked_large_type_title") {
            SmallTitle(text = "大网络类型标", insideMargin = DetailTitleMargin)
        }
        item(key = "stacked_large_type_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                HyperSwitchPreference(
                    title = "断网时隐藏大网络类型标",
                    checked = icons.stackedLargeTypeHideDisconnect,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(stackedLargeTypeHideDisconnect = v) } }
                )
                HyperSwitchPreference(
                    title = "连接 Wi-Fi 时隐藏大网络类型标",
                    checked = icons.stackedLargeTypeHideWifi,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(stackedLargeTypeHideWifi = v) } }
                )
                LiveFloatSliderRow(
                    title = "大网标字号",
                    value = icons.stackedLargeTypeSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_LARGE_TYPE_SIZE_DP,
                    valueRange = 8f..20f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedLargeTypeSizeDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedLargeTypeSizeDp = v) } }
                )
                LiveWidthSliderRow(
                    title = "大网标固定宽度",
                    value = icons.stackedLargeTypeWidthDp,
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedLargeTypeWidthDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedLargeTypeWidthDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "大网标左侧边距",
                    value = icons.stackedLargeTypePaddingStartDp,
                    defaultValue = 2f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedLargeTypePaddingStartDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedLargeTypePaddingStartDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "大网标右侧边距",
                    value = icons.stackedLargeTypePaddingEndDp,
                    defaultValue = 2f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedLargeTypePaddingEndDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedLargeTypePaddingEndDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "大网标垂直偏移",
                    value = icons.stackedLargeTypeVOffsetDp,
                    defaultValue = 0f,
                    valueRange = -8f..8f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedLargeTypeVOffsetDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedLargeTypeVOffsetDp = v) } }
                )
            }
        }

        item(key = "stacked_small_type_title") {
            SmallTitle(text = "小网络类型角标", insideMargin = DetailTitleMargin)
        }
        item(key = "stacked_small_type_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                HyperSwitchPreference(
                    title = "双排信号显示小类型角标",
                    checked = icons.stackedSmallTypeShowOnStacked,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(stackedSmallTypeShowOnStacked = v) } }
                )
                HyperSwitchPreference(
                    title = "单卡信号显示小类型角标",
                    checked = icons.stackedSmallTypeShowOnSingle,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(stackedSmallTypeShowOnSingle = v) } }
                )
                HyperSwitchPreference(
                    title = "显示漫游小角标",
                    checked = icons.stackedSmallTypeShowRoaming,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(stackedSmallTypeShowRoaming = v) } }
                )
                LiveFloatSliderRow(
                    title = "小角标字号",
                    value = icons.stackedSmallTypeSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_SMALL_TYPE_SIZE_DP,
                    valueRange = 4f..12f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(stackedSmallTypeSizeDp = v) } },
                    onCommit = { v -> onCommit { it.copy(stackedSmallTypeSizeDp = v) } }
                )
            }
        }

        item(key = "stacked_slot_title") {
            SmallTitle(text = "自定义信号槽位显隐", insideMargin = DetailTitleMargin)
        }
        item(key = "stacked_slot_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                OverlayDropdownPreference(
                    title = "双排信号图标槽位",
                    items = SLOT_VISIBILITY_OPTIONS,
                    selectedIndex = icons.stackedMobileIconSlot.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(stackedMobileIconSlot = idx) } }
                )
                OverlayDropdownPreference(
                    title = "双排大网标槽位",
                    items = SLOT_VISIBILITY_OPTIONS,
                    selectedIndex = icons.stackedMobileTypeSlot.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(stackedMobileTypeSlot = idx) } }
                )
                OverlayDropdownPreference(
                    title = "单卡 SIM 1 槽位",
                    items = SLOT_VISIBILITY_OPTIONS,
                    selectedIndex = icons.singleMobileSim1Slot.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(singleMobileSim1Slot = idx) } }
                )
                OverlayDropdownPreference(
                    title = "单卡 SIM 2 槽位",
                    items = SLOT_VISIBILITY_OPTIONS,
                    selectedIndex = icons.singleMobileSim2Slot.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(singleMobileSim2Slot = idx) } }
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.wlanTabContent(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onImportSvg: (SvgImportTarget) -> Unit,
    onRequestClearSvg: (SvgImportTarget) -> Unit,
    onPreview: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit,
    onCommit: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    item(key = "wlan_master_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_stat_sys_wifi),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .size(26.dp)
                )
                HyperSwitchPreference(
                    title = "自定义 Wi-Fi 信号图标美化",
                    summary = "使用内置矢量样式替换状态栏 Wi-Fi 信号图标并实时联动预览",
                    checked = icons.customWifiEnabled,
                    enabled = enabled,
                    insideMargin = PaddingValues(start = 10.dp, top = 16.dp, end = 24.dp, bottom = 16.dp),
                    onCheckedChange = { v -> onCommit { it.copy(customWifiEnabled = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (!icons.customWifiEnabled) {
        item(key = "native_wlan_title") {
            SmallTitle(text = "原生 Wi-Fi 图标细节", insideMargin = DetailTitleMargin)
        }
        item(key = "native_wlan_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                HyperSwitchPreference("隐藏 Wi-Fi 活动箭头", checked = icons.hideWifiActivity, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideWifiActivity = v) } })
                HyperSwitchPreference("Wi-Fi 活动箭头右置", checked = icons.wifiActivityRight, enabled = enabled && !icons.hideWifiActivity, onCheckedChange = { v -> onCommit { it.copy(wifiActivityRight = v) } })
                HyperSwitchPreference("隐藏不可用 Wi-Fi 叉号", checked = icons.hideWifiUnavailable, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(hideWifiUnavailable = v) } })
                OverlayDropdownPreference(
                    title = "Wi-Fi 世代角标模式",
                    items = WIFI_STANDARD_OPTIONS,
                    selectedIndex = icons.wifiStandardMode.coerceIn(0, WIFI_STANDARD_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(wifiStandardMode = idx) } }
                )
                HyperSwitchPreference("自定义 Wi-Fi 水平边距", checked = icons.wifiCustomPadding, enabled = enabled, onCheckedChange = { v -> onCommit { it.copy(wifiCustomPadding = v) } })
                if (icons.wifiCustomPadding) {
                    LiveFloatSliderRow(
                        title = "Wi-Fi 左侧边距",
                        value = icons.wifiPaddingStartDp,
                        defaultValue = 0f,
                        valueRange = 0f..16f,
                        unit = "dp",
                        enabled = enabled,
                        onPreview = { v -> onPreview { it.copy(wifiPaddingStartDp = v) } },
                        onCommit = { v -> onCommit { it.copy(wifiPaddingStartDp = v) } }
                    )
                    LiveFloatSliderRow(
                        title = "Wi-Fi 右侧边距",
                        value = icons.wifiPaddingEndDp,
                        defaultValue = 0f,
                        valueRange = 0f..16f,
                        unit = "dp",
                        enabled = enabled,
                        onPreview = { v -> onPreview { it.copy(wifiPaddingEndDp = v) } },
                        onCommit = { v -> onCommit { it.copy(wifiPaddingEndDp = v) } }
                    )
                }
            }
        }
    } else {
        item(key = "custom_wlan_title") {
            SmallTitle(text = "自定义 Wi-Fi 样式与几何", insideMargin = DetailTitleMargin)
        }
        item(key = "custom_wlan_card") {
            val styleIdx = CUSTOM_WIFI_SVG_STYLES.indexOfFirst { it.first == icons.customWifiSvgStyle }.coerceAtLeast(0)
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                OverlayDropdownPreference(
                    title = "Wi-Fi 图标样式",
                    items = CUSTOM_WIFI_SVG_STYLES.map { it.second },
                    selectedIndex = styleIdx,
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = CUSTOM_WIFI_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        onCommit { it.copy(customWifiSvgStyle = style) }
                    }
                )
                if (icons.customWifiSvgStyle == 2 || icons.customWifiSvgCustom.isNotBlank()) {
                    ArrowPreference(
                        title = "导入 Wi-Fi 自定义 .svg 文件",
                        summary = svgSummary(icons.customWifiSvgCustom, "需包含 wifi_1..wifi_N（1~4）图层"),
                        enabled = enabled,
                        endActions = {
                            if (icons.customWifiSvgCustom.isNotBlank()) {
                                CompactIconActionButton(
                                    symbol = MiuixIcons.Symbol.Delete,
                                    contentDescription = "清除 Wi-Fi 自定义 SVG",
                                    isDestructive = true,
                                    enabled = enabled,
                                    onClick = { onRequestClearSvg(SvgImportTarget.WIFI) }
                                )
                            }
                        },
                        onClick = { onImportSvg(SvgImportTarget.WIFI) }
                    )
                }
                LiveFloatSliderRow(
                    title = "Wi-Fi 图标缩放比例",
                    value = icons.customWifiScale,
                    defaultValue = 1.0f,
                    valueRange = 0.6f..1.4f,
                    unit = "×",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiScale = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiScale = v) } }
                )
                LiveWidthSliderRow(
                    title = "Wi-Fi 图标宽度",
                    value = icons.customWifiWidthDp,
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiWidthDp = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiWidthDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "Wi-Fi 前景不透明度",
                    value = icons.customWifiAlphaFg,
                    defaultValue = 1.0f,
                    valueRange = 0.2f..1.0f,
                    unit = "",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiAlphaFg = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiAlphaFg = v) } }
                )
                LiveFloatSliderRow(
                    title = "Wi-Fi 底格不透明度",
                    value = icons.customWifiAlphaBg,
                    defaultValue = 0.4f,
                    valueRange = 0.1f..1.0f,
                    unit = "",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiAlphaBg = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiAlphaBg = v) } }
                )
                LiveFloatSliderRow(
                    title = "Wi-Fi 左侧边距",
                    value = icons.customWifiPaddingStartDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiPaddingStartDp = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiPaddingStartDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "Wi-Fi 右侧边距",
                    value = icons.customWifiPaddingEndDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(customWifiPaddingEndDp = v) } },
                    onCommit = { v -> onCommit { it.copy(customWifiPaddingEndDp = v) } }
                )
                OverlayDropdownPreference(
                    title = "自定义 Wi-Fi 槽位显隐",
                    items = SLOT_VISIBILITY_OPTIONS,
                    selectedIndex = icons.customWifiIconSlot.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(customWifiIconSlot = idx) } }
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.netSpeedTabContent(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onPreview: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit,
    onCommit: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    item(key = "net_speed_style_title") {
        SmallTitle(text = "实时网速样式与采样", insideMargin = DetailTitleMargin)
    }
    item(key = "net_speed_style_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            OverlayDropdownPreference(
                title = "网速显示样式",
                items = NET_SPEED_STYLE_OPTIONS,
                selectedIndex = icons.netSpeedMode.coerceIn(0, NET_SPEED_STYLE_OPTIONS.lastIndex),
                enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> onCommit { it.copy(netSpeedMode = idx) } }
            )
            if (icons.netSpeedMode in 1..4) {
                OverlayDropdownPreference(
                    title = "双排单位格式",
                    items = NET_SPEED_UNIT_OPTIONS,
                    selectedIndex = icons.netSpeedUnitMode.coerceIn(0, NET_SPEED_UNIT_OPTIONS.lastIndex),
                    enabled = enabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx -> onCommit { it.copy(netSpeedUnitMode = idx) } }
                )
            }
            OverlayDropdownPreference(
                title = "刷新间隔",
                items = NET_SPEED_REFRESH_OPTIONS,
                selectedIndex = icons.netSpeedRefreshSeconds.coerceIn(0, NET_SPEED_REFRESH_OPTIONS.lastIndex),
                enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> onCommit { it.copy(netSpeedRefreshSeconds = idx) } }
            )
            LiveFloatSliderRow(
                title = "网速缩放比例",
                value = icons.netSpeedScale,
                defaultValue = 1.0f,
                valueRange = 0.5f..1.5f,
                unit = "×",
                enabled = enabled,
                onPreview = { v -> onPreview { it.copy(netSpeedScale = v) } },
                onCommit = { v -> onCommit { it.copy(netSpeedScale = v) } }
            )
        }
    }

    item(key = "net_speed_font_title") {
        SmallTitle(text = "字重调节", insideMargin = DetailTitleMargin)
    }
    item(key = "net_speed_font_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            if (icons.netSpeedMode == 0) {
                HyperSwitchPreference(
                    title = "自定义数字字重",
                    checked = icons.netSpeedCustomNumberWeight,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(netSpeedCustomNumberWeight = v) } }
                )
                if (icons.netSpeedCustomNumberWeight) {
                    LiveIntSliderRow(
                        title = "数字字重",
                        value = icons.netSpeedNumberWeight,
                        defaultValue = SystemUiIconsPrefs.DEFAULT_NET_SPEED_FONT_WEIGHT,
                        valueRange = 1..1000,
                        enabled = enabled,
                        onPreview = { v -> onPreview { it.copy(netSpeedNumberWeight = v) } },
                        onCommit = { v -> onCommit { it.copy(netSpeedNumberWeight = v) } }
                    )
                }
                HyperSwitchPreference(
                    title = "自定义单位字重",
                    checked = icons.netSpeedCustomUnitWeight,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(netSpeedCustomUnitWeight = v) } }
                )
                if (icons.netSpeedCustomUnitWeight) {
                    LiveIntSliderRow(
                        title = "单位字重",
                        value = icons.netSpeedUnitWeight,
                        defaultValue = SystemUiIconsPrefs.DEFAULT_NET_SPEED_FONT_WEIGHT,
                        valueRange = 1..1000,
                        enabled = enabled,
                        onPreview = { v -> onPreview { it.copy(netSpeedUnitWeight = v) } },
                        onCommit = { v -> onCommit { it.copy(netSpeedUnitWeight = v) } }
                    )
                }
            } else {
                HyperSwitchPreference(
                    title = "自定义双排网速字重",
                    checked = icons.netSpeedCustomSeparateWeight,
                    enabled = enabled,
                    onCheckedChange = { v -> onCommit { it.copy(netSpeedCustomSeparateWeight = v) } }
                )
                if (icons.netSpeedCustomSeparateWeight) {
                    LiveIntSliderRow(
                        title = "双排网速字重",
                        value = icons.netSpeedSeparateWeight,
                        defaultValue = SystemUiIconsPrefs.DEFAULT_NET_SPEED_FONT_WEIGHT,
                        valueRange = 1..1000,
                        enabled = enabled,
                        onPreview = { v -> onPreview { it.copy(netSpeedSeparateWeight = v) } },
                        onCommit = { v -> onCommit { it.copy(netSpeedSeparateWeight = v) } }
                    )
                }
            }
        }
    }
}

private fun svgSummary(customSvg: String, requirement: String): String =
    if (customSvg.isBlank()) "未导入 · $requirement（上限 64 KB）"
    else "已导入（${customSvg.toByteArray(Charsets.UTF_8).size} 字节），点击重新选择"

private fun readBoundedSvgText(
    context: android.content.Context,
    uri: android.net.Uri,
    maxChars: Int
): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val maxBytes = maxChars * 4
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        val text = out.toString(Charsets.UTF_8.name())
        if (text.isBlank() || text.length > maxChars) null else text
    }
}.getOrNull()

@Composable
private fun LiveIntSliderRow(
    title: String,
    value: Int,
    defaultValue: Int,
    valueRange: IntRange,
    enabled: Boolean,
    onPreview: (Int) -> Unit,
    onCommit: (Int) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val clamped = value.coerceIn(valueRange.first, valueRange.last)
    val titleColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val valueColor = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantSummary else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MiuixTheme.textStyles.headline2, color = titleColor, modifier = Modifier.weight(1f))
            val isModified = clamped != defaultValue
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled && isModified) {
                        haptics.tick()
                        onCommit(defaultValue)
                    }
                    .semantics(mergeDescendants = true) {
                        if (isModified) {
                            role = Role.Button
                            contentDescription = "当前 $clamped，点击重置为默认值 $defaultValue"
                        } else {
                            contentDescription = "当前 $clamped（默认值）"
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = clamped.toString(),
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                )
                if (isModified) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = null,
                        tint = valueColor.copy(alpha = valueColor.alpha * 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Slider(
            value = clamped.toFloat(),
            onValueChange = { raw ->
                onPreview(raw.roundToInt().coerceIn(valueRange.first, valueRange.last))
            },
            valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
            enabled = enabled,
            onValueChangeFinished = { onCommit(clamped) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = clamped.toString()
                }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.batteryTabContent(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onPreview: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit,
    onCommit: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    item(key = "battery_style_title") {
        SmallTitle(text = "电池指示器样式", insideMargin = DetailTitleMargin)
    }
    item(key = "battery_style_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            OverlayDropdownPreference(
                title = "状态栏电池样式",
                items = BATTERY_STYLE_OPTIONS,
                selectedIndex = icons.batteryStyleBar.coerceIn(0, BATTERY_STYLE_OPTIONS.lastIndex),
                enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> onCommit { it.copy(batteryStyleBar = idx) } }
            )
            OverlayDropdownPreference(
                title = "控制中心电池样式",
                items = BATTERY_STYLE_OPTIONS,
                selectedIndex = icons.batteryStyleCc.coerceIn(0, BATTERY_STYLE_OPTIONS.lastIndex),
                enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> onCommit { it.copy(batteryStyleCc = idx) } }
            )
            HyperSwitchPreference(
                title = "隐藏外部充电图标",
                summary = "充电时隐藏电池图标旁额外的闪电指示",
                checked = icons.batteryHideChargeOut,
                enabled = enabled,
                onCheckedChange = { v -> onCommit { it.copy(batteryHideChargeOut = v) } }
            )
            OverlayDropdownPreference(
                title = "百分号显示样式",
                items = BATTERY_PERCENT_MARK_OPTIONS,
                selectedIndex = icons.batteryPercentMarkStyle.coerceIn(0, BATTERY_PERCENT_MARK_OPTIONS.lastIndex),
                enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> onCommit { it.copy(batteryPercentMarkStyle = idx) } }
            )
        }
    }

    item(key = "battery_size_title") {
        SmallTitle(text = "边距与字号调节", insideMargin = DetailTitleMargin)
    }
    item(key = "battery_size_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "自定义电池水平边距",
                checked = icons.batteryCustomPadding,
                enabled = enabled,
                onCheckedChange = { v -> onCommit { it.copy(batteryCustomPadding = v) } }
            )
            if (icons.batteryCustomPadding) {
                LiveFloatSliderRow(
                    title = "电池左侧边距",
                    value = icons.batteryPaddingStartDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(batteryPaddingStartDp = v) } },
                    onCommit = { v -> onCommit { it.copy(batteryPaddingStartDp = v) } }
                )
                LiveFloatSliderRow(
                    title = "电池右侧边距",
                    value = icons.batteryPaddingEndDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(batteryPaddingEndDp = v) } },
                    onCommit = { v -> onCommit { it.copy(batteryPaddingEndDp = v) } }
                )
            }
            HyperSwitchPreference(
                title = "自定义内嵌百分比字号",
                checked = icons.batteryCustomPercentInSize,
                enabled = enabled,
                onCheckedChange = { v -> onCommit { it.copy(batteryCustomPercentInSize = v) } }
            )
            if (icons.batteryCustomPercentInSize) {
                LiveFloatSliderRow(
                    title = "内嵌百分比字号",
                    value = icons.batteryPercentInSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_IN_SIZE_DP,
                    valueRange = 6f..16f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(batteryPercentInSizeDp = v) } },
                    onCommit = { v -> onCommit { it.copy(batteryPercentInSizeDp = v) } }
                )
            }
            HyperSwitchPreference(
                title = "自定义外置百分比字号",
                checked = icons.batteryCustomPercentOutSize,
                enabled = enabled,
                onCheckedChange = { v -> onCommit { it.copy(batteryCustomPercentOutSize = v) } }
            )
            if (icons.batteryCustomPercentOutSize) {
                LiveFloatSliderRow(
                    title = "外置百分比字号",
                    value = icons.batteryPercentOutSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP,
                    valueRange = 8f..20f,
                    unit = "dp",
                    enabled = enabled,
                    onPreview = { v -> onPreview { it.copy(batteryPercentOutSizeDp = v) } },
                    onCommit = { v -> onCommit { it.copy(batteryPercentOutSizeDp = v) } }
                )
            }
        }
    }
}

@Composable
private fun LiveFloatSliderRow(
    title: String,
    value: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unit: String,
    enabled: Boolean,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val titleColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val valueColor = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantSummary else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MiuixTheme.textStyles.headline2, color = titleColor, modifier = Modifier.weight(1f))
            val isModified = kotlin.math.abs(clamped - defaultValue) > 0.05f
            val valueText = String.format(Locale.US, "%.1f%s", clamped, if (unit.isNotEmpty()) " $unit" else "")
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled && isModified) {
                        haptics.tick()
                        onCommit(defaultValue)
                    }
                    .semantics(mergeDescendants = true) {
                        if (isModified) {
                            role = Role.Button
                            contentDescription = "当前 $valueText，点击重置为默认值"
                        } else {
                            contentDescription = "当前 $valueText（默认值）"
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = valueText,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                )
                if (isModified) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = null,
                        tint = valueColor.copy(alpha = valueColor.alpha * 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        val sliderStateText = String.format(Locale.US, "%.1f%s", clamped, if (unit.isNotEmpty()) " $unit" else "")
        Slider(
            value = clamped,
            onValueChange = { raw ->
                val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(valueRange.start, valueRange.endInclusive)
                onPreview(snapped)
            },
            valueRange = valueRange,
            enabled = enabled,
            onValueChangeFinished = { onCommit(clamped) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = sliderStateText
                }
        )
    }
}

@Composable
private fun LiveWidthSliderRow(
    title: String,
    value: Float,
    enabled: Boolean,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val sliderVal = if (value < 0f) 0f else value.coerceIn(8f, 40f)
    val titleColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val valueColor = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantSummary else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MiuixTheme.textStyles.headline2, color = titleColor)
                Text(text = "最左端恢复自适应宽度", style = MiuixTheme.textStyles.footnote1, color = valueColor)
            }
            val isModified = sliderVal >= 8f
            val valueText = if (!isModified) "自动" else String.format(Locale.US, "%.1f dp", sliderVal)
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled && isModified) {
                        haptics.tick()
                        onCommit(-1.0f)
                    }
                    .semantics(mergeDescendants = true) {
                        if (isModified) {
                            role = Role.Button
                            contentDescription = "当前 $valueText，点击恢复自动宽度"
                        } else {
                            contentDescription = "当前自动宽度（默认值）"
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = valueText,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                )
                if (isModified) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = null,
                        tint = valueColor.copy(alpha = valueColor.alpha * 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        val widthStateText = if (sliderVal < 8f) "自动" else String.format(Locale.US, "%.1f dp", sliderVal)
        Slider(
            value = sliderVal,
            onValueChange = { raw ->
                val target = if (raw < 8f) -1.0f else ((raw * 2f).roundToInt() / 2f).coerceIn(8f, 40f)
                onPreview(target)
            },
            valueRange = 0f..40f,
            enabled = enabled,
            onValueChangeFinished = {
                val target = if (sliderVal < 8f) -1.0f else sliderVal
                onCommit(target)
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = widthStateText
                }
        )
    }
}
