package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.BilibiliPrefs
import com.hyper.enhanced.data.api.CoolApkPrefs
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import top.yukonga.miuix.kmp.symbol.VariableSymbol

enum class HookBadgeState {
    ACTIVE,
    PARTIAL,
    DISABLED,
    FAILED
}

data class ScopeDiagnostic(
    val badgeState: HookBadgeState,
    val isPartial: Boolean = false,
    val shortSummary: String? = null,
    val detailReasons: List<String> = emptyList(),
    val showObservedScopes: Boolean = false
)

data class HealthCheckTarget(
    val scopePackage: String,
    val healthKey: String = scopePackage
)

data class HostAppEntry(
    val packageName: String,
    val displayName: String,
    val subtitle: String = packageName,
    val verifiedVersion: String,
    val installedVersion: String,
    val installed: Boolean,
    val keywords: String,
    val badgeText: String,
    val badgeState: HookBadgeState,
    val failureSummary: String? = null,
    val customSymbol: VariableSymbol? = null
)

private val HYPEROS_4_REGEX = Regex("""(?:^|OS|HyperOS\s*)4(?:\.|$)""", RegexOption.IGNORE_CASE)

private val DEFAULT_VISIBLE_DEV_CHANNELS = setOf("debug", "private", "privatestable", "preview")

val DEVELOPER_LOG_TAGS: List<String> = listOf(
    "HyperEnhanced",
    "RootGateway",
    "DebugAction",
    "CLI",
    "Calendar",
    "XiaoAi",
    "DeskClock",
    "Passkey",
    "Native",
    "SystemUI",
    "Zygisk",
    "CoolApk",
    "Bilibili",
    "SuperLyric",
    "Fanqie",
    "SystemTweaks"
)

fun isPublicStableChannel(buildInfo: AppBuildInfo): Boolean =
    !buildInfo.isPrivateBuild && buildInfo.buildChannel.lowercase() !in DEFAULT_VISIBLE_DEV_CHANNELS

fun isDeveloperOptionsVisible(
    buildInfo: AppBuildInfo,
    prefs: ModulePreferences
): Boolean = prefs.developerOptionsUnlocked || !isPublicStableChannel(buildInfo)

fun hostLogTagForPackage(packageName: String): String = when (packageName) {
    HostCatalogRegistry.PKG_SYSTEM -> "SystemTweaks"
    HostCatalogRegistry.PKG_SYSTEMUI -> "SystemUI"
    HostCatalogRegistry.PKG_MIUI_HOME -> "Native"
    HostCatalogRegistry.PKG_CALENDAR -> "Calendar"
    HostCatalogRegistry.PKG_XIAOAI -> "XiaoAi"
    HostCatalogRegistry.PKG_DESKCLOCK -> "DeskClock"
    HostCatalogRegistry.PKG_SETTINGS -> "Passkey"
    HostCatalogRegistry.PKG_SECURITY_CENTER -> "SystemTweaks"
    HostCatalogRegistry.PKG_XIAOMI_SCANNER -> "Passkey"
    HostCatalogRegistry.PKG_CONTACTS -> "SystemTweaks"
    HostCatalogRegistry.PKG_FANQIE -> "Fanqie"
    HostCatalogRegistry.PKG_COOLAPK -> "CoolApk"
    HostCatalogRegistry.PKG_BILIBILI -> "Bilibili"
    in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> "SuperLyric"
    else -> "HyperEnhanced"
}

fun scopeDisplayName(pkg: String): String = when (pkg) {
    HostCatalogRegistry.PKG_SYSTEM -> "系统框架"
    HostCatalogRegistry.PKG_SYSTEMUI -> "系统界面"
    HostCatalogRegistry.PKG_MIUI_HOME -> "系统桌面"
    HostCatalogRegistry.PKG_CALENDAR -> "日历"
    HostCatalogRegistry.PKG_XIAOAI -> "超级小爱"
    HostCatalogRegistry.PKG_DESKCLOCK -> "时钟"
    HostCatalogRegistry.PKG_SETTINGS -> "系统设置"
    HostCatalogRegistry.PKG_SECURITY_CENTER -> "手机管家"
    HostCatalogRegistry.PKG_XIAOMI_SCANNER -> "扫一扫"
    HostCatalogRegistry.PKG_CONTACTS -> "通讯录与拨号"
    HostCatalogRegistry.PKG_FANQIE -> "番茄小说"
    HostCatalogRegistry.PKG_COOLAPK -> "酷安"
    HostCatalogRegistry.PKG_BILIBILI -> "哔哩哔哩"
    else -> HostCatalogRegistry.findMusicApp(pkg)?.displayName ?: pkg
}

