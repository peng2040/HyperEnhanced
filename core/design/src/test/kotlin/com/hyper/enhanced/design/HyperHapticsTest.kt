package com.hyper.enhanced.design

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.hyper.enhanced.design.motion.HyperHaptics
import com.hyper.enhanced.design.motion.HyperHapticsGuard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HyperHapticsTest {

    private var fakeNowMs = 1_000L
    private lateinit var originalClock: () -> Long

    @Before
    fun setUp() {
        originalClock = HyperHapticsGuard.clockMs
        fakeNowMs = 1_000L
        HyperHapticsGuard.clockMs = { fakeNowMs }
        HyperHapticsGuard.reset()
    }

    @After
    fun tearDown() {
        HyperHapticsGuard.clockMs = originalClock
        HyperHapticsGuard.reset()
    }

    @Test
    fun suppressesDuplicateCallsWithinDebounceWindow() {
        val calls = mutableListOf<HapticFeedbackType>()
        val fake = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                calls.add(hapticFeedbackType)
            }
        }
        val haptics = HyperHaptics(fake)

        haptics.tap()
        fakeNowMs += 20L
        haptics.confirm()
        fakeNowMs += 29L
        haptics.reject()

        assertEquals(listOf(HapticFeedbackType.ContextClick), calls)

        fakeNowMs += 2L
        haptics.tick()
        assertEquals(
            listOf(HapticFeedbackType.ContextClick, HapticFeedbackType.SegmentFrequentTick),
            calls
        )
    }

    @Test
    fun suppressesCrossInstanceDuplicateCallsWithinDebounceWindow() {
        val calls = mutableListOf<HapticFeedbackType>()
        val fake = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                calls.add(hapticFeedbackType)
            }
        }
        val parentHaptics = HyperHaptics(fake)
        val childHaptics = HyperHaptics(fake)

        childHaptics.tap()
        fakeNowMs += 10L
        parentHaptics.tap()

        assertEquals(1, calls.size)

        fakeNowMs += HyperHapticsGuard.DEFAULT_WINDOW_MS
        parentHaptics.confirm()
        assertEquals(2, calls.size)
        assertEquals(HapticFeedbackType.Confirm, calls[1])
    }
}
