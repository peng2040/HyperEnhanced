package com.hyper.enhanced

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.ui.HyperSwitchPreferenceInsideMargin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SwitchAntiMistouchConsistencyTest {

    private fun resolveUiDir(): File {
        val candidates = listOf(
            File("src/main/kotlin/com/hyper/enhanced/ui"),
            File("app/src/main/kotlin/com/hyper/enhanced/ui")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate ui directory from CWD: ${File(".").absolutePath}")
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
        val uiDir = resolveUiDir()
        val ktFiles = uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected UI Kotlin files in ${uiDir.absolutePath}", ktFiles.isNotEmpty())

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
        val cardFile = File(resolveUiDir(), "HyperCeilerCard.kt")
        assertTrue("HyperCeilerCard.kt must exist", cardFile.isFile)
        val content = cardFile.readText()
        val fnIndex = content.indexOf("fun HyperSwitchPreference(")
        assertTrue("HyperSwitchPreference must be declared in HyperCeilerCard.kt", fnIndex >= 0)
        val fnBody = content.substring(fnIndex)
        assertTrue(
            "HyperSwitchPreference must explicitly pass onClick = null to BasicComponent",
            Regex("""onClick\s*=\s*null""").containsMatchIn(fnBody)
        )
    }
}
