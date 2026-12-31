package com.hyper.enhanced.ui.shell.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.ui.shell.model.isDeveloperOptionsVisible
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Key
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsTab(
    prefs: ModulePreferences,
    env: HostEnvironmentSnapshot?,
    buildInfo: AppBuildInfo,
    bottomNavPadding: Dp,
    systemlessBackend: SystemlessBackendView = SystemlessBackendView(),
    listState: LazyListState = rememberLazyListState(),
    onOpenThemeSettings: () -> Unit,
    onOpenSystemlessBackend: () -> Unit = {},
    onOpenDeveloperOptions: () -> Unit = {},
    onOpenDebugDrawer: () -> Unit = {},
    onGrantPermissionsRoot: () -> Unit
) {
    val scrollBehavior = MiuixScrollBehavior()
    var showGrantConfirm by remember { mutableStateOf(false) }
    val showDeveloperSection = remember(buildInfo, prefs.developerOptionsUnlocked) {
        isDeveloperOptionsVisible(buildInfo, prefs)
    }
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

                item { HyperSmallTitle(text = "底层模块") }

                item {
                    val activeMountCount = systemlessBackend.mountEntries.count { it.active }
                    val backendSummary = buildList {
                        add(if (systemlessBackend.moduleInstalled) "HE-systemless-API ${systemlessBackend.moduleVersion}" else "HE-systemless-API")
                        when (systemlessBackend.zygisk.state) {
                            ZygiskStatusModel.ACTIVE -> add("Zygisk 已激活")
                            ZygiskStatusModel.VERSION_MISMATCH -> add("Zygisk 版本不匹配")
                            ZygiskStatusModel.ERROR -> add("Zygisk 异常")
                            ZygiskStatusModel.NOT_INSTALLED -> if (!systemlessBackend.moduleInstalled) add("未检测到模块") else add("Zygisk 待激活")
                        }
                        if (activeMountCount > 0) add("${activeMountCount} 项挂载")
                    }.joinToString(" · ")
                    HyperCeilerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        ArrowPreference(
                            title = "后端模块管理",
                            summary = backendSummary,
                            onClick = onOpenSystemlessBackend
                        )
                    }
                }

                if (showDeveloperSection) {
                    item { HyperSmallTitle(text = "开发者") }
                    item {
                        val devSummary = buildList {
                            add("统一日志与诊断矩阵")
                            if (prefs.showDebugFloatingButton) add("悬浮按钮已开")
                            if (prefs.hostVerboseLogEnabled) add("宿主详细日志")
                        }.joinToString(" · ")
                        HyperCeilerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            ArrowPreference(
                                title = "开发者选项",
                                summary = devSummary,
                                onClick = onOpenDeveloperOptions
                            )
                            ArrowPreference(
                                title = "打开诊断抽屉",
                                summary = "随时拉起完整健康诊断与调试抽屉",
                                onClick = onOpenDebugDrawer
                            )
                        }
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
