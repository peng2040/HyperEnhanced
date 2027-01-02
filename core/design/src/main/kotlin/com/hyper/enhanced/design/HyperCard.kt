package com.hyper.enhanced.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class HyperCardSurfaceStyle {
    Standard,
    Frosted,
    Warning,
    Danger
}

/**
 * 项目自研纯 Compose 卡片容器（零 MIUIX `Card` 套壳，**不强行追加 `fillMaxWidth()`**）。
 *
 * 视觉特征：
 * - 默认 `16.dp` 圆角与 `surfaceContainer` 底色（支持 `Standard` / `Frosted` / `Warning` / `Danger` 四种材质）
 * - 默认常驻 `0.5.dp` 极细描边（浅色 `6%` 黑 / 深色 `8%` 白）；`Warning` / `Danger` 使用 `1.dp` 语义警示描边
 * - `selected = true` 时优先切换为 `1.5.dp` 主题主色描边
 */
@Composable
fun HyperCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    cornerRadius: Dp = 16.dp,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    style: HyperCardSurfaceStyle = HyperCardSurfaceStyle.Standard,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    clickRole: Role? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val bgColor = when (style) {
        HyperCardSurfaceStyle.Standard -> MiuixTheme.colorScheme.surfaceContainer
        HyperCardSurfaceStyle.Frosted -> MiuixTheme.colorScheme.surfaceContainer.copy(
            alpha = if (isDark) 0.76f else 0.82f
        )
        HyperCardSurfaceStyle.Warning -> if (isDark) Color(0xFF2D2212) else Color(0xFFFFF6E6)
        HyperCardSurfaceStyle.Danger -> if (isDark) Color(0xFF2E171A) else Color(0xFFFDF0F1)
    }
    val borderWidth = when {
        selected -> 1.5.dp
        style == HyperCardSurfaceStyle.Warning || style == HyperCardSurfaceStyle.Danger -> 1.dp
        else -> 0.5.dp
    }
    val borderColor = when {
        selected -> MiuixTheme.colorScheme.primary
        style == HyperCardSurfaceStyle.Warning -> if (isDark) {
            Color(0xFFF5B94C).copy(alpha = 0.32f)
        } else {
            Color(0xFFB45309).copy(alpha = 0.28f)
        }
        style == HyperCardSurfaceStyle.Danger -> if (isDark) {
            Color(0xFFFF8A90).copy(alpha = 0.32f)
        } else {
            Color(0xFFD93025).copy(alpha = 0.28f)
        }
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.06f)
    }

    val semanticModifier = if (selected) {
        modifier.semantics { this.semanticsSelected = true }
    } else {
        modifier
    }
    val baseModifier = semanticModifier
        .clip(shape)
        .background(bgColor, shape)
        .border(width = borderWidth, color = borderColor, shape = shape)
    val interactiveModifier = if (onClick != null) {
        baseModifier.clickable(role = clickRole, onClick = onClick)
    } else {
        baseModifier
    }

    Column(
        modifier = interactiveModifier.padding(insideMargin),
        content = content
    )
}

/**
 * 专用双列等宽等高卡片行容器。
 *
 * 从组件层锁定 `IntrinsicSize.Min` + 双列 `weight(1f).fillMaxHeight()`，
 * 彻底杜绝同级模块卡片「一上一下」堆叠或不等高错位。
 */
@Composable
fun HyperEqualWidthCardRow(
    modifier: Modifier = Modifier.fillMaxWidth(),
    horizontalPadding: Dp = 12.dp,
    spacing: Dp = 10.dp,
    left: @Composable BoxScope.() -> Unit,
    right: @Composable BoxScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            content = left
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            content = right
        )
    }
}

@Composable
fun Modifier.hyperInputSurface(cornerRadius: Dp = 14.dp): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(MiuixTheme.colorScheme.surfaceContainerHigh, shape)
}
