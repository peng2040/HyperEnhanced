package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Alarm
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.symbol.VariableSymbol

enum class SystemFeatureGroup(val title: String) {
    VISUAL_INTERACTION("视觉与交互"),
    SYSTEM_SECURITY("系统与安全"),
    PRODUCTIVITY_EXT("效率与扩展")
}

object SystemFeatureIds {
    const val SYSTEM_UI_ICONS = "systemui_icons"
    const val HOME_GESTURE = "home_gesture"
    const val SYSTEM_TWEAKS = "system_tweaks"
    const val INTENT_RESOLVER = "intent_resolver"
    const val PASSKEY = "passkey"
    const val SYSTEM_PURIFY = "system_purify"
    const val SCHEDULE_REMINDER = "schedule_reminder"
    const val SUPER_LYRIC = "super_lyric"
    const val XIAOAI_MCP = "xiaoai_mcp"
    const val FINGERPRINT_CALIBRATION = "fingerprint_calibration"

    val ALL: List<String> = listOf(
        SYSTEM_UI_ICONS,
        HOME_GESTURE,
        SYSTEM_TWEAKS,
        INTENT_RESOLVER,
        PASSKEY,
        SYSTEM_PURIFY,
        SCHEDULE_REMINDER,
        SUPER_LYRIC,
        XIAOAI_MCP,
        FINGERPRINT_CALIBRATION
    )
}

data class SystemFeatureEntry(
    val featureId: String,
    val group: SystemFeatureGroup,
    val displayName: String,
    val subtitle: String,
    val scopePackages: List<String>,
    val keywords: String,
    val badgeText: String,
    val badgeState: HookBadgeState,
    val symbol: VariableSymbol,
    val failureSummary: String? = null,
    val isPlaceholder: Boolean = false
)

fun systemFeatureDisplayName(featureId: String): String = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> "系统图标美化"
    SystemFeatureIds.HOME_GESTURE -> "桌面与返回手势"
    SystemFeatureIds.SYSTEM_TWEAKS -> "系统交互与微调"
    SystemFeatureIds.INTENT_RESOLVER -> "IntentResolver 与 Scheme 管控"
    SystemFeatureIds.PASSKEY -> "通行密钥增强"
    SystemFeatureIds.SYSTEM_PURIFY -> "系统应用净化与恢复"
    SystemFeatureIds.SCHEDULE_REMINDER -> "课程表与提醒联动"
    SystemFeatureIds.SUPER_LYRIC -> "超级歌词服务"
    SystemFeatureIds.XIAOAI_MCP -> "超级小爱 MCP 服务"
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> "超声波指纹校准"
    else -> featureId
}

fun systemFeatureGroup(featureId: String): SystemFeatureGroup = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS,
    SystemFeatureIds.HOME_GESTURE,
    SystemFeatureIds.SYSTEM_TWEAKS -> SystemFeatureGroup.VISUAL_INTERACTION
    SystemFeatureIds.INTENT_RESOLVER,
    SystemFeatureIds.PASSKEY,
    SystemFeatureIds.SYSTEM_PURIFY,
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> SystemFeatureGroup.SYSTEM_SECURITY
    SystemFeatureIds.SCHEDULE_REMINDER,
    SystemFeatureIds.SUPER_LYRIC,
    SystemFeatureIds.XIAOAI_MCP -> SystemFeatureGroup.PRODUCTIVITY_EXT
    else -> SystemFeatureGroup.SYSTEM_SECURITY
}

fun systemFeatureSymbol(featureId: String): VariableSymbol = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> MiuixIcons.Symbol.Theme
    SystemFeatureIds.HOME_GESTURE -> MiuixIcons.Symbol.HomeScreen
    SystemFeatureIds.SYSTEM_TWEAKS -> MiuixIcons.Symbol.Tune
    SystemFeatureIds.INTENT_RESOLVER -> MiuixIcons.Symbol.Link
    SystemFeatureIds.PASSKEY -> MiuixIcons.Symbol.Key
    SystemFeatureIds.SYSTEM_PURIFY -> MiuixIcons.Symbol.Filter
    SystemFeatureIds.SCHEDULE_REMINDER -> MiuixIcons.Symbol.Alarm
    SystemFeatureIds.SUPER_LYRIC -> MiuixIcons.Symbol.Music1
    SystemFeatureIds.XIAOAI_MCP -> MiuixIcons.Symbol.Link
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> MiuixIcons.Symbol.Key
    else -> MiuixIcons.Symbol.Key
}

