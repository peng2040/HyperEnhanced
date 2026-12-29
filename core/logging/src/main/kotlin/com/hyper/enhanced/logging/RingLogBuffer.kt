package com.hyper.enhanced.logging

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Thread-safe bounded ring buffer suitable for diagnostics and debug log viewers.
 */
class RingLogBuffer(
    val capacity: Int = DEFAULT_CAPACITY,
    private val redactOnStore: Boolean = true,
    private val maxMessageChars: Int = LogRedactor.DEFAULT_MAX_PAYLOAD_CHARS,
    private val maxThrowableChars: Int = LogRedactor.DEFAULT_MAX_THROWABLE_CHARS
) : LogSink {

    init {
        require(capacity > 0) { "RingLogBuffer capacity must be > 0, got $capacity" }
    }

    private val lock = Any()
    private val buffer = arrayOfNulls<LogEntry>(capacity)
    private var head = 0
    private var count = 0

    override fun emit(entry: LogEntry) {
        val stored = sanitizeEntry(entry)
        synchronized(lock) {
            appendLocked(stored)
        }
    }

    /**
     * Returns entries ordered from oldest to newest.
     */
    fun snapshot(): List<LogEntry> = synchronized(lock) {
        if (count == 0) return emptyList()
        val out = ArrayList<LogEntry>(count)
        for (i in 0 until count) {
            val entry = buffer[(head + i) % capacity]
            if (entry != null) out.add(entry)
        }
        out
    }

    fun size(): Int = synchronized(lock) { count }

    fun clear() {
        synchronized(lock) {
            buffer.fill(null)
            head = 0
            count = 0
        }
    }

    /**
     * Clears the buffer and atomically writes a redacted audit entry as the first record
     * so clearing logs can never be silently untraced.
     */
    fun clearAndRecordAudit(
        source: String = DebugActionSource.UI_SETTINGS.label,
        reason: String? = null,
        timestampMs: Long = runCatching { HyperLog.clockMs() }.getOrDefault(0L),
        tag: String = DebugActionAudit.TAG_DEBUG_ACTION
    ): LogEntry {
        synchronized(lock) {
            val clearedCount = count
            buffer.fill(null)
            head = 0
            count = 0
            val reasonPart = reason?.trim()?.takeIf { it.isNotEmpty() }?.let { " reason=${LogRedactor.redact(it)}" }.orEmpty()
            val rawMessage = "日志缓冲已清空 src=$source cleared=$clearedCount$reasonPart"
            val auditEntry = sanitizeEntry(
                LogEntry(
                    timestampMs = timestampMs,
                    level = LogLevel.INFO,
                    tag = tag,
                    message = rawMessage
                )
            )
            appendLocked(auditEntry)
            return auditEntry
        }
    }

    fun formatLines(): List<String> = snapshot().map { entry ->
        val ts = TIME_FMT.format(Instant.ofEpochMilli(entry.timestampMs))
        val suffix = entry.throwableSummary?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
        "$ts ${entry.level.shortTag}/${entry.tag}: ${entry.message}$suffix"
    }

    private fun sanitizeEntry(entry: LogEntry): LogEntry {
        return if (redactOnStore) {
            entry.copy(
                message = LogRedactor.redactPayload(entry.message, maxChars = maxMessageChars),
                throwableSummary = entry.throwableSummary?.let {
                    LogRedactor.redactPayload(it, maxChars = maxThrowableChars)
                }
            )
        } else {
            entry
        }
    }

    private fun appendLocked(entry: LogEntry) {
        val writeIndex = (head + count) % capacity
        if (count == capacity) {
            buffer[head] = entry
            head = (head + 1) % capacity
        } else {
            buffer[writeIndex] = entry
            count++
        }
    }

    companion object {
        const val DEFAULT_CAPACITY = 500
        private val TIME_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)
    }
}
