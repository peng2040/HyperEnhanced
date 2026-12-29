package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.ics.CourseScheduleModel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object XiaoAiCourseExporter {

    private val json = Json {
        encodeDefaults = true
        prettyPrint = false
    }

    private val palette = listOf(
        """{"color":"#2563EB","background":"#EBF3FF"}""",
        """{"color":"#059669","background":"#ECFDF5"}""",
        """{"color":"#D97706","background":"#FFFBEB"}""",
        """{"color":"#7C3AED","background":"#F5F3FF"}""",
        """{"color":"#DB2777","background":"#FDF2F8"}""",
        """{"color":"#0891B2","background":"#ECFEFF"}"""
    )

    fun toCourseBean(
        schedule: CourseScheduleModel,
        nowMillis: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Shanghai"))
    ): XiaoAiCourseBeanEntity {
        val semesterStart = runCatching { LocalDate.parse(schedule.semesterStartDate) }.getOrDefault(today)
        val presentWeek = ((ChronoUnit.DAYS.between(semesterStart, today) / 7L).toInt() + 1)
            .coerceIn(1, schedule.totalWeeks.coerceAtLeast(1))
        val semesterStartMillis = semesterStart.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()

        val sectionEntities = schedule.sectionSlots.map { slot ->
            XiaoAiSectionEntity(
                i = slot.index,
                s = slot.startTime,
                e = slot.endTime,
                index = slot.index.toString()
            )
        }
        val sectionTimesJson = json.encodeToString(sectionEntities)
        val tableId = 8000001L

        val items = schedule.courses.mapIndexed { idx, course ->
            val safeStart = course.startSection.coerceAtLeast(1)
            val safeEnd = course.endSection.coerceAtLeast(safeStart)
            val sectionRange = (safeStart..safeEnd).joinToString(",")
            val safeWeeks = course.weeks.filter { it > 0 }.distinct().sorted()
            val secData = XiaoAiSectionEntity(
                i = safeStart,
                s = course.startTime,
                e = course.endTime,
                index = sectionRange
            )
            XiaoAiCourseItem(
                ctId = tableId,
                day = course.dayOfWeek.coerceIn(1, 7),
                id = course.id,
                legal = true,
                name = course.name,
                order = idx + 1,
                position = course.location,
                sections = sectionRange,
                sectionsData = secData,
                style = palette[idx % palette.size],
                teacher = course.teacher,
                weeks = safeWeeks.joinToString(",")
            )
        }

        val data = XiaoAiCourseBeanDataEntity(
            id = tableId,
            name = schedule.name,
            current = 1,
            level = 1L,
            courses = items,
            setting = XiaoAiCourseSetting(
                presentWeek = presentWeek,
                rtPresentWeek = presentWeek,
                sectionTimes = sectionTimesJson,
                startSemester = semesterStartMillis.toString(),
                totalWeek = schedule.totalWeeks.coerceAtLeast(1),
                updateTime = nowMillis,
                weekStart = 1
            ),
            info = XiaoAiCourseInfo(
                presentDay = today.dayOfWeek.value,
                rtPresentWeek = presentWeek,
                sectionTimes = sectionEntities
            )
        )
        return XiaoAiCourseBeanEntity(code = 0, data = data)
    }

    fun toJson(
        schedule: CourseScheduleModel,
        nowMillis: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Shanghai"))
    ): String = json.encodeToString(toCourseBean(schedule, nowMillis, today))
}
