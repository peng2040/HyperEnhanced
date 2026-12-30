package com.hyper.enhanced.data.api

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.RelatedGroupId

enum class SuperLyricAcquireMode(val label: String) {
    HOOK("Hook 获取"),
    HOOK_WITH_KUGOU_FALLBACK("Hook 获取 + 酷狗兜底"),
    NETWORK("网络获取")
}

data class SuperLyricMusicAppSpec(
    val packageName: String,
    val displayName: String,
    val acquireMode: SuperLyricAcquireMode
)

data class HostCatalogEntry(
    val packageName: String,
    val displayName: String,
    val keywords: List<String> = emptyList(),
    val relatedGroups: Set<RelatedGroupId> = emptySet(),
    val deConfigSupported: Boolean = false,
    val forceStoppable: Boolean = true,
    val isSystemServer: Boolean = false,
    val isSystemUi: Boolean = false
)

/**
 * Single source of truth for host package identifiers, standalone module packages,
 * health keys, JSON schema keys, and the 14 supported SuperLyric music apps.
 * Eliminates duplicate hardcoding across UI, repository, and environment layers.
 */
object HostCatalogRegistry {
    const val PKG_SELF = "com.hyper.enhanced"
    const val PKG_SELF_PUBLIC = "io.github.peng2040.hyperenhanced"
    val PKG_SELF_PACKAGES: Set<String> = setOf(PKG_SELF, PKG_SELF_PUBLIC)
    const val PKG_SYSTEM = "system"
    const val PKG_SYSTEMUI = "com.android.systemui"
    const val PKG_MIUI_HOME = "com.miui.home"
    const val PKG_CALENDAR = "com.android.calendar"
    const val PKG_XIAOAI = "com.miui.voiceassist"
    const val PKG_DESKCLOCK = "com.android.deskclock"
    const val PKG_SETTINGS = "com.android.settings"
    const val PKG_SECURITY_CENTER = "com.miui.securitycenter"
    const val PKG_XIAOMI_SCANNER = "com.xiaomi.scanner"
    const val PKG_CONTACTS = "com.android.contacts"
    const val PKG_INTENT_RESOLVER = "com.android.intentresolver"
    const val PKG_FANQIE = "com.dragon.read"
    const val PKG_COOLAPK = "com.coolapk.market"
    const val PKG_BILIBILI = "tv.danmaku.bili"

    // Standalone counterpart module packages (for conflict detection)
    const val PKG_PASSKEY_STANDALONE = "io.github.howard20181.hyperpasskey"
    const val PKG_SUPERLYRIC_STANDALONE = "com.hchen.superlyric"
    const val PKG_HYPERHELPER_STANDALONE = "dev.lackluster.mihelper"
    const val PKG_FANQIE_STANDALONE = "dev.operit.fanqiehook"
    const val PKG_COOLAPK_PURIFIER_STANDALONE = "io.github.yylsping.coolapkpurifier"
    const val PKG_BILIBILI_INNOCENT_LAB_STANDALONE = "com.Bilibili_Innocent_Lab.xposedmodule"
    const val PKG_FUCKBILIADS_STANDALONE = "io.github.fesht377.biliads"
    const val PKG_BILIROAMING_STANDALONE = "me.iacn.biliroaming"

    // Group & health keys
    const val KEY_PASSKEY_GROUP = "feature_passkey_group"
    const val KEY_SUPERLYRIC_GROUP = "feature_superlyric_group"
    const val KEY_SUPERLYRIC_SYSTEM_HEALTH = "superlyric:system"
    const val KEY_SYSTEM_MEDIA_VOLUME_HEALTH = "system:media_volume"
    const val KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH = "systemui:media_volume"
    const val KEY_SYSTEMUI_ICONS_HEALTH = "systemui:icons"
    const val KEY_SETTINGS_HEALTH = "settings:google"
    const val KEY_SECURITY_CENTER_TRAFFIC_HEALTH = "securitycenter:traffic"
    const val KEY_CONTACTS_OFFLINE_HEALTH = "contacts:offline"
    const val KEY_INTENT_RESOLVER_SYSTEM_HEALTH = "intentresolver:system"
    const val KEY_INTENT_RESOLVER_UI_HEALTH = "intentresolver:ui"

    // Config & status filenames (delegated to :core:contract)
    const val HOOK_CONFIG_FILENAME = HookConfigKeys.HOOK_CONFIG_FILENAME
    const val HOOK_STATUS_FILENAME = HookConfigKeys.HOOK_STATUS_FILENAME
    const val SYSTEM_HOOK_CONFIG_PATH = HookConfigKeys.SYSTEM_HOOK_CONFIG_PATH

