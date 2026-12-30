package com.hyper.enhanced.ui.shell.settings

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.DesignThemeConfig
import com.hyper.enhanced.design.HYPER_MONET_KEY_COLOR_LABELS
import com.hyper.enhanced.design.HYPER_MONET_SPEC_2025_STYLES
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.monetPaletteStyleLabel
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.resolveMonetPaletteStyle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.math.abs
import kotlin.math.roundToInt

private val UI_SCALE_STEPS = DesignThemeConfig.UI_SCALE_STEPS
private val MONET_PALETTE_STYLE_LABELS = ThemePaletteStyle.entries.map(::monetPaletteStyleLabel)
private val MONET_COLOR_SPEC_LABELS = ThemeColorSpec.entries.map { it.name }
private val ThemeSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

@Composable
fun ThemeSettingsScreen(
    prefs: ModulePreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    var previewScale by remember(prefs.uiScalePercent) {
        mutableIntStateOf(
            UI_SCALE_STEPS.minByOrNull { abs(it - prefs.uiScalePercent) } ?: 100
        )
    }
    var previewLogoOpacity by remember(prefs.dynamicLogoOpacityPercent) {
        mutableIntStateOf(prefs.dynamicLogoOpacityPercent.coerceIn(0, 100))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "主题设置",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Back,
                            contentDescription = "返回",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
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

            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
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
                    HyperSwitchPreference(
                        title = "启用 Monet 颜色",
                        summary = "自动从系统壁纸或自选主色生成动态配色",
                        checked = prefs.enableMonet,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(enableMonet = enabled))
                        }
                    )
                    if (prefs.enableMonet) {
                        val safeKeyColorIndex = prefs.monetKeyColorIndex.coerceIn(0, HYPER_MONET_KEY_COLOR_LABELS.lastIndex)
                        OverlayDropdownPreference(
                            title = "取色来源",
                            items = HYPER_MONET_KEY_COLOR_LABELS,
                            selectedIndex = safeKeyColorIndex,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            onSelectedIndexChange = { idx ->
                                onUpdatePrefs(prefs.copy(monetKeyColorIndex = idx))
                            }
                        )
                        if (safeKeyColorIndex > 0) {
                            val currentStyle = resolveMonetPaletteStyle(prefs.monetPaletteStyle)
                            val safeStyleIndex = ThemePaletteStyle.entries.indexOf(currentStyle).coerceAtLeast(0)
                            OverlayDropdownPreference(
                                title = "色板风格",
                                items = MONET_PALETTE_STYLE_LABELS,
                                selectedIndex = safeStyleIndex,
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                onSelectedIndexChange = { idx ->
                                    onUpdatePrefs(prefs.copy(monetPaletteStyle = idx))
                                }
                            )
                            val isCmf = currentStyle == ThemePaletteStyle.Cmf
                            val isSpec2025Supported = currentStyle in HYPER_MONET_SPEC_2025_STYLES
                            val (colorSpecItems, colorSpecIndex, colorSpecEnabled) = when {
                                isCmf -> Triple(listOf("Spec2026"), 0, false)
                                !isSpec2025Supported -> Triple(listOf("Spec2021"), 0, false)
                                else -> Triple(
                                    MONET_COLOR_SPEC_LABELS,
                                    prefs.monetColorSpec.coerceIn(0, MONET_COLOR_SPEC_LABELS.lastIndex),
                                    true
                                )
                            }
                            OverlayDropdownPreference(
                                title = "色彩规范",
                                enabled = colorSpecEnabled,
                                items = colorSpecItems,
                                selectedIndex = colorSpecIndex,
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                onSelectedIndexChange = { idx ->
                                    if (colorSpecEnabled) {
                                        onUpdatePrefs(prefs.copy(monetColorSpec = idx))
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item { SmallTitle(text = "界面", insideMargin = ThemeSmallTitleMargin) }
            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "模糊",
                        summary = "启用悬浮底栏的实时模糊与玻璃效果",
                        checked = prefs.enableBlur,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(enableBlur = enabled))
                        }
                    )
                    HyperSwitchPreference(
                        title = "液态玻璃底栏",
                        summary = "启用 HyperOS 原生悬浮液态玻璃胶囊与拖拽指示器",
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
                            val scaleIsModified = previewScale != 100 || prefs.uiScalePercent != 100
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = scaleIsModified) {
                                        haptics.tick()
                                        previewScale = 100
                                        onUpdatePrefs(prefs.copy(uiScalePercent = 100))
                                    }
                                    .semantics(mergeDescendants = true) {
                                        if (scaleIsModified) {
                                            role = Role.Button
                                            contentDescription = "当前 $previewScale%，点击重置为 100%"
                                        } else {
                                            contentDescription = "当前 $previewScale%（默认值）"
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$previewScale%",
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                if (scaleIsModified) {
                                    Symbol(
                                        symbol = MiuixIcons.Symbol.Refresh,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        val currentStepIndex = UI_SCALE_STEPS.indexOf(previewScale).coerceAtLeast(0).toFloat()
                        val keyPointValues = remember { UI_SCALE_STEPS.indices.map { it.toFloat() } }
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
                            showKeyPoints = true,
                            keyPoints = keyPointValues,
                            onValueChangeFinished = {
                                if (prefs.uiScalePercent != previewScale) {
                                    onUpdatePrefs(prefs.copy(uiScalePercent = previewScale))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = "界面缩放"
                                    stateDescription = "$previewScale%"
                                }
                        )
                    }
                }
            }

            item { SmallTitle(text = "关于页动态图标", insideMargin = ThemeSmallTitleMargin) }
            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "动态图标轨道圆",
                        summary = "显示线条转动遵循的 3 条细轨道圆",
                        checked = prefs.dynamicLogoShowTrack,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(dynamicLogoShowTrack = enabled))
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
                                    text = "弧与核心透明度",
                                    style = MiuixTheme.textStyles.headline2,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "无极调节 3 条转动弧与中央圆点的不透明度",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            val opacityIsModified = previewLogoOpacity != 85 || prefs.dynamicLogoOpacityPercent != 85
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = opacityIsModified) {
                                        haptics.tick()
                                        previewLogoOpacity = 85
                                        onUpdatePrefs(prefs.copy(dynamicLogoOpacityPercent = 85))
                                    }
                                    .semantics(mergeDescendants = true) {
                                        if (opacityIsModified) {
                                            role = Role.Button
                                            contentDescription = "当前 $previewLogoOpacity%，点击重置为 85%"
                                        } else {
                                            contentDescription = "当前 $previewLogoOpacity%（默认值）"
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$previewLogoOpacity%",
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                if (opacityIsModified) {
                                    Symbol(
                                        symbol = MiuixIcons.Symbol.Refresh,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }

                        Slider(
                            value = previewLogoOpacity.toFloat(),
                            onValueChange = { raw ->
                                previewLogoOpacity = raw.roundToInt().coerceIn(0, 100)
                            },
                            valueRange = 0f..100f,
                            onValueChangeFinished = {
                                if (prefs.dynamicLogoOpacityPercent != previewLogoOpacity) {
                                    onUpdatePrefs(prefs.copy(dynamicLogoOpacityPercent = previewLogoOpacity))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item { SmallTitle(text = "导航", insideMargin = ThemeSmallTitleMargin) }
            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "导航栏角标",
                        summary = "在导航栏显示已启用增强项的数量",
                        checked = prefs.showNavBadge,
                        onCheckedChange = { enabled ->
                            onUpdatePrefs(prefs.copy(showNavBadge = enabled))
                        }
                    )
                }
            }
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

    val outerShape = RoundedCornerShape(24.dp)
    val bgBrush = if (previewDark) {
        Brush.verticalGradient(listOf(Color(0xFF1A1B1E), Color(0xFF101114)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEFF3FA), Color(0xFFE3EAF6)))
    }
    val mockCardColor = if (previewDark) {
        Color(0xFF2B2D32)
    } else {
        Color.White
    }
    val mockBarColor = if (previewDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        Color(0xFF1C1C1E).copy(alpha = 0.22f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 2.5.dp, color = ringColor, shape = outerShape)
                .padding(4.dp)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp),
                cornerRadius = 19.dp,
                colors = CardDefaults.defaultColors(color = Color.Transparent),
                pressFeedbackType = PressFeedbackType.Sink,
                onClick = onClick
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                        .padding(horizontal = 14.dp, vertical = 18.dp),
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
        }
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = labelColor
        )
    }
}
