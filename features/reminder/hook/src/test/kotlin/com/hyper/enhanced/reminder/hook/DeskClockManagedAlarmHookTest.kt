package com.hyper.enhanced.reminder.hook

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HookGuardPolicy
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeskClockManagedAlarmHookTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        SafeHookGuard.resetAll()
    }

    private data class FakeBean(
        val id: Int,
        val type: Int,
        val managed: Boolean = false
    )

    @Test
    fun filterManagedAlarmItems_hidesManagedAndOrphanedNormalTitle() {
        val raw = listOf(
            FakeBean(id = -1, type = 1),
            FakeBean(id = 100, type = 2),
            FakeBean(id = -2, type = 1),
            FakeBean(id = 4, type = 3, managed = true),
            FakeBean(id = 5, type = 3, managed = true)
        )

        val filtered = DeskClockManagedAlarmHook.filterManagedAlarmItems(
            items = raw,
            typeOf = { it.type },
            idOf = { it.id },
            isManaged = { it.managed }
        )

        assertEquals(
            listOf(FakeBean(id = -1, type = 1), FakeBean(id = 100, type = 2)),
            filtered
        )
    }

    @Test
    fun filterManagedAlarmItems_keepsNormalTitleWhenRegularAlarmsExist() {
        val raw = listOf(
            FakeBean(id = -1, type = 1),
            FakeBean(id = 100, type = 2),
            FakeBean(id = -2, type = 1),
            FakeBean(id = 10, type = 3, managed = false),
            FakeBean(id = 5, type = 3, managed = true),
            FakeBean(id = 11, type = 3, managed = false)
        )

        val filtered = DeskClockManagedAlarmHook.filterManagedAlarmItems(
            items = raw,
            typeOf = { it.type },
            idOf = { it.id },
            isManaged = { it.managed }
        )

        assertEquals(
            listOf(
                FakeBean(id = -1, type = 1),
                FakeBean(id = 100, type = 2),
                FakeBean(id = -2, type = 1),
                FakeBean(id = 10, type = 3, managed = false),
                FakeBean(id = 11, type = 3, managed = false)
            ),
            filtered
        )
    }

    @Test
    fun formatManagedBannerState_sortsMorningFirstAndMatchesHomeBadgeSemantics() {
        val noonDisabled = ManagedAlarmSummaryItem(
            id = 4,
            externalId = DeskClockManagedAlarmHook.EXTERNAL_ID_NOON,
            hour = 14,
            minutes = 5,
            enabled = false,
            label = "午休起床"
        )
        val morningDisabled = ManagedAlarmSummaryItem(
            id = 5,
            externalId = DeskClockManagedAlarmHook.EXTERNAL_ID_MORNING,
            hour = 7,
            minutes = 20,
            enabled = false,
            label = "早课起床"
        )

        val allOff = DeskClockManagedAlarmHook.formatManagedBannerState(
            listOf(noonDisabled, morningDisabled)
        )
        assertEquals("0/2", allOff.badgeText)
        assertEquals(ManagedBannerBadgeKind.ALL_DISABLED, allOff.badgeKind)
        assertEquals("早课 07:20 · 午休 14:05", allOff.summaryText)

        val partial = DeskClockManagedAlarmHook.formatManagedBannerState(
            listOf(noonDisabled, morningDisabled.copy(enabled = true))
        )
        assertEquals("1/2", partial.badgeText)
        assertEquals(ManagedBannerBadgeKind.PARTIAL, partial.badgeKind)
        assertEquals("早课 07:20 · 午休 14:05", partial.summaryText)

        val allOn = DeskClockManagedAlarmHook.formatManagedBannerState(
            listOf(noonDisabled.copy(enabled = true), morningDisabled.copy(enabled = true))
        )
        assertEquals("2/2", allOn.badgeText)
        assertEquals(ManagedBannerBadgeKind.ALL_ENABLED, allOn.badgeKind)
        assertEquals("早课 07:20 · 午休 14:05", allOn.summaryText)
    }

    @Test
    fun formatManagedBannerState_emptyReturnsBlank() {
        val empty = DeskClockManagedAlarmHook.formatManagedBannerState(emptyList())
        assertEquals("", empty.badgeText)
        assertEquals(ManagedBannerBadgeKind.ALL_DISABLED, empty.badgeKind)
        assertEquals("", empty.summaryText)
    }

    @Test
    fun refreshThrottleAndDiffDetectionPreventRedundantMainThreadWork() {
        assertFalse(DeskClockManagedAlarmHook.shouldSkipThrottledRefresh(0L, 1_000L, 1_500L, false))
        assertTrue(DeskClockManagedAlarmHook.shouldSkipThrottledRefresh(1_000L, 2_000L, 1_500L, false))
        assertFalse(DeskClockManagedAlarmHook.shouldSkipThrottledRefresh(1_000L, 2_500L, 1_500L, false))
        assertFalse(DeskClockManagedAlarmHook.shouldSkipThrottledRefresh(1_000L, 1_100L, 1_500L, true))

        assertFalse(
            DeskClockManagedAlarmHook.hasManagedIdsChanged(
                mapOf(1 to 910401, 2 to 910402),
                mapOf(2 to 910402, 1 to 910401)
            )
        )
        assertTrue(
            DeskClockManagedAlarmHook.hasManagedIdsChanged(
                mapOf(1 to 910401),
                mapOf(1 to 910401, 2 to 910402)
            )
        )
    }

    @Test
    fun reentrancyGuardFailsOpenAndRecoversAfterException() {
        var reentrantHit = false
        val out = DeskClockManagedAlarmHook.runWithReentrancyGuard(fallback = { "outer-fallback" }) {
            val inner = DeskClockManagedAlarmHook.runWithReentrancyGuard(fallback = {
                reentrantHit = true
                "inner-fallback"
            }) {
                "inner-executed"
            }
            assertEquals("inner-fallback", inner)
            "outer-executed"
        }
        assertEquals("outer-executed", out)
        assertTrue(reentrantHit)

        // Ensure guard clears on exception so next call executes normally
        try {
            DeskClockManagedAlarmHook.runWithReentrancyGuard(fallback = { Unit }) {
                throw IllegalStateException("simulated")
            }
        } catch (_: IllegalStateException) {
            // Expected in test
        }
        val afterCrash = DeskClockManagedAlarmHook.runWithReentrancyGuard(fallback = { "fallback" }) {
            "recovered"
        }
        assertEquals("recovered", afterCrash)
    }

    @Test
    fun deskClockPrefItemsRespectThreeLayerGate() {
        val allEnabled = JSONObject(
            """{"globalEnabled":true,"deskClockMasterEnabled":true,"deskClockInjectAlarmControl":true}"""
        )
        assertEquals(1, DeskClockHookPlugin.buildDeskClockPrefItems(allEnabled).size)

        val globalOff = JSONObject(
            """{"globalEnabled":false,"deskClockMasterEnabled":true,"deskClockInjectAlarmControl":true}"""
        )
        assertTrue(DeskClockHookPlugin.buildDeskClockPrefItems(globalOff).isEmpty())

        val masterOff = JSONObject(
            """{"globalEnabled":true,"deskClockMasterEnabled":false,"deskClockInjectAlarmControl":true}"""
        )
        assertTrue(DeskClockHookPlugin.buildDeskClockPrefItems(masterOff).isEmpty())
    }

    @Test
    fun safeHookGuardCircuitBreaksDeskClockUnitAndReportsAsync() {
        val statusFile = File(tempFolder.root, "hyper_enhanced_status_${DeskClockHookPlugin.UNIT_ID}.json")
        val writer = HostStatusWriter(
            ceStatusPathProvider = { _, _ -> statusFile.path },
            debounceWindowMs = 5L,
            asyncEnabled = true
        )
        SafeHookGuard.configureUnit(
            DeskClockHookPlugin.UNIT_ID,
            HookGuardPolicy(maxConsecutiveFailures = 2)
        )
        SafeHookGuard.bindUnitStatus(
            unitId = DeskClockHookPlugin.UNIT_ID,
            packageName = DeskClockHookPlugin.PKG_DESKCLOCK,
            statusWriter = writer,
            degradedState = HookHealthState.PARTIAL
        )

        repeat(2) {
            val res = SafeHookGuard.guardCall(
                unitId = DeskClockHookPlugin.UNIT_ID,
                actionName = "DeskClock.initData",
                bypass = { "fail-open" }
            ) {
                throw RuntimeException("deskclock reflection mismatch")
            }
            assertEquals("fail-open", res)
        }

        assertTrue(SafeHookGuard.isCircuitBroken(DeskClockHookPlugin.UNIT_ID))
        assertTrue(writer.flush(2_000L))
        assertTrue(statusFile.isFile)
        val json = JSONObject(statusFile.readText(Charsets.UTF_8))
        assertTrue(json.getBoolean("circuitBroken"))
        assertEquals(DeskClockHookPlugin.UNIT_ID, json.getString("unitId"))
    }
}
