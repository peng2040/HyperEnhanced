package com.hyper.enhanced.reminder.hook

import org.junit.Assert.assertEquals
import org.junit.Test

class DeskClockManagedAlarmHookTest {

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
}
