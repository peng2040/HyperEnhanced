package com.hyper.enhanced.platform.hookcatalog

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageHookRouterTest {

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

        val results = router.dispatchPlugins(
            plugins = catalog.pluginsForPackage("com.example.host"),
            phase = "onPackageReady(com.example.host)"
        ) { plugin ->
            invoked += plugin.pluginId
            if (plugin.pluginId == "failing_plugin") {
                throw IllegalStateException("simulated hook crash")
            }
        }

        assertEquals(listOf("failing_plugin", "healthy_plugin", "second_healthy"), invoked)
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
}
