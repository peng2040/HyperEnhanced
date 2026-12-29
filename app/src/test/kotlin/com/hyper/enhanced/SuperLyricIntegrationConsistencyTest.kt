package com.hyper.enhanced

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.hook.HyperEnhancedHookCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperLyricIntegrationConsistencyTest {

    @Test
    fun hostCatalogAndHookCatalogCoverAll14SuperLyricMusicPackages() {
        assertEquals(14, HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.size)
        assertEquals("superlyric:system", HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH)
        assertEquals("com.hchen.superlyric", HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE)
        assertEquals("feature_superlyric_group", HostCatalogRegistry.KEY_SUPERLYRIC_GROUP)

        val catalog = HyperEnhancedHookCatalog.buildDefault()
        assertTrue(
            "system_server must include SuperLyricHookPlugin",
            catalog.systemServerPlugins.any { it.pluginId.contains("superlyric", ignoreCase = true) }
        )
        for (musicPkg in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES) {
            assertTrue(
                "Music package $musicPkg must be registered in HyperEnhancedHookCatalog",
                catalog.pluginsForPackage(musicPkg).isNotEmpty()
            )
        }
    }
}
