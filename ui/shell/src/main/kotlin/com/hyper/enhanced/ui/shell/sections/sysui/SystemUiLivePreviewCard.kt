/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper IconDetailPage / SignalPreviewLayout
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 */
package com.hyper.enhanced.ui.shell.sections.sysui

import android.graphics.Paint
import android.graphics.Picture
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.ui.shell.R
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dual-state real-time status bar preview card modeled after Hyper Helper `IconDetailPage`.
 * Left half simulates mobile data state (status bar); right half simulates Wi-Fi state (control center).
 */
@Composable
internal fun SystemUiLivePreviewCard(
    icons: SystemUiIconsPrefs,
    modifier: Modifier = Modifier,
    showCaption: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val fgColor = if (isDark) Color(0xFFE6FFFFFF) else Color(0xBF000000)

    val stackedPreview = remember(
        icons.stackedSvgStackedStyle,
        icons.stackedSvgStackedCustom,
        icons.stackedAlphaFg,
        icons.stackedAlphaBg,
        icons.stackedAlphaError
    ) {
        SysUiSvgPreviewRenderer.renderStackedSignal(
            style = icons.stackedSvgStackedStyle,
            sim1 = 4,
            sim2 = 3,
            alphaFg = icons.stackedAlphaFg,
            alphaBg = icons.stackedAlphaBg,
            alphaError = icons.stackedAlphaError,
            customSvg = icons.stackedSvgStackedCustom
        )
    }
    val singlePreview = remember(
        icons.stackedSvgSingleStyle,
        icons.stackedSvgSingleCustom,
        icons.stackedAlphaFg,
        icons.stackedAlphaBg,
        icons.stackedAlphaError
    ) {
        SysUiSvgPreviewRenderer.renderSingleSignal(
            style = icons.stackedSvgSingleStyle,
            level = 4,
            alphaFg = icons.stackedAlphaFg,
            alphaBg = icons.stackedAlphaBg,
            alphaError = icons.stackedAlphaError,
            customSvg = icons.stackedSvgSingleCustom
        )
    }
    val customWifiPicture = remember(
        icons.customWifiSvgStyle,
        icons.customWifiSvgCustom,
        icons.customWifiAlphaFg,
        icons.customWifiAlphaBg
    ) {
        SysUiSvgPreviewRenderer.renderWifiSignal(
            style = icons.customWifiSvgStyle,
            alphaFg = icons.customWifiAlphaFg,
            alphaBg = icons.customWifiAlphaBg,
            customSvg = icons.customWifiSvgCustom
        )
    }

    HyperCeilerCard(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left half: Mobile Data (Status Bar)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    NetworkSpeedPreview(icons = icons, fgColor = fgColor)
                    if (icons.stackedMobileEnabled) {
                        CustomSignalIconPreview(
                            preview = stackedPreview,
                            widthDp = icons.stackedSignalWidthDp,
                            scale = icons.stackedScale,
                            paddingStartDp = icons.stackedPaddingStartDp,
                            paddingEndDp = icons.stackedPaddingEndDp,
                            smallNetType = if (icons.stackedSmallTypeShowOnStacked) "5GA" else "",
                            smallTypeSizeDp = icons.stackedSmallTypeSizeDp,
                            fgColor = fgColor
                        )
                        StandaloneTypeIconPreview(
                            visible = !icons.stackedLargeTypeHideDisconnect,
                            netType = "5GA",
                            sizeDp = icons.stackedLargeTypeSizeDp,
                            widthDp = icons.stackedLargeTypeWidthDp,
                            paddingStartDp = icons.stackedLargeTypePaddingStartDp,
                            paddingEndDp = icons.stackedLargeTypePaddingEndDp,
                            vOffsetDp = icons.stackedLargeTypeVOffsetDp,
                            fgColor = fgColor
                        )
                    } else {
                        NativeMobileIconsPreview(
                            icons = icons,
                            dataConnected = true,
                            fgColor = fgColor
                        )
                    }
                    BatteryIconPreview(
                        batteryStyle = icons.batteryStyleBar,
                        fallbackStyle = 2,
                        icons = icons,
                        fgColor = fgColor
                    )
                }

                Spacer(modifier = Modifier.width(18.dp))

                // Right half: Wi-Fi (Control Center)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (icons.stackedMobileEnabled) {
                        CustomSignalIconPreview(
                            preview = singlePreview,
                            widthDp = icons.singleSignalWidthDp,
                            scale = icons.stackedScale,
                            paddingStartDp = icons.stackedPaddingStartDp,
                            paddingEndDp = icons.stackedPaddingEndDp,
                            smallNetType = if (icons.stackedSmallTypeShowOnSingle) "5GA" else "",
                            smallTypeSizeDp = icons.stackedSmallTypeSizeDp,
                            fgColor = fgColor
                        )
                        CustomSignalIconPreview(
                            preview = singlePreview,
                            widthDp = icons.singleSignalWidthDp,
                            scale = icons.stackedScale,
                            paddingStartDp = icons.stackedPaddingStartDp,
                            paddingEndDp = icons.stackedPaddingEndDp,
                            smallNetType = if (icons.stackedSmallTypeShowOnSingle) {
                                if (icons.stackedSmallTypeShowRoaming) "R4G" else "4G"
                            } else "",
                            smallTypeSizeDp = icons.stackedSmallTypeSizeDp,
                            fgColor = fgColor
                        )
                        StandaloneTypeIconPreview(
                            visible = !icons.stackedLargeTypeHideWifi,
                            netType = "5GA",
                            sizeDp = icons.stackedLargeTypeSizeDp,
                            widthDp = icons.stackedLargeTypeWidthDp,
                            paddingStartDp = icons.stackedLargeTypePaddingStartDp,
                            paddingEndDp = icons.stackedLargeTypePaddingEndDp,
                            vOffsetDp = icons.stackedLargeTypeVOffsetDp,
                            fgColor = fgColor
                        )
                    } else {
                        NativeMobileIconsPreview(
                            icons = icons,
                            dataConnected = false,
                            fgColor = fgColor
                        )
                    }
                    if (icons.customWifiEnabled) {
                        CustomWifiSignalIconPreview(
                            picture = customWifiPicture,
                            scale = icons.customWifiScale,
                            widthDp = icons.customWifiWidthDp,
                            paddingStartDp = icons.customWifiPaddingStartDp,
                            paddingEndDp = icons.customWifiPaddingEndDp,
                            fgColor = fgColor
                        )
                    } else {
                        NativeWifiIconPreview(
                            icons = icons,
                            fgColor = fgColor
                        )
                    }
                    BatteryIconPreview(
                        batteryStyle = icons.batteryStyleCc,
                        fallbackStyle = 4,
                        icons = icons,
                        fgColor = fgColor
                    )
                }
            }

            if (showCaption) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "移动数据 · 状态栏",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Text(
                        text = "WLAN · 控制中心",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkSpeedPreview(
    icons: SystemUiIconsPrefs,
    fgColor: Color
) {
    val scale = icons.netSpeedScale.coerceIn(0.5f, 1.5f)
    val separate = icons.netSpeedMode in 1..4
    val defaultWeight = SystemUiIconsPrefs.DEFAULT_NET_SPEED_FONT_WEIGHT
    val topWeight = FontWeight(
        when {
            separate && icons.netSpeedCustomSeparateWeight -> icons.netSpeedSeparateWeight.coerceIn(1, 1000)
            !separate && icons.netSpeedCustomNumberWeight -> icons.netSpeedNumberWeight.coerceIn(1, 1000)
            else -> defaultWeight
        }
    )
    val bottomWeight = FontWeight(
        when {
            separate && icons.netSpeedCustomSeparateWeight -> icons.netSpeedSeparateWeight.coerceIn(1, 1000)
            !separate && icons.netSpeedCustomUnitWeight -> icons.netSpeedUnitWeight.coerceIn(1, 1000)
            else -> defaultWeight
        }
    )
    val unitSuffix = when (icons.netSpeedUnitMode) {
        1 -> "B"
        2 -> "B/s"
        else -> ""
    }
    val topArrow = when (icons.netSpeedMode) {
        2 -> "↑"
        3 -> "▲"
        4 -> "△"
        else -> ""
    }
    val bottomArrow = when (icons.netSpeedMode) {
        2 -> "↓"
        3, 4 -> "▼"
        else -> ""
    }
    val line1 = if (separate) "0.00M$unitSuffix$topArrow" else "6.13"
    val line2 = if (separate) "11.8M$unitSuffix$bottomArrow" else "MB/s"
    val size1 = (7.0f * scale).sp
    val size2 = ((if (separate) 7.0f else 6.2f) * scale).sp

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(end = 2.dp)
    ) {
        Text(
            text = line1,
            fontSize = size1,
            lineHeight = (size1.value + 1f).sp,
            fontWeight = topWeight,
            color = fgColor,
            maxLines = 1
        )
        Text(
            text = line2,
            fontSize = size2,
            lineHeight = (size2.value + 1f).sp,
            fontWeight = bottomWeight,
            color = fgColor,
            maxLines = 1
        )
    }
}

