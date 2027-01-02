package com.hyper.enhanced

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.HyperSwitchPreferenceInsideMargin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SwitchAntiMistouchConsistencyTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "core").isDirectory) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(System.getProperty("user.dir") ?: ".").absoluteFile
    }

    @Test
    fun switchPreferenceInsideMarginInsetsRightEdge() {
        val start = HyperSwitchPreferenceInsideMargin.calculateLeftPadding(LayoutDirection.Ltr)
        val end = HyperSwitchPreferenceInsideMargin.calculateRightPadding(LayoutDirection.Ltr)
        assertEquals(16.dp, start)
        assertEquals(24.dp, end)
        assertTrue("Right margin should be at least 24.dp", end >= 24.dp)
    }

    @Test
    fun allUiFilesUseHyperSwitchPreferenceInsteadOfRawSwitchPreference() {
        val repoRoot = resolveRepoRoot()
        val uiSourceDirs = listOf(
            File(repoRoot, "core/design/src/main/kotlin"),
            File(repoRoot, "ui/shell/src/main/kotlin"),
            File(repoRoot, "ui/debug/src/main/kotlin"),
            File(repoRoot, "app/src/main/kotlin"),
            File(repoRoot, "app-ui/src/main/kotlin")
        )
        val ktFiles = uiSourceDirs
            .filter { it.isDirectory }
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
        assertTrue("Expected UI Kotlin files across design/ui/app modules", ktFiles.isNotEmpty())

        val bareSwitchCallRegex = Regex("""(?<!Hyper)SwitchPreference\s*\(""")
        val rawImport = "top.yukonga.miuix.kmp.preference.SwitchPreference"

        ktFiles.forEach { file ->
            val content = file.readText()
            assertTrue(
                "${file.name} must not import raw SwitchPreference",
                !content.contains(rawImport)
            )
            assertTrue(
                "${file.name} must use HyperSwitchPreference instead of raw SwitchPreference",
                !bareSwitchCallRegex.containsMatchIn(content)
            )
        }
    }

    @Test
    fun hyperSwitchPreferenceDisablesRowClick() {
        val cardFile = File(
            resolveRepoRoot(),
            "core/design/src/main/kotlin/com/hyper/enhanced/design/HyperSwitchPreference.kt"
        )
        assertTrue("HyperSwitchPreference.kt must exist in :core:design", cardFile.isFile)
        val content = cardFile.readText()
        val fnIndex = content.indexOf("fun HyperSwitchPreference(")
        assertTrue("HyperSwitchPreference must be declared in HyperSwitchPreference.kt", fnIndex >= 0)
        val fnBody = content.substring(fnIndex)
        assertTrue(
            "HyperSwitchPreference must explicitly pass onClick = null to BasicComponent",
            Regex("""onClick\s*=\s*null""").containsMatchIn(fnBody)
        )
    }
}
