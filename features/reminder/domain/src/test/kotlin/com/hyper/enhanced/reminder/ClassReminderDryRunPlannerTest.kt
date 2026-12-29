package com.hyper.enhanced.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ClassReminderDryRunPlannerTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun course(
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        title: String,
        location: String = "4208"
    ): ScheduledClassItem {
        return ScheduledClassItem(
            id = "${title}_${date}_$start",
            uid = title,
            title = title,
            location = location,
            teacher = "测试老师",
            startEpochMillis = date.atTime(start).atZone(zone).toInstant().toEpochMilli(),
            endEpochMillis = date.atTime(end).atZone(zone).toInstant().toEpochMilli(),
            weekIndex = 6,
            dayOfWeek = date.dayOfWeek.value
        )
    }

    @Test
    fun `full day dry run enables morning noon alarms and lists countdown courses`() {
        val targetDate = LocalDate.of(2026, 10, 13)
        val items = listOf(
            course(targetDate, LocalTime.of(8, 0), LocalTime.of(9, 25), "高等数学AⅠ"),
            course(targetDate, LocalTime.of(14, 30), LocalTime.of(15, 55), "离散数学"),
            course(targetDate, LocalTime.of(19, 30), LocalTime.of(20, 55), "编译原理")
        )
        val config = SmartClassAlarmConfig(
            morningEnabled = true,
            morningLeadMinutes = 40,
            noonEnabled = true,
            noonLeadMinutes = 25,
            countdownEnabled = true,
            countdownLeadMinutes = 30
        )

        val report = ClassReminderDryRunPlanner.evaluateForDate(
            items = items,
            config = config,
            targetDate = targetDate,
            zoneId = zone,
            sourceLabel = "本地已导入课表",
            tableName = "2026秋"
        )

        assertEquals("2026-10-13", report.targetDateIso)
        assertEquals(3, report.dayCourseCount)
        assertTrue(report.morningPlan.shouldEnable)
        assertEquals(LocalTime.of(7, 20), report.morningPlan.triggerTime)
        assertTrue(report.morningSummary.contains("07:20"))
        assertTrue(report.noonPlan.shouldEnable)
        assertEquals(LocalTime.of(14, 5), report.noonPlan.triggerTime)
        assertTrue(report.noonSummary.contains("14:05"))
        assertTrue(report.countdownSummary.contains("共 3 节课程"))
        assertTrue(report.warnings.isEmpty())
        assertEquals("07:30", report.dayCourses[0].countdownTriggerTimeText)
        assertEquals("14:00", report.dayCourses[1].countdownTriggerTimeText)
        assertEquals("19:00", report.dayCourses[2].countdownTriggerTimeText)

        val formatted = ClassReminderDryRunPlanner.formatReportText(report)
        assertTrue(formatted.contains("2026-10-13"))
        assertTrue(formatted.contains("07:20"))
        assertTrue(formatted.contains("14:05"))
    }

    @Test
    fun `midday conflict disables noon alarm while keeping morning alarm`() {
        val targetDate = LocalDate.of(2026, 10, 14)
        val items = listOf(
            course(targetDate, LocalTime.of(9, 55), LocalTime.of(11, 20), "数据结构"),
            course(targetDate, LocalTime.of(12, 40), LocalTime.of(14, 5), "数字逻辑实验"),
            course(targetDate, LocalTime.of(14, 30), LocalTime.of(15, 55), "计算机组成")
        )

        val report = ClassReminderDryRunPlanner.evaluateForDate(
            items = items,
            config = SmartClassAlarmConfig(morningLeadMinutes = 40, noonLeadMinutes = 25),
            targetDate = targetDate,
            zoneId = zone
        )

        assertTrue(report.morningPlan.shouldEnable)
        assertEquals(LocalTime.of(9, 15), report.morningPlan.triggerTime)
        assertFalse(report.noonPlan.shouldEnable)
        assertTrue(report.noonSummary.contains("无午休"))
    }

    @Test
    fun `empty day emits warning and disables alarms and countdown`() {
        val targetDate = LocalDate.of(2026, 10, 17)
        val report = ClassReminderDryRunPlanner.evaluateForDate(
            items = emptyList(),
            config = SmartClassAlarmConfig(),
            targetDate = targetDate,
            zoneId = zone
        )

        assertEquals(0, report.dayCourseCount)
        assertFalse(report.morningPlan.shouldEnable)
        assertFalse(report.noonPlan.shouldEnable)
        assertTrue(report.countdownSummary.contains("无课程"))
        assertTrue(report.warnings.any { it.contains("2026-10-17") })
    }

    @Test
    fun `suppressed alarm date surfaces warning and keeps alarm disabled`() {
        val targetDate = LocalDate.of(2026, 10, 15)
        val items = listOf(
            course(targetDate, LocalTime.of(8, 0), LocalTime.of(9, 25), "大学物理")
        )
        val config = SmartClassAlarmConfig(morningSuppressedDate = targetDate.toString())

        val report = ClassReminderDryRunPlanner.evaluateForDate(
            items = items,
            config = config,
            targetDate = targetDate,
            zoneId = zone
        )

        assertFalse(report.morningPlan.shouldEnable)
        assertTrue(report.morningPlan.suppressedByUser)
        assertTrue(report.warnings.any { it.contains("手动关闭") })
    }

    @Test
    fun `point in time reference shows active countdown window`() {
        val targetDate = LocalDate.of(2026, 10, 13)
        val items = listOf(
            course(targetDate, LocalTime.of(19, 30), LocalTime.of(20, 55), "编译原理")
        )
        val report = ClassReminderDryRunPlanner.evaluateForDate(
            items = items,
            config = SmartClassAlarmConfig(countdownEnabled = true, countdownLeadMinutes = 30),
            targetDate = targetDate,
            referenceTime = LocalTime.of(19, 10),
            zoneId = zone
        )

        assertTrue(report.countdown.shouldShow)
        assertEquals("编译原理", report.countdown.active?.title)
        assertTrue(report.countdownSummary.contains("倒计时进行中"))
    }

    @Test
    fun `parses valid iso date and rejects invalid date string`() {
        val ok = ClassReminderDryRunPlanner.parseTargetDate("2026-10-13", zone)
        assertTrue(ok.isSuccess)
        assertEquals(LocalDate.of(2026, 10, 13), ok.getOrThrow())

        val blank = ClassReminderDryRunPlanner.parseTargetDate("   ", zone)
        assertTrue(blank.isSuccess)

        val bad = ClassReminderDryRunPlanner.parseTargetDate("2026/13/99", zone)
        assertTrue(bad.isFailure)
    }
}
