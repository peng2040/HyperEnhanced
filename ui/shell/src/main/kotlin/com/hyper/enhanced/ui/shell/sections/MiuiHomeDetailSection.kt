package com.hyper.enhanced.ui.shell.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.HyperSliderPreference
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.ui.shell.shell.HyperSmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Shared LazyColumn section for MIUI Home / predictive-back settings used by both
 * `HostAppDetailScreen` and `SystemFeatureDetailScreen`.
 */
fun LazyListScope.miuiHomeDetailItems(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    homeEnabled: Boolean,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    if (env?.standaloneHyperHelperInstalled == true) {
        item(key = "home_hyperhelper_conflict_card") {
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
                style = HyperCardSurfaceStyle.Warning
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "检测到独立版 Hyper Helper",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFF5B94C) else Color(0xFF7A4700)
                    )
                    Text(
                        text = "当前设备已安装 ${HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE}（${env.standaloneHyperHelperVersion}）。如已在 Hyper Helper 中开启「修复预测性返回进度错误」，请关闭其一以避免重复 Hook 同一指令。",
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
            val curveIsModified = previewCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT ||
                prefs.miuiHomePredictiveBackCurvePercent != DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
            val curveText = String.format(Locale.US, "%.1f×", previewCurvePercent / 100f)
            val curveLabel = String.format(Locale.US, "%.1f 倍", previewCurvePercent / 100f)
            HyperSliderPreference(
                title = "非线性曲线强度",
                summary = "数值越大起步越轻快、后段阻尼越明显，1.0× 为纯线性（即时热生效）",
                valueText = curveText,
                stateDescriptionText = curveLabel,
                value = previewCurvePercent.toFloat(),
                valueRange = MIN_PREDICTIVE_BACK_CURVE_PERCENT.toFloat()..MAX_PREDICTIVE_BACK_CURVE_PERCENT.toFloat(),
                isModified = curveIsModified,
                defaultValueText = "1.8×",
                enabled = sliderEnabled,
                onReset = {
                    previewCurvePercent = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                    onUpdatePrefs(
                        prefs.copy(
                            miuiHomePredictiveBackCurvePercent = DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
                        )
                    )
                },
                onValueChange = { raw ->
                    previewCurvePercent = ((raw / 10f).roundToInt() * 10).coerceIn(
                        MIN_PREDICTIVE_BACK_CURVE_PERCENT,
                        MAX_PREDICTIVE_BACK_CURVE_PERCENT
                    )
                },
                onValueChangeFinished = {
                    if (prefs.miuiHomePredictiveBackCurvePercent != previewCurvePercent) {
                        onUpdatePrefs(
                            prefs.copy(miuiHomePredictiveBackCurvePercent = previewCurvePercent)
                        )
                    }
                }
            )
            val distanceIsModified = previewDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP ||
                prefs.miuiHomePredictiveBackDistanceDp != DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
            HyperSliderPreference(
                title = "满进度滑动距离",
                summary = "控制侧滑多远达到 100% 进度，412 dp 为 AOSP 基准（即时热生效）",
                valueText = "$previewDistanceDp dp",
                value = previewDistanceDp.toFloat(),
                valueRange = MIN_PREDICTIVE_BACK_DISTANCE_DP.toFloat()..MAX_PREDICTIVE_BACK_DISTANCE_DP.toFloat(),
                isModified = distanceIsModified,
                defaultValueText = "280 dp",
                enabled = sliderEnabled,
                onReset = {
                    previewDistanceDp = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                    onUpdatePrefs(
                        prefs.copy(
                            miuiHomePredictiveBackDistanceDp = DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
                        )
                    )
                },
                onValueChange = { raw ->
                    previewDistanceDp = raw.roundToInt().coerceIn(
                        MIN_PREDICTIVE_BACK_DISTANCE_DP,
                        MAX_PREDICTIVE_BACK_DISTANCE_DP
                    )
                },
                onValueChangeFinished = {
                    if (prefs.miuiHomePredictiveBackDistanceDp != previewDistanceDp) {
                        onUpdatePrefs(
                            prefs.copy(miuiHomePredictiveBackDistanceDp = previewDistanceDp)
                        )
                    }
                }
            )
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
