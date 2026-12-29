package com.hyper.enhanced.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

class DesignThemeConfigTest {

    @Test
    fun defaultsMatchBaseline() {
        val cfg = DesignThemeConfig()
        assertEquals(DesignThemeMode.SYSTEM, cfg.themeMode)
        assertEquals(true, cfg.enableMonet)
        assertEquals(0, cfg.monetKeyColorIndex)
        assertEquals(0, cfg.monetPaletteStyle)
        assertEquals(0, cfg.monetColorSpec)
        assertEquals(true, cfg.enableBlur)
        assertEquals(true, cfg.enableLiquidGlass)
        assertEquals(100, cfg.uiScalePercent)
        assertEquals(1.0f, cfg.uiScaleFactor(), 0.0001f)
    }

    @Test
    fun normalizedClampsOutOfRangeValues() {
        val low = DesignThemeConfig(
            monetKeyColorIndex = -3,
            monetPaletteStyle = -2,
            monetColorSpec = -1,
            uiScalePercent = 50
        ).normalized()
        assertEquals(0, low.monetKeyColorIndex)
        assertEquals(0, low.monetPaletteStyle)
        assertEquals(0, low.monetColorSpec)
        assertEquals(85, low.uiScalePercent)
        assertEquals(0.85f, low.uiScaleFactor(), 0.0001f)

        val high = DesignThemeConfig(
            monetKeyColorIndex = 99,
            monetPaletteStyle = 4,
            monetColorSpec = 9,
            uiScalePercent = 180
        ).normalized()
        assertEquals(7, high.monetKeyColorIndex)
        assertEquals(4, high.monetPaletteStyle)
        assertEquals(1, high.monetColorSpec)
        assertEquals(110, high.uiScalePercent)
        assertEquals(1.10f, high.uiScaleFactor(), 0.0001f)
        assertEquals(high, high.normalized())
    }

    @Test
    fun monetPaletteAndColorSpecResolversHandleBounds() {
        assertEquals(HYPER_MONET_KEY_COLORS.size + 1, HYPER_MONET_KEY_COLOR_LABELS.size)
        assertEquals(DesignThemeConfig.MAX_MONET_KEY_COLOR_INDEX, HYPER_MONET_KEY_COLORS.size)
        assertNull(resolveMonetKeyColor(0))
        assertNull(resolveMonetKeyColor(-1))
        assertNotNull(resolveMonetKeyColor(1))
        assertNotNull(resolveMonetKeyColor(HYPER_MONET_KEY_COLORS.size))
        assertNull(resolveMonetKeyColor(HYPER_MONET_KEY_COLORS.size + 1))

        assertEquals(ThemePaletteStyle.TonalSpot, resolveMonetPaletteStyle(-1))
        assertEquals(ThemePaletteStyle.TonalSpot, resolveMonetPaletteStyle(0))
        assertEquals(ThemePaletteStyle.TonalSpot, resolveMonetPaletteStyle(999))

        assertEquals(ThemeColorSpec.Spec2021, resolveMonetColorSpec(-1))
        assertEquals(ThemeColorSpec.Spec2021, resolveMonetColorSpec(0))
        assertEquals(ThemeColorSpec.Spec2021, resolveMonetColorSpec(999))
    }
}
