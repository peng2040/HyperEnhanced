package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class HostStatusWriterTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun writesExclusiveUnitStatusFileAsynchronouslyWithDiagnosticFieldsAndNoLeftoverTmp() {
        val ceRoot = tempDir.newFolder("ce")
        val deRoot = tempDir.newFolder("de")
        val writer = HostStatusWriter(
            pidProvider = { 4321 },
            clockMs = { 123_456L },
            ceStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            deStatusPathProvider = { pkg, unitId ->
                File(deRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            debounceWindowMs = 20L
        )

        val unitA = writer.writeUnitStatus(
            packageName = "com.example.host",
            unitId = "unit_a",
            state = HookHealthState.PARTIAL,
            error = "line1\n\"quoted\" error",
            initCostMs = 18L,
            slowCalls = 3L,
            circuitBroken = false
        )
        val unitB = writer.writeUnitStatus(
            packageName = "com.example.host",
            unitId = "unit_b",
            state = HookHealthState.FAILED,
            diagnostics = HookStatusDiagnostics(
                initCostMs = 42L,
                slowCalls = 7L,
                circuitBroken = true
            ),
            error = "circuit tripped"
        )

        assertNotNull(unitA)
        assertNotNull(unitB)
        assertTrue(unitA!!.name != unitB!!.name)
        assertTrue(writer.flush(2_000L))

        val jsonA = JSONObject(unitA.readText(Charsets.UTF_8))
        assertEquals("unit_a", jsonA.getString("unitId"))
        assertTrue(jsonA.getBoolean("ok"))
        assertTrue(jsonA.getBoolean("partial"))
        assertEquals("PARTIAL", jsonA.getString("state"))
        assertEquals(123_456L, jsonA.getLong("ts"))
        assertEquals("line1 \"quoted\" error", jsonA.getString("error"))
        assertEquals(18L, jsonA.getLong(HostStatusWriter.FIELD_INIT_COST_MS))
        assertEquals(3L, jsonA.getLong(HostStatusWriter.FIELD_SLOW_CALLS))
        assertFalse(jsonA.getBoolean(HostStatusWriter.FIELD_CIRCUIT_BROKEN))

        val jsonB = JSONObject(unitB.readText(Charsets.UTF_8))
        assertEquals("unit_b", jsonB.getString("unitId"))
        assertFalse(jsonB.getBoolean("ok"))
        assertFalse(jsonB.getBoolean("partial"))
        assertEquals("FAILED", jsonB.getString("state"))
        assertEquals(42L, jsonB.getLong(HostStatusWriter.FIELD_INIT_COST_MS))
        assertEquals(7L, jsonB.getLong(HostStatusWriter.FIELD_SLOW_CALLS))
        assertTrue(jsonB.getBoolean(HostStatusWriter.FIELD_CIRCUIT_BROKEN))

        val hostFiles = File(ceRoot, "com.example.host").listFiles().orEmpty().map { it.name }
        assertTrue(hostFiles.none { it.endsWith(".tmp") })
        assertEquals(2, hostFiles.size)
    }

    @Test
    fun deduplicatesIdenticalStatesAndCoalescesBurstUpdates() {
        val clock = AtomicLong(10_000L)
        val ceRoot = tempDir.newFolder("dedup_ce")
        val writer = HostStatusWriter(
            pidProvider = { 101 },
            clockMs = { clock.get() },
            ceStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            deStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "de/$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            debounceWindowMs = 200L,
            sameStateThrottleMs = 60_000L
        )

        // Burst of different states within debounce window -> coalesced to latest ("FAILED").
        writer.writeUnitStatus("com.example.host", "burst_unit", HookHealthState.OK, initCostMs = 5L)
        writer.writeUnitStatus("com.example.host", "burst_unit", HookHealthState.PARTIAL, error = "step2")
        val target = writer.writeUnitStatus(
            "com.example.host",
            "burst_unit",
            HookHealthState.FAILED,
            error = "final_err",
            circuitBroken = true
        )
        assertTrue(writer.flush(2_000L))

        assertEquals(1L, writer.stats().diskWrites)
        assertEquals(2L, writer.stats().coalesced)
        val parsed = JSONObject(target!!.readText(Charsets.UTF_8))
        assertEquals("FAILED", parsed.getString("state"))
        assertEquals("final_err", parsed.getString("error"))
        assertTrue(parsed.getBoolean(HostStatusWriter.FIELD_CIRCUIT_BROKEN))

        // Repeat identical semantic status (even with newer ts) -> deduplicated, 0 new disk writes!
        clock.set(15_000L)
        repeat(10) {
            writer.writeUnitStatus(
                "com.example.host",
                "burst_unit",
                HookHealthState.FAILED,
                error = "final_err",
                circuitBroken = true
            )
        }
        assertTrue(writer.flush(2_000L))
        assertEquals(1L, writer.stats().diskWrites)
        assertEquals(10L, writer.stats().dedupSkipped)

        // Advance clock past sameStateThrottleMs -> allowed to refresh ts on disk.
        clock.set(80_000L)
        writer.writeUnitStatus(
            "com.example.host",
            "burst_unit",
            HookHealthState.FAILED,
            error = "final_err",
            circuitBroken = true
        )
        assertTrue(writer.flush(2_000L))
        assertEquals(2L, writer.stats().diskWrites)
    }

    @Test
    fun writesOnBackgroundDaemonLowPriorityThreadNotCallerThread() {
        val ceRoot = tempDir.newFolder("thread_ce")
        val workerThreadName = AtomicReference<String>()
        val workerIsDaemon = AtomicBoolean(false)
        val workerPriority = AtomicLong(0L)
        val customExecutor = ScheduledThreadPoolExecutor(1) { r ->
            Thread({
                val current = Thread.currentThread()
                workerThreadName.set(current.name)
                workerIsDaemon.set(current.isDaemon)
                workerPriority.set(current.priority.toLong())
                r.run()
            }, "Test-StatusWriter-Daemon").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
        try {
            val writer = HostStatusWriter(
                pidProvider = { 55 },
                clockMs = { 777L },
                ceStatusPathProvider = { pkg, unitId ->
                    File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
                },
                deStatusPathProvider = { pkg, unitId ->
                    File(ceRoot, "de/$pkg/${HookConfigKeys.statusFileName(unitId)}").path
                },
                debounceWindowMs = 10L,
                writerExecutor = customExecutor
            )
            val callerName = Thread.currentThread().name
            writer.writeUnitStatus("com.example.host", "bg_unit", HookHealthState.OK)
            assertTrue(writer.flush(2_000L))

            assertTrue(workerThreadName.get() != callerName)
            assertEquals("Test-StatusWriter-Daemon", workerThreadName.get())
            assertTrue(workerIsDaemon.get())
            assertEquals(Thread.MIN_PRIORITY.toLong(), workerPriority.get())
        } finally {
            customExecutor.shutdownNow()
        }
    }

    @Test
    fun writesLegacyStatusPathForBackwardsCompatibility() {
        val ceRoot = tempDir.newFolder("legacy_ce")
        val deRoot = tempDir.newFolder("legacy_de")
        val writer = HostStatusWriter(
            pidProvider = { 99 },
            clockMs = { 555L },
            ceStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            deStatusPathProvider = { pkg, unitId ->
                File(deRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            debounceWindowMs = 10L
        )

        val file = writer.writeLegacyStatus(
            packageName = "com.example.host",
            ok = false,
            error = "boom",
            deviceProtected = true
        )
        assertNotNull(file)
        assertTrue(writer.flush(2_000L))
        assertEquals(HookConfigKeys.HOOK_STATUS_FILENAME, file!!.name)
        assertTrue(file.path.startsWith(deRoot.path))

        val json = JSONObject(file.readText(Charsets.UTF_8))
        assertFalse(json.getBoolean("ok"))
        assertEquals("FAILED", json.getString("state"))
        assertEquals("boom", json.getString("error"))
    }

    @Test
    fun concurrentMultiUnitWritesNeverClobberEachOther() {
        val ceRoot = tempDir.newFolder("concurrent_ce")
        val writer = HostStatusWriter(
            pidProvider = { 777 },
            clockMs = { 999L },
            ceStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            deStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "de/$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            debounceWindowMs = 15L
        )

        val pool = Executors.newFixedThreadPool(4)
        for (i in 0 until 12) {
            pool.submit {
                repeat(20) {
                    writer.writeUnitStatus(
                        packageName = "com.example.host",
                        unitId = "u_$i",
                        state = if (i % 2 == 0) HookHealthState.OK else HookHealthState.FAILED
                    )
                }
            }
        }
        pool.shutdown()
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(writer.flush(5_000L))

        val hostDir = File(ceRoot, "com.example.host")
        val files = hostDir.listFiles().orEmpty()
        assertEquals(12, files.size)
        assertTrue(files.none { it.name.endsWith(".tmp") })
        for (f in files) {
            val parsed = JSONObject(f.readText(Charsets.UTF_8))
            assertTrue(parsed.has("unitId"))
        }
    }
}
