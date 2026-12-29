package com.hyper.enhanced.reminder

import com.hyper.enhanced.contract.ExternalCourseSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Dry-Run 预演中的单节课程预览条目。
 */
data class DryRunCourseEntry(
    val courseId: String,
    val title: String,
    val location: String,
    val teacher: String,
    val startTimeText: String,
    val endTimeText: String,
    val countdownTriggerTimeText: String?
)

/**
 * 严格只读的指定日期早午闹钟与课程倒计时 Dry-Run 预演结果。
 * 供开发者选项与 `hectl reminder dry-run [--date YYYY-MM-DD]` 展示，绝不写入小米时钟或修改本地状态。
 */
data class ClassReminderDryRunReport(
    val targetDate: LocalDate,
    val targetDateIso: String,
    val referenceTime: ZonedDateTime,
    val sourceLabel: String,
    val tableName: String,
    val dayCourseCount: Int,
    val morningPlan: PlannedSlotAlarm,
    val noonPlan: PlannedSlotAlarm,
    val countdown: CountdownEvaluation,
    val morningSummary: String,
    val noonSummary: String,
    val countdownSummary: String,
    val warnings: List<String>,
    val dayCourses: List<DryRunCourseEntry>
)

/**
 * 严格只读课表提醒 Dry-Run 预演引擎：
 * 复用 [ClassAlarmPlanner] 与 [ClassCountdownPlanner] 核心逻辑，仅做纯计算与只读查询，
 * 绝不调用 [com.hyper.enhanced.platform.rootapi.ScopedContentPort] / 广播 / 闹钟调度 / 通知。
 */
object ClassReminderDryRunPlanner {

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val DEFAULT_SIMULATION_TIME: LocalTime = LocalTime.of(0, 1)

