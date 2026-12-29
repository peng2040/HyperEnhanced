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

    @Test
    fun splitsFortyMinuteSectionsAndFillsGapMonotonically() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            X-WR-CALNAME:时间测试
            BEGIN:VEVENT
            UID:s1
            SUMMARY:早课
            DTSTART;TZID=Asia/Shanghai:20260921T080000
            DTEND;TZID=Asia/Shanghai:20260921T092500
            DESCRIPTION:节次: 1-2\n周次: 4-18
            END:VEVENT
            BEGIN:VEVENT
            UID:s2
            SUMMARY:午课
            DTSTART;TZID=Asia/Shanghai:20260921T143000
            DTEND;TZID=Asia/Shanghai:20260921T155500
            DESCRIPTION:节次: 8-9\n周次: 4-18
            END:VEVENT
            BEGIN:VEVENT
            UID:s3
            SUMMARY:下午课
            DTSTART;TZID=Asia/Shanghai:20260921T162500
            DTEND;TZID=Asia/Shanghai:20260921T175000
            DESCRIPTION:节次: 10-11\n周次: 4-18
            END:VEVENT
            BEGIN:VEVENT
            UID:s4
            SUMMARY:晚课
            DTSTART;TZID=Asia/Shanghai:20260921T193000
            DTEND;TZID=Asia/Shanghai:20260921T205500
            DESCRIPTION:节次: 13-14\n周次: 4-18
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val schedule = CourseScheduleMapper.parseToSchedule(ics)
        val slots = schedule.sectionSlots
        assertEquals(15, slots.size)
        assertEquals("08:00" to "08:40", slots[0].startTime to slots[0].endTime)
        assertEquals("08:45" to "09:25", slots[1].startTime to slots[1].endTime)
        assertEquals("14:30" to "15:10", slots[7].startTime to slots[7].endTime)
        assertEquals("15:15" to "15:55", slots[8].startTime to slots[8].endTime)
        assertEquals("17:55" to "18:35", slots[11].startTime to slots[11].endTime)
        assertEquals("19:30" to "20:10", slots[12].startTime to slots[12].endTime)
        assertEquals("20:15" to "20:55", slots[13].startTime to slots[13].endTime)
        assertEquals("21:00" to "21:40", slots[14].startTime to slots[14].endTime)

        fun toMin(hhmm: String): Int {
            val (h, m) = hhmm.split(":").map { it.toInt() }
            return h * 60 + m
        }
        for (i in slots.indices) {
            assertTrue("Section ${i + 1} invalid", toMin(slots[i].startTime) < toMin(slots[i].endTime))
            if (i > 0) {
                assertTrue(
                    "Section ${i + 1} overlaps section $i: ${slots[i - 1]} vs ${slots[i]}",
                    toMin(slots[i - 1].endTime) < toMin(slots[i].startTime)
                )
            }
        }
    }

    @Test
    fun normalizesAllDayValueDateToUtcMidnight() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:holiday-20261001
            SUMMARY:国庆节
            DTSTART;VALUE=DATE:20261001
            DTEND;VALUE=DATE:20261002
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val (_, events) = IcsParser.parse(ics)
        assertEquals(1, events.size)
        val ev = events.first()
        assertTrue(ev.allDay)
        assertEquals("UTC", ev.timeZoneId)
        assertEquals(0L, ev.startEpochMillis % 86_400_000L)
        assertEquals(86_400_000L, ev.endEpochMillis - ev.startEpochMillis)
    }

    @Test
    fun parsesQuotedColonInTzidParamAndInclusiveDateUntil() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:quoted-param
            SUMMARY:软件工程
            DTSTART;TZID="UTC+08:00":20260907T080000
            DTEND;TZID="UTC+08:00":20260907T092500
            RRULE:FREQ=WEEKLY;INTERVAL=1;UNTIL=20260914
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val (_, events) = IcsParser.parse(ics)
        assertEquals(1, events.size)
        val ev = events.first()
        assertEquals("软件工程", ev.summary)
        val instances = IcsParser.expandOccurrences(ev)
        assertEquals(2, instances.size)
    }

    @Test
    fun parsesSecondsAndWeeksDuration() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:dur-seconds
            SUMMARY:秒级时长课程
            DTSTART;TZID=Asia/Shanghai:20260907T080000
            DURATION:PT5400S
            END:VEVENT
            BEGIN:VEVENT
            UID:dur-weeks
            SUMMARY:整周活动
            DTSTART;VALUE=DATE:20260907
            DURATION:P1W
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val (_, events) = IcsParser.parse(ics)
        assertEquals(2, events.size)
        val secEvent = events.first { it.uid == "dur-seconds" }
        assertEquals(5_400_000L, secEvent.endEpochMillis - secEvent.startEpochMillis)
        val weekEvent = events.first { it.uid == "dur-weeks" }
        assertEquals(7L * 86_400_000L, weekEvent.endEpochMillis - weekEvent.startEpochMillis)
    }
}
