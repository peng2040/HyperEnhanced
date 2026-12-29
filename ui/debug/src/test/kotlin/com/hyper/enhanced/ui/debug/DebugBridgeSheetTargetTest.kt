package com.hyper.enhanced.ui.debug

import org.junit.Assert.assertEquals
import org.junit.Test

class DebugBridgeSheetTargetTest {

    @Test
    fun exposesAllFiveBridgeSheetTargets() {
        assertEquals(
            setOf(
                DebugBridgeSheetTarget.ICS_IMPORT,
                DebugBridgeSheetTarget.CALENDAR_PRESETS,
                DebugBridgeSheetTarget.CALENDAR_EXPORT,
                DebugBridgeSheetTarget.XIAOAI_IMPORT,
                DebugBridgeSheetTarget.CLASS_ALARM_CONTROL
            ),
            DebugBridgeSheetTarget.entries.toSet()
        )
    }
}
