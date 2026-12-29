package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.ThemePrefs
import com.hyper.enhanced.design.DesignThemeConfig
import com.hyper.enhanced.design.DesignThemeMode

fun AppThemeMode.toDesignThemeMode(): DesignThemeMode = when (this) {
    AppThemeMode.SYSTEM -> DesignThemeMode.SYSTEM
    AppThemeMode.LIGHT -> DesignThemeMode.LIGHT
    AppThemeMode.DARK -> DesignThemeMode.DARK
}

fun ThemePrefs.toDesignThemeConfig(): DesignThemeConfig = DesignThemeConfig(
    themeMode = themeMode.toDesignThemeMode(),
    enableMonet = enableMonet,
    monetKeyColorIndex = monetKeyColorIndex,
    monetPaletteStyle = monetPaletteStyle,
    monetColorSpec = monetColorSpec,
    enableBlur = enableBlur,
    enableLiquidGlass = enableLiquidGlass,
    uiScalePercent = uiScalePercent
).normalized()

fun ModulePreferences.toDesignThemeConfig(): DesignThemeConfig = theme.toDesignThemeConfig()
