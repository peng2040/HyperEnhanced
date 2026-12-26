package com.hyper.enhanced.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.AppThemeMode
import com.hyper.enhanced.data.DEFAULT_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.data.SUPPORTED_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.fanqie.FanqieConstants
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.superlyric.SuperLyricConstants
import com.hyper.enhanced.ui.motion.HyperMotion
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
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
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.edgeStroke
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Error1
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.Prohibit
import top.yukonga.miuix.kmp.icon.symbol.Refresh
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
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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
    if (currentPackage == HyperOsEnvironment.PKG_CONTACTS) {
        addLink(
            RelatedSettingLink(
                packageName = HyperOsEnvironment.PKG_SECURITY_CENTER,
                title = "手机管家 · 网络助手恢复",
                summary = "联动解除网络助手服务下线限制并恢复控制中心剩余流量显示"
            )
        )
    } else if (currentPackage == HyperOsEnvironment.PKG_SECURITY_CENTER) {
        addLink(
            RelatedSettingLink(
                packageName = HyperOsEnvironment.PKG_CONTACTS,
                title = "通讯录与拨号 · 营业厅离线恢复",
                summary = "联动屏蔽营业厅顶部红色下线提示并恢复套餐/余额显示"
            )
        )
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

private val CompactSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

@Composable
private fun HyperSmallTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = CompactSmallTitleMargin
    )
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
        dialogSummary = "将通过 KernelSU 强制停止日历、超级小爱、时钟、系统设置、手机管家、扫一扫、通讯录与拨号、番茄小说及已安装的超级歌词音乐应用进程，使最新配置生效（不含 SystemUI 与系统框架）。",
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
    PARTIAL,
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
    HyperOsEnvironment.PKG_SYSTEMUI -> "系统界面"
    HyperOsEnvironment.PKG_MIUI_HOME -> "系统桌面"
    HyperOsEnvironment.PKG_CALENDAR -> "日历"
    HyperOsEnvironment.PKG_XIAOAI -> "超级小爱"
    HyperOsEnvironment.PKG_DESKCLOCK -> "时钟"
    HyperOsEnvironment.PKG_SETTINGS -> "系统设置"
    HyperOsEnvironment.PKG_SECURITY_CENTER -> "手机管家"
    HyperOsEnvironment.PKG_XIAOMI_SCANNER -> "扫一扫"
    HyperOsEnvironment.PKG_CONTACTS -> "通讯录与拨号"
    HyperOsEnvironment.PKG_FANQIE -> "番茄小说"
    else -> SuperLyricConstants.SUPPORTED_MUSIC_APPS.firstOrNull { it.packageName == pkg }?.displayName ?: pkg
}

