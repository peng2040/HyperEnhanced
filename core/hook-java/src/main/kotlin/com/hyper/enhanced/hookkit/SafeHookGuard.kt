package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.logging.HyperLog
import java.util.concurrent.ConcurrentHashMap

/**
 * Resilience thresholds for a guarded Hook unit.
 */
data class HookGuardPolicy(
    val slowCallThresholdMs: Long = DEFAULT_SLOW_CALL_THRESHOLD_MS,
    val severeTimeoutThresholdMs: Long = DEFAULT_SEVERE_TIMEOUT_THRESHOLD_MS,
    val maxConsecutiveFailures: Int = DEFAULT_MAX_CONSECUTIVE_FAILURES,
    val maxConsecutiveSevereTimeouts: Int = DEFAULT_MAX_CONSECUTIVE_SEVERE_TIMEOUTS
) {
    companion object {
        const val DEFAULT_SLOW_CALL_THRESHOLD_MS: Long = 50L
        const val DEFAULT_SEVERE_TIMEOUT_THRESHOLD_MS: Long = 500L
        const val DEFAULT_MAX_CONSECUTIVE_FAILURES: Int = 3
        const val DEFAULT_MAX_CONSECUTIVE_SEVERE_TIMEOUTS: Int = 3
    }
}

/**
 * Immutable runtime diagnostics & circuit-breaker snapshot for a single Hook unit.
 */
data class HookUnitMetrics(
    val unitId: String,
    val initCostMs: Long = 0L,
    val totalCalls: Long = 0L,
    val slowCalls: Long = 0L,
    val reentrantSkips: Long = 0L,
    val totalFailures: Long = 0L,
    val consecutiveFailures: Int = 0,
    val consecutiveSevereTimeouts: Int = 0,
    val circuitBroken: Boolean = false,
    val circuitBreakReason: String? = null,
    val circuitBrokenAtMs: Long = 0L,
    val lastCallCostMs: Long = 0L,
    val maxCallCostMs: Long = 0L,
    val lastError: String? = null
) {
    fun toStatusDiagnostics(): HookStatusDiagnostics = HookStatusDiagnostics(
        initCostMs = initCostMs,
        slowCalls = slowCalls,
        circuitBroken = circuitBroken
    )
}

/**
 * Fault-isolation, reentrancy-protection, slow-call monitoring, and auto-circuit-breaker guard
 * for Xposed hooks.
 *
 * Guarantees:
 * - Same-thread recursive reentrancy into the same `unitId` is intercepted via [ThreadLocal] and
 *   immediately passed through Fail-Open (`bypass()`).
 * - Tracks per-unit `initCostMs` and `slowCalls`.
 * - Automatically trips `circuitBroken = true` after consecutive failures or consecutive severe
 *   timeouts reach configured thresholds, bypassing subsequent calls Fail-Open and asynchronously
 *   reporting degraded status via [HostStatusWriter].
 * - Preserves all legacy methods ([runSafely], [callSafely], [runResult]) with full source
 *   compatibility.
 */
object SafeHookGuard {
    private const val TAG = "SafeHookGuard"

    private data class UnitStatusBinding(
        val packageName: String,
        val statusWriter: HostStatusWriter,
        val deviceProtected: Boolean,
        val degradedState: HookHealthState
    )

    private class MutableUnitState(val unitId: String) {
        @Volatile
        var circuitBroken: Boolean = false

        var initCostMs: Long = 0L
        var totalCalls: Long = 0L
        var slowCalls: Long = 0L
        var reentrantSkips: Long = 0L
        var totalFailures: Long = 0L
        var consecutiveFailures: Int = 0
        var consecutiveSevereTimeouts: Int = 0
        var circuitBreakReason: String? = null
        var circuitBrokenAtMs: Long = 0L
        var lastCallCostMs: Long = 0L
        var maxCallCostMs: Long = 0L
        var lastError: String? = null

