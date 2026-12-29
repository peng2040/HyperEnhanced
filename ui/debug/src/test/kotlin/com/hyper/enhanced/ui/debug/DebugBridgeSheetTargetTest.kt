package com.hyper.enhanced.ui.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DebugBridgeSheetTargetTest {

    private fun resolveDebugSrcDir(): File {
        val candidates = listOf(
            File("src/main/kotlin"),
            File("ui/debug/src/main/kotlin")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate ui/debug sources from CWD: ${File(".").absolutePath}")
    }

    @Test
    fun exposesAllFiveBridgeSheetTargets() {
        assertEquals(
            setOf(
                DebugBridgeSheetTarget.ICS_IMPORT,
                DebugBridgeSheetTarget.CALENDAR_PRESETS,
                DebugBridgeSheetTarget.CALENDAR_EXPORT,
                DebugBridgeSheetTarget.XIAOAI_IMPORT,
                DebugBridgeSheetTarget.CLASS_ALARM_CONTROL
            ),
            DebugBridgeSheetTarget.entries.toSet()
        )
    }

    @Test
    fun uiDebugHasZeroForbiddenImportsOrRawSwitchPreferences() {
        val ktFiles = resolveDebugSrcDir().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(ktFiles.isNotEmpty())

        val forbidden = listOf(
            "com.topjohnwu.superuser",
            "io.github.libxposed",
            "org.luckypray.dexkit",
            "com.hchen.superlyricapi",
            "com.hyper.enhanced.BuildConfig",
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
