package com.hyper.enhanced

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RootBoundaryGuardTest {

    private val allowedBypassFiles = setOf(
        // AntiDetectHooks 仅拦截宿主自身反检测，不主动调用 Root
        "feature-fanqie/src/main/kotlin/dev/operit/fanqiehook/hooks/AntiDetectHooks.kt"
    )

    private val forbiddenPatterns = listOf(
        "com.topjohnwu.superuser",
        "RootShell.",
        "import com.hyper.enhanced.root.RootShell",
        "import com.hyper.enhanced.root.RootCaller.*",
        "Shell.cmd(",
        "Shell.getShell(",
        "ProcessBuilder(",
        "Runtime.getRuntime().exec"
    )

    private val allowedCallersByModule = mapOf(
        "app" to setOf("APP_INIT", "APP_REPOSITORY"),
        "feature-calendar" to setOf("FEATURE_CALENDAR"),
        "feature-xiaoai" to setOf("FEATURE_XIAOAI"),
        "feature-reminder" to setOf("FEATURE_REMINDER")
    )

    private val rootCallerRegex = Regex("""\bRootCaller\.([A-Z0-9_]+)\b""")

    @Test
    fun nonCoreRootModulesMustRouteAllRootAccessThroughRootRouter() {
        val repoRoot = resolveRepoRoot()
        val moduleDirs = listOf(
            "app",
            "core-hook",
            "core-ics",
            "feature-calendar",
            "feature-fanqie",
            "feature-passkey",
            "feature-reminder",
            "feature-superlyric",
            "feature-xiaoai"
        )

        val violations = mutableListOf<String>()

        for (module in moduleDirs) {
            val moduleDir = File(repoRoot, module)
            if (!moduleDir.isDirectory) continue

            // Check build.gradle.kts does not depend on libsu directly
            moduleDir.walkTopDown()
                .filter { it.isFile && it.name == "build.gradle.kts" }
                .forEach { gradleFile ->
                    val rel = gradleFile.relativeTo(repoRoot).invariantSeparatorsPath
                    val text = gradleFile.readText()
                    if (text.contains("libsu")) {
                        violations += "$rel: 不允许在 :core-root 之外直接依赖 libsu"
                    }
                }

            // Check main Kotlin/Java sources do not reference RootShell or libsu Shell directly
            moduleDir.walkTopDown()
                .filter { file ->
                    if (!file.isFile) return@filter false
                    val ext = file.extension
                    if (ext != "kt" && ext != "java") return@filter false
                    val rel = file.relativeTo(repoRoot).invariantSeparatorsPath
                    rel.contains("/src/main/") && rel !in allowedBypassFiles
                }
                .forEach { srcFile ->
                    val rel = srcFile.relativeTo(repoRoot).invariantSeparatorsPath
                    val content = srcFile.readText()
                    for (pattern in forbiddenPatterns) {
                        if (content.contains(pattern)) {
                            violations += "$rel: 发现越权 Root 引用 `$pattern`，请统一改走 RootRouter.dispatch"
                        }
                    }
                    val allowedCallers = allowedCallersByModule[module].orEmpty()
                    for (match in rootCallerRegex.findAll(content)) {
                        val callerName = match.groupValues[1]
                        if (callerName !in allowedCallers) {
                            violations += "$rel: 模块 $module 不允许使用 RootCaller.$callerName"
                        }
                    }
                }
        }

        assertTrue(
            "检测到绕过 RootRouter 的代码或依赖：\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "core-root").isDirectory) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(System.getProperty("user.dir") ?: ".").absoluteFile
    }
}