        @Synchronized
        fun snapshot(): HookUnitMetrics = HookUnitMetrics(
            unitId = unitId,
            initCostMs = initCostMs,
            totalCalls = totalCalls,
            slowCalls = slowCalls,
            reentrantSkips = reentrantSkips,
            totalFailures = totalFailures,
            consecutiveFailures = consecutiveFailures,
            consecutiveSevereTimeouts = consecutiveSevereTimeouts,
            circuitBroken = circuitBroken,
            circuitBreakReason = circuitBreakReason,
            circuitBrokenAtMs = circuitBrokenAtMs,
            lastCallCostMs = lastCallCostMs,
            maxCallCostMs = maxCallCostMs,
            lastError = lastError
        )
    }

    @Volatile
    var defaultPolicy: HookGuardPolicy = HookGuardPolicy()

    @Volatile
    var wallClockMs: () -> Long = { System.currentTimeMillis() }

    @Volatile
    var nanoClock: () -> Long = { System.nanoTime() }

    private val unitStates = ConcurrentHashMap<String, MutableUnitState>()
    private val unitPolicies = ConcurrentHashMap<String, HookGuardPolicy>()
    private val unitStatusBindings = ConcurrentHashMap<String, UnitStatusBinding>()

    private val activeUnits: ThreadLocal<MutableSet<String>> = object : ThreadLocal<MutableSet<String>>() {
        override fun initialValue(): MutableSet<String> = HashSet(4)
    }

    // -------------------------------------------------------------------------
    // Legacy backward-compatible exception isolation APIs
    // -------------------------------------------------------------------------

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

    // -------------------------------------------------------------------------
    // Guarded resilience APIs (reentrancy + slow-call + circuit breaker)
    // -------------------------------------------------------------------------

    /**
     * Measures and records initialization duration (`initCostMs`) for [unitId] with fault isolation.
     */
    fun <T> measureInit(
        unitId: String,
        tag: String = TAG,
        actionName: String = "init",
        policy: HookGuardPolicy? = null,
        statusWriter: HostStatusWriter? = null,
        packageName: String? = null,
        deviceProtected: Boolean = false,
        onError: ((Throwable) -> Unit)? = null,
        block: () -> T
    ): Result<T> {
        val state = getOrCreateState(unitId)
        val effectivePolicy = policy ?: unitPolicies[unitId] ?: defaultPolicy
        val startNs = nanoClock()
        return try {
            val value = block()
            val costMs = elapsedMs(startNs)
            synchronized(state) {
                state.initCostMs = costMs
                state.consecutiveFailures = 0
            }
            if (costMs >= effectivePolicy.slowCallThresholdMs) {
                HyperLog.w(tag, "Slow hook init [$unitId/$actionName]: ${costMs}ms")
            }
            Result.success(value)
        } catch (tr: Throwable) {
            val costMs = elapsedMs(startNs)
            synchronized(state) {
                state.initCostMs = costMs
            }
            recordFailureAndMaybeBreak(
                state = state,
                policy = effectivePolicy,
                throwable = tr,
                costMs = costMs,
                tag = tag,
                actionName = actionName,
                statusWriter = statusWriter,
                packageName = packageName,
                deviceProtected = deviceProtected
            )
            runCatching { onError?.invoke(tr) }
            Result.failure(tr)
        }
    }

    /**
     * Records a pre-measured initialization duration (`initCostMs`) for [unitId].
     */
    fun recordInitCost(unitId: String, initCostMs: Long) {
        val state = getOrCreateState(unitId)
        val clamped = initCostMs.coerceAtLeast(0L)
        synchronized(state) {
            state.initCostMs = clamped
        }
    }

