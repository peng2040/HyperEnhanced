package com.hyper.enhanced.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏图标按钮底座：强制 >= 44.dp 触控热区，并内置单次 tap 触觉反馈。
 */
@Composable
fun HyperTopBarIconButton(
    symbol: VariableSymbol,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: Dp = 22.dp,
    tint: Color = MiuixTheme.colorScheme.onBackground,
    iconModifier: Modifier = Modifier
) {
    val haptics = rememberHyperHaptics()
    IconButton(
        onClick = {
            haptics.tap()
            onClick()
        },
        enabled = enabled,
        minWidth = 44.dp,
        minHeight = 44.dp,
        modifier = modifier
    ) {
        Symbol(
            symbol = symbol,
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier.size(iconSize)
        )
    }
}

/**
 * 标准顶栏返回按钮。
 */
@Composable
fun HyperTopBarBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "返回"
) {
    HyperTopBarIconButton(
        symbol = MiuixIcons.Symbol.Back,
        contentDescription = contentDescription,
        onClick = onBack,
        iconSize = 22.dp,
        modifier = modifier
    )
}

/**
 * 标准顶栏刷新按钮：内置 900ms 线性旋转忙态动画与 tap 触觉反馈。
 */
@Composable
fun HyperTopBarRefreshButton(
    isBusy: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = !isBusy,
    contentDescription: String = "刷新"
) {
    val rotation = if (isBusy) {
        val infiniteTransition = rememberInfiniteTransition(label = "topBarRefreshSpin")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "topBarRefreshAngle"
        ).value
    } else {
        0f
    }
    HyperTopBarIconButton(
        symbol = MiuixIcons.Symbol.Refresh,
        contentDescription = contentDescription,
        onClick = onRefresh,
        enabled = enabled,
        iconSize = 21.dp,
        iconModifier = Modifier.graphicsLayer { rotationZ = rotation },
        modifier = modifier
    )
}

/**
 * 封装 MIUIX ArrowPreference，统一内置单次 tap 触觉反馈，避免业务页重复手写。
 */
@Composable
fun HyperArrowPreference(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
    endActions: @Composable RowScope.() -> Unit = {}
) {
    val haptics = rememberHyperHaptics()
    ArrowPreference(
        title = title,
        summary = summary,
        enabled = enabled,
        startAction = startAction,
        endActions = endActions,
        modifier = modifier,
        onClick = {
            haptics.tap()
            onClick()
        }
    )
}

enum class HyperDialogRisk {
    Normal,
    Warning,
    Danger
}

/**
 * 标准 2 按钮等宽确认弹窗（左固定取消、右按风险分级着色并自动触发对应触觉反馈）。
 */
@Composable
fun HyperConfirmDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    confirmText: String,
    cancelText: String = "取消",
    risk: HyperDialogRisk = HyperDialogRisk.Normal,
    useRejectHaptic: Boolean = risk == HyperDialogRisk.Danger,
    confirmEnabled: Boolean = true,
    imeAware: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val confirmColors = when (risk) {
        HyperDialogRisk.Normal -> ButtonDefaults.textButtonColorsPrimary()
        HyperDialogRisk.Warning -> hyperWarningTonalTextButtonColors()
        HyperDialogRisk.Danger -> hyperDestructiveTextButtonColors()
    }
    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Row(
            modifier = (if (imeAware) Modifier.imePadding() else Modifier).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = cancelText,
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = confirmText,
                colors = confirmColors,
                enabled = confirmEnabled,
                onClick = {
                    if (useRejectHaptic) {
                        haptics.reject()
                    } else {
                        haptics.confirm()
                    }
                    onConfirm()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }
}

@Immutable
data class HyperDialogAction(
    val text: String,
    val risk: HyperDialogRisk? = null,
    val enabled: Boolean = true,
    val useRejectHaptic: Boolean = risk == HyperDialogRisk.Danger,
    val onClick: () -> Unit
)

/**
 * 标准 3+ 按钮等宽通栏竖排弹窗，彻底杜绝「上 1 下 2」或「上 2 下 1」锯齿排布。
 */
@Composable
fun HyperVerticalActionDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    actions: List<HyperDialogAction>,
    imeAware: Boolean = false,
    onDismiss: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = (if (imeAware) Modifier.imePadding() else Modifier).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            actions.forEach { action ->
                val colors = when (action.risk) {
                    HyperDialogRisk.Normal -> ButtonDefaults.textButtonColorsPrimary()
                    HyperDialogRisk.Warning -> hyperWarningTonalTextButtonColors()
                    HyperDialogRisk.Danger -> hyperDestructiveTextButtonColors()
                    null -> ButtonDefaults.textButtonColors()
                }
                TextButton(
                    text = action.text,
                    colors = colors,
                    enabled = action.enabled,
                    onClick = {
                        when {
                            action.risk == null -> Unit
                            action.useRejectHaptic -> haptics.reject()
                            else -> haptics.confirm()
                        }
                        action.onClick()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}

/**
 * 统一滑块设置行：标题 + 可选摘要 + 右侧数值与条件重置胶囊（>= 44.dp 热区、
 * 仅偏离默认值时显示 Refresh 图标并可点击重置）+ 带完整无障碍语义的 MIUIX Slider。
 */
@Composable
fun HyperSliderPreference(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    isModified: Boolean,
    defaultValueText: String,
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    stateDescriptionText: String = valueText,
    enabled: Boolean = true,
    steps: Int = 0,
    showKeyPoints: Boolean = false,
    keyPoints: List<Float>? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val haptics = rememberHyperHaptics()
    val titleColor = if (enabled) {
        MiuixTheme.colorScheme.onSurface
    } else {
        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val subColor = if (enabled) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.48f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline2,
                    color = titleColor
                )
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MiuixTheme.textStyles.footnote1,
                        color = subColor
                    )
                }
            }
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .springPressClickable(enabled = enabled && isModified, scaleDown = 0.92f) {
                        haptics.tick()
                        onReset()
                    }
                    .semantics(mergeDescendants = true) {
                        if (isModified) {
                            role = Role.Button
                            contentDescription = "当前 $valueText，点击重置为 $defaultValueText"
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
                    color = subColor
                )
                if (isModified) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = null,
                        tint = subColor.copy(alpha = subColor.alpha * 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            showKeyPoints = showKeyPoints,
            keyPoints = keyPoints,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = stateDescriptionText
                }
        )
    }
}
