package com.hyper.enhanced

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.hook.HyperEnhancedHookCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FanqieIntegrationConsistencyTest {

    private fun resolveAppMainDir(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate app/src/main from CWD: ${File(".").absolutePath}")
    }

    @Test
    fun hostCatalogAndHookCatalogCoverFanqie() {
        assertEquals("com.dragon.read", HostCatalogRegistry.PKG_FANQIE)
        assertEquals("dev.operit.fanqiehook", HostCatalogRegistry.PKG_FANQIE_STANDALONE)
        val catalog = HyperEnhancedHookCatalog.buildDefault()
        assertTrue(
            "HyperEnhancedHookCatalog must register FanqieHookPlugin for com.dragon.read",
            catalog.pluginsForPackage(HostCatalogRegistry.PKG_FANQIE).isNotEmpty()
        )
    }

    @Test
    fun scopeListIncludesFanqieOnlyAndExcludesHongguo() {
        val scopeFile = File(resolveAppMainDir(), "resources/META-INF/xposed/scope.list")
        val scopes = scopeFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        assertTrue("scope.list must contain com.dragon.read", "com.dragon.read" in scopes)
        assertFalse("scope.list must not contain com.phoenix.read", "com.phoenix.read" in scopes)
    }

    @Test
    fun manifestQueriesDeclareFanqieAndStandaloneModule() {
        val mainDir = resolveAppMainDir()
        val mainManifest = File(mainDir, "AndroidManifest.xml").readText()
        assertFalse(mainManifest.contains("""<package android:name="com.dragon.read" />"""))
        assertFalse(mainManifest.contains("""<package android:name="dev.operit.fanqiehook" />"""))

        for (overlay in listOf("debug", "privateStable")) {
            val overlayManifest = File(mainDir.parentFile, "$overlay/AndroidManifest.xml").readText()
            assertTrue("$overlay manifest must declare com.dragon.read", overlayManifest.contains("""<package android:name="com.dragon.read" />"""))
            assertTrue("$overlay manifest must declare dev.operit.fanqiehook", overlayManifest.contains("""<package android:name="dev.operit.fanqiehook" />"""))
        }
    }
}
