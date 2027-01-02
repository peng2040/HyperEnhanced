package com.hyper.enhanced.ui.shell.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.DEFAULT_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SUPPORTED_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.XiaoAiMcpUiState
import com.hyper.enhanced.design.AppDetailHeroCard
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperHeroVisualState
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.ui.shell.model.HealthCheckTarget
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.buildRelatedSettings
import com.hyper.enhanced.ui.shell.model.countBilibiliActiveFeatures
import com.hyper.enhanced.ui.shell.model.countCoolApkActiveFeatures
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import com.hyper.enhanced.ui.shell.model.hostLogTagForPackage
import com.hyper.enhanced.ui.shell.model.isAppEnvExactMatch
import com.hyper.enhanced.ui.shell.sections.superLyricMusicAppDetailItems
import com.hyper.enhanced.ui.shell.sections.superLyricSystemDetailItems
import com.hyper.enhanced.ui.shell.sections.systemUiIconsDetailItems
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun HostAppDetailScreen(
    packageName: String,
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    onProbeSuperLyric: suspend () -> SuperLyricProbeSnapshot,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onRefreshEnv: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onRebootDevice: () -> Unit = {},
    onRestartSystemUi: () -> Unit = {},
    onOpenDeveloperLogs: (String) -> Unit = {},
    onOpenXiaoAiMusicSources: () -> Unit = {},
    onOpenSystemUiIconDetail: () -> Unit = {},
    onOpenSystemUiIconPosition: () -> Unit = {},
    onNavigateToHostApp: (String) -> Unit = {},
    isFirstPartyOnly: Boolean = false,
    onGetXiaoAiMcpState: () -> XiaoAiMcpUiState = { XiaoAiMcpUiState() },
    onToggleXiaoAiMcpService: (Boolean) -> Unit = {},
    onCopyXiaoAiMcpConfigJson: () -> Unit = {},
    onRotateXiaoAiMcpToken: () -> XiaoAiMcpUiState = { XiaoAiMcpUiState() },
    onSyncXiaoAiMcpViaRoot: suspend () -> String = { "当前预览模式不支持 Root 同步" },
    onConfirmRestartApp: (String, String) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val isSystemPackage = packageName == HostCatalogRegistry.PKG_SYSTEM
    val isSystemUiPackage = packageName == HostCatalogRegistry.PKG_SYSTEMUI
    val musicSpec = remember(packageName) {
        HostCatalogRegistry.findMusicApp(packageName)
    }
    var restartTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmRebootForSystem by remember { mutableStateOf(false) }
    var confirmRestartSystemUi by remember { mutableStateOf(false) }

    val isKnownPackage = packageName == HostCatalogRegistry.PKG_SYSTEM ||
        packageName == HostCatalogRegistry.PKG_SYSTEMUI ||
        packageName == HostCatalogRegistry.PKG_SETTINGS ||
        packageName == HostCatalogRegistry.PKG_MIUI_HOME ||
        packageName == HostCatalogRegistry.PKG_CALENDAR ||
        packageName == HostCatalogRegistry.PKG_XIAOAI ||
        packageName == HostCatalogRegistry.PKG_DESKCLOCK ||
        packageName == HostCatalogRegistry.PKG_SECURITY_CENTER ||
        packageName == HostCatalogRegistry.PKG_XIAOMI_SCANNER ||
        packageName == HostCatalogRegistry.PKG_CONTACTS ||
        packageName == HostCatalogRegistry.PKG_FANQIE ||
        packageName == HostCatalogRegistry.PKG_COOLAPK ||
        packageName == HostCatalogRegistry.PKG_BILIBILI ||
        packageName in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET

    val (title, verifiedVersion, installedVersion) = when (packageName) {
        HostCatalogRegistry.PKG_SYSTEM -> Triple(
            "系统框架",
            "HyperOS 4 / Android 17",
            env?.let {
                "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
            } ?: "检测中"
        )
        HostCatalogRegistry.PKG_SYSTEMUI -> Triple(
            "系统界面",
            "HyperOS 4 / Android 17",
            env?.let {
                "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
            } ?: "检测中"
        )
        HostCatalogRegistry.PKG_SETTINGS -> Triple(
            "设置",
            "HyperOS 4",
            env?.settingsVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_MIUI_HOME -> Triple(
            "系统桌面",
            "HyperOS 4 (8.01.02.9262)",
            env?.miuiHomeVersion.orEmpty().ifBlank { "未安装" }
        )
        HostCatalogRegistry.PKG_CALENDAR -> Triple(
            "日历",
            "18.0.1.36",
            env?.calendarVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_XIAOAI -> Triple(
            "超级小爱",
            "HyperOS 4",
            env?.xiaoAiVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_DESKCLOCK -> Triple(
            "时钟",
            "18.28.0",
            env?.deskClockVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_SECURITY_CENTER -> Triple(
            "手机管家",
            "HyperOS 4",
            env?.securityCenterVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_XIAOMI_SCANNER -> Triple(
            "扫一扫",
            "HyperOS 4",
            env?.scannerVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_CONTACTS -> Triple(
            "通讯录与拨号",
            "HyperOS 4",
            env?.contactsVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_FANQIE -> Triple(
            "番茄小说",
            "7.4.3.32",
            env?.fanqieVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_COOLAPK -> Triple(
            "酷安",
            "16.6.1 ~ 16.7.5",
            env?.coolapkVersion.orEmpty().ifBlank { "未知" }
        )
        HostCatalogRegistry.PKG_BILIBILI -> Triple(
            "哔哩哔哩",
            "7.x ~ 8.x",
            env?.bilibiliVersion.orEmpty().ifBlank { "未知" }
        )
        in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> Triple(
            musicSpec?.displayName ?: packageName,
            "SuperLyric 4.2 · API v4",
            env?.installedSuperLyricMusicVersions?.get(packageName).orEmpty().ifBlank { "未知" }
        )
        else -> Triple(packageName, "未适配", "不支持")
    }

    val appMasterEnabled = when (packageName) {
        HostCatalogRegistry.PKG_SYSTEM -> prefs.systemMasterEnabled
        HostCatalogRegistry.PKG_SYSTEMUI -> prefs.systemUiIcons.systemUiMasterEnabled
        HostCatalogRegistry.PKG_SETTINGS -> prefs.settingsMasterEnabled
        HostCatalogRegistry.PKG_MIUI_HOME -> prefs.miuiHomeMasterEnabled
        HostCatalogRegistry.PKG_CALENDAR -> prefs.calendarMasterEnabled
        HostCatalogRegistry.PKG_XIAOAI -> prefs.xiaoAiMasterEnabled
        HostCatalogRegistry.PKG_DESKCLOCK -> prefs.deskClockMasterEnabled
        HostCatalogRegistry.PKG_SECURITY_CENTER -> prefs.securityCenterMasterEnabled
        HostCatalogRegistry.PKG_XIAOMI_SCANNER -> prefs.scannerMasterEnabled
        HostCatalogRegistry.PKG_CONTACTS -> prefs.contactsMasterEnabled
        HostCatalogRegistry.PKG_FANQIE -> prefs.fanqieMasterEnabled
        HostCatalogRegistry.PKG_COOLAPK -> prefs.coolapk.coolapkMasterEnabled
        HostCatalogRegistry.PKG_BILIBILI -> prefs.bilibili.bilibiliMasterEnabled
        in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> packageName !in prefs.superLyricDisabledApps
        else -> false
    }
    val onToggleAppMaster: (Boolean) -> Unit = { enabled ->
        if (isKnownPackage) {
            haptics.tick()
            val updated = when (packageName) {
                HostCatalogRegistry.PKG_SYSTEM -> prefs.copy(systemMasterEnabled = enabled)
                HostCatalogRegistry.PKG_SYSTEMUI -> prefs.withSystemUiIcons(
                    prefs.systemUiIcons.copy(systemUiMasterEnabled = enabled)
                )
                HostCatalogRegistry.PKG_SETTINGS -> prefs.copy(settingsMasterEnabled = enabled)
                HostCatalogRegistry.PKG_MIUI_HOME -> prefs.copy(miuiHomeMasterEnabled = enabled)
                HostCatalogRegistry.PKG_CALENDAR -> prefs.copy(calendarMasterEnabled = enabled)
                HostCatalogRegistry.PKG_XIAOAI -> prefs.copy(xiaoAiMasterEnabled = enabled)
                HostCatalogRegistry.PKG_DESKCLOCK -> prefs.copy(deskClockMasterEnabled = enabled)
                HostCatalogRegistry.PKG_SECURITY_CENTER -> prefs.copy(securityCenterMasterEnabled = enabled)
                HostCatalogRegistry.PKG_XIAOMI_SCANNER -> prefs.copy(scannerMasterEnabled = enabled)
                HostCatalogRegistry.PKG_CONTACTS -> prefs.copy(contactsMasterEnabled = enabled)
                HostCatalogRegistry.PKG_FANQIE -> prefs.copy(fanqieMasterEnabled = enabled)
                HostCatalogRegistry.PKG_COOLAPK -> prefs.withCoolApk(
                    prefs.coolapk.copy(coolapkMasterEnabled = enabled)
                )
                HostCatalogRegistry.PKG_BILIBILI -> prefs.withBilibili(
                    prefs.bilibili.copy(bilibiliMasterEnabled = enabled)
                )
                in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> {
                    val next = prefs.superLyricDisabledApps.toMutableSet().apply {
                        if (enabled) remove(packageName) else add(packageName)
                    }
                    prefs.copy(superLyricDisabledApps = next)
                }
                else -> prefs
            }
            onUpdatePrefs(updated)
        }
    }

    val activeSubCount = when (packageName) {
        HostCatalogRegistry.PKG_SYSTEM -> if (prefs.globalEnabled && prefs.systemMasterEnabled) {
            listOf(
                prefs.passkeySystemServer,
                prefs.superLyricSystemServiceEnabled,
                prefs.systemMediaVolumeStepsEnabled
            ).count { it }
        } else 0
        HostCatalogRegistry.PKG_SYSTEMUI -> if (prefs.globalEnabled && prefs.systemUiIcons.systemUiMasterEnabled) {
            prefs.systemUiIcons.activeGroupCount()
        } else 0
        HostCatalogRegistry.PKG_SETTINGS -> if (prefs.globalEnabled && prefs.settingsMasterEnabled) {
            listOf(prefs.passkeySettings, prefs.settingsShowGoogleEntry).count { it }
        } else 0
        HostCatalogRegistry.PKG_MIUI_HOME ->
            if (prefs.globalEnabled && prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) 1 else 0
        HostCatalogRegistry.PKG_CALENDAR -> if (prefs.globalEnabled && prefs.calendarMasterEnabled) {
            listOf(
                prefs.calendarInjectIcsImport,
                prefs.calendarInjectPresets,
                prefs.calendarInjectExport
            ).count { it }
        } else 0
        HostCatalogRegistry.PKG_XIAOAI -> if (prefs.globalEnabled && prefs.xiaoAiMasterEnabled) {
            listOf(
                prefs.xiaoAiReviveAcademicImport,
                prefs.xiaoAiTakeoverCourseReminder,
                prefs.xiaoAiHideMusicAds,
                prefs.xiaoAiCustomMusicSources
            ).count { it }
        } else 0
        HostCatalogRegistry.PKG_DESKCLOCK -> if (prefs.globalEnabled && prefs.deskClockMasterEnabled) {
            listOf(
                prefs.deskClockInjectAlarmControl,
                prefs.deskClockShowManagedAlarmHint
            ).count { it }
        } else 0
        HostCatalogRegistry.PKG_SECURITY_CENTER -> if (prefs.globalEnabled && prefs.securityCenterMasterEnabled) {
            listOf(prefs.passkeySecurityCenter, prefs.securityCenterRestoreNetworkAssistant).count { it }
        } else 0
        HostCatalogRegistry.PKG_XIAOMI_SCANNER ->
            if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
        HostCatalogRegistry.PKG_CONTACTS -> if (prefs.globalEnabled && prefs.contactsMasterEnabled) {
            listOf(prefs.contactsBlockBusinessHallAds, prefs.contactsDisableOfflineConfig).count { it }
        } else 0
        HostCatalogRegistry.PKG_FANQIE -> if (prefs.globalEnabled && prefs.fanqieMasterEnabled) {
            listOf(
                prefs.fanqieBlockAds,
                prefs.fanqiePurifyUi,
                prefs.fanqieUnlockLocalVip,
                prefs.fanqieAntiDetect
            ).count { it }
        } else 0
        HostCatalogRegistry.PKG_COOLAPK -> if (prefs.globalEnabled && prefs.coolapk.coolapkMasterEnabled) {
            countCoolApkActiveFeatures(prefs.coolapk)
        } else 0
        HostCatalogRegistry.PKG_BILIBILI -> if (prefs.globalEnabled && prefs.bilibili.bilibiliMasterEnabled) {
            countBilibiliActiveFeatures(prefs.bilibili)
        } else 0
        in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET ->
            if (prefs.globalEnabled && packageName !in prefs.superLyricDisabledApps) 1 else 0
        else -> 0
    }

    val healthTargets = remember(packageName, prefs) {
        when (packageName) {
            HostCatalogRegistry.PKG_SYSTEM ->
                if (!prefs.globalEnabled || !prefs.systemMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySystemServer) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.PKG_SYSTEM))
                    }
                    if (prefs.superLyricSystemServiceEnabled) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH))
                    }
                    if (prefs.systemMediaVolumeStepsEnabled) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH))
                        if (prefs.systemMediaVolumeSyncControlCenter) {
                            add(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH))
                        }
                    }
                }
            HostCatalogRegistry.PKG_SYSTEMUI ->
                if (prefs.globalEnabled && prefs.systemUiIcons.systemUiMasterEnabled && prefs.systemUiIcons.activeGroupCount() > 0) {
                    listOf(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH))
                } else emptyList()
            HostCatalogRegistry.PKG_SETTINGS ->
                if (!prefs.globalEnabled || !prefs.settingsMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySettings) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.PKG_SETTINGS))
                    }
                    if (prefs.settingsShowGoogleEntry) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.KEY_SETTINGS_HEALTH))
                    }
                }
            HostCatalogRegistry.PKG_MIUI_HOME ->
                if (prefs.globalEnabled && prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) {
                    listOf(HealthCheckTarget(HostCatalogRegistry.PKG_MIUI_HOME))
                } else emptyList()
            HostCatalogRegistry.PKG_CALENDAR ->
                if (prefs.globalEnabled && prefs.calendarMasterEnabled) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_CALENDAR)) else emptyList()
            HostCatalogRegistry.PKG_XIAOAI ->
                if (prefs.globalEnabled && prefs.xiaoAiMasterEnabled) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOAI)) else emptyList()
            HostCatalogRegistry.PKG_DESKCLOCK ->
                if (prefs.globalEnabled && prefs.deskClockMasterEnabled &&
                    (prefs.deskClockInjectAlarmControl || prefs.deskClockShowManagedAlarmHint)
                ) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_DESKCLOCK)) else emptyList()
            HostCatalogRegistry.PKG_SECURITY_CENTER ->
                if (!prefs.globalEnabled || !prefs.securityCenterMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySecurityCenter) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.PKG_SECURITY_CENTER))
                    }
                    if (prefs.securityCenterRestoreNetworkAssistant) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH))
                    }
                }
            HostCatalogRegistry.PKG_XIAOMI_SCANNER ->
                if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOMI_SCANNER)) else emptyList()
            HostCatalogRegistry.PKG_CONTACTS ->
                if (!prefs.globalEnabled || !prefs.contactsMasterEnabled) emptyList()
                else buildList {
                    if (prefs.contactsBlockBusinessHallAds) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.PKG_CONTACTS))
                    }
                    if (prefs.contactsDisableOfflineConfig) {
                        add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH))
                    }
                }
            HostCatalogRegistry.PKG_FANQIE ->
                if (prefs.globalEnabled && prefs.fanqieMasterEnabled) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_FANQIE)) else emptyList()
            HostCatalogRegistry.PKG_COOLAPK ->
                if (prefs.globalEnabled && prefs.coolapk.coolapkMasterEnabled) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_COOLAPK)) else emptyList()
            HostCatalogRegistry.PKG_BILIBILI ->
                if (prefs.globalEnabled && prefs.bilibili.bilibiliMasterEnabled) listOf(HealthCheckTarget(HostCatalogRegistry.PKG_BILIBILI)) else emptyList()
            in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET ->
                if (prefs.globalEnabled && packageName !in prefs.superLyricDisabledApps) listOf(HealthCheckTarget(packageName)) else emptyList()
            else -> emptyList()
        }
    }

    val scopeDiagnostic = remember(env, activeSubCount, healthTargets) {
        diagnoseAppScopes(env = env, activeCount = activeSubCount, targets = healthTargets)
    }

    val relatedLinks = remember(packageName, env) {
        val installedMusic = env?.installedSuperLyricMusicVersions?.keys.orEmpty()
        val installedPkgs = env?.let { e ->
            buildSet {
                add(HostCatalogRegistry.PKG_SYSTEM)
                if (e.settingsVersion.isNotBlank()) add(HostCatalogRegistry.PKG_SETTINGS)
                if (e.miuiHomeVersion.isNotBlank()) add(HostCatalogRegistry.PKG_MIUI_HOME)
                if (e.calendarInstalled) add(HostCatalogRegistry.PKG_CALENDAR)
                if (e.xiaoAiInstalled) add(HostCatalogRegistry.PKG_XIAOAI)
                if (e.deskClockInstalled) add(HostCatalogRegistry.PKG_DESKCLOCK)
                if (e.securityCenterVersion.isNotBlank()) add(HostCatalogRegistry.PKG_SECURITY_CENTER)
                if (e.scannerVersion.isNotBlank()) add(HostCatalogRegistry.PKG_XIAOMI_SCANNER)
                if (e.contactsVersion.isNotBlank()) add(HostCatalogRegistry.PKG_CONTACTS)
                if (e.fanqieInstalled) add(HostCatalogRegistry.PKG_FANQIE)
                if (e.coolapkInstalled) add(HostCatalogRegistry.PKG_COOLAPK)
                if (e.bilibiliInstalled) add(HostCatalogRegistry.PKG_BILIBILI)
                addAll(installedMusic)
            }
        }
        buildRelatedSettings(
            currentPackage = packageName,
            installedMusicPackages = installedMusic,
            installedPackages = installedPkgs
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = title,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Back,
                                contentDescription = "返回",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    actions = {
                        if (isSystemPackage) {
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    confirmRebootForSystem = true
                                }
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Refresh,
                                    contentDescription = "冷重启手机",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else if (isSystemUiPackage) {
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    confirmRestartSystemUi = true
                                }
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Refresh,
                                    contentDescription = "重启 SystemUI",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else if (isKnownPackage) {
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    restartTarget = packageName to title
                                }
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Refresh,
                                    contentDescription = "重启$title",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + 8.dp,
                    bottom = paddingValues.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    val exactEnvMatch = remember(packageName, env, verifiedVersion) {
                        isAppEnvExactMatch(packageName, env, verifiedVersion)
                    }
                    val masterOff = !prefs.globalEnabled || !appMasterEnabled
                    val isSubOff = !masterOff && activeSubCount == 0
                    val isLoading = !masterOff && !isSubOff && env == null
                    val isPartial = !masterOff && !isSubOff && env != null &&
                        scopeDiagnostic.badgeState == HookBadgeState.FAILED && scopeDiagnostic.isPartial
                    val isFailed = !masterOff && !isSubOff && env != null &&
                        scopeDiagnostic.badgeState == HookBadgeState.FAILED && !scopeDiagnostic.isPartial

                    val visualState = when {
                        masterOff || isSubOff -> HyperHeroVisualState.DISABLED
                        isLoading -> HyperHeroVisualState.LOADING
                        isPartial -> HyperHeroVisualState.PARTIAL
                        isFailed -> HyperHeroVisualState.FAILED
                        else -> HyperHeroVisualState.ACTIVE
                    }
                    val heroStatusTitle = when {
                        masterOff -> "已停用"
                        isSubOff -> "未开启"
                        isLoading -> "检测中"
                        isPartial -> "部分可用"
                        isFailed -> "Hook 失效"
                        exactEnvMatch -> "完全适配"
                        else -> "Hook 已生效"
                    }
                    val heroStatusLabel = when {
                        masterOff -> "未工作"
                        isSubOff -> "待命中"
                        isLoading -> null
                        isPartial -> "未适配"
                        isFailed -> "未工作"
                        exactEnvMatch -> "工作中"
                        else -> "工作中"
                    }
                    val versionSuffix = installedVersion
                        .takeIf { it.isNotBlank() && it != "未安装" && it != "未知" && it != "检测中" }
                        ?.let { " · 版本 $it" }
                        .orEmpty()
                    val heroSubtitle = when {
                        !prefs.globalEnabled -> "版本 $installedVersion"
                        masterOff -> "点击卡片开启总开关$versionSuffix"
                        isSubOff -> "已启用总开关，请勾选下方子项"
                        else -> "已开启 $activeSubCount 项增强$versionSuffix"
                    }
                    val heroStatusHint = when {
                        !prefs.globalEnabled -> "主页全局总开关已关闭"
                        isPartial || isFailed -> scopeDiagnostic.shortSummary ?: scopeDiagnostic.detailReasons.firstOrNull()
                        else -> null
                    }

                    AppDetailHeroCard(
                        visualState = visualState,
                        title = heroStatusTitle,
                        statusLabel = heroStatusLabel,
                        subtitle = heroSubtitle,
                        onRefreshEnv = onRefreshEnv,
                        onToggleAreaClick = {
                            if (prefs.globalEnabled) {
                                onToggleAppMaster(!appMasterEnabled)
                            } else {
                                onShowFeedback("请先在主页开启模块全局总开关", false)
                            }
                        },
                        toggleAreaContentDescription = if (appMasterEnabled) "关闭此应用增强总开关" else "开启此应用增强总开关",
                        statusHint = heroStatusHint,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    if (isPartial || isFailed) {
                        val logTag = remember(packageName) { hostLogTagForPackage(packageName) }
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 10.dp)
                        ) {
                            ArrowPreference(
                                title = "查看相关日志 →",
                                summary = "直达开发者日志中心并自动筛选 $logTag 模块日志",
                                onClick = {
                                    haptics.tap()
                                    onOpenDeveloperLogs(logTag)
                                }
                            )
                        }
                    }
                }

                when (packageName) {
                    HostCatalogRegistry.PKG_SYSTEM -> {
                        val systemEnabled = prefs.globalEnabled && prefs.systemMasterEnabled
                        if (env?.standaloneHyperPasskeyInstalled == true) {
                            item(key = "system_passkey_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 HyperPasskey",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启手机，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "通行密钥增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "系统框架通行密钥修复",
                                    summary = "修复 RequestSession 混合扫码与 GMS 原生 CredMan 选择器（修改后需重启手机）",
                                    checked = prefs.passkeySystemServer,
                                    enabled = systemEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySystemServer = it))
                                    }
                                )
                            }
                        }
                        superLyricSystemDetailItems(
                            env = env,
                            prefs = prefs,
                            systemEnabled = systemEnabled,
                            onProbeSuperLyric = onProbeSuperLyric,
                            onUpdatePrefs = onUpdatePrefs,
                            onShowFeedback = onShowFeedback,
                            onOpenDeveloperLogs = onOpenDeveloperLogs,
                            isFirstPartyOnly = isFirstPartyOnly
                        )
                        item { HyperSmallTitle(text = "媒体音量阶数") }
                        item {
                            val stepValues = SUPPORTED_MEDIA_VOLUME_STEPS
                            val stepLabels = listOf(
                                "15 阶（默认）",
                                "25 阶",
                                "30 阶",
                                "50 阶",
                                "75 阶",
                                "150 阶"
                            )
                            val effectiveSteps = if (prefs.systemMediaVolumeSteps in stepValues) {
                                prefs.systemMediaVolumeSteps
                            } else {
                                DEFAULT_MEDIA_VOLUME_STEPS
                            }
                            val selectedIdx = stepValues.indexOf(effectiveSteps).coerceAtLeast(0)
                            val perPressDelta = 150 / effectiveSteps
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "自定义媒体音量阶数",
                                    summary = "保留原生 150 级无级滑块与蓝牙音量精度；首次开启需重启手机，后续换档即时热生效",
                                    checked = prefs.systemMediaVolumeStepsEnabled,
                                    enabled = systemEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(systemMediaVolumeStepsEnabled = it))
                                    }
                                )
                                OverlayDropdownPreference(
                                    items = stepLabels,
                                    selectedIndex = selectedIdx,
                                    title = "媒体音量阶数档位",
                                    summary = "当前每次按键调整 $perPressDelta / 150 音量",
                                    enabled = systemEnabled && prefs.systemMediaVolumeStepsEnabled,
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                    onSelectedIndexChange = { idx ->
                                        val chosen = stepValues.getOrElse(idx) { DEFAULT_MEDIA_VOLUME_STEPS }
                                        onUpdatePrefs(prefs.copy(systemMediaVolumeSteps = chosen))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "同步控制中心实体键步长",
                                    summary = "下拉控制中心时按实体音量键同步阶数（需在 LSPosed 勾选「系统界面」并重启系统界面）",
                                    checked = prefs.systemMediaVolumeSyncControlCenter,
                                    enabled = systemEnabled && prefs.systemMediaVolumeStepsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(systemMediaVolumeSyncControlCenter = it))
                                    }
                                )
                            }
                        }
                    }

                    HostCatalogRegistry.PKG_SYSTEMUI -> {
                        val systemUiEnabled = prefs.globalEnabled && prefs.systemUiIcons.systemUiMasterEnabled
                        systemUiIconsDetailItems(
                            env = env,
                            prefs = prefs,
                            systemUiEnabled = systemUiEnabled,
                            onUpdatePrefs = onUpdatePrefs,
                            onOpenIconDetail = onOpenSystemUiIconDetail,
                            onOpenIconPosition = onOpenSystemUiIconPosition
                        )
                    }

                    HostCatalogRegistry.PKG_MIUI_HOME -> {
                        val homeEnabled = prefs.globalEnabled && prefs.miuiHomeMasterEnabled
                        if (env?.standaloneHyperHelperInstalled == true) {
                            item(key = "home_hyperhelper_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 Hyper Helper",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「修复预测性返回进度错误」，请关闭其一以避免重复 Hook 同一指令。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "手势与返回修复") }
                        item {
                            val sliderEnabled = homeEnabled && prefs.miuiHomeFixPredictiveBack
                            var previewCurvePercent by remember(prefs.miuiHomePredictiveBackCurvePercent) {
                                mutableIntStateOf(
                                    prefs.miuiHomePredictiveBackCurvePercent.coerceIn(
                                        MIN_PREDICTIVE_BACK_CURVE_PERCENT,
                                        MAX_PREDICTIVE_BACK_CURVE_PERCENT
                                    )
                                )
                            }
                            var previewDistanceDp by remember(prefs.miuiHomePredictiveBackDistanceDp) {
                                mutableIntStateOf(
                                    prefs.miuiHomePredictiveBackDistanceDp.coerceIn(
                                        MIN_PREDICTIVE_BACK_DISTANCE_DP,
                                        MAX_PREDICTIVE_BACK_DISTANCE_DP
                                    )
                                )
                            }
                            val valueColor = if (sliderEnabled) {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
                            }
                            val titleColor = if (sliderEnabled) {
                                MiuixTheme.colorScheme.onSurface
                            } else {
                                MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "修复预测性返回进度错误",
                                    summary = "修正 HyperOS 4 桌面硬编码 100px 阈值，并支持非线性缓出曲线与满进度距离调节；在 LSPosed 勾选「系统桌面」并重启桌面生效，后续开关与滑块均即时热生效",
                                    checked = prefs.miuiHomeFixPredictiveBack,
                                    enabled = homeEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(miuiHomeFixPredictiveBack = it))
                                    }
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "非线性曲线强度",
                                                style = MiuixTheme.textStyles.headline2,
                                                color = titleColor
                                            )
                                            Text(
                                                text = "数值越大起步越轻快、后段阻尼越明显，1.0× 为纯线性（即时热生效）",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = valueColor
                                            )
                                        }
                                        val curveIsModified = previewCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT ||
                                            prefs.miuiHomePredictiveBackCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                        val curveText = String.format(Locale.US, "%.1f×", previewCurvePercent / 100f)
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = sliderEnabled && curveIsModified) {
                                                    haptics.tick()
                                                    previewCurvePercent = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                                    onUpdatePrefs(
                                                        prefs.copy(
                                                            miuiHomePredictiveBackCurvePercent =
                                                                DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                                        )
                                                    )
                                                }
                                                .semantics(mergeDescendants = true) {
                                                    if (curveIsModified) {
                                                        role = Role.Button
                                                        contentDescription = "当前 $curveText，点击重置为 1.8×"
                                                    } else {
                                                        contentDescription = "当前 $curveText（默认值）"
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = curveText,
                                                style = MiuixTheme.textStyles.body2,
                                                fontWeight = FontWeight.Medium,
                                                color = valueColor
                                            )
                                            if (curveIsModified) {
                                                Symbol(
                                                    symbol = MiuixIcons.Symbol.Refresh,
                                                    contentDescription = null,
                                                    tint = valueColor.copy(alpha = valueColor.alpha * 0.85f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    val curveLabel = String.format(Locale.US, "%.1f 倍", previewCurvePercent / 100f)
                                    Slider(
                                        value = previewCurvePercent.toFloat(),
                                        onValueChange = { raw ->
                                            previewCurvePercent = ((raw / 10f).roundToInt() * 10).coerceIn(
                                                MIN_PREDICTIVE_BACK_CURVE_PERCENT,
                                                MAX_PREDICTIVE_BACK_CURVE_PERCENT
                                            )
                                        },
                                        valueRange = MIN_PREDICTIVE_BACK_CURVE_PERCENT.toFloat()..MAX_PREDICTIVE_BACK_CURVE_PERCENT.toFloat(),
                                        enabled = sliderEnabled,
                                        onValueChangeFinished = {
                                            if (prefs.miuiHomePredictiveBackCurvePercent != previewCurvePercent) {
                                                onUpdatePrefs(
                                                    prefs.copy(miuiHomePredictiveBackCurvePercent = previewCurvePercent)
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics {
                                                contentDescription = "非线性曲线强度"
                                                stateDescription = curveLabel
                                            }
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "满进度滑动距离",
                                                style = MiuixTheme.textStyles.headline2,
                                                color = titleColor
                                            )
                                            Text(
                                                text = "控制侧滑多远达到 100% 进度，412 dp 为 AOSP 基准（即时热生效）",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = valueColor
                                            )
                                        }
                                        val distanceIsModified = previewDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP ||
                                            prefs.miuiHomePredictiveBackDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                        val distanceText = "$previewDistanceDp dp"
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = sliderEnabled && distanceIsModified) {
                                                    haptics.tick()
                                                    previewDistanceDp = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                                    onUpdatePrefs(
                                                        prefs.copy(
                                                            miuiHomePredictiveBackDistanceDp =
                                                                DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                                        )
                                                    )
                                                }
                                                .semantics(mergeDescendants = true) {
                                                    if (distanceIsModified) {
                                                        role = Role.Button
                                                        contentDescription = "当前 $distanceText，点击重置为 280 dp"
                                                    } else {
                                                        contentDescription = "当前 $distanceText（默认值）"
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = distanceText,
                                                style = MiuixTheme.textStyles.body2,
                                                fontWeight = FontWeight.Medium,
                                                color = valueColor
                                            )
                                            if (distanceIsModified) {
                                                Symbol(
                                                    symbol = MiuixIcons.Symbol.Refresh,
                                                    contentDescription = null,
                                                    tint = valueColor.copy(alpha = valueColor.alpha * 0.85f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    Slider(
                                        value = previewDistanceDp.toFloat(),
                                        onValueChange = { raw ->
                                            previewDistanceDp = raw.roundToInt().coerceIn(
                                                MIN_PREDICTIVE_BACK_DISTANCE_DP,
                                                MAX_PREDICTIVE_BACK_DISTANCE_DP
                                            )
                                        },
                                        valueRange = MIN_PREDICTIVE_BACK_DISTANCE_DP.toFloat()..MAX_PREDICTIVE_BACK_DISTANCE_DP.toFloat(),
                                        enabled = sliderEnabled,
                                        onValueChangeFinished = {
                                            if (prefs.miuiHomePredictiveBackDistanceDp != previewDistanceDp) {
                                                onUpdatePrefs(
                                                    prefs.copy(miuiHomePredictiveBackDistanceDp = previewDistanceDp)
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics {
                                                contentDescription = "满进度滑动距离"
                                                stateDescription = "$previewDistanceDp dp"
                                            }
                                    )
                                }
                            }
                        }
                        item { HyperSmallTitle(text = "HyperOS Rust Runtime") }
                        item {
                            val runtimeText = when {
                                env == null -> "检测中"
                                env.hyperOsRustRuntimeActive ->
                                    "已启用 · ${env.hyperOsRustRuntimeVersion.ifBlank { "未知版本" }}"
                                else -> "未检测到"
                            }
                            val spawnerText = when {
                                env == null -> "检测中"
                                env.hyosSpawnerPresent -> "/system_ext/bin/hyos_spawner 已就绪"
                                else -> "未发现 hyos_spawner"
                            }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "运行环境：$runtimeText（$spawnerText）",
                                        style = MiuixTheme.textStyles.footnote1,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "系统桌面原生 Hook 通过 LSPosed API 102（native_init）与 Zygisk Next 注入 hyos_spawner 进程（由通用 Rust Runtime 调度引擎分发）。请在 LSPosed 中勾选「系统桌面（com.miui.home）」并重启桌面使其生效。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }

                    HostCatalogRegistry.PKG_SETTINGS -> {
                        val settingsEnabled = prefs.globalEnabled && prefs.settingsMasterEnabled
                        if (env?.standaloneHyperHelperInstalled == true) {
                            item(key = "settings_hyperhelper_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 Hyper Helper",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「显示 Google 设置」，请关闭其一以避免重复注入入口。"
                                )
                            }
                        }
                        if (env?.standaloneHyperPasskeyInstalled == true) {
                            item(key = "settings_passkey_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 HyperPasskey",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启系统设置，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "系统设置优化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "显示 Google 设置",
                                    summary = "在国行 HyperOS 设置首页恢复「Google 服务与偏好设置」入口，重启设置生效",
                                    checked = prefs.settingsShowGoogleEntry,
                                    enabled = settingsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(settingsShowGoogleEntry = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "通行密钥与自动填充增强",
                                    summary = "恢复通行密钥/自动填充设置项，并修复 Android 17 第三方管理器开关失灵",
                                    checked = prefs.passkeySettings,
                                    enabled = settingsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySettings = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "「显示 Google 设置」直接复用小米设置原生 AddGoogleSettingsHeaders 方法，移植自 HowieHChen/XiaomiHelper（AGPL-3.0-or-later）；「通行密钥与自动填充增强」按需延迟加载 DexKit 并缓存结果至设备保护存储。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_SECURITY_CENTER -> {
                        val secEnabled = prefs.globalEnabled && prefs.securityCenterMasterEnabled
                        if (env?.standaloneHyperPasskeyInstalled == true) {
                            item(key = "security_passkey_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 HyperPasskey",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启手机管家，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "通行密钥防重置保护") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "拦截静默重置自动填充服务",
                                    summary = "阻止手机管家在开机或后台静默重置自动填充与凭据管理服务",
                                    checked = prefs.passkeySecurityCenter,
                                    enabled = secEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySecurityCenter = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "网络助手增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "恢复网络助手流量自动校正与剩余流量",
                                    summary = "解除运营商服务下线限制，恢复短信自动查询校正，并在控制中心移动数据开关下方显示剩余流量（修改后重启手机管家生效）",
                                    checked = prefs.securityCenterRestoreNetworkAssistant,
                                    enabled = secEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(securityCenterRestoreNetworkAssistant = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "「恢复网络助手流量自动校正与剩余流量」移植自 ReChronoRain/HyperCeiler（AGPL-3.0），零 DexKit 依赖，同时覆盖手机管家主进程与 .remote 进程；「拦截静默重置自动填充服务」的 DexKit 特征引擎仅在该开关开启时按需延迟加载。修改开关后重启手机管家生效。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_XIAOMI_SCANNER -> {
                        val scannerEnabled = prefs.globalEnabled && prefs.scannerMasterEnabled
                        if (env?.standaloneHyperPasskeyInstalled == true) {
                            item(key = "scanner_passkey_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 HyperPasskey",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启扫一扫，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "通行密钥扫码增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "阻止劫持 FIDO / Passkey 二维码",
                                    summary = "扫描跨设备通行密钥二维码时交由系统与 GMS 正确处理",
                                    checked = prefs.passkeyScanner,
                                    enabled = scannerEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeyScanner = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(text = "零 DexKit 依赖，不影响扫一扫启动性能。修改开关后重启扫一扫生效。")
                        }
                    }

                    HostCatalogRegistry.PKG_CALENDAR -> {
                        val calEnabled = prefs.globalEnabled && prefs.calendarMasterEnabled
                        item { HyperSmallTitle(text = "设置页注入项") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "注入「.ics 文件导入」",
                                    summary = "在小米日历设置页使用原生 Picker 选择 .ics 文件并导入为独立合订集",
                                    checked = prefs.calendarInjectIcsImport,
                                    enabled = calEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectIcsImport = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "注入「预设与合订集管理」",
                                    summary = "课程表、历史上的今天、法定节假日、农历与在线订阅导入及一键整组删除",
                                    checked = prefs.calendarInjectPresets,
                                    enabled = calEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectPresets = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "注入「导出日历为 .ics」",
                                    summary = "将任意本地日历或合订集导出为标准 RFC 5545 .ics 文件",
                                    checked = prefs.calendarInjectExport,
                                    enabled = calEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectExport = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "导入默认行为") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "同名合订集覆盖更新",
                                    summary = "关闭后将保留旧日程并以追加模式写入",
                                    checked = prefs.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
                                    enabled = calEnabled,
                                    onCheckedChange = { checked ->
                                        onUpdatePrefs(
                                            prefs.copy(
                                                dedupMode = if (checked) ImportDedupMode.REPLACE_BY_UID_OR_SOURCE
                                                else ImportDedupMode.APPEND
                                            )
                                        )
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "零存储权限，全程走系统 SAF Picker 选择文件。每个导入的课表、预设或在线订阅均为独立本地子日历，可在小米日历原生日历列表中单独开关显隐与配色，并在「预设与合订集管理」中一键彻底删除。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_XIAOAI -> {
                        val xiaoAiEnabled = prefs.globalEnabled && prefs.xiaoAiMasterEnabled
                        item { HyperSmallTitle(text = "小爱课程表增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "「教务网站导入」原地复活",
                                    summary = "接管小爱课程表设置页已下线的教务导入按钮，直接唤起 .ics 课表导入弹窗",
                                    checked = prefs.xiaoAiReviveAcademicImport,
                                    enabled = xiaoAiEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiReviveAcademicImport = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "接管「课程提醒」入口",
                                    summary = "点击小爱课程表「课程提醒」时弹出智能早课/午休起床闹钟控制面板",
                                    checked = prefs.xiaoAiTakeoverCourseReminder,
                                    enabled = xiaoAiEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiTakeoverCourseReminder = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "音乐播放源增强") }
                        item {
                            val includeCount = prefs.xiaoAiMusicIncludePackages.size
                            val excludeCount = prefs.xiaoAiMusicExcludePackages.size
                            val manageSummary = if (includeCount == 0 && excludeCount == 0) {
                                "已自动识别本机音乐应用，可手动补充或排除"
                            } else {
                                "已手动补充 $includeCount 项 · 排除 $excludeCount 项"
                            }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "屏蔽可选音乐服务推广",
                                    summary = "隐藏「更多可选音乐服务」中未安装应用的广告推荐卡片与曝光追踪",
                                    checked = prefs.xiaoAiHideMusicAds,
                                    enabled = xiaoAiEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiHideMusicAds = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "扩展本地音乐播放源",
                                    summary = "自动识别本机音乐播放器并允许设为默认播放源，支持防重置与语音点歌播控路由",
                                    checked = prefs.xiaoAiCustomMusicSources,
                                    enabled = xiaoAiEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiCustomMusicSources = it))
                                    }
                                )
                                ArrowPreference(
                                    title = "管理本地音乐播放源",
                                    summary = manageSummary,
                                    enabled = xiaoAiEnabled && prefs.xiaoAiCustomMusicSources,
                                    onClick = onOpenXiaoAiMusicSources
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "本机 MCP 服务（超级小爱工具桥）") }
                        item {
                            var mcpState by remember { mutableStateOf(onGetXiaoAiMcpState()) }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "启用本机回环 MCP 服务",
                                    summary = if (mcpState.running) {
                                        "运行中 · ${mcpState.endpointUrl}"
                                    } else {
                                        "已停止 · 固定监听 ${mcpState.endpointUrl}"
                                    },
                                    checked = mcpState.running,
                                    onCheckedChange = { enabled ->
                                        onToggleXiaoAiMcpService(enabled)
                                        mcpState = mcpState.copy(running = enabled)
                                    }
                                )
                                ArrowPreference(
                                    title = "一键复制 MCP 配置 JSON",
                                    summary = "复制到剪贴板后，在小爱「设置 → MCP 服务 → +」粘贴导入",
                                    onClick = onCopyXiaoAiMcpConfigJson
                                )
                                ArrowPreference(
                                    title = "Root 一键写入小爱 MCP 配置",
                                    summary = "自动合并写入 files/mcp/mcp_servers.json（保留已有服务）",
                                    onClick = {
                                        coroutineScope.launch {
                                            val msg = onSyncXiaoAiMcpViaRoot()
                                            onShowFeedback(msg, msg.contains("失败"))
                                        }
                                    }
                                )
                                ArrowPreference(
                                    title = "轮换 Bearer Token",
                                    summary = "当前 Token：${mcpState.maskedToken.ifBlank { "尚未生成" }}",
                                    onClick = {
                                        mcpState = onRotateXiaoAiMcpToken()
                                        onShowFeedback("已轮换 MCP Bearer Token，请重新同步到小爱", false)
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "云端多课表特性") }
                        item {
                            NoteCard(
                                text = "复用小爱已登录态直接调用云端多课表接口：始终新建独立云端课表（存在同名时自动追加序号）、先切换当前表再批量上传课程，并按 5 / 7 / 3（共 15 节，含午间课程）精准同步节数与作息时间，返回小爱后自动刷新生效。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_CONTACTS -> {
                        val contactsEnabled = prefs.globalEnabled && prefs.contactsMasterEnabled
                        item { HyperSmallTitle(text = "小米营业厅净化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "屏蔽小米营业厅广告",
                                    summary = "去除弹窗推荐、推荐卡片、双卡 Banner、充话费与更多服务，并将「0元领副卡」Tab 还原为 SIM 编号",
                                    checked = prefs.contactsBlockBusinessHallAds,
                                    enabled = contactsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(contactsBlockBusinessHallAds = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "屏蔽下线红色提示并恢复数据显示",
                                    summary = "禁用运营商服务下线离线配置，隐藏顶部红色提示横幅，恢复套餐剩余流量、刷新时间与话费余额显示",
                                    checked = prefs.contactsDisableOfflineConfig,
                                    enabled = contactsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(contactsDisableOfflineConfig = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "「屏蔽小米营业厅广告」与「屏蔽下线红色提示并恢复数据显示」移植自 ReChronoRain/HyperCeiler（BusinessHallAdBlock / DisableNetworkAssistantOfflineInfoManager，AGPL-3.0），零 DexKit 依赖。请在 LSPosed 管理器中勾选「通讯录与拨号（com.android.contacts）」作用域并重启通讯录与拨号生效。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_FANQIE -> {
                        val fanqieEnabled = prefs.globalEnabled && prefs.fanqieMasterEnabled
                        if (env?.standaloneFanqieHookInstalled == true) {
                            item(key = "fanqie_standalone_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 FanqieHook",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_FANQIE_STANDALONE}（${env.standaloneFanqieHookVersion}）。请先在 LSPosed 管理器中停用原版模块并重启番茄小说，避免重复 Hook。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "去广告与增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "去除被动广告",
                                    summary = "拦截开屏、阅读器、听书与短剧推广广告，保留主动触发的激励/金币广告",
                                    checked = prefs.fanqieBlockAds,
                                    enabled = fanqieEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(fanqieBlockAds = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "界面净化",
                                    summary = "隐藏 VIP 推广入口与搜索页 AI 悬浮球、横幅及搜索框入口",
                                    checked = prefs.fanqiePurifyUi,
                                    enabled = fanqieEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(fanqiePurifyUi = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "放行本地 VIP 判定",
                                    summary = "放行免广告、听书、自动翻页与离线等本地权益闸门（付费正文仍由服务端校验）",
                                    checked = prefs.fanqieUnlockLocalVip,
                                    enabled = fanqieEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(fanqieUnlockLocalVip = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "反检测环境隐藏",
                                    summary = "过滤应用列表中的 LSPosed、Root 与本模块等敏感包名",
                                    checked = prefs.fanqieAntiDetect,
                                    enabled = fanqieEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(fanqieAntiDetect = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "源自 afwfv/FanqieHook v0.9.3（MIT），仅作用于番茄小说主进程（com.dragon.read），关闭全部开关后零 Hook、零 DexKit 副作用。修改开关后重启番茄小说即可生效。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_COOLAPK -> {
                        val coolapk = prefs.coolapk
                        val coolapkEnabled = prefs.globalEnabled && coolapk.coolapkMasterEnabled
                        if (env?.standaloneCoolApkPurifierInstalled == true) {
                            item(key = "coolapk_standalone_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 Coolapk Purifier",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_COOLAPK_PURIFIER_STANDALONE}（${env.standaloneCoolApkPurifierVersion}）。请先在 LSPosed 管理器中停用原版模块并重启酷安，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "核心广告净化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "拦截开屏与全屏广告",
                                    summary = "屏蔽冷启动与切回前台时的开屏、全屏商业推广广告",
                                    checked = coolapk.coolapkRemoveSplashAds,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveSplashAds = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "净化首页信息流与赞助卡片",
                                    summary = "过滤首页及信息流中的赞助商卡片与推广条目",
                                    checked = coolapk.coolapkRemoveFeedSponsor,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveFeedSponsor = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "净化帖子评论区赞助",
                                    summary = "去除帖子评论流中的商业赞助与插入式推广卡片",
                                    checked = coolapk.coolapkRemoveReplySponsor,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveReplySponsor = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "帖子与推荐净化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "去除帖子详情内推广",
                                    summary = "隐藏帖子正文底部与详情页插入的商业推广块",
                                    checked = coolapk.coolapkRemoveDetailSponsor,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveDetailSponsor = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏帖子相关推荐",
                                    summary = "移除帖子详情页中的相关内容推荐卡片",
                                    checked = coolapk.coolapkRemoveRelatedData,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveRelatedData = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏同话题动态",
                                    summary = "过滤帖子流中混入的同话题推荐动态",
                                    checked = coolapk.coolapkRemoveSameTopicFeed,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveSameTopicFeed = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏话题与机型推荐",
                                    summary = "移除话题页及数码板块内的机型推广推荐卡片",
                                    checked = coolapk.coolapkRemoveTopicDeviceRecommend,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveTopicDeviceRecommend = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏自动评论提示",
                                    summary = "屏蔽帖子底部自动引导评论的浮条或占位提示",
                                    checked = coolapk.coolapkRemoveAutoComment,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveAutoComment = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "搜索与更新") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "隐藏热门搜索与热榜热词",
                                    summary = "净化搜索框默认热词与搜索页热门关键词推荐",
                                    checked = coolapk.coolapkRemoveSearchHotWords,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveSearchHotWords = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏搜索页热榜",
                                    summary = "隐藏搜索页下方的热门榜单卡片",
                                    checked = coolapk.coolapkRemoveSearchHotRankings,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkRemoveSearchHotRankings = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "屏蔽酷安自身更新弹窗",
                                    summary = "拦截酷安应用内版本更新检测提示，保持已审计版本稳定运行",
                                    checked = coolapk.coolapkBlockSelfUpdate,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkBlockSelfUpdate = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "精简底部导航") }
                        item {
                            val currentMask = coolapk.coolapkHiddenBottomNavMask
                            fun toggleNavBit(bit: Int, hide: Boolean) {
                                val nextMask = if (hide) currentMask or bit else currentMask and bit.inv()
                                if ((nextMask and 27) == 27) {
                                    haptics.reject()
                                    onShowFeedback("至少保留一个底部页面入口（首页/数码/发现/我的）", true)
                                    return
                                }
                                onUpdatePrefs(prefs.withCoolApk(coolapk.copy(coolapkHiddenBottomNavMask = nextMask)))
                            }
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "隐藏「首页」标签",
                                    checked = (currentMask and 1) != 0,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = { toggleNavBit(1, it) }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏「数码」标签",
                                    checked = (currentMask and 2) != 0,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = { toggleNavBit(2, it) }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏「发布」按钮",
                                    checked = (currentMask and 4) != 0,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = { toggleNavBit(4, it) }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏「发现」标签",
                                    checked = (currentMask and 8) != 0,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = { toggleNavBit(8, it) }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏「我的」标签",
                                    checked = (currentMask and 16) != 0,
                                    enabled = coolapkEnabled,
                                    onCheckedChange = { toggleNavBit(16, it) }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "移植自 yylsping/coolapk-purifier v2.11.0（MIT），采用版本分桶缓存与后台有界 DexKit 扫描，就绪后自动释放临时 Hook；保留酷安原生液态玻璃底栏与手势体验。已审计版本 16.6.1 ~ 16.7.5，修改开关后重启酷安生效。"
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_BILIBILI -> {
                        val bili = prefs.bilibili
                        val biliEnabled = prefs.globalEnabled && bili.bilibiliMasterEnabled
                        if (env?.standaloneBilibiliInnocentLabInstalled == true) {
                            item(key = "bili_innocent_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 Bilibili Innocent Lab",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_BILIBILI_INNOCENT_LAB_STANDALONE}（${env.standaloneBilibiliInnocentLabVersion}）。请先在 LSPosed 管理器中停用其一并重启哔哩哔哩，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        if (env?.standaloneFuckBiliAdsInstalled == true) {
                            item(key = "bili_fuckads_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到独立版 B 站去广告模块",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_FUCKBILIADS_STANDALONE}（${env.standaloneFuckBiliAdsVersion}）。请先在 LSPosed 管理器中停用其一并重启哔哩哔哩。"
                                )
                            }
                        }
                        if (env?.standaloneBiliRoamingInstalled == true) {
                            item(key = "bili_roaming_conflict_card") {
                                ConflictWarningCard(
                                    title = "检测到 BiliRoaming 模块",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_BILIROAMING_STANDALONE}（${env.standaloneBiliRoamingVersion}）。如同时开启广告净化可能产生重复拦截，请按需保留其一。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "核心广告位净化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "拦截开屏商业广告",
                                    summary = "净化冷启动与切回前台时的开屏商业广告响应",
                                    checked = bili.bilibiliRemoveSplashAds,
                                    enabled = biliEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withBilibili(bili.copy(bilibiliRemoveSplashAds = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "净化首页信息流推广卡",
                                    summary = "过滤首页推荐流中的商业推广与广告创意卡片，放行正常视频",
                                    checked = bili.bilibiliRemoveFeedAds,
                                    enabled = biliEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withBilibili(bili.copy(bilibiliRemoveFeedAds = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "净化动态与搜索页广告卡片",
                                    summary = "过滤动态流与搜索结果页中的商业推广卡片",
                                    checked = bili.bilibiliRemoveDynamicSearchAds,
                                    enabled = biliEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withBilibili(bili.copy(bilibiliRemoveDynamicSearchAds = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "净化视频播放页与详情页推广",
                                    summary = "移除播放页详情、评论区商业推广及完播广告卡片",
                                    checked = bili.bilibiliRemovePlayerDetailAds,
                                    enabled = biliEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withBilibili(bili.copy(bilibiliRemovePlayerDetailAds = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "HyperEnhanced 基于 libxposed 102 原创轻量净化模块（GPL-3.0-or-later），仅按结构化协议字段判定（禁用宽泛文本正则），版本漂移时自动保留原生内容，不做地区解锁或 AI 过滤。修改开关后重启哔哩哔哩生效。"
                            )
                        }
                    }

                    in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET -> {
                        val spec = musicSpec
                        if (spec != null) {
                            superLyricMusicAppDetailItems(
                                spec = spec,
                                installedVersion = installedVersion.takeIf { it != "未知" }.orEmpty(),
                                checked = packageName !in prefs.superLyricDisabledApps,
                                enabled = prefs.globalEnabled,
                                onToggle = { enabled ->
                                    val next = prefs.superLyricDisabledApps.toMutableSet().apply {
                                        if (enabled) remove(packageName) else add(packageName)
                                    }
                                    onUpdatePrefs(prefs.copy(superLyricDisabledApps = next))
                                },
                                standaloneInstalled = env?.standaloneSuperLyricInstalled == true,
                                standaloneVersion = env?.standaloneSuperLyricVersion.orEmpty(),
                                systemServiceActive = prefs.globalEnabled &&
                                    prefs.systemMasterEnabled &&
                                    prefs.superLyricSystemServiceEnabled
                            )
                        }
                    }

                    HostCatalogRegistry.PKG_DESKCLOCK -> {
                        val clockEnabled = prefs.globalEnabled && prefs.deskClockMasterEnabled
                        item { HyperSmallTitle(text = "设置页注入项") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "注入「课表闹钟与上课倒计时」总控",
                                    summary = "在小米时钟设置页注入防呆入口，随时查看或关闭早课/午休闹钟与实时上课倒计时",
                                    checked = prefs.deskClockInjectAlarmControl,
                                    enabled = clockEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(deskClockInjectAlarmControl = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "闹钟页托管提示与折叠收纳",
                                    summary = "在时钟闹钟列表顶部折叠收纳 HyperEnhanced 托管闹钟（默认收起，点击原地展开控制开关或前往管理）",
                                    checked = prefs.deskClockShowManagedAlarmHint,
                                    enabled = clockEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(deskClockShowManagedAlarmHint = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            NoteCard(
                                text = "请在 LSPosed 管理器中勾选「时钟（com.android.deskclock）」作用域并重启时钟后生效。除本设置页外，也可在小米时钟闹钟列表、小爱课程表「课程提醒」以及实时倒计时通知中随时关闭。"
                            )
                        }
                    }

                    else -> {
                        item(key = "unknown_package_card") {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Text(
                                    text = "暂不支持该包名（$packageName）的增强配置，请返回主页选择已适配的宿主应用。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }

                if (relatedLinks.isNotEmpty()) {
                    item(key = "related_settings_title") {
                        HyperSmallTitle(text = "在查找其他设置吗？")
                    }
                    item(key = "related_settings_card") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            relatedLinks.forEach { link ->
                                ArrowPreference(
                                    title = link.title,
                                    summary = link.summary,
                                    onClick = { onNavigateToHostApp(link.packageName) }
                                )
                            }
                        }
                    }
                }
            }

            val activeRestart = restartTarget
            OverlayDialog(
                show = activeRestart != null,
                title = "确认重启「${activeRestart?.second.orEmpty()}」？",
                summary = "将通过 KernelSU 强制停止 ${activeRestart?.second.orEmpty()}（${activeRestart?.first.orEmpty()}）进程以使最新增强设置生效，未保存的页面状态可能会丢失。",
                onDismissRequest = { restartTarget = null }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { restartTarget = null },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "确认重启",
                        colors = hyperWarningTonalTextButtonColors(),
                        onClick = {
                            val target = restartTarget
                            restartTarget = null
                            if (target != null && target.first != HostCatalogRegistry.PKG_SYSTEM) {
                                onConfirmRestartApp(target.first, target.second)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OverlayDialog(
                show = confirmRebootForSystem,
                title = "确认冷重启手机？",
                summary = "将立即重启设备以使系统框架（system_server）的通行密钥与超级歌词服务变更生效，请确保未保存的工作已妥善保存。",
                onDismissRequest = { confirmRebootForSystem = false }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { confirmRebootForSystem = false },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "立即重启",
                        colors = hyperDestructiveTextButtonColors(),
                        onClick = {
                            confirmRebootForSystem = false
                            onRebootDevice()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OverlayDialog(
                show = confirmRestartSystemUi,
                title = "确认重启系统界面？",
                summary = "将重启 SystemUI 进程以使状态栏图标调整与美化生效，屏幕会短暂黑屏并在数秒内自动恢复，无需冷重启。",
                onDismissRequest = { confirmRestartSystemUi = false }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { confirmRestartSystemUi = false },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "确认重启",
                        colors = hyperWarningTonalTextButtonColors(),
                        onClick = {
                            confirmRestartSystemUi = false
                            onRestartSystemUi()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConflictWarningCard(title: String, body: String) {
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.primary
            )
            Text(
                text = body,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun NoteCard(text: String) {
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(16.dp)
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}
