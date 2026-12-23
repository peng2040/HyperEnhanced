package com.hyper.enhanced.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.R
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.icons.LineArtIcons
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class OpenSourceCredit(
    val name: String,
    val meta: String,
    val url: String
)

private val INTEGRATED_MODULES = listOf(
    OpenSourceCredit(
        name = "HyperPasskey",
        meta = "Howard20181 · GPL-3.0 · 修复澎湃系统通行密钥与凭据管理（v1.6.0-beta1）",
        url = "https://github.com/Howard20181/HyperPasskey"
    )
)

private val OPEN_SOURCE_DEPENDENCIES = listOf(
    OpenSourceCredit(
        name = "MIUIX",
        meta = "compose-miuix-ui · Apache-2.0 · HyperOS 风格 Jetpack Compose UI 组件库",
        url = "https://github.com/compose-miuix-ui/miuix"
    ),
    OpenSourceCredit(
        name = "libxposed (API / Service)",
        meta = "libxposed · Apache-2.0 · 现代 Xposed 模块接口规范（API 102）",
        url = "https://github.com/libxposed/api"
    ),
    OpenSourceCredit(
        name = "libsu",
        meta = "topjohnwu · Apache-2.0 · Root Shell 与挂载命名空间管理库",
        url = "https://github.com/topjohnwu/libsu"
    ),
    OpenSourceCredit(
        name = "DexKit",
        meta = "LuckyPray · LGPL-3.0 · 高性能运行时 DEX 特征检索与持久化缓存",
        url = "https://github.com/LuckyPray/DexKit"
    ),
    OpenSourceCredit(
        name = "Kotlin & kotlinx",
        meta = "JetBrains · Apache-2.0 · 协程与序列化基础库",
        url = "https://github.com/JetBrains/kotlinx.coroutines"
    ),
    OpenSourceCredit(
        name = "Jetpack Compose & AndroidX",
        meta = "Google · Apache-2.0 · 声明式 UI、Lifecycle 与 Activity 基础组件",
        url = "https://developer.android.com/jetpack/compose"
    ),
    OpenSourceCredit(
        name = "iCloud 中国节假日日历源",
        meta = "Apple Inc. · 公共 .ics 订阅源（法定节假日与调休预设在线源）",
        url = "https://calendars.icloud.com/holidays/cn_zh.ics"
    )
)

private val DESIGN_ACKNOWLEDGEMENTS = listOf(
    OpenSourceCredit(
        name = "HyperCeiler",
        meta = "ReChronoRain · AGPL-3.0 · 分组信息架构与关于页致谢样式参考",
        url = "https://github.com/ReChronoRain/HyperCeiler"
    ),
    OpenSourceCredit(
        name = "SuperLyric",
        meta = "HChenX · AGPL-3.0 · 关于页居中 Hero 与沉浸流光渐变视觉参考",
        url = "https://github.com/HChenX/SuperLyric"
    ),
    OpenSourceCredit(
        name = "LSPosed Framework",
        meta = "LSPosed Team · GPL-3.0 · Hook 运行框架与 Hero 状态卡设计参考",
        url = "https://github.com/LSPosed/LSPosed"
    ),
    OpenSourceCredit(
        name = "KernelSU",
        meta = "tiann · GPL-3.0 · 内核级 Root 授权与管理框架",
        url = "https://github.com/tiann/KernelSU"
    )
)

