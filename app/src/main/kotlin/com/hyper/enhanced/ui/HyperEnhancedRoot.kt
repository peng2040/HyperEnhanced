package com.hyper.enhanced.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastRoundToInt
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.fanqie.FanqieConstants
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.superlyric.SuperLyricConstants
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlurEffect
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Error1
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.Prohibit
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Serializable
internal sealed interface HyperRoute : NavKey {
    @Serializable
    data object Main : HyperRoute

    @Serializable
    data class HostApp(val packageName: String) : HyperRoute

    @Serializable
    data object ThemeSettings : HyperRoute

    @Serializable
    data object XiaoAiMusicSources : HyperRoute
}

internal fun NavBackStack.pushUnique(route: HyperRoute) {
    if (route !in this) {
        add(route)
    }
}

internal fun NavBackStack.popSafe() {
    if (size > 1) {
        removeAt(lastIndex)
    }
}

internal fun NavBackStack.navigateToPackage(route: HyperRoute) {
    if (lastOrNull() == route) return
    if (route in this) {
        while (size > 1 && last() != route) {
            removeAt(lastIndex)
        }
    } else {
        add(route)
    }
}

internal data class RelatedSettingLink(
    val packageName: String,
    val title: String,
    val summary: String
)

internal fun buildRelatedSettings(
    currentPackage: String,
    installedMusicPackages: Set<String>,
    installedPackages: Set<String>? = null
): List<RelatedSettingLink> {
    val passkeyGroup = listOf(
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_SYSTEM,
            title = "系统框架 · 通行密钥修复",
            summary = "修复 RequestSession 混合扫码与 GMS 原生 CredMan 选择器"
        ),
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_SETTINGS,
            title = "系统设置 · 通行密钥入口",
            summary = "恢复通行密钥/自动填充设置项并修复第三方管理器开关"
        ),
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_SECURITY_CENTER,
            title = "手机管家 · 防重置保护",
            summary = "拦截开机或后台静默重置自动填充与凭据管理服务"
        ),
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_XIAOMI_SCANNER,
            title = "扫一扫 · 扫码放行",
            summary = "阻止小米扫一扫劫持 FIDO / Passkey 二维码"
        )
    )
    val scheduleGroup = listOf(
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_CALENDAR,
            title = "日历 · .ics 与合订集",
            summary = "导入/导出课表与预设日历合订集"
        ),
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_XIAOAI,
            title = "超级小爱 · 课表与提醒",
            summary = "教务导入复活、课程提醒入口与音乐播放源"
        ),
        RelatedSettingLink(
            packageName = HyperOsEnvironment.PKG_DESKCLOCK,
            title = "时钟 · 课表闹钟总控",
            summary = "早课/午休闹钟与实时上课倒计时总控入口"
        )
    )
    val links = LinkedHashMap<String, RelatedSettingLink>()
    fun addLink(link: RelatedSettingLink) {
        if (link.packageName == currentPackage || link.packageName in links) return
        if (installedPackages != null &&
            link.packageName != HyperOsEnvironment.PKG_SYSTEM &&
            link.packageName !in installedPackages
        ) {
            return
        }
        links[link.packageName] = link
    }
    if (passkeyGroup.any { it.packageName == currentPackage }) {
        passkeyGroup.forEach(::addLink)
    }
    if (scheduleGroup.any { it.packageName == currentPackage }) {
        scheduleGroup.forEach(::addLink)
    }
    if (currentPackage == HyperOsEnvironment.PKG_SYSTEM) {
        SuperLyricConstants.SUPPORTED_MUSIC_APPS
            .filter { it.packageName in installedMusicPackages }
            .sortedBy { it.displayName.lowercase() }
            .forEach { spec ->
                addLink(
                    RelatedSettingLink(
                        packageName = spec.packageName,
                        title = "${spec.displayName} · 超级歌词适配",
                        summary = "管理该音乐应用的歌词提取开关"
                    )
                )
            }
    } else if (currentPackage in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES) {
        addLink(
            RelatedSettingLink(
                packageName = HyperOsEnvironment.PKG_SYSTEM,
                title = "系统框架 · 超级歌词服务",
                summary = "管理 super_lyric.v4 / 3.x 服务、生态探测与调试选项"
            )
        )
    }
    return links.values.toList()
}

private data class HyperNavTab(
    val label: String,
    val symbol: VariableSymbol
)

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
        dialogSummary = "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫、番茄小说及已安装的超级歌词音乐应用进程，使最新配置生效（不含 SystemUI 与系统框架）。",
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

data class FeedbackBannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.nanoTime()
)

private enum class HookBadgeState {
    ACTIVE,
    DISABLED,
    FAILED
}

private enum class HeroIconKind {
    OK,
    PARTIAL,
    FAILED,
    DISABLED,
    LOADING
}

private data class ScopeDiagnostic(
    val badgeState: HookBadgeState,
    val isPartial: Boolean = false,
    val shortSummary: String? = null,
    val detailReasons: List<String> = emptyList(),
    val showObservedScopes: Boolean = false
)

private fun scopeDisplayName(pkg: String): String = when (pkg) {
    HyperOsEnvironment.PKG_SYSTEM -> "系统框架"
    HyperOsEnvironment.PKG_CALENDAR -> "日历"
    HyperOsEnvironment.PKG_XIAOAI -> "超级小爱"
    HyperOsEnvironment.PKG_DESKCLOCK -> "时钟"
    HyperOsEnvironment.PKG_SETTINGS -> "系统设置"
    HyperOsEnvironment.PKG_SECURITY_CENTER -> "手机管家"
    HyperOsEnvironment.PKG_XIAOMI_SCANNER -> "扫一扫"
    HyperOsEnvironment.PKG_FANQIE -> "番茄小说"
    else -> SuperLyricConstants.SUPPORTED_MUSIC_APPS.firstOrNull { it.packageName == pkg }?.displayName ?: pkg
}

private fun isScopeInstalled(env: EnvironmentStatus, pkg: String): Boolean = when (pkg) {
    HyperOsEnvironment.PKG_SYSTEM -> true
    HyperOsEnvironment.PKG_CALENDAR -> env.calendarInstalled
    HyperOsEnvironment.PKG_XIAOAI -> env.xiaoAiInstalled
    HyperOsEnvironment.PKG_DESKCLOCK -> env.deskClockInstalled
    HyperOsEnvironment.PKG_SETTINGS -> env.settingsVersion.isNotBlank()
    HyperOsEnvironment.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank()
    HyperOsEnvironment.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank()
    HyperOsEnvironment.PKG_FANQIE -> env.fanqieInstalled
    in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES -> env.installedSuperLyricMusicVersions.containsKey(pkg)
    else -> true
}

private fun isScopeChecked(scopes: Set<String>, pkg: String): Boolean =
    if (pkg == HyperOsEnvironment.PKG_SYSTEM) {
        "system" in scopes || "android" in scopes
    } else {
        pkg in scopes
    }

private data class HealthCheckTarget(
    val scopePackage: String,
    val healthKey: String = scopePackage
)

private fun healthDisplayName(target: HealthCheckTarget): String = when (target.healthKey) {
    HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH -> "系统框架（超级歌词）"
    HyperOsEnvironment.KEY_SETTINGS_HEALTH -> "系统设置（Google 设置）"
    HyperOsEnvironment.PKG_SYSTEM -> "系统框架（通行密钥）"
    HyperOsEnvironment.PKG_SETTINGS -> "系统设置（通行密钥）"
    else -> scopeDisplayName(target.scopePackage)
}

