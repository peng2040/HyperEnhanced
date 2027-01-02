package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.PifConfigCodec
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperDialogAction
import com.hyper.enhanced.design.HyperDialogRisk
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.HyperTopBarBackButton
import com.hyper.enhanced.design.HyperVerticalActionDialog
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.settings.HyperSlidingTabRow
import com.hyper.enhanced.ui.shell.settings.TopBarSaveIconButton
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PifEditorScreen(
    state: PifStateView,
    onSaveConfig: (targetPath: String, config: PifConfigModel, format: PifFormat) -> Unit,
    onBack: () -> Unit
) {
    val initial = state.config
    val haptics = rememberHyperHaptics()
    val scrollBehavior = MiuixScrollBehavior()

    var lastAppliedInitial by remember { mutableStateOf(initial) }
    val fingerprintState = rememberTextFieldState(initial.fingerprint)
    val manufacturerState = rememberTextFieldState(initial.manufacturer)
    val modelState = rememberTextFieldState(initial.model)
    val securityPatchState = rememberTextFieldState(initial.securityPatch)
    val initialSdkState = rememberTextFieldState(initial.deviceInitialSdkInt)

    LaunchedEffect(initial) {
        val currentMatchesLast =
            fingerprintState.text.toString().trim() == lastAppliedInitial.fingerprint &&
                manufacturerState.text.toString().trim().ifEmpty { "Google" } == lastAppliedInitial.manufacturer &&
                modelState.text.toString().trim() == lastAppliedInitial.model &&
                securityPatchState.text.toString().trim() == lastAppliedInitial.securityPatch &&
                initialSdkState.text.toString().trim() == lastAppliedInitial.deviceInitialSdkInt
        if (currentMatchesLast && initial != lastAppliedInitial) {
            fingerprintState.setTextAndPlaceCursorAtEnd(initial.fingerprint)
            manufacturerState.setTextAndPlaceCursorAtEnd(initial.manufacturer)
            modelState.setTextAndPlaceCursorAtEnd(initial.model)
            securityPatchState.setTextAndPlaceCursorAtEnd(initial.securityPatch)
            initialSdkState.setTextAndPlaceCursorAtEnd(initial.deviceInitialSdkInt)
            lastAppliedInitial = initial
        }
    }

    var spoofBuild by remember(initial) { mutableStateOf(initial.spoofBuild) }
    var spoofProps by remember(initial) { mutableStateOf(initial.spoofProps) }
    var spoofProvider by remember(initial) { mutableStateOf(initial.spoofProvider) }
    var spoofSignature by remember(initial) { mutableStateOf(initial.spoofSignature) }
    var spoofVendingBuild by remember(initial) { mutableStateOf(initial.spoofVendingBuild) }
    var spoofVendingSdk by remember(initial) { mutableStateOf(initial.spoofVendingSdk) }
    var debugEnabled by remember(initial) { mutableStateOf(initial.debug) }

    var selectedPath by remember(state.targetPath) { mutableStateOf(state.targetPath) }
    val selectedFormat = remember(selectedPath) { PifConfigCodec.formatForPath(selectedPath) }
    val pathOptions = PifConfigCodec.ALLOWED_PIF_PATHS
    val selectedPathIndex = pathOptions.indexOf(selectedPath).coerceAtLeast(0)

    var showExitDialog by remember { mutableStateOf(false) }

    val draftModel by remember(
        initial,
        spoofBuild,
        spoofProps,
        spoofProvider,
        spoofSignature,
        spoofVendingBuild,
        spoofVendingSdk,
        debugEnabled
    ) {
        derivedStateOf {
            initial.copy(
                fingerprint = fingerprintState.text.toString().trim(),
                manufacturer = manufacturerState.text.toString().trim().ifEmpty { "Google" },
                model = modelState.text.toString().trim(),
                securityPatch = securityPatchState.text.toString().trim(),
                deviceInitialSdkInt = initialSdkState.text.toString().trim(),
                spoofBuild = spoofBuild,
                spoofProps = spoofProps,
                spoofProvider = spoofProvider,
                spoofSignature = spoofSignature,
                spoofVendingBuild = spoofVendingBuild,
                spoofVendingSdk = spoofVendingSdk,
                debug = debugEnabled
            )
        }
    }
    val hasUnsavedChanges by remember(initial, state.targetPath, selectedPath) {
        derivedStateOf { draftModel != initial || selectedPath != state.targetPath }
    }

    val requestBack: () -> Unit = {
        if (hasUnsavedChanges) {
            showExitDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = hasUnsavedChanges, onBack = requestBack)

    fun saveAndExit() {
        onSaveConfig(selectedPath, draftModel, selectedFormat)
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "编辑 PIF 配置",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    HyperTopBarBackButton(onBack = requestBack)
                },
                actions = {
                    TopBarSaveIconButton(
                        enabled = hasUnsavedChanges && draftModel.fingerprint.isNotBlank() && !state.isBusy,
                        onClick = {
                            haptics.confirm()
                            saveAndExit()
                        }
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { HyperSmallTitle(text = "目标路径与格式") }

            item {
                HyperCard(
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
                        HyperSlidingTabRow(
                            tabs = listOf("pif.prop", "pif.json"),
                            selectedIndex = if (selectedFormat == PifFormat.JSON) 1 else 0,
                            onSelect = { idx ->
                                selectedPath = if (idx == 1) {
                                    if (selectedPath.contains("playintegrityfix")) {
                                        PifConfigCodec.PIF_MODULE_CUSTOM_JSON_PATH
                                    } else {
                                        PifConfigCodec.DEFAULT_PIF_JSON_PATH
                                    }
                                } else {
                                    if (selectedPath.contains("playintegrityfix")) {
                                        PifConfigCodec.PIF_MODULE_CUSTOM_PROP_PATH
                                    } else {
                                        PifConfigCodec.DEFAULT_PIF_PROP_PATH
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        val isModulePath = selectedPath.contains("playintegrityfix")
                        HyperSlidingTabRow(
                            tabs = listOf("/data/adb/", "PIF 模块目录"),
                            selectedIndex = if (isModulePath) 1 else 0,
                            onSelect = { idx ->
                                selectedPath = if (idx == 1) {
                                    if (selectedFormat == PifFormat.JSON) {
                                        PifConfigCodec.PIF_MODULE_CUSTOM_JSON_PATH
                                    } else {
                                        PifConfigCodec.PIF_MODULE_CUSTOM_PROP_PATH
                                    }
                                } else {
                                    if (selectedFormat == PifFormat.JSON) {
                                        PifConfigCodec.DEFAULT_PIF_JSON_PATH
                                    } else {
                                        PifConfigCodec.DEFAULT_PIF_PROP_PATH
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "写入目标：${pathOptions.getOrElse(selectedPathIndex) { selectedPath }}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }

            item { HyperSmallTitle(text = "指纹字段") }

            item {
                HyperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextField(
                            state = fingerprintState,
                            label = "FINGERPRINT",
                            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextField(
                            state = manufacturerState,
                            label = "MANUFACTURER",
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextField(
                            state = modelState,
                            label = "MODEL",
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextField(
                            state = securityPatchState,
                            label = "SECURITY_PATCH",
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextField(
                            state = initialSdkState,
                            label = "DEVICE_INITIAL_SDK_INT",
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item { HyperSmallTitle(text = "伪装开关") }

            item {
                HyperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    HyperSwitchPreference(
                        title = "spoofBuild",
                        summary = "伪装 Build 机型与指纹字段",
                        checked = spoofBuild,
                        onCheckedChange = { spoofBuild = it }
                    )
                    HyperSwitchPreference(
                        title = "spoofProps",
                        summary = "伪装敏感只读系统属性",
                        checked = spoofProps,
                        onCheckedChange = { spoofProps = it }
                    )
                    HyperSwitchPreference(
                        title = "spoofProvider",
                        summary = "伪装 KeyStore Provider（仅无硬件级替代时开启）",
                        checked = spoofProvider,
                        onCheckedChange = { spoofProvider = it }
                    )
                    HyperSwitchPreference(
                        title = "spoofSignature",
                        summary = "伪装 ROM 签名（默认关闭）",
                        checked = spoofSignature,
                        onCheckedChange = { spoofSignature = it }
                    )
                    HyperSwitchPreference(
                        title = "spoofVendingBuild",
                        summary = "向 Play 商店伪装 Build 信息",
                        checked = spoofVendingBuild,
                        onCheckedChange = { spoofVendingBuild = it }
                    )
                    HyperSwitchPreference(
                        title = "spoofVendingSdk",
                        summary = "向 Play 商店伪装 SDK 等级",
                        checked = spoofVendingSdk,
                        onCheckedChange = { spoofVendingSdk = it }
                    )
                    HyperSwitchPreference(
                        title = "DEBUG",
                        summary = "输出调试日志，排查后建议关闭",
                        checked = debugEnabled,
                        onCheckedChange = { debugEnabled = it }
                    )
                }
            }
        }
    }

    HyperVerticalActionDialog(
        show = showExitDialog,
        title = "保存未提交的更改",
        summary = "当前 PIF 配置尚未保存，是否保存后退出？",
        onDismiss = { showExitDialog = false },
        actions = listOf(
            HyperDialogAction(
                text = "保存并退出",
                risk = HyperDialogRisk.Normal,
                enabled = draftModel.fingerprint.isNotBlank(),
                onClick = {
                    showExitDialog = false
                    saveAndExit()
                }
            ),
            HyperDialogAction(
                text = "放弃更改",
                risk = HyperDialogRisk.Warning,
                useRejectHaptic = true,
                onClick = {
                    showExitDialog = false
                    onBack()
                }
            ),
            HyperDialogAction(
                text = "取消",
                onClick = { showExitDialog = false }
            )
        )
    )
}
