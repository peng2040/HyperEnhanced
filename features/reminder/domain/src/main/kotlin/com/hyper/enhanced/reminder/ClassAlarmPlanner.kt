package com.hyper.enhanced.reminder

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class AlarmSlot {
    MORNING,
    NOON
}

@Serializable
data class SmartClassAlarmConfig(
    val morningEnabled: Boolean = true,
    val morningLeadMinutes: Int = 40,
    val noonEnabled: Boolean = true,
    val noonLeadMinutes: Int = 25,
    val countdownEnabled: Boolean = true,
    val countdownLeadMinutes: Int = 30,
    val dismissedCountdownCourseId: String = "",
    val dismissedCountdownCourseIds: Set<String> = emptySet(),
    val lastSyncedMorningDate: String = "",
    val lastSyncedMorningTime: String = "",
    val morningSuppressedDate: String = "",
    val lastSyncedNoonDate: String = "",
    val lastSyncedNoonTime: String = "",
    val noonSuppressedDate: String = "",
    val lastSyncSummary: String = "",
    val lastSyncEpochMillis: Long = 0L
)

data class PlannedSlotAlarm(
    val slot: AlarmSlot,
    val targetDate: LocalDate,
    val shouldEnable: Boolean,
    val suppressedByUser: Boolean,
    val triggerTime: LocalTime?,
    val triggerEpochMillis: Long,
    val label: String,
    val courseTitle: String?,
    val courseStartTime: LocalTime?,
    val reason: String
) {
    val timeText: String
        get() = triggerTime?.format(HHMM_FORMATTER) ?: "--:--"

    companion object {
        private val HHMM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

data class SmartAlarmPlan(
    val morning: PlannedSlotAlarm,
    val noon: PlannedSlotAlarm,
    val nextRolloverEpochMillis: Long
)

object ClassAlarmPlanner {

    private val MORNING_CUTOFF: LocalTime = LocalTime.of(12, 30)
    private val NOON_REST_START: LocalTime = LocalTime.of(12, 5)
    private val NOON_REST_END: LocalTime = LocalTime.of(14, 20)
    private val NOON_CLASS_WINDOW_START: LocalTime = LocalTime.of(14, 20)
    private val NOON_CLASS_WINDOW_END: LocalTime = LocalTime.of(14, 40)
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun buildPlan(
        items: List<ScheduledClassItem>,
        config: SmartClassAlarmConfig,
        now: ZonedDateTime
    ): SmartAlarmPlan {
        val zone = now.zone
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val byDate = items.groupBy { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() }
        val todayClasses = byDate[today].orEmpty().sortedBy { it.startEpochMillis }
        val tomorrowClasses = byDate[tomorrow].orEmpty().sortedBy { it.startEpochMillis }

        val morning = planMorning(
            now = now,
            today = today,
            tomorrow = tomorrow,
            todayClasses = todayClasses,
            tomorrowClasses = tomorrowClasses,
            config = config
        )
        val noon = planNoon(
            now = now,
            today = today,
            tomorrow = tomorrow,
            todayClasses = todayClasses,
            tomorrowClasses = tomorrowClasses,
            config = config
        )
        val nextRollover = computeNextRolloverEpochMillis(now, morning, noon)
        return SmartAlarmPlan(
            morning = morning,
            noon = noon,
            nextRolloverEpochMillis = nextRollover
        )
    }

    private fun planMorning(
        now: ZonedDateTime,
        today: LocalDate,
        tomorrow: LocalDate,
        todayClasses: List<ScheduledClassItem>,
        tomorrowClasses: List<ScheduledClassItem>,
        config: SmartClassAlarmConfig
    ): PlannedSlotAlarm {
        val lead = config.morningLeadMinutes.coerceIn(10, 120)
        val nowTime = now.toLocalTime()
        val zone = now.zone

        if (!config.morningEnabled) {
            return PlannedSlotAlarm(
                slot = AlarmSlot.MORNING,
                targetDate = if (nowTime < MORNING_CUTOFF) today else tomorrow,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = null,
                triggerEpochMillis = 0L,
                label = "早课起床",
                courseTitle = null,
                courseStartTime = null,
                reason = "早课起床闹钟已关闭"
            )
        }

        val todayFirst = findFirstMorningClass(todayClasses, zone)
        val tomorrowFirst = findFirstMorningClass(tomorrowClasses, zone)

        if (nowTime < MORNING_CUTOFF && todayFirst != null) {
            val startLocal = Instant.ofEpochMilli(todayFirst.startEpochMillis).atZone(zone).toLocalTime()
            val triggerDt = today.atTime(startLocal).minusMinutes(lead.toLong()).atZone(zone)
            if (triggerDt.isAfter(now)) {
                val suppressed = config.morningSuppressedDate == today.toString()
                return PlannedSlotAlarm(
                    slot = AlarmSlot.MORNING,
                    targetDate = today,
                    shouldEnable = !suppressed,
                    suppressedByUser = suppressed,
                    triggerTime = triggerDt.toLocalTime(),
                    triggerEpochMillis = triggerDt.toInstant().toEpochMilli(),
                    label = "早课起床 · ${todayFirst.title}",
                    courseTitle = todayFirst.title,
                    courseStartTime = startLocal,
                    reason = if (suppressed) {
                        "今日已在小米时钟手动关闭，保持关闭"
                    } else {
                        "今日 ${startLocal.format(TIME_FMT)} ${todayFirst.title}，提前 $lead 分钟"
                    }
                )
            }
        }

        // Plan for tomorrow
        if (tomorrowFirst == null) {
            return PlannedSlotAlarm(
                slot = AlarmSlot.MORNING,
                targetDate = tomorrow,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = null,
                triggerEpochMillis = 0L,
                label = "早课起床",
                courseTitle = null,
                courseStartTime = null,
                reason = "明日上午无课，已自动关闭"
            )
        }

        val tomorrowStart = Instant.ofEpochMilli(tomorrowFirst.startEpochMillis).atZone(zone).toLocalTime()
        val tomorrowTriggerDt = tomorrow.atTime(tomorrowStart).minusMinutes(lead.toLong()).atZone(zone)
        val tomorrowTriggerLocal = tomorrowTriggerDt.toLocalTime()

        // Guard against one-shot DeskClock alarm ringing TODAY when today has no morning class
        // and current wall-clock time is still earlier than tomorrow's trigger clock time.
        if (nowTime < MORNING_CUTOFF && tomorrowTriggerLocal.isAfter(nowTime)) {
            return PlannedSlotAlarm(
                slot = AlarmSlot.MORNING,
                targetDate = today,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = tomorrowTriggerLocal,
                triggerEpochMillis = 0L,
                label = "早课起床 · ${tomorrowFirst.title}",
                courseTitle = tomorrowFirst.title,
                courseStartTime = tomorrowStart,
                reason = "今日上午无课，已关闭；午后自动开启明日 ${tomorrowTriggerLocal.format(TIME_FMT)} 闹钟"
            )
        }

        val suppressed = config.morningSuppressedDate == tomorrow.toString()
        if (!tomorrowTriggerDt.isAfter(now)) {
            return PlannedSlotAlarm(
                slot = AlarmSlot.MORNING,
                targetDate = tomorrow,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = tomorrowTriggerLocal,
                triggerEpochMillis = 0L,
                label = "早课起床 · ${tomorrowFirst.title}",
                courseTitle = tomorrowFirst.title,
                courseStartTime = tomorrowStart,
                reason = "明日早课触发时间（${tomorrowTriggerLocal.format(TIME_FMT)}）已过，自动保持关闭"
            )
        }
        return PlannedSlotAlarm(
            slot = AlarmSlot.MORNING,
            targetDate = tomorrow,
            shouldEnable = !suppressed,
            suppressedByUser = suppressed,
            triggerTime = tomorrowTriggerLocal,
            triggerEpochMillis = tomorrowTriggerDt.toInstant().toEpochMilli(),
            label = "早课起床 · ${tomorrowFirst.title}",
            courseTitle = tomorrowFirst.title,
            courseStartTime = tomorrowStart,
            reason = if (suppressed) {
                "明日早课闹钟已在小米时钟手动关闭，保持关闭"
            } else {
                "明日 ${tomorrowStart.format(TIME_FMT)} ${tomorrowFirst.title}，提前 $lead 分钟"
            }
        )
    }

    private fun planNoon(
        now: ZonedDateTime,
        today: LocalDate,
        tomorrow: LocalDate,
        todayClasses: List<ScheduledClassItem>,
        tomorrowClasses: List<ScheduledClassItem>,
        config: SmartClassAlarmConfig
    ): PlannedSlotAlarm {
        val lead = config.noonLeadMinutes.coerceIn(10, 90)
        val nowTime = now.toLocalTime()
        val zone = now.zone

        if (!config.noonEnabled) {
            return PlannedSlotAlarm(
                slot = AlarmSlot.NOON,
                targetDate = if (nowTime < NOON_CLASS_WINDOW_END) today else tomorrow,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = null,
                triggerEpochMillis = 0L,
                label = "午休起床",
                courseTitle = null,
                courseStartTime = null,
                reason = "午休智能闹钟已关闭"
            )
        }

        val todayEval = evaluateNoonForDay(todayClasses, zone)
        if (nowTime < NOON_CLASS_WINDOW_END && todayEval.targetCourse != null) {
            val startLocal = Instant.ofEpochMilli(todayEval.targetCourse.startEpochMillis).atZone(zone).toLocalTime()
            val triggerDt = today.atTime(startLocal).minusMinutes(lead.toLong()).atZone(zone)
            if (triggerDt.isAfter(now)) {
                val suppressed = config.noonSuppressedDate == today.toString()
                return PlannedSlotAlarm(
                    slot = AlarmSlot.NOON,
                    targetDate = today,
                    shouldEnable = !suppressed,
                    suppressedByUser = suppressed,
                    triggerTime = triggerDt.toLocalTime(),
                    triggerEpochMillis = triggerDt.toInstant().toEpochMilli(),
                    label = "午休起床 · ${todayEval.targetCourse.title}",
                    courseTitle = todayEval.targetCourse.title,
                    courseStartTime = startLocal,
                    reason = if (suppressed) {
                        "今日午休闹钟已在小米时钟手动关闭，保持关闭"
                    } else {
                        "今日中午无课且 ${startLocal.format(TIME_FMT)} 有「${todayEval.targetCourse.title}」，提前 $lead 分钟"
                    }
                )
            }
        }

        // Guard against one-shot DeskClock alarm ringing TODAY when tomorrow's noon alarm clock time
        // is still later than current wall-clock time (covers both no-class today and earlier-class-already-rang today).
        val tomorrowEval = evaluateNoonForDay(tomorrowClasses, zone)
        if (nowTime < NOON_CLASS_WINDOW_END) {
            val todayReason = when {
                todayEval.targetCourse != null -> "今日午休闹钟已过"
                todayEval.hasMiddayConflict -> "今日中午有「${todayEval.conflictCourseTitle}」，无午休，已自动关闭"
                else -> "今日 14:30 无课，已自动关闭"
            }
            if (tomorrowEval.targetCourse == null) {
                return PlannedSlotAlarm(
                    slot = AlarmSlot.NOON,
                    targetDate = today,
                    shouldEnable = false,
                    suppressedByUser = false,
                    triggerTime = null,
                    triggerEpochMillis = 0L,
                    label = "午休起床",
                    courseTitle = null,
                    courseStartTime = null,
                    reason = todayReason
                )
            }
            val tStart = Instant.ofEpochMilli(tomorrowEval.targetCourse.startEpochMillis).atZone(zone).toLocalTime()
            val tTrigger = tomorrow.atTime(tStart).minusMinutes(lead.toLong()).atZone(zone)
            if (tTrigger.toLocalTime().isAfter(nowTime)) {
                return PlannedSlotAlarm(
                    slot = AlarmSlot.NOON,
                    targetDate = today,
                    shouldEnable = false,
                    suppressedByUser = false,
                    triggerTime = tTrigger.toLocalTime(),
                    triggerEpochMillis = 0L,
                    label = "午休起床 · ${tomorrowEval.targetCourse.title}",
                    courseTitle = tomorrowEval.targetCourse.title,
                    courseStartTime = tStart,
                    reason = "$todayReason；今日 14:45 后自动开启明日 ${tTrigger.toLocalTime().format(TIME_FMT)} 闹钟"
                )
            }
        }

        // Tomorrow evaluation
        if (tomorrowEval.targetCourse == null) {
            val reason = if (tomorrowEval.hasMiddayConflict) {
                "明日中午有「${tomorrowEval.conflictCourseTitle}」，无午休，已自动关闭"
            } else {
                "明日 14:30 无课，已自动关闭"
            }
            return PlannedSlotAlarm(
                slot = AlarmSlot.NOON,
                targetDate = tomorrow,
                shouldEnable = false,
                suppressedByUser = false,
                triggerTime = null,
                triggerEpochMillis = 0L,
                label = "午休起床",
                courseTitle = null,
                courseStartTime = null,
                reason = reason
            )
        }

        val tomorrowStart = Instant.ofEpochMilli(tomorrowEval.targetCourse.startEpochMillis).atZone(zone).toLocalTime()
        val tomorrowTriggerDt = tomorrow.atTime(tomorrowStart).minusMinutes(lead.toLong()).atZone(zone)
        val suppressed = config.noonSuppressedDate == tomorrow.toString()
        return PlannedSlotAlarm(
            slot = AlarmSlot.NOON,
            targetDate = tomorrow,
            shouldEnable = !suppressed,
            suppressedByUser = suppressed,
            triggerTime = tomorrowTriggerDt.toLocalTime(),
            triggerEpochMillis = tomorrowTriggerDt.toInstant().toEpochMilli(),
            label = "午休起床 · ${tomorrowEval.targetCourse.title}",
            courseTitle = tomorrowEval.targetCourse.title,
            courseStartTime = tomorrowStart,
            reason = if (suppressed) {
                "明日午休闹钟已在小米时钟手动关闭，保持关闭"
            } else {
                "明日中午无课且 ${tomorrowStart.format(TIME_FMT)} 有「${tomorrowEval.targetCourse.title}」，提前 $lead 分钟"
            }
        )
    }

    private fun findFirstMorningClass(
        dayClasses: List<ScheduledClassItem>,
        zone: ZoneId
    ): ScheduledClassItem? {
        return dayClasses.firstOrNull { item ->
            val start = Instant.ofEpochMilli(item.startEpochMillis).atZone(zone).toLocalTime()
            start.isBefore(MORNING_CUTOFF)
        }
    }

    private data class NoonDayEval(
        val targetCourse: ScheduledClassItem?,
        val hasMiddayConflict: Boolean,
        val conflictCourseTitle: String?
    )

    private fun evaluateNoonForDay(
        dayClasses: List<ScheduledClassItem>,
        zone: ZoneId
    ): NoonDayEval {
        val conflict = dayClasses.firstOrNull { item ->
            val s = Instant.ofEpochMilli(item.startEpochMillis).atZone(zone).toLocalTime()
            val e = Instant.ofEpochMilli(item.endEpochMillis).atZone(zone).toLocalTime()
            s.isBefore(NOON_REST_END) && e.isAfter(NOON_REST_START)
        }
        if (conflict != null) {
            return NoonDayEval(
                targetCourse = null,
                hasMiddayConflict = true,
                conflictCourseTitle = conflict.title
            )
        }

        val target = dayClasses.firstOrNull { item ->
            val s = Instant.ofEpochMilli(item.startEpochMillis).atZone(zone).toLocalTime()
            !s.isBefore(NOON_CLASS_WINDOW_START) && !s.isAfter(NOON_CLASS_WINDOW_END)
        }
        return NoonDayEval(
            targetCourse = target,
            hasMiddayConflict = false,
            conflictCourseTitle = null
        )
    }

    fun computeNextRolloverEpochMillis(
        now: ZonedDateTime,
        morning: PlannedSlotAlarm,
        noon: PlannedSlotAlarm
    ): Long {
        val zone = now.zone
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val candidates = mutableListOf<ZonedDateTime>()

        // Standard daily rollover checkpoints
        for (date in listOf(today, tomorrow)) {
            candidates += date.atTime(0, 5).atZone(zone)
            candidates += date.atTime(12, 35).atZone(zone)
            candidates += date.atTime(14, 45).atZone(zone)
            candidates += date.atTime(21, 30).atZone(zone)
        }
        // Also roll shortly after today's active alarm fires
        if (morning.shouldEnable && morning.triggerEpochMillis > now.toInstant().toEpochMilli()) {
            candidates += Instant.ofEpochMilli(morning.triggerEpochMillis).atZone(zone).plusMinutes(5)
        }
        if (noon.shouldEnable && noon.triggerEpochMillis > now.toInstant().toEpochMilli()) {
            candidates += Instant.ofEpochMilli(noon.triggerEpochMillis).atZone(zone).plusMinutes(5)
        }

        val minTarget = now.plusMinutes(2)
        return candidates
            .filter { it.isAfter(minTarget) }
            .minOrNull()
            ?.toInstant()
            ?.toEpochMilli()
            ?: now.plusHours(4).toInstant().toEpochMilli()
    }
}
