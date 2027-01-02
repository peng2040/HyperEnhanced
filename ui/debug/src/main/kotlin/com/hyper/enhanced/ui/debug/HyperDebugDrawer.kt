package com.hyper.enhanced.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.TemplateDebugController
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperConfirmDialog
import com.hyper.enhanced.design.HyperDialogRisk
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.NativePickerSheetFrame
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DEBUG_SCOPE_TARGETS: List<Pair<String, String>> = listOf(
    HostCatalogRegistry.PKG_SYSTEM to "系统框架",
    HostCatalogRegistry.PKG_SYSTEMUI to "系统界面",
    HostCatalogRegistry.PKG_SETTINGS to "设置",
    HostCatalogRegistry.PKG_MIUI_HOME to "桌面",
    HostCatalogRegistry.PKG_CALENDAR to "日历",
    HostCatalogRegistry.PKG_XIAOAI to "小爱",
    HostCatalogRegistry.PKG_DESKCLOCK to "时钟",
    HostCatalogRegistry.PKG_SECURITY_CENTER to "管家",
    HostCatalogRegistry.PKG_XIAOMI_SCANNER to "扫一扫",
    HostCatalogRegistry.PKG_CONTACTS to "通讯录",
    HostCatalogRegistry.PKG_FANQIE to "番茄",
    HostCatalogRegistry.PKG_COOLAPK to "酷安",
    HostCatalogRegistry.PKG_BILIBILI to "哔哩哔哩"
)

private val DEBUG_FAULT_TARGETS: List<Pair<String, String>> = listOf(
    HostCatalogRegistry.PKG_SYSTEMUI to "系统界面",
    HostCatalogRegistry.PKG_CALENDAR to "日历",
    HostCatalogRegistry.PKG_XIAOAI to "超级小爱",
    HostCatalogRegistry.PKG_DESKCLOCK to "时钟",
    HostCatalogRegistry.PKG_MIUI_HOME to "系统桌面",
    HostCatalogRegistry.PKG_SETTINGS to "系统设置",
    HostCatalogRegistry.PKG_FANQIE to "番茄小说",
    HostCatalogRegistry.PKG_COOLAPK to "酷安",
    HostCatalogRegistry.PKG_BILIBILI to "哔哩哔哩"
)

/**
 * Preview-only scenario & fault-injection drawer for `:app-ui`.
 * Contains no UI log viewer, audit list, or health-matrix reporting.
 */
