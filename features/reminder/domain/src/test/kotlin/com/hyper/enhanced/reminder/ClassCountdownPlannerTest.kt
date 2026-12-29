package com.hyper.enhanced.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ClassCountdownPlannerTest {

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
            weekIndex = 17,
            dayOfWeek = date.dayOfWeek.value
        )
    }

    @Test
    fun `shows live countdown within lead window for any class including evening class`() {
        val today = LocalDate.of(2026, 12, 24)
        val evening = course(today, LocalTime.of(19, 30), LocalTime.of(20, 55), "编译原理", "4106")
        val now = ZonedDateTime.of(today, LocalTime.of(19, 10), zone)

        val eval = ClassCountdownPlanner.evaluate(
            items = listOf(evening),
            config = SmartClassAlarmConfig(countdownEnabled = true, countdownLeadMinutes = 30),
            now = now
        )

        assertTrue(eval.shouldShow)
        assertNotNull(eval.active)
        assertEquals("编译原理", eval.active!!.title)
        assertEquals("19:30", eval.active!!.startTimeText)
        assertEquals(20, eval.active!!.remainingMinutes)
        assertEquals(evening.startEpochMillis + 1_000L, eval.nextTriggerEpochMillis)
    }

    @Test
    fun `auto cancels once class starts and schedules next class countdown`() {
        val today = LocalDate.of(2026, 12, 24)
        val c1 = course(today, LocalTime.of(14, 30), LocalTime.of(15, 55), "离散数学")
        val c2 = course(today, LocalTime.of(19, 30), LocalTime.of(20, 55), "大学英语")
        val now = ZonedDateTime.of(today, LocalTime.of(14, 30, 1), zone)

        val eval = ClassCountdownPlanner.evaluate(
            items = listOf(c1, c2),
            config = SmartClassAlarmConfig(countdownEnabled = true, countdownLeadMinutes = 30),
            now = now
        )

        assertFalse(eval.shouldShow)
        assertNull(eval.active)
        val expectedNext = today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedNext, eval.nextTriggerEpochMillis)
    }

    @Test
    fun `respects dismissed course id and does not re-show dismissed class`() {
        val today = LocalDate.of(2026, 12, 24)
        val c1 = course(today, LocalTime.of(14, 30), LocalTime.of(15, 55), "离散数学")
        val c2 = course(today, LocalTime.of(19, 30), LocalTime.of(20, 55), "大学英语")
        val now = ZonedDateTime.of(today, LocalTime.of(14, 15), zone)

        val eval = ClassCountdownPlanner.evaluate(
            items = listOf(c1, c2),
            config = SmartClassAlarmConfig(
                countdownEnabled = true,
                countdownLeadMinutes = 30,
                dismissedCountdownCourseId = c1.id
            ),
            now = now
        )

        assertFalse(eval.shouldShow)
        assertEquals(today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), eval.nextTriggerEpochMillis)
    }

    @Test
    fun `stays off on days with no remaining classes`() {
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(21, 0), zone)

        val eval = ClassCountdownPlanner.evaluate(
            items = emptyList(),
            config = SmartClassAlarmConfig(countdownEnabled = true, countdownLeadMinutes = 30),
            now = now
        )

        assertFalse(eval.shouldShow)
        assertNull(eval.nextTriggerEpochMillis)
    }

    @Test
    fun `multiple dismissed courses do not re-trigger each other`() {
        val today = LocalDate.of(2026, 12, 24)
        val c1 = course(today, LocalTime.of(14, 30), LocalTime.of(15, 55), "离散数学")
        val c2 = course(today, LocalTime.of(14, 45), LocalTime.of(16, 10), "体育")
        val c3 = course(today, LocalTime.of(19, 30), LocalTime.of(20, 55), "大学英语")
        val now = ZonedDateTime.of(today, LocalTime.of(14, 20), zone)

        val eval = ClassCountdownPlanner.evaluate(
            items = listOf(c1, c2, c3),
            config = SmartClassAlarmConfig(
                countdownEnabled = true,
                countdownLeadMinutes = 30,
                dismissedCountdownCourseIds = setOf(c1.id, c2.id)
            ),
            now = now
        )

        assertFalse(eval.shouldShow)
        assertEquals(today.atTime(19, 0).atZone(zone).toInstant().toEpochMilli(), eval.nextTriggerEpochMillis)
    }
}
