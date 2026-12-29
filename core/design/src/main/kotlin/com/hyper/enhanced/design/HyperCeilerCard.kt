/*
 * Card background fills, corner radii, and vertical highlight stroke gradients
 * adapted from HyperCeiler (https://github.com/ReChronoRain/HyperCeiler):
 *   - app/src/main/res/values/colors.xml (app_update_card_bg, app_update_text_border*)
 *   - app/src/main/res/values-night/colors.xml (app_update_card_bg = #1FFFFFFF)
 *   - app/src/main/res/values/styles.xml (AppUpdateCardStyle)
 *   - app/src/main/res/values/arrays.xml (app_update_card_stroke_gradient_colors_light)
 *   - app/src/main/res/values/dimens.xml (app_device_card_background_radius = 16dp)
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributors
 * Modified for HyperEnhanced Compose integration.
 * Licensed under GNU AGPL-3.0 (compatible with GPL-3.0 section 13).
 */
package com.hyper.enhanced.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class HyperCardSurfaceStyle {
    Standard,
    Frosted
}

@Composable
fun HyperCeilerCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    style: HyperCardSurfaceStyle = HyperCardSurfaceStyle.Standard,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = if (style == HyperCardSurfaceStyle.Frosted) {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.76f else 0.82f)
        )
    } else {
        CardDefaults.defaultColors()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cornerRadius,
        insideMargin = insideMargin,
        colors = colors,
        content = content
    )
}

@Composable
fun Modifier.hyperCeilerInputSurface(cornerRadius: Dp = 14.dp): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(MiuixTheme.colorScheme.surfaceContainerHigh, shape)
}

val HyperSwitchPreferenceInsideMargin = PaddingValues(
    start = 16.dp,
    top = 16.dp,
    end = 24.dp,
    bottom = 16.dp
)

@Composable
fun HyperSwitchPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    switchColors: SwitchColors = SwitchDefaults.switchColors(),
    insideMargin: PaddingValues = HyperSwitchPreferenceInsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true
) {
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    BasicComponent(
        modifier = modifier,
        insideMargin = insideMargin,
        title = title,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        endActions = {
            Switch(
                checked = checked,
                onCheckedChange = currentOnCheckedChange,
                enabled = enabled,
                colors = switchColors
            )
        },
        onClick = null,
        holdDownState = holdDownState,
        enabled = enabled
    )
}
