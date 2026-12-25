package com.hyper.enhanced

import com.hyper.enhanced.ui.HyperRoute
import com.hyper.enhanced.ui.popSafe
import com.hyper.enhanced.ui.pushUnique
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import java.io.File

class NavigationTransitionConsistencyTest {

    private fun resolveUiDir(): File {
        val candidates = listOf(
            File("src/main/kotlin/com/hyper/enhanced/ui"),
            File("app/src/main/kotlin/com/hyper/enhanced/ui")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate ui directory from CWD: ${File(".").absolutePath}")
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
        val rootFile = File(resolveUiDir(), "HyperEnhancedRoot.kt")
        assertTrue("HyperEnhancedRoot.kt must exist", rootFile.isFile)
        val content = rootFile.readText()

        assertTrue("Must use NavDisplay", content.contains("NavDisplay("))
        assertTrue("Must use NavTransitions.MiuixDefault", content.contains("NavTransitions.MiuixDefault"))
        assertTrue("Must use rememberNavSystemCornerRadius", content.contains("rememberNavSystemCornerRadius()"))
        assertFalse("Must not use legacy AnimatedContent route switching", content.contains("AnimatedContent("))
        assertFalse("Must not keep legacy subRouteStack BackHandler", content.contains("subRouteStack"))
    }
}
