/*
 * Layout hierarchy and scroll-linked animation curves replicated from HyperCeiler
 * (https://github.com/ReChronoRain/HyperCeiler):
 *   - about_settings.xml (fixed Hero behind scrolling cards)
 *   - AboutAnimationController.java (continuous scroll-linked scale & alpha)
 *   - prefs_about_use.xml typography/grouping
 * Credits and acknowledgements list belong solely to HyperEnhanced dependencies.
 */
package com.hyper.enhanced.ui.shell.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.design.DesignResources
import com.hyper.enhanced.design.HyperAuroraBackground
import com.hyper.enhanced.design.HyperAuroraMonetColors
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperDynamicLogo
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import com.hyper.enhanced.design.rememberHyperAuroraState
import com.hyper.enhanced.ui.shell.model.isPublicStableChannel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class AboutCreditItem(
    val title: String,
    val summary: String,
    val url: String
)

private val INTEGRATED_MODULES_FIRST_PARTY = listOf(
    AboutCreditItem(
        title = "HyperPasskey",
        summary = "Howard20181 | GPL-3.0",
        url = "https://github.com/Howard20181/HyperPasskey"
    ),
    AboutCreditItem(
        title = "HyperCeiler",
        summary = "ReChronoRain | BgEffect、About、网络助手、媒体音量阶数、营业厅去广告与离线配置禁用 · AGPL-3.0",
        url = "https://github.com/ReChronoRain/HyperCeiler"
    ),
    AboutCreditItem(
        title = "SuperLyric",
        summary = "HChenX | 仅系统歌词服务 · GPL-3.0",
        url = "https://github.com/HChenX/SuperLyric"
    ),
    AboutCreditItem(
        title = "Hyper Helper",
        summary = "HowieHChen | Google 设置、桌面预测性返回与系统界面图标调整/美化 · GPL-3.0-or-later",
        url = "https://github.com/HowieHChen/XiaomiHelper"
    )
)

private val INTEGRATED_MODULES = listOf(
    AboutCreditItem(
        title = "HyperPasskey",
        summary = "Howard20181 | GPL-3.0",
        url = "https://github.com/Howard20181/HyperPasskey"
    ),
    AboutCreditItem(
        title = "HyperCeiler",
        summary = "ReChronoRain | BgEffect、About、网络助手、媒体音量阶数、营业厅去广告与离线配置禁用 · AGPL-3.0",
        url = "https://github.com/ReChronoRain/HyperCeiler"
    ),
    AboutCreditItem(
        title = "SuperLyric",
        summary = "HChenX | GPL-3.0",
        url = "https://github.com/HChenX/SuperLyric"
    ),
    AboutCreditItem(
        title = "Hyper Helper",
        summary = "HowieHChen | Google 设置、桌面预测性返回与系统界面图标调整/美化 · GPL-3.0-or-later",
        url = "https://github.com/HowieHChen/XiaomiHelper"
    ),
    AboutCreditItem(
        title = "FanqieHook",
        summary = "afwfv | 番茄小说去广告 · MIT",
        url = "https://github.com/afwfv/FanqieHook"
    ),
    AboutCreditItem(
        title = "Coolapk Purifier",
        summary = "yylsping | 酷安去广告与底栏精简 · MIT",
        url = "https://github.com/yylsping/coolapk-purifier"
    )
)

