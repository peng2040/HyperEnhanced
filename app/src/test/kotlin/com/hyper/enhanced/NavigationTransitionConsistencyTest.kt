package com.hyper.enhanced

import com.hyper.enhanced.ui.shell.model.HyperRoute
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

class NavigationTransitionConsistencyTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "ui").isDirectory) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(System.getProperty("user.dir") ?: ".").absoluteFile
    }

    @Test
    fun hyperRouteSerializationRoundTrip() {
        val routes: List<HyperRoute> = listOf(
            HyperRoute.Main,
            HyperRoute.HostApp("com.android.settings"),
            HyperRoute.ThemeSettings,
            HyperRoute.XiaoAiMusicSources
        )
        val encoded = Json.encodeToString(routes)
        val decoded = Json.decodeFromString<List<HyperRoute>>(encoded)
        assertEquals(routes, decoded)
    }

    @Test
    fun navBackStackPushUniqueAndPopSafePreventDuplicatesAndEmptyStack() {
        val stack = navBackStackOf(HyperRoute.Main)
        val detail = HyperRoute.HostApp("com.miui.voiceassist")

        stack.pushUnique(detail)
        stack.pushUnique(detail)
        assertEquals(listOf(HyperRoute.Main, detail), stack.toList())

        stack.popSafe()
        assertEquals(listOf(HyperRoute.Main), stack.toList())

        stack.popSafe()
        assertEquals(listOf(HyperRoute.Main), stack.toList())
    }

    @Test
    fun hyperEnhancedRootUsesMiuixNavDisplayWithoutOuterSubRouteBackHandler() {
        val rootFile = File(
            resolveRepoRoot(),
            "ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/shell/HyperEnhancedRoot.kt"
        )
        assertTrue("HyperEnhancedRoot.kt must exist", rootFile.isFile)
        val content = rootFile.readText()

        assertTrue("Must use NavDisplay", content.contains("NavDisplay("))
        assertTrue("Must use NavTransitions.MiuixDefault", content.contains("NavTransitions.MiuixDefault"))
        assertTrue("Must use rememberNavSystemCornerRadius", content.contains("rememberNavSystemCornerRadius()"))
        assertFalse("Must not use legacy AnimatedContent route switching", content.contains("AnimatedContent("))
        assertFalse("Must not keep legacy subRouteStack BackHandler", content.contains("subRouteStack"))
    }
}
