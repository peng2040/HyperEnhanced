package com.hyper.enhanced.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.reminder.ReminderConfig
import com.hyper.enhanced.reminder.ReminderScheduleLogic
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HyperEnhancedRoot(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    reminderConfig: ReminderConfig,
    pendingSchedule: CourseScheduleModel?,
    importing: Boolean,
    lastReport: CombinedImportReport?,
    onPickIcsFile: () -> Unit,
    onRefreshEnv: () -> Unit,
    onGrantPermissionsRoot: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onSendTestReminder: () -> Unit,
    onClearReminders: () -> Unit,
    onClosePreview: () -> Unit,
    onConfirmImport: (Boolean, Boolean, Boolean, Int, ImportDedupMode) -> Unit
) {
    val themeController = remember { ThemeController(ColorSchemeMode.MonetSystem) }
    val haptics = rememberHyperHaptics()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val navItems = remember {
        listOf(
            NavigationItem("概览", LineArtIcons.CalendarImport),
            NavigationItem("提醒", LineArtIcons.ScheduleBell),
            NavigationItem("设置", LineArtIcons.SettingsSliders)
        )
    }

    val upcomingCount = remember(reminderConfig) {
        ReminderScheduleLogic.upcomingItems(reminderConfig.items, System.currentTimeMillis(), limit = 99).size
    }

    MiuixTheme(controller = themeController) {
        AnimatedContent(
            targetState = pendingSchedule,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(HyperMotion.SpatialSpring) { -it / 6 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { it / 5 } + fadeOut(tween(180)))
                }
            },
            label = "rootPreviewTransition"
        ) { activeSchedule ->
            if (activeSchedule != null) {
                ImportPreviewScreen(
                    schedule = activeSchedule,
                    initialPrefs = prefs,
                    importing = importing,
                    report = lastReport,
                    onBack = {
                        haptics.tap()
                        onClosePreview()
                    },
                    onConfirmImport = onConfirmImport
                )
            } else {
                val scrollBehavior = MiuixScrollBehavior()
                val pageTitle = when (selectedTab) {
                    0 -> "HyperEnhanced"
                    1 -> "课表与提醒"
                    else -> "设置"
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
                                            haptics.confirm()
                                            onSendTestReminder()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = LineArtIcons.ScheduleBell,
                                            contentDescription = "发送测试提醒",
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
                                val badgeCount = if (index == 1 && upcomingCount > 0) upcomingCount else 0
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
                            0 -> OverviewImportTab(
                                env = env,
                                lsposedFramework = lsposedFramework,
                                reminderConfig = reminderConfig,
                                upcomingCount = upcomingCount,
                                lastReport = lastReport,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                onPickIcsFile = {
                                    haptics.tap()
                                    onPickIcsFile()
                                },
                                onRefreshEnv = {
                                    haptics.tap()
                                    onRefreshEnv()
                                },
                                onSendTestReminder = {
                                    haptics.confirm()
                                    onSendTestReminder()
                                },
                                onGrantPermissionsRoot = {
                                    haptics.tap()
                                    onGrantPermissionsRoot()
                                }
                            )
                            1 -> ReminderTab(
                                prefs = prefs,
                                reminderConfig = reminderConfig,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                onUpdatePrefs = { updated ->
                                    if (updated.enableModuleReminder != prefs.enableModuleReminder) {
                                        haptics.toggle(updated.enableModuleReminder)
                                    }
                                    onUpdatePrefs(updated)
                                },
                                onSendTestReminder = {
                                    haptics.confirm()
                                    onSendTestReminder()
                                },
                                onClearReminders = {
                                    haptics.reject()
                                    onClearReminders()
                                }
                            )
                            else -> SettingsTab(
                                prefs = prefs,
                                env = env,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                onUpdatePrefs = { updated ->
                                    if (updated.importToCalendar != prefs.importToCalendar) {
                                        haptics.toggle(updated.importToCalendar)
                                    } else if (updated.importToXiaoAi != prefs.importToXiaoAi) {
                                        haptics.toggle(updated.importToXiaoAi)
                                    } else if (updated.dedupMode != prefs.dedupMode) {
                                        haptics.toggle(updated.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
                                    } else if (updated.leadMinutes != prefs.leadMinutes) {
                                        haptics.tick()
                                    }
                                    onUpdatePrefs(updated)
                                },
                                onGrantPermissionsRoot = {
                                    haptics.tap()
                                    onGrantPermissionsRoot()
                                }
                            )
                        }
                    }
                }
            }
        }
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
private fun OverviewImportTab(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    reminderConfig: ReminderConfig,
    upcomingCount: Int,
    lastReport: CombinedImportReport?,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onPickIcsFile: () -> Unit,
    onRefreshEnv: () -> Unit,
    onSendTestReminder: () -> Unit,
    onGrantPermissionsRoot: () -> Unit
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero activation card inspired by LSPosed / MaxFreeForm / BakaSU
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
                            StatusBadge(text = "KSU", containerColor = heroContent.copy(alpha = 0.14f), contentColor = heroContent)
                        }
                        if (lsposedActive) {
                            StatusBadge(text = "LSPosed", containerColor = heroContent.copy(alpha = 0.14f), contentColor = heroContent)
                            StatusBadge(text = "API 102", containerColor = heroContent.copy(alpha = 0.14f), contentColor = heroContent)
                        }
                    }
                    Text(
                        text = when {
                            fullyActive -> lsposedFramework.ifBlank { "LSPosed 与 KernelSU 已就绪" }
                            rootGranted -> "KernelSU 已授权，请在 LSPosed 勾选作用域以启用课表注入"
                            else -> "免 Root 支持 .ics 解析、小米日历导入与课前提醒"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = heroSubContent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (reminderConfig.items.isNotEmpty()) {
                            "已登记 ${reminderConfig.items.size} 节课次 · 未来待提醒 $upcomingCount 节"
                        } else {
                            "尚未导入课程表 · 点击下方「导入 .ics」开始"
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = heroSubContent
                    )
                }
            }
        }

        // Quick action 4-column grid card inspired by Thanox
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "快捷操作",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        QuickActionCircle(
                            icon = LineArtIcons.CalendarImport,
                            label = "导入 .ics",
                            onClick = onPickIcsFile,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCircle(
                            icon = LineArtIcons.ScheduleBell,
                            label = "测试提醒",
                            onClick = onSendTestReminder,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCircle(
                            icon = LineArtIcons.KeyPermission,
                            label = if (rootGranted) "Root 授权" else "系统授权",
                            onClick = onGrantPermissionsRoot,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCircle(
                            icon = LineArtIcons.Refresh,
                            label = "刷新状态",
                            onClick = onRefreshEnv,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = lastReport != null,
                enter = fadeIn(tween(240)) + expandVertically(HyperMotion.SizeSpring),
                exit = fadeOut(tween(180)) + shrinkVertically(HyperMotion.SizeSpring)
            ) {
                lastReport?.let { report ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = LineArtIcons.XiaoAiSparkle,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "最近导入：${report.scheduleName}",
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "共 ${report.courseCount} 门课程 · 已同步 ${reminderConfig.items.size} 节课次提醒",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SmallTitle(text = "环境与模块") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InfoRow(
                        icon = LineArtIcons.ShieldRoot,
                        title = "KernelSU Root 权限",
                        subtitle = when (env?.kernelSuRootGranted) {
                            true -> "已授权（支持小爱课程表写入与静默授权）"
                            false -> "未授权（仍可使用日历导入与模块课前提醒）"
                            null -> "检测中..."
                        }
                    )
                    InfoRow(
                        icon = LineArtIcons.XiaoAiSparkle,
                        title = "LSPosed 框架",
                        subtitle = when {
                            lsposedActive -> lsposedFramework.ifBlank { "已激活" }
                            env != null -> "未激活（勾选超级小爱与日历作用域）"
                            else -> "检测中..."
                        }
                    )
                    InfoRow(
                        icon = LineArtIcons.CalendarImport,
                        title = "目标系统应用",
                        subtitle = if (env != null) {
                            "小米日历${if (env.calendarInstalled) "已安装" else "未安装"} · 超级小爱${if (env.xiaoAiInstalled) "已安装" else "未安装"}"
                        } else "检测中..."
                    )
                }
            }
        }

        item { SmallTitle(text = "设备信息") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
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
private fun QuickActionCircle(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .springPressClickable(scaleDown = 0.93f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MiuixTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1
        )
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

@Composable
private fun ReminderTab(
    prefs: ModulePreferences,
    reminderConfig: ReminderConfig,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onSendTestReminder: () -> Unit,
    onClearReminders: () -> Unit
) {
    val now = System.currentTimeMillis()
    val upcoming = remember(reminderConfig) {
        ReminderScheduleLogic.upcomingItems(reminderConfig.items, now, limit = 30)
    }
    val dateFmt = remember { DateTimeFormatter.ofPattern("MM-dd") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "开启课前双保险提醒",
                    summary = "提前 ${prefs.leadMinutes} 分钟弹出高优先级上课提醒通知",
                    checked = prefs.enableModuleReminder,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(enableModuleReminder = it)) }
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        text = "发送测试提醒",
                        onClick = onSendTestReminder,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "清空排程",
                        onClick = onClearReminders,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item { SmallTitle(text = "即将到来（${upcoming.size}）") }

        if (upcoming.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(20.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = LineArtIcons.ScheduleBell,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "暂无待提醒课程，请在「概览」页导入 .ics 课表文件",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        } else {
            items(upcoming, key = { it.id }) { item ->
                val zdt = Instant.ofEpochMilli(item.startEpochMillis).atZone(ZoneId.systemDefault())
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                    insideMargin = PaddingValues(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MiuixTheme.colorScheme.secondaryContainer)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = zdt.format(timeFmt),
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = zdt.format(dateFmt),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                if (item.location.isNotBlank()) add(item.location)
                                if (item.teacher.isNotBlank()) add(item.teacher)
                            }.joinToString(" · ").ifBlank { "未注明教室" }
                            Text(
                                text = meta,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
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
    val rootGranted = env?.kernelSuRootGranted == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SmallTitle(text = "导入默认项") }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "默认写入小米日历",
                        summary = "导入预览页默认勾选系统日历目标",
                        checked = prefs.importToCalendar,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(importToCalendar = it)) }
                    )
                    SwitchPreference(
                        title = "默认写入小爱课程表",
                        summary = "导入预览页默认勾选超级小爱课程表目标",
                        checked = prefs.importToXiaoAi,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(importToXiaoAi = it)) }
                    )
                    SwitchPreference(
                        title = "默认增量覆盖已有课表",
                        summary = "重复导入时替换本模块旧课表，保留个人日程",
                        checked = prefs.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
                        onCheckedChange = {
                            onUpdatePrefs(
                                prefs.copy(
                                    dedupMode = if (it) ImportDedupMode.REPLACE_BY_UID_OR_SOURCE else ImportDedupMode.APPEND
                                )
                            )
                        }
                    )
                }
            }
        }

        item { SmallTitle(text = "默认课前提醒提前量（${prefs.leadMinutes} 分钟）") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 30).forEach { mins ->
                        val selected = prefs.leadMinutes == mins
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.surfaceContainerHigh
                            },
                            animationSpec = tween(200),
                            label = "leadChipBg"
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (selected) {
                                MiuixTheme.colorScheme.onPrimary
                            } else {
                                MiuixTheme.colorScheme.onSurface
                            },
                            animationSpec = tween(200),
                            label = "leadChipFg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .springPressClickable(
                                    scaleDown = 0.93f,
                                    onClick = { onUpdatePrefs(prefs.copy(leadMinutes = mins)) }
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(chipBg)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mins}分",
                                style = MiuixTheme.textStyles.button,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = chipFg
                            )
                        }
                    }
                }
            }
        }

        item { SmallTitle(text = "权限与关于") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .springPressClickable(scaleDown = 0.97f, onClick = onGrantPermissionsRoot)
                            .clip(RoundedCornerShape(12.dp))
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = LineArtIcons.KeyPermission,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (rootGranted) {
                                    "通过 KernelSU 一键补全权限"
                                } else {
                                    "申请系统日历与通知运行时权限"
                                },
                                style = MiuixTheme.textStyles.body1,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (rootGranted) {
                                    "自动授予日历、通知与精准闹钟权限"
                                } else {
                                    "弹出系统授权框以启用日历写入与课前提醒"
                                },
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    InfoRow(
                        icon = LineArtIcons.DeviceInfo,
                        title = "HyperEnhanced v0.1.0",
                        subtitle = "KernelSU + LSPosed + MIUIX · 零网络权限 · 莫奈动态色"
                    )
                }
            }
        }
    }
}
