package com.hyper.enhanced.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButtonColors
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class HyperHeroIconKind {
    OK,
    PARTIAL,
    FAILED,
    DISABLED,
    LOADING
}

enum class HyperHeroVisualState {
    ACTIVE,
    PARTIAL,
    FAILED,
    DISABLED,
    LOADING
}

@Composable
fun HyperHeroWatermarkIcon(
    kind: HyperHeroIconKind,
    tint: Color,
    scale: Float,
    alpha: Float,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val spinRotation = if (kind == HyperHeroIconKind.LOADING) {
        val transition = rememberInfiniteTransition(label = "heroLoadingSpin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "heroLoadingAngle"
        )
        angle
    } else 0f

    val containerModifier = modifier
        .size(88.dp)
        .offset(x = 12.dp, y = 16.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }

    Box(
        modifier = containerModifier.border(width = 7.0.dp, color = tint, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when (kind) {
            HyperHeroIconKind.OK -> Symbol(
                symbol = MiuixIcons.Symbol.Ok,
                contentDescription = contentDescription,
                weight = SymbolWeights.Max,
                tint = tint,
                modifier = Modifier.size(48.dp)
            )
            HyperHeroIconKind.FAILED -> Symbol(
                symbol = MiuixIcons.Symbol.Close1,
                contentDescription = contentDescription,
                weight = SymbolWeights.Max,
                tint = tint,
                modifier = Modifier.size(48.dp)
            )
            HyperHeroIconKind.DISABLED -> Symbol(
                symbol = MiuixIcons.Symbol.Power,
                contentDescription = contentDescription,
                weight = SymbolWeights.Max,
                tint = tint,
                modifier = Modifier.size(48.dp)
            )
            HyperHeroIconKind.LOADING -> Symbol(
                symbol = MiuixIcons.Symbol.Refresh,
                contentDescription = contentDescription,
                weight = SymbolWeights.Max,
                tint = tint,
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer { rotationZ = spinRotation }
            )
            HyperHeroIconKind.PARTIAL -> Canvas(
                modifier = Modifier
                    .size(48.dp)
                    .semantics { this.contentDescription = contentDescription }
            ) {
                val centerX = size.width / 2f
                drawLine(
                    color = tint,
                    start = Offset(centerX, size.height * 0.22f),
                    end = Offset(centerX, size.height * 0.56f),
                    strokeWidth = 6.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = tint,
                    radius = 3.8.dp.toPx(),
                    center = Offset(centerX, size.height * 0.76f)
                )
            }
        }
    }
}

/**
 * Pure parameter-driven hero status card for host-app detail screens.
 * Contains no dependency on environment probes or domain preference models.
 */
@Composable
fun AppDetailHeroCard(
    visualState: HyperHeroVisualState,
    title: String,
    subtitle: String,
    onRefreshEnv: () -> Unit,
    onToggleAreaClick: () -> Unit,
    modifier: Modifier = Modifier,
    statusLabel: String? = null,
    toggleAreaContentDescription: String = "",
    statusHint: String? = null
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val isPartial = visualState == HyperHeroVisualState.PARTIAL
    val isFailed = visualState == HyperHeroVisualState.FAILED
    val isActive = visualState == HyperHeroVisualState.ACTIVE

    val iconKind = when (visualState) {
        HyperHeroVisualState.DISABLED -> HyperHeroIconKind.DISABLED
        HyperHeroVisualState.LOADING -> HyperHeroIconKind.LOADING
        HyperHeroVisualState.PARTIAL -> HyperHeroIconKind.PARTIAL
        HyperHeroVisualState.FAILED -> HyperHeroIconKind.FAILED
        HyperHeroVisualState.ACTIVE -> HyperHeroIconKind.OK
    }

    val heroContainer by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFF3F1D21)
            isFailed -> Color(0xFFFDECEE)
            isPartial && isDark -> Color(0xFF362814)
            isPartial -> Color(0xFFFFF4E2)
            isActive && isDark -> Color(0xFF1B3824)
            isActive -> Color(0xFFE6F4EA)
            else -> MiuixTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(280),
        label = "detailHeroContainer"
    )
    val heroTitleColor by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFFFECED)
            isFailed -> Color(0xFF5F1418)
            isPartial && isDark -> Color(0xFFFAF4EA)
            isPartial -> Color(0xFF4A3008)
            isActive && isDark -> Color(0xFFF4F8F5)
            isActive -> Color(0xFF123821)
            else -> MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "detailHeroTitleColor"
    )
    val heroSubContent by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFE5B5B9)
            isFailed -> Color(0xFF8C2D32)
            isPartial && isDark -> Color(0xFFD6C8B4)
            isPartial -> Color(0xFF755A32)
            isActive && isDark -> Color(0xFFC4D6CA)
            isActive -> Color(0xFF41634E)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "detailHeroSubContent"
    )
    val heroBadgeColor by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFFF6B73)
            isFailed -> Color(0xFFD93025)
            isPartial && isDark -> Color(0xFFE0A03B)
            isPartial -> Color(0xFFC87D14)
            isActive && isDark -> Color(0xFF30C45A)
            isActive -> Color(0xFF28A745)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "detailHeroBadgeColor"
    )
    val heroStatusBadgeBg by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0x38FF6B73)
            isFailed -> Color(0x21D93025)
            isPartial && isDark -> Color(0x38E0A03B)
            isPartial -> Color(0x26C87D14)
            isActive && isDark -> Color(0x3830C45A)
            isActive -> Color(0x2428A745)
            isDark -> Color(0x339A9AA0)
            else -> Color(0x246E6E73)
        },
        animationSpec = tween(280),
        label = "detailHeroStatusBadgeBg"
    )
    val heroStatusBadgeText by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFFF9AA0)
            isFailed -> Color(0xFFB71C1C)
            isPartial && isDark -> Color(0xFFF4C16B)
            isPartial -> Color(0xFF7A4700)
            isActive && isDark -> Color(0xFF6CE38C)
            isActive -> Color(0xFF145E26)
            isDark -> Color(0xFFC2C2C8)
            else -> Color(0xFF55555A)
        },
        animationSpec = tween(280),
        label = "detailHeroStatusBadgeText"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = when {
            isActive || isFailed -> 1.02f
            isPartial -> 0.98f
            else -> 0.94f
        },
        animationSpec = HyperMotion.SnappySpring,
        label = "detailHeroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = when {
            (isActive || isFailed) && isDark -> 0.90f
            isActive || isFailed -> 0.86f
            isPartial && isDark -> 0.86f
            isPartial -> 0.82f
            else -> 0.52f
        },
        animationSpec = HyperMotion.EffectSpring,
        label = "detailHeroWatermarkAlpha"
    )

    val haptics = rememberHyperHaptics()
    val hasExpandedArea = !statusHint.isNullOrBlank()
    val heroShape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f))
            .clip(heroShape)
            .background(heroContainer)
    ) {
        // Upper unified toggle area (cleanly clipped so large watermark never bleeds into hint below)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .heightIn(min = 82.dp)
                .clipToBounds()
                .springPressClickable(
                    scaleDown = 0.98f,
                    onClick = onToggleAreaClick
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = toggleAreaContentDescription
                }
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!statusLabel.isNullOrBlank()) {
                        HyperStatusBadge(
                            text = statusLabel,
                            containerColor = heroStatusBadgeBg,
                            contentColor = heroStatusBadgeText
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = heroSubContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
            ) {
                HyperHeroWatermarkIcon(
                    kind = iconKind,
                    tint = heroBadgeColor,
                    scale = watermarkScale,
                    alpha = watermarkAlpha,
                    contentDescription = "",
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }

        // Single concise status hint below when needed (tap to refresh environment)
        if (hasExpandedArea) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .height(0.75.dp)
                    .background(heroSubContent.copy(alpha = if (isDark) 0.18f else 0.14f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "刷新环境状态") {
                        haptics.tap()
                        onRefreshEnv()
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = statusHint,
                    style = MiuixTheme.textStyles.footnote1,
                    color = heroSubContent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun HyperStatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/**
 * High-severity irreversible action button colors (M3 Error: solid red fill, white text).
 */
@Composable
fun hyperDestructiveTextButtonColors(): TextButtonColors {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    return ButtonDefaults.textButtonColors(
        color = if (isDark) Color(0xFFE5484D) else Color(0xFFD93025),
        textColor = Color.White
    )
}

/**
 * Medium-severity recoverable destructive action button colors (M3 ErrorContainer: soft red fill, dark red text).
 */
@Composable
fun hyperWarningTonalTextButtonColors(): TextButtonColors {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    return ButtonDefaults.textButtonColors(
        color = if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE),
        textColor = if (isDark) Color(0xFFFF9AA0) else Color(0xFFB71C1C)
    )
}