@Composable
private fun NativeMobileIconsPreview(
    icons: SystemUiIconsPrefs,
    dataConnected: Boolean,
    fgColor: Color
) {
    val tint = ColorFilter.tint(fgColor)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!icons.hideSimOne) {
            Box(modifier = Modifier.size(width = 22.dp, height = 20.dp)) {
                Image(
                    painter = painterResource(R.drawable.stat_sys_signal),
                    contentDescription = null,
                    colorFilter = tint,
                    modifier = Modifier.size(20.dp).align(Alignment.CenterEnd)
                )
                if (!icons.hideCellularType) {
                    Text(
                        text = "5G",
                        fontSize = 6.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
                if (dataConnected && !icons.hideCellularActivity) {
                    Image(
                        painter = painterResource(R.drawable.stat_sys_signal_inout_left),
                        contentDescription = null,
                        colorFilter = tint,
                        modifier = Modifier.size(width = 6.dp, height = 16.dp).align(Alignment.BottomStart)
                    )
                }
            }
        }
        if (dataConnected && !icons.hideCellularRoamGlobal && !icons.hideCellularLargeRoam) {
            Image(
                painter = painterResource(R.drawable.stat_sys_data_connected_roam),
                contentDescription = null,
                colorFilter = tint,
                modifier = Modifier.size(width = 16.dp, height = 18.dp)
            )
        }
        if (!icons.hideSimTwo) {
            Box(modifier = Modifier.size(width = 22.dp, height = 20.dp)) {
                Image(
                    painter = painterResource(R.drawable.stat_sys_signal),
                    contentDescription = null,
                    colorFilter = tint,
                    modifier = Modifier.size(20.dp).align(Alignment.CenterEnd)
                )
                if (!icons.hideCellularType && (dataConnected || icons.hideCellularRoamGlobal)) {
                    Text(
                        text = "4G",
                        fontSize = 6.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
                if (!dataConnected && !icons.hideCellularRoamGlobal && !icons.hideCellularSmallRoam) {
                    Image(
                        painter = painterResource(R.drawable.stat_sys_data_connected_roam_small),
                        contentDescription = null,
                        colorFilter = tint,
                        modifier = Modifier.size(width = 8.dp, height = 10.dp).align(Alignment.TopStart)
                    )
                }
            }
        }
    }
}

@Composable
private fun NativeWifiIconPreview(
    icons: SystemUiIconsPrefs,
    fgColor: Color
) {
    val tint = ColorFilter.tint(fgColor)
    val startPad = if (icons.wifiCustomPadding) icons.wifiPaddingStartDp.coerceIn(0f, 16f).dp else 0.dp
    val endPad = if (icons.wifiCustomPadding) icons.wifiPaddingEndDp.coerceIn(0f, 16f).dp else 0.dp
    val hideStandard = icons.wifiStandardMode == 1
    Box(
        modifier = Modifier
            .padding(start = startPad, end = endPad)
            .size(width = 22.dp, height = 20.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.stat_sys_wifi_signal),
            contentDescription = null,
            colorFilter = tint,
            modifier = Modifier.size(20.dp).align(Alignment.Center)
        )
        if (!icons.hideWifiActivity) {
            val align = if (hideStandard && icons.wifiActivityRight) Alignment.CenterEnd else Alignment.CenterStart
            Image(
                painter = painterResource(R.drawable.stat_sys_wifi_inout),
                contentDescription = null,
                colorFilter = tint,
                modifier = Modifier.size(width = 6.dp, height = 18.dp).align(align)
            )
        }
        if (!hideStandard) {
            Image(
                painter = painterResource(R.drawable.stat_sys_wifi_standard),
                contentDescription = null,
                colorFilter = tint,
                modifier = Modifier.size(width = 6.dp, height = 18.dp).align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun BatteryIconPreview(
    batteryStyle: Int,
    fallbackStyle: Int,
    icons: SystemUiIconsPrefs,
    fgColor: Color
) {
    val style = when (batteryStyle) {
        0, 3, 6 -> fallbackStyle
        else -> batteryStyle
    }
    val showNormal = style == 1 || style == 4
    val showHollow = style == 2
    val showPercentOut = style == 4 || style == 5
    val showPercentMark = showPercentOut && icons.batteryPercentMarkStyle != 2
    val startPad = if (icons.batteryCustomPadding) icons.batteryPaddingStartDp.coerceIn(0f, 16f).dp else 0.dp
    val endPad = if (icons.batteryCustomPadding) icons.batteryPaddingEndDp.coerceIn(0f, 16f).dp else 0.dp
    val inSize = (if (icons.batteryCustomPercentInSize) icons.batteryPercentInSizeDp else SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_IN_SIZE_DP)
        .coerceIn(6f, 16f)
    val outSize = (if (icons.batteryCustomPercentOutSize) icons.batteryPercentOutSizeDp else SystemUiIconsPrefs.DEFAULT_BATTERY_PERCENT_OUT_SIZE_DP)
        .coerceIn(8f, 20f)
    val markSize = if (icons.batteryPercentMarkStyle == 1) outSize else 9.5f
    val tint = ColorFilter.tint(fgColor)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = startPad, end = endPad)
    ) {
        if (showNormal) {
            Image(
                painter = painterResource(R.drawable.stat_battery),
                contentDescription = null,
                colorFilter = tint,
                modifier = Modifier.size(width = 26.dp, height = 19.dp)
            )
        }
        if (showHollow) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.stat_hollow_battery),
                    contentDescription = null,
                    modifier = Modifier.size(width = 26.dp, height = 19.dp)
                )
                Text(
                    text = "100",
                    fontSize = inSize.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(end = 1.5.dp)
                )
            }
            if (!icons.batteryHideChargeOut) {
                Image(
                    painter = painterResource(R.drawable.stat_charging),
                    contentDescription = null,
                    colorFilter = tint,
                    modifier = Modifier.size(width = 8.dp, height = 18.dp)
                )
            }
        }
        if (showPercentOut) {
            Text(
                text = "100",
                fontSize = outSize.sp,
                fontWeight = FontWeight.Medium,
                color = fgColor,
                modifier = Modifier.padding(start = 2.dp)
            )
        }
        if (showPercentMark) {
            Text(
                text = "%",
                fontSize = markSize.sp,
                fontWeight = FontWeight.SemiBold,
                color = fgColor
            )
        }
    }
}