    /**
     * Fail-Open guarded execution for Hook intercept callbacks.
     *
     * - If [unitId] is circuit-broken -> immediately invokes [bypass].
     * - If current thread is already inside [unitId] -> increments `reentrantSkips` and invokes [bypass].
     * - If [block] throws -> records failure, trips circuit breaker once threshold is reached, and
     *   invokes [bypass].
     * - Records slow calls and trips circuit breaker after consecutive severe timeouts.
     */
    fun <T> guardCall(
        unitId: String,
        tag: String = TAG,
        actionName: String = unitId,
        policy: HookGuardPolicy? = null,
        statusWriter: HostStatusWriter? = null,
        packageName: String? = null,
        deviceProtected: Boolean = false,
        onError: ((Throwable) -> Unit)? = null,
        bypass: () -> T,
        block: () -> T
    ): T {
        val state = getOrCreateState(unitId)
        if (state.circuitBroken) {
            return bypass()
        }
        val activeSet = activeUnits.get() ?: HashSet<String>(4).also { activeUnits.set(it) }
        if (!activeSet.add(unitId)) {
            synchronized(state) {
                state.reentrantSkips++
            }
            HyperLog.w(tag, "Reentrant call detected for unit=$unitId ($actionName); bypassing fail-open")
            return bypass()
        }

        val effectivePolicy = policy ?: unitPolicies[unitId] ?: defaultPolicy
        val startNs = nanoClock()
        try {
            val result = block()
            val costMs = elapsedMs(startNs)
            recordSuccessAndMaybeBreak(
                state = state,
                policy = effectivePolicy,
                costMs = costMs,
                tag = tag,
                actionName = actionName,
                statusWriter = statusWriter,
                packageName = packageName,
                deviceProtected = deviceProtected
            )
            return result
        } catch (tr: Throwable) {
            val costMs = elapsedMs(startNs)
            recordFailureAndMaybeBreak(
                state = state,
                policy = effectivePolicy,
                throwable = tr,
                costMs = costMs,
                tag = tag,
                actionName = actionName,
                statusWriter = statusWriter,
                packageName = packageName,
                deviceProtected = deviceProtected
            )
            runCatching { onError?.invoke(tr) }
            return bypass()
        } finally {
            activeSet.remove(unitId)
        }
    }

    /**
     * Void/Boolean convenience wrapper around [guardCall].
     * Returns `true` when [block] ran and completed normally, `false` if bypassed or failed.
     */
    fun guardRun(
        unitId: String,
        tag: String = TAG,
        actionName: String = unitId,
        policy: HookGuardPolicy? = null,
        statusWriter: HostStatusWriter? = null,
        packageName: String? = null,
        deviceProtected: Boolean = false,
        onBypass: (() -> Unit)? = null,
        onError: ((Throwable) -> Unit)? = null,
        block: () -> Unit
    ): Boolean {
        return guardCall(
            unitId = unitId,
            tag = tag,
            actionName = actionName,
            policy = policy,
            statusWriter = statusWriter,
            packageName = packageName,
            deviceProtected = deviceProtected,
            onError = onError,
            bypass = {
                runCatching { onBypass?.invoke() }
                false
            },
            block = {
                block()
                true
            }
        )
    }

    // -------------------------------------------------------------------------
    // Policy, binding, query & circuit-breaker lifecycle APIs
    // -------------------------------------------------------------------------

    fun configureUnit(unitId: String, policy: HookGuardPolicy) {
        unitPolicies[unitId] = policy
    }

    /**
     * Associates a [HostStatusWriter] and target package with [unitId] so circuit-breaker trips
     * automatically report degraded status asynchronously.
     */
    fun bindUnitStatus(
        unitId: String,
        packageName: String,
        statusWriter: HostStatusWriter,
        deviceProtected: Boolean = false,
        degradedState: HookHealthState = HookHealthState.FAILED
    ) {
        unitStatusBindings[unitId] = UnitStatusBinding(
            packageName = packageName,
            statusWriter = statusWriter,
            deviceProtected = deviceProtected,
            degradedState = degradedState
        )
    }

    fun unbindUnitStatus(unitId: String) {
        unitStatusBindings.remove(unitId)
    }

    fun isCircuitBroken(unitId: String): Boolean =
        unitStates[unitId]?.circuitBroken == true

    fun getUnitMetrics(unitId: String): HookUnitMetrics? =
        unitStates[unitId]?.snapshot()

    fun getAllUnitMetrics(): Map<String, HookUnitMetrics> {
        val result = LinkedHashMap<String, HookUnitMetrics>(unitStates.size)
        for ((id, state) in unitStates) {
            result[id] = state.snapshot()
        }
        return result
    }

