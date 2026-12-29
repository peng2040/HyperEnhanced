package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class SafeHookGuardTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Before
    fun setUp() {
        SafeHookGuard.resetAll()
    }

    @After
    fun tearDown() {
        SafeHookGuard.resetAll()
    }

    @Test
    fun legacyMethodsIsolateExceptionsAndReturnFallback() {
        var captured: Throwable? = null
        val ok = SafeHookGuard.runSafely(
            tag = "GuardTest",
            actionName = "explode",
            onError = { captured = it }
        ) {
            throw IllegalStateException("host hook boom")
        }

        assertFalse(ok)
        assertEquals("host hook boom", captured?.message)

        val fallback = SafeHookGuard.callSafely(
            tag = "GuardTest",
            actionName = "compute",
            fallback = 42
        ) {
            throw NoSuchMethodError("missing")
        }
        assertEquals(42, fallback)

        val res = SafeHookGuard.runResult("GuardTest", "success") { "ok" }
        assertTrue(res.isSuccess)
        assertEquals("ok", res.getOrNull())
    }

    @Test
    fun sameThreadReentrancyBypassesFailOpenWithoutRecursing() {
        val unitId = "reentrant_unit"
        val hookExecutions = AtomicInteger(0)
        val bypassExecutions = AtomicInteger(0)

        fun invokeHook(depth: Int): String {
            return SafeHookGuard.guardCall(
                unitId = unitId,
                bypass = {
                    bypassExecutions.incrementAndGet()
                    "passthrough:$depth"
                },
                block = {
                    hookExecutions.incrementAndGet()
                    // Simulate hook body accidentally triggering the same hooked method on the same thread.
                    val nested = invokeHook(depth + 1)
                    "hooked($nested)"
                }
            )
        }

        val result = invokeHook(0)
        assertEquals("hooked(passthrough:1)", result)
        assertEquals(1, hookExecutions.get())
        assertEquals(1, bypassExecutions.get())

        val metrics = SafeHookGuard.getUnitMetrics(unitId)
        assertNotNull(metrics)
        assertEquals(1L, metrics!!.reentrantSkips)
        assertFalse(metrics.circuitBroken)

        // After unwinding, a subsequent top-level call runs normally again.
        val second = SafeHookGuard.guardCall(
            unitId = unitId,
            bypass = { "bypass" },
            block = { "fresh_ok" }
        )
        assertEquals("fresh_ok", second)
    }

    @Test
    fun tracksInitCostSlowCallsAndAutoTripsCircuitBreakerOnConsecutiveFailuresWithStatusReport() {
        val unitId = "flaky_unit"
        val fakeNanos = AtomicLong(1_000_000_000L)
        SafeHookGuard.nanoClock = { fakeNanos.get() }
        SafeHookGuard.wallClockMs = { 500_000L }

        val ceRoot = tempDir.newFolder("guard_status")
        val statusWriter = HostStatusWriter(
            pidProvider = { 88 },
            clockMs = { 500_000L },
            ceStatusPathProvider = { pkg, uid ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(uid)}").path
            },
            deStatusPathProvider = { pkg, uid ->
                File(ceRoot, "de/$pkg/${HookConfigKeys.statusFileName(uid)}").path
            },
            debounceWindowMs = 5L
        )

        SafeHookGuard.configureUnit(
            unitId,
            HookGuardPolicy(
                slowCallThresholdMs = 30L,
                severeTimeoutThresholdMs = 200L,
                maxConsecutiveFailures = 3,
                maxConsecutiveSevereTimeouts = 2
            )
        )
        SafeHookGuard.bindUnitStatus(
            unitId = unitId,
            packageName = "com.example.host",
            statusWriter = statusWriter,
            degradedState = HookHealthState.FAILED
        )

        // Record init cost (12ms).
        val initRes = SafeHookGuard.measureInit(unitId) {
            fakeNanos.addAndGet(12_000_000L)
            "ready"
        }
        assertTrue(initRes.isSuccess)
        assertEquals(12L, SafeHookGuard.getUnitMetrics(unitId)!!.initCostMs)

        // One slow successful call (45ms >= 30ms slowCallThresholdMs).
        val okVal = SafeHookGuard.guardCall(
            unitId = unitId,
            bypass = { "bypass" },
            block = {
                fakeNanos.addAndGet(45_000_000L)
                "slow_ok"
            }
        )
        assertEquals("slow_ok", okVal)
        assertEquals(1L, SafeHookGuard.getUnitMetrics(unitId)!!.slowCalls)
        assertFalse(SafeHookGuard.isCircuitBroken(unitId))

        // 3 consecutive failures -> auto trips circuit breaker and writes degraded status.
        val blockRuns = AtomicInteger(0)
        repeat(3) {
            val out = SafeHookGuard.guardCall(
                unitId = unitId,
                bypass = { "fail_open" },
                block = {
                    blockRuns.incrementAndGet()
                    throw IllegalStateException("boom #$it")
                }
            )
            assertEquals("fail_open", out)
        }
        assertTrue(SafeHookGuard.isCircuitBroken(unitId))
        assertEquals(3, blockRuns.get())

        // 4th call bypasses immediately without entering block!
        val bypassed = SafeHookGuard.guardCall(
            unitId = unitId,
            bypass = { "bypassed_by_cb" },
            block = {
                blockRuns.incrementAndGet()
                "should_not_execute"
            }
        )
        assertEquals("bypassed_by_cb", bypassed)
        assertEquals(3, blockRuns.get())

        // Verify HostStatusWriter received degraded circuitBroken status asynchronously.
        assertTrue(statusWriter.flush(2_000L))
        val statusFile = File(ceRoot, "com.example.host/${HookConfigKeys.statusFileName(unitId)}")
        assertTrue(statusFile.exists())
        val json = JSONObject(statusFile.readText(Charsets.UTF_8))
        assertFalse(json.getBoolean("ok"))
        assertEquals("FAILED", json.getString("state"))
        assertEquals(12L, json.getLong(HostStatusWriter.FIELD_INIT_COST_MS))
        assertEquals(1L, json.getLong(HostStatusWriter.FIELD_SLOW_CALLS))
        assertTrue(json.getBoolean(HostStatusWriter.FIELD_CIRCUIT_BROKEN))
        assertTrue(json.getString("error").contains("Circuit broken"))

        // Reset circuit breaker -> unit resumes normal execution.
        assertTrue(SafeHookGuard.resetCircuitBreaker(unitId))
        assertFalse(SafeHookGuard.isCircuitBroken(unitId))
        val resumed = SafeHookGuard.guardCall(
            unitId = unitId,
            bypass = { "bypass" },
            block = {
                blockRuns.incrementAndGet()
                "recovered"
            }
        )
        assertEquals("recovered", resumed)
        assertEquals(4, blockRuns.get())
    }

    @Test
    fun consecutiveSevereTimeoutsTripCircuitBreaker() {
        val unitId = "slow_timeout_unit"
        val fakeNanos = AtomicLong(1_000_000_000L)
        SafeHookGuard.nanoClock = { fakeNanos.get() }
        SafeHookGuard.configureUnit(
            unitId,
            HookGuardPolicy(
                slowCallThresholdMs = 50L,
                severeTimeoutThresholdMs = 300L,
                maxConsecutiveFailures = 5,
                maxConsecutiveSevereTimeouts = 2
            )
        )

        // 1st severe timeout (350ms).
        SafeHookGuard.guardRun(unitId = unitId) {
            fakeNanos.addAndGet(350_000_000L)
        }
        assertFalse(SafeHookGuard.isCircuitBroken(unitId))

        // Fast call resets consecutiveSevereTimeouts counter.
        SafeHookGuard.guardRun(unitId = unitId) {
            fakeNanos.addAndGet(5_000_000L)
        }
        assertEquals(0, SafeHookGuard.getUnitMetrics(unitId)!!.consecutiveSevereTimeouts)

        // Two consecutive severe timeouts -> trips circuit breaker.
        repeat(2) {
            SafeHookGuard.guardRun(unitId = unitId) {
                fakeNanos.addAndGet(400_000_000L)
            }
        }
        assertTrue(SafeHookGuard.isCircuitBroken(unitId))
        val metrics = SafeHookGuard.getUnitMetrics(unitId)!!
        assertEquals(3L, metrics.slowCalls)
        assertTrue(metrics.circuitBreakReason!!.contains("Severe timeout"))
    }
}
