package com.hyper.enhanced.reminder

import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.contract.RelatedGroupId
import com.hyper.enhanced.platform.rootapi.PortContentValue
import com.hyper.enhanced.platform.rootapi.RootPortResult
import com.hyper.enhanced.platform.rootapi.ScopedContentPort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderDomainContractsTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun manifestDeclaresDeskClockLeastPrivilegeAndZeroXiaoAiCoupling() {
        val manifest = ReminderFeatureManifest.manifest
        assertEquals("reminder", manifest.id)
        assertTrue(RelatedGroupId.SCHEDULE in manifest.relatedGroupIds)
        val policy = manifest.rootPolicy!!
        assertEquals("feature_reminder", policy.callerId)
        assertEquals(setOf(ReminderFeatureManifest.PKG_DESKCLOCK), policy.allowedHostPackages)
        assertEquals(setOf(ReminderFeatureManifest.PKG_DESKCLOCK), policy.forceStoppablePackages)
        assertTrue(policy.allowedFileSlots.isEmpty())
        assertEquals(1, policy.allowedBroadcasts.size)
        assertEquals(ReminderFeatureManifest.ACTION_DESKCLOCK_ALARM_CHANGED, policy.allowedBroadcasts[0].action)
        assertEquals(1, policy.allowedContentRules.size)
        val rule = policy.allowedContentRules[0]
        assertEquals(ReminderFeatureManifest.DESKCLOCK_ALARM_URI, rule.uri)
        assertEquals(setOf(910401, 910402), rule.managedExternalIds)
        assertEquals(setOf(910401, 910402), policy.allowedExternalIds)
    }

    @Test
    fun externalCourseLoaderExpandsSlotsAcrossSundayToMondayRollover() {
        val sun = LocalDate.of(2026, 9, 27)
        val mon = LocalDate.of(2026, 9, 28)
        val slots = listOf(
            ExternalCourseSlot(
                name = "周日选修",
                location = "B101",
                teacher = "张",
                dayOfWeek = 7,
                startTime = "08:00",
                endTime = "09:25",
                startSection = 1,
                endSection = 2,
                weeks = listOf(4)
            ),
            ExternalCourseSlot(
                name = "周一高数",
                location = "A202",
                teacher = "王",
                dayOfWeek = 1,
                startTime = "14:30",
                endTime = "15:55",
                startSection = 8,
                endSection = 9,
                weeks = listOf(5)
            )
        )

        val expanded = ExternalCourseLoader.expandSlotsForDates(
            sourceId = "external_test",
            slots = slots,
            dates = listOf(sun, mon),
            zoneId = zone
        )

        assertEquals(2, expanded.size)
        assertEquals("周日选修", expanded[0].title)
        assertEquals(4, expanded[0].weekIndex)
        assertEquals(sun, Instant.ofEpochMilli(expanded[0].startEpochMillis).atZone(zone).toLocalDate())
        assertEquals("周一高数", expanded[1].title)
        assertEquals(5, expanded[1].weekIndex)
        assertEquals(mon, Instant.ofEpochMilli(expanded[1].startEpochMillis).atZone(zone).toLocalDate())
        assertEquals(LocalTime.of(14, 30), Instant.ofEpochMilli(expanded[1].startEpochMillis).atZone(zone).toLocalTime())
    }

    @Test
    fun deskClockAlarmSyncerUsesScopedContentPortWithAlertPrefixGuard() = runTest {
        var capturedRuleId = ""
        var capturedExternalId = 0
        var capturedValues = emptyList<PortContentValue>()
        var capturedUriChecks = emptyMap<String, List<String>>()

        val fakeContentPort = object : ScopedContentPort {
            override suspend fun queryScopedContent(ruleId: String, externalIdColumn: String, externalIds: Set<Int>) =
                RootPortResult(true, 0)

            override suspend fun upsertScopedContent(
                ruleId: String,
                existingRowId: Long?,
                externalId: Int,
                externalIdColumn: String,
                values: List<PortContentValue>,
                uriColumnChecks: Map<String, List<String>>
            ): RootPortResult {
                capturedRuleId = ruleId
                capturedExternalId = externalId
                capturedValues = values
                capturedUriChecks = uriColumnChecks
                return RootPortResult(true, 0)
            }

            override suspend fun deleteScopedContent(
                ruleId: String,
                rowId: Long,
                externalIdColumn: String,
                externalIds: Set<Int>
            ) = RootPortResult(true, 0)
        }

        val plan = PlannedSlotAlarm(
            slot = AlarmSlot.MORNING,
            targetDate = LocalDate.of(2026, 10, 13),
            shouldEnable = true,
            suppressedByUser = false,
            triggerTime = LocalTime.of(7, 20),
            triggerEpochMillis = 1_791_847_200_000L,
            label = "早课起床 · 高数",
            courseTitle = "高数",
            courseStartTime = LocalTime.of(8, 0),
            reason = "test"
        )

        val (ok, err) = DeskClockAlarmSyncer.upsertAlarmSlot(
            contentPort = fakeContentPort,
            externalId = ReminderFeatureManifest.EXTERNAL_ID_MORNING,
            slotPlan = plan,
            existingRow = null
        )

        assertTrue(ok)
        assertEquals(null, err)
        assertEquals(ReminderFeatureManifest.RULE_DESKCLOCK_ALARM, capturedRuleId)
        assertEquals(ReminderFeatureManifest.EXTERNAL_ID_MORNING, capturedExternalId)
        assertTrue(capturedValues.any { it.column == "hour" && it.value == "7" })
        assertTrue(capturedValues.any { it.column == "minutes" && it.value == "20" })
        assertTrue(capturedValues.none { it.column == "external_id" })
        assertEquals(
            ReminderFeatureManifest.ALLOWED_ALERT_URI_PREFIXES,
            capturedUriChecks["alert"]
        )
    }

    @Test
    fun reminderCourseImportTargetExpandsAcrossWeeks() {
        val (items, warnings) = ReminderCourseImportTarget.expandToScheduledItems(
            scheduleName = "测试课表",
            semesterStartDate = "2026-09-07",
            courses = listOf(
                ExternalCourseSlot(
                    name = "操作系统",
                    location = "3201",
                    teacher = "李老师",
                    dayOfWeek = 2,
                    startTime = "10:10",
                    endTime = "11:50",
                    startSection = 3,
                    endSection = 4,
                    weeks = listOf(1, 2)
                )
            ),
            zoneId = zone
        )
        assertTrue(warnings.isEmpty())
        assertEquals(2, items.size)
        assertEquals(LocalDate.of(2026, 9, 8), Instant.ofEpochMilli(items[0].startEpochMillis).atZone(zone).toLocalDate())
        assertEquals(LocalDate.of(2026, 9, 15), Instant.ofEpochMilli(items[1].startEpochMillis).atZone(zone).toLocalDate())
    }
}
