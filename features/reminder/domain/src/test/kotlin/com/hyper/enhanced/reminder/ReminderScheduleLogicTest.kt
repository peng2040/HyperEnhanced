package com.hyper.enhanced.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderScheduleLogicTest {

    @Test
    fun selectsEarliestUpcomingClassAndSkipsPastClasses() {
        val now = 1_700_000_000_000L
        val items = listOf(
            ScheduledClassItem("1", "u1", "已结束课程", "A101", "", now - 3_600_000L, now - 1_800_000L, 1, 1),
            ScheduledClassItem("2", "u2", "离散数学", "教一-302", "李老师", now + 7_200_000L, now + 10_800_000L, 1, 1),
            ScheduledClassItem("3", "u3", "大学物理", "教二-105", "王老师", now + 3_600_000L, now + 7_200_000L, 1, 1)
        )

        val next = ReminderScheduleLogic.findNextReminder(items, leadMinutes = 15, nowEpochMillis = now)
        assertNotNull(next)
        assertEquals("大学物理", next!!.item.title)
        assertEquals(now + 3_600_000L - 15 * 60_000L, next.triggerEpochMillis)
    }

    @Test
    fun returnsNullWhenAllClassesAreInPast() {
        val now = 1_700_000_000_000L
        val items = listOf(
            ScheduledClassItem("1", "u1", "旧课", "A101", "", now - 10_000L, now + 10_000L, 1, 1)
        )
        assertNull(ReminderScheduleLogic.findNextReminder(items, leadMinutes = 15, nowEpochMillis = now))
    }
}
