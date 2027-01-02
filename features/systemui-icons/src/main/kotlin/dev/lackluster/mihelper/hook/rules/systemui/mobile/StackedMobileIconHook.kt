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
package dev.lackluster.mihelper.hook.rules.systemui.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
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
import dev.lackluster.mihelper.hook.rules.systemui.compat.TripleCompat
import dev.lackluster.mihelper.hook.rules.systemui.svg.BuiltinSvgAssets
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgParser
import dev.lackluster.mihelper.hook.rules.systemui.svg.SimpleSvgRenderer
import io.github.libxposed.api.XposedModule
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Port of upstream `SignalLevel`, `SimConnectionInfo`, `CellularIconState`, `IconStateMappers`,
 * `CellularIconInteractor`, `CellularIconRenderEngine`, and `StackedMobileIcon`.
 */
@JvmInline
internal value class SignalLevel(val value: Int) {
    init {
        require(value in -2..4) { "Signal level must be between -2 and 4, got $value" }
    }

    val isAbsent: Boolean get() = value == -2

    companion object {
        val ABSENT = SignalLevel(-2)
        val NO_SERVICE = SignalLevel(-1)
        val MAX_LEVEL = SignalLevel(4)
    }
}

internal data class SimConnectionInfo(
    val subId: Int,
    val signalLevel: SignalLevel = SignalLevel.ABSENT,
    val networkType: String = "",
    val isRoaming: Boolean = false,
    val isDataConnected: Boolean = false
)

internal sealed class CellularIconState {
    data object None : CellularIconState()
    data class StackedSignal(val sim1Level: Int, val sim2Level: Int, val netType: String) : CellularIconState()
    data class StandaloneNetType(val netType: String) : CellularIconState()
    data class SingleSignal(val subId: Int, val level: Int, val netType: String) : CellularIconState()
}

internal object IconStateMappers {
    private val roamingCache = ConcurrentHashMap<String, String>(16)

    fun SimConnectionInfo.getDisplayNetType(showRoaming: Boolean = true): String {
        if (networkType.isBlank()) return ""
        return if (isRoaming && showRoaming) roamingCache.getOrPut(networkType) { "R$networkType" } else networkType
    }

    fun SimConnectionInfo.toSingleSignal(showNetType: Boolean = false, showRoamingR: Boolean = true): CellularIconState.SingleSignal =
        CellularIconState.SingleSignal(subId, signalLevel.value, if (showNetType) getDisplayNetType(showRoamingR) else "")

    fun createDualStackedSignal(
        info1: SimConnectionInfo,
        info2: SimConnectionInfo,
        dataSubId: Int,
        showNetType: Boolean = false,
        showRoamingR: Boolean = true
    ): CellularIconState.StackedSignal = CellularIconState.StackedSignal(
        sim1Level = info1.signalLevel.value,
        sim2Level = info2.signalLevel.value,
        netType = if (showNetType) {
            when (dataSubId) {
                info1.subId -> info1.getDisplayNetType(showRoamingR)
                info2.subId -> info2.getDisplayNetType(showRoamingR)
                else -> ""
            }
        } else ""
    )
}

