package com.hyper.enhanced.ui.shell.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

private val SysUiTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)
private val SLOT_VISIBILITY_OPTIONS = listOf("默认", "全部显示", "仅状态栏", "仅控制中心", "隐藏")
private val PRIVACY_PROMPT_OPTIONS = listOf("默认", "仅图标", "隐藏")
private val ICON_POSITION_OPTIONS = listOf("默认", "Wi-Fi 与信号互换", "自定义顺序")
private val COMPOUND_MODE_OPTIONS = listOf("关闭", "全部显示", "仅状态栏", "仅控制中心")
private val LEFT_CONTAINER_OPTIONS = listOf("关闭", "仅解锁状态栏", "解锁与锁屏均生效")
private val BATTERY_STYLE_OPTIONS = listOf("默认", "仅图标", "数字在内", "顶部细线", "数字在外", "仅数字", "隐藏")
private val BATTERY_PERCENT_MARK_OPTIONS = listOf("默认", "数字风格", "隐藏百分号")
private val WIFI_STANDARD_OPTIONS = listOf("默认", "隐藏世代标", "仅 Wi-Fi 6 及以上", "自定义映射")
private val STACKED_SVG_STYLES = listOf(
    0 to "HyperOS 3",
    1 to "iOS 26",
    3 to "iOS 27"
)
private val CUSTOM_WIFI_SVG_STYLES = listOf(
    0 to "HyperOS 3",
    1 to "iOS 26",
    3 to "iOS 27",
    4 to "HyperOS 2"
)

