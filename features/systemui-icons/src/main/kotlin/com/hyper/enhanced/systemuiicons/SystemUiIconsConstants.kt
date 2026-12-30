/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2023-2025 HowieHChen, howie.dev@outlook.com
 */
package com.hyper.enhanced.systemuiicons

/**
 * Shared constants for SystemUI icon tuner & icon customizer hooks.
 * Mirrors upstream XiaomiHelper `Constants.IconSlots` and `Constants.BatteryIndicator`.
 */
object SystemUiIconsConstants {
    const val TAG = "HyperEnhancedSysUiIcons"
    const val MODULE_PACKAGE = "com.hyper.enhanced"
    const val PKG_SYSTEMUI = "com.android.systemui"
    const val PLUGIN_ID = "systemui-icons"
    const val UNIT_ID = "systemui_icons"

    // Bound bitmap allocations for accidental or imported oversized signal widths.
    const val MAX_SIGNAL_WIDTH_DP = 100f

    const val COMPOUND_ICON_PRIORITY_DEFAULT = "location,alarm_clock,zen,volume"
    const val WIFI_STANDARD_MAP_DEFAULT = "4,5,6,7,8"

    const val DEFAULT_BATTERY_PERCENT_IN_SIZE_DP = 9.6f
    const val DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP = 12.5f
    const val DEFAULT_LARGE_TYPE_SIZE_DP = 14.0f
    const val DEFAULT_SMALL_TYPE_SIZE_DP = 7.16f
    const val DEFAULT_NET_SPEED_FONT_WEIGHT = 630
    const val MAX_CUSTOM_SVG_LENGTH = 65_536

    object BatteryStyle {
        const val DEFAULT = 0
        const val ICON_ONLY = 1
        const val TEXT_IN = 2
        const val LINE = 3
        const val TEXT_OUT = 4
        const val TEXT_ONLY = 5
        const val HIDDEN = 6

        const val PERCENT_MARK_DEFAULT = 0
        const val PERCENT_MARK_DIGITAL = 1
        const val PERCENT_MARK_HIDDEN = 2

        const val REAL_ICON_ONLY = 0
        const val REAL_TEXT_IN = 1
        const val REAL_LINE = 2
        const val REAL_TEXT_OUT = 3

        const val TAG_POSITION_CONTROL_CENTER = 6
    }

    object SvgStyle {
        const val HYPER_OS_3 = 0
        const val IOS_26 = 1
        const val CUSTOM = 2
        const val IOS_27 = 3
        const val HYPER_OS_2 = 4
    }

    object IconSlots {
        const val LOCATION = "location"
        const val ALARM_CLOCK = "alarm_clock"
        const val ZEN = "zen"
        const val VOLUME = "volume"
        const val HOTSPOT = "hotspot"
        const val NETWORK_SPEED = "network_speed"
        const val MOBILE = "mobile"
        const val DEMO_MOBILE = "demo_mobile"
        const val WIFI = "wifi"
        const val DEMO_WIFI = "demo_wifi"

        const val COMPOUND_ICON_STUB = "compound_stub"
        const val COMPOUND_ICON_REAL_LOCATION = "compound_location"
        const val COMPOUND_ICON_REAL_ALARM_CLOCK = "compound_alarm_clock"
        const val COMPOUND_ICON_REAL_ZEN = "compound_zen"
        const val COMPOUND_ICON_REAL_VIBRATE = "compound_volume_vibrate"
        const val COMPOUND_ICON_REAL_MUTE = "compound_volume_mute"

        const val STACKED_MOBILE_ICON = "stacked_mobile_icon"
        const val STACKED_MOBILE_TYPE = "stacked_mobile_type"
        const val SINGLE_MOBILE_SIM1 = "single_mobile_sim1"
        const val SINGLE_MOBILE_SIM2 = "single_mobile_sim2"

        const val CUSTOM_WIFI_SIGNAL = "custom_wifi_signal"
    }