fun systemFeatureScopePackages(featureId: String): List<String> = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> listOf(HostCatalogRegistry.PKG_SYSTEMUI)
    SystemFeatureIds.HOME_GESTURE -> listOf(HostCatalogRegistry.PKG_MIUI_HOME)
    SystemFeatureIds.SYSTEM_TWEAKS -> listOf(
        HostCatalogRegistry.PKG_SYSTEM,
        HostCatalogRegistry.PKG_SYSTEMUI,
        HostCatalogRegistry.PKG_SETTINGS
    )
    SystemFeatureIds.INTENT_RESOLVER -> listOf(
        HostCatalogRegistry.PKG_SYSTEM,
        HostCatalogRegistry.PKG_INTENT_RESOLVER
    )
    SystemFeatureIds.PASSKEY -> listOf(
        HostCatalogRegistry.PKG_SYSTEM,
        HostCatalogRegistry.PKG_SETTINGS,
        HostCatalogRegistry.PKG_SECURITY_CENTER,
        HostCatalogRegistry.PKG_XIAOMI_SCANNER
    )
    SystemFeatureIds.SYSTEM_PURIFY -> listOf(
        HostCatalogRegistry.PKG_SECURITY_CENTER,
        HostCatalogRegistry.PKG_CONTACTS,
        HostCatalogRegistry.PKG_XIAOAI
    )
    SystemFeatureIds.SCHEDULE_REMINDER -> listOf(
        HostCatalogRegistry.PKG_CALENDAR,
        HostCatalogRegistry.PKG_XIAOAI,
        HostCatalogRegistry.PKG_DESKCLOCK
    )
    SystemFeatureIds.SUPER_LYRIC -> listOf(HostCatalogRegistry.PKG_SYSTEM)
    SystemFeatureIds.XIAOAI_MCP -> listOf(HostCatalogRegistry.PKG_XIAOAI)
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> emptyList()
    else -> emptyList()
}

fun systemFeatureMasterEnabled(featureId: String, prefs: ModulePreferences): Boolean = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> prefs.systemUiIcons.systemUiMasterEnabled
    SystemFeatureIds.HOME_GESTURE -> prefs.miuiHomeMasterEnabled
    SystemFeatureIds.SYSTEM_TWEAKS -> prefs.systemTweaksMasterEnabled
    SystemFeatureIds.INTENT_RESOLVER -> prefs.intentResolver.intentResolverMasterEnabled
    SystemFeatureIds.PASSKEY -> prefs.passkeyMasterEnabled
    SystemFeatureIds.SYSTEM_PURIFY -> prefs.systemPurifyMasterEnabled
    SystemFeatureIds.SCHEDULE_REMINDER -> prefs.scheduleMasterEnabled
    SystemFeatureIds.SUPER_LYRIC -> prefs.superLyricMasterEnabled
    SystemFeatureIds.XIAOAI_MCP -> true
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> true
    else -> false
}

fun withSystemFeatureMasterEnabled(
    featureId: String,
    prefs: ModulePreferences,
    enabled: Boolean
): ModulePreferences = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS ->
        prefs.withSystemUiIcons(prefs.systemUiIcons.copy(systemUiMasterEnabled = enabled))
    SystemFeatureIds.HOME_GESTURE ->
        prefs.copy(miuiHomeMasterEnabled = enabled)
    SystemFeatureIds.SYSTEM_TWEAKS ->
        prefs.copy(systemTweaksMasterEnabled = enabled)
    SystemFeatureIds.INTENT_RESOLVER ->
        prefs.withIntentResolver(prefs.intentResolver.copy(intentResolverMasterEnabled = enabled))
    SystemFeatureIds.PASSKEY ->
        prefs.copy(passkeyMasterEnabled = enabled)
    SystemFeatureIds.SYSTEM_PURIFY ->
        prefs.copy(systemPurifyMasterEnabled = enabled)
    SystemFeatureIds.SCHEDULE_REMINDER ->
        prefs.copy(scheduleMasterEnabled = enabled)
    SystemFeatureIds.SUPER_LYRIC ->
        prefs.copy(superLyricMasterEnabled = enabled)
    SystemFeatureIds.XIAOAI_MCP -> prefs
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> prefs
    else -> prefs
}