    /**
     * Manually or externally trips the circuit breaker for [unitId] (e.g., on plugin init timeout).
     */
    fun tripCircuitBreaker(
        unitId: String,
        reason: String,
        tag: String = TAG,
        statusWriter: HostStatusWriter? = null,
        packageName: String? = null,
        deviceProtected: Boolean = false,
        degradedState: HookHealthState? = null
    ): Boolean {
        val state = getOrCreateState(unitId)
        val snapshot: HookUnitMetrics? = synchronized(state) {
            if (state.circuitBroken) {
                null
            } else {
                state.circuitBroken = true
                state.circuitBreakReason = reason
                state.circuitBrokenAtMs = wallClockMs()
                state.lastError = reason
                state.snapshot()
            }
        }
        if (snapshot != null) {
            HyperLog.e(tag, "Circuit breaker tripped for unit=$unitId: $reason")
            reportCircuitBroken(
                snapshot = snapshot,
                reason = reason,
                explicitWriter = statusWriter,
                explicitPackage = packageName,
                explicitDeviceProtected = deviceProtected,
                explicitState = degradedState
            )
            return true
        }
        return false
    }

    /**
     * Resets the circuit breaker for [unitId] so subsequent calls resume normal guarded execution.
     * Returns `true` if the unit was previously tripped.
     */
    fun resetCircuitBreaker(unitId: String): Boolean {
        val state = unitStates[unitId] ?: return false
        return synchronized(state) {
            val wasBroken = state.circuitBroken
            state.circuitBroken = false
            state.circuitBreakReason = null
            state.circuitBrokenAtMs = 0L
            state.consecutiveFailures = 0
            state.consecutiveSevereTimeouts = 0
            wasBroken
        }
    }

    fun resetUnit(unitId: String) {
        unitStates.remove(unitId)
        unitPolicies.remove(unitId)
        unitStatusBindings.remove(unitId)
    }

    fun resetAll() {
        unitStates.clear()
        unitPolicies.clear()
        unitStatusBindings.clear()
        defaultPolicy = HookGuardPolicy()
        resetClocks()
    }

    fun resetClocks() {
        wallClockMs = { System.currentTimeMillis() }
        nanoClock = { System.nanoTime() }
    }

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private fun getOrCreateState(unitId: String): MutableUnitState =
        unitStates.computeIfAbsent(unitId) { MutableUnitState(it) }

    private fun recordSuccessAndMaybeBreak(
        state: MutableUnitState,
        policy: HookGuardPolicy,
        costMs: Long,
        tag: String,
        actionName: String,
        statusWriter: HostStatusWriter?,
        packageName: String?,
        deviceProtected: Boolean
    ) {
        var slowCountAfter = 0L
        var trippedReason: String? = null
        var trippedSnapshot: HookUnitMetrics? = null

        synchronized(state) {
            state.totalCalls++
            state.lastCallCostMs = costMs
            if (costMs > state.maxCallCostMs) state.maxCallCostMs = costMs
            state.consecutiveFailures = 0

            if (policy.slowCallThresholdMs > 0L && costMs >= policy.slowCallThresholdMs) {
                state.slowCalls++
                slowCountAfter = state.slowCalls
            }

            if (policy.severeTimeoutThresholdMs > 0L && costMs >= policy.severeTimeoutThresholdMs) {
                state.consecutiveSevereTimeouts++
                if (!state.circuitBroken &&
                    policy.maxConsecutiveSevereTimeouts > 0 &&
                    state.consecutiveSevereTimeouts >= policy.maxConsecutiveSevereTimeouts
                ) {
                    val reason = "Severe timeout ${costMs}ms >= ${policy.severeTimeoutThresholdMs}ms " +
                        "(${state.consecutiveSevereTimeouts} consecutive)"
                    state.circuitBroken = true
                    state.circuitBreakReason = reason
                    state.circuitBrokenAtMs = wallClockMs()
                    state.lastError = reason
                    trippedReason = reason
                    trippedSnapshot = state.snapshot()
                }
            } else {
                state.consecutiveSevereTimeouts = 0
            }
        }

        if (slowCountAfter > 0L) {
            HyperLog.w(tag, "Slow hook call [${state.unitId}/$actionName]: ${costMs}ms (slowCalls=$slowCountAfter)")
        }
        val reason = trippedReason
        val snapshot = trippedSnapshot
        if (reason != null && snapshot != null) {
            HyperLog.e(tag, "Circuit breaker tripped for unit=${state.unitId}: $reason")
            reportCircuitBroken(
                snapshot = snapshot,
                reason = reason,
                explicitWriter = statusWriter,
                explicitPackage = packageName,
                explicitDeviceProtected = deviceProtected,
                explicitState = null
            )
        }
    }

