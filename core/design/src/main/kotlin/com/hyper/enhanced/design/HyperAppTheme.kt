package com.hyper.enhanced.design

import android.graphics.Color as AndroidColor
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

val HYPER_MONET_KEY_COLORS: List<Pair<String, Color>> = listOf(
    "澎湃蓝" to Color(0xFF3482FF),
    "翡翠绿" to Color(0xFF36D167),
    "莫奈紫" to Color(0xFF7C4DFF),
    "暖琥珀" to Color(0xFFFFB21D),
    "活力橙" to Color(0xFFFF5722),
    "玫瑰粉" to Color(0xFFE91E63),
    "湖水青" to Color(0xFF00BCD4)
)

val HYPER_MONET_KEY_COLOR_LABELS: List<String> =
    listOf("跟随系统壁纸") + HYPER_MONET_KEY_COLORS.map { it.first }

val HYPER_MONET_SPEC_2025_STYLES: Set<ThemePaletteStyle> = setOf(
    ThemePaletteStyle.TonalSpot,
    ThemePaletteStyle.Neutral,
    ThemePaletteStyle.Vibrant,
    ThemePaletteStyle.Expressive
)

fun monetPaletteStyleLabel(style: ThemePaletteStyle): String = when (style) {
    ThemePaletteStyle.TonalSpot -> "柔和自然 (TonalSpot)"
    ThemePaletteStyle.Neutral -> "中性克制 (Neutral)"
    ThemePaletteStyle.Vibrant -> "鲜活明快 (Vibrant)"
    ThemePaletteStyle.Expressive -> "富有表现力 (Expressive)"
    ThemePaletteStyle.Rainbow -> "彩虹渐变 (Rainbow)"
    ThemePaletteStyle.FruitSalad -> "水果沙拉 (FruitSalad)"
    ThemePaletteStyle.Monochrome -> "极简黑白 (Monochrome)"
    ThemePaletteStyle.Fidelity -> "高保真 (Fidelity)"
    ThemePaletteStyle.Content -> "内容契合 (Content)"
    ThemePaletteStyle.Cmf -> "CMF"
}

fun resolveMonetKeyColor(index: Int): Color? {
    if (index <= 0) return null
    return HYPER_MONET_KEY_COLORS.getOrNull(index - 1)?.second
}

fun resolveMonetPaletteStyle(index: Int): ThemePaletteStyle {
    return ThemePaletteStyle.entries.getOrNull(index) ?: ThemePaletteStyle.TonalSpot
}

fun resolveMonetColorSpec(index: Int): ThemeColorSpec {
    return ThemeColorSpec.entries.getOrNull(index) ?: ThemeColorSpec.Spec2021
}

fun Window.disableSystemBarContrastEnforced() {
    // minSdk=35（Android 15+）起系统不再强制对状态栏施加对比度保护层，仅需关闭导航栏对比度强制
    isNavigationBarContrastEnforced = false
}

@Composable
fun HyperAppTheme(
    config: DesignThemeConfig,
    applySystemBars: Boolean = true,
    content: @Composable () -> Unit
) {
    val normalized = remember(config) { config.normalized() }
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (normalized.themeMode) {
        DesignThemeMode.DARK -> true
        DesignThemeMode.LIGHT -> false
        DesignThemeMode.SYSTEM -> systemDark
    }

    val colorSchemeMode = when (normalized.themeMode) {
        DesignThemeMode.SYSTEM -> if (normalized.enableMonet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        DesignThemeMode.LIGHT -> if (normalized.enableMonet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        DesignThemeMode.DARK -> if (normalized.enableMonet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    }
    val keyColor = remember(normalized.enableMonet, normalized.monetKeyColorIndex) {
        if (normalized.enableMonet) resolveMonetKeyColor(normalized.monetKeyColorIndex) else null
    }
    val paletteStyle = remember(normalized.monetPaletteStyle) {
        resolveMonetPaletteStyle(normalized.monetPaletteStyle)
    }
    val colorSpec = remember(normalized.monetColorSpec) {
        resolveMonetColorSpec(normalized.monetColorSpec)
    }
    val themeController = remember(colorSchemeMode, keyColor, colorSpec, paletteStyle) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = keyColor,
            colorSpec = colorSpec,
            paletteStyle = paletteStyle
        )
    }

    val activity = LocalContext.current as? ComponentActivity
    LaunchedEffect(activity, effectiveDark, applySystemBars) {
        if (!applySystemBars) return@LaunchedEffect
        activity?.let { act ->
            val barStyle = if (effectiveDark) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
            act.enableEdgeToEdge(
                statusBarStyle = barStyle,
                navigationBarStyle = barStyle
            )
            act.window.disableSystemBarContrastEnforced()
        }
    }

    val baseDensity = LocalDensity.current
    val scale = normalized.uiScaleFactor()
    val scaledDensity = remember(baseDensity, scale, normalized.uiScalePercent) {
        if (normalized.uiScalePercent == DesignThemeConfig.DEFAULT_UI_SCALE_PERCENT) {
            baseDensity
        } else {
            Density(
                density = baseDensity.density * scale,
                fontScale = baseDensity.fontScale
            )
        }
    }

    CompositionLocalProvider(
        LocalHyperDesignConfig provides normalized,
        LocalDensity provides scaledDensity
    ) {
        MiuixTheme(
            controller = themeController,
            content = content
        )
    }
}
