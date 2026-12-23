package com.hyper.enhanced.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.ics.ParsedCourse
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ImportPreviewScreen(
    schedule: CourseScheduleModel,
    initialPrefs: ModulePreferences,
    importing: Boolean,
    report: CombinedImportReport?,
    onBack: () -> Unit,
    onConfirmImport: (
        toCalendar: Boolean,
        toXiaoAi: Boolean,
        enableReminder: Boolean,
        leadMinutes: Int,
        dedupMode: ImportDedupMode
    ) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    var toCalendar by remember(initialPrefs) { mutableStateOf(initialPrefs.importToCalendar) }
    var toXiaoAi by remember(initialPrefs) { mutableStateOf(initialPrefs.importToXiaoAi) }
    var enableReminder by remember(initialPrefs) { mutableStateOf(initialPrefs.enableModuleReminder) }
    var leadMinutes by remember(initialPrefs) { mutableIntStateOf(initialPrefs.leadMinutes) }
    var replaceMode by remember(initialPrefs) {
        mutableStateOf(initialPrefs.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
    }

    LaunchedEffect(report) {
        if (report != null) {
            val anyFailed = (report.calendarResult?.success == false) && (report.xiaoAiResult?.success == false)
            if (anyFailed) haptics.reject() else haptics.confirm()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "导入 .ics 预览",
                scrollBehavior = scrollBehavior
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
                top = paddingValues.calculateTopPadding() + 12.dp,
                bottom = paddingValues.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = LineArtIcons.CalendarImport,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = schedule.name,
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "共解析 ${schedule.courses.size} 门课程 · ${schedule.rawEvents.size} 条事件 · 学期起始周一 ${schedule.semesterStartDate}（共 ${schedule.totalWeeks} 周）",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = report != null,
                    enter = fadeIn(tween(240)) + expandVertically(HyperMotion.SizeSpring),
                    exit = fadeOut(tween(180)) + shrinkVertically(HyperMotion.SizeSpring)
                ) {
                    report?.let { res ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "导入执行结果",
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.primary
                                )
                                res.calendarResult?.let { cal ->
                                    val status = if (cal.success) {
                                        "小米日历：已写入 ${cal.insertedCount} 条（替换旧记录 ${cal.replacedCount} 条，提前 ${cal.reminderMinutes} 分钟提醒）"
                                    } else {
                                        "小米日历失败：${cal.errorMessage}"
                                    }
                                    Text(text = status, style = MiuixTheme.textStyles.body2)
                                }
                                res.xiaoAiResult?.let { xa ->
                                    val status = if (xa.success) {
                                        "小爱课程表：已同步 ${xa.courseCount} 门课程并发送刷新广播"
                                    } else {
                                        "小爱课程表失败：${xa.errorMessage}"
                                    }
                                    Text(text = status, style = MiuixTheme.textStyles.body2)
                                }
                                val nextText = res.nextReminder?.let {
                                    "模块强提醒：已排定下节「${it.item.title}」（提前 ${it.leadMinutes} 分钟）"
                                } ?: "模块强提醒：当前无未来待提醒课程"
                                Text(
                                    text = nextText,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }

            item { SmallTitle(text = "写入目标与策略") }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            title = "写入小米日历",
                            summary = "同步事件与原生课前提醒到系统日历（保留原有个人日程）",
                            checked = toCalendar,
                            onCheckedChange = {
                                haptics.toggle(it)
                                toCalendar = it
                            }
                        )
                        HorizontalDivider()
                        SwitchPreference(
                            title = "写入超级小爱 · 小爱课程表",
                            summary = "通过 KernelSU + LSPosed 注入课程数据并刷新小爱课表组件",
                            checked = toXiaoAi,
                            onCheckedChange = {
                                haptics.toggle(it)
                                toXiaoAi = it
                            }
                        )
                        HorizontalDivider()
                        SwitchPreference(
                            title = "开启模块课前双保险提醒",
                            summary = "通过 AlarmManager 精准定时弹出高优先级上课提醒通知",
                            checked = enableReminder,
                            onCheckedChange = {
                                haptics.toggle(it)
                                enableReminder = it
                            }
                        )
                        HorizontalDivider()
                        SwitchPreference(
                            title = "覆盖/增量更新已有课表",
                            summary = if (replaceMode) "替换本模块上次导入的旧课表记录" else "仅追加，不清理历史导入记录",
                            checked = replaceMode,
                            onCheckedChange = {
                                haptics.toggle(it)
                                replaceMode = it
                            }
                        )
                    }
                }
            }

            item { SmallTitle(text = "课前提前提醒时间（当前：${leadMinutes} 分钟）") }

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
                            val selected = leadMinutes == mins
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.surfaceContainerHigh
                                },
                                animationSpec = tween(200),
                                label = "previewLeadBg"
                            )
                            val chipFg by animateColorAsState(
                                targetValue = if (selected) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                                animationSpec = tween(200),
                                label = "previewLeadFg"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .springPressClickable(
                                        scaleDown = 0.93f,
                                        onHaptic = haptics::tick,
                                        onClick = { leadMinutes = mins }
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

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        text = "返回",
                        onClick = {
                            haptics.tap()
                            onBack()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (!importing && (toCalendar || toXiaoAi || enableReminder)) {
                                haptics.tap()
                                onConfirmImport(
                                    toCalendar,
                                    toXiaoAi,
                                    enableReminder,
                                    leadMinutes,
                                    if (replaceMode) ImportDedupMode.REPLACE_BY_UID_OR_SOURCE else ImportDedupMode.APPEND
                                )
                            }
                        },
                        enabled = !importing && (toCalendar || toXiaoAi || enableReminder),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(2f)
                    ) {
                        Text(
                            text = if (importing) "正在导入..." else "确认导入",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            item { SmallTitle(text = "课程预览（${schedule.courses.size}）") }

            items(schedule.courses, key = { it.id }) { course ->
                CoursePreviewCard(
                    course = course,
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
private fun CoursePreviewCard(
    course: ParsedCourse,
    modifier: Modifier = Modifier
) {
    val weekDayLabel = when (course.dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        else -> "周日"
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = course.name,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium
            )
            val detail = buildList {
                add("$weekDayLabel ${course.startTime}-${course.endTime}")
                add("第${course.startSection}-${course.endSection}节")
                if (course.location.isNotBlank()) add(course.location)
                if (course.teacher.isNotBlank()) add(course.teacher)
            }.joinToString(" · ")
            Text(
                text = detail,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = "周次：第 ${course.weeks.joinToString(",")} 周",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
