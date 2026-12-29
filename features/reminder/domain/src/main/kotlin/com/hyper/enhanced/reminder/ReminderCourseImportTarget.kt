package com.hyper.enhanced.reminder

import com.hyper.enhanced.contract.CourseImportOutcome
import com.hyper.enhanced.contract.CourseImportTarget
import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.ics.ImportDedupMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * [CourseImportTarget] 实现：将跨模块课程槽位展开为 [ScheduledClassItem] 并写入本地 [ReminderStore]。
 */
class ReminderCourseImportTarget(
    private val store: ReminderStore,
    private val enabled: Boolean = true,
    private val leadMinutes: Int = 15,
    private val dedupMode: ImportDedupMode = ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
    private val zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
) : CourseImportTarget {

    override val targetId: String = "reminder"

    override suspend fun importCourses(
        scheduleName: String,
        semesterStartDate: String,
        courses: List<ExternalCourseSlot>
    ): CourseImportOutcome {
        if (courses.isEmpty()) {
            return CourseImportOutcome(
                success = false,
                importedCount = 0,
                message = "课程列表为空，已取消同步提醒缓存"
            )
        }
        val (incoming, warnings) = expandToScheduledItems(
            scheduleName = scheduleName,
            semesterStartDate = semesterStartDate,
            courses = courses,
            zoneId = zoneId
        )
        if (incoming.isEmpty()) {
            return CourseImportOutcome(
                success = false,
                importedCount = 0,
                message = "未生成有效课程提醒条目",
                warnings = warnings
            )
        }
        val current = store.load()
        val merged = when (dedupMode) {
            ImportDedupMode.REPLACE_BY_UID_OR_SOURCE -> {
                val incomingUids = incoming.map { it.uid }.toHashSet()
                val kept = current.items.filterNot { it.uid in incomingUids }
                (kept + incoming).distinctBy { it.id }.sortedBy { it.startEpochMillis }
            }
            ImportDedupMode.APPEND -> {
                (current.items + incoming).distinctBy { it.id }.sortedBy { it.startEpochMillis }
            }
        }
        store.save(
            current.copy(
                enabled = enabled,
                leadMinutes = leadMinutes.coerceIn(1, 180),
                items = merged,
                lastUpdatedEpochMillis = System.currentTimeMillis()
            )
        )
        return CourseImportOutcome(
            success = true,
            importedCount = incoming.size,
            message = "已同步 ${incoming.size} 条课程提醒记录",
            warnings = warnings
        )
    }

    internal companion object {
        fun expandToScheduledItems(
            scheduleName: String,
            semesterStartDate: String,
            courses: List<ExternalCourseSlot>,
            zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
        ): Pair<List<ScheduledClassItem>, List<String>> {
            val warnings = mutableListOf<String>()
            val startMonday = runCatching { LocalDate.parse(semesterStartDate.trim()) }
                .getOrElse {
                    warnings += "开学日期格式无效（$semesterStartDate），已回退至本周一"
                    LocalDate.now(zoneId).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                }
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

            val keyPrefix = scheduleName.trim().hashCode().toUInt().toString(16)
            val items = mutableListOf<ScheduledClassItem>()

            courses.forEachIndexed { idx, slot ->
                val startTime = parseHhMm(slot.startTime)
                val endTime = parseHhMm(slot.endTime)
                if (slot.dayOfWeek !in 1..7 || startTime == null || endTime == null) {
                    warnings += "跳过时间或星期无效的课程：${slot.name}"
                    return@forEachIndexed
                }
                val safeEnd = if (endTime.isAfter(startTime)) endTime else startTime.plusMinutes(45)
                val weeks = slot.weeks.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(1) }
                val uid = "course_${keyPrefix}_${idx}_${slot.dayOfWeek}_${slot.startSection}"
                for (week in weeks) {
                    val date = startMonday.plusWeeks((week - 1).toLong()).plusDays((slot.dayOfWeek - 1).toLong())
                    val startMs = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
                    val endMs = date.atTime(safeEnd).atZone(zoneId).toInstant().toEpochMilli()
                    items += ScheduledClassItem(
                        id = "${uid}_$startMs",
                        uid = uid,
                        title = slot.name,
                        location = slot.location,
                        teacher = slot.teacher,
                        startEpochMillis = startMs,
                        endEpochMillis = endMs,
                        weekIndex = week,
                        dayOfWeek = slot.dayOfWeek
                    )
                }
            }
            return items.sortedBy { it.startEpochMillis } to warnings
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
