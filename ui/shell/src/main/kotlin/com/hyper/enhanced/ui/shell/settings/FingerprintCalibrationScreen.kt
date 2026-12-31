package com.hyper.enhanced.ui.shell.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.FpCalibrationProfileView
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.hyperDestructiveTextButtonColors
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FP_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault())
private val PRESET_NAME_SUGGESTIONS = listOf("裸屏", "AR膜", "钢化膜", "水凝膜")

@Composable
internal fun FingerprintCalibrationScreen(
    state: SystemlessBackendView,
    onBack: () -> Unit,
    onOpenBackendSettings: () -> Unit,
    onRefresh: () -> Unit,
    onCreateProfile: (String) -> Unit,
    onActivateProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onLaunchCalibration: () -> Unit,
    onSyncCalibration: () -> Unit,
    onClearRuntimeCache: () -> Unit,
    onRollbackToFactory: () -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteProfile by remember { mutableStateOf<FpCalibrationProfileView?>(null) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showRollbackConfirm by remember { mutableStateOf(false) }
    val newProfileNameState = rememberTextFieldState()

    val canWrite = state.moduleInstalled && state.isGoodixUltrasonicSupported && !state.isBusy
    val trimmedNewName = newProfileNameState.text.toString().trim()

    LaunchedEffect(Unit) {
        onRefresh()
    }

    LaunchedEffect(showCreateDialog) {
        if (showCreateDialog) {
            newProfileNameState.setTextAndPlaceCursorAtEnd("")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = "超声波指纹校准",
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
                        IconButton(onClick = onRefresh, enabled = !state.isBusy) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Refresh,
                                contentDescription = "刷新",
                                tint = MiuixTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { HyperSmallTitle(text = "传感器与隔离状态") }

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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Overlayfs 写时复制隔离",
                                    style = MiuixTheme.textStyles.headline2,
                                    fontWeight = FontWeight.SemiBold
                                )
                                HyperStatusBadge(
                                    text = if (state.fpOverlayActive) "隔离中" else "出厂原态",
                                    containerColor = if (state.fpOverlayActive) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.12f)
                                    },
                                    contentColor = if (state.fpOverlayActive) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    }
                                )
                            }
                            StatusKeyValueRow(
                                label = "传感器型号",
                                value = state.fpSensorVendor.ifBlank { "未检测到" }
                            )
                            StatusKeyValueRow(
                                label = "校准状态标志",
                                value = state.fpCaliState.ifBlank { "未知" }
                            )
                            if (state.fpCaliSha256.isNotBlank()) {
                                StatusKeyValueRow(
                                    label = "cali_data_0.so",
                                    value = state.fpCaliSha256.take(16) + "…"
                                )
                            }
                            if (!state.isGoodixUltrasonicSupported && state.fpSensorVendor.isNotBlank()) {
                                Text(
                                    text = "当前设备并非汇顶超声波指纹（goodix_us*），仅展示只读状态。",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.error
                                )
                            }
                            if (!state.moduleInstalled) {
                                Text(
                                    text = "尚未检测到 HE-systemless-API 模块，请先前往设置页「后端模块管理」确认安装状态。",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.error
                                )
                            }
                        }
                        if (!state.moduleInstalled) {
                            ArrowPreference(
                                title = "前往后端模块管理",
                                summary = "查看 HE-systemless-API 安装与挂载状态",
                                onClick = onOpenBackendSettings
                            )
                        }
                    }
                }

                item { HyperSmallTitle(text = "多档校准快照") }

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
                            if (state.fpProfiles.isEmpty()) {
                                Text(
                                    text = "暂无校准快照。建议先创建如「裸屏」「AR膜」「钢化膜」「水凝膜」等快照并激活隔离。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            } else {
                                state.fpProfiles.forEach { profile ->
                                    ProfileRow(
                                        profile = profile,
                                        enabled = canWrite,
                                        onActivate = { onActivateProfile(profile.id) },
                                        onDelete = { pendingDeleteProfile = profile }
                                    )
                                }
                            }

                            TextButton(
                                text = "新建校准快照",
                                onClick = { showCreateDialog = true },
                                enabled = canWrite,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item { HyperSmallTitle(text = "安全校准与回滚") }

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
                            Text(
                                text = "为保护物理 persist 分区，仅在 Overlayfs 隔离激活时允许拉起原生 GFDelmarSetting 校准界面；校准完成后请点击「保存校准到当前快照」以跨重启生效。",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            TextButton(
                                text = "进入安全校准 (GFDelmarSetting)",
                                onClick = onLaunchCalibration,
                                enabled = canWrite && state.fpOverlayActive,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                text = "保存校准到当前快照 (sync)",
                                onClick = onSyncCalibration,
                                enabled = canWrite && state.fpOverlayActive,
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                text = "清理动态校准缓存（保留已录指纹）",
                                onClick = { showClearCacheConfirm = true },
                                enabled = state.isGoodixUltrasonicSupported && !state.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                text = "一键回滚出厂校准",
                                onClick = { showRollbackConfirm = true },
                                enabled = state.fpOverlayActive && !state.isBusy,
                                colors = hyperDestructiveTextButtonColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = showCreateDialog,
            title = "新建校准快照",
            summary = "物理 persist 分区不会被修改，可随时一键回滚出厂状态",
            onDismissRequest = { showCreateDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newProfileNameState.text.isEmpty()) {
                        Text(
                            text = "输入预设名称（如：AR膜、裸屏、钢化膜）",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        state = newProfileNameState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MiuixTheme.textStyles.body2.copy(color = MiuixTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_NAME_SUGGESTIONS.forEach { suggestion ->
                        val selected = trimmedNewName == suggestion
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MiuixTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .clickable {
                                    newProfileNameState.setTextAndPlaceCursorAtEnd(suggestion)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { showCreateDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "创建",
                        enabled = trimmedNewName.isNotEmpty(),
                        onClick = {
                            val name = trimmedNewName
                            if (name.isNotEmpty()) {
                                onCreateProfile(name)
                                showCreateDialog = false
                            }
                        },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        OverlayDialog(
            show = pendingDeleteProfile != null,
            title = "删除校准快照？",
            summary = "将删除「${pendingDeleteProfile?.name.orEmpty()}」及其保存的校准覆盖文件；若为当前激活快照，将先安全回滚到出厂原态。",
            onDismissRequest = { pendingDeleteProfile = null }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { pendingDeleteProfile = null },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "删除",
                    onClick = {
                        val target = pendingDeleteProfile
                        pendingDeleteProfile = null
                        if (target != null) onDeleteProfile(target.id)
                    },
                    colors = hyperDestructiveTextButtonColors(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OverlayDialog(
            show = showClearCacheConfirm,
            title = "清理动态校准缓存？",
            summary = "仅删除 /data/vendor_de/0/fpdata/ 下的 cali_*.so 与 sys_cached_*.so 运行时缓存并重启 mfp-daemon，不会删除已录入的指纹模板。",
            onDismissRequest = { showClearCacheConfirm = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showClearCacheConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确认清理",
                    onClick = {
                        showClearCacheConfirm = false
                        onClearRuntimeCache()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OverlayDialog(
            show = showRollbackConfirm,
            title = "回滚出厂校准？",
            summary = "将卸载 /mnt/vendor/persist/fingerprint 的 overlayfs 挂载、移除启用规则并重启 mfp-daemon，立即恢复物理 persist 分区出厂数据。",
            onDismissRequest = { showRollbackConfirm = false }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = { showRollbackConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "回滚",
                    onClick = {
                        showRollbackConfirm = false
                        onRollbackToFactory()
                    },
                    colors = hyperDestructiveTextButtonColors(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: FpCalibrationProfileView,
    enabled: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildList {
                    add(if (profile.hasCaliData) "已保存校准 (${profile.caliSizeBytes / 1024} KB)" else "待校准")
                    if (profile.updatedAtMs > 0L) {
                        add(FP_TIME_FMT.format(Instant.ofEpochMilli(profile.updatedAtMs)))
                    }
                }.joinToString(" · ")
                Text(
                    text = metaText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            if (profile.isActive) {
                HyperStatusBadge(
                    text = "当前激活",
                    containerColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MiuixTheme.colorScheme.primary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                text = if (profile.isActive) "重新挂载" else "激活此快照",
                onClick = onActivate,
                enabled = enabled,
                colors = if (profile.isActive) {
                    ButtonDefaults.textButtonColors()
                } else {
                    ButtonDefaults.textButtonColorsPrimary()
                },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "删除",
                onClick = onDelete,
                enabled = enabled,
                colors = hyperDestructiveTextButtonColors(),
                modifier = Modifier.weight(0.55f)
            )
        }
    }
}
