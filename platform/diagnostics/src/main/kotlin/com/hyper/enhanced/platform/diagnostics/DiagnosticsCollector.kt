package com.hyper.enhanced.platform.diagnostics

import android.content.Context
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.logging.LogEntry
import com.hyper.enhanced.logging.LogRedactor
import com.hyper.enhanced.logging.RingLogBuffer
import com.hyper.enhanced.platform.hookcatalog.PackageHookCatalog
import com.hyper.enhanced.root.EnvironmentProber
import com.hyper.enhanced.root.RawEnvironmentProbeResult
import com.hyper.enhanced.root.RootAuditRecord
import com.hyper.enhanced.root.RootGateway

/**
 * 面向诊断页/导出的环境摘要（隔离 `:core:root` 内部类型）。
 */
data class DiagnosticsEnvironmentSummary(
    val androidVersion: String,
    val sdkInt: Int,
    val hyperOsVersion: String,
    val kernelSuRootGranted: Boolean,
    val lsposedActive: Boolean,
    val rustRuntimeActive: Boolean,
    val rustRuntimeVersion: String,
    val hyosSpawnerPresent: Boolean,
    val installedPackageVersions: Map<String, String> = emptyMap(),
    val lsposedScopes: Set<String>? = null
)

/**
 * 面向诊断页/导出的 Root 审计摘要。
 */
data class DiagnosticsAuditSummary(
    val timestampMs: Long,
    val callerId: String,
    val actionName: String,
    val level: String,
    val allowed: Boolean,
    val success: Boolean,
    val exitCode: Int,
    val durationMs: Long,
    val rejectReason: String? = null
)

data class DiagnosticsSnapshot(
    val collectedAtMs: Long,
    val environment: DiagnosticsEnvironmentSummary,
    val hostHealth: List<AggregatedHostHealth>,
    val recentRootAudits: List<DiagnosticsAuditSummary>,
    val recentLogs: List<LogEntry>
)

/**
 * 诊断信息采集器：整合 [EnvironmentProber]、[HealthStatusAggregator]、
 * [RootGateway.recentAuditLogs] 与 [RingLogBuffer]，并提供脱敏导出报告。
 */