@Composable
private fun CustomSignalIconPreview(
    preview: RenderedSignalPreview?,
    widthDp: Float,
    scale: Float,
    paddingStartDp: Float,
    paddingEndDp: Float,
    smallNetType: String,
    smallTypeSizeDp: Float,
    fgColor: Color
) {
    if (preview == null) {
        Box(modifier = Modifier.size(20.dp))
        return
    }
    val picture = preview.picture
    val anchor: PointF? = preview.anchor
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tintArgb = fgColor.toArgb()
    val clampedScale = scale.coerceIn(0.5f, 1.5f)
    val picturePaint = remember(tintArgb) {
        Paint().apply { colorFilter = PorterDuffColorFilter(tintArgb, PorterDuff.Mode.SRC_IN) }
    }
    val textPaint = remember(tintArgb, clampedScale, smallTypeSizeDp, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            textSize = smallTypeSizeDp.coerceIn(4f, 14f) * density.density * clampedScale
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
    }
    val textWidth = remember(textPaint, smallNetType) {
        if (smallNetType.isEmpty()) 0 else textPaint.measureText(smallNetType).toInt() + 2
    }
    val fontMetrics = remember(textPaint) { textPaint.fontMetrics }

    BoxWithConstraints(
        modifier = Modifier
            .height(24.dp)
            .padding(vertical = 2.dp)
    ) {
        val targetHeight = constraints.maxHeight.coerceAtLeast(1)
        val picHeight = (targetHeight * clampedScale).roundToInt().coerceAtLeast(1)
        val picWidth = (picHeight * (picture.width.toFloat() / picture.height.coerceAtLeast(1))).roundToInt().coerceAtLeast(1)
        val showText = smallNetType.isNotEmpty() && anchor != null
        val textLeft = if (showText) picWidth * anchor.x - textWidth / 2f else 0f
        val minX = min(0f, textLeft)
        val maxX = if (showText) max(picWidth.toFloat(), textLeft + textWidth) else picWidth.toFloat()
        val contentWidth = ceil(maxX - minX)
        val layout = SignalPreviewLayout(
            contentWidth = contentWidth,
            widthDp = widthDp,
            paddingStart = paddingStartDp.coerceIn(0f, 32f),
            paddingEnd = paddingEndDp.coerceIn(0f, 32f),
            density = density.density,
            isRtl = isRtl
        )
        val offsetY = (targetHeight - picHeight) / 2f

        Canvas(
            modifier = Modifier
                .width(with(density) { layout.width.toDp() })
                .fillMaxHeight()
        ) {
            drawIntoCanvas { canvas ->
                canvas.save()
                layout.clip(canvas.nativeCanvas, size.height)
                canvas.translate(layout.contentX - minX, offsetY)
                canvas.save()
                canvas.scale(picWidth.toFloat() / picture.width.coerceAtLeast(1), picHeight.toFloat() / picture.height.coerceAtLeast(1))
                canvas.nativeCanvas.saveLayer(null, picturePaint)
                canvas.nativeCanvas.drawPicture(picture)
                canvas.nativeCanvas.restore()
                canvas.restore()
                if (showText) {
                    canvas.nativeCanvas.clipRect(minX, 0f, minX + contentWidth, picHeight.toFloat())
                    val baseline = picHeight * anchor.y - (fontMetrics.descent + fontMetrics.ascent) / 2f
                    canvas.nativeCanvas.drawText(smallNetType, textLeft + 1f, baseline, textPaint)
                }
                canvas.restore()
            }
        }
    }
}

