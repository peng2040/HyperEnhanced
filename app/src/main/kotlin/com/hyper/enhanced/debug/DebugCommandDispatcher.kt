package com.hyper.enhanced.debug

import com.hyper.enhanced.logging.DebugActionAudit
import com.hyper.enhanced.logging.DebugActionSource
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.logging.LogLevel
import com.hyper.enhanced.logging.LogRedactor
import com.hyper.enhanced.logging.RingLogBuffer
import com.hyper.enhanced.root.DiagnosticsLogWhitelist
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
 * Standard synchronous response contract for `content://com.hyper.enhanced.debug`.
 * Matches `hectl` CLI exit codes: 0 ok, 1 error, 2 bad args, 3 denied, 4 IPC unavailable, 5 circuit/mismatch.
 */
data class DebugCommandResponse(
    val ok: Boolean,
    val code: Int,
    val format: String = FORMAT_JSON,
    val payload: String,
    val ts: Long
) {
    companion object {
        const val FORMAT_JSON = "json"
        const val FORMAT_TEXT = "text"

        const val CODE_OK = 0
        const val CODE_ERROR = 1
        const val CODE_BAD_ARGS = 2
        const val CODE_DENIED = 3
        const val CODE_IPC_UNAVAILABLE = 4
        const val CODE_CIRCUIT_OR_MISMATCH = 5

        fun okJson(payload: String, ts: Long): DebugCommandResponse = DebugCommandResponse(
            ok = true,
            code = CODE_OK,
            format = FORMAT_JSON,
            payload = LogRedactor.redact(payload),
            ts = ts
        )

        fun okText(payload: String, ts: Long): DebugCommandResponse = DebugCommandResponse(
            ok = true,
            code = CODE_OK,
            format = FORMAT_TEXT,
            payload = LogRedactor.redact(payload),
            ts = ts
        )

        fun error(code: Int, message: String, ts: Long): DebugCommandResponse {
            val safe = LogRedactor.redact(message)
            val json = JsonObject(
                mapOf(
                    "ok" to JsonPrimitive(false),
                    "code" to JsonPrimitive(code),
                    "error" to JsonPrimitive(safe)
                )
            ).toString()
            return DebugCommandResponse(
                ok = false,
                code = code,
                format = FORMAT_JSON,
                payload = json,
                ts = ts
            )
        }
    }
}

/**
 * Decoupled backend port delegated by [DebugCommandDispatcher] to `AppCompositionRoot`.
 * Makes dispatching strictly testable on the JVM without Android framework dependencies.
 */
interface DebugCommandBackend {
    val buildChannel: String
    val ringLogBuffer: RingLogBuffer

    fun healthJson(target: String?): String
    fun configDumpJson(): String
    fun syncConfig(target: String?): Result<String>
    fun auditJson(deniedOnly: Boolean, limit: Int = 100): String
    fun readHostLogcat(tags: Set<String>, maxLines: Int, minLevel: String): Result<List<String>>
    fun setLogPolicy(levelIndex: Int?, hostVerboseDurationKey: String?): Result<String>
    fun listSwitchesJson(): String
    fun getSwitch(key: String): Result<Boolean>
    fun setSwitch(key: String, value: Boolean): Result<String>
    fun listHostsJson(): String
    fun isForceStoppableHost(target: String): Boolean
    fun restartHost(target: String): Result<String>
    fun dexkitStatusJson(target: String?): String
    fun clearDexkit(target: String): Result<String>
    fun circuitListJson(): String
    fun resetCircuit(unitId: String): Result<String>
    fun zygiskStatusJson(): String
    fun exportDiagnosticsBundle(format: String): Result<String>
    fun xiaoAiTraceJson(): String
    fun reminderDryRunJson(dateIso: String?): Result<String>
}

/**
 * Pure allowlisted command dispatcher for `DebugCommandProvider` (`hectl` online IPC plane).
 *
 * Security invariants:
 * - Zero arbitrary shell execution / passthrough (`exec`, `sh`, etc. are explicitly denied).
 * - Blocks force-stop of protected system scopes (`system`, `android`, `com.android.systemui`, self).
 * - Enforces [DiagnosticsLogWhitelist] for host logcat reads.
 * - Redacts every response payload via [LogRedactor] and records every call/denial in [DebugActionAudit].
 */
