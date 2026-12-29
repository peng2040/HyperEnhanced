package com.hyper.enhanced.ui.shell

import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.ui.shell.model.HealthCheckTarget
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.HyperRoute
import com.hyper.enhanced.ui.shell.model.buildRelatedSettings
import com.hyper.enhanced.ui.shell.model.computeEnabledFeatureCount
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import com.hyper.enhanced.ui.shell.model.navigateToPackage
import com.hyper.enhanced.ui.shell.model.popSafe
import com.hyper.enhanced.ui.shell.model.pushUnique
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import java.io.File

class ShellArchitectureAndNavigationTest {

    private fun resolveShellSrcDir(): File {
        val candidates = listOf(
            File("src/main/kotlin"),
            File("ui/shell/src/main/kotlin")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate ui/shell sources from CWD: ${File(".").absolutePath}")
    }

    @Test
    fun hyperRouteSerializationRoundTrip() {
        val routes: List<HyperRoute> = listOf(
            HyperRoute.Main,
            HyperRoute.HostApp(HostCatalogRegistry.PKG_SETTINGS),
            HyperRoute.ThemeSettings,
            HyperRoute.XiaoAiMusicSources
        )
        val encoded = Json.encodeToString(routes)
        val decoded = Json.decodeFromString<List<HyperRoute>>(encoded)
        assertEquals(routes, decoded)
    }

    @Test
    fun navBackStackPushUniquePopSafeAndNavigateToPackage() {
        val main = HyperRoute.Main
        val sys = HyperRoute.HostApp(HostCatalogRegistry.PKG_SYSTEM)
        val settings = HyperRoute.HostApp(HostCatalogRegistry.PKG_SETTINGS)
        val scanner = HyperRoute.HostApp(HostCatalogRegistry.PKG_XIAOMI_SCANNER)

        val stack = navBackStackOf(main)
        stack.pushUnique(sys)
        stack.pushUnique(sys)
        assertEquals(listOf(main, sys), stack.toList())

        stack.popSafe()
        assertEquals(listOf(main), stack.toList())
        stack.popSafe()
        assertEquals(listOf(main), stack.toList())

        stack.navigateToPackage(sys)
        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())

        stack.navigateToPackage(settings)
        stack.navigateToPackage(scanner)
        assertEquals(listOf(main, sys, settings, scanner), stack.toList())

        stack.navigateToPackage(sys)
        assertEquals(listOf(main, sys), stack.toList())
    }

    @Test
    fun buildRelatedSettingsMatchesAllGroups() {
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
            assertEquals(expected, links.map { it.packageName }.toSet())
        }

        assertEquals(
            listOf(HostCatalogRegistry.PKG_SECURITY_CENTER),
            buildRelatedSettings(HostCatalogRegistry.PKG_CONTACTS, emptySet()).map { it.packageName }
        )

        val schedulePackages = listOf(
            HostCatalogRegistry.PKG_CALENDAR,
            HostCatalogRegistry.PKG_XIAOAI,
            HostCatalogRegistry.PKG_DESKCLOCK
        )
        schedulePackages.forEach { current ->
            val links = buildRelatedSettings(current, emptySet())
            assertEquals(schedulePackages.filter { it != current }.toSet(), links.map { it.packageName }.toSet())
        }

        val installedMusic = setOf("com.miui.player", "com.netease.cloudmusic")
        val systemTargets = buildRelatedSettings(HostCatalogRegistry.PKG_SYSTEM, installedMusic).map { it.packageName }
        assertTrue("com.miui.player" in systemTargets)
        assertTrue("com.netease.cloudmusic" in systemTargets)
        assertEquals(
            listOf(HostCatalogRegistry.PKG_SYSTEM),
            buildRelatedSettings("com.miui.player", installedMusic).map { it.packageName }
        )
        assertTrue(buildRelatedSettings(HostCatalogRegistry.PKG_FANQIE, installedMusic).isEmpty())
    }

    @Test
    fun diagnoseAppScopesDetectsMissingScopeAndPartialFailure() {
        val env = HostEnvironmentSnapshot(
            lsposedActive = true,
            calendarInstalled = true,
            xiaoAiInstalled = true,
            lsposedScopes = setOf("android", HostCatalogRegistry.PKG_CALENDAR),
            scopeHookHealth = mapOf(HostCatalogRegistry.PKG_CALENDAR to true),
            scopeHookPartial = mapOf(HostCatalogRegistry.PKG_SYSTEM to true)
        )
        val activeDiag = diagnoseAppScopes(env, 1, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_CALENDAR)))
        assertEquals(HookBadgeState.ACTIVE, activeDiag.badgeState)

        val partialDiag = diagnoseAppScopes(
            env,
            2,
            listOf(
                HealthCheckTarget(HostCatalogRegistry.PKG_SYSTEM),
                HealthCheckTarget(HostCatalogRegistry.PKG_CALENDAR)
            )
        )
        assertEquals(HookBadgeState.FAILED, partialDiag.badgeState)
        assertTrue(partialDiag.isPartial)
        val missingScopeDiag = diagnoseAppScopes(env, 1, listOf(HealthCheckTarget(HostCatalogRegistry.PKG_XIAOAI)))
        assertEquals(HookBadgeState.FAILED, missingScopeDiag.badgeState)
        assertTrue(missingScopeDiag.showObservedScopes)
        assertEquals(0, computeEnabledFeatureCount(ModulePreferences(globalEnabled = false), env))
    }

    @Test
    fun uiShellHasZeroForbiddenImportsOrRawSwitchPreferences() {
        val ktFiles = resolveShellSrcDir().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(ktFiles.isNotEmpty())

        val forbidden = listOf(
            "com.hchen.superlyricapi",
            "com.hyper.enhanced.BuildConfig",
            "com.hyper.enhanced.R",
            "com.hyper.enhanced.calendar.CalendarImporter",
            "com.hyper.enhanced.calendar.CalendarPresetsCatalog",
            "com.hyper.enhanced.ics.CourseScheduleModel",
            "com.hyper.enhanced.reminder.SmartAlarmSyncResult",
            "com.hyper.enhanced.fanqie.FanqieConstants",
            "com.hyper.enhanced.root.HyperOsEnvironment",
            "com.hyper.enhanced.superlyric.SuperLyricConstants",
            "com.hyper.enhanced.xiaoai.XiaoAiMusicSourceScanner",
            "android.content.pm.PackageManager",
            "top.yukonga.miuix.kmp.preference.SwitchPreference"
        )
        val bareSwitchRegex = Regex("""(?<!Hyper)SwitchPreference\s*\(""")

        ktFiles.forEach { file ->
            val content = file.readText()
            forbidden.forEach { token ->
                assertFalse("${file.name} must not reference $token", content.contains(token))
            }
            assertFalse("${file.name} must use HyperSwitchPreference", bareSwitchRegex.containsMatchIn(content))
        }
    }
}
