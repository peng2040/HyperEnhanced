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

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.util.Log
import android.widget.ImageView
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/**
 * Port of upstream `StatusBarIconTint.kt`.
 * Forces tinting on custom bitmap status bar icons (`pkg = com.hyper.enhanced`) so they
 * automatically invert between dark and light backgrounds, including Control Center headers.
 */
internal class StatusBarIconTintHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val configProvider: () -> SystemUiIconsConfig
) {
    fun install(): Boolean {
        val initial = configProvider()
        if (!initial.isStackedMobileActive && !initial.isCustomWifiActive) return false

        val clzIconView = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.StatusBarIconView"
        )
        if (clzIconView == null) {
            Log.w(SystemUiIconsConstants.TAG, "StatusBarIconView not found; icon tint hook skipped")
            return false
        }
        val fldSlot = ReflectCompat.findField(clzIconView, "mSlot")
        val fldDecorColor = ReflectCompat.findField(clzIconView, "mDecorColor")
        val metSetDecorColor = ReflectCompat.findMethod(
            clzIconView,
            "setDecorColor",
            Int::class.javaPrimitiveType!!
        )
        val clzDarkExt = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.DarkIconDispatcherExt"
        )
        val metGetTint = ReflectCompat.findFirstMethod(clzDarkExt) { m ->
            m.name == "getTint" &&
                m.parameterCount == 3 &&
                Modifier.isStatic(m.modifiers)
        }
        if (fldSlot == null || metGetTint == null) {
            Log.w(
                SystemUiIconsConstants.TAG,
                "StatusBarIconTint targets incomplete: slot=${fldSlot != null}, getTint=${metGetTint != null}"
            )
            return false
        }

        var installedAny = false

        ReflectCompat.findFirstMethod(clzIconView) { it.name == "updateLightDarkTint" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:tint:update-light-dark") { chain ->
                val ori = chain.proceed()
                val cfg = configProvider()
                if (!cfg.isStackedMobileActive && !cfg.isCustomWifiActive) return@hookMethod ori
                val iconView = chain.thisObject as? ImageView ?: return@hookMethod ori
                val slot = runCatching { fldSlot.get(iconView) as? String }.getOrNull()
                if (!shouldTintSlot(slot)) return@hookMethod ori
                val tint = runCatching {
                    metGetTint.invoke(null, chain.args.getOrNull(0), iconView, chain.args.getOrNull(2)) as? Int
                }.getOrNull() ?: return@hookMethod ori
                iconView.colorFilter = BlendModeColorFilter(tint, BlendMode.SRC_IN)
                runCatching { metSetDecorColor?.invoke(iconView, tint) }
                ori
            }
            installedAny = true
        } ?: Log.w(SystemUiIconsConstants.TAG, "StatusBarIconView.updateLightDarkTint not found")

        // Re-apply stored decorColor after updateIconColor(), which clears colorFilter when signal levels update.
        ReflectCompat.findFirstMethod(clzIconView) { it.name == "updateIconColor" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:tint:update-icon-color") { chain ->
                val ori = chain.proceed()
                val cfg = configProvider()
                if (!cfg.isStackedMobileActive && !cfg.isCustomWifiActive) return@hookMethod ori
                val iconView = chain.thisObject as? ImageView ?: return@hookMethod ori
                val slot = runCatching { fldSlot.get(iconView) as? String }.getOrNull()
                if (!shouldTintSlot(slot)) return@hookMethod ori
                val decorColor = runCatching { fldDecorColor?.get(iconView) as? Int }.getOrNull() ?: 0
                if (decorColor != 0) {
                    iconView.colorFilter = BlendModeColorFilter(decorColor, BlendMode.SRC_IN)
                }
                ori
            }
            installedAny = true
        } ?: Log.w(SystemUiIconsConstants.TAG, "StatusBarIconView.updateIconColor not found")

        return installedAny
    }

    internal companion object {
        val CUSTOM_TINT_SLOTS: Set<String> = setOf(
            IconSlots.STACKED_MOBILE_ICON,
            IconSlots.STACKED_MOBILE_TYPE,
            IconSlots.SINGLE_MOBILE_SIM1,
            IconSlots.SINGLE_MOBILE_SIM2,
            IconSlots.CUSTOM_WIFI_SIGNAL
        )

        fun shouldTintSlot(slot: String?): Boolean = slot != null && slot in CUSTOM_TINT_SLOTS
    }
}