    val COMPOUND_ICON_REAL_SLOTS: List<String> = listOf(
        IconSlots.COMPOUND_ICON_REAL_LOCATION,
        IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK,
        IconSlots.COMPOUND_ICON_REAL_ZEN,
        IconSlots.COMPOUND_ICON_REAL_VIBRATE,
        IconSlots.COMPOUND_ICON_REAL_MUTE,
    )

    val REQUIRED_COMPOUND_SLOTS: Set<String> = setOf(
        IconSlots.LOCATION,
        IconSlots.ALARM_CLOCK,
        IconSlots.ZEN,
        IconSlots.VOLUME,
    )

    val STATUS_BAR_ICONS_DEFAULT: List<String> = listOf(
        "handle", IconSlots.NETWORK_SPEED, "mute", "micphone", "headset", "mikey", "privacy_mode", "nfc", "gps",
        "missed_call", "managed_profile", "second_space", "ime", "cast", IconSlots.LOCATION, "stealth", "tty",
        IconSlots.ALARM_CLOCK, "vpn", "ethernet", "handle_battery", "bluetooth", "bluetooth_handsfree_battery",
        IconSlots.HOTSPOT, "sound_box_group", "stereo", "sound_box_screen", "sound_box", "wireless_headset",
        "zen", "volume", "dist_compute", "camera", "glasses", "car", "tv", "pc", "pad", "phone",
        "hd", "airplane", "mobile", IconSlots.DEMO_MOBILE, IconSlots.SINGLE_MOBILE_SIM1, IconSlots.SINGLE_MOBILE_SIM2,
        IconSlots.STACKED_MOBILE_ICON, IconSlots.STACKED_MOBILE_TYPE, "no_sim",
        "wifi", IconSlots.DEMO_WIFI, IconSlots.CUSTOM_WIFI_SIGNAL
    )

    val STATUS_BAR_ICONS_SWAP: List<String> = listOf(
        "handle", IconSlots.NETWORK_SPEED, "mute", "micphone", "headset", "mikey", "privacy_mode", "nfc", "gps",
        "missed_call", "managed_profile", "second_space", "ime", "cast", IconSlots.LOCATION, "stealth", "tty",
        IconSlots.ALARM_CLOCK, "vpn", "ethernet", "handle_battery", "bluetooth", "bluetooth_handsfree_battery",
        IconSlots.HOTSPOT, "sound_box_group", "stereo", "sound_box_screen", "sound_box", "wireless_headset",
        "zen", "volume", "dist_compute", "camera", "glasses", "car", "tv", "pc", "pad", "phone",
        "wifi", IconSlots.DEMO_WIFI, IconSlots.CUSTOM_WIFI_SIGNAL, "hd", "airplane", "mobile",
        IconSlots.DEMO_MOBILE, IconSlots.SINGLE_MOBILE_SIM1, IconSlots.SINGLE_MOBILE_SIM2,
        IconSlots.STACKED_MOBILE_ICON, IconSlots.STACKED_MOBILE_TYPE, "no_sim",
    )

    /**
     * Exact JSON keys consumed from `hyper_enhanced_hook_config.json`.
     * Shared reference for Wave 2 `HostConfigJsonCodec` and `SystemUiIconPrefsSlice`.
     */
    object JsonKeys {
        const val GLOBAL_ENABLED = "globalEnabled"
        const val SYSTEMUI_MASTER_ENABLED = "systemUiMasterEnabled"

        // General & ignore system settings
        const val IGNORE_SYS_SETTINGS = "sysUiIconIgnoreSysSettings"
        const val PRIVACY_PROMPT_MODE = "sysUiIconPrivacyPromptMode"
        const val ICON_POSITION_MODE = "sysUiIconPositionMode"
        const val ICON_POSITION_CUSTOM = "sysUiIconPositionCustom"
        const val ICON_POSITION_REORDER = "sysUiIconPositionReorder"

