package com.hyper.enhanced.calendar

import android.content.Context
import com.hyper.enhanced.contract.CourseImportOutcome
import com.hyper.enhanced.contract.CourseImportTarget
import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.ics.IcsEvent
import com.hyper.enhanced.platform.rootapi.SelfPermissionPort
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * [CourseImportTarget] 实现：将跨模块课程槽位转换为 [IcsEvent] 并导入系统日历独立合订集。
 */
class CalendarCourseImportTarget(
    private val context: Context,
    private val permissionPort: SelfPermissionPort? = null,
    private val reminderMinutes: Int = 15,
    private val colorInt: Int = CalendarImporter.COLLECTION_PALETTE.first().second,
    private val replaceExisting: Boolean = true,
    private val zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
) : CourseImportTarget {

    override val targetId: String = "calendar"

    override suspend fun importCourses(
        scheduleName: String,
        semesterStartDate: String,
        courses: List<ExternalCourseSlot>
    ): CourseImportOutcome {
        if (courses.isEmpty()) {
            return CourseImportOutcome(
                success = false,
                importedCount = 0,
                message = "课程列表为空，已取消导入"
            )
        }
        val (events, warnings) = buildEvents(
            scheduleName = scheduleName,
            semesterStartDate = semesterStartDate,
            courses = courses,
            zoneId = zoneId
        )
        if (events.isEmpty()) {
            return CourseImportOutcome(
                success = false,
                importedCount = 0,
                message = "未生成有效日历事件",
                warnings = warnings
            )
        }
        val key = "course_${CalendarImporter.sanitizeCollectionKey(scheduleName)}"
        val result = CalendarImporter.importEventsAsCollection(
            context = context,
            collectionKey = key,
            displayName = scheduleName,
            colorInt = colorInt,
            events = events,
            reminderMinutes = reminderMinutes,
            replaceExisting = replaceExisting,
            permissionPort = permissionPort
        )
        return CourseImportOutcome(
            success = result.success,
            importedCount = result.insertedCount,
            calendarId = result.calendarId.takeIf { it > 0L },
            message = result.errorMessage ?: "已导入 ${result.insertedCount} 条课程日程",
            warnings = warnings
        )
    }

    internal companion object {
        fun buildEvents(
            scheduleName: String,
            semesterStartDate: String,
            courses: List<ExternalCourseSlot>,
            zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
        ): Pair<List<IcsEvent>, List<String>> {
            val warnings = mutableListOf<String>()
            val startMonday = runCatching { LocalDate.parse(semesterStartDate.trim()) }
                .getOrElse {
                    warnings += "开学日期格式无效（$semesterStartDate），已回退至本周一"
                    LocalDate.now(zoneId).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                }
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

            val events = mutableListOf<IcsEvent>()
            val keyPrefix = CalendarImporter.sanitizeCollectionKey(scheduleName)

            courses.forEachIndexed { idx, slot ->
                val day = slot.dayOfWeek
                val startTime = parseHhMm(slot.startTime)
                val endTime = parseHhMm(slot.endTime)
                if (day !in 1..7 || startTime == null || endTime == null) {
                    warnings += "跳过时间或星期无效的课程：${slot.name}"
                    return@forEachIndexed
                }
                val safeEndTime = if (endTime.isAfter(startTime)) endTime else startTime.plusMinutes(45)
                val weeks = slot.weeks.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(1) }
                val description = buildString {
                    if (slot.teacher.isNotBlank()) append("教师: ").append(slot.teacher)
                    if (isNotEmpty()) append('\n')
                    append("节次: ").append(slot.startSection)
                    if (slot.endSection > slot.startSection) append('-').append(slot.endSection)
                }

                for (week in weeks) {
                    val date = startMonday.plusWeeks((week - 1).toLong()).plusDays((day - 1).toLong())
                    val startMs = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
                    val endMs = date.atTime(safeEndTime).atZone(zoneId).toInstant().toEpochMilli()
                    events += IcsEvent(
                        uid = "he-course-$keyPrefix-$idx-w$week@hyperenhanced",
                        summary = slot.name,
                        location = slot.location,
                        description = description,
                        startEpochMillis = startMs,
                        endEpochMillis = endMs,
                        timeZoneId = zoneId.id,
                        allDay = false,
                        rawRRule = null,
                        exDateMillis = emptyList(),
                        alarmMinutes = null,
                        alarmMinutesList = emptyList()
                    )
                }
            }
            return events to warnings
        }

        private fun parseHhMm(raw: String): LocalTime? {
            val parts = raw.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return LocalTime.of(h, m)
        }
    }
}
