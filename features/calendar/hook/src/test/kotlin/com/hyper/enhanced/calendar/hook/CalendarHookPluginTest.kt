package com.hyper.enhanced.calendar.hook

import com.hyper.enhanced.contract.BridgeRoute
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarHookPluginTest {

    @Test
    fun defaultsIncludeAllThreeBridgeItems() {
        val items = CalendarHookPlugin.buildCalendarPrefItems(JSONObject())
        assertEquals(
            listOf(
                BridgeRoute.MODE_CALENDAR_IMPORT,
                BridgeRoute.MODE_CALENDAR_PRESETS,
                BridgeRoute.MODE_CALENDAR_EXPORT
            ),
            items.map { it.bridgeMode }
        )
    }

    @Test
    fun threeLayerGateDisablesItemsCleanly() {
        val globalOff = JSONObject("""{"globalEnabled":false}""")
        assertTrue(CalendarHookPlugin.buildCalendarPrefItems(globalOff).isEmpty())

        val masterOff = JSONObject("""{"globalEnabled":true,"calendarMasterEnabled":false}""")
        assertTrue(CalendarHookPlugin.buildCalendarPrefItems(masterOff).isEmpty())

        val partial = JSONObject(
            """{"globalEnabled":true,"calendarMasterEnabled":true,"calendarInjectIcsImport":false,"calendarInjectPresets":true,"calendarInjectExport":false}"""
        )
        val items = CalendarHookPlugin.buildCalendarPrefItems(partial)
        assertEquals(listOf(BridgeRoute.MODE_CALENDAR_PRESETS), items.map { it.bridgeMode })
    }
}