private fun isScopeInstalled(env: EnvironmentStatus, pkg: String): Boolean = when (pkg) {
    HyperOsEnvironment.PKG_SYSTEM -> true
    HyperOsEnvironment.PKG_SYSTEMUI -> true
    HyperOsEnvironment.PKG_MIUI_HOME -> env.miuiHomeVersion.isNotBlank()
    HyperOsEnvironment.PKG_CALENDAR -> env.calendarInstalled
    HyperOsEnvironment.PKG_XIAOAI -> env.xiaoAiInstalled
    HyperOsEnvironment.PKG_DESKCLOCK -> env.deskClockInstalled
    HyperOsEnvironment.PKG_SETTINGS -> env.settingsVersion.isNotBlank()
    HyperOsEnvironment.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank()
    HyperOsEnvironment.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank()
    HyperOsEnvironment.PKG_CONTACTS -> env.contactsVersion.isNotBlank()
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
    HyperOsEnvironment.KEY_SYSTEM_MEDIA_VOLUME_HEALTH -> "系统框架（媒体音量阶数）"
    HyperOsEnvironment.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH -> "系统界面（控制中心音量步长）"
    HyperOsEnvironment.KEY_SETTINGS_HEALTH -> "系统设置（Google 设置）"
    HyperOsEnvironment.KEY_SECURITY_CENTER_TRAFFIC_HEALTH -> "手机管家（网络助手）"
    HyperOsEnvironment.KEY_CONTACTS_OFFLINE_HEALTH -> "通讯录与拨号（营业厅离线恢复）"
    HyperOsEnvironment.PKG_CONTACTS -> "通讯录与拨号（营业厅去广告）"
    HyperOsEnvironment.PKG_SYSTEM -> "系统框架（通行密钥）"
    HyperOsEnvironment.PKG_SETTINGS -> "系统设置（通行密钥）"
    HyperOsEnvironment.PKG_SECURITY_CENTER -> "手机管家（通行密钥）"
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
        HyperOsEnvironment.PKG_MIUI_HOME -> env.miuiHomeVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_SECURITY_CENTER -> env.securityCenterVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_XIAOMI_SCANNER -> env.scannerVersion.isNotBlank() && isHyperOs4
        HyperOsEnvironment.PKG_CONTACTS -> env.contactsVersion.isNotBlank() && isHyperOs4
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

    val navItems = remember {
        listOf(
            HyperNavTab("主页", MiuixIcons.Symbol.HomeScreen),
            HyperNavTab("设置", MiuixIcons.Symbol.Settings),
            HyperNavTab("关于", MiuixIcons.Symbol.Info)
        )
    }

    // Commit tab selection synchronously on release so GlassNavigationBar's indicator settles
    // directly onto the destination instead of rebounding to the lagging pagerState.currentPage.
    var selectedTab by rememberSaveable { mutableIntStateOf(pagerState.currentPage) }
    var isTabNavigating by remember { mutableStateOf(false) }
    var tabNavJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(pagerState.currentPage, isTabNavigating) {
        if (!isTabNavigating && selectedTab != pagerState.currentPage) {
            selectedTab = pagerState.currentPage
        }
    }
    fun navigateToTab(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, navItems.lastIndex)
        if (clamped == selectedTab && pagerState.currentPage == clamped) return
        tabNavJob?.cancel()
        selectedTab = clamped
        isTabNavigating = true
        tabNavJob = coroutineScope.launch {
            val myJob = coroutineContext.job
            try {
                pagerState.springAnimateToPage(clamped)
            } finally {
                if (tabNavJob == myJob) {
                    isTabNavigating = false
                    if (pagerState.currentPage != clamped) {
                        selectedTab = pagerState.currentPage
                    }
                }
            }
        }
    }

    val isOnHomeTab = selectedTab == 0

    val enabledFeatureCount = remember(prefs, env) {
        if (!prefs.globalEnabled) 0
        else {
            val sys = if (prefs.systemMasterEnabled) {
                listOf(
                    prefs.passkeySystemServer,
                    prefs.superLyricSystemServiceEnabled,
                    prefs.systemMediaVolumeStepsEnabled
                ).count { it }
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
            val music = env?.installedSuperLyricMusicVersions?.keys.orEmpty()
                .count { it !in prefs.superLyricDisabledApps }
            sys + settings + home + cal + xiaoAi + clock + sec + scanner + contacts + fanqie + music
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
                        navigateToTab(0)
                    }
                    val navBackdrop = rememberLayerBackdrop()
                    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomNavPadding = navBarInset + 86.dp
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
                                userScrollEnabled = false,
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
                                        prefs = prefs,
                                        isActiveTabProvider = isAboutActiveProvider,
                                        bottomNavPadding = bottomNavPadding,
                                        onOpenOnboarding = { replayOnboarding = true }
                                    )
                                }
                            }
                        }

                        HyperBottomNavigationBar(
                            items = navItems,
                            selectedIndex = selectedTab,
                            homeBadgeCount = if (prefs.showNavBadge) enabledFeatureCount else 0,
                            backdrop = navBackdrop,
                            enableBlur = prefs.enableBlur,
                            enableLiquidGlass = prefs.enableLiquidGlass,
                            onSelect = { targetIndex ->
                                if (targetIndex != selectedTab) {
                                    haptics.tick()
                                    navigateToTab(targetIndex)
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
                isOnRootRoute -> 72.dp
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

    val systemFeatureActive = if (globalEnabled && prefs.systemMasterEnabled) {
        listOf(
            prefs.passkeySystemServer,
            prefs.superLyricSystemServiceEnabled,
            prefs.systemMediaVolumeStepsEnabled
        ).count { it }
    } else 0
    val systemTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.systemMasterEnabled) emptyList()
        else buildList {
            if (prefs.passkeySystemServer) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.PKG_SYSTEM))
            }
            if (prefs.superLyricSystemServiceEnabled) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH))
            }
            if (prefs.systemMediaVolumeStepsEnabled) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.KEY_SYSTEM_MEDIA_VOLUME_HEALTH))
                if (prefs.systemMediaVolumeSyncControlCenter) {
                    add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEMUI, HyperOsEnvironment.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH))
                }
            }
        }
    }
    val systemActive = systemFeatureActive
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
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER, HyperOsEnvironment.PKG_SECURITY_CENTER))
            }
            if (prefs.securityCenterRestoreNetworkAssistant) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER, HyperOsEnvironment.KEY_SECURITY_CENTER_TRAFFIC_HEALTH))
            }
        }
    }
    val secActive = secTargets.size
    val scannerActive = if (globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
    val contactsTargets = remember(prefs) {
        if (!prefs.globalEnabled || !prefs.contactsMasterEnabled) emptyList()
        else buildList {
            if (prefs.contactsBlockBusinessHallAds) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_CONTACTS, HyperOsEnvironment.PKG_CONTACTS))
            }
            if (prefs.contactsDisableOfflineConfig) {
                add(HealthCheckTarget(HyperOsEnvironment.PKG_CONTACTS, HyperOsEnvironment.KEY_CONTACTS_OFFLINE_HEALTH))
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
        superLyricInstalledVersions
    ) {
        val systemDiag = diagnoseAppScopes(env, systemActive, systemTargets)
        val settingsDiag = diagnoseAppScopes(env, settingsActive, settingsTargets)
        val homeDiag = diagnoseAppScopes(env, homeActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_MIUI_HOME)))
        val calDiag = diagnoseAppScopes(env, calActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_CALENDAR)))
        val xiaoAiDiag = diagnoseAppScopes(env, xiaoAiActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOAI)))
        val clockDiag = diagnoseAppScopes(env, clockActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_DESKCLOCK)))
        val secDiag = diagnoseAppScopes(env, secActive, secTargets)
        val scannerDiag = diagnoseAppScopes(env, scannerActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOMI_SCANNER)))
        val contactsDiag = diagnoseAppScopes(env, contactsActive, contactsTargets)
        val fanqieDiag = diagnoseAppScopes(env, fanqieActive, listOf(HealthCheckTarget(HyperOsEnvironment.PKG_FANQIE)))

        fun ScopeDiagnostic.toRowBadgeState(): HookBadgeState =
            if (badgeState == HookBadgeState.FAILED && isPartial) HookBadgeState.PARTIAL else badgeState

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
                badgeState = diag.toRowBadgeState(),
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
                    keywords = "系统框架 system system_server 通行密钥 passkey fido gms 超级歌词 superlyric 歌词 超级岛 hyperlyric 媒体音量 音量阶数 volume steps 控制中心",
                    badgeText = "$systemActive/3",
                    badgeState = systemDiag.toRowBadgeState(),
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
                    badgeState = settingsDiag.toRowBadgeState(),
                    failureSummary = settingsDiag.shortSummary
                )
            )
            add(
                HostAppEntry(
                    packageName = HyperOsEnvironment.PKG_MIUI_HOME,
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
                    packageName = HyperOsEnvironment.PKG_CALENDAR,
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
                    packageName = HyperOsEnvironment.PKG_XIAOAI,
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
                    packageName = HyperOsEnvironment.PKG_DESKCLOCK,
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
                    packageName = HyperOsEnvironment.PKG_SECURITY_CENTER,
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
                    packageName = HyperOsEnvironment.PKG_XIAOMI_SCANNER,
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
                    packageName = HyperOsEnvironment.PKG_CONTACTS,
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
                        badgeState = fanqieDiag.toRowBadgeState(),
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
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero activation card (compact borderless MIUIX G2 squircle Card with Sink press feedback)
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

        // Native MIUIX borderless capsule search bar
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
            StatusBadge(
                text = entry.badgeText,
                containerColor = badgeBg,
                contentColor = badgeFg,
                modifier = Modifier.widthIn(min = 42.dp)
            )
        },
        onClick = onClick
    )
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
        packageName == HyperOsEnvironment.PKG_MIUI_HOME ||
        packageName == HyperOsEnvironment.PKG_CALENDAR ||
        packageName == HyperOsEnvironment.PKG_XIAOAI ||
        packageName == HyperOsEnvironment.PKG_DESKCLOCK ||
        packageName == HyperOsEnvironment.PKG_SECURITY_CENTER ||
        packageName == HyperOsEnvironment.PKG_XIAOMI_SCANNER ||
        packageName == HyperOsEnvironment.PKG_CONTACTS ||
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
        HyperOsEnvironment.PKG_MIUI_HOME -> Triple(
            "系统桌面",
            "HyperOS 4 (8.01.02.9262)",
            env?.miuiHomeVersion.orEmpty().ifBlank { "未安装" }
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
        HyperOsEnvironment.PKG_CONTACTS -> Triple(
            "通讯录与拨号",
            "HyperOS 4",
            env?.contactsVersion.orEmpty().ifBlank { "未知" }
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
        HyperOsEnvironment.PKG_MIUI_HOME -> prefs.miuiHomeMasterEnabled
        HyperOsEnvironment.PKG_CALENDAR -> prefs.calendarMasterEnabled
        HyperOsEnvironment.PKG_XIAOAI -> prefs.xiaoAiMasterEnabled
        HyperOsEnvironment.PKG_DESKCLOCK -> prefs.deskClockMasterEnabled
        HyperOsEnvironment.PKG_SECURITY_CENTER -> prefs.securityCenterMasterEnabled
        HyperOsEnvironment.PKG_XIAOMI_SCANNER -> prefs.scannerMasterEnabled
        HyperOsEnvironment.PKG_CONTACTS -> prefs.contactsMasterEnabled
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
                HyperOsEnvironment.PKG_MIUI_HOME -> prefs.copy(miuiHomeMasterEnabled = enabled)
                HyperOsEnvironment.PKG_CALENDAR -> prefs.copy(calendarMasterEnabled = enabled)
                HyperOsEnvironment.PKG_XIAOAI -> prefs.copy(xiaoAiMasterEnabled = enabled)
                HyperOsEnvironment.PKG_DESKCLOCK -> prefs.copy(deskClockMasterEnabled = enabled)
                HyperOsEnvironment.PKG_SECURITY_CENTER -> prefs.copy(securityCenterMasterEnabled = enabled)
                HyperOsEnvironment.PKG_XIAOMI_SCANNER -> prefs.copy(scannerMasterEnabled = enabled)
                HyperOsEnvironment.PKG_CONTACTS -> prefs.copy(contactsMasterEnabled = enabled)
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
            listOf(
                prefs.passkeySystemServer,
                prefs.superLyricSystemServiceEnabled,
                prefs.systemMediaVolumeStepsEnabled
            ).count { it }
        } else 0
        HyperOsEnvironment.PKG_SETTINGS -> if (prefs.globalEnabled && prefs.settingsMasterEnabled) {
            listOf(prefs.passkeySettings, prefs.settingsShowGoogleEntry).count { it }
        } else 0
        HyperOsEnvironment.PKG_MIUI_HOME ->
            if (prefs.globalEnabled && prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) 1 else 0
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
        HyperOsEnvironment.PKG_DESKCLOCK -> if (prefs.globalEnabled && prefs.deskClockMasterEnabled) {
            listOf(
                prefs.deskClockInjectAlarmControl,
                prefs.deskClockShowManagedAlarmHint
            ).count { it }
        } else 0
        HyperOsEnvironment.PKG_SECURITY_CENTER -> if (prefs.globalEnabled && prefs.securityCenterMasterEnabled) {
            listOf(prefs.passkeySecurityCenter, prefs.securityCenterRestoreNetworkAssistant).count { it }
        } else 0
        HyperOsEnvironment.PKG_XIAOMI_SCANNER ->
            if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) 1 else 0
        HyperOsEnvironment.PKG_CONTACTS -> if (prefs.globalEnabled && prefs.contactsMasterEnabled) {
            listOf(prefs.contactsBlockBusinessHallAds, prefs.contactsDisableOfflineConfig).count { it }
        } else 0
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
                    if (prefs.systemMediaVolumeStepsEnabled) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEM, HyperOsEnvironment.KEY_SYSTEM_MEDIA_VOLUME_HEALTH))
                        if (prefs.systemMediaVolumeSyncControlCenter) {
                            add(HealthCheckTarget(HyperOsEnvironment.PKG_SYSTEMUI, HyperOsEnvironment.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH))
                        }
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
            HyperOsEnvironment.PKG_MIUI_HOME ->
                if (prefs.globalEnabled && prefs.miuiHomeMasterEnabled && prefs.miuiHomeFixPredictiveBack) {
                    listOf(HealthCheckTarget(HyperOsEnvironment.PKG_MIUI_HOME))
                } else emptyList()
            HyperOsEnvironment.PKG_CALENDAR ->
                if (prefs.globalEnabled && prefs.calendarMasterEnabled) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_CALENDAR)) else emptyList()
            HyperOsEnvironment.PKG_XIAOAI ->
                if (prefs.globalEnabled && prefs.xiaoAiMasterEnabled) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOAI)) else emptyList()
            HyperOsEnvironment.PKG_DESKCLOCK ->
                if (prefs.globalEnabled && prefs.deskClockMasterEnabled &&
                    (prefs.deskClockInjectAlarmControl || prefs.deskClockShowManagedAlarmHint)
                ) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_DESKCLOCK)) else emptyList()
            HyperOsEnvironment.PKG_SECURITY_CENTER ->
                if (!prefs.globalEnabled || !prefs.securityCenterMasterEnabled) emptyList()
                else buildList {
                    if (prefs.passkeySecurityCenter) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER, HyperOsEnvironment.PKG_SECURITY_CENTER))
                    }
                    if (prefs.securityCenterRestoreNetworkAssistant) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_SECURITY_CENTER, HyperOsEnvironment.KEY_SECURITY_CENTER_TRAFFIC_HEALTH))
                    }
                }
            HyperOsEnvironment.PKG_XIAOMI_SCANNER ->
                if (prefs.globalEnabled && prefs.scannerMasterEnabled && prefs.passkeyScanner) listOf(HealthCheckTarget(HyperOsEnvironment.PKG_XIAOMI_SCANNER)) else emptyList()
            HyperOsEnvironment.PKG_CONTACTS ->
                if (!prefs.globalEnabled || !prefs.contactsMasterEnabled) emptyList()
                else buildList {
                    if (prefs.contactsBlockBusinessHallAds) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_CONTACTS, HyperOsEnvironment.PKG_CONTACTS))
                    }
                    if (prefs.contactsDisableOfflineConfig) {
                        add(HealthCheckTarget(HyperOsEnvironment.PKG_CONTACTS, HyperOsEnvironment.KEY_CONTACTS_OFFLINE_HEALTH))
                    }
                }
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
                if (e.miuiHomeVersion.isNotBlank()) add(HyperOsEnvironment.PKG_MIUI_HOME)
                if (e.calendarInstalled) add(HyperOsEnvironment.PKG_CALENDAR)
                if (e.xiaoAiInstalled) add(HyperOsEnvironment.PKG_XIAOAI)
                if (e.deskClockInstalled) add(HyperOsEnvironment.PKG_DESKCLOCK)
                if (e.securityCenterVersion.isNotBlank()) add(HyperOsEnvironment.PKG_SECURITY_CENTER)
                if (e.scannerVersion.isNotBlank()) add(HyperOsEnvironment.PKG_XIAOMI_SCANNER)
                if (e.contactsVersion.isNotBlank()) add(HyperOsEnvironment.PKG_CONTACTS)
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "通行密钥增强") }
                    item {
                        HyperCeilerCard(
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
                        apiApps = superLyricApiApps,
                        onUpdatePrefs = onUpdatePrefs,
                        onShowFeedback = onShowFeedback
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
                        HyperCeilerCard(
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
                HyperOsEnvironment.PKG_MIUI_HOME -> {
                    val homeEnabled = prefs.globalEnabled && prefs.miuiHomeMasterEnabled
                    if (env?.standaloneHyperHelperInstalled == true) {
                        item(key = "home_hyperhelper_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                                        text = "当前设备已安装 ${HyperOsEnvironment.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「修复预测性返回进度错误」，请关闭其一以避免重复 Hook 同一指令。",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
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
                        HyperCeilerCard(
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
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = sliderEnabled) {
                                                if (previewCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT ||
                                                    prefs.miuiHomePredictiveBackCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                                ) {
                                                    haptics.tick()
                                                    previewCurvePercent = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                                    onUpdatePrefs(
                                                        prefs.copy(
                                                            miuiHomePredictiveBackCurvePercent =
                                                                DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                                                        )
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f×", previewCurvePercent / 100f),
                                            style = MiuixTheme.textStyles.body2,
                                            fontWeight = FontWeight.Medium,
                                            color = valueColor
                                        )
                                        Symbol(
                                            symbol = MiuixIcons.Symbol.Next,
                                            contentDescription = "重置为 1.8×",
                                            tint = valueColor.copy(alpha = valueColor.alpha * 0.7f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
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
                                                prefs.copy(
                                                    miuiHomePredictiveBackCurvePercent = previewCurvePercent
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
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
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = sliderEnabled) {
                                                if (previewDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP ||
                                                    prefs.miuiHomePredictiveBackDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                                ) {
                                                    haptics.tick()
                                                    previewDistanceDp = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                                    onUpdatePrefs(
                                                        prefs.copy(
                                                            miuiHomePredictiveBackDistanceDp =
                                                                DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                                                        )
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "$previewDistanceDp dp",
                                            style = MiuixTheme.textStyles.body2,
                                            fontWeight = FontWeight.Medium,
                                            color = valueColor
                                        )
                                        Symbol(
                                            symbol = MiuixIcons.Symbol.Next,
                                            contentDescription = "重置为 280 dp",
                                            tint = valueColor.copy(alpha = valueColor.alpha * 0.7f),
                                            modifier = Modifier.size(14.dp)
                                        )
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
                                                prefs.copy(
                                                    miuiHomePredictiveBackDistanceDp = previewDistanceDp
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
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
                        HyperCeilerCard(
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
                HyperOsEnvironment.PKG_SETTINGS -> {
                    val settingsEnabled = prefs.globalEnabled && prefs.settingsMasterEnabled
                    if (env?.standaloneHyperHelperInstalled == true) {
                        item(key = "settings_hyperhelper_conflict_card") {
                            HyperCeilerCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "系统设置优化") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "通行密钥防重置保护") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "「恢复网络助手流量自动校正与剩余流量」移植自 ReChronoRain/HyperCeiler（AGPL-3.0），零 DexKit 依赖，同时覆盖手机管家主进程与 .remote 进程；「拦截静默重置自动填充服务」的 DexKit 特征引擎仅在该开关开启时按需延迟加载。修改开关后重启手机管家生效。",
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "通行密钥扫码增强") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "小爱课程表增强") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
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
                    item { HyperSmallTitle(text = "云端多课表特性") }
                    item {
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                HyperOsEnvironment.PKG_CONTACTS -> {
                    val contactsEnabled = prefs.globalEnabled && prefs.contactsMasterEnabled
                    item { HyperSmallTitle(text = "小米营业厅净化") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp)
                        ) {
                            Text(
                                text = "「屏蔽小米营业厅广告」与「屏蔽下线红色提示并恢复数据显示」移植自 ReChronoRain/HyperCeiler（BusinessHallAdBlock / DisableNetworkAssistantOfflineInfoManager，AGPL-3.0），零 DexKit 依赖。请在 LSPosed 管理器中勾选「通讯录与拨号（com.android.contacts）」作用域并重启通讯录与拨号生效。",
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "去广告与增强") }
                    item {
                        HyperCeilerCard(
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                    item { HyperSmallTitle(text = "设置页注入项") }
                    item {
                        HyperCeilerCard(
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
                                summary = "在时钟闹钟列表顶部折叠收纳 HyperEnhanced 托管闹钟（默认收起，可一键展开或直达管理），展开条目自动标注「HyperEnhanced 托管」徽标",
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
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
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
                    HyperCeilerCard(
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
    val blurLabel = when {
        !prefs.enableBlur -> "关闭模糊"
        prefs.enableLiquidGlass -> "液态玻璃"
        else -> "毛玻璃"
    }
    val themeSummary = buildList {
        add(themeModeLabel)
        if (prefs.enableMonet) add("莫奈")
        add(blurLabel)
        add("${prefs.uiScalePercent}%")
    }.joinToString(" · ")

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
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomNavPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { HyperSmallTitle(text = "主题") }

            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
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
private fun HyperBottomNavigationBar(
    items: List<HyperNavTab>,
    selectedIndex: Int,
    homeBadgeCount: Int,
    backdrop: LayerBackdrop,
    enableBlur: Boolean,
    enableLiquidGlass: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val navVectors = remember(items) {
        items.map { it.symbol.toImageVector() }
    }

    // MIUIX FloatingNavigationBar applies the external modifier to its inner Row, so a
    // BoxScope.align() passed through would be lost. Anchor both variants here instead.
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
    if (enableBlur && enableLiquidGlass) {
        val glassItems = remember(items, navVectors, homeBadgeCount) {
            items.mapIndexed { idx, item ->
                val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0
                GlassNavigationItem(
                    icon = navVectors[idx],
                    label = item.label,
                    badge = if (badgeCount > 0) {
                        {
                            Badge(
                                containerColor = MiuixTheme.colorScheme.primary,
                                contentColor = MiuixTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        null
                    }
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 248.dp)
        ) {
            GlassNavigationBar(
                items = glassItems,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = backdrop,
                defaultWindowInsetsPadding = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val floatingBarShape = RoundedCornerShape(FloatingToolbarDefaults.CornerRadius)
        val blurTint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.68f else 0.72f)
        val navBlurColors = remember(blurTint) {
            BlurColors(blendColors = listOf(BlendColorEntry(color = blurTint)))
        }
        val floatingStroke = remember(isDark) {
            if (isDark) EdgeStrokes.MiddleDark else EdgeStrokes.MiddleLight
        }
        val barModifier = if (enableBlur) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { floatingBarShape },
                    effects = {
                        textureBlurEffect(blurRadiusX = 24f, colors = navBlurColors)
                    }
                )
                .edgeStroke(
                    shape = floatingBarShape,
                    stroke = floatingStroke
                )
        } else {
            Modifier
        }
        FloatingNavigationBar(
            modifier = barModifier,
            color = if (enableBlur) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer,
            cornerRadius = FloatingToolbarDefaults.CornerRadius,
            defaultWindowInsetsPadding = true
        ) {
            items.forEachIndexed { idx, item ->
                val badgeCount = if (idx == 0 && homeBadgeCount > 0) homeBadgeCount else 0
                FloatingNavigationBarItem(
                    selected = idx == selectedIndex,
                    onClick = { onSelect(idx) },
                    icon = navVectors[idx],
                    label = item.label,
                    badge = if (badgeCount > 0) {
                        {
                            Badge(
                                containerColor = MiuixTheme.colorScheme.primary,
                                contentColor = MiuixTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        null
                    }
                )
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
        .size(98.dp)
        .offset(x = 14.dp, y = 20.dp)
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
                    modifier = Modifier.size(94.dp)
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
                    modifier = Modifier.size(94.dp)
                )
            }
        }
        HeroIconKind.OK, HeroIconKind.FAILED, HeroIconKind.LOADING -> {
            Box(
                modifier = containerModifier.border(width = 6.dp, color = tint, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                when (kind) {
                    HeroIconKind.OK -> Symbol(
                        symbol = MiuixIcons.Symbol.Ok,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(52.dp)
                    )
                    HeroIconKind.FAILED -> Symbol(
                        symbol = MiuixIcons.Symbol.Close1,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(50.dp)
                    )
                    else -> Symbol(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier
                            .size(48.dp)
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
            else -> MiuixTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(280),
        label = "detailHeroContainer"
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        cornerRadius = 20.dp,
        colors = CardDefaults.defaultColors(color = heroContainer),
        pressFeedbackType = PressFeedbackType.Sink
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
                    .clickable(onClick = onRefreshEnv)
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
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
                    fontSize = 20.sp,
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
                    .width(112.dp)
                    .fillMaxHeight()
                    .clickable {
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
