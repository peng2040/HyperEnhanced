package com.hyper.enhanced.reminder

import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.contract.ExternalCourseSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class ResolvedCourseSource(
    val sourceLabel: String,
    val tableName: String,
    val fromExternalSource: Boolean,
    val items: List<ScheduledClassItem>
)

/**
 * 与具体课表来源解耦的课程加载器。
 *
 * 优先经由 `:core:contract` 的 [ExternalCourseSource] 拉取当前激活课程；
 * 当未注入外部源或外部源返回空结果时，回退至本地 [ReminderStore]。
 */
object ExternalCourseLoader {

    suspend fun loadCoursesForDates(
        store: ReminderStore,
        dates: List<LocalDate>,
        externalCourseSource: ExternalCourseSource? = null,
        externalSourceLabel: String = "外部同步课表",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ResolvedCourseSource {
        if (externalCourseSource != null && dates.isNotEmpty()) {
            val slots = runCatching { externalCourseSource.loadActiveCourses() }.getOrDefault(emptyList())
            if (slots.isNotEmpty()) {
                val expanded = expandSlotsForDates(
                    sourceId = externalCourseSource.sourceId,
                    slots = slots,
                    dates = dates,
                    zoneId = zoneId
                )
                if (expanded.isNotEmpty()) {
                    return ResolvedCourseSource(
                        sourceLabel = externalSourceLabel,
                        tableName = externalSourceLabel,
                        fromExternalSource = true,
                        items = expanded
                    )
                }
            }
        }

        val fallbackConfig = store.load()
        val dateSet = dates.toHashSet()
        val matching = fallbackConfig.items.filter { item ->
            val d = Instant.ofEpochMilli(item.startEpochMillis).atZone(zoneId).toLocalDate()
            d in dateSet
        }.sortedBy { it.startEpochMillis }
        return ResolvedCourseSource(
            sourceLabel = if (fallbackConfig.items.isNotEmpty()) "本地已导入课表" else "未检测到课表",
            tableName = if (fallbackConfig.items.isNotEmpty()) "本地缓存课表" else "请先导入课表",
            fromExternalSource = false,
            items = matching
        )
    }

    internal fun expandSlotsForDates(
        sourceId: String,
        slots: List<ExternalCourseSlot>,
        dates: List<LocalDate>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledClassItem> {
        val out = mutableListOf<ScheduledClassItem>()
        for (date in dates) {
            val dow = date.dayOfWeek.value // 1=Mon..7=Sun
            for (slot in slots) {
                if (slot.dayOfWeek != dow) continue
                val startTime = parseHhMm(slot.startTime) ?: continue
                val endTime = parseHhMm(slot.endTime)?.takeIf { it.isAfter(startTime) }
                    ?: startTime.plusMinutes(45)
                val startMs = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
                val endMs = date.atTime(endTime).atZone(zoneId).toInstant().toEpochMilli()
                val weekIndex = slot.weeks.firstOrNull() ?: 0
                val keyHash = slot.name.hashCode().toUInt().toString(16)
                out += ScheduledClassItem(
                    id = "${sourceId}_${keyHash}_${date}_${slot.startSection}_${slot.startTime}",
                    uid = "${sourceId}_${keyHash}_${slot.dayOfWeek}_${slot.startSection}",
                    title = slot.name,
                    location = slot.location,
                    teacher = slot.teacher,
                    startEpochMillis = startMs,
                    endEpochMillis = endMs,
                    weekIndex = weekIndex,
                    dayOfWeek = dow
                )
            }
        }
        return out.sortedBy { it.startEpochMillis }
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