@Composable
private fun StandaloneTypeIconPreview(
    visible: Boolean,
    netType: String,
    sizeDp: Float,
    widthDp: Float,
    paddingStartDp: Float,
    paddingEndDp: Float,
    vOffsetDp: Float,
    fgColor: Color
) {
    if (!visible || netType.isEmpty()) return
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tintArgb = fgColor.toArgb()
    val textPaint = remember(tintArgb, sizeDp, density.density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintArgb
            textSize = sizeDp.coerceIn(6f, 24f) * density.density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
    }
    val textWidth = remember(textPaint, netType) { textPaint.measureText(netType) }
    val fontMetrics = remember(textPaint) { textPaint.fontMetrics }
    val layout = SignalPreviewLayout(
        contentWidth = textWidth,
        widthDp = widthDp,
        paddingStart = paddingStartDp.coerceIn(0f, 32f),
        paddingEnd = paddingEndDp.coerceIn(0f, 32f),
        density = density.density,
        isRtl = isRtl,
        standalone = true
    )

    Canvas(
        modifier = Modifier
            .width(with(density) { layout.width.toDp() })
            .height(24.dp)
    ) {
        drawIntoCanvas { canvas ->
            canvas.save()
            layout.clip(canvas.nativeCanvas, size.height)
            val baseline = size.height / 2f - (fontMetrics.descent + fontMetrics.ascent) / 2f + vOffsetDp * density.density
            canvas.nativeCanvas.drawText(netType, layout.contentX, baseline, textPaint)
            canvas.restore()
        }
    }
}

