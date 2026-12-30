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

import android.util.Log
import android.view.View
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

private const val FLOW_COMPAT_TAG = "HyperEnhancedSysUiIcons"
private val loggedFlowWarnings = ConcurrentHashMap.newKeySet<String>()

private fun warnFlowOnce(key: String, message: String, error: Throwable? = null) {
    if (loggedFlowWarnings.add(key)) {
        runCatching {
            if (error != null) Log.w(FLOW_COMPAT_TAG, message, error) else Log.w(FLOW_COMPAT_TAG, message)
        }
    }
}

internal interface IStateFlowCompat<T> {
    var real: Any?
}

internal class MutableStateFlowCompat<T>(private val classes: CommonClassUtils) : IStateFlowCompat<T> {
    private val metMutableStateFlow by lazy {
        ReflectCompat.findFirstMethod(classes.clzStateFlowKt) {
            it.name == "MutableStateFlow" &&
                it.parameterCount == 1 &&
                Modifier.isStatic(it.modifiers)
        }
    }
    private val metGetValue by lazy {
        ReflectCompat.findFirstMethod(classes.clzStateFlowImpl, searchSuper = true) {
            it.name == "getValue" && it.parameterCount == 0
        }
    }
    private val metSetValue by lazy {
        ReflectCompat.findFirstMethod(classes.clzStateFlowImpl, searchSuper = true) {
            it.name == "setValue" && it.parameterCount == 1
        }
    }
    private val ctorReadonlyStateFlow by lazy {
        ReflectCompat.findFirstConstructor(classes.clzReadonlyStateFlow) { it.parameterCount == 1 }
            ?: ReflectCompat.findFirstConstructor(classes.clzReadonlyStateFlow) { it.parameterCount == 2 }
    }

    override var real: Any? = null

    constructor(classes: CommonClassUtils, initValue: T?) : this(classes) {
        val method = metMutableStateFlow
        if (method == null) {
            warnFlowOnce("metMutableStateFlow", "StateFlowKt.MutableStateFlow(Object) not found")
            return
        }
        real = runCatching { method.invoke(null, initValue) }
            .onFailure { warnFlowOnce("invokeMutableStateFlow", "MutableStateFlow invoke failed: ${it.message}", it) }
            .getOrNull()
    }

    fun of(mutableStateFlow: Any?): MutableStateFlowCompat<T> {
        real = mutableStateFlow
        return this
    }

    @Suppress("UNCHECKED_CAST")
    fun getValue(): T? = real?.let {
        runCatching { metGetValue?.invoke(it) as? T }
            .onFailure { e -> warnFlowOnce("getValue", "StateFlow.getValue failed: ${e.message}", e) }
            .getOrNull()
    }

    fun setValue(value: T?) {
        real?.let {
            runCatching { metSetValue?.invoke(it, value) }
                .onFailure { e -> warnFlowOnce("setValue", "StateFlow.setValue failed: ${e.message}", e) }
        }
    }

    fun toReadonlyStateFlow(): Any? = real?.let { flow ->
        val ctor = ctorReadonlyStateFlow
        if (ctor == null) {
            warnFlowOnce("ctorReadonlyStateFlow", "ReadonlyStateFlow constructor (1 or 2 args) not found")
            return null
        }
        runCatching {
            when (ctor.parameterCount) {
                1 -> ctor.newInstance(flow)
                2 -> ctor.newInstance(flow, null)
                else -> null
            }
        }.onFailure { e ->
            warnFlowOnce("newReadonlyStateFlow", "ReadonlyStateFlow instantiation failed: ${e.message}", e)
        }.getOrNull()
    }

    fun toMutableStateFlow(): Any? = real
}

internal class ReadonlyStateFlowCompat<T>(private val classes: CommonClassUtils) : IStateFlowCompat<T> {
    override var real: Any? = null

    fun of(readonlyStateFlow: Any?): ReadonlyStateFlowCompat<T> {
        real = readonlyStateFlow
        return this
    }
}

internal class PairCompat(private val classes: CommonClassUtils) {
    private val ctorPair by lazy {
        ReflectCompat.findFirstConstructor(classes.clzPair) { it.parameterCount == 2 }
    }
    private val metGetFirst by lazy { ReflectCompat.findMethod(classes.clzPair, "getFirst") }
    private val metGetSecond by lazy { ReflectCompat.findMethod(classes.clzPair, "getSecond") }

