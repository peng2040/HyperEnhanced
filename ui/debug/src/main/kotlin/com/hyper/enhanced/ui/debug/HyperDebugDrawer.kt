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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.TemplateDebugController
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.design.HyperCeilerCard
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
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DEBUG_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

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
 * Dual-mode unified debug drawer with zero dependency on `:platform:diagnostics`,
 * `:core:root`, or `:features:*`.
 *
 * - `:app-ui` mode: pass a non-null [debugController] to enable scenario switching,
 *   per-host fault injection, scope toggles, Rust Runtime toggle, mock logs,
 *   "Bridge 5 弹窗直通车", and one-tap reset.
 * - `:app` mode: pass `debugController = null` and real [diagnostics] for read-only
 *   health breakdown, scope diff, redacted log stream, root audit records, and copy action.
 */
@Composable
fun HyperDebugDrawer(
    diagnostics: DiagnosticsViewSnapshot,
    onDismiss: () -> Unit,
    onCopyRedactedReport: (String) -> Unit,
    debugController: TemplateDebugController? = null,
    onOpenBridgeSheet: ((DebugBridgeSheetTarget) -> Unit)? = null,
    floatingTriggerVisible: Boolean? = null,
    onToggleFloatingTrigger: ((Boolean) -> Unit)? = null,
    onResetUnitCircuitBreaker: ((String) -> Unit)? = null
) {
    val haptics = rememberHyperHaptics()
    val isTemplateMode = debugController != null
    val title = if (isTemplateMode) "UI 预览与模板调试" else "诊断与健康面板"
    val subtitle = if (isTemplateMode) {
        "纯内存模板驱动 · 实时切换场景、注入故障与直通 Bridge 弹窗"
    } else {
        "只读诊断视图 · 宿主健康明细、性能熔断、Zygisk 探针与脱敏日志"
    }

    NativePickerSheetFrame(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss
    ) {
        if (floatingTriggerVisible != null && onToggleFloatingTrigger != null) {
            HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                HyperSwitchPreference(
                    title = "显示右下角调试悬浮按钮",
                    summary = "截图或录屏时可临时隐藏，后续仍可从设置页随时拉起本抽屉",
                    checked = floatingTriggerVisible,
                    onCheckedChange = onToggleFloatingTrigger
                )
            }
        }

        if (debugController != null) {
            TemplateControlsSection(
                controller = debugController,
                diagnostics = diagnostics,
                onOpenBridgeSheet = onOpenBridgeSheet,
                onDismissDrawer = onDismiss
            )
        }

        ReadOnlyDiagnosticsSection(
            diagnostics = diagnostics,
            onCopyRedactedReport = {
                haptics.confirm()
                onCopyRedactedReport(diagnostics.redactedReportText)
            },
            onResetUnitCircuitBreaker = onResetUnitCircuitBreaker ?: debugController?.let { ctrl ->
                { unitId ->
                    haptics.confirm()
                    ctrl.resetUnitCircuitBreaker(unitId)
                }
            }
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
    HyperCeilerCard(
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
        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
    HyperCeilerCard(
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
    HyperCeilerCard(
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
    HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
        ArrowPreference(
            title = "追加模拟脱敏日志",
            summary = "写入一条含 Bearer token 与用户路径的测试日志以验证脱敏",
            onClick = {
                haptics.tap()
                controller.appendMockLog(
                    level = "WARN",
                    tag = "MockBridge",
                    message = "请求 /data/user/0/com.miui.voiceassist/cache Authorization: Bearer demo_secret_12345"
                )
            }
        )
        ArrowPreference(
            title = "清空日志缓冲并留痕",
            summary = "测试清空后自动写入首条「日志缓冲已清空」审计记录",
            onClick = {
                haptics.confirm()
                controller.clearLogsWithAudit(source = "debug_drawer", reason = "drawer_quick_clear")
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

    OverlayDialog(
        show = showResetAllDialog,
        title = "重置全部模板数据？",
        summary = "将清空所有本地调试模拟状态与模板缓存数据，恢复初始状态。",
        onDismissRequest = { showResetAllDialog = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showResetAllDialog = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认重置",
                colors = hyperDestructiveTextButtonColors(),
                onClick = {
                    showResetAllDialog = false
                    haptics.confirm()
                    controller.resetAll()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReadOnlyDiagnosticsSection(
    diagnostics: DiagnosticsViewSnapshot,
    onCopyRedactedReport: () -> Unit,
    onResetUnitCircuitBreaker: ((String) -> Unit)? = null
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    SmallTitle(text = "环境摘要")
    HyperCeilerCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Root: ${if (diagnostics.rootGranted) "已授权" else "未授权"} · LSPosed: ${if (diagnostics.lsposedActive) "已激活" else "未激活"} · Rust Runtime: ${if (diagnostics.rustRuntimeActive) diagnostics.rustRuntimeVersion.ifBlank { "在线" } else "离线"}",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = buildString {
                    append("Zygisk 后端：${zygiskStateLabel(diagnostics.zygiskStatus.state)}")
                    if (diagnostics.zygiskStatus.moduleVersion.isNotBlank()) {
                        append(" · ${diagnostics.zygiskStatus.moduleVersion}")
                    }
                    if (diagnostics.zygiskStatus.apiVersion > 0) {
                        append(" (API v${diagnostics.zygiskStatus.apiVersion})")
                    }
                    if (diagnostics.zygiskStatus.loadedTargets.isNotEmpty()) {
                        append(" · 目标 ${diagnostics.zygiskStatus.loadedTargets.joinToString(",")}")
                    }
                },
                style = MiuixTheme.textStyles.footnote2,
                color = when (diagnostics.zygiskStatus.state) {
                    ZygiskStatusModel.ACTIVE -> if (isDark) Color(0xFF4ADE80) else Color(0xFF1E7E34)
                    ZygiskStatusModel.VERSION_MISMATCH -> if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309)
                    ZygiskStatusModel.ERROR -> if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                    ZygiskStatusModel.NOT_INSTALLED -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                }
            )
            if (!diagnostics.zygiskStatus.error.isNullOrBlank()) {
                Text(
                    text = "Zygisk 错误：${diagnostics.zygiskStatus.error}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                )
            }
            Text(
                text = if (diagnostics.missingScopes.isEmpty()) {
                    "作用域比对：全部追踪宿主均已勾选"
                } else {
                    "缺失作用域：${diagnostics.missingScopes.joinToString("、")}"
                },
                style = MiuixTheme.textStyles.footnote2,
                color = if (diagnostics.missingScopes.isEmpty()) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                }
            )
            if (diagnostics.conflictModules.isNotEmpty()) {
                Text(
                    text = "冲突模块：${diagnostics.conflictModules.entries.joinToString("；") { "${it.key} (${it.value})" }}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309)
                )
            }
        }
    }

    SmallTitle(text = "宿主健康明细 · ${diagnostics.hostRows.size}")
    HyperCeilerCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        if (diagnostics.hostRows.isEmpty()) {
            Text(
                text = "暂无宿主健康采样数据",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                diagnostics.hostRows.forEach { row ->
                    val (bg, fg) = healthStateColors(row.state, isDark)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${row.displayName} (${row.packageName})",
                                    style = MiuixTheme.textStyles.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val scopeText = when (row.inScope) {
                                    true -> "作用域已勾"
                                    false -> "作用域缺失"
                                    null -> "作用域未知"
                                }
                                Text(
                                    text = buildString {
                                        append(scopeText)
                                        if (row.versionLabel.isNotBlank()) {
                                            append(" · ${row.versionLabel}")
                                        }
                                        if (row.initCostMs != null) {
                                            append(" · ${row.initCostMs}ms")
                                        }
                                        if ((row.slowCalls ?: 0) > 0) {
                                            append(" · 慢调用 ${row.slowCalls}")
                                        }
                                    },
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (row.circuitBroken) {
                                    HyperStatusBadge(
                                        text = "熔断",
                                        containerColor = if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE),
                                        contentColor = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                                    )
                                }
                                HyperStatusBadge(
                                    text = row.state.name,
                                    containerColor = bg,
                                    contentColor = fg
                                )
                            }
                        }
                        row.units.forEach { unit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = buildString {
                                        append("${unit.unitId} [${unit.state.name}]")
                                        if (unit.initCostMs != null) append(" ${unit.initCostMs}ms")
                                        if ((unit.slowCalls ?: 0) > 0) append(" slow=${unit.slowCalls}")
                                        if (unit.circuitBroken == true) append(" 熔断")
                                    },
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (unit.circuitBroken == true) {
                                        if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (unit.circuitBroken == true && onResetUnitCircuitBreaker != null) {
                                    DebugActionChip(
                                        label = "重置熔断",
                                        isPrimary = false,
                                        onClick = { onResetUnitCircuitBreaker(unit.unitId) }
                                    )
                                }
                            }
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
    }

    SmallTitle(text = "脱敏日志流水 · ${diagnostics.logEntries.size}")
    HyperCeilerCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        if (diagnostics.logEntries.isEmpty()) {
            Text(
                text = "暂无日志",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                diagnostics.logEntries.takeLast(12).forEach { log ->
                    val ts = DEBUG_TIME_FORMAT.format(Instant.ofEpochMilli(log.timestampMs))
                    Text(
                        text = "$ts [${log.level}] ${log.tag}: ${log.message}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }

    SmallTitle(text = "Root 审计记录 · ${diagnostics.auditEntries.size}")
    HyperCeilerCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(12.dp)
    ) {
        if (diagnostics.auditEntries.isEmpty()) {
            Text(
                text = "暂无审计记录",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                diagnostics.auditEntries.takeLast(10).forEach { audit ->
                    val ts = DEBUG_TIME_FORMAT.format(Instant.ofEpochMilli(audit.timestampMs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (audit.allowed) Color(0xFF28A745) else Color(0xFFD93025)
                                )
                        )
                        Text(
                            text = "$ts ${audit.callerId} → ${audit.action}(${audit.target})" +
                                if (audit.detail.isNotBlank()) " · ${audit.detail}" else "",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    TextButton(
        text = "复制脱敏诊断报告",
        colors = ButtonDefaults.textButtonColorsPrimary(),
        onClick = onCopyRedactedReport,
        modifier = Modifier.fillMaxWidth()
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

private fun healthStateColors(state: HookHealthState, isDark: Boolean): Pair<Color, Color> = when (state) {
    HookHealthState.OK -> if (isDark) Color(0xFF1D3D27) to Color(0xFF4ADE80) else Color(0xFFE6F4EA) to Color(0xFF1E7E34)
    HookHealthState.PARTIAL -> if (isDark) Color(0xFF362814) to Color(0xFFF5B94C) else Color(0xFFFFF4E2) to Color(0xFFB45309)
    HookHealthState.FAILED -> if (isDark) Color(0xFF3F1D21) to Color(0xFFFF8A90) else Color(0xFFFDECEE) to Color(0xFFC62828)
    HookHealthState.UNKNOWN -> if (isDark) Color.White.copy(alpha = 0.10f) to Color.White.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.06f) to Color(0xFF6B7280)
}
