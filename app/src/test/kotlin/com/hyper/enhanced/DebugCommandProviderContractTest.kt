package com.hyper.enhanced

import com.hyper.enhanced.debug.DebugCommandBackend
import com.hyper.enhanced.debug.DebugCommandDispatcher
import com.hyper.enhanced.debug.DebugCommandResponse
import com.hyper.enhanced.logging.LogEntry
import com.hyper.enhanced.logging.LogLevel
import com.hyper.enhanced.logging.RingLogBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies channel isolation of `DebugCommandProvider` manifests and the strict security/output
 * contract of [DebugCommandDispatcher].
 */
class DebugCommandProviderContractTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("."), File("app"))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Cannot locate app directory from ${File(".").absolutePath}")
    }

    @Test
    fun debugProviderManifest_isPresentOnlyInDebugAndPrivateStableWithDumpPermission() {
        val appDir = resolveAppDir()
        val mainManifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertFalse(
            "main AndroidManifest.xml must NEVER declare DebugCommandProvider (must stay absent from publicStable)",
            mainManifest.contains("DebugCommandProvider")
        )

        val publicManifest = File(appDir, "src/publicStable/AndroidManifest.xml")
        if (publicManifest.isFile) {
            assertFalse(
                "publicStable manifest must NOT declare DebugCommandProvider",
                publicManifest.readText().contains("DebugCommandProvider")
            )
        }

        for (overlay in listOf("src/debug/AndroidManifest.xml", "src/privateStable/AndroidManifest.xml")) {
            val file = File(appDir, overlay)
            assertTrue("$overlay must exist", file.isFile)
            val text = file.readText()
            assertTrue("$overlay must register DebugCommandProvider", text.contains("com.hyper.enhanced.debug.DebugCommandProvider"))
            assertTrue("$overlay must use authority com.hyper.enhanced.debug", text.contains("""android:authorities="com.hyper.enhanced.debug""""))
            assertTrue("$overlay must require android.permission.DUMP", text.contains("""android:permission="android.permission.DUMP""""))
            assertTrue("$overlay must set android:exported=true", text.contains("""android:exported="true""""))
        }
    }

    @Test
    fun dispatcher_deniesArbitraryShellAndProtectedHostRestartsAndLogsAudit() {
        val backend = FakeBackend()
        val dispatcher = DebugCommandDispatcher(backend, clockMs = { 1000L })

        for (rawCmd in listOf("exec", "shell", "sh", "su", "eval")) {
            val res = dispatcher.dispatch(rawCmd, arg = "id")
            assertFalse("Command $rawCmd must be denied", res.ok)
            assertEquals(DebugCommandResponse.CODE_DENIED, res.code)
        }

        for (protectedPkg in listOf("system", "android", "com.android.systemui", "com.hyper.enhanced", "com.hyper.enhanced.ui")) {
            val res = dispatcher.dispatch("host.restart", arg = protectedPkg, extras = mapOf("source" to "hectl"))
            assertFalse("Protected package $protectedPkg must be denied", res.ok)
            assertEquals(DebugCommandResponse.CODE_DENIED, res.code)
        }

        val logs = backend.ringLogBuffer.snapshot()
        assertTrue("All denied attempts must leave CLI audit records", logs.size >= 10)
        assertTrue(logs.all { it.tag == "CLI" && it.message.contains("DENIED:") })
    }

    @Test
    fun dispatcher_enforcesPublicChannelBlockAndLogcatTagWhitelist() {
        val publicBackend = FakeBackend(buildChannel = "public")
        val publicRes = DebugCommandDispatcher(publicBackend, clockMs = { 1000L }).dispatch("health")
        assertFalse(publicRes.ok)
        assertEquals(DebugCommandResponse.CODE_DENIED, publicRes.code)

        val debugBackend = FakeBackend(buildChannel = "debug")
        val dispatcher = DebugCommandDispatcher(debugBackend, clockMs = { 1000L })

        val badTag = dispatcher.dispatch("log_host", extras = mapOf("tags" to "XiaoAi,ArbitraryTag"))
        assertFalse(badTag.ok)
        assertEquals(DebugCommandResponse.CODE_DENIED, badTag.code)

        val goodTag = dispatcher.dispatch("log_host", extras = mapOf("tags" to "XiaoAi", "lines" to "20"))
        assertTrue(goodTag.ok)
        assertEquals(DebugCommandResponse.CODE_OK, goodTag.code)
        assertFalse("Host logcat must be redacted", goodTag.payload.contains("supersecretvalue"))
    }

    @Test
    fun dispatcher_supportsClearLogsWithAuditAndDiagBundleAndRedaction() {
        val backend = FakeBackend()
        backend.ringLogBuffer.emit(LogEntry(10L, LogLevel.INFO, "XiaoAi", "hello token=abc1234567890"))
        val dispatcher = DebugCommandDispatcher(backend, clockMs = { 2000L })

        val logsRes = dispatcher.dispatch("logs", extras = mapOf("tag" to "XiaoAi"))
        assertTrue(logsRes.ok)
        assertFalse("Token must be redacted in logs output", logsRes.payload.contains("abc1234567890"))

        val clearRes = dispatcher.dispatch("clear_logs", arg = "unit_test")
        assertTrue(clearRes.ok)
        val afterClear = backend.ringLogBuffer.snapshot()
        assertEquals("Buffer must retain exactly 1 audit entry after clear", 1, afterClear.size)
        assertTrue(afterClear.first().message.contains("日志缓冲已清空"))

        val mdRes = dispatcher.dispatch("diag_bundle", arg = "md")
        assertTrue(mdRes.ok)
        assertEquals(DebugCommandResponse.FORMAT_TEXT, mdRes.format)
        assertFalse(mdRes.payload.contains("secret_cookie_xyz"))

        val unknown = dispatcher.dispatch("nonexistent_cmd")
        assertFalse(unknown.ok)
        assertEquals(DebugCommandResponse.CODE_BAD_ARGS, unknown.code)

        // Verify dotted hectl protocol commands
        val auditRes = dispatcher.dispatch("audit.list", extras = mapOf("source" to "hectl", "denied_only" to "true", "limit" to "10"))
        assertTrue(auditRes.ok)
        val scenarioOk = dispatcher.dispatch("ui.scenario", arg = "ALL_ACTIVE", extras = mapOf("source" to "hectl"))
        assertTrue(scenarioOk.ok)
        val scenarioBad = dispatcher.dispatch("ui.scenario", arg = "UNKNOWN_PRESET")
        assertFalse(scenarioBad.ok)
        assertEquals(DebugCommandResponse.CODE_BAD_ARGS, scenarioBad.code)
        val importRes = dispatcher.dispatch("config.import", extras = mapOf("payload" to """{"globalEnabled":true}"""))
        assertTrue(importRes.ok)
    }

    private class FakeBackend(
        override val buildChannel: String = "debug"
    ) : DebugCommandBackend {
        override val ringLogBuffer: RingLogBuffer = RingLogBuffer(capacity = 500, redactOnStore = true)

        override fun healthJson(target: String?): String = """{"ok":true,"target":"${target ?: "all"}"}"""
        override fun configDumpJson(): String = """{"globalEnabled":true}"""
        override fun syncConfig(target: String?): Result<String> = Result.success("""{"ok":true}""")
        override fun auditJson(deniedOnly: Boolean, limit: Int): String =
            """{"count":0,"deniedOnly":$deniedOnly,"limit":$limit,"entries":[]}"""
        override fun readHostLogcat(tags: Set<String>, maxLines: Int, minLevel: String): Result<List<String>> =
            Result.success(listOf("I/XiaoAi: ok token=supersecretvalue"))
        override fun setLogPolicy(levelIndex: Int?, hostVerboseDurationKey: String?): Result<String> =
            Result.success("""{"ok":true}""")
        override fun listSwitchesJson(): String = """{"count":1,"switches":{"globalEnabled":true}}"""
        override fun getSwitch(key: String): Result<Boolean> =
            if (key == "globalEnabled") Result.success(true) else Result.failure(IllegalArgumentException("unknown"))
        override fun setSwitch(key: String, value: Boolean): Result<String> =
            Result.success("""{"ok":true,"key":"$key","value":$value}""")
        override fun listHostsJson(): String = """{"hosts":[]}"""
        override fun isForceStoppableHost(target: String): Boolean = target == "com.android.calendar"
        override fun restartHost(target: String): Result<String> = Result.success("""{"ok":true,"target":"$target"}""")
        override fun dexkitStatusJson(target: String?): String = """{"status":"ok"}"""
        override fun clearDexkit(target: String): Result<String> = Result.success("""{"ok":true}""")
        override fun circuitListJson(): String = """{"units":[]}"""
        override fun resetCircuit(unitId: String): Result<String> = Result.success("""{"ok":true,"unitId":"$unitId"}""")
        override fun zygiskStatusJson(): String = """{"state":"NOT_INSTALLED"}"""
        override fun exportDiagnosticsBundle(format: String): Result<String> =
            Result.success("# Report\ncookie=secret_cookie_xyz")
        override fun xiaoAiTraceJson(): String = """{"entries":[]}"""
        override fun reminderDryRunJson(dateIso: String?): Result<String> = Result.success("""{"ok":true}""")
    }
}
