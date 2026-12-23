package com.hyper.enhanced.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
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
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

data class FeedbackBannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.nanoTime()
)

private data class PendingRestartTarget(
    val packageName: String,
    val displayName: String
)

private data class HostAppEntry(
    val packageName: String,
    val displayName: String,
    val verifiedVersion: String,
    val installedVersion: String,
    val installed: Boolean,
    val keywords: String,
    val activeCountText: String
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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeHostPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pendingRestart by remember { mutableStateOf<PendingRestartTarget?>(null) }

    // Android predictive back / gesture navigation adaptation
    BackHandler(enabled = pendingRestart != null) {
        haptics.tap()
        pendingRestart = null
    }
    BackHandler(enabled = pendingRestart == null && activeHostPackage != null) {
        haptics.tap()
        activeHostPackage = null
    }
    BackHandler(enabled = pendingRestart == null && activeHostPackage == null && selectedTab == 0 && searchQuery.isNotEmpty()) {
        haptics.tick()
        searchQuery = ""
    }
    BackHandler(enabled = pendingRestart == null && activeHostPackage == null && selectedTab != 0) {
        haptics.tick()
        selectedTab = 0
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
            prefs.deskClockInjectAlarmControl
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
                        onBack = {
                            haptics.tap()
                            activeHostPackage = null
                        },
                        onUpdatePrefs = { updated ->
                            haptics.toggle(true)
                            onUpdatePrefs(updated)
                        },
                        onRequestRestartApp = { pkg, name ->
                            haptics.tap()
                            pendingRestart = PendingRestartTarget(pkg, name)
                        }
                    )
                } else {
                val scrollBehavior = MiuixScrollBehavior()
                val pageTitle = when (selectedTab) {
                    0 -> "HyperEnhanced"
                    1 -> "设置"
                    else -> "关于"
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = pageTitle,
                            scrollBehavior = scrollBehavior,
                            actions = {
                                when (selectedTab) {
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
                                    1 -> IconButton(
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
                                    else -> IconButton(
                                        onClick = {
                                            haptics.tap()
                                            onRefreshEnv()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = LineArtIcons.Refresh,
                                            contentDescription = "重新检测环境",
                                            tint = MiuixTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        )
                    },
                    bottomBar = {
                        FloatingNavigationBar(
                            color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                            cornerRadius = 32.dp,
                            shadowElevation = 6.dp,
                            showDivider = true,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            navItems.forEachIndexed { index, item ->
                                val badgeCount = if (index == 0 && enabledFeatureCount > 0) enabledFeatureCount else 0
                                FloatingCapsuleNavItem(
                                    selected = selectedTab == index,
                                    icon = item.icon,
                                    label = item.label,
                                    badgeCount = badgeCount,
                                    onClick = {
                                        if (selectedTab != index) {
                                            haptics.tick()
                                            selectedTab = index
                                        }
                                    }
                                )
                            }
                        }
                    }
                ) { paddingValues ->
                    val contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = paddingValues.calculateTopPadding() + 8.dp,
                        bottom = paddingValues.calculateBottomPadding() + 92.dp
                    )

                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val forward = targetState > initialState
                            val dir = if (forward) 1 else -1
                            (slideInHorizontally(HyperMotion.SpatialSpring) { dir * (it / 7) } + fadeIn(tween(200)))
                                .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { -dir * (it / 9) } + fadeOut(tween(150)))
                        },
                        label = "tabTransition"
                    ) { tab ->
                        when (tab) {
                            0 -> HomeAppsTab(
                                env = env,
                                lsposedFramework = lsposedFramework,
                                prefs = prefs,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                onRefreshEnv = {
                                    haptics.tap()
                                    onRefreshEnv()
                                },
                                onOpenHostApp = { pkg ->
                                    haptics.tap()
                                    activeHostPackage = pkg
                                }
                            )
                            1 -> SettingsTab(
                                prefs = prefs,
                                env = env,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                onUpdatePrefs = { updated ->
                                    if (updated.dedupMode != prefs.dedupMode) {
                                        haptics.toggle(updated.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
                                    }
                                    onUpdatePrefs(updated)
                                },
                                onGrantPermissionsRoot = {
                                    haptics.tap()
                                    onGrantPermissionsRoot()
                                }
                            )
                            else -> AboutTab(
                                env = env,
                                lsposedFramework = lsposedFramework,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior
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

            // Secondary confirmation dialog for restarting a host scope
            val restartTarget = pendingRestart
            AnimatedVisibility(
                visible = restartTarget != null,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.fillMaxSize()
            ) {
                if (restartTarget != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    pendingRestart = null
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                ),
                            insideMargin = PaddingValues(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "确认重启「${restartTarget.displayName}」？",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "将通过 KernelSU 强制停止 ${restartTarget.displayName}（${restartTarget.packageName}）进程以使最新增强设置生效，未保存的页面状态可能会丢失。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TextButton(
                                        text = "取消",
                                        onClick = {
                                            haptics.tap()
                                            pendingRestart = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        text = "确认重启",
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        onClick = {
                                            val target = restartTarget
                                            pendingRestart = null
                                            haptics.confirm()
                                            onRestartHostApp(target.packageName, target.displayName)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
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

    val allApps = remember(env, calActive, xiaoAiActive, clockActive) {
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
                            rootGranted -> "KernelSU 已授权，请在 LSPosed 勾选日历与超级小爱作用域"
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
    val iconBitmap = rememberAppIconBitmap(entry.packageName)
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
                    imageVector = LineArtIcons.CalendarImport,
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
                    fontWeight = FontWeight.Medium
                )
                StatusBadge(
                    text = entry.activeCountText,
                    containerColor = MiuixTheme.colorScheme.secondaryContainer,
                    contentColor = MiuixTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = entry.packageName,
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
    onRequestRestartApp: (String, String) -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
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
                    IconButton(onClick = { onRequestRestartApp(packageName, title) }) {
                        Icon(
                            imageVector = LineArtIcons.Refresh,
                            contentDescription = "重启$title",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(21.dp)
                        )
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
                bottom = paddingValues.calculateBottomPadding() + 32.dp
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

            item { SmallTitle(text = "目标应用") }

            // Bottom target app restart card
            item {
                val iconBitmap = rememberAppIconBitmap(packageName)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .springPressClickable(scaleDown = 0.98f) {
                                onRequestRestartApp(packageName, title)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (iconBitmap != null) {
                            Image(
                                bitmap = iconBitmap,
                                contentDescription = title,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(11.dp))
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "重启$title",
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "已验证版本：$verifiedVersion",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Text(
                                text = "已安装版本：$installedVersion",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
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
private fun AboutTab(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior
) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0.0-rc1" }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SmallTitle(text = "模块信息") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InfoRow(
                        icon = LineArtIcons.InfoCircle,
                        title = "HyperEnhanced",
                        subtitle = "v$appVersion · 面向 HyperOS 4 的系统应用增强模块（MIUIX + 莫奈动态取色）"
                    )
                    InfoRow(
                        icon = LineArtIcons.ShieldRoot,
                        title = "KernelSU Root 权限",
                        subtitle = when (env?.kernelSuRootGranted) {
                            true -> "已授权（支持配置热同步、宿主重启与小爱云端课表写入）"
                            false -> "未授权（基础模式支持系统 .ics 打开方式与日历合订集导入）"
                            null -> "检测中..."
                        }
                    )
                    InfoRow(
                        icon = LineArtIcons.XiaoAiSparkle,
                        title = "LSPosed 框架",
                        subtitle = when {
                            env?.lsposedActive == true -> lsposedFramework.ifBlank { "已激活 (API 102)" }
                            env != null -> "未激活（请在 LSPosed 勾选日历与超级小爱作用域）"
                            else -> "检测中..."
                        }
                    )
                }
            }
        }

        item { SmallTitle(text = "设备与系统") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InfoRow(
                        icon = LineArtIcons.DeviceInfo,
                        title = "设备型号",
                        subtitle = "${Build.MANUFACTURER} ${Build.MODEL}"
                    )
                    InfoRow(
                        icon = LineArtIcons.SettingsSliders,
                        title = "系统版本",
                        subtitle = if (env != null) {
                            "${env.hyperOsVersion} · Android ${env.androidVersion} (API ${env.sdkInt})"
                        } else "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberAppIconBitmap(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val width = drawable.intrinsicWidth.coerceIn(64, 192)
            val height = drawable.intrinsicHeight.coerceIn(64, 192)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
private fun FloatingCapsuleNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MiuixTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = tween(220),
        label = "navItemBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MiuixTheme.colorScheme.onSecondaryContainer
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(200),
        label = "navItemFg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = HyperMotion.SnappySpring,
        label = "navIconScale"
    )

    Box(
        modifier = Modifier
            .springPressClickable(scaleDown = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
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
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1
            )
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
