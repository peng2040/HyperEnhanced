package com.hyper.enhanced.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlurEffect
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private val UI_SCALE_STEPS = listOf(85, 90, 95, 100, 105, 110)

@Composable
fun ThemeSettingsScreen(
    prefs: ModulePreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val topBarBackdrop = rememberLayerBackdrop()
    val baseBg = MiuixTheme.colorScheme.background
    val isDark = baseBg.luminance() < 0.5f
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }

    var previewScale by remember(prefs.uiScalePercent) {
        mutableIntStateOf(
            UI_SCALE_STEPS.minByOrNull { kotlin.math.abs(it - prefs.uiScalePercent) } ?: 100
        )
    }

    val density = LocalDensity.current
    val topBarHeightDp = with(density) { 104.dp }
    val blurTint = if (isDark) Color(0x99121214) else Color(0xB8F7F7F9)
    val blurColors = remember(blurTint) {
        BlurColors(blendColors = listOf(BlendColorEntry(color = blurTint)))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        // Content layer captured by the top bar backdrop blur
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(topBarBackdrop)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topBarHeightDp + 12.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Light / Dark visual preview cards
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ThemePreviewCard(
                        label = "浅色",
                        selected = !effectiveDark,
                        previewDark = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdatePrefs(prefs.copy(themeMode = AppThemeMode.LIGHT))
                        }
                    )
                    ThemePreviewCard(
                        label = "深色",
                        selected = effectiveDark,
                        previewDark = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdatePrefs(prefs.copy(themeMode = AppThemeMode.DARK))
                        }
                    )
                }
            }

            // Follow system & Monet toggles
            item {
                HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "跟随系统",
                        checked = prefs.themeMode == AppThemeMode.SYSTEM,
                        onCheckedChange = { followSystem ->
                            val nextMode = if (followSystem) {
                                AppThemeMode.SYSTEM
                            } else {
                                if (effectiveDark) AppThemeMode.DARK else AppThemeMode.LIGHT
                            }
                            onUpdatePrefs(prefs.copy(themeMode = nextMode))
                        }
                    )
                    SwitchPreference(
                        title = "启用 Monet 颜色",
                        checked = prefs.enableMonet,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(enableMonet = enabled))
                        }
                    )
                }
            }

            // Interface section: Blur, Liquid Glass, UI Scale
            item { SmallTitle(text = "界面") }
            item {
                HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "模糊",
                        summary = "启用顶栏和底栏的模糊效果",
                        checked = prefs.enableBlur,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(enableBlur = enabled))
                        }
                    )
                    SwitchPreference(
                        title = "液态玻璃底栏",
                        summary = "启用底栏折射透镜、微色散与倾角高光边缘",
                        checked = prefs.enableLiquidGlass && prefs.enableBlur,
                        enabled = prefs.enableBlur,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(enableLiquidGlass = enabled))
                        }
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "界面缩放",
                                    style = MiuixTheme.textStyles.headline2,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "调整全局显示比例",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (previewScale != 100 || prefs.uiScalePercent != 100) {
                                            haptics.tick()
                                            previewScale = 100
                                            onUpdatePrefs(prefs.copy(uiScalePercent = 100))
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "$previewScale%",
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                Icon(
                                    imageVector = LineArtIcons.ChevronRight,
                                    contentDescription = "重置为 100%",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        val currentStepIndex = UI_SCALE_STEPS.indexOf(previewScale).coerceAtLeast(0).toFloat()
                        Slider(
                            value = currentStepIndex,
                            onValueChange = { raw ->
                                val idx = raw.roundToInt().coerceIn(0, UI_SCALE_STEPS.lastIndex)
                                val nextScale = UI_SCALE_STEPS[idx]
                                if (nextScale != previewScale) {
                                    previewScale = nextScale
                                    haptics.tick()
                                }
                            },
                            valueRange = 0f..UI_SCALE_STEPS.lastIndex.toFloat(),
                            steps = UI_SCALE_STEPS.size - 2,
                            onValueChangeFinished = {
                                if (prefs.uiScalePercent != previewScale) {
                                    onUpdatePrefs(prefs.copy(uiScalePercent = previewScale))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Navigation section
            item { SmallTitle(text = "导航") }
            item {
                HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "导航栏角标",
                        summary = "在导航栏显示已启用增强项的数量",
                        checked = prefs.showNavBadge,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(showNavBadge = enabled))
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }

        // Translucent blurred top bar sibling node (zero self-reference)
        val topBarModifier = if (prefs.enableBlur && isScrolled) {
            Modifier
                .fillMaxWidth()
                .drawBackdrop(
                    backdrop = topBarBackdrop,
                    shape = { RoundedCornerShape(0.dp) },
                    effects = {
                        textureBlurEffect(blurRadiusX = 24f, colors = blurColors)
                    }
                )
        } else {
            Modifier
                .fillMaxWidth()
                .background(if (isScrolled) baseBg.copy(alpha = 0.94f) else Color.Transparent)
        }

        Box(modifier = topBarModifier.align(Alignment.TopCenter)) {
            TopAppBar(
                title = "主题设置",
                color = Color.Transparent,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = LineArtIcons.ArrowBack,
                            contentDescription = "返回",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(
    label: String,
    selected: Boolean,
    previewDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = MiuixTheme.colorScheme.primary
    val ringColor by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(200),
        label = "themePreviewRing"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) accent else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        animationSpec = tween(200),
        label = "themePreviewLabel"
    )

    val outerShape = RoundedCornerShape(23.dp)
    val innerShape = RoundedCornerShape(19.dp)
    val bgBrush = if (previewDark) {
        Brush.verticalGradient(listOf(Color(0xFF3E6FF0), Color(0xFF50A8F5)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF5B8CFF), Color(0xFF63B3FF)))
    }
    val mockCardColor = if (previewDark) {
        Color(0xFF28558A).copy(alpha = 0.62f)
    } else {
        Color.White.copy(alpha = 0.36f)
    }
    val mockBarColor = if (previewDark) {
        Color.White.copy(alpha = 0.45f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    Column(
        modifier = modifier.springPressClickable(scaleDown = 0.97f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 2.5.dp, color = ringColor, shape = outerShape)
                .padding(4.dp)
                .height(152.dp)
                .clip(innerShape)
                .background(bgBrush, innerShape)
                .padding(horizontal = 14.dp, vertical = 18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
            ) {
                repeat(2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(mockCardColor)
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(mockBarColor)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.52f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(mockBarColor.copy(alpha = mockBarColor.alpha * 0.65f))
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = labelColor
        )
    }
}