fun isScopeInstalled(env: HostEnvironmentSnapshot, pkg: String): Boolean = when (pkg) {
    HostCatalogRegistry.PKG_SYSTEM -> true
    HostCatalogRegistry.PKG_SYSTEMUI -> true
    HostCatalogRegistry.PKG_MIUI_HOME -> env.miuiHomeVersion.isNotBlank()
    HostCatalogRegistry.PKG_CALENDAR -> env.calendarInstalled
    HostCatalogRegistry.PKG_XIAOAI -> env.xiaoAiInstalled
    HostCatalogRegistry.PKG_DESKCLOCK -> env.deskClockInstalled
    HostCatalogRegistry.PKG_SETTINGS -> env.settingsVersion.isNotBlank()
    HostCatalogRegistry.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank()
    HostCatalogRegistry.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank()
    HostCatalogRegistry.PKG_CONTACTS -> env.contactsVersion.isNotBlank()
    HostCatalogRegistry.PKG_FANQIE -> env.fanqieInstalled
    HostCatalogRegistry.PKG_COOLAPK -> env.coolapkInstalled
    HostCatalogRegistry.PKG_BILIBILI -> env.bilibiliInstalled
    in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> env.installedSuperLyricMusicVersions.containsKey(pkg)
    else -> true
}

fun isScopeChecked(scopes: Set<String>, pkg: String): Boolean =
    if (pkg == HostCatalogRegistry.PKG_SYSTEM) {
        "system" in scopes || "android" in scopes
    } else {
        pkg in scopes
    }

fun healthDisplayName(target: HealthCheckTarget): String = when (target.healthKey) {
    HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH -> "系统框架（超级歌词）"
    HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH -> "系统框架（媒体音量阶数）"
    HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH -> "系统界面（控制中心音量步长）"
    HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH -> "系统界面（图标调整与美化）"
    HostCatalogRegistry.KEY_SETTINGS_HEALTH -> "系统设置（Google 设置）"
    HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH -> "手机管家（网络助手）"
    HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH -> "通讯录与拨号（营业厅离线恢复）"
    HostCatalogRegistry.PKG_CONTACTS -> "通讯录与拨号（营业厅去广告）"
    HostCatalogRegistry.PKG_SYSTEM -> "系统框架（通行密钥）"
    HostCatalogRegistry.PKG_SETTINGS -> "系统设置（通行密钥）"
    HostCatalogRegistry.PKG_SECURITY_CENTER -> "手机管家（通行密钥）"
    else -> scopeDisplayName(target.scopePackage)
}

