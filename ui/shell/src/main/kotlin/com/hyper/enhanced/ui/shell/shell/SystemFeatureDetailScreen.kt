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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.HyperHeroVisualState
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.HyperRoute
import com.hyper.enhanced.ui.shell.model.SystemFeatureIds
import com.hyper.enhanced.ui.shell.model.buildRelatedFeatureLinks
import com.hyper.enhanced.ui.shell.model.countSystemFeatureActive
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import com.hyper.enhanced.ui.shell.model.hostLogTagForFeature
import com.hyper.enhanced.ui.shell.model.isAppEnvExactMatch
import com.hyper.enhanced.ui.shell.model.isScopeInstalled
import com.hyper.enhanced.ui.shell.model.scopeDisplayName
import com.hyper.enhanced.ui.shell.model.systemFeatureDisplayName
import com.hyper.enhanced.ui.shell.model.systemFeatureHealthTargets
import com.hyper.enhanced.ui.shell.model.systemFeatureMasterEnabled
import com.hyper.enhanced.ui.shell.model.systemFeatureScopePackages
import com.hyper.enhanced.ui.shell.model.withSystemFeatureMasterEnabled
import com.hyper.enhanced.ui.shell.sections.superLyricSystemDetailItems
import com.hyper.enhanced.ui.shell.sections.systemUiIconsDetailItems
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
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
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface FeatureRestartRequest {
    data object RebootDevice : FeatureRestartRequest
    data object RestartSystemUi : FeatureRestartRequest
    data class RestartHostApp(val packageName: String, val displayName: String) : FeatureRestartRequest
}

