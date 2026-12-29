package com.hyper.enhanced.systemtweaks.common

import com.hyper.enhanced.hookkit.HostConfigStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class SystemTweaksConfigSupportTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun jsonParser_parsesBooleansAndIntsSafely() {
        val raw = """{"globalEnabled":false,"count":50,"neg":-3,"ignored":"true"}"""
        val bools = SystemTweaksJsonParser.parseBooleans(raw)
        val ints = SystemTweaksJsonParser.parseInts(raw)
        assertEquals(false, bools["globalEnabled"])
        assertEquals(null, bools["ignored"])
        assertEquals(50, ints["count"])
        assertEquals(-3, ints["neg"])

        assertTrue(SystemTweaksJsonParser.parseBooleans(null).isEmpty())
        assertTrue(SystemTweaksJsonParser.parseBooleans("bad").isEmpty())
        assertTrue(SystemTweaksJsonParser.parseInts("{}").isEmpty())
    }

    @Test
    fun snapshotConfigBinder_cachesMappedInstanceByJsonObjectIdentity() {
        val mapCount = AtomicInteger(0)
        val binder = SnapshotConfigBinder(defaultValue = "default") { json ->
            mapCount.incrementAndGet()
            json.optString("mode", "default")
        }

        val firstJson = JSONObject("""{"mode":"a"}""")
        val first = binder.bind(firstJson)
        val firstAgain = binder.bind(firstJson)
        assertEquals("a", first)
        assertSame(first, firstAgain)
        assertEquals(1, mapCount.get())

        val secondJson = JSONObject("""{"mode":"b"}""")
        val second = binder.bind(secondJson)
        assertEquals("b", second)
        assertEquals(2, mapCount.get())

        // Empty JSON falls back to default without invoking mapper.
        assertEquals("default", binder.bind(JSONObject()))
        assertEquals(2, mapCount.get())
    }

    @Test
    fun snapshotConfigBinder_integratesWithHostConfigStoreWithoutHotPathReparsing() {
        val configFile = tempFolder.newFile("system_hook_config.json")
        configFile.writeText("""{"globalEnabled":true,"systemMediaVolumeSteps":50}""", Charsets.UTF_8)

        val clock = AtomicLong(1_000L)
        val store = HostConfigStore(
            systemConfigPath = configFile.absolutePath,
            minRefreshIntervalMs = 5_000L,
            clockMs = { clock.get() },
            asyncRefreshEnabled = false
        )
        val mapCount = AtomicInteger(0)
        val binder = SnapshotConfigBinder(defaultValue = 30) { json ->
            mapCount.incrementAndGet()
            json.optInt("systemMediaVolumeSteps", 30)
        }

        // Cold preload reads once.
        assertEquals(50, binder.preloadSystem(store))
        assertEquals(1, mapCount.get())

        // Subsequent hot-path snapshots within throttle window reuse the same JSONObject and mapped value.
        clock.set(2_000L)
        assertEquals(50, binder.snapshotSystem(store))
        assertEquals(50, binder.snapshotSystem(store))
        assertEquals(1, mapCount.get())
        assertEquals(1L, store.stats().diskReads)

        // Update file and trigger explicit refresh.
        configFile.writeText("""{"globalEnabled":false,"systemMediaVolumeSteps":75}""", Charsets.UTF_8)
        configFile.setLastModified(System.currentTimeMillis() + 5_000L)
        clock.set(10_000L)
        assertEquals(75, binder.preloadSystem(store))
        assertEquals(2, mapCount.get())
        assertFalse(store.getSystemConfigSnapshot().optBoolean("globalEnabled", true))
    }
}
