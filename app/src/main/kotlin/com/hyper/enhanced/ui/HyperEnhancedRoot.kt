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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import kotlin.math.abs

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
    val themeController = remember { ThemeController(ColorSchemeMode.MonetSystem) }
    val haptics = rememberHyperHaptics()
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    var activeHostPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Android predictive back / gesture navigation adaptation (no redundant haptics on back)
    BackHandler(enabled = activeHostPackage != null) {
        activeHostPackage = null
    }
    BackHandler(enabled = activeHostPackage == null && pagerState.currentPage == 0 && searchQuery.isNotEmpty()) {
        searchQuery = ""
    }
    BackHandler(enabled = activeHostPackage == null && pagerState.currentPage != 0) {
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

    MiuixTheme(controller = themeController) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = activeHostPackage,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeOut(tween(180)))
                    }
                },
                label = "hostDetailTransition"
            ) { hostPkg ->
                if (hostPkg != null) {
                    HostAppDetailScreen(
                        packageName = hostPkg,
                        env = env,
                        prefs = prefs,
                        onBack = { activeHostPackage = null },
                        onUpdatePrefs = onUpdatePrefs,
                        onConfirmRestartApp = { pkg, name ->
                            haptics.confirm()
                            onRestartHostApp(pkg, name)
                        }
                    )
                } else {
                    val sb0 = MiuixScrollBehavior()
                    val sb1 = MiuixScrollBehavior()
                    val sb2 = MiuixScrollBehavior()
                    val scrollBehaviors = remember(sb0, sb1, sb2) { listOf(sb0, sb1, sb2) }
                    val activeScrollBehavior = scrollBehaviors[pagerState.currentPage]
                    val isAboutTab = pagerState.currentPage == 2
                    val pageTitle = when (pagerState.currentPage) {
                        0 -> "HyperEnhanced"
                        1 -> "设置"
                        else -> "关于"
                    }

                    Scaffold(
                        topBar = {
                            if (!isAboutTab) {
                                TopAppBar(
                                    title = pageTitle,
                                    scrollBehavior = activeScrollBehavior,
                                    actions = {
                                        when (pagerState.currentPage) {
                                            0 -> IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    onRefreshEnv()
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = LineArtIcons.Refresh,
                                                    contentDescription = "刷新环境状态",
                                                    tint = MiuixTheme.colorScheme.onBackground,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            else -> IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    onGrantPermissionsRoot()
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = LineArtIcons.KeyPermission,
                                                    contentDescription = "补齐权限",
                                                    tint = MiuixTheme.colorScheme.onBackground,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        },
                        bottomBar = {
                            DraggableFloatingNavBar(
                                items = navItems,
                                selectedIndex = pagerState.currentPage,
                                pagerScrollPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction,
                                isPagerScrolling = pagerState.isScrollInProgress,
                                homeBadgeCount = enabledFeatureCount,
                                onSelect = { targetIndex ->
                                    if (targetIndex != pagerState.currentPage) {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(targetIndex)
                                        }
                                    }
                                }
                            )
                        }
                    ) { paddingValues ->
                        val contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = paddingValues.calculateTopPadding() + 8.dp,
                            bottom = paddingValues.calculateBottomPadding() + 92.dp
                        )

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            beyondViewportPageCount = 1
                        ) { tab ->
                            when (tab) {
                                0 -> HomeAppsTab(
                                    env = env,
                                    lsposedFramework = lsposedFramework,
                                    prefs = prefs,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { searchQuery = it },
                                    contentPadding = contentPadding,
                                    scrollBehavior = scrollBehaviors[0],
                                    onRefreshEnv = {
                                        haptics.tap()
                                        onRefreshEnv()
                                    },
                                    onOpenHostApp = { pkg ->
                                        activeHostPackage = pkg
                                    }
                                )
                                1 -> SettingsTab(
                                    prefs = prefs,
                                    env = env,
                                    contentPadding = contentPadding,
                                    scrollBehavior = scrollBehaviors[1],
                                    onUpdatePrefs = onUpdatePrefs,
                                    onGrantPermissionsRoot = {
                                        haptics.tap()
                                        onGrantPermissionsRoot()
                                    }
                                )
                                else -> AboutScreen(
                                    env = env,
                                    lsposedFramework = lsposedFramework,
                                    isActiveTab = pagerState.currentPage == 2,
                                    bottomNavPadding = paddingValues.calculateBottomPadding() + 92.dp,
                                    onRefreshEnv = {
                                        haptics.tap()
                                        onRefreshEnv()
                                    }
                                )
                            }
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
                    val containerColor = if (msg.isError) {
                        MiuixTheme.colorScheme.secondaryContainer
                    } else {
                        MiuixTheme.colorScheme.primaryContainer
                    }
                    val contentColor = if (msg.isError) {
                        MiuixTheme.colorScheme.onSecondaryContainer
                    } else {
                        MiuixTheme.colorScheme.onPrimaryContainer
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(containerColor)
                            .clickable(onClick = onDismissFeedback)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (msg.isError) LineArtIcons.InfoCircle else LineArtIcons.CheckCircle,
                            contentDescription = null,
                            tint = contentColor,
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
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onRefreshEnv: () -> Unit,
    onOpenHostApp: (String) -> Unit
) {
    val rootGranted = env?.kernelSuRootGranted == true
    val lsposedActive = env?.lsposedActive == true
    val fullyActive = rootGranted && lsposedActive

    val heroContainer by animateColorAsState(
        targetValue = if (fullyActive || rootGranted) {
            MiuixTheme.colorScheme.primaryContainer
        } else {
            MiuixTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(280),
        label = "heroContainerColor"
    )
    val heroContent by animateColorAsState(
        targetValue = if (fullyActive || rootGranted) {
            MiuixTheme.colorScheme.onPrimaryContainer
        } else {
            MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "heroContentColor"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = if (fullyActive) 1.04f else if (rootGranted) 0.98f else 0.90f,
        animationSpec = HyperMotion.SnappySpring,
        label = "heroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = if (fullyActive) 0.22f else if (rootGranted) 0.16f else 0.10f,
        animationSpec = HyperMotion.EffectSpring,
        label = "heroWatermarkAlpha"
    )
    val heroSubContent = heroContent.copy(alpha = 0.78f)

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero activation card (LSPosed style)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .springPressClickable(scaleDown = 0.98f, onClick = onRefreshEnv)
                    .clip(RoundedCornerShape(22.dp))
                    .background(heroContainer)
            ) {
                Icon(
                    imageVector = LineArtIcons.CheckCircle,
                    contentDescription = null,
                    tint = heroContent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(116.dp)
                        .offset(x = 20.dp, y = 26.dp)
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
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                fullyActive -> "已激活"
                                rootGranted -> "工作中"
                                env == null -> "检测中"
                                else -> "基础模式"
                            },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = heroContent
                        )
                        if (rootGranted) {
                            StatusBadge("KSU", heroContent.copy(alpha = 0.14f), heroContent)
                        }
                        if (lsposedActive) {
                            StatusBadge("LSPosed", heroContent.copy(alpha = 0.14f), heroContent)
                            StatusBadge("API 102", heroContent.copy(alpha = 0.14f), heroContent)
                        }
                    }
                    Text(
                        text = when {
                            fullyActive -> lsposedFramework.ifBlank { "LSPosed 与 KernelSU 已就绪" }
                            rootGranted -> "KernelSU 已授权，请在 LSPosed 勾选 7 项推荐作用域"
                            else -> "已注册系统 .ics 打开方式，点击 .ics 文件即可弹出导入窗口"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = heroSubContent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "各项增强已集成至对应系统应用设置页 · 点击下方应用管理开关",
                        style = MiuixTheme.textStyles.footnote1,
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
                    .clip(RoundedCornerShape(24.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
            Card(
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

@Composable
private fun HostAppRow(
    entry: HostAppEntry,
    onClick: () -> Unit
) {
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
                    .background(MiuixTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = entry.customIcon ?: LineArtIcons.CalendarImport,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSecondaryContainer,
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
                    containerColor = MiuixTheme.colorScheme.secondaryContainer,
                    contentColor = MiuixTheme.colorScheme.onSecondaryContainer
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
                        Card(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        Card(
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
                        Card(modifier = Modifier.fillMaxWidth()) {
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
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "复用小爱已登录态直接调用云端多课表接口：自动创建或覆写目标课表、先切换当前表再批量上传课程，并按 5 / 7 / 3（共 15 节，含午间课程）精准同步节数与作息时间，返回小爱后自动刷新生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.KEY_PASSKEY_GROUP -> {
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item {
                            Card(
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
                        Card(modifier = Modifier.fillMaxWidth()) {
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
                        Card(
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
                                        containerColor = MiuixTheme.colorScheme.secondaryContainer,
                                        contentColor = MiuixTheme.colorScheme.onSecondaryContainer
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
                        Card(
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
                        Card(modifier = Modifier.fillMaxWidth()) {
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
                        Card(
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
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onGrantPermissionsRoot: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SmallTitle(text = "导入默认行为") }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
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

        item { SmallTitle(text = "权限管理") }

        item {
            Card(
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
    selectedIndex: Int,
    pagerScrollPosition: Float,
    isPagerScrolling: Boolean,
    homeBadgeCount: Int,
    onSelect: (Int) -> Unit
) {
    if (items.isEmpty()) return
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalInsetPx = with(density) { 6.dp.toPx() }
    val onSelectState by rememberUpdatedState(onSelect)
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

    // Clear programmatic target once pager finishes navigating there
    LaunchedEffect(selectedIndex, isPagerScrolling, programmaticTarget) {
        val target = programmaticTarget
        if (target != null && !isPagerScrolling && selectedIndex == target) {
            programmaticTarget = null
        }
    }

    // Sync continuously with HorizontalPager swipe only for user-driven page drags
    LaunchedEffect(pagerScrollPosition, isPagerScrolling, barWidthPx.intValue, programmaticTarget) {
        if (dragging.value || programmaticTarget != null) return@LaunchedEffect
        val w = barWidthPx.intValue.toFloat()
        if (w <= horizontalInsetPx * 2f) return@LaunchedEffect
        val slotW = (w - horizontalInsetPx * 2f) / items.size
        if (isPagerScrolling) {
            val pos = pagerScrollPosition.coerceIn(0f, items.lastIndex.toFloat())
            val l = horizontalInsetPx + pos * slotW
            val r = l + slotW
            left.snapTo(l)
            right.snapTo(r)
        }
    }

    // Settle capsule cleanly whenever drag or pager scrolling ends
    LaunchedEffect(selectedIndex, settleGen, items.size) {
        snapshotFlow { Triple(barWidthPx.intValue, dragging.value, isPagerScrolling) }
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

    val indicatorColor by animateColorAsState(
        targetValue = if (dragging.value) {
            MiuixTheme.colorScheme.secondaryContainer
        } else {
            MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f)
        },
        animationSpec = tween(150),
        label = "navIndicatorColor"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 248.dp, max = 336.dp)
                .fillMaxWidth(0.78f)
                .height(60.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.14f)
                )
                .clip(RoundedCornerShape(30.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f))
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
            // Continuous sliding capsule indicator
            Box(
                modifier = Modifier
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
                    .clip(RoundedCornerShape(25.dp))
                    .background(indicatorColor)
            )

            // Foreground icon + label slots
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeHighlight = if (previewIndex.intValue >= 0) previewIndex.intValue else selectedIndex
                items.forEachIndexed { idx, item ->
                    val highlighted = idx == activeHighlight
                    val contentColor by animateColorAsState(
                        targetValue = if (highlighted) {
                            MiuixTheme.colorScheme.onSecondaryContainer
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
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
