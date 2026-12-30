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
import android.os.Handler
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.IconControllerCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SysUiIconsExecutor
import dev.lackluster.mihelper.hook.rules.systemui.compat.SystemUiResources
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.WeakHashMap

/**
 * Port of upstream `CompoundIcon.kt`.
 * Combines location, alarm, zen/DND, and mute/vibrate indicators into a single priority slot.
 */
internal class CompoundIconHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val iconControllerCompat: IconControllerCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private val stateStore = ReflectCompat.ExtraStore<CompoundIconVM>()
    private val vmMap = WeakHashMap<Any, CompoundIconVM>()

    private val clzPolicy by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.PhoneStatusBarPolicy")
    }
    private val fldIconController by lazy {
        ReflectCompat.findField(clzPolicy, "mIconController", searchSuper = true)
    }
    private val fldControllerContext by lazy {
        ReflectCompat.findField(classes.clzStatusBarIconControllerImpl, "mContext", searchSuper = true)
    }
    private fun ensureResourcesForController(iconController: Any?, fallbackContext: Context? = null) {
        val ctx = fallbackContext
            ?: runCatching { iconController?.let { fldControllerContext?.get(it) as? Context } }.getOrNull()
        if (ctx != null) {
            SystemUiResources.ensureInitialized(ctx)
        }
    }
    private val clzPrivacyImpl by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.privacy.MiuiPrivacyControllerImpl")
    }
    private val metIsCtaRequiredLocation by lazy {
        ReflectCompat.findFirstMethod(clzPrivacyImpl) {
            it.name == "isCTARequiredLocation" && Modifier.isStatic(it.modifiers)
        }
    }

    fun install(): Boolean {
        if (!configProvider().isCompoundIconActive) return false

        var installedAny = false
        val fldZenVisible = ReflectCompat.findField(clzPolicy, "mZenVisible", searchSuper = true)

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.phone.PhoneStatusBarPolicy\$\$ExternalSyntheticLambda3"
        )?.let { cls ->
            val fldClassId = ReflectCompat.findFieldByType(cls, { it == Int::class.javaPrimitiveType })
            val fldPolicy = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.phone.PhoneStatusBarPolicy")
            ReflectCompat.findFirstMethod(cls) { it.name == "accept" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:compound:zen") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isCompoundIconActive && runCatching { fldClassId?.get(chain.thisObject) }.getOrNull() == 0) {
                        val policy = runCatching { fldPolicy?.get(chain.thisObject) }.getOrNull()
                        val zenVisible = runCatching { fldZenVisible?.get(policy) as? Boolean }.getOrNull() == true
                        val iconController = runCatching { policy?.let { fldIconController?.get(it) } }.getOrNull()
                        if (iconController != null) {
                            ensureResourcesForController(iconController)
                            getOrPutVm(iconController).setDnd(zenVisible, iconController)
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarPolicy")?.let { cls ->
            val fldMuteVisible = ReflectCompat.findField(cls, "mMuteVisible", searchSuper = true)
            val fldMuteIconResId = ReflectCompat.findField(cls, "mMuteIconResId", searchSuper = true)
            val fldContext = ReflectCompat.findField(cls, "mContext", searchSuper = true)
            ReflectCompat.findFirstMethod(cls) { it.name == "updateVolumeZen" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:compound:volume-zen") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isCompoundIconActive) {
                        SystemUiResources.ensureInitialized(runCatching { fldContext?.get(chain.thisObject) as? Context }.getOrNull())
                        val iconController = runCatching { fldIconController?.get(chain.thisObject) }.getOrNull()
                        val muteIconRes = runCatching { fldMuteIconResId?.get(chain.thisObject) as? Int }.getOrNull()
                        val mute = runCatching { fldMuteVisible?.get(chain.thisObject) as? Boolean }.getOrNull() ?: false
                        val zen = runCatching { fldZenVisible?.get(chain.thisObject) as? Boolean }.getOrNull() ?: false
                        val vibrate = SystemUiResources.stat_sys_ringer_vibrate != 0 &&
                            muteIconRes == SystemUiResources.stat_sys_ringer_vibrate
                        if (iconController != null) {
                            getOrPutVm(iconController).apply {
                                setDnd(zen, null)
                                setVolume(mute, vibrate, iconController)
                            }
                        }
                    }
                    ori
                }
                installedAny = true
            }

            val fldLocationController = ReflectCompat.findField(cls, "mLocationController", searchSuper = true)
            val clzLocImpl = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.policy.LocationControllerImpl")
            val fldActiveRequests = ReflectCompat.findField(clzLocImpl, "mAreActiveLocationRequests")
            ReflectCompat.findFirstMethod(cls) { it.name.startsWith("onLocationActiveChanged") }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:compound:location") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isCompoundIconActive && runCatching { metIsCtaRequiredLocation?.invoke(null) }.getOrNull() != true) {
                        val iconController = runCatching { fldIconController?.get(chain.thisObject) }.getOrNull()
                        val locCtrl = runCatching { fldLocationController?.get(chain.thisObject) }.getOrNull()
                        val active = runCatching { fldActiveRequests?.get(locCtrl) as? Boolean }.getOrNull() == true
                        if (iconController != null) {
                            ensureResourcesForController(iconController)
                            getOrPutVm(iconController).setLocating(active, iconController)
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        clzPrivacyImpl?.let { cls ->
            val fldContext = ReflectCompat.findField(cls, "mContext")
            val metGetMainHandler = ReflectCompat.findMethod(Context::class.java, "getMainThreadHandler", searchSuper = true)
            val fldLazyIconCtrl = ReflectCompat.findField(cls, "mStatusBarIconController")
            val clzLazy = ReflectCompat.loadClassOrNull(classLoader, "dagger.Lazy")
            val metGet = ReflectCompat.findFirstMethod(clzLazy) { it.name == "get" }
            ReflectCompat.findFirstMethod(cls) { it.name.startsWith("onLocationActiveChanged") }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:compound:cta-location") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isCompoundIconActive && runCatching { metIsCtaRequiredLocation?.invoke(null) }.getOrNull() == true) {
                        val ctx = runCatching { fldContext?.get(chain.thisObject) as? Context }.getOrNull()
                        SystemUiResources.ensureInitialized(ctx)
                        val active = chain.args.getOrNull(0) as? Boolean ?: false
                        val lazyCtrl = runCatching { fldLazyIconCtrl?.get(chain.thisObject) }.getOrNull()
                        val iconController = runCatching { lazyCtrl?.let { metGet?.invoke(it) } }.getOrNull()
                        val handler = runCatching { ctx?.let { metGetMainHandler?.invoke(it) as? Handler } }.getOrNull()
                        if (iconController != null) {
                            val task = { getOrPutVm(iconController).setLocating(active, iconController) }
                            if (handler != null) handler.post(task) else SysUiIconsExecutor.runOnMain(task)
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.PhoneStatusBarPolicy\$4")?.let { cls ->
            val fldPolicy = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.phone.PhoneStatusBarPolicy")
            ReflectCompat.findFirstMethod(cls) { it.name == "onAlarmChanged" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:compound:alarm") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().isCompoundIconActive) {
                        val alarm = chain.args.getOrNull(0) as? Boolean ?: false
                        val policy = runCatching { fldPolicy?.get(chain.thisObject) }.getOrNull()
                        val iconController = runCatching { policy?.let { fldIconController?.get(it) } }.getOrNull()
                        if (iconController != null) {
                            ensureResourcesForController(iconController)
                            getOrPutVm(iconController).setNextAlarm(alarm, iconController)
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        // Suppress unused param reference warning
        if (classes.clzStatusBarIconControllerImpl == null && !installedAny) return false
        return installedAny
    }

    private fun getOrPutVm(iconController: Any): CompoundIconVM {
        stateStore.get(iconController)?.let { return it }
        return synchronized(this) {
            vmMap.getOrPut(iconController) {
                CompoundIconVM(iconControllerCompat, configProvider(), iconController)
            }.also { stateStore.set(iconController, it) }
        }
    }

    internal class CompoundIconVM(
        private val iconControllerCompat: IconControllerCompat,
        initialConfig: SystemUiIconsConfig,
        iconController: Any?
    ) {
        private data class SlotState(var realState: Boolean = false, var enabled: Boolean = false) {
            val shouldShow: Boolean get() = realState && enabled
        }

        private var visibleSlot: String? = null
        private var slotsRegistered = false
        private var priority: List<String> = emptyList()
        private val states = mutableMapOf<String, SlotState>()

        init {
            applyConfig(initialConfig, iconController)
        }

        fun applyConfig(config: SystemUiIconsConfig, iconController: Any?) {
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_LOCATION) { SlotState() }.enabled = config.compoundIconLocation
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK) { SlotState() }.enabled = config.compoundIconAlarm
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_ZEN) { SlotState() }.enabled = config.compoundIconZen
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_MUTE) { SlotState() }.enabled = config.compoundIconVolume
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_VIBRATE) { SlotState() }.enabled = config.compoundIconVolume
            priority = config.resolveCompoundPriority()
            iconController?.let(::updateIfNeeded)
        }

        fun setLocating(enabled: Boolean, iconController: Any?) {
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_LOCATION) { SlotState() }.realState = enabled
            iconController?.let(::updateIfNeeded)
        }

        fun setNextAlarm(hasNextAlarm: Boolean, iconController: Any?) {
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK) { SlotState() }.realState = hasNextAlarm
            iconController?.let(::updateIfNeeded)
        }

        fun setDnd(enabled: Boolean, iconController: Any?) {
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_ZEN) { SlotState() }.realState = enabled
            iconController?.let(::updateIfNeeded)
        }

        fun setVolume(mute: Boolean, vibrate: Boolean, iconController: Any?) {
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_MUTE) { SlotState() }.realState = mute && !vibrate
            states.getOrPut(IconSlots.COMPOUND_ICON_REAL_VIBRATE) { SlotState() }.realState = mute && vibrate
            iconController?.let(::updateIfNeeded)
        }

        fun resolveVisibleSlot(): String =
            priority.firstOrNull { states[it]?.shouldShow == true }.orEmpty()

        private fun updateIfNeeded(iconController: Any) {
            SysUiIconsExecutor.runOnMain {
                if (!slotsRegistered) {
                    val hasAnyRes = SystemUiResources.stat_sys_gps_on != 0 ||
                        SystemUiResources.stat_sys_alarm != 0 ||
                        SystemUiResources.stat_sys_quiet_mode != 0 ||
                        SystemUiResources.stat_sys_ringer_silent != 0 ||
                        SystemUiResources.stat_sys_ringer_vibrate != 0
                    if (!hasAnyRes) return@runOnMain
                    iconControllerCompat.setIcon(iconController, null, IconSlots.COMPOUND_ICON_REAL_LOCATION, SystemUiResources.stat_sys_gps_on)
                    iconControllerCompat.setIcon(iconController, null, IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK, SystemUiResources.stat_sys_alarm)
                    iconControllerCompat.setIcon(iconController, null, IconSlots.COMPOUND_ICON_REAL_ZEN, SystemUiResources.stat_sys_quiet_mode)
                    iconControllerCompat.setIcon(iconController, null, IconSlots.COMPOUND_ICON_REAL_MUTE, SystemUiResources.stat_sys_ringer_silent)
                    iconControllerCompat.setIcon(iconController, null, IconSlots.COMPOUND_ICON_REAL_VIBRATE, SystemUiResources.stat_sys_ringer_vibrate)
                    iconControllerCompat.setIconVisibility(iconController, IconSlots.COMPOUND_ICON_REAL_LOCATION, false)
                    iconControllerCompat.setIconVisibility(iconController, IconSlots.COMPOUND_ICON_REAL_ALARM_CLOCK, false)
                    iconControllerCompat.setIconVisibility(iconController, IconSlots.COMPOUND_ICON_REAL_ZEN, false)
                    iconControllerCompat.setIconVisibility(iconController, IconSlots.COMPOUND_ICON_REAL_MUTE, false)
                    iconControllerCompat.setIconVisibility(iconController, IconSlots.COMPOUND_ICON_REAL_VIBRATE, false)
                    slotsRegistered = true
                }
                val nextSlot = resolveVisibleSlot()
                if (visibleSlot != nextSlot) {
                    visibleSlot?.takeIf { it.isNotBlank() }?.let {
                        iconControllerCompat.setIconVisibility(iconController, it, false)
                    }
                    nextSlot.takeIf { it.isNotBlank() }?.let {
                        iconControllerCompat.setIconVisibility(iconController, it, true)
                    }
                    visibleSlot = nextSlot
                }
            }
        }
    }
}