    fun parseTargetDate(
        dateIso: String?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<LocalDate> {
        val trimmed = dateIso?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return Result.success(LocalDate.now(zoneId))
        }
        return try {
            Result.success(LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE))
        } catch (e: DateTimeParseException) {
            Result.failure(IllegalArgumentException("无效日期格式「$trimmed」，请使用 YYYY-MM-DD", e))
        }
    }

    suspend fun dryRunFromStore(
        store: ReminderStore,
        targetDate: LocalDate,
        referenceTime: LocalTime? = null,
        configOverride: SmartClassAlarmConfig? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        externalCourseSource: ExternalCourseSource? = null,
        externalSourceLabel: String = "外部同步课表"
    ): ClassReminderDryRunReport {
        val config = configOverride ?: store.loadSmartAlarmConfig()
        val dates = listOf(targetDate, targetDate.plusDays(1))
        val source = ExternalCourseLoader.loadCoursesForDates(
            store = store,
            dates = dates,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = externalSourceLabel,
            zoneId = zoneId
        )
        return evaluateForDate(
            items = source.items,
            config = config,
            targetDate = targetDate,
            referenceTime = referenceTime,
            zoneId = zoneId,
            sourceLabel = source.sourceLabel,
            tableName = source.tableName
        )
    }

    fun evaluateForDate(
        items: List<ScheduledClassItem>,
        config: SmartClassAlarmConfig,
        targetDate: LocalDate,
        referenceTime: LocalTime? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        sourceLabel: String = "模拟课表",
        tableName: String = "模拟课表"
    ): ClassReminderDryRunReport {
        val simTime = referenceTime ?: DEFAULT_SIMULATION_TIME
        val refDateTime = targetDate.atTime(simTime).atZone(zoneId)
        val dayItems = items
            .filter { Instant.ofEpochMilli(it.startEpochMillis).atZone(zoneId).toLocalDate() == targetDate }
            .sortedBy { it.startEpochMillis }

        val plan = ClassAlarmPlanner.buildPlan(items, config, refDateTime)
        val countdown = ClassCountdownPlanner.evaluate(dayItems, config, refDateTime)

        val leadMin = config.countdownLeadMinutes.coerceIn(5, 120)
        val dayCourses = dayItems.map { item ->
            val startLocal = Instant.ofEpochMilli(item.startEpochMillis).atZone(zoneId).toLocalTime()
            val endLocal = Instant.ofEpochMilli(item.endEpochMillis).atZone(zoneId).toLocalTime()
            val triggerText = if (config.countdownEnabled) {
                Instant.ofEpochMilli(item.startEpochMillis - leadMin * 60_000L)
                    .atZone(zoneId)
                    .toLocalTime()
                    .format(TIME_FMT)
            } else {
                null
            }
            DryRunCourseEntry(
                courseId = item.id,
                title = item.title,
                location = item.location,
                teacher = item.teacher,
                startTimeText = startLocal.format(TIME_FMT),
                endTimeText = endLocal.format(TIME_FMT),
                countdownTriggerTimeText = triggerText
            )
        }

        val morningSummary = formatSlotSummary("早课", plan.morning)
        val noonSummary = formatSlotSummary("午休", plan.noon)
        val countdownSummary = buildCountdownSummary(config, dayCourses, countdown)
        val warnings = buildWarnings(
            targetDate = targetDate,
            dayCourses = dayCourses,
            plan = plan,
            config = config
        )

        return ClassReminderDryRunReport(
            targetDate = targetDate,
            targetDateIso = targetDate.toString(),
            referenceTime = refDateTime,
            sourceLabel = sourceLabel,
            tableName = tableName,
            dayCourseCount = dayCourses.size,
            morningPlan = plan.morning,
            noonPlan = plan.noon,
            countdown = countdown,
            morningSummary = morningSummary,
            noonSummary = noonSummary,
            countdownSummary = countdownSummary,
            warnings = warnings,
            dayCourses = dayCourses
        )
    }

    fun formatReportText(report: ClassReminderDryRunReport): String = buildString {
        appendLine("日期：${report.targetDateIso}（模拟基准 ${report.referenceTime.toLocalTime().format(TIME_FMT)}）")
        appendLine("课表来源：${report.sourceLabel} / ${report.tableName}（当日 ${report.dayCourseCount} 节）")
        appendLine("早课闹钟：${report.morningSummary}")
        appendLine("午休闹钟：${report.noonSummary}")
        appendLine("课程倒计时：${report.countdownSummary}")
        if (report.warnings.isNotEmpty()) {
            appendLine("提示：${report.warnings.joinToString("；")}")
        }
    }.trimEnd()

    private fun formatSlotSummary(slotName: String, slot: PlannedSlotAlarm): String {
        val status = when {
            slot.shouldEnable -> "开启 ${slot.timeText}"
            slot.suppressedByUser -> "已手动跳过（原定 ${slot.timeText}）"
            else -> "关闭"
        }
        return "$slotName：$status（${slot.reason}）"
    }

    private fun buildCountdownSummary(
        config: SmartClassAlarmConfig,
        dayCourses: List<DryRunCourseEntry>,
        countdown: CountdownEvaluation
    ): String {
        if (!config.countdownEnabled) {
            return "全课程实时倒计时已关闭"
        }
        if (dayCourses.isEmpty()) {
            return "当日无课程，不触发倒计时"
        }
        if (countdown.shouldShow && countdown.active != null) {
            return countdown.statusText
        }
        val first = dayCourses.first()
        val trigger = first.countdownTriggerTimeText ?: "--:--"
        return "当日共 ${dayCourses.size} 节课程触发倒计时（首节 $trigger 提醒「${first.title}」${first.startTimeText} 上课，提前 ${config.countdownLeadMinutes.coerceIn(5, 120)} 分钟）"
    }

    private fun buildWarnings(
        targetDate: LocalDate,
        dayCourses: List<DryRunCourseEntry>,
        plan: SmartAlarmPlan,
        config: SmartClassAlarmConfig
    ): List<String> {
        val out = ArrayList<String>()
        if (dayCourses.isEmpty()) {
            out += "未匹配到 $targetDate 的课程记录（可能当日无课或尚未导入该学期课表）"
        }
        if (!config.morningEnabled && !config.noonEnabled && !config.countdownEnabled) {
            out += "早课闹钟、午休闹钟与课程倒计时均已关闭"
        }
        if (plan.morning.suppressedByUser) {
            out += "早课闹钟已被用户在小米时钟手动关闭（suppressedDate=$targetDate）"
        }
        if (plan.noon.suppressedByUser) {
            out += "午休闹钟已被用户在小米时钟手动关闭（suppressedDate=$targetDate）"
        }
        return out
    }
}