    // XiaoAi music source policy constants
    const val XIAOAI_SMART_PACKAGE = "smart"
    val XIAOAI_OFFICIAL_MUSIC_PACKAGES: Set<String> = setOf(
        "com.miui.player",
        "com.tencent.qqmusic",
        "com.netease.cloudmusic",
        "com.kugou.android",
        "cn.kuwo.player"
    )
    val XIAOAI_EXCLUDED_SYSTEM_PACKAGES: Set<String> = setOf(
        PKG_XIAOAI,
        PKG_SELF,
        PKG_SELF_PUBLIC,
        "com.android.musicfx",
        "com.miui.audioeffect",
        "com.android.soundrecorder",
        "com.miui.soundrecorder",
        PKG_SYSTEMUI,
        "com.android.bluetooth",
        "com.android.telecom",
        "com.android.phone",
        PKG_SETTINGS,
        "com.android.providers.media",
        "com.google.android.providers.media.module",
        "com.miui.video",
        "com.miui.gallery",
        "com.android.fileexplorer"
    )

    // Audited Fanqie version codes
    val FANQIE_AUDITED_VERSION_CODES: Set<Long> = setOf(
        73532L,
        73718L,
        73732L,
        73917L,
        73967L,
        73932L,
        74132L,
        74332L,
        74532L
    )

    // Audited CoolApk version codes (16.6.1 ~ 16.7.5)
    val COOLAPK_AUDITED_VERSION_CODES: Set<Long> = setOf(
        2608212L,
        2609151L,
        2609291L,
        2610162L,
        2610291L,
        2611121L,
        2611261L,
        2612081L
    )

