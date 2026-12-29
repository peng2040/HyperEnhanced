package com.hyper.enhanced.hookkit

import com.hyper.enhanced.logging.HyperLog

/**
 * Exception-isolation executor for Xposed hooks.
 * Prevents faulty hooks from propagating failures into host processes or `system_server`.
 */
object SafeHookGuard {
    fun runSafely(
        tag: String,
        actionName: String,
        onError: ((Throwable) -> Unit)? = null,
        block: () -> Unit
    ): Boolean {
        return try {
            block()
            true
        } catch (tr: Throwable) {
            HyperLog.e(tag, "$actionName failed: ${tr.message}", tr)
            runCatching { onError?.invoke(tr) }
            false
        }
    }

    fun <T> callSafely(
        tag: String,
        actionName: String,
        fallback: T,
        onError: ((Throwable) -> Unit)? = null,
        block: () -> T
    ): T {
        return try {
            block()
        } catch (tr: Throwable) {
            HyperLog.e(tag, "$actionName failed: ${tr.message}", tr)
            runCatching { onError?.invoke(tr) }
            fallback
        }
    }

    fun <T> runResult(
        tag: String,
        actionName: String,
        onError: ((Throwable) -> Unit)? = null,
        block: () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (tr: Throwable) {
            HyperLog.e(tag, "$actionName failed: ${tr.message}", tr)
            runCatching { onError?.invoke(tr) }
            Result.failure(tr)
        }
    }
}
