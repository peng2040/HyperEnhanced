package com.hyper.enhanced.platform.diagnostics

import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.UnitHealthReport
import com.hyper.enhanced.platform.hookcatalog.PackageHookCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 单个 Hook 单元的非阻塞性能与熔断观测指标（向后兼容，字段缺失时为 null）。
 */
data class UnitPerformanceMetrics(
    val initCostMs: Long? = null,
    val slowCalls: Int? = null,
    val circuitBroken: Boolean? = null
)

/**
 * 按宿主包名聚合后的健康状态视图（主进程读取侧计算，消除宿主侧并发写单文件竞态）。
 */
data class AggregatedHostHealth(
    val packageName: String,
    val state: HookHealthState,
    val scopeRegistered: Boolean?,
    val scopeMissing: Boolean,
    val unitReports: List<UnitHealthReport>,
    val errorMessages: List<String>,
    val unitMetricsByKey: Map<String, UnitPerformanceMetrics> = emptyMap()
) {
    fun hasCircuitBrokenUnit(): Boolean = unitMetricsByKey.values.any { it.circuitBroken == true }
    fun totalSlowCalls(): Int = unitMetricsByKey.values.sumOf { it.slowCalls ?: 0 }
}

/**
 * 主进程健康聚合器。
 */
object HealthStatusAggregator {

    private const val PKG_SYSTEM = "system"
    private const val PKG_ANDROID = "android"

    const val DETAIL_RAW_ERROR = "rawError"
    const val DETAIL_INIT_COST_MS = "initCostMs"
    const val DETAIL_SLOW_CALLS = "slowCalls"
    const val DETAIL_CIRCUIT_BROKEN = "circuitBroken"

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun isScopeMatched(packageName: String, lsposedScopes: Set<String>): Boolean {
        if (packageName in lsposedScopes) return true
        if (packageName == PKG_SYSTEM || packageName == PKG_ANDROID) {
            return PKG_SYSTEM in lsposedScopes || PKG_ANDROID in lsposedScopes
        }
        return false
    }