    // 14 supported SuperLyric music apps
    val SUPERLYRIC_MUSIC_APPS: List<SuperLyricMusicAppSpec> = listOf(
        SuperLyricMusicAppSpec("com.apple.android.music", "Apple Music", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("cn.wenyu.bodian", "波点音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.kugou.android", "酷狗音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.kugou.android.lite", "酷狗概念版", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("cn.kuwo.player", "酷我音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("cn.kuwo.kwmusiccar", "酷我音乐车机版", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("cmccwm.mobilemusic", "咪咕音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.miui.player", "小米音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.netease.cloudmusic", "网易云音乐", SuperLyricAcquireMode.NETWORK),
        SuperLyricMusicAppSpec("com.maxmpz.audioplayer", "Poweramp", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.tencent.qqmusic", "QQ 音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.salt.music", "椒盐音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.luna.music", "汽水音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.spotify.music", "Spotify", SuperLyricAcquireMode.NETWORK)
    )

    val SUPERLYRIC_MUSIC_PACKAGES: List<String> = SUPERLYRIC_MUSIC_APPS.map { it.packageName }
    val SUPERLYRIC_MUSIC_PACKAGE_SET: Set<String> = SUPERLYRIC_MUSIC_PACKAGES.toSet()

    val DE_CONFIG_HOST_PACKAGES: Set<String> = setOf(
        PKG_SYSTEMUI,
        PKG_SETTINGS,
        PKG_SECURITY_CENTER,
        PKG_MIUI_HOME,
        PKG_INTENT_RESOLVER
    )

    val CORE_HOSTS: List<HostCatalogEntry> = listOf(
        HostCatalogEntry(
            packageName = PKG_SYSTEM,
            displayName = "系统框架",
            keywords = listOf("system", "android", "通行密钥", "passkey", "音量", "超级歌词", "superlyric"),
            relatedGroups = setOf(RelatedGroupId.PASSKEY, RelatedGroupId.SUPERLYRIC),
            forceStoppable = false,
            isSystemServer = true
        ),
        HostCatalogEntry(
            packageName = PKG_SYSTEMUI,
            displayName = "系统界面",
            keywords = listOf("systemui", "控制中心", "音量", "图标", "状态栏", "电池", "双排信号", "wifi"),
            deConfigSupported = true,
            forceStoppable = false,
            isSystemUi = true
        ),
        HostCatalogEntry(
            packageName = PKG_MIUI_HOME,
            displayName = "系统桌面",
            keywords = listOf("miui home", "预测性返回", "桌面", "手势"),
            deConfigSupported = true
        ),
        HostCatalogEntry(
            packageName = PKG_CALENDAR,
            displayName = "日历",
            keywords = listOf("calendar", "ics", "课表", "合订集", "导出"),
            relatedGroups = setOf(RelatedGroupId.SCHEDULE)
        ),
        HostCatalogEntry(
            packageName = PKG_XIAOAI,
            displayName = "超级小爱",
            keywords = listOf("xiaoai", "小爱", "课表", "音乐源", "教务"),
            relatedGroups = setOf(RelatedGroupId.SCHEDULE)
        ),
        HostCatalogEntry(
            packageName = PKG_DESKCLOCK,
            displayName = "时钟",
            keywords = listOf("deskclock", "闹钟", "早课", "午休", "倒计时"),
            relatedGroups = setOf(RelatedGroupId.SCHEDULE)
        ),
        HostCatalogEntry(
            packageName = PKG_SETTINGS,
            displayName = "系统设置",
            keywords = listOf("settings", "通行密钥", "passkey", "google", "谷歌"),
            relatedGroups = setOf(RelatedGroupId.PASSKEY),
            deConfigSupported = true
        ),
        HostCatalogEntry(
            packageName = PKG_SECURITY_CENTER,
            displayName = "手机管家",
            keywords = listOf("securitycenter", "通行密钥", "网络助手", "流量"),
            relatedGroups = setOf(RelatedGroupId.PASSKEY, RelatedGroupId.SECURITY_CONTACTS),
            deConfigSupported = true
        ),
        HostCatalogEntry(
            packageName = PKG_XIAOMI_SCANNER,
            displayName = "扫一扫",
            keywords = listOf("scanner", "扫码", "fido", "passkey", "通行密钥"),
            relatedGroups = setOf(RelatedGroupId.PASSKEY)
        ),
        HostCatalogEntry(
            packageName = PKG_CONTACTS,
            displayName = "通讯录与拨号",
            keywords = listOf("contacts", "营业厅", "离线", "余额", "套餐"),
            relatedGroups = setOf(RelatedGroupId.SECURITY_CONTACTS)
        ),
        HostCatalogEntry(
            packageName = PKG_INTENT_RESOLVER,
            displayName = "IntentResolver",
            keywords = listOf("intentresolver", "分享", "打开方式", "scheme", "chooser", "resolver"),
            deConfigSupported = true
        ),
        HostCatalogEntry(
            packageName = PKG_FANQIE,
            displayName = "番茄免费小说",
            keywords = listOf("fanqie", "番茄", "广告", "净化", "会员"),
            relatedGroups = emptySet()
        ),
        HostCatalogEntry(
            packageName = PKG_COOLAPK,
            displayName = "酷安",
            keywords = listOf("coolapk", "酷安", "广告", "净化", "热榜", "底栏"),
            relatedGroups = emptySet()
        ),
        HostCatalogEntry(
            packageName = PKG_BILIBILI,
            displayName = "哔哩哔哩",
            keywords = listOf("bilibili", "b站", "哔哩哔哩", "广告", "净化", "开屏"),
            relatedGroups = emptySet()
        )
    )

    val MUSIC_HOST_ENTRIES: List<HostCatalogEntry> = SUPERLYRIC_MUSIC_APPS.map { spec ->
        HostCatalogEntry(
            packageName = spec.packageName,
            displayName = spec.displayName,
            keywords = listOf("歌词", "超级歌词", "superlyric", spec.acquireMode.label),
            relatedGroups = setOf(RelatedGroupId.SUPERLYRIC)
        )
    }

    val ALL_HOSTS: List<HostCatalogEntry> = CORE_HOSTS + MUSIC_HOST_ENTRIES

    private val HOST_BY_PACKAGE: Map<String, HostCatalogEntry> = ALL_HOSTS.associateBy { it.packageName }
    private val MUSIC_BY_PACKAGE: Map<String, SuperLyricMusicAppSpec> = SUPERLYRIC_MUSIC_APPS.associateBy { it.packageName }

    val REGULAR_RESTART_PACKAGES: List<String> = listOf(
        PKG_MIUI_HOME,
        PKG_CALENDAR,
        PKG_XIAOAI,
        PKG_DESKCLOCK,
        PKG_SETTINGS,
        PKG_SECURITY_CENTER,
        PKG_XIAOMI_SCANNER,
        PKG_CONTACTS,
        PKG_INTENT_RESOLVER,
        PKG_FANQIE,
        PKG_COOLAPK,
        PKG_BILIBILI
    ) + SUPERLYRIC_MUSIC_PACKAGES

    val SYNC_TARGET_PACKAGES: List<String> = listOf(PKG_SYSTEMUI) + REGULAR_RESTART_PACKAGES

    val FIRST_PARTY_PACKAGE_SET: Set<String> = linkedSetOf(
        PKG_SYSTEM,
        PKG_SYSTEMUI,
        PKG_MIUI_HOME,
        PKG_CALENDAR,
        PKG_XIAOAI,
        PKG_DESKCLOCK,
        PKG_SETTINGS,
        PKG_SECURITY_CENTER,
        PKG_XIAOMI_SCANNER,
        PKG_CONTACTS,
        PKG_INTENT_RESOLVER
    )

    val FIRST_PARTY_HOSTS: List<HostCatalogEntry> = CORE_HOSTS.filter { it.packageName in FIRST_PARTY_PACKAGE_SET }

    val FIRST_PARTY_REGULAR_RESTART_PACKAGES: List<String> = listOf(
        PKG_MIUI_HOME,
        PKG_CALENDAR,
        PKG_XIAOAI,
        PKG_DESKCLOCK,
        PKG_SETTINGS,
        PKG_SECURITY_CENTER,
        PKG_XIAOMI_SCANNER,
        PKG_CONTACTS,
        PKG_INTENT_RESOLVER
    )

    val FIRST_PARTY_SYNC_TARGET_PACKAGES: List<String> = listOf(PKG_SYSTEMUI) + FIRST_PARTY_REGULAR_RESTART_PACKAGES

    fun hostsForBuild(firstPartyOnly: Boolean): List<HostCatalogEntry> =
        if (firstPartyOnly) FIRST_PARTY_HOSTS else ALL_HOSTS

    fun regularRestartPackagesForBuild(firstPartyOnly: Boolean): List<String> =
        if (firstPartyOnly) FIRST_PARTY_REGULAR_RESTART_PACKAGES else REGULAR_RESTART_PACKAGES

    fun syncTargetPackagesForBuild(firstPartyOnly: Boolean): List<String> =
        if (firstPartyOnly) FIRST_PARTY_SYNC_TARGET_PACKAGES else SYNC_TARGET_PACKAGES

    fun findHost(packageName: String): HostCatalogEntry? = HOST_BY_PACKAGE[packageName]

    fun findMusicApp(packageName: String): SuperLyricMusicAppSpec? = MUSIC_BY_PACKAGE[packageName]

    fun isMusicApp(packageName: String): Boolean = packageName in MUSIC_BY_PACKAGE

    fun isForceStoppable(packageName: String): Boolean =
        packageName != PKG_SYSTEM && packageName != PKG_SYSTEMUI && packageName != "android" && packageName !in PKG_SELF_PACKAGES

    /**
     * Exact JSON key constants shared between HostConfigJsonCodec and Hook consumers.
     */
    object HookJsonKeys {
        const val GLOBAL_ENABLED = HookConfigKeys.KEY_GLOBAL_ENABLED
        const val SYSTEM_MASTER_ENABLED = "systemMasterEnabled"
        const val SYSTEM_MEDIA_VOLUME_STEPS_ENABLED = "systemMediaVolumeStepsEnabled"
        const val SYSTEM_MEDIA_VOLUME_STEPS = "systemMediaVolumeSteps"
        const val SYSTEM_MEDIA_VOLUME_SYNC_CONTROL_CENTER = "systemMediaVolumeSyncControlCenter"
        const val CALENDAR_MASTER_ENABLED = "calendarMasterEnabled"
        const val XIAOAI_MASTER_ENABLED = "xiaoAiMasterEnabled"
        const val DESKCLOCK_MASTER_ENABLED = "deskClockMasterEnabled"
        const val PASSKEY_MASTER_ENABLED = "passkeyMasterEnabled"
        const val PASSKEY_SYSTEM_SERVER = "passkeySystemServer"
        const val PASSKEY_SETTINGS = "passkeySettings"
        const val PASSKEY_SECURITY_CENTER = "passkeySecurityCenter"
        const val PASSKEY_SCANNER = "passkeyScanner"
        const val SUPERLYRIC_MASTER_ENABLED = "superLyricMasterEnabled"
        const val SUPERLYRIC_SYSTEM_SERVICE_ENABLED = "superLyricSystemServiceEnabled"
        const val SUPERLYRIC_DISABLED_APPS = "superLyricDisabledApps"
        const val SUPERLYRIC_LOG_LEVEL = "superLyricLogLevel"
        const val SUPERLYRIC_DEXKIT_CACHE_VERSION = "superLyricDexKitCacheVersion"
        const val SETTINGS_MASTER_ENABLED = "settingsMasterEnabled"
        const val SETTINGS_SHOW_GOOGLE_ENTRY = "settingsShowGoogleEntry"
        const val MIUI_HOME_MASTER_ENABLED = "miuiHomeMasterEnabled"
        const val MIUI_HOME_FIX_PREDICTIVE_BACK = "miuiHomeFixPredictiveBack"
        const val MIUI_HOME_PREDICTIVE_BACK_DISTANCE_DP = "miuiHomePredictiveBackDistanceDp"
        const val MIUI_HOME_PREDICTIVE_BACK_CURVE_PERCENT = "miuiHomePredictiveBackCurvePercent"
        const val SECURITY_CENTER_MASTER_ENABLED = "securityCenterMasterEnabled"
        const val SECURITY_CENTER_RESTORE_NETWORK_ASSISTANT = "securityCenterRestoreNetworkAssistant"
        const val CONTACTS_MASTER_ENABLED = "contactsMasterEnabled"
        const val CONTACTS_BLOCK_BUSINESS_HALL_ADS = "contactsBlockBusinessHallAds"
        const val CONTACTS_DISABLE_OFFLINE_CONFIG = "contactsDisableOfflineConfig"
        const val FANQIE_MASTER_ENABLED = "fanqieMasterEnabled"
        const val FANQIE_BLOCK_ADS = "fanqieBlockAds"
        const val FANQIE_PURIFY_UI = "fanqiePurifyUi"
        const val FANQIE_UNLOCK_LOCAL_VIP = "fanqieUnlockLocalVip"
        const val FANQIE_ANTI_DETECT = "fanqieAntiDetect"
        const val CALENDAR_INJECT_ICS_IMPORT = "calendarInjectIcsImport"
        const val CALENDAR_INJECT_PRESETS = "calendarInjectPresets"
        const val CALENDAR_INJECT_EXPORT = "calendarInjectExport"
        const val XIAOAI_REVIVE_ACADEMIC_IMPORT = "xiaoAiReviveAcademicImport"
        const val XIAOAI_TAKEOVER_COURSE_REMINDER = "xiaoAiTakeoverCourseReminder"
        const val XIAOAI_HIDE_MUSIC_ADS = "xiaoAiHideMusicAds"
        const val XIAOAI_CUSTOM_MUSIC_SOURCES = "xiaoAiCustomMusicSources"
        const val XIAOAI_MUSIC_INCLUDE_PACKAGES = "xiaoAiMusicIncludePackages"
        const val XIAOAI_MUSIC_EXCLUDE_PACKAGES = "xiaoAiMusicExcludePackages"
        const val DESKCLOCK_INJECT_ALARM_CONTROL = "deskClockInjectAlarmControl"
        const val DESKCLOCK_SHOW_MANAGED_ALARM_HINT = "deskClockShowManagedAlarmHint"

        // Host verbose log auto-expiration (Developer Options)
        const val HOST_VERBOSE_LOG_ENABLED = "hostVerboseLogEnabled"
        const val HOST_VERBOSE_LOG_EXPIRES_AT_MS = "hostVerboseLogExpiresAtMs"

        // SystemUI Icon Tuner & Customizer (`:features:systemui-icons`)
        const val SYSTEMUI_MASTER_ENABLED = "systemUiMasterEnabled"
        const val SYSUI_ICON_IGNORE_SYS_SETTINGS = "sysUiIconIgnoreSysSettings"
        const val SYSUI_ICON_PRIVACY_PROMPT_MODE = "sysUiIconPrivacyPromptMode"
        const val SYSUI_ICON_POSITION_MODE = "sysUiIconPositionMode"
        const val SYSUI_ICON_POSITION_CUSTOM = "sysUiIconPositionCustom"
        const val SYSUI_ICON_POSITION_REORDER = "sysUiIconPositionReorder"
        const val SYSUI_ICON_SLOT_NO_SIM = "sysUiIconSlotNoSim"
        const val SYSUI_ICON_SLOT_AIRPLANE = "sysUiIconSlotAirplane"
        const val SYSUI_ICON_SLOT_WIFI = "sysUiIconSlotWifi"
        const val SYSUI_ICON_SLOT_HOTSPOT = "sysUiIconSlotHotspot"
        const val SYSUI_ICON_SLOT_VPN = "sysUiIconSlotVpn"
        const val SYSUI_ICON_SLOT_NET_SPEED = "sysUiIconSlotNetSpeed"
        const val SYSUI_ICON_SLOT_BLUETOOTH = "sysUiIconSlotBluetooth"
        const val SYSUI_ICON_SLOT_BLUETOOTH_BATTERY = "sysUiIconSlotBluetoothBattery"
        const val SYSUI_ICON_SLOT_HANDLE_BATTERY = "sysUiIconSlotHandleBattery"
        const val SYSUI_ICON_SLOT_NFC = "sysUiIconSlotNfc"
        const val SYSUI_ICON_SLOT_HEADSET = "sysUiIconSlotHeadset"
        const val SYSUI_ICON_SLOT_LOCATION = "sysUiIconSlotLocation"
        const val SYSUI_ICON_SLOT_WIRELESS_HEADSET = "sysUiIconSlotWirelessHeadset"
        const val SYSUI_ICON_SLOT_PHONE = "sysUiIconSlotPhone"
        const val SYSUI_ICON_SLOT_PAD = "sysUiIconSlotPad"
        const val SYSUI_ICON_SLOT_PC = "sysUiIconSlotPc"
        const val SYSUI_ICON_SLOT_SOUND_BOX_GROUP = "sysUiIconSlotSoundBoxGroup"
        const val SYSUI_ICON_SLOT_STEREO = "sysUiIconSlotStereo"
        const val SYSUI_ICON_SLOT_SOUND_BOX_SCREEN = "sysUiIconSlotSoundBoxScreen"
        const val SYSUI_ICON_SLOT_SOUND_BOX = "sysUiIconSlotSoundBox"
        const val SYSUI_ICON_SLOT_TV = "sysUiIconSlotTv"
        const val SYSUI_ICON_SLOT_GLASSES = "sysUiIconSlotGlasses"
        const val SYSUI_ICON_SLOT_CAR = "sysUiIconSlotCar"
        const val SYSUI_ICON_SLOT_CAMERA = "sysUiIconSlotCamera"
        const val SYSUI_ICON_SLOT_DIST_COMPUTE = "sysUiIconSlotDistCompute"
        const val SYSUI_ICON_SLOT_ALARM_CLOCK = "sysUiIconSlotAlarmClock"
        const val SYSUI_ICON_SLOT_ZEN = "sysUiIconSlotZen"
        const val SYSUI_ICON_SLOT_VOLUME = "sysUiIconSlotVolume"
        const val SYSUI_ICON_SLOT_SECOND_SPACE = "sysUiIconSlotSecondSpace"
        const val SYSUI_ICON_COMPOUND_MODE = "sysUiIconCompoundMode"
        const val SYSUI_ICON_COMPOUND_ALARM = "sysUiIconCompoundAlarm"
        const val SYSUI_ICON_COMPOUND_ZEN = "sysUiIconCompoundZen"
        const val SYSUI_ICON_COMPOUND_LOCATION = "sysUiIconCompoundLocation"
        const val SYSUI_ICON_COMPOUND_VOLUME = "sysUiIconCompoundVolume"
        const val SYSUI_ICON_COMPOUND_PRIORITY = "sysUiIconCompoundPriority"
        const val SYSUI_ICON_LEFT_CONTAINER_MODE = "sysUiIconLeftContainerMode"
        const val SYSUI_ICON_LEFT_EXT_BLOCK_LIST = "sysUiIconLeftExtBlockList"
        const val SYSUI_ICON_LEFT_COMPOUND_ICON = "sysUiIconLeftCompoundIcon"
        const val SYSUI_ICON_LEFT_LOCATION = "sysUiIconLeftLocation"
        const val SYSUI_ICON_LEFT_ALARM_CLOCK = "sysUiIconLeftAlarmClock"
        const val SYSUI_ICON_LEFT_ZEN = "sysUiIconLeftZen"
        const val SYSUI_ICON_LEFT_VOLUME = "sysUiIconLeftVolume"
        const val SYSUI_ICON_LEFT_HOTSPOT = "sysUiIconLeftHotspot"
        const val SYSUI_ICON_LEFT_NET_SPEED = "sysUiIconLeftNetSpeed"
        const val SYSUI_BATTERY_STYLE_BAR = "sysUiBatteryStyleBar"
        const val SYSUI_BATTERY_STYLE_CC = "sysUiBatteryStyleCc"
        const val SYSUI_BATTERY_HIDE_CHARGE_OUT = "sysUiBatteryHideChargeOut"
        const val SYSUI_BATTERY_PERCENT_MARK_STYLE = "sysUiBatteryPercentMarkStyle"
        const val SYSUI_BATTERY_CUSTOM_PADDING = "sysUiBatteryCustomPadding"
        const val SYSUI_BATTERY_PADDING_START_DP = "sysUiBatteryPaddingStartDp"
        const val SYSUI_BATTERY_PADDING_END_DP = "sysUiBatteryPaddingEndDp"
        const val SYSUI_BATTERY_CUSTOM_PERCENT_IN_SIZE = "sysUiBatteryCustomPercentInSize"
        const val SYSUI_BATTERY_PERCENT_IN_SIZE_DP = "sysUiBatteryPercentInSizeDp"
        const val SYSUI_BATTERY_CUSTOM_PERCENT_OUT_SIZE = "sysUiBatteryCustomPercentOutSize"
        const val SYSUI_BATTERY_PERCENT_OUT_SIZE_DP = "sysUiBatteryPercentOutSizeDp"
        const val SYSUI_ICON_HIDE_SIM_AUTO = "sysUiIconHideSimAuto"
        const val SYSUI_ICON_HIDE_SIM_ONE = "sysUiIconHideSimOne"
        const val SYSUI_ICON_HIDE_SIM_TWO = "sysUiIconHideSimTwo"
        const val SYSUI_ICON_HIDE_CELLULAR_ACTIVITY = "sysUiIconHideCellularActivity"
        const val SYSUI_ICON_HIDE_CELLULAR_TYPE = "sysUiIconHideCellularType"
        const val SYSUI_ICON_HIDE_CELLULAR_VO_WIFI = "sysUiIconHideCellularVoWifi"
        const val SYSUI_ICON_HIDE_CELLULAR_VOLTE = "sysUiIconHideCellularVolte"
        const val SYSUI_ICON_HIDE_CELLULAR_VOLTE_NO_SERVICE = "sysUiIconHideCellularVolteNoService"
        const val SYSUI_ICON_HIDE_CELLULAR_SPEECH_HD = "sysUiIconHideCellularSpeechHd"
        const val SYSUI_ICON_HIDE_CELLULAR_ROAM_GLOBAL = "sysUiIconHideCellularRoamGlobal"
        const val SYSUI_ICON_HIDE_CELLULAR_LARGE_ROAM = "sysUiIconHideCellularLargeRoam"
        const val SYSUI_ICON_HIDE_CELLULAR_SMALL_ROAM = "sysUiIconHideCellularSmallRoam"
        const val SYSUI_ICON_HIDE_WIFI_ACTIVITY = "sysUiIconHideWifiActivity"
        const val SYSUI_ICON_WIFI_ACTIVITY_RIGHT = "sysUiIconWifiActivityRight"
        const val SYSUI_ICON_HIDE_WIFI_UNAVAILABLE = "sysUiIconHideWifiUnavailable"
        const val SYSUI_ICON_WIFI_STANDARD_MODE = "sysUiIconWifiStandardMode"
        const val SYSUI_ICON_WIFI_STANDARD_MAP = "sysUiIconWifiStandardMap"
        const val SYSUI_ICON_WIFI_CUSTOM_PADDING = "sysUiIconWifiCustomPadding"
        const val SYSUI_ICON_WIFI_PADDING_START_DP = "sysUiIconWifiPaddingStartDp"
        const val SYSUI_ICON_WIFI_PADDING_END_DP = "sysUiIconWifiPaddingEndDp"
        const val SYSUI_STACKED_MOBILE_ENABLED = "sysUiStackedMobileEnabled"
        const val SYSUI_STACKED_MOBILE_ICON_SLOT = "sysUiStackedMobileIconSlot"
        const val SYSUI_STACKED_MOBILE_TYPE_SLOT = "sysUiStackedMobileTypeSlot"
        const val SYSUI_SINGLE_MOBILE_SIM1_SLOT = "sysUiSingleMobileSim1Slot"
        const val SYSUI_SINGLE_MOBILE_SIM2_SLOT = "sysUiSingleMobileSim2Slot"
        const val SYSUI_STACKED_SVG_SINGLE_STYLE = "sysUiStackedSvgSingleStyle"
        const val SYSUI_STACKED_SVG_STACKED_STYLE = "sysUiStackedSvgStackedStyle"
        const val SYSUI_STACKED_ALPHA_FG = "sysUiStackedAlphaFg"
        const val SYSUI_STACKED_ALPHA_BG = "sysUiStackedAlphaBg"
        const val SYSUI_STACKED_ALPHA_ERROR = "sysUiStackedAlphaError"
        const val SYSUI_STACKED_SCALE = "sysUiStackedScale"
        const val SYSUI_SINGLE_SIGNAL_WIDTH_DP = "sysUiSingleSignalWidthDp"
        const val SYSUI_STACKED_SIGNAL_WIDTH_DP = "sysUiStackedSignalWidthDp"
        const val SYSUI_STACKED_PADDING_START_DP = "sysUiStackedPaddingStartDp"
        const val SYSUI_STACKED_PADDING_END_DP = "sysUiStackedPaddingEndDp"
        const val SYSUI_STACKED_LARGE_TYPE_HIDE_DISCONNECT = "sysUiStackedLargeTypeHideDisconnect"
        const val SYSUI_STACKED_LARGE_TYPE_HIDE_WIFI = "sysUiStackedLargeTypeHideWifi"
        const val SYSUI_STACKED_LARGE_TYPE_SIZE_DP = "sysUiStackedLargeTypeSizeDp"
        const val SYSUI_STACKED_LARGE_TYPE_WIDTH_DP = "sysUiStackedLargeTypeWidthDp"
        const val SYSUI_STACKED_LARGE_TYPE_PADDING_START_DP = "sysUiStackedLargeTypePaddingStartDp"
        const val SYSUI_STACKED_LARGE_TYPE_PADDING_END_DP = "sysUiStackedLargeTypePaddingEndDp"
        const val SYSUI_STACKED_LARGE_TYPE_V_OFFSET_DP = "sysUiStackedLargeTypeVOffsetDp"
        const val SYSUI_STACKED_SMALL_TYPE_SHOW_ON_STACKED = "sysUiStackedSmallTypeShowOnStacked"
        const val SYSUI_STACKED_SMALL_TYPE_SHOW_ON_SINGLE = "sysUiStackedSmallTypeShowOnSingle"
        const val SYSUI_STACKED_SMALL_TYPE_SHOW_ROAMING = "sysUiStackedSmallTypeShowRoaming"
        const val SYSUI_STACKED_SMALL_TYPE_SIZE_DP = "sysUiStackedSmallTypeSizeDp"
        const val SYSUI_CUSTOM_WIFI_ENABLED = "sysUiCustomWifiEnabled"
        const val SYSUI_CUSTOM_WIFI_ICON_SLOT = "sysUiCustomWifiIconSlot"
        const val SYSUI_CUSTOM_WIFI_SVG_STYLE = "sysUiCustomWifiSvgStyle"
        const val SYSUI_CUSTOM_WIFI_ALPHA_FG = "sysUiCustomWifiAlphaFg"
        const val SYSUI_CUSTOM_WIFI_ALPHA_BG = "sysUiCustomWifiAlphaBg"
        const val SYSUI_CUSTOM_WIFI_SCALE = "sysUiCustomWifiScale"
        const val SYSUI_CUSTOM_WIFI_WIDTH_DP = "sysUiCustomWifiWidthDp"
        const val SYSUI_CUSTOM_WIFI_PADDING_START_DP = "sysUiCustomWifiPaddingStartDp"
        const val SYSUI_CUSTOM_WIFI_PADDING_END_DP = "sysUiCustomWifiPaddingEndDp"
        const val SYSUI_NET_SPEED_MODE = "sysUiNetSpeedMode"
        const val SYSUI_NET_SPEED_UNIT_MODE = "sysUiNetSpeedUnitMode"
        const val SYSUI_NET_SPEED_REFRESH_SECONDS = "sysUiNetSpeedRefreshSeconds"
        const val SYSUI_NET_SPEED_SCALE = "sysUiNetSpeedScale"
        const val SYSUI_NET_SPEED_CUSTOM_NUMBER_WEIGHT = "sysUiNetSpeedCustomNumberWeight"
        const val SYSUI_NET_SPEED_NUMBER_WEIGHT = "sysUiNetSpeedNumberWeight"
        const val SYSUI_NET_SPEED_CUSTOM_UNIT_WEIGHT = "sysUiNetSpeedCustomUnitWeight"
        const val SYSUI_NET_SPEED_UNIT_WEIGHT = "sysUiNetSpeedUnitWeight"
        const val SYSUI_NET_SPEED_CUSTOM_SEPARATE_WEIGHT = "sysUiNetSpeedCustomSeparateWeight"
        const val SYSUI_NET_SPEED_SEPARATE_WEIGHT = "sysUiNetSpeedSeparateWeight"
        const val SYSUI_STACKED_SVG_SINGLE_CUSTOM = "sysUiStackedSvgSingleCustom"
        const val SYSUI_STACKED_SVG_STACKED_CUSTOM = "sysUiStackedSvgStackedCustom"
        const val SYSUI_CUSTOM_WIFI_SVG_CUSTOM = "sysUiCustomWifiSvgCustom"

        // CoolApk ad-purifier (`:features:coolapk`)
        const val COOLAPK_MASTER_ENABLED = "coolapkMasterEnabled"
        const val COOLAPK_REMOVE_SPLASH_ADS = "coolapkRemoveSplashAds"
        const val COOLAPK_REMOVE_FEED_SPONSOR = "coolapkRemoveFeedSponsor"
        const val COOLAPK_REMOVE_REPLY_SPONSOR = "coolapkRemoveReplySponsor"
        const val COOLAPK_REMOVE_DETAIL_SPONSOR = "coolapkRemoveDetailSponsor"
        const val COOLAPK_REMOVE_RELATED_DATA = "coolapkRemoveRelatedData"
        const val COOLAPK_REMOVE_SAME_TOPIC_FEED = "coolapkRemoveSameTopicFeed"
        const val COOLAPK_REMOVE_TOPIC_DEVICE_RECOMMEND = "coolapkRemoveTopicDeviceRecommend"
        const val COOLAPK_REMOVE_AUTO_COMMENT = "coolapkRemoveAutoComment"
        const val COOLAPK_REMOVE_SEARCH_HOT_WORDS = "coolapkRemoveSearchHotWords"
        const val COOLAPK_REMOVE_SEARCH_HOT_RANKINGS = "coolapkRemoveSearchHotRankings"
        const val COOLAPK_BLOCK_SELF_UPDATE = "coolapkBlockSelfUpdate"
        const val COOLAPK_HIDDEN_BOTTOM_NAV_MASK = "coolapkHiddenBottomNavMask"

        // Bilibili ad-purifier (`:features:bilibili`)
        const val BILIBILI_MASTER_ENABLED = "bilibiliMasterEnabled"
        const val BILIBILI_REMOVE_SPLASH_ADS = "bilibiliRemoveSplashAds"
        const val BILIBILI_REMOVE_FEED_ADS = "bilibiliRemoveFeedAds"
        const val BILIBILI_REMOVE_DYNAMIC_SEARCH_ADS = "bilibiliRemoveDynamicSearchAds"
        const val BILIBILI_REMOVE_PLAYER_DETAIL_ADS = "bilibiliRemovePlayerDetailAds"

        // IntentResolver & Scheme manager (`:features:intentresolver`)
        const val INTENT_RESOLVER_MASTER_ENABLED = "intentResolverMasterEnabled"
        const val INTENT_RESOLVER_BYPASS_APP_LINK_VERIFY = "intentResolverBypassAppLinkVerify"
        const val INTENT_RESOLVER_BYPASS_FORCE_MI_APP_STORE = "intentResolverBypassForceMiAppStore"
        const val INTENT_RESOLVER_STRIP_TRACKING_PARAMS = "intentResolverStripTrackingParams"
        const val INTENT_RESOLVER_BYPASS_WAKE_PATH = "intentResolverBypassWakePath"
        const val INTENT_RESOLVER_HIDDEN_SHARE_PACKAGES = "intentResolverHiddenSharePackages"
        const val INTENT_RESOLVER_HIDDEN_OPEN_PACKAGES = "intentResolverHiddenOpenPackages"
        const val INTENT_RESOLVER_ALLOW_PROTECTED_SCHEMES = "intentResolverAllowProtectedSchemes"
        const val INTENT_RESOLVER_SCHEME_RULES = "intentResolverSchemeRules"
        const val INTENT_RESOLVER_UI_HIDE_MISHARE = "intentResolverUiHideMiShare"
        const val INTENT_RESOLVER_UI_HIDE_DIRECT_SHARE = "intentResolverUiHideDirectShare"
        const val INTENT_RESOLVER_UI_HIDE_RESOLVER_RECOMMEND = "intentResolverUiHideResolverRecommend"
        const val INTENT_RESOLVER_UI_HIDE_TAP_SHARE = "intentResolverUiHideTapShare"
        const val INTENT_RESOLVER_UI_DISABLE_MI_APP_STORE_INTERCEPT = "intentResolverUiDisableMiAppStoreIntercept"
        const val INTENT_RESOLVER_UI_USE_AOSP_STYLE = "intentResolverUiUseAospStyle"
        const val INTENT_RESOLVER_UI_EXPAND_ALL_APPS = "intentResolverUiExpandAllApps"
        const val INTENT_RESOLVER_UI_DISABLE_AUTO_LAUNCH_SINGLE = "intentResolverUiDisableAutoLaunchSingle"
        const val INTENT_RESOLVER_UI_SHOW_TARGET_PACKAGE_INFO = "intentResolverUiShowTargetPackageInfo"
        const val INTENT_RESOLVER_UI_SHOW_INTENT_DEBUG_BANNER = "intentResolverUiShowIntentDebugBanner"
        const val INTENT_RESOLVER_UI_PINNED_PACKAGES = "intentResolverUiPinnedPackages"
    }
}
