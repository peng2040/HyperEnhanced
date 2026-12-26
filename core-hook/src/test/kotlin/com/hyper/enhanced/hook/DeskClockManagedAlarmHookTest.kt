package com.hyper.enhanced.hook

import org.junit.Assert.assertEquals
import org.junit.Test

class DeskClockManagedAlarmHookTest {

    private data class FakeBean(
        val id: Int,
        val type: Int,
        val managed: Boolean = false
    )

    @Test
    fun partitionAlarmItems_collapsedHidesManagedAndOrphanedNormalTitle() {
        val raw = listOf(
            FakeBean(id = -1, type = 1),
            FakeBean(id = 100, type = 2),
            FakeBean(id = -2, type = 1),
            FakeBean(id = 4, type = 3, managed = true),
            FakeBean(id = 5, type = 3, managed = true)
        )

        val collapsed = DeskClockManagedAlarmHook.partitionAlarmItems(
            items = raw,
            expanded = false,
            typeOf = { it.type },
            idOf = { it.id },
            isManaged = { it.managed }
        )

        assertEquals(
            listOf(FakeBean(id = -1, type = 1), FakeBean(id = 100, type = 2)),
            collapsed
        )
    }

    @Test
    fun partitionAlarmItems_collapsedKeepsNormalTitleWhenRegularAlarmsExist() {
        val raw = listOf(
            FakeBean(id = -1, type = 1),
            FakeBean(id = 100, type = 2),
            FakeBean(id = -2, type = 1),
            FakeBean(id = 10, type = 3, managed = false),
            FakeBean(id = 5, type = 3, managed = true),
            FakeBean(id = 11, type = 3, managed = false)
        )

        val collapsed = DeskClockManagedAlarmHook.partitionAlarmItems(
            items = raw,
            expanded = false,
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
            collapsed
        )
    }

    @Test
    fun partitionAlarmItems_expandedPlacesManagedAtTopOfNormalAlarms() {
        val raw = listOf(
            FakeBean(id = -1, type = 1),
            FakeBean(id = 100, type = 2),
            FakeBean(id = -2, type = 1),
            FakeBean(id = 10, type = 3, managed = false),
            FakeBean(id = 5, type = 3, managed = true),
            FakeBean(id = 11, type = 3, managed = false),
            FakeBean(id = 4, type = 3, managed = true)
        )

        val expanded = DeskClockManagedAlarmHook.partitionAlarmItems(
            items = raw,
            expanded = true,
            typeOf = { it.type },
            idOf = { it.id },
            isManaged = { it.managed }
        )

        assertEquals(
            listOf(
                FakeBean(id = -1, type = 1),
                FakeBean(id = 100, type = 2),
                FakeBean(id = -2, type = 1),
                FakeBean(id = 5, type = 3, managed = true),
                FakeBean(id = 4, type = 3, managed = true),
                FakeBean(id = 10, type = 3, managed = false),
                FakeBean(id = 11, type = 3, managed = false)
            ),
            expanded
        )
    }

    @Test
    fun formatManagedBannerSummary_sortsMorningFirstAndReflectsEnabledState() {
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

        val (allOffBadge, allOffSummary) = DeskClockManagedAlarmHook.formatManagedBannerSummary(
            listOf(noonDisabled, morningDisabled),
            expanded = false
        )
        assertEquals("2 个未开启", allOffBadge)
        assertEquals("早课 07:20 · 午休 14:05 · 当前未开启", allOffSummary)

        val (mixedBadge, mixedSummary) = DeskClockManagedAlarmHook.formatManagedBannerSummary(
            listOf(noonDisabled, morningDisabled.copy(enabled = true)),
            expanded = true
        )
        assertEquals("1/2 已开启", mixedBadge)
        assertEquals("早课 07:20(已开) · 午休 14:05(未开)", mixedSummary)

        val (allOnBadge, allOnSummary) = DeskClockManagedAlarmHook.formatManagedBannerSummary(
            listOf(noonDisabled.copy(enabled = true), morningDisabled.copy(enabled = true)),
            expanded = false
        )
        assertEquals("2/2 已开启", allOnBadge)
        assertEquals("早课 07:20 · 午休 14:05", allOnSummary)
    }

    @Test
    fun formatManagedBannerSummary_emptyReturnsBlank() {
        assertEquals("" to "", DeskClockManagedAlarmHook.formatManagedBannerSummary(emptyList(), false))
    }
}