private fun diagnoseAppScopes(
    env: EnvironmentStatus?,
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

private val HYPEROS_4_REGEX = Regex("""(?:^|OS|HyperOS\s*)4(?:\.|$)""", RegexOption.IGNORE_CASE)

private fun isAppEnvExactMatch(
    packageName: String,
    env: EnvironmentStatus?,
    verifiedVersion: String
): Boolean {
    if (env == null) return false
    val isHyperOs4 = env.sdkInt >= 37 || HYPEROS_4_REGEX.containsMatchIn(env.hyperOsVersion)
    return when (packageName) {
        HyperOsEnvironment.PKG_SYSTEM -> env.sdkInt >= 37 && isHyperOs4
        HyperOsEnvironment.PKG_CALENDAR ->
            env.calendarVersion.substringBefore(" (").trim() == verifiedVersion
        HyperOsEnvironment.PKG_DESKCLOCK ->
            env.deskClockVersion.substringBefore(" (").trim() == verifiedVersion
        HyperOsEnvironment.PKG_XIAOAI -> env.xiaoAiInstalled && isHyperOs4
        HyperOsEnvironment.PKG_SETTINGS -> env.settingsVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_FANQIE -> {
            val code = Regex("""\((\d+)\)""").find(env.fanqieVersion)?.groupValues?.getOrNull(1)?.toLongOrNull()
            env.fanqieInstalled && code != null && code in FanqieConstants.AUDITED_VERSION_CODES
        }
        in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES ->
            env.installedSuperLyricMusicVersions.containsKey(packageName)
        else -> false
    }
}

private data class HostAppEntry(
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

@Composable
fun HyperEnhancedRoot(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    feedbackBanner: FeedbackBannerMessage? = null,
    onDismissFeedback: () -> Unit = {},
    onShowFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshEnv: () -> Unit,
    onGrantPermissionsRoot: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onRestartHostApp: (String, String) -> Unit,
    onRestartRegularScopes: () -> Unit = {},
    onRestartSystemUi: () -> Unit = {},
    onRebootDevice: () -> Unit = {},
    onExitApp: () -> Unit = {}
) {
    val haptics = rememberHyperHaptics()
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val navBackStack = rememberNavBackStack<HyperRoute>(HyperRoute.Main)
    val isOnRootRoute by remember(navBackStack) { derivedStateOf { navBackStack.size <= 1 } }
    var replayOnboarding by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val isOnHomeTab by remember(pagerState) { derivedStateOf { pagerState.currentPage == 0 } }

    val navItems = remember {
        listOf(
            HyperNavTab("主页", MiuixIcons.Symbol.HomeScreen),
            HyperNavTab("设置", MiuixIcons.Symbol.Settings),
            HyperNavTab("关于", MiuixIcons.Symbol.Info)
        )
    }

    val enabledFeatureCount = remember(prefs, env) {
        if (!prefs.globalEnabled) 0
        else {
            val sys = if (prefs.systemMasterEnabled) {
                listOf(
                    prefs.passkeySystemServer,
                    prefs.superLyricSystemServiceEnabled
                ).count { it }
            } else 0
            val settings = if (prefs.settingsMasterEnabled && (env == null || env.settingsVersion.isNotBlank())) {
                listOf(
                    prefs.passkeySettings,
                    prefs.settingsShowGoogleEntry
                ).count { it }
            } else 0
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
            val clock = if (prefs.deskClockMasterEnabled && prefs.deskClockInjectAlarmControl && env?.deskClockInstalled != false) 1 else 0
            val sec = if (prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter && (env == null || env.securityCenterVersion.isNotBlank())) 1 else 0
            val scanner = if (prefs.scannerMasterEnabled && prefs.passkeyScanner && (env == null || env.scannerVersion.isNotBlank())) 1 else 0
            val fanqie = if (prefs.fanqieMasterEnabled && env?.fanqieInstalled == true) {
                listOf(
                    prefs.fanqieBlockAds,
                    prefs.fanqiePurifyUi,
                    prefs.fanqieUnlockLocalVip,
                    prefs.fanqieAntiDetect
                ).count { it }
            } else 0
            val music = env?.installedSuperLyricMusicVersions?.keys.orEmpty()
                .count { it !in prefs.superLyricDisabledApps }
            sys + settings + cal + xiaoAi + clock + sec + scanner + fanqie + music
        }
    }

    HyperAppTheme(prefs = prefs) {
        Scaffold(
            modifier = Modifier.fillMaxSize()
        ) { _ ->
        val showOnboarding = !prefs.legalAccepted || !prefs.onboardingCompleted || replayOnboarding
        Box(modifier = Modifier.fillMaxSize()) {
            if (showOnboarding) {
                OnboardingFlowScreen(
                    requireLegalAgreement = !prefs.legalAccepted,
                    onGrantPermissionsRoot = {
                        haptics.confirm()
                        onGrantPermissionsRoot()
                    },
                    onExitApp = onExitApp,
                    onAcceptLegal = {
                        onUpdatePrefs(prefs.copy(legalAccepted = true))
                    },
                    onCompleteOnboarding = {
                        replayOnboarding = false
                        if (!prefs.legalAccepted || !prefs.onboardingCompleted) {
                            onUpdatePrefs(prefs.copy(legalAccepted = true, onboardingCompleted = true))
                        }
                    }
                )
            } else {
            val navCornerRadius = rememberNavSystemCornerRadius()
            val navBackdropColor = MiuixTheme.colorScheme.background
            val navEffects = remember(navCornerRadius, navBackdropColor) {
                NavDisplayEffects(
                    enableCornerClip = true,
                    cornerClipRadius = navCornerRadius,
                    cornerClipMode = NavCornerClipMode.Leading,
                    dimAmount = 0.5f,
                    blockInputDuringTransition = false,
                    backdropColor = navBackdropColor
                )
            }
            val swipeBackDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
                NavSwipeDirection.RightToLeft
            } else {
                NavSwipeDirection.LeftToRight
            }
            NavDisplay(
                backStack = navBackStack,
                modifier = Modifier.fillMaxSize(),
                onBack = { navBackStack.popSafe() },
                transition = NavTransitions.MiuixDefault,
                effects = navEffects
            ) {
                entry<HyperRoute.Main>(swipeDismiss = NavSwipeDirection.None) {
                    BackHandler(enabled = isOnHomeTab && searchQuery.isNotEmpty()) {
                        searchQuery = ""
                    }
                    BackHandler(enabled = !isOnHomeTab) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(0)
                        }
                    }
                    val navBackdrop = rememberLayerBackdrop()
                    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomNavPadding = navBarInset + 92.dp
                    val isAboutActiveProvider = remember(pagerState) {
                        { pagerState.settledPage == 2 && !pagerState.isScrollInProgress }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.background)
                    ) {
                        val pagerContainerModifier = if (prefs.enableBlur) {
                            Modifier
                                .fillMaxSize()
                                .layerBackdrop(navBackdrop)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        Box(modifier = pagerContainerModifier) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                beyondViewportPageCount = 2
                            ) { tab ->
                                when (tab) {
                                    0 -> HomeAppsTab(
                                        env = env,
                                        lsposedFramework = lsposedFramework,
                                        prefs = prefs,
                                        searchQuery = searchQuery,
                                        onSearchQueryChange = { searchQuery = it },
                                        bottomNavPadding = bottomNavPadding,
                                        onRefreshEnv = {
                                            haptics.tap()
                                            onRefreshEnv()
                                        },
                                        onToggleGlobalEnabled = { enabled ->
                                            haptics.tick()
                                            onUpdatePrefs(prefs.copy(globalEnabled = enabled))
                                        },
                                        onOpenHostApp = { pkg ->
                                            navBackStack.pushUnique(HyperRoute.HostApp(pkg))
                                        },
                                        onRestartRegularScopes = {
                                            haptics.confirm()
                                            onRestartRegularScopes()
                                        },
                                        onRestartSystemUi = {
                                            haptics.confirm()
                                            onRestartSystemUi()
                                        },
                                        onRebootDevice = {
                                            haptics.confirm()
                                            onRebootDevice()
                                        }
                                    )
                                    1 -> SettingsTab(
                                        prefs = prefs,
                                        env = env,
                                        bottomNavPadding = bottomNavPadding,
                                        onOpenThemeSettings = {
                                            haptics.tap()
                                            navBackStack.pushUnique(HyperRoute.ThemeSettings)
                                        },
                                        onGrantPermissionsRoot = {
                                            haptics.confirm()
                                            onGrantPermissionsRoot()
                                        }
                                    )
                                    else -> AboutScreen(
                                        isActiveTabProvider = isAboutActiveProvider,
                                        bottomNavPadding = bottomNavPadding,
                                        onOpenOnboarding = { replayOnboarding = true }
                                    )
                                }
                            }
                        }

                        DraggableFloatingNavBar(
                            items = navItems,
                            pagerState = pagerState,
                            homeBadgeCount = if (prefs.showNavBadge) enabledFeatureCount else 0,
                            backdrop = navBackdrop,
                            enableBlur = prefs.enableBlur,
                            onSelect = { targetIndex ->
                                if (targetIndex != pagerState.currentPage) {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(targetIndex)
                                    }
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
                entry<HyperRoute.HostApp>(swipeDismiss = swipeBackDirection) { route ->
                    HostAppDetailScreen(
                        packageName = route.packageName,
                        env = env,
                        prefs = prefs,
                        onBack = { navBackStack.popSafe() },
                        onRefreshEnv = {
                            haptics.tap()
                            onRefreshEnv()
                        },
                        onUpdatePrefs = onUpdatePrefs,
                        onShowFeedback = onShowFeedback,
                        onRebootDevice = {
                            haptics.confirm()
                            onRebootDevice()
                        },
                        onOpenXiaoAiMusicSources = {
                            haptics.tap()
                            navBackStack.pushUnique(HyperRoute.XiaoAiMusicSources)
                        },
                        onNavigateToHostApp = { targetPkg ->
                            haptics.tap()
                            navBackStack.navigateToPackage(HyperRoute.HostApp(targetPkg))
                        },
                        onConfirmRestartApp = { pkg, name ->
                            haptics.confirm()
                            onRestartHostApp(pkg, name)
                        }
                    )
                }
                entry<HyperRoute.ThemeSettings>(swipeDismiss = swipeBackDirection) {
                    ThemeSettingsScreen(
                        prefs = prefs,
                        onBack = { navBackStack.popSafe() },
                        onUpdatePrefs = onUpdatePrefs
                    )
                }
                entry<HyperRoute.XiaoAiMusicSources>(swipeDismiss = swipeBackDirection) {
                    XiaoAiMusicSourcesScreen(
                        prefs = prefs,
                        onBack = { navBackStack.popSafe() },
                        onUpdatePrefs = onUpdatePrefs
                    )
                }
            }
            }

            val feedbackBottomOffset = when {
                showOnboarding -> 92.dp
                isOnRootRoute -> 84.dp
                else -> 24.dp
            }
            HyperFeedbackPillOverlay(
                feedbackBanner = feedbackBanner,
                onDismiss = onDismissFeedback,
                bottomOffset = feedbackBottomOffset,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        }
    }
}

@Composable
fun HyperFeedbackPillOverlay(
    feedbackBanner: FeedbackBannerMessage?,
    onDismiss: () -> Unit,
    bottomOffset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val animatedBottom by animateDpAsState(
        targetValue = bottomOffset,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "feedbackPillBottomOffset"
    )
    AnimatedVisibility(
        visible = feedbackBanner != null,
        enter = slideInVertically(HyperMotion.SpatialSpring) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(HyperMotion.SpatialSpring) { it } + fadeOut(tween(150)),
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = animatedBottom)
    ) {
        val msg = feedbackBanner
        if (msg != null) {
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
            val containerColor = when {
                msg.isError && isDark -> Color(0xE63D1F21)
                msg.isError -> Color(0xF2FDECEE)
                isDark -> Color(0xE6222326)
                else -> Color(0xF5FFFFFF)
            }
            val borderColor = when {
                msg.isError && isDark -> Color(0x40FF7B82)
                msg.isError -> Color(0x28D93025)
                isDark -> Color.White.copy(alpha = 0.14f)
                else -> Color.Black.copy(alpha = 0.08f)
            }
            val contentColor = when {
                msg.isError && isDark -> Color(0xFFFFB4B8)
                msg.isError -> Color(0xFFB3261E)
                isDark -> Color(0xFFF2F3F5)
                else -> Color(0xFF1C1C1E)
            }
            val iconTint = when {
                msg.isError -> contentColor
                else -> MiuixTheme.colorScheme.primary
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(containerColor)
                    .border(0.75.dp, borderColor, RoundedCornerShape(22.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Symbol(
                    symbol = if (msg.isError) MiuixIcons.Symbol.Info else MiuixIcons.Symbol.Ok,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = msg.text,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HomeAppsTab(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    prefs: ModulePreferences,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    bottomNavPadding: androidx.compose.ui.unit.Dp,
    listState: LazyListState = rememberLazyListState(),
    onRefreshEnv: () -> Unit,
    onToggleGlobalEnabled: (Boolean) -> Unit,
    onOpenHostApp: (String) -> Unit,
    onRestartRegularScopes: () -> Unit,
    onRestartSystemUi: () -> Unit,
    onRebootDevice: () -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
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
        !globalEnabled -> HeroIconKind.DISABLED
        env == null -> HeroIconKind.LOADING
        fullyActive -> HeroIconKind.OK
        partialActive -> HeroIconKind.PARTIAL
        else -> HeroIconKind.FAILED
    }

    // LSPosed-inspired restrained Hero palette (deep emerald / amber / crimson / neutral)
    val heroContainer by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFF3F1D21)
            notActive -> Color(0xFFFDECEE)
            fullyActive && isDark -> Color(0xFF1B3824)
            fullyActive -> Color(0xFFE6F4EA)
            partialActive && isDark -> Color(0xFF362814)
            partialActive -> Color(0xFFFFF4E2)
            isDark -> Color(0x1FFFFFFF)
            else -> Color(0xFFFFFFFF)
        },
        animationSpec = tween(280),
        label = "heroContainerColor"
    )
    val heroBorderTop by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFF7D343B)
            notActive -> Color(0xFFFFFFFF)
            fullyActive && isDark -> Color(0xFF346B45)
            fullyActive -> Color(0xFFFFFFFF)
            partialActive && isDark -> Color(0xFF664D26)
            partialActive -> Color(0xFFFFFFFF)
            isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.White.copy(alpha = 0.90f)
        },
        animationSpec = tween(280),
        label = "heroBorderTopColor"
    )
    val heroBorderBottom by animateColorAsState(
        targetValue = when {
            notActive && isDark -> Color(0xFF2B1316)
            notActive -> Color(0xFFF3B8BE)
            fullyActive && isDark -> Color(0xFF142B1B)
            fullyActive -> Color(0xFFB9DEC4)
            partialActive && isDark -> Color(0xFF261C0E)
            partialActive -> Color(0xFFE8CFA6)
            isDark -> Color.White.copy(alpha = 0.04f)
            else -> Color(0x0E000000)
        },
        animationSpec = tween(280),
        label = "heroBorderBottomColor"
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

    val systemTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.systemMasterEnabled) emptyList()
        else buildList {
            if (prefs.passkeySystemServer) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.PKG_SYSTEM))
            }
            if (prefs.superLyricSystemServiceEnabled) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH))
            }
        }
    }
    val systemActive = systemTargets.size
    val settingsTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.settingsMasterEnabled) emptyList()
        else buildList {
            if (prefs.passkeySettings) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SETTINGS, HyperOsEnvironment.PKG_SETTINGS))
            }
            if (prefs.settingsShowGoogleEntry) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SETTINGS, HyperOsEnvironment.KEY_SETTINGS_HEALTH))
            }
        }
    }
    val settingsActive = settingsTargets.size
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
    val clockActive = if (globalEnabled && prefs.deskClockMasterEnabled && prefs.deskClockInjectAlarmControl) 1 else 0
    val secActive = if (globalEnabled && prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter) 1 else 0
    val scannerActive = if (globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
    val fanqieActive = if (globalEnabled && prefs.fanqieMasterEnabled) {
        listOf(
            prefs.fanqieBlockAds,
            prefs.fanqiePurifyUi,
            prefs.fanqieUnlockLocalVip,
            prefs.fanqieAntiDetect
        ).count { it }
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
        settingsActive,
        settingsTargets,
        calActive,
        xiaoAiActive,
        clockActive,
        secActive,
        scannerActive,
        fanqieActive,
        superLyricInstalledVersions
    ) {
        val systemDiag = diagnoseAppScopes(env, systemActive, systemTargets)
        val settingsDiag = diagnoseAppScopes(env, settingsActive, settingsTargets)
        val calDiag = diagnoseAppScopes(env, calActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_CALENDAR)))
        val xiaoAiDiag = diagnoseAppScopes(env, xiaoAiActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOAI)))
        val clockDiag = diagnoseAppScopes(env, clockActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_DESKCLOCK)))
        val secDiag = diagnoseAppScopes(env, secActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER)))
        val scannerDiag = diagnoseAppScopes(env, scannerActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOMI_SCANNER)))
        val fanqieDiag = diagnoseAppScopes(env, fanqieActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_FANQIE)))

        val miuiPlayerPkg = "com.miui.player"
        fun musicAppEntry(pkg: String): HostAppEntry? {
            val installedVer = superLyricInstalledVersions[pkg] ?: return null
            val spec = SuperLyricConstants.SUPPORTED_MUSIC_APPS.firstOrNull { it.packageName == pkg } ?: return null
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
                badgeState = diag.badgeState,
                failureSummary = diag.shortSummary
            )
        }

        val sysList = buildList {
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_SYSTEM,
                    displayName = "系统框架",
                    subtitle = HyperOsEnvironment.PKG_SYSTEM,
                    verifiedVersion = "HyperOS 4 / Android 17",
                    installedVersion = env?.let {
                        "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
                    } ?: "检测中",
                    installed = true,
                    keywords = "系统框架 system system_server 通行密钥 passkey fido gms 超级歌词 superlyric 歌词 超级岛 hyperlyric",
                    badgeText = "$systemActive/2",
                    badgeState = systemDiag.badgeState,
                    failureSummary = systemDiag.shortSummary,
                    customSymbol = MiuixIcons.Symbol.Layers
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_SETTINGS,
                    displayName = "设置",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.settingsVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.settingsVersion?.isNotBlank() ?: true,
                    keywords = "设置 系统设置 settings google gms 谷歌 显示 google 设置 hyper helper 通行密钥 passkey 自动填充",
                    badgeText = "$settingsActive/2",
                    badgeState = settingsDiag.badgeState,
                    failureSummary = settingsDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_CALENDAR,
                    displayName = "日历",
                    verifiedVersion = "18.0.1.36",
                    installedVersion = env?.calendarVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.calendarInstalled ?: true,
                    keywords = "日历 calendar ics 导入 导出 预设 合订集 历史上的今天 农历 节假日",
                    badgeText = "$calActive/3",
                    badgeState = calDiag.badgeState,
                    failureSummary = calDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_XIAOAI,
                    displayName = "超级小爱",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.xiaoAiVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.xiaoAiInstalled ?: true,
                    keywords = "超级小爱 小爱 课程表 教务 教务网站导入 课程提醒 voiceassist ics 闹钟 倒计时 音乐 音乐播放源 播放源 去广告 推广 md3music 本地音乐",
                    badgeText = "$xiaoAiActive/4",
                    badgeState = xiaoAiDiag.badgeState,
                    failureSummary = xiaoAiDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_DESKCLOCK,
                    displayName = "时钟",
                    verifiedVersion = "18.28.0",
                    installedVersion = env?.deskClockVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.deskClockInstalled ?: true,
                    keywords = "时钟 闹钟 deskclock 早八 课表联动 倒计时 防呆",
                    badgeText = "$clockActive/1",
                    badgeState = clockDiag.badgeState,
                    failureSummary = clockDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_SECURITY_CENTER,
                    displayName = "手机管家",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.securityCenterVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.securityCenterVersion?.isNotBlank() ?: true,
                    keywords = "手机管家 安全中心 securitycenter 通行密钥 passkey 防重置 自动填充 凭据管理",
                    badgeText = "$secActive/1",
                    badgeState = secDiag.badgeState,
                    failureSummary = secDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_XIAOMI_SCANNER,
                    displayName = "扫一扫",
                    verifiedVersion = "HyperOS 4",
                    installedVersion = env?.scannerVersion.orEmpty().ifBlank { "未知" },
                    installed = env?.scannerVersion?.isNotBlank() ?: true,
                    keywords = "扫一扫 扫码 scanner 通行密钥 passkey fido 二维码",
                    badgeText = "$scannerActive/1",
                    badgeState = scannerDiag.badgeState,
                    failureSummary = scannerDiag.shortSummary
                )
            )
            musicAppEntry(miuiPlayerPkg)?.let(::add)
        }

        val thirdPartyMusic = SuperLyricConstants.SUPPORTED_MUSIC_APPS
            .filter { it.packageName != miuiPlayerPkg && it.packageName in superLyricInstalledVersions }
            .sortedBy { it.displayName.lowercase() }
            .mapNotNull { musicAppEntry(it.packageName) }

        val thirdList = buildList {
            if (env == null || env.fanqieInstalled) {
                add(
                    HostAppEntry(
                        packageName = HyperOsEnvironment.PKG_FANQIE,
                        displayName = "番茄小说",
                        verifiedVersion = "7.4.3.32",
                        installedVersion = env?.fanqieVersion.orEmpty().ifBlank { "未知" },
                        installed = env?.fanqieInstalled ?: true,
                        keywords = "番茄 番茄小说 小说 去广告 开屏 阅读器 听书 净化 vip 反检测 fanqie dragon read",
                        badgeText = "$fanqieActive/4",
                        badgeState = fanqieDiag.badgeState,
                        failureSummary = fanqieDiag.shortSummary
                    )
                )
            }
            addAll(thirdPartyMusic)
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
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero activation card (unified title style, 5-state MIUIX watermark icon, dual touch zones)
        item {
            val heroShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(heroContainer, heroShape)
                    .border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(listOf(heroBorderTop, heroBorderBottom)),
                        shape = heroShape
                    )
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
                            .springPressClickable(scaleDown = 0.985f, onClick = onRefreshEnv)
                            .padding(start = 20.dp, top = 20.dp, bottom = 20.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            fontSize = 22.sp,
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
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                env == null -> "LSPosed · 检测中"
                                lsposedActive -> "LSPosed · API $lspApi"
                                else -> "LSPosed · 未激活"
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = heroSubContent
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(124.dp)
                            .fillMaxHeight()
                            .springPressClickable(scaleDown = 0.94f) {
                                onToggleGlobalEnabled(!globalEnabled)
                            }
                    ) {
                        HeroWatermarkIcon(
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

        // Rounded pill search bar (HyperCeiler style)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperCeilerInputSurface(cornerRadius = 24.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Search,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "搜索应用名、包名或增强功能",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MiuixTheme.textStyles.body2.copy(
                            color = MiuixTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.SearchBoxClear,
                        contentDescription = "清除搜索",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }
        }

        if (filteredSystemApps.isEmpty() && filteredThirdPartyApps.isEmpty()) {
            item {
                HyperCeilerCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "未找到匹配的应用",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 6.dp)
                    )
                }
            }
        } else {
            if (filteredSystemApps.isNotEmpty()) {
                item { SmallTitle(text = "系统应用与框架") }
                item {
                    HyperCeilerCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            filteredSystemApps.forEach { app ->
                                HostAppRow(
                                    entry = app,
                                    onClick = { onOpenHostApp(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }
            if (filteredThirdPartyApps.isNotEmpty()) {
                item { SmallTitle(text = "第三方应用") }
                item {
                    HyperCeilerCard(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
    }

    val activePower = pendingPowerAction
    OverlayDialog(
        show = activePower != null,
        title = activePower?.dialogTitle.orEmpty(),
        summary = activePower?.dialogSummary.orEmpty(),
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
    val iconBitmap = if (entry.customSymbol == null) rememberAppIconBitmap(entry.packageName) else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .springPressClickable(scaleDown = 0.98f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = entry.displayName,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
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

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.displayName,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val isFailedRow = entry.badgeState == HookBadgeState.FAILED && !entry.failureSummary.isNullOrBlank()
            Text(
                text = if (isFailedRow) entry.failureSummary.orEmpty() else entry.subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = if (isFailedRow) {
                    if (isDark) Color(0xFFFF8A90) else Color(0xFFC62828)
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val (badgeBg, badgeFg) = when (entry.badgeState) {
            HookBadgeState.ACTIVE -> if (isDark) {
                Color(0xFF1D3D27) to Color(0xFF4ADE80)
            } else {
                Color(0xFFE6F4EA) to Color(0xFF1E7E34)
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
        StatusBadge(
            text = entry.badgeText,
            containerColor = badgeBg,
            contentColor = badgeFg,
            modifier = Modifier.widthIn(min = 42.dp)
        )

        Symbol(
            symbol = MiuixIcons.Symbol.ChevronForward,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun HostAppDetailScreen(
    packageName: String,
    env: EnvironmentStatus?,
    prefs: ModulePreferences,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onRefreshEnv: () -> Unit,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit = { _, _ -> },
    onRebootDevice: () -> Unit = {},
    onOpenXiaoAiMusicSources: () -> Unit = {},
    onNavigateToHostApp: (String) -> Unit = {},
    onConfirmRestartApp: (String, String) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()
    val isSystemPackage = packageName == HyperOsEnvironment.PKG_SYSTEM
    val musicSpec = remember(packageName) {
        SuperLyricConstants.SUPPORTED_MUSIC_APPS.firstOrNull { it.packageName == packageName }
    }
    val context = LocalContext.current
    var superLyricApiApps by remember { mutableStateOf<List<SuperLyricApiAppInfo>>(emptyList()) }
    LaunchedEffect(isSystemPackage, env) {
        if (isSystemPackage) {
            superLyricApiApps = scanSuperLyricApiApps(context.packageManager, context.packageName)
        }
    }
    var restartTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmRebootForSystem by remember { mutableStateOf(false) }

    val isKnownPackage = packageName == HyperOsEnvironment.PKG_SYSTEM ||
        packageName == HyperOsEnvironment.PKG_SETTINGS ||
        packageName == HyperOsEnvironment.PKG_CALENDAR ||
        packageName == HyperOsEnvironment.PKG_XIAOAI ||
        packageName == HyperOsEnvironment.PKG_DESKCLOCK ||
        packageName == HyperOsEnvironment.PKG_SECURITY_CENTER ||
        packageName == HyperOsEnvironment.PKG_XIAOMI_SCANNER ||
        packageName == HyperOsEnvironment.PKG_FANQIE ||
        packageName in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES

    val (title, verifiedVersion, installedVersion) = when (packageName) {
        HyperOsEnvironment.PKG_SYSTEM -> Triple(
            "系统框架",
            "HyperOS 4 / Android 17",
            env?.let {
                "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
            } ?: "检测中"
        )
        HyperOsEnvironment.PKG_SETTINGS -> Triple(
            "设置",
            "HyperOS 4",
            env?.settingsVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_CALENDAR -> Triple(
            "日历",
            "18.0.1.36",
            env?.calendarVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_XIAOAI -> Triple(
            "超级小爱",
            "HyperOS 4",
            env?.xiaoAiVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_DESKCLOCK -> Triple(
            "时钟",
            "18.28.0",
            env?.deskClockVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_SECURITY_CENTER -> Triple(
            "手机管家",
            "HyperOS 4",
            env?.securityCenterVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_XIAOMI_SCANNER -> Triple(
            "扫一扫",
            "HyperOS 4",
            env?.scannerVersion.orEmpty().ifBlank { "未知" }
        )
        HyperOsEnvironment.PKG_FANQIE -> Triple(
            "番茄小说",
            "7.4.3.32",
            env?.fanqieVersion.orEmpty().ifBlank { "未知" }
        )
        in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES -> Triple(
            musicSpec?.displayName ?: packageName,
            "SuperLyric 4.2 · API v4",
            env?.installedSuperLyricMusicVersions?.get(packageName).orEmpty().ifBlank { "未知" }
        )
        else -> Triple(
            packageName,
            "未适配",
            "不支持"
        )
    }

    val appMasterEnabled = when (packageName) {
        HyperOsEnvironment.PKG_SYSTEM -> prefs.systemMasterEnabled
        HyperOsEnvironment.PKG_SETTINGS -> prefs.settingsMasterEnabled
        HyperOsEnvironment.PKG_CALENDAR -> prefs.calendarMasterEnabled
        HyperOsEnvironment.PKG_XIAOAI -> prefs.xiaoAiMasterEnabled
        HyperOsEnvironment.PKG_DESKCLOCK -> prefs.deskClockMasterEnabled
        HyperOsEnvironment.PKG_SECURITY_CENTER -> prefs.securityCenterMasterEnabled
        HyperOsEnvironment.PKG_XIAOMI_SCANNER -> prefs.scannerMasterEnabled
        HyperOsEnvironment.PKG_FANQIE -> prefs.fanqieMasterEnabled
        in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES -> packageName !in prefs.superLyricDisabledApps
        else -> false
    }
    val onToggleAppMaster: (Boolean) -> Unit = { enabled ->
        if (isKnownPackage) {
            haptics.tick()
            val updated = when (packageName) {
                HyperOsEnvironment.PKG_SYSTEM -> prefs.copy(systemMasterEnabled = enabled)
                HyperOsEnvironment.PKG_SETTINGS -> prefs.copy(settingsMasterEnabled = enabled)
                HyperOsEnvironment.PKG_CALENDAR -> prefs.copy(calendarMasterEnabled = enabled)
                HyperOsEnvironment.PKG_XIAOAI -> prefs.copy(xiaoAiMasterEnabled = enabled)
                HyperOsEnvironment.PKG_DESKCLOCK -> prefs.copy(deskClockMasterEnabled = enabled)
                HyperOsEnvironment.PKG_SECURITY_CENTER -> prefs.copy(securityCenterMasterEnabled = enabled)
                HyperOsEnvironment.PKG_XIAOMI_SCANNER -> prefs.copy(scannerMasterEnabled = enabled)
                HyperOsEnvironment.PKG_FANQIE -> prefs.copy(fanqieMasterEnabled = enabled)
                in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES -> {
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
        HyperOsEnvironment.PKG_SYSTEM -> if (prefs.globalEnabled && prefs.systemMasterEnabled) {
            listOf(prefs.passkeySystemServer, prefs.superLyricSystemServiceEnabled).count { it }
        } else 0
        HyperOsEnvironment.PKG_SETTINGS -> if (prefs.globalEnabled && prefs.settingsMasterEnabled) {
            listOf(prefs.passkeySettings, prefs.settingsShowGoogleEntry).count { it }
        } else 0
        HyperOsEnvironment.PKG_CALENDAR -> if (prefs.globalEnabled && prefs.calendarMasterEnabled) {
            listOf(
                prefs.calendarInjectIcsImport,
                prefs.calendarInjectPresets,
                prefs.calendarInjectExport
            ).count { it }
        } else 0
        HyperOsEnvironment.PKG_XIAOAI -> if (prefs.globalEnabled && prefs.xiaoAiMasterEnabled) {
            listOf(
                prefs.xiaoAiReviveAcademicImport,
                prefs.xiaoAiTakeoverCourseReminder,
                prefs.xiaoAiHideMusicAds,
                prefs.xiaoAiCustomMusicSources
            ).count { it }
        } else 0
        HyperOsEnvironment.PKG_DESKCLOCK ->
            if (prefs.globalEnabled && prefs.deskClockMasterEnabled && prefs.deskClockInjectAlarmControl) 1 else 0
        HyperOsEnvironment.PKG_SECURITY_CENTER ->
            if (prefs.globalEnabled && prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter) 1 else 0
        HyperOsEnvironment.PKG_XIAOMI_SCANNER ->
            if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
        HyperOsEnvironment.PKG_FANQIE -> if (prefs.globalEnabled && prefs.fanqieMasterEnabled) {
            listOf(
                prefs.fanqieBlockAds,
                prefs.fanqiePurifyUi,
                prefs.fanqieUnlockLocalVip,
                prefs.fanqieAntiDetect
            ).count { it }
        } else 0
        in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES ->
            if (prefs.globalEnabled && packageName !in prefs.superLyricDisabledApps) 1 else 0
        else -> 0
    }
    val healthTargets = remember(packageName, prefs) {
        when (packageName) {
            HyperOsEnvironment.PKG_SYSTEM ->
                if (!prefs.globalEnabled || !prefs.systemMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySystemServer) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.PKG_SYSTEM))
                    }
                    if (prefs.superLyricSystemServiceEnabled) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH))
                    }
                }
            HyperOsEnvironment.PKG_SETTINGS ->
                if (!prefs.globalEnabled || !prefs.settingsMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySettings) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SETTINGS, HyperOsEnvironment.PKG_SETTINGS))
                    }
                    if (prefs.settingsShowGoogleEntry) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SETTINGS, HyperOsEnvironment.KEY_SETTINGS_HEALTH))
                    }
                }
            HyperOsEnvironment.PKG_CALENDAR ->
                if (prefs.globalEnabled && prefs.calendarMasterEnabled) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_CALENDAR)) else emptyList()
            HyperOsEnvironment.PKG_XIAOAI ->
                if (prefs.globalEnabled && prefs.xiaoAiMasterEnabled) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOAI)) else emptyList()
            HyperOsEnvironment.PKG_DESKCLOCK ->
                if (prefs.globalEnabled && prefs.deskClockMasterEnabled && prefs.deskClockInjectAlarmControl) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_DESKCLOCK)) else emptyList()
            HyperOsEnvironment.PKG_SECURITY_CENTER ->
                if (prefs.globalEnabled && prefs.securityCenterMasterEnabled && prefs.passkeySecurityCenter) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER)) else emptyList()
            HyperOsEnvironment.PKG_XIAOMI_SCANNER ->
                if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOMI_SCANNER)) else emptyList()
            HyperOsEnvironment.PKG_FANQIE ->
                if (prefs.globalEnabled && prefs.fanqieMasterEnabled) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_FANQIE)) else emptyList()
            in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES ->
                if (prefs.globalEnabled && packageName !in prefs.superLyricDisabledApps) listOf(HealthCheckTarget(packageName)) else emptyList()
            else -> emptyList()
        }
    }
    val scopeDiagnostic = remember(env, activeSubCount, healthTargets) {
        diagnoseAppScopes(
            env = env,
            activeCount = activeSubCount,
            targets = healthTargets
        )
    }
    val relatedLinks = remember(packageName, env) {
        val installedMusic = env?.installedSuperLyricMusicVersions?.keys.orEmpty()
        val installedPkgs = env?.let { e ->
            buildSet {
                add(HyperOsEnvironment.PKG_SYSTEM)
                if (e.settingsVersion.isNotBlank()) add(HyperOsEnvironment.PKG_SETTINGS)
                if (e.calendarInstalled) add(HyperOsEnvironment.PKG_CALENDAR)
                if (e.xiaoAiInstalled) add(HyperOsEnvironment.PKG_XIAOAI)
                if (e.deskClockInstalled) add(HyperOsEnvironment.PKG_DESKCLOCK)
                if (e.securityCenterVersion.isNotBlank()) add(HyperOsEnvironment.PKG_SECURITY_CENTER)
                if (e.scannerVersion.isNotBlank()) add(HyperOsEnvironment.PKG_XIAOMI_SCANNER)
                if (e.fanqieInstalled) add(HyperOsEnvironment.PKG_FANQIE)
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
                        IconButton(onClick = { confirmRebootForSystem = true }) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "冷重启手机",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    } else if (isKnownPackage) {
                        IconButton(onClick = { restartTarget = packageName to title }) {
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
                start = 16.dp,
                end = 16.dp,
                top = paddingValues.calculateTopPadding() + 8.dp,
                bottom = paddingValues.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val exactEnvMatch = remember(packageName, env, verifiedVersion) {
                    isAppEnvExactMatch(packageName, env, verifiedVersion)
                }
                AppDetailHeroCard(
                    globalEnabled = prefs.globalEnabled,
                    appMasterEnabled = appMasterEnabled,
                    activeCount = activeSubCount,
                    env = env,
                    verifiedVersion = verifiedVersion,
                    installedVersion = installedVersion,
                    exactEnvMatch = exactEnvMatch,
                    diagnostic = scopeDiagnostic,
                    onRefreshEnv = onRefreshEnv,
                    onToggleMaster = onToggleAppMaster,
                    onGlobalDisabledHint = {
                        onShowFeedback("请先在主页开启模块全局总开关", false)
                    }
                )
            }
            when (packageName) {
                HyperOsEnvironment.PKG_SYSTEM -> {
                    val systemEnabled = prefs.globalEnabled && prefs.systemMasterEnabled
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item(key = "system_passkey_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 HyperPasskey",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启手机，避免重复 Hook 冲突。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "通行密钥增强") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                        apiApps = superLyricApiApps,
                        onUpdatePrefs = onUpdatePrefs,
                        onShowFeedback = onShowFeedback
                    )
                }
                HyperOsEnvironment.PKG_SETTINGS -> {
                    val settingsEnabled = prefs.globalEnabled && prefs.settingsMasterEnabled
                    if (env?.standaloneHyperHelperInstalled == true) {
                        item(key = "settings_hyperhelper_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 Hyper Helper",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「显示 Google 设置」，请关闭其一以避免重复注入入口。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item(key = "settings_passkey_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 HyperPasskey",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启系统设置，避免重复 Hook 冲突。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "系统设置优化") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "「显示 Google 设置」直接复用小米设置原生 AddGoogleSettingsHeaders 方法，移植自 HowieHChen/XiaomiHelper（AGPL-3.0-or-later）；「通行密钥与自动填充增强」按需延迟加载 DexKit 并缓存结果至设备保护存储。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_SECURITY_CENTER -> {
                    val secEnabled = prefs.globalEnabled && prefs.securityCenterMasterEnabled
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item(key = "security_passkey_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 HyperPasskey",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启手机管家，避免重复 Hook 冲突。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "通行密钥防重置保护") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "DexKit 特征引擎仅在「手机管家」开关开启时按需延迟加载，结果持久化缓存至设备保护存储。修改开关后重启手机管家生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_XIAOMI_SCANNER -> {
                    val scannerEnabled = prefs.globalEnabled && prefs.scannerMasterEnabled
                    if (env?.standaloneHyperPasskeyInstalled == true) {
                        item(key = "scanner_passkey_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 HyperPasskey",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启扫一扫，避免重复 Hook 冲突。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "通行密钥扫码增强") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "零 DexKit 依赖，不影响扫一扫启动性能。修改开关后重启扫一扫生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_CALENDAR -> {
                    val calEnabled = prefs.globalEnabled && prefs.calendarMasterEnabled
                    item { SmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "导入默认行为") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "零存储权限，全程走系统 SAF Picker 选择文件。每个导入的课表、预设或在线订阅均为独立本地子日历，可在小米日历原生日历列表中单独开关显隐与配色，并在「预设与合订集管理」中一键彻底删除。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_XIAOAI -> {
                    val xiaoAiEnabled = prefs.globalEnabled && prefs.xiaoAiMasterEnabled
                    item { SmallTitle(text = "小爱课程表增强") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "音乐播放源增强") }
                    item {
                        val pm = LocalContext.current.packageManager
                        val musicOverrideCounts by produceState(
                            initialValue = 0 to 0,
                            key1 = prefs.xiaoAiMusicIncludePackages,
                            key2 = prefs.xiaoAiMusicExcludePackages
                        ) {
                            value = withContext(Dispatchers.IO) {
                                val inc = prefs.xiaoAiMusicIncludePackages.count { pkg ->
                                    runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
                                }
                                val exc = prefs.xiaoAiMusicExcludePackages.count { pkg ->
                                    runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
                                }
                                inc to exc
                            }
                        }
                        val (includeCount, excludeCount) = musicOverrideCounts
                        val manageSummary = if (includeCount == 0 && excludeCount == 0) {
                            "已自动识别本机音乐应用，可手动补充或排除"
                        } else {
                            "已手动补充 $includeCount 项 · 排除 $excludeCount 项"
                        }
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "云端多课表特性") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "复用小爱已登录态直接调用云端多课表接口：始终新建独立云端课表（存在同名时自动追加序号）、先切换当前表再批量上传课程，并按 5 / 7 / 3（共 15 节，含午间课程）精准同步节数与作息时间，返回小爱后自动刷新生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                HyperOsEnvironment.PKG_FANQIE -> {
                    val fanqieEnabled = prefs.globalEnabled && prefs.fanqieMasterEnabled
                    if (env?.standaloneFanqieHookInstalled == true) {
                        item(key = "fanqie_standalone_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "检测到独立版 FanqieHook",
                                        style = MiuixTheme.textStyles.headline2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_FANQIE_STANDALONE}（${env.standaloneFanqieHookVersion}）。请先在 LSPosed 管理器中停用原版模块并重启番茄小说，避免重复 Hook。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                    item { SmallTitle(text = "去广告与增强") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "源自 afwfv/FanqieHook v0.9.3（MIT），仅作用于番茄小说主进程（com.dragon.read），关闭全部开关后零 Hook、零 DexKit 副作用。修改开关后重启番茄小说即可生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                in SuperLyricConstants.SUPPORTED_MUSIC_PACKAGES -> {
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
                HyperOsEnvironment.PKG_DESKCLOCK -> {
                    val clockEnabled = prefs.globalEnabled && prefs.deskClockMasterEnabled
                    item { SmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                            HyperSwitchPreference(
                                title = "注入「课表闹钟与上课倒计时」总控",
                                summary = "在小米时钟设置页注入防呆入口，随时查看或关闭早课/午休闹钟与实时上课倒计时",
                                checked = prefs.deskClockInjectAlarmControl,
                                enabled = clockEnabled,
                                onCheckedChange = {
                                    onUpdatePrefs(prefs.copy(deskClockInjectAlarmControl = it))
                                }
                            )
                        }
                    }
                    item { SmallTitle(text = "说明") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "请在 LSPosed 管理器中勾选「时钟（com.android.deskclock）」作用域并重启时钟后生效。除本设置页外，也可在小米时钟闹钟列表、小爱课程表「课程提醒」以及实时倒计时通知中随时关闭。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    }
                }
                else -> {
                    item(key = "unknown_package_card") {
                        HyperCeilerCard(
                            modifier = Modifier.fillMaxWidth(),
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
                    SmallTitle(text = "在查找其他设置吗？")
                }
                item(key = "related_settings_card") {
                    HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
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

        // Native MIUIX bottom-anchored confirmation dialog for one-hand thumb reach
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
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val target = restartTarget
                        restartTarget = null
                        if (target != null && target.first != HyperOsEnvironment.PKG_SYSTEM) {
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
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        confirmRebootForSystem = false
                        onRebootDevice()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    }
}

@Composable
private fun SettingsTab(
    prefs: ModulePreferences,
    env: EnvironmentStatus?,
    bottomNavPadding: androidx.compose.ui.unit.Dp,
    listState: LazyListState = rememberLazyListState(),
    onOpenThemeSettings: () -> Unit,
    onGrantPermissionsRoot: () -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    var showGrantConfirm by remember { mutableStateOf(false) }
    val themeModeLabel = when (prefs.themeMode) {
        AppThemeMode.SYSTEM -> "跟随系统"
        AppThemeMode.LIGHT -> "浅色"
        AppThemeMode.DARK -> "深色"
    }
    val blurLabel = if (prefs.enableBlur) "毛玻璃" else "关闭模糊"
    val themeSummary = "$themeModeLabel · $blurLabel · ${prefs.uiScalePercent}%"

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = "设置",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = { showGrantConfirm = true }) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Key,
                            contentDescription = "补齐权限",
                            tint = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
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
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SmallTitle(text = "主题") }

            item {
                HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "主题设置",
                        summary = themeSummary,
                        onClick = onOpenThemeSettings
                    )
                }
            }
        }
    }

    OverlayDialog(
        show = showGrantConfirm,
        title = "确认补齐系统权限？",
        summary = if (env?.kernelSuRootGranted == true) {
            "将通过 KernelSU 静默授予日历读写、通知与精准闹钟权限（全程无需所有文件权限）。"
        } else {
            "将弹出系统权限申请窗口，申请日历读写与通知权限（全程采用 Picker API，零存储权限）。"
        },
        onDismissRequest = { showGrantConfirm = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showGrantConfirm = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认授权",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    showGrantConfirm = false
                    onGrantPermissionsRoot()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
    }
}

private val appIconMemoryCache = object : android.util.LruCache<String, ImageBitmap>(12 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int {
        val bytes = value.width.toLong() * value.height.toLong() * 4L
        return (bytes / 1024L).toInt().coerceAtLeast(1)
    }
}

internal fun clearAppIconMemoryCache() {
    appIconMemoryCache.evictAll()
}

@Composable
internal fun rememberAppIconBitmap(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { 42.dp.roundToPx().coerceIn(96, 256) }
    val cacheKey = "$packageName@$targetPx"
    val cached = remember(cacheKey) { appIconMemoryCache.get(cacheKey) }
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = cacheKey) {
        if (value != null) return@produceState
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, targetPx, targetPx)
                drawable.draw(canvas)
                bitmap.asImageBitmap()
            }.getOrNull()
        }
        if (loaded != null) {
            appIconMemoryCache.put(cacheKey, loaded)
            value = loaded
        }
    }
    return bitmap
}

@Composable
private fun DraggableFloatingNavBar(
    items: List<HyperNavTab>,
    pagerState: PagerState,
    homeBadgeCount: Int,
    backdrop: LayerBackdrop,
    enableBlur: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val horizontalInsetPx = with(density) { 6.dp.toPx() }
    val onSelectState by rememberUpdatedState(onSelect)
    val selectedIndex by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    val barWidthPx = remember { mutableIntStateOf(0) }
    val dragging = remember { mutableStateOf(false) }
    val previewIndex = remember { mutableIntStateOf(-1) }
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    var settleGen by remember { mutableIntStateOf(0) }
    var programmaticTarget by remember { mutableStateOf<Int?>(null) }

    fun animateIndicator(
        newLeft: Float,
        newRight: Float,
        leftSpring: SpringSpec<Float> = if (newLeft <= left.value) HyperMotion.NavIndicatorLead else HyperMotion.NavIndicatorTrail,
        rightSpring: SpringSpec<Float> = if (newLeft > left.value) HyperMotion.NavIndicatorLead else HyperMotion.NavIndicatorTrail
    ) {
        if (left.targetValue == newLeft && right.targetValue == newRight) return
        scope.launch { left.animateTo(newLeft, leftSpring) }
        scope.launch { right.animateTo(newRight, rightSpring) }
    }

    // Single collector tracks HorizontalPager progress smoothly with zero recomposition per frame
    LaunchedEffect(pagerState, items.size) {
        snapshotFlow {
            Triple(
                pagerState.currentPage + pagerState.currentPageOffsetFraction,
                pagerState.isScrollInProgress,
                barWidthPx.intValue
            )
        }.collect { (posRaw, pagerBusy, widthInt) ->
            val target = programmaticTarget
            if (target != null && !pagerBusy && pagerState.currentPage == target) {
                programmaticTarget = null
            }
            if (dragging.value || programmaticTarget != null || !pagerBusy) return@collect
            val w = widthInt.toFloat()
            if (w <= horizontalInsetPx * 2f) return@collect
            val slotW = (w - horizontalInsetPx * 2f) / items.size
            val pos = posRaw.coerceIn(0f, items.lastIndex.toFloat())
            val l = horizontalInsetPx + pos * slotW
            left.snapTo(l)
            right.snapTo(l + slotW)
        }
    }

    // Settle capsule cleanly whenever drag or pager scrolling ends
    LaunchedEffect(selectedIndex, settleGen, items.size, pagerState) {
        snapshotFlow { Triple(barWidthPx.intValue, dragging.value, pagerState.isScrollInProgress) }
            .collectLatest { (currentW, isDrag, pagerBusy) ->
                if (isDrag) return@collectLatest
                if (pagerBusy && programmaticTarget == null) return@collectLatest
                val w = currentW.toFloat()
                if (w <= horizontalInsetPx * 2f) return@collectLatest
                val slotW = (w - horizontalInsetPx * 2f) / items.size
                val targetIndex = programmaticTarget ?: selectedIndex
                val targetL = horizontalInsetPx + targetIndex * slotW
                val targetR = targetL + slotW
                if (right.value <= left.value) {
                    left.snapTo(targetL)
                    right.snapTo(targetR)
                } else {
                    animateIndicator(targetL, targetR)
                }
            }
    }

    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val navTint = when {
        enableBlur && isDark -> Color(0xA6141416)
        enableBlur -> Color(0xB8F5F5F7)
        isDark -> Color(0xEB1A1A1C)
        else -> Color(0xF2FFFFFF)
    }
    val navBorderBrush = remember(isDark) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
            } else {
                listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.08f))
            }
        )
    }
    val indicatorColor by animateColorAsState(
        targetValue = when {
            isDark && dragging.value -> Color.White.copy(alpha = 0.18f)
            isDark -> Color.White.copy(alpha = 0.13f)
            dragging.value -> Color.Black.copy(alpha = 0.10f)
            else -> Color.Black.copy(alpha = 0.06f)
        },
        animationSpec = tween(150),
        label = "navIndicatorColor"
    )
    val navBlurColors = remember(navTint) {
        BlurColors(blendColors = listOf(BlendColorEntry(color = navTint)))
    }
    val navShape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val outerSurfaceModifier = if (enableBlur) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { navShape },
                    effects = {
                        textureBlurEffect(blurRadiusX = 24f, colors = navBlurColors)
                    }
                )
                .clip(navShape)
                .border(width = 0.75.dp, brush = navBorderBrush, shape = navShape)
        } else {
            Modifier
                .clip(navShape)
                .background(navTint, navShape)
                .border(width = 0.75.dp, brush = navBorderBrush, shape = navShape)
        }

        Box(
            modifier = Modifier
                .widthIn(min = 248.dp, max = 336.dp)
                .fillMaxWidth(0.78f)
                .height(60.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = navShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f)
                )
                .then(outerSurfaceModifier)
                .onSizeChanged { barWidthPx.intValue = it.width }
                .pointerInput(items.size, horizontalInsetPx, layoutDirection) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        if (w <= horizontalInsetPx * 2f) return@awaitEachGesture
                        val slotW = (w - horizontalInsetPx * 2f) / items.size
                        val isRtl = layoutDirection == LayoutDirection.Rtl
                        fun logicalX(x: Float): Float = if (isRtl) w - x else x
                        fun indexAt(lx: Float): Int = ((lx - horizontalInsetPx) / slotW)
                            .toInt()
                            .coerceIn(0, items.lastIndex)

                        val downX = logicalX(down.position.x)
                        var curIdx = indexAt(downX)
                        previewIndex.intValue = curIdx
                        dragging.value = true
                        programmaticTarget = null
                        val initL = horizontalInsetPx + curIdx * slotW
                        animateIndicator(initL, initL + slotW)
                        var grabOffset = Float.NaN
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                if (!change.pressed) {
                                    if (change.changedToUp()) {
                                        val finalIdx = indexAt(logicalX(change.position.x))
                                        if (finalIdx != currentSelectedIndex) {
                                            haptics.tick()
                                            programmaticTarget = finalIdx
                                        }
                                        onSelectState(finalIdx)
                                        change.consume()
                                    }
                                    break
                                }
                                val curX = logicalX(change.position.x)
                                if (grabOffset.isNaN()) {
                                    if (abs(curX - downX) < viewConfiguration.touchSlop) {
                                        val hoverIdx = indexAt(curX)
                                        if (hoverIdx != curIdx) {
                                            curIdx = hoverIdx
                                            previewIndex.intValue = hoverIdx
                                            haptics.tick()
                                        }
                                        continue
                                    }
                                    grabOffset = downX - initL
                                }
                                val minL = horizontalInsetPx
                                val maxL = (w - horizontalInsetPx - slotW).coerceAtLeast(minL)
                                val targetL = (curX - grabOffset).coerceIn(minL, maxL)
                                val rawDelta = change.position.x - change.previousPosition.x
                                val delta = if (isRtl) -rawDelta else rawDelta
                                val stretch = (delta * 0.28f).coerceIn(-12f, 12f)
                                val stretchedL = (targetL + minOf(0f, stretch)).coerceAtLeast(minL)
                                val stretchedR = (targetL + slotW + maxOf(0f, stretch)).coerceAtMost(w - horizontalInsetPx)
                                animateIndicator(
                                    newLeft = stretchedL,
                                    newRight = stretchedR,
                                    leftSpring = HyperMotion.NavDragFollow,
                                    rightSpring = HyperMotion.NavDragFollow
                                )
                                val nextIdx = indexAt(curX)
                                if (nextIdx != curIdx) {
                                    curIdx = nextIdx
                                    previewIndex.intValue = nextIdx
                                    haptics.tick()
                                }
                                change.consume()
                            }
                        } finally {
                            previewIndex.intValue = -1
                            dragging.value = false
                            settleGen++
                        }
                    }
                }
        ) {
            // Continuous sliding capsule indicator
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 5.dp)
                    .layout { measurable, constraints ->
                        val fallbackSlotW = ((constraints.maxWidth - horizontalInsetPx * 2f) / items.size).coerceAtLeast(0f)
                        val l = if (right.value <= left.value) {
                            horizontalInsetPx + selectedIndex * fallbackSlotW
                        } else {
                            left.value
                        }
                        val r = if (right.value <= left.value) {
                            l + fallbackSlotW
                        } else {
                            right.value
                        }
                        val start = l.fastRoundToInt().coerceIn(0, constraints.maxWidth)
                        val width = (r.fastRoundToInt() - start).coerceIn(0, constraints.maxWidth - start)
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = width, maxWidth = width)
                        )
                        layout(constraints.maxWidth, placeable.height) {
                            placeable.placeRelative(IntOffset(start, 0))
                        }
                    }
                    .clip(RoundedCornerShape(25.dp))
                    .background(indicatorColor)
            )

            // Foreground icon + label slots
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeHighlight = if (previewIndex.intValue >= 0) previewIndex.intValue else selectedIndex
                items.forEachIndexed { idx, item ->
                    val highlighted = idx == activeHighlight
                    val contentColor by animateColorAsState(
                        targetValue = when {
                            highlighted -> MiuixTheme.colorScheme.primary
                            isDark -> Color.White.copy(alpha = 0.86f)
                            else -> Color(0xFF1C1C1E).copy(alpha = 0.72f)
                        },
                        animationSpec = tween(150),
                        label = "navItemFg"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (highlighted) 1.06f else 0.96f,
                        animationSpec = HyperMotion.PressUp,
                        label = "navIconScale"
                    )
                    val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Symbol(
                                symbol = item.symbol,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = badgeCount > 0,
                                enter = scaleIn(HyperMotion.SnappySpring) + fadeIn(tween(180)),
                                exit = scaleOut(HyperMotion.SnappySpring) + fadeOut(tween(150)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 11.dp, y = (-5).dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 17.dp)
                                        .widthIn(min = 17.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary)
                                        .padding(horizontal = 4.5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                        fontSize = 10.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        color = MiuixTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MiuixTheme.textStyles.footnote2,
                            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroWatermarkIcon(
    kind: HeroIconKind,
    tint: Color,
    scale: Float,
    alpha: Float,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val spinRotation = if (kind == HeroIconKind.LOADING) {
        val transition = rememberInfiniteTransition(label = "heroLoadingSpin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "heroLoadingAngle"
        )
        angle
    } else 0f

    val containerModifier = modifier
        .size(112.dp)
        .offset(x = 18.dp, y = 24.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }

    when (kind) {
        HeroIconKind.PARTIAL -> {
            Box(
                modifier = containerModifier,
                contentAlignment = Alignment.Center
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Error1,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(108.dp)
                )
            }
        }
        HeroIconKind.DISABLED -> {
            Box(
                modifier = containerModifier,
                contentAlignment = Alignment.Center
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Prohibit,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(108.dp)
                )
            }
        }
        HeroIconKind.OK, HeroIconKind.FAILED, HeroIconKind.LOADING -> {
            Box(
                modifier = containerModifier.border(width = 7.dp, color = tint, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                when (kind) {
                    HeroIconKind.OK -> Symbol(
                        symbol = MiuixIcons.Symbol.Ok,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(60.dp)
                    )
                    HeroIconKind.FAILED -> Symbol(
                        symbol = MiuixIcons.Symbol.Close1,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(58.dp)
                    )
                    else -> Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier
                            .size(56.dp)
                            .graphicsLayer { rotationZ = spinRotation }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppDetailHeroCard(
    globalEnabled: Boolean,
    appMasterEnabled: Boolean,
    activeCount: Int,
    env: EnvironmentStatus?,
    verifiedVersion: String,
    installedVersion: String,
    exactEnvMatch: Boolean,
    diagnostic: ScopeDiagnostic,
    onRefreshEnv: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onGlobalDisabledHint: () -> Unit = {}
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val masterOff = !globalEnabled || !appMasterEnabled
    val isSubOff = !masterOff && activeCount == 0
    val isLoading = !masterOff && !isSubOff && env == null
    val isPartial = !masterOff && !isSubOff && env != null && diagnostic.badgeState == HookBadgeState.FAILED && diagnostic.isPartial
    val isFailed = !masterOff && !isSubOff && env != null && diagnostic.badgeState == HookBadgeState.FAILED && !diagnostic.isPartial
    val isActive = !masterOff && !isSubOff && env != null && diagnostic.badgeState == HookBadgeState.ACTIVE

    val iconKind = when {
        masterOff || isSubOff -> HeroIconKind.DISABLED
        isLoading -> HeroIconKind.LOADING
        isPartial -> HeroIconKind.PARTIAL
        isFailed -> HeroIconKind.FAILED
        else -> HeroIconKind.OK
    }

    val heroContainer by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFF3F1D21)
            isFailed -> Color(0xFFFDECEE)
            isPartial && isDark -> Color(0xFF362814)
            isPartial -> Color(0xFFFFF4E2)
            isActive && isDark -> Color(0xFF1B3824)
            isActive -> Color(0xFFE6F4EA)
            isDark -> Color(0x1FFFFFFF)
            else -> Color(0xFFFFFFFF)
        },
        animationSpec = tween(280),
        label = "detailHeroContainer"
    )
    val heroBorderTop by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFF7D343B)
            isFailed -> Color(0xFFFFFFFF)
            isPartial && isDark -> Color(0xFF664D26)
            isPartial -> Color(0xFFFFFFFF)
            isActive && isDark -> Color(0xFF346B45)
            isActive -> Color(0xFFFFFFFF)
            isDark -> Color.White.copy(alpha = 0.16f)
            else -> Color.White.copy(alpha = 0.90f)
        },
        animationSpec = tween(280),
        label = "detailHeroBorderTop"
    )
    val heroBorderBottom by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFF2B1316)
            isFailed -> Color(0xFFF3B8BE)
            isPartial && isDark -> Color(0xFF261C0E)
            isPartial -> Color(0xFFE8CFA6)
            isActive && isDark -> Color(0xFF142B1B)
            isActive -> Color(0xFFB9DEC4)
            isDark -> Color.White.copy(alpha = 0.04f)
            else -> Color(0x0E000000)
        },
        animationSpec = tween(280),
        label = "detailHeroBorderBottom"
    )
    val heroTitleColor by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFFFECED)
            isFailed -> Color(0xFF5F1418)
            isPartial && isDark -> Color(0xFFFAF4EA)
            isPartial -> Color(0xFF4A3008)
            isActive && isDark -> Color(0xFFF4F8F5)
            isActive -> Color(0xFF123821)
            else -> MiuixTheme.colorScheme.onSurface
        },
        animationSpec = tween(280),
        label = "detailHeroTitleColor"
    )
    val heroSubContent by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFE5B5B9)
            isFailed -> Color(0xFF8C2D32)
            isPartial && isDark -> Color(0xFFD6C8B4)
            isPartial -> Color(0xFF755A32)
            isActive && isDark -> Color(0xFFC4D6CA)
            isActive -> Color(0xFF41634E)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "detailHeroSubContent"
    )
    val heroBadgeColor by animateColorAsState(
        targetValue = when {
            isFailed && isDark -> Color(0xFFFF6B73)
            isFailed -> Color(0xFFD93025)
            isPartial && isDark -> Color(0xFFE0A03B)
            isPartial -> Color(0xFFC87D14)
            isActive && isDark -> Color(0xFF30C45A)
            isActive -> Color(0xFF28A745)
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        animationSpec = tween(280),
        label = "detailHeroBadgeColor"
    )
    val watermarkScale by animateFloatAsState(
        targetValue = when {
            isActive || isFailed -> 1.02f
            isPartial -> 0.98f
            else -> 0.94f
        },
        animationSpec = HyperMotion.SnappySpring,
        label = "detailHeroWatermarkScale"
    )
    val watermarkAlpha by animateFloatAsState(
        targetValue = when {
            (isActive || isFailed) && isDark -> 0.90f
            isActive || isFailed -> 0.86f
            isPartial && isDark -> 0.86f
            isPartial -> 0.82f
            else -> 0.52f
        },
        animationSpec = HyperMotion.EffectSpring,
        label = "detailHeroWatermarkAlpha"
    )

    val showGlobalOffNote = !globalEnabled
    val showDiagnostics = globalEnabled && (isPartial || isFailed) && diagnostic.detailReasons.isNotEmpty()
    val hasExpandedArea = showGlobalOffNote || showDiagnostics
    val heroShape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f))
            .clip(heroShape)
            .background(heroContainer, heroShape)
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(listOf(heroBorderTop, heroBorderBottom)),
                shape = heroShape
            )
    ) {
        // Upper dual-zone bar (cleanly clipped so large watermark never bleeds into diagnostics below)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clipToBounds()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .springPressClickable(scaleDown = 0.985f, onClick = onRefreshEnv)
                    .padding(start = 20.dp, top = 20.dp, bottom = 20.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = when {
                        masterOff -> "已停用 · 未工作"
                        isSubOff -> "未开启 · 待命中"
                        isLoading -> "检测中"
                        isPartial -> "部分可用 · 未适配"
                        isFailed -> "Hook 失效 · 未工作"
                        exactEnvMatch -> "完全适配 · 工作中"
                        else -> "Hook 已生效 · 工作中"
                    },
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = heroTitleColor
                )
                Text(
                    text = "已适配 · $verifiedVersion",
                    style = MiuixTheme.textStyles.body2,
                    color = heroSubContent
                )
                Text(
                    text = "已安装 · $installedVersion",
                    style = MiuixTheme.textStyles.body2,
                    color = heroSubContent
                )
            }

            Box(
                modifier = Modifier
                    .width(124.dp)
                    .fillMaxHeight()
                    .springPressClickable(scaleDown = 0.94f) {
                        if (globalEnabled) {
                            onToggleMaster(!appMasterEnabled)
                        } else {
                            onGlobalDisabledHint()
                        }
                    }
            ) {
                HeroWatermarkIcon(
                    kind = iconKind,
                    tint = heroBadgeColor,
                    scale = watermarkScale,
                    alpha = watermarkAlpha,
                    contentDescription = if (appMasterEnabled) "关闭此应用增强总开关" else "开启此应用增强总开关",
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }

        // Full-width expandable diagnostics area (only shown when needed)
        if (hasExpandedArea) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(0.75.dp)
                    .background(heroSubContent.copy(alpha = if (isDark) 0.18f else 0.14f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRefreshEnv)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showGlobalOffNote) {
                    Text(
                        text = "· 主页全局总开关已关闭，当前全部 Hook 不生效",
                        style = MiuixTheme.textStyles.footnote1,
                        color = heroSubContent
                    )
                } else {
                    diagnostic.detailReasons.forEach { reason ->
                        Text(
                            text = "· $reason",
                            style = MiuixTheme.textStyles.footnote1,
                            color = heroSubContent
                        )
                    }
                    if (diagnostic.showObservedScopes) {
                        val observedText = env?.lsposedScopes
                            ?.takeIf { it.isNotEmpty() }
                            ?.sorted()
                            ?.joinToString("、")
                            ?: "无"
                        Text(
                            text = "LSPosed 已勾选：$observedText",
                            style = MiuixTheme.textStyles.footnote2,
                            color = heroSubContent.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
