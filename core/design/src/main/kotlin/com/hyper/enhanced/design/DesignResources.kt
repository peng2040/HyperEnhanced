package com.hyper.enhanced.design

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * Explicit public handles to shared visual resources owned by `:core:design`
 * (friendly to `android.nonTransitiveRClass=true`).
 */
object DesignResources {
    val FontJosefinSansLight: Int = R.font.josefin_sans_light
    val DrawableAboutEnhancedFlourish: Int = R.drawable.about_enhanced_flourish
    val DrawableLauncherBackground: Int = R.drawable.ic_launcher_background
    val DrawableLauncherForeground: Int = R.drawable.ic_launcher_foreground

    val HyperEyebrowFont: FontFamily = FontFamily(
        Font(
            resId = R.font.josefin_sans_light,
            weight = FontWeight.Light,
            style = FontStyle.Normal
        )
    )
}