@Composable
private fun CustomWifiSignalIconPreview(
    picture: Picture?,
    scale: Float,
    widthDp: Float,
    paddingStartDp: Float,
    paddingEndDp: Float,
    fgColor: Color
) {
    if (picture == null) {
        Box(modifier = Modifier.size(20.dp))
        return
    }
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tintArgb = fgColor.toArgb()
    val clampedScale = scale.coerceIn(0.5f, 1.5f)
    val picturePaint = remember(tintArgb) {
        Paint().apply { colorFilter = PorterDuffColorFilter(tintArgb, PorterDuff.Mode.SRC_IN) }
    }
    BoxWithConstraints(
        modifier = Modifier
            .height(24.dp)
            .padding(vertical = 2.dp)
    ) {
        val targetHeight = constraints.maxHeight.coerceAtLeast(1)
        val picHeight = (targetHeight * clampedScale).roundToInt().coerceAtLeast(1)
        val picWidth = (picHeight * (picture.width.toFloat() / picture.height.coerceAtLeast(1))).roundToInt().coerceAtLeast(1)
        val layout = SignalPreviewLayout(
            contentWidth = picWidth.toFloat(),
            widthDp = widthDp,
            paddingStart = paddingStartDp.coerceIn(0f, 32f),
            paddingEnd = paddingEndDp.coerceIn(0f, 32f),
            density = density.density,
            isRtl = isRtl
        )
        val offsetY = (targetHeight - picHeight) / 2f

        Canvas(
            modifier = Modifier
                .width(with(density) { layout.width.toDp() })
                .fillMaxHeight()
        ) {
            drawIntoCanvas { canvas ->
                canvas.save()
                layout.clip(canvas.nativeCanvas, size.height)
                canvas.translate(layout.contentX, offsetY)
                canvas.save()
                canvas.scale(picWidth.toFloat() / picture.width.coerceAtLeast(1), picHeight.toFloat() / picture.height.coerceAtLeast(1))
                canvas.nativeCanvas.saveLayer(null, picturePaint)
                canvas.nativeCanvas.drawPicture(picture)
                canvas.nativeCanvas.restore()
                canvas.restore()
                canvas.restore()
            }
        }
    }
}