private val OPEN_SOURCE_REFERENCES = listOf(
    AboutCreditItem(
        title = "SuperLyricApi",
        summary = "HChenX | LGPL-2.1",
        url = "https://github.com/HChenX/SuperLyricApi"
    ),
    AboutCreditItem(
        title = "HookTool & DexkitCache",
        summary = "HChenX | Xposed & DexKit 工具库",
        url = "https://github.com/HChenX/HookTool"
    ),
    AboutCreditItem(
        title = "lyrics-core",
        summary = "MochaRealm | Apache-2.0",
        url = "https://github.com/mocharealm/accompanist"
    ),
    AboutCreditItem(
        title = "OkHttp & Gson",
        summary = "Square & Google | Apache-2.0",
        url = "https://github.com/square/okhttp"
    ),
    AboutCreditItem(
        title = "MIUIX",
        summary = "compose-miuix-ui | Apache-2.0",
        url = "https://github.com/compose-miuix-ui/miuix"
    ),
    AboutCreditItem(
        title = "Hybrid Mount",
        summary = "Hybrid-Mount | DynamicLogo 几何与动效 · Apache-2.0",
        url = "https://github.com/Hybrid-Mount/meta-hybrid_mount"
    ),
    AboutCreditItem(
        title = "libxposed",
        summary = "libxposed | Apache-2.0",
        url = "https://github.com/libxposed/api"
    ),
    AboutCreditItem(
        title = "libsu",
        summary = "topjohnwu | Apache-2.0",
        url = "https://github.com/topjohnwu/libsu"
    ),
    AboutCreditItem(
        title = "DexKit",
        summary = "LuckyPray | LGPL-3.0",
        url = "https://github.com/LuckyPray/DexKit"
    ),
    AboutCreditItem(
        title = "ShadowHook",
        summary = "ByteDance | Android Inline Hook · MIT",
        url = "https://github.com/bytedance/android-inline-hook"
    ),
    AboutCreditItem(
        title = "Kotlin & kotlinx",
        summary = "JetBrains | Apache-2.0",
        url = "https://github.com/JetBrains/kotlinx.coroutines"
    ),
    AboutCreditItem(
        title = "Jetpack Compose & AndroidX",
        summary = "Google Inc., androidx | Apache-2.0",
        url = "https://developer.android.com/jetpack/compose"
    ),
    AboutCreditItem(
        title = "Josefin Sans",
        summary = "Santiago Orozco | SIL OFL-1.1",
        url = "https://github.com/googlefonts/josefinsans"
    ),
    AboutCreditItem(
        title = "iCloud 中国节假日日历源",
        summary = "Apple Inc. | Public ICS Feed",
        url = "https://calendars.icloud.com/holidays/cn_zh.ics"
    )
)