fun totalSystemFeatureCount(featureId: String): Int = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> 3
    SystemFeatureIds.HOME_GESTURE -> 1
    SystemFeatureIds.SYSTEM_TWEAKS -> 2
    SystemFeatureIds.INTENT_RESOLVER -> 18
    SystemFeatureIds.PASSKEY -> 4
    SystemFeatureIds.SYSTEM_PURIFY -> 5
    SystemFeatureIds.SCHEDULE_REMINDER -> 7
    SystemFeatureIds.SUPER_LYRIC -> 1
    SystemFeatureIds.XIAOAI_MCP -> 1
    SystemFeatureIds.FINGERPRINT_CALIBRATION -> 1
    else -> 0
}

fun countSystemFeatureActive(
    featureId: String,
    prefs: ModulePreferences,
    env: HostEnvironmentSnapshot? = null
): Int {
    if (!prefs.globalEnabled) return 0
    return when (featureId) {
        SystemFeatureIds.SYSTEM_UI_ICONS ->
            if (prefs.systemUiIcons.systemUiMasterEnabled) prefs.systemUiIcons.activeGroupCount() else 0
        SystemFeatureIds.HOME_GESTURE ->
            if (prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack && (env == null || env.miuiHomeVersion.isNotBlank())) 1 else 0
        SystemFeatureIds.SYSTEM_TWEAKS ->
            if (!prefs.systemTweaksMasterEnabled) 0
            else {
                var count = 0
                if (prefs.systemMasterEnabled && prefs.systemMediaVolumeStepsEnabled) count++
                if (prefs.settingsMasterEnabled && prefs.settingsShowGoogleEntry && (env == null || env.settingsVersion.isNotBlank())) count++
                count
            }
        SystemFeatureIds.INTENT_RESOLVER ->
            if (prefs.intentResolver.intentResolverMasterEnabled) prefs.intentResolver.activeFeatureCount() else 0
        SystemFeatureIds.PASSKEY ->
            if (!prefs.passkeyMasterEnabled) 0
            else {
                var count = 0
                if (prefs.systemMasterEnabled && prefs.passkeySystemServer) count++
                if (prefs.settingsMasterEnabled && prefs.passkeySettings && (env == null || env.settingsVersion.isNotBlank())) count++
                if (prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter && (env == null || env.securityCenterVersion.isNotBlank())) count++
                if (prefs.scannerMasterEnabled && prefs.passkeyScanner && (env == null || env.scannerVersion.isNotBlank())) count++
                count
            }
        SystemFeatureIds.SYSTEM_PURIFY ->
            if (!prefs.systemPurifyMasterEnabled) 0
            else {
                var count = 0
                if (prefs.securityCenterMasterEnabled && prefs.securityCenterRestoreNetworkAssistant && (env == null || env.securityCenterVersion.isNotBlank())) count++
                if (prefs.contactsMasterEnabled && (env == null || env.contactsVersion.isNotBlank())) {
                    if (prefs.contactsBlockBusinessHallAds) count++
                    if (prefs.contactsDisableOfflineConfig) count++
                }
                if (prefs.xiaoAiMasterEnabled && env?.xiaoAiInstalled != false) {
                    if (prefs.xiaoAiHideMusicAds) count++
                    if (prefs.xiaoAiCustomMusicSources) count++
                }
                count
            }
        SystemFeatureIds.SCHEDULE_REMINDER ->
            if (!prefs.scheduleMasterEnabled) 0
            else {
                var count = 0
                if (prefs.calendarMasterEnabled && env?.calendarInstalled != false) {
                    if (prefs.calendarInjectIcsImport) count++
                    if (prefs.calendarInjectPresets) count++
                    if (prefs.calendarInjectExport) count++
                }
                if (prefs.xiaoAiMasterEnabled && env?.xiaoAiInstalled != false) {
                    if (prefs.xiaoAiReviveAcademicImport) count++
                    if (prefs.xiaoAiTakeoverCourseReminder) count++
                }
                if (prefs.deskClockMasterEnabled && env?.deskClockInstalled != false) {
                    if (prefs.deskClockInjectAlarmControl) count++
                    if (prefs.deskClockShowManagedAlarmHint) count++
                }
                count
            }
        SystemFeatureIds.SUPER_LYRIC ->
            if (prefs.superLyricMasterEnabled && prefs.systemMasterEnabled && prefs.superLyricSystemServiceEnabled) 1 else 0
        SystemFeatureIds.XIAOAI_MCP ->
            if (env?.xiaoAiInstalled != false) 1 else 0
        SystemFeatureIds.FINGERPRINT_CALIBRATION -> 0
        else -> 0
    }
}

