package com.hyper.enhanced

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.ui.shell.model.HyperRoute
import com.hyper.enhanced.ui.shell.model.buildRelatedSettings
import com.hyper.enhanced.ui.shell.model.navigateToPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

class PackageSectionAndRelatedSettingsTest {

    @Test
    fun passkeyGroupRelatedSettingsListOtherThreePackages() {
        val passkeyPackages = listOf(
            HostCatalogRegistry.PKG_SYSTEM,
            HostCatalogRegistry.PKG_SETTINGS,
            HostCatalogRegistry.PKG_SECURITY_CENTER,
            HostCatalogRegistry.PKG_XIAOMI_SCANNER
        )
        passkeyPackages.forEach { current ->
            val links = buildRelatedSettings(current, installedMusicPackages = emptySet())
            val expected = buildSet {
                addAll(passkeyPackages.filter { it != current })
                if (current == HostCatalogRegistry.PKG_SECURITY_CENTER) {
                    add(HostCatalogRegistry.PKG_CONTACTS)
                }
            }
            assertEquals(
                "For $current, expected related packages mismatch",
                expected,
                links.map { it.packageName }.toSet()
            )
            assertEquals(expected.size, links.size)
        }
    }

    @Test
    fun contactsLinksToSecurityCenter() {
        val links = buildRelatedSettings(HostCatalogRegistry.PKG_CONTACTS, installedMusicPackages = emptySet())
        assertEquals(listOf(HostCatalogRegistry.PKG_SECURITY_CENTER), links.map { it.packageName })
    }

    @Test
    fun scheduleGroupRelatedSettingsListOtherTwoPackages() {
        val schedulePackages = listOf(
            HostCatalogRegistry.PKG_CALENDAR,
            HostCatalogRegistry.PKG_XIAOAI,
            HostCatalogRegistry.PKG_DESKCLOCK
        )
        schedulePackages.forEach { current ->
            val links = buildRelatedSettings(current, installedMusicPackages = emptySet())
            val expected = schedulePackages.filter { it != current }.toSet()
            assertEquals(
                "For $current, expected the other 2 schedule packages",
                expected,
                links.map { it.packageName }.toSet()
            )
            assertEquals(2, links.size)
        }
    }

    @Test
    fun superLyricLinksSystemAndInstalledMusicAppsBidirectionally() {
        val installed = setOf("com.miui.player", "com.netease.cloudmusic")
        val systemLinks = buildRelatedSettings(HostCatalogRegistry.PKG_SYSTEM, installed)
        val systemTargetPkgs = systemLinks.map { it.packageName }
        assertEquals(systemTargetPkgs.size, systemTargetPkgs.distinct().size)
        assertTrue(HostCatalogRegistry.PKG_SETTINGS in systemTargetPkgs)
        assertTrue(HostCatalogRegistry.PKG_SECURITY_CENTER in systemTargetPkgs)
        assertTrue(HostCatalogRegistry.PKG_XIAOMI_SCANNER in systemTargetPkgs)
        assertTrue("com.miui.player" in systemTargetPkgs)
        assertTrue("com.netease.cloudmusic" in systemTargetPkgs)
        assertTrue(HostCatalogRegistry.PKG_SYSTEM !in systemTargetPkgs)

        val playerLinks = buildRelatedSettings("com.miui.player", installed)
        assertEquals(listOf(HostCatalogRegistry.PKG_SYSTEM), playerLinks.map { it.packageName })
    }

    @Test
    fun fanqieHasNoRelatedSettingsLinks() {
        val links = buildRelatedSettings(HostCatalogRegistry.PKG_FANQIE, setOf("com.miui.player"))
        assertTrue("Fanqie should have no cross-package related links", links.isEmpty())
    }

    @Test
    fun navigateToPackagePopsToExistingOrPushesNewAndNoOpsOnTop() {
        val main = HyperRoute.Main
        val sys = HyperRoute.HostApp(HostCatalogRegistry.PKG_SYSTEM)
        val settings = HyperRoute.HostApp(HostCatalogRegistry.PKG_SETTINGS)
        val scanner = HyperRoute.HostApp(HostCatalogRegistry.PKG_XIAOMI_SCANNER)

        val stack = navBackStackOf(main)
        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())

        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())

        stack.navigateToPackage(settings)
        stack.navigateToPackage(scanner)
        assertEquals(listOf(main, sys, settings, scanner), stack.toList())

        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())
    }
}
