package com.hyper.enhanced

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.local.SharedPrefsDataSource
import com.hyper.enhanced.design.HYPER_MONET_KEY_COLORS
import com.hyper.enhanced.design.resolveMonetColorSpec
import com.hyper.enhanced.design.resolveMonetKeyColor
import com.hyper.enhanced.design.resolveMonetPaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemePreferencesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun defaultsEnableMonetAndLiquidGlass() {
        val source = SharedPrefsDataSource(context)
        val loaded = source.load()
        assertTrue(loaded.enableMonet)
        assertTrue(loaded.enableLiquidGlass)
        assertTrue(loaded.enableBlur)
        assertEquals(0, loaded.monetKeyColorIndex)
        assertEquals(0, loaded.monetPaletteStyle)
        assertEquals(0, loaded.monetColorSpec)
        assertTrue(loaded.dynamicLogoShowTrack)
        assertEquals(85, loaded.dynamicLogoOpacityPercent)
    }

    @Test
    fun themePreferencesRoundTripAndDoNotTriggerHookSync() {
        val source = SharedPrefsDataSource(context)
        val base = source.load()
        val updated = base.copy(
            themeMode = AppThemeMode.DARK,
            enableMonet = false,
            monetKeyColorIndex = 3,
            monetPaletteStyle = ThemePaletteStyle.Vibrant.ordinal,
            monetColorSpec = ThemeColorSpec.Spec2025.ordinal,
            enableBlur = true,
            enableLiquidGlass = false,
            dynamicLogoShowTrack = false,
            dynamicLogoOpacityPercent = 62
        )
        source.save(updated, base)

        val reloaded = source.load()
        assertEquals(AppThemeMode.DARK, reloaded.themeMode)
        assertFalse(reloaded.enableMonet)
        assertEquals(3, reloaded.monetKeyColorIndex)
        assertEquals(ThemePaletteStyle.Vibrant.ordinal, reloaded.monetPaletteStyle)
        assertEquals(ThemeColorSpec.Spec2025.ordinal, reloaded.monetColorSpec)
        assertFalse(reloaded.enableLiquidGlass)
        assertFalse(reloaded.dynamicLogoShowTrack)
        assertEquals(62, reloaded.dynamicLogoOpacityPercent)
        assertFalse(source.hasHookConfigChanged(base, updated))
        assertFalse(source.hasNonThemeConfigChanged(base, updated))
    }

    @Test
    fun monetResolversHandleOutOfRangeIndicesSafely() {
        assertNull(resolveMonetKeyColor(-1))
        assertNull(resolveMonetKeyColor(0))
        assertEquals(Color(0xFF3482FF), resolveMonetKeyColor(1))
        assertEquals(HYPER_MONET_KEY_COLORS.last().second, resolveMonetKeyColor(HYPER_MONET_KEY_COLORS.size))
        assertNull(resolveMonetKeyColor(99))

        assertEquals(ThemePaletteStyle.TonalSpot, resolveMonetPaletteStyle(-1))
        assertEquals(ThemePaletteStyle.TonalSpot, resolveMonetPaletteStyle(999))
        assertEquals(ThemePaletteStyle.Expressive, resolveMonetPaletteStyle(ThemePaletteStyle.Expressive.ordinal))

        assertEquals(ThemeColorSpec.Spec2021, resolveMonetColorSpec(-1))
        assertEquals(ThemeColorSpec.Spec2025, resolveMonetColorSpec(ThemeColorSpec.Spec2025.ordinal))
        assertEquals(ThemeColorSpec.Spec2021, resolveMonetColorSpec(99))
    }

    @Test
    fun loadPreferencesClampsCorruptedMonetIndices() {
        context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("monet_key_color_index", 99)
            .putInt("monet_palette_style", -5)
            .putInt("monet_color_spec", 42)
            .putInt("dynamic_logo_opacity_percent", 180)
            .commit()

        val loaded = SharedPrefsDataSource(context).load()
        assertEquals(7, loaded.monetKeyColorIndex)
        assertEquals(0, loaded.monetPaletteStyle)
        assertEquals(1, loaded.monetColorSpec)
        assertEquals(100, loaded.dynamicLogoOpacityPercent)
        assertEquals(ModulePreferences().enableMonet, loaded.enableMonet)
    }
}
