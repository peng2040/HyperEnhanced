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

import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.MutableStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReadonlyStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SystemUiResources
import io.github.libxposed.api.XposedModule

/**
 * Port of upstream `HideUnavailableWifi`, `CustomizeWifiIconPadding`, and `WifiIcon` from `WifiIcon.kt`.
 */
internal class WifiIconHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    fun installHideUnavailableWifi(): Boolean {
        if (!configProvider().isHideUnavailableWifiActive) return false
        val clzCompanion = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.model.WifiIcon\$Companion"
        ) ?: return false
        val clzActive = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.shared.model.WifiNetworkModel\$Active"
        )
        val hiddenInstance = runCatching {
            ReflectCompat.findStaticField(
                ReflectCompat.loadClassOrNull(
                    classLoader,
                    "com.android.systemui.statusbar.pipeline.wifi.ui.model.WifiIcon\$Hidden"
                ),
                "INSTANCE"
            )?.get(null)
        }.getOrNull() ?: return false
        val method = ReflectCompat.findFirstMethod(clzCompanion) { it.name == "fromModel" } ?: return false
        ReflectCompat.hookMethod(module, method, "systemui-icons:wifi:hide-unavailable") { chain ->
            val cfg = configProvider()
            val model = chain.args.getOrNull(0)
            val hasInternet = chain.args.getOrNull(4) as? Boolean ?: false
            if (cfg.isHideUnavailableWifiActive && clzActive?.isInstance(model) == true && !hasInternet) {
                hiddenInstance
            } else {
                chain.proceed()
            }
        }
        return true
    }

    fun installPadding(): Boolean {
        if (!configProvider().isWifiPaddingActive) return false
        val clzBinder = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.binder.MiuiWifiViewBinder"
        ) ?: return false
        val method = ReflectCompat.findFirstMethod(clzBinder) {
            it.name == "bind" && it.parameterCount == 2
        } ?: return false
        ReflectCompat.hookMethod(module, method, "systemui-icons:wifi:padding") { chain ->
            val ori = chain.proceed()
            val cfg = configProvider()
            if (cfg.isWifiPaddingActive) {
                (chain.args.getOrNull(0) as? ViewGroup)?.let { root ->
                    SystemUiResources.ensureInitialized(root.context)
                    if (SystemUiResources.wifi_group != 0) {
                        root.findViewById<View>(SystemUiResources.wifi_group)?.setPaddingRelative(
                            ReflectCompat.dpToPx(cfg.wifiPaddingStartDp, root.context),
                            root.paddingTop,
                            ReflectCompat.dpToPx(cfg.wifiPaddingEndDp, root.context),
                            root.paddingBottom
                        )
                    }
                }
            }
            ori
        }
        return true
    }

    fun installDetails(): Boolean {
        if (!configProvider().isWifiDetailActive) return false
        val clzVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.viewmodel.WifiViewModel"
        ) ?: return false
        val clzHidden = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.ui.model.WifiIcon\$Hidden"
        )
        val hiddenInstance = runCatching {
            ReflectCompat.findStaticField(clzHidden, "INSTANCE")?.get(null)
        }.getOrNull()
        val clzActive = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.shared.model.WifiNetworkModel\$Active"
        )
        val clzCarrierMerged = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.shared.model.WifiNetworkModel\$CarrierMerged"
        )
        val fldWifiExt = ReflectCompat.findField(clzActive, "ext")
        val clzMiuiWifiExt = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.pipeline.MiuiWifiExt")
        val fldMeteredHint = ReflectCompat.findField(clzMiuiWifiExt, "meteredHint")
        val fldActualStandard = ReflectCompat.findField(clzMiuiWifiExt, "wifiStandard")
        val fldActivity = ReflectCompat.findField(clzVm, "activityInOutRes")
        val fldStandard = ReflectCompat.findField(clzVm, "wifiStandard")
        val fldIcon = ReflectCompat.findField(clzVm, "wifiIcon")
        val fldInoutLeft = ReflectCompat.findField(clzVm, "inoutLeft")
        val clzInteractor = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.wifi.domain.interactor.WifiInteractorImpl"
        )
        val fldNetwork = ReflectCompat.findField(clzInteractor, "wifiNetwork")

        val clzSlaveUtils = ReflectCompat.loadClassOrNull(classLoader, "com.miui.utils.SlaveWifiUtils")
        val metGetSlaveUtils = ReflectCompat.findFirstMethod(clzSlaveUtils) {
            it.name == "getInstance" && it.parameterCount == 1
        }
        val metGetSlaveInfo = ReflectCompat.findFirstMethod(clzSlaveUtils) {
            it.name == "getWifiSlaveConnectionInfo" && it.parameterCount == 0
        }
        val metGetWifiStandard = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(classLoader, "android.net.wifi.WifiInfo")
        ) { it.name == "getWifiStandard" && it.parameterCount == 0 }

        val ctor = ReflectCompat.findFirstConstructor(clzVm) ?: return false
        ReflectCompat.hookConstructor(module, ctor, "systemui-icons:wifi:details") { chain ->
            val ori = chain.proceed()
            val self = chain.thisObject ?: return@hookConstructor ori
            val cfg = configProvider()
            if (!cfg.isWifiDetailActive) return@hookConstructor ori

            val scope = chain.args.firstOrNull { classes.clzCoroutineScope?.isInstance(it) == true } ?: return@hookConstructor ori
            val context = chain.args.firstOrNull { it is Context } as? Context
            val interactor = chain.args.firstOrNull { clzInteractor?.isInstance(it) == true }
            val networkFlow = runCatching { interactor?.let { fldNetwork?.get(it) } }.getOrNull()

            val oriIconFlow = runCatching { fldIcon?.get(self) }.getOrNull()
            if (cfg.customWifiEnabled && hiddenInstance != null && fldIcon != null) {
                val srcIcon = oriIconFlow
                if (srcIcon != null) {
                    val proxyIcon = MutableStateFlowCompat<Any?>(classes, hiddenInstance)
                    flowCompat.combineFlows(
                        scope,
                        ReadonlyStateFlowCompat<Any?>(classes).of(srcIcon), null,
                        MutableStateFlowCompat(classes, true), true,
                        proxyIcon
                    ) { _, _ -> hiddenInstance }
                    proxyIcon.toReadonlyStateFlow()?.let { runCatching { fldIcon.set(self, it) } }
                }
            }

            if (cfg.hideWifiActivity && fldActivity != null) {
                val srcActivity = runCatching { fldActivity.get(self) }.getOrNull()
                if (srcActivity != null) {
                    val proxyActivity = MutableStateFlowCompat(classes, 0)
                    flowCompat.combineFlows(
                        scope,
                        ReadonlyStateFlowCompat<Int>(classes).of(srcActivity), 0,
                        MutableStateFlowCompat(classes, true), true,
                        proxyActivity
                    ) { _, _ -> 0 }
                    proxyActivity.toReadonlyStateFlow()?.let { runCatching { fldActivity.set(self, it) } }
                }
            }

            val hideStandard = cfg.wifiStandardMode == 1
            if (cfg.wifiActivityRight && hideStandard && !cfg.hideWifiActivity && fldInoutLeft != null) {
                val srcLeft = runCatching { fldInoutLeft.get(self) }.getOrNull()
                if (srcLeft != null) {
                    val proxyLeft = MutableStateFlowCompat(classes, false)
                    flowCompat.combineFlows(
                        scope,
                        ReadonlyStateFlowCompat<Boolean>(classes).of(srcLeft), false,
                        MutableStateFlowCompat(classes, true), true,
                        proxyLeft
                    ) { _, _ -> false }
                    proxyLeft.toReadonlyStateFlow()?.let { runCatching { fldInoutLeft.set(self, it) } }
                }
            }

            if (cfg.wifiStandardMode in 1..3 && fldStandard != null) {
                val srcStd = runCatching { fldStandard.get(self) }.getOrNull()
                val srcIcon = oriIconFlow
                if (srcStd != null && srcIcon != null && networkFlow != null) {
                    val mapping = cfg.parseWifiStandardMap()
                    val proxyStd = MutableStateFlowCompat(classes, 0)
                    flowCompat.combineFlows(
                        scope,
                        ReadonlyStateFlowCompat<Int>(classes).of(srcStd), 0,
                        ReadonlyStateFlowCompat<Any?>(classes).of(srcIcon), null,
                        ReadonlyStateFlowCompat<Any?>(classes).of(networkFlow), null,
                        proxyStd
                    ) { original, icon, network ->
                        when {
                            cfg.wifiStandardMode == 1 -> 0
                            clzHidden?.isInstance(icon) == true || clzCarrierMerged?.isInstance(network) == true -> 0
                            else -> {
                                val actual = if (clzActive?.isInstance(network) == true) {
                                    val ext = runCatching { fldWifiExt?.get(network) }.getOrNull()
                                    if (ext == null || runCatching { fldMeteredHint?.get(ext) as? Boolean }.getOrNull() == true) 0
                                    else runCatching { fldActualStandard?.get(ext) as? Int }.getOrNull() ?: 0
                                } else {
                                    val slaveUtils = runCatching { context?.let { metGetSlaveUtils?.invoke(null, it) } }.getOrNull()
                                    val slaveInfo = runCatching { slaveUtils?.let { metGetSlaveInfo?.invoke(it) } }.getOrNull()
                                    runCatching { slaveInfo?.let { metGetWifiStandard?.invoke(it) as? Int } }.getOrNull() ?: 0
                                }
                                mapWifiStandard(cfg.wifiStandardMode, mapping, actual)
                            }
                        }
                    }
                    proxyStd.toReadonlyStateFlow()?.let { runCatching { fldStandard.set(self, it) } }
                }
            }
            ori
        }
        return true
    }

    internal companion object {
        fun mapWifiStandard(mode: Int, customMap: IntArray, oriStandard: Int): Int = when (mode) {
            0 -> oriStandard
            1 -> 0
            2 -> if (oriStandard in 4..8) oriStandard else 0
            3 -> if (oriStandard in 4..8 && customMap.size == 5) {
                customMap[oriStandard - 4].takeUnless { it == -1 } ?: 0
            } else 0
            else -> oriStandard
        }
    }
}