        // Individual status bar icon slot visibility (0=default, 1=show all, 2=status bar only, 3=qs only, 4=hidden)
        const val SLOT_NO_SIM = "sysUiIconSlotNoSim"
        const val SLOT_AIRPLANE = "sysUiIconSlotAirplane"
        const val SLOT_WIFI = "sysUiIconSlotWifi"
        const val SLOT_HOTSPOT = "sysUiIconSlotHotspot"
        const val SLOT_VPN = "sysUiIconSlotVpn"
        const val SLOT_NET_SPEED = "sysUiIconSlotNetSpeed"
        const val SLOT_BLUETOOTH = "sysUiIconSlotBluetooth"
        const val SLOT_BLUETOOTH_BATTERY = "sysUiIconSlotBluetoothBattery"
        const val SLOT_HANDLE_BATTERY = "sysUiIconSlotHandleBattery"
        const val SLOT_NFC = "sysUiIconSlotNfc"
        const val SLOT_HEADSET = "sysUiIconSlotHeadset"
        const val SLOT_LOCATION = "sysUiIconSlotLocation"
        const val SLOT_WIRELESS_HEADSET = "sysUiIconSlotWirelessHeadset"
        const val SLOT_PHONE = "sysUiIconSlotPhone"
        const val SLOT_PAD = "sysUiIconSlotPad"
        const val SLOT_PC = "sysUiIconSlotPc"
        const val SLOT_SOUND_BOX_GROUP = "sysUiIconSlotSoundBoxGroup"
        const val SLOT_STEREO = "sysUiIconSlotStereo"
        const val SLOT_SOUND_BOX_SCREEN = "sysUiIconSlotSoundBoxScreen"
        const val SLOT_SOUND_BOX = "sysUiIconSlotSoundBox"
        const val SLOT_TV = "sysUiIconSlotTv"
        const val SLOT_GLASSES = "sysUiIconSlotGlasses"
        const val SLOT_CAR = "sysUiIconSlotCar"
        const val SLOT_CAMERA = "sysUiIconSlotCamera"
        const val SLOT_DIST_COMPUTE = "sysUiIconSlotDistCompute"
        const val SLOT_ALARM_CLOCK = "sysUiIconSlotAlarmClock"
        const val SLOT_ZEN = "sysUiIconSlotZen"
        const val SLOT_VOLUME = "sysUiIconSlotVolume"
        const val SLOT_SECOND_SPACE = "sysUiIconSlotSecondSpace"

        // Compound icon
        const val COMPOUND_ICON_MODE = "sysUiIconCompoundMode"
        const val COMPOUND_ICON_ALARM = "sysUiIconCompoundAlarm"
        const val COMPOUND_ICON_ZEN = "sysUiIconCompoundZen"
        const val COMPOUND_ICON_LOCATION = "sysUiIconCompoundLocation"
        const val COMPOUND_ICON_VOLUME = "sysUiIconCompoundVolume"
        const val COMPOUND_ICON_PRIORITY = "sysUiIconCompoundPriority"

        // Left container
        const val LEFT_CONTAINER_MODE = "sysUiIconLeftContainerMode"
        const val LEFT_EXT_BLOCK_LIST = "sysUiIconLeftExtBlockList"
        const val LEFT_COMPOUND_ICON = "sysUiIconLeftCompoundIcon"
        const val LEFT_LOCATION = "sysUiIconLeftLocation"
        const val LEFT_ALARM_CLOCK = "sysUiIconLeftAlarmClock"
        const val LEFT_ZEN = "sysUiIconLeftZen"
        const val LEFT_VOLUME = "sysUiIconLeftVolume"
        const val LEFT_HOTSPOT = "sysUiIconLeftHotspot"
        const val LEFT_NET_SPEED = "sysUiIconLeftNetSpeed"

