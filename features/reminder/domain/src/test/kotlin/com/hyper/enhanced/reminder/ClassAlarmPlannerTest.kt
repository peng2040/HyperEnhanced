package com.hyper.enhanced.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ClassAlarmPlannerTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun classItem(
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        title: String
    ): ScheduledClassItem {
        val s = date.atTime(start).atZone(zone).toInstant().toEpochMilli()
        val e = date.atTime(end).atZone(zone).toInstant().toEpochMilli()
        return ScheduledClassItem(
            id = "${title}_${date}_$start",
            uid = title,
            title = title,
            location = "4208",
            teacher = "测试老师",
            startEpochMillis = s,
            endEpochMillis = e,
            weekIndex = 5,
            dayOfWeek = date.dayOfWeek.value
        )
    }

    @Test
    fun `early morning 8am class and 1430 class with nap gap enable both alarms`() {
        val today = LocalDate.of(2026, 10, 12)
        val tomorrow = today.plusDays(1)
        val now = ZonedDateTime.of(today, LocalTime.of(22, 0), zone)

        val items = listOf(
            classItem(tomorrow, LocalTime.of(8, 0), LocalTime.of(9, 25), "高等数学AⅠ"),
            classItem(tomorrow, LocalTime.of(14, 30), LocalTime.of(15, 55), "离散数学")
        )
        val plan = ClassAlarmPlanner.buildPlan(items, SmartClassAlarmConfig(morningLeadMinutes = 40, noonLeadMinutes = 25), now)

        assertTrue(plan.morning.shouldEnable)
        assertEquals(tomorrow, plan.morning.targetDate)
        assertEquals(LocalTime.of(7, 20), plan.morning.triggerTime)
        assertTrue(plan.morning.label.contains("高等数学AⅠ"))

        assertTrue(plan.noon.shouldEnable)
        assertEquals(tomorrow, plan.noon.targetDate)
        assertEquals(LocalTime.of(14, 5), plan.noon.triggerTime)
        assertTrue(plan.noon.label.contains("离散数学"))
    }

    @Test
    fun `midday lab class blocks noon nap alarm even when 1430 class exists`() {
        val today = LocalDate.of(2026, 10, 12)
        val tomorrow = today.plusDays(1)
        val now = ZonedDateTime.of(today, LocalTime.of(21, 0), zone)

        val items = listOf(
            classItem(tomorrow, LocalTime.of(9, 55), LocalTime.of(11, 20), "数据结构"),
            classItem(tomorrow, LocalTime.of(12, 40), LocalTime.of(14, 5), "数字逻辑实验"),
            classItem(tomorrow, LocalTime.of(14, 30), LocalTime.of(15, 55), "计算机组成")
        )
        val plan = ClassAlarmPlanner.buildPlan(items, SmartClassAlarmConfig(morningLeadMinutes = 40, noonLeadMinutes = 25), now)

        assertTrue(plan.morning.shouldEnable)
        assertEquals(LocalTime.of(9, 15), plan.morning.triggerTime)

        assertFalse(plan.noon.shouldEnable)
        assertTrue(plan.noon.reason.contains("无午休"))
    }

    @Test
    fun `no classes tomorrow disables both alarms`() {
        val today = LocalDate.of(2026, 10, 16)
        val now = ZonedDateTime.of(today, LocalTime.of(20, 0), zone)

        val plan = ClassAlarmPlanner.buildPlan(emptyList(), SmartClassAlarmConfig(), now)

        assertFalse(plan.morning.shouldEnable)
        assertFalse(plan.noon.shouldEnable)
    }

    @Test
    fun `no morning class today but 8am class tomorrow does not arm before 720 today`() {
        val today = LocalDate.of(2026, 10, 12)
        val tomorrow = today.plusDays(1)
        val nowEarly = ZonedDateTime.of(today, LocalTime.of(6, 30), zone)
        val items = listOf(
            classItem(tomorrow, LocalTime.of(8, 0), LocalTime.of(9, 25), "高等数学")
        )

        val planEarly = ClassAlarmPlanner.buildPlan(items, SmartClassAlarmConfig(morningLeadMinutes = 40), nowEarly)
        assertFalse("Must not enable 07:20 at 06:30 when today has no class", planEarly.morning.shouldEnable)

        val nowLater = ZonedDateTime.of(today, LocalTime.of(13, 0), zone)
        val planLater = ClassAlarmPlanner.buildPlan(items, SmartClassAlarmConfig(morningLeadMinutes = 40), nowLater)
        assertTrue(planLater.morning.shouldEnable)
        assertEquals(tomorrow, planLater.morning.targetDate)
        assertEquals(LocalTime.of(7, 20), planLater.morning.triggerTime)
    }

    @Test
    fun `respects user manual suppression for same target date`() {
        val today = LocalDate.of(2026, 10, 12)
        val tomorrow = today.plusDays(1)
        val now = ZonedDateTime.of(today, LocalTime.of(22, 0), zone)
        val items = listOf(
            classItem(tomorrow, LocalTime.of(8, 0), LocalTime.of(9, 25), "大学物理")
        )
        val cfg = SmartClassAlarmConfig(morningSuppressedDate = tomorrow.toString())

        val plan = ClassAlarmPlanner.buildPlan(items, cfg, now)
        assertFalse(plan.morning.shouldEnable)
        assertTrue(plan.morning.suppressedByUser)
    }

    @Test
    fun `parses DeskClock content query output rows`() {
        val lines = listOf(
            "Row: 0 _id=11, hour=7, minutes=20, daysofweek=0, alarmtime=1792000000000, enabled=1, vibrate=1, message=早课起床 · 高等数学, alert=content://settings/system/alarm_alert, type=0, deleteAfterUse=0, skiptime=0, external_id=910401",
            "Row: 1 _id=12, hour=14, minutes=5, daysofweek=0, alarmtime=0, enabled=0, vibrate=1, message=午休起床, alert=content://settings/system/alarm_alert, type=0, deleteAfterUse=0, skiptime=0, external_id=910402"
        )
        val rows = DeskClockAlarmSyncer.parseContentQueryRows(lines)
        assertEquals(2, rows.size)
        val m = rows[DeskClockAlarmSyncer.EXTERNAL_ID_MORNING]!!
        assertEquals(11L, m.id)
        assertEquals(7, m.hour)
        assertEquals(20, m.minutes)
        assertTrue(m.enabled)
        assertEquals("早课起床 · 高等数学", m.message)

        val n = rows[DeskClockAlarmSyncer.EXTERNAL_ID_NOON]!!
        assertEquals(12L, n.id)
        assertFalse(n.enabled)
    }

    @Test
    fun `escapes colons for Android content command bind syntax`() {
        assertEquals(
            "content\\://settings/system/alarm_alert",
            DeskClockAlarmSyncer.escapeContentBindValue("content://settings/system/alarm_alert")
        )
        assertEquals(
            "午休起床 · 离散数学\\:实验",
            DeskClockAlarmSyncer.escapeContentBindValue("午休起床 · 离散数学:实验")
        )
    }

    @Test
    fun `does not arm tomorrow later noon alarm before 1440 when today earlier noon alarm already rang`() {
        val today = LocalDate.of(2026, 10, 12)
        val tomorrow = today.plusDays(1)
        val now = ZonedDateTime.of(today, LocalTime.of(14, 0), zone)
        val items = listOf(
            classItem(today, LocalTime.of(14, 20), LocalTime.of(15, 45), "今日早午课"),
            classItem(tomorrow, LocalTime.of(14, 40), LocalTime.of(16, 5), "明日晚午课")
        )

        val plan = ClassAlarmPlanner.buildPlan(items, SmartClassAlarmConfig(noonLeadMinutes = 25), now)
        assertFalse("Must not arm 14:15 at 14:00 today", plan.noon.shouldEnable)
    }
}
