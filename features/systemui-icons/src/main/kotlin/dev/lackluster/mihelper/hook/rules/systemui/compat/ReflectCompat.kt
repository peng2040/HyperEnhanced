/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of XiaomiHelper project
 * Copyright (C) 2023-2025 HowieHChen, howie.dev@outlook.com
 *
 * Adapted for HyperEnhanced with zero external reflection dependencies.
 */
package dev.lackluster.mihelper.hook.rules.systemui.compat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.roundToInt

/**
 * Lightweight zero-dependency reflection & libxposed 102 hook helper replacing KavaRef.
 */
internal object ReflectCompat {

    fun loadClassOrNull(classLoader: ClassLoader, name: String): Class<*>? =
        runCatching { classLoader.loadClass(name) }.getOrNull()

    fun findField(cls: Class<*>?, name: String, searchSuper: Boolean = false): Field? {
        var current = cls
        while (current != null && current != Any::class.java) {
            try {
                return current.getDeclaredField(name).apply { isAccessible = true }
            } catch (_: NoSuchFieldException) {
                if (!searchSuper) return null
                current = current.superclass
            }
        }
        return null
    }

    fun findFieldByType(
        cls: Class<*>?,
        typePredicate: (Class<*>) -> Boolean,
        searchSuper: Boolean = false
    ): Field? {
        var current = cls
        while (current != null && current != Any::class.java) {
            val found = current.declaredFields.firstOrNull { typePredicate(it.type) }
            if (found != null) {
                found.isAccessible = true
                return found
            }
            if (!searchSuper) return null
            current = current.superclass
        }
        return null
    }

    fun findFieldByTypeName(
        cls: Class<*>?,
        typeName: String,
        searchSuper: Boolean = false
    ): Field? = findFieldByType(cls, { it.name == typeName }, searchSuper)

    fun findStaticField(cls: Class<*>?, name: String): Field? {
        val field = cls?.let { runCatching { it.getDeclaredField(name) }.getOrNull() } ?: return null
        if (!Modifier.isStatic(field.modifiers)) return null
        field.isAccessible = true
        return field
    }

    fun findMethod(
        cls: Class<*>?,
        name: String,
        vararg paramTypes: Class<*>,
        searchSuper: Boolean = false
    ): Method? {
        var current = cls
        while (current != null && current != Any::class.java) {
            try {
                return current.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                if (!searchSuper) return null
                current = current.superclass
            }
        }
        return null
    }

    fun findFirstMethod(
        cls: Class<*>?,
        searchSuper: Boolean = false,
        predicate: (Method) -> Boolean
    ): Method? {
        var current = cls
        while (current != null && current != Any::class.java) {
            val found = current.declaredMethods.firstOrNull(predicate)
            if (found != null) {
                found.isAccessible = true
                return found
            }
            if (!searchSuper) return null
            current = current.superclass
        }
        return null
    }

    fun findFirstConstructor(
        cls: Class<*>?,
        predicate: (Constructor<*>) -> Boolean = { true }
    ): Constructor<*>? {
        val found = cls?.declaredConstructors?.firstOrNull(predicate) ?: return null
        found.isAccessible = true
        return found
    }

    fun hookMethod(
        module: XposedModule,
        method: Method,
        id: String,
        interceptor: (XposedInterface.Chain) -> Any?
    ) {
        val builder = module.hook(method)
        if (module.apiVersion >= 102) {
            builder.setId(id)
        }
        builder.intercept { chain ->
            try {
                interceptor(chain)
            } catch (t: Throwable) {
                android.util.Log.w("HyperEnhancedSysUiIcons", "Hook $id failed, fail-open: ${t.message}")
                chain.proceed()
            }
        }
    }

    fun hookConstructor(
        module: XposedModule,
        constructor: Constructor<*>,
        id: String,
        interceptor: (XposedInterface.Chain) -> Any?
    ) {
        val builder = module.hook(constructor)
        if (module.apiVersion >= 102) {
            builder.setId(id)
        }
        builder.intercept { chain ->
            try {
                interceptor(chain)
            } catch (t: Throwable) {
                android.util.Log.w("HyperEnhancedSysUiIcons", "Hook $id failed, fail-open: ${t.message}")
                chain.proceed()
            }
        }
    }

    fun dpToPx(valueDp: Float, context: Context): Int =
        (valueDp * context.resources.displayMetrics.density).roundToInt()

    fun dpToPxFloat(valueDp: Float, context: Context): Float =
        valueDp * context.resources.displayMetrics.density

    /**
     * Thread-safe per-instance metadata storage replacing upstream `extraOf<T>()`.
     */
    class ExtraStore<T : Any> {
        private val map = WeakHashMap<Any, T>()

        fun get(owner: Any?): T? {
            if (owner == null) return null
            return synchronized(map) { map[owner] }
        }

        fun set(owner: Any?, value: T?) {
            if (owner == null) return
            synchronized(map) {
                if (value == null) map.remove(owner) else map[owner] = value
            }
        }
    }
}

/**
 * Lazy bounded background executor for icon SVG/bitmap preparation.
 * Allocates zero threads unless actually needed by StackedMobile / CustomWifi hooks.
 */
internal object SysUiIconsExecutor {
    private val lock = Any()
    private var executor: ExecutorService? = null
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val callbackToken = Any()
    private val tasks = ConcurrentHashMap<String, TaskToken>()

    private class TaskToken {
        @Volatile
        var future: Future<*>? = null
    }

    fun runOnMain(task: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task()
        } else {
            mainHandler.postAtTime(task, callbackToken, SystemClock.uptimeMillis())
        }
    }

    fun cancel(tag: String) {
        tasks.remove(tag)?.future?.cancel(true)
    }

    fun <T> execute(
        tag: String,
        backgroundTask: () -> T?,
        runOnMain: Boolean = true,
        onResult: ((T) -> Unit)? = null
    ) {
        val token = TaskToken()
        val pool = synchronized(lock) {
            cancel(tag)
            tasks[tag] = token
            executor ?: Executors.newFixedThreadPool(2) { runnable ->
                Thread(runnable, "HyperEnhanced-SysUiIcons").apply { isDaemon = true }
            }.also { executor = it }
        }
        token.future = pool.submit {
            var posted = false
            try {
                if (Thread.currentThread().isInterrupted || tasks[tag] !== token) return@submit
                val result = backgroundTask() ?: return@submit
                if (Thread.currentThread().isInterrupted || tasks[tag] !== token) return@submit
                if (onResult != null) {
                    if (runOnMain) {
                        posted = mainHandler.postAtTime({
                            try {
                                if (tasks[tag] === token) onResult(result)
                            } finally {
                                tasks.remove(tag, token)
                            }
                        }, callbackToken, SystemClock.uptimeMillis())
                    } else {
                        onResult(result)
                    }
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (_: Throwable) {
                // Fail-open: never kill host process from background icon prep.
            } finally {
                if (!posted) tasks.remove(tag, token)
            }
        }
    }
}
