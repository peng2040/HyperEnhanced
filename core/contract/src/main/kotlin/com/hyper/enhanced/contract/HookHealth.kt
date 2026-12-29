package com.hyper.enhanced.contract

/**
 * Aggregated or per-unit Hook execution health state.
 */
enum class HookHealthState {
    OK,
    PARTIAL,
    FAILED,
    UNKNOWN
}

/**
 * Health report produced for a single Hook unit.
 */
data class UnitHealthReport(
    val unitId: String,
    val healthKey: String,
    val packageName: String,
    val state: HookHealthState,
    val timestampMs: Long = 0L,
    val error: String? = null,
    val detail: Map<String, String> = emptyMap()
)
