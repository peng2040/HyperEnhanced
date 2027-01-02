/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of XiaomiHelper project
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package dev.lackluster.mihelper.hook.rules.systemui.wifi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Picture
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import android.view.View
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.IconControllerCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReadonlyStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SysUiIconsExecutor
import dev.lackluster.mihelper.hook.rules.systemui.compat.SystemUiResources
import dev.lackluster.mihelper.hook.rules.systemui.svg.BuiltinSvgAssets
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgParser
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgRenderer
import io.github.libxposed.api.XposedModule
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Port of upstream `CustomWifiConfig`, `WifiIconRenderEngine`, and `CustomWifiSignalIcon`.
 */
internal class WifiIconRenderEngine private constructor(
    val config: SystemUiIconsConfig,
    private val iconHeightResId: Int,
    private val pictures: Map<String, Picture>,
    private val segmentCount: Int
) {
    private data class CacheKey(val filledSegments: Int, val isRtl: Boolean)

    private val finalIcons = LruCache<CacheKey, Icon>(10)
    private var currentDpi = -1
    private var currentDensity = 1f
    private var iconHeightPx = 0

    fun getIcon(context: Context, rawLevel: Int): Icon? {
        ensureEnvironment(context)
        val filled = SimpleSvgParser.remapWifiSignalLevel(rawLevel, segmentCount)
        val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val key = CacheKey(filled, isRtl)
        finalIcons.get(key)?.let { return it }

        val picture = pictures[filled.toString()] ?: return null
        if (iconHeightPx <= 0 || picture.height <= 0 || picture.width <= 0) return null

        val contentHeight = max(1, (iconHeightPx * config.customWifiScale).roundToInt())
        val maxW = (contentHeight * 8).coerceAtMost(512).coerceAtLeast(1)
        val contentWidth = (contentHeight * picture.width.toFloat() / picture.height).roundToInt().coerceIn(1, maxW)
        val padStart = (config.customWifiPaddingStartDp * currentDensity).roundToInt()
        val padEnd = (config.customWifiPaddingEndDp * currentDensity).roundToInt()
        val padLeft = if (isRtl) padEnd else padStart
        val padRight = if (isRtl) padStart else padEnd
        val slotWidth = if (config.customWifiWidthDp > 0f) {
            (config.customWifiWidthDp * currentDensity).roundToInt().coerceAtLeast(1)
        } else contentWidth

        val bitmap = Bitmap.createBitmap(slotWidth + padLeft + padRight, iconHeightPx, Bitmap.Config.ALPHA_8)
        Canvas(bitmap).apply {
            if (config.customWifiWidthDp > 0f) {
                clipRect(padLeft, 0, padLeft + slotWidth, iconHeightPx)
            }
            translate(padLeft + (slotWidth - contentWidth) / 2f, (iconHeightPx - contentHeight) / 2f)
            scale(contentWidth.toFloat() / picture.width, contentHeight.toFloat() / picture.height)
            drawPicture(picture)
        }
        return Icon.createWithBitmap(bitmap).also { finalIcons.put(key, it) }
    }

    private fun ensureEnvironment(context: Context) {
        val metrics = context.resources.displayMetrics
        val resolvedHeight = if (iconHeightResId != 0) {
            runCatching { context.resources.getDimensionPixelSize(iconHeightResId) }.getOrDefault(0)
        } else 0
        val height = if (resolvedHeight > 0) resolvedHeight else (16f * metrics.density).roundToInt().coerceAtLeast(20)
        if (metrics.densityDpi == currentDpi && metrics.density == currentDensity && height == iconHeightPx) return
        finalIcons.evictAll()
        currentDpi = metrics.densityDpi
        currentDensity = metrics.density
        iconHeightPx = height
    }

    companion object {
        fun prepare(iconHeightResId: Int, config: SystemUiIconsConfig): WifiIconRenderEngine {
            val pictures = HashMap<String, Picture>()
            val customWifi = if (
                config.customWifiSvgStyle == SystemUiIconsConstants.SvgStyle.CUSTOM &&
                config.customWifiSvgCustom.isNotBlank() &&
                runCatching { SimpleSvgParser.parseWifiSignalSegmentCount(config.customWifiSvgCustom) }.getOrNull() != null
            ) config.customWifiSvgCustom else null
            if (customWifi != null) {
                val customCount = runCatching {
                    SimpleSvgRenderer.generateWifiSignalPictures(
                        customWifi, pictures, config.customWifiAlphaFg, config.customWifiAlphaBg
                    )
                }.onFailure { tr ->
                    Log.w(SystemUiIconsConstants.TAG, "Custom Wi-Fi signal SVG failed, falling back: ${tr.message}", tr)
                }.getOrNull()
                if (customCount != null) {
                    return WifiIconRenderEngine(config, iconHeightResId, pictures, customCount)
                }
                pictures.clear()
            }
            val fallbackSvg = BuiltinSvgAssets.wifiSvg(
                if (config.customWifiSvgStyle == SystemUiIconsConstants.SvgStyle.CUSTOM) 0
                else config.customWifiSvgStyle
            )
            val segmentCount = SimpleSvgRenderer.generateWifiSignalPictures(
                fallbackSvg, pictures, config.customWifiAlphaFg, config.customWifiAlphaBg
            ) ?: error("Failed to prepare Wi-Fi signal SVG")
            return WifiIconRenderEngine(config, iconHeightResId, pictures, segmentCount)
        }
    }
}

