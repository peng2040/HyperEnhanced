package com.hyper.enhanced.platform.hookcatalog

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class PackageHookRouterTest {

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

    private class StubPlugin(
        override val pluginId: String,
        override val targetPackages: Set<String> = emptySet(),
        override val handlesSystemServer: Boolean = false
    ) : FeatureHookPlugin

    @Test
    fun catalogRegistersMultiplePluginsPerPackageAndSystemServer() {
        val sysPlugin = StubPlugin("sys_plugin", handlesSystemServer = true)
        val p1 = StubPlugin("plugin_one", targetPackages = setOf("com.example.host"))
        val p2 = StubPlugin("plugin_two", targetPackages = setOf("com.example.host", "com.example.other"))

        val profile = HostPackageProfile(
            packageName = "com.example.host",
            ceConfigPath = "/data/data/com.example.host/files/hyper_enhanced_hook_config.json",
            deConfigPath = null,
            restartPolicy = HostRestartPolicy.FORCE_STOP_HOST,
            unitStatusSpecs = listOf(
                UnitStatusSpec(unitId = "u1", healthKey = "host:u1"),
                UnitStatusSpec(unitId = "u2", healthKey = "host:u2", optional = true)
            )
        )

        val catalog = PackageHookCatalog.builder()
            .registerPlugin(sysPlugin)
            .registerPlugin(p1)
            .registerPlugin(p2)
            .registerHostProfile(profile)
            .build()

        assertEquals(listOf("sys_plugin"), catalog.systemServerPlugins.map { it.pluginId })
        assertEquals(listOf("plugin_one", "plugin_two"), catalog.pluginsForPackage("com.example.host").map { it.pluginId })
        assertEquals(listOf("plugin_two"), catalog.pluginsForPackage("com.example.other").map { it.pluginId })
        assertEquals(emptyList<FeatureHookPlugin>(), catalog.pluginsForPackage("com.example.missing"))
        assertEquals(2, catalog.allUnitStatusSpecs().size)
        assertNotNull(catalog.profileForPackage("com.example.host"))
    }

    @Test
    fun routerIsolatesPluginExceptionsAndContinuesSiblingPlugins() {
        val p1 = StubPlugin("failing_plugin", targetPackages = setOf("com.example.host"))
        val p2 = StubPlugin("healthy_plugin", targetPackages = setOf("com.example.host"))
        val p3 = StubPlugin("second_healthy", targetPackages = setOf("com.example.host"))

        val catalog = PackageHookCatalog.builder()
            .registerPlugin(p1)
            .registerPlugin(p2)
            .registerPlugin(p3)
            .build()
        val router = PackageHookRouter(catalog)
        val invoked = mutableListOf<String>()
        val callerThread = Thread.currentThread()
        val observedThreads = mutableListOf<Thread>()

        val results = router.dispatchPlugins(
            plugins = catalog.pluginsForPackage("com.example.host"),
            phase = "onPackageReady(com.example.host)"
        ) { plugin ->
            observedThreads += Thread.currentThread()
            invoked += plugin.pluginId
            if (plugin.pluginId == "failing_plugin") {
                throw IllegalStateException("simulated hook crash")
            }
        }

        assertEquals(listOf("failing_plugin", "healthy_plugin", "second_healthy"), invoked)
        assertTrue(observedThreads.all { it === callerThread })
        assertEquals(3, results.size)
        assertFalse(results[0].succeeded)
        assertTrue(results[0].error is IllegalStateException)
        assertTrue(results[1].succeeded)
        assertTrue(results[2].succeeded)
    }

    @Test
    fun systemServerDispatchRoutesOnlySystemServerPlugins() {
        val sys1 = StubPlugin("sys_a", handlesSystemServer = true)
        val sys2 = StubPlugin("sys_b", handlesSystemServer = true)
        val appOnly = StubPlugin("app_only", targetPackages = setOf("com.example.app"))

        val catalog = PackageHookCatalog.builder()
            .registerPlugin(sys1)
            .registerPlugin(sys2)
            .registerPlugin(appOnly)
            .build()
        val router = PackageHookRouter(catalog)
        val invoked = mutableListOf<String>()

        val results = router.dispatchPlugins(
            plugins = catalog.systemServerPlugins,
            phase = "onSystemServerStarting"
        ) { plugin ->
            invoked += plugin.pluginId
            if (plugin.pluginId == "sys_a") error("system_server sub-hook boom")
        }

        assertEquals(listOf("sys_a", "sys_b"), invoked)
        assertFalse(results[0].succeeded)
        assertTrue(results[1].succeeded)
    }

    @Test
    fun recordsInitDurationSlowInitFlagAndPropagatesToSafeHookGuard() {
        val p1 = StubPlugin("timed_plugin", targetPackages = setOf("com.example.host"))
        val catalog = PackageHookCatalog.builder().registerPlugin(p1).build()
        val fakeNanos = AtomicLong(1_000_000_000L)
        val dispatchedMetrics = mutableListOf<PluginInitMetric>()

        val router = PackageHookRouter(
            catalog = catalog,
            config = PluginDispatchConfig(
                slowInitThresholdMs = 30L,
                initTimeoutMs = 500L,
                enforceHardTimeout = false
            ),
            nanoClock = { fakeNanos.get() },
            wallClockMs = { 999_000L },
            onPluginDispatched = { dispatchedMetrics += it }
        )

        val results = router.dispatchPlugins(
            plugins = catalog.pluginsForPackage("com.example.host"),
            phase = "onPackageReady(com.example.host)",
            packageName = "com.example.host",
            statusWriter = null
        ) {
            fakeNanos.addAndGet(65_000_000L)
        }

        assertEquals(1, results.size)
        assertTrue(results[0].succeeded)
        assertEquals(65L, results[0].initCostMs)
        assertTrue(results[0].slowInit)
        assertFalse(results[0].timedOut)
        assertEquals(65L, SafeHookGuard.getUnitMetrics("timed_plugin")?.initCostMs)
        assertEquals(1, dispatchedMetrics.size)
        assertEquals(65L, router.getPluginMetric("timed_plugin")?.initCostMs)
    }

    @Test
    fun featureHookPluginSupportsOnPackageLoadedDefaultAndOverride() {
        val loaded = AtomicInteger(0)
        val p1 = object : FeatureHookPlugin {
            override val pluginId = "loaded_override"
            override val targetPackages = setOf("com.example.host")
            override fun onPackageLoaded(context: com.hyper.enhanced.hookkit.HookRuntimeContext) {
                loaded.incrementAndGet()
            }
        }
        val p2 = StubPlugin("loaded_default", targetPackages = setOf("com.example.host"))
        val catalog = PackageHookCatalog.builder()
            .registerPlugin(p1)
            .registerPlugin(p2)
            .build()
        val router = PackageHookRouter(catalog)
        val invoked = mutableListOf<String>()

        val results = router.dispatchPlugins(
            plugins = catalog.pluginsForPackage("com.example.host"),
            phase = "onPackageLoaded(com.example.host)"
        ) { plugin ->
            invoked += plugin.pluginId
        }
        assertEquals(listOf("loaded_override", "loaded_default"), invoked)
        assertTrue(results.all { it.succeeded })
        assertEquals(0, loaded.get())
    }

    @Test
    fun hardTimeoutIsolatesHungPluginTripsCircuitBreakerWritesDegradedStatusAndRunsSiblings() {
        val hung = StubPlugin("hung_plugin", targetPackages = setOf("com.example.host"))
        val sibling = StubPlugin("sibling_plugin", targetPackages = setOf("com.example.host"))
        val catalog = PackageHookCatalog.builder()
            .registerPlugin(hung)
            .registerPlugin(sibling)
            .build()

        val ceRoot = tempDir.newFolder("router_status")
        val statusWriter = HostStatusWriter(
            pidProvider = { 321 },
            clockMs = { 888_000L },
            ceStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            deStatusPathProvider = { pkg, unitId ->
                File(ceRoot, "de/$pkg/${HookConfigKeys.statusFileName(unitId)}").path
            },
            debounceWindowMs = 5L
        )
        val router = PackageHookRouter(
            catalog = catalog,
            config = PluginDispatchConfig(
                slowInitThresholdMs = 30L,
                initTimeoutMs = 800L,
                enforceHardTimeout = true
            )
        )

        val siblingRan = AtomicInteger(0)
        val releaseHung = CountDownLatch(1)
        val results = try {
            router.dispatchPlugins(
                plugins = catalog.pluginsForPackage("com.example.host"),
                phase = "onPackageReady(com.example.host)",
                packageName = "com.example.host",
                statusWriter = statusWriter
            ) { plugin ->
                if (plugin.pluginId == "hung_plugin") {
                    try {
                        releaseHung.await(5, TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        // Interrupted by timeout isolation.
                    }
                } else {
                    siblingRan.incrementAndGet()
                }
            }
        } finally {
            releaseHung.countDown()
        }

        assertEquals(2, results.size)
        assertFalse(results[0].succeeded)
        assertTrue(results[0].timedOut)
        assertTrue(results[0].circuitBroken)
        assertTrue(SafeHookGuard.isCircuitBroken("hung_plugin"))

        assertTrue(results[1].succeeded)
        assertEquals(1, siblingRan.get())

        assertTrue(statusWriter.flush(2_000L))
        val statusFile = File(ceRoot, "com.example.host/${HookConfigKeys.statusFileName("hung_plugin")}")
        assertTrue(statusFile.exists())
        val json = JSONObject(statusFile.readText(Charsets.UTF_8))
        assertFalse(json.getBoolean("ok"))
        assertEquals("FAILED", json.getString("state"))
        assertTrue(json.getBoolean(HostStatusWriter.FIELD_CIRCUIT_BROKEN))
        assertTrue(json.getLong(HostStatusWriter.FIELD_INIT_COST_MS) >= 0L)

        // Subsequent dispatch skips already circuit-broken plugin without invoking it again.
        val hungReinvoked = AtomicInteger(0)
        val secondPass = router.dispatchPlugins(
            plugins = listOf(hung),
            phase = "onPackageReady(com.example.host)",
            packageName = "com.example.host",
            statusWriter = statusWriter
        ) {
            hungReinvoked.incrementAndGet()
        }
        assertEquals(0, hungReinvoked.get())
        assertTrue(secondPass[0].circuitBroken)
        assertFalse(secondPass[0].succeeded)
    }
}
