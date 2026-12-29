package com.hyper.enhanced.ui.shell.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperHeroIconKind
import com.hyper.enhanced.design.HyperHeroWatermarkIcon
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.ui.shell.model.HealthCheckTarget
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.HostAppEntry
import com.hyper.enhanced.ui.shell.model.ScopeDiagnostic
import com.hyper.enhanced.ui.shell.model.countBilibiliActiveFeatures
import com.hyper.enhanced.ui.shell.model.countCoolApkActiveFeatures
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

private val CompactSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

@Composable
internal fun HyperSmallTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = CompactSmallTitleMargin
    )
}

private enum class PowerMenuAction(
    val title: String,
    val summary: String,
    val dialogTitle: String,
    val dialogSummary: String,
    val confirmLabel: String
) {
    RESTART_REGULAR_SCOPES(
        title = "重启常规作用域",
        summary = "不含 SystemUI 与系统框架",
        dialogTitle = "确认重启常规作用域？",
        dialogSummary = "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫、通讯录与拨号、番茄小说、酷安、哔哩哔哩及已安装的超级歌词音乐应用进程，使最新配置生效（不含 SystemUI 与系统框架）。",
        confirmLabel = "确认重启"
    ),
    RESTART_SYSTEM_UI(
        title = "重启 SystemUI",
        summary = "快速重启系统界面",
        dialogTitle = "确认重启系统界面？",
        dialogSummary = "将重启 SystemUI 进程，屏幕会短暂黑屏并在数秒内自动恢复，无需冷重启。",
        confirmLabel = "确认重启"
    ),
    REBOOT_DEVICE(
        title = "冷重启",
        summary = "重启手机以使系统框架生效",
        dialogTitle = "确认冷重启手机？",
        dialogSummary = "将立即重启设备以使系统框架（system_server）作用域生效，请确保未保存的工作已妥善保存。",
        confirmLabel = "立即重启"
    )
}