@Composable
fun HyperDebugDrawer(
    diagnostics: DiagnosticsViewSnapshot,
    debugController: TemplateDebugController,
    onDismiss: () -> Unit,
    onOpenBridgeSheet: ((DebugBridgeSheetTarget) -> Unit)? = null,
    floatingTriggerVisible: Boolean? = null,
    onToggleFloatingTrigger: ((Boolean) -> Unit)? = null
) {
    val haptics = rememberHyperHaptics()

    NativePickerSheetFrame(
        title = "UI 预览与场景切换",
        subtitle = "纯内存模板驱动 · 实时切换场景、注入故障与直通 Bridge 弹窗",
        onDismiss = onDismiss
    ) {
        if (floatingTriggerVisible != null && onToggleFloatingTrigger != null) {
            HyperCard(modifier = Modifier.fillMaxWidth()) {
                HyperSwitchPreference(
                    title = "显示右下角调试悬浮按钮",
                    summary = "截图或录屏时可临时隐藏",
                    checked = floatingTriggerVisible,
                    onCheckedChange = onToggleFloatingTrigger
                )
            }
        }

        TemplateControlsSection(
            controller = debugController,
            diagnostics = diagnostics,
            onOpenBridgeSheet = onOpenBridgeSheet,
            onDismissDrawer = onDismiss
        )

        TextButton(
            text = "关闭",
            onClick = {
                haptics.tap()
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TemplateControlsSection(
    controller: TemplateDebugController,
    diagnostics: DiagnosticsViewSnapshot,
    onOpenBridgeSheet: ((DebugBridgeSheetTarget) -> Unit)?,
    onDismissDrawer: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val activeScenario by controller.activeScenario.collectAsState()

    SmallTitle(text = "模板场景预设 · 5 套")
    HyperCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TemplateDebugScenario.entries.forEach { scenario ->
                val selected = scenario == activeScenario
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressClickable(scaleDown = 0.98f) {
                            haptics.tick()
                            controller.applyScenario(scenario)
                        }
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MiuixTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = scenario.label,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MiuixTheme.colorScheme.onPrimaryContainer
                            else MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = scenario.description,
                            style = MiuixTheme.textStyles.footnote2,
                            color = if (selected) MiuixTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    if (selected) {
                        HyperStatusBadge(
                            text = "当前",
                            containerColor = MiuixTheme.colorScheme.primary,
                            contentColor = MiuixTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    if (onOpenBridgeSheet != null) {
        SmallTitle(text = "Bridge 5 弹窗直通车")
        HyperCard(modifier = Modifier.fillMaxWidth()) {
            DebugBridgeSheetTarget.entries.forEach { target ->
                ArrowPreference(
                    title = target.title,
                    summary = target.subtitle,
                    onClick = {
                        haptics.tap()
                        onDismissDrawer()
                        onOpenBridgeSheet(target)
                    }
                )
            }
        }
    }

    SmallTitle(text = "单包故障注入与恢复")
    HyperCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DEBUG_FAULT_TARGETS.forEach { (pkg, label) ->
                val row = diagnostics.hostRows.firstOrNull { it.packageName == pkg }
                val isFailed = row?.state == HookHealthState.FAILED
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = pkg,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DebugActionChip(
                            label = if (isFailed) "清除故障" else "注入故障",
                            isPrimary = !isFailed,
                            onClick = {
                                if (isFailed) {
                                    haptics.confirm()
                                    controller.clearHostError(pkg)
                                } else {
                                    haptics.reject()
                                    controller.injectHostError(
                                        pkg,
                                        "模拟 Hook 失败：未匹配到目标签名（ok:false）"
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    SmallTitle(text = "LSPosed 作用域模拟")
    HyperCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        val scroll = rememberScrollState()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "点按快速勾选 / 取消对应宿主作用域",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DEBUG_SCOPE_TARGETS.forEach { (pkg, label) ->
                    val inScope = diagnostics.hostRows.firstOrNull { it.packageName == pkg }?.inScope ?: false
                    DebugToggleChip(
                        label = label,
                        checked = inScope,
                        onClick = {
                            haptics.tick()
                            controller.toggleLsposedScope(pkg, !inScope)
                        }
                    )
                }
            }
        }
    }

    SmallTitle(text = "运行时与操作")
    HyperCard(modifier = Modifier.fillMaxWidth()) {
        HyperSwitchPreference(
            title = "Rust Runtime 在线状态",
            summary = if (diagnostics.rustRuntimeActive) {
                "当前版本：${diagnostics.rustRuntimeVersion.ifBlank { "1.4.2-hyos" }}"
            } else {
                "已模拟为未检测到 Rust Runtime"
            },
            checked = diagnostics.rustRuntimeActive,
            onCheckedChange = { active ->
                controller.toggleRustRuntime(active)
            }
        )
        ArrowPreference(
            title = "轮换 Zygisk 后端探针状态",
            summary = "当前：${zygiskStateLabel(diagnostics.zygiskStatus.state)} · 点击切换在线/版本不匹配/异常/未安装",
            onClick = {
                haptics.tick()
                val next = when (diagnostics.zygiskStatus.state) {
                    ZygiskStatusModel.ACTIVE -> ZygiskStatusView(
                        state = ZygiskStatusModel.VERSION_MISMATCH,
                        moduleVersion = "1.0.9",
                        apiVersion = 3,
                        expectedApiVersion = 4,
                        active = false,
                        error = "API 版本不匹配（期望 v4）"
                    )
                    ZygiskStatusModel.VERSION_MISMATCH -> ZygiskStatusView(
                        state = ZygiskStatusModel.ERROR,
                        moduleVersion = "1.1.0",
                        apiVersion = 4,
                        active = false,
                        error = "Companion Socket 连接超时"
                    )
                    ZygiskStatusModel.ERROR -> ZygiskStatusView(
                        state = ZygiskStatusModel.NOT_INSTALLED
                    )
                    ZygiskStatusModel.NOT_INSTALLED -> ZygiskStatusView(
                        state = ZygiskStatusModel.ACTIVE,
                        moduleVersion = "1.1.0-RC1",
                        apiVersion = 4,
                        expectedApiVersion = 4,
                        active = true,
                        loadedTargets = listOf("health_beacon", "miui_home")
                    )
                }
                controller.setZygiskStatus(next)
            }
        )
    }

    var showResetAllDialog by remember { mutableStateOf(false) }

    TextButton(
        text = "一键重置全部模板数据",
        colors = hyperDestructiveTextButtonColors(),
        onClick = {
            haptics.tap()
            showResetAllDialog = true
        },
        modifier = Modifier.fillMaxWidth()
    )

    HyperConfirmDialog(
        show = showResetAllDialog,
        title = "重置全部模板数据？",
        summary = "将清空所有本地调试模拟状态与模板缓存数据，恢复初始状态。",
        confirmText = "确认重置",
        risk = HyperDialogRisk.Danger,
        onDismiss = { showResetAllDialog = false },
        onConfirm = {
            showResetAllDialog = false
            controller.resetAll()
        }
    )
}

@Composable
private fun DebugToggleChip(
    label: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    val bg = if (checked) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer
    val fg = if (checked) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .springPressClickable(scaleDown = 0.92f, onClick = onClick)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp)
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
private fun DebugActionChip(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isPrimary) MiuixTheme.colorScheme.secondaryContainer else MiuixTheme.colorScheme.primaryContainer
    val fg = if (isPrimary) MiuixTheme.colorScheme.onSecondaryContainer else MiuixTheme.colorScheme.onPrimaryContainer
    Box(
        modifier = Modifier
            .springPressClickable(scaleDown = 0.92f, onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

private fun zygiskStateLabel(state: ZygiskStatusModel): String = when (state) {
    ZygiskStatusModel.ACTIVE -> "在线"
    ZygiskStatusModel.VERSION_MISMATCH -> "版本不匹配"
    ZygiskStatusModel.ERROR -> "异常"
    ZygiskStatusModel.NOT_INSTALLED -> "未安装"
}