@Composable
fun AboutScreen(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    isActiveTab: Boolean,
    bottomNavPadding: androidx.compose.ui.unit.Dp,
    onRefreshEnv: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHyperHaptics()
    val listState = rememberLazyListState()
    val baseBg = MiuixTheme.colorScheme.background
    val isDark = baseBg.luminance() < 0.5f

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.1.0-beta.1" }
    }

    var showLicenseDialog by remember { mutableStateOf(false) }

    // Smoothly fade in compact header when scrolling past the aurora Hero
    val showCompactHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280
        }
    }
    val headerBg by animateColorAsState(
        targetValue = if (showCompactHeader) baseBg.copy(alpha = 0.88f) else Color.Transparent,
        animationSpec = tween(220),
        label = "aboutHeaderBg"
    )
    val headerTitleAlpha by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else ((listState.firstVisibleItemScrollOffset - 180) / 140f).coerceIn(0f, 1f)
        }
    }

    val titleGradient = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF7FA8FF),
                Color(0xFF9C8CFF),
                Color(0xFFD596F2)
            )
        } else {
            listOf(
                Color(0xFF2858C8),
                Color(0xFF5D46C8),
                Color(0xFFA044B8)
            )
        }
    }
    val heroSubtitleColor = if (isDark) Color(0xFFB7C0DA) else Color(0xFF475470)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomNavPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Immersive dynamic HyperOS 4 aurora Hero (extends edge-to-edge behind transparent status bar)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    HyperAuroraBackground(
                        baseBackground = baseBg,
                        animate = isActiveTab,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0xFFCBEED7)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "HyperEnhanced 图标",
                                modifier = Modifier.size(114.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = "HyperEnhanced",
                            style = TextStyle(
                                brush = Brush.linearGradient(colors = titleGradient),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "v$appVersion  |  Beta",
                            style = MiuixTheme.textStyles.body2,
                            color = heroSubtitleColor
                        )
                    }
                }
            }

            // Integrated community modules
            item {
                SmallTitle(
                    text = "整合模块",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                CreditCardGroup(
                    credits = INTEGRATED_MODULES,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = { item ->
                        haptics.tap()
                        openExternalUrl(context, item.url)
                    }
                )
            }

            // Open source dependencies & references
            item {
                SmallTitle(
                    text = "开源依赖与引用",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                CreditCardGroup(
                    credits = OPEN_SOURCE_DEPENDENCIES,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = { item ->
                        haptics.tap()
                        openExternalUrl(context, item.url)
                    }
                )
            }

            // Design references & ecosystem acknowledgements
            item {
                SmallTitle(
                    text = "设计参考与致谢",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                CreditCardGroup(
                    credits = DESIGN_ACKNOWLEDGEMENTS,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = { item ->
                        haptics.tap()
                        openExternalUrl(context, item.url)
                    }
                )
            }

            // Device & runtime status
            item {
                SmallTitle(
                    text = "设备与运行环境",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AboutStatusRow(
                            icon = LineArtIcons.DeviceInfo,
                            title = "设备型号",
                            subtitle = "${Build.MANUFACTURER} ${Build.MODEL}"
                        )
                        AboutStatusRow(
                            icon = LineArtIcons.SettingsSliders,
                            title = "系统版本",
                            subtitle = if (env != null) {
                                "${env.hyperOsVersion} · Android ${env.androidVersion} (API ${env.sdkInt})"
                            } else {
                                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                            }
                        )
                        AboutStatusRow(
                            icon = LineArtIcons.ShieldRoot,
                            title = "KernelSU Root",
                            subtitle = when (env?.kernelSuRootGranted) {
                                true -> "已授权（配置热同步、宿主重启与云端课表写入就绪）"
                                false -> "未授权（当前为基础模式）"
                                null -> "检测中..."
                            }
                        )
                        AboutStatusRow(
                            icon = LineArtIcons.XiaoAiSparkle,
                            title = "LSPosed 框架",
                            subtitle = when {
                                env?.lsposedActive == true -> lsposedFramework.ifBlank { "已激活 (API 102)" }
                                env != null -> "未激活（请在 LSPosed 勾选 7 项推荐作用域）"
                                else -> "检测中..."
                            }
                        )
                    }
                }
            }

            // Other / License
            item {
                SmallTitle(
                    text = "其他",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column {
                        AboutLinkRow(
                            title = "开源协议",
                            subtitle = "本项目整合 GPL-3.0 组件，整体遵循 GPL-3.0 协议",
                            onClick = {
                                haptics.tap()
                                showLicenseDialog = true
                            }
                        )
                        AboutLinkRow(
                            title = "重新检测运行环境",
                            subtitle = "刷新 Root、LSPosed 与各宿主版本信息",
                            onClick = {
                                haptics.tap()
                                onRefreshEnv()
                            }
                        )
                    }
                }
            }

            item {
                Text(
                    text = "感谢开源社区每一位维护者与贡献者",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp)
                )
            }
        }

        // Scroll-activated compact top bar (keeps aurora completely unobstructed at top)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .statusBarsPadding()
                .height(48.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "关于",
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier
                    .align(Alignment.Center)
                    .alpha(headerTitleAlpha)
            )
            IconButton(
                onClick = {
                    haptics.tap()
                    onRefreshEnv()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = LineArtIcons.Refresh,
                    contentDescription = "重新检测环境",
                    tint = if (showCompactHeader || !isDark) {
                        MiuixTheme.colorScheme.onBackground
                    } else {
                        Color.White.copy(alpha = 0.9f)
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        OverlayDialog(
            show = showLicenseDialog,
            title = "开源协议与版权声明",
            summary = "HyperEnhanced v$appVersion · GNU GPL v3.0",
            onDismissRequest = { showLicenseDialog = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "本应用整合了以下 GPL-3.0 / LGPL-3.0 / Apache-2.0 开源组件，若对外分发需随安装包提供对应源代码并保留全部版权与修改声明。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Text(
                    text = "• HyperPasskey（:feature-passkey）移植自 Howard20181/HyperPasskey（v1.6.0-beta1），版权归原作者 Howard20181 所有，基于 GPL-3.0 协议修改并整合。\n" +
                        "• DexKit（org.luckypray:dexkit）基于 LGPL-3.0 协议。\n" +
                        "• MIUIX、libxposed、libsu、Kotlin/kotlinx 与 Jetpack Compose / AndroidX 均基于 Apache-2.0 协议。\n" +
                        "• 关于页视觉与信息分组致谢 HyperCeiler（AGPL-3.0）、SuperLyric（AGPL-3.0）与 LSPosed（GPL-3.0），本项目仅作界面与交互风格参考，未复制其源码。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    text = "我知道了",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showLicenseDialog = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CreditCardGroup(
    credits: List<OpenSourceCredit>,
    modifier: Modifier = Modifier,
    onClick: (OpenSourceCredit) -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            credits.forEach { credit ->
                AboutLinkRow(
                    title = credit.name,
                    subtitle = credit.meta,
                    onClick = { onClick(credit) }
                )
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = LineArtIcons.ChevronRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.65f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun AboutStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
