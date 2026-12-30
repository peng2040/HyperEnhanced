/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper IconTunerPage (https://github.com/HowieHChen/XiaomiHelper)
 */
package com.hyper.enhanced.ui.shell.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.R
import com.hyper.enhanced.ui.shell.sections.sysui.SystemUiLivePreviewCard
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SysUiTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)
private val SLOT_VISIBILITY_OPTIONS = listOf("默认", "全部显示", "仅状态栏", "仅控制中心", "隐藏")
private val PRIVACY_PROMPT_OPTIONS = listOf("默认", "仅图标", "隐藏")
private val ICON_POSITION_OPTIONS = listOf("默认", "Wi-Fi 与信号互换", "自定义顺序")
private val COMPOUND_MODE_OPTIONS = listOf("关闭", "全部显示", "仅状态栏", "仅控制中心")
private val LEFT_CONTAINER_OPTIONS = listOf("关闭", "仅解锁状态栏", "解锁与锁屏均生效")

fun LazyListScope.systemUiIconsDetailItems(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    systemUiEnabled: Boolean,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onOpenIconDetail: () -> Unit = {},
    onOpenIconPosition: () -> Unit = {}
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

    item(key = "sysui_live_preview_card") {
        SystemUiLivePreviewCard(
            icons = icons,
            modifier = Modifier.padding(horizontal = 12.dp),
            onClick = onOpenIconDetail
        )
    }

    // Group 1: General (mirrors XiaomiHelper IconTunerPage)
    item(key = "sysui_general_title") {
        SmallTitle(text = "常规", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_general_card") {
        val customOrderCount = icons.iconPositionCustom.count { it.isNotBlank() }
        val customOrderSummary = if (customOrderCount == 0) {
            "长按拖拽或点击上下箭头调整状态栏图标顺序"
        } else {
            "已保存 $customOrderCount 个槽位的自定义排列顺序"
        }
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
            if (icons.iconPositionMode == 2) {
                ArrowPreference(
                    title = "自定义图标顺序",
                    summary = customOrderSummary,
                    enabled = systemUiEnabled,
                    onClick = onOpenIconPosition
                )
            }
            HyperSwitchPreference(
                title = "自动重排图标顺序",
                summary = "启用排序模式后在动态插入图标时保持稳定顺序",
                checked = icons.iconPositionReorder,
                enabled = systemUiEnabled && icons.iconPositionMode > 0,
                onCheckedChange = { v -> updateIcons { it.copy(iconPositionReorder = v) } }
            )
            ArrowPreference(
                title = "状态栏图标详细设置",
                summary = "实时预览并调整移动网络、WLAN 与电池图标",
                onClick = onOpenIconDetail
            )
        }
    }

    // Group 2: Network slots
    item(key = "sysui_slots_network_title") {
        SmallTitle(text = "网络", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_slots_network_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            SlotIconDropdownRow("无 SIM 卡", R.drawable.ic_stat_sys_no_sim, icons.slotNoSim, systemUiEnabled) { v ->
                updateIcons { it.copy(slotNoSim = v) }
            }
            SlotIconDropdownRow("飞行模式", R.drawable.ic_stat_sys_airplane, icons.slotAirplane, systemUiEnabled) { v ->
                updateIcons { it.copy(slotAirplane = v) }
            }
            SlotIconDropdownRow("Wi-Fi", R.drawable.ic_stat_sys_wifi, icons.slotWifi, systemUiEnabled) { v ->
                updateIcons { it.copy(slotWifi = v) }
            }
            SlotIconDropdownRow("个人热点", R.drawable.ic_stat_sys_hotspot, icons.slotHotspot, systemUiEnabled) { v ->
                updateIcons { it.copy(slotHotspot = v) }
            }
            SlotIconDropdownRow("VPN", R.drawable.ic_stat_sys_vpn, icons.slotVpn, systemUiEnabled) { v ->
                updateIcons { it.copy(slotVpn = v) }
            }
            SlotIconDropdownRow("实时网速", R.drawable.ic_stat_sys_net_speed, icons.slotNetSpeed, systemUiEnabled) { v ->
                updateIcons { it.copy(slotNetSpeed = v) }
            }
        }
    }

    // Group 3: Connectivity slots
    item(key = "sysui_slots_connect_title") {
        SmallTitle(text = "连接", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_slots_connect_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            SlotIconDropdownRow("蓝牙", R.drawable.ic_stat_sys_bluetooth, icons.slotBluetooth, systemUiEnabled) { v ->
                updateIcons { it.copy(slotBluetooth = v) }
            }
            SlotIconDropdownRow("蓝牙设备电量", R.drawable.ic_stat_sys_bluetooth_handsfree_battery, icons.slotBluetoothBattery, systemUiEnabled) { v ->
                updateIcons { it.copy(slotBluetoothBattery = v) }
            }
            SlotIconDropdownRow("手柄电量", R.drawable.ic_stat_sys_handle_battery, icons.slotHandleBattery, systemUiEnabled) { v ->
                updateIcons { it.copy(slotHandleBattery = v) }
            }
            SlotIconDropdownRow("NFC", R.drawable.ic_stat_sys_nfc, icons.slotNfc, systemUiEnabled) { v ->
                updateIcons { it.copy(slotNfc = v) }
            }
            SlotIconDropdownRow("有线耳机", R.drawable.ic_stat_sys_headset, icons.slotHeadset, systemUiEnabled) { v ->
                updateIcons { it.copy(slotHeadset = v) }
            }
            SlotIconDropdownRow("定位", R.drawable.ic_stat_sys_location, icons.slotLocation, systemUiEnabled) { v ->
                updateIcons { it.copy(slotLocation = v) }
            }
        }
    }

    // Group 4: Interconnected devices (collapsed by default to keep overview uncluttered)
    item(key = "sysui_slots_devices_title") {
        SmallTitle(text = "互联设备", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_slots_devices_card") {
        InterconnectedDevicesCard(
            icons = icons,
            enabled = systemUiEnabled,
            onUpdateIcons = ::updateIcons
        )
    }

    // Group 5: Others
    item(key = "sysui_slots_other_title") {
        SmallTitle(text = "其他", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_slots_other_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            SlotIconDropdownRow("闹钟", R.drawable.ic_stat_sys_alarm_clock, icons.slotAlarmClock, systemUiEnabled) { v ->
                updateIcons { it.copy(slotAlarmClock = v) }
            }
            SlotIconDropdownRow("勿扰模式", R.drawable.ic_stat_sys_zen, icons.slotZen, systemUiEnabled) { v ->
                updateIcons { it.copy(slotZen = v) }
            }
            SlotIconDropdownRow("静音与振动", R.drawable.ic_stat_sys_volume, icons.slotVolume, systemUiEnabled) { v ->
                updateIcons { it.copy(slotVolume = v) }
            }
            SlotIconDropdownRow("手机分身", R.drawable.ic_stat_sys_second_space, icons.slotSecondSpace, systemUiEnabled) { v ->
                updateIcons { it.copy(slotSecondSpace = v) }
            }
        }
    }

    // Quick reset when any slot override is active
    item(key = "sysui_slots_reset_footer") {
        val overriddenCount = remember(icons) { countOverriddenSlots(icons) }
        if (overriddenCount > 0) {
            val haptics = rememberHyperHaptics()
            var showResetSlotsDialog by remember { mutableStateOf(false) }
            HyperCeilerCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                TextButton(
                    text = "重置全部 $overriddenCount 个槽位显隐为默认",
                    colors = hyperWarningTonalTextButtonColors(),
                    enabled = systemUiEnabled,
                    onClick = {
                        haptics.tap()
                        showResetSlotsDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OverlayDialog(
                show = showResetSlotsDialog,
                title = "重置全部槽位显隐？",
                summary = "将恢复全部 $overriddenCount 个已自定义槽位的显隐设置为系统默认。",
                onDismissRequest = { showResetSlotsDialog = false }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showResetSlotsDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "确认重置",
                        colors = hyperDestructiveTextButtonColors(),
                        onClick = {
                            showResetSlotsDialog = false
                            haptics.confirm()
                            updateIcons { resetAllSlots(it) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Group 6: Compound icon
    item(key = "sysui_compound_title") {
        SmallTitle(text = "组合图标", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_compound_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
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
        }
    }

    // Group 7: Left container
    item(key = "sysui_left_container_title") {
        SmallTitle(text = "状态栏左侧容器", insideMargin = SysUiTitleMargin)
    }
    item(key = "sysui_left_container_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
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

    // Group 8: Attribution note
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
private fun InterconnectedDevicesCard(
    icons: SystemUiIconsPrefs,
    enabled: Boolean,
    onUpdateIcons: ((SystemUiIconsPrefs) -> SystemUiIconsPrefs) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val overriddenCount = remember(icons) {
        listOf(
            icons.slotWirelessHeadset, icons.slotPhone, icons.slotPad, icons.slotPc,
            icons.slotSoundBoxGroup, icons.slotStereo, icons.slotSoundBoxScreen,
            icons.slotSoundBox, icons.slotTv, icons.slotGlasses, icons.slotCar,
            icons.slotCamera, icons.slotDistCompute
        ).count { it > 0 }
    }

    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        insideMargin = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.tap()
                        expanded = !expanded
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "展开互联设备槽位（13 项）",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (overriddenCount == 0) {
                            "耳机、手机、平板、电脑、音箱、电视、眼镜、车机等"
                        } else {
                            "已自定义 $overriddenCount 个互联设备图标槽位"
                        },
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
                    SlotIconDropdownRow("无线耳机", R.drawable.ic_stat_sys_wireless_headset, icons.slotWirelessHeadset, enabled) { v ->
                        onUpdateIcons { it.copy(slotWirelessHeadset = v) }
                    }
                    SlotIconDropdownRow("手机", R.drawable.ic_stat_sys_phone, icons.slotPhone, enabled) { v ->
                        onUpdateIcons { it.copy(slotPhone = v) }
                    }
                    SlotIconDropdownRow("平板", R.drawable.ic_stat_sys_pad, icons.slotPad, enabled) { v ->
                        onUpdateIcons { it.copy(slotPad = v) }
                    }
                    SlotIconDropdownRow("电脑", R.drawable.ic_stat_sys_pc, icons.slotPc, enabled) { v ->
                        onUpdateIcons { it.copy(slotPc = v) }
                    }
                    SlotIconDropdownRow("音箱组合", R.drawable.ic_stat_sys_sound_box_group, icons.slotSoundBoxGroup, enabled) { v ->
                        onUpdateIcons { it.copy(slotSoundBoxGroup = v) }
                    }
                    SlotIconDropdownRow("立体声", R.drawable.ic_stat_sys_stereo, icons.slotStereo, enabled) { v ->
                        onUpdateIcons { it.copy(slotStereo = v) }
                    }
                    SlotIconDropdownRow("带屏音箱", R.drawable.ic_stat_sys_sound_box_screen, icons.slotSoundBoxScreen, enabled) { v ->
                        onUpdateIcons { it.copy(slotSoundBoxScreen = v) }
                    }
                    SlotIconDropdownRow("小爱音箱", R.drawable.ic_stat_sys_sound_box, icons.slotSoundBox, enabled) { v ->
                        onUpdateIcons { it.copy(slotSoundBox = v) }
                    }
                    SlotIconDropdownRow("电视", R.drawable.ic_stat_sys_tv, icons.slotTv, enabled) { v ->
                        onUpdateIcons { it.copy(slotTv = v) }
                    }
                    SlotIconDropdownRow("眼镜", R.drawable.ic_stat_sys_glasses, icons.slotGlasses, enabled) { v ->
                        onUpdateIcons { it.copy(slotGlasses = v) }
                    }
                    SlotIconDropdownRow("车机", R.drawable.ic_stat_sys_car, icons.slotCar, enabled) { v ->
                        onUpdateIcons { it.copy(slotCar = v) }
                    }
                    SlotIconDropdownRow("相机", R.drawable.ic_stat_sys_camera, icons.slotCamera, enabled) { v ->
                        onUpdateIcons { it.copy(slotCamera = v) }
                    }
                    SlotIconDropdownRow("分布式算力", R.drawable.ic_stat_sys_dist_compute, icons.slotDistCompute, enabled) { v ->
                        onUpdateIcons { it.copy(slotDistCompute = v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotIconDropdownRow(
    title: String,
    iconRes: Int,
    value: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier
                .padding(start = 16.dp)
                .size(24.dp)
        )
        OverlayDropdownPreference(
            title = title,
            items = SLOT_VISIBILITY_OPTIONS,
            selectedIndex = value.coerceIn(0, SLOT_VISIBILITY_OPTIONS.lastIndex),
            enabled = enabled,
            insideMargin = PaddingValues(start = 10.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
            onSelectedIndexChange = onChange,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun countOverriddenSlots(icons: SystemUiIconsPrefs): Int = listOf(
    icons.slotNoSim, icons.slotAirplane, icons.slotWifi, icons.slotHotspot,
    icons.slotVpn, icons.slotNetSpeed, icons.slotBluetooth, icons.slotBluetoothBattery,
    icons.slotHandleBattery, icons.slotNfc, icons.slotHeadset, icons.slotLocation,
    icons.slotWirelessHeadset, icons.slotPhone, icons.slotPad, icons.slotPc,
    icons.slotSoundBoxGroup, icons.slotStereo, icons.slotSoundBoxScreen, icons.slotSoundBox,
    icons.slotTv, icons.slotGlasses, icons.slotCar, icons.slotCamera, icons.slotDistCompute,
    icons.slotAlarmClock, icons.slotZen, icons.slotVolume, icons.slotSecondSpace
).count { it > 0 }

private fun resetAllSlots(icons: SystemUiIconsPrefs): SystemUiIconsPrefs = icons.copy(
    slotNoSim = 0, slotAirplane = 0, slotWifi = 0, slotHotspot = 0,
    slotVpn = 0, slotNetSpeed = 0, slotBluetooth = 0, slotBluetoothBattery = 0,
    slotHandleBattery = 0, slotNfc = 0, slotHeadset = 0, slotLocation = 0,
    slotWirelessHeadset = 0, slotPhone = 0, slotPad = 0, slotPc = 0,
    slotSoundBoxGroup = 0, slotStereo = 0, slotSoundBoxScreen = 0, slotSoundBox = 0,
    slotTv = 0, slotGlasses = 0, slotCar = 0, slotCamera = 0, slotDistCompute = 0,
    slotAlarmClock = 0, slotZen = 0, slotVolume = 0, slotSecondSpace = 0
)
