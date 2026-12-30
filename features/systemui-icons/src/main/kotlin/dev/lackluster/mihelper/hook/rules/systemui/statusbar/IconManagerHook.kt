/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of XiaomiHelper project
 * Copyright (C) 2023 HowieHChen, howie.dev@outlook.com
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

import android.view.ViewGroup
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.MutableStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import io.github.libxposed.api.XposedModule
import java.util.WeakHashMap

/**
 * Port of upstream `IconManager.kt`.
 * Manages status bar & control center block lists, custom icon order, auto-reorder,
 * and slot registration for compound, stacked mobile, and custom Wi-Fi icons.
 */
internal class IconManagerHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class FlowSnapshot(
        val isStatusBar: Boolean,
        val iconManager: Any?,
        var disposableHandle: Any? = null
    )

    private val flowMap = WeakHashMap<ViewGroup, FlowSnapshot>()
    private var oriRightBlockList: List<String> = emptyList()
    private var oriControlCenterBlockList: List<String> = emptyList()

    private val statusBarBlockListFlow by lazy { MutableStateFlowCompat<MutableList<String>>(classes, mutableListOf()) }
    private val controlCenterBlockListFlow by lazy { MutableStateFlowCompat<MutableList<String>>(classes, mutableListOf()) }

    private val clzMiuiStatusIconContainer by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.MiuiStatusIconContainer")
    }
    private val metSetIgnoredSlots by lazy {
        ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setIgnoredSlots" }
    }
    private val clzIconManager by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.IconManager")
    }
    private val metSetBlockList by lazy {
        ReflectCompat.findFirstMethod(clzIconManager) { it.name == "setBlockList" }
    }

    @Suppress("UNCHECKED_CAST")
    fun install(): Boolean {
        val config = configProvider()
        if (!config.isIconManagerActive) return false

        var runtimeHookInstalled = false
        val clzUtils = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiIconManagerUtils")
        val fldRightBlockList = ReflectCompat.findStaticField(clzUtils, "RIGHT_BLOCK_LIST")
        val fldCcBlockList = ReflectCompat.findStaticField(clzUtils, "CONTROL_CENTER_BLOCK_LIST")

        oriRightBlockList = runCatching { (fldRightBlockList?.get(null) as? List<String>)?.toList() }.getOrNull().orEmpty()
        oriControlCenterBlockList = runCatching { (fldCcBlockList?.get(null) as? List<String>)?.toList() }.getOrNull().orEmpty()

        val (statusBarBlockList, controlCenterBlockList) = computeBlockLists(config, oriRightBlockList, oriControlCenterBlockList)

        statusBarBlockListFlow.setValue(statusBarBlockList)
        controlCenterBlockListFlow.setValue(controlCenterBlockList)

        // Updating static block lists alone is NOT sufficient to report IconManager as healthy;
        // only runtime hooks on SystemUI containers/viewmodels count toward runtimeHookInstalled.
        if (fldRightBlockList != null) {
            runCatching { fldRightBlockList.set(null, statusBarBlockList) }
        }
        if (fldCcBlockList != null) {
            runCatching { fldCcBlockList.set(null, controlCenterBlockList) }
        }

        // StatusBarIconList ordering & custom slots
        val clzIconList = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.StatusBarIconList")
        val fldSlots = ReflectCompat.findField(clzIconList, "mSlots")
        val clzSlot = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.StatusBarIconList\$Slot")
        val ctorSlot = ReflectCompat.findFirstConstructor(clzSlot) {
            it.parameterCount == 1 && it.parameterTypes[0] == String::class.java
        }
        val clzFactory = ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.dagger.CentralSurfacesDependenciesModule_ProvideStatusBarIconListFactory"
        )
        ReflectCompat.findFirstMethod(clzFactory) { it.name == "provideStatusBarIconList" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:icon-list") { chain ->
                val ori = chain.proceed()
                val latest = configProvider()
                if (latest.isIconManagerActive && fldSlots != null && ctorSlot != null && ori != null) {
                    val (latestSbBlock, _) = computeBlockLists(latest, oriRightBlockList, oriControlCenterBlockList)
                    val ordered = computeAllSlots(latest, latestSbBlock)
                    val oriSlots = runCatching { fldSlots.get(ori) as? ArrayList<Any?> }.getOrNull()
                    if (oriSlots != null && ordered.isNotEmpty()) {
                        oriSlots.clear()
                        ordered.forEach { slotName ->
                            runCatching { ctorSlot.newInstance(slotName) }.getOrNull()?.let(oriSlots::add)
                        }
                    }
                }
                ori
            }
            runtimeHookInstalled = true
        }

        // ControlCenterFakeStatusIcons
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.controlcenter.phone.widget.ControlCenterFakeStatusIcons")?.let { cls ->
            val fldDelegate = ReflectCompat.findField(cls, "delegate")
            val clzDelegate = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.controlcenter.header.CcFakeStatusBarIcons")
            val fldStatusIcons = ReflectCompat.findField(clzDelegate, "statusIcons")
            val fldIconManager = ReflectCompat.findField(clzDelegate, "iconManager")
            ReflectCompat.findFirstMethod(cls) { it.name == "onAttachedToWindow" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:cc-fake") { chain ->
                    val ori = chain.proceed()
                    val delegate = runCatching { fldDelegate?.get(chain.thisObject) }.getOrNull()
                    val statusIcons = runCatching { fldStatusIcons?.get(delegate) as? ViewGroup }.getOrNull()
                    val iconManager = runCatching { fldIconManager?.get(delegate) }.getOrNull()
                    if (statusIcons != null && iconManager != null) {
                        bindFlow(statusIcons, iconManager, isStatusBar = true)
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        // KeyguardStatusBarViewController
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.KeyguardStatusBarViewController")?.let { cls ->
            val fldStatusIcons = ReflectCompat.findField(classes.clzMiuiKeyguardStatusBarView, "mStatusIconContainer", searchSuper = true)
            val fldTintedIconManager = ReflectCompat.findField(classes.clzMiuiKeyguardStatusBarView, "mTintedIconManager")
            val fldView = ReflectCompat.findField(cls, "mView", searchSuper = true)
            ReflectCompat.findFirstMethod(cls) { it.name == "onViewAttached" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:keyguard") { chain ->
                    val ori = chain.proceed()
                    val view = runCatching { fldView?.get(chain.thisObject) }.getOrNull()
                    val statusIcons = runCatching { fldStatusIcons?.get(view) as? ViewGroup }.getOrNull()
                    val iconManager = runCatching { fldTintedIconManager?.get(view) }.getOrNull()
                    if (statusIcons != null && iconManager != null) {
                        bindFlow(statusIcons, iconManager, isStatusBar = true)
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        // MiuiPhoneStatusBarView
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView")?.let { cls ->
            val fldStatusIcons = ReflectCompat.findField(cls, "mStatusBarStatusIcons")
            val fldDarkIconManager = ReflectCompat.findField(cls, "mDarkIconManager")
            ReflectCompat.findFirstMethod(cls) { it.name == "setDarkIconManager" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:phone-sb-set") { chain ->
                    val ori = chain.proceed()
                    val statusIcons = runCatching { fldStatusIcons?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                    val iconManager = runCatching { fldDarkIconManager?.get(chain.thisObject) }.getOrNull()
                    if (statusIcons != null && iconManager != null) {
                        bindFlow(statusIcons, iconManager, isStatusBar = true)
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
            ReflectCompat.findFirstMethod(cls) { it.name == "updateCutoutLocation" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:phone-sb-cutout") { chain ->
                    val ori = chain.proceed()
                    val latest = configProvider()
                    if (latest.isIconManagerActive) {
                        val statusIcons = runCatching { fldStatusIcons?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                        val iconManager = runCatching { fldDarkIconManager?.get(chain.thisObject) }.getOrNull()
                        val blockList = statusBarBlockListFlow.getValue()
                        if (statusIcons != null && iconManager != null && blockList != null) {
                            runCatching { metSetBlockList?.invoke(iconManager, blockList) }
                            runCatching { metSetIgnoredSlots?.invoke(statusIcons, blockList) }
                        }
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        // HomeStatusBarViewModelImpl
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.pipeline.shared.ui.viewmodel.HomeStatusBarViewModelImpl")?.let { cls ->
            val fldIconBlockList = ReflectCompat.findField(cls, "iconBlockList")
            ReflectCompat.findFirstConstructor(cls)?.let { ctor ->
                ReflectCompat.hookConstructor(module, ctor, "systemui-icons:icon-manager:home-vm") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isIconManagerActive && fldIconBlockList != null) {
                        statusBarBlockListFlow.toReadonlyStateFlow()?.let { flow ->
                            runCatching { fldIconBlockList.set(chain.thisObject, flow) }
                        }
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        // ControlCenterStatusBarIcon
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.controlcenter.phone.widget.ControlCenterStatusBarIcon")?.let { cls ->
            val fldDelegate = ReflectCompat.findField(cls, "delegate")
            val clzDelegate = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.controlcenter.header.CcStatusBarIcons")
            val fldStatusIcons = ReflectCompat.findField(clzDelegate, "statusIcons")
            val fldIconManager = ReflectCompat.findField(clzDelegate, "iconManager")
            ReflectCompat.findFirstMethod(cls) { it.name == "onAttachedToWindow" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:cc-sb") { chain ->
                    val ori = chain.proceed()
                    val delegate = runCatching { fldDelegate?.get(chain.thisObject) }.getOrNull()
                    val statusIcons = runCatching { fldStatusIcons?.get(delegate) as? ViewGroup }.getOrNull()
                    val iconManager = runCatching { fldIconManager?.get(delegate) }.getOrNull()
                    if (statusIcons != null && iconManager != null) {
                        bindFlow(statusIcons, iconManager, isStatusBar = false)
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        // MiuiQSHeaderView
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.qs.MiuiQSHeaderView")?.let { cls ->
            val fldStatusIcons = ReflectCompat.findField(cls, "mStatusIconContainer")
            val fldIconManager = ReflectCompat.findField(cls, "mIconManager")
            listOf("setDependency", "applyVisibility").forEach { methodName ->
                ReflectCompat.findFirstMethod(cls) { it.name == methodName }?.let { method ->
                    ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:qs-$methodName") { chain ->
                        val ori = chain.proceed()
                        val statusIcons = runCatching { fldStatusIcons?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                        val iconManager = runCatching { fldIconManager?.get(chain.thisObject) }.getOrNull()
                        if (statusIcons != null && iconManager != null) {
                            bindFlow(statusIcons, iconManager, isStatusBar = false)
                        }
                        ori
                    }
                    runtimeHookInstalled = true
                }
            }
            ReflectCompat.findFirstMethod(cls) { it.name == "onAttachedToWindow" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:icon-manager:qs-attach") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isIconManagerActive) {
                        val statusIcons = runCatching { fldStatusIcons?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                        val iconManager = runCatching { fldIconManager?.get(chain.thisObject) }.getOrNull()
                        val blockList = controlCenterBlockListFlow.getValue()
                        if (statusIcons != null && iconManager != null && blockList != null) {
                            runCatching { metSetBlockList?.invoke(iconManager, blockList) }
                            runCatching { metSetIgnoredSlots?.invoke(statusIcons, blockList) }
                        }
                    }
                    ori
                }
                runtimeHookInstalled = true
            }
        }

        return runtimeHookInstalled
    }

    private fun bindFlow(container: ViewGroup, iconManager: Any, isStatusBar: Boolean) {
        synchronized(this) {
            val existing = flowMap[container]
            if (existing?.iconManager === iconManager) return
            existing?.disposableHandle?.let(flowCompat::dispose)
            val sourceFlow = if (isStatusBar) statusBarBlockListFlow else controlCenterBlockListFlow
            val handle = flowCompat.viewCollectFlow(container, flowCompat.mainDispatcher, sourceFlow) { list ->
                runCatching { metSetBlockList?.invoke(iconManager, list) }
                runCatching { metSetIgnoredSlots?.invoke(container, list) }
            }
            flowMap[container] = FlowSnapshot(isStatusBar, iconManager, handle)
        }
    }

    internal companion object {
        fun handleIcon(
            mode: Int,
            slot: String,
            statusBarList: MutableList<String>,
            controlList: MutableList<String>
        ) {
            when (mode) {
                1 -> {
                    statusBarList.remove(slot)
                    controlList.remove(slot)
                }
                2 -> {
                    statusBarList.remove(slot)
                    if (slot !in controlList) controlList.add(slot)
                }
                3 -> {
                    if (slot !in statusBarList) statusBarList.add(slot)
                    controlList.remove(slot)
                }
                4 -> {
                    if (slot !in statusBarList) statusBarList.add(slot)
                    if (slot !in controlList) controlList.add(slot)
                }
            }
        }

        fun computeBlockLists(
            config: SystemUiIconsConfig,
            oriStatusBar: List<String>,
            oriControlCenter: List<String>
        ): Pair<MutableList<String>, MutableList<String>> {
            val sbList = oriStatusBar.toMutableList()
            val ccList = oriControlCenter.toMutableList()

            config.slotOverrides().forEach { (slot, mode) ->
                handleIcon(mode, slot, sbList, ccList)
            }
            SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS.forEach { slot ->
                handleIcon(config.compoundIconMode, slot, sbList, ccList)
            }
            handleIcon(config.stackedMobileIconSlot, IconSlots.STACKED_MOBILE_ICON, sbList, ccList)
            handleIcon(config.stackedMobileTypeSlot, IconSlots.STACKED_MOBILE_TYPE, sbList, ccList)
            val sim1Mode = if (config.singleMobileSim1Slot == 0) 4 else config.singleMobileSim1Slot
            val sim2Mode = if (config.singleMobileSim2Slot == 0) 4 else config.singleMobileSim2Slot
            handleIcon(sim1Mode, IconSlots.SINGLE_MOBILE_SIM1, sbList, ccList)
            handleIcon(sim2Mode, IconSlots.SINGLE_MOBILE_SIM2, sbList, ccList)
            val wifiCustomMode = if (config.customWifiIconSlot == 0) 1 else config.customWifiIconSlot
            handleIcon(wifiCustomMode, IconSlots.CUSTOM_WIFI_SIGNAL, sbList, ccList)

            config.resolveLeftSlots().forEach { slot ->
                if (slot !in sbList) sbList.add(slot)
            }
            return sbList to ccList
        }

        fun computeAllSlots(
            config: SystemUiIconsConfig,
            statusBarBlockList: List<String>
        ): List<String> {
            val base = when (config.iconPositionMode) {
                1 -> SystemUiIconsConstants.STATUS_BAR_ICONS_SWAP
                2 -> config.iconPositionCustom.mapNotNull { entry ->
                    val parts = entry.split(':')
                    if (parts.size == 2) {
                        parts[0].trim().toIntOrNull()?.let { order -> order to parts[1].trim() }
                    } else null
                }.sortedBy { it.first }.map { it.second }.takeIf { it.isNotEmpty() }
                    ?: SystemUiIconsConstants.STATUS_BAR_ICONS_DEFAULT
                else -> SystemUiIconsConstants.STATUS_BAR_ICONS_DEFAULT
            }
            val slotsList = base.toMutableList()
            if (IconSlots.COMPOUND_ICON_STUB !in slotsList) {
                val zenIndex = slotsList.indexOf(IconSlots.ZEN).coerceAtLeast(0)
                slotsList.add(zenIndex, IconSlots.COMPOUND_ICON_STUB)
            }
            if (IconSlots.STACKED_MOBILE_ICON !in slotsList) {
                val mobileIndex = slotsList.indexOf(IconSlots.MOBILE).coerceAtLeast(0)
                slotsList.addAll(
                    mobileIndex,
                    listOf(
                        IconSlots.STACKED_MOBILE_TYPE,
                        IconSlots.STACKED_MOBILE_ICON,
                        IconSlots.SINGLE_MOBILE_SIM1,
                        IconSlots.SINGLE_MOBILE_SIM2,
                    )
                )
            }
            if (IconSlots.CUSTOM_WIFI_SIGNAL !in slotsList) {
                val wifiIndex = slotsList.indexOf(IconSlots.WIFI)
                if (wifiIndex >= 0) {
                    slotsList.add(wifiIndex + 1, IconSlots.CUSTOM_WIFI_SIGNAL)
                }
            }
            val leftSlots = config.resolveLeftSlots()
            if (leftSlots.isNotEmpty()) {
                slotsList.sortByDescending { it in leftSlots }
            }
            val stubIndex = slotsList.indexOf(IconSlots.COMPOUND_ICON_STUB)
            if (stubIndex >= 0) {
                slotsList.addAll(stubIndex, SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS)
                slotsList.removeAt(stubIndex + SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS.size)
            }
            return if (config.iconPositionAutoReorder) {
                val stackedMobileSlots = setOf(
                    IconSlots.STACKED_MOBILE_TYPE,
                    IconSlots.STACKED_MOBILE_ICON,
                    IconSlots.SINGLE_MOBILE_SIM1,
                    IconSlots.SINGLE_MOBILE_SIM2,
                )
                slotsList.sortedBy { (it !in statusBarBlockList) || (it in stackedMobileSlots) }
            } else {
                slotsList
            }
        }
    }
}
