package com.hyper.enhanced.systemuiicons

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.BatteryStyle
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.JsonKeys
import dev.lackluster.mihelper.hook.rules.systemui.mobile.CellularIconState
import dev.lackluster.mihelper.hook.rules.systemui.mobile.SignalLevel
import dev.lackluster.mihelper.hook.rules.systemui.mobile.SimConnectionInfo
import dev.lackluster.mihelper.hook.rules.systemui.mobile.StackedMobileIconHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.BatteryIndicatorHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.CellularIconHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.IconManagerHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.LeftContainerHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.NetworkSpeedHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.StatusBarIconTintHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.WifiIconHook
import dev.lackluster.mihelper.hook.rules.systemui.svg.BuiltinSvgAssets
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgParser
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemUiIconsConfigAndLogicTest {

    @Test
    fun fromJson_emptyOrNull_returnsInactiveFailSafeDefaults() {
        val fromNull = SystemUiIconsConfig.fromJson(null)
        assertTrue(fromNull.globalEnabled)
        assertTrue(fromNull.systemUiMasterEnabled)
        assertFalse(fromNull.isAnyEffective)
        assertFalse(fromNull.isIconManagerActive)
        assertFalse(fromNull.isIgnoreSysSettingsActive)
        assertFalse(fromNull.isCompoundIconActive)
        assertFalse(fromNull.isLeftContainerActive)
        assertFalse(fromNull.isBatteryStyleActive)
        assertFalse(fromNull.isBatteryDetailActive)
        assertFalse(fromNull.isHideCellularActive)
        assertFalse(fromNull.isCellularDetailActive)
        assertFalse(fromNull.isWifiDetailActive)
        assertFalse(fromNull.isStackedMobileActive)
        assertFalse(fromNull.isCustomWifiActive)

        val fromEmpty = SystemUiIconsConfig.fromJson(JSONObject())
        assertFalse(fromEmpty.isAnyEffective)
    }

    @Test
    fun threeLayerGate_blocksAllSubHooksWhenGlobalOrMasterDisabled() {
        val json = JSONObject().apply {
            put(JsonKeys.GLOBAL_ENABLED, true)
            put(JsonKeys.SYSTEMUI_MASTER_ENABLED, true)
            put(JsonKeys.IGNORE_SYS_SETTINGS, true)
            put(JsonKeys.SLOT_ALARM_CLOCK, 4)
            put(JsonKeys.COMPOUND_ICON_MODE, 1)
            put(JsonKeys.LEFT_CONTAINER_MODE, 2)
            put(JsonKeys.BATTERY_STYLE_BAR, BatteryStyle.LINE)
            put(JsonKeys.BATTERY_HIDE_CHARGE_OUT, true)
            put(JsonKeys.HIDE_CELLULAR_VOLTE, true)
            put(JsonKeys.HIDE_WIFI_UNAVAILABLE, true)
            put(JsonKeys.STACKED_MOBILE_ENABLED, true)
            put(JsonKeys.CUSTOM_WIFI_ENABLED, true)
        }
        val active = SystemUiIconsConfig.fromJson(json)
        assertTrue(active.isAnyEffective)
        assertTrue(active.isIgnoreSysSettingsActive)
        assertTrue(active.isIconManagerActive)
        assertTrue(active.isCompoundIconActive)
        assertTrue(active.isLeftContainerActive)
        assertTrue(active.isBatteryStyleActive)
        assertTrue(active.isBatteryDetailActive)
        assertTrue(active.isHideCellularActive)
        assertTrue(active.isCellularDetailActive)
        assertTrue(active.isWifiDetailActive)
        assertTrue(active.isHideUnavailableWifiActive)
        assertTrue(active.isStackedMobileActive)
        assertTrue(active.isCustomWifiActive)

        val globalOff = SystemUiIconsConfig.fromJson(JSONObject(json.toString()).put(JsonKeys.GLOBAL_ENABLED, false))
        assertFalse(globalOff.isGateOpen)
        assertFalse(globalOff.isAnyEffective)
        assertFalse(globalOff.isStackedMobileActive)
        assertFalse(globalOff.isIconManagerActive)
        assertFalse(globalOff.isBatteryStyleActive)

        val masterOff = SystemUiIconsConfig.fromJson(JSONObject(json.toString()).put(JsonKeys.SYSTEMUI_MASTER_ENABLED, false))
        assertFalse(masterOff.isGateOpen)
        assertFalse(masterOff.isAnyEffective)
        assertFalse(masterOff.isCustomWifiActive)
        assertFalse(masterOff.isLeftContainerActive)
    }

    @Test
    fun fromJson_clampsNumericRangesSafely() {
        val json = JSONObject().apply {
            put(JsonKeys.SLOT_ALARM_CLOCK, 99)
            put(JsonKeys.PRIVACY_PROMPT_MODE, -5)
            put(JsonKeys.BATTERY_STYLE_BAR, 42)
            put(JsonKeys.STACKED_SCALE, 5.0)
            put(JsonKeys.SINGLE_SIGNAL_WIDTH_DP, 999.0)
            put(JsonKeys.STACKED_ALPHA_FG, 2.0)
            put(JsonKeys.STACKED_ALPHA_BG, -1.0)
            put(JsonKeys.CUSTOM_WIFI_WIDTH_DP, 500.0)
            put(JsonKeys.ICON_POSITION_CUSTOM, JSONArray(listOf("1:wifi", "0:mobile")))
        }
        val cfg = SystemUiIconsConfig.fromJson(json)
        assertEquals(4, cfg.slotAlarmClock)
        assertEquals(0, cfg.privacyPromptMode)
        assertEquals(6, cfg.batteryStyleBar)
        assertEquals(1.5f, cfg.stackedScale, 0.001f)
        assertEquals(SystemUiIconsConstants.MAX_SIGNAL_WIDTH_DP, cfg.singleSignalWidthDp, 0.001f)
        assertEquals(1.0f, cfg.stackedAlphaFg, 0.001f)
        assertEquals(0.0f, cfg.stackedAlphaBg, 0.001f)
        assertEquals(SystemUiIconsConstants.MAX_SIGNAL_WIDTH_DP, cfg.customWifiWidthDp, 0.001f)
        assertEquals(listOf("1:wifi", "0:mobile"), cfg.iconPositionCustom)
    }

    @Test
    fun iconManager_computeBlockListsAndOrder_respectsSlotVisibilityAndLeftContainer() {
        val cfg = SystemUiIconsConfig(
            slotAlarmClock = 4, // hidden everywhere
            slotVpn = 2, // status bar only
            slotNfc = 3, // control center only
            slotBluetooth = 1, // force show everywhere
            leftContainerMode = 1,
            leftLocation = true,
            leftHotspot = true,
            leftExtBlockList = "custom_slot_a",
            iconPositionMode = 1 // swap wifi & mobile
        )
        val (sbBlock, ccBlock) = IconManagerHook.computeBlockLists(
            cfg,
            oriStatusBar = listOf("bluetooth", "vpn"),
            oriControlCenter = listOf("bluetooth", "nfc")
        )
        assertTrue(IconSlots.ALARM_CLOCK in sbBlock)
        assertTrue(IconSlots.ALARM_CLOCK in ccBlock)
        assertFalse("vpn" in sbBlock)
        assertTrue("vpn" in ccBlock)
        assertTrue("nfc" in sbBlock)
        assertFalse("nfc" in ccBlock)
        assertFalse("bluetooth" in sbBlock)
        assertFalse("bluetooth" in ccBlock)
        assertTrue(IconSlots.LOCATION in sbBlock)
        assertTrue(IconSlots.HOTSPOT in sbBlock)

        val allSlots = IconManagerHook.computeAllSlots(cfg, sbBlock)
        assertTrue(allSlots.indexOf(IconSlots.WIFI) < allSlots.indexOf(IconSlots.MOBILE))
        assertTrue(IconSlots.CUSTOM_WIFI_SIGNAL in allSlots)
        assertTrue(IconSlots.STACKED_MOBILE_ICON in allSlots)
        assertTrue(IconSlots.COMPOUND_ICON_REAL_LOCATION in allSlots)
        assertFalse(IconSlots.COMPOUND_ICON_STUB in allSlots)

        val leftBlock = LeftContainerHook.computeLeftBlockList(cfg)
        assertFalse(IconSlots.LOCATION in leftBlock)
        assertFalse(IconSlots.HOTSPOT in leftBlock)
        assertTrue("custom_slot_a" in leftBlock)
    }

    @Test
    fun compoundPriority_fallsBackToDefaultWhenInvalid() {
        val invalid = SystemUiIconsConfig(compoundIconPriority = "location,zen")
        assertEquals(
            listOf(
                IconSlots.COMPOUND_ICON_REAL_LOCATION,
                IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK,
                IconSlots.COMPOUND_ICON_REAL_ZEN,
                IconSlots.COMPOUND_ICON_REAL_VIBRATE,
                IconSlots.COMPOUND_ICON_REAL_MUTE
            ),
            invalid.resolveCompoundPriority()
        )
        val custom = SystemUiIconsConfig(compoundIconPriority = "volume,zen,location,alarm_clock")
        assertEquals(
            listOf(
                IconSlots.COMPOUND_ICON_REAL_VIBRATE,
                IconSlots.COMPOUND_ICON_REAL_MUTE,
                IconSlots.COMPOUND_ICON_REAL_ZEN,
                IconSlots.COMPOUND_ICON_REAL_LOCATION,
                IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK
            ),
            custom.resolveCompoundPriority()
        )
    }

    @Test
    fun batteryAndCellularAndWifiHelpers_matchUpstreamSemantics() {
        assertEquals(BatteryStyle.REAL_LINE, BatteryIndicatorHook.mapToRealStyle(BatteryStyle.LINE, allowLine = true))
        assertEquals(BatteryStyle.REAL_ICON_ONLY, BatteryIndicatorHook.mapToRealStyle(BatteryStyle.LINE, allowLine = false))
        assertEquals(BatteryStyle.REAL_TEXT_IN, BatteryIndicatorHook.mapToRealStyle(BatteryStyle.TEXT_ONLY, allowLine = true))

        val stackedOn = SystemUiIconsConfig(stackedMobileEnabled = true)
        assertFalse(CellularIconHook.shouldShowSim(stackedOn, true, 1, 1, 0))
        val hideSim2 = SystemUiIconsConfig(hideSimTwo = true)
        assertTrue(CellularIconHook.shouldShowSim(hideSim2, true, 1, 1, 0))
        assertFalse(CellularIconHook.shouldShowSim(hideSim2, true, 1, 2, 1))
        val hideAuto = SystemUiIconsConfig(hideSimAuto = true)
        assertTrue(CellularIconHook.shouldShowSim(hideAuto, true, 1, 1, 0))
        assertFalse(CellularIconHook.shouldShowSim(hideAuto, true, 1, 2, 1))

        assertEquals(0, WifiIconHook.mapWifiStandard(1, intArrayOf(4, 5, 6, 7, 8), 6))
        assertEquals(6, WifiIconHook.mapWifiStandard(2, intArrayOf(4, 5, 6, 7, 8), 6))
        assertEquals(0, WifiIconHook.mapWifiStandard(2, intArrayOf(4, 5, 6, 7, 8), 3))
        assertEquals(7, WifiIconHook.mapWifiStandard(3, intArrayOf(4, 5, 7, 7, 8), 6))
    }

    @Test
    fun stackedMobileStateComputation_handlesDualSimAndStandaloneType() {
        val cfg = SystemUiIconsConfig(
            stackedMobileEnabled = true,
            stackedSmallTypeShowOnStacked = true,
            stackedSmallTypeShowRoaming = true,
            stackedLargeTypeHideWifi = true,
            singleMobileSim1Slot = 1
        )
        val sim1 = SimConnectionInfo(subId = 1, signalLevel = SignalLevel(3), networkType = "5G", isRoaming = true, isDataConnected = true)
        val sim2 = SimConnectionInfo(subId = 2, signalLevel = SignalLevel(2), networkType = "4G", isDataConnected = false)

        val states = StackedMobileIconHook.computeStates(cfg, airplane = false, defaultDataSubId = 1, wifiAvailable = false, sim1 = sim1, sim2 = sim2)
        assertEquals(CellularIconState.StackedSignal(3, 2, "R5G"), states[0])
        assertEquals(CellularIconState.StandaloneNetType("5G"), states[1])
        assertEquals(CellularIconState.SingleSignal(1, 3, ""), states[2])
        assertEquals(CellularIconState.None, states[3])

        val hiddenOnWifi = StackedMobileIconHook.computeStates(cfg, airplane = false, defaultDataSubId = 1, wifiAvailable = true, sim1 = sim1, sim2 = sim2)
        assertEquals(CellularIconState.None, hiddenOnWifi[1])

        val airplane = StackedMobileIconHook.computeStates(cfg, airplane = true, defaultDataSubId = 1, wifiAvailable = false, sim1 = sim1, sim2 = sim2)
        assertTrue(airplane.all { it == CellularIconState.None })
    }

    @Test
    fun builtinSvgAssets_allValidateAndParseWithoutAndroidDependencies() {
        listOf(
            BuiltinSvgAssets.SIGNAL_HYPER_OS_3_SINGLE,
            BuiltinSvgAssets.SIGNAL_IOS_26_SINGLE,
            BuiltinSvgAssets.SIGNAL_IOS_27_SINGLE,
        ).forEach { svg ->
            assertTrue(SimpleSvgParser.validateSingleSignalSvg(svg))
            val doc = SimpleSvgParser.parse(svg)
            assertNotNull(doc)
            assertTrue(doc!!.paths.size >= 4)
            doc.paths.forEach { assertTrue(SimpleSvgParser.parsePathData(it.pathData).isNotEmpty()) }
        }
        listOf(
            BuiltinSvgAssets.SIGNAL_HYPER_OS_3_STACKED,
            BuiltinSvgAssets.SIGNAL_IOS_26_STACKED,
            BuiltinSvgAssets.SIGNAL_IOS_27_STACKED,
        ).forEach { svg ->
            assertTrue(SimpleSvgParser.validateStackedSignalSvg(svg))
            val doc = SimpleSvgParser.parse(svg)
            assertNotNull(doc)
            assertTrue(doc!!.paths.size >= 8)
            doc.paths.forEach { assertTrue(SimpleSvgParser.parsePathData(it.pathData).isNotEmpty()) }
        }
        assertNotNull(SimpleSvgParser.extractTypeContainerCenterPercent(BuiltinSvgAssets.SIGNAL_HYPER_OS_3_SINGLE))
        assertNotNull(SimpleSvgParser.extractTypeContainerCenterPercent(BuiltinSvgAssets.SIGNAL_HYPER_OS_3_STACKED))

        assertEquals(3, SimpleSvgParser.parseWifiSignalSegmentCount(BuiltinSvgAssets.WIFI_HYPER_OS_3))
        assertEquals(4, SimpleSvgParser.parseWifiSignalSegmentCount(BuiltinSvgAssets.WIFI_HYPER_OS_2))
        assertEquals(3, SimpleSvgParser.parseWifiSignalSegmentCount(BuiltinSvgAssets.WIFI_IOS_26))
        assertEquals(3, SimpleSvgParser.parseWifiSignalSegmentCount(BuiltinSvgAssets.WIFI_IOS_27))
        assertEquals(0, SimpleSvgParser.remapWifiSignalLevel(0, 3))
        assertEquals(3, SimpleSvgParser.remapWifiSignalLevel(4, 3))
        assertEquals(2, SimpleSvgParser.remapWifiSignalLevel(2, 4))
    }

    @Test
    fun resolveHealthState_reportsOkPartialAndFailedAccurately() {
        assertEquals(HookHealthState.OK, SystemUiIconsHookCoordinator.resolveHealthState(0, 0))
        assertEquals(HookHealthState.OK, SystemUiIconsHookCoordinator.resolveHealthState(3, 3))
        assertEquals(HookHealthState.PARTIAL, SystemUiIconsHookCoordinator.resolveHealthState(3, 2))
        assertEquals(HookHealthState.FAILED, SystemUiIconsHookCoordinator.resolveHealthState(3, 0))
    }

    @Test
    fun statusBarIconTint_targetsOnlyCustomBitmapSlots() {
        assertTrue(StatusBarIconTintHook.shouldTintSlot(IconSlots.STACKED_MOBILE_ICON))
        assertTrue(StatusBarIconTintHook.shouldTintSlot(IconSlots.STACKED_MOBILE_TYPE))
        assertTrue(StatusBarIconTintHook.shouldTintSlot(IconSlots.SINGLE_MOBILE_SIM1))
        assertTrue(StatusBarIconTintHook.shouldTintSlot(IconSlots.SINGLE_MOBILE_SIM2))
        assertTrue(StatusBarIconTintHook.shouldTintSlot(IconSlots.CUSTOM_WIFI_SIGNAL))

        assertFalse(StatusBarIconTintHook.shouldTintSlot(IconSlots.WIFI))
        assertFalse(StatusBarIconTintHook.shouldTintSlot(IconSlots.MOBILE))
        assertFalse(StatusBarIconTintHook.shouldTintSlot(IconSlots.ALARM_CLOCK))
        assertFalse(StatusBarIconTintHook.shouldTintSlot(null))
    }

    @Test
    fun pluginMetadataAndStatusFile_areStrictlyIsolatedFromMediaVolume() {
        val plugin = SystemUiIconsHookPlugin()
        assertEquals("systemui-icons", plugin.pluginId)
        assertEquals(setOf("com.android.systemui"), plugin.targetPackages)
        assertFalse(plugin.handlesSystemServer)
        val statusFile = HookConfigKeys.statusFileName(SystemUiIconsHookPlugin.UNIT_ID)
        assertEquals("hyper_enhanced_status_systemui_icons.json", statusFile)
        assertFalse(statusFile == HookConfigKeys.statusFileName("media_volume_steps_systemui"))
    }

    @Test
    fun networkSpeedGateAndCustomSvgBounds_workCorrectly() {
        val defaultCfg = SystemUiIconsConfig.fromJson(JSONObject())
        assertFalse(defaultCfg.isNetworkSpeedActive)
        assertFalse(defaultCfg.isNetSpeedViewActive)
        assertFalse(defaultCfg.isNetSpeedSamplingActive)

        // Refresh = 4 matches native 4s interval -> should NOT activate sampling hook by itself.
        val nativeInterval = SystemUiIconsConfig.fromJson(
            JSONObject().put(JsonKeys.NET_SPEED_REFRESH_SECONDS, 4)
        )
        assertFalse(nativeInterval.isNetworkSpeedActive)

        // Refresh = 1s activates sampling only.
        val fastRefresh = SystemUiIconsConfig.fromJson(
            JSONObject().put(JsonKeys.NET_SPEED_REFRESH_SECONDS, 1)
        )
        assertTrue(fastRefresh.isNetworkSpeedActive)
        assertTrue(fastRefresh.isNetSpeedSamplingActive)
        assertFalse(fastRefresh.isNetSpeedViewActive)

        // Separate weight alone while mode == 0 should NOT activate hook.
        val idleSeparateWeight = SystemUiIconsConfig.fromJson(
            JSONObject().put(JsonKeys.NET_SPEED_CUSTOM_SEPARATE_WEIGHT, true)
        )
        assertFalse(idleSeparateWeight.isNetworkSpeedActive)

        // Separate mode + custom SVG bounded check + master gate off.
        val validSvg = "<svg viewBox=\"0 0 20 20\"><path id=\"wifi_1\" d=\"M0 0H1V1Z\"/></svg>"
        val oversizedSvg = "a".repeat(SystemUiIconsConstants.MAX_CUSTOM_SVG_LENGTH + 5)
        val json = JSONObject().apply {
            put(JsonKeys.GLOBAL_ENABLED, true)
            put(JsonKeys.SYSTEMUI_MASTER_ENABLED, true)
            put(JsonKeys.NET_SPEED_MODE, 2)
            put(JsonKeys.NET_SPEED_UNIT_MODE, 2)
            put(JsonKeys.NET_SPEED_SCALE, 2.0)
            put(JsonKeys.NET_SPEED_NUMBER_WEIGHT, 9999)
            put(JsonKeys.CUSTOM_WIFI_SVG_CUSTOM, validSvg)
            put(JsonKeys.STACKED_SVG_SINGLE_CUSTOM, oversizedSvg)
        }
        val active = SystemUiIconsConfig.fromJson(json)
        assertTrue(active.isNetworkSpeedActive)
        assertTrue(active.isNetSpeedSeparate)
        assertTrue(active.isNetSpeedViewActive)
        assertTrue(active.isNetSpeedSamplingActive)
        assertEquals(1.5f, active.netSpeedScale, 0.001f)
        assertEquals(1000, active.netSpeedNumberWeight)
        assertEquals(validSvg, active.customWifiSvgCustom)
        assertEquals("", active.stackedSvgSingleCustom)

        val masterOff = SystemUiIconsConfig.fromJson(
            JSONObject(json.toString()).put(JsonKeys.SYSTEMUI_MASTER_ENABLED, false)
        )
        assertFalse(masterOff.isNetworkSpeedActive)
        assertFalse(masterOff.isAnyEffective)
    }

    @Test
    fun networkSpeedFormatSpeed_coversAll5ModesAnd3UnitStyles() {
        // Mode 0/1: no arrow
        assertEquals("0.00K", NetworkSpeedHook.formatSpeed(0L, true, mode = 0, unitMode = 0))
        assertEquals("0.00KB", NetworkSpeedHook.formatSpeed(0L, true, mode = 1, unitMode = 1))
        assertEquals("0.00KB/s", NetworkSpeedHook.formatSpeed(0L, false, mode = 1, unitMode = 2))

        // Mode 2: arrows ↑ / ↓
        assertEquals("1.00K↑", NetworkSpeedHook.formatSpeed(1024L, true, mode = 2, unitMode = 0))
        assertEquals("12.0KB↓", NetworkSpeedHook.formatSpeed(12L * 1024L, false, mode = 2, unitMode = 1))
        assertEquals("123KB/s↑", NetworkSpeedHook.formatSpeed(123L * 1024L, true, mode = 2, unitMode = 2))

        // Mode 3: filled triangles ▲ / ▼ (and MB promotion above 999 KB/s)
        assertEquals("0.00K▲", NetworkSpeedHook.formatSpeed(0L, true, mode = 3, unitMode = 0))
        assertEquals("2.00MB/s▼", NetworkSpeedHook.formatSpeed(2L * 1024L * 1024L, false, mode = 3, unitMode = 2))

        // Mode 4: hollow triangles when 0, filled when > 0
        assertEquals("0.00K△", NetworkSpeedHook.formatSpeed(0L, true, mode = 4, unitMode = 0))
        assertEquals("0.00K▽", NetworkSpeedHook.formatSpeed(0L, false, mode = 4, unitMode = 0))
        assertEquals("1.00K▲", NetworkSpeedHook.formatSpeed(1024L, true, mode = 4, unitMode = 0))
        assertEquals("1.00K▼", NetworkSpeedHook.formatSpeed(1024L, false, mode = 4, unitMode = 0))
    }

    @Test
    fun parsePathData_malformedCommands_doNotThrow() {
        val malformed = listOf(
            "",
            "M10",
            "M10 20 L10 Z",
            "C1 2 3 4 5 Z",
            "S1 2 3 L 4 5",
            "Q1 2 Z",
            "T1 Z",
            "M10 20 L 30 40 L 50",
            "123 456"
        )
        for (d in malformed) {
            val commands = SimpleSvgParser.parsePathData(d)
            assertNotNull(commands)
        }
        val valid = SimpleSvgParser.parsePathData("M0 0 L10 0 L10 10 Z")
        assertEquals(4, valid.size)
    }
}