    fun create(obj1: Any?, obj2: Any?): Any? = runCatching { ctorPair?.newInstance(obj1, obj2) }.getOrNull()
    fun getFirst(pair: Any): Any? = runCatching { metGetFirst?.invoke(pair) }.getOrNull()
    fun getSecond(pair: Any): Any? = runCatching { metGetSecond?.invoke(pair) }.getOrNull()
}

internal class TripleCompat(private val classes: CommonClassUtils) {
    private val metGetThird by lazy { ReflectCompat.findMethod(classes.clzTriple, "getThird") }
    fun getThird(triple: Any): Any? = runCatching { metGetThird?.invoke(triple) }.getOrNull()
}

internal class IconControllerCompat(private val classes: CommonClassUtils) {
    private val metSetIcon3 by lazy {
        ReflectCompat.findMethod(
            classes.clzStatusBarIconControllerImpl,
            "setIcon",
            CharSequence::class.java,
            String::class.java,
            Int::class.javaPrimitiveType!!
        )
    }
    private val metSetIconVisibility by lazy {
        ReflectCompat.findMethod(
            classes.clzStatusBarIconControllerImpl,
            "setIconVisibility",
            String::class.java,
            Boolean::class.javaPrimitiveType!!
        )
    }

    fun setIcon(iconController: Any, contentDescription: String? = null, slot: String, iconResId: Int) {
        if (iconResId == 0) return
        runCatching { metSetIcon3?.invoke(iconController, contentDescription, slot, iconResId) }
    }

    fun setIconVisibility(iconController: Any, slot: String, visible: Boolean) {
        runCatching { metSetIconVisibility?.invoke(iconController, slot, visible) }
    }
}

internal class FlowCompat(private val classes: CommonClassUtils) {
    private val metCollectFlow by lazy {
        ReflectCompat.findFirstMethod(classes.clzJavaAdapterKt) { m ->
            m.name == "collectFlow" &&
                Modifier.isStatic(m.modifiers) &&
                m.parameterCount == 4 &&
                m.parameterTypes[0].name == "kotlinx.coroutines.CoroutineScope" &&
                m.parameterTypes[3].name == "java.util.function.Consumer"
        }
    }
    private val metViewCollectFlow by lazy {
        ReflectCompat.findFirstMethod(classes.clzJavaAdapterKt) { m ->
            m.name == "collectFlow" &&
                Modifier.isStatic(m.modifiers) &&
                m.parameterCount == 4 &&
                m.parameterTypes[0] == View::class.java &&
                m.parameterTypes[2].name == "java.util.function.Consumer"
        }
    }
    private val metJobCancel by lazy {
        ReflectCompat.findFirstMethod(classes.clzJob) { it.name == "cancel" && it.parameterCount == 1 }
    }
    private val metDispose by lazy {
        ReflectCompat.findFirstMethod(classes.clzDisposableHandle) { it.name == "dispose" && it.parameterCount == 0 }
    }
    val emptyCoroutineContext by lazy {
        runCatching { ReflectCompat.findStaticField(classes.clzEmptyCoroutineContext, "INSTANCE")?.get(null) }.getOrNull()
    }
    val mainDispatcher by lazy {
        runCatching { ReflectCompat.findStaticField(classes.clzMainDispatcherLoader, "dispatcher")?.get(null) }.getOrNull()
    }

    fun cancelJob(job: Any?) {
        job?.let { runCatching { metJobCancel?.invoke(it, null) } }
    }

    fun dispose(handle: Any?) {
        handle?.let { runCatching { metDispose?.invoke(it) } }
    }

    fun <T> collectFlow(scope: Any?, stateFlow: IStateFlowCompat<T>, consumer: Consumer<T>): Any? =
        collectFlow(scope, emptyCoroutineContext, stateFlow, consumer)