fun systemFeatureHealthTargets(
    featureId: String,
    prefs: ModulePreferences
): List<HealthCheckTarget> {
    if (!prefs.globalEnabled) return emptyList()
    return when (featureId) {
        SystemFeatureIds.SYSTEM_UI_ICONS ->
            if (prefs.systemUiIcons.systemUiMasterEnabled && prefs.systemUiIcons.activeGroupCount() > 0) {
                listOf(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH))
            } else emptyList()
        SystemFeatureIds.HOME_GESTURE ->
            if (prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) {
                listOf(HealthCheckTarget(HostCatalogRegistry.PKG_MIUI_HOME))
            } else emptyList()
        SystemFeatureIds.SYSTEM_TWEAKS ->
            if (!prefs.systemTweaksMasterEnabled) emptyList()
            else buildList {
                if (prefs.systemMasterEnabled && prefs.systemMediaVolumeStepsEnabled) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH))
                    if (prefs.systemMediaVolumeSyncControlCenter) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH))
                    }
                }
                if (prefs.settingsMasterEnabled && prefs.settingsShowGoogleEntry) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.KEY_SETTINGS_HEALTH))
                }
            }
        SystemFeatureIds.INTENT_RESOLVER ->
            if (!prefs.intentResolver.intentResolverMasterEnabled) emptyList()
            else buildList {
                if (prefs.intentResolver.hasSystemSideActiveFeatures()) {
                    add(
                        HealthCheckTarget(
                            HostCatalogRegistry.PKG_SYSTEM,
                            HostCatalogRegistry.KEY_INTENT_RESOLVER_SYSTEM_HEALTH
                        )
                    )
                }
                if (prefs.intentResolver.hasUiSideActiveFeatures()) {
                    add(
                        HealthCheckTarget(
                            HostCatalogRegistry.PKG_INTENT_RESOLVER,
                            HostCatalogRegistry.KEY_INTENT_RESOLVER_UI_HEALTH
                        )
                    )
                }
            }
        SystemFeatureIds.PASSKEY ->
            if (!prefs.passkeyMasterEnabled) emptyList()
            else buildList {
                if (prefs.systemMasterEnabled && prefs.passkeySystemServer) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.PKG_SYSTEM))
                }
                if (prefs.settingsMasterEnabled && prefs.passkeySettings) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.PKG_SETTINGS))
                }
                if (prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.PKG_SECURITY_CENTER))
                }
                if (prefs.scannerMasterEnabled && prefs.passkeyScanner) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOMI_SCANNER, HostCatalogRegistry.PKG_XIAOMI_SCANNER))
                }
            }
        SystemFeatureIds.SYSTEM_PURIFY ->
            if (!prefs.systemPurifyMasterEnabled) emptyList()
            else buildList {
                if (prefs.securityCenterMasterEnabled && prefs.securityCenterRestoreNetworkAssistant) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH))
                }
                if (prefs.contactsMasterEnabled) {
                    if (prefs.contactsBlockBusinessHallAds) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.PKG_CONTACTS))
                    }
                    if (prefs.contactsDisableOfflineConfig) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH))
                    }
                }
                if (prefs.xiaoAiMasterEnabled && (prefs.xiaoAiHideMusicAds || prefs.xiaoAiCustomMusicSources)) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOAI))
                }
            }
        SystemFeatureIds.SCHEDULE_REMINDER ->
            if (!prefs.scheduleMasterEnabled) emptyList()
            else buildList {
                if (prefs.calendarMasterEnabled && (prefs.calendarInjectIcsImport || prefs.calendarInjectPresets || prefs.calendarInjectExport)) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_CALENDAR))
                }
                if (prefs.xiaoAiMasterEnabled && (prefs.xiaoAiReviveAcademicImport || prefs.xiaoAiTakeoverCourseReminder)) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOAI))
                }
                if (prefs.deskClockMasterEnabled && (prefs.deskClockInjectAlarmControl || prefs.deskClockShowManagedAlarmHint)) {
                    add(HealthCheckTarget(HostCatalogRegistry.PKG_DESKCLOCK))
                }
            }
        SystemFeatureIds.SUPER_LYRIC ->
            if (prefs.superLyricMasterEnabled && prefs.systemMasterEnabled && prefs.superLyricSystemServiceEnabled) {
                listOf(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH))
            } else emptyList()
        SystemFeatureIds.XIAOAI_MCP -> emptyList()
        SystemFeatureIds.FINGERPRINT_CALIBRATION -> emptyList()
        else -> emptyList()
    }
}

