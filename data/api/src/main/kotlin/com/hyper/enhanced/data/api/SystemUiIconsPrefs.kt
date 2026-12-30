package com.hyper.enhanced.data.api

import org.json.JSONArray
import org.json.JSONObject

/**
 * Strongly-typed preference slice for SystemUI Icon Tuner & Customizer
 * (`:features:systemui-icons`, `com.android.systemui`, `unitId = "systemui_icons"`).
 * Exact JSON key names mirror `SystemUiIconsConstants.JsonKeys`.
 */
data class SystemUiIconsPrefs(
    val systemUiMasterEnabled: Boolean = true,

    // General & ignore system settings
    val ignoreSysSettings: Boolean = false,
    val privacyPromptMode: Int = 0,
    val iconPositionMode: Int = 0,
    val iconPositionCustom: List<String> = emptyList(),
    val iconPositionReorder: Boolean = false,

    // Individual status bar icon slot visibility (0=default, 1=show all, 2=bar, 3=qs, 4=hidden)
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
    val compoundIconPriority: String = COMPOUND_ICON_PRIORITY_DEFAULT,

    // Left container
    val leftContainerMode: Int = 0,
    val leftExtBlockList: String = "",
    val leftCompoundIcon: Boolean = false,
    val leftLocation: Boolean = false,
    val leftAlarmClock: Boolean = false,
    val leftZen: Boolean = false,
    val leftVolume: Boolean = false,
    val leftHotspot: Boolean = false,
    val leftNetSpeed: Boolean = false,

    // Battery indicator & style
    val batteryStyleBar: Int = 0,
    val batteryStyleCc: Int = 0,
    val batteryHideChargeOut: Boolean = false,
    val batteryPercentMarkStyle: Int = 0,
    val batteryCustomPadding: Boolean = false,
    val batteryPaddingStartDp: Float = 0f,
    val batteryPaddingEndDp: Float = 0f,
    val batteryCustomPercentInSize: Boolean = false,
    val batteryPercentInSizeDp: Float = DEFAULT_BATTERY_PERCENT_IN_SIZE_DP,
    val batteryCustomPercentOutSize: Boolean = false,
    val batteryPercentOutSizeDp: Float = DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP,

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
    val wifiStandardMode: Int = 0,
    val wifiStandardMap: String = WIFI_STANDARD_MAP_DEFAULT,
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
    val stackedLargeTypeSizeDp: Float = DEFAULT_LARGE_TYPE_SIZE_DP,
    val stackedLargeTypeWidthDp: Float = -1.0f,
    val stackedLargeTypePaddingStartDp: Float = 2.0f,
    val stackedLargeTypePaddingEndDp: Float = 2.0f,
    val stackedLargeTypeVOffsetDp: Float = 0.0f,
    val stackedSmallTypeShowOnStacked: Boolean = false,
    val stackedSmallTypeShowOnSingle: Boolean = false,
    val stackedSmallTypeShowRoaming: Boolean = false,
    val stackedSmallTypeSizeDp: Float = DEFAULT_SMALL_TYPE_SIZE_DP,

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
    val netSpeedNumberWeight: Int = DEFAULT_NET_SPEED_FONT_WEIGHT,
    val netSpeedCustomUnitWeight: Boolean = false,
    val netSpeedUnitWeight: Int = DEFAULT_NET_SPEED_FONT_WEIGHT,
    val netSpeedCustomSeparateWeight: Boolean = false,
    val netSpeedSeparateWeight: Int = DEFAULT_NET_SPEED_FONT_WEIGHT,

    // External imported SVG markup (<= MAX_CUSTOM_SVG_LENGTH chars each)
    val stackedSvgSingleCustom: String = "",
    val stackedSvgStackedCustom: String = "",
    val customWifiSvgCustom: String = ""
) {
    /**
     * Counts user-enabled effective sub-features across SystemUI icon tuner & customizer
     * for the Home badge / summary ratio.
     */
    fun activeGroupCount(): Int {
        var count = 0
        val tunerActive = ignoreSysSettings ||
            privacyPromptMode in 1..2 ||
            iconPositionMode in 1..2 ||
            iconPositionReorder ||
            compoundIconMode in 1..3 ||
            leftContainerMode in 1..2 ||
            hasAnySlotOverride() ||
            batteryStyleBar in 1..6 ||
            batteryStyleCc in 1..6 ||
            batteryHideChargeOut ||
            batteryPercentMarkStyle in 1..2 ||
            batteryCustomPadding ||
            batteryCustomPercentInSize ||
            batteryCustomPercentOutSize ||
            hideSimAuto || hideSimOne || hideSimTwo ||
            hideCellularActivity || hideCellularType ||
            hideCellularVoWifi || hideCellularVolte ||
            hideCellularVolteNoService || hideCellularSpeechHd ||
            hideCellularRoamGlobal || hideCellularLargeRoam || hideCellularSmallRoam ||
            hideWifiActivity || wifiActivityRight || hideWifiUnavailable ||
            wifiStandardMode in 1..3 || wifiCustomPadding ||
            netSpeedMode in 1..4 ||
            (netSpeedRefreshSeconds in 1..6 && netSpeedRefreshSeconds != 4) ||
            netSpeedScale != 1.0f ||
            netSpeedCustomNumberWeight ||
            netSpeedCustomUnitWeight ||
            netSpeedCustomSeparateWeight
        if (tunerActive) count++
        if (stackedMobileEnabled) count++
        if (customWifiEnabled) count++
        return count
    }

    private fun hasAnySlotOverride(): Boolean = listOf(
        slotNoSim, slotAirplane, slotWifi, slotHotspot, slotVpn, slotNetSpeed,
        slotBluetooth, slotBluetoothBattery, slotHandleBattery, slotNfc, slotHeadset,
        slotLocation, slotWirelessHeadset, slotPhone, slotPad, slotPc,
        slotSoundBoxGroup, slotStereo, slotSoundBoxScreen, slotSoundBox, slotTv,
        slotGlasses, slotCar, slotCamera, slotDistCompute, slotAlarmClock,
        slotZen, slotVolume, slotSecondSpace,
        stackedMobileIconSlot, stackedMobileTypeSlot, singleMobileSim1Slot, singleMobileSim2Slot
    ).any { it in 1..4 } || customWifiIconSlot in 2..4

    companion object {
        const val COMPOUND_ICON_PRIORITY_DEFAULT = "location,alarm_clock,zen,volume"
        const val WIFI_STANDARD_MAP_DEFAULT = "4,5,6,7,8"
        const val DEFAULT_BATTERY_PERCENT_IN_SIZE_DP = 9.6f
        const val DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP = 12.5f
        const val DEFAULT_LARGE_TYPE_SIZE_DP = 14.0f
        const val DEFAULT_SMALL_TYPE_SIZE_DP = 7.16f
        const val MAX_SIGNAL_WIDTH_DP = 100f
        const val DEFAULT_NET_SPEED_FONT_WEIGHT = 630
        const val MAX_CUSTOM_SVG_LENGTH = 65_536

        fun toStorageJson(prefs: SystemUiIconsPrefs): String =
            HostConfigJsonCodec.writeSystemUiIconsInto(
                target = JSONObject(),
                prefs = prefs,
                effectiveEnabled = true
            ).toString()

        fun fromStorageJson(raw: String?): SystemUiIconsPrefs {
            if (raw.isNullOrBlank()) return SystemUiIconsPrefs()
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return SystemUiIconsPrefs()
            val keys = HostCatalogRegistry.HookJsonKeys
            return SystemUiIconsPrefs(
                systemUiMasterEnabled = json.optBoolean(keys.SYSTEMUI_MASTER_ENABLED, true),

                ignoreSysSettings = json.optBoolean(keys.SYSUI_ICON_IGNORE_SYS_SETTINGS, false),
                privacyPromptMode = json.optInt(keys.SYSUI_ICON_PRIVACY_PROMPT_MODE, 0).coerceIn(0, 2),
                iconPositionMode = json.optInt(keys.SYSUI_ICON_POSITION_MODE, 0).coerceIn(0, 2),
                iconPositionCustom = readStringList(json, keys.SYSUI_ICON_POSITION_CUSTOM),
                iconPositionReorder = json.optBoolean(keys.SYSUI_ICON_POSITION_REORDER, false),

                slotNoSim = json.optSlot(keys.SYSUI_ICON_SLOT_NO_SIM),
                slotAirplane = json.optSlot(keys.SYSUI_ICON_SLOT_AIRPLANE),
                slotWifi = json.optSlot(keys.SYSUI_ICON_SLOT_WIFI),
                slotHotspot = json.optSlot(keys.SYSUI_ICON_SLOT_HOTSPOT),
                slotVpn = json.optSlot(keys.SYSUI_ICON_SLOT_VPN),
                slotNetSpeed = json.optSlot(keys.SYSUI_ICON_SLOT_NET_SPEED),
                slotBluetooth = json.optSlot(keys.SYSUI_ICON_SLOT_BLUETOOTH),
                slotBluetoothBattery = json.optSlot(keys.SYSUI_ICON_SLOT_BLUETOOTH_BATTERY),
                slotHandleBattery = json.optSlot(keys.SYSUI_ICON_SLOT_HANDLE_BATTERY),
                slotNfc = json.optSlot(keys.SYSUI_ICON_SLOT_NFC),
                slotHeadset = json.optSlot(keys.SYSUI_ICON_SLOT_HEADSET),
                slotLocation = json.optSlot(keys.SYSUI_ICON_SLOT_LOCATION),
                slotWirelessHeadset = json.optSlot(keys.SYSUI_ICON_SLOT_WIRELESS_HEADSET),
                slotPhone = json.optSlot(keys.SYSUI_ICON_SLOT_PHONE),
                slotPad = json.optSlot(keys.SYSUI_ICON_SLOT_PAD),
                slotPc = json.optSlot(keys.SYSUI_ICON_SLOT_PC),
                slotSoundBoxGroup = json.optSlot(keys.SYSUI_ICON_SLOT_SOUND_BOX_GROUP),
                slotStereo = json.optSlot(keys.SYSUI_ICON_SLOT_STEREO),
                slotSoundBoxScreen = json.optSlot(keys.SYSUI_ICON_SLOT_SOUND_BOX_SCREEN),
                slotSoundBox = json.optSlot(keys.SYSUI_ICON_SLOT_SOUND_BOX),
                slotTv = json.optSlot(keys.SYSUI_ICON_SLOT_TV),
                slotGlasses = json.optSlot(keys.SYSUI_ICON_SLOT_GLASSES),
                slotCar = json.optSlot(keys.SYSUI_ICON_SLOT_CAR),
                slotCamera = json.optSlot(keys.SYSUI_ICON_SLOT_CAMERA),
                slotDistCompute = json.optSlot(keys.SYSUI_ICON_SLOT_DIST_COMPUTE),
                slotAlarmClock = json.optSlot(keys.SYSUI_ICON_SLOT_ALARM_CLOCK),
                slotZen = json.optSlot(keys.SYSUI_ICON_SLOT_ZEN),
                slotVolume = json.optSlot(keys.SYSUI_ICON_SLOT_VOLUME),
                slotSecondSpace = json.optSlot(keys.SYSUI_ICON_SLOT_SECOND_SPACE),

                compoundIconMode = json.optSlot(keys.SYSUI_ICON_COMPOUND_MODE),
                compoundIconAlarm = json.optBoolean(keys.SYSUI_ICON_COMPOUND_ALARM, false),
                compoundIconZen = json.optBoolean(keys.SYSUI_ICON_COMPOUND_ZEN, false),
                compoundIconLocation = json.optBoolean(keys.SYSUI_ICON_COMPOUND_LOCATION, false),
                compoundIconVolume = json.optBoolean(keys.SYSUI_ICON_COMPOUND_VOLUME, false),
                compoundIconPriority = json.optString(
                    keys.SYSUI_ICON_COMPOUND_PRIORITY,
                    COMPOUND_ICON_PRIORITY_DEFAULT
                ).ifBlank { COMPOUND_ICON_PRIORITY_DEFAULT },

                leftContainerMode = json.optInt(keys.SYSUI_ICON_LEFT_CONTAINER_MODE, 0).coerceIn(0, 2),
                leftExtBlockList = json.optString(keys.SYSUI_ICON_LEFT_EXT_BLOCK_LIST, ""),
                leftCompoundIcon = json.optBoolean(keys.SYSUI_ICON_LEFT_COMPOUND_ICON, false),
                leftLocation = json.optBoolean(keys.SYSUI_ICON_LEFT_LOCATION, false),
                leftAlarmClock = json.optBoolean(keys.SYSUI_ICON_LEFT_ALARM_CLOCK, false),
                leftZen = json.optBoolean(keys.SYSUI_ICON_LEFT_ZEN, false),
                leftVolume = json.optBoolean(keys.SYSUI_ICON_LEFT_VOLUME, false),
                leftHotspot = json.optBoolean(keys.SYSUI_ICON_LEFT_HOTSPOT, false),
                leftNetSpeed = json.optBoolean(keys.SYSUI_ICON_LEFT_NET_SPEED, false),

                batteryStyleBar = json.optInt(keys.SYSUI_BATTERY_STYLE_BAR, 0).coerceIn(0, 6),
                batteryStyleCc = json.optInt(keys.SYSUI_BATTERY_STYLE_CC, 0).coerceIn(0, 6),
                batteryHideChargeOut = json.optBoolean(keys.SYSUI_BATTERY_HIDE_CHARGE_OUT, false),
                batteryPercentMarkStyle = json.optInt(keys.SYSUI_BATTERY_PERCENT_MARK_STYLE, 0).coerceIn(0, 2),
                batteryCustomPadding = json.optBoolean(keys.SYSUI_BATTERY_CUSTOM_PADDING, false),
                batteryPaddingStartDp = json.optSafeFloat(keys.SYSUI_BATTERY_PADDING_START_DP, 0f).coerceIn(0f, 32f),
                batteryPaddingEndDp = json.optSafeFloat(keys.SYSUI_BATTERY_PADDING_END_DP, 0f).coerceIn(0f, 32f),
                batteryCustomPercentInSize = json.optBoolean(keys.SYSUI_BATTERY_CUSTOM_PERCENT_IN_SIZE, false),
                batteryPercentInSizeDp = json.optSafeFloat(
                    keys.SYSUI_BATTERY_PERCENT_IN_SIZE_DP,
                    DEFAULT_BATTERY_PERCENT_IN_SIZE_DP
                ).coerceIn(4f, 24f),
                batteryCustomPercentOutSize = json.optBoolean(keys.SYSUI_BATTERY_CUSTOM_PERCENT_OUT_SIZE, false),
                batteryPercentOutSizeDp = json.optSafeFloat(
                    keys.SYSUI_BATTERY_PERCENT_OUT_SIZE_DP,
                    DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP
                ).coerceIn(4f, 24f),

                hideSimAuto = json.optBoolean(keys.SYSUI_ICON_HIDE_SIM_AUTO, false),
                hideSimOne = json.optBoolean(keys.SYSUI_ICON_HIDE_SIM_ONE, false),
                hideSimTwo = json.optBoolean(keys.SYSUI_ICON_HIDE_SIM_TWO, false),
                hideCellularActivity = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_ACTIVITY, false),
                hideCellularType = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_TYPE, false),
                hideCellularVoWifi = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_VO_WIFI, false),
                hideCellularVolte = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_VOLTE, false),
                hideCellularVolteNoService = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_VOLTE_NO_SERVICE, false),
                hideCellularSpeechHd = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_SPEECH_HD, false),
                hideCellularRoamGlobal = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_ROAM_GLOBAL, false),
                hideCellularLargeRoam = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_LARGE_ROAM, false),
                hideCellularSmallRoam = json.optBoolean(keys.SYSUI_ICON_HIDE_CELLULAR_SMALL_ROAM, false),

                hideWifiActivity = json.optBoolean(keys.SYSUI_ICON_HIDE_WIFI_ACTIVITY, false),
                wifiActivityRight = json.optBoolean(keys.SYSUI_ICON_WIFI_ACTIVITY_RIGHT, false),
                hideWifiUnavailable = json.optBoolean(keys.SYSUI_ICON_HIDE_WIFI_UNAVAILABLE, false),
                wifiStandardMode = json.optInt(keys.SYSUI_ICON_WIFI_STANDARD_MODE, 0).coerceIn(0, 3),
                wifiStandardMap = json.optString(keys.SYSUI_ICON_WIFI_STANDARD_MAP, WIFI_STANDARD_MAP_DEFAULT)
                    .ifBlank { WIFI_STANDARD_MAP_DEFAULT },
                wifiCustomPadding = json.optBoolean(keys.SYSUI_ICON_WIFI_CUSTOM_PADDING, false),
                wifiPaddingStartDp = json.optSafeFloat(keys.SYSUI_ICON_WIFI_PADDING_START_DP, 0f).coerceIn(0f, 32f),
                wifiPaddingEndDp = json.optSafeFloat(keys.SYSUI_ICON_WIFI_PADDING_END_DP, 0f).coerceIn(0f, 32f),

                stackedMobileEnabled = json.optBoolean(keys.SYSUI_STACKED_MOBILE_ENABLED, false),
                stackedMobileIconSlot = json.optSlot(keys.SYSUI_STACKED_MOBILE_ICON_SLOT),
                stackedMobileTypeSlot = json.optSlot(keys.SYSUI_STACKED_MOBILE_TYPE_SLOT),
                singleMobileSim1Slot = json.optSlot(keys.SYSUI_SINGLE_MOBILE_SIM1_SLOT),
                singleMobileSim2Slot = json.optSlot(keys.SYSUI_SINGLE_MOBILE_SIM2_SLOT),
                stackedSvgSingleStyle = json.optInt(keys.SYSUI_STACKED_SVG_SINGLE_STYLE, 0).coerceIn(0, 3),
                stackedSvgStackedStyle = json.optInt(keys.SYSUI_STACKED_SVG_STACKED_STYLE, 0).coerceIn(0, 3),
                stackedAlphaFg = json.optSafeFloat(keys.SYSUI_STACKED_ALPHA_FG, 1.0f).coerceIn(0f, 1f),
                stackedAlphaBg = json.optSafeFloat(keys.SYSUI_STACKED_ALPHA_BG, 0.4f).coerceIn(0f, 1f),
                stackedAlphaError = json.optSafeFloat(keys.SYSUI_STACKED_ALPHA_ERROR, 0.2f).coerceIn(0f, 1f),
                stackedScale = json.optSafeFloat(keys.SYSUI_STACKED_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                singleSignalWidthDp = json.optSafeFloat(keys.SYSUI_SINGLE_SIGNAL_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedSignalWidthDp = json.optSafeFloat(keys.SYSUI_STACKED_SIGNAL_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedPaddingStartDp = json.optSafeFloat(keys.SYSUI_STACKED_PADDING_START_DP, 0.0f).coerceIn(0f, 32f),
                stackedPaddingEndDp = json.optSafeFloat(keys.SYSUI_STACKED_PADDING_END_DP, 0.0f).coerceIn(0f, 32f),
                stackedLargeTypeHideDisconnect = json.optBoolean(keys.SYSUI_STACKED_LARGE_TYPE_HIDE_DISCONNECT, false),
                stackedLargeTypeHideWifi = json.optBoolean(keys.SYSUI_STACKED_LARGE_TYPE_HIDE_WIFI, false),
                stackedLargeTypeSizeDp = json.optSafeFloat(
                    keys.SYSUI_STACKED_LARGE_TYPE_SIZE_DP,
                    DEFAULT_LARGE_TYPE_SIZE_DP
                ).coerceIn(4f, 28f),
                stackedLargeTypeWidthDp = json.optSafeFloat(keys.SYSUI_STACKED_LARGE_TYPE_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                stackedLargeTypePaddingStartDp = json.optSafeFloat(keys.SYSUI_STACKED_LARGE_TYPE_PADDING_START_DP, 2.0f)
                    .coerceIn(0f, 32f),
                stackedLargeTypePaddingEndDp = json.optSafeFloat(keys.SYSUI_STACKED_LARGE_TYPE_PADDING_END_DP, 2.0f)
                    .coerceIn(0f, 32f),
                stackedLargeTypeVOffsetDp = json.optSafeFloat(keys.SYSUI_STACKED_LARGE_TYPE_V_OFFSET_DP, 0.0f)
                    .coerceIn(-16f, 16f),
                stackedSmallTypeShowOnStacked = json.optBoolean(keys.SYSUI_STACKED_SMALL_TYPE_SHOW_ON_STACKED, false),
                stackedSmallTypeShowOnSingle = json.optBoolean(keys.SYSUI_STACKED_SMALL_TYPE_SHOW_ON_SINGLE, false),
                stackedSmallTypeShowRoaming = json.optBoolean(keys.SYSUI_STACKED_SMALL_TYPE_SHOW_ROAMING, false),
                stackedSmallTypeSizeDp = json.optSafeFloat(
                    keys.SYSUI_STACKED_SMALL_TYPE_SIZE_DP,
                    DEFAULT_SMALL_TYPE_SIZE_DP
                ).coerceIn(3f, 20f),

                customWifiEnabled = json.optBoolean(keys.SYSUI_CUSTOM_WIFI_ENABLED, false),
                customWifiIconSlot = json.optInt(keys.SYSUI_CUSTOM_WIFI_ICON_SLOT, 1).coerceIn(0, 4),
                customWifiSvgStyle = json.optInt(keys.SYSUI_CUSTOM_WIFI_SVG_STYLE, 0).coerceIn(0, 4),
                customWifiAlphaFg = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_ALPHA_FG, 1.0f).coerceIn(0f, 1f),
                customWifiAlphaBg = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_ALPHA_BG, 0.4f).coerceIn(0f, 1f),
                customWifiScale = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                customWifiWidthDp = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_WIDTH_DP, -1.0f)
                    .coerceAtMost(MAX_SIGNAL_WIDTH_DP),
                customWifiPaddingStartDp = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_PADDING_START_DP, 0.0f)
                    .coerceIn(0f, 32f),
                customWifiPaddingEndDp = json.optSafeFloat(keys.SYSUI_CUSTOM_WIFI_PADDING_END_DP, 0.0f)
                    .coerceIn(0f, 32f),

                netSpeedMode = json.optInt(keys.SYSUI_NET_SPEED_MODE, 0).coerceIn(0, 4),
                netSpeedUnitMode = json.optInt(keys.SYSUI_NET_SPEED_UNIT_MODE, 0).coerceIn(0, 2),
                netSpeedRefreshSeconds = json.optInt(keys.SYSUI_NET_SPEED_REFRESH_SECONDS, 0).coerceIn(0, 6),
                netSpeedScale = json.optSafeFloat(keys.SYSUI_NET_SPEED_SCALE, 1.0f).coerceIn(0.5f, 1.5f),
                netSpeedCustomNumberWeight = json.optBoolean(keys.SYSUI_NET_SPEED_CUSTOM_NUMBER_WEIGHT, false),
                netSpeedNumberWeight = json.optInt(
                    keys.SYSUI_NET_SPEED_NUMBER_WEIGHT,
                    DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),
                netSpeedCustomUnitWeight = json.optBoolean(keys.SYSUI_NET_SPEED_CUSTOM_UNIT_WEIGHT, false),
                netSpeedUnitWeight = json.optInt(
                    keys.SYSUI_NET_SPEED_UNIT_WEIGHT,
                    DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),
                netSpeedCustomSeparateWeight = json.optBoolean(keys.SYSUI_NET_SPEED_CUSTOM_SEPARATE_WEIGHT, false),
                netSpeedSeparateWeight = json.optInt(
                    keys.SYSUI_NET_SPEED_SEPARATE_WEIGHT,
                    DEFAULT_NET_SPEED_FONT_WEIGHT
                ).coerceIn(1, 1000),

                stackedSvgSingleCustom = json.optBoundedSvg(keys.SYSUI_STACKED_SVG_SINGLE_CUSTOM),
                stackedSvgStackedCustom = json.optBoundedSvg(keys.SYSUI_STACKED_SVG_STACKED_CUSTOM),
                customWifiSvgCustom = json.optBoundedSvg(keys.SYSUI_CUSTOM_WIFI_SVG_CUSTOM)
            )
        }

        private fun JSONObject.optBoundedSvg(key: String): String {
            val raw = optString(key, "")
            return if (raw.length <= MAX_CUSTOM_SVG_LENGTH) raw else ""
        }

        private fun JSONObject.optSlot(key: String): Int = optInt(key, 0).coerceIn(0, 4)

        private fun JSONObject.optSafeFloat(key: String, fallback: Float): Float {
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