class DebugCommandDispatcher(
    private val backend: DebugCommandBackend,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    fun dispatch(
        method: String,
        arg: String? = null,
        extras: Map<String, String> = emptyMap()
    ): DebugCommandResponse {
        val startedAt = clockMs()
        val cmd = method.trim().lowercase()
        val cleanArg = arg?.trim()?.takeIf { it.isNotEmpty() }
        val auditSource = when (extras["source"]?.trim()?.lowercase()) {
            "hectl", "hectl-pc" -> DebugActionSource.CLI_HECTL
            else -> DebugActionSource.ONLINE_IPC
        }
        val safeParams = DebugActionAudit.formatParams(
            buildMap {
                cleanArg?.let { put("arg", it) }
                extras.toSortedMap().forEach { (k, v) -> put(k, v) }
            }
        )

        if (backend.buildChannel.equals("public", ignoreCase = true)) {
            return deny(
                source = auditSource,
                method = cmd.ifEmpty { "empty" },
                target = cleanArg ?: "-",
                params = safeParams,
                reason = "public_channel_disabled",
                startedAt = startedAt
            )
        }

        if (cmd.isEmpty()) {
            return failBadArgs(
                source = auditSource,
                method = "empty",
                target = "-",
                params = safeParams,
                message = "缺少命令名称",
                startedAt = startedAt
            )
        }

        // Explicitly block any shell/exec passthrough attempts.
        if (cmd in FORBIDDEN_RAW_EXEC_COMMANDS) {
            return deny(
                source = auditSource,
                method = cmd,
                target = cleanArg ?: "-",
                params = safeParams,
                reason = "arbitrary_shell_forbidden",
                startedAt = startedAt
            )
        }

        val (response, deniedReason) = runCatching {
            when (cmd) {
                "ping", "version" -> handlePing() to null
                "health", "status" -> DebugCommandResponse.okJson(backend.healthJson(cleanArg ?: extras["target"]), clockMs()) to null
                "logs", "log_main", "log.main" -> handleMainLogs(cleanArg, extras) to null
                "clear_logs", "log.clear" -> handleClearLogs(auditSource, cleanArg ?: extras["reason"]) to null
                "log_host", "host_logcat", "log.host" -> handleHostLogcat(cleanArg, extras) to "disallowed_logcat_tag"
                "log_level", "set_log", "log.level" -> handleSetLogPolicy(cleanArg, extras) to null
                "audit", "audit.list" -> handleAudit(extras) to null
                "config_dump", "config.dump" -> DebugCommandResponse.okJson(backend.configDumpJson(), clockMs()) to null
                "config.diff", "config_diff" -> handleConfigDiff() to null
                "config.export", "config_export" -> DebugCommandResponse.okJson(backend.configDumpJson(), clockMs()) to null
                "config.import", "config_import" -> handleConfigImport(extras["payload"] ?: cleanArg) to null
                "config_sync", "sync_config", "config.sync" -> handleResultJson(backend.syncConfig(cleanArg ?: extras["target"])) to null
                "switch_list", "switch.list" -> DebugCommandResponse.okJson(backend.listSwitchesJson(), clockMs()) to null
                "switch_get", "switch.get" -> handleSwitchGet(cleanArg ?: extras["key"]) to null
                "switch_set", "set_switch", "switch.set" -> handleSwitchSet(cleanArg, extras) to null
                "host_list", "host.list" -> DebugCommandResponse.okJson(backend.listHostsJson(), clockMs()) to null
                "host_restart", "restart_host", "host.restart" -> handleHostRestart(cleanArg ?: extras["target"] ?: extras["pkg"]) to "protected_or_disallowed_package"
                "dexkit_status", "dexkit.status" -> DebugCommandResponse.okJson(backend.dexkitStatusJson(cleanArg ?: extras["target"]), clockMs()) to null
                "dexkit_clear", "clear_dexkit", "dexkit.clear" -> handleDexkitClear(cleanArg ?: extras["target"] ?: extras["pkg"] ?: "all") to null
                "circuit_list", "circuit.list" -> DebugCommandResponse.okJson(backend.circuitListJson(), clockMs()) to null
                "circuit_reset", "reset_circuit", "circuit.reset" -> handleCircuitReset(cleanArg ?: extras["unit_id"] ?: extras["unitId"]) to null
                "zygisk_status", "zygisk.status" -> DebugCommandResponse.okJson(backend.zygiskStatusJson(), clockMs()) to null
                "zygisk.enable", "zygisk.disable" -> handleZygiskToggleOfflineHint(cmd) to null
                "diag_bundle", "diag.bundle" -> handleDiagBundle(cleanArg ?: extras["format"]) to null
                "xiaoai_trace", "xiaoai.trace" -> DebugCommandResponse.okJson(backend.xiaoAiTraceJson(), clockMs()) to null
                "reminder_dry_run", "reminder.dry_run" -> handleResultJson(backend.reminderDryRunJson(cleanArg ?: extras["date"])) to null
                "ui.open", "ui_open" -> handleUiDirective("ui.open", cleanArg ?: extras["route"], extras["tag"]) to null
                "ui.scenario", "ui_scenario" -> handleUiScenario(cleanArg ?: extras["scenario"]) to null
                else -> return deny(
                    source = auditSource,
                    method = cmd,
                    target = cleanArg ?: "-",
                    params = safeParams,
                    reason = "unknown_command",
                    startedAt = startedAt,
                    code = DebugCommandResponse.CODE_BAD_ARGS
                )
            }
        }.getOrElse { tr ->
            DebugCommandResponse.error(
                code = DebugCommandResponse.CODE_ERROR,
                message = "${tr.javaClass.simpleName}: ${tr.message.orEmpty()}",
                ts = clockMs()
            ) to null
        }

        val durationMs = (clockMs() - startedAt).coerceAtLeast(0L)
        if (response.code == DebugCommandResponse.CODE_DENIED) {
            DebugActionAudit.logDenied(
                source = auditSource,
                action = cmd,
                target = cleanArg ?: "-",
                reason = deniedReason ?: "policy_rejected",
                paramsSummary = safeParams,
                exitCode = response.code,
                durationMs = durationMs,
                tag = DebugActionAudit.TAG_CLI,
                buffer = backend.ringLogBuffer
            )
        } else if (cmd != "clear_logs" && cmd != "log.clear") {
            DebugActionAudit.logAction(
                source = auditSource,
                action = cmd,
                target = cleanArg ?: "-",
                paramsSummary = safeParams,
                result = if (response.ok) "OK" else "ERR",
                exitCode = response.code,
                durationMs = durationMs,
                tag = DebugActionAudit.TAG_CLI,
                buffer = backend.ringLogBuffer
            )
        }
        return response
    }

    private fun handlePing(): DebugCommandResponse {
        val obj = buildJsonObject {
            put("ok", true)
            put("channel", backend.buildChannel)
            put("logLevel", HyperLog.minLevel.name)
            put("logLevelIndex", HyperLog.currentLogLevelIndex())
            put("allowedCommands", buildJsonArray { ALLOWED_COMMANDS.forEach { add(JsonPrimitive(it)) } })
        }
        return DebugCommandResponse.okJson(obj.toString(), clockMs())
    }

    private fun handleMainLogs(arg: String?, extras: Map<String, String>): DebugCommandResponse {
        val levelFilter = (extras["level"] ?: "").trim().uppercase().takeIf { it.isNotEmpty() }
        val minPriority = when (levelFilter) {
            null -> 0
            "V", "VERBOSE" -> LogLevel.VERBOSE.priority
            "D", "DEBUG" -> LogLevel.DEBUG.priority
            "I", "INFO" -> LogLevel.INFO.priority
            "W", "WARN" -> LogLevel.WARN.priority
            "E", "ERROR" -> LogLevel.ERROR.priority
            else -> return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "非法日志级别：$levelFilter（可选 V/D/I/W/E）",
                clockMs()
            )
        }
        val tagFilter = (extras["tag"] ?: arg).orEmpty().trim()
        val keyword = extras["keyword"].orEmpty().trim()
        val limit = extras["limit"]?.toIntOrNull()?.coerceIn(1, RingLogBuffer.DEFAULT_CAPACITY) ?: 80

        val filtered = backend.ringLogBuffer.snapshot()
            .asSequence()
            .filter { it.level.priority >= minPriority }
            .filter { tagFilter.isEmpty() || it.tag.equals(tagFilter, ignoreCase = true) }
            .filter {
                keyword.isEmpty() ||
                    it.message.contains(keyword, ignoreCase = true) ||
                    it.tag.contains(keyword, ignoreCase = true)
            }
            .toList()
            .takeLast(limit)

        val json = buildJsonObject {
            put("count", filtered.size)
            put("levelIndex", HyperLog.currentLogLevelIndex())
            put(
                "entries",
                buildJsonArray {
                    for (entry in filtered) {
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
        }
        return DebugCommandResponse.okJson(json.toString(), clockMs())
    }

    private fun handleClearLogs(source: DebugActionSource, reason: String?): DebugCommandResponse {
        val auditEntry = backend.ringLogBuffer.clearAndRecordAudit(
            source = source.label,
            reason = reason?.takeIf { it.isNotBlank() } ?: "ipc_clear_logs",
            timestampMs = clockMs(),
            tag = DebugActionAudit.TAG_CLI
        )
        val json = buildJsonObject {
            put("ok", true)
            put("auditTag", auditEntry.tag)
            put("auditMessage", auditEntry.message)
        }
        return DebugCommandResponse.okJson(json.toString(), clockMs())
    }

    private fun handleHostLogcat(arg: String?, extras: Map<String, String>): DebugCommandResponse {
        val rawTags = (extras["tags"] ?: extras["tag"] ?: arg).orEmpty()
        val tags = rawTags.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toCollection(LinkedHashSet())
        if (tags.isEmpty()) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "必须指定至少一个白名单 Tag（例如 tags=XiaoAi,Native）",
                clockMs()
            )
        }
        val invalid = tags.filterNot { DiagnosticsLogWhitelist.isAllowedTag(it) }
        if (invalid.isNotEmpty()) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_DENIED,
                "拒绝非白名单或非法 logcat Tag: ${invalid.joinToString(",")}",
                clockMs()
            )
        }
        val maxLines = extras["lines"]?.toIntOrNull()
            ?.coerceIn(DiagnosticsLogWhitelist.MIN_LINES_LIMIT, DiagnosticsLogWhitelist.MAX_LINES_LIMIT)
            ?: DiagnosticsLogWhitelist.DEFAULT_MAX_LINES
        val minLevel = (extras["level"] ?: "I").trim().uppercase()
        if (minLevel !in DiagnosticsLogWhitelist.ALLOWED_LEVELS) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "非法日志级别：$minLevel",
                clockMs()
            )
        }
        return backend.readHostLogcat(tags, maxLines, minLevel).fold(
            onSuccess = { lines ->
                val json = buildJsonObject {
                    put("tags", buildJsonArray { tags.forEach { add(JsonPrimitive(it)) } })
                    put("count", lines.size)
                    put(
                        "lines",
                        buildJsonArray {
                            lines.forEach { add(JsonPrimitive(LogRedactor.redactPayload(it, maxChars = 1024))) }
                        }
                    )
                }
                DebugCommandResponse.okJson(json.toString(), clockMs())
            },
            onFailure = { tr ->
                val msg = tr.message.orEmpty()
                val code = if (msg.contains("-403") || msg.contains("拒绝")) {
                    DebugCommandResponse.CODE_DENIED
                } else {
                    DebugCommandResponse.CODE_ERROR
                }
                DebugCommandResponse.error(code, msg.ifBlank { "读取宿主 logcat 失败" }, clockMs())
            }
        )
    }

    private fun handleSetLogPolicy(arg: String?, extras: Map<String, String>): DebugCommandResponse {
        val levelIndex = (extras["level"] ?: arg)?.toIntOrNull()
        val duration = extras["host_verbose"]?.trim()?.takeIf { it.isNotEmpty() }
        if (levelIndex == null && duration == null) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "请提供 level(0..3) 或 host_verbose(off|30m|2h)",
                clockMs()
            )
        }
        if (levelIndex != null && levelIndex !in 0..3) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "日志级别越界：$levelIndex（仅允许 0..3）",
                clockMs()
            )
        }
        if (duration != null && duration.lowercase() !in setOf("off", "false", "0", "30m", "2h")) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "非法宿主详细日志时长：$duration（仅允许 off/30m/2h）",
                clockMs()
            )
        }
        return handleResultJson(backend.setLogPolicy(levelIndex, duration))
    }

    private fun handleAudit(extras: Map<String, String>): DebugCommandResponse {
        val deniedOnly = extras["denied_only"]?.equals("true", ignoreCase = true) == true ||
            extras["denied_only"] == "1"
        val limit = extras["limit"]?.toIntOrNull()?.coerceIn(1, 100) ?: 100
        return DebugCommandResponse.okJson(backend.auditJson(deniedOnly, limit), clockMs())
    }

    private fun handleConfigDiff(): DebugCommandResponse {
        val json = buildJsonObject {
            put("ok", true)
            put("diff", "current_matches_saved_snapshot")
            put("hint", "如需比对 CE/DE 与当前快照请执行 hectl config diff --offline")
        }
        return DebugCommandResponse.okJson(json.toString(), clockMs())
    }

    private fun handleConfigImport(rawPayload: String?): DebugCommandResponse {
        val payload = rawPayload?.trim().orEmpty()
        if (payload.isEmpty()) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少配置 JSON payload",
                clockMs()
            )
        }
        if (payload.toByteArray(Charsets.UTF_8).size > MAX_CONFIG_IMPORT_BYTES) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "配置 JSON 超过 64KB 上限",
                clockMs()
            )
        }
        val parsed = runCatching { Json.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "无效的 JSON 配置对象",
                clockMs()
            )
        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        for ((key, value) in parsed) {
            val boolVal = (value as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
            if (boolVal != null && backend.setSwitch(key, boolVal).isSuccess) {
                applied.add(key)
            } else {
                skipped.add(key)
            }
        }
        val res = buildJsonObject {
            put("ok", true)
            put("appliedCount", applied.size)
            put("applied", jsonStringList(applied))
            put("skipped", jsonStringList(skipped))
        }
        return DebugCommandResponse.okJson(res.toString(), clockMs())
    }

    private fun handleZygiskToggleOfflineHint(cmd: String): DebugCommandResponse {
        val json = buildJsonObject {
            put("ok", false)
            put("command", cmd)
            put("hint", "Zygisk 应急熔断文件由 KernelSU/hectl 离线平面原子维护，请执行 hectl zygisk ${cmd.substringAfter('.')} --offline")
        }
        return DebugCommandResponse(
            ok = false,
            code = DebugCommandResponse.CODE_IPC_UNAVAILABLE,
            format = DebugCommandResponse.FORMAT_JSON,
            payload = json.toString(),
            ts = clockMs()
        )
    }

    private fun handleUiDirective(command: String, route: String?, tag: String?): DebugCommandResponse {
        val cleanRoute = route?.trim()?.takeIf { it.isNotEmpty() }
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少 route 参数",
                clockMs()
            )
        val json = buildJsonObject {
            put("ok", true)
            put("command", command)
            put("route", cleanRoute)
            put("tag", tag?.trim().orEmpty())
        }
        return DebugCommandResponse.okJson(json.toString(), clockMs())
    }

    private fun handleUiScenario(scenario: String?): DebugCommandResponse {
        val clean = scenario?.trim()?.uppercase().orEmpty()
        if (clean !in ALLOWED_TEMPLATE_SCENARIOS) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "不支持的模板场景：$clean（可选 ${ALLOWED_TEMPLATE_SCENARIOS.joinToString("/")}）",
                clockMs()
            )
        }
        val json = buildJsonObject {
            put("ok", true)
            put("scenario", clean)
            put("hint", "请在 :app-ui 预览包调试抽屉或使用 hectl ui scenario $clean 切换")
        }
        return DebugCommandResponse.okJson(json.toString(), clockMs())
    }

    private fun handleSwitchGet(key: String?): DebugCommandResponse {
        val cleanKey = key?.trim()?.takeIf { it.isNotEmpty() }
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少开关 key",
                clockMs()
            )
        return backend.getSwitch(cleanKey).fold(
            onSuccess = { value ->
                val json = buildJsonObject {
                    put("key", cleanKey)
                    put("value", value)
                }
                DebugCommandResponse.okJson(json.toString(), clockMs())
            },
            onFailure = { tr ->
                DebugCommandResponse.error(
                    DebugCommandResponse.CODE_BAD_ARGS,
                    tr.message ?: "未知开关：$cleanKey",
                    clockMs()
                )
            }
        )
    }

    private fun handleSwitchSet(arg: String?, extras: Map<String, String>): DebugCommandResponse {
        val key = (extras["key"] ?: arg)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少开关 key",
                clockMs()
            )
        val rawValue = extras["value"]?.trim()?.lowercase()
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少开关 value（true/false）",
                clockMs()
            )
        val value = when (rawValue) {
            "true", "1", "on" -> true
            "false", "0", "off" -> false
            else -> return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "非法布尔值：$rawValue",
                clockMs()
            )
        }
        return handleResultJson(backend.setSwitch(key, value))
    }

    private fun handleHostRestart(target: String?): DebugCommandResponse {
        val pkg = target?.trim()?.takeIf { it.isNotEmpty() }
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少目标宿主包名或 regular",
                clockMs()
            )
        if (!pkg.equals("regular", ignoreCase = true)) {
            if (pkg in PROTECTED_CLI_RESTART_PACKAGES || !backend.isForceStoppableHost(pkg)) {
                return DebugCommandResponse.error(
                    DebugCommandResponse.CODE_DENIED,
                    "拒绝强停受保护或未授权宿主：$pkg",
                    clockMs()
                )
            }
        }
        return handleResultJson(backend.restartHost(pkg))
    }

    private fun handleDexkitClear(target: String): DebugCommandResponse {
        if (target != "all" && !SAFE_PACKAGE_NAME_REGEX.matches(target)) {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "非法包名：$target",
                clockMs()
            )
        }
        return handleResultJson(backend.clearDexkit(target))
    }

    private fun handleCircuitReset(unitId: String?): DebugCommandResponse {
        val clean = unitId?.trim()?.takeIf { it.isNotEmpty() }
            ?: return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "缺少 unitId",
                clockMs()
            )
        return handleResultJson(backend.resetCircuit(clean))
    }

    private fun handleDiagBundle(formatRaw: String?): DebugCommandResponse {
        val fmt = (formatRaw ?: "json").trim().lowercase()
        if (fmt != "json" && fmt != "md" && fmt != "markdown") {
            return DebugCommandResponse.error(
                DebugCommandResponse.CODE_BAD_ARGS,
                "不支持的诊断包格式：$fmt（仅支持 json/md）",
                clockMs()
            )
        }
        return backend.exportDiagnosticsBundle(fmt).fold(
            onSuccess = { body ->
                if (fmt == "json") {
                    DebugCommandResponse.okJson(body, clockMs())
                } else {
                    DebugCommandResponse.okText(body, clockMs())
                }
            },
            onFailure = { tr ->
                DebugCommandResponse.error(
                    DebugCommandResponse.CODE_ERROR,
                    tr.message ?: "生成诊断包失败",
                    clockMs()
                )
            }
        )
    }

    private fun handleResultJson(result: Result<String>): DebugCommandResponse = result.fold(
        onSuccess = { DebugCommandResponse.okJson(it, clockMs()) },
        onFailure = { tr ->
            val msg = tr.message.orEmpty()
            val code = if (msg.contains("-403") || msg.contains("拒绝")) {
                DebugCommandResponse.CODE_DENIED
            } else {
                DebugCommandResponse.CODE_ERROR
            }
            DebugCommandResponse.error(code, msg.ifBlank { "执行失败" }, clockMs())
        }
    )

    private fun failBadArgs(
        source: DebugActionSource,
        method: String,
        target: String,
        params: String,
        message: String,
        startedAt: Long
    ): DebugCommandResponse {
        val ts = clockMs()
        DebugActionAudit.logAction(
            source = source,
            action = method,
            target = target,
            paramsSummary = params,
            result = "BAD_ARGS:$message",
            exitCode = DebugCommandResponse.CODE_BAD_ARGS,
            durationMs = (ts - startedAt).coerceAtLeast(0L),
            tag = DebugActionAudit.TAG_CLI,
            buffer = backend.ringLogBuffer
        )
        return DebugCommandResponse.error(DebugCommandResponse.CODE_BAD_ARGS, message, ts)
    }

    private fun deny(
        source: DebugActionSource,
        method: String,
        target: String,
        params: String,
        reason: String,
        startedAt: Long,
        code: Int = DebugCommandResponse.CODE_DENIED
    ): DebugCommandResponse {
        val ts = clockMs()
        DebugActionAudit.logDenied(
            source = source,
            action = method,
            target = target,
            reason = reason,
            paramsSummary = params,
            exitCode = code,
            durationMs = (ts - startedAt).coerceAtLeast(0L),
            tag = DebugActionAudit.TAG_CLI,
            buffer = backend.ringLogBuffer
        )
        return DebugCommandResponse.error(code, "拒绝执行（$reason）", ts)
    }

    companion object {
        const val MAX_CONFIG_IMPORT_BYTES = 64 * 1024

        private val SAFE_PACKAGE_NAME_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$""")

        val PROTECTED_CLI_RESTART_PACKAGES: Set<String> = setOf(
            "system",
            "android",
            "com.android.systemui",
            "com.hyper.enhanced",
            "com.hyper.enhanced.ui"
        )

        val ALLOWED_TEMPLATE_SCENARIOS: Set<String> = linkedSetOf(
            "ALL_ACTIVE",
            "PARTIAL_FAILURE",
            "GLOBAL_DISABLED",
            "MUSIC_FULL_LOAD",
            "SCHEDULE_AND_ALARMS"
        )

        val ALLOWED_COMMANDS: Set<String> = linkedSetOf(
            "ping",
            "version",
            "health",
            "status",
            "logs",
            "log_main",
            "log.main",
            "clear_logs",
            "log.clear",
            "log_host",
            "host_logcat",
            "log.host",
            "log_level",
            "set_log",
            "log.level",
            "audit",
            "audit.list",
            "config_dump",
            "config.dump",
            "config.diff",
            "config.export",
            "config.import",
            "config_sync",
            "sync_config",
            "config.sync",
            "switch_list",
            "switch.list",
            "switch_get",
            "switch.get",
            "switch_set",
            "set_switch",
            "switch.set",
            "host_list",
            "host.list",
            "host_restart",
            "restart_host",
            "host.restart",
            "dexkit_status",
            "dexkit.status",
            "dexkit_clear",
            "clear_dexkit",
            "dexkit.clear",
            "circuit_list",
            "circuit.list",
            "circuit_reset",
            "reset_circuit",
            "circuit.reset",
            "zygisk_status",
            "zygisk.status",
            "zygisk.enable",
            "zygisk.disable",
            "diag_bundle",
            "diag.bundle",
            "xiaoai_trace",
            "xiaoai.trace",
            "reminder_dry_run",
            "reminder.dry_run",
            "ui.open",
            "ui.scenario"
        )

        private val FORBIDDEN_RAW_EXEC_COMMANDS: Set<String> = setOf(
            "exec",
            "shell",
            "sh",
            "su",
            "cmd",
            "run",
            "eval",
            "raw"
        )

        internal fun jsonStringList(items: Collection<String>): JsonArray =
            buildJsonArray { items.forEach { add(JsonPrimitive(it)) } }

        internal fun jsonObjectOrNull(raw: String?): JsonElement {
            if (raw.isNullOrBlank()) return JsonNull
            return runCatching { Json.parseToJsonElement(LogRedactor.redact(raw)) }
                .getOrElse { JsonPrimitive(LogRedactor.redact(raw)) }
        }
    }
}
