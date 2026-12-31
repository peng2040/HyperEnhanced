package com.hyper.enhanced.platform.diagnostics

import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.logging.LogEntry
import com.hyper.enhanced.logging.LogLevel
import com.hyper.enhanced.logging.RingLogBuffer
import com.hyper.enhanced.platform.hookcatalog.HostPackageProfile
import com.hyper.enhanced.platform.hookcatalog.PackageHookCatalog
import com.hyper.enhanced.platform.hookcatalog.UnitStatusSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class DiagnosticsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val hostAProbes = listOf(
        HealthProbeSpec("hosta:u1", "u1"),
        HealthProbeSpec("hosta:u2", "u2")
    )

    @Test
    fun okPlusPartialAggregatesToPartial() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.hosta",
            probes = hostAProbes,
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true,"partial":false,"ts":100}""",
                "hosta:u2" to """{"unitId":"u2","ok":true,"partial":true,"error":"sub hook skipped","ts":101}"""
            ),
            lsposedScopes = setOf("com.example.hosta")
        )
        assertEquals(HookHealthState.PARTIAL, result.state)
        assertEquals(true, result.scopeRegistered)
        assertFalse(result.scopeMissing)
        assertEquals(listOf("[u2] sub hook skipped"), result.errorMessages)
    }

    @Test
    fun okPlusFailedAggregatesToFailed() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.hosta",
            probes = hostAProbes,
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true,"ts":100}""",
                "hosta:u2" to """{"unitId":"u2","ok":false,"error":"method missing","ts":102}"""
            ),
            lsposedScopes = setOf("com.example.hosta")
        )
        assertEquals(HookHealthState.FAILED, result.state)
        assertEquals(listOf("[u2] method missing"), result.errorMessages)
    }

    @Test
    fun partialPlusFailedAggregatesToFailed() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.hosta",
            probes = hostAProbes,
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true,"partial":true,"error":"warn"}""",
                "hosta:u2" to """{"unitId":"u2","state":"failed","error":"fatal"}"""
            )
        )
        assertEquals(HookHealthState.FAILED, result.state)
        assertEquals(2, result.errorMessages.size)
    }

    @Test
    fun hostNotStartedRemainsUnknownNotFailed() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.neverstarted",
            probes = listOf(HealthProbeSpec("ns:u1", "u1")),
            rawHealthJsonByKey = emptyMap(),
            lsposedScopes = setOf("com.example.neverstarted")
        )
        assertEquals(HookHealthState.UNKNOWN, result.state)
        assertFalse(result.scopeMissing)
        assertTrue(result.errorMessages.isEmpty())
    }

    @Test
    fun malformedJsonDoesNotFalseAlarmAsFailed() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.hosta",
            probes = listOf(HealthProbeSpec("hosta:u1", "u1")),
            rawHealthJsonByKey = mapOf("hosta:u1" to "{not-valid-json")
        )
        assertEquals(HookHealthState.UNKNOWN, result.state)
    }

    @Test
    fun systemAndAndroidScopesAreInterchangeable() {
        assertTrue(HealthStatusAggregator.isScopeMatched("system", setOf("android")))
        assertTrue(HealthStatusAggregator.isScopeMatched("android", setOf("system")))
        assertTrue(HealthStatusAggregator.isScopeMatched("system", setOf("system")))
        assertFalse(HealthStatusAggregator.isScopeMatched("system", setOf("com.android.settings")))
        assertFalse(HealthStatusAggregator.isScopeMatched("com.example.a", setOf("com.example.b")))

        val systemHealth = HealthStatusAggregator.aggregateHost(
            packageName = "system",
            probes = emptyList(),
            rawHealthJsonByKey = emptyMap(),
            lsposedScopes = setOf("android")
        )
        assertEquals(true, systemHealth.scopeRegistered)
        assertFalse(systemHealth.scopeMissing)
    }

    @Test
    fun aggregateFromCatalogUsesUnitStatusSpecs() {
        val catalog = PackageHookCatalog.builder()
            .registerHostProfile(
                HostPackageProfile(
                    packageName = "com.example.hosta",
                    unitStatusSpecs = listOf(
                        UnitStatusSpec("u1", "hosta:u1"),
                        UnitStatusSpec("u2", "hosta:u2", deviceProtected = true)
                    )
                )
            )
            .build()
        val scopes = listOf(HostScopeSpec("com.example.hosta", "Host A"))
        val results = HealthStatusAggregator.aggregateFromCatalog(
            hostScopes = scopes,
            catalog = catalog,
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true}""",
                "hosta:u2" to """{"unitId":"u2","ok":true,"partial":true,"error":"fallback"}"""
            ),
            lsposedScopes = emptySet()
        )
        assertEquals(1, results.size)
        assertEquals(HookHealthState.PARTIAL, results.single().state)
        assertTrue(results.single().scopeMissing)
    }

    @Test
    fun exportRedactedReportMasksSecretsAndUserPaths() {
        val buffer = RingLogBuffer(capacity = 10, redactOnStore = false)
        buffer.emit(
            LogEntry(
                timestampMs = 1000L,
                level = LogLevel.INFO,
                tag = "AuthTest",
                message = "Authorization: Bearer superSecretToken12345"
            )
        )
        buffer.emit(
            LogEntry(
                timestampMs = 1001L,
                level = LogLevel.INFO,
                tag = "PathTest",
                message = "path=/data/user/0/com.example/files/a.json"
            )
        )
        val collector = DiagnosticsCollector(logBuffer = buffer, clockMs = { 2000L })
        val snapshot = collector.buildSnapshot(
            environment = DiagnosticsEnvironmentSummary(
                androidVersion = "16",
                sdkInt = 36,
                hyperOsVersion = "OS3.0",
                kernelSuRootGranted = true,
                lsposedActive = true,
                rustRuntimeActive = true,
                rustRuntimeVersion = "1.0",
                hyosSpawnerPresent = true,
                installedPackageVersions = mapOf("com.example.hosta" to "1.0 (1)"),
                lsposedScopes = setOf("android")
            ),
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":false,"error":"cookie=mySecretCookieValue"}"""
            ),
            hostScopes = listOf(
                HostScopeSpec("system", "System", isSystemServer = true),
                HostScopeSpec("com.example.hosta", "Host A")
            ),
            probesByPackage = mapOf(
                "com.example.hosta" to listOf(HealthProbeSpec("hosta:u1", "u1"))
            ),
            rootAudits = listOf(
                DiagnosticsAuditSummary(
                    timestampMs = 1500L,
                    callerId = "repo",
                    actionName = "WriteHostHookConfig",
                    level = "HOST_CONFIG_WRITE",
                    allowed = true,
                    success = true,
                    exitCode = 0,
                    durationMs = 12L
                )
            )
        )

        val report = collector.exportRedactedReport(snapshot)
        assertTrue(report.contains("HyperEnhanced Diagnostics Report"))
        assertTrue(report.contains("system: UNKNOWN (scope=ok)"))
        assertTrue(report.contains("com.example.hosta: FAILED (scope=MISSING)"))
        assertTrue(report.contains("<REDACTED>"))
        assertTrue(report.contains("/data/user/<uid>/"))
        assertFalse(report.contains("superSecretToken12345"))
        assertFalse(report.contains("mySecretCookieValue"))
    }

    @Test
    fun parsesOptionalPerformanceMetricsAndCircuitBreakerBackwardCompatibly() {
        val result = HealthStatusAggregator.aggregateHost(
            packageName = "com.example.hosta",
            probes = hostAProbes,
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true,"ts":100}""",
                "hosta:u2" to """{"unitId":"u2","ok":true,"partial":true,"initCostMs":42,"slowCalls":3,"circuitBroken":true,"error":"slow"}"""
            )
        )
        assertEquals(HookHealthState.PARTIAL, result.state)
        assertTrue(result.hasCircuitBrokenUnit())
        assertEquals(3, result.totalSlowCalls())

        val u1 = result.unitReports[0]
        assertNull(u1.initCostMs())
        assertNull(u1.slowCalls())
        assertNull(u1.isCircuitBroken())

        val u2 = result.unitReports[1]
        assertEquals(42L, u2.initCostMs())
        assertEquals(3, u2.slowCalls())
        assertEquals(true, u2.isCircuitBroken())
        assertEquals(42L, result.unitMetricsByKey["hosta:u2"]?.initCostMs)
    }

    @Test
    fun parsesZygiskStatusAcrossAllStatesAndReadsFile() {
        val missing = ZygiskStatusProbe.parse(null, expectedApiVersion = 4)
        assertEquals(ZygiskBackendState.NOT_INSTALLED, missing.state)

        val active = ZygiskStatusProbe.parse(
            """{"moduleVersion":"1.1.0","apiVersion":4,"active":true,"loadedTargets":["health_beacon"],"ts":12345,"error":null}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ACTIVE, active.state)
        assertEquals("1.1.0", active.moduleVersion)
        assertEquals(listOf("health_beacon"), active.loadedTargets)
        assertNull(active.error)

        val mismatch = ZygiskStatusProbe.parse(
            """{"moduleVersion":"1.0.0","apiVersion":3,"active":true,"loadedTargets":[],"ts":12345}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.VERSION_MISMATCH, mismatch.state)
        assertTrue(mismatch.error.orEmpty().contains("不匹配"))

        val err = ZygiskStatusProbe.parse(
            """{"moduleVersion":"1.1.0","apiVersion":4,"active":false,"error":"token=abc123 boom"}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ERROR, err.state)
        assertFalse(err.error.orEmpty().contains("abc123"))
        assertTrue(err.error.orEmpty().contains("<REDACTED>"))

        val malformed = ZygiskStatusProbe.parse("{broken")
        assertEquals(ZygiskBackendState.ERROR, malformed.state)

        val disabled = ZygiskStatusProbe.parse(
            """{"moduleVersion":"1.1.0","apiVersion":4,"active":false,"disabled":true,"ok":true,"state":"OK","loadedTargets":[],"ts":123,"error":""}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ERROR, disabled.state)
        assertTrue(disabled.error.orEmpty().contains("zygisk_disable"))

        val missingFile = ZygiskStatusProbe.readFromFile(tempFolder.root.resolve("no_such_zygisk.json"))
        assertEquals(ZygiskBackendState.NOT_INSTALLED, missingFile.state)

        val realFile = tempFolder.newFile("zygisk_status.json")
        realFile.writeText("""{"moduleVersion":"1.2.0","apiVersion":4,"active":true,"loadedTargets":["health_beacon"],"ts":999}""")
        val fromFile = ZygiskStatusProbe.readFromFile(realFile, expectedApiVersion = 4)
        assertEquals(ZygiskBackendState.ACTIVE, fromFile.state)
        assertEquals("1.2.0", fromFile.moduleVersion)
    }

    @Test
    fun exportsStandardizedRedactedJsonAndMarkdownBundles() {
        val buffer = RingLogBuffer(capacity = 10, redactOnStore = false)
        buffer.emit(LogEntry(1000L, LogLevel.INFO, "DebugAction", "src=cli_hectl access_key=myKey123"))
        val collector = DiagnosticsCollector(logBuffer = buffer, clockMs = { 5000L })

        val snapshot = collector.buildSnapshot(
            environment = DiagnosticsEnvironmentSummary(
                androidVersion = "17",
                sdkInt = 37,
                hyperOsVersion = "OS4.0",
                kernelSuRootGranted = true,
                lsposedActive = true,
                rustRuntimeActive = false,
                rustRuntimeVersion = "",
                hyosSpawnerPresent = false,
                installedPackageVersions = mapOf("com.example.hosta" to "2.0 (20)"),
                lsposedScopes = setOf("com.example.hosta"),
                appVersionName = "1.1.0-RC1",
                appVersionCode = 110L,
                buildChannel = "debug",
                conflictModules = mapOf("com.conflict.mod" to "1.0")
            ),
            rawHealthJsonByKey = mapOf(
                "hosta:u1" to """{"unitId":"u1","ok":true,"initCostMs":15,"slowCalls":1,"circuitBroken":false,"ts":200}""",
                ZygiskStatusProbe.HEALTH_KEY to """{"moduleVersion":"1.1.0","apiVersion":4,"active":true,"loadedTargets":["health_beacon"],"ts":201}"""
            ),
            hostScopes = listOf(HostScopeSpec("com.example.hosta", "Host A")),
            probesByPackage = mapOf("com.example.hosta" to listOf(HealthProbeSpec("hosta:u1", "u1"))),
            rootAudits = listOf(
                DiagnosticsAuditSummary(
                    timestampMs = 3000L,
                    callerId = "diag",
                    actionName = "ReadScopedLogcat",
                    level = "READ_ONLY",
                    allowed = false,
                    success = false,
                    exitCode = -403,
                    durationMs = 2L,
                    rejectReason = "non-whitelisted tag"
                )
            ),
            redactedConfigSnapshot = """{"globalEnabled":true,"access_key":"cfgSecret99","uid":"987654321"}""",
            hostLogcatLines = listOf("I/XiaoAi: https://a.edu.cn/kbcx.ics?token=icsSecret")
        )

        val jsonStr = collector.exportDiagnosticsBundle(snapshot, DiagnosticsBundleFormat.JSON)
        assertFalse(jsonStr.contains("myKey123"))
        assertFalse(jsonStr.contains("cfgSecret99"))
        assertFalse(jsonStr.contains("987654321"))
        assertFalse(jsonStr.contains("icsSecret"))

        val parsed = Json.parseToJsonElement(jsonStr).jsonObject
        assertEquals("1", parsed["schemaVersion"]!!.jsonPrimitive.content)
        val envObj = parsed["environment"]!!.jsonObject
        assertEquals("1.1.0-RC1", envObj["appVersionName"]!!.jsonPrimitive.content)
        assertEquals("ACTIVE", envObj["zygisk"]!!.jsonObject["state"]!!.jsonPrimitive.content)
        val unitObj = parsed["hostHealth"]!!.jsonArray[0].jsonObject["units"]!!.jsonArray[0].jsonObject
        assertEquals("15", unitObj["initCostMs"]!!.jsonPrimitive.content)
        assertEquals("1", unitObj["slowCalls"]!!.jsonPrimitive.content)
        assertEquals("false", unitObj["circuitBroken"]!!.jsonPrimitive.content)
        assertEquals("com.conflict.mod", parsed["conflictModules"]!!.jsonObject.keys.single())
        assertEquals(1, parsed["rootAudits"]!!.jsonArray.size)
        assertEquals(1, parsed["mainLogs"]!!.jsonArray.size)
        assertEquals(1, parsed["hostLogcat"]!!.jsonArray.size)

        val md = collector.exportDiagnosticsBundle(snapshot, DiagnosticsBundleFormat.MARKDOWN)
        assertTrue(md.contains("# HyperEnhanced 诊断报告"))
        assertTrue(md.contains("## Zygisk 后端状态"))
        assertTrue(md.contains("## 宿主与单元健康矩阵"))
        assertTrue(md.contains("com.conflict.mod"))
        assertTrue(md.contains("## 白名单宿主 Logcat 片段 (1)"))
        assertFalse(md.contains("myKey123"))
        assertFalse(md.contains("cfgSecret99"))
        assertFalse(md.contains("987654321"))
        assertFalse(md.contains("icsSecret"))
    }

    @Test
    fun zygiskProbeParsesDualRuntimesBackwardsCompatibly() {
        val status = ZygiskStatusProbe.parse(
            rawJson = """{"moduleId":"he_systemless_api","moduleVersion":"1.2.0-RC1","apiVersion":4,"active":true,"runtimes":["zygisk_v4","hyos_runtime"],"loadedTargets":["health_beacon","hyos_health_beacon"],"ts":202}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ACTIVE, status.state)
        assertEquals("he_systemless_api", status.moduleId)
        assertEquals(listOf("zygisk_v4", "hyos_runtime"), status.runtimes)
        assertEquals(listOf("health_beacon", "hyos_health_beacon"), status.loadedTargets)

        val prev = ZygiskStatusProbe.parse(
            rawJson = """{"moduleId":"he_zygisk","moduleVersion":"1.1.0-RC1","apiVersion":4,"active":true,"runtimes":["zygisk_v4","hyos_runtime"],"loadedTargets":["health_beacon","hyos_health_beacon"],"ts":201}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ACTIVE, prev.state)
        assertEquals("he_zygisk", prev.moduleId)

        val legacy = ZygiskStatusProbe.parse(
            rawJson = """{"moduleVersion":"1.1.0-RC1","apiVersion":4,"active":true,"loadedTargets":["health_beacon"],"ts":201}""",
            expectedApiVersion = 4
        )
        assertEquals(ZygiskBackendState.ACTIVE, legacy.state)
        assertTrue(legacy.runtimes.isEmpty())
    }
}
