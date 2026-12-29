package com.hyper.enhanced.logging

/**
 * Policy helper for host-side verbose logging auto-expiration (30 minutes / 2 hours).
 * Guarantees verbose logging always falls back safely once expired or disabled.
 */
object HostVerboseLogPolicy {
    const val DURATION_30_MIN_MS: Long = 30L * 60L * 1000L
    const val DURATION_2_HOURS_MS: Long = 2L * 60L * 60L * 1000L

    val ALLOWED_DURATIONS_MS: Set<Long> = setOf(DURATION_30_MIN_MS, DURATION_2_HOURS_MS)

    enum class DurationOption(val key: String, val durationMs: Long, val label: String) {
        THIRTY_MINUTES("30m", DURATION_30_MIN_MS, "30 分钟"),
        TWO_HOURS("2h", DURATION_2_HOURS_MS, "2 小时");

        companion object {
            fun fromKey(key: String?): DurationOption? {
                val normalized = key?.trim()?.lowercase() ?: return null
                return when (normalized) {
                    "30m", "30min", "1800s" -> THIRTY_MINUTES
                    "2h", "120m", "7200s" -> TWO_HOURS
                    else -> null
                }
            }

            fun fromDurationMs(durationMs: Long): DurationOption =
                if (durationMs >= DURATION_2_HOURS_MS) TWO_HOURS else THIRTY_MINUTES
        }
    }

    data class Evaluation(
        val requestedEnabled: Boolean,
        val active: Boolean,
        val expired: Boolean,
        val expiresAtMs: Long,
        val remainingMs: Long
    )

    fun computeExpiresAtMs(
        enabled: Boolean,
        duration: DurationOption,
        nowMs: Long = System.currentTimeMillis()
    ): Long = if (!enabled) 0L else nowMs + duration.durationMs

    fun computeExpiresAtMs(
        enabled: Boolean,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        if (!enabled) return 0L
        val safeDuration = durationMs.coerceIn(1_000L, DURATION_2_HOURS_MS)
        return nowMs + safeDuration
    }

    fun isActive(
        enabled: Boolean,
        expiresAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = enabled && expiresAtMs > nowMs

    fun evaluate(
        enabled: Boolean,
        expiresAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Evaluation {
        if (!enabled) {
            return Evaluation(
                requestedEnabled = false,
                active = false,
                expired = false,
                expiresAtMs = 0L,
                remainingMs = 0L
            )
        }
        val active = expiresAtMs > nowMs
        return Evaluation(
            requestedEnabled = true,
            active = active,
            expired = !active,
            expiresAtMs = expiresAtMs,
            remainingMs = if (active) (expiresAtMs - nowMs).coerceAtLeast(0L) else 0L
        )
    }

    fun effectiveLevel(
        hostVerboseEnabled: Boolean,
        expiresAtMs: Long,
        defaultLevel: LogLevel = LogLevel.INFO,
        nowMs: Long = System.currentTimeMillis()
    ): LogLevel = if (isActive(hostVerboseEnabled, expiresAtMs, nowMs)) LogLevel.DEBUG else defaultLevel

    fun formatRemaining(remainingMs: Long): String {
        if (remainingMs <= 0L) return "已过期"
        val totalSeconds = (remainingMs + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
