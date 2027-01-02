package com.hyper.enhanced.ui.shell

import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.data.api.BilibiliPrefs
import com.hyper.enhanced.data.api.CoolApkPrefs
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.IntentResolverPrefs
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SystemUiIconsPrefs
import com.hyper.enhanced.ui.shell.model.DEVELOPER_LOG_TAGS
import com.hyper.enhanced.ui.shell.model.HealthCheckTarget
import com.hyper.enhanced.ui.shell.model.HookBadgeState
import com.hyper.enhanced.ui.shell.model.HyperRoute
import com.hyper.enhanced.ui.shell.model.SystemFeatureGroup
import com.hyper.enhanced.ui.shell.model.SystemFeatureIds
import com.hyper.enhanced.ui.shell.model.buildRelatedFeatureLinks
import com.hyper.enhanced.ui.shell.model.buildRelatedSettings
import com.hyper.enhanced.ui.shell.model.buildSystemFeatureEntries
import com.hyper.enhanced.ui.shell.model.computeEnabledFeatureCount
import com.hyper.enhanced.ui.shell.model.countBilibiliActiveFeatures
import com.hyper.enhanced.ui.shell.model.countCoolApkActiveFeatures
import com.hyper.enhanced.ui.shell.model.countSystemFeatureActive
import com.hyper.enhanced.ui.shell.model.diagnoseAppScopes
import com.hyper.enhanced.ui.shell.model.hostLogTagForFeature
import com.hyper.enhanced.ui.shell.model.hostLogTagForPackage
import com.hyper.enhanced.ui.shell.model.isAppEnvExactMatch
import com.hyper.enhanced.ui.shell.model.isDeveloperOptionsVisible
import com.hyper.enhanced.ui.shell.model.isPublicStableChannel
import com.hyper.enhanced.ui.shell.model.isScopeInstalled
import com.hyper.enhanced.ui.shell.model.navigateToPackage
import com.hyper.enhanced.ui.shell.model.popSafe
import com.hyper.enhanced.ui.shell.model.pushUnique
import com.hyper.enhanced.ui.shell.model.scopeDisplayName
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
            HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_UI_ICONS),
            HyperRoute.SystemFeature(SystemFeatureIds.INTENT_RESOLVER),
            HyperRoute.SchemeManager,
            HyperRoute.IntentFilterApps("share"),
            HyperRoute.IntentPinnedApps,
            HyperRoute.SystemUiIconDetail,
            HyperRoute.SystemUiIconPosition,
            HyperRoute.ThemeSettings,
            HyperRoute.XiaoAiMusicSources,
            HyperRoute.SystemlessBackend,
            HyperRoute.FingerprintCalibration,
            HyperRoute.HmaOssTemplateEditor("default"),
            HyperRoute.HmaOssScopeManager,
            HyperRoute.PifEditor,
            HyperRoute.DeveloperOptions(),
            HyperRoute.DeveloperOptions(initialTag = "SuperLyric", initialSection = 1)
        )
        val encoded = Json.encodeToString(routes)
        val decoded = Json.decodeFromString<List<HyperRoute>>(encoded)
        assertEquals(routes, decoded)
    }

    @Test
    fun developerOptionsVisibilityByBuildChannelAndUnlockState() {
        val debugInfo = AppBuildInfo(versionName = "1.1.0", versionCode = 1L, buildChannel = "debug")
        val privateInfo = AppBuildInfo(versionName = "1.1.0", versionCode = 1L, buildChannel = "private", isPrivateBuild = true)
        val previewInfo = AppBuildInfo(versionName = "1.1.0", versionCode = 1L, buildChannel = "preview")
        val publicInfo = AppBuildInfo(versionName = "1.1.0", versionCode = 1L, buildChannel = "release", isPrivateBuild = false)

        val lockedPrefs = ModulePreferences(developerOptionsUnlocked = false)
        val unlockedPrefs = ModulePreferences(developerOptionsUnlocked = true)

        assertFalse(isPublicStableChannel(debugInfo))
        assertFalse(isPublicStableChannel(privateInfo))
        assertFalse(isPublicStableChannel(previewInfo))
        assertTrue(isPublicStableChannel(publicInfo))

        assertTrue(isDeveloperOptionsVisible(debugInfo, lockedPrefs))
        assertTrue(isDeveloperOptionsVisible(privateInfo, lockedPrefs))
        assertTrue(isDeveloperOptionsVisible(previewInfo, lockedPrefs))
        assertFalse(isDeveloperOptionsVisible(publicInfo, lockedPrefs))
        assertTrue(isDeveloperOptionsVisible(publicInfo, unlockedPrefs))

        assertEquals(17, DEVELOPER_LOG_TAGS.size)
        assertEquals("SystemUI", hostLogTagForPackage(HostCatalogRegistry.PKG_SYSTEMUI))
        assertEquals("CoolApk", hostLogTagForPackage(HostCatalogRegistry.PKG_COOLAPK))
        assertEquals("Bilibili", hostLogTagForPackage(HostCatalogRegistry.PKG_BILIBILI))
        assertEquals("SuperLyric", hostLogTagForPackage("com.netease.cloudmusic"))
    }

    @Test
    fun systemUiCoolApkAndBilibiliDiagnosticsAndCountsWork() {
        val env = HostEnvironmentSnapshot(
            sdkInt = 37,
            hyperOsVersion = "HyperOS 4.0",
            lsposedActive = true,
            coolapkInstalled = true,
            coolapkVersion = "16.7.5 (2612081)",
            bilibiliInstalled = true,
            bilibiliVersion = "8.18.0 (8180300)",
            lsposedScopes = setOf(
                HostCatalogRegistry.PKG_SYSTEMUI,
                HostCatalogRegistry.PKG_COOLAPK,
                HostCatalogRegistry.PKG_BILIBILI
            ),
            scopeHookHealth = mapOf(
                HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH to true,
                HostCatalogRegistry.PKG_COOLAPK to true,
                HostCatalogRegistry.PKG_BILIBILI to true
            )
        )

        assertEquals("酷安", scopeDisplayName(HostCatalogRegistry.PKG_COOLAPK))
        assertEquals("哔哩哔哩", scopeDisplayName(HostCatalogRegistry.PKG_BILIBILI))
        assertTrue(isScopeInstalled(env, HostCatalogRegistry.PKG_COOLAPK))
        assertTrue(isScopeInstalled(env, HostCatalogRegistry.PKG_BILIBILI))
        assertTrue(isAppEnvExactMatch(HostCatalogRegistry.PKG_SYSTEMUI, env, "HyperOS 4 / Android 17"))
        assertTrue(isAppEnvExactMatch(HostCatalogRegistry.PKG_COOLAPK, env, "16.6.1 ~ 16.7.5"))
        assertTrue(isAppEnvExactMatch(HostCatalogRegistry.PKG_BILIBILI, env, "7.x ~ 8.x"))

        assertEquals(3, countCoolApkActiveFeatures(CoolApkPrefs()))
        assertEquals(4, countCoolApkActiveFeatures(CoolApkPrefs(coolapkHiddenBottomNavMask = 4)))
        assertEquals(4, countBilibiliActiveFeatures(BilibiliPrefs()))

        val basePrefs = ModulePreferences(
            globalEnabled = true,
            systemMasterEnabled = false,
            settingsMasterEnabled = false,
            miuiHomeMasterEnabled = false,
            calendarMasterEnabled = false,
            xiaoAiMasterEnabled = false,
            deskClockMasterEnabled = false,
            securityCenterMasterEnabled = false,
            scannerMasterEnabled = false,
            contactsMasterEnabled = false,
            fanqieMasterEnabled = false,
            systemUiIcons = SystemUiIconsPrefs(
                systemUiMasterEnabled = true,
                stackedMobileEnabled = true,
                customWifiEnabled = true
            ),
            coolapk = CoolApkPrefs(coolapkMasterEnabled = true),
            bilibili = BilibiliPrefs(bilibiliMasterEnabled = true)
        )
        // 2 (SystemUI stacked + customWifi) + 3 (CoolApk default) + 4 (Bilibili default) = 9
        assertEquals(9, computeEnabledFeatureCount(basePrefs, env))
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

    @Test
    fun systemFeatureCatalogCoversAllGroupsAndPlaceholderStaysDisabled() {
        val env = HostEnvironmentSnapshot(
            sdkInt = 37,
            hyperOsVersion = "HyperOS 4.0",
            lsposedActive = true,
            xiaoAiInstalled = true,
            calendarInstalled = true,
            deskClockInstalled = true,
            settingsVersion = "17",
            miuiHomeVersion = "8.01",
            securityCenterVersion = "11.0",
            scannerVersion = "14.0",
            contactsVersion = "17.0",
            lsposedScopes = setOf(
                "android",
                HostCatalogRegistry.PKG_SYSTEMUI,
                HostCatalogRegistry.PKG_MIUI_HOME,
                HostCatalogRegistry.PKG_SETTINGS,
                HostCatalogRegistry.PKG_SECURITY_CENTER,
                HostCatalogRegistry.PKG_XIAOMI_SCANNER,
                HostCatalogRegistry.PKG_CONTACTS,
                HostCatalogRegistry.PKG_CALENDAR,
                HostCatalogRegistry.PKG_XIAOAI,
                HostCatalogRegistry.PKG_DESKCLOCK
            )
        )
        val entries = buildSystemFeatureEntries(env, ModulePreferences())
        assertEquals(10, entries.size)
        assertEquals(
            setOf(
                SystemFeatureGroup.VISUAL_INTERACTION,
                SystemFeatureGroup.SYSTEM_SECURITY,
                SystemFeatureGroup.PRODUCTIVITY_EXT
            ),
            entries.map { it.group }.toSet()
        )

        val intentEntry = entries.first { it.featureId == SystemFeatureIds.INTENT_RESOLVER }
        assertFalse(intentEntry.isPlaceholder)
        assertEquals(HookBadgeState.DISABLED, intentEntry.badgeState)
        assertEquals("0/18", intentEntry.badgeText)
        assertEquals(
            1,
            countSystemFeatureActive(
                SystemFeatureIds.INTENT_RESOLVER,
                ModulePreferences(
                    intentResolver = IntentResolverPrefs(
                        intentResolverMasterEnabled = true,
                        stripTrackingParams = true
                    )
                ),
                env
            )
        )
        val uiOnlyTargets = com.hyper.enhanced.ui.shell.model.systemFeatureHealthTargets(
            SystemFeatureIds.INTENT_RESOLVER,
            ModulePreferences(
                intentResolver = IntentResolverPrefs(
                    intentResolverMasterEnabled = true,
                    uiHideMiShare = true
                )
            )
        )
        assertEquals(
            listOf(
                HealthCheckTarget(
                    HostCatalogRegistry.PKG_INTENT_RESOLVER,
                    HostCatalogRegistry.KEY_INTENT_RESOLVER_UI_HEALTH
                )
            ),
            uiOnlyTargets
        )
        assertEquals("IntentResolver", hostLogTagForFeature(SystemFeatureIds.INTENT_RESOLVER))

        assertEquals("SystemUI", hostLogTagForFeature(SystemFeatureIds.SYSTEM_UI_ICONS))
        assertEquals("Passkey", hostLogTagForFeature(SystemFeatureIds.PASSKEY))
        assertEquals("SuperLyric", hostLogTagForFeature(SystemFeatureIds.SUPER_LYRIC))

        val passkeyOffPrefs = ModulePreferences(
            passkeyMasterEnabled = false,
            systemMediaVolumeStepsEnabled = true,
            settingsShowGoogleEntry = true
        )
        assertEquals(0, countSystemFeatureActive(SystemFeatureIds.PASSKEY, passkeyOffPrefs, env))
        assertEquals(2, countSystemFeatureActive(SystemFeatureIds.SYSTEM_TWEAKS, passkeyOffPrefs, env))

        val musicLinks = buildRelatedFeatureLinks(
            featureId = SystemFeatureIds.SUPER_LYRIC,
            installedMusicPackages = setOf("com.miui.player", "com.netease.cloudmusic"),
            isFirstPartyOnly = false
        )
        assertEquals(2, musicLinks.size)
        assertTrue(
            buildRelatedFeatureLinks(
                featureId = SystemFeatureIds.SUPER_LYRIC,
                installedMusicPackages = setOf("com.miui.player"),
                isFirstPartyOnly = true
            ).isEmpty()
        )
    }
}
