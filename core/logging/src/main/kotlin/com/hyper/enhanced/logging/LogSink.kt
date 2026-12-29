package com.hyper.enhanced.logging

/**
 * Immutable structured log event emitted through [HyperLog].
 */
data class LogEntry(
    val timestampMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val throwableSummary: String? = null
)

/**
 * Pluggable destination for log entries (Android Logcat, Xposed log, ring buffer, etc.).
 */
fun interface LogSink {
    fun emit(entry: LogEntry)
}