internal class CustomWifiSignalIconHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val iconControllerCompat: IconControllerCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class NetworkBinding(val scope: Any, val flow: Any)

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile private var capturedController: Any? = null
    @Volatile private var capturedNetwork: NetworkBinding? = null
    private var renderer: WifiIconRenderEngine? = null
    private var started = false
    private var currentLevel: Int? = null

    fun install(): Boolean {
        if (!configProvider().isCustomWifiActive) return false

        var installedAny = false
        val clzWifiVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.viewmodel.WifiViewModel"
        )
        val clzInteractor = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.domain.interactor.WifiInteractorImpl"
        )
        val fldNetwork = ReflectCompat.findField(clzInteractor, "wifiNetwork")
        ReflectCompat.findFirstConstructor(clzWifiVm)?.let { ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:custom-wifi:vm") { chain ->
                val ori = chain.proceed()
                val scope = chain.args.firstOrNull { classes.clzCoroutineScope?.isInstance(it) == true }
                val interactor = chain.args.firstOrNull { clzInteractor?.isInstance(it) == true }
                val flow = runCatching { interactor?.let { fldNetwork?.get(it) } }.getOrNull()
                if (scope != null && flow != null) {
                    capturedNetwork = NetworkBinding(scope, flow)
                    mainHandler.post { tryStart() }
                }
                ori
            }
            installedAny = true
        }

        val clzAdapter = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.pipeline.wifi.ui.WifiUiAdapter")
        val fldCtrl = ReflectCompat.findField(clzAdapter, "iconController")
        ReflectCompat.findFirstConstructor(clzAdapter)?.let { ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:custom-wifi:adapter") { chain ->
                val ori = chain.proceed()
                runCatching { fldCtrl?.get(chain.thisObject) }.getOrNull()?.let {
                    capturedController = it
                    mainHandler.post { tryStart() }
                }
                ori
            }
            installedAny = true
        }
        return installedAny
    }

    private fun tryStart() {
        if (started) return
        val cfg = configProvider()
        if (!cfg.isCustomWifiActive) return
        val controller = capturedController ?: return
        val network = capturedNetwork ?: return

        val fldCtx = ReflectCompat.findField(classes.clzStatusBarIconControllerImpl, "mContext") ?: return
        val context = runCatching { fldCtx.get(controller) as? Context }.getOrNull() ?: return
        SystemUiResources.ensureInitialized(context)

        val clzActive = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.shared.model.WifiNetworkModel\$Active"
        )
        val fldActiveLevel = ReflectCompat.findField(clzActive, "level")
        val clzCarrierMerged = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.shared.model.WifiNetworkModel\$CarrierMerged"
        )
        val fldCarrierLevel = ReflectCompat.findField(clzCarrierMerged, "level")
        val fldCarrierTotal = ReflectCompat.findField(clzCarrierMerged, "numberOfLevels")

        started = true
        iconControllerCompat.setIconVisibility(controller, SLOT, false)

        SysUiIconsExecutor.execute(
            tag = "PRELOAD_CUSTOM_WIFI_SVG",
            backgroundTask = { runCatching { WifiIconRenderEngine.prepare(SystemUiResources.status_bar_icon_height, cfg) }.getOrNull() },
            runOnMain = true,
            onResult = { engine ->
                renderer = engine
                refreshIcon(controller, context)
            }
        )

        flowCompat.collectFlow(network.scope, ReadonlyStateFlowCompat<Any?>(classes).of(network.flow)) { model ->
            mainHandler.post {
                val level = when {
                    clzActive?.isInstance(model) == true ->
                        (runCatching { fldActiveLevel?.get(model) as? Int }.getOrNull())?.let {
                            (it * 4f / 3f).roundToInt().coerceIn(0, 4)
                        }
                    clzCarrierMerged?.isInstance(model) == true -> {
                        val lv = runCatching { fldCarrierLevel?.get(model) as? Int }.getOrNull()
                        val total = runCatching { fldCarrierTotal?.get(model) as? Int }.getOrNull()?.takeIf { it > 0 }
                        if (lv != null && total != null) (lv * 4f / total).roundToInt().coerceIn(0, 4) else null
                    }
                    else -> null
                }
                if (currentLevel != level) {
                    currentLevel = level
                    refreshIcon(controller, context)
                }
            }
        }
    }

    private fun refreshIcon(controller: Any, context: Context) {
        val engine = renderer ?: return
        val icon = currentLevel?.let { engine.getIcon(context, it) }
        val visible = icon != null && updateSlotIcon(controller, context, icon)
        iconControllerCompat.setIconVisibility(controller, SLOT, visible)
    }

    private fun updateSlotIcon(controller: Any, context: Context, icon: Icon): Boolean {
        val fldIconList = ReflectCompat.findField(classes.clzStatusBarIconControllerImpl, "mStatusBarIconList") ?: return false
        val metHandleSet = ReflectCompat.findFirstMethod(classes.clzStatusBarIconControllerImpl) { it.name == "handleSet" } ?: return false
        val iconList = runCatching { fldIconList.get(controller) }.getOrNull() ?: return false
        val metGetHolder = ReflectCompat.findMethod(
            iconList.javaClass,
            "getIconHolder",
            Int::class.javaPrimitiveType!!,
            String::class.java
        ) ?: return false
        var holder = runCatching { metGetHolder.invoke(iconList, 0, SLOT) }.getOrNull()
        if (holder == null) {
            iconControllerCompat.setIcon(controller, null, SLOT, SystemUiResources.stat_sys_wifi_signal_0)
            holder = runCatching { metGetHolder.invoke(iconList, 0, SLOT) }.getOrNull() ?: return false
        }
        val sbIcon = runCatching { ReflectCompat.findField(holder.javaClass, "icon")?.get(holder) }.getOrNull() ?: return false
        val fldRealIcon = ReflectCompat.findField(sbIcon.javaClass, "icon") ?: return false
        val fldPkg = ReflectCompat.findField(sbIcon.javaClass, "pkg")
        val modulePkg = runCatching { module.getModuleApplicationInfo().packageName }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: SystemUiIconsConstants.MODULE_PACKAGE
        runCatching { fldPkg?.set(sbIcon, modulePkg) }
            .onFailure { tr -> Log.w(SystemUiIconsConstants.TAG, "Failed to set pkg for $SLOT: ${tr.message}", tr) }
        runCatching { fldRealIcon.set(sbIcon, icon) }
            .onFailure { tr ->
                Log.w(SystemUiIconsConstants.TAG, "Failed to set bitmap icon for $SLOT: ${tr.message}", tr)
                return false
            }
        runCatching { metHandleSet.invoke(controller, SLOT, holder) }
            .onFailure { tr ->
                Log.w(SystemUiIconsConstants.TAG, "handleSet failed for $SLOT: ${tr.message}", tr)
                return false
            }
        return true
    }

    private companion object {
        const val SLOT = IconSlots.CUSTOM_WIFI_SIGNAL
    }
}