fun diagnoseAppScopes(
    env: HostEnvironmentSnapshot?,
    activeCount: Int,
    targets: List<HealthCheckTarget>
): ScopeDiagnostic {
    if (activeCount == 0 || env == null) return ScopeDiagnostic(HookBadgeState.DISABLED)

    val enabledScopePackages = targets.map { it.scopePackage }.distinct()
    val reasons = ArrayList<String>()
    val missingInstalled = enabledScopePackages.filter { !isScopeInstalled(env, it) }
    missingInstalled.forEach { pkg ->
        reasons.add("未安装「${scopeDisplayName(pkg)}」（$pkg）")
    }

    if (!env.lsposedActive) {
        reasons.add("LSPosed 模块未激活（请在 LSPosed 管理器中启用）")
    }

    var showObservedScopes = false
    val scopes = env.lsposedScopes
    val missingScopes = if (env.lsposedActive && scopes != null) {
        enabledScopePackages.filter { !isScopeChecked(scopes, it) }.also { missing ->
            if (missing.isNotEmpty()) {
                showObservedScopes = true
                missing.forEach { pkg ->
                    reasons.add("LSPosed 未勾选「${scopeDisplayName(pkg)}」作用域")
                }
            }
        }
    } else {
        emptyList()
    }

    val failedHooks = targets.filter { env.scopeHookHealth[it.healthKey] == false }
    failedHooks.forEach { target ->
        val err = env.scopeHookErrors[target.healthKey]?.takeIf { it.isNotBlank() }
        reasons.add("「${healthDisplayName(target)}」Hook 失败：${err ?: "目标类或方法匹配异常"}")
    }

    val failedScopeSet = (missingInstalled + missingScopes).toSet()
    val failedHealthKeys = failedHooks.map { it.healthKey }.toSet()
    val partialHooks = targets.filter { target ->
        target.scopePackage !in failedScopeSet &&
            target.healthKey !in failedHealthKeys &&
            env.scopeHookPartial[target.healthKey] == true
    }
    partialHooks.forEach { target ->
        val err = env.scopeHookErrors[target.healthKey]?.takeIf { it.isNotBlank() }
        reasons.add("「${healthDisplayName(target)}」部分 Hook 未命中：${err ?: "部分功能未适配"}")
    }

    if (reasons.isEmpty()) return ScopeDiagnostic(HookBadgeState.ACTIVE)

    val failedTargetCount = targets.count { target ->
        target.scopePackage in failedScopeSet || target.healthKey in failedHealthKeys
    }
    val allTargetsFailed = !env.lsposedActive ||
        (targets.isNotEmpty() && failedTargetCount >= targets.size)
    val isPartial = !allTargetsFailed

    val shortSummary = when {
        !env.lsposedActive -> "LSPosed 模块未激活"
        missingScopes.isNotEmpty() ->
            "LSPosed 未勾选：${missingScopes.joinToString("、") { scopeDisplayName(it) }}"
        missingInstalled.isNotEmpty() ->
            "未安装：${missingInstalled.joinToString("、") { scopeDisplayName(it) }}"
        failedHooks.isNotEmpty() ->
            "${failedHooks.joinToString("、") { healthDisplayName(it) }} Hook 失败"
        partialHooks.isNotEmpty() ->
            "${partialHooks.joinToString("、") { healthDisplayName(it) }} 部分生效"
        else -> reasons.first()
    }
    return ScopeDiagnostic(
        badgeState = HookBadgeState.FAILED,
        isPartial = isPartial,
        shortSummary = shortSummary,
        detailReasons = reasons,
        showObservedScopes = showObservedScopes
    )
}

fun isAppEnvExactMatch(
    packageName: String,
    env: HostEnvironmentSnapshot?,
    verifiedVersion: String
): Boolean {
    if (env == null) return false
    val isHyperOs4 = env.sdkInt >= 37 || HYPEROS_4_REGEX.containsMatchIn(env.hyperOsVersion)
    return when (packageName) {
        HostCatalogRegistry.PKG_SYSTEM -> env.sdkInt >= 37 && isHyperOs4
        HostCatalogRegistry.PKG_SYSTEMUI -> env.sdkInt >= 37 && isHyperOs4
        HostCatalogRegistry.PKG_CALENDAR ->
            env.calendarVersion.substringBefore(" (").trim() == verifiedVersion
        HostCatalogRegistry.PKG_DESKCLOCK ->
            env.deskClockVersion.substringBefore(" (").trim() == verifiedVersion
        HostCatalogRegistry.PKG_XIAOAI -> env.xiaoAiInstalled && isHyperOs4
        HostCatalogRegistry.PKG_SETTINGS -> env.settingsVersion.isNotBlank() && isHyperOs4
        HostCatalogRegistry.PKG_MIUI_HOME -> env.miuiHomeVersion.isNotBlank() && isHyperOs4
        HostCatalogRegistry.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank() && isHyperOs4
        HostCatalogRegistry.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank() && isHyperOs4
        HostCatalogRegistry.PKG_CONTACTS -> env.contactsVersion.isNotBlank() && isHyperOs4
        HostCatalogRegistry.PKG_FANQIE -> {
            val code = Regex("""\((\d+)\)""").find(env.fanqieVersion)?.groupValues?.getOrNull(1)?.toLongOrNull()
            env.fanqieInstalled && code != null && code in HostCatalogRegistry.FANQIE_AUDITED_VERSION_CODES
        }
        HostCatalogRegistry.PKG_COOLAPK -> {
            val code = Regex("""\((\d+)\)""").find(env.coolapkVersion)?.groupValues?.getOrNull(1)?.toLongOrNull()
            env.coolapkInstalled && code != null && code in HostCatalogRegistry.COOLAPK_AUDITED_VERSION_CODES
        }
        HostCatalogRegistry.PKG_BILIBILI -> env.bilibiliInstalled
        in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET ->
            env.installedSuperLyricMusicVersions.containsKey(packageName)
        else -> false
    }
}