internal class CellularIconRenderEngine private constructor(
    val config: SystemUiIconsConfig,
    private val iconHeightResId: Int
) {
    private data class CacheKey(val state: CellularIconState, val isRtl: Boolean)

    private val vectorCache = HashMap<String, Picture>(42)
    private val signalBitmapCache = HashMap<String, Bitmap>(42)
    private val smallTypeBitmapCache = HashMap<String, Bitmap>(16)
    private val standaloneTypeIconCache = HashMap<String, Icon>(16)
    private val finalIconCache = LruCache<CacheKey, Icon>(30)

    private var singleTypeAnchor: SimpleSvgParser.NormalizedPoint? = null
    private var stackedTypeAnchor: SimpleSvgParser.NormalizedPoint? = null
    private var currentDpi = -1
    private var currentDensity = 3f
    private var currentIconHeightPx = 20

    fun getIcon(context: Context, state: CellularIconState): Icon? {
        ensureEnvironment(context)
        val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val key = CacheKey(state, isRtl)
        finalIconCache.get(key)?.let { return it }
        val icon = when (state) {
            CellularIconState.None -> null
            is CellularIconState.SingleSignal -> renderSingle(state, isRtl)
            is CellularIconState.StackedSignal -> renderStacked(state, isRtl)
            is CellularIconState.StandaloneNetType -> renderStandalone(state, isRtl)
        }
        icon?.let { finalIconCache.put(key, it) }
        return icon
    }

    private fun ensureEnvironment(context: Context) {
        val metrics = context.resources.displayMetrics
        val height = if (iconHeightResId != 0) runCatching { context.resources.getDimensionPixelSize(iconHeightResId) }.getOrDefault(20) else 20
        if (metrics.densityDpi == currentDpi && metrics.density == currentDensity && height == currentIconHeightPx) return
        signalBitmapCache.clear()
        smallTypeBitmapCache.clear()
        standaloneTypeIconCache.clear()
        finalIconCache.evictAll()
        currentDpi = metrics.densityDpi
        currentDensity = metrics.density
        currentIconHeightPx = height
    }

    private fun renderSingle(state: CellularIconState.SingleSignal, isRtl: Boolean): Icon? {
        val base = getSignalBitmap(state.level.toString()) ?: return null
        return Icon.createWithBitmap(compose(base, state.netType, singleTypeAnchor, isRtl, config.singleSignalWidthDp))
    }

    private fun renderStacked(state: CellularIconState.StackedSignal, isRtl: Boolean): Icon? {
        val base = getSignalBitmap("${state.sim1Level}_${state.sim2Level}") ?: return null
        return Icon.createWithBitmap(compose(base, state.netType, stackedTypeAnchor, isRtl, config.stackedSignalWidthDp))
    }

    private fun renderStandalone(state: CellularIconState.StandaloneNetType, isRtl: Boolean): Icon? {
        val type = state.netType
        val cacheKey = "$type@$isRtl"
        standaloneTypeIconCache[cacheKey]?.let { return it }
        if (currentIconHeightPx <= 0) return null

        val density = currentDensity
        val baseSize = config.stackedLargeTypeSizeDp * density
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.LEFT
            textSize = baseSize
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val textWidth = paint.measureText(type)
        val padStart = config.stackedLargeTypePaddingStartDp * density
        val padEnd = config.stackedLargeTypePaddingEndDp * density
        val left = if (isRtl) padEnd else padStart
        val right = if (isRtl) padStart else padEnd
        val fixed = config.stackedLargeTypeWidthDp > 0f
        val slotWidth = if (fixed) (config.stackedLargeTypeWidthDp * density).roundToInt().coerceAtLeast(1).toFloat() else textWidth
        val width = (slotWidth + left + right).toInt()
        val height = currentIconHeightPx
        if (width <= 0 || height <= 0) return null

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bitmap)
        if (fixed) canvas.clipRect(left, 0f, left + slotWidth, height.toFloat())
        val fm = paint.fontMetrics
        val startX = left + (slotWidth - textWidth) / 2f
        val centerY = (height / 2f) + config.stackedLargeTypeVOffsetDp * density
        val baseline = centerY - (fm.descent + fm.ascent) / 2f
        canvas.drawText(type, startX, baseline, paint)
        return Icon.createWithBitmap(bitmap).also { standaloneTypeIconCache[cacheKey] = it }
    }

    private fun compose(
        signalBitmap: Bitmap,
        netType: String,
        anchor: SimpleSvgParser.NormalizedPoint?,
        isRtl: Boolean,
        widthDp: Float
    ): Bitmap {
        val content = if (netType.isEmpty() || anchor == null) {
            signalBitmap
        } else {
            val typeBmp = getSmallTypeBitmap(netType) ?: return signalBitmap
            val ax = signalBitmap.width * anchor.x
            val ay = signalBitmap.height * anchor.y
            val tLeft = ax - typeBmp.width / 2f
            val tRight = ax + typeBmp.width / 2f
            val tTop = ay - typeBmp.height / 2f
            val minX = min(0f, tLeft)
            val maxX = max(signalBitmap.width.toFloat(), tRight)
            val w = ceil(maxX - minX).toInt().coerceAtLeast(1)
            val out = Bitmap.createBitmap(w, signalBitmap.height, Bitmap.Config.ALPHA_8)
            val canvas = Canvas(out)
            canvas.drawBitmap(signalBitmap, -minX, 0f, null)
            canvas.drawBitmap(typeBmp, tLeft - minX, tTop, null)
            out
        }
        val padStart = (config.stackedPaddingStartDp * currentDensity).roundToInt()
        val padEnd = (config.stackedPaddingEndDp * currentDensity).roundToInt()
        val padLeft = if (isRtl) padEnd else padStart
        val padRight = if (isRtl) padStart else padEnd
        val slotWidth = if (widthDp > 0f) (widthDp * currentDensity).roundToInt().coerceAtLeast(1) else content.width
        val totalW = slotWidth + padLeft + padRight
        val totalH = currentIconHeightPx
        if (totalW <= 0 || totalH <= 0) return content

        return Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ALPHA_8).also { bmp ->
            val canvas = Canvas(bmp)
            if (widthDp > 0f) canvas.clipRect(padLeft, 0, padLeft + slotWidth, totalH)
            canvas.drawBitmap(content, padLeft + (slotWidth - content.width) / 2f, (totalH - content.height) / 2f, null)
        }
    }

    private fun getSignalBitmap(key: String): Bitmap? {
        val cacheKey = "$key@${config.stackedScale}"
        signalBitmapCache[cacheKey]?.let { return it }
        val pic = vectorCache[key] ?: return null
        if (currentIconHeightPx <= 0 || pic.width <= 0 || pic.height <= 0) return null
        val targetH = max(1, (currentIconHeightPx * config.stackedScale).roundToInt())
        val maxW = (targetH * 8).coerceAtMost(512).coerceAtLeast(1)
        val targetW = (targetH * pic.width.toFloat() / pic.height.toFloat()).roundToInt().coerceIn(1, maxW)
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bmp)
        canvas.scale(targetW.toFloat() / pic.width, targetH.toFloat() / pic.height)
        canvas.drawPicture(pic)
        signalBitmapCache[cacheKey] = bmp
        return bmp
    }

    private fun getSmallTypeBitmap(text: String): Bitmap? {
        val cacheKey = "$text@${config.stackedScale}"
        smallTypeBitmapCache[cacheKey]?.let { return it }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = config.stackedSmallTypeSizeDp * currentDensity * config.stackedScale
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val tw = paint.measureText(text)
        val fm = paint.fontMetrics
        val th = fm.descent - fm.ascent
        if (tw <= 0f || th <= 0f) return null
        val bmp = Bitmap.createBitmap(tw.toInt() + 2, th.toInt() + 2, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bmp)
        val baseline = bmp.height / 2f - (fm.descent + fm.ascent) / 2f
        canvas.drawText(text, 1f, baseline, paint)
        smallTypeBitmapCache[cacheKey] = bmp
        return bmp
    }

    companion object {
        fun prepare(iconHeightResId: Int, config: SystemUiIconsConfig): CellularIconRenderEngine {
            val engine = CellularIconRenderEngine(config, iconHeightResId)
            val customSingle = if (
                config.stackedSvgSingleStyle == SystemUiIconsConstants.SvgStyle.CUSTOM &&
                config.stackedSvgSingleCustom.isNotBlank() &&
                runCatching { SimpleSvgParser.validateSingleSignalSvg(config.stackedSvgSingleCustom) }.getOrDefault(false)
            ) config.stackedSvgSingleCustom else null
            val singleSvg = if (
                customSingle != null &&
                runCatching {
                    SimpleSvgRenderer.generateSingleSignalPictures(
                        customSingle, engine.vectorCache,
                        config.stackedAlphaFg, config.stackedAlphaBg, config.stackedAlphaError
                    )
                }.onFailure { tr ->
                    Log.w(SystemUiIconsConstants.TAG, "Custom single signal SVG failed, falling back: ${tr.message}", tr)
                }.getOrDefault(false)
            ) {
                customSingle
            } else {
                engine.vectorCache.clear()
                val fallbackSingle = BuiltinSvgAssets.singleSignalSvg(
                    if (config.stackedSvgSingleStyle == SystemUiIconsConstants.SvgStyle.CUSTOM) 0
                    else config.stackedSvgSingleStyle
                )
                check(
                    SimpleSvgRenderer.generateSingleSignalPictures(
                        fallbackSingle, engine.vectorCache,
                        config.stackedAlphaFg, config.stackedAlphaBg, config.stackedAlphaError
                    )
                ) { "Failed to prepare single signal SVG" }
                fallbackSingle
            }

            val stackedKeysBefore = engine.vectorCache.keys.toSet()
            val customStacked = if (
                config.stackedSvgStackedStyle == SystemUiIconsConstants.SvgStyle.CUSTOM &&
                config.stackedSvgStackedCustom.isNotBlank() &&
                runCatching { SimpleSvgParser.validateStackedSignalSvg(config.stackedSvgStackedCustom) }.getOrDefault(false)
            ) config.stackedSvgStackedCustom else null
            val stackedSvg = if (
                customStacked != null &&
                runCatching {
                    SimpleSvgRenderer.generateStackedSignalPictures(
                        customStacked, engine.vectorCache,
                        config.stackedAlphaFg, config.stackedAlphaBg, config.stackedAlphaError
                    )
                }.onFailure { tr ->
                    Log.w(SystemUiIconsConstants.TAG, "Custom stacked signal SVG failed, falling back: ${tr.message}", tr)
                }.getOrDefault(false)
            ) {
                customStacked
            } else {
                engine.vectorCache.keys.removeAll { it !in stackedKeysBefore }
                val fallbackStacked = BuiltinSvgAssets.stackedSignalSvg(
                    if (config.stackedSvgStackedStyle == SystemUiIconsConstants.SvgStyle.CUSTOM) 0
                    else config.stackedSvgStackedStyle
                )
                check(
                    SimpleSvgRenderer.generateStackedSignalPictures(
                        fallbackStacked, engine.vectorCache,
                        config.stackedAlphaFg, config.stackedAlphaBg, config.stackedAlphaError
                    )
                ) { "Failed to prepare stacked signal SVG" }
                fallbackStacked
            }

            engine.singleTypeAnchor = SimpleSvgParser.extractTypeContainerCenterPercent(singleSvg)
            engine.stackedTypeAnchor = SimpleSvgParser.extractTypeContainerCenterPercent(stackedSvg)
            return engine
        }
    }
}

