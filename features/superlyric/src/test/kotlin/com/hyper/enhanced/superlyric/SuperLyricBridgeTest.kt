package com.hyper.enhanced.superlyric

import com.hchen.hooktool.HookToolBridge
import com.hchen.hooktool.ModuleConfig
import com.hchen.superlyric.data.SupportedApps
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperLyricBridgeTest {

    @Test
    fun registryMatchesUpstreamSupportedPackages() {
        assertEquals(SupportedApps.PACKAGES, SuperLyricRegistry.supportedPackages())
        assertEquals(
            SupportedApps.PACKAGES,
            SuperLyricConstants.SUPPORTED_MUSIC_APPS.map { it.packageName }.toSet()
        )
        assertEquals(14, SuperLyricConstants.SUPPORTED_MUSIC_APPS.size)
        for (pkg in SupportedApps.PACKAGES) {
            assertTrue("Expected supported: $pkg", SuperLyricRegistry.isSupportedMusicPackage(pkg))
            assertNotNull("Expected provider for: $pkg", SuperLyricRegistry.createProvider(pkg))
        }
        assertFalse(SuperLyricRegistry.isSupportedMusicPackage("com.example.unknown"))
        assertNull(SuperLyricRegistry.createProvider("com.example.unknown"))
    }

    @Test
    fun configDefaultsEnableSystemAndMusicApps() {
        val cfg = SuperLyricConfigParser.parse(null as String?)
        assertTrue(cfg.isSystemServiceEffective())
        assertTrue(cfg.isMusicAppEffective("com.netease.cloudmusic"))
        assertEquals(0, cfg.logLevel)
        assertEquals(0, cfg.dexKitCacheVersion)
    }

    @Test
    fun configRespectsThreeLayerGatingAndDisabledApps() {
        val globalOff = SuperLyricConfigParser.parse("""{"globalEnabled":false,"superLyricMasterEnabled":true,"superLyricSystemServiceEnabled":true}""")
        assertFalse(globalOff.isSystemServiceEffective())
        assertFalse(globalOff.isMusicAppEffective("com.spotify.music"))

        val masterOff = SuperLyricConfigParser.parse("""{"globalEnabled":true,"superLyricMasterEnabled":false,"superLyricSystemServiceEnabled":true}""")
        assertFalse(masterOff.isSystemServiceEffective())
        assertFalse(masterOff.isMusicAppEffective("com.spotify.music"))

        val partialOff = SuperLyricConfigParser.parse(
            """{"globalEnabled":true,"superLyricMasterEnabled":true,"superLyricSystemServiceEnabled":false,"superLyricDisabledApps":["com.spotify.music",""],"superLyricLogLevel":3,"superLyricDexKitCacheVersion":7}"""
        )
        assertFalse(partialOff.isSystemServiceEffective())
        assertFalse(partialOff.isMusicAppEffective("com.spotify.music"))
        assertTrue(partialOff.isMusicAppEffective("com.netease.cloudmusic"))
        assertEquals(setOf("com.spotify.music"), partialOff.disabledApps)
        assertEquals(3, partialOff.logLevel)
        assertEquals(7, partialOff.dexKitCacheVersion)
    }

    @Test
    fun logLevelMappingMatchesUpstreamConvention() {
        assertEquals(ModuleConfig.LOG_I, SuperLyricConfigParser.toHookToolLogLevel(0))
        assertEquals(ModuleConfig.LOG_W, SuperLyricConfigParser.toHookToolLogLevel(1))
        assertEquals(ModuleConfig.LOG_E, SuperLyricConfigParser.toHookToolLogLevel(2))
        assertEquals(ModuleConfig.LOG_D, SuperLyricConfigParser.toHookToolLogLevel(3))
        assertEquals(ModuleConfig.LOG_I, SuperLyricConfigParser.toHookToolLogLevel(99))
    }

    @Test
    fun hookToolBridgePackageAndCoordinatorUnitsStayIntact() {
        assertEquals("com.hchen.hooktool.HookToolBridge", HookToolBridge::class.java.name)
        assertEquals("superlyric_system", SuperLyricHookCoordinator.UNIT_SYSTEM)
        assertEquals("superlyric_host", SuperLyricHookCoordinator.UNIT_HOST)
        val cfg = SuperLyricConfigParser.parse(
            JSONObject()
                .put(SuperLyricConstants.KEY_GLOBAL_ENABLED, false)
                .put(SuperLyricConstants.KEY_MASTER_ENABLED, true)
                .put(SuperLyricConstants.KEY_SYSTEM_SERVICE_ENABLED, true)
        )
        assertFalse(cfg.isSystemServiceEffective())
        assertFalse(cfg.isMusicAppEffective("com.tencent.qqmusic"))
    }
}
