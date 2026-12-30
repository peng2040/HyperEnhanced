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

import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.BatteryStyle
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Port of upstream `BatteryIndicatorStyle.kt` and `BatteryIndicator.kt`.
 */
internal class BatteryIndicatorHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class ViewStyle(val selectedStyle: Int, val realStyle: Int)

    private val viewStyles = WeakHashMap<View, ViewStyle>()
    private val undoMap = WeakHashMap<View, MutableList<() -> Unit>>()

    fun installStyle(): Boolean {
        val config = configProvider()
        if (!config.isBatteryStyleActive) return false
        val clzMeter = classes.clzMiuiBatteryMeterView ?: return false

        var installedAny = false
        val fldLayoutTag = ReflectCompat.findField(clzMeter, "mLayoutFromTag")
        val fldDigitalView = ReflectCompat.findField(clzMeter, "mBatteryDigitalView")
        val fldPercentContainer = ReflectCompat.findField(clzMeter, "mBatteryPercentContainer")
        val fldToAod = ReflectCompat.findField(clzMeter, "mToAod")

        ReflectCompat.findFirstMethod(clzMeter) { it.name == "setLayoutFromTag" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:battery:style-tag") { chain ->
                val ori = chain.proceed()
                val latest = configProvider()
                val view = chain.thisObject as? View ?: return@hookMethod ori
                if (!latest.isBatteryStyleActive) return@hookMethod ori

                val isCc = runCatching { fldLayoutTag?.get(view) as? Int }.getOrNull() ==
                    BatteryStyle.TAG_POSITION_CONTROL_CENTER
                val style = if (isCc) latest.batteryStyleCc else latest.batteryStyleBar
                if (style != BatteryStyle.DEFAULT) {
                    synchronized(viewStyles) {
                        viewStyles[view] = ViewStyle(style, mapToRealStyle(style, allowLine = !isCc))
                    }
                }
                if (style == BatteryStyle.TEXT_ONLY) {
                    val digitalView = runCatching { fldDigitalView?.get(view) as? ViewGroup }.getOrNull()
                    val percentContainer = runCatching { fldPercentContainer?.get(view) as? ViewGroup }.getOrNull()
                    if (digitalView != null && percentContainer != null && percentContainer.childCount > 0) {
                        val children = List(percentContainer.childCount) { index -> percentContainer.getChildAt(index) }
                        digitalView.removeAllViews()
                        percentContainer.removeAllViews()
                        val params = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        digitalView.addView(
                            LinearLayout(digitalView.context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                layoutDirection = View.LAYOUT_DIRECTION_LTR
                                layoutParams = params
                                children.forEachIndexed { index, child -> addView(child, index, params) }
                            },
                            params
                        )
                        view.requestLayout()
                    }
                }
                if (style == BatteryStyle.HIDDEN) {
                    view.visibility = View.GONE
                }
                ori
            }
            installedAny = true
        }

        ReflectCompat.findFirstMethod(clzMeter) { it.name == "onBatteryStyleChanged" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:battery:style-changed") { chain ->
                val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                val style = synchronized(viewStyles) { viewStyles[view] } ?: return@hookMethod chain.proceed()
                if (!configProvider().isBatteryStyleActive || chain.args.isEmpty()) return@hookMethod chain.proceed()
                val args = chain.args.toTypedArray()
                args[0] = style.realStyle
                if (style.selectedStyle == BatteryStyle.TEXT_ONLY) {
                    runCatching { fldToAod?.set(view, false) }
                }
                chain.proceed(args)
            }
            installedAny = true
        }

        if (config.batteryStyleBar == BatteryStyle.HIDDEN || config.batteryStyleCc == BatteryStyle.HIDDEN) {
            ReflectCompat.findFirstMethod(clzMeter) { it.name.startsWith("updateVisibility") }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:battery:visibility") { chain ->
                    val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                    val style = synchronized(viewStyles) { viewStyles[view] }
                    if (configProvider().isBatteryStyleActive && style?.selectedStyle == BatteryStyle.HIDDEN) {
                        null
                    } else {
                        chain.proceed()
                    }
                }
                installedAny = true
            }
        }
        return installedAny
    }

    fun installDetail(): Boolean {
        val initial = configProvider()
        if (!initial.isBatteryDetailActive) return false
        val clzMeter = classes.clzMiuiBatteryMeterView ?: return false

        var installedAny = false
        val clzHollow = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView"
        )
        val fldMarkView = ReflectCompat.findField(clzMeter, "mBatteryPercentMarkView")
        val fldPercentView = ReflectCompat.findField(clzMeter, "mBatteryPercentView")
        val fldChargingView = ReflectCompat.findField(clzMeter, "mBatteryChargingView")
        val fldTextPaint = ReflectCompat.findField(clzHollow, "textPaint")
        val fldHollowPaint = ReflectCompat.findField(clzHollow, "hollowTextPaint")

        clzMeter.declaredConstructors.forEachIndexed { index, ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:battery:capture-$index") { chain ->
                val ori = chain.proceed()
                val view = chain.thisObject as? View
                if (view != null) {
                    view.post {
                        val cfg = configProvider()
                        if (cfg.isBatteryDetailActive) {
                            restore(view)
                            applyMeterAppearance(view, cfg, fldMarkView, fldPercentView, fldChargingView)
                        }
                    }
                }
                ori
            }
            installedAny = true
        }

        val meterMethods = listOfNotNull(
            ReflectCompat.findMethod(clzMeter, "updateAll"),
            ReflectCompat.findMethod(clzMeter, "onChanged", Boolean::class.javaPrimitiveType!!)
        )
        for (method in meterMethods) {
            ReflectCompat.hookMethod(module, method, "systemui-icons:battery:detail-${method.name}") { chain ->
                val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                restore(view)
                val ori = chain.proceed()
                val cfg = configProvider()
                if (cfg.isBatteryDetailActive) {
                    applyMeterAppearance(view, cfg, fldMarkView, fldPercentView, fldChargingView)
                }
                ori
            }
            installedAny = true
        }

        ReflectCompat.findMethod(clzHollow, "updateResources")?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:battery:hollow-res") { chain ->
                val view = chain.thisObject as? View ?: return@hookMethod chain.proceed()
                restore(view)
                val ori = chain.proceed()
                val cfg = configProvider()
                if (cfg.isBatteryDetailActive && cfg.batteryCustomPercentInSize) {
                    val sizePx = ReflectCompat.dpToPxFloat(cfg.batteryPercentInSizeDp, view.context)
                    val undo = undoList(view)
                    listOfNotNull(
                        runCatching { fldTextPaint?.get(view) as? Paint }.getOrNull(),
                        runCatching { fldHollowPaint?.get(view) as? Paint }.getOrNull()
                    ).forEach { paint ->
                        val ref = WeakReference(paint)
                        val oldSize = paint.textSize
                        undo += { ref.get()?.let { p -> if (p.textSize == sizePx) p.textSize = oldSize } }
                        paint.textSize = sizePx
                    }
                    view.invalidate()
                }
                ori
            }
            installedAny = true
        }
        return installedAny
    }

    private fun applyMeterAppearance(
        view: View,
        cfg: SystemUiIconsConfig,
        fldMark: java.lang.reflect.Field?,
        fldPercent: java.lang.reflect.Field?,
        fldCharging: java.lang.reflect.Field?
    ) {
        val undo = undoList(view)
        if (cfg.batteryCustomPadding) {
            val start = ReflectCompat.dpToPx(cfg.batteryPaddingStartDp, view.context)
            val end = ReflectCompat.dpToPx(cfg.batteryPaddingEndDp, view.context)
            val oldStart = view.paddingStart
            val oldEnd = view.paddingEnd
            val top = view.paddingTop
            val bottom = view.paddingBottom
            val ref = WeakReference(view)
            undo += { ref.get()?.setPaddingRelative(oldStart, top, oldEnd, bottom) }
            view.setPaddingRelative(start, top, end, bottom)
        }
        if (cfg.batteryHideChargeOut) {
            runCatching { fldCharging?.get(view) as? View }.getOrNull()?.let { charging ->
                val params = charging.layoutParams
                if (params != null) {
                    val w = params.width
                    val h = params.height
                    val ref = WeakReference(charging)
                    undo += {
                        ref.get()?.let { v ->
                            if (v.layoutParams === params) {
                                params.width = w
                                params.height = h
                                v.layoutParams = params
                            }
                        }
                    }
                    params.width = 0
                    params.height = 0
                    charging.layoutParams = params
                }
            }
        }
        val number = runCatching { fldPercent?.get(view) as? TextView }.getOrNull()
        val mark = runCatching { fldMark?.get(view) as? TextView }.getOrNull()
        val outSizePx = if (cfg.batteryCustomPercentOutSize && cfg.batteryPercentOutSizeDp > 0f) {
            ReflectCompat.dpToPxFloat(cfg.batteryPercentOutSizeDp, view.context)
        } else null
        val numberSize = number?.textSize
        val numberTypeface = number?.typeface
        if (number != null && outSizePx != null) {
            val oldSize = number.textSize
            val ref = WeakReference(number)
            undo += { ref.get()?.setTextSize(TypedValue.COMPLEX_UNIT_PX, oldSize) }
            number.setTextSize(TypedValue.COMPLEX_UNIT_PX, outSizePx)
        }
        if (mark != null) {
            when (cfg.batteryPercentMarkStyle) {
                BatteryStyle.PERCENT_MARK_DIGITAL -> {
                    val oldStart = mark.paddingStart
                    val oldTop = mark.paddingTop
                    val oldEnd = mark.paddingEnd
                    val oldBottom = mark.paddingBottom
                    val oldSize = mark.textSize
                    val oldTf = mark.typeface
                    val ref = WeakReference(mark)
                    undo += {
                        ref.get()?.let { m ->
                            m.setPaddingRelative(oldStart, oldTop, oldEnd, oldBottom)
                            m.setTextSize(TypedValue.COMPLEX_UNIT_PX, oldSize)
                            m.typeface = oldTf
                        }
                    }
                    mark.setPaddingRelative(0, 0, 0, 0)
                    (outSizePx ?: numberSize)?.let { mark.setTextSize(TypedValue.COMPLEX_UNIT_PX, it) }
                    numberTypeface?.let { mark.typeface = it }
                }
                BatteryStyle.PERCENT_MARK_HIDDEN -> {
                    val oldVis = mark.visibility
                    val ref = WeakReference(mark)
                    undo += { ref.get()?.visibility = oldVis }
                    mark.visibility = View.GONE
                }
            }
        }
    }

    private fun undoList(view: View): MutableList<() -> Unit> = synchronized(undoMap) {
        undoMap.getOrPut(view) { mutableListOf() }
    }

    private fun restore(view: View) {
        val actions = synchronized(undoMap) {
            undoMap.remove(view)?.toList()
        } ?: return
        actions.asReversed().forEach { action -> runCatching { action() } }
    }

    internal companion object {
        fun mapToRealStyle(style: Int, allowLine: Boolean): Int = when (style) {
            BatteryStyle.ICON_ONLY -> BatteryStyle.REAL_ICON_ONLY
            BatteryStyle.TEXT_IN -> BatteryStyle.REAL_TEXT_IN
            BatteryStyle.LINE -> if (allowLine) BatteryStyle.REAL_LINE else BatteryStyle.REAL_ICON_ONLY
            BatteryStyle.TEXT_OUT -> BatteryStyle.REAL_TEXT_OUT
            BatteryStyle.TEXT_ONLY -> BatteryStyle.REAL_TEXT_IN
            else -> BatteryStyle.REAL_ICON_ONLY
        }
    }
}