fun buildSystemFeatureEntries(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences
): List<SystemFeatureEntry> {
    fun ScopeDiagnostic.toRowBadgeState(): HookBadgeState =
        if (badgeState == HookBadgeState.FAILED && isPartial) HookBadgeState.PARTIAL else badgeState

    fun makeEntry(
        featureId: String,
        subtitle: String,
        keywords: String
    ): SystemFeatureEntry {
        val isPlaceholder = false
        val active = countSystemFeatureActive(featureId, prefs, env)
        val total = totalSystemFeatureCount(featureId)
        val diag = diagnoseAppScopes(env, active, systemFeatureHealthTargets(featureId, prefs))
        return SystemFeatureEntry(
            featureId = featureId,
            group = systemFeatureGroup(featureId),
            displayName = systemFeatureDisplayName(featureId),
            subtitle = subtitle,
            scopePackages = systemFeatureScopePackages(featureId),
            keywords = keywords,
            badgeText = "$active/$total",
            badgeState = diag.toRowBadgeState(),
            symbol = systemFeatureSymbol(featureId),
            failureSummary = diag.shortSummary,
            isPlaceholder = isPlaceholder
        )
    }

    return listOf(
        makeEntry(
            featureId = SystemFeatureIds.SYSTEM_UI_ICONS,
            subtitle = "状态栏图标调整、双排信号与自定义 Wi-Fi",
            keywords = "系统图标美化 状态栏 图标调整 图标美化 双排信号 自定义wifi 电池 组合图标 左侧容器 systemui com.android.systemui hyper helper"
        ),
        makeEntry(
            featureId = SystemFeatureIds.HOME_GESTURE,
            subtitle = "预测性返回进度修复与非线性手感调节",
            keywords = "桌面与返回手势 系统桌面 miuihome launcher 预测性返回 返回手势 predictive back com.miui.home rust runtime"
        ),
        makeEntry(
            featureId = SystemFeatureIds.SYSTEM_TWEAKS,
            subtitle = "媒体音量阶数自定义与显示 Google 设置",
            keywords = "系统交互与微调 媒体音量 音量阶数 volume steps 控制中心 google gms 谷歌 设置 system com.android.systemui com.android.settings"
        ),
        makeEntry(
            featureId = SystemFeatureIds.INTENT_RESOLVER,
            subtitle = "分享面板净化、劫持解除与全注册 Scheme 管控",
            keywords = "intentresolver scheme 分享面板 打开方式 chooser resolver 劫持 应用商店 applinks 追踪参数 调试 com.android.intentresolver system"
        ),
        makeEntry(
            featureId = SystemFeatureIds.PASSKEY,
            subtitle = "跨设备扫码、选择器与防静默重置增强",
            keywords = "通行密钥增强 passkey fido gms credman 自动填充 扫一扫 手机管家 system com.android.settings com.miui.securitycenter com.xiaomi.scanner hyperpasskey"
        ),
        makeEntry(
            featureId = SystemFeatureIds.SYSTEM_PURIFY,
            subtitle = "网络助手流量、营业厅净化与小爱音乐源扩展",
            keywords = "系统应用净化与恢复 网络助手 流量 剩余流量 营业厅 去广告 下线 红色提示 音乐播放源 推广 手机管家 通讯录 超级小爱 com.miui.securitycenter com.android.contacts com.miui.voiceassist"
        ),
        makeEntry(
            featureId = SystemFeatureIds.SCHEDULE_REMINDER,
            subtitle = "日历 .ics 合订集、小爱教务导入与智能闹钟",
            keywords = "课程表与提醒联动 日历 calendar ics 导入 导出 预设 合订集 超级小爱 教务 课程提醒 时钟 deskclock 早课 午休 倒计时 com.android.calendar com.miui.voiceassist com.android.deskclock"
        ),
        makeEntry(
            featureId = SystemFeatureIds.SUPER_LYRIC,
            subtitle = "系统歌词服务、API 生态探测与调试",
            keywords = "超级歌词服务 超级歌词 superlyric 歌词 超级岛 hyperlyric system 框架"
        ),
        makeEntry(
            featureId = SystemFeatureIds.XIAOAI_MCP,
            subtitle = "本机回环 MCP 工具桥（音乐 / 课表 / 闹钟）",
            keywords = "超级小爱 mcp 服务 工具桥 音乐 课表 闹钟 loopback 28765 bearer token com.miui.voiceassist"
        ),
        makeEntry(
            featureId = SystemFeatureIds.FINGERPRINT_CALIBRATION,
            subtitle = "Systemless Overlay 多档校准快照与原生校准入口",
            keywords = "超声波指纹 指纹校准 goodix delmar overlay systemless 快照 贴膜 裸屏 persist"
        )
    )
}