fun LazyListScope.systemUiIconsDetailItems(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    systemUiEnabled: Boolean,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val icons = prefs.systemUiIcons
    fun updateIcons(transform: (SystemUiIconsPrefs) -> SystemUiIconsPrefs) {
        onUpdatePrefs(prefs.withSystemUiIcons(transform(icons)))
    }

    if (env?.standaloneHyperHelperInstalled == true) {
        item(key = "sysui_hyperhelper_conflict_card") {
            HyperCeilerCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "检测到独立版 Hyper Helper",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary
                    )
                    Text(
                        text = "当前设备已安装 ${HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。请勿同时开启双方的 SystemUI 状态栏图标调整或美化，以免造成图标重叠或布局错乱。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }

    // Group 1: Icon Tuner
    item(key = "sysui_tuner_title") {
        SmallTitle(text = "图标调整", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_tuner_general_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "忽略系统图标隐藏设置",
                summary = "绕过系统自带状态栏图标开关限制，由下方规则统一接管",
                checked = icons.ignoreSysSettings,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(ignoreSysSettings = v) } }
            )
            OverlayDropdownPreference(
                title = "隐私提示模式",
                summary = "控制麦克风、定位与相机使用时的绿色隐私指示表现",
                items = PRIVACY_PROMPT_OPTIONS,
                selectedIndex = icons.privacyPromptMode.coerceIn(0, PRIVACY_PROMPT_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(privacyPromptMode = idx) } }
            )
            OverlayDropdownPreference(
                title = "状态栏图标排序模式",
                summary = "调整信号与 Wi-Fi 图标相对顺序或启用自定义顺序",
                items = ICON_POSITION_OPTIONS,
                selectedIndex = icons.iconPositionMode.coerceIn(0, ICON_POSITION_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(iconPositionMode = idx) } }
            )
            HyperSwitchPreference(
                title = "自动重排图标顺序",
                summary = "启用排序模式后在动态插入图标时保持稳定顺序",
                checked = icons.iconPositionReorder,
                enabled = systemUiEnabled && icons.iconPositionMode > 0,
                onCheckedChange = { v -> updateIcons { it.copy(iconPositionReorder = v) } }
            )
            OverlayDropdownPreference(
                title = "组合图标合并模式",
                summary = "将闹钟、勿扰、定位与静音/振动合并为单个高优先级占位图标",
                items = COMPOUND_MODE_OPTIONS,
                selectedIndex = icons.compoundIconMode.coerceIn(0, COMPOUND_MODE_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(compoundIconMode = idx) } }
            )
            if (icons.compoundIconMode > 0) {
                HyperSwitchPreference(
                    title = "合并闹钟图标",
                    checked = icons.compoundIconAlarm,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(compoundIconAlarm = v) } }
                )
                HyperSwitchPreference(
                    title = "合并勿扰模式图标",
                    checked = icons.compoundIconZen,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(compoundIconZen = v) } }
                )
                HyperSwitchPreference(
                    title = "合并定位图标",
                    checked = icons.compoundIconLocation,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(compoundIconLocation = v) } }
                )
                HyperSwitchPreference(
                    title = "合并静音与振动图标",
                    checked = icons.compoundIconVolume,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(compoundIconVolume = v) } }
                )
            }
            OverlayDropdownPreference(
                title = "状态栏左侧容器",
                summary = "允许将指定状态栏图标左移至时间右侧区域以释放右侧空间",
                items = LEFT_CONTAINER_OPTIONS,
                selectedIndex = icons.leftContainerMode.coerceIn(0, LEFT_CONTAINER_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(leftContainerMode = idx) } }
            )
            if (icons.leftContainerMode > 0) {
                HyperSwitchPreference(
                    title = "左侧显示组合图标",
                    checked = icons.leftCompoundIcon,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftCompoundIcon = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示定位",
                    checked = icons.leftLocation,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftLocation = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示闹钟",
                    checked = icons.leftAlarmClock,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftAlarmClock = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示勿扰",
                    checked = icons.leftZen,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftZen = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示静音与振动",
                    checked = icons.leftVolume,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftVolume = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示热点",
                    checked = icons.leftHotspot,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftHotspot = v) } }
                )
                HyperSwitchPreference(
                    title = "左侧显示实时网速",
                    checked = icons.leftNetSpeed,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(leftNetSpeed = v) } }
                )
            }
        }
    }

    item(key = "sysui_tuner_slots_card") {
        SystemUiSlotVisibilityCard(
            icons = icons,
            enabled = systemUiEnabled,
            onUpdateIcons = ::updateIcons
        )
    }

    // Group 2: Battery Indicator
    item(key = "sysui_battery_title") {
        SmallTitle(text = "电池指示器", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_battery_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            OverlayDropdownPreference(
                title = "状态栏电池样式",
                items = BATTERY_STYLE_OPTIONS,
                selectedIndex = icons.batteryStyleBar.coerceIn(0, BATTERY_STYLE_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(batteryStyleBar = idx) } }
            )
            OverlayDropdownPreference(
                title = "控制中心电池样式",
                items = BATTERY_STYLE_OPTIONS,
                selectedIndex = icons.batteryStyleCc.coerceIn(0, BATTERY_STYLE_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(batteryStyleCc = idx) } }
            )
            HyperSwitchPreference(
                title = "隐藏外部充电图标",
                summary = "充电时隐藏电池图标旁额外的闪电指示",
                checked = icons.batteryHideChargeOut,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(batteryHideChargeOut = v) } }
            )
            OverlayDropdownPreference(
                title = "百分号显示样式",
                items = BATTERY_PERCENT_MARK_OPTIONS,
                selectedIndex = icons.batteryPercentMarkStyle.coerceIn(0, BATTERY_PERCENT_MARK_OPTIONS.lastIndex),
                enabled = systemUiEnabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { idx -> updateIcons { it.copy(batteryPercentMarkStyle = idx) } }
            )
            HyperSwitchPreference(
                title = "自定义电池水平边距",
                checked = icons.batteryCustomPadding,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(batteryCustomPadding = v) } }
            )
            if (icons.batteryCustomPadding) {
                SysUiFloatSliderRow(
                    title = "电池左侧边距",
                    value = icons.batteryPaddingStartDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(batteryPaddingStartDp = v) } }
                )
                SysUiFloatSliderRow(
                    title = "电池右侧边距",
                    value = icons.batteryPaddingEndDp,
                    defaultValue = 0f,
                    valueRange = 0f..16f,
                    unit = "dp",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(batteryPaddingEndDp = v) } }
                )
            }
            HyperSwitchPreference(
                title = "自定义内嵌百分比字号",
                checked = icons.batteryCustomPercentInSize,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(batteryCustomPercentInSize = v) } }
            )
            if (icons.batteryCustomPercentInSize) {
                SysUiFloatSliderRow(
                    title = "内嵌百分比字号",
                    value = icons.batteryPercentInSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_IN_SIZE_DP,
                    valueRange = 6f..16f,
                    unit = "dp",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(batteryPercentInSizeDp = v) } }
                )
            }
            HyperSwitchPreference(
                title = "自定义外置百分比字号",
                checked = icons.batteryCustomPercentOutSize,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(batteryCustomPercentOutSize = v) } }
            )
            if (icons.batteryCustomPercentOutSize) {
                SysUiFloatSliderRow(
                    title = "外置百分比字号",
                    value = icons.batteryPercentOutSizeDp,
                    defaultValue = SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP,
                    valueRange = 8f..20f,
                    unit = "dp",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(batteryPercentOutSizeDp = v) } }
                )
            }
        }
    }

    // Group 3: Cellular & Wi-Fi details
    item(key = "sysui_net_details_title") {
        SmallTitle(text = "移动网络与无线局域网细节", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_net_details_card") {
        SystemUiNetworkDetailsCard(
            icons = icons,
            enabled = systemUiEnabled,
            onUpdateIcons = ::updateIcons
        )
    }

    // Group 4: Icon Customizer (Stacked Mobile & Custom Wi-Fi)
    item(key = "sysui_customizer_title") {
        SmallTitle(text = "图标美化", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_stacked_mobile_card") {
        val stackedSingleIdx = STACKED_SVG_STYLES.indexOfFirst { it.first == icons.stackedSvgSingleStyle }.coerceAtLeast(0)
        val stackedDualIdx = STACKED_SVG_STYLES.indexOfFirst { it.first == icons.stackedSvgStackedStyle }.coerceAtLeast(0)
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "双排信号图标美化",
                summary = "使用内置矢量样式替换单卡与双卡堆叠信号格，支持独立缩放、宽度与大小角标定制",
                checked = icons.stackedMobileEnabled,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(stackedMobileEnabled = v) } }
            )
            if (icons.stackedMobileEnabled) {
                OverlayDropdownPreference(
                    title = "单卡信号样式",
                    items = STACKED_SVG_STYLES.map { it.second },
                    selectedIndex = stackedSingleIdx,
                    enabled = systemUiEnabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = STACKED_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        updateIcons { it.copy(stackedSvgSingleStyle = style) }
                    }
                )
                OverlayDropdownPreference(
                    title = "双排信号样式",
                    items = STACKED_SVG_STYLES.map { it.second },
                    selectedIndex = stackedDualIdx,
                    enabled = systemUiEnabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = STACKED_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        updateIcons { it.copy(stackedSvgStackedStyle = style) }
                    }
                )
                SysUiFloatSliderRow(
                    title = "信号图标缩放比例",
                    value = icons.stackedScale,
                    defaultValue = 1.0f,
                    valueRange = 0.6f..1.4f,
                    unit = "×",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(stackedScale = v) } }
                )
                SysUiWidthSliderRow(
                    title = "单卡信号宽度",
                    value = icons.singleSignalWidthDp,
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(singleSignalWidthDp = v) } }
                )
                SysUiWidthSliderRow(
                    title = "双排信号宽度",
                    value = icons.stackedSignalWidthDp,
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(stackedSignalWidthDp = v) } }
                )
                SysUiFloatSliderRow(
                    title = "信号前景不透明度",
                    value = icons.stackedAlphaFg,
                    defaultValue = 1.0f,
                    valueRange = 0.2f..1.0f,
                    unit = "",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(stackedAlphaFg = v) } }
                )
                SysUiFloatSliderRow(
                    title = "信号底格不透明度",
                    value = icons.stackedAlphaBg,
                    defaultValue = 0.4f,
                    valueRange = 0.1f..1.0f,
                    unit = "",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(stackedAlphaBg = v) } }
                )
                HyperSwitchPreference(
                    title = "断网时隐藏大网络类型标",
                    checked = icons.stackedLargeTypeHideDisconnect,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(stackedLargeTypeHideDisconnect = v) } }
                )
                HyperSwitchPreference(
                    title = "连接 Wi-Fi 时隐藏大网络类型标",
                    checked = icons.stackedLargeTypeHideWifi,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(stackedLargeTypeHideWifi = v) } }
                )
                HyperSwitchPreference(
                    title = "双排信号显示小类型角标",
                    checked = icons.stackedSmallTypeShowOnStacked,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(stackedSmallTypeShowOnStacked = v) } }
                )
                HyperSwitchPreference(
                    title = "单卡信号显示小类型角标",
                    checked = icons.stackedSmallTypeShowOnSingle,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(stackedSmallTypeShowOnSingle = v) } }
                )
                HyperSwitchPreference(
                    title = "显示漫游小角标",
                    checked = icons.stackedSmallTypeShowRoaming,
                    enabled = systemUiEnabled,
                    onCheckedChange = { v -> updateIcons { it.copy(stackedSmallTypeShowRoaming = v) } }
                )
            }
        }
    }

    item(key = "sysui_custom_wifi_card") {
        val wifiStyleIdx = CUSTOM_WIFI_SVG_STYLES.indexOfFirst { it.first == icons.customWifiSvgStyle }.coerceAtLeast(0)
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "自定义 Wi-Fi 信号图标美化",
                summary = "使用内置矢量样式替换状态栏 Wi-Fi 信号图标并支持宽度与缩放调节",
                checked = icons.customWifiEnabled,
                enabled = systemUiEnabled,
                onCheckedChange = { v -> updateIcons { it.copy(customWifiEnabled = v) } }
            )
            if (icons.customWifiEnabled) {
                OverlayDropdownPreference(
                    title = "Wi-Fi 图标样式",
                    items = CUSTOM_WIFI_SVG_STYLES.map { it.second },
                    selectedIndex = wifiStyleIdx,
                    enabled = systemUiEnabled,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onSelectedIndexChange = { idx ->
                        val style = CUSTOM_WIFI_SVG_STYLES.getOrElse(idx) { 0 to "" }.first
                        updateIcons { it.copy(customWifiSvgStyle = style) }
                    }
                )
                SysUiFloatSliderRow(
                    title = "Wi-Fi 图标缩放比例",
                    value = icons.customWifiScale,
                    defaultValue = 1.0f,
                    valueRange = 0.6f..1.4f,
                    unit = "×",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(customWifiScale = v) } }
                )
                SysUiWidthSliderRow(
                    title = "Wi-Fi 图标宽度",
                    value = icons.customWifiWidthDp,
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(customWifiWidthDp = v) } }
                )
                SysUiFloatSliderRow(
                    title = "Wi-Fi 前景不透明度",
                    value = icons.customWifiAlphaFg,
                    defaultValue = 1.0f,
                    valueRange = 0.2f..1.0f,
                    unit = "",
                    enabled = systemUiEnabled,
                    onValueChangeFinished = { v -> updateIcons { it.copy(customWifiAlphaFg = v) } }
                )
                SysUiFloatSliderRow(
                    title = "Wi-Fi 底格不透明度",
                    value = icons.customWifiAlphaBg,
                    defaultValue = 0.4f,
                    valueRange = 0.1f..1.0f,
                    unit = "",
                    enabled = systemUiEnabled,
                    onCheckedRangeNote = null,
                    onValueChangeFinished = { v -> updateIcons { it.copy(customWifiAlphaBg = v) } }
                )
            }
        }
    }

    item(key = "sysui_icons_note_title") {
        SmallTitle(text = "说明", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_icons_note_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp)
        ) {
            Text(
                text = "移植自 HowieHChen/XiaomiHelper（Hyper Helper，GPL-3.0-or-later），零 DexKit 依赖，配置同步至设备保护存储（DE）。修改开关或参数后，请点击右上角刷新按钮或主页电源菜单「重启 SystemUI」生效（不会混入常规作用域批量强停）。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun SystemUiSlotVisibilityCard(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onUpdateIcons: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val overriddenCount = remember(icons) {
        listOf(
            icons.slotNoSim, icons.slotAirplane, icons.slotWifi, icons.slotHotspot,
            icons.slotVpn, icons.slotNetSpeed, icons.slotBluetooth, icons.slotBluetoothBattery,
            icons.slotHandleBattery, icons.slotNfc, icons.slotHeadset, icons.slotLocation,
            icons.slotWirelessHeadset, icons.slotAlarmClock, icons.slotZen, icons.slotVolume,
            icons.slotSecondSpace
        ).count { it > 0 }
    }

    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.tap()
                        expanded = !expanded
                    }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "状态栏槽位显隐控制",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (overriddenCount == 0) "全部使用系统默认显隐策略" else "已自定义 $overriddenCount 个状态栏槽位",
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
                Column {
                    SlotDropdownRow("无 SIM 卡", icons.slotNoSim, enabled) { v -> onUpdateIcons { it.copy(slotNoSim = v) } }
                    SlotDropdownRow("飞行模式", icons.slotAirplane, enabled) { v -> onUpdateIcons { it.copy(slotAirplane = v) } }
                    SlotDropdownRow("Wi-Fi", icons.slotWifi, enabled) { v -> onUpdateIcons { it.copy(slotWifi = v) } }
                    SlotDropdownRow("个人热点", icons.slotHotspot, enabled) { v -> onUpdateIcons { it.copy(slotHotspot = v) } }
                    SlotDropdownRow("VPN", icons.slotVpn, enabled) { v -> onUpdateIcons { it.copy(slotVpn = v) } }
                    SlotDropdownRow("实时网速", icons.slotNetSpeed, enabled) { v -> onUpdateIcons { it.copy(slotNetSpeed = v) } }
                    SlotDropdownRow("蓝牙", icons.slotBluetooth, enabled) { v -> onUpdateIcons { it.copy(slotBluetooth = v) } }
                    SlotDropdownRow("蓝牙设备电量", icons.slotBluetoothBattery, enabled) { v -> onUpdateIcons { it.copy(slotBluetoothBattery = v) } }
                    SlotDropdownRow("手柄电量", icons.slotHandleBattery, enabled) { v -> onUpdateIcons { it.copy(slotHandleBattery = v) } }
                    SlotDropdownRow("NFC", icons.slotNfc, enabled) { v -> onUpdateIcons { it.copy(slotNfc = v) } }
                    SlotDropdownRow("有线耳机", icons.slotHeadset, enabled) { v -> onUpdateIcons { it.copy(slotHeadset = v) } }
                    SlotDropdownRow("无线耳机", icons.slotWirelessHeadset, enabled) { v -> onUpdateIcons { it.copy(slotWirelessHeadset = v) } }
                    SlotDropdownRow("定位", icons.slotLocation, enabled) { v -> onUpdateIcons { it.copy(slotLocation = v) } }
                    SlotDropdownRow("闹钟", icons.slotAlarmClock, enabled) { v -> onUpdateIcons { it.copy(slotAlarmClock = v) } }
                    SlotDropdownRow("勿扰模式", icons.slotZen, enabled) { v -> onUpdateIcons { it.copy(slotZen = v) } }
                    SlotDropdownRow("静音与振动", icons.slotVolume, enabled) { v -> onUpdateIcons { it.copy(slotVolume = v) } }
                    SlotDropdownRow("手机分身", icons.slotSecondSpace, enabled) { v -> onUpdateIcons { it.copy(slotSecondSpace = v) } }

                    if (overriddenCount > 0) {
                        TextButton(
                            text = "重置全部槽位为默认",
                            enabled = enabled,
                            onClick = {
                                haptics.confirm()
                                onUpdateIcons {
                                    it.copy(
                                        slotNoSim = 0, slotAirplane = 0, slotWifi = 0, slotHotspot = 0,
                                        slotVpn = 0, slotNetSpeed = 0, slotBluetooth = 0, slotBluetoothBattery = 0,
                                        slotHandleBattery = 0, slotNfc = 0, slotHeadset = 0, slotLocation = 0,
                                        slotWirelessHeadset = 0, slotAlarmClock = 0, slotZen = 0, slotVolume = 0,
                                        slotSecondSpace = 0
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotDropdownRow(
    title: String,
    value: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit
) {
    OverlayDropdownPreference(
        title = title,
        items = SLOT_VISIBILITY_OPTIONS,
        selectedIndex = value.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
        enabled = enabled,
        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
        onSelectedIndexChange = onChange
    )
}

@Composable
private fun SystemUiNetworkDetailsCard(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onUpdateIcons: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var cellularExpanded by rememberSaveable { mutableStateOf(false) }
    var wifiExpanded by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap()
                            cellularExpanded = !cellularExpanded
                        }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "移动网络图标细节",
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "控制 SIM 卡图标、VoLTE、HD、漫游与上下行活动箭头",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Symbol(
                        symbol = if (cellularExpanded) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                        contentDescription = if (cellularExpanded) "收起" else "展开",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                AnimatedVisibility(
                    visible = cellularExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        HyperSwitchPreference("自动隐藏无服务 SIM", checked = icons.hideSimAuto, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideSimAuto = v) } })
                        HyperSwitchPreference("隐藏 SIM 1 信号", checked = icons.hideSimOne, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideSimOne = v) } })
                        HyperSwitchPreference("隐藏 SIM 2 信号", checked = icons.hideSimTwo, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideSimTwo = v) } })
                        HyperSwitchPreference("隐藏移动网络活动箭头", checked = icons.hideCellularActivity, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularActivity = v) } })
                        HyperSwitchPreference("隐藏网络类型角标", checked = icons.hideCellularType, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularType = v) } })
                        HyperSwitchPreference("隐藏 VoWiFi 图标", checked = icons.hideCellularVoWifi, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularVoWifi = v) } })
                        HyperSwitchPreference("隐藏 VoLTE 图标", checked = icons.hideCellularVolte, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularVolte = v) } })
                        HyperSwitchPreference("无服务时隐藏 VoLTE", checked = icons.hideCellularVolteNoService, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularVolteNoService = v) } })
                        HyperSwitchPreference("隐藏 HD 高清通话图标", checked = icons.hideCellularSpeechHd, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularSpeechHd = v) } })
                        HyperSwitchPreference("隐藏全局漫游图标", checked = icons.hideCellularRoamGlobal, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularRoamGlobal = v) } })
                        HyperSwitchPreference("隐藏大漫游标", checked = icons.hideCellularLargeRoam, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularLargeRoam = v) } })
                        HyperSwitchPreference("隐藏小漫游标", checked = icons.hideCellularSmallRoam, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideCellularSmallRoam = v) } })
                    }
                }
            }
        }

        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap()
                            wifiExpanded = !wifiExpanded
                        }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "无线局域网图标细节",
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "控制 Wi-Fi 活动箭头、世代角标与水平边距",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Symbol(
                        symbol = if (wifiExpanded) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                        contentDescription = if (wifiExpanded) "收起" else "展开",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                AnimatedVisibility(
                    visible = wifiExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        HyperSwitchPreference("隐藏 Wi-Fi 活动箭头", checked = icons.hideWifiActivity, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideWifiActivity = v) } })
                        HyperSwitchPreference("Wi-Fi 活动箭头右置", checked = icons.wifiActivityRight, enabled = enabled && !icons.hideWifiActivity, onCheckedChange = { v -> onUpdateIcons { it.copy(wifiActivityRight = v) } })
                        HyperSwitchPreference("隐藏不可用 Wi-Fi 叉号", checked = icons.hideWifiUnavailable, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(hideWifiUnavailable = v) } })
                        OverlayDropdownPreference(
                            title = "Wi-Fi 世代角标模式",
                            items = WIFI_STANDARD_OPTIONS,
                            selectedIndex = icons.wifiStandardMode.coerceIn(0, WIFI_STANDARD_OPTIONS.lastIndex),
                            enabled = enabled,
                            insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                            onSelectedIndexChange = { idx -> onUpdateIcons { it.copy(wifiStandardMode = idx) } }
                        )
                        HyperSwitchPreference("自定义 Wi-Fi 水平边距", checked = icons.wifiCustomPadding, enabled = enabled, onCheckedChange = { v -> onUpdateIcons { it.copy(wifiCustomPadding = v) } })
                        if (icons.wifiCustomPadding) {
                            SysUiFloatSliderRow(
                                title = "Wi-Fi 左侧边距",
                                value = icons.wifiPaddingStartDp,
                                defaultValue = 0f,
                                valueRange = 0f..16f,
                                unit = "dp",
                                enabled = enabled,
                                onValueChangeFinished = { v -> onUpdateIcons { it.copy(wifiPaddingStartDp = v) } }
                            )
                            SysUiFloatSliderRow(
                                title = "Wi-Fi 右侧边距",
                                value = icons.wifiPaddingEndDp,
                                defaultValue = 0f,
                                valueRange = 0f..16f,
                                unit = "dp",
                                enabled = enabled,
                                onValueChangeFinished = { v -> onUpdateIcons { it.copy(wifiPaddingEndDp = v) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SysUiFloatSliderRow(
    title: String,
    value: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unit: String,
    enabled: Boolean,
    onCheckedRangeNote: String? = null,
    onValueChangeFinished: (Float) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var preview by remember(value) { mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive)) }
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
                if (!onCheckedRangeNote.isNullOrBlank()) {
                    Text(text = onCheckedRangeNote, style = MiuixTheme.textStyles.footnote1, color = valueColor)
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled) {
                        haptics.tick()
                        preview = defaultValue
                        onValueChangeFinished(defaultValue)
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f%s", preview, if (unit.isNotEmpty()) " $unit" else ""),
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                )
                Symbol(
                    symbol = MiuixIcons.Symbol.Next,
                    contentDescription = "恢复默认",
                    tint = valueColor.copy(alpha = valueColor.alpha * 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Slider(
            value = preview,
            onValueChange = { raw ->
                preview = ((raw * 10f).roundToInt() / 10f).coerceIn(valueRange.start, valueRange.endInclusive)
            },
            valueRange = valueRange,
            enabled = enabled,
            onValueChangeFinished = {
                if (preview != value) onValueChangeFinished(preview)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SysUiWidthSliderRow(
    title: String,
    value: Float,
    enabled: Boolean,
    onValueChangeFinished: (Float) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val initial = if (value < 0f) 0f else value.coerceIn(8f, 40f)
    var preview by remember(value) { mutableFloatStateOf(initial) }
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
                Text(text = "设为最左端恢复自适应宽度", style = MiuixTheme.textStyles.footnote1, color = valueColor)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled) {
                        haptics.tick()
                        preview = 0f
                        onValueChangeFinished(-1.0f)
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (preview < 8f) "自动" else String.format(Locale.US, "%.1f dp", preview),
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                )
                Symbol(
                    symbol = MiuixIcons.Symbol.Next,
                    contentDescription = "恢复自动宽度",
                    tint = valueColor.copy(alpha = valueColor.alpha * 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Slider(
            value = preview,
            onValueChange = { raw ->
                preview = if (raw < 8f) 0f else ((raw * 2f).roundToInt() / 2f).coerceIn(8f, 40f)
            },
            valueRange = 0f..40f,
            enabled = enabled,
            onValueChangeFinished = {
                val target = if (preview < 8f) -1.0f else preview
                if (target != value) onValueChangeFinished(target)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
