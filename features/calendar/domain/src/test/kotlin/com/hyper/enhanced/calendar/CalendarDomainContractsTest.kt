package com.hyper.enhanced.calendar

import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.contract.RelatedGroupId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CalendarDomainContractsTest {

    @Test
    fun manifestDeclaresLeastPrivilegeGrantSelfOnly() {
        val manifest = CalendarFeatureManifest.manifest
        assertEquals("calendar", manifest.id)
        assertTrue(RelatedGroupId.SCHEDULE in manifest.relatedGroupIds)
        assertTrue(CalendarFeatureManifest.REQUIRES_GRANT_SELF_PERMISSIONS)

        val policy = manifest.rootPolicy!!
        assertEquals("feature_calendar", policy.callerId)
        assertTrue(policy.allowedHostPackages.isEmpty())
        assertTrue(policy.deConfigHostPackages.isEmpty())
        assertTrue(policy.forceStoppablePackages.isEmpty())
        assertTrue(policy.allowedFileSlots.isEmpty())
        assertTrue(policy.allowedBroadcasts.isEmpty())
        assertTrue(policy.allowedContentRules.isEmpty())
        assertTrue(policy.allowedSystemProps.isEmpty())
        assertTrue(policy.allowedExternalIds.isEmpty())
    }

    @Test
    fun courseImportTargetBuildsExpectedEventsAcrossWeeks() {
        val zone = ZoneId.of("Asia/Shanghai")
        val slots = listOf(
            ExternalCourseSlot(
                name = "高等数学",
                location = "4208",
                teacher = "王老师",
                dayOfWeek = 1,
                startTime = "08:00",
                endTime = "09:25",
                startSection = 1,
                endSection = 2,
                weeks = listOf(1, 3)
            ),
            ExternalCourseSlot(
                name = "无效课程",
                dayOfWeek = 9,
                startTime = "25:00",
                endTime = "26:00"
            )
        )

        val (events, warnings) = CalendarCourseImportTarget.buildEvents(
            scheduleName = "测试课表",
            semesterStartDate = "2026-09-07",
            courses = slots,
            zoneId = zone
        )

        assertEquals(2, events.size)
        assertEquals(1, warnings.size)

        val week1 = Instant.ofEpochMilli(events[0].startEpochMillis).atZone(zone)
        val week3 = Instant.ofEpochMilli(events[1].startEpochMillis).atZone(zone)
        assertEquals(LocalDate.of(2026, 9, 7), week1.toLocalDate())
        assertEquals(LocalTime.of(8, 0), week1.toLocalTime())
        assertEquals(LocalDate.of(2026, 9, 21), week3.toLocalDate())
        assertEquals("高等数学", events[0].summary)
        assertTrue(events[0].description.contains("王老师"))
        assertTrue(events[0].description.contains("1-2"))
    }
}