        // Battery indicator & style
        const val BATTERY_STYLE_BAR = "sysUiBatteryStyleBar"
        const val BATTERY_STYLE_CC = "sysUiBatteryStyleCc"
        const val BATTERY_HIDE_CHARGE_OUT = "sysUiBatteryHideChargeOut"
        const val BATTERY_PERCENT_MARK_STYLE = "sysUiBatteryPercentMarkStyle"
        const val BATTERY_CUSTOM_PADDING = "sysUiBatteryCustomPadding"
        const val BATTERY_PADDING_START_DP = "sysUiBatteryPaddingStartDp"
        const val BATTERY_PADDING_END_DP = "sysUiBatteryPaddingEndDp"
        const val BATTERY_CUSTOM_PERCENT_IN_SIZE = "sysUiBatteryCustomPercentInSize"
        const val BATTERY_PERCENT_IN_SIZE_DP = "sysUiBatteryPercentInSizeDp"
        const val BATTERY_CUSTOM_PERCENT_OUT_SIZE = "sysUiBatteryCustomPercentOutSize"
        const val BATTERY_PERCENT_OUT_SIZE_DP = "sysUiBatteryPercentOutSizeDp"

        // Cellular icon details
        const val HIDE_SIM_AUTO = "sysUiIconHideSimAuto"
        const val HIDE_SIM_ONE = "sysUiIconHideSimOne"
        const val HIDE_SIM_TWO = "sysUiIconHideSimTwo"
        const val HIDE_CELLULAR_ACTIVITY = "sysUiIconHideCellularActivity"
        const val HIDE_CELLULAR_TYPE = "sysUiIconHideCellularType"
        const val HIDE_CELLULAR_VO_WIFI = "sysUiIconHideCellularVoWifi"
        const val HIDE_CELLULAR_VOLTE = "sysUiIconHideCellularVolte"
        const val HIDE_CELLULAR_VOLTE_NO_SERVICE = "sysUiIconHideCellularVolteNoService"
        const val HIDE_CELLULAR_SPEECH_HD = "sysUiIconHideCellularSpeechHd"
        const val HIDE_CELLULAR_ROAM_GLOBAL = "sysUiIconHideCellularRoamGlobal"
        const val HIDE_CELLULAR_LARGE_ROAM = "sysUiIconHideCellularLargeRoam"
        const val HIDE_CELLULAR_SMALL_ROAM = "sysUiIconHideCellularSmallRoam"

        // Wi-Fi icon details
        const val HIDE_WIFI_ACTIVITY = "sysUiIconHideWifiActivity"
        const val WIFI_ACTIVITY_RIGHT = "sysUiIconWifiActivityRight"
        const val HIDE_WIFI_UNAVAILABLE = "sysUiIconHideWifiUnavailable"
        const val WIFI_STANDARD_MODE = "sysUiIconWifiStandardMode"
        const val WIFI_STANDARD_MAP = "sysUiIconWifiStandardMap"
        const val WIFI_CUSTOM_PADDING = "sysUiIconWifiCustomPadding"
        const val WIFI_PADDING_START_DP = "sysUiIconWifiPaddingStartDp"
        const val WIFI_PADDING_END_DP = "sysUiIconWifiPaddingEndDp"

