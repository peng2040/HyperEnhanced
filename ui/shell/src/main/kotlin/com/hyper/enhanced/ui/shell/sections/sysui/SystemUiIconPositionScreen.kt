/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper IconPositionPage (https://github.com/HowieHChen/XiaomiHelper)
 */
package com.hyper.enhanced.ui.shell.sections.sysui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.R
import com.hyper.enhanced.ui.shell.settings.TopBarSaveIconButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class IconSlotMeta(
    val slot: String,
    val label: String,
    val iconRes: Int
)

private const val DRAG_INDEX_OFFSET = 2

private val DEFAULT_ICON_SLOT_LIST: List<String> = listOf(
    "handle", "network_speed", "mute", "micphone", "headset", "mikey", "privacy_mode", "nfc", "gps",
    "missed_call", "managed_profile", "second_space", "ime", "cast", "location", "stealth", "tty",
    "alarm_clock", "vpn", "ethernet", "handle_battery", "bluetooth", "bluetooth_handsfree_battery",
    "hotspot", "sound_box_group", "stereo", "sound_box_screen", "sound_box", "wireless_headset",
    "compound_stub", "zen", "volume", "dist_compute", "camera", "glasses", "car", "tv", "pc", "pad", "phone",
    "hd", "airplane", "mobile", "demo_mobile", "single_mobile_sim1", "single_mobile_sim2",
    "stacked_mobile_icon", "stacked_mobile_type", "no_sim",
    "wifi", "demo_wifi", "custom_wifi_signal"
)

private val ICON_SLOT_META_MAP: Map<String, IconSlotMeta> = listOf(
    IconSlotMeta("network_speed", "实时网速", R.drawable.ic_stat_sys_net_speed),
    IconSlotMeta("micphone", "麦克风", R.drawable.ic_stat_sys_micphone),
    IconSlotMeta("headset", "有线耳机", R.drawable.ic_stat_sys_headset),
    IconSlotMeta("privacy_mode", "隐私提示", R.drawable.ic_stat_sys_privacy_notice),
    IconSlotMeta("nfc", "NFC", R.drawable.ic_stat_sys_nfc),
    IconSlotMeta("managed_profile", "工作资料", R.drawable.ic_stat_sys_managed_profile),
    IconSlotMeta("second_space", "手机分身", R.drawable.ic_stat_sys_second_space),
    IconSlotMeta("location", "定位", R.drawable.ic_stat_sys_location),
    IconSlotMeta("stealth", "隐身模式", R.drawable.ic_stat_sys_stealth),
    IconSlotMeta("tty", "TTY", R.drawable.ic_stat_sys_tty),
    IconSlotMeta("alarm_clock", "闹钟", R.drawable.ic_stat_sys_alarm_clock),
    IconSlotMeta("vpn", "VPN", R.drawable.ic_stat_sys_vpn),
    IconSlotMeta("handle_battery", "手柄电量", R.drawable.ic_stat_sys_handle_battery),
    IconSlotMeta("bluetooth", "蓝牙", R.drawable.ic_stat_sys_bluetooth),
    IconSlotMeta("bluetooth_handsfree_battery", "蓝牙设备电量", R.drawable.ic_stat_sys_bluetooth_handsfree_battery),
    IconSlotMeta("hotspot", "个人热点", R.drawable.ic_stat_sys_hotspot),
    IconSlotMeta("sound_box_group", "音箱组合", R.drawable.ic_stat_sys_sound_box_group),
    IconSlotMeta("stereo", "立体声", R.drawable.ic_stat_sys_stereo),
    IconSlotMeta("sound_box_screen", "带屏音箱", R.drawable.ic_stat_sys_sound_box_screen),
    IconSlotMeta("sound_box", "小爱音箱", R.drawable.ic_stat_sys_sound_box),
    IconSlotMeta("wireless_headset", "无线耳机", R.drawable.ic_stat_sys_wireless_headset),
    IconSlotMeta("compound_stub", "组合图标占位", R.drawable.ic_stat_sys_compound),
    IconSlotMeta("zen", "勿扰模式", R.drawable.ic_stat_sys_zen),
    IconSlotMeta("volume", "静音与振动", R.drawable.ic_stat_sys_volume),
    IconSlotMeta("dist_compute", "分布式算力", R.drawable.ic_stat_sys_dist_compute),
    IconSlotMeta("camera", "相机", R.drawable.ic_stat_sys_camera),
    IconSlotMeta("glasses", "眼镜", R.drawable.ic_stat_sys_glasses),
    IconSlotMeta("car", "车机", R.drawable.ic_stat_sys_car),
    IconSlotMeta("tv", "电视", R.drawable.ic_stat_sys_tv),
    IconSlotMeta("pc", "电脑", R.drawable.ic_stat_sys_pc),
    IconSlotMeta("pad", "平板", R.drawable.ic_stat_sys_pad),
    IconSlotMeta("phone", "手机", R.drawable.ic_stat_sys_phone),
    IconSlotMeta("airplane", "飞行模式", R.drawable.ic_stat_sys_airplane),
    IconSlotMeta("mobile", "移动网络", R.drawable.ic_stat_sys_mobile),
    IconSlotMeta("demo_mobile", "演示移动网络", R.drawable.ic_stat_sys_mobile),
    IconSlotMeta("single_mobile_sim1", "单卡 SIM 1", R.drawable.ic_stat_sys_single_sim1),
    IconSlotMeta("single_mobile_sim2", "单卡 SIM 2", R.drawable.ic_stat_sys_single_sim2),
    IconSlotMeta("stacked_mobile_icon", "双排信号图标", R.drawable.ic_stat_sys_stacked_icon),
    IconSlotMeta("stacked_mobile_type", "双排大网标", R.drawable.ic_stat_sys_stacked_type),
    IconSlotMeta("no_sim", "无 SIM 卡", R.drawable.ic_stat_sys_no_sim),
    IconSlotMeta("wifi", "Wi-Fi", R.drawable.ic_stat_sys_wifi),
    IconSlotMeta("demo_wifi", "演示 Wi-Fi", R.drawable.ic_stat_sys_wifi),
    IconSlotMeta("custom_wifi_signal", "自定义 Wi-Fi", R.drawable.ic_stat_sys_wifi)
).associateBy { it.slot }

private fun resolveSlotMetaList(saved: List<String>): List<IconSlotMeta> {
    val ordered = saved.filter { it.isNotBlank() }.distinct().toMutableList()
    if (ordered.isEmpty()) {
        ordered.addAll(DEFAULT_ICON_SLOT_LIST)
    } else {
        for (slot in DEFAULT_ICON_SLOT_LIST) {
            if (slot !in ordered) ordered.add(slot)
        }
    }
    return ordered.map { slot ->
        ICON_SLOT_META_MAP[slot] ?: IconSlotMeta(slot, "<$slot>", R.drawable.ic_stat_sys_unknown)
    }
}

@Composable
fun SystemUiIconPositionScreen(
    prefs: ModulePreferences,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    var showResetDialog by remember { mutableStateOf(false) }
    var showUnsavedExitDialog by remember { mutableStateOf(false) }

    val initialSlots = remember(prefs.systemUiIcons.iconPositionCustom) {
        resolveSlotMetaList(prefs.systemUiIcons.iconPositionCustom).map { it.slot }
    }
    val localSlots = remember {
        mutableStateListOf<IconSlotMeta>().apply {
            addAll(resolveSlotMetaList(prefs.systemUiIcons.iconPositionCustom))
        }
    }
    val hasUnsavedChanges by remember {
        derivedStateOf { localSlots.map { it.slot } != initialSlots }
    }

    fun saveAndExit() {
        val nextOrder = localSlots.map { it.slot }
        onUpdatePrefs(
            prefs.withSystemUiIcons(
                prefs.systemUiIcons.copy(
                    iconPositionMode = 2,
                    iconPositionCustom = nextOrder
                )
            )
        )
        haptics.confirm()
        onShowFeedback("已保存状态栏图标顺序，重启 SystemUI 生效", false)
        onBack()
    }

    fun requestBack() {
        if (hasUnsavedChanges) {
            showUnsavedExitDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = hasUnsavedChanges) {
        showUnsavedExitDialog = true
    }

    val dragDropState = rememberDragDropState(
        lazyListState = listState,
        canDrag = { it >= DRAG_INDEX_OFFSET },
        onDragStart = { haptics.tick() }
    ) { fromIndex, toIndex ->
        val from = (fromIndex - DRAG_INDEX_OFFSET).coerceIn(0, localSlots.lastIndex)
        val to = (toIndex - DRAG_INDEX_OFFSET).coerceIn(0, localSlots.lastIndex)
        if (from != to && localSlots.isNotEmpty()) {
            haptics.tick()
            localSlots.add(to, localSlots.removeAt(from))
        }
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val chipBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val cardFill = MiuixTheme.colorScheme.surfaceContainer

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "自定义图标顺序",
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(onClick = ::requestBack) {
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
                                showResetDialog = true
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "重置默认顺序",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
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
        ) { paddingValues ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .dragContainer(dragDropState)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + 8.dp,
                    bottom = paddingValues.calculateBottomPadding() + 28.dp
                )
            ) {
                item(key = "position_intro") {
                    HyperCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = "长按任意条目即可上下拖拽调整顺序（自左向右依次排布），也可点击右侧 ↑ / ↓ 微调；保存后将自动切换为「自定义顺序」模式，重启 SystemUI 生效。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                item(key = "position_title") {
                    SmallTitle(
                        text = "图标槽位顺序 · ${localSlots.size}",
                        insideMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 6.dp)
                    )
                }

                itemsIndexed(
                    items = localSlots,
                    key = { _, item -> item.slot }
                ) { index, item ->
                    val isFirst = index == 0
                    val isLast = index == localSlots.lastIndex
                    DraggableItem(dragDropState, index + DRAG_INDEX_OFFSET) { isDragging ->
                        val elevation by animateFloatAsState(if (isDragging) 4f else 0f, label = "dragZ")
                        val shape = when {
                            isDragging -> RoundedCornerShape(16.dp)
                            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            else -> RectangleShape
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .zIndex(elevation)
                                .clip(shape)
                                .background(if (isDragging) MiuixTheme.colorScheme.surfaceContainerHigh else cardFill, shape)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.label,
                                        style = MiuixTheme.textStyles.body1,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = item.slot,
                                        style = MiuixTheme.textStyles.footnote2,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = index > 0) {
                                                haptics.tick()
                                                val moved = localSlots.removeAt(index)
                                                localSlots.add(index - 1, moved)
                                            }
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "上移 ${item.label}"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (index > 0) chipBg else chipBg.copy(alpha = 0.06f))
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "↑",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = if (index > 0) MiuixTheme.colorScheme.onSurface
                                                else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = index < localSlots.lastIndex) {
                                                haptics.tick()
                                                val moved = localSlots.removeAt(index)
                                                localSlots.add(index + 1, moved)
                                            }
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "下移 ${item.label}"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (index < localSlots.lastIndex) chipBg else chipBg.copy(alpha = 0.06f))
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "↓",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = if (index < localSlots.lastIndex) MiuixTheme.colorScheme.onSurface
                                                else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isLast && !isDragging) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 50.dp, end = 14.dp)
                                        .height(0.5.dp)
                                        .background(dividerColor)
                                )
                            }
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = showResetDialog,
            title = "重置为默认顺序？",
            summary = "将恢复系统状态栏图标的默认槽位排列顺序，点击右上角「保存」后写入配置。",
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
                    text = "确认重置",
                    colors = hyperWarningTonalTextButtonColors(),
                    onClick = {
                        showResetDialog = false
                        haptics.confirm()
                        localSlots.clear()
                        localSlots.addAll(resolveSlotMetaList(emptyList()))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OverlayDialog(
            show = showUnsavedExitDialog,
            title = "放弃未保存的排序？",
            summary = "当前状态栏图标顺序已修改但尚未保存，退出前是否需要保存？",
            onDismissRequest = { showUnsavedExitDialog = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = "保存并退出",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        showUnsavedExitDialog = false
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
                        showUnsavedExitDialog = false
                        haptics.reject()
                        onBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                )
                TextButton(
                    text = "取消",
                    onClick = { showUnsavedExitDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}
