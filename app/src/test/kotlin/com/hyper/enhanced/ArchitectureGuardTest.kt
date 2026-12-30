package com.hyper.enhanced

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Repository-wide static architecture & security boundary guard covering all L0-L4 modules.
 */
class ArchitectureGuardTest {

    private val allowedRootBypassFiles = setOf(
        // AntiDetectHooks only hooks host anti-detection logic; it does not invoke Root itself.
        "features/fanqie/src/main/kotlin/dev/operit/fanqiehook/hooks/AntiDetectHooks.kt"
    )

    private val forbiddenRootPatterns = listOf(
        "com.topjohnwu.superuser",
        "RootShell.",
        "import com.hyper.enhanced.root.RootShell",
        "Shell.cmd(",
        "Shell.getShell(",
        "ProcessBuilder(",
        "Runtime.getRuntime().exec"
    )

    private val forbiddenUiImports = listOf(
        "io.github.libxposed",
        "org.luckypray.dexkit",
        "com.topjohnwu.superuser",
        "com.hyper.enhanced.root.",
        "com.hyper.enhanced.platform.",
        "com.hyper.enhanced.hookkit.",
        "com.hyper.enhanced.calendar.",
        "com.hyper.enhanced.xiaoai.",
        "com.hyper.enhanced.reminder.",
        "com.hyper.enhanced.passkey.",
        "com.hyper.enhanced.fanqie.",
        "com.hyper.enhanced.coolapk.",
        "io.github.yylsping.coolapkpurifier.",
        "com.hyper.enhanced.bilibili.",
        "com.hyper.enhanced.superlyric.",
        "com.hyper.enhanced.systemtweaks.",
        "com.hyper.enhanced.systemuiicons.",
        "com.hyper.enhanced.intentresolver.",
        "dev.lackluster.mihelper.",
        "com.hchen.superlyricapi"
    )

    private val coreRootForbiddenBusinessTokens = listOf(
        "com.miui.voiceassist",
        "com.android.calendar",
        "com.android.deskclock",
        "com.dragon.read",
        "com.miui.home",
        "com.android.settings",
        "com.miui.securitycenter",
        "com.xiaomi.scanner",
        "com.android.contacts",
        "com.coolapk.market",
        "tv.danmaku.bili",
        "CourseData.xml",
        "content://com.android.deskclock/alarm"
    )

    private val featurePackagePrefixByDomain = mapOf(
        "calendar" to "com.hyper.enhanced.calendar",
        "xiaoai" to "com.hyper.enhanced.xiaoai",
        "reminder" to "com.hyper.enhanced.reminder",
        "passkey" to "com.hyper.enhanced.passkey",
        "fanqie" to "com.hyper.enhanced.fanqie",
        "coolapk" to "com.hyper.enhanced.coolapk",
        "bilibili" to "com.hyper.enhanced.bilibili",
        "superlyric" to "com.hyper.enhanced.superlyric",
        "system-tweaks" to "com.hyper.enhanced.systemtweaks",
        "systemui-icons" to "com.hyper.enhanced.systemuiicons",
        "intentresolver" to "com.hyper.enhanced.intentresolver"
    )

