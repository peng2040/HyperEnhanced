package com.hyper.enhanced.ui.shell.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.data.api.SystemlessMountEntryView
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val BACKEND_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
internal fun SystemlessBackendScreen(
    state: SystemlessBackendView,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onApplyMounts: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    var showApplyConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(260L)
        onRefresh()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "后端模块管理",
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onBack()
                            }
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Back,
                                contentDescription = "返回",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    actions = {
                        val refreshRotation = if (state.isBusy) {
                            val infiniteTransition = rememberInfiniteTransition(label = "backendRefreshSpin")
                            infiniteTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 900, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "backendRefreshAngle"
                            ).value
                        } else {
                            0f
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onRefresh()
                            },
                            enabled = !state.isBusy
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "刷新",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = refreshRotation }
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { HyperSmallTitle(text = "HE-systemless-API 健康总览") }

            item {
                val healthCardStyle = when (state.zygisk.state) {
                    ZygiskStatusModel.ERROR, ZygiskStatusModel.VERSION_MISMATCH -> HyperCardSurfaceStyle.Danger
                    else -> HyperCardSurfaceStyle.Standard
                }
                HyperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    style = healthCardStyle
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.moduleName.ifBlank { "HE-systemless-API" },
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (state.moduleInstalled) {
                                        "ID: ${state.moduleId.ifBlank { "he_systemless_api" }} · ${state.moduleVersion} (${state.moduleVersionCode})"
                                    } else {
                                        "未检测到已安装的 KernelSU 模块"
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            HyperStatusBadge(
                                text = if (state.moduleInstalled) "已安装" else "未安装",
                                containerColor = if (state.moduleInstalled) {
                                    MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MiuixTheme.colorScheme.error.copy(alpha = 0.14f)
                                },
                                contentColor = if (state.moduleInstalled) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.error
                                }
                            )
                        }

                        if (!state.moduleInstalled) {
                            Text(
                                text = "请在 KernelSU 管理器中刷入 HE-systemless-API-*.zip 并重启设备，以启用声明式分区覆写与双运行时 Zygisk 后端。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }

                        StatusKeyValueRow(
                            label = "Zygisk 运行时",
                            value = when (state.zygisk.state) {
                                ZygiskStatusModel.ACTIVE -> "已激活 (API v${state.zygisk.apiVersion})"
                                ZygiskStatusModel.VERSION_MISMATCH -> "版本不匹配 (API v${state.zygisk.apiVersion})"
                                ZygiskStatusModel.ERROR -> "异常：${state.zygisk.error ?: "未知错误"}"
                                ZygiskStatusModel.NOT_INSTALLED -> "未激活"
                            }
                        )
                        if (state.zygisk.runtimes.isNotEmpty()) {
                            StatusKeyValueRow(
                                label = "双运行时",
                                value = state.zygisk.runtimes.joinToString(", ")
                            )
                        }
                        if (state.zygisk.loadedTargets.isNotEmpty()) {
                            StatusKeyValueRow(
                                label = "已加载目标",
                                value = state.zygisk.loadedTargets.joinToString(", ")
                            )
                        }
                        if (state.zygisk.timestampMs > 0L) {
                            StatusKeyValueRow(
                                label = "心跳时间",
                                value = BACKEND_TIME_FMT.format(Instant.ofEpochMilli(state.zygisk.timestampMs))
                            )
                        }
                        if (!state.error.isNullOrBlank()) {
                            Text(
                                text = state.error.orEmpty(),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item { HyperSmallTitle(text = "Systemless 挂载状态（mounts.d）") }

            item {
                HyperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    style = HyperCardSurfaceStyle.Warning
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.mountEntries.isEmpty()) {
                            Text(
                                text = "当前没有已声明的挂载规则。",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        } else {
                            state.mountEntries.forEachIndexed { idx, entry ->
                                if (idx > 0) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                }
                                MountEntryBlock(entry)
                            }
                        }

                        if (state.mountStatusTsMs > 0L) {
                            StatusKeyValueRow(
                                label = "状态更新时间",
                                value = BACKEND_TIME_FMT.format(Instant.ofEpochMilli(state.mountStatusTsMs))
                            )
                        }

                        TextButton(
                            text = if (state.isBusy) "处理中…" else "立即应用全部挂载 (apply)",
                            onClick = {
                                haptics.tap()
                                showApplyConfirm = true
                            },
                            enabled = state.moduleInstalled && !state.isBusy,
                            colors = hyperWarningTonalTextButtonColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        )
                    }
                }
            }
        }
        }

        OverlayDialog(
            show = showApplyConfirm,
            title = "立即应用全部挂载？",
            summary = "将重新执行 HE-systemless-API 的 mounts.d 挂载规则（apply）。请确认规则配置无误后再继续。",
            onDismissRequest = { showApplyConfirm = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showApplyConfirm = false },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
                TextButton(
                    text = "确认应用",
                    colors = hyperWarningTonalTextButtonColors(),
                    onClick = {
                        haptics.confirm()
                        showApplyConfirm = false
                        onApplyMounts()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}

@Composable
private fun MountEntryBlock(entry: SystemlessMountEntryView) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${entry.id} (${entry.mode})",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HyperStatusBadge(
                text = if (entry.active) entry.fsType.ifBlank { "已挂载" } else entry.status,
                containerColor = if (entry.active) {
                    MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)
                },
                contentColor = if (entry.active) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                }
            )
        }
        Text(
            text = entry.target,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (entry.error.isNotBlank()) {
            Text(
                text = entry.error,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.error
            )
        }
    }
}

@Composable
internal fun StatusKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Text(
            text = value,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
