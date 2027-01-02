package com.hyper.enhanced.ui.shell.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.HmaOssBackupEntry
import com.hyper.enhanced.data.api.HmaOssConfigCodec
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.data.api.HmaOssTemplate
import com.hyper.enhanced.data.api.PifBackupEntry
import com.hyper.enhanced.data.api.PifConfigCodec
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.PixelBetaCandidate
import com.hyper.enhanced.design.AppDetailHeroCard
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperHeroVisualState
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HMA_BACKUP_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
internal fun EnvironmentHideTab(
    hmaOssState: HmaOssStateView,
    pifState: PifStateView = PifStateView(),
    bottomNavPadding: Dp,
    listState: LazyListState = rememberLazyListState(),
    onRefresh: () -> Unit,
    onSaveConfig: (HmaOssConfigModel) -> Unit,
    onRestoreBackup: (String) -> Unit,
    onExportConfigJson: (String) -> Unit,
    onRequestImportConfigJson: ((String) -> Unit) -> Unit,
    onOpenTemplateEditor: (String) -> Unit,
    onOpenScopeManager: () -> Unit,
    onRefreshPif: () -> Unit = {},
    onSavePifConfig: (String, PifConfigModel, PifFormat) -> Unit = { _, _, _ -> },
    onRestorePifBackup: (String, String) -> Unit = { _, _ -> },
    onFetchPixelBetaCandidates: () -> Unit = {},
    onRestartGmsUnstable: () -> Unit = {},
    onExportPifText: (String, String) -> Unit = { _, _ -> },
    onRequestImportPifText: ((String) -> Unit) -> Unit = {},
    onReadClipboardText: () -> String? = { null },
    onOpenPifEditor: () -> Unit = {},
    onShowFeedback: (String, Boolean) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()

    var showCreateTemplateDialog by remember { mutableStateOf(false) }
    val newTemplateNameState = rememberTextFieldState()
    var newTemplateWhitelist by remember { mutableStateOf(false) }
    var pendingDeleteTemplate by remember { mutableStateOf<String?>(null) }
    var pendingImportModel by remember { mutableStateOf<HmaOssConfigModel?>(null) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var pendingRestoreBackup by remember { mutableStateOf<HmaOssBackupEntry?>(null) }
    var showPifCandidatesDialog by remember { mutableStateOf(false) }
    var showPifBackupDialog by remember { mutableStateOf(false) }
    var pendingRestorePifBackup by remember { mutableStateOf<PifBackupEntry?>(null) }
    var showRestartGmsDialog by remember { mutableStateOf(false) }
    var pendingCandidate by remember { mutableStateOf<PixelBetaCandidate?>(null) }

    LaunchedEffect(hmaOssState.probed, hmaOssState.loading) {
        if (!hmaOssState.probed && !hmaOssState.loading) {
            onRefresh()
        }
    }
    LaunchedEffect(pifState.probed, pifState.loading) {
        if (!pifState.probed && !pifState.loading) {
            onRefreshPif()
        }
    }
    LaunchedEffect(pifState.fetchedCandidates) {
        if (pifState.fetchedCandidates.isNotEmpty() && !pifState.fetchingOnline) {
            showPifCandidatesDialog = true
        }
    }

    val config = hmaOssState.config
    val templateEntries = remember(config.templates) {
        config.templates.entries.sortedBy { it.key.lowercase() }
    }
    val recommendedPackages = remember(hmaOssState.presets) {
        HmaOssConfigCodec.collectRecommendedHidePackages(hmaOssState.presets)
    }
    val busy = hmaOssState.loading || hmaOssState.isBusy

    val heroVisualState = when {
        busy -> HyperHeroVisualState.LOADING
        hmaOssState.lastError != null -> HyperHeroVisualState.FAILED
        !hmaOssState.moduleInstalled && !hmaOssState.appInstalled -> HyperHeroVisualState.DISABLED
        hmaOssState.isServiceActive && hmaOssState.configPresent -> HyperHeroVisualState.ACTIVE
        hmaOssState.isServiceActive || hmaOssState.moduleInstalled -> HyperHeroVisualState.PARTIAL
        else -> HyperHeroVisualState.FAILED
    }
    val heroTitle = when {
        busy -> "检测中"
        hmaOssState.isServiceActive && hmaOssState.configPresent -> "已激活"
        hmaOssState.isServiceActive -> "待配置"
        hmaOssState.moduleInstalled -> "已安装"
        else -> "未就绪"
    }
    val heroStatusLabel = when {
        busy -> "刷新中"
        hmaOssState.isServiceActive && hmaOssState.configPresent -> "工作中"
        hmaOssState.isServiceActive -> "未建配置"
        hmaOssState.moduleInstalled -> "未激活"
        else -> "未安装"
    }
    val heroSubtitle = buildList {
        val ver = hmaOssState.moduleVersion.ifBlank { "未检测" }
        add("HMA-OSS $ver")
        add("${config.templates.size} 模板")
        add("${config.scope.size} 作用域")
    }.joinToString(" · ")
    val heroHint = when {
        !hmaOssState.lastError.isNullOrBlank() -> hmaOssState.lastError
        !hmaOssState.moduleInstalled && !hmaOssState.appInstalled -> "未检测到 HMA-OSS 模块与管理应用，仍可编辑并导出 JSON"
        hmaOssState.isServiceActive && !hmaOssState.configPresent -> "当前尚未生成 config.json，可用下方智能预设一键创建"
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "隐藏",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onRefresh()
                        },
                        enabled = !busy
                    ) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Refresh,
                            contentDescription = "刷新环境隐藏状态",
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
            item {
                AppDetailHeroCard(
                    visualState = heroVisualState,
                    title = heroTitle,
                    subtitle = heroSubtitle,
                    statusLabel = heroStatusLabel,
                    statusHint = heroHint,
                    toggleAreaContentDescription = "刷新 HMA-OSS 状态",
                    onRefreshEnv = {
                        haptics.tap()
                        onRefresh()
                    },
                    onToggleAreaClick = {
                        haptics.tap()
                        onRefresh()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            item { HyperSmallTitle(text = "智能扫描与预设") }

            item {
                val categorySummary = if (hmaOssState.presets.categories.isEmpty()) {
                    "尚未读取到 HMA-OSS 预设缓存，点击右上角刷新重试"
                } else {
                    HmaOssConfigCodec.DEFAULT_RECOMMENDED_CATEGORIES.mapNotNull { key ->
                        val count = hmaOssState.presets.categories[key]?.size ?: 0
                        if (count > 0) "${HmaOssConfigCodec.CATEGORY_LABELS[key] ?: key} $count" else null
                    }.joinToString(" · ").ifEmpty { "预设缓存暂无可推荐项" }
                }
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "一键填充敏感应用模板",
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = categorySummary,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = if (recommendedPackages.isNotEmpty()) {
                                    "写入默认隐藏 (${recommendedPackages.size})"
                                } else {
                                    "暂无推荐项"
                                },
                                enabled = !busy && recommendedPackages.isNotEmpty(),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    haptics.confirm()
                                    val updated = HmaOssConfigCodec.applyPackagesToTemplate(
                                        config = config,
                                        templateName = HmaOssConfigModel.DEFAULT_TEMPLATE_NAME,
                                        packagesToAdd = recommendedPackages
                                    )
                                    onSaveConfig(updated)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HyperSmallTitle(text = "隐藏模板 · ${templateEntries.size}")
                    TextButton(
                        text = "新建模板",
                        enabled = !busy,
                        onClick = {
                            haptics.tap()
                            newTemplateNameState.setTextAndPlaceCursorAtEnd("")
                            newTemplateWhitelist = false
                            showCreateTemplateDialog = true
                        },
                        modifier = Modifier.heightIn(min = 44.dp)
                    )
                }
            }

            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    if (templateEntries.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "还没有隐藏模板",
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "可点击上方「写入默认隐藏」或右上角「新建模板」快速创建。",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            templateEntries.forEachIndexed { idx, (name, tpl) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable {
                                            haptics.tap()
                                            onOpenTemplateEditor(name)
                                        }
                                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = name,
                                                style = MiuixTheme.textStyles.body1,
                                                fontWeight = FontWeight.Medium,
                                                color = MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            HyperStatusBadge(
                                                text = if (tpl.isWhitelist) "白名单" else "黑名单",
                                                containerColor = MiuixTheme.colorScheme.secondaryContainer,
                                                contentColor = MiuixTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        Text(
                                            text = "包含 ${tpl.appList.size} 个应用，点击编辑列表",
                                            style = MiuixTheme.textStyles.body2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    }
                                    TextButton(
                                        text = "删除",
                                        enabled = !busy,
                                        colors = hyperWarningTonalTextButtonColors(),
                                        onClick = {
                                            haptics.tap()
                                            pendingDeleteTemplate = name
                                        },
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { HyperSmallTitle(text = "生效应用作用域") }

            item {
                val appliedCount = config.scope.values.count {
                    it.applyTemplates.isNotEmpty() || it.extraAppList.isNotEmpty() || it.useWhitelist
                }
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    ArrowPreference(
                        title = "批量管理作用域",
                        summary = "已登记 ${config.scope.size} 个应用 · 其中 $appliedCount 个已绑定规则",
                        onClick = {
                            haptics.tap()
                            onOpenScopeManager()
                        }
                    )
                }
            }

            item { HyperSmallTitle(text = "HMA-OSS 全局选项") }

            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "强制挂载应用数据隔离",
                        summary = "forceMountData，增强 Android 11+ 数据目录隔离",
                        checked = config.forceMountData,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(forceMountData = checked))
                        }
                    )
                    HyperSwitchPreference(
                        title = "跳过系统应用数据隔离",
                        summary = "skipSystemAppDataIsolation，降低系统组件异常风险",
                        checked = config.skipSystemAppDataIsolation,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(skipSystemAppDataIsolation = checked))
                        }
                    )
                    HyperSwitchPreference(
                        title = "关闭 Activity 启动拦截",
                        summary = "disableActivityLaunchProtection，默认关闭以防探测",
                        checked = config.disableActivityLaunchProtection,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(disableActivityLaunchProtection = checked))
                        }
                    )
                    HyperSwitchPreference(
                        title = "启用替代应用数据隔离",
                        summary = "altAppDataIsolation，无属性模式下尝试隔离",
                        checked = config.altAppDataIsolation,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(altAppDataIsolation = checked))
                        }
                    )
                    HyperSwitchPreference(
                        title = "详细日志",
                        summary = "detailLog，仅在排查隐藏失效时临时开启",
                        checked = config.detailLog,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(detailLog = checked))
                        }
                    )
                    HyperSwitchPreference(
                        title = "仅记录错误日志",
                        summary = "errorOnlyLog，开启后忽略常规拦截信息日志",
                        checked = config.errorOnlyLog,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            haptics.tick()
                            onSaveConfig(config.copy(errorOnlyLog = checked))
                        }
                    )
                }
            }

            item { HyperSmallTitle(text = "同步、导入导出与备份") }

            item {
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            text = "写入并热重载 HMA-OSS",
                            enabled = !busy,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                haptics.confirm()
                                onSaveConfig(config)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = "导出 JSON",
                                enabled = !busy,
                                onClick = {
                                    haptics.tap()
                                    val encoded = runCatching { HmaOssConfigCodec.encodeConfig(config) }.getOrNull()
                                    if (encoded != null) {
                                        onExportConfigJson(encoded)
                                    } else {
                                        onShowFeedback("当前配置编码失败", true)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                            TextButton(
                                text = "导入 JSON",
                                enabled = !busy,
                                onClick = {
                                    haptics.tap()
                                    onRequestImportConfigJson { raw ->
                                        val parsed = HmaOssConfigCodec.parseConfig(raw)
                                        val model = parsed.getOrNull()
                                        if (model != null) {
                                            pendingImportModel = model
                                        } else {
                                            onShowFeedback(
                                                "导入失败：${parsed.exceptionOrNull()?.message.orEmpty()}",
                                                true
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                        }
                        ArrowPreference(
                            title = "恢复历史备份",
                            summary = if (hmaOssState.backups.isEmpty()) {
                                "每次写入会自动备份，当前暂无历史记录"
                            } else {
                                "共 ${hmaOssState.backups.size} 份自动备份，点击选择恢复"
                            },
                            enabled = !busy && hmaOssState.backups.isNotEmpty(),
                            onClick = {
                                haptics.tap()
                                showBackupDialog = true
                            }
                        )
                    }
                }
            }

            item { HyperSmallTitle(text = "PIF 指纹配置") }

            item {
                val pifBusy = pifState.loading || pifState.isBusy || pifState.fetchingOnline
                val pifStatusText = when {
                    pifState.fetchingOnline -> "拉取中"
                    pifState.loading || pifState.isBusy -> "处理中"
                    pifState.filePresent -> "已就绪"
                    else -> "未创建"
                }
                val pifSummary = buildList {
                    add(pifState.config.model.ifBlank { "未配置机型" })
                    if (pifState.config.securityPatch.isNotBlank()) add("补丁 ${pifState.config.securityPatch}")
                    add(pifState.format.displayLabel)
                }.joinToString(" · ")
                HyperCeilerCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PIF 快速配置",
                                style = MiuixTheme.textStyles.headline2,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            HyperStatusBadge(
                                text = pifStatusText,
                                containerColor = MiuixTheme.colorScheme.secondaryContainer,
                                contentColor = MiuixTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = pifSummary,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Text(
                            text = "路径：${pifState.targetPath}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        val pifError = pifState.lastError
                        if (!pifError.isNullOrBlank()) {
                            Text(
                                text = pifError,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = "编辑指纹与开关",
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                enabled = !pifBusy,
                                onClick = {
                                    haptics.tap()
                                    onOpenPifEditor()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                            TextButton(
                                text = if (pifState.fetchingOnline) "拉取中..." else "拉取官方 Beta",
                                enabled = !pifBusy,
                                onClick = {
                                    haptics.tap()
                                    onFetchPixelBetaCandidates()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = "剪贴板导入",
                                enabled = !pifBusy,
                                onClick = {
                                    haptics.tap()
                                    val raw = onReadClipboardText().orEmpty()
                                    if (raw.isBlank()) {
                                        onShowFeedback("剪贴板为空", true)
                                        return@TextButton
                                    }
                                    val parsed = PifConfigCodec.parseAuto(raw)
                                    val pair = parsed.getOrNull()
                                    if (pair != null) {
                                        onSavePifConfig(pifState.targetPath, pair.second, pifState.format)
                                    } else {
                                        onShowFeedback("剪贴板内容无法识别为 PIF 配置", true)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                            TextButton(
                                text = "导入文件",
                                enabled = !pifBusy,
                                onClick = {
                                    haptics.tap()
                                    onRequestImportPifText { raw ->
                                        val parsed = PifConfigCodec.parseAuto(raw)
                                        val pair = parsed.getOrNull()
                                        if (pair != null) {
                                            onSavePifConfig(pifState.targetPath, pair.second, pifState.format)
                                        } else {
                                            onShowFeedback(
                                                "导入失败：${parsed.exceptionOrNull()?.message.orEmpty()}",
                                                true
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                            TextButton(
                                text = "导出文件",
                                enabled = !pifBusy && pifState.config.fingerprint.isNotBlank(),
                                onClick = {
                                    haptics.tap()
                                    val content = PifConfigCodec.encode(pifState.config, pifState.format)
                                    onExportPifText(pifState.format.displayLabel, content)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            )
                        }
                        ArrowPreference(
                            title = "恢复 PIF 历史备份",
                            summary = if (pifState.backups.isEmpty()) {
                                "每次写入会自动备份，当前暂无记录"
                            } else {
                                "共 ${pifState.backups.size} 份自动备份，点击选择恢复"
                            },
                            enabled = !pifBusy && pifState.backups.isNotEmpty(),
                            onClick = {
                                haptics.tap()
                                showPifBackupDialog = true
                            }
                        )
                        TextButton(
                            text = "重启 GMS Unstable 生效",
                            colors = hyperWarningTonalTextButtonColors(),
                            enabled = !pifBusy,
                            onClick = {
                                haptics.tap()
                                showRestartGmsDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        )
                    }
                }
            }
        }
    }

    // 新建模板弹窗
    OverlayDialog(
        show = showCreateTemplateDialog,
        title = "新建隐藏模板",
        onDismissRequest = { showCreateTemplateDialog = false }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextField(
                state = newTemplateNameState,
                label = "模板名称",
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.fillMaxWidth()
            )
            HyperSwitchPreference(
                title = "白名单模式",
                summary = "关闭为黑名单隐藏所选应用，开启为仅允许可见",
                checked = newTemplateWhitelist,
                onCheckedChange = { newTemplateWhitelist = it }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showCreateTemplateDialog = false },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
                TextButton(
                    text = "创建",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = newTemplateNameState.text.toString().trim().isNotEmpty(),
                    onClick = {
                        val trimmed = newTemplateNameState.text.toString().trim()
                        if (config.templates.containsKey(trimmed)) {
                            onShowFeedback("模板「$trimmed」已存在", true)
                            return@TextButton
                        }
                        haptics.confirm()
                        showCreateTemplateDialog = false
                        val updated = config.copy(
                            templates = config.templates + (trimmed to HmaOssTemplate(isWhitelist = newTemplateWhitelist))
                        )
                        onSaveConfig(updated)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
            }
        }
    }

    // 删除模板二次确认
    val deleteTarget = pendingDeleteTemplate
    OverlayDialog(
        show = deleteTarget != null,
        title = "删除隐藏模板",
        summary = "将移除模板「${deleteTarget.orEmpty()}」，并同步解除作用域对它的引用。",
        onDismissRequest = { pendingDeleteTemplate = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingDeleteTemplate = null },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "确认删除",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    val target = deleteTarget ?: return@TextButton
                    haptics.reject()
                    pendingDeleteTemplate = null
                    val nextTemplates = config.templates.toMutableMap().apply { remove(target) }
                    val nextScope = config.scope.mapValues { (_, entry) ->
                        entry.copy(applyTemplates = entry.applyTemplates.filterNot { it == target })
                    }
                    onSaveConfig(config.copy(templates = nextTemplates, scope = nextScope))
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 导入 JSON 选择合并或覆盖
    val imported = pendingImportModel
    OverlayDialog(
        show = imported != null,
        title = "导入 HMA-OSS 配置",
        summary = if (imported != null) {
            "解析成功：${imported.templates.size} 个模板，${imported.scope.size} 个作用域。请选择写入方式。"
        } else {
            ""
        },
        onDismissRequest = { pendingImportModel = null }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingImportModel = null },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
                TextButton(
                    text = "合并写入",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val inc = imported ?: return@TextButton
                        haptics.confirm()
                        pendingImportModel = null
                        onSaveConfig(HmaOssConfigCodec.mergeImportedConfig(config, inc, overwrite = false))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
            }
            TextButton(
                text = "完全覆盖写入",
                colors = hyperDestructiveTextButtonColors(),
                onClick = {
                    val inc = imported ?: return@TextButton
                    haptics.reject()
                    pendingImportModel = null
                    onSaveConfig(HmaOssConfigCodec.mergeImportedConfig(config, inc, overwrite = true))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 历史备份列表弹窗
    OverlayDialog(
        show = showBackupDialog,
        title = "选择历史备份",
        onDismissRequest = { showBackupDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            hmaOssState.backups.forEach { bak ->
                val timeLabel = if (bak.modifiedEpochSec > 0L) {
                    HMA_BACKUP_TIME_FMT.format(Instant.ofEpochSecond(bak.modifiedEpochSec))
                } else {
                    "未知时间"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            showBackupDialog = false
                            pendingRestoreBackup = bak
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = timeLabel,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${bak.fileName} · ${bak.sizeBytes} B",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "恢复",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                text = "取消",
                onClick = { showBackupDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 恢复备份二次确认
    val restoreTarget = pendingRestoreBackup
    OverlayDialog(
        show = restoreTarget != null,
        title = "恢复配置备份",
        summary = "确定用备份 ${restoreTarget?.fileName.orEmpty()} 覆盖当前 HMA-OSS 配置并触发热重载吗？",
        onDismissRequest = { pendingRestoreBackup = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingRestoreBackup = null },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "确认恢复",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    val target = restoreTarget ?: return@TextButton
                    haptics.confirm()
                    pendingRestoreBackup = null
                    onRestoreBackup(target.fileName)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 官方 Pixel Beta 候选指纹弹窗
    OverlayDialog(
        show = showPifCandidatesDialog && pifState.fetchedCandidates.isNotEmpty(),
        title = "选择 Pixel Beta 指纹",
        summary = "应用时仅更新机型、指纹与安全补丁，保留你当前的 spoof 开关。",
        onDismissRequest = { showPifCandidatesDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pifState.fetchedCandidates.take(8).forEach { cand ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            showPifCandidatesDialog = false
                            pendingCandidate = cand
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cand.model,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${cand.buildId} · ${cand.securityPatch.ifBlank { cand.channelLabel }}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "预览",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary
                    )
                }
            }
            TextButton(
                text = "取消",
                onClick = { showPifCandidatesDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 确认应用单个候选指纹
    val candToApply = pendingCandidate
    OverlayDialog(
        show = candToApply != null,
        title = "应用候选指纹",
        summary = if (candToApply != null) {
            "机型：${candToApply.model}\n补丁：${candToApply.securityPatch}\n${candToApply.fingerprint}"
        } else {
            ""
        },
        onDismissRequest = { pendingCandidate = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingCandidate = null },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "写入生效",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val chosen = candToApply ?: return@TextButton
                    haptics.confirm()
                    pendingCandidate = null
                    val updated = PifConfigCodec.applyFingerprintCandidate(pifState.config, chosen)
                    onSavePifConfig(pifState.targetPath, updated, pifState.format)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }

    // PIF 备份列表弹窗
    OverlayDialog(
        show = showPifBackupDialog,
        title = "选择 PIF 历史备份",
        onDismissRequest = { showPifBackupDialog = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pifState.backups.forEach { bak ->
                val timeLabel = if (bak.modifiedEpochSec > 0L) {
                    HMA_BACKUP_TIME_FMT.format(Instant.ofEpochSecond(bak.modifiedEpochSec))
                } else {
                    "未知时间"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            showPifBackupDialog = false
                            pendingRestorePifBackup = bak
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = timeLabel,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${bak.fileName} · ${bak.sizeBytes} B",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "恢复",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary
                    )
                }
            }
            TextButton(
                text = "取消",
                onClick = { showPifBackupDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 确认恢复 PIF 备份
    val restorePifTarget = pendingRestorePifBackup
    OverlayDialog(
        show = restorePifTarget != null,
        title = "恢复 PIF 备份",
        summary = "确定用备份 ${restorePifTarget?.fileName.orEmpty()} 覆盖 ${pifState.targetPath} 吗？",
        onDismissRequest = { pendingRestorePifBackup = null }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { pendingRestorePifBackup = null },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "确认恢复",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    val target = restorePifTarget ?: return@TextButton
                    haptics.confirm()
                    pendingRestorePifBackup = null
                    onRestorePifBackup(pifState.targetPath, target.fileName)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }

    // 重启 GMS Unstable 二次确认
    OverlayDialog(
        show = showRestartGmsDialog,
        title = "重启 GMS Unstable",
        summary = "将结束 com.google.android.gms.unstable 进程，使其重新读取最新的 PIF 指纹配置。",
        onDismissRequest = { showRestartGmsDialog = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showRestartGmsDialog = false },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
            TextButton(
                text = "确认重启",
                colors = hyperWarningTonalTextButtonColors(),
                onClick = {
                    haptics.confirm()
                    showRestartGmsDialog = false
                    onRestartGmsUnstable()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            )
        }
    }
}
