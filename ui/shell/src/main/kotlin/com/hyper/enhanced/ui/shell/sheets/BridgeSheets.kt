package com.hyper.enhanced.ui.shell.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CalendarPalette
import com.hyper.enhanced.data.api.CalendarPresetItem
import com.hyper.enhanced.data.api.CombinedImportSummary
import com.hyper.enhanced.data.api.CountdownPreviewModel
import com.hyper.enhanced.data.api.SmartAlarmConfigModel
import com.hyper.enhanced.data.api.SmartAlarmPlanItem
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.NativePickerSheetFrame
import com.hyper.enhanced.design.hyperInputSurface
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Pure UI-facing schedule summary decoupling `BridgeSheets` from `CourseScheduleModel`.
 */
data class IcsSchedulePreviewSummary(
    val name: String,
    val courseCount: Int,
    val rawEventCount: Int,
    val semesterStartDate: String,
    val sectionCount: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IcsImportBottomSheet(
    mode: String, // "chooser" | "calendar_import" | "xiaoai_import"
    schedule: IcsSchedulePreviewSummary,
    initialEnableReminder: Boolean,
    importing: Boolean,
    report: CombinedImportSummary?,
    onDismiss: () -> Unit,
    onRepickFile: (() -> Unit)?,
    onConfirm: (
        customName: String,
        toCalendar: Boolean,
        toXiaoAi: Boolean,
        enableReminder: Boolean,
        colorInt: Int
    ) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var customName by remember(schedule.name) { mutableStateOf(schedule.name) }
    var toCalendar by remember(mode) { mutableStateOf(mode != "xiaoai_import") }
    var toXiaoAi by remember(mode) { mutableStateOf(mode != "calendar_import") }
    var enableReminder by remember(initialEnableReminder) { mutableStateOf(initialEnableReminder) }
    var selectedColor by remember { mutableIntStateOf(CalendarPalette.DEFAULT_COLOR) }

    val sheetTitle = when (mode) {
        "calendar_import" -> "导入到小米日历"
        "xiaoai_import" -> "导入到小爱课程表"
        else -> "导入 .ics 日历文件"
    }
    val sheetSub = "解析到 ${schedule.courseCount} 项课程 / ${schedule.rawEventCount} 条日程 · 第 1 周起于 ${schedule.semesterStartDate} · 共 ${schedule.sectionCount} 节"

    NativePickerSheetFrame(
        title = sheetTitle,
        subtitle = sheetSub,
        dismissible = !importing,
        onDismiss = onDismiss
    ) {
        SheetTextField(
            label = if (mode == "xiaoai_import") "目标课表名称" else "合订集 / 课表名称",
            value = customName,
            placeholder = "输入名称",
            onValueChange = { customName = it }
        )

        if (mode == "chooser") {
            HyperCard(modifier = Modifier.fillMaxWidth()) {
                HyperSwitchPreference(
                    title = "导入到小米日历",
                    summary = "写入独立子日历，随时可在日历设置里一键整组删除",
                    checked = toCalendar,
                    onCheckedChange = { toCalendar = it }
                )
                HyperSwitchPreference(
                    title = "导入到小爱课程表",
                    summary = "云端建表并自动切换，按 5 / 7 / 3 同步 15 节作息",
                    checked = toXiaoAi,
                    onCheckedChange = { toXiaoAi = it }
                )
            }
        }

        if (toCalendar) {
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "日历颜色",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CalendarPalette.COLLECTION_PALETTE.forEach { (colorName, colorInt) ->
                            val selected = selectedColor == colorInt
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = {
                                            haptics.tick()
                                            selectedColor = colorInt
                                        }
                                    )
                                    .semantics { contentDescription = colorName },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorInt))
                                        .then(
                                            if (selected) Modifier.border(
                                                2.5.dp,
                                                MiuixTheme.colorScheme.onBackground,
                                                CircleShape
                                            ) else Modifier
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        HyperCard(modifier = Modifier.fillMaxWidth()) {
            HyperSwitchPreference(
                title = "同步更新课表起床闹钟",
                summary = "导入后自动按新课表刷新小米时钟早课与午休起床闹钟",
                checked = enableReminder,
                onCheckedChange = { enableReminder = it }
            )
        }

        if (report != null) {
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    report.calendarResult?.let { cal ->
                        Text(
                            text = if (cal.success) {
                                "小米日历：已写入「${cal.calendarDisplayName}」（${cal.insertedCount} 条日程）"
                            } else "小米日历：${cal.errorMessage}",
                            style = MiuixTheme.textStyles.footnote1
                        )
                    }
                    report.xiaoAiResult?.let { xa ->
                        Text(
                            text = if (xa.success) {
                                "小爱课程表：已排队云端导入（${xa.importedCount} 门课程），返回小爱课程表自动刷新生效"
                            } else "小爱课程表：${xa.errorMessage}",
                            style = MiuixTheme.textStyles.footnote1
                        )
                    }
                }
            }
        }

        val anySucceeded = report != null && (
            report.calendarResult?.success == true || report.xiaoAiResult?.success == true
        )
        val allFailed = report != null && !anySucceeded

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = if (onRepickFile != null && (report == null || allFailed)) "重选文件" else "关闭",
                enabled = !importing,
                onClick = {
                    haptics.tap()
                    if (onRepickFile != null && (report == null || allFailed)) onRepickFile() else onDismiss()
                },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = when {
                    importing -> "导入中..."
                    allFailed -> "重试导入"
                    report != null -> "完成"
                    else -> "立即导入"
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = !importing && (anySucceeded || toCalendar || toXiaoAi),
                onClick = {
                    if (anySucceeded) {
                        haptics.tap()
                        onDismiss()
                    } else {
                        haptics.confirm()
                        onConfirm(
                            customName.trim().ifBlank { schedule.name },
                            toCalendar,
                            toXiaoAi,
                            enableReminder,
                            selectedColor
                        )
                    }
                },
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

@Composable
fun CalendarPresetsBottomSheet(
    collections: List<CalendarCollectionItem>,
    presets: List<CalendarPresetItem> = CalendarPalette.BUILT_IN_PRESETS,
    busyKey: String?,
    statusMessage: String?,
    onImportPreset: (CalendarPresetItem) -> Unit,
    onImportOnlineUrl: (url: String, customName: String, colorInt: Int) -> Unit,
    onDeleteCollection: (CalendarCollectionItem) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    var subUrl by remember { mutableStateOf("") }
    var subName by remember { mutableStateOf("") }
    var pendingDeleteCollection by remember { mutableStateOf<CalendarCollectionItem?>(null) }
    val managedKeys = remember(collections) { collections.map { it.collectionKey }.toSet() }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val warningBg = if (isDark) Color(0xFF3F1D21) else Color(0xFFFDECEE)
    val warningFg = if (isDark) Color(0xFFFF9AA0) else Color(0xFFB71C1C)

    NativePickerSheetFrame(
        title = "预设与合订集管理",
        subtitle = "独立本地子日历管理：支持小米日历原生勾显，随时一键彻底删除",
        dismissible = busyKey == null,
        onDismiss = onDismiss
    ) {
        if (!statusMessage.isNullOrBlank()) {
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary
                )
            }
        }

        SmallTitle(text = "已导入合订集 · ${collections.size}")
        HyperCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        ) {
            if (collections.isEmpty()) {
                Text(
                    text = "暂无已导入合订集，可从下方预设、在线链接或 .ics 文件导入",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    collections.forEach { col ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.color))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = col.displayName,
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${col.eventCount} 条日程",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .springPressClickable(scaleDown = 0.9f) {
                                        if (busyKey == null) {
                                            haptics.tap()
                                            pendingDeleteCollection = col
                                        }
                                    }
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "删除合订集 ${col.displayName}"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(warningBg)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Symbol(
                                        symbol = MiuixIcons.Symbol.Delete,
                                        contentDescription = null,
                                        tint = warningFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (busyKey == "del_${col.calendarId}") "删除中" else "删除",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = warningFg
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SmallTitle(text = "一键内置预设")
        HyperCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                presets.forEach { preset ->
                    val installed = preset.key in managedKeys
                    val isBusy = busyKey == preset.key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(preset.defaultColor))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = preset.title,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = preset.subtitle,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .springPressClickable(scaleDown = 0.92f) {
                                    if (busyKey == null) {
                                        haptics.confirm()
                                        onImportPreset(preset)
                                    }
                                }
                                .semantics(mergeDescendants = true) { role = Role.Button },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (installed) MiuixTheme.colorScheme.secondaryContainer
                                        else MiuixTheme.colorScheme.primary
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when {
                                        isBusy -> "处理中"
                                        installed -> "更新"
                                        else -> "导入"
                                    },
                                    style = MiuixTheme.textStyles.footnote2,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (installed) MiuixTheme.colorScheme.onSecondaryContainer
                                    else MiuixTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        SmallTitle(text = "在线 .ics 订阅链接")
        HyperCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetTextField(
                    label = "订阅地址",
                    value = subUrl,
                    placeholder = "https:// 或 webcal:// 开头的 .ics 地址",
                    onValueChange = { subUrl = it }
                )
                SheetTextField(
                    label = "合订集名称",
                    value = subName,
                    placeholder = "可选，留空则自动读取日历名称",
                    onValueChange = { subName = it }
                )
                TextButton(
                    text = if (busyKey == "online_sub") "正在拉取并导入..." else "拉取并导入为合订集",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = busyKey == null && subUrl.trim().isNotEmpty(),
                    onClick = {
                        haptics.confirm()
                        onImportOnlineUrl(
                            subUrl.trim(),
                            subName.trim(),
                            CalendarPalette.COLLECTION_PALETTE.getOrElse(3) { CalendarPalette.COLLECTION_PALETTE.first() }.second
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        TextButton(
            text = "完成",
            onClick = {
                haptics.tap()
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }

    val targetDelete = pendingDeleteCollection
    OverlayDialog(
        show = targetDelete != null,
        title = "删除合订集「${targetDelete?.displayName.orEmpty()}」？",
        summary = "将彻底删除该子日历及全部 ${targetDelete?.eventCount ?: 0} 条日程，此操作无法撤销。",
        onDismissRequest = { pendingDeleteCollection = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingDeleteCollection = null },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认删除",
                colors = hyperDestructiveTextButtonColors(),
                onClick = {
                    val col = pendingDeleteCollection
                    pendingDeleteCollection = null
                    if (col != null) {
                        haptics.reject()
                        onDeleteCollection(col)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun CalendarExportBottomSheet(
    calendars: List<CalendarAccountItem>,
    exporting: Boolean,
    statusMessage: String?,
    onSelectCalendar: (CalendarAccountItem) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHyperHaptics()

    NativePickerSheetFrame(
        title = "导出日历为 .ics",
        subtitle = "选择要导出的日历或合订集，随后在系统文件选择器中指定保存位置",
        dismissible = !exporting,
        onDismiss = onDismiss
    ) {
        if (!statusMessage.isNullOrBlank()) {
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary
                )
            }
        }

        HyperCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        ) {
            if (calendars.isEmpty()) {
                Text(
                    text = "未读取到本机日历，请确认已授予日历读取权限",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    calendars.forEach { cal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .springPressClickable(scaleDown = 0.98f) {
                                    if (!exporting) {
                                        haptics.tap()
                                        onSelectCalendar(cal)
                                    }
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(cal.color))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cal.displayName,
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${cal.eventCount} 条日程 · ${if (cal.isManagedCollection) "HyperEnhanced 合订集" else cal.accountName}",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Symbol(
                                symbol = MiuixIcons.Symbol.Share,
                                contentDescription = "导出",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        TextButton(
            text = "关闭",
            onClick = {
                haptics.tap()
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ClassAlarmControlBottomSheet(
    config: SmartAlarmConfigModel,
    preview: SmartAlarmSyncSummary?,
    syncing: Boolean,
    statusMessage: String?,
    onConfigChange: (SmartAlarmConfigModel) -> Unit,
    onSyncNow: () -> Unit,
    onDisableAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    var showDisableAllDialog by remember { mutableStateOf(false) }
    val subtitle = if (preview != null) {
        "数据源：${preview.sourceLabel} · ${preview.tableName}"
    } else {
        "自动读取当前课表并同步至小米时钟原生闹钟"
    }

    NativePickerSheetFrame(
        title = "课表闹钟与上课倒计时",
        subtitle = subtitle,
        dismissible = !syncing,
        onDismiss = onDismiss
    ) {
        if (!statusMessage.isNullOrBlank()) {
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(12.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.primary
                )
            }
        }

        if (preview != null) {
            SmallTitle(text = "当前联动预览")
            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlarmPreviewRow(title = "早课起床", slot = preview.morningPlan)
                    AlarmPreviewRow(title = "午休起床", slot = preview.noonPlan)
                    CountdownPreviewRow(eval = preview.countdown)
                }
            }
        }

        SmallTitle(text = "早课起床闹钟")
        HyperCard(modifier = Modifier.fillMaxWidth()) {
            HyperSwitchPreference(
                title = "开启早课起床闹钟",
                summary = "上午有课时按第一节课自动设闹钟，上午无课自动关闭",
                checked = config.morningEnabled,
                onCheckedChange = { onConfigChange(config.copy(morningEnabled = it)) }
            )
            if (config.morningEnabled) {
                LeadMinutesStepperRow(
                    label = "提前起床时间",
                    minutes = config.morningLeadMinutes,
                    min = 10,
                    max = 120,
                    onChange = { next ->
                        haptics.tick()
                        onConfigChange(config.copy(morningLeadMinutes = next))
                    }
                )
            }
        }

        SmallTitle(text = "午休智能闹钟")
        HyperCard(modifier = Modifier.fillMaxWidth()) {
            HyperSwitchPreference(
                title = "开启午休起床闹钟",
                summary = "仅当 12:05–14:20 无课（有午休）且 14:30 有课时开启，中午有课或无午课自动关闭",
                checked = config.noonEnabled,
                onCheckedChange = { onConfigChange(config.copy(noonEnabled = it)) }
            )
            if (config.noonEnabled) {
                LeadMinutesStepperRow(
                    label = "午休提前唤醒",
                    minutes = config.noonLeadMinutes,
                    min = 10,
                    max = 90,
                    onChange = { next ->
                        haptics.tick()
                        onConfigChange(config.copy(noonLeadMinutes = next))
                    }
                )
            }
        }

        SmallTitle(text = "全课程实时上课倒计时")
        HyperCard(modifier = Modifier.fillMaxWidth()) {
            HyperSwitchPreference(
                title = "开启全课程实时倒计时",
                summary = "覆盖全天每节课，采用系统原生实时倒计时胶囊/通知，开课后与无课日自动关闭",
                checked = config.countdownEnabled,
                onCheckedChange = { onConfigChange(config.copy(countdownEnabled = it)) }
            )
            if (config.countdownEnabled) {
                LeadMinutesStepperRow(
                    label = "课前开启倒计时",
                    minutes = config.countdownLeadMinutes,
                    min = 5,
                    max = 120,
                    onChange = { next ->
                        haptics.tick()
                        onConfigChange(config.copy(countdownLeadMinutes = next))
                    }
                )
            }
        }

        HyperCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(14.dp)
        ) {
            Text(
                text = "防呆设计：可在小米时钟闹钟列表、小米时钟设置页、小爱课程表「课程提醒」及倒计时通知的「关闭本次倒计时」四处随时关闭；绝不改动你原有的手动闹钟。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }

        TextButton(
            text = "全部停用",
            colors = hyperWarningTonalTextButtonColors(),
            enabled = !syncing,
            onClick = {
                haptics.tap()
                showDisableAllDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "关闭",
                enabled = !syncing,
                onClick = {
                    haptics.tap()
                    onDismiss()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = if (syncing) "同步中..." else "立即同步生效",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = !syncing,
                onClick = {
                    haptics.confirm()
                    onSyncNow()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }

    OverlayDialog(
        show = showDisableAllDialog,
        title = "全部停用课程闹钟与倒计时？",
        summary = "将一键关闭早课、午休闹钟与全天上课倒计时同步，可在之后随时重新开启。",
        onDismissRequest = { showDisableAllDialog = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showDisableAllDialog = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认停用",
                colors = hyperDestructiveTextButtonColors(),
                onClick = {
                    showDisableAllDialog = false
                    haptics.reject()
                    onDisableAll()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CountdownPreviewRow(
    eval: CountdownPreviewModel
) {
    val badgeText = when {
        eval.shouldShow -> "进行中"
        eval.nextTriggerEpochMillis != null -> "待机"
        else -> "关闭"
    }
    val active = eval.shouldShow || eval.nextTriggerEpochMillis != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (active) MiuixTheme.colorScheme.primaryContainer
                    else MiuixTheme.colorScheme.secondaryContainer
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = badgeText,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Bold,
                color = if (active) MiuixTheme.colorScheme.onPrimaryContainer
                else MiuixTheme.colorScheme.onSecondaryContainer
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "实时上课倒计时",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = eval.statusText,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun AlarmPreviewRow(
    title: String,
    slot: SmartAlarmPlanItem
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (slot.shouldEnable) MiuixTheme.colorScheme.primaryContainer
                    else MiuixTheme.colorScheme.secondaryContainer
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (slot.shouldEnable) slot.timeText else "关闭",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Bold,
                color = if (slot.shouldEnable) MiuixTheme.colorScheme.onPrimaryContainer
                else MiuixTheme.colorScheme.onSecondaryContainer
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = slot.reason,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun LeadMinutesStepperRow(
    label: String,
    minutes: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val canDecrease = minutes > min
            val canIncrease = minutes < max
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 44.dp)
                    .alpha(if (canDecrease) 1f else 0.38f)
                    .then(
                        if (canDecrease) {
                            Modifier.springPressClickable(scaleDown = 0.9f) {
                                onChange((minutes - 5).coerceAtLeast(min))
                            }
                        } else Modifier
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "$label 减少 5 分钟"
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "-5",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Text(
                text = "$minutes 分钟",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 44.dp)
                    .alpha(if (canIncrease) 1f else 0.38f)
                    .then(
                        if (canIncrease) {
                            Modifier.springPressClickable(scaleDown = 0.9f) {
                                onChange((minutes + 5).coerceAtMost(max))
                            }
                        } else Modifier
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "$label 增加 5 分钟"
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+5",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetTextField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    val state = rememberTextFieldState(initialText = value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { current ->
            if (current != latestValue) {
                latestOnValueChange(current)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .hyperInputSurface(cornerRadius = 14.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (state.text.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            BasicTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MiuixTheme.textStyles.body2.copy(color = MiuixTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