    fun <T> collectFlow(
        scope: Any?,
        collectContext: Any?,
        stateFlow: IStateFlowCompat<T>,
        consumer: Consumer<T>
    ): Any? {
        if (scope == null || stateFlow.real == null) return null
        val effectiveContext = collectContext ?: emptyCoroutineContext
        if (effectiveContext == null) {
            warnFlowOnce("collectContext", "collectFlow skipped: emptyCoroutineContext unavailable")
            return null
        }
        val method = metCollectFlow
        if (method == null) {
            warnFlowOnce("metCollectFlow", "JavaAdapterKt.collectFlow(CoroutineScope, ...) not found")
            return null
        }
        return runCatching { method.invoke(null, scope, effectiveContext, stateFlow.real, consumer) }
            .onFailure { e -> warnFlowOnce("invokeCollectFlow", "collectFlow invoke failed: ${e.message}", e) }
            .getOrNull()
    }

    fun <T> viewCollectFlow(
        view: View,
        collectContext: Any?,
        stateFlow: IStateFlowCompat<T>,
        consumer: Consumer<T>
    ): Any? {
        if (stateFlow.real == null) return null
        val effectiveContext = collectContext ?: emptyCoroutineContext
        if (effectiveContext == null) {
            warnFlowOnce("viewCollectContext", "viewCollectFlow skipped: collectContext and emptyCoroutineContext unavailable")
            return null
        }
        val method = metViewCollectFlow
        if (method == null) {
            warnFlowOnce("metViewCollectFlow", "JavaAdapterKt.collectFlow(View, ...) not found")
            return null
        }
        return runCatching { method.invoke(null, view, stateFlow.real, consumer, effectiveContext) }
            .onFailure { e -> warnFlowOnce("invokeViewCollectFlow", "viewCollectFlow invoke failed: ${e.message}", e) }
            .getOrNull()
    }

    fun <A, B, R> combineFlows(
        scope: Any?,
        src1: IStateFlowCompat<A>, defValue1: A? = null,
        src2: IStateFlowCompat<B>, defValue2: B? = null,
        dst: MutableStateFlowCompat<R>,
        transform: (A, B) -> R
    ): List<Any?> {
        var v1: A? = defValue1
        var v2: B? = defValue2
        val lock = Any()
        val update = {
            val a = v1
            val b = v2
            if (a != null && b != null) dst.setValue(transform(a, b))
        }
        return listOf(
            collectFlow(scope, src1) { synchronized(lock) { v1 = it; update() } },
            collectFlow(scope, src2) { synchronized(lock) { v2 = it; update() } }
        )
    }

    fun <A, B, C, R> combineFlows(
        scope: Any?,
        src1: IStateFlowCompat<A>, defValue1: A? = null,
        src2: IStateFlowCompat<B>, defValue2: B? = null,
        src3: IStateFlowCompat<C>, defValue3: C? = null,
        dst: MutableStateFlowCompat<R>,
        transform: (A, B, C) -> R
    ): List<Any?> {
        var v1: A? = defValue1
        var v2: B? = defValue2
        var v3: C? = defValue3
        val lock = Any()
        val update = {
            val a = v1; val b = v2; val c = v3
            if (a != null && b != null && c != null) dst.setValue(transform(a, b, c))
        }
        return listOf(
            collectFlow(scope, src1) { synchronized(lock) { v1 = it; update() } },
            collectFlow(scope, src2) { synchronized(lock) { v2 = it; update() } },
            collectFlow(scope, src3) { synchronized(lock) { v3 = it; update() } }
        )
    }

    fun <A, B, C, D, R> combineFlows(
        scope: Any?,
        src1: IStateFlowCompat<A>, defValue1: A? = null,
        src2: IStateFlowCompat<B>, defValue2: B? = null,
        src3: IStateFlowCompat<C>, defValue3: C? = null,
        src4: IStateFlowCompat<D>, defValue4: D? = null,
        dst: MutableStateFlowCompat<R>,
        transform: (A, B, C, D) -> R
    ): List<Any?> {
        var v1: A? = defValue1
        var v2: B? = defValue2
        var v3: C? = defValue3
        var v4: D? = defValue4
        val lock = Any()
        val update = {
            val a = v1; val b = v2; val c = v3; val d = v4
            if (a != null && b != null && c != null && d != null) dst.setValue(transform(a, b, c, d))
        }
        return listOf(
            collectFlow(scope, src1) { synchronized(lock) { v1 = it; update() } },
            collectFlow(scope, src2) { synchronized(lock) { v2 = it; update() } },
            collectFlow(scope, src3) { synchronized(lock) { v3 = it; update() } },
            collectFlow(scope, src4) { synchronized(lock) { v4 = it; update() } }
        )
    }
}
