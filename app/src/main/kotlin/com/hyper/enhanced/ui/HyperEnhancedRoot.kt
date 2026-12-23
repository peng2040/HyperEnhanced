package com.hyper.enhanced.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastRoundToInt
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.liquid.InnerShadow
import com.hyper.enhanced.ui.liquid.InteractiveHighlight
import com.hyper.enhanced.ui.liquid.innerShadow
import com.hyper.enhanced.ui.liquid.lens
import com.hyper.enhanced.ui.liquid.rememberCombinedBackdrop
import com.hyper.enhanced.ui.liquid.vibrancy
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlurEffect
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.EdgePeak
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.material.sensor.rememberDeviceTilt
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class FeedbackBannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.nanoTime()
)

private data class HostAppEntry(
    val packageName: String,
    val displayName: String,
    val subtitle: String = packageName,
    val verifiedVersion: String,
    val installedVersion: String,
    val installed: Boolean,
    val keywords: String,
    val activeCountText: String,
    val customIcon: ImageVector? = null
)

@Composable
fun HyperEnhancedRoot(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    feedbackBanner: FeedbackBannerMessage? = null,
    onDismissFeedback: () -> Unit = {},
    onRefreshEnv: () -> Unit,
    onGrantPermissionsRoot: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onRestartHostApp: (String, String) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var activeHostPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var showThemeSettings by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val activeSubRoute = when {
        showThemeSettings -> "__theme_settings__"
        activeHostPackage != null -> activeHostPackage
        else -> null
    }
    val isOnHomeTab by remember(pagerState) { derivedStateOf { pagerState.currentPage == 0 } }

    // Android predictive back / gesture navigation adaptation (no redundant haptics on back)
    BackHandler(enabled = showThemeSettings || activeHostPackage != null) {
        showThemeSettings = false
        activeHostPackage = null
    }
    BackHandler(enabled = activeSubRoute == null && isOnHomeTab && searchQuery.isNotEmpty()) {
        searchQuery = ""
    }
    BackHandler(enabled = activeSubRoute == null && !isOnHomeTab) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(0)
        }
    }

    val navItems = remember {
        listOf(
            NavigationItem("主页", LineArtIcons.HomeModules),
            NavigationItem("设置", LineArtIcons.SettingsSliders),
            NavigationItem("关于", LineArtIcons.InfoCircle)
        )
    }

    val enabledFeatureCount = remember(prefs) {
        listOf(
            prefs.calendarInjectIcsImport,
            prefs.calendarInjectPresets,
            prefs.calendarInjectExport,
            prefs.xiaoAiReviveAcademicImport,
            prefs.xiaoAiTakeoverCourseReminder,
            prefs.deskClockInjectAlarmControl,
            prefs.passkeySystemServer,
            prefs.passkeySettings,
            prefs.passkeySecurityCenter,
            prefs.passkeyScanner
        ).count { it }
    }

    HyperAppTheme(prefs = prefs) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = activeSubRoute,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeOut(tween(180)))
                    }
                },
                label = "subScreenTransition"
            ) { route ->
                when {
                    route == "__theme_settings__" -> {
                        ThemeSettingsScreen(
                            prefs = prefs,
                            onBack = { showThemeSettings = false },
                            onUpdatePrefs = onUpdatePrefs
                        )
                    }
                    route != null -> {
                        HostAppDetailScreen(
                            packageName = route,
                            env = env,
                            prefs = prefs,
                            onBack = { activeHostPackage = null },
                            onUpdatePrefs = onUpdatePrefs,
                            onConfirmRestartApp = { pkg, name ->
                                haptics.confirm()
                                onRestartHostApp(pkg, name)
                            }
                        )
                    }
                    else -> {
                        val navBackdrop = rememberLayerBackdrop()
                        val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val bottomNavPadding = navBarInset + 92.dp
                        val isAboutActiveProvider = remember(pagerState) {
                            { pagerState.settledPage == 2 && !pagerState.isScrollInProgress }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MiuixTheme.colorScheme.background)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layerBackdrop(navBackdrop)
                            ) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                    beyondViewportPageCount = 2
                                ) { tab ->
                                    when (tab) {
                                        0 -> HomeAppsTab(
                                            env = env,
                                            lsposedFramework = lsposedFramework,
                                            prefs = prefs,
                                            searchQuery = searchQuery,
                                            onSearchQueryChange = { searchQuery = it },
                                            bottomNavPadding = bottomNavPadding,
                                            onRefreshEnv = {
                                                haptics.tap()
                                                onRefreshEnv()
                                            },
                                            onOpenHostApp = { pkg ->
                                                showThemeSettings = false
                                                activeHostPackage = pkg
                                            }
                                        )
                                        1 -> SettingsTab(
                                            prefs = prefs,
                                            env = env,
                                            bottomNavPadding = bottomNavPadding,
                                            onOpenThemeSettings = {
                                                haptics.tap()
                                                activeHostPackage = null
                                                showThemeSettings = true
                                            },
                                            onGrantPermissionsRoot = {
                                                haptics.tap()
                                                onGrantPermissionsRoot()
                                            }
                                        )
                                        else -> AboutScreen(
                                            isActiveTabProvider = isAboutActiveProvider,
                                            bottomNavPadding = bottomNavPadding,
                                            onRefreshEnv = {
                                                haptics.tap()
                                                onRefreshEnv()
                                            }
                                        )
                                    }
                                }
                            }

                            DraggableFloatingNavBar(
                                items = navItems,
                                pagerState = pagerState,
                                homeBadgeCount = if (prefs.showNavBadge) enabledFeatureCount else 0,
                                backdrop = navBackdrop,
                                enableBlur = prefs.enableBlur,
                                enableLiquidGlass = prefs.enableLiquidGlass,
                                onSelect = { targetIndex ->
                                    if (targetIndex != pagerState.currentPage) {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(targetIndex)
                                        }
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }

            // Always-visible MIUIX floating feedback pill (never dropped by background Toast limits)
            AnimatedVisibility(
                visible = feedbackBanner != null,
                enter = slideInVertically(HyperMotion.SpatialSpring) { -it } + fadeIn(tween(180)),
                exit = slideOutVertically(HyperMotion.SpatialSpring) { -it } + fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                val msg = feedbackBanner
                if (msg != null) {
                    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
                    val containerColor = when {
                        msg.isError && isDark -> Color(0xE63D1F21)
                        msg.isError -> Color(0xF2FDECEE)
                        isDark -> Color(0xE6222326)
                        else -> Color(0xF5FFFFFF)
                    }
                    val borderColor = when {
                        msg.isError && isDark -> Color(0x40FF7B82)
                        msg.isError -> Color(0x28D93025)
                        isDark -> Color.White.copy(alpha = 0.14f)
                        else -> Color.Black.copy(alpha = 0.08f)
                    }
                    val contentColor = when {
                        msg.isError && isDark -> Color(0xFFFFB4B8)
                        msg.isError -> Color(0xFFB3261E)
                        isDark -> Color(0xFFF2F3F5)
                        else -> Color(0xFF1C1C1E)
                    }
                    val iconTint = when {
                        msg.isError -> contentColor
                        else -> MiuixTheme.colorScheme.primary
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(containerColor)
                            .border(0.75.dp, borderColor, RoundedCornerShape(22.dp))
                            .clickable(onClick = onDismissFeedback)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (msg.isError) LineArtIcons.InfoCircle else LineArtIcons.CheckCircle,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = msg.text,
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.Medium,
                            color = contentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeAppsTab(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    bottomNavPadding: androidx.compose.ui.unit.Dp,
    onRefreshEnv: () -> Unit,
    onOpenHostApp: (String) -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val rootGranted = env?.kernelSuRootGranted == true
    val lsposedActive = env?.lsposedActive == true
    val fullyActive = rootGranted && lsposedActive
    val partialActive = !fullyActive && (rootGranted || lsposedActive)

    // LSPosed-inspired restrained Hero palette (deep emerald dark / soft sage light)
    val heroContainer by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFF1B3824)
            fullyActive -> Color(0xFFE6F4EA)
            partialActive && isDark -> Color(0xFF362814)
            partialActive -> Color(0xFFFFF4E2)
            isDark -> Color(0x1FFFFFFF)
            else -> Color(0xFFFFFFFF)
        },
        animationSpec = tween(280),
        label = "heroContainerColor"
    )
    val heroBorderTop by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFF346B45)
            fullyActive -> Color(0xFFFFFFFF)
            partialActive && isDark -> Color(0xFF664D26)
            partialActive -> Color(0xFFFFFFFF)
            isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.White.copy(alpha = 0.90f)
        },
        animationSpec = tween(280),
        label = "heroBorderTopColor"
    )
    val heroBorderBottom by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFF142B1B)
            fullyActive -> Color(0xFFB9DEC4)
            partialActive && isDark -> Color(0xFF261C0E)
            partialActive -> Color(0xFFE8CFA6)
            isDark -> Color.White.copy(alpha = 0.04f)
            else -> Color(0x0E000000)
        },
        animationSpec = tween(280),
        label = "heroBorderBottomColor"
    )
    val heroTitleColor by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFFF4F8F5)
            fullyActive -> Color(0xFF123821)
            partialActive && isDark -> Color(0xFFFAF4EA)
            partialActive -> Color(0xFF4A3008)
            else -> MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "heroTitleColor"
    )
    val heroSubContent by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFFC4D6CA)
            fullyActive -> Color(0xFF41634E)
            partialActive && isDark -> Color(0xFFD6C8B4)
            partialActive -> Color(0xFF755A32)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroSubContentColor"
    )
    val heroBadgeColor by animateColorAsState(
        targetValue = when {
            fullyActive && isDark -> Color(0xFF30C45A)
            fullyActive -> Color(0xFF28A745)
            partialActive && isDark -> Color(0xFFE0A03B)
            partialActive -> Color(0xFFC87D14)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroBadgeColor"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = if (fullyActive) 1.02f else if (partialActive) 0.98f else 0.92f,
        animationSpec = HyperMotion.SnappySpring,
        label = "heroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = when {
            fullyActive && isDark -> 0.90f
            fullyActive -> 0.86f
            partialActive && isDark -> 0.86f
            partialActive -> 0.82f
            else -> 0.25f
        },
        animationSpec = HyperMotion.EffectSpring,
        label = "heroWatermarkAlpha"
    )

    val calActive = listOf(
        prefs.calendarInjectIcsImport,
        prefs.calendarInjectPresets,
        prefs.calendarInjectExport
    ).count { it }
    val xiaoAiActive = listOf(
        prefs.xiaoAiReviveAcademicImport,
        prefs.xiaoAiTakeoverCourseReminder
    ).count { it }
    val clockActive = if (prefs.deskClockInjectAlarmControl) 1 else 0
    val passkeyActive = listOf(
        prefs.passkeySystemServer,
        prefs.passkeySettings,
        prefs.passkeySecurityCenter,
        prefs.passkeyScanner
    ).count { it }

    val allApps = remember(env, calActive, xiaoAiActive, clockActive, passkeyActive) {
        listOf(
            HostAppEntry(
                packageName = HyperOsEnvironment.PKG_CALENDAR,
                displayName = "日历",
                verifiedVersion = "18.0.1.36",
                installedVersion = env?.calendarVersion.orEmpty().ifBlank { "未知" },
                installed = env?.calendarInstalled ?: true,
                keywords = "日历 calendar ics 导入 导出 预设 合订集 历史上的今天 农历 节假日",
                activeCountText = "$calActive/3 项已启用"
            ),
            HostAppEntry(
                packageName = HyperOsEnvironment.PKG_XIAOAI,
                displayName = "超级小爱",
                verifiedVersion = "HyperOS 4",
                installedVersion = env?.xiaoAiVersion.orEmpty().ifBlank { "未知" },
                installed = env?.xiaoAiInstalled ?: true,
                keywords = "超级小爱 小爱 课程表 教务 教务网站导入 课程提醒 voiceassist ics 闹钟 倒计时",
                activeCountText = "$xiaoAiActive/2 项已启用"
            ),
            HostAppEntry(
                packageName = HyperOsEnvironment.PKG_DESKCLOCK,
                displayName = "时钟",
                verifiedVersion = "18.28.0",
                installedVersion = env?.deskClockVersion.orEmpty().ifBlank { "未知" },
                installed = env?.deskClockInstalled ?: true,
                keywords = "时钟 闹钟 deskclock 早八 课表联动 倒计时 防呆",
                activeCountText = "$clockActive/1 项已启用"
            ),
            HostAppEntry(
                packageName = HyperOsEnvironment.KEY_PASSKEY_GROUP,
                displayName = "通行密钥增强（HyperPasskey）",
                subtitle = "system · 设置 · 手机管家 · 扫一扫",
                verifiedVersion = "HyperOS 4 / Android 17",
                installedVersion = "4 个作用域",
                installed = true,
                keywords = "通行密钥 passkey fido gms 凭据 自动填充 扫码 system settings securitycenter scanner",
                activeCountText = "$passkeyActive/4 项已启用",
                customIcon = LineArtIcons.KeyPermission
            )
        )
    }

    val filteredApps = remember(allApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) allApps
        else allApps.filter {
            it.displayName.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "HyperEnhanced",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onRefreshEnv) {
                        Icon(
                            imageVector = LineArtIcons.Refresh,
                            contentDescription = "刷新环境状态",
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
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero activation card (LSPosed style)
        item {
            val heroShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .springPressClickable(scaleDown = 0.98f, onClick = onRefreshEnv)
                    .clip(heroShape)
                    .background(heroContainer, heroShape)
                    .border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(listOf(heroBorderTop, heroBorderBottom)),
                        shape = heroShape
                    )
            ) {
                Icon(
                    imageVector = LineArtIcons.CheckCircle,
                    contentDescription = null,
                    tint = heroBadgeColor,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(118.dp)
                        .offset(x = 18.dp, y = 24.dp)
                        .graphicsLayer {
                            scaleX = watermarkScale
                            scaleY = watermarkScale
                            alpha = watermarkAlpha
                        }
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val lspApi = remember(lsposedFramework) {
                        Regex("""API\s*(\d+)""", RegexOption.IGNORE_CASE)
                            .find(lsposedFramework)?.groupValues?.getOrNull(1) ?: "102"
                    }
                    Text(
                        text = when {
                            fullyActive -> "已激活"
                            partialActive -> "部分激活"
                            env == null -> "检测中"
                            else -> "未激活"
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroTitleColor
                    )
                    Text(
                        text = when {
                            env == null -> "ROOT · 检测中"
                            rootGranted -> "ROOT · 已授权"
                            else -> "ROOT · 未授权"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = heroSubContent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            env == null -> "LSPosed · 检测中"
                            lsposedActive -> "LSPosed · API $lspApi"
                            else -> "LSPosed · 未激活"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = heroSubContent
                    )
                }
            }
        }

        // Rounded pill search bar (HyperCeiler style)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperCeilerInputSurface(cornerRadius = 24.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = LineArtIcons.Search,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "搜索应用名、包名或增强功能",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MiuixTheme.textStyles.body2.copy(
                            color = MiuixTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item { SmallTitle(text = "系统应用增强") }

        // Per-host-app rounded card (HyperCeiler style, real system icons, zero noisy dividers)
        item {
            HyperCeilerCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (filteredApps.isEmpty()) {
                    Text(
                        text = "未找到匹配的系统应用",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 6.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        filteredApps.forEach { app ->
                            HostAppRow(
                                entry = app,
                                onClick = { onOpenHostApp(app.packageName) }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun HostAppRow(
    entry: HostAppEntry,
    onClick: () -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val neutralBadgeFg = if (isDark) Color.White.copy(alpha = 0.78f) else Color(0xFF47505E)
    val iconBitmap = if (entry.customIcon == null) rememberAppIconBitmap(entry.packageName) else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .springPressClickable(scaleDown = 0.98f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = entry.displayName,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(neutralBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = entry.customIcon ?: LineArtIcons.CalendarImport,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = entry.displayName,
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusBadge(
                    text = entry.activeCountText,
                    containerColor = neutralBadgeBg,
                    contentColor = neutralBadgeFg
                )
            }
            Text(
                text = entry.subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = LineArtIcons.ChevronRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HostAppDetailScreen(
    packageName: String,
    env: EnvironmentStatus?,
    prefs: ModulePreferences,
    onBack: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onConfirmRestartApp: (String, String) -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    val isPasskeyGroup = packageName == HyperOsEnvironment.KEY_PASSKEY_GROUP
    var restartTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val (title, verifiedVersion, installedVersion) = when (packageName) {
        HyperOsEnvironment.PKG_CALENDAR -> Triple(
            "日历",
            "18.0.1.36",
            env?.calendarVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_XIAOAI -> Triple(
            "超级小爱",
            "HyperOS 4",
            env?.xiaoAiVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.KEY_PASSKEY_GROUP -> Triple(
            "通行密钥增强",
            "HyperPasskey v1.6.0-beta1",
            "Android 17 / HyperOS 4"
        )
        else -> Triple(
            "时钟",
            "18.28.0",
            env?.deskClockVersion.orEmpty().ifBlank { "未知" }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = title,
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
                actions = {
                    if (!isPasskeyGroup) {
                        IconButton(onClick = { restartTarget = packageName to title }) {
                            Icon(
                                imageVector = LineArtIcons.Refresh,
                                contentDescription = "重启$title",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = paddingValues.calculateTopPadding() + 8.dp,
                bottom = paddingValues.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (packageName) {
                HyperOsEnvironment.PKG_CALENDAR -> {
                    item { SmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "注入「.ics 文件导入」",
                                summary = "在小米日历设置页使用原生 Picker 选择 .ics 文件并导入为独立合订集",
                                checked = prefs.calendarInjectIcsImport,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(calendarInjectIcsImport = it))
                                }
                            )
                            SwitchPreference(
                                title = "注入「预设与合订集管理」",
                                summary = "课程表、历史上的今天、法定节假日、农历与在线订阅导入及一键整组删除",
                                checked = prefs.calendarInjectPresets,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(calendarInjectPresets = it))
                                }
                            )
                            SwitchPreference(
                                title = "注入「导出日历为 .ics」",
                                summary = "将任意本地日历或合订集导出为标准 RFC 5545 .ics 文件",
                                checked = prefs.calendarInjectExport,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(calendarInjectExport = it))
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "导入默认行为") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "同名合订集覆盖更新",
                                summary = "关闭后将保留旧日程并以追加模式写入",
                                checked = prefs.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
                                onCheckedChange = { checked ->
                                    onUpdatePrefs(
                                        prefs.copy(
                                            dedupMode = if (checked) ImportDedupMode.REPLACE_BY_UID_OR_SOURCE
                                            else ImportDedupMode.APPEND
                                        )
                                    )
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "零存储权限，全程走系统 SAF Picker 选择文件。每个导入的课表、预设或在线订阅均为独立本地子日历，可在小米日历原生日历列表中单独开关显隐与配色，并在「预设与合订集管理」中一键彻底删除。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_XIAOAI -> {
                    item { SmallTitle(text = "小爱课程表增强") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "「教务网站导入」原地复活",
                                summary = "接管小爱课程表设置页已下线的教务导入按钮，直接唤起 .ics 课表导入弹窗",
                                checked = prefs.xiaoAiReviveAcademicImport,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(xiaoAiReviveAcademicImport = it))
                                }
                            )
                            SwitchPreference(
                                title = "接管「课程提醒」入口",
                                summary = "点击小爱课程表「课程提醒」时弹出智能早课/午休起床闹钟控制面板",
                                checked = prefs.xiaoAiTakeoverCourseReminder,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(xiaoAiTakeoverCourseReminder = it))
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "云端多课表特性") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "复用小爱已登录态直接调用云端多课表接口：始终新建独立云端课表（存在同名时自动追加序号）、先切换当前表再批量上传课程，并按 5 / 7 / 3（共 15 节，含午间课程）精准同步节数与作息时间，返回小爱后自动刷新生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.KEY_PASSKEY_GROUP -> {
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 HyperPasskey",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 io.github.howard20181.hyperpasskey（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块，再启用本模块新增的 4 个作用域，避免重复 Hook 冲突。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "作用域功能开关（移植自 HyperPasskey · GPL-3.0）") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "系统框架（system）",
                                summary = "修复 RequestSession 混合扫码与 GMS 原生 CredMan 选择器（修改后需重启手机）",
                                checked = prefs.passkeySystemServer,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(passkeySystemServer = it))
                                }
                            )
                            SwitchPreference(
                                title = "系统设置（com.android.settings）",
                                summary = "恢复通行密钥/自动填充设置项，并修复 Android 17 第三方管理器开关失灵",
                                checked = prefs.passkeySettings,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(passkeySettings = it))
                                }
                            )
                            SwitchPreference(
                                title = "手机管家（com.miui.securitycenter）",
                                summary = "拦截开机或后台静默重置自动填充与凭据管理服务",
                                checked = prefs.passkeySecurityCenter,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(passkeySecurityCenter = it))
                                }
                            )
                            SwitchPreference(
                                title = "扫一扫（com.xiaomi.scanner）",
                                summary = "阻止小米扫一扫劫持 FIDO / Passkey 二维码",
                                checked = prefs.passkeyScanner,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(passkeyScanner = it))
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "作用域生效与安全重启") }
                    item {
                        val isDarkDetail = MiuixTheme.colorScheme.background.luminance() < 0.5f
                        val detailBadgeBg = if (isDarkDetail) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                        val detailBadgeFg = if (isDarkDetail) Color.White.copy(alpha = 0.78f) else Color(0xFF47505E)
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "系统框架（system）",
                                            style = MiuixTheme.textStyles.body1,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "禁止单应用强停，开关或作用域变更后请重启手机生效",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    }
                                    StatusBadge(
                                        text = "需重启手机",
                                        containerColor = detailBadgeBg,
                                        contentColor = detailBadgeFg
                                    )
                                }
                                listOf(
                                    Triple(HyperOsEnvironment.PKG_SETTINGS, "系统设置", env?.settingsVersion.orEmpty()),
                                    Triple(HyperOsEnvironment.PKG_SECURITY_CENTER, "手机管家", env?.securityCenterVersion.orEmpty()),
                                    Triple(HyperOsEnvironment.PKG_XIAOMI_SCANNER, "扫一扫", env?.scannerVersion.orEmpty())
                                ).forEach { (pkg, label, ver) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { restartTarget = pkg to label }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "重启$label",
                                                style = MiuixTheme.textStyles.body1,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (ver.isNotBlank()) "$pkg · $ver" else pkg,
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                            )
                                        }
                                        Icon(
                                            imageVector = LineArtIcons.Refresh,
                                            contentDescription = "重启$label",
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "DexKit 特征引擎仅在「系统设置」与「手机管家」命中且开关开启时按需延迟加载，结果持久化缓存至设备保护存储，不影响 system_server、日历、小爱、时钟与扫一扫的启动性能。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                else -> {
                    item { SmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            SwitchPreference(
                                title = "注入「课表闹钟与上课倒计时」总控",
                                summary = "在小米时钟设置页注入防呆入口，随时查看或关闭早课/午休闹钟与实时上课倒计时",
                                checked = prefs.deskClockInjectAlarmControl,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(deskClockInjectAlarmControl = it))
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "请在 LSPosed 管理器中勾选「时钟（com.android.deskclock）」作用域并重启时钟后生效。除本设置页外，也可在小米时钟闹钟列表、小爱课程表「课程提醒」以及实时倒计时通知中随时关闭。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "已适配 $verifiedVersion · 已安装 $installedVersion",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp)
                )
            }
        }

        // Native MIUIX bottom-anchored confirmation dialog for one-hand thumb reach
        val activeRestart = restartTarget
        OverlayDialog(
            show = activeRestart != null,
            title = "确认重启「${activeRestart?.second.orEmpty()}」？",
            summary = "将通过 KernelSU 强制停止 ${activeRestart?.second.orEmpty()}（${activeRestart?.first.orEmpty()}）进程以使最新增强设置生效，未保存的页面状态可能会丢失。",
            onDismissRequest = { restartTarget = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { restartTarget = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认重启",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val target = restartTarget
                        restartTarget = null
                        if (target != null && target.first != HyperOsEnvironment.PKG_SYSTEM) {
                            onConfirmRestartApp(target.first, target.second)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsTab(
    prefs: ModulePreferences,
    env: EnvironmentStatus?,
    bottomNavPadding: androidx.compose.ui.unit.Dp,
    onOpenThemeSettings: () -> Unit,
    onGrantPermissionsRoot: () -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    val themeModeLabel = when (prefs.themeMode) {
        AppThemeMode.SYSTEM -> "跟随系统"
        AppThemeMode.LIGHT -> "浅色"
        AppThemeMode.DARK -> "深色"
    }
    val blurLabel = when {
        !prefs.enableBlur -> "关闭模糊"
        prefs.enableLiquidGlass -> "液态玻璃"
        else -> "毛玻璃"
    }
    val themeSummary = "$themeModeLabel · $blurLabel · ${prefs.uiScalePercent}%"

    Scaffold(
        topBar = {
            TopAppBar(
                title = "设置",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onGrantPermissionsRoot) {
                        Icon(
                            imageVector = LineArtIcons.KeyPermission,
                            contentDescription = "补齐权限",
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
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SmallTitle(text = "主题") }

            item {
                HyperCeilerCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenThemeSettings)
                            .padding(vertical = 10.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "主题设置",
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = themeSummary,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Icon(
                            imageVector = LineArtIcons.ChevronRight,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item { SmallTitle(text = "权限管理") }

            item {
                HyperCeilerCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoRow(
                            icon = LineArtIcons.KeyPermission,
                            title = "系统权限补齐",
                            subtitle = if (env?.kernelSuRootGranted == true) {
                                "通过 KernelSU 静默授予日历、通知与精准闹钟权限（不需要所有文件权限）"
                            } else {
                                "通过系统弹窗申请日历与通知权限（全程采用 Picker API，零存储权限）"
                            }
                        )
                        TextButton(
                            text = if (env?.kernelSuRootGranted == true) "一键 Root 补齐权限" else "申请系统权限",
                            onClick = onGrantPermissionsRoot,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberAppIconBitmap(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { 42.dp.roundToPx().coerceIn(96, 256) }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = packageName, key2 = targetPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, targetPx, targetPx)
                drawable.draw(canvas)
                bitmap.asImageBitmap()
            }.getOrNull()
        }
    }
    return bitmap
}

@Composable
private fun DraggableFloatingNavBar(
    items: List<NavigationItem>,
    pagerState: PagerState,
    homeBadgeCount: Int,
    backdrop: LayerBackdrop,
    enableBlur: Boolean,
    enableLiquidGlass: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalInsetPx = with(density) { 6.dp.toPx() }
    val onSelectState by rememberUpdatedState(onSelect)
    val selectedIndex by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    val barWidthPx = remember { mutableIntStateOf(0) }
    val dragging = remember { mutableStateOf(false) }
    val previewIndex = remember { mutableIntStateOf(-1) }
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    var settleGen by remember { mutableIntStateOf(0) }
    var programmaticTarget by remember { mutableStateOf<Int?>(null) }

    fun animateIndicator(
        newLeft: Float,
        newRight: Float,
        leftSpring: SpringSpec<Float> = if (newLeft <= left.value) HyperMotion.NavIndicatorLead else HyperMotion.NavIndicatorTrail,
        rightSpring: SpringSpec<Float> = if (newLeft > left.value) HyperMotion.NavIndicatorLead else HyperMotion.NavIndicatorTrail
    ) {
        if (left.targetValue == newLeft && right.targetValue == newRight) return
        scope.launch { left.animateTo(newLeft, leftSpring) }
        scope.launch { right.animateTo(newRight, rightSpring) }
    }

    // Single collector tracks HorizontalPager progress smoothly with zero recomposition per frame
    LaunchedEffect(pagerState, items.size) {
        snapshotFlow {
            Triple(
                pagerState.currentPage + pagerState.currentPageOffsetFraction,
                pagerState.isScrollInProgress,
                barWidthPx.intValue
            )
        }.collect { (posRaw, pagerBusy, widthInt) ->
            val target = programmaticTarget
            if (target != null && !pagerBusy && pagerState.currentPage == target) {
                programmaticTarget = null
            }
            if (dragging.value || programmaticTarget != null || !pagerBusy) return@collect
            val w = widthInt.toFloat()
            if (w <= horizontalInsetPx * 2f) return@collect
            val slotW = (w - horizontalInsetPx * 2f) / items.size
            val pos = posRaw.coerceIn(0f, items.lastIndex.toFloat())
            val l = horizontalInsetPx + pos * slotW
            left.snapTo(l)
            right.snapTo(l + slotW)
        }
    }

    // Settle capsule cleanly whenever drag or pager scrolling ends
    LaunchedEffect(selectedIndex, settleGen, items.size, pagerState) {
        snapshotFlow { Triple(barWidthPx.intValue, dragging.value, pagerState.isScrollInProgress) }
            .collectLatest { (currentW, isDrag, pagerBusy) ->
                if (isDrag) return@collectLatest
                if (pagerBusy && programmaticTarget == null) return@collectLatest
                val w = currentW.toFloat()
                if (w <= horizontalInsetPx * 2f) return@collectLatest
                val slotW = (w - horizontalInsetPx * 2f) / items.size
                val targetIndex = programmaticTarget ?: selectedIndex
                val targetL = horizontalInsetPx + targetIndex * slotW
                val targetR = targetL + slotW
                if (right.value <= left.value) {
                    left.snapTo(targetL)
                    right.snapTo(targetR)
                } else {
                    animateIndicator(targetL, targetR)
                }
            }
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val useLiquidGlass = enableBlur && enableLiquidGlass && isRuntimeShaderSupported()
    val useGaussianBlur = enableBlur && !useLiquidGlass
    val navTint = when {
        useLiquidGlass && isDark -> Color(0x66141416)
        useLiquidGlass -> Color(0x70F5F5F7)
        useGaussianBlur && isDark -> Color(0xA6141416)
        useGaussianBlur -> Color(0xB8F5F5F7)
        isDark -> Color(0xEB1A1A1C)
        else -> Color(0xF2FFFFFF)
    }
    val navBorderBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
            } else {
                listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.08f))
            }
        )
    }
    val indicatorColor by animateColorAsState(
        targetValue = when {
            isDark && dragging.value -> Color.White.copy(alpha = 0.18f)
            isDark -> Color.White.copy(alpha = 0.13f)
            dragging.value -> Color.Black.copy(alpha = 0.10f)
            else -> Color.Black.copy(alpha = 0.06f)
        },
        animationSpec = tween(150),
        label = "navIndicatorColor"
    )
    val navBlurColors = remember(navTint) {
        BlurColors(blendColors = listOf(BlendColorEntry(color = navTint)))
    }
    val navShape = RoundedCornerShape(30.dp)

    // Liquid glass resources (BakaSU + AndroidLiquidGlass + miuix-material)
    val tabLayer = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabLayer)
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    val liquidActive = dragging.value || pagerState.isScrollInProgress
    val liquidProgress by animateFloatAsState(
        targetValue = if (liquidActive) 1f else 0f,
        animationSpec = if (liquidActive) {
            androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 500f)
        } else {
            androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 850f)
        },
        label = "liquidGlassProgress"
    )
    val tilt = if (useLiquidGlass) rememberDeviceTilt() else null
    val tiltAngle by remember(tilt) {
        derivedStateOf {
            val g = tilt?.value ?: return@derivedStateOf (-PI / 2).toFloat()
            val step = (PI / 60).toFloat()
            if (g.gravityX * g.gravityX + g.gravityY * g.gravityY > 0.01f) {
                (atan2(g.gravityY, g.gravityX) / step).roundToInt() * step
            } else {
                (-PI / 2).toFloat()
            }
        }
    }
    val barEdge = if (useLiquidGlass) {
        val a = tiltAngle + (-PI / 4).toFloat()
        EdgeStroke(
            width = 1.dp,
            bevel = 2.dp,
            color = Color.White.copy(alpha = if (isDark) 0.18f else 0.36f),
            primary = EdgeLightSource(0.5f + cos(a), 0.7f + sin(a), -0.05f),
            secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, intensity = 0.4f),
            peak = EdgePeak.Dual
        )
    } else null
    val lensEdge = if (useLiquidGlass) {
        val a = tiltAngle + (PI / 2).toFloat()
        EdgeStroke(
            width = 1.dp,
            bevel = 2.dp,
            color = Color.White.copy(alpha = if (isDark) 0.22f else 0.42f),
            primary = EdgeLightSource(0.5f + cos(a), 0.7f + sin(a), -0.05f),
            secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, intensity = 0.4f),
            peak = EdgePeak.Dual
        )
    } else null
    val shadeTint = if (isDark) Color.White else Color.Black

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val outerSurfaceModifier = when {
            useLiquidGlass -> Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        padding = maxOf(padding, 40.dp.toPx())
                        vibrancy()
                        blur(4.dp.toPx())
                        lens(refractionHeight = 24.dp.toPx(), refractionAmount = 24.dp.toPx())
                    },
                    onDrawSurface = { drawRect(navTint) },
                    onDrawFront = {
                        barEdge?.let { drawEdgeStroke(CircleShape, it, alpha = 0.75f) }
                    }
                )
                .then(highlight.modifier)
                .then(highlight.gestureModifier)
            useGaussianBlur -> Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { navShape },
                    effects = {
                        textureBlurEffect(blurRadiusX = 24f, colors = navBlurColors)
                    }
                )
                .clip(navShape)
                .border(width = 0.75.dp, brush = navBorderBrush, shape = navShape)
            else -> Modifier
                .clip(navShape)
                .background(navTint, navShape)
                .border(width = 0.75.dp, brush = navBorderBrush, shape = navShape)
        }

        Box(
            modifier = Modifier
                .widthIn(min = 248.dp, max = 336.dp)
                .fillMaxWidth(0.78f)
                .height(60.dp)
                .graphicsLayer {
                    if (useLiquidGlass && size.width > 0f) {
                        val s = 1f + 12.dp.toPx() * liquidProgress / size.width
                        scaleX = s
                        scaleY = s
                    }
                }
                .shadow(
                    elevation = 10.dp,
                    shape = if (useLiquidGlass) CircleShape else navShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f)
                )
                .then(outerSurfaceModifier)
                .onSizeChanged { barWidthPx.intValue = it.width }
                .pointerInput(items.size, horizontalInsetPx, layoutDirection) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        if (w <= horizontalInsetPx * 2f) return@awaitEachGesture
                        val slotW = (w - horizontalInsetPx * 2f) / items.size
                        val isRtl = layoutDirection == LayoutDirection.Rtl
                        fun logicalX(x: Float): Float = if (isRtl) w - x else x
                        fun indexAt(lx: Float): Int = ((lx - horizontalInsetPx) / slotW)
                            .toInt()
                            .coerceIn(0, items.lastIndex)

                        val downX = logicalX(down.position.x)
                        var curIdx = indexAt(downX)
                        previewIndex.intValue = curIdx
                        dragging.value = true
                        programmaticTarget = null
                        val initL = horizontalInsetPx + curIdx * slotW
                        animateIndicator(initL, initL + slotW)
                        var grabOffset = Float.NaN
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                if (!change.pressed) {
                                    if (change.changedToUp()) {
                                        val finalIdx = indexAt(logicalX(change.position.x))
                                        if (finalIdx != currentSelectedIndex) {
                                            haptics.tick()
                                            programmaticTarget = finalIdx
                                        }
                                        onSelectState(finalIdx)
                                        change.consume()
                                    }
                                    break
                                }
                                val curX = logicalX(change.position.x)
                                if (grabOffset.isNaN()) {
                                    if (abs(curX - downX) < viewConfiguration.touchSlop) {
                                        val hoverIdx = indexAt(curX)
                                        if (hoverIdx != curIdx) {
                                            curIdx = hoverIdx
                                            previewIndex.intValue = hoverIdx
                                            haptics.tick()
                                        }
                                        continue
                                    }
                                    grabOffset = downX - initL
                                }
                                val minL = horizontalInsetPx
                                val maxL = (w - horizontalInsetPx - slotW).coerceAtLeast(minL)
                                val targetL = (curX - grabOffset).coerceIn(minL, maxL)
                                val rawDelta = change.position.x - change.previousPosition.x
                                val delta = if (isRtl) -rawDelta else rawDelta
                                val stretch = (delta * 0.28f).coerceIn(-12f, 12f)
                                val stretchedL = (targetL + minOf(0f, stretch)).coerceAtLeast(minL)
                                val stretchedR = (targetL + slotW + maxOf(0f, stretch)).coerceAtMost(w - horizontalInsetPx)
                                animateIndicator(
                                    newLeft = stretchedL,
                                    newRight = stretchedR,
                                    leftSpring = HyperMotion.NavDragFollow,
                                    rightSpring = HyperMotion.NavDragFollow
                                )
                                val nextIdx = indexAt(curX)
                                if (nextIdx != curIdx) {
                                    curIdx = nextIdx
                                    previewIndex.intValue = nextIdx
                                    haptics.tick()
                                }
                                change.consume()
                            }
                        } finally {
                            previewIndex.intValue = -1
                            dragging.value = false
                            settleGen++
                        }
                    }
                }
        ) {
            val indicatorLayoutModifier = Modifier
                .fillMaxSize()
                .padding(vertical = 5.dp)
                .layout { measurable, constraints ->
                    val fallbackSlotW = ((constraints.maxWidth - horizontalInsetPx * 2f) / items.size).coerceAtLeast(0f)
                    val l = if (right.value <= left.value) {
                        horizontalInsetPx + selectedIndex * fallbackSlotW
                    } else {
                        left.value
                    }
                    val r = if (right.value <= left.value) {
                        l + fallbackSlotW
                    } else {
                        right.value
                    }
                    val start = l.fastRoundToInt().coerceIn(0, constraints.maxWidth)
                    val width = (r.fastRoundToInt() - start).coerceIn(0, constraints.maxWidth - start)
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = width, maxWidth = width)
                    )
                    layout(constraints.maxWidth, placeable.height) {
                        placeable.placeRelative(IntOffset(start, 0))
                    }
                }

            val tabsRow: @Composable (Modifier) -> Unit = { rowMod ->
                Row(
                    modifier = rowMod
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeHighlight = if (previewIndex.intValue >= 0) previewIndex.intValue else selectedIndex
                    items.forEachIndexed { idx, item ->
                        val highlighted = idx == activeHighlight
                        val contentColor by animateColorAsState(
                            targetValue = when {
                                highlighted -> MiuixTheme.colorScheme.primary
                                isDark -> Color.White.copy(alpha = 0.86f)
                                else -> Color(0xFF1C1C1E).copy(alpha = 0.72f)
                            },
                            animationSpec = tween(150),
                            label = "navItemFg"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (highlighted) 1.06f else 0.96f,
                            animationSpec = HyperMotion.PressUp,
                            label = "navIconScale"
                        )
                        val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = badgeCount > 0,
                                    enter = scaleIn(HyperMotion.SnappySpring) + fadeIn(tween(180)),
                                    exit = scaleOut(HyperMotion.SnappySpring) + fadeOut(tween(150))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 9.dp, y = (-5).dp)
                                            .clip(CircleShape)
                                            .background(MiuixTheme.colorScheme.primary)
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                style = MiuixTheme.textStyles.footnote2,
                                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                                color = contentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (useLiquidGlass) {
                tabsRow(Modifier.layerBackdrop(tabLayer))
                Box(
                    modifier = indicatorLayoutModifier
                        .drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { CircleShape },
                            effects = {
                                val amount = liquidProgress.coerceIn(0f, 1f)
                                lens(
                                    refractionHeight = 10.dp.toPx() * amount,
                                    refractionAmount = 14.dp.toPx() * amount,
                                    depthEffect = true,
                                    chromaticAberration = 0.5f
                                )
                            },
                            layerBlock = {
                                scaleX = 1f + 0.24f * liquidProgress
                                scaleY = 1f + 0.30f * liquidProgress
                            },
                            onDrawSurface = {
                                val amount = liquidProgress.coerceIn(0f, 1f)
                                drawRect(shadeTint, alpha = 0.11f * (1f - amount))
                                drawRect(Color.Black, alpha = 0.03f * amount)
                            },
                            onDrawFront = {
                                if (liquidProgress > 0f) {
                                    lensEdge?.let { drawEdgeStroke(CircleShape, it, alpha = liquidProgress.coerceAtMost(1f)) }
                                }
                            }
                        )
                        .innerShadow(CircleShape) {
                            val amount = liquidProgress.coerceIn(0f, 1f)
                            if (amount == 0f) null else InnerShadow(radius = 8.dp * amount, alpha = amount)
                        }
                )
            } else {
                Box(
                    modifier = indicatorLayoutModifier
                        .clip(RoundedCornerShape(25.dp))
                        .background(indicatorColor)
                )
                tabsRow(Modifier)
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(20.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
