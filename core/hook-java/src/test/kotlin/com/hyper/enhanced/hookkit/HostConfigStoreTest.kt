package com.hyper.enhanced.hookkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class HostConfigStoreTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    @Test
    fun hotPathReadsUseLockFreeSnapshotWithZeroDiskIoWithinThrottleWindow() {
        val clock = AtomicLong(1_000L)
        val ceRoot = tempDir.newFolder("ce")
        val deRoot = tempDir.newFolder("de")
        val store = HostConfigStore(
            systemConfigPath = File(tempDir.root, "sys.json").path,
            cePathProvider = { pkg -> File(ceRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            dePathProvider = { pkg -> File(deRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            minRefreshIntervalMs = 5_000L,
            clockMs = { clock.get() },
            asyncRefreshEnabled = true
        )

        val ceFile = File(ceRoot, "com.example.host/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"feature":true}""", Charsets.UTF_8)
        }
        ceFile.setLastModified(1_700_000_000_000L)

        // Cold load reads disk once.
        val first = store.loadHostConfig("com.example.host")
        assertTrue(first.getBoolean("feature"))
        assertEquals(1L, store.stats().diskReads)
        assertEquals(1L, store.stats().statChecks)

        // Modify file on disk while still inside throttle window.
        ceFile.writeText("""{"globalEnabled":true,"feature":false,"extra":2}""", Charsets.UTF_8)
        ceFile.setLastModified(1_700_000_005_000L)
        clock.set(3_000L)

        // Hot-path reads MUST hit AtomicReference snapshot with zero stat or disk I/O.
        repeat(50) {
            val cached = store.getHostConfigSnapshot("com.example.host")
            assertSame(first, cached)
        }
        assertEquals(1L, store.stats().diskReads)
        assertEquals(1L, store.stats().statChecks)
        assertEquals(50L, store.stats().snapshotHits)

        // Advance clock past throttle window -> triggers non-blocking async refresh.
        clock.set(7_000L)
        val staleReturnedImmediately = store.getHostConfigSnapshot("com.example.host")
        assertTrue(staleReturnedImmediately.getBoolean("feature"))
        assertTrue(store.awaitPendingRefreshes(2_000L))

        val refreshed = store.getHostConfigSnapshot("com.example.host")
        assertFalse(refreshed.getBoolean("feature"))
        assertEquals(2, refreshed.getInt("extra"))
        assertEquals(2L, store.stats().diskReads)

        // Advance clock again with unchanged file -> stat checks, zero re-read/re-parse!
        clock.set(13_000L)
        store.getHostConfigSnapshot("com.example.host")
        assertTrue(store.awaitPendingRefreshes(2_000L))
        assertEquals(2L, store.stats().diskReads)
        assertEquals(3L, store.stats().statChecks)
    }

    @Test
    fun explicitForceRefreshBypassesThrottleWindowAndSupportsDeFallback() {
        val clock = AtomicLong(1_000L)
        val sysFile = tempDir.newFile("system_hook_config.json")
        sysFile.writeText("""{"globalEnabled":true}""", Charsets.UTF_8)

        val ceRoot = tempDir.newFolder("ce_sync")
        val deRoot = tempDir.newFolder("de_sync")
        val store = HostConfigStore(
            systemConfigPath = sysFile.path,
            cePathProvider = { pkg -> File(ceRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            dePathProvider = { pkg -> File(deRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            minRefreshIntervalMs = 60_000L,
            clockMs = { clock.get() }
        )

        val ceFile = File(ceRoot, "com.example.host/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"feature":true}""", Charsets.UTF_8)
        }
        ceFile.setLastModified(1_700_000_000_000L)

        val first = store.preloadHostConfig("com.example.host")
        assertTrue(first.getBoolean("feature"))

        ceFile.writeText("""{"globalEnabled":true,"feature":false,"extra":1}""", Charsets.UTF_8)
        ceFile.setLastModified(1_700_000_005_000L)

        // Explicit refresh bypasses the 60s throttle window immediately.
        val reloaded = store.refreshHostConfig("com.example.host")
        assertFalse(reloaded.getBoolean("feature"))
        assertEquals(1, reloaded.getInt("extra"))

        // DE fallback when CE does not exist.
        File(deRoot, "com.example.dehost/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"deOnly":true}""", Charsets.UTF_8)
        }
        assertFalse(store.loadHostConfig("com.example.dehost", includeDeviceProtected = false).has("deOnly"))
        assertTrue(store.loadHostConfig("com.example.dehost", includeDeviceProtected = true).getBoolean("deOnly"))

        // System config loading + explicit invalidation.
        val sysFirst = store.loadSystemConfig()
        assertTrue(sysFirst.getBoolean("globalEnabled"))
        store.invalidateSystemConfig()
        sysFile.writeText("""{"globalEnabled":false}""", Charsets.UTF_8)
        sysFile.setLastModified(1_700_000_010_000L)
        assertFalse(store.loadSystemConfig().getBoolean("globalEnabled"))
    }

    @Test
    fun peekSnapshotNeverBlocksOnColdMissAndSupportsAsyncPreload() {
        val ceRoot = tempDir.newFolder("ce_peek")
        val deRoot = tempDir.newFolder("de_peek")
        val store = HostConfigStore(
            systemConfigPath = File(tempDir.root, "sys_peek.json").path,
            cePathProvider = { pkg -> File(ceRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            dePathProvider = { pkg -> File(deRoot, "$pkg/hyper_enhanced_hook_config.json").path },
            minRefreshIntervalMs = 5_000L
        )

        File(ceRoot, "com.example.cold/hyper_enhanced_hook_config.json").apply {
            parentFile?.mkdirs()
            writeText("""{"globalEnabled":true,"coldLoaded":true}""", Charsets.UTF_8)
        }

        // Strict zero-IO peek before preload returns null with zero disk reads.
        assertNull(store.peekHostConfigSnapshot("com.example.cold", triggerAsyncPreload = false))
        assertEquals(0L, store.stats().diskReads)

        // Trigger async preload without blocking.
        assertNull(store.peekHostConfigSnapshot("com.example.cold", triggerAsyncPreload = true))
        assertTrue(store.awaitPendingRefreshes(2_000L))

        val loaded = store.peekHostConfigSnapshot("com.example.cold")
        assertNotNull(loaded)
        assertTrue(loaded!!.getBoolean("coldLoaded"))
    }

    @Test
    fun returnsEmptyJsonForCorruptedOrMissingFilesAndHandlesConcurrentReads() {
        val store = HostConfigStore(
            systemConfigPath = File(tempDir.root, "missing_sys.json").path,
            cePathProvider = { pkg -> File(tempDir.root, "missing/$pkg.json").path },
            dePathProvider = { pkg -> File(tempDir.root, "missing_de/$pkg.json").path }
        )

        assertEquals(0, store.loadHostConfig("com.example.missing").length())

        val broken = tempDir.newFile("broken.json")
        broken.writeText("{not-json", Charsets.UTF_8)
        assertEquals(0, store.loadFile(broken).length())
        assertEquals(1L, store.stats().parseFailures)

        val valid = tempDir.newFile("valid_concurrent.json")
        valid.writeText("""{"globalEnabled":true,"k":"v"}""", Charsets.UTF_8)
        store.refreshFile(valid)

        val pool = Executors.newFixedThreadPool(4)
        val latch = CountDownLatch(4)
        repeat(4) {
            pool.submit {
                try {
                    repeat(100) {
                        assertEquals("v", store.getFileSnapshot(valid).getString("k"))
                    }
                } finally {
                    latch.countDown()
                }
            }
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        pool.shutdown()
    }
}