        // Stacked mobile icon customizer
        const val STACKED_MOBILE_ENABLED = "sysUiStackedMobileEnabled"
        const val STACKED_MOBILE_ICON_SLOT = "sysUiStackedMobileIconSlot"
        const val STACKED_MOBILE_TYPE_SLOT = "sysUiStackedMobileTypeSlot"
        const val SINGLE_MOBILE_SIM1_SLOT = "sysUiSingleMobileSim1Slot"
        const val SINGLE_MOBILE_SIM2_SLOT = "sysUiSingleMobileSim2Slot"
        const val STACKED_SVG_SINGLE_STYLE = "sysUiStackedSvgSingleStyle"
        const val STACKED_SVG_STACKED_STYLE = "sysUiStackedSvgStackedStyle"
        const val STACKED_ALPHA_FG = "sysUiStackedAlphaFg"
        const val STACKED_ALPHA_BG = "sysUiStackedAlphaBg"
        const val STACKED_ALPHA_ERROR = "sysUiStackedAlphaError"
        const val STACKED_SCALE = "sysUiStackedScale"
        const val SINGLE_SIGNAL_WIDTH_DP = "sysUiSingleSignalWidthDp"
        const val STACKED_SIGNAL_WIDTH_DP = "sysUiStackedSignalWidthDp"
        const val STACKED_PADDING_START_DP = "sysUiStackedPaddingStartDp"
        const val STACKED_PADDING_END_DP = "sysUiStackedPaddingEndDp"
        const val STACKED_LARGE_TYPE_HIDE_DISCONNECT = "sysUiStackedLargeTypeHideDisconnect"
        const val STACKED_LARGE_TYPE_HIDE_WIFI = "sysUiStackedLargeTypeHideWifi"
        const val STACKED_LARGE_TYPE_SIZE_DP = "sysUiStackedLargeTypeSizeDp"
        const val STACKED_LARGE_TYPE_WIDTH_DP = "sysUiStackedLargeTypeWidthDp"
        const val STACKED_LARGE_TYPE_PADDING_START_DP = "sysUiStackedLargeTypePaddingStartDp"
        const val STACKED_LARGE_TYPE_PADDING_END_DP = "sysUiStackedLargeTypePaddingEndDp"
        const val STACKED_LARGE_TYPE_V_OFFSET_DP = "sysUiStackedLargeTypeVOffsetDp"
        const val STACKED_SMALL_TYPE_SHOW_ON_STACKED = "sysUiStackedSmallTypeShowOnStacked"
        const val STACKED_SMALL_TYPE_SHOW_ON_SINGLE = "sysUiStackedSmallTypeShowOnSingle"
        const val STACKED_SMALL_TYPE_SHOW_ROAMING = "sysUiStackedSmallTypeShowRoaming"
        const val STACKED_SMALL_TYPE_SIZE_DP = "sysUiStackedSmallTypeSizeDp"

        // Custom Wi-Fi signal icon customizer
        const val CUSTOM_WIFI_ENABLED = "sysUiCustomWifiEnabled"
        const val CUSTOM_WIFI_ICON_SLOT = "sysUiCustomWifiIconSlot"
        const val CUSTOM_WIFI_SVG_STYLE = "sysUiCustomWifiSvgStyle"
        const val CUSTOM_WIFI_ALPHA_FG = "sysUiCustomWifiAlphaFg"
        const val CUSTOM_WIFI_ALPHA_BG = "sysUiCustomWifiAlphaBg"
        const val CUSTOM_WIFI_SCALE = "sysUiCustomWifiScale"
        const val CUSTOM_WIFI_WIDTH_DP = "sysUiCustomWifiWidthDp"
        const val CUSTOM_WIFI_PADDING_START_DP = "sysUiCustomWifiPaddingStartDp"
        const val CUSTOM_WIFI_PADDING_END_DP = "sysUiCustomWifiPaddingEndDp"

        // Network speed indicator & typography
        const val NET_SPEED_MODE = "sysUiNetSpeedMode"
        const val NET_SPEED_UNIT_MODE = "sysUiNetSpeedUnitMode"
        const val NET_SPEED_REFRESH_SECONDS = "sysUiNetSpeedRefreshSeconds"
        const val NET_SPEED_SCALE = "sysUiNetSpeedScale"
        const val NET_SPEED_CUSTOM_NUMBER_WEIGHT = "sysUiNetSpeedCustomNumberWeight"
        const val NET_SPEED_NUMBER_WEIGHT = "sysUiNetSpeedNumberWeight"
        const val NET_SPEED_CUSTOM_UNIT_WEIGHT = "sysUiNetSpeedCustomUnitWeight"
        const val NET_SPEED_UNIT_WEIGHT = "sysUiNetSpeedUnitWeight"
        const val NET_SPEED_CUSTOM_SEPARATE_WEIGHT = "sysUiNetSpeedCustomSeparateWeight"
        const val NET_SPEED_SEPARATE_WEIGHT = "sysUiNetSpeedSeparateWeight"

        // External imported SVG markup
        const val STACKED_SVG_SINGLE_CUSTOM = "sysUiStackedSvgSingleCustom"
        const val STACKED_SVG_STACKED_CUSTOM = "sysUiStackedSvgStackedCustom"
        const val CUSTOM_WIFI_SVG_CUSTOM = "sysUiCustomWifiSvgCustom"
    }
}