    fun parseUnitReport(
        probe: HealthProbeSpec,
        packageName: String,
        rawJson: String?
    ): UnitHealthReport {
        val payload = rawJson?.trim()
        if (payload.isNullOrEmpty()) {
            return UnitHealthReport(
                unitId = probe.unitId,
                healthKey = probe.healthKey,
                packageName = packageName,
                state = HookHealthState.UNKNOWN
            )
        }

        val obj = runCatching {
            jsonParser.parseToJsonElement(payload) as? JsonObject
        }.getOrNull()

        if (obj == null) {
            return UnitHealthReport(
                unitId = probe.unitId,
                healthKey = probe.healthKey,
                packageName = packageName,
                state = HookHealthState.UNKNOWN,
                detail = mapOf("parse" to "unparseable")
            )
        }

        val reportedUnitId = (obj["unitId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: probe.unitId
        val timestampMs = (obj["ts"] as? JsonPrimitive)?.longOrNull
            ?: (obj["timestampMs"] as? JsonPrimitive)?.longOrNull
            ?: 0L
        val errorText = (obj["error"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

        val initCostMs = (obj[DETAIL_INIT_COST_MS] as? JsonPrimitive)?.longOrNull
        val slowCalls = (obj[DETAIL_SLOW_CALLS] as? JsonPrimitive)?.intOrNull
            ?: (obj[DETAIL_SLOW_CALLS] as? JsonPrimitive)?.longOrNull?.toInt()
        val circuitBroken = (obj[DETAIL_CIRCUIT_BROKEN] as? JsonPrimitive)?.booleanOrNull

        val state = resolveState(obj)
        val detail = buildMap {
            if (errorText != null) put(DETAIL_RAW_ERROR, errorText)
            if (initCostMs != null) put(DETAIL_INIT_COST_MS, initCostMs.toString())
            if (slowCalls != null) put(DETAIL_SLOW_CALLS, slowCalls.toString())
            if (circuitBroken != null) put(DETAIL_CIRCUIT_BROKEN, circuitBroken.toString())
        }

        return UnitHealthReport(
            unitId = reportedUnitId,
            healthKey = probe.healthKey,
            packageName = packageName,
            state = state,
            timestampMs = timestampMs,
            error = if (state == HookHealthState.FAILED || state == HookHealthState.PARTIAL) errorText else null,
            detail = detail
        )
    }

    private fun resolveState(obj: JsonObject): HookHealthState {
        val explicitState = (obj["state"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()
        when (explicitState) {
            "ok" -> return HookHealthState.OK
            "partial" -> return HookHealthState.PARTIAL
            "failed", "error" -> return HookHealthState.FAILED
            "unknown" -> return HookHealthState.UNKNOWN
        }

        val okFlag = (obj["ok"] as? JsonPrimitive)?.booleanOrNull
        val partialFlag = (obj["partial"] as? JsonPrimitive)?.booleanOrNull ?: false
        return when {
            okFlag == false -> HookHealthState.FAILED
            partialFlag -> HookHealthState.PARTIAL
            okFlag == true -> HookHealthState.OK
            else -> HookHealthState.UNKNOWN
        }
    }

    /**
     * 聚合规则：
     * - 任一单元 `FAILED` -> 宿主 `FAILED`
     * - 否则任一单元 `PARTIAL` -> 宿主 `PARTIAL`
     * - 否则任一单元 `OK` -> 宿主 `OK`
     * - 否则（宿主未启动或无状态文件）-> `UNKNOWN`（绝不误判为失败）
     */
    fun aggregateHost(
        packageName: String,
        probes: List<HealthProbeSpec>,
        rawHealthJsonByKey: Map<String, String>,
        lsposedScopes: Set<String>? = null
    ): AggregatedHostHealth {
        val reports = probes.map { probe ->
            parseUnitReport(probe, packageName, rawHealthJsonByKey[probe.healthKey])
        }

        val metricsByKey = LinkedHashMap<String, UnitPerformanceMetrics>(reports.size)
        for (report in reports) {
            val metrics = report.performanceMetrics()
            if (metrics.initCostMs != null || metrics.slowCalls != null || metrics.circuitBroken != null) {
                metricsByKey[report.healthKey] = metrics
            }
        }

        val aggregatedState = when {
            reports.any { it.state == HookHealthState.FAILED } -> HookHealthState.FAILED
            reports.any { it.state == HookHealthState.PARTIAL } -> HookHealthState.PARTIAL
            reports.any { it.state == HookHealthState.OK } -> HookHealthState.OK
            else -> HookHealthState.UNKNOWN
        }

        val scopeRegistered = lsposedScopes?.let { isScopeMatched(packageName, it) }
        val scopeMissing = scopeRegistered == false
        val errors = reports.mapNotNull { report ->
            if (report.state == HookHealthState.FAILED || report.state == HookHealthState.PARTIAL) {
                report.error?.let { err -> "[${report.unitId}] $err" }
            } else {
                null
            }
        }

        return AggregatedHostHealth(
            packageName = packageName,
            state = aggregatedState,
            scopeRegistered = scopeRegistered,
            scopeMissing = scopeMissing,
            unitReports = reports,
            errorMessages = errors,
            unitMetricsByKey = metricsByKey.toMap()
        )
    }

    fun aggregateAll(
        hostScopes: List<HostScopeSpec>,
        probesByPackage: Map<String, List<HealthProbeSpec>>,
        rawHealthJsonByKey: Map<String, String>,
        lsposedScopes: Set<String>? = null
    ): List<AggregatedHostHealth> {
        return hostScopes.map { scope ->
            aggregateHost(
                packageName = scope.packageName,
                probes = probesByPackage[scope.packageName].orEmpty(),
                rawHealthJsonByKey = rawHealthJsonByKey,
                lsposedScopes = lsposedScopes
            )
        }
    }

    fun aggregateFromCatalog(
        hostScopes: List<HostScopeSpec>,
        catalog: PackageHookCatalog,
        rawHealthJsonByKey: Map<String, String>,
        lsposedScopes: Set<String>? = null
    ): List<AggregatedHostHealth> {
        val probesByPackage = LinkedHashMap<String, MutableList<HealthProbeSpec>>()
        for ((pkg, spec) in catalog.allUnitStatusSpecs()) {
            val probe = HealthProbeSpec(
                healthKey = spec.healthKey,
                unitId = spec.unitId,
                ceStatusPath = spec.ceStatusPath ?: HookConfigKeys.hostCeStatusPath(pkg, spec.unitId),
                deStatusPath = spec.deStatusPath ?: if (spec.deviceProtected) {
                    HookConfigKeys.hostDeStatusPath(pkg, spec.unitId)
                } else {
                    null
                },
                optional = spec.optional
            )
            probesByPackage.getOrPut(pkg) { mutableListOf() }.add(probe)
        }
        return aggregateAll(hostScopes, probesByPackage, rawHealthJsonByKey, lsposedScopes)
    }
}

fun UnitHealthReport.initCostMs(): Long? = detail[HealthStatusAggregator.DETAIL_INIT_COST_MS]?.toLongOrNull()

fun UnitHealthReport.slowCalls(): Int? = detail[HealthStatusAggregator.DETAIL_SLOW_CALLS]?.toIntOrNull()

fun UnitHealthReport.isCircuitBroken(): Boolean? =
    detail[HealthStatusAggregator.DETAIL_CIRCUIT_BROKEN]?.toBooleanStrictOrNull()

fun UnitHealthReport.performanceMetrics(): UnitPerformanceMetrics = UnitPerformanceMetrics(
    initCostMs = initCostMs(),
    slowCalls = slowCalls(),
    circuitBroken = isCircuitBroken()
)