    @Test
    fun nonCoreRootModulesMustNotBypassRootGatewayOrDependOnLibsu() {
        val repoRoot = resolveRepoRoot()
        val scanRoots = listOf(
            "app",
            "app-ui",
            "core/contract",
            "core/logging",
            "core/ics",
            "core/design",
            "core/hook-java",
            "platform/root-api",
            "platform/hook-catalog",
            "platform/diagnostics",
            "data/api",
            "data/local",
            "data/template",
            "ui/shell",
            "ui/debug",
            "features",
            "entry-xposed"
        )

        val violations = mutableListOf<String>()

        for (relRoot in scanRoots) {
            val dir = File(repoRoot, relRoot)
            if (!dir.isDirectory) continue

            dir.walkTopDown()
                .filter { it.isFile && it.name == "build.gradle.kts" }
                .forEach { gradleFile ->
                    val rel = gradleFile.relativeTo(repoRoot).invariantSeparatorsPath
                    if (gradleFile.readText().contains("libsu")) {
                        violations += "$rel: 不允许在 :core:root 之外直接依赖 libsu"
                    }
                }

            dir.walkTopDown()
                .filter { file ->
                    if (!file.isFile) return@filter false
                    if (file.extension != "kt" && file.extension != "java") return@filter false
                    val rel = file.relativeTo(repoRoot).invariantSeparatorsPath
                    rel.contains("/src/main/") && rel !in allowedRootBypassFiles
                }
                .forEach { srcFile ->
                    val rel = srcFile.relativeTo(repoRoot).invariantSeparatorsPath
                    val content = srcFile.readText()
                    for (pattern in forbiddenRootPatterns) {
                        if (content.contains(pattern)) {
                            violations += "$rel: 发现越权 Root/进程调用 `$pattern`，请统一改走 RootGateway / :platform:root-api"
                        }
                    }
                }
        }

        assertTrue(
            "检测到绕过 RootGateway 的代码或依赖：\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun uiAndTemplateModulesMustStayStrictlyPure() {
        val repoRoot = resolveRepoRoot()
        val pureRoots = listOf("ui/shell", "ui/debug", "app-ui", "data/api", "data/template", "core/design")
        val violations = mutableListOf<String>()

        for (relRoot in pureRoots) {
            val dir = File(repoRoot, relRoot)
            if (!dir.isDirectory) continue
            dir.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .filter { it.relativeTo(repoRoot).invariantSeparatorsPath.contains("/src/main/") }
                .forEach { srcFile ->
                    val rel = srcFile.relativeTo(repoRoot).invariantSeparatorsPath
                    val lines = srcFile.readLines()
                    for (line in lines) {
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("import ")) continue
                        for (forbidden in forbiddenUiImports) {
                            if (trimmed.contains(forbidden)) {
                                violations += "$rel: 纯 UI/数据模块禁止导入 `$forbidden` ($trimmed)"
                            }
                        }
                    }
                }
        }

        assertTrue(
            "检测到 UI/数据模块非法导入：\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun businessDomainsMustHaveZeroCrossDomainImports() {
        val repoRoot = resolveRepoRoot()
        val featuresDir = File(repoRoot, "features")
        assertTrue("features/ directory must exist", featuresDir.isDirectory)

        val violations = mutableListOf<String>()
        for ((domain, ownPrefix) in featurePackagePrefixByDomain) {
            val domainDir = File(featuresDir, domain)
            if (!domainDir.isDirectory) continue
            val otherPrefixes = featurePackagePrefixByDomain.filterKeys { it != domain }.values

            domainDir.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .filter { it.relativeTo(repoRoot).invariantSeparatorsPath.contains("/src/main/") }
                .forEach { srcFile ->
                    val rel = srcFile.relativeTo(repoRoot).invariantSeparatorsPath
                    for (line in srcFile.readLines()) {
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("import ")) continue
                        for (other in otherPrefixes) {
                            if (trimmed.startsWith("import $other.")) {
                                violations += "$rel: 业务域 $domain 禁止跨业务域导入 $other ($trimmed)"
                            }
                        }
                        // Ensure no hook imports its own domain package across domain/hook boundary
                        if (rel.contains("/hook/src/main/") && trimmed.startsWith("import $ownPrefix.") &&
                            !trimmed.startsWith("import $ownPrefix.hook.")
                        ) {
                            violations += "$rel: Hook 模块禁止导入同域 Domain 类 ($trimmed)"
                        }
                    }
                }
        }

        assertTrue(
            "检测到跨业务域横向导入：\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun coreRootMustBeBusinessAgnosticAndSuperLyricMustEncapsulateSubmodules() {
        val repoRoot = resolveRepoRoot()
        val coreRootMain = File(repoRoot, "core/root/src/main")
        assertTrue("core/root/src/main must exist", coreRootMain.isDirectory)

        val violations = mutableListOf<String>()
        coreRootMain.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .forEach { srcFile ->
                val rel = srcFile.relativeTo(repoRoot).invariantSeparatorsPath
                val content = srcFile.readText()
                for (token in coreRootForbiddenBusinessTokens) {
                    if (content.contains(token)) {
                        violations += "$rel: :core:root 必须业务无关，禁止硬编码 `$token`"
                    }
                }
            }

        val superLyricGradle = File(repoRoot, "features/superlyric/build.gradle.kts")
        assertTrue("features/superlyric/build.gradle.kts must exist", superLyricGradle.isFile)
        val superLyricBuild = superLyricGradle.readText()
        if (Regex("""\bapi\s*\(\s*project\s*\(""").containsMatchIn(superLyricBuild)) {
            violations += "features/superlyric/build.gradle.kts: 禁止通过 api(project(...)) 泄漏内部子模块"
        }

        assertTrue(
            "检测到底座隔离违规：\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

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
}