class DiagnosticsCollector(
    private val logBuffer: RingLogBuffer,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    suspend fun collect(
        context: Context,
        callerId: String,
        hostScopes: List<HostScopeSpec>,
        catalog: PackageHookCatalog? = null,
        probesByPackage: Map<String, List<HealthProbeSpec>> = emptyMap(),
        extraPackageNames: Set<String> = emptySet(),
        lsposedActive: Boolean = false,
        lsposedScopes: Set<String>? = null
    ): DiagnosticsSnapshot {
        val raw = EnvironmentProber.probe(
            context = context,
            callerId = callerId,
            hostScopes = hostScopes,
            extraPackageNames = extraPackageNames,
            lsposedActive = lsposedActive,
            lsposedScopes = lsposedScopes
        )
        return buildSnapshot(
            environment = raw.toSummary(),
            rawHealthJsonByKey = raw.rawHealthJsonByKey,
            hostScopes = hostScopes,
            catalog = catalog,
            probesByPackage = probesByPackage,
            rootAudits = RootGateway.recentAuditLogs().map { it.toSummary() }
        )
    }

    fun buildSnapshot(
        environment: DiagnosticsEnvironmentSummary,
        rawHealthJsonByKey: Map<String, String>,
        hostScopes: List<HostScopeSpec>,
        catalog: PackageHookCatalog? = null,
        probesByPackage: Map<String, List<HealthProbeSpec>> = emptyMap(),
        rootAudits: List<DiagnosticsAuditSummary> = RootGateway.recentAuditLogs().map { it.toSummary() }
    ): DiagnosticsSnapshot {
        val hostHealth = if (catalog != null && probesByPackage.isEmpty()) {
            HealthStatusAggregator.aggregateFromCatalog(
                hostScopes = hostScopes,
                catalog = catalog,
                rawHealthJsonByKey = rawHealthJsonByKey,
                lsposedScopes = environment.lsposedScopes
            )
        } else {
            HealthStatusAggregator.aggregateAll(
                hostScopes = hostScopes,
                probesByPackage = probesByPackage,
                rawHealthJsonByKey = rawHealthJsonByKey,
                lsposedScopes = environment.lsposedScopes
            )
        }

        return DiagnosticsSnapshot(
            collectedAtMs = clockMs(),
            environment = environment,
            hostHealth = hostHealth,
            recentRootAudits = rootAudits,
            recentLogs = logBuffer.snapshot()
        )
    }

    fun exportRedactedReport(snapshot: DiagnosticsSnapshot): String {
        val raw = buildString {
            appendLine("=== HyperEnhanced Diagnostics Report ===")
            appendLine("collectedAtMs=${snapshot.collectedAtMs}")
            appendLine("[Environment]")
            val env = snapshot.environment
            appendLine("android=${env.androidVersion} (sdk=${env.sdkInt})")
            appendLine("hyperOs=${env.hyperOsVersion}")
            appendLine("rootGranted=${env.kernelSuRootGranted}")
            appendLine("lsposedActive=${env.lsposedActive}")
            appendLine("rustRuntime=${env.rustRuntimeActive} (${env.rustRuntimeVersion})")
            appendLine("hyosSpawnerPresent=${env.hyosSpawnerPresent}")
            appendLine("installedPackages=${env.installedPackageVersions.size}")
            env.installedPackageVersions.toSortedMap().forEach { (pkg, ver) ->
                appendLine("  pkg $pkg=$ver")
            }

            appendLine("[HostHealth]")
            for (host in snapshot.hostHealth) {
                val scopeInfo = when (host.scopeRegistered) {
                    null -> "scope=unknown"
                    true -> "scope=ok"
                    false -> "scope=MISSING"
                }
                appendLine("  ${host.packageName}: ${host.state} ($scopeInfo)")
                for (err in host.errorMessages) {
                    appendLine("    error: $err")
                }
            }

            appendLine("[RootAudits (${snapshot.recentRootAudits.size})]")
            for (audit in snapshot.recentRootAudits) {
                val reasonPart = audit.rejectReason?.let { " reason=$it" }.orEmpty()
                appendLine(
                    "  ts=${audit.timestampMs} caller=${audit.callerId} action=${audit.actionName} " +
                        "level=${audit.level} allowed=${audit.allowed} ok=${audit.success} " +
                        "code=${audit.exitCode} dur=${audit.durationMs}ms$reasonPart"
                )
            }

            appendLine("[Logs (${snapshot.recentLogs.size})]")
            for (entry in snapshot.recentLogs) {
                val suffix = entry.throwableSummary?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                appendLine("  ${entry.timestampMs} ${entry.level.shortTag}/${entry.tag}: ${entry.message}$suffix")
            }
        }
        return LogRedactor.redact(raw)
    }

    private fun RawEnvironmentProbeResult.toSummary(): DiagnosticsEnvironmentSummary {
        return DiagnosticsEnvironmentSummary(
            androidVersion = androidVersion,
            sdkInt = sdkInt,
            hyperOsVersion = hyperOsVersion,
            kernelSuRootGranted = kernelSuRootGranted,
            lsposedActive = lsposedActive,
            rustRuntimeActive = rustRuntimeActive,
            rustRuntimeVersion = rustRuntimeVersion,
            hyosSpawnerPresent = hyosSpawnerPresent,
            installedPackageVersions = installedPackageVersions,
            lsposedScopes = lsposedScopes
        )
    }

    private fun RootAuditRecord.toSummary(): DiagnosticsAuditSummary {
        return DiagnosticsAuditSummary(
            timestampMs = timestampMs,
            callerId = callerId,
            actionName = actionName,
            level = level.name,
            allowed = allowed,
            success = success,
            exitCode = exitCode,
            durationMs = durationMs,
            rejectReason = rejectReason
        )
    }
}