@Composable
internal fun SystemFeatureDetailScreen(
    featureId: String,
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
    onOpenSchemeManager: () -> Unit = {},
    onOpenIntentFilterApps: (String) -> Unit = {},
    onOpenIntentPinnedApps: () -> Unit = {},
    onOpenSystemUiIconDetail: () -> Unit = {},
    onOpenSystemUiIconPosition: () -> Unit = {},
    onNavigateToRoute: (HyperRoute) -> Unit = {},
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
    val isPlaceholder = false
    val title = systemFeatureDisplayName(featureId)
    val scopePackages = remember(featureId) { systemFeatureScopePackages(featureId) }

    var pendingRestart by remember { mutableStateOf<FeatureRestartRequest?>(null) }
    var showUnlockProtectedSchemesDialog by remember { mutableStateOf(false) }
    val isXiaoAiMcp = featureId == SystemFeatureIds.XIAOAI_MCP
    var mcpState by remember(featureId) {
        mutableStateOf(if (isXiaoAiMcp) onGetXiaoAiMcpState() else XiaoAiMcpUiState())
    }

    val featureMasterEnabled = systemFeatureMasterEnabled(featureId, prefs)
    val activeSubCount = countSystemFeatureActive(featureId, prefs, env)
    val healthTargets = remember(featureId, prefs) { systemFeatureHealthTargets(featureId, prefs) }
    val scopeDiagnostic = remember(env, activeSubCount, healthTargets, isPlaceholder) {
        if (isPlaceholder) {
            diagnoseAppScopes(env = null, activeCount = 0, targets = emptyList())
        } else {
            diagnoseAppScopes(env = env, activeCount = activeSubCount, targets = healthTargets)
        }
    }

    val (verifiedVersion, installedVersion) = remember(featureId, env, scopePackages) {
        when (featureId) {
            SystemFeatureIds.SYSTEM_UI_ICONS,
            SystemFeatureIds.SUPER_LYRIC -> {
                val ver = env?.let {
                    "Android ${it.androidVersion.ifBlank { "?" }} / ${it.hyperOsVersion.ifBlank { "HyperOS" }}"
                } ?: "检测中"
                "HyperOS 4 / Android 17" to ver
            }
            SystemFeatureIds.HOME_GESTURE -> {
                "HyperOS 4 (8.01.02.9262)" to env?.miuiHomeVersion.orEmpty().ifBlank { "未安装" }
            }
            SystemFeatureIds.XIAOAI_MCP -> {
                "超级小爱 8.3.50+" to env?.xiaoAiVersion.orEmpty().ifBlank { "未安装" }
            }
            else -> {
                val readyCount = env?.let { e -> scopePackages.count { isScopeInstalled(e, it) } }
                val installedSummary = if (readyCount == null) "检测中"
                else "已就绪 $readyCount/${scopePackages.size} 个作用域"
                "HyperOS 4" to installedSummary
            }
        }
    }

    val restartMenuEntry = remember(scopePackages) {
        if (scopePackages.size <= 1) null
        else DropdownEntry(
            items = scopePackages.map { pkg ->
                val label = scopeDisplayName(pkg)
                when (pkg) {
                    HostCatalogRegistry.PKG_SYSTEM -> DropdownItem(
                        text = "冷重启手机",
                        summary = "使系统框架（system）变更生效",
                        onClick = { pendingRestart = FeatureRestartRequest.RebootDevice }
                    )
                    HostCatalogRegistry.PKG_SYSTEMUI -> DropdownItem(
                        text = "重启 SystemUI",
                        summary = "使系统界面（com.android.systemui）变更生效",
                        onClick = { pendingRestart = FeatureRestartRequest.RestartSystemUi }
                    )
                    else -> DropdownItem(
                        text = "重启$label",
                        summary = pkg,
                        onClick = {
                            pendingRestart = FeatureRestartRequest.RestartHostApp(pkg, label)
                        }
                    )
                }
            }
        )
    }

    val relatedLinks = remember(featureId, env, isFirstPartyOnly) {
        buildRelatedFeatureLinks(
            featureId = featureId,
            installedMusicPackages = env?.installedSuperLyricMusicVersions?.keys.orEmpty(),
            isFirstPartyOnly = isFirstPartyOnly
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
                        if (!isPlaceholder && scopePackages.size == 1) {
                            val singlePkg = scopePackages.first()
                            IconButton(
                                onClick = {
                                    pendingRestart = when (singlePkg) {
                                        HostCatalogRegistry.PKG_SYSTEM -> FeatureRestartRequest.RebootDevice
                                        HostCatalogRegistry.PKG_SYSTEMUI -> FeatureRestartRequest.RestartSystemUi
                                        else -> FeatureRestartRequest.RestartHostApp(
                                            singlePkg,
                                            scopeDisplayName(singlePkg)
                                        )
                                    }
                                }
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Refresh,
                                    contentDescription = "重启作用域",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else if (!isPlaceholder && restartMenuEntry != null) {
                            OverlayIconDropdownMenu(
                                entry = restartMenuEntry,
                                renderInRootScaffold = false
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Symbol(
                                        symbol = MiuixIcons.Symbol.Refresh,
                                        contentDescription = "重启关联作用域",
                                        tint = MiuixTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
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
                item(key = "feature_hero_card") {
                    if (isXiaoAiMcp) {
                        AppDetailHeroCard(
                            visualState = if (mcpState.running) HyperHeroVisualState.ACTIVE else HyperHeroVisualState.DISABLED,
                            title = if (mcpState.running) "服务运行中" else "服务已停止",
                            statusLabel = if (mcpState.running) "监听中" else "未启动",
                            subtitle = mcpState.endpointUrl,
                            onRefreshEnv = {
                                mcpState = onGetXiaoAiMcpState()
                                onRefreshEnv()
                            },
                            onToggleAreaClick = {
                                haptics.tick()
                                val next = !mcpState.running
                                onToggleXiaoAiMcpService(next)
                                mcpState = mcpState.copy(running = next)
                            },
                            toggleAreaContentDescription = if (mcpState.running) "停止本机 MCP 服务" else "启动本机 MCP 服务",
                            statusHint = null,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        return@item
                    }
                    val exactEnvMatch = remember(scopePackages, env, verifiedVersion, isPlaceholder) {
                        if (isPlaceholder || env == null || scopePackages.isEmpty()) false
                        else scopePackages.all { pkg ->
                            isAppEnvExactMatch(pkg, env, verifiedVersion)
                        }
                    }
                    val masterOff = !isPlaceholder && (!prefs.globalEnabled || !featureMasterEnabled)
                    val isSubOff = !isPlaceholder && !masterOff && activeSubCount == 0
                    val isLoading = !isPlaceholder && !masterOff && !isSubOff && env == null
                    val isPartial = !isPlaceholder && !masterOff && !isSubOff && env != null &&
                        scopeDiagnostic.badgeState == HookBadgeState.FAILED && scopeDiagnostic.isPartial
                    val isFailed = !isPlaceholder && !masterOff && !isSubOff && env != null &&
                        scopeDiagnostic.badgeState == HookBadgeState.FAILED && !scopeDiagnostic.isPartial

                    val visualState = when {
                        isPlaceholder || masterOff || isSubOff -> HyperHeroVisualState.DISABLED
                        isLoading -> HyperHeroVisualState.LOADING
                        isPartial -> HyperHeroVisualState.PARTIAL
                        isFailed -> HyperHeroVisualState.FAILED
                        else -> HyperHeroVisualState.ACTIVE
                    }
                    val heroStatusTitle = when {
                        isPlaceholder -> "待接入"
                        masterOff -> "已停用"
                        isSubOff -> "未开启"
                        isLoading -> "检测中"
                        isPartial -> "部分可用"
                        isFailed -> "Hook 失效"
                        exactEnvMatch -> "完全适配"
                        else -> "Hook 已生效"
                    }
                    val heroStatusLabel = when {
                        isPlaceholder -> "规划中"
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
                        isPlaceholder -> "功能规划中"
                        !prefs.globalEnabled -> "版本 $installedVersion"
                        masterOff -> "点击卡片开启总开关$versionSuffix"
                        isSubOff -> "已启用总开关，请勾选下方子项"
                        else -> "已开启 $activeSubCount 项增强$versionSuffix"
                    }
                    val heroStatusHint = when {
                        isPlaceholder -> null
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
                            if (isPlaceholder) {
                                haptics.tap()
                                onShowFeedback("IntentResolver 增强将在里程碑 2 接入", false)
                            } else if (prefs.globalEnabled) {
                                haptics.tick()
                                onUpdatePrefs(
                                    withSystemFeatureMasterEnabled(
                                        featureId = featureId,
                                        prefs = prefs,
                                        enabled = !featureMasterEnabled
                                    )
                                )
                            } else {
                                onShowFeedback("请先在主页开启模块全局总开关", false)
                            }
                        },
                        toggleAreaContentDescription = when {
                            isPlaceholder -> "功能待接入"
                            featureMasterEnabled -> "关闭此功能总开关"
                            else -> "开启此功能总开关"
                        },
                        statusHint = heroStatusHint,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    if (isPartial || isFailed) {
                        val logTag = remember(featureId) { hostLogTagForFeature(featureId) }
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

                when (featureId) {
                    SystemFeatureIds.SYSTEM_UI_ICONS -> {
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

                    SystemFeatureIds.HOME_GESTURE -> {
                        val homeEnabled = prefs.globalEnabled && prefs.miuiHomeMasterEnabled
                        if (env?.standaloneHyperHelperInstalled == true) {
                            item(key = "home_hyperhelper_conflict_card") {
                                FeatureConflictWarningCard(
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

                    SystemFeatureIds.SYSTEM_TWEAKS -> {
                        val tweaksEnabled = prefs.globalEnabled && prefs.systemTweaksMasterEnabled
                        if (env?.standaloneHyperHelperInstalled == true) {
                            item(key = "tweaks_hyperhelper_conflict_card") {
                                FeatureConflictWarningCard(
                                    title = "检测到独立版 Hyper Helper",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「显示 Google 设置」，请关闭其一以避免重复注入入口。"
                                )
                            }
                        }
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
                                    enabled = tweaksEnabled && prefs.systemMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(systemMediaVolumeStepsEnabled = it))
                                    }
                                )
                                OverlayDropdownPreference(
                                    items = stepLabels,
                                    selectedIndex = selectedIdx,
                                    title = "媒体音量阶数档位",
                                    summary = "当前每次按键调整 $perPressDelta / 150 音量",
                                    enabled = tweaksEnabled && prefs.systemMasterEnabled && prefs.systemMediaVolumeStepsEnabled,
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
                                    enabled = tweaksEnabled && prefs.systemMasterEnabled && prefs.systemMediaVolumeStepsEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(systemMediaVolumeSyncControlCenter = it))
                                    }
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
                                    enabled = tweaksEnabled && prefs.settingsMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(settingsShowGoogleEntry = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "「显示 Google 设置」直接复用小米设置原生 AddGoogleSettingsHeaders 方法，移植自 HowieHChen/XiaomiHelper（AGPL-3.0-or-later）。关闭本页顶部总开关仅停用音量阶数与 Google 设置入口，不影响同一作用域下的通行密钥或超级歌词服务。"
                            )
                        }
                    }

                    SystemFeatureIds.INTENT_RESOLVER -> {
                        val ir = prefs.intentResolver
                        val irEnabled = prefs.globalEnabled && ir.intentResolverMasterEnabled
                        item { HyperSmallTitle(text = "链接与默认行为增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "解除 App Links 强制验证",
                                    summary = "跳过系统对已验证应用链接的强绑定，恢复自由选择打开方式（修改后需冷重启）",
                                    checked = ir.bypassAppLinkVerify,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(bypassAppLinkVerify = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "绕过小米应用商店强制拉起",
                                    summary = "将 mimarket:// / market://details 跳转改为弹出应用选择器，自由选择商店或酷安",
                                    checked = ir.bypassForceMiAppStore,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(bypassForceMiAppStore = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "自动剥离分享链接追踪参数",
                                    summary = "自动清理 HTTP/HTTPS 链接中的 utm_*、spm、vd_source、fbclid 等追踪字段",
                                    checked = ir.stripTrackingParams,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(stripTrackingParams = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "放行系统链式唤醒拦截",
                                    summary = "绕过 MIUI WakePathChecker 对合理跨应用跳转的误拦截",
                                    checked = ir.bypassWakePathChecker,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(bypassWakePathChecker = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "全注册 Scheme 管控") }
                        item {
                            val ruleCount = ir.configuredSchemeRuleCount()
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                ArrowPreference(
                                    title = "管理全注册 Scheme 规则",
                                    summary = if (ruleCount == 0) {
                                        "扫描本机全部协议，支持放行、禁止、询问、指定目标与按来源规则"
                                    } else {
                                        "已配置 $ruleCount 条自定义协议规则，点击查看或编辑"
                                    },
                                    enabled = irEnabled,
                                    onClick = {
                                        haptics.tap()
                                        onOpenSchemeManager()
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "高风险操作（慎用）") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                style = HyperCardSurfaceStyle.Danger
                            ) {
                                HyperSwitchPreference(
                                    title = "解锁受保护的系统核心 Scheme",
                                    summary = "默认锁定 content、file、package、tel 等系统关键协议以防误伤",
                                    checked = ir.allowProtectedSystemSchemes,
                                    enabled = irEnabled,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            showUnlockProtectedSchemesDialog = true
                                        } else {
                                            onUpdatePrefs(prefs.withIntentResolver(ir.copy(allowProtectedSystemSchemes = false)))
                                        }
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "分享与打开方式目标屏蔽") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                ArrowPreference(
                                    title = "分享面板屏蔽目标",
                                    summary = if (ir.hiddenSharePackages.isEmpty()) {
                                        "尚未屏蔽任何分享候选应用"
                                    } else {
                                        "已屏蔽 ${ir.hiddenSharePackages.size} 个应用"
                                    },
                                    enabled = irEnabled,
                                    onClick = {
                                        haptics.tap()
                                        onOpenIntentFilterApps("share")
                                    }
                                )
                                ArrowPreference(
                                    title = "打开方式屏蔽目标",
                                    summary = if (ir.hiddenOpenPackages.isEmpty()) {
                                        "尚未屏蔽任何打开方式候选应用"
                                    } else {
                                        "已屏蔽 ${ir.hiddenOpenPackages.size} 个应用"
                                    },
                                    enabled = irEnabled,
                                    onClick = {
                                        haptics.tap()
                                        onOpenIntentFilterApps("open")
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "面板净化") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "隐藏小米互传区域",
                                    summary = "关闭分享面板中的小米互传卡片并跳过文件枚举绑定（默认关闭）",
                                    checked = ir.uiHideMiShare,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiHideMiShare = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏直接分享联系人行",
                                    summary = "隐藏分享面板顶部的常用联系人/直达快捷方式行（默认关闭）",
                                    checked = ir.uiHideDirectShare,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiHideDirectShare = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏打开方式推荐卡片",
                                    summary = "移除国行打开方式中的官方推荐置顶卡片，并将对应应用放回普通列表（默认关闭）",
                                    checked = ir.uiHideResolverRecommend,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiHideResolverRecommend = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "隐藏碰一碰分享预览",
                                    summary = "跳过分享面板的 TapShare 预览区域渲染（默认关闭）",
                                    checked = ir.uiHideTapShare,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiHideTapShare = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "禁用应用商店打开方式拦截",
                                    summary = "阻止 ResolverActivity 将跳转转交至小米应用商店自定义选择页（默认关闭）",
                                    checked = ir.uiDisableMiAppStoreIntercept,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiDisableMiAppStoreIntercept = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "体验、样式与排序") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "使用 AOSP 原生面板样式",
                                    summary = "切换为原生系统分享与打开方式布局，减少小米定制组件（重启面板生效，默认关闭）",
                                    checked = ir.uiUseAospStyle,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiUseAospStyle = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "默认展开全部应用",
                                    summary = "禁用分享面板与国际版打开方式的默认折叠状态（默认关闭）",
                                    checked = ir.uiExpandAllApps,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiExpandAllApps = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "禁止单候选自动跳转",
                                    summary = "即使仅有 1 个匹配应用，也保留打开方式弹窗供确认（默认关闭）",
                                    checked = ir.uiDisableAutoLaunchSingle,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiDisableAutoLaunchSingle = it)))
                                    }
                                )
                                ArrowPreference(
                                    title = "分享与打开方式置顶应用排序",
                                    summary = if (ir.uiPinnedPackages.isEmpty()) {
                                        "未设置置顶应用，使用系统默认排序"
                                    } else {
                                        "已置顶 ${ir.uiPinnedPackages.size} 个应用（按自定义顺序排在最前）"
                                    },
                                    enabled = irEnabled,
                                    onClick = {
                                        haptics.tap()
                                        onOpenIntentPinnedApps()
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "调试与信息增强") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "目标图标显示包名与 Activity",
                                    summary = "在目标名称下方追加包名/短 Activity，长按图标可复制完整组件名（默认关闭）",
                                    checked = ir.uiShowTargetPackageInfo,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiShowTargetPackageInfo = it)))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "面板顶部显示 Intent 调试横幅",
                                    summary = "展示 Action、Scheme、Data、MIME、来源包名与 Flags，点击即可复制（默认关闭）",
                                    checked = ir.uiShowIntentDebugBanner,
                                    enabled = irEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.withIntentResolver(ir.copy(uiShowIntentDebugBanner = it)))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "系统框架（system）侧规则引擎与全注册 Scheme 管控需冷重启手机首次生效；IntentResolver（com.android.intentresolver）面板 UI 增强全部为独立可选项、默认关闭，基于 HyperOS 4 真机 APK 真实类名与字段适配，未开启任何 UI 项时不挂载面板 Hook。"
                            )
                        }
                    }

                    SystemFeatureIds.PASSKEY -> {
                        val passkeyEnabled = prefs.globalEnabled && prefs.passkeyMasterEnabled
                        if (env?.standaloneHyperPasskeyInstalled == true) {
                            item(key = "passkey_conflict_card") {
                                FeatureConflictWarningCard(
                                    title = "检测到独立版 HyperPasskey",
                                    body = "当前设备已安装 ${HostCatalogRegistry.PKG_PASSKEY_STANDALONE}（${env.standaloneHyperPasskeyVersion}）。请先在 LSPosed 管理器中停用旧模块并重启相关作用域，避免重复 Hook 冲突。"
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "作用域功能开关") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "系统框架（system）",
                                    summary = "修复 RequestSession 混合扫码与 GMS 原生 CredMan 选择器（修改后需冷重启）",
                                    checked = prefs.passkeySystemServer,
                                    enabled = passkeyEnabled && prefs.systemMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySystemServer = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "系统设置（com.android.settings）",
                                    summary = "恢复通行密钥/自动填充设置项，并修复 Android 17 第三方管理器开关失灵",
                                    checked = prefs.passkeySettings,
                                    enabled = passkeyEnabled && prefs.settingsMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySettings = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "手机管家（com.miui.securitycenter）",
                                    summary = "拦截手机管家在开机或后台静默重置自动填充与凭据管理服务",
                                    checked = prefs.passkeySecurityCenter,
                                    enabled = passkeyEnabled && prefs.securityCenterMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeySecurityCenter = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "扫一扫（com.xiaomi.scanner）",
                                    summary = "阻止小米扫一扫劫持 FIDO / Passkey 跨设备二维码",
                                    checked = prefs.passkeyScanner,
                                    enabled = passkeyEnabled && prefs.scannerMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(passkeyScanner = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "DexKit 特征引擎仅在「系统设置」与「手机管家」开关开启时按需懒加载，并持久化缓存至设备保护存储。关闭本页顶部总开关仅停用通行密钥 4 个作用域，不影响同一宿主包下的其他增强功能。"
                            )
                        }
                    }

                    SystemFeatureIds.SYSTEM_PURIFY -> {
                        val purifyEnabled = prefs.globalEnabled && prefs.systemPurifyMasterEnabled
                        item { HyperSmallTitle(text = "手机管家 · 网络助手") }
                        item {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                HyperSwitchPreference(
                                    title = "恢复网络助手流量自动校正与剩余流量",
                                    summary = "解除运营商服务下线限制，恢复短信自动查询校正，并在控制中心移动数据开关下方显示剩余流量（重启手机管家生效）",
                                    checked = prefs.securityCenterRestoreNetworkAssistant,
                                    enabled = purifyEnabled && prefs.securityCenterMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(securityCenterRestoreNetworkAssistant = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "通讯录与拨号 · 小米营业厅") }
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
                                    enabled = purifyEnabled && prefs.contactsMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(contactsBlockBusinessHallAds = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "屏蔽下线红色提示并恢复数据显示",
                                    summary = "禁用运营商服务下线离线配置，隐藏顶部红色提示横幅，恢复套餐剩余流量、刷新时间与话费余额显示",
                                    checked = prefs.contactsDisableOfflineConfig,
                                    enabled = purifyEnabled && prefs.contactsMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(contactsDisableOfflineConfig = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "超级小爱 · 音乐播放源") }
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
                                    enabled = purifyEnabled && prefs.xiaoAiMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiHideMusicAds = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "扩展本地音乐播放源",
                                    summary = "自动识别本机音乐播放器并允许设为默认播放源，支持防重置与语音点歌播控路由",
                                    checked = prefs.xiaoAiCustomMusicSources,
                                    enabled = purifyEnabled && prefs.xiaoAiMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiCustomMusicSources = it))
                                    }
                                )
                                ArrowPreference(
                                    title = "管理本地音乐播放源",
                                    summary = manageSummary,
                                    enabled = purifyEnabled && prefs.xiaoAiMasterEnabled && prefs.xiaoAiCustomMusicSources,
                                    onClick = onOpenXiaoAiMusicSources
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "网络助手与小米营业厅净化规则移植自 ReChronoRain/HyperCeiler（AGPL-3.0），零 DexKit 依赖。关闭本页顶部总开关不影响「课程表与提醒联动」中的小爱课表与提醒功能，也不影响「通行密钥增强」。"
                            )
                        }
                    }

                    SystemFeatureIds.SCHEDULE_REMINDER -> {
                        val scheduleEnabled = prefs.globalEnabled && prefs.scheduleMasterEnabled
                        item { HyperSmallTitle(text = "日历 · 设置页注入与覆盖策略") }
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
                                    enabled = scheduleEnabled && prefs.calendarMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectIcsImport = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "注入「预设与合订集管理」",
                                    summary = "课程表、历史上的今天、法定节假日、农历与在线订阅导入及一键整组删除",
                                    checked = prefs.calendarInjectPresets,
                                    enabled = scheduleEnabled && prefs.calendarMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectPresets = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "注入「导出日历为 .ics」",
                                    summary = "将任意本地日历或合订集导出为标准 RFC 5545 .ics 文件",
                                    checked = prefs.calendarInjectExport,
                                    enabled = scheduleEnabled && prefs.calendarMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(calendarInjectExport = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "同名合订集覆盖更新",
                                    summary = "关闭后将保留旧日程并以追加模式写入",
                                    checked = prefs.dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE,
                                    enabled = scheduleEnabled && prefs.calendarMasterEnabled,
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
                        item { HyperSmallTitle(text = "超级小爱 · 课程表") }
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
                                    enabled = scheduleEnabled && prefs.xiaoAiMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiReviveAcademicImport = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "接管「课程提醒」入口",
                                    summary = "点击小爱课程表「课程提醒」时弹出智能早课/午休起床闹钟控制面板",
                                    checked = prefs.xiaoAiTakeoverCourseReminder,
                                    enabled = scheduleEnabled && prefs.xiaoAiMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(xiaoAiTakeoverCourseReminder = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "时钟 · 托管闹钟与倒计时") }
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
                                    enabled = scheduleEnabled && prefs.deskClockMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(deskClockInjectAlarmControl = it))
                                    }
                                )
                                HyperSwitchPreference(
                                    title = "闹钟页托管提示与折叠收纳",
                                    summary = "在时钟闹钟列表顶部折叠收纳 HyperEnhanced 托管闹钟（默认收起，点击原地展开控制开关或前往管理）",
                                    checked = prefs.deskClockShowManagedAlarmHint,
                                    enabled = scheduleEnabled && prefs.deskClockMasterEnabled,
                                    onCheckedChange = {
                                        onUpdatePrefs(prefs.copy(deskClockShowManagedAlarmHint = it))
                                    }
                                )
                            }
                        }
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "零存储权限，全程走系统 SAF Picker 选择 .ics 文件。小爱课程表导入复用已登录态并新建独立云端课表；托管闹钟使用专属 external_id 写入小米时钟，绝不修改用户原有手动闹钟。"
                            )
                        }
                    }

                    SystemFeatureIds.SUPER_LYRIC -> {
                        val superLyricEnabled = prefs.globalEnabled &&
                            prefs.superLyricMasterEnabled &&
                            prefs.systemMasterEnabled
                        superLyricSystemDetailItems(
                            env = env,
                            prefs = prefs,
                            systemEnabled = superLyricEnabled,
                            onProbeSuperLyric = onProbeSuperLyric,
                            onUpdatePrefs = onUpdatePrefs,
                            onShowFeedback = onShowFeedback,
                            onOpenDeveloperLogs = onOpenDeveloperLogs,
                            isFirstPartyOnly = isFirstPartyOnly
                        )
                    }

                    SystemFeatureIds.XIAOAI_MCP -> {
                        item { HyperSmallTitle(text = "本机 MCP 服务（超级小爱工具桥）") }
                        item {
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
                        item { HyperSmallTitle(text = "说明") }
                        item {
                            FeatureNoteCard(
                                text = "已内置 8 个工具：ping、list_music_apps、play_music、resume_music、get_schedule、get_next_class、get_alarm_status、update_class_alarm。使用步骤：① 开启本机回环 MCP 服务 → ② 点击「Root 一键写入小爱 MCP 配置」（或复制 JSON 手动导入）→ ③ 重启超级小爱生效。"
                            )
                        }
                    }

                    else -> {
                        item(key = "unknown_feature_card") {
                            HyperCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                insideMargin = PaddingValues(16.dp)
                            ) {
                                Text(
                                    text = "暂不支持该系统功能（$featureId），请返回主页重试。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }

                if (relatedLinks.isNotEmpty()) {
                    item(key = "related_features_title") {
                        HyperSmallTitle(text = "在查找其他设置吗？")
                    }
                    item(key = "related_features_card") {
                        HyperCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            relatedLinks.forEach { link ->
                                ArrowPreference(
                                    title = link.title,
                                    summary = link.summary,
                                    onClick = {
                                        haptics.tap()
                                        onNavigateToRoute(link.route)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            when (val req = pendingRestart) {
                is FeatureRestartRequest.RestartHostApp -> {
                    OverlayDialog(
                        show = true,
                        title = "确认重启「${req.displayName}」？",
                        summary = "将通过 KernelSU 强制停止 ${req.displayName}（${req.packageName}）进程以使最新增强设置生效，未保存的页面状态可能会丢失。",
                        onDismissRequest = { pendingRestart = null }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextButton(
                                text = "取消",
                                onClick = { pendingRestart = null },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                text = "确认重启",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    pendingRestart = null
                                    onConfirmRestartApp(req.packageName, req.displayName)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                FeatureRestartRequest.RebootDevice -> {
                    OverlayDialog(
                        show = true,
                        title = "确认冷重启手机？",
                        summary = "将立即重启设备以使系统框架（system_server）变更生效，请确保未保存的工作已妥善保存。",
                        onDismissRequest = { pendingRestart = null }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextButton(
                                text = "取消",
                                onClick = { pendingRestart = null },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                text = "立即重启",
                                colors = hyperDestructiveTextButtonColors(),
                                onClick = {
                                    pendingRestart = null
                                    onRebootDevice()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                FeatureRestartRequest.RestartSystemUi -> {
                    OverlayDialog(
                        show = true,
                        title = "确认重启系统界面？",
                        summary = "将重启 SystemUI 进程以使状态栏图标与音量步长等变更生效，屏幕会短暂黑屏并在数秒内自动恢复，无需冷重启。",
                        onDismissRequest = { pendingRestart = null }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TextButton(
                                text = "取消",
                                onClick = { pendingRestart = null },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                text = "确认重启",
                                colors = hyperWarningTonalTextButtonColors(),
                                onClick = {
                                    pendingRestart = null
                                    onRestartSystemUi()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                null -> Unit
            }

            OverlayDialog(
                show = showUnlockProtectedSchemesDialog,
                title = "解锁受保护的系统核心 Scheme？",
                summary = "解锁后将允许为 content、file、package、tel、mailto 等系统核心协议设置禁止或改写规则。误配置可能导致通话、安装 APK 或打开文件异常，确认继续吗？",
                onDismissRequest = { showUnlockProtectedSchemesDialog = false }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showUnlockProtectedSchemesDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "确认解锁",
                        colors = hyperWarningTonalTextButtonColors(),
                        onClick = {
                            showUnlockProtectedSchemesDialog = false
                            haptics.confirm()
                            onUpdatePrefs(
                                prefs.withIntentResolver(
                                    prefs.intentResolver.copy(allowProtectedSystemSchemes = true)
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureConflictWarningCard(title: String, body: String) {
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
private fun FeatureNoteCard(text: String) {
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
