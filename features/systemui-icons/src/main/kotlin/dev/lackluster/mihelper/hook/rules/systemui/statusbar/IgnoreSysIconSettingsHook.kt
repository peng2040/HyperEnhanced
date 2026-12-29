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

import android.os.Handler
import android.os.Looper
import android.os.Message
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.MutableStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.WeakHashMap

/**
 * Port of upstream `IgnoreSysIconSettings.kt`.
 * Overrides system status bar icon hide settings, privacy prompt dot/hidden mode,
 * and network speed visibility setting messages.
 */
internal class IgnoreSysIconSettingsHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class Snapshot(
        val ignoreSystem: Boolean,
        val privacy: Int,
        val networkSpeed: Int
    )

    private data class ObserverEntry(
        val oriFlow: MutableStateFlowCompat<String>,
        val proxyFlow: MutableStateFlowCompat<String>
    )

    private val observers = WeakHashMap<Any, ObserverEntry>()
    private val networkSpeedControllers = WeakHashMap<Any, Unit>()
    private val configFlow by lazy { MutableStateFlowCompat<Snapshot>(classes, currentSnapshot()) }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun currentSnapshot(): Snapshot {
        val c = configProvider()
        return Snapshot(
            ignoreSystem = c.isGateOpen && c.ignoreSysSettings,
            privacy = if (c.isGateOpen) c.privacyPromptMode else 0,
            networkSpeed = if (c.isGateOpen) c.slotNetSpeed else 0
        )
    }

    fun install(): Boolean {
        val initial = configProvider()
        if (!initial.isIgnoreSysSettingsActive) return false

        var installedAny = false
        val clzObserver = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.policy.StatusBarIconObserver")
        val metLoad = ReflectCompat.findFirstMethod(clzObserver) { it.name == "loadStatusBarIcon" }

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.policy.StatusBarIconObserver\$statusBarIconObserver\$1"
        )?.let { cls ->
            val fldObserver = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.policy.StatusBarIconObserver")
            ReflectCompat.findFirstMethod(cls) { it.name == "onChange" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:ignore-sys:on-change") { chain ->
                    val observer = runCatching { fldObserver?.get(chain.thisObject) }.getOrNull()
                    val oriFlow = synchronized(this@IgnoreSysIconSettingsHook) { observer?.let { observers[it] }?.oriFlow }
                    if (oriFlow != null) {
                        val loaded = runCatching { metLoad?.invoke(observer) as? String }.getOrNull()
                        if (loaded != null) {
                            oriFlow.setValue(loaded)
                            return@hookMethod null
                        }
                    }
                    chain.proceed()
                }
                installedAny = true
            }
        }

        clzObserver?.let { cls ->
            val fldStatusBarIconShow = ReflectCompat.findField(cls, "statusBarIconShow")
            ReflectCompat.findFirstConstructor(cls)?.let { ctor ->
                ReflectCompat.hookConstructor(module, ctor, "systemui-icons:ignore-sys:observer-ctor") { chain ->
                    val ori = chain.proceed()
                    val oriFlowRaw = runCatching { fldStatusBarIconShow?.get(chain.thisObject) }.getOrNull()
                    val scope = chain.args.firstOrNull { classes.clzCoroutineScope?.isInstance(it) == true }
                    val self = chain.thisObject
                    if (self != null && oriFlowRaw != null && scope != null && fldStatusBarIconShow != null) {
                        val oriFlow = MutableStateFlowCompat<String>(classes).of(oriFlowRaw)
                        val proxyFlow = MutableStateFlowCompat(classes, "")
                        configFlow.setValue(currentSnapshot())
                        flowCompat.combineFlows(
                            scope,
                            oriFlow, null,
                            configFlow, currentSnapshot(),
                            proxyFlow
                        ) { raw, cfg ->
                            val set = if (cfg.ignoreSystem) mutableSetOf() else raw.split(',').toMutableSet()
                            if (cfg.privacy != 0) set.add("privacy")
                            if (cfg.networkSpeed == 4) set.add(IconSlots.NETWORK_SPEED)
                            set.filter { it.isNotEmpty() }.joinToString(",")
                        }
                        proxyFlow.real?.let { runCatching { fldStatusBarIconShow.set(self, it) } }
                        synchronized(this@IgnoreSysIconSettingsHook) {
                            observers[self] = ObserverEntry(oriFlow, proxyFlow)
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        // Privacy prompt hidden mode
        if (initial.privacyPromptMode == 2) {
            ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiHomePrivacyController")?.let { cls ->
                ReflectCompat.findFirstMethod(cls) { it.name == "onPromptInfoChanged" }?.let { method ->
                    ReflectCompat.hookMethod(module, method, "systemui-icons:ignore-sys:privacy") { chain ->
                        if (configProvider().isGateOpen && configProvider().privacyPromptMode == 2 && chain.args.isNotEmpty()) {
                            val args = chain.args.toTypedArray()
                            args[0] = null
                            chain.proceed(args)
                        } else {
                            chain.proceed()
                        }
                    }
                    installedAny = true
                }
            }
        }

        // NetworkSpeedController message override
        if (initial.ignoreSysSettings) {
            if (installNetworkSpeedHooks()) installedAny = true
        }
        return installedAny
    }

    private fun installNetworkSpeedHooks(): Boolean {
        val controllerClass = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.policy.NetworkSpeedController")
            ?: return false
        val refreshMethod = ReflectCompat.findFirstMethod(controllerClass) {
            it.name.contains("updateShowNetworkSpeed") && Modifier.isStatic(it.modifiers)
        } ?: return false
        val handlerField = ReflectCompat.findField(controllerClass, "mHandler") ?: return false
        val handlerClass = handlerField.type
        if (handlerClass == Handler::class.java || !Handler::class.java.isAssignableFrom(handlerClass)) return false
        val ownerField = ReflectCompat.findFieldByType(handlerClass, { it == controllerClass }) ?: return false
        val handleMessage = ReflectCompat.findMethod(handlerClass, "handleMessage", Message::class.java) ?: return false

        ReflectCompat.hookMethod(module, handleMessage, "systemui-icons:ignore-sys:net-speed-msg") { chain ->
            val msg = chain.args.getOrNull(0) as? Message ?: return@hookMethod chain.proceed()
            if (msg.what != NETWORK_SPEED_SETTING_MESSAGE) return@hookMethod chain.proceed()
            val originalValue = msg.obj as? Boolean ?: return@hookMethod chain.proceed()
            val controller = runCatching { ownerField.get(chain.thisObject) }.getOrNull()
                ?: return@hookMethod chain.proceed()
            if (chain.thisObject !== runCatching { handlerField.get(controller) }.getOrNull()) {
                return@hookMethod chain.proceed()
            }
            synchronized(networkSpeedControllers) { networkSpeedControllers[controller] = Unit }
            val cfg = configProvider()
            val override = if (cfg.isGateOpen && cfg.ignoreSysSettings) cfg.slotNetSpeed != 4 else null
            if (override == null || override == originalValue) return@hookMethod chain.proceed()
            msg.obj = override
            try {
                chain.proceed()
            } finally {
                msg.obj = originalValue
            }
        }
        controllerClass.declaredConstructors.forEachIndexed { index, ctor ->
            ReflectCompat.hookConstructor(module, ctor, "systemui-icons:ignore-sys:net-speed-ctor-$index") { chain ->
                val ori = chain.proceed()
                val controller = chain.thisObject
                if (controller != null && runCatching { handlerField.get(controller) }.getOrNull() != null) {
                    val added = synchronized(networkSpeedControllers) { networkSpeedControllers.put(controller, Unit) == null }
                    if (added) {
                        mainHandler.post {
                            runCatching { refreshMethod.invoke(null, controller) }
                        }
                    }
                }
                ori
            }
        }
        return true
    }

    private companion object {
        const val NETWORK_SPEED_SETTING_MESSAGE = 100002
    }
}
