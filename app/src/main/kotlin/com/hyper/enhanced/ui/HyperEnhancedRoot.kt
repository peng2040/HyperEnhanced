package com.hyper.enhanced.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.reminder.ReminderConfig
import com.hyper.enhanced.reminder.ReminderScheduleLogic
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.icons.LineArtIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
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
    val themeController = remember { ThemeController(ColorSchemeMode.System) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val navItems = remember {
        listOf(
            NavigationItem("导入", LineArtIcons.CalendarImport),
            NavigationItem("课前提醒", LineArtIcons.ScheduleBell),
            NavigationItem("设置", LineArtIcons.SettingsSliders)
        )
    }

    MiuixTheme(controller = themeController) {
        if (pendingSchedule != null) {
            ImportPreviewScreen(
                schedule = pendingSchedule,
                initialPrefs = prefs,
                importing = importing,
                report = lastReport,
                onBack = onClosePreview,
                onConfirmImport = onConfirmImport
            )
            return@MiuixTheme
        }

        val scrollBehavior = MiuixScrollBehavior()
        val pageTitle = when (selectedTab) {
            0 -> "HyperEnhanced"
            1 -> "课表与提醒"
            else -> "模块设置"
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = pageTitle,
                    scrollBehavior = scrollBehavior
                )
            },
            bottomBar = {
                NavigationBar {
                    navItems.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = item.icon,
                            label = item.label
                        )
                    }
                }
            }
        ) { paddingValues ->
            val contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = paddingValues.calculateTopPadding() + 12.dp,
                bottom = paddingValues.calculateBottomPadding() + 24.dp
            )

            when (selectedTab) {
                0 -> OverviewImportTab(
                    env = env,
                    lsposedFramework = lsposedFramework,
                    reminderConfig = reminderConfig,
                    lastReport = lastReport,
                    contentPadding = contentPadding,
                    scrollBehavior = scrollBehavior,
                    onPickIcsFile = onPickIcsFile,
                    onRefreshEnv = onRefreshEnv,
                    onGrantPermissionsRoot = onGrantPermissionsRoot
                )
                1 -> ReminderTab(
                    prefs = prefs,
                    reminderConfig = reminderConfig,
                    contentPadding = contentPadding,
                    scrollBehavior = scrollBehavior,
                    onUpdatePrefs = onUpdatePrefs,
                    onSendTestReminder = onSendTestReminder,
                    onClearReminders = onClearReminders
                )
                else -> SettingsTab(
                    prefs = prefs,
                    env = env,
                    contentPadding = contentPadding,
                    scrollBehavior = scrollBehavior,
                    onUpdatePrefs = onUpdatePrefs,
                    onGrantPermissionsRoot = onGrantPermissionsRoot
                )
            }
        }
    }
}

