package com.hyper.enhanced

import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.ui.HyperRoute
import com.hyper.enhanced.ui.buildRelatedSettings
import com.hyper.enhanced.ui.navigateToPackage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

class PackageSectionAndRelatedSettingsTest {

    @Test
    fun passkeyGroupRelatedSettingsListOtherThreePackages() {
        val passkeyPackages = listOf(
            HyperOsEnvironment.PKG_SYSTEM,
            HyperOsEnvironment.PKG_SETTINGS,
            HyperOsEnvironment.PKG_SECURITY_CENTER,
            HyperOsEnvironment.PKG_XIAOMI_SCANNER
        )
        passkeyPackages.forEach { current ->
            val links = buildRelatedSettings(current, installedMusicPackages = emptySet())
            val expected = buildSet {
                addAll(passkeyPackages.filter { it != current })
                if (current == HyperOsEnvironment.PKG_SECURITY_CENTER) {
                    add(HyperOsEnvironment.PKG_CONTACTS)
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
        val links = buildRelatedSettings(HyperOsEnvironment.PKG_CONTACTS, installedMusicPackages = emptySet())
        assertEquals(listOf(HyperOsEnvironment.PKG_SECURITY_CENTER), links.map { it.packageName })
    }

    @Test
    fun scheduleGroupRelatedSettingsListOtherTwoPackages() {
        val schedulePackages = listOf(
            HyperOsEnvironment.PKG_CALENDAR,
            HyperOsEnvironment.PKG_XIAOAI,
            HyperOsEnvironment.PKG_DESKCLOCK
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
        val systemLinks = buildRelatedSettings(HyperOsEnvironment.PKG_SYSTEM, installed)
        val systemTargetPkgs = systemLinks.map { it.packageName }
        assertEquals(systemTargetPkgs.size, systemTargetPkgs.distinct().size)
        assertTrue(HyperOsEnvironment.PKG_SETTINGS in systemTargetPkgs)
        assertTrue(HyperOsEnvironment.PKG_SECURITY_CENTER in systemTargetPkgs)
        assertTrue(HyperOsEnvironment.PKG_XIAOMI_SCANNER in systemTargetPkgs)
        assertTrue("com.miui.player" in systemTargetPkgs)
        assertTrue("com.netease.cloudmusic" in systemTargetPkgs)
        assertTrue(HyperOsEnvironment.PKG_SYSTEM !in systemTargetPkgs)

        val playerLinks = buildRelatedSettings("com.miui.player", installed)
        assertEquals(listOf(HyperOsEnvironment.PKG_SYSTEM), playerLinks.map { it.packageName })
    }

    @Test
    fun fanqieHasNoRelatedSettingsLinks() {
        val links = buildRelatedSettings(HyperOsEnvironment.PKG_FANQIE, setOf("com.miui.player"))
        assertTrue("Fanqie should have no cross-package related links", links.isEmpty())
    }

    @Test
    fun navigateToPackagePopsToExistingOrPushesNewAndNoOpsOnTop() {
        val main = HyperRoute.Main
        val sys = HyperRoute.HostApp(HyperOsEnvironment.PKG_SYSTEM)
        val settings = HyperRoute.HostApp(HyperOsEnvironment.PKG_SETTINGS)
        val scanner = HyperRoute.HostApp(HyperOsEnvironment.PKG_XIAOMI_SCANNER)

        val stack = navBackStackOf(main)
        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())

        // No-op when already on top
        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())

        // Push new sibling packages
        stack.navigateToPackage(settings)
        stack.navigateToPackage(scanner)
        assertEquals(listOf(main, sys, settings, scanner), stack.toList())

        // Jump back to existing package pops intermediate routes
        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())
    }
}
