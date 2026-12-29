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
import java.util.concurrent.TimeUnit

class HostStatusWriterTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun writesExclusiveUnitStatusFileAtomicallyWithNoLeftoverTmp() {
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
            }
        )

        val unitA = writer.writeUnitStatus(
            packageName = "com.example.host",
            unitId = "unit_a",
            state = HookHealthState.PARTIAL,
            error = "line1\n\"quoted\" error"
        )
        val unitB = writer.writeUnitStatus(
            packageName = "com.example.host",
            unitId = "unit_b",
            state = HookHealthState.OK
        )

        assertNotNull(unitA)
        assertNotNull(unitB)
        assertTrue(unitA!!.name != unitB!!.name)

        val jsonA = JSONObject(unitA.readText(Charsets.UTF_8))
        assertEquals("unit_a", jsonA.getString("unitId"))
        assertTrue(jsonA.getBoolean("ok"))
        assertTrue(jsonA.getBoolean("partial"))
        assertEquals("PARTIAL", jsonA.getString("state"))
        assertEquals(123_456L, jsonA.getLong("ts"))
        assertEquals("line1 \"quoted\" error", jsonA.getString("error"))

        val jsonB = JSONObject(unitB.readText(Charsets.UTF_8))
        assertEquals("unit_b", jsonB.getString("unitId"))
        assertTrue(jsonB.getBoolean("ok"))
        assertFalse(jsonB.getBoolean("partial"))
        assertEquals("OK", jsonB.getString("state"))
        assertFalse(jsonB.has("error"))

        val hostFiles = File(ceRoot, "com.example.host").listFiles().orEmpty().map { it.name }
        assertTrue(hostFiles.none { it.endsWith(".tmp") })
        assertEquals(2, hostFiles.size)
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
            }
        )

        val file = writer.writeLegacyStatus(
            packageName = "com.example.host",
            ok = false,
            error = "boom",
            deviceProtected = true
        )
        assertNotNull(file)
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
            }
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
