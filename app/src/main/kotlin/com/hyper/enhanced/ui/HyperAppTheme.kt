package com.hyper.enhanced.ui

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.ModulePreferences
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

internal val HYPER_MONET_KEY_COLORS: List<Pair<String, Color>> = listOf(
    "澎湃蓝" to Color(0xFF3482FF),
    "翡翠绿" to Color(0xFF36D167),
    "莫奈紫" to Color(0xFF7C4DFF),
    "暖琥珀" to Color(0xFFFFB21D),
    "活力橙" to Color(0xFFFF5722),
    "玫瑰粉" to Color(0xFFE91E63),
    "湖水青" to Color(0xFF00BCD4)
)

internal val HYPER_MONET_KEY_COLOR_LABELS: List<String> =
    listOf("跟随系统壁纸") + HYPER_MONET_KEY_COLORS.map { it.first }

internal val HYPER_MONET_SPEC_2025_STYLES: Set<ThemePaletteStyle> = setOf(
    ThemePaletteStyle.TonalSpot,
    ThemePaletteStyle.Neutral,
    ThemePaletteStyle.Vibrant,
    ThemePaletteStyle.Expressive
)

internal fun monetPaletteStyleLabel(style: ThemePaletteStyle): String = when (style) {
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

internal fun resolveMonetKeyColor(index: Int): Color? {
    if (index <= 0) return null
    return HYPER_MONET_KEY_COLORS.getOrNull(index - 1)?.second
}

internal fun resolveMonetPaletteStyle(index: Int): ThemePaletteStyle {
    return ThemePaletteStyle.entries.getOrNull(index) ?: ThemePaletteStyle.TonalSpot
}

internal fun resolveMonetColorSpec(index: Int): ThemeColorSpec {
    return ThemeColorSpec.entries.getOrNull(index) ?: ThemeColorSpec.Spec2021
}

internal fun Window.disableSystemBarContrastEnforced() {
    // Android 15 (API 35) 起系统不再强制对状态栏施加对比度保护层；minSdk=34 需在 API 34 上保留该设置
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        @Suppress("DEPRECATION")
        isStatusBarContrastEnforced = false
    }
    isNavigationBarContrastEnforced = false
}

@Composable
fun HyperAppTheme(
    prefs: ModulePreferences,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val colorSchemeMode = when (prefs.themeMode) {
        AppThemeMode.SYSTEM -> if (prefs.enableMonet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        AppThemeMode.LIGHT -> if (prefs.enableMonet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        AppThemeMode.DARK -> if (prefs.enableMonet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    }
    val keyColor = remember(prefs.enableMonet, prefs.monetKeyColorIndex) {
        if (prefs.enableMonet) resolveMonetKeyColor(prefs.monetKeyColorIndex) else null
    }
    val paletteStyle = remember(prefs.monetPaletteStyle) {
        resolveMonetPaletteStyle(prefs.monetPaletteStyle)
    }
    val colorSpec = remember(prefs.monetColorSpec) {
        resolveMonetColorSpec(prefs.monetColorSpec)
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
    SideEffect {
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
    val scale = prefs.uiScalePercent.coerceIn(85, 110) / 100f
    val scaledDensity = remember(baseDensity, scale) {
        if (prefs.uiScalePercent == 100) {
            baseDensity
        } else {
            Density(
                density = baseDensity.density * scale,
                fontScale = baseDensity.fontScale
            )
        }
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MiuixTheme(
            controller = themeController,
            content = content
        )
    }
}
