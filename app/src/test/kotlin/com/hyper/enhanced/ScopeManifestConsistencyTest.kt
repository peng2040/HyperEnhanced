package com.hyper.enhanced

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.hook.HyperEnhancedHookCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies consistency across:
 * 1. `app/src/main/resources/META-INF/xposed/{scope.list, java_init.list, native_init.list}`
 * 2. `app/src/main/AndroidManifest.xml` `<queries>`
 * 3. [HostCatalogRegistry]
 * 4. [HyperEnhancedHookCatalog]
 */
class ScopeManifestConsistencyTest {

    private fun resolveAppMainDir(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate app/src/main from CWD: ${File(".").absolutePath}")
    }

    @Test
    fun xposedInitListsMatchExpectedExternalContracts() {
        val xposedDir = File(resolveAppMainDir(), "resources/META-INF/xposed")
        val javaInit = File(xposedDir, "java_init.list").readText().trim()
        val nativeInit = File(xposedDir, "native_init.list").readText().trim()

        assertEquals("com.hyper.enhanced.hook.HyperEnhancedHookEntry", javaInit)
        assertEquals("libhyper_enhanced_home.so", nativeInit)
    }

    @Test
    fun scopeListMatchesHostCatalogRegistryAndHookCatalog() {
        val scopeFile = File(resolveAppMainDir(), "resources/META-INF/xposed/scope.list")
        val declaredScopes = scopeFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val registryScopes = HostCatalogRegistry.ALL_HOSTS.map { it.packageName }.toSet()
        assertEquals(
            "scope.list must match HostCatalogRegistry.ALL_HOSTS",
            registryScopes,
            declaredScopes
        )

        val catalog = HyperEnhancedHookCatalog.buildDefault()
        assertTrue(
            "HyperEnhancedHookCatalog must register system_server plugins",
            catalog.systemServerPlugins.isNotEmpty()
        )
        // All declared scopes except "system" (handled via system_server) and "com.miui.home" (native runtime)
        // must have at least one Java hook plugin registered in HyperEnhancedHookCatalog.
        val expectedJavaPackages = declaredScopes - setOf(
            HostCatalogRegistry.PKG_SYSTEM,
            HostCatalogRegistry.PKG_MIUI_HOME
        )
        val registeredPackages = catalog.registeredPackages
        assertEquals(
            "HyperEnhancedHookCatalog registered packages must cover all non-native scopes",
            expectedJavaPackages,
            registeredPackages
        )
    }

    @Test
    fun manifestQueriesCoverAllQueryableHostsAndStandaloneConflictApps() {
        val mainDir = resolveAppMainDir()
        val manifests = listOf(
            File(mainDir, "AndroidManifest.xml"),
            File(mainDir.parentFile, "debug/AndroidManifest.xml")
        )
        val queriedPackages = manifests.flatMap { file ->
            Regex("""<package\s+android:name="([^"]+)"\s*/>""")
                .findAll(file.readText())
                .map { it.groupValues[1] }
                .toList()
        }.toSet()

        val mainQueriedPackages = Regex("""<package\s+android:name="([^"]+)"\s*/>""")
            .findAll(File(mainDir, "AndroidManifest.xml").readText())
            .map { it.groupValues[1] }
            .toSet()
        assertTrue(HostCatalogRegistry.PKG_FANQIE !in mainQueriedPackages)
        assertTrue(HostCatalogRegistry.PKG_COOLAPK !in mainQueriedPackages)
        assertTrue(HostCatalogRegistry.PKG_BILIBILI !in mainQueriedPackages)
        assertTrue(HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.none { it in mainQueriedPackages })

        val requiredQueryablePackages = buildSet {
            add(HostCatalogRegistry.PKG_CALENDAR)
            add(HostCatalogRegistry.PKG_XIAOAI)
            add(HostCatalogRegistry.PKG_DESKCLOCK)
            add(HostCatalogRegistry.PKG_SETTINGS)
            add(HostCatalogRegistry.PKG_SECURITY_CENTER)
            add(HostCatalogRegistry.PKG_XIAOMI_SCANNER)
            add(HostCatalogRegistry.PKG_CONTACTS)
            add(HostCatalogRegistry.PKG_INTENT_RESOLVER)
            add(HostCatalogRegistry.PKG_FANQIE)
            add(HostCatalogRegistry.PKG_COOLAPK)
            add(HostCatalogRegistry.PKG_BILIBILI)
            add(HostCatalogRegistry.PKG_PASSKEY_STANDALONE)
            add(HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE)
            add(HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE)
            add(HostCatalogRegistry.PKG_FANQIE_STANDALONE)
            add(HostCatalogRegistry.PKG_COOLAPK_PURIFIER_STANDALONE)
            add(HostCatalogRegistry.PKG_BILIBILI_INNOCENT_LAB_STANDALONE)
            add(HostCatalogRegistry.PKG_FUCKBILIADS_STANDALONE)
            add(HostCatalogRegistry.PKG_BILIROAMING_STANDALONE)
            addAll(HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES)
        }

        val missing = requiredQueryablePackages - queriedPackages
        assertTrue(
            "AndroidManifest.xml <queries> missing packages: $missing",
            missing.isEmpty()
        )
    }

    @Test
    fun publicStableScopeListContainsOnlyFirstPartySystemApps() {
        val publicScopeFile = File(resolveAppMainDir().parentFile, "publicStable/resources/META-INF/xposed/scope.list")
        assertTrue("publicStable scope.list must exist", publicScopeFile.isFile)
        val publicScopes = publicScopeFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val expected = HostCatalogRegistry.FIRST_PARTY_HOSTS.map { it.packageName }.toSet()
        assertEquals(
            "publicStable scope.list must match FIRST_PARTY_HOSTS (10 system apps only)",
            expected,
            publicScopes
        )
        assertTrue(HostCatalogRegistry.PKG_FANQIE !in publicScopes)
        assertTrue(HostCatalogRegistry.PKG_COOLAPK !in publicScopes)
        assertTrue(HostCatalogRegistry.PKG_BILIBILI !in publicScopes)
        assertTrue(HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES.none { it in publicScopes })
    }
}
