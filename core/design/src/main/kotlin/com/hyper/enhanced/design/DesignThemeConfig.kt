package com.hyper.enhanced.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Pure design-layer theme mode decoupled from upper-layer persistence models.
 */
enum class DesignThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * Lightweight, immutable visual configuration consumed by `:core:design`.
 * Upper layers (`:data:api` / `:ui:shell`) map their domain preferences into this model.
 */
@Immutable
data class DesignThemeConfig(
    val themeMode: DesignThemeMode = DesignThemeMode.SYSTEM,
    val enableMonet: Boolean = true,
    val monetKeyColorIndex: Int = DEFAULT_MONET_KEY_COLOR_INDEX,
    val monetPaletteStyle: Int = DEFAULT_MONET_PALETTE_STYLE,
    val monetColorSpec: Int = DEFAULT_MONET_COLOR_SPEC,
    val enableBlur: Boolean = true,
    val enableLiquidGlass: Boolean = true,
    val uiScalePercent: Int = DEFAULT_UI_SCALE_PERCENT
) {
    /**
     * Returns a copy with all numeric indices and scale percentages clamped to valid bounds.
     */
    fun normalized(): DesignThemeConfig = copy(
        monetKeyColorIndex = clampMonetKeyColorIndex(monetKeyColorIndex),
        monetPaletteStyle = clampMonetPaletteStyleIndex(monetPaletteStyle),
        monetColorSpec = clampMonetColorSpecIndex(monetColorSpec),
        uiScalePercent = clampUiScalePercent(uiScalePercent)
    )

    /**
     * Density multiplier corresponding to the clamped [uiScalePercent].
     */
    fun uiScaleFactor(): Float = clampUiScalePercent(uiScalePercent) / 100f

    companion object {
        const val DEFAULT_MONET_KEY_COLOR_INDEX: Int = 0
        const val MIN_MONET_KEY_COLOR_INDEX: Int = 0
        const val MAX_MONET_KEY_COLOR_INDEX: Int = 7

        const val DEFAULT_MONET_PALETTE_STYLE: Int = 0
        const val MIN_MONET_PALETTE_STYLE: Int = 0

        const val DEFAULT_MONET_COLOR_SPEC: Int = 0
        const val MIN_MONET_COLOR_SPEC: Int = 0
        const val MAX_MONET_COLOR_SPEC: Int = 1

        const val DEFAULT_UI_SCALE_PERCENT: Int = 100
        const val MIN_UI_SCALE_PERCENT: Int = 85
        const val MAX_UI_SCALE_PERCENT: Int = 110

        val UI_SCALE_STEPS: List<Int> = listOf(85, 90, 95, 100, 105, 110)

        fun clampMonetKeyColorIndex(index: Int): Int =
            index.coerceIn(MIN_MONET_KEY_COLOR_INDEX, MAX_MONET_KEY_COLOR_INDEX)

        fun clampMonetPaletteStyleIndex(index: Int): Int =
            index.coerceAtLeast(MIN_MONET_PALETTE_STYLE)

        fun clampMonetColorSpecIndex(index: Int): Int =
            index.coerceIn(MIN_MONET_COLOR_SPEC, MAX_MONET_COLOR_SPEC)

        fun clampUiScalePercent(percent: Int): Int =
            percent.coerceIn(MIN_UI_SCALE_PERCENT, MAX_UI_SCALE_PERCENT)
    }
}

/**
 * Provides the active normalized [DesignThemeConfig] down the Compose hierarchy.
 */
val LocalHyperDesignConfig = staticCompositionLocalOf { DesignThemeConfig() }
