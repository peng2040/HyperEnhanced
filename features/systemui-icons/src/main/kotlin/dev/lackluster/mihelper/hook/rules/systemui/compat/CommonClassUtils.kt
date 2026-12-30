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
package dev.lackluster.mihelper.hook.rules.systemui.compat

import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * ClassLoader-scoped cache of SystemUI & Kotlin Coroutines runtime classes.
 * Replaces upstream singleton `CommonClassUtils` with explicit [ClassLoader] binding
 * so hooks never initialize classes before the gate opens.
 */
internal class CommonClassUtils(private val classLoader: ClassLoader) {
    val clzMiuiKeyguardStatusBarView by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView")
    }
    val clzMiuiBatteryMeterView by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.MiuiBatteryMeterView")
    }
    val clzStatusBarIconControllerImpl by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl")
    }
    val clzJavaAdapterKt by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.util.kotlin.JavaAdapterKt")
    }
    val clzReadonlyStateFlow by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.flow.ReadonlyStateFlow")
    }
    val clzStateFlowKt by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.flow.StateFlowKt")
    }
    val clzStateFlowImpl by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.flow.StateFlowImpl")
    }
    val clzCoroutineScope by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.CoroutineScope")
    }
    val clzEmptyCoroutineContext by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlin.coroutines.EmptyCoroutineContext")
    }
    val clzMainDispatcherLoader by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.internal.MainDispatcherLoader")
    }
    val clzPair by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlin.Pair")
    }
    val clzTriple by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlin.Triple")
    }
    val clzJob by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.Job")
    }
    val clzDisposableHandle by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "kotlinx.coroutines.DisposableHandle")
    }

    private val typefaceCache = ConcurrentHashMap<Int, Typeface>()
    private val defaultVariableFontPath: String by lazy {
        runCatching {
            val sp = Class.forName("android.os.SystemProperties")
            val get = sp.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, "ro.miui.ui.font.mi_font_path", "/system/fonts/MiSansVF.ttf") as? String)
                ?.takeIf { it.isNotBlank() }
                ?: "/system/fonts/MiSansVF.ttf"
        }.getOrDefault("/system/fonts/MiSansVF.ttf")
    }

    fun getVariableWeightTypeface(weight: Int): Typeface {
        val clamped = weight.coerceIn(1, 1000)
        return typefaceCache.getOrPut(clamped) {
            runCatching {
                Typeface.Builder(defaultVariableFontPath)
                    .setFontVariationSettings("'wght' $clamped")
                    .build()
            }.getOrNull()
                ?: runCatching { Typeface.create(Typeface.DEFAULT, clamped, false) }.getOrNull()
                ?: Typeface.DEFAULT_BOLD
        }
    }
}
