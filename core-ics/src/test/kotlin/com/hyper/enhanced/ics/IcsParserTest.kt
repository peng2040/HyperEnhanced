package com.hyper.enhanced.ics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsParserTest {

    @Test
    fun parsesFoldedLinesEscapesBiweeklyRRuleAndExDate() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            X-WR-CALNAME:2026秋季课程表
            BEGIN:VEVENT
            UID:math-101@school.edu
            SUMMARY:高等数学
             （上）\,微积分
            LOCATION:教三-201
            DESCRIPTION:教师：张教授\n第1-2节
            DTSTART;TZID=Asia/Shanghai:20260907T080000
            DTEND;TZID=Asia/Shanghai:20260907T094000
            RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=4;BYDAY=MO
            EXDATE;TZID=Asia/Shanghai:20260921T080000
            BEGIN:VALARM
            TRIGGER:-PT15M
            ACTION:DISPLAY
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val schedule = CourseScheduleMapper.parseToSchedule(ics)

        assertEquals("2026秋季课程表", schedule.name)
        assertEquals("2026-09-07", schedule.semesterStartDate)
        assertEquals(1, schedule.courses.size)

        val course = schedule.courses.first()
        assertEquals("高等数学（上）,微积分", course.name)
        assertEquals("教三-201", course.location)
        assertEquals("张教授", course.teacher)
        assertEquals(1, course.dayOfWeek)
        assertEquals("08:00", course.startTime)
        assertEquals("09:40", course.endTime)
        assertEquals(1, course.startSection)
        assertEquals(2, course.endSection)
        // Week 1 (Sep 7), Week 3 (Sep 21 - excluded by EXDATE!), Week 5 (Oct 5), Week 7 (Oct 19)
        assertEquals(listOf(1, 5, 7), course.weeks)
        assertEquals(15, schedule.rawEvents.first().alarmMinutes)
    }

    @Test
    fun parsesUtcTimestampAndGeneratesDeterministicUidWhenMissing() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:操作系统实验
            LOCATION:实验楼B402
            DTSTART:20260908T060000Z
            DTEND:20260908T074000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val schedule1 = CourseScheduleMapper.parseToSchedule(ics)
        val schedule2 = CourseScheduleMapper.parseToSchedule(ics)

        assertEquals(1, schedule1.courses.size)
        val c = schedule1.courses.first()
        assertEquals("14:00", c.startTime)
        assertEquals("15:40", c.endTime)
        assertEquals(2, c.dayOfWeek) // 2026-09-08 is Tuesday
        assertTrue(c.uid.startsWith("he-"))
        assertEquals(c.uid, schedule2.courses.first().uid)
    }

    @Test
    fun parsesAgrifeFormatWithColonSectionsDeclaredWeekOffsetAndDualAlarms() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            X-WR-CALNAME:课表 全部课程
            BEGIN:VEVENT
            UID:1798001728726-83ux0h6c@agrife
            DTSTART;TZID=Asia/Shanghai:20260921T143000
            DTEND;TZID=Asia/Shanghai:20260921T155500
            RRULE:FREQ=WEEKLY;INTERVAL=1;COUNT=15
            SUMMARY:离散数学
            LOCATION:4106
            DESCRIPTION:教师: 项灿\n节次: 8-9\n周次: 4-18
            BEGIN:VALARM
            TRIGGER:-PT30M
            ACTION:DISPLAY
            END:VALARM
            BEGIN:VALARM
            TRIGGER:-PT5M
            ACTION:DISPLAY
            END:VALARM
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val schedule = CourseScheduleMapper.parseToSchedule(ics)
        assertEquals("2026-08-31", schedule.semesterStartDate)
        assertEquals(18, schedule.totalWeeks)
        assertEquals(1, schedule.courses.size)
        val c = schedule.courses.first()
        assertEquals("项灿", c.teacher)
        assertEquals(8, c.startSection)
        assertEquals(9, c.endSection)
        assertEquals((4..18).toList(), c.weeks)
        assertEquals(listOf(30, 5), schedule.rawEvents.first().alarmMinutesList)
        assertTrue(schedule.sectionSlots.size >= 9)
    }
}
