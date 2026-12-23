/*
 * Layout hierarchy and scroll-linked animation curves replicated from HyperCeiler
 * (https://github.com/ReChronoRain/HyperCeiler):
 *   - about_settings.xml (fixed Hero behind scrolling cards)
 *   - AboutAnimationController.java (continuous scroll-linked scale & alpha)
 *   - app_device_info_item2.xml & prefs_about_use.xml typography/grouping
 * Credits and acknowledgements list belong solely to HyperEnhanced dependencies.
 */
package com.hyper.enhanced.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private data class AboutCreditItem(
    val title: String,
    val summary: String,
    val url: String
)

private val INTEGRATED_MODULES = listOf(
    AboutCreditItem(
        title = "HyperPasskey",
        summary = "Howard20181 | GPL-3.0",
        url = "https://github.com/Howard20181/HyperPasskey"
    ),
    AboutCreditItem(
        title = "HyperCeiler (BgEffect & About)",
        summary = "ReChronoRain | AGPL-3.0",
        url = "https://github.com/ReChronoRain/HyperCeiler"
    )
)

private val OPEN_SOURCE_REFERENCES = listOf(
    AboutCreditItem(
        title = "MIUIX",
        summary = "compose-miuix-ui | Apache-2.0",
        url = "https://github.com/compose-miuix-ui/miuix"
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
        title = "iCloud 中国节假日日历源",
        summary = "Apple Inc. | Public ICS Feed",
        url = "https://calendars.icloud.com/holidays/cn_zh.ics"
    )
)