@Composable
internal fun HomeAppsTab(
    env: HostEnvironmentSnapshot?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    bottomNavPadding: Dp,
    listState: LazyListState = rememberLazyListState(),
    onRefreshEnv: () -> Unit,
    onToggleGlobalEnabled: (Boolean) -> Unit,
    onOpenHostApp: (String) -> Unit,
    onRestartRegularScopes: () -> Unit,
    onRestartSystemUi: () -> Unit,
    onRebootDevice: () -> Unit,
    isFirstPartyOnly: Boolean = false
) {
    val scrollBehavior = MiuixScrollBehavior()
    val focusManager = LocalFocusManager.current
    var pendingPowerAction by remember { mutableStateOf<PowerMenuAction?>(null) }
    val powerMenuEntry = remember {
        DropdownEntry(
            items = PowerMenuAction.entries.map { action ->
                DropdownItem(
                    text = action.title,
                    summary = action.summary,
                    onClick = { pendingPowerAction = action }
                )
            }
        )
    }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val globalEnabled = prefs.globalEnabled
    val rootGranted = env?.kernelSuRootGranted == true
    val lsposedActive = env?.lsposedActive == true
    val fullyActive = globalEnabled && env != null && rootGranted && lsposedActive
    val partialActive = globalEnabled && env != null && !fullyActive && (rootGranted || lsposedActive)
    val notActive = globalEnabled && env != null && !fullyActive && !partialActive

    val homeIconKind = when {
        !globalEnabled -> HyperHeroIconKind.DISABLED
        env == null -> HyperHeroIconKind.LOADING
        fullyActive -> HyperHeroIconKind.OK
        partialActive -> HyperHeroIconKind.PARTIAL
        else -> HyperHeroIconKind.FAILED
    }

    val heroContainer by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFF3F1D21)
            notActive -> Color(0xFFFDECEE)
            fullyActive && isDark -> Color(0xFF1B3824)
            fullyActive -> Color(0xFFE6F4EA)
            partialActive && isDark -> Color(0xFF362814)
            partialActive -> Color(0xFFFFF4E2)
            else -> MiuixTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(280),
        label = "heroContainerColor"
    )
    val heroTitleColor by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFFFECED)
            notActive -> Color(0xFF5F1418)
            fullyActive && isDark -> Color(0xFFF4F8F5)
            fullyActive -> Color(0xFF123821)
            partialActive && isDark -> Color(0xFFFAF4EA)
            partialActive -> Color(0xFF4A3008)
            else -> MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "heroTitleColor"
    )
    val heroSubContent by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFE5B5B9)
            notActive -> Color(0xFF8C2D32)
            fullyActive && isDark -> Color(0xFFC4D6CA)
            fullyActive -> Color(0xFF41634E)
            partialActive && isDark -> Color(0xFFD6C8B4)
            partialActive -> Color(0xFF755A32)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroSubContentColor"
    )
    val heroBadgeColor by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFFFF6B73)
            notActive -> Color(0xFFD93025)
            fullyActive && isDark -> Color(0xFF30C45A)
            fullyActive -> Color(0xFF28A745)
            partialActive && isDark -> Color(0xFFE0A03B)
            partialActive -> Color(0xFFC87D14)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "heroBadgeColor"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = if (fullyActive || notActive) 1.02f else if (partialActive) 0.98f else 0.94f,
        animationSpec = HyperMotion.SnappySpring,
        label = "heroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = when {
            (fullyActive || notActive) && isDark -> 0.90f
            fullyActive || notActive -> 0.86f
            partialActive && isDark -> 0.86f
            partialActive -> 0.82f
            !globalEnabled -> 0.52f
            else -> 0.55f
        },
        animationSpec = HyperMotion.EffectSpring,
        label = "heroWatermarkAlpha"
    )

    val systemActive = if (globalEnabled && prefs.systemMasterEnabled) {
        listOf(
            prefs.passkeySystemServer,
            prefs.superLyricSystemServiceEnabled,
            prefs.systemMediaVolumeStepsEnabled
        ).count { it }
    } else 0
    val systemUiActive = if (globalEnabled && prefs.systemUiIcons.systemUiMasterEnabled) {
        prefs.systemUiIcons.activeGroupCount()
    } else 0
    val systemUiTargets = remember(prefs.globalEnabled, prefs.systemUiIcons, systemUiActive) {
        if (!prefs.globalEnabled || !prefs.systemUiIcons.systemUiMasterEnabled || systemUiActive == 0) emptyList()
        else listOf(HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH))
    }
    val systemTargets = remember(prefs) {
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
    }
    val settingsTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.settingsMasterEnabled) emptyList()
        else buildList {
            if (prefs.passkeySettings) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.PKG_SETTINGS))
            }
            if (prefs.settingsShowGoogleEntry) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.KEY_SETTINGS_HEALTH))
            }
        }
    }
    val settingsActive = settingsTargets.size
    val homeActive = if (globalEnabled && prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) 1 else 0
    val calActive = if (globalEnabled && prefs.calendarMasterEnabled) {
        listOf(
            prefs.calendarInjectIcsImport,
            prefs.calendarInjectPresets,
            prefs.calendarInjectExport
        ).count { it }
    } else 0
    val xiaoAiActive = if (globalEnabled && prefs.xiaoAiMasterEnabled) {
        listOf(
            prefs.xiaoAiReviveAcademicImport,
            prefs.xiaoAiTakeoverCourseReminder,
            prefs.xiaoAiHideMusicAds,
            prefs.xiaoAiCustomMusicSources
        ).count { it }
    } else 0
    val clockActive = if (globalEnabled && prefs.deskClockMasterEnabled) {
        listOf(
            prefs.deskClockInjectAlarmControl,
            prefs.deskClockShowManagedAlarmHint
        ).count { it }
    } else 0
    val secTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.securityCenterMasterEnabled) emptyList()
        else buildList {
            if (prefs.passkeySecurityCenter) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.PKG_SECURITY_CENTER))
            }
            if (prefs.securityCenterRestoreNetworkAssistant) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH))
            }
        }
    }
    val secActive = secTargets.size
    val scannerActive = if (globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
    val contactsTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.contactsMasterEnabled) emptyList()
        else buildList {
            if (prefs.contactsBlockBusinessHallAds) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.PKG_CONTACTS))
            }
            if (prefs.contactsDisableOfflineConfig) {
                add(HealthCheckTarget(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH))
            }
        }
    }
    val contactsActive = contactsTargets.size
    val fanqieActive = if (globalEnabled && prefs.fanqieMasterEnabled) {
        listOf(
            prefs.fanqieBlockAds,
            prefs.fanqiePurifyUi,
            prefs.fanqieUnlockLocalVip,
            prefs.fanqieAntiDetect
        ).count { it }
    } else 0
    val coolapkActive = if (globalEnabled && prefs.coolapk.coolapkMasterEnabled) {
        countCoolApkActiveFeatures(prefs.coolapk)
    } else 0
    val bilibiliActive = if (globalEnabled && prefs.bilibili.bilibiliMasterEnabled) {
        countBilibiliActiveFeatures(prefs.bilibili)
    } else 0
    val superLyricInstalledVersions = remember(env) {
        env?.installedSuperLyricMusicVersions.orEmpty()
    }

    val (systemApps, thirdPartyApps) = remember(
        env,
        globalEnabled,
        prefs.superLyricDisabledApps,
        systemActive,
        systemTargets,
        systemUiActive,
        systemUiTargets,
        settingsActive,
        settingsTargets,
        homeActive,
        calActive,
        xiaoAiActive,
        clockActive,
        secActive,
        secTargets,
        scannerActive,
        contactsActive,
        contactsTargets,
        fanqieActive,
        coolapkActive,
        bilibiliActive,
        superLyricInstalledVersions
    ) {
        val systemDiag = diagnoseAppScopes(env, systemActive, systemTargets)
        val systemUiDiag = diagnoseAppScopes(env, systemUiActive, systemUiTargets)
        val settingsDiag = diagnoseAppScopes(env, settingsActive, settingsTargets)
        val homeDiag = diagnoseAppScopes(env, homeActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_MIUI_HOME)))
        val calDiag = diagnoseAppScopes(env, calActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_CALENDAR)))
        val xiaoAiDiag = diagnoseAppScopes(env, xiaoAiActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOAI)))
        val clockDiag = diagnoseAppScopes(env, clockActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_DESKCLOCK)))
        val secDiag = diagnoseAppScopes(env, secActive, secTargets)
        val scannerDiag = diagnoseAppScopes(env, scannerActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOMI_SCANNER)))
        val contactsDiag = diagnoseAppScopes(env, contactsActive, contactsTargets)
        val fanqieDiag = diagnoseAppScopes(env, fanqieActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_FANQIE)))
        val coolapkDiag = diagnoseAppScopes(env, coolapkActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_COOLAPK)))
        val bilibiliDiag = diagnoseAppScopes(env, bilibiliActive, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_BILIBILI)))

        fun ScopeDiagnostic.toRowBadgeState(): HookBadgeState =
            if (badgeState == HookBadgeState.FAILED && isPartial) HookBadgeState.PARTIAL else badgeState

        val miuiPlayerPkg = "com.miui.player"
        fun musicAppEntry(pkg: String): HostAppEntry? {
            val installedVer = superLyricInstalledVersions[pkg] ?: return null
            val spec = HostCatalogRegistry.findMusicApp(pkg) ?: return null
            val active = if (globalEnabled && pkg !in prefs.superLyricDisabledApps) 1 else 0
            val diag = diagnoseAppScopes(env, active, listOf(HealthCheckTarget(pkg)))
            return HostAppEntry(
                packageName = pkg,
                displayName = spec.displayName,
                subtitle = pkg,
                verifiedVersion = "SuperLyric 4.2",
                installedVersion = installedVer,
                installed = true,
                keywords = "${spec.displayName} $pkg 超级歌词 superlyric 歌词 ${spec.acquireMode.label}",
                badgeText = "$active/1",
                badgeState = diag.toRowBadgeState(),
                failureSummary = diag.shortSummary
            )
        }

        val sysList = buildList {
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_SYSTEM,
                    displayName = "系统框架",
                    subtitle = HostCatalogRegistry.PKG_SYSTEM,
                    verifiedVersion = "HyperOS 4 / Android 17",
                    installedVersion = env?.let {
                        "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
                    } ?: "检测中",
                    installed = true,
                    keywords = "系统框架 system system_server 通行密钥 passkey fido gms 超级歌词 superlyric 歌词 超级岛 hyperlyric 媒体音量 音量阶数 volume steps 控制中心",
                    badgeText = "$systemActive/3",
                    badgeState = systemDiag.toRowBadgeState(),
                    failureSummary = systemDiag.shortSummary,
                    customSymbol = MiuixIcons.Symbol.Layers
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_SYSTEMUI,
                    displayName = "系统界面",
                    subtitle = HostCatalogRegistry.PKG_SYSTEMUI,
                    verifiedVersion = "HyperOS 4 / Android 17",
                    installedVersion = env?.let {
                        "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
                    } ?: "检测中",
                    installed = true,
                    keywords = "系统界面 systemui 状态栏 图标 图标调整 图标美化 双排信号 自定义wifi 电池 组合图标 左侧容器 hyper helper",
                    badgeText = "$systemUiActive/3",
                    badgeState = systemUiDiag.toRowBadgeState(),
                    failureSummary = systemUiDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_SETTINGS,
                    displayName = "设置",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.settingsVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.settingsVersion?.isNotBlank() ?: true,
                    keywords = "设置 系统设置 settings google gms 谷歌 显示 google 设置 hyper helper 通行密钥 passkey 自动填充",
                    badgeText = "$settingsActive/2",
                    badgeState = settingsDiag.toRowBadgeState(),
                    failureSummary = settingsDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_MIUI_HOME,
                    displayName = "系统桌面",
                    verifiedVersion = "HyperOS 4 (8.01.02.9262)",
                    installedVersion = env?.miuiHomeVersion.orEmpty().ifBlank { "未安装" },
                    installed = env?.miuiHomeVersion?.isNotBlank() ?: true,
                    keywords = "系统桌面 桌面 miuihome launcher 预测性返回 返回手势 predictive back 手势 hyper helper",
                    badgeText = "$homeActive/1",
                    badgeState = homeDiag.toRowBadgeState(),
                    failureSummary = homeDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_CALENDAR,
                    displayName = "日历",
                    verifiedVersion = "18.0.1.36",
                    installedVersion = env?.calendarVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.calendarInstalled ?: true,
                    keywords = "日历 calendar ics 导入 导出 预设 合订集 历史上的今天 农历 节假日",
                    badgeText = "$calActive/3",
                    badgeState = calDiag.toRowBadgeState(),
                    failureSummary = calDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_XIAOAI,
                    displayName = "超级小爱",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.xiaoAiVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.xiaoAiInstalled ?: true,
                    keywords = "超级小爱 小爱 课程表 教务 教务网站导入 课程提醒 voiceassist ics 闹钟 倒计时 音乐 音乐播放源 播放源 去广告 推广 md3music 本地音乐",
                    badgeText = "$xiaoAiActive/4",
                    badgeState = xiaoAiDiag.toRowBadgeState(),
                    failureSummary = xiaoAiDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_DESKCLOCK,
                    displayName = "时钟",
                    verifiedVersion = "18.28.0",
                    installedVersion = env?.deskClockVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.deskClockInstalled ?: true,
                    keywords = "时钟 闹钟 deskclock 早八 课表联动 倒计时 防呆 托管闹钟 折叠 收纳 徽标",
                    badgeText = "$clockActive/2",
                    badgeState = clockDiag.toRowBadgeState(),
                    failureSummary = clockDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_SECURITY_CENTER,
                    displayName = "手机管家",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.securityCenterVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.securityCenterVersion?.isNotBlank() ?: true,
                    keywords = "手机管家 安全中心 securitycenter 网络助手 流量 自动校正 剩余流量 控制中心 运营商 通行密钥 passkey 防重置 自动填充 凭据管理",
                    badgeText = "$secActive/2",
                    badgeState = secDiag.toRowBadgeState(),
                    failureSummary = secDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_XIAOMI_SCANNER,
                    displayName = "扫一扫",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.scannerVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.scannerVersion?.isNotBlank() ?: true,
                    keywords = "扫一扫 扫码 scanner 通行密钥 passkey fido 二维码",
                    badgeText = "$scannerActive/1",
                    badgeState = scannerDiag.toRowBadgeState(),
                    failureSummary = scannerDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HostCatalogRegistry.PKG_CONTACTS,
                    displayName = "通讯录与拨号",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.contactsVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.contactsVersion?.isNotBlank() ?: true,
                    keywords = "通讯录 拨号 电话 小米营业厅 营业厅 广告 去广告 充话费 更多服务 0元领副卡 离线 下线 红色提示 套餐查询 话费提醒 余额 流量 contacts businesshall hyperceiler",
                    badgeText = "$contactsActive/2",
                    badgeState = contactsDiag.toRowBadgeState(),
                    failureSummary = contactsDiag.shortSummary
                )
            )
            if (!isFirstPartyOnly) {
                musicAppEntry(miuiPlayerPkg)?.let(::add)
            }
        }

        val thirdPartyMusic = if (isFirstPartyOnly) {
            emptyList()
        } else {
            HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS
                .filter { it.packageName != miuiPlayerPkg && it.packageName in superLyricInstalledVersions }
                .sortedBy { it.displayName.lowercase() }
                .mapNotNull { musicAppEntry(it.packageName) }
        }

        val thirdList = if (isFirstPartyOnly) {
            emptyList()
        } else {
            buildList {
            if (env == null || env.fanqieInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_FANQIE,
                        displayName = "番茄小说",
                        verifiedVersion = "7.4.3.32",
                        installedVersion = env?.fanqieVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.fanqieInstalled ?: true,
                        keywords = "番茄 番茄小说 小说 去广告 开屏 阅读器 听书 净化 vip 反检测 fanqie dragon read",
                        badgeText = "$fanqieActive/4",
                        badgeState = fanqieDiag.toRowBadgeState(),
                        failureSummary = fanqieDiag.shortSummary
                    )
                )
            }
            if (env == null || env.coolapkInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_COOLAPK,
                        displayName = "酷安",
                        verifiedVersion = "16.6.1 ~ 16.7.5",
                        installedVersion = env?.coolapkVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.coolapkInstalled ?: true,
                        keywords = "酷安 coolapk market 去广告 开屏 信息流 赞助 评论区 推广 热搜 热榜 屏蔽更新 底部导航 purifier",
                        badgeText = "$coolapkActive/12",
                        badgeState = coolapkDiag.toRowBadgeState(),
                        failureSummary = coolapkDiag.shortSummary
                    )
                )
            }
            if (env == null || env.bilibiliInstalled) {
                add(
                    HostAppEntry(
                        packageName = HostCatalogRegistry.PKG_BILIBILI,
                        displayName = "哔哩哔哩",
                        verifiedVersion = "7.x ~ 8.x",
                        installedVersion = env?.bilibiliVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.bilibiliInstalled ?: true,
                        keywords = "哔哩哔哩 b站 bilibili danmaku bili 去广告 开屏 信息流 动态 搜索 播放页 详情页 完播 推广",
                        badgeText = "$bilibiliActive/4",
                        badgeState = bilibiliDiag.toRowBadgeState(),
                        failureSummary = bilibiliDiag.shortSummary
                    )
                )
            }
                addAll(thirdPartyMusic)
            }
        }
        sysList to thirdList
    }

    val filteredSystemApps = remember(systemApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) systemApps
        else systemApps.filter {
            it.displayName.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q)
        }
    }
    val filteredThirdPartyApps = remember(thirdPartyApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) thirdPartyApps
        else thirdPartyApps.filter {
            it.displayName.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "HyperEnhanced",
                    scrollBehavior = scrollBehavior,
                    actions = {
                        OverlayIconDropdownMenu(
                            entry = powerMenuEntry,
                            renderInRootScaffold = false
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Power,
                                    contentDescription = "电源与重启菜单",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = bottomNavPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        cornerRadius = 20.dp,
                        colors = CardDefaults.defaultColors(color = heroContainer),
                        pressFeedbackType = PressFeedbackType.Sink
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clipToBounds()
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onRefreshEnv)
                                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val lspApi = remember(lsposedFramework) {
                                    Regex("""API\s*(\d+)""", RegexOption.IGNORE_CASE)
                                        .find(lsposedFramework)?.groupValues?.getOrNull(1) ?: "102"
                                }
                                Text(
                                    text = when {
                                        !globalEnabled -> "已停用 · 未工作"
                                        env == null -> "检测中"
                                        fullyActive -> "已激活 · 工作中"
                                        partialActive -> "部分激活 · 受限中"
                                        else -> "未激活 · 已停止"
                                    },
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = heroTitleColor
                                )
                                Text(
                                    text = when {
                                        env == null -> "ROOT · 检测中"
                                        rootGranted -> "ROOT · 已授权"
                                        else -> "ROOT · 未授权"
                                    },
                                    style = MiuixTheme.textStyles.body2,
                                    color = heroSubContent
                                )
                                Text(
                                    text = when {
                                        env == null -> "LSPosed · 检测中"
                                        lsposedActive -> "LSPosed · API $lspApi"
                                        else -> "LSPosed · 未激活"
                                    },
                                    style = MiuixTheme.textStyles.body2,
                                    color = heroSubContent
                                )
                                if (env?.hyperOsRustRuntimeActive == true) {
                                    Text(
                                        text = "Rust Runtime · ${env.hyperOsRustRuntimeVersion.ifBlank { "已启用" }}",
                                        style = MiuixTheme.textStyles.body2,
                                        color = heroSubContent
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(112.dp)
                                    .fillMaxHeight()
                                    .clickable {
                                        onToggleGlobalEnabled(!globalEnabled)
                                    }
                            ) {
                                HyperHeroWatermarkIcon(
                                    kind = homeIconKind,
                                    tint = heroBadgeColor,
                                    scale = watermarkScale,
                                    alpha = watermarkAlpha,
                                    contentDescription = if (globalEnabled) "关闭模块总开关" else "开启模块总开关",
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                )
                            }
                        }
                    }
                }

                item {
                    InputField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        onSearch = { focusManager.clearFocus() },
                        expanded = false,
                        onExpandedChange = {},
                        label = "搜索应用名、包名或增强功能",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
                }

                if (filteredSystemApps.isEmpty() && filteredThirdPartyApps.isEmpty()) {
                    item {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "未找到匹配的应用",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                } else {
                    if (filteredSystemApps.isNotEmpty()) {
                        item { HyperSmallTitle(text = "系统应用与框架") }
                        item {
                            HyperCeilerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                filteredSystemApps.forEach { app ->
                                    HostAppRow(
                                        entry = app,
                                        onClick = { onOpenHostApp(app.packageName) }
                                    )
                                }
                            }
                        }
                    }
                    if (filteredThirdPartyApps.isNotEmpty()) {
                        item { HyperSmallTitle(text = "第三方应用") }
                        item {
                            HyperCeilerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                filteredThirdPartyApps.forEach { app ->
                                    HostAppRow(
                                        entry = app,
                                        onClick = { onOpenHostApp(app.packageName) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val activePower = pendingPowerAction
        OverlayDialog(
            show = activePower != null,
            title = activePower?.dialogTitle.orEmpty(),
            summary = if (activePower == PowerMenuAction.RESTART_REGULAR_SCOPES && isFirstPartyOnly) {
                "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫及通讯录与拨号进程，使最新配置生效（不含 SystemUI 与系统框架）。"
            } else {
                activePower?.dialogSummary.orEmpty()
            },
            onDismissRequest = { pendingPowerAction = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingPowerAction = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = activePower?.confirmLabel ?: "确认",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val action = pendingPowerAction
                        pendingPowerAction = null
                        when (action) {
                            PowerMenuAction.RESTART_REGULAR_SCOPES -> onRestartRegularScopes()
                            PowerMenuAction.RESTART_SYSTEM_UI -> onRestartSystemUi()
                            PowerMenuAction.REBOOT_DEVICE -> onRebootDevice()
                            null -> Unit
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HostAppRow(
    entry: HostAppEntry,
    onClick: () -> Unit
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val neutralBadgeBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val iconBitmap = if (entry.customSymbol == null) rememberShellAppIconBitmap(entry.packageName) else null

    val isWarningOrFailed = (entry.badgeState == HookBadgeState.FAILED || entry.badgeState == HookBadgeState.PARTIAL) &&
        !entry.failureSummary.isNullOrBlank()
    val summaryText = if (isWarningOrFailed) entry.failureSummary.orEmpty() else entry.subtitle
    val summaryColor = when (entry.badgeState) {
        HookBadgeState.FAILED -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        HookBadgeState.PARTIAL -> if (isWarningOrFailed) {
            BasicComponentDefaults.summaryColor(color = if (isDark) Color(0xFFF5B94C) else Color(0xFFB45309))
        } else {
            BasicComponentDefaults.summaryColor()
        }
        else -> BasicComponentDefaults.summaryColor()
    }

    val (badgeBg, badgeFg) = when (entry.badgeState) {
        HookBadgeState.ACTIVE -> if (isDark) {
            Color(0xFF1D3D27) to Color(0xFF4ADE80)
        } else {
            Color(0xFFE6F4EA) to Color(0xFF1E7E34)
        }
        HookBadgeState.PARTIAL -> if (isDark) {
            Color(0xFF362814) to Color(0xFFF5B94C)
        } else {
            Color(0xFFFFF4E2) to Color(0xFFB45309)
        }
        HookBadgeState.DISABLED -> if (isDark) {
            Color.White.copy(alpha = 0.10f) to Color.White.copy(alpha = 0.60f)
        } else {
            Color.Black.copy(alpha = 0.06f) to Color(0xFF6B7280)
        }
        HookBadgeState.FAILED -> if (isDark) {
            Color(0xFF3F1D21) to Color(0xFFFF8A90)
        } else {
            Color(0xFFFDECEE) to Color(0xFFC62828)
        }
    }

    ArrowPreference(
        title = entry.displayName,
        summary = summaryText,
        summaryColor = summaryColor,
        startAction = {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = entry.displayName,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(neutralBadgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Symbol(
                        symbol = entry.customSymbol ?: MiuixIcons.Symbol.Key,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        endActions = {
            HyperStatusBadge(
                text = entry.badgeText,
                containerColor = badgeBg,
                contentColor = badgeFg,
                modifier = Modifier.widthIn(min = 42.dp)
            )
        },
        onClick = onClick
    )
}
