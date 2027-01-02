package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.contract.RelatedGroupId
import com.hyper.enhanced.ics.CourseScheduleMapper
import com.hyper.enhanced.platform.rootapi.RootPortResult
import com.hyper.enhanced.platform.rootapi.ScopedBroadcastPort
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiCourseImporterTest {

    private fun sampleSchedule() = CourseScheduleMapper.parseToSchedule(
        """
            BEGIN:VCALENDAR
            X-WR-CALNAME:测试课表
            BEGIN:VEVENT
            UID:cs-1
            SUMMARY:编译原理
            LOCATION:4106
            DTSTART;TZID=Asia/Shanghai:20260907T080000
            DTEND;TZID=Asia/Shanghai:20260907T092500
            RRULE:FREQ=WEEKLY;COUNT=4;BYDAY=MO
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
    )

    @Test
    fun manifestDeclaresExpectedSlotsBroadcastsAndHealthProbe() {
        val manifest = XiaoAiFeatureManifest.manifest
        assertEquals("xiaoai", manifest.id)
        assertTrue(RelatedGroupId.SCHEDULE in manifest.relatedGroupIds)
        val policy = manifest.rootPolicy!!
        assertEquals(setOf(XiaoAiFeatureManifest.PKG_XIAOAI), policy.allowedHostPackages)
        assertEquals(setOf(XiaoAiFeatureManifest.PKG_XIAOAI), policy.forceStoppablePackages)
        assertEquals(5, policy.allowedFileSlots.size)
        val traceSlot = policy.allowedFileSlots.first { it.slotId == XiaoAiFeatureManifest.SLOT_MUSIC_ROUTE_TRACE }
        assertTrue(traceSlot.allowRead)
        assertFalse(traceSlot.allowWrite)
        assertFalse(traceSlot.allowDelete)
        val mcpSlot = policy.allowedFileSlots.first { it.slotId == XiaoAiFeatureManifest.SLOT_MCP_SERVERS_JSON }
        assertTrue(mcpSlot.allowRead)
        assertTrue(mcpSlot.allowWrite)
        assertFalse(mcpSlot.allowDelete)
        assertEquals(3, policy.allowedBroadcasts.size)
        assertEquals(1, policy.healthProbes.size)
    }

    @Test
    fun importScheduleWritesBothSlotsAndSendsThreeBroadcasts() = runTest {
        val written = mutableListOf<Pair<String, String>>()
        val deleted = mutableListOf<String>()
        val broadcasts = mutableListOf<String>()

        val storage = object : ScopedStoragePort {
            override suspend fun writeScopedFile(slotId: String, content: String): RootPortResult {
                written += slotId to content
                return RootPortResult(true, 0)
            }
            override suspend fun readScopedFile(slotId: String) = RootPortResult(false, -1)
            override suspend fun deleteScopedFile(slotId: String): RootPortResult {
                deleted += slotId
                return RootPortResult(true, 0)
            }
        }
        val broadcast = object : ScopedBroadcastPort {
            override suspend fun sendScopedBroadcast(broadcastId: String): RootPortResult {
                broadcasts += broadcastId
                return RootPortResult(true, 0)
            }
        }

        val res = XiaoAiCourseImporter.importSchedule(
            schedule = sampleSchedule(),
            targetExistingTable = true,
            storagePort = storage,
            broadcastPort = broadcast
        )

        assertTrue(res.success)
        assertTrue(res.broadcastSent)
        assertEquals(1, res.courseCount)
        assertTrue(deleted.isEmpty())
        assertEquals(
            listOf(
                XiaoAiFeatureManifest.SLOT_INJECTED_COURSE,
                XiaoAiFeatureManifest.SLOT_PENDING_CLOUD_IMPORT
            ),
            written.map { it.first }
        )
        assertTrue(written[1].second.contains("\"targetExistingTable\":true"))
        assertEquals(
            listOf(
                XiaoAiFeatureManifest.BROADCAST_UPDATE_COURSE_DATA,
                XiaoAiFeatureManifest.BROADCAST_TIMETABLE_REFRESH,
                XiaoAiFeatureManifest.BROADCAST_WIDGET_CONFIG_CHANGED
            ),
            broadcasts
        )
    }

    @Test
    fun importScheduleRollsBackInjectedSlotWhenPendingWriteFails() = runTest {
        val deleted = mutableListOf<String>()
        val broadcasts = mutableListOf<String>()

        val storage = object : ScopedStoragePort {
            override suspend fun writeScopedFile(slotId: String, content: String): RootPortResult {
                return if (slotId == XiaoAiFeatureManifest.SLOT_PENDING_CLOUD_IMPORT) {
                    RootPortResult(false, 1, stderr = listOf("disk full"))
                } else {
                    RootPortResult(true, 0)
                }
            }
            override suspend fun readScopedFile(slotId: String) = RootPortResult(false, -1)
            override suspend fun deleteScopedFile(slotId: String): RootPortResult {
                deleted += slotId
                return RootPortResult(true, 0)
            }
        }
        val broadcast = object : ScopedBroadcastPort {
            override suspend fun sendScopedBroadcast(broadcastId: String): RootPortResult {
                broadcasts += broadcastId
                return RootPortResult(true, 0)
            }
        }

        val res = XiaoAiCourseImporter.importSchedule(
            schedule = sampleSchedule(),
            storagePort = storage,
            broadcastPort = broadcast
        )

        assertFalse(res.success)
        assertFalse(res.broadcastSent)
        assertEquals(listOf(XiaoAiFeatureManifest.SLOT_INJECTED_COURSE), deleted)
        assertTrue(broadcasts.isEmpty())
    }
}
