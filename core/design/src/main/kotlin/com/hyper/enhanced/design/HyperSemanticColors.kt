package com.hyper.enhanced.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
data class HyperTonePalette(
    val container: Color,
    val cardSurface: Color,
    val border: Color,
    val title: Color,
    val subtitle: Color,
    val accent: Color,
    val foreground: Color,
    val badgeBg: Color,
    val badgeText: Color,
    val solidActionBg: Color
)

@Immutable
data class HyperSemanticPalette(
    val isDark: Boolean,
    val success: HyperTonePalette,
    val warning: HyperTonePalette,
    val danger: HyperTonePalette,
    val info: HyperTonePalette,
    val neutral: HyperTonePalette
) {
    fun forHeroState(state: HyperHeroVisualState): HyperTonePalette = when (state) {
        HyperHeroVisualState.ACTIVE -> success
        HyperHeroVisualState.PARTIAL -> warning
        HyperHeroVisualState.FAILED -> danger
        HyperHeroVisualState.DISABLED,
        HyperHeroVisualState.LOADING -> neutral
    }
}

private val LightSuccess = HyperTonePalette(
    container = Color(0xFFE6F4EA),
    cardSurface = Color(0xFFEBF7EE),
    border = Color(0xFF28A745).copy(alpha = 0.28f),
    title = Color(0xFF123821),
    subtitle = Color(0xFF41634E),
    accent = Color(0xFF28A745),
    foreground = Color(0xFF145E26),
    badgeBg = Color(0x2428A745),
    badgeText = Color(0xFF145E26),
    solidActionBg = Color(0xFF28A745)
)

private val DarkSuccess = HyperTonePalette(
    container = Color(0xFF1B3824),
    cardSurface = Color(0xFF172D1F),
    border = Color(0xFF30C45A).copy(alpha = 0.32f),
    title = Color(0xFFF4F8F5),
    subtitle = Color(0xFFC4D6CA),
    accent = Color(0xFF30C45A),
    foreground = Color(0xFF4ADE80),
    badgeBg = Color(0x3830C45A),
    badgeText = Color(0xFF6CE38C),
    solidActionBg = Color(0xFF2EA84F)
)

private val LightWarning = HyperTonePalette(
    container = Color(0xFFFFF4E2),
    cardSurface = Color(0xFFFFF6E6),
    border = Color(0xFFB45309).copy(alpha = 0.28f),
    title = Color(0xFF4A3008),
    subtitle = Color(0xFF755A32),
    accent = Color(0xFFC87D14),
    foreground = Color(0xFFB45309),
    badgeBg = Color(0x26C87D14),
    badgeText = Color(0xFF7A4700),
    solidActionBg = Color(0xFFC87D14)
)

private val DarkWarning = HyperTonePalette(
    container = Color(0xFF362814),
    cardSurface = Color(0xFF2D2212),
    border = Color(0xFFF5B94C).copy(alpha = 0.32f),
    title = Color(0xFFFAF4EA),
    subtitle = Color(0xFFD6C8B4),
    accent = Color(0xFFE0A03B),
    foreground = Color(0xFFF5B94C),
    badgeBg = Color(0x38E0A03B),
    badgeText = Color(0xFFF4C16B),
    solidActionBg = Color(0xFFD9922B)
)

private val LightDanger = HyperTonePalette(
    container = Color(0xFFFDECEE),
    cardSurface = Color(0xFFFDF0F1),
    border = Color(0xFFD93025).copy(alpha = 0.28f),
    title = Color(0xFF5F1418),
    subtitle = Color(0xFF8C2D32),
    accent = Color(0xFFD93025),
    foreground = Color(0xFFC62828),
    badgeBg = Color(0x21D93025),
    badgeText = Color(0xFFB71C1C),
    solidActionBg = Color(0xFFD93025)
)

private val DarkDanger = HyperTonePalette(
    container = Color(0xFF3F1D21),
    cardSurface = Color(0xFF2E171A),
    border = Color(0xFFFF8A90).copy(alpha = 0.32f),
    title = Color(0xFFFFECED),
    subtitle = Color(0xFFE5B5B9),
    accent = Color(0xFFFF6B73),
    foreground = Color(0xFFFF8A90),
    badgeBg = Color(0x38FF6B73),
    badgeText = Color(0xFFFF9AA0),
    solidActionBg = Color(0xFFE5484D)
)

private val LightInfo = HyperTonePalette(
    container = Color(0xFFE8F1FE),
    cardSurface = Color(0xFFF0F6FF),
    border = Color(0xFF1A56DB).copy(alpha = 0.28f),
    title = Color(0xFF102A63),
    subtitle = Color(0xFF3B5799),
    accent = Color(0xFF1A56DB),
    foreground = Color(0xFF1A56DB),
    badgeBg = Color(0x241A56DB),
    badgeText = Color(0xFF1A56DB),
    solidActionBg = Color(0xFF1A56DB)
)

private val DarkInfo = HyperTonePalette(
    container = Color(0xFF1E2F4A),
    cardSurface = Color(0xFF18253A),
    border = Color(0xFF7DB4FF).copy(alpha = 0.32f),
    title = Color(0xFFEAF2FF),
    subtitle = Color(0xFFB8D1F5),
    accent = Color(0xFF7DB4FF),
    foreground = Color(0xFF7DB4FF),
    badgeBg = Color(0x387DB4FF),
    badgeText = Color(0xFF9EC7FF),
    solidActionBg = Color(0xFF3B82F6)
)

@Composable
fun rememberHyperSemanticColors(): HyperSemanticPalette {
    val colorScheme = MiuixTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    val surfaceContainer = colorScheme.surfaceContainer
    val surfaceContainerHigh = colorScheme.surfaceContainerHigh
    val onSurface = colorScheme.onSurface
    val onSurfaceVariantSummary = colorScheme.onSurfaceVariantSummary

    return remember(isDark, surfaceContainer, surfaceContainerHigh, onSurface, onSurfaceVariantSummary) {
        val neutral = HyperTonePalette(
            container = surfaceContainer,
            cardSurface = surfaceContainer,
            border = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
            title = onSurface,
            subtitle = onSurfaceVariantSummary,
            accent = onSurfaceVariantSummary,
            foreground = if (isDark) Color.White.copy(alpha = 0.65f) else Color(0xFF525866),
            badgeBg = if (isDark) Color(0x339A9AA0) else Color(0x246E6E73),
            badgeText = if (isDark) Color(0xFFC2C2C8) else Color(0xFF55555A),
            solidActionBg = surfaceContainerHigh
        )
        if (isDark) {
            HyperSemanticPalette(
                isDark = true,
                success = DarkSuccess,
                warning = DarkWarning,
                danger = DarkDanger,
                info = DarkInfo,
                neutral = neutral
            )
        } else {
            HyperSemanticPalette(
                isDark = false,
                success = LightSuccess,
                warning = LightWarning,
                danger = LightDanger,
                info = LightInfo,
                neutral = neutral
            )
        }
    }
}
