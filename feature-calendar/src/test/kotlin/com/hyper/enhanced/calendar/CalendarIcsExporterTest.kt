package com.hyper.enhanced.calendar

import com.hyper.enhanced.ics.IcsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CalendarIcsExporterTest {

    @Test
    fun exportsRfc5545IcsAndRoundTripsCleanly() {
        val zone = ZoneId.of("Asia/Shanghai")
        val start = ZonedDateTime.of(2026, 9, 7, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 9, 7, 9, 25, 0, 0, zone).toInstant().toEpochMilli()

        val ics = CalendarIcsExporter.buildIcsContent(
            calendarName = "大一上课程表",
            events = listOf(
                CalendarExportEvent(
                    uid = "math-01@hyperenhanced",
                    title = "高等数学AⅠ",
                    location = "4208",
                    description = "教师: 王雪琴\n节次: 1-2",
                    startEpochMillis = start,
                    endEpochMillis = end,
                    timeZoneId = "Asia/Shanghai",
                    allDay = false,
                    rrule = "FREQ=WEEKLY;INTERVAL=1;COUNT=14",
                    duration = null,
                    alarmMinutes = listOf(30, 5)
                )
            )
        )

        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("X-WR-CALNAME:大一上课程表"))
        assertTrue(ics.contains("TRIGGER:-PT30M"))
        assertTrue(ics.contains("TRIGGER:-PT5M"))

        val (calName, parsed) = IcsParser.parse(ics)
        assertEquals("大一上课程表", calName)
        assertEquals(1, parsed.size)
        val ev = parsed.first()
        assertEquals("高等数学AⅠ", ev.summary)
        assertEquals("4208", ev.location)
        assertEquals("FREQ=WEEKLY;INTERVAL=1;COUNT=14", ev.rawRRule)
        assertEquals(listOf(30, 5), ev.alarmMinutesList)
    }

    @Test
    fun builtInPresetsGenerateValidAllDayEvents() {
        val history = CalendarPresetsCatalog.buildHistoryTodayEvents()
        val holidays = CalendarPresetsCatalog.buildOfflineCnHolidayEvents()
        val lunar = CalendarPresetsCatalog.buildLunarSolarTermEvents()

        assertTrue(history.size >= 50)
        assertTrue(history.all { it.allDay && it.rawRRule == "FREQ=YEARLY" })
        assertTrue(holidays.size >= 14)
        assertTrue(lunar.size >= 50)
    }

    @Test
    fun parsesStandardAndLegacyDurationFormatsAndExportsCrlf() {
        assertEquals(5_100_000L, CalendarIcsExporter.parseDurationMillis("PT5100S"))
        assertEquals(5_100_000L, CalendarIcsExporter.parseDurationMillis("P5100S"))
        assertEquals(7L * 86_400_000L, CalendarIcsExporter.parseDurationMillis("P1W"))
        assertEquals(2L * 86_400_000L, CalendarIcsExporter.parseDurationMillis("P2D"))

        val ics = CalendarIcsExporter.buildIcsContent("测试", emptyList())
        assertTrue(ics.contains("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
    }
}
