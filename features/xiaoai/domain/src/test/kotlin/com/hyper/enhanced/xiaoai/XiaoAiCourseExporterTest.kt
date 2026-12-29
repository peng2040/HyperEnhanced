package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.ics.CourseScheduleMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class XiaoAiCourseExporterTest {

    @Test
    fun exportsValidXiaoAiCourseBeanJson() {
        val ics = """
            BEGIN:VCALENDAR
            X-WR-CALNAME:计算机学院课表
            BEGIN:VEVENT
            UID:cs-algo-1
            SUMMARY:算法设计与分析
            LOCATION:信息楼305
            DESCRIPTION:教师：陈老师\n第3-4节
            DTSTART;TZID=Asia/Shanghai:20260907T101000
            DTEND;TZID=Asia/Shanghai:20260907T115000
            RRULE:FREQ=WEEKLY;COUNT=8;BYDAY=MO
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val schedule = CourseScheduleMapper.parseToSchedule(ics)
        val bean = XiaoAiCourseExporter.toCourseBean(
            schedule = schedule,
            nowMillis = 1_788_740_000_000L,
            today = LocalDate.of(2026, 9, 14)
        )

        assertEquals(0, bean.code)
        assertEquals("计算机学院课表", bean.data.name)
        assertEquals(2, bean.data.setting.presentWeek)
        assertEquals(8, bean.data.setting.totalWeek)
        assertEquals(1, bean.data.courses.size)

        val item = bean.data.courses.first()
        assertEquals("算法设计与分析", item.name)
        assertEquals("信息楼305", item.position)
        assertEquals("陈老师", item.teacher)
        assertEquals("3,4", item.sections)
        assertEquals("1,2,3,4,5,6,7,8", item.weeks)

        val rawJson = XiaoAiCourseExporter.toJson(schedule, 1_788_740_000_000L, LocalDate.of(2026, 9, 14))
        assertTrue(rawJson.contains("\"sectionTimes\""))
        assertTrue(rawJson.contains("\"startSemester\""))
        assertTrue(rawJson.contains("\"算法设计与分析\""))
    }
}
