package com.hyper.enhanced.logging

/**
 * Structured audit helper for debug and CLI actions.
 * Uses unified tags (`DebugAction` / `CLI`) and enforces [LogRedactor] on all fields.
 */
enum class DebugActionSource(val label: String, val defaultTag: String) {
    UI_SETTINGS("ui_settings", DebugActionAudit.TAG_DEBUG_ACTION),
    DEBUG_DRAWER("debug_drawer", DebugActionAudit.TAG_DEBUG_ACTION),
    CLI_HECTL("cli_hectl", DebugActionAudit.TAG_CLI),
    ONLINE_IPC("online_ipc", DebugActionAudit.TAG_CLI),
    SYSTEM("system", DebugActionAudit.TAG_DEBUG_ACTION)
}

data class DebugActionRecord(
    val source: DebugActionSource,
    val action: String,
    val target: String,
    val paramsSummary: String = "",
    val result: String = "OK",
    val exitCode: Int = 0,
    val durationMs: Long = 0L,
    val tag: String = source.defaultTag,
    val level: LogLevel = defaultLevelForExitCode(exitCode)
) {
    fun toLogMessage(): String {
        val safeAction = LogRedactor.redactPayload(action.trim(), maxChars = 96)
        val safeTarget = LogRedactor.redactPayload(target.trim().ifEmpty { "-" }, maxChars = 160)
        val safeParams = LogRedactor.redactPayload(paramsSummary.trim(), maxChars = 320)
        val safeResult = LogRedactor.redactPayload(result.trim().ifEmpty { "-" }, maxChars = 160)
        return buildString {
            append("src=").append(source.label)
            append(" action=").append(safeAction)
            append(" target=").append(safeTarget)
            if (safeParams.isNotEmpty()) {
                append(" params=").append(safeParams)
            }
            append(" result=").append(safeResult)
            append(" code=").append(exitCode)
            append(" dur=").append(durationMs.coerceAtLeast(0L)).append("ms")
        }
    }

    companion object {
        fun defaultLevelForExitCode(exitCode: Int): LogLevel = when (exitCode) {
            0 -> LogLevel.INFO
            3, -403 -> LogLevel.WARN
            else -> LogLevel.ERROR
        }
    }
}

object DebugActionAudit {
    const val TAG_DEBUG_ACTION = "DebugAction"
    const val TAG_CLI = "CLI"

    fun record(
        record: DebugActionRecord,
        buffer: RingLogBuffer? = null
    ): String {
        val formatted = record.toLogMessage()
        if (buffer != null) {
            buffer.emit(
                LogEntry(
                    timestampMs = runCatching { HyperLog.clockMs() }.getOrDefault(0L),
                    level = record.level,
                    tag = record.tag,
                    message = formatted
                )
            )
        } else {
            HyperLog.audit(record.level, record.tag, formatted)
        }
        return formatted
    }

    fun logAction(
        source: DebugActionSource,
        action: String,
        target: String,
        paramsSummary: String = "",
        result: String = "OK",
        exitCode: Int = 0,
        durationMs: Long = 0L,
        tag: String = source.defaultTag,
        buffer: RingLogBuffer? = null
    ): String = record(
        DebugActionRecord(
            source = source,
            action = action,
            target = target,
            paramsSummary = paramsSummary,
            result = result,
            exitCode = exitCode,
            durationMs = durationMs,
            tag = tag
        ),
        buffer = buffer
    )

    fun logDenied(
        source: DebugActionSource,
        action: String,
        target: String,
        reason: String,
        paramsSummary: String = "",
        exitCode: Int = 3,
        durationMs: Long = 0L,
        tag: String = source.defaultTag,
        buffer: RingLogBuffer? = null
    ): String = record(
        DebugActionRecord(
            source = source,
            action = action,
            target = target,
            paramsSummary = paramsSummary,
            result = "DENIED:$reason",
            exitCode = exitCode,
            durationMs = durationMs,
            tag = tag,
            level = LogLevel.WARN
        ),
        buffer = buffer
    )

    fun formatParams(params: Map<String, Any?>): String {
        if (params.isEmpty()) return ""
        val raw = params.entries.joinToString(prefix = "{", postfix = "}", separator = ", ") { (k, v) ->
            "$k=${v ?: "null"}"
        }
        return LogRedactor.redactPayload(raw, maxChars = 320)
    }
}
