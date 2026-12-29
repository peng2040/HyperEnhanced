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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 标准化诊断包输出格式。
 */
enum class DiagnosticsBundleFormat {
    JSON,
    MARKDOWN
}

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
    val lsposedScopes: Set<String>? = null,
    val appVersionName: String = "",
    val appVersionCode: Long = 0L,
    val buildChannel: String = "",
    val zygiskStatus: ZygiskBackendStatus = ZygiskBackendStatus(state = ZygiskBackendState.NOT_INSTALLED),
    val conflictModules: Map<String, String> = emptyMap()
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
    val recentLogs: List<LogEntry>,
    val redactedConfigSnapshot: String? = null,
    val hostLogcatLines: List<String> = emptyList()
)

/**
 * 诊断信息采集器：整合 [EnvironmentProber]、[HealthStatusAggregator]、[ZygiskStatusProbe]、
 * [RootGateway.recentAuditLogs] 与 [RingLogBuffer]，并提供全脱敏纯文本、JSON 与 Markdown 诊断包。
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
        lsposedScopes: Set<String>? = null,
        expectedZygiskApiVersion: Int? = null,
        appVersionName: String = "",
        appVersionCode: Long = 0L,
        buildChannel: String = "",
        conflictModules: Map<String, String> = emptyMap(),
        redactedConfigSnapshot: String? = null,
        hostLogcatLines: List<String> = emptyList()
    ): DiagnosticsSnapshot {
        val raw = EnvironmentProber.probe(
            context = context,
            callerId = callerId,
            hostScopes = hostScopes,
            extraPackageNames = extraPackageNames,
            lsposedActive = lsposedActive,
            lsposedScopes = lsposedScopes
        )
        val zygisk = ZygiskStatusProbe.parseFromHealthMap(
            rawHealthJsonByKey = raw.rawHealthJsonByKey,
            expectedApiVersion = expectedZygiskApiVersion
        )
        return buildSnapshot(
            environment = raw.toSummary(
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                buildChannel = buildChannel,
                zygiskStatus = zygisk,
                conflictModules = conflictModules
            ),
            rawHealthJsonByKey = raw.rawHealthJsonByKey,
            hostScopes = hostScopes,
            catalog = catalog,
            probesByPackage = probesByPackage,
            rootAudits = RootGateway.recentAuditLogs().map { it.toSummary() },
            zygiskStatus = zygisk,
            redactedConfigSnapshot = redactedConfigSnapshot,
            hostLogcatLines = hostLogcatLines
        )
    }

    fun buildSnapshot(
        environment: DiagnosticsEnvironmentSummary,
        rawHealthJsonByKey: Map<String, String>,
        hostScopes: List<HostScopeSpec>,
        catalog: PackageHookCatalog? = null,
        probesByPackage: Map<String, List<HealthProbeSpec>> = emptyMap(),
        rootAudits: List<DiagnosticsAuditSummary> = RootGateway.recentAuditLogs().map { it.toSummary() },
        zygiskStatus: ZygiskBackendStatus? = null,
        redactedConfigSnapshot: String? = null,
        hostLogcatLines: List<String> = emptyList()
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

        val resolvedZygisk = zygiskStatus
            ?: if (rawHealthJsonByKey.containsKey(ZygiskStatusProbe.HEALTH_KEY)) {
                ZygiskStatusProbe.parseFromHealthMap(
                    rawHealthJsonByKey = rawHealthJsonByKey,
                    expectedApiVersion = environment.zygiskStatus.expectedApiVersion
                )
            } else {
                environment.zygiskStatus
            }

        val safeConfig = redactedConfigSnapshot?.takeIf { it.isNotBlank() }?.let(LogRedactor::redact)
        val safeLogcat = hostLogcatLines.map { LogRedactor.redactPayload(it, maxChars = 1024) }

        return DiagnosticsSnapshot(
            collectedAtMs = clockMs(),
            environment = environment.copy(zygiskStatus = resolvedZygisk),
            hostHealth = hostHealth,
            recentRootAudits = rootAudits,
            recentLogs = logBuffer.snapshot(),
            redactedConfigSnapshot = safeConfig,
            hostLogcatLines = safeLogcat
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

    fun exportDiagnosticsBundle(
        snapshot: DiagnosticsSnapshot,
        format: DiagnosticsBundleFormat
    ): String = when (format) {
        DiagnosticsBundleFormat.JSON -> exportDiagnosticsBundleJson(snapshot)
        DiagnosticsBundleFormat.MARKDOWN -> exportDiagnosticsBundleMarkdown(snapshot)
    }

    /**
     * 导出标准化全脱敏 JSON 诊断包（环境头、脱敏配置快照、单元矩阵与耗时/熔断、
     * 宿主版本与冲突模块清单、100 条 Root 审计 + 500 条主进程日志 + 可选白名单宿主 logcat）。
     */
    fun exportDiagnosticsBundleJson(snapshot: DiagnosticsSnapshot): String {
        val env = snapshot.environment
        val zygisk = env.zygiskStatus
        val rootObj = buildJsonObject {
            put("schemaVersion", BUNDLE_SCHEMA_VERSION)
            put("collectedAtMs", snapshot.collectedAtMs)

            put(
                "environment",
                buildJsonObject {
                    put("androidVersion", LogRedactor.redact(env.androidVersion))
                    put("sdkInt", env.sdkInt)
                    put("hyperOsVersion", LogRedactor.redact(env.hyperOsVersion))
                    put("appVersionName", LogRedactor.redact(env.appVersionName))
                    put("appVersionCode", env.appVersionCode)
                    put("buildChannel", LogRedactor.redact(env.buildChannel))
                    put("kernelSuRootGranted", env.kernelSuRootGranted)
                    put("lsposedActive", env.lsposedActive)
                    put("rustRuntimeActive", env.rustRuntimeActive)
                    put("rustRuntimeVersion", LogRedactor.redact(env.rustRuntimeVersion))
                    put("hyosSpawnerPresent", env.hyosSpawnerPresent)
                    put(
                        "lsposedScopes",
                        env.lsposedScopes?.let { scopes ->
                            buildJsonArray {
                                scopes.sorted().forEach { add(JsonPrimitive(it)) }
                            }
                        } ?: JsonNull
                    )
                    put(
                        "zygisk",
                        buildJsonObject {
                            put("state", zygisk.state.name)
                            put("moduleVersion", LogRedactor.redact(zygisk.moduleVersion))
                            put("apiVersion", zygisk.apiVersion)
                            put("expectedApiVersion", zygisk.expectedApiVersion?.let(::JsonPrimitive) ?: JsonNull)
                            put("active", zygisk.active)
                            put(
                                "loadedTargets",
                                buildJsonArray {
                                    zygisk.loadedTargets.forEach { add(JsonPrimitive(LogRedactor.redact(it))) }
                                }
                            )
                            put("timestampMs", zygisk.timestampMs)
                            put("error", zygisk.error?.let { JsonPrimitive(LogRedactor.redact(it)) } ?: JsonNull)
                        }
                    )
                }
            )

            put("configSnapshot", parseRedactedConfigElement(snapshot.redactedConfigSnapshot))

            put(
                "installedPackageVersions",
                buildJsonObject {
                    env.installedPackageVersions.toSortedMap().forEach { (pkg, ver) ->
                        put(pkg, LogRedactor.redact(ver))
                    }
                }
            )

            put(
                "conflictModules",
                buildJsonObject {
                    env.conflictModules.toSortedMap().forEach { (pkg, ver) ->
                        put(pkg, LogRedactor.redact(ver))
                    }
                }
            )

            put(
                "hostHealth",
                buildJsonArray {
                    for (host in snapshot.hostHealth) {
                        add(
                            buildJsonObject {
                                put("packageName", host.packageName)
                                put("state", host.state.name)
                                put("scopeRegistered", host.scopeRegistered?.let(::JsonPrimitive) ?: JsonNull)
                                put("scopeMissing", host.scopeMissing)
                                put(
                                    "errors",
                                    buildJsonArray {
                                        host.errorMessages.forEach { add(JsonPrimitive(LogRedactor.redact(it))) }
                                    }
                                )
                                put(
                                    "units",
                                    buildJsonArray {
                                        for (unit in host.unitReports) {
                                            val metrics = unit.performanceMetrics()
                                            add(
                                                buildJsonObject {
                                                    put("unitId", unit.unitId)
                                                    put("healthKey", unit.healthKey)
                                                    put("state", unit.state.name)
                                                    put("timestampMs", unit.timestampMs)
                                                    put("initCostMs", metrics.initCostMs?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("slowCalls", metrics.slowCalls?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("circuitBroken", metrics.circuitBroken?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("error", unit.error?.let { JsonPrimitive(LogRedactor.redact(it)) } ?: JsonNull)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )

            put(
                "rootAudits",
                buildJsonArray {
                    for (audit in snapshot.recentRootAudits) {
                        add(
                            buildJsonObject {
                                put("timestampMs", audit.timestampMs)
                                put("callerId", LogRedactor.redact(audit.callerId))
                                put("actionName", LogRedactor.redact(audit.actionName))
                                put("level", audit.level)
                                put("allowed", audit.allowed)
                                put("success", audit.success)
                                put("exitCode", audit.exitCode)
                                put("durationMs", audit.durationMs)
                                put(
                                    "rejectReason",
                                    audit.rejectReason?.let { JsonPrimitive(LogRedactor.redact(it)) } ?: JsonNull
                                )
                            }
                        )
                    }
                }
            )

            put(
                "mainLogs",
                buildJsonArray {
                    for (entry in snapshot.recentLogs) {
                        add(
                            buildJsonObject {
                                put("timestampMs", entry.timestampMs)
                                put("level", entry.level.name)
                                put("tag", LogRedactor.redact(entry.tag))
                                put("message", LogRedactor.redact(entry.message))
                                put(
                                    "throwableSummary",
                                    entry.throwableSummary?.let { JsonPrimitive(LogRedactor.redact(it)) } ?: JsonNull
                                )
                            }
                        )
                    }
                }
            )

            put(
                "hostLogcat",
                buildJsonArray {
                    for (line in snapshot.hostLogcatLines) {
                        add(JsonPrimitive(LogRedactor.redactPayload(line, maxChars = 1024)))
                    }
                }
            )
        }
        return prettyJson.encodeToString(JsonObject.serializer(), rootObj)
    }

    /**
     * 导出标准化全脱敏 Markdown 诊断包。
     */
    fun exportDiagnosticsBundleMarkdown(snapshot: DiagnosticsSnapshot): String {
        val env = snapshot.environment
        val zygisk = env.zygiskStatus
        val raw = buildString {
            appendLine("# HyperEnhanced 诊断报告")
            appendLine()
            appendLine("- 采集时间戳：`${snapshot.collectedAtMs}`")
            appendLine("- Schema 版本：`$BUNDLE_SCHEMA_VERSION`")
            appendLine()

            appendLine("## 环境信息")
            appendLine("- 系统：Android `${env.androidVersion}` (SDK `${env.sdkInt}`) / `${env.hyperOsVersion}`")
            val appVer = buildString {
                append(env.appVersionName.ifBlank { "unknown" })
                if (env.appVersionCode > 0L) append(" (${env.appVersionCode})")
                if (env.buildChannel.isNotBlank()) append(" [${env.buildChannel}]")
            }
            appendLine("- 应用版本：`$appVer`")
            appendLine("- Root 授权：`${env.kernelSuRootGranted}`")
            appendLine("- LSPosed 激活：`${env.lsposedActive}`")
            appendLine("- Rust Runtime：`${env.rustRuntimeActive}` (`${env.rustRuntimeVersion.ifBlank { "-" }}`)")
            appendLine("- hyos_spawner 存在：`${env.hyosSpawnerPresent}`")
            appendLine()

            appendLine("## Zygisk 后端状态")
            appendLine("- 状态：`${zygisk.state.name}`")
            appendLine("- 版本：`${zygisk.moduleVersion.ifBlank { "-" }}` (API `${zygisk.apiVersion}`)")
            appendLine("- 激活：`${zygisk.active}`")
            if (zygisk.loadedTargets.isNotEmpty()) {
                appendLine("- 已加载目标：`${zygisk.loadedTargets.joinToString(", ")}`")
            }
            if (!zygisk.error.isNullOrBlank()) {
                appendLine("- 错误：`${zygisk.error}`")
            }
            appendLine()

            appendLine("## 脱敏配置快照")
            if (snapshot.redactedConfigSnapshot.isNullOrBlank()) {
                appendLine("_无配置快照_")
            } else {
                appendLine("```json")
                appendLine(snapshot.redactedConfigSnapshot)
                appendLine("```")
            }
            appendLine()

            appendLine("## 宿主与单元健康矩阵")
            appendLine("| 宿主包名 | 单元 | 状态 | 耗时(ms) | 慢调用 | 熔断 | 作用域 | 错误 |")
            appendLine("| --- | --- | --- | --- | --- | --- | --- | --- |")
            for (host in snapshot.hostHealth) {
                val scopeLabel = when (host.scopeRegistered) {
                    null -> "unknown"
                    true -> "ok"
                    false -> "MISSING"
                }
                if (host.unitReports.isEmpty()) {
                    val err = host.errorMessages.joinToString("; ").replace("|", "\\|").ifBlank { "-" }
                    appendLine("| `${host.packageName}` | - | `${host.state}` | - | - | - | `$scopeLabel` | $err |")
                } else {
                    for (unit in host.unitReports) {
                        val metrics = unit.performanceMetrics()
                        val cost = metrics.initCostMs?.toString() ?: "-"
                        val slow = metrics.slowCalls?.toString() ?: "-"
                        val broken = metrics.circuitBroken?.toString() ?: "-"
                        val err = (unit.error ?: "-").replace("|", "\\|").replace("\n", " ")
                        appendLine("| `${host.packageName}` | `${unit.unitId}` | `${unit.state}` | $cost | $slow | $broken | `$scopeLabel` | $err |")
                    }
                }
            }
            appendLine()

            appendLine("## 宿主版本与冲突模块")
            appendLine("### 已安装宿主版本 (${env.installedPackageVersions.size})")
            if (env.installedPackageVersions.isEmpty()) {
                appendLine("_无_")
            } else {
                env.installedPackageVersions.toSortedMap().forEach { (pkg, ver) ->
                    appendLine("- `$pkg`: `$ver`")
                }
            }
            appendLine()
            appendLine("### 冲突模块清单 (${env.conflictModules.size})")
            if (env.conflictModules.isEmpty()) {
                appendLine("_未检测到冲突模块_")
            } else {
                env.conflictModules.toSortedMap().forEach { (pkg, ver) ->
                    appendLine("- `$pkg`: `$ver`")
                }
            }
            appendLine()

            appendLine("## Root 审计记录 (${snapshot.recentRootAudits.size})")
            if (snapshot.recentRootAudits.isEmpty()) {
                appendLine("_无_")
            } else {
                appendLine("```text")
                for (audit in snapshot.recentRootAudits) {
                    val reasonPart = audit.rejectReason?.let { " reason=$it" }.orEmpty()
                    appendLine(
                        "ts=${audit.timestampMs} caller=${audit.callerId} action=${audit.actionName} " +
                            "level=${audit.level} allowed=${audit.allowed} ok=${audit.success} " +
                            "code=${audit.exitCode} dur=${audit.durationMs}ms$reasonPart"
                    )
                }
                appendLine("```")
            }
            appendLine()

            appendLine("## 主进程日志 (${snapshot.recentLogs.size})")
            if (snapshot.recentLogs.isEmpty()) {
                appendLine("_无_")
            } else {
                appendLine("```text")
                for (entry in snapshot.recentLogs) {
                    val suffix = entry.throwableSummary?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                    appendLine("${entry.timestampMs} ${entry.level.shortTag}/${entry.tag}: ${entry.message}$suffix")
                }
                appendLine("```")
            }

            if (snapshot.hostLogcatLines.isNotEmpty()) {
                appendLine()
                appendLine("## 白名单宿主 Logcat 片段 (${snapshot.hostLogcatLines.size})")
                appendLine("```text")
                for (line in snapshot.hostLogcatLines) {
                    appendLine(line)
                }
                appendLine("```")
            }
        }
        return LogRedactor.redact(raw)
    }

    private fun parseRedactedConfigElement(raw: String?): JsonElement {
        if (raw.isNullOrBlank()) return JsonNull
        val redacted = LogRedactor.redact(raw)
        val parsed = runCatching { lenJson.parseToJsonElement(redacted) }.getOrNull()
        return if (parsed != null) sanitizeJsonElement(parsed) else JsonPrimitive(redacted)
    }

    private fun sanitizeJsonElement(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (_, v) -> sanitizeJsonElement(v) })
        is JsonArray -> JsonArray(element.map(::sanitizeJsonElement))
        is JsonPrimitive -> if (element.isString) {
            JsonPrimitive(LogRedactor.redact(element.content))
        } else {
            element
        }
    }

    private fun RawEnvironmentProbeResult.toSummary(
        appVersionName: String = "",
        appVersionCode: Long = 0L,
        buildChannel: String = "",
        zygiskStatus: ZygiskBackendStatus = ZygiskBackendStatus(state = ZygiskBackendState.NOT_INSTALLED),
        conflictModules: Map<String, String> = emptyMap()
    ): DiagnosticsEnvironmentSummary {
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
            lsposedScopes = lsposedScopes,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            buildChannel = buildChannel,
            zygiskStatus = zygiskStatus,
            conflictModules = conflictModules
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

    companion object {
        const val BUNDLE_SCHEMA_VERSION = 1

        private val prettyJson = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        private val lenJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
}