@Composable
private fun OverviewImportTab(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    reminderConfig: ReminderConfig,
    lastReport: CombinedImportReport?,
    contentPadding: PaddingValues,
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior,
    onPickIcsFile: () -> Unit,
    onRefreshEnv: () -> Unit,
    onGrantPermissionsRoot: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = LineArtIcons.CalendarImport,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = ".ics 课程表与日程一键导入",
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "支持文件管理器 / 微信 / QQ 直接打开，或在此选择 .ics 文件",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                    Button(
                        onClick = onPickIcsFile,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "选择 .ics 文件导入",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        if (lastReport != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "最近导入：${lastReport.scheduleName}",
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "共 ${lastReport.courseCount} 门课程 · 已登记 ${reminderConfig.items.size} 节待提醒课次",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
        }

        item { SmallTitle(text = "HyperOS 4 运行环境诊断") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusLine(
                        icon = LineArtIcons.ShieldRoot,
                        title = "KernelSU Root 权限",
                        value = when (env?.kernelSuRootGranted) {
                            true -> "已授权"
                            false -> "未授权"
                            null -> "检测中..."
                        }
                    )
                    HorizontalDivider()
                    StatusLine(
                        icon = LineArtIcons.XiaoAiSparkle,
                        title = "LSPosed 框架状态",
                        value = when {
                            env?.lsposedActive == true -> lsposedFramework.ifBlank { "已激活" }
                            env != null -> "未激活（请在 LSPosed 勾选超级小爱与日历）"
                            else -> "检测中..."
                        }
                    )
                    HorizontalDivider()
                    StatusLine(
                        icon = LineArtIcons.CalendarImport,
                        title = "目标系统应用",
                        value = if (env != null) {
                            "${env.hyperOsVersion} (Android ${env.androidVersion}) · 日历${if (env.calendarInstalled) "✓" else "✗"} · 超级小爱${if (env.xiaoAiInstalled) "✓" else "✗"}"
                        } else "检测中..."
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            text = "刷新状态",
                            onClick = onRefreshEnv,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            text = if (env?.kernelSuRootGranted == true) "Root 一键补全权限" else "授予日历与通知权限",
                            onClick = onGrantPermissionsRoot,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderTab(
    prefs: ModulePreferences,
    reminderConfig: ReminderConfig,
    contentPadding: PaddingValues,
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onSendTestReminder: () -> Unit,
    onClearReminders: () -> Unit
) {
    val now = System.currentTimeMillis()
    val upcoming = remember(reminderConfig) {
        ReminderScheduleLogic.upcomingItems(reminderConfig.items, now, limit = 30)
    }
    val fmt = remember { DateTimeFormatter.ofPattern("MM-dd E HH:mm") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "开启课前双保险提醒",
                        summary = "提前 ${prefs.leadMinutes} 分钟弹出高优先级上课提醒通知",
                        checked = prefs.enableModuleReminder,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(enableModuleReminder = it)) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendTestReminder,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "发送测试提醒",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onPrimary
                    )
                }
                TextButton(
                    text = "清空排程",
                    onClick = onClearReminders,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item { SmallTitle(text = "即将到来的课程（${upcoming.size}）") }

        if (upcoming.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Text(
                        text = "暂无待提醒课程。请在「导入」页导入 .ics 课表文件。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        } else {
            items(upcoming, key = { it.id }) { item ->
                val startText = Instant.ofEpochMilli(item.startEpochMillis)
                    .atZone(ZoneId.systemDefault())
                    .format(fmt)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.title,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = buildList {
                                add(startText)
                                if (item.location.isNotBlank()) add(item.location)
                                if (item.teacher.isNotBlank()) add(item.teacher)
                            }.joinToString(" · "),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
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
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior,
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
        item { SmallTitle(text = "默认导入选项") }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SwitchPreference(
                        title = "默认写入小米日历",
                        summary = "导入预览页默认勾选系统日历目标",
                        checked = prefs.importToCalendar,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(importToCalendar = it)) }
                    )
                    HorizontalDivider()
                    SwitchPreference(
                        title = "默认写入小爱课程表",
                        summary = "导入预览页默认勾选超级小爱课程表目标",
                        checked = prefs.importToXiaoAi,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(importToXiaoAi = it)) }
                    )
                    HorizontalDivider()
                    SwitchPreference(
                        title = "默认增量覆盖已有课表",
                        summary = "重复导入时自动清理本模块上次导入的旧课表，保留个人日程",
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    if (prefs.leadMinutes == mins) {
                        Button(
                            onClick = { onUpdatePrefs(prefs.copy(leadMinutes = mins)) },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${mins}分",
                                style = MiuixTheme.textStyles.button,
                                color = MiuixTheme.colorScheme.onPrimary
                            )
                        }
                    } else {
                        TextButton(
                            text = "${mins}分",
                            onClick = { onUpdatePrefs(prefs.copy(leadMinutes = mins)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item { SmallTitle(text = "权限与关于") }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "HyperEnhanced v0.1.0",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "KernelSU + LSPosed + MIUIX · 零网络权限 · 第一期覆盖 .ics 导入小米日历、超级小爱课程表与课前双保险提醒。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    TextButton(
                        text = if (env?.kernelSuRootGranted == true) {
                            "通过 KernelSU 一键授予日历 / 通知 / 精准闹钟权限"
                        } else {
                            "申请系统日历与通知运行时权限"
                        },
                        onClick = onGrantPermissionsRoot,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