fun countCoolApkActiveFeatures(prefs: CoolApkPrefs): Int =
    listOf(
        prefs.coolapkRemoveSplashAds,
        prefs.coolapkRemoveFeedSponsor,
        prefs.coolapkRemoveReplySponsor,
        prefs.coolapkRemoveDetailSponsor,
        prefs.coolapkRemoveRelatedData,
        prefs.coolapkRemoveSameTopicFeed,
        prefs.coolapkRemoveTopicDeviceRecommend,
        prefs.coolapkRemoveAutoComment,
        prefs.coolapkRemoveSearchHotWords,
        prefs.coolapkRemoveSearchHotRankings,
        prefs.coolapkBlockSelfUpdate,
        prefs.coolapkHiddenBottomNavMask != 0
    ).count { it }

fun countBilibiliActiveFeatures(prefs: BilibiliPrefs): Int =
    listOf(
        prefs.bilibiliRemoveSplashAds,
        prefs.bilibiliRemoveFeedAds,
        prefs.bilibiliRemoveDynamicSearchAds,
        prefs.bilibiliRemovePlayerDetailAds
    ).count { it }

fun computeEnabledFeatureCount(
    prefs: ModulePreferences,
    env: HostEnvironmentSnapshot?
): Int {
    if (!prefs.globalEnabled) return 0
    val sys = if (prefs.systemMasterEnabled) {
        listOf(
            prefs.passkeySystemServer,
            prefs.superLyricSystemServiceEnabled,
            prefs.systemMediaVolumeStepsEnabled
        ).count { it }
    } else 0
    val sysUi = if (prefs.systemUiIcons.systemUiMasterEnabled) {
        prefs.systemUiIcons.activeGroupCount()
    } else 0
    val settings = if (prefs.settingsMasterEnabled && (env == null || env.settingsVersion.isNotBlank())) {
        listOf(
            prefs.passkeySettings,
            prefs.settingsShowGoogleEntry
        ).count { it }
    } else 0
    val home = if (prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack && (env == null || env.miuiHomeVersion.isNotBlank())) 1 else 0
    val cal = if (prefs.calendarMasterEnabled && env?.calendarInstalled != false) {
        listOf(
            prefs.calendarInjectIcsImport,
            prefs.calendarInjectPresets,
            prefs.calendarInjectExport
        ).count { it }
    } else 0
    val xiaoAi = if (prefs.xiaoAiMasterEnabled && env?.xiaoAiInstalled != false) {
        listOf(
            prefs.xiaoAiReviveAcademicImport,
            prefs.xiaoAiTakeoverCourseReminder,
            prefs.xiaoAiHideMusicAds,
            prefs.xiaoAiCustomMusicSources
        ).count { it }
    } else 0
    val clock = if (prefs.deskClockMasterEnabled && env?.deskClockInstalled != false) {
        listOf(
            prefs.deskClockInjectAlarmControl,
            prefs.deskClockShowManagedAlarmHint
        ).count { it }
    } else 0
    val sec = if (prefs.securityCenterMasterEnabled && (env == null || env.securityCenterVersion.isNotBlank())) {
        listOf(
            prefs.passkeySecurityCenter,
            prefs.securityCenterRestoreNetworkAssistant
        ).count { it }
    } else 0
    val scanner = if (prefs.scannerMasterEnabled && prefs.passkeyScanner && (env == null || env.scannerVersion.isNotBlank())) 1 else 0
    val contacts = if (prefs.contactsMasterEnabled && (env == null || env.contactsVersion.isNotBlank())) {
        listOf(
            prefs.contactsBlockBusinessHallAds,
            prefs.contactsDisableOfflineConfig
        ).count { it }
    } else 0
    val fanqie = if (prefs.fanqieMasterEnabled && env?.fanqieInstalled == true) {
        listOf(
            prefs.fanqieBlockAds,
            prefs.fanqiePurifyUi,
            prefs.fanqieUnlockLocalVip,
            prefs.fanqieAntiDetect
        ).count { it }
    } else 0
    val coolapk = if (prefs.coolapk.coolapkMasterEnabled && env?.coolapkInstalled == true) {
        countCoolApkActiveFeatures(prefs.coolapk)
    } else 0
    val bilibili = if (prefs.bilibili.bilibiliMasterEnabled && env?.bilibiliInstalled == true) {
        countBilibiliActiveFeatures(prefs.bilibili)
    } else 0
    val music = env?.installedSuperLyricMusicVersions?.keys.orEmpty()
        .count { it !in prefs.superLyricDisabledApps }
    return sys + sysUi + settings + home + cal + xiaoAi + clock + sec + scanner + contacts + fanqie + coolapk + bilibili + music
}