@Composable
fun AboutScreen(
    env: EnvironmentStatus?,
    lsposedFramework: String,
    isActiveTab: Boolean,
    bottomNavPadding: Dp,
    onRefreshEnv: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHyperHaptics()
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val baseBg = MiuixTheme.colorScheme.background
    val isDark = baseBg.luminance() < 0.5f

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.1.0-beta.1" }
    }

    var showLicenseDialog by remember { mutableStateOf(false) }

    // Exact HyperCeiler dimens (values/dimens.xml)
    val heroAreaHeight = 389.dp
    val actionBarPaddingPx = with(density) { heroAreaHeight.toPx() }.coerceAtLeast(1f)
    val logoPaddingPx = with(density) { 190.dp.toPx() }.coerceAtLeast(1f)
    val logoFadeRangePx = with(density) { 76.dp.toPx() }.coerceAtLeast(1f)

    // Only flip boolean when aurora actually scrolls completely out of view (zero recomposition while scrolling)
    val shouldAnimateAurora by remember {
        derivedStateOf {
            isActiveTab && scrollState.value < actionBarPaddingPx * 0.98f
        }
    }

    val titleGradient = remember(isDark) {
        if (isDark) {
            listOf(Color(0xFF7FA8FF), Color(0xFF9C8CFF), Color(0xFFD596F2))
        } else {
            listOf(Color(0xFF2858C8), Color(0xFF5D46C8), Color(0xFFA044B8))
        }
    }
    val heroSubtitleColor = if (isDark) Color(0xFFB7C0DA) else Color(0xFF475470)

    val deviceModel = remember { "${Build.MANUFACTURER} ${Build.MODEL}" }
    val androidLabel = if (env != null) "${env.androidVersion} (API ${env.sdkInt})" else "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val osLabel = env?.hyperOsVersion?.takeIf { it.isNotBlank() } ?: "HyperOS"
    val runtimeStatus = when {
        env?.kernelSuRootGranted == true && env.lsposedActive ->
            "KernelSU 已授权 · ${lsposedFramework.ifBlank { "LSPosed API 102" }}"
        env?.kernelSuRootGranted == true ->
            "KernelSU 已授权 · LSPosed 未激活"
        env != null ->
            "基础模式（未获取 Root）"
        else ->
            "检测中..."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        // Layer 0: Fullscreen HyperCeiler BgEffect dynamic shader (continuous alpha 1 -> 0 over 0..389dp)
        HyperAuroraBackground(
            baseBackground = baseBg,
            animate = shouldAnimateAurora,
            heroHeightDp = heroAreaHeight,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = (scrollState.value / actionBarPaddingPx).coerceIn(0f, 1f)
                    alpha = 1f - progress
                }
        )

        // Layer 1: Fixed hovering VersionCard Hero behind scrolling cards (AboutAnimationController formula)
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
                // app_logo block: stays crisp until logoPaddingPx, then scales 1.0 -> 0.9 and fades out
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
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFFCBEED7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "HyperEnhanced 图标",
                            modifier = Modifier.size(129.dp)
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
                }

                Spacer(modifier = Modifier.height(10.dp))

                // version_layout block: fades and scales first as user starts scrolling
                Text(
                    text = "v$appVersion | Beta",
                    style = MiuixTheme.textStyles.body2,
                    color = heroSubtitleColor,
                    modifier = Modifier.graphicsLayer {
                        val sy = scrollState.value.toFloat()
                        val min = (sy / actionBarPaddingPx).coerceIn(0f, 1f)
                        val scale = 1f - 0.1f * min
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - (actionBarPaddingPx / logoPaddingPx) * min).coerceIn(0f, 1f)
                    }
                )
            }
        }

        // Layer 2: Continuous pixel-accurate scrolling content gliding over the fixed Hero
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomNavPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Exact spacer matching HyperCeiler version_card_click_view (389dp)
            Spacer(modifier = Modifier.height(heroAreaHeight))

            // DeviceInfoCard (replicates app_device_info_item2.xml hierarchy)
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = deviceModel,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                    DeviceInfoItem(title = deviceModel, summary = "设备型号")
                    DeviceInfoItem(title = androidLabel, summary = "Android 版本")
                    DeviceInfoItem(title = osLabel, summary = "系统版本")
                    DeviceInfoItem(title = runtimeStatus, summary = "模块运行环境")
                }
            }

            // Integrated modules group (prefs_about_use.xml format)
            SmallTitle(text = "整合模块")
            AboutCreditCard(
                items = INTEGRATED_MODULES,
                onClick = { item ->
                    haptics.tap()
                    openExternalUrl(context, item.url)
                }
            )

            // Open source references group (prefs_about_use.xml format)
            SmallTitle(text = "引用")
            AboutCreditCard(
                items = OPEN_SOURCE_REFERENCES,
                onClick = { item ->
                    haptics.tap()
                    openExternalUrl(context, item.url)
                }
            )

            // Other group (prefs_about.xml bottom section)
            SmallTitle(text = "其他")
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column {
                    AboutPreferenceRow(
                        title = "开源协议",
                        summary = "本项目基于 GPL-3.0 / AGPL-3.0 协议开源",
                        onClick = {
                            haptics.tap()
                            showLicenseDialog = true
                        }
                    )
                    AboutPreferenceRow(
                        title = "重新检测运行环境",
                        summary = "刷新 Root、LSPosed 与各宿主版本信息",
                        onClick = {
                            haptics.tap()
                            onRefreshEnv()
                        }
                    )
                }
            }

            Text(
                text = "感谢所有开源项目的维护者与贡献者",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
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
                    tint = MiuixTheme.colorScheme.onBackground.copy(alpha = if (isDark) 0.92f else 0.86f),
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        OverlayDialog(
            show = showLicenseDialog,
            title = "开源协议与版权声明",
            summary = "HyperEnhanced v$appVersion · GPL-3.0 / AGPL-3.0",
            onDismissRequest = { showLicenseDialog = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "本应用整合了以下开源项目与组件，对外分发时需随包提供对应完整源代码并保留原作者版权与修改声明。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface
                )
                Text(
                    text = "• HyperPasskey（:feature-passkey）：移植自 Howard20181/HyperPasskey（v1.6.0-beta1），版权归原作者 Howard20181 所有，基于 GPL-3.0 协议修改并整合。\n" +
                        "• HyperCeiler（BgEffect 动态着色器、关于页结构与滚动联动曲线）：移植自 ReChronoRain/HyperCeiler，版权归原作者 ReChronoRain 及贡献者所有，基于 AGPL-3.0 协议修改并整合（依 GPL-3.0 第 13 条兼容）。\n" +
                        "• DexKit（org.luckypray:dexkit）：基于 LGPL-3.0 协议。\n" +
                        "• MIUIX、libxposed、libsu、Kotlin/kotlinx 与 Jetpack Compose / AndroidX：均基于 Apache-2.0 协议。",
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
private fun DeviceInfoItem(
    title: String,
    summary: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            color = MiuixTheme.colorScheme.onSurface
        )
        Text(
            text = summary,
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
        )
    }
}

@Composable
private fun AboutCreditCard(
    items: List<AboutCreditItem>,
    onClick: (AboutCreditItem) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEach { item ->
                AboutPreferenceRow(
                    title = item.title,
                    summary = item.summary,
                    onClick = { onClick(item) }
                )
            }
        }
    }
}

@Composable
private fun AboutPreferenceRow(
    title: String,
    summary: String,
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
                text = summary,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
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

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.let { }
}
