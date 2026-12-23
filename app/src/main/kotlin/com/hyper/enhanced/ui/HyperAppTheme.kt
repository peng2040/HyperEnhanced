package com.hyper.enhanced.ui

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.ModulePreferences
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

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
    val themeController = remember(colorSchemeMode) { ThemeController(colorSchemeMode) }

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
            act.window.isStatusBarContrastEnforced = false
            act.window.isNavigationBarContrastEnforced = false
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