internal class StackedMobileIconHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val tripleCompat: TripleCompat,
    private val iconControllerCompat: IconControllerCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class MobileHost(val viewModel: Any, val scope: Any)

    private class SimPipeline(val subId: Int, val viewModel: Any, miuiInteractor: Any, fldWifiAvailable: java.lang.reflect.Field?) {
        val wifiFlow = runCatching { fldWifiAvailable?.get(miuiInteractor) }.getOrNull()
        val jobs = mutableListOf<Any?>()
        var networkType = ""
        var signalLevel: SignalLevel? = null
        var isInService = false
        var isRoaming = false
        var isDataConnected = false

        fun snapshot(): SimConnectionInfo {
            val level = signalLevel ?: return SimConnectionInfo(subId = -1)
            return SimConnectionInfo(
                subId = subId,
                signalLevel = if (isInService) level else SignalLevel.NO_SERVICE,
                networkType = networkType,
                isRoaming = isRoaming,
                isDataConnected = isDataConnected
            )
        }
    }

    private val slots = listOf(
        IconSlots.STACKED_MOBILE_ICON,
        IconSlots.STACKED_MOBILE_TYPE,
        IconSlots.SINGLE_MOBILE_SIM1,
        IconSlots.SINGLE_MOBILE_SIM2,
    )
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile private var capturedController: Any? = null
    @Volatile private var capturedHost: MobileHost? = null
    private var renderer: CellularIconRenderEngine? = null
    private var started = false
    private val pipelines = HashMap<Int, SimPipeline>()
    private var subIds: List<Int> = emptyList()
    private var airplaneMode: Boolean? = null
    private var defaultDataSubId: Int? = null
    private var wifiAvailable = false
    private var wifiSource: Any? = null
    private var wifiJob: Any? = null

    fun install(): Boolean {
        if (!configProvider().isStackedMobileActive) return false

        var installedAny = false
        val clzAdapter = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.pipeline.mobile.ui.MobileUiAdapter")
        val fldAdapterCtrl = ReflectCompat.findField(clzAdapter, "iconController")
        ReflectCompat.findFirstConstructor(clzAdapter)?.let { ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:stacked-mobile:adapter") { chain ->
                val ori = chain.proceed()
                runCatching { fldAdapterCtrl?.get(chain.thisObject) }.getOrNull()?.let {
                    capturedController = it
                    mainHandler.post { tryStart() }
                }
                ori
            }
            installedAny = true
        }

        val clzVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MobileIconsViewModel"
        )
        ReflectCompat.findFirstConstructor(clzVm)?.let { ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:stacked-mobile:vm") { chain ->
                val ori = chain.proceed()
                val scope = chain.args.firstOrNull { classes.clzCoroutineScope?.isInstance(it) == true }
                if (scope != null && chain.thisObject != null) {
                    capturedHost = MobileHost(chain.thisObject!!, scope)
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
        if (!cfg.isStackedMobileActive) return
        val controller = capturedController ?: return
        val host = capturedHost ?: return

        val clzCtrl = classes.clzStatusBarIconControllerImpl ?: return
        val fldCtx = ReflectCompat.findField(clzCtrl, "mContext") ?: return
        val context = runCatching { fldCtx.get(controller) as? Context }.getOrNull() ?: return
        SystemUiResources.ensureInitialized(context)

        val clzVm = host.viewModel.javaClass
        val fldAirplaneInteractor = ReflectCompat.findField(clzVm, "airplaneModeInteractor")
        val fldInteractor = ReflectCompat.findField(clzVm, "interactor")
        val fldMobileSubVms = ReflectCompat.findField(clzVm, "mobileSubViewModels")
        val fldReuseCache = ReflectCompat.findField(clzVm, "reuseCache")
        val metGetDefDataSubId = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MobileIconsInteractor"
            )
        ) { it.name.startsWith("getDefaultDataSubId") }
        val fldIsAirplane = ReflectCompat.findField(
            ReflectCompat.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.pipeline.airplane.domain.interactor.AirplaneModeInteractor"
            ),
            "isAirplaneMode"
        )
        val fldWifiAvailable = ReflectCompat.findField(
            ReflectCompat.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MiuiMobileIconInteractorImpl"
            ),
            "wifiAvailable"
        )
        val fldSubId = ReflectCompat.findField(
            ReflectCompat.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MobileIconViewModel"
            ),
            "subscriptionId"
        )
        val clzMiuiVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiMobileIconVMImpl"
        )
        val fldShowName = ReflectCompat.findField(clzMiuiVm, "showName")
        val fldIconInteractor = ReflectCompat.findField(clzMiuiVm, "iconInteractor")
        val fldOriginInteractor = ReflectCompat.findField(clzMiuiVm, "originIconInteractor")

        val clzIconInteractor = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MobileIconInteractor"
        )
        val metSignalLevelIcon = ReflectCompat.findFirstMethod(clzIconInteractor) { it.name == "getSignalLevelIcon" }
        val metIsDataConnected = ReflectCompat.findFirstMethod(clzIconInteractor) { it.name == "isDataConnected" }
        val metIsInService = ReflectCompat.findFirstMethod(clzIconInteractor) { it.name == "isInService" }
        val metIsRoaming = ReflectCompat.findFirstMethod(clzIconInteractor) { it.name == "isRoaming" }

        val clzCellModel = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel\$CellularTypeIconModel\$Cellular"
        )
        val fldLevel = ReflectCompat.findField(clzCellModel, "level")
        val fldNumLevels = ReflectCompat.findField(clzCellModel, "numberOfLevels")

        val airplaneFlow = runCatching { fldAirplaneInteractor?.get(host.viewModel)?.let { fldIsAirplane?.get(it) } }.getOrNull() ?: return
        val defSubFlow = runCatching { fldInteractor?.get(host.viewModel)?.let { metGetDefDataSubId?.invoke(it) } }.getOrNull() ?: return
        val subsFlow = runCatching { fldMobileSubVms?.get(host.viewModel) }.getOrNull() ?: return
        @Suppress("UNCHECKED_CAST")
        val reuseCache = runCatching { fldReuseCache?.get(host.viewModel) as? Map<Int, Any> }.getOrNull() ?: return

        started = true
        SysUiIconsExecutor.execute(
            tag = "PRELOAD_STACKED_MOBILE_SVG",
            backgroundTask = { runCatching { CellularIconRenderEngine.prepare(SystemUiResources.status_bar_icon_height, cfg) }.getOrNull() },
            runOnMain = true,
            onResult = { engine ->
                renderer = engine
                publishAndRender(controller, context)
            }
        )

        flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Boolean>(classes).of(airplaneFlow)) { value ->
            mainHandler.post { airplaneMode = value; publishAndRender(controller, context) }
        }
        flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Int>(classes).of(defSubFlow)) { value ->
            mainHandler.post { defaultDataSubId = value; publishAndRender(controller, context) }
        }
        flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<List<Any?>>(classes).of(subsFlow)) { vms ->
            mainHandler.post {
                subIds = vms.mapNotNull { vm -> runCatching { vm?.let { fldSubId?.get(it) as? Int } }.getOrNull() }.take(2)
                val currentVms = subIds.mapNotNull { subId ->
                    reuseCache[subId]?.let { tripleCompat.getThird(it) }?.let { subId to it }
                }.toMap()
                val it = pipelines.iterator()
                while (it.hasNext()) {
                    val (id, p) = it.next()
                    if (p.viewModel !== currentVms[id]) {
                        p.jobs.forEach(flowCompat::cancelJob)
                        it.remove()
                    }
                }
                currentVms.forEach { (id, vm) ->
                    if (pipelines.containsKey(id)) return@forEach
                    val showName = runCatching { fldShowName?.get(vm) }.getOrNull() ?: return@forEach
                    val miuiInteractor = runCatching { fldIconInteractor?.get(vm) }.getOrNull() ?: return@forEach
                    val originInteractor = runCatching { fldOriginInteractor?.get(vm) }.getOrNull() ?: return@forEach
                    val pipeline = SimPipeline(id, vm, miuiInteractor, fldWifiAvailable)
                    pipelines[id] = pipeline
                    pipeline.jobs += flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<String>(classes).of(showName)) { v ->
                        mainHandler.post { pipeline.networkType = v; publishAndRender(controller, context) }
                    }
                    runCatching { metSignalLevelIcon?.invoke(originInteractor) }.getOrNull()?.let { flow ->
                        pipeline.jobs += flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Any?>(classes).of(flow)) { model ->
                            mainHandler.post {
                                pipeline.signalLevel = if (clzCellModel?.isInstance(model) == true) {
                                    val lv = runCatching { fldLevel?.get(model) as? Int }.getOrNull()
                                    val total = runCatching { fldNumLevels?.get(model) as? Int }.getOrNull()
                                    if (lv == null || total == null || total <= 0) SignalLevel.NO_SERVICE
                                    else if (lv <= 0) SignalLevel(0)
                                    else if (lv >= total) SignalLevel.MAX_LEVEL
                                    else SignalLevel(((lv * SignalLevel.MAX_LEVEL.value) / total.toFloat()).roundToInt())
                                } else SignalLevel.NO_SERVICE
                                publishAndRender(controller, context)
                            }
                        }
                    }
                    runCatching { metIsDataConnected?.invoke(originInteractor) }.getOrNull()?.let { flow ->
                        pipeline.jobs += flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Boolean>(classes).of(flow)) { v ->
                            mainHandler.post { pipeline.isDataConnected = v; publishAndRender(controller, context) }
                        }
                    }
                    runCatching { metIsInService?.invoke(originInteractor) }.getOrNull()?.let { flow ->
                        pipeline.jobs += flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Boolean>(classes).of(flow)) { v ->
                            mainHandler.post { pipeline.isInService = v; publishAndRender(controller, context) }
                        }
                    }
                    runCatching { metIsRoaming?.invoke(originInteractor) }.getOrNull()?.let { flow ->
                        pipeline.jobs += flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Boolean>(classes).of(flow)) { v ->
                            mainHandler.post { pipeline.isRoaming = v; publishAndRender(controller, context) }
                        }
                    }
                }
                val newWifiSource = subIds.getOrNull(0)?.let(pipelines::get)?.wifiFlow
                    ?: subIds.getOrNull(1)?.let(pipelines::get)?.wifiFlow
                if (newWifiSource !== wifiSource) {
                    flowCompat.cancelJob(wifiJob)
                    wifiSource = newWifiSource
                    wifiAvailable = false
                    if (newWifiSource != null) {
                        wifiJob = flowCompat.collectFlow(host.scope, ReadonlyStateFlowCompat<Boolean>(classes).of(newWifiSource)) { avail ->
                            mainHandler.post { wifiAvailable = avail; publishAndRender(controller, context) }
                        }
                    }
                }
                publishAndRender(controller, context)
            }
        }
    }

    private fun publishAndRender(controller: Any, context: Context) {
        val cfg = configProvider()
        val engine = renderer ?: return
        val airplane = airplaneMode ?: return
        val dataSubId = defaultDataSubId ?: return
        val sim1 = subIds.getOrNull(0)?.let(pipelines::get)?.snapshot() ?: SimConnectionInfo(subId = -1)
        val sim2 = subIds.getOrNull(1)?.let(pipelines::get)?.snapshot() ?: SimConnectionInfo(subId = -1)
        val icons = computeStates(cfg, airplane, dataSubId, wifiAvailable, sim1, sim2)
        slots.forEachIndexed { idx, slot ->
            val icon = engine.getIcon(context, icons[idx])
            val visible = icon != null && updateSlotIcon(controller, context, slot, icon)
            iconControllerCompat.setIconVisibility(controller, slot, visible)
        }
    }

    private fun updateSlotIcon(controller: Any, context: Context, slot: String, newIcon: Icon): Boolean {
        val fldIconList = ReflectCompat.findField(classes.clzStatusBarIconControllerImpl, "mStatusBarIconList") ?: return false
        val metHandleSet = ReflectCompat.findFirstMethod(classes.clzStatusBarIconControllerImpl) { it.name == "handleSet" } ?: return false
        val iconList = runCatching { fldIconList.get(controller) }.getOrNull() ?: return false
        val metGetHolder = ReflectCompat.findMethod(
            iconList.javaClass,
            "getIconHolder",
            Int::class.javaPrimitiveType!!,
            String::class.java
        ) ?: return false
        var holder = runCatching { metGetHolder.invoke(iconList, 0, slot) }.getOrNull()
        if (holder == null) {
            iconControllerCompat.setIcon(controller, null, slot, SystemUiResources.stat_sys_signal_0)
            holder = runCatching { metGetHolder.invoke(iconList, 0, slot) }.getOrNull() ?: return false
        }
        val sbIcon = runCatching { ReflectCompat.findField(holder.javaClass, "icon")?.get(holder) }.getOrNull() ?: return false
        val fldRealIcon = ReflectCompat.findField(sbIcon.javaClass, "icon") ?: return false
        val fldPkg = ReflectCompat.findField(sbIcon.javaClass, "pkg")
        val modulePkg = runCatching { module.getModuleApplicationInfo().packageName }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: SystemUiIconsConstants.MODULE_PACKAGE
        runCatching { fldPkg?.set(sbIcon, modulePkg) }
            .onFailure { tr -> Log.w(SystemUiIconsConstants.TAG, "Failed to set pkg for $slot: ${tr.message}", tr) }
        runCatching { fldRealIcon.set(sbIcon, newIcon) }
            .onFailure { tr ->
                Log.w(SystemUiIconsConstants.TAG, "Failed to set bitmap icon for $slot: ${tr.message}", tr)
                return false
            }
        runCatching { metHandleSet.invoke(controller, slot, holder) }
            .onFailure { tr ->
                Log.w(SystemUiIconsConstants.TAG, "handleSet failed for $slot: ${tr.message}", tr)
                return false
            }
        return true
    }

    internal companion object {
        fun computeStates(
            config: SystemUiIconsConfig,
            airplane: Boolean,
            defaultDataSubId: Int,
            wifiAvailable: Boolean,
            sim1: SimConnectionInfo,
            sim2: SimConnectionInfo
        ): List<CellularIconState> {
            val showStacked = config.stackedMobileIconSlot != 4
            val showStandalone = config.stackedMobileTypeSlot != 4
            val showSim1 = config.singleMobileSim1Slot in 1..3
            val showSim2 = config.singleMobileSim2Slot in 1..3

            val stacked = with(IconStateMappers) {
                when {
                    airplane || !showStacked -> CellularIconState.None
                    sim1.signalLevel.isAbsent && sim2.signalLevel.isAbsent -> CellularIconState.None
                    sim1.signalLevel.isAbsent -> sim2.toSingleSignal(config.stackedSmallTypeShowOnStacked, config.stackedSmallTypeShowRoaming)
                    sim2.signalLevel.isAbsent -> sim1.toSingleSignal(config.stackedSmallTypeShowOnStacked, config.stackedSmallTypeShowRoaming)
                    else -> createDualStackedSignal(
                        sim1, sim2, defaultDataSubId,
                        config.stackedSmallTypeShowOnStacked, config.stackedSmallTypeShowRoaming
                    )
                }
            }
            val dataSim = when (defaultDataSubId) {
                sim1.subId -> sim1
                sim2.subId -> sim2
                else -> SimConnectionInfo(subId = -1)
            }
            val standalone = if (
                !airplane && showStandalone && !dataSim.signalLevel.isAbsent &&
                dataSim.networkType.isNotBlank() &&
                (!wifiAvailable || !config.stackedLargeTypeHideWifi) &&
                (dataSim.isDataConnected || !config.stackedLargeTypeHideDisconnect)
            ) CellularIconState.StandaloneNetType(dataSim.networkType) else CellularIconState.None

            val single1 = with(IconStateMappers) {
                if (!airplane && showSim1 && !sim1.signalLevel.isAbsent) {
                    sim1.toSingleSignal(config.stackedSmallTypeShowOnSingle, config.stackedSmallTypeShowRoaming)
                } else CellularIconState.None
            }
            val single2 = with(IconStateMappers) {
                if (!airplane && showSim2 && !sim2.signalLevel.isAbsent) {
                    sim2.toSingleSignal(config.stackedSmallTypeShowOnSingle, config.stackedSmallTypeShowRoaming)
                } else CellularIconState.None
            }
            return listOf(stacked, standalone, single1, single2)
        }
    }
}
