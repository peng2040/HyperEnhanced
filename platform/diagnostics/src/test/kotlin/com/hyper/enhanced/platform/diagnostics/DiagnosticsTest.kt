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
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {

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
}
