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

import android.telephony.SubscriptionManager
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.MutableStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.PairCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReadonlyStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SysUiIconsExecutor
import io.github.libxposed.api.XposedModule

/**
 * Port of upstream `HideCellularIcon.kt` and `CellularIcon.kt`.
 */
internal class CellularIconHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val pairCompat: PairCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private val defDataSubIdExtra = ReflectCompat.ExtraStore<Any>()

    fun installHideCellular(): Boolean {
        if (!configProvider().isHideCellularActive) return false

        var installedAny = false
        val clzInteractor = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MobileIconsInteractorImpl"
        )
        val fldDefDataSubId = ReflectCompat.findField(clzInteractor, "defaultDataSubId")
        ReflectCompat.findFirstMethod(clzInteractor) { it.name == "getMobileConnectionInteractorForSubId" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:cellular:def-data-sub") { chain ->
                val result = chain.proceed()
                val defFlow = runCatching { fldDefDataSubId?.get(chain.thisObject) }.getOrNull()
                defDataSubIdExtra.set(result, defFlow)
                result
            }
            installedAny = true
        }

        val clzMobileVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MobileIconViewModel"
        )
        val fldSubId = ReflectCompat.findField(clzMobileVm, "subscriptionId")
        val fldIsVisible = ReflectCompat.findField(clzMobileVm, "isVisible")

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiMobileIconVMImpl\$\$ExternalSyntheticLambda0"
        )?.let { cls ->
            val fldVm = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MobileIconViewModel")
            val fldIconInteractor = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MobileIconInteractor")
            val fldScope = ReflectCompat.findFieldByTypeName(cls, "kotlinx.coroutines.internal.ContextScope")
            ReflectCompat.findFirstMethod(cls) { it.name == "invoke" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:cellular:hide-sim") { chain ->
                    val vm = runCatching { fldVm?.get(chain.thisObject) }.getOrNull()
                    val scope = runCatching { fldScope?.get(chain.thisObject) }.getOrNull()
                    val interactor = runCatching { fldIconInteractor?.get(chain.thisObject) }.getOrNull()
                    val subId = runCatching { fldSubId?.get(vm) as? Int }.getOrNull()
                    val defSubFlow = defDataSubIdExtra.get(interactor)
                    val oriVisible = runCatching { fldIsVisible?.get(vm) }.getOrNull()
                    if (vm != null && scope != null && subId != null && defSubFlow != null && oriVisible != null && fldIsVisible != null) {
                        val slotIndexFlow = MutableStateFlowCompat(classes, SubscriptionManager.getSlotIndex(subId))
                        val proxyFlow = MutableStateFlowCompat(classes, false)
                        flowCompat.combineFlows(
                            scope,
                            ReadonlyStateFlowCompat<Boolean>(classes).of(oriVisible), null,
                            ReadonlyStateFlowCompat<Int?>(classes).of(defSubFlow), null,
                            slotIndexFlow, -1,
                            proxyFlow
                        ) { visible, defSub, slot ->
                            shouldShowSim(configProvider(), visible, defSub, subId, slot)
                        }
                        proxyFlow.toReadonlyStateFlow()?.let { runCatching { fldIsVisible.set(vm, it) } }
                        if (SubscriptionManager.getSlotIndex(subId) == -1) {
                            SysUiIconsExecutor.execute(
                                tag = "CheckSlotIndex_$subId",
                                backgroundTask = {
                                    var delayMs = 200L
                                    var slot = -1
                                    repeat(8) {
                                        Thread.sleep(delayMs)
                                        slot = SubscriptionManager.getSlotIndex(subId)
                                        if (slot != -1) return@execute slot
                                        delayMs *= 2
                                    }
                                    -2
                                },
                                runOnMain = true,
                                onResult = { slotIndexFlow.setValue(it) }
                            )
                        }
                    }
                    chain.proceed()
                }
                installedAny = true
            }
        }
        return installedAny
    }

    fun installCellularDetails(): Boolean {
        if (!configProvider().isCellularDetailActive) return false

        var installedAny = false
        val clzVm = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiCellularIconVM"
        )
        val fldScope = ReflectCompat.findField(clzVm, "scope")
        val fldInOut = ReflectCompat.findField(clzVm, "inOutVisible")
        val fldType = ReflectCompat.findField(clzVm, "mobileTypeVisible")
        val fldTypeImg = ReflectCompat.findField(clzVm, "mobileTypeImageVisible")
        val fldVoWifi = ReflectCompat.findField(clzVm, "vowifiVisible")
        val fldSpeechHd = ReflectCompat.findField(clzVm, "speechHd")
        val fldVolteNoSvc = ReflectCompat.findField(clzVm, "volteNoService")
        val fldVolteGlobal = ReflectCompat.findField(clzVm, "volteVisibleGlobal")

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.MiuiMobileIconVMImpl\$\$ExternalSyntheticLambda0"
        )?.let { cls ->
            ReflectCompat.findFirstMethod(cls) { it.name == "invoke" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:cellular:details") { chain ->
                    val ori = chain.proceed()
                    val scope = runCatching { ori?.let { fldScope?.get(it) } }.getOrNull()
                    if (ori != null && scope != null && clzVm?.isInstance(ori) == true) {
                        val cfg = configProvider()
                        fun maskBool(field: java.lang.reflect.Field?, hide: Boolean) {
                            if (!hide || field == null) return
                            val src = runCatching { field.get(ori) }.getOrNull() ?: return
                            val proxy = MutableStateFlowCompat(classes, false)
                            flowCompat.combineFlows(
                                scope,
                                ReadonlyStateFlowCompat<Boolean>(classes).of(src), false,
                                MutableStateFlowCompat(classes, hide), hide,
                                proxy
                            ) { visible, pref -> !pref && visible }
                            proxy.toReadonlyStateFlow()?.let { runCatching { field.set(ori, it) } }
                        }
                        maskBool(fldInOut, cfg.isGateOpen && cfg.hideCellularActivity)
                        maskBool(fldType, cfg.isGateOpen && cfg.hideCellularType)
                        maskBool(fldTypeImg, cfg.isGateOpen && cfg.hideCellularType)
                        maskBool(fldVoWifi, cfg.isGateOpen && cfg.hideCellularVoWifi)
                        maskBool(fldSpeechHd, cfg.isGateOpen && cfg.hideCellularSpeechHd)
                        maskBool(fldVolteNoSvc, cfg.isGateOpen && cfg.hideCellularVolteNoService)
                        if (cfg.isGateOpen && cfg.hideCellularVolte && fldVolteGlobal != null) {
                            val src = runCatching { fldVolteGlobal.get(ori) }.getOrNull()
                            if (src != null) {
                                val proxy = MutableStateFlowCompat<Any?>(classes, pairCompat.create(false, false))
                                flowCompat.combineFlows(
                                    scope,
                                    ReadonlyStateFlowCompat<Any?>(classes).of(src), null,
                                    MutableStateFlowCompat(classes, true), true,
                                    proxy
                                ) { _, _ -> pairCompat.create(false, false) }
                                proxy.toReadonlyStateFlow()?.let { runCatching { fldVolteGlobal.set(ori, it) } }
                            }
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        val initial = configProvider()
        if (initial.hideCellularRoamGlobal || initial.hideCellularLargeRoam || initial.hideCellularSmallRoam) {
            val fldVisibleR2Hd1 = ReflectCompat.findField(clzVm, "visibleR2Hd1")
            val fldIsRoaming = ReflectCompat.findField(clzVm, "isRoaming")
            ReflectCompat.findFirstMethod(clzVm) { it.name == "getMobileRoamVisible" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:cellular:roam-large") { chain ->
                    val ori = chain.proceed()
                    val cfg = configProvider()
                    if (cfg.isGateOpen && (cfg.hideCellularRoamGlobal || cfg.hideCellularLargeRoam)) {
                        val scope = runCatching { fldScope?.get(chain.thisObject) }.getOrNull()
                        val r2 = runCatching { fldVisibleR2Hd1?.get(chain.thisObject) }.getOrNull()
                        val roaming = runCatching { fldIsRoaming?.get(chain.thisObject) }.getOrNull()
                        if (scope != null && r2 != null && roaming != null) {
                            return@hookMethod MutableStateFlowCompat(classes, false).toMutableStateFlow() ?: ori
                        }
                    }
                    ori
                }
                installedAny = true
            }
            ReflectCompat.findFirstMethod(clzVm) { it.name == "getSmallRoamVisible" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:cellular:roam-small") { chain ->
                    val ori = chain.proceed()
                    val cfg = configProvider()
                    if (cfg.isGateOpen && (cfg.hideCellularRoamGlobal || cfg.hideCellularSmallRoam)) {
                        return@hookMethod MutableStateFlowCompat(classes, false).toMutableStateFlow() ?: ori
                    }
                    ori
                }
                installedAny = true
            }
            if (initial.hideCellularRoamGlobal) {
                ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.policy.StatusBarIconObserver")?.let { cls ->
                    val fldRoamBlock = ReflectCompat.findField(cls, "roamSettingBlock")
                    ReflectCompat.findFirstConstructor(cls)?.let { ctor ->
                        ReflectCompat.hookConstructor(module, ctor, "systemui-icons:cellular:roam-block") { chain ->
                            val ori = chain.proceed()
                            if (configProvider().isGateOpen && configProvider().hideCellularRoamGlobal && fldRoamBlock != null) {
                                MutableStateFlowCompat(classes, true).toReadonlyStateFlow()?.let {
                                    runCatching { fldRoamBlock.set(chain.thisObject, it) }
                                }
                            }
                            ori
                        }
                        installedAny = true
                    }
                }
            }
        }
        return installedAny
    }

    internal companion object {
        fun shouldShowSim(
            config: SystemUiIconsConfig,
            oriVisible: Boolean,
            defaultDataSubId: Int?,
            subId: Int,
            slotIndex: Int
        ): Boolean {
            if (!oriVisible || !config.isGateOpen) return oriVisible
            val hideAll = config.stackedMobileEnabled
            val hideAuto = !hideAll && config.hideSimAuto
            val hideOne = hideAll || config.hideSimOne
            val hideTwo = hideAll || config.hideSimTwo
            val effective = hideAll || hideAuto || config.hideSimOne || config.hideSimTwo
            return when {
                !effective -> true
                hideAll -> false
                hideAuto -> defaultDataSubId == subId
                slotIndex == -1 -> false
                hideOne && slotIndex == 0 -> false
                hideTwo && slotIndex == 1 -> false
                else -> true
            }
        }
    }
}
