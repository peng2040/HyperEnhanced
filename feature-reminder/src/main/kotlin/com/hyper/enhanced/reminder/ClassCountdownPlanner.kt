package com.hyper.enhanced.reminder

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class ActiveCountdownInfo(
    val courseId: String,
    val title: String,
    val location: String,
    val teacher: String,
    val startEpochMillis: Long,
    val startTimeText: String,
    val remainingMinutes: Int
)

data class CountdownEvaluation(
    val shouldShow: Boolean,
    val active: ActiveCountdownInfo?,
    val nextTriggerEpochMillis: Long?,
    val statusText: String
)

object ClassCountdownPlanner {

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun evaluate(
        items: List<ScheduledClassItem>,
        config: SmartClassAlarmConfig,
        now: ZonedDateTime
    ): CountdownEvaluation {
        if (!config.countdownEnabled) {
            return CountdownEvaluation(
                shouldShow = false,
                active = null,
                nextTriggerEpochMillis = null,
                statusText = "全课程实时倒计时已关闭"
            )
        }

        val leadMin = config.countdownLeadMinutes.coerceIn(5, 120)
        val leadMs = leadMin * 60_000L
        val nowMs = now.toInstant().toEpochMilli()
        val zone = now.zone
        val today = now.toLocalDate()

        val futureCourses = items
            .filter { it.startEpochMillis > nowMs }
            .sortedBy { it.startEpochMillis }

        if (futureCourses.isEmpty()) {
            return CountdownEvaluation(
                shouldShow = false,
                active = null,
                nextTriggerEpochMillis = null,
                statusText = "今明两天无后续课程，自动保持关闭"
            )
        }

        val dismissedIds = buildSet {
            addAll(config.dismissedCountdownCourseIds)
            if (config.dismissedCountdownCourseId.isNotBlank()) {
                add(config.dismissedCountdownCourseId)
            }
        }

        // Active countdown window: start - lead <= now < start
        val activeCourse = futureCourses.firstOrNull { course ->
            val windowStart = course.startEpochMillis - leadMs
            nowMs in windowStart until course.startEpochMillis &&
                course.id !in dismissedIds
        }

        if (activeCourse != null) {
            val startDt = Instant.ofEpochMilli(activeCourse.startEpochMillis).atZone(zone)
            val startText = startDt.toLocalTime().format(TIME_FMT)
            val remainMin = (((activeCourse.startEpochMillis - nowMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return CountdownEvaluation(
                shouldShow = true,
                active = ActiveCountdownInfo(
                    courseId = activeCourse.id,
                    title = activeCourse.title,
                    location = activeCourse.location,
                    teacher = activeCourse.teacher,
                    startEpochMillis = activeCourse.startEpochMillis,
                    startTimeText = startText,
                    remainingMinutes = remainMin
                ),
                // Wake up right at class start time to automatically cancel the countdown
                nextTriggerEpochMillis = activeCourse.startEpochMillis + 1_000L,
                statusText = "倒计时进行中：${activeCourse.title}（${startText} 上课，约剩 $remainMin 分钟）"
            )
        }

        // Not in an active window (or current course was dismissed): find next eligible course
        val nextCourse = futureCourses.firstOrNull { course ->
            course.id !in dismissedIds && (course.startEpochMillis - leadMs) > nowMs
        } ?: return CountdownEvaluation(
            shouldShow = false,
            active = null,
            nextTriggerEpochMillis = null,
            statusText = "当前课程倒计时已关闭，暂无更多待提醒课程"
        )

        val nextStartDt = Instant.ofEpochMilli(nextCourse.startEpochMillis).atZone(zone)
        val nextTriggerMs = nextCourse.startEpochMillis - leadMs
        val nextTriggerDt = Instant.ofEpochMilli(nextTriggerMs).atZone(zone)
        val dayPrefix = if (nextTriggerDt.toLocalDate() == today) "今日" else "明日"
        val triggerText = nextTriggerDt.toLocalTime().format(TIME_FMT)
        val startText = nextStartDt.toLocalTime().format(TIME_FMT)

        return CountdownEvaluation(
            shouldShow = false,
            active = null,
            nextTriggerEpochMillis = nextTriggerMs,
            statusText = "待机中：$dayPrefix $triggerText 开启「${nextCourse.title}」倒计时（$startText 上课）"
        )
    }
}