@Composable
fun AboutScreen(
    buildInfo: AppBuildInfo,
    enableMonet: Boolean,
    dynamicLogoShowTrack: Boolean,
    dynamicLogoOpacityPercent: Int,
    isActiveTabProvider: () -> Boolean,
    bottomNavPadding: Dp,
    onOpenUrl: (String) -> Unit,
    onOpenOnboarding: () -> Unit = {},
    developerOptionsUnlocked: Boolean = false,
    onUnlockDeveloperOptions: () -> Unit = {},
    onShowFeedback: (String, Boolean) -> Unit = { _, _ -> }
) {
    val haptics = rememberHyperHaptics()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val baseBg = MiuixTheme.colorScheme.background
    val isDark = baseBg.luminance() < 0.5f
    val auroraState = rememberHyperAuroraState()
    val rootOrigin = remember { mutableStateOf(Offset.Zero) }
    val monetPrimary = MiuixTheme.colorScheme.primary
    val monetSecondary = MiuixTheme.colorScheme.secondary
    val monetTertiary = MiuixTheme.colorScheme.primaryVariant
    val auroraMonetColors = remember(enableMonet, monetPrimary, monetSecondary, monetTertiary) {
        if (enableMonet) {
            HyperAuroraMonetColors(
                primary = monetPrimary,
                secondary = monetSecondary,
                tertiary = monetTertiary
            )
        } else {
            null
        }
    }

    val appVersion = buildInfo.versionName.ifBlank { "1.1.0-RC1" }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapMs by remember { mutableLongStateOf(0L) }
    val versionInteractionSource = remember { MutableInteractionSource() }

    // HyperCeiler metallic neutral title gradient (no loud blue-purple-pink clash)
    val titleGradient = remember(isDark) {
        if (isDark) {
            listOf(Color(0xFFF2F4F8), Color(0xFFB8C0CE))
        } else {
            listOf(Color(0xFF2B2F36), Color(0xFF5A606B))
        }
    }
    // Matches HyperCeiler app_version_text_color (#99FFFFFF / #99000000)
    val heroSubtitleColor = if (isDark) Color(0x99FFFFFF) else Color(0x99000000)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
            .onGloballyPositioned { coords ->
                rootOrigin.value = coords.positionInRoot()
            }
    ) {
        // Golden-ratio (61.8%) Hero stage for commanding emblem & engraved flourish presentation
        val heroAreaHeight = (maxHeight * 0.618f).coerceIn(480.dp, 580.dp)
        val actionBarPaddingPx = with(density) { heroAreaHeight.toPx() }.coerceAtLeast(1f)
        val logoPaddingPx = actionBarPaddingPx * 0.48f
        val logoFadeRangePx = with(density) { 84.dp.toPx() }.coerceAtLeast(1f)

        val shouldAnimateAurora by remember(isActiveTabProvider, actionBarPaddingPx) {
            derivedStateOf {
                isActiveTabProvider() && scrollState.value < actionBarPaddingPx * 0.98f
            }
        }

        // Layer 0: Fullscreen HyperCeiler BgEffect dynamic shader (fades smoothly 1 -> 0 over hero scroll)
        HyperAuroraBackground(
            baseBackground = baseBg,
            animate = shouldAnimateAurora,
            heroHeightDp = heroAreaHeight,
            monetColors = auroraMonetColors,
            state = auroraState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = (scrollState.value / actionBarPaddingPx).coerceIn(0f, 1f)
                    alpha = 1f - progress
                }
        )

        // Layer 1: Fixed hovering Hero behind scrolling cards (AboutAnimationController formula)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroAreaHeight)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        val sy = scrollState.value.toFloat()
                        if (sy >= logoPaddingPx) {
                            val min2 = ((sy - logoPaddingPx) / logoFadeRangePx).coerceIn(0f, 1f)
                            val scale = 1f - 0.1f * min2
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - min2
                        } else {
                            scaleX = 1f
                            scaleY = 1f
                            alpha = 1f
                        }
                    }
                ) {
                    HyperDynamicLogo(
                        auroraState = auroraState,
                        rootOriginProvider = { rootOrigin.value },
                        showTrack = dynamicLogoShowTrack,
                        opacityPercent = dynamicLogoOpacityPercent,
                        animate = shouldAnimateAurora,
                        size = 168.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    AboutEditorialTitle(titleGradient = titleGradient)
                }

                Spacer(modifier = Modifier.height(14.dp))

                val versionBadgeText = when (buildInfo.buildChannel) {
                    "private" -> "v$appVersion | Private"
                    "debug" -> "v$appVersion | Debug"
                    "preview" -> "v$appVersion | UI Preview"
                    else -> if (
                        appVersion.contains("RC", ignoreCase = true) ||
                        appVersion.contains("beta", ignoreCase = true)
                    ) {
                        "v$appVersion"
                    } else {
                        "v$appVersion | Release"
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .graphicsLayer {
                            val sy = scrollState.value.toFloat()
                            val min = (sy / actionBarPaddingPx).coerceIn(0f, 1f)
                            val scale = 1f - 0.1f * min
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - (actionBarPaddingPx / logoPaddingPx) * min).coerceIn(0f, 1f)
                        }
                        .springPressClickable(scaleDown = 0.96f) {
                            val now = System.currentTimeMillis()
                            if (now - lastVersionTapMs > 2_500L) {
                                versionTapCount = 1
                            } else {
                                versionTapCount += 1
                            }
                            lastVersionTapMs = now
                            val needUnlock = isPublicStableChannel(buildInfo) && !developerOptionsUnlocked
                            if (!needUnlock) {
                                if (versionTapCount >= 3) {
                                    haptics.tap()
                                    onShowFeedback("开发者选项已处于开启状态，请前往「设置」查看", false)
                                    versionTapCount = 0
                                }
                            } else if (versionTapCount >= 7) {
                                haptics.confirm()
                                versionTapCount = 0
                                onUnlockDeveloperOptions()
                                onShowFeedback("已解锁开发者选项，请前往「设置」查看", false)
                            } else if (versionTapCount >= 3) {
                                haptics.tick()
                                onShowFeedback("再轻点 ${7 - versionTapCount} 次解锁开发者选项", false)
                            }
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = versionBadgeText,
                        style = MiuixTheme.textStyles.body2,
                        color = heroSubtitleColor
                    )
                }
            }
        }

        val sectionLabelColor = if (isDark) Color.White.copy(alpha = 0.68f) else MiuixTheme.colorScheme.onSurfaceVariantSummary
        val compactSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

        // Layer 2: Continuous pixel-accurate scrolling cards gliding cleanly over the fixed Hero
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = bottomNavPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(heroAreaHeight))

            SmallTitle(
                text = "整合模块",
                textColor = sectionLabelColor,
                insideMargin = compactSmallTitleMargin
            )
            AboutGlassCard(
                items = if (buildInfo.isFirstPartyOnly) INTEGRATED_MODULES_FIRST_PARTY else INTEGRATED_MODULES,
                onClick = { item ->
                    haptics.tap()
                    onOpenUrl(item.url)
                }
            )

            SmallTitle(
                text = "引用",
                textColor = sectionLabelColor,
                insideMargin = compactSmallTitleMargin
            )
            AboutGlassCard(
                items = OPEN_SOURCE_REFERENCES,
                onClick = { item ->
                    haptics.tap()
                    onOpenUrl(item.url)
                }
            )

            SmallTitle(
                text = "其他",
                textColor = sectionLabelColor,
                insideMargin = compactSmallTitleMargin
            )
            HyperCard(
                modifier = Modifier.padding(horizontal = 12.dp),
                style = HyperCardSurfaceStyle.Frosted
            ) {
                ArrowPreference(
                    title = "新手引导",
                    summary = "查看环境配置、Hero 双热区与快捷入口说明",
                    onClick = {
                        haptics.tap()
                        onOpenOnboarding()
                    }
                )
                ArrowPreference(
                    title = LegalDocumentType.USER_AGREEMENT.title,
                    summary = LegalDocumentType.USER_AGREEMENT.subtitle,
                    onClick = {
                        haptics.tap()
                        activeLegalDoc = LegalDocumentType.USER_AGREEMENT
                    }
                )
                ArrowPreference(
                    title = LegalDocumentType.PRIVACY_POLICY.title,
                    summary = LegalDocumentType.PRIVACY_POLICY.subtitle,
                    onClick = {
                        haptics.tap()
                        activeLegalDoc = LegalDocumentType.PRIVACY_POLICY
                    }
                )
                ArrowPreference(
                    title = "开源协议",
                    summary = "本项目基于 GPL-3.0 / AGPL-3.0 协议开源",
                    onClick = {
                        haptics.tap()
                        showLicenseDialog = true
                    }
                )
            }

            Text(
                text = "感谢所有开源项目的维护者与贡献者",
                style = MiuixTheme.textStyles.footnote2,
                color = if (isDark) Color.White.copy(alpha = 0.50f) else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp)
            )
        }

        // Layer 3: Continuously fading header backdrop & centered "关于" title (zero hard cut)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val sy = scrollState.value.toFloat()
                    alpha = ((sy - logoPaddingPx * 0.85f) / (logoFadeRangePx * 1.1f)).coerceIn(0f, 1f)
                }
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to baseBg.copy(alpha = 0.96f),
                            0.78f to baseBg.copy(alpha = 0.88f),
                            1.0f to Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .height(60.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(50.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "关于",
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val sy = scrollState.value.toFloat()
                        alpha = ((sy - logoPaddingPx) / logoFadeRangePx).coerceIn(0f, 1f)
                    }
            )
        }

        LegalDocumentDialog(
            docType = activeLegalDoc,
            isFirstPartyOnly = buildInfo.isFirstPartyOnly,
            onDismiss = { activeLegalDoc = null }
        )

        OverlayDialog(
            show = showLicenseDialog,
            title = "开源协议与版权声明",
            summary = "HyperEnhanced v$appVersion · GPL-3.0-or-later / AGPL-3.0",
            onDismissRequest = { showLicenseDialog = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "本项目主仓库以 GPL-3.0-or-later 协议开源。依 GPL-3.0 第 13 条，与 AGPL-3.0 组件的合并作品在对外再分发（无论是否收费）时，均须随包提供对应完整源代码并保留原作者版权与修改声明。\n\n无担保声明（GPL-3.0 第 15/16 条）：本软件按「现状（NO WARRANTY）」提供，作者与贡献者不承担任何明示或默示担保及赔偿责任。如认为存在归属或版权疑问，请通过仓库 SECURITY.md 或 GitHub Issues 联系核查处理。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append("• HyperCard / HyperEqualWidthCardRow / HyperSwitchPreference：HyperEnhanced 纯 Compose 原创自研组件（GPL-3.0-or-later）。\n")
                            append("• HE-systemless-API（伴生独立子工程，不打入主 APK）：HyperEnhanced 独立自研 KernelSU 挂载与双运行时 Zygisk 后端（独立 GPL-3.0-or-later，零 AGPL 遗产）。\n")
                            append("• HyperPasskey（:features:passkey）：移植自 Howard20181/HyperPasskey（v1.6.0-beta1），版权归 Howard20181 所有，GPL-3.0。\n")
                            if (buildInfo.isFirstPartyOnly) {
                                append("• SuperLyric（:features:superlyric:system-plugin）：移植自 HChenX/SuperLyric（v4.2）系统服务部分，版权归 HChenX 所有，GPL-3.0（公开版不含音乐播放器 Hook）。\n")
                            } else {
                                append("• SuperLyric（:features:superlyric）：移植自 HChenX/SuperLyric（v4.2），版权归 HChenX 所有，GPL-3.0。\n")
                            }
                            append("• SuperLyricApi（com.github.HChenX:SuperLyricApi）：版权归 HChenX 所有，LGPL-2.1。\n")
                            append("• HyperCeiler（BgEffect 动态着色器、关于页结构、网络助手离线配置恢复、小米营业厅去广告、IntentResolver 规则点参考）：移植/参考自 ReChronoRain/HyperCeiler，AGPL-3.0（依 GPL-3.0 第 13 条兼容）。\n")
                            append("• Hyper Helper（Google 设置入口、桌面预测性返回原生修复、状态栏图标调整、双排信号/自定义 Wi-Fi 图标及内置 SVG）：移植自 HowieHChen/XiaomiHelper，GPL-3.0-or-later。\n")
                            if (!buildInfo.isFirstPartyOnly) {
                                append("• FanqieHook（:features:fanqie）：移植自 afwfv/FanqieHook（v0.9.3），MIT。\n")
                                append("• Coolapk Purifier（:features:coolapk）：移植自 yylsping/coolapk-purifier（v2.11.0），MIT。\n")
                                append("• Bilibili 广告净化（:features:bilibili）：HyperEnhanced 原创自研（GPL-3.0-or-later）。\n")
                            }
                            append("• MCP Kotlin SDK（io.modelcontextprotocol:kotlin-sdk-server）：MIT。\n")
                            append("• Ktor CIO（io.ktor:ktor-server-*）：Apache-2.0。\n")
                            append("• HookTool（com.github.HChenX:HookTool）：版权归 HChenX 所有，用于 SuperLyric Hook 支撑。\n")
                            append("• DexKit（org.luckypray:dexkit）：LGPL-3.0。\n")
                            append("• Josefin Sans（Santiago Orozco）：SIL OFL-1.1。\n")
                            append("• Hybrid Mount（DynamicLogo 同心圆弧几何与动效）：Apache-2.0。\n")
                            append("• MIUIX、libxposed、libsu、ShadowHook（MIT）、lyrics-core、OkHttp、Gson、Kotlin/kotlinx 与 Jetpack Compose / AndroidX：详见仓库 THIRD_PARTY_NOTICES.md。")
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                TextButton(
                    text = "我知道了",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showLicenseDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}

@Composable
private fun AboutEditorialTitle(
    titleGradient: List<Color>,
    modifier: Modifier = Modifier
) {
    val eyebrowGradient = remember(titleGradient) {
        titleGradient.map { it.copy(alpha = 0.88f) }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "HYPER",
            style = TextStyle(
                fontFamily = DesignResources.HyperEyebrowFont,
                fontSize = 24.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 12.5.sp,
                brush = Brush.verticalGradient(colors = eyebrowGradient)
            ),
            modifier = Modifier
                .padding(start = 12.5.dp)
                .offset(y = 2.dp)
        )
        Image(
            painter = painterResource(id = DesignResources.DrawableAboutEnhancedFlourish),
            contentDescription = "Enhanced",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 356.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(colors = titleGradient),
                        blendMode = BlendMode.SrcIn
                    )
                }
        )
    }
}

@Composable
private fun AboutGlassCard(
    items: List<AboutCreditItem>,
    onClick: (AboutCreditItem) -> Unit
) {
    HyperCard(
        modifier = Modifier.padding(horizontal = 12.dp),
        style = HyperCardSurfaceStyle.Frosted
    ) {
        Column {
            items.forEach { item ->
                ArrowPreference(
                    title = item.title,
                    summary = item.summary,
                    onClick = { onClick(item) }
                )
            }
        }
    }
}
