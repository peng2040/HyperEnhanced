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
package dev.lackluster.mihelper.hook.rules.systemui.statusbar

import android.net.TrafficStats
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SystemUiResources
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.ceil

/**
 * Port of upstream `NetworkSpeed` hook using HyperEnhanced's zero-dependency [ReflectCompat].
 * Supports 5 display modes (native + 4 separate upload/download styles), 3 unit formats,
 * custom sampling interval (1-6s), text scale, and variable font weights.
 */
internal class NetworkSpeedHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private class ViewState {
        var originalLayout: Pair<FrameLayout.LayoutParams, FrameLayout.LayoutParams>? = null
    }

    private data class Counters(val time: Long, val tx: Long, val rx: Long)
    private data class Speed(val tx: Long = 0L, val rx: Long = 0L)
    private data class Sample(val totalBytes: Long, val speed: Speed)

    private class Sampling {
        private val previous = WeakHashMap<Any, Counters>()
        @Volatile var latest = Speed()

        @Synchronized
        fun read(controller: Any, reset: Boolean): Sample? {
            val time = SystemClock.elapsedRealtime()
            val totalTx = TrafficStats.getTotalTxBytes()
            val totalRx = TrafficStats.getTotalRxBytes()
            if (totalTx < 0L || totalRx < 0L) {
                previous.remove(controller)
                return null
            }
            val tx = (totalTx - TrafficStats.getTxBytes("lo").coerceAtLeast(0L)).coerceAtLeast(0L)
            val rx = (totalRx - TrafficStats.getRxBytes("lo").coerceAtLeast(0L)).coerceAtLeast(0L)
            val last = previous.put(controller, Counters(time, tx, rx))
            val speed = if (reset || last == null || time <= last.time) {
                Speed()
            } else {
                val elapsed = time - last.time
                Speed(
                    tx = (tx - last.tx).coerceAtLeast(0L) * 1000L / elapsed,
                    rx = (rx - last.rx).coerceAtLeast(0L) * 1000L / elapsed
                )
            }
            return Sample(tx + rx, speed)
        }
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val views = WeakHashMap<View, ViewState>()
    private val sampling = Sampling()
    private val sampleToken = Any()

    private val viewClass by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.NetworkSpeedView")
    }
    private val fldNumberText by lazy { ReflectCompat.findField(viewClass, "mNetworkSpeedNumberText") }
    private val fldUnitText by lazy { ReflectCompat.findField(viewClass, "mNetworkSpeedUnitText") }
    private val fldVisibleByController by lazy { ReflectCompat.findField(viewClass, "mVisibleByController") }
    private val fldBlocked by lazy { ReflectCompat.findField(viewClass, "mBlocked") }
    private val metUpdateResources by lazy { findViewMethod(viewClass, "updateResources") }
    private val metUpdateNetworkSpeed by lazy { findViewMethod(viewClass, "updateNetworkSpeed") }
    private val metGetNetworkSpeedWidth by lazy { findViewMethod(viewClass, "getNetworkSpeedWidth") }

    fun install(): Boolean {
        val cfg = configProvider()
        if (!cfg.isNetworkSpeedActive) return false

        var installedAny = false
        if (cfg.isNetSpeedViewActive) {
            installedAny = installViewHooks() || installedAny
        }
        if (cfg.isNetSpeedSamplingActive) {
            installedAny = installSamplingHooks() || installedAny
        }
        return installedAny
    }

    private fun remember(view: View): ViewState = synchronized(views) { views.getOrPut(view, ::ViewState) }

    private fun knownViews(): List<View> = synchronized(views) { views.keys.toList() }

    private fun installViewHooks(): Boolean {
        val clz = viewClass ?: return false
        var installed = false

        clz.declaredConstructors.forEachIndexed { idx, ctor ->
            ctor.isAccessible = true
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:net-speed:ctor-$idx") { chain ->
                val ori = chain.proceed()
                (chain.thisObject as? View)?.let { view ->
                    SystemUiResources.ensureInitialized(view.context)
                    remember(view)
                }
                ori
            }
            installed = true
        }

        findViewMethod(clz, "onFinishInflate")?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:net-speed:inflate") { chain ->
                val ori = chain.proceed()
                (chain.thisObject as? View)?.let { view ->
                    SystemUiResources.ensureInitialized(view.context)
                    remember(view)
                }
                ori
            }
            installed = true
        }

        metUpdateResources?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:net-speed:resources") { chain ->
                val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                val cfg = configProvider()
                val state = remember(view)
                restoreLayout(view, state)
                val ori = chain.proceed()
                if (cfg.isNetSpeedViewActive) {
                    SystemUiResources.ensureInitialized(view.context)
                    applyAppearance(view, state, cfg)
                    if (state.originalLayout != null) {
                        renderSplitText(view, state, cfg, sampling.latest)
                    }
                }
                ori
            }
            installed = true
        }

        metUpdateNetworkSpeed?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:net-speed:text") { chain ->
                val ori = chain.proceed()
                val view = chain.thisObject as? View ?: return@hookMethod ori
                val cfg = configProvider()
                if (cfg.isNetSpeedSeparate) {
                    val state = remember(view)
                    if (state.originalLayout == null) {
                        SystemUiResources.ensureInitialized(view.context)
                        applyAppearance(view, state, cfg)
                    }
                    renderSplitText(view, state, cfg, sampling.latest)
                }
                ori
            }
            installed = true
        }

        metGetNetworkSpeedWidth?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:net-speed:width") { chain ->
                val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                val cfg = configProvider()
                if (!cfg.isNetSpeedSeparate || remember(view).originalLayout == null) {
                    return@hookMethod chain.proceed()
                }
                val padding = view.paddingStart + view.paddingEnd
                if (view.width != padding) return@hookMethod view.width
                val number = runCatching { fldNumberText?.get(view) as? TextView }.getOrNull()
                    ?: return@hookMethod chain.proceed()
                val unit = runCatching { fldUnitText?.get(view) as? TextView }.getOrNull()
                    ?: return@hookMethod chain.proceed()
                val tx = number.paint.measureText(formatSpeed(0L, true, cfg.netSpeedMode, cfg.netSpeedUnitMode) + " ")
                val rx = unit.paint.measureText(formatSpeed(0L, false, cfg.netSpeedMode, cfg.netSpeedUnitMode) + " ")
                padding + ceil(maxOf(tx, rx)).toInt()
            }
            installed = true
        }

        return installed
    }

    private fun applyAppearance(view: View, state: ViewState, cfg: SystemUiIconsConfig) {
        val number = runCatching { fldNumberText?.get(view) as? TextView }.getOrNull() ?: return
        val unit = runCatching { fldUnitText?.get(view) as? TextView }.getOrNull() ?: return
        val scale = cfg.netSpeedScale.coerceIn(0.5f, 1.5f)
        if (cfg.isNetSpeedSeparate) {
            val numberLayout = number.layoutParams as? FrameLayout.LayoutParams ?: return
            val unitLayout = unit.layoutParams as? FrameLayout.LayoutParams ?: return
            val textAppResId = SystemUiResources.textAppearanceStatusBarNetWorkSpeedNumber
            if (metUpdateNetworkSpeed == null || textAppResId == 0) return
            state.originalLayout = numberLayout to unitLayout
            val translation = ReflectCompat.dpToPxFloat(4f, view.context) * scale
            val weight = if (cfg.netSpeedCustomSeparateWeight) cfg.netSpeedSeparateWeight else null
            styleSplitLine(number, numberLayout, -translation, textAppResId, weight)
            styleSplitLine(unit, unitLayout, translation, textAppResId, weight)
        } else {
            if (cfg.netSpeedCustomNumberWeight) {
                number.typeface = classes.getVariableWeightTypeface(cfg.netSpeedNumberWeight)
            }
            if (cfg.netSpeedCustomUnitWeight) {
                unit.typeface = classes.getVariableWeightTypeface(cfg.netSpeedUnitWeight)
            }
            number.translationY *= scale
            unit.translationY *= scale
        }
        if (scale != 1.0f) {
            number.setTextSize(TypedValue.COMPLEX_UNIT_PX, number.textSize * scale)
            unit.setTextSize(TypedValue.COMPLEX_UNIT_PX, unit.textSize * scale)
        }
    }

    private fun styleSplitLine(
        text: TextView,
        layout: FrameLayout.LayoutParams,
        translation: Float,
        textAppearanceResId: Int,
        weight: Int?
    ) {
        val oriColor = text.textColors
        text.setTextAppearance(textAppearanceResId)
        text.translationY = translation
        text.layoutParams = FrameLayout.LayoutParams(layout).apply {
            width = FrameLayout.LayoutParams.WRAP_CONTENT
            height = FrameLayout.LayoutParams.WRAP_CONTENT
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        text.setTextColor(oriColor)
        weight?.let { text.typeface = classes.getVariableWeightTypeface(it) }
    }

    private fun restoreLayout(view: View, state: ViewState) {
        val (numberLp, unitLp) = state.originalLayout ?: return
        state.originalLayout = null
        runCatching { (fldNumberText?.get(view) as? TextView)?.layoutParams = numberLp }.getOrNull()
        runCatching { (fldUnitText?.get(view) as? TextView)?.layoutParams = unitLp }.getOrNull()
    }

    private fun renderSplitText(view: View, state: ViewState, cfg: SystemUiIconsConfig, speed: Speed) {
        if (state.originalLayout == null) return
        val visible = runCatching { fldVisibleByController?.get(view) as? Boolean }.getOrNull()
        val blocked = runCatching { fldBlocked?.get(view) as? Boolean }.getOrNull()
        if (visible == false || blocked == true) return
        val number = runCatching { fldNumberText?.get(view) as? TextView }.getOrNull() ?: return
        val unit = runCatching { fldUnitText?.get(view) as? TextView }.getOrNull() ?: return
        val tx = formatSpeed(speed.tx, true, cfg.netSpeedMode, cfg.netSpeedUnitMode)
        val rx = formatSpeed(speed.rx, false, cfg.netSpeedMode, cfg.netSpeedUnitMode)
        val txText = "$tx "
        val rxText = "$rx "
        if (!TextUtils.equals(number.text, txText)) number.text = txText
        if (!TextUtils.equals(unit.text, rxText)) unit.text = rxText
        val description = "$tx $rx"
        if (!TextUtils.equals(view.contentDescription, description)) view.contentDescription = description
    }

    private fun installSamplingHooks(): Boolean {
        val controllerClass = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.NetworkSpeedController"
        ) ?: return false
        val fldBgHandler = ReflectCompat.findField(controllerClass, "mBgHandler") ?: return false
        val handlerType = fldBgHandler.type
        if (!Handler::class.java.isAssignableFrom(handlerType)) return false

        val handlerClass = if (handlerType != Handler::class.java) {
            handlerType
        } else {
            (1..9).firstNotNullOfOrNull { suffix ->
                ReflectCompat.loadClassOrNull(classLoader, "${controllerClass.name}\$$suffix")
                    ?.takeIf { Handler::class.java.isAssignableFrom(it) }
            } ?: return false
        }

        val handleMessage = ReflectCompat.findFirstMethod(handlerClass) {
            it.name == "handleMessage" &&
                it.parameterCount == 1 &&
                it.parameterTypes[0] == Message::class.java
        } ?: return false

        val fldOwner = ReflectCompat.findFieldByType(handlerClass, { it == controllerClass }) ?: return false
        val fldTextHandler = ReflectCompat.findField(controllerClass, "mHandler") ?: return false
        val fldLastTime = ReflectCompat.findField(controllerClass, "mLastTime")
        val fldTotalBytes = ReflectCompat.findField(controllerClass, "mTotalBytes")
        val fldStatusBarHidden = ReflectCompat.findField(controllerClass, "mIsStatusBarHidden")
        val fldNetworkSpeedState = ReflectCompat.findField(controllerClass, "mNetworkSpeedState")
        val fldStateVisible = fldNetworkSpeedState?.type?.let { ReflectCompat.findField(it, "visible") }

        fun isHidden(controller: Any): Boolean {
            if (runCatching { fldStatusBarHidden?.get(controller) as? Boolean }.getOrNull() == true) return true
            val stateObj = runCatching { fldNetworkSpeedState?.get(controller) }.getOrNull() ?: return false
            return runCatching { fldStateVisible?.get(stateObj) as? Boolean }.getOrNull() == false
        }

        ReflectCompat.hookMethod(module, handleMessage, "systemui-icons:net-speed:sample") { chain ->
            val cfg = configProvider()
            val msg = chain.args.getOrNull(0) as? Message
            if (!cfg.isNetSpeedSamplingActive || msg?.what != SAMPLE_MESSAGE) {
                return@hookMethod chain.proceed()
            }
            val handler = chain.thisObject as? Handler ?: return@hookMethod chain.proceed()
            val controller = runCatching { fldOwner.get(handler) }.getOrNull() ?: return@hookMethod chain.proceed()
            if (handler !== runCatching { fldBgHandler.get(controller) }.getOrNull()) {
                return@hookMethod chain.proceed()
            }
            val delivery = runCatching { fldTextHandler.get(controller) as? Handler }.getOrNull()
                ?: return@hookMethod chain.proceed()
            if (isHidden(controller)) return@hookMethod null

            val lastNative = runCatching { fldLastTime?.get(controller) as? Long }.getOrNull()
            val sample = runCatching { sampling.read(controller, lastNative == 0L) }.getOrNull()
                ?: return@hookMethod chain.proceed()
            if (isHidden(controller)) return@hookMethod null

            runCatching { fldLastTime?.set(controller, System.currentTimeMillis()) }.getOrNull()
            runCatching { fldTotalBytes?.set(controller, sample.totalBytes) }.getOrNull()
            val speed = sample.speed
            delivery.obtainMessage(UPDATE_TEXT_MESSAGE, speed.tx + speed.rx).sendToTarget()

            handler.removeMessages(SAMPLE_MESSAGE, sampleToken)
            if (!isHidden(controller) && !handler.hasMessages(SAMPLE_MESSAGE)) {
                val delayMs = cfg.netSpeedRefreshSeconds.takeIf { it in 1..6 }?.times(1000L)
                    ?: NATIVE_SAMPLE_INTERVAL_MS
                handler.sendMessageDelayed(handler.obtainMessage(SAMPLE_MESSAGE, sampleToken), delayMs)
                if (isHidden(controller)) handler.removeMessages(SAMPLE_MESSAGE, sampleToken)
            }

            if (cfg.isNetSpeedSeparate) {
                mainHandler.post {
                    val latest = configProvider()
                    if (latest.isNetSpeedSeparate && !isHidden(controller)) {
                        sampling.latest = speed
                        knownViews().forEach { view ->
                            if (view.isAttachedToWindow) {
                                renderSplitText(view, remember(view), latest, speed)
                            }
                        }
                    }
                }
            }
            null
        }
        return true
    }

    private fun findViewMethod(cls: Class<*>?, name: String): Method? =
        ReflectCompat.findFirstMethod(cls) {
            (it.name == name || it.name.startsWith("$name$")) && it.parameterCount == 0
        }

    internal companion object {
        private const val SAMPLE_MESSAGE = 200001
        private const val UPDATE_TEXT_MESSAGE = 100004
        private const val NATIVE_SAMPLE_INTERVAL_MS = 4000L

        fun formatSpeed(bytesPerSecond: Long, upload: Boolean, mode: Int, unitMode: Int): String {
            val speed = bytesPerSecond.coerceAtLeast(0L) / 1024.0f
            val unitMega = speed > 999.0f
            val number = if (unitMega) speed / 1024.0f else speed
            val arrow = when (mode) {
                2 -> if (upload) "↑" else "↓"
                3 -> if (upload) "▲" else "▼"
                4 -> if (speed == 0.0f) {
                    if (upload) "△" else "▽"
                } else {
                    if (upload) "▲" else "▼"
                }
                else -> null
            }
            return buildString {
                append(
                    when {
                        number < 10.0f -> String.format(Locale.US, "%.2f", number)
                        number < 100.0f -> String.format(Locale.US, "%.1f", number)
                        else -> String.format(Locale.US, "%.0f", number)
                    }
                )
                append(if (unitMega) "M" else "K")
                when (unitMode) {
                    1 -> append("B")
                    2 -> append("B/s")
                }
                arrow?.let(::append)
            }
        }
    }
}
