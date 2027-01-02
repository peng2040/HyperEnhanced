package com.hyper.enhanced.ui.shell.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.textureBlurEffect
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class HyperNavTab(
    val label: String,
    val symbol: VariableSymbol
)

@Composable
internal fun HyperBottomNavigationBar(
    items: List<HyperNavTab>,
    selectedIndex: Int,
    homeBadgeCount: Int,
    backdrop: LayerBackdrop,
    enableBlur: Boolean,
    enableLiquidGlass: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val navVectors = remember(items) {
        items.map { it.symbol.toImageVector() }
    }

    // MIUIX FloatingNavigationBar applies the external modifier to its inner Row, so a
    // BoxScope.align() passed through would be lost. Anchor both variants here instead.
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (enableBlur && enableLiquidGlass) {
            val glassItems = remember(items, navVectors, homeBadgeCount) {
                items.mapIndexed { idx, item ->
                    val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0
                    GlassNavigationItem(
                        icon = navVectors[idx],
                        label = item.label,
                        badge = if (badgeCount > 0) {
                            {
                                Badge(
                                    containerColor = MiuixTheme.colorScheme.primary,
                                    contentColor = MiuixTheme.colorScheme.onPrimary
                                ) {
                                    Text(
                                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = if (items.size >= 4) 320.dp else 248.dp)
            ) {
                GlassNavigationBar(
                    items = glassItems,
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    backdrop = backdrop,
                    defaultWindowInsetsPadding = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
            val floatingBarShape = RoundedCornerShape(FloatingToolbarDefaults.CornerRadius)
            val blurTint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.68f else 0.72f)
            val navBlurColors = remember(blurTint) {
                BlurColors(blendColors = listOf(BlendColorEntry(color = blurTint)))
            }
            val floatingStroke = remember(isDark) {
                if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
            }
            val barModifier = if (enableBlur) {
                Modifier
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { floatingBarShape },
                        effects = {
                            textureBlurEffect(blurRadiusX = 24f, colors = navBlurColors)
                        }
                    )
                    .edgeStroke(
                        shape = floatingBarShape,
                        stroke = floatingStroke
                    )
            } else {
                Modifier
            }
            FloatingNavigationBar(
                modifier = barModifier,
                color = if (enableBlur) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer,
                cornerRadius = FloatingToolbarDefaults.CornerRadius,
                defaultWindowInsetsPadding = true
            ) {
                items.forEachIndexed { idx, item ->
                    val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0
                    FloatingNavigationBarItem(
                        selected = idx == selectedIndex,
                        onClick = { onSelect(idx) },
                        icon = navVectors[idx],
                        label = item.label,
                        badge = if (badgeCount > 0) {
                            {
                                Badge(
                                    containerColor = MiuixTheme.colorScheme.primary,
                                    contentColor = MiuixTheme.colorScheme.onPrimary
                                ) {
                                    Text(
                                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }
}