    private fun recordFailureAndMaybeBreak(
        state: MutableUnitState,
        policy: HookGuardPolicy,
        throwable: Throwable,
        costMs: Long,
        tag: String,
        actionName: String,
        statusWriter: HostStatusWriter?,
        packageName: String?,
        deviceProtected: Boolean
    ) {
        val errorSummary = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}".trim()
        HyperLog.e(tag, "$actionName failed: ${throwable.message}", throwable)

        var trippedReason: String? = null
        var trippedSnapshot: HookUnitMetrics? = null

        synchronized(state) {
            state.totalCalls++
            state.totalFailures++
            state.consecutiveFailures++
            state.lastCallCostMs = costMs
            if (costMs > state.maxCallCostMs) state.maxCallCostMs = costMs
            state.lastError = errorSummary

            if (policy.slowCallThresholdMs > 0L && costMs >= policy.slowCallThresholdMs) {
                state.slowCalls++
            }
            if (!state.circuitBroken &&
                policy.maxConsecutiveFailures > 0 &&
                state.consecutiveFailures >= policy.maxConsecutiveFailures
            ) {
                val reason = "Consecutive failures (${state.consecutiveFailures}): $errorSummary"
                state.circuitBroken = true
                state.circuitBreakReason = reason
                state.circuitBrokenAtMs = wallClockMs()
                trippedReason = reason
                trippedSnapshot = state.snapshot()
            }
        }

        val reason = trippedReason
        val snapshot = trippedSnapshot
        if (reason != null && snapshot != null) {
            HyperLog.e(tag, "Circuit breaker tripped for unit=${state.unitId}: $reason")
            reportCircuitBroken(
                snapshot = snapshot,
                reason = reason,
                explicitWriter = statusWriter,
                explicitPackage = packageName,
                explicitDeviceProtected = deviceProtected,
                explicitState = null
            )
        }
    }

    private fun reportCircuitBroken(
        snapshot: HookUnitMetrics,
        reason: String,
        explicitWriter: HostStatusWriter?,
        explicitPackage: String?,
        explicitDeviceProtected: Boolean,
        explicitState: HookHealthState?
    ) {
        val binding = unitStatusBindings[snapshot.unitId]
        val writer = explicitWriter ?: binding?.statusWriter ?: return
        val pkg = explicitPackage ?: binding?.packageName ?: return
        if (pkg.isBlank() || pkg == "system" || pkg == "android") return
        val deviceProtected = if (explicitWriter != null && explicitPackage != null) {
            explicitDeviceProtected
        } else {
            binding?.deviceProtected ?: explicitDeviceProtected
        }
        val state = explicitState ?: binding?.degradedState ?: HookHealthState.FAILED
        runCatching {
            writer.writeUnitStatus(
                packageName = pkg,
                unitId = snapshot.unitId,
                state = state,
                error = "Circuit broken: $reason",
                deviceProtected = deviceProtected,
                initCostMs = snapshot.initCostMs,
                slowCalls = snapshot.slowCalls,
                circuitBroken = true,
                forceWrite = true
            )
        }
    }

    private fun elapsedMs(startNs: Long): Long =
        ((nanoClock() - startNs) / 1_000_000L).coerceAtLeast(0L)
}
