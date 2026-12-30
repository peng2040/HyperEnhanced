/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2023-2025 HowieHChen, howie.dev@outlook.com
 */
package com.hyper.enhanced.systemuiicons

import com.hyper.enhanced.hookkit.ThreeLayerGate
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.BatteryStyle
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.JsonKeys
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.MAX_SIGNAL_WIDTH_DP
import org.json.JSONArray
import org.json.JSONObject

/**
 * Immutable configuration snapshot for SystemUI Icon Tuner & Customizer.
 *
 * Every sub-feature is strictly gated by:
 * `globalEnabled && systemUiMasterEnabled && <subFeatureActive>`.
 */
data class SystemUiIconsConfig(
    val globalEnabled: Boolean = true,
    val systemUiMasterEnabled: Boolean = true,

    // General & ignore system settings
    val ignoreSysSettings: Boolean = false,
    val privacyPromptMode: Int = 0, // 0=default, 1=dot, 2=hidden
    val iconPositionMode: Int = 0, // 0=default, 1=swap, 2=custom
    val iconPositionCustom: List<String> = emptyList(),
    val iconPositionAutoReorder: Boolean = false,

    // Individual slot visibility overrides (0=default, 1=show all, 2=status bar, 3=qs, 4=hidden)
    val slotNoSim: Int = 0,
    val slotAirplane: Int = 0,
    val slotWifi: Int = 0,
    val slotHotspot: Int = 0,
    val slotVpn: Int = 0,
    val slotNetSpeed: Int = 0,
    val slotBluetooth: Int = 0,
    val slotBluetoothBattery: Int = 0,
    val slotHandleBattery: Int = 0,
    val slotNfc: Int = 0,
    val slotHeadset: Int = 0,
    val slotLocation: Int = 0,
    val slotWirelessHeadset: Int = 0,
    val slotPhone: Int = 0,
    val slotPad: Int = 0,
    val slotPc: Int = 0,
    val slotSoundBoxGroup: Int = 0,
    val slotStereo: Int = 0,
    val slotSoundBoxScreen: Int = 0,
    val slotSoundBox: Int = 0,
    val slotTv: Int = 0,
    val slotGlasses: Int = 0,
    val slotCar: Int = 0,
    val slotCamera: Int = 0,
    val slotDistCompute: Int = 0,
    val slotAlarmClock: Int = 0,
    val slotZen: Int = 0,
    val slotVolume: Int = 0,
    val slotSecondSpace: Int = 0,

    // Compound icon
    val compoundIconMode: Int = 0,
    val compoundIconAlarm: Boolean = false,
    val compoundIconZen: Boolean = false,
    val compoundIconLocation: Boolean = false,
    val compoundIconVolume: Boolean = false,
    val compoundIconPriority: String = SystemUiIconsConstants.COMPOUND_ICON_PRIORITY_DEFAULT,

    // Left container
    val leftContainerMode: Int = 0, // 0=off, 1=status bar only, 2=status bar + lockscreen
    val leftExtBlockList: String = "",
    val leftCompoundIcon: Boolean = false,
    val leftLocation: Boolean = false,
    val leftAlarmClock: Boolean = false,
    val leftZen: Boolean = false,
    val leftVolume: Boolean = false,
    val leftHotspot: Boolean = false,
    val leftNetSpeed: Boolean = false,

    // Battery indicator & style
    val batteryStyleBar: Int = BatteryStyle.DEFAULT,
    val batteryStyleCc: Int = BatteryStyle.DEFAULT,
    val batteryHideChargeOut: Boolean = false,
    val batteryPercentMarkStyle: Int = BatteryStyle.PERCENT_MARK_DEFAULT,
    val batteryCustomPadding: Boolean = false,
    val batteryPaddingStartDp: Float = 0f,
    val batteryPaddingEndDp: Float = 0f,
    val batteryCustomPercentInSize: Boolean = false,
    val batteryPercentInSizeDp: Float = SystemUiIconsConstants.DEFAULT_BATTERY_PERCENT_IN_SIZE_DP,
    val batteryCustomPercentOutSize: Boolean = false,
    val batteryPercentOutSizeDp: Float = SystemUiIconsConstants.DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP,

    // Cellular icon details
    val hideSimAuto: Boolean = false,
    val hideSimOne: Boolean = false,
    val hideSimTwo: Boolean = false,
    val hideCellularActivity: Boolean = false,
    val hideCellularType: Boolean = false,
    val hideCellularVoWifi: Boolean = false,
    val hideCellularVolte: Boolean = false,
    val hideCellularVolteNoService: Boolean = false,
    val hideCellularSpeechHd: Boolean = false,
    val hideCellularRoamGlobal: Boolean = false,
    val hideCellularLargeRoam: Boolean = false,
    val hideCellularSmallRoam: Boolean = false,

    // Wi-Fi icon details
    val hideWifiActivity: Boolean = false,
    val wifiActivityRight: Boolean = false,
    val hideWifiUnavailable: Boolean = false,
    val wifiStandardMode: Int = 0, // 0=default, 1=hide, 2=only 4..8, 3=custom map
    val wifiStandardMap: String = SystemUiIconsConstants.WIFI_STANDARD_MAP_DEFAULT,
    val wifiCustomPadding: Boolean = false,
    val wifiPaddingStartDp: Float = 0f,
    val wifiPaddingEndDp: Float = 0f,

    // Stacked mobile icon customizer
    val stackedMobileEnabled: Boolean = false,
    val stackedMobileIconSlot: Int = 0,
    val stackedMobileTypeSlot: Int = 0,
    val singleMobileSim1Slot: Int = 0,
    val singleMobileSim2Slot: Int = 0,
    val stackedSvgSingleStyle: Int = 0,
    val stackedSvgStackedStyle: Int = 0,
    val stackedAlphaFg: Float = 1.0f,
    val stackedAlphaBg: Float = 0.4f,
    val stackedAlphaError: Float = 0.2f,
    val stackedScale: Float = 1.0f,
    val singleSignalWidthDp: Float = -1.0f,
    val stackedSignalWidthDp: Float = -1.0f,
    val stackedPaddingStartDp: Float = 0.0f,
    val stackedPaddingEndDp: Float = 0.0f,
    val stackedLargeTypeHideDisconnect: Boolean = false,
    val stackedLargeTypeHideWifi: Boolean = false,
    val stackedLargeTypeSizeDp: Float = SystemUiIconsConstants.DEFAULT_LARGE_TYPE_SIZE_DP,
    val stackedLargeTypeWidthDp: Float = -1.0f,
    val stackedLargeTypePaddingStartDp: Float = 2.0f,
    val stackedLargeTypePaddingEndDp: Float = 2.0f,
    val stackedLargeTypeVOffsetDp: Float = 0.0f,
    val stackedSmallTypeShowOnStacked: Boolean = false,
    val stackedSmallTypeShowOnSingle: Boolean = false,
    val stackedSmallTypeShowRoaming: Boolean = false,
    val stackedSmallTypeSizeDp: Float = SystemUiIconsConstants.DEFAULT_SMALL_TYPE_SIZE_DP,

    // Custom Wi-Fi signal icon customizer
    val customWifiEnabled: Boolean = false,
    val customWifiIconSlot: Int = 1,
    val customWifiSvgStyle: Int = 0,
    val customWifiAlphaFg: Float = 1.0f,
    val customWifiAlphaBg: Float = 0.4f,
    val customWifiScale: Float = 1.0f,
    val customWifiWidthDp: Float = -1.0f,
    val customWifiPaddingStartDp: Float = 0.0f,
    val customWifiPaddingEndDp: Float = 0.0f,

    // Network speed indicator & typography
    val netSpeedMode: Int = 0,
    val netSpeedUnitMode: Int = 0,
    val netSpeedRefreshSeconds: Int = 0,
    val netSpeedScale: Float = 1.0f,
    val netSpeedCustomNumberWeight: Boolean = false,
    val netSpeedNumberWeight: Int = SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT,
    val netSpeedCustomUnitWeight: Boolean = false,
    val netSpeedUnitWeight: Int = SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT,
    val netSpeedCustomSeparateWeight: Boolean = false,
    val netSpeedSeparateWeight: Int = SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT,

    // External imported SVG markup
    val stackedSvgSingleCustom: String = "",
    val stackedSvgStackedCustom: String = "",
    val customWifiSvgCustom: String = "",
) {
    val isGateOpen: Boolean
        get() = globalEnabled && systemUiMasterEnabled

    val hasAnySlotOverride: Boolean
        get() = slotOverrides().values.any { it in 1..4 } ||
            stackedMobileIconSlot in 1..4 ||
            stackedMobileTypeSlot in 1..4 ||
            singleMobileSim1Slot in 1..3 ||
            singleMobileSim2Slot in 1..3 ||
            customWifiIconSlot in 2..4

    val isCompoundIconActive: Boolean
        get() = isGateOpen && compoundIconMode in 1..3

    val isLeftContainerActive: Boolean
        get() = isGateOpen && leftContainerMode in 1..2

    val isIgnoreSysSettingsActive: Boolean
        get() = isGateOpen && (ignoreSysSettings || privacyPromptMode in 1..2 || slotNetSpeed == 4)

    val isIconManagerActive: Boolean
        get() = isGateOpen && (
            hasAnySlotOverride ||
                iconPositionMode in 1..2 ||
                iconPositionAutoReorder ||
                compoundIconMode in 1..4 ||
                leftContainerMode in 1..2 ||
                stackedMobileEnabled ||
                customWifiEnabled
            )

    val isBatteryStyleActive: Boolean
        get() = isGateOpen && (batteryStyleBar in 1..6 || batteryStyleCc in 1..6)

    val isBatteryDetailActive: Boolean
        get() = isGateOpen && (
            batteryHideChargeOut ||
                batteryPercentMarkStyle in 1..2 ||
                batteryCustomPadding ||
                batteryCustomPercentInSize ||
                batteryCustomPercentOutSize
            )

    val isHideCellularActive: Boolean
        get() = isGateOpen && (stackedMobileEnabled || hideSimAuto || hideSimOne || hideSimTwo)

    val isCellularDetailActive: Boolean
        get() = isGateOpen && (
            hideCellularActivity ||
                hideCellularType ||
                hideCellularVoWifi ||
                hideCellularVolte ||
                hideCellularVolteNoService ||
                hideCellularSpeechHd ||
                hideCellularRoamGlobal ||
                hideCellularLargeRoam ||
                hideCellularSmallRoam
            )

    val isWifiDetailActive: Boolean
        get() = isGateOpen && (
            customWifiEnabled ||
                hideWifiActivity ||
                wifiActivityRight ||
                wifiStandardMode in 1..3
            )

    val isHideUnavailableWifiActive: Boolean
        get() = isGateOpen && hideWifiUnavailable

    val isWifiPaddingActive: Boolean
        get() = isGateOpen && wifiCustomPadding

    val isStackedMobileActive: Boolean
        get() = isGateOpen && stackedMobileEnabled

    val isCustomWifiActive: Boolean
        get() = isGateOpen && customWifiEnabled

    val isNetSpeedSeparate: Boolean
        get() = netSpeedMode in 1..4

    val isNetSpeedViewActive: Boolean
        get() = isNetSpeedSeparate ||
            netSpeedScale != 1.0f ||
            netSpeedCustomNumberWeight ||
            netSpeedCustomUnitWeight ||
            (isNetSpeedSeparate && netSpeedCustomSeparateWeight)

    val isNetSpeedSamplingActive: Boolean
        get() = isNetSpeedSeparate || (netSpeedRefreshSeconds in 1..6 && netSpeedRefreshSeconds != 4)

    val isNetworkSpeedActive: Boolean
        get() = isGateOpen && (isNetSpeedViewActive || isNetSpeedSamplingActive)

    val isAnyEffective: Boolean
        get() = isGateOpen && (
            isIgnoreSysSettingsActive ||
                isIconManagerActive ||
                isCompoundIconActive ||
                isLeftContainerActive ||
                isBatteryStyleActive ||
                isBatteryDetailActive ||
                isHideCellularActive ||
                isCellularDetailActive ||
                isWifiDetailActive ||
                isHideUnavailableWifiActive ||
                isWifiPaddingActive ||
                isStackedMobileActive ||
                isCustomWifiActive ||
                isNetworkSpeedActive
            )

    fun slotOverrides(): Map<String, Int> = mapOf(
        "no_sim" to slotNoSim,
        "airplane" to slotAirplane,
        "wifi" to slotWifi,
        "demo_wifi" to slotWifi,
        IconSlots.HOTSPOT to slotHotspot,
        "vpn" to slotVpn,
        IconSlots.NETWORK_SPEED to slotNetSpeed,
        "bluetooth" to slotBluetooth,
        "bluetooth_handsfree_battery" to slotBluetoothBattery,
        "handle_battery" to slotHandleBattery,
        "nfc" to slotNfc,
        "gps" to slotLocation,
        IconSlots.LOCATION to slotLocation,
        "wireless_headset" to slotWirelessHeadset,
        "phone" to slotPhone,
        "pad" to slotPad,
        "pc" to slotPc,
        "sound_box_group" to slotSoundBoxGroup,
        "stereo" to slotStereo,
        "sound_box_screen" to slotSoundBoxScreen,
        "sound_box" to slotSoundBox,
        "tv" to slotTv,
        "glasses" to slotGlasses,
        "car" to slotCar,
        "camera" to slotCamera,
        "dist_compute" to slotDistCompute,
        "headset" to slotHeadset,
        IconSlots.ALARM_CLOCK to slotAlarmClock,
        IconSlots.ZEN to slotZen,
        IconSlots.VOLUME to slotVolume,
        "second_space" to slotSecondSpace,
    )

    fun resolveLeftSlots(): List<String> = buildList {
        if (leftContainerMode in 1..2) {
            if (leftCompoundIcon) addAll(SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS)
            if (leftLocation) add(IconSlots.LOCATION)
            if (leftAlarmClock) add(IconSlots.ALARM_CLOCK)
            if (leftZen) add(IconSlots.ZEN)
            if (leftVolume) add(IconSlots.VOLUME)
            if (leftHotspot) add(IconSlots.HOTSPOT)
            if (leftNetSpeed) add(IconSlots.NETWORK_SPEED)
        }
    }

    fun resolveCompoundPriority(): List<String> {
        val raw = compoundIconPriority.split(',', ' ', '，').map { it.trim() }.filter { it.isNotEmpty() }
        val normalized = if (raw.size == 4 && raw.containsAll(SystemUiIconsConstants.REQUIRED_COMPOUND_SLOTS)) {
            raw
        } else {
            SystemUiIconsConstants.COMPOUND_ICON_PRIORITY_DEFAULT.split(',')
        }
        return buildList {
            normalized.forEach { slot ->
                when (slot) {
                    IconSlots.LOCATION -> add(IconSlots.COMPOUND_ICON_REAL_LOCATION)
                    IconSlots.ALARM_CLOCK -> add(IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK)
                    IconSlots.ZEN -> add(IconSlots.COMPOUND_ICON_REAL_ZEN)
                    IconSlots.VOLUME -> {
                        add(IconSlots.COMPOUND_ICON_REAL_VIBRATE)
                        add(IconSlots.COMPOUND_ICON_REAL_MUTE)
                    }
                }
            }
        }
    }

    fun parseWifiStandardMap(): IntArray {
        val values = wifiStandardMap.trim()
            .split(',', '，', ' ', '\n', '\t')
            .filter(String::isNotBlank)
        if (values.size !in setOf(1, 5)) return intArrayOf(4, 5, 6, 7, 8)
        val parsed = values.map { it.toIntOrNull() ?: return intArrayOf(4, 5, 6, 7, 8) }
        return if (parsed.size == 1) IntArray(5) { parsed.first() } else parsed.toIntArray()
    }

    companion object {
        fun fromJson(json: JSONObject?): SystemUiIconsConfig {
            if (json == null || json.length() == 0) return SystemUiIconsConfig()
            val gateOpen = ThreeLayerGate.isGlobalAndMasterEnabled(
                config = json,
                masterKey = JsonKeys.SYSTEMUI_MASTER_ENABLED,
                globalKey = JsonKeys.GLOBAL_ENABLED,
                defaultGlobal = true,
                defaultMaster = true
            )
            return SystemUiIconsConfig(
                globalEnabled = json.optBoolean(JsonKeys.GLOBAL_ENABLED, true),
                systemUiMasterEnabled = if (gateOpen) true else json.optBoolean(JsonKeys.SYSTEMUI_MASTER_ENABLED, true),

                ignoreSysSettings = json.optBoolean(JsonKeys.IGNORE_SYS_SETTINGS, false),
                privacyPromptMode = json.optInt(JsonKeys.PRIVACY_PROMPT_MODE, 0).coerceIn(0, 2),
                iconPositionMode = json.optInt(JsonKeys.ICON_POSITION_MODE, 0).coerceIn(0, 2),
                iconPositionCustom = readStringList(json, JsonKeys.ICON_POSITION_CUSTOM),
                iconPositionAutoReorder = json.optBoolean(JsonKeys.ICON_POSITION_REORDER, false),

                slotNoSim = json.optSlot(JsonKeys.SLOT_NO_SIM),
                slotAirplane = json.optSlot(JsonKeys.SLOT_AIRPLANE),
                slotWifi = json.optSlot(JsonKeys.SLOT_WIFI),
                slotHotspot = json.optSlot(JsonKeys.SLOT_HOTSPOT),
                slotVpn = json.optSlot(JsonKeys.SLOT_VPN),
                slotNetSpeed = json.optSlot(JsonKeys.SLOT_NET_SPEED),
                slotBluetooth = json.optSlot(JsonKeys.SLOT_BLUETOOTH),
                slotBluetoothBattery = json.optSlot(JsonKeys.SLOT_BLUETOOTH_BATTERY),
                slotHandleBattery = json.optSlot(JsonKeys.SLOT_HANDLE_BATTERY),
                slotNfc = json.optSlot(JsonKeys.SLOT_NFC),
                slotHeadset = json.optSlot(JsonKeys.SLOT_HEADSET),
                slotLocation = json.optSlot(JsonKeys.SLOT_LOCATION),
                slotWirelessHeadset = json.optSlot(JsonKeys.SLOT_WIRELESS_HEADSET),
                slotPhone = json.optSlot(JsonKeys.SLOT_PHONE),
                slotPad = json.optSlot(JsonKeys.SLOT_PAD),
                slotPc = json.optSlot(JsonKeys.SLOT_PC),
                slotSoundBoxGroup = json.optSlot(JsonKeys.SLOT_SOUND_BOX_GROUP),
                slotStereo = json.optSlot(JsonKeys.SLOT_STEREO),
                slotSoundBoxScreen = json.optSlot(JsonKeys.SLOT_SOUND_BOX_SCREEN),
                slotSoundBox = json.optSlot(JsonKeys.SLOT_SOUND_BOX),
                slotTv = json.optSlot(JsonKeys.SLOT_TV),
                slotGlasses = json.optSlot(JsonKeys.SLOT_GLASSES),
                slotCar = json.optSlot(JsonKeys.SLOT_CAR),
                slotCamera = json.optSlot(JsonKeys.SLOT_CAMERA),
                slotDistCompute = json.optSlot(JsonKeys.SLOT_DIST_COMPUTE),
                slotAlarmClock = json.optSlot(JsonKeys.SLOT_ALARM_CLOCK),
                slotZen = json.optSlot(JsonKeys.SLOT_ZEN),
                slotVolume = json.optSlot(JsonKeys.SLOT_VOLUME),
                slotSecondSpace = json.optSlot(JsonKeys.SLOT_SECOND_SPACE),

                compoundIconMode = json.optSlot(JsonKeys.COMPOUND_ICON_MODE),
                compoundIconAlarm = json.optBoolean(JsonKeys.COMPOUND_ICON_ALARM, false),
                compoundIconZen = json.optBoolean(JsonKeys.COMPOUND_ICON_ZEN, false),
                compoundIconLocation = json.optBoolean(JsonKeys.COMPOUND_ICON_LOCATION, false),
                compoundIconVolume = json.optBoolean(JsonKeys.COMPOUND_ICON_VOLUME, false),
                compoundIconPriority = json.optString(
                    JsonKeys.COMPOUND_ICON_PRIORITY,
                    SystemUiIconsConstants.COMPOUND_ICON_PRIORITY_DEFAULT
                ).ifBlank { SystemUiIconsConstants.COMPOUND_ICON_PRIORITY_DEFAULT },

                leftContainerMode = json.optInt(JsonKeys.LEFT_CONTAINER_MODE, 0).coerceIn(0, 2),
                leftExtBlockList = json.optString(JsonKeys.LEFT_EXT_BLOCK_LIST, ""),
                leftCompoundIcon = json.optBoolean(JsonKeys.LEFT_COMPOUND_ICON, false),
                leftLocation = json.optBoolean(JsonKeys.LEFT_LOCATION, false),
                leftAlarmClock = json.optBoolean(JsonKeys.LEFT_ALARM_CLOCK, false),
                leftZen = json.optBoolean(JsonKeys.LEFT_ZEN, false),
                leftVolume = json.optBoolean(JsonKeys.LEFT_VOLUME, false),
                leftHotspot = json.optBoolean(JsonKeys.LEFT_HOTSPOT, false),
                leftNetSpeed = json.optBoolean(JsonKeys.LEFT_NET_SPEED, false),

                batteryStyleBar = json.optInt(JsonKeys.BATTERY_STYLE_BAR, BatteryStyle.DEFAULT).coerceIn(0, 6),
                batteryStyleCc = json.optInt(JsonKeys.BATTERY_STYLE_CC, BatteryStyle.DEFAULT).coerceIn(0, 6),
                batteryHideChargeOut = json.optBoolean(JsonKeys.BATTERY_HIDE_CHARGE_OUT, false),
                batteryPercentMarkStyle = json.optInt(
                    JsonKeys.BATTERY_PERCENT_MARK_STYLE,
                    BatteryStyle.PERCENT_MARK_DEFAULT
                ).coerceIn(0, 2),
                batteryCustomPadding = json.optBoolean(JsonKeys.BATTERY_CUSTOM_PADDING, false),
                batteryPaddingStartDp = json.optFloat(JsonKeys.BATTERY_PADDING_START_DP, 0f).coerceIn(0f, 32f),
                batteryPaddingEndDp = json.optFloat(JsonKeys.BATTERY_PADDING_END_DP, 0f).coerceIn(0f, 32f),
                batteryCustomPercentInSize = json.optBoolean(JsonKeys.BATTERY_CUSTOM_PERCENT_IN_SIZE, false),
                batteryPercentInSizeDp = json.optFloat(
                    JsonKeys.BATTERY_PERCENT_IN_SIZE_DP,
                    SystemUiIconsConstants.DEFAULT_BATTERY_PERCENT_IN_SIZE_DP
                ).coerceIn(4f, 24f),
                batteryCustomPercentOutSize = json.optBoolean(JsonKeys.BATTERY_CUSTOM_PERCENT_OUT_SIZE, false),
                batteryPercentOutSizeDp = json.optFloat(
                    JsonKeys.BATTERY_PERCENT_OUT_SIZE_DP,
                    SystemUiIconsConstants.DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP
                ).coerceIn(4f, 24f),

                hideSimAuto = json.optBoolean(JsonKeys.HIDE_SIM_AUTO, false),
                hideSimOne = json.optBoolean(JsonKeys.HIDE_SIM_ONE, false),
                hideSimTwo = json.optBoolean(JsonKeys.HIDE_SIM_TWO, false),
                hideCellularActivity = json.optBoolean(JsonKeys.HIDE_CELLULAR_ACTIVITY, false),
                hideCellularType = json.optBoolean(JsonKeys.HIDE_CELLULAR_TYPE, false),
                hideCellularVoWifi = json.optBoolean(JsonKeys.HIDE_CELLULAR_VO_WIFI, false),
                hideCellularVolte = json.optBoolean(JsonKeys.HIDE_CELLULAR_VOLTE, false),
                hideCellularVolteNoService = json.optBoolean(JsonKeys.HIDE_CELLULAR_VOLTE_NO_SERVICE, false),
                hideCellularSpeechHd = json.optBoolean(JsonKeys.HIDE_CELLULAR_SPEECH_HD, false),
                hideCellularRoamGlobal = json.optBoolean(JsonKeys.HIDE_CELLULAR_ROAM_GLOBAL, false),
                hideCellularLargeRoam = json.optBoolean(JsonKeys.HIDE_CELLULAR_LARGE_ROAM, false),
                hideCellularSmallRoam = json.optBoolean(JsonKeys.HIDE_CELLULAR_SMALL_ROAM, false),

                hideWifiActivity = json.optBoolean(JsonKeys.HIDE_WIFI_ACTIVITY, false),
                wifiActivityRight = json.optBoolean(JsonKeys.WIFI_ACTIVITY_RIGHT, false),
                hideWifiUnavailable = json.optBoolean(JsonKeys.HIDE_WIFI_UNAVAILABLE, false),
                wifiStandardMode = json.optInt(JsonKeys.WIFI_STANDARD_MODE, 0).coerceIn(0, 3),
                wifiStandardMap = json.optString(
                    JsonKeys.WIFI_STANDARD_MAP,
                    SystemUiIconsConstants.WIFI_STANDARD_MAP_DEFAULT
                ).ifBlank { SystemUiIconsConstants.WIFI_STANDARD_MAP_DEFAULT },
                wifiCustomPadding = json.optBoolean(JsonKeys.WIFI_CUSTOM_PADDING, false),
                wifiPaddingStartDp = json.optFloat(JsonKeys.WIFI_PADDING_START_DP, 0f).coerceIn(0f, 32f),
                wifiPaddingEndDp = json.optFloat(JsonKeys.WIFI_PADDING_END_DP, 0f).coerceIn(0f, 32f),

                stackedMobileEnabled = json.optBoolean(JsonKeys.STACKED_MOBILE_ENABLED, false),
                stackedMobileIconSlot = json.optSlot(JsonKeys.STACKED_MOBILE_ICON_SLOT),
                stackedMobileTypeSlot = json.optSlot(JsonKeys.STACKED_MOBILE_TYPE_SLOT),
                singleMobileSim1Slot = json.optSlot(JsonKeys.SINGLE_MOBILE_SIM1_SLOT),
                singleMobileSim2Slot = json.optSlot(JsonKeys.SINGLE_MOBILE_SIM2_SLOT),
                stackedSvgSingleStyle = json.optInt(JsonKeys.STACKED_SVG_SINGLE_STYLE, 0).coerceIn(0, 3),
                stackedSvgStackedStyle = json.optInt(JsonKeys.STACKED_SVG_STACKED_STYLE, 0).coerceIn(0, 3),
                stackedAlphaFg = json.optFloat(JsonKeys.STACKED_ALPHA_FG, 1.0f).coerceIn(0f, 1f),
                stackedAlphaBg = json.optFloat(JsonKeys.STACKED_ALPHA_BG, 0.4f).coerceIn(0f, 1f),
                stackedAlphaError = json.optFloat(JsonKeys.STACKED_ALPHA_ERROR, 0.2f).coerceIn(0f, 1f),
                stackedScale = json.optFloat(JsonKeys.STACKED_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                singleSignalWidthDp = json.optFloat(JsonKeys.SINGLE_SIGNAL_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedSignalWidthDp = json.optFloat(JsonKeys.STACKED_SIGNAL_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedPaddingStartDp = json.optFloat(JsonKeys.STACKED_PADDING_START_DP, 0.0f).coerceIn(0f, 32f),
                stackedPaddingEndDp = json.optFloat(JsonKeys.STACKED_PADDING_END_DP, 0.0f).coerceIn(0f, 32f),
                stackedLargeTypeHideDisconnect = json.optBoolean(JsonKeys.STACKED_LARGE_TYPE_HIDE_DISCONNECT, false),
                stackedLargeTypeHideWifi = json.optBoolean(JsonKeys.STACKED_LARGE_TYPE_HIDE_WIFI, false),
                stackedLargeTypeSizeDp = json.optFloat(
                    JsonKeys.STACKED_LARGE_TYPE_SIZE_DP,
                    SystemUiIconsConstants.DEFAULT_LARGE_TYPE_SIZE_DP
                ).coerceIn(4f, 28f),
                stackedLargeTypeWidthDp = json.optFloat(JsonKeys.STACKED_LARGE_TYPE_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedLargeTypePaddingStartDp = json.optFloat(JsonKeys.STACKED_LARGE_TYPE_PADDING_START_DP, 2.0f)
                    .coerceIn(0f, 32f),
                stackedLargeTypePaddingEndDp = json.optFloat(JsonKeys.STACKED_LARGE_TYPE_PADDING_END_DP, 2.0f)
                    .coerceIn(0f, 32f),
                stackedLargeTypeVOffsetDp = json.optFloat(JsonKeys.STACKED_LARGE_TYPE_V_OFFSET_DP, 0.0f)
                    .coerceIn(-16f, 16f),
                stackedSmallTypeShowOnStacked = json.optBoolean(JsonKeys.STACKED_SMALL_TYPE_SHOW_ON_STACKED, false),
                stackedSmallTypeShowOnSingle = json.optBoolean(JsonKeys.STACKED_SMALL_TYPE_SHOW_ON_SINGLE, false),
                stackedSmallTypeShowRoaming = json.optBoolean(JsonKeys.STACKED_SMALL_TYPE_SHOW_ROAMING, false),
                stackedSmallTypeSizeDp = json.optFloat(
                    JsonKeys.STACKED_SMALL_TYPE_SIZE_DP,
                    SystemUiIconsConstants.DEFAULT_SMALL_TYPE_SIZE_DP
                ).coerceIn(3f, 20f),

                customWifiEnabled = json.optBoolean(JsonKeys.CUSTOM_WIFI_ENABLED, false),
                customWifiIconSlot = json.optInt(JsonKeys.CUSTOM_WIFI_ICON_SLOT, 1).coerceIn(0, 4),
                customWifiSvgStyle = json.optInt(JsonKeys.CUSTOM_WIFI_SVG_STYLE, 0).coerceIn(0, 4),
                customWifiAlphaFg = json.optFloat(JsonKeys.CUSTOM_WIFI_ALPHA_FG, 1.0f).coerceIn(0f, 1f),
                customWifiAlphaBg = json.optFloat(JsonKeys.CUSTOM_WIFI_ALPHA_BG, 0.4f).coerceIn(0f, 1f),
                customWifiScale = json.optFloat(JsonKeys.CUSTOM_WIFI_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                customWifiWidthDp = json.optFloat(JsonKeys.CUSTOM_WIFI_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                customWifiPaddingStartDp = json.optFloat(JsonKeys.CUSTOM_WIFI_PADDING_START_DP, 0.0f)
                    .coerceIn(0f, 32f),
                customWifiPaddingEndDp = json.optFloat(JsonKeys.CUSTOM_WIFI_PADDING_END_DP, 0.0f)
                    .coerceIn(0f, 32f),

                netSpeedMode = json.optInt(JsonKeys.NET_SPEED_MODE, 0).coerceIn(0, 4),
                netSpeedUnitMode = json.optInt(JsonKeys.NET_SPEED_UNIT_MODE, 0).coerceIn(0, 2),
                netSpeedRefreshSeconds = json.optInt(JsonKeys.NET_SPEED_REFRESH_SECONDS, 0).coerceIn(0, 6),
                netSpeedScale = json.optFloat(JsonKeys.NET_SPEED_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                netSpeedCustomNumberWeight = json.optBoolean(JsonKeys.NET_SPEED_CUSTOM_NUMBER_WEIGHT, false),
                netSpeedNumberWeight = json.optInt(
                    JsonKeys.NET_SPEED_NUMBER_WEIGHT,
                    SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),
                netSpeedCustomUnitWeight = json.optBoolean(JsonKeys.NET_SPEED_CUSTOM_UNIT_WEIGHT, false),
                netSpeedUnitWeight = json.optInt(
                    JsonKeys.NET_SPEED_UNIT_WEIGHT,
                    SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),
                netSpeedCustomSeparateWeight = json.optBoolean(JsonKeys.NET_SPEED_CUSTOM_SEPARATE_WEIGHT, false),
                netSpeedSeparateWeight = json.optInt(
                    JsonKeys.NET_SPEED_SEPARATE_WEIGHT,
                    SystemUiIconsConstants.DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),

                stackedSvgSingleCustom = json.optBoundedSvg(JsonKeys.STACKED_SVG_SINGLE_CUSTOM),
                stackedSvgStackedCustom = json.optBoundedSvg(JsonKeys.STACKED_SVG_STACKED_CUSTOM),
                customWifiSvgCustom = json.optBoundedSvg(JsonKeys.CUSTOM_WIFI_SVG_CUSTOM),
            )
        }

        private fun JSONObject.optBoundedSvg(key: String): String {
            val raw = optString(key, "")
            return if (raw.length <= SystemUiIconsConstants.MAX_CUSTOM_SVG_LENGTH) raw else ""
        }

        private fun JSONObject.optSlot(key: String): Int = optInt(key, 0).coerceIn(0, 4)

        private fun JSONObject.optFloat(key: String, fallback: Float): Float {
            if (!has(key) || isNull(key)) return fallback
            val value = optDouble(key, Double.NaN)
            return if (value.isNaN() || value.isInfinite()) fallback else value.toFloat()
        }

        private fun readStringList(json: JSONObject, key: String): List<String> {
            val raw = json.opt(key) ?: return emptyList()
            return when (raw) {
                is JSONArray -> buildList {
                    for (i in 0 until raw.length()) {
                        raw.optString(i).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
                is String -> raw.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                else -> emptyList()
            }
        }
    }
}
