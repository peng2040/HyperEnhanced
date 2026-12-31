package com.hyper.enhanced.platform.diagnostics

import com.hyper.enhanced.logging.LogRedactor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File

/**
 * Zygisk 后端健康状态分类。
 */
enum class ZygiskBackendState {
    NOT_INSTALLED,
    ACTIVE,
    VERSION_MISMATCH,
    ERROR
}

/**
 * 只读 Zygisk 后端探针状态模型（对应 `/data/system/hyper_enhanced/zygisk_status.json`）。
 */
data class ZygiskBackendStatus(
    val state: ZygiskBackendState,
    val moduleId: String = "",
    val moduleVersion: String = "",
    val apiVersion: Int = 0,
    val expectedApiVersion: Int? = null,
    val active: Boolean = false,
    val loadedTargets: List<String> = emptyList(),
    val runtimes: List<String> = emptyList(),
    val timestampMs: Long = 0L,
    val error: String? = null,
    val sourcePath: String = ZygiskStatusProbe.DEFAULT_STATUS_PATH
)

/**
 * 只读 Zygisk 后端探针解析器。
 * 兼容标准 Schema：
 * `{"moduleVersion":"...","apiVersion":4,"active":true,"loadedTargets":["health_beacon"],"ts":123,"error":null}`
 */
object ZygiskStatusProbe {
    const val DEFAULT_STATUS_PATH = "/data/system/hyper_enhanced/zygisk_status.json"
    const val SYSTEMLESS_API_DIR = "/data/system/hyper_enhanced/systemless_api"
    const val MOUNT_STATUS_PATH = "$SYSTEMLESS_API_DIR/mount_status.json"
    const val MODULE_ID = "he_systemless_api"
    const val LEGACY_MODULE_ID = "he_zygisk"
    const val HEALTH_KEY = "zygisk_backend"

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(
        rawJson: String?,
        expectedApiVersion: Int? = null,
        sourcePath: String = DEFAULT_STATUS_PATH
    ): ZygiskBackendStatus {
        val payload = rawJson?.trim()
        if (payload.isNullOrEmpty()) {
            return ZygiskBackendStatus(
                state = ZygiskBackendState.NOT_INSTALLED,
                expectedApiVersion = expectedApiVersion,
                sourcePath = sourcePath
            )
        }

        val obj = runCatching {
            jsonParser.parseToJsonElement(payload) as? JsonObject
        }.getOrNull() ?: return ZygiskBackendStatus(
            state = ZygiskBackendState.ERROR,
            expectedApiVersion = expectedApiVersion,
            active = false,
            error = "zygisk_status.json 格式无效",
            sourcePath = sourcePath
        )

        val moduleId = (obj["moduleId"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val moduleVersion = (obj["moduleVersion"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val apiVersion = (obj["apiVersion"] as? JsonPrimitive)?.intOrNull
            ?: (obj["apiVersion"] as? JsonPrimitive)?.longOrNull?.toInt()
            ?: 0
        val active = (obj["active"] as? JsonPrimitive)?.booleanOrNull ?: false
        val loadedTargets = (obj["loadedTargets"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        val runtimes = (obj["runtimes"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        val timestampMs = (obj["ts"] as? JsonPrimitive)?.longOrNull
            ?: (obj["timestampMs"] as? JsonPrimitive)?.longOrNull
            ?: 0L
        val errorText = (obj["error"] as? JsonPrimitive)?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?.let(LogRedactor::redact)

        val state = when {
            errorText != null -> ZygiskBackendState.ERROR
            expectedApiVersion != null && apiVersion != expectedApiVersion -> {
                if (apiVersion > 0 || moduleVersion.isNotEmpty()) {
                    ZygiskBackendState.VERSION_MISMATCH
                } else {
                    ZygiskBackendState.ERROR
                }
            }
            active -> ZygiskBackendState.ACTIVE
            else -> ZygiskBackendState.ERROR
        }

        val disabled = (obj["disabled"] as? JsonPrimitive)?.booleanOrNull ?: false
        val finalError = when (state) {
            ZygiskBackendState.ACTIVE, ZygiskBackendState.NOT_INSTALLED -> null
            ZygiskBackendState.VERSION_MISMATCH ->
                errorText ?: "API 版本不匹配（实测=$apiVersion，期望=$expectedApiVersion）"
            ZygiskBackendState.ERROR ->
                errorText ?: if (disabled) "Zygisk 后端已被熔断停用（zygisk_disable）" else "Zygisk 后端未激活"
        }

        return ZygiskBackendStatus(
            state = state,
            moduleId = moduleId,
            moduleVersion = moduleVersion,
            apiVersion = apiVersion,
            expectedApiVersion = expectedApiVersion,
            active = active,
            loadedTargets = loadedTargets,
            runtimes = runtimes,
            timestampMs = timestampMs,
            error = finalError,
            sourcePath = sourcePath
        )
    }

    fun parseFromHealthMap(
        rawHealthJsonByKey: Map<String, String>,
        expectedApiVersion: Int? = null,
        healthKey: String = HEALTH_KEY
    ): ZygiskBackendStatus = parse(
        rawJson = rawHealthJsonByKey[healthKey],
        expectedApiVersion = expectedApiVersion,
        sourcePath = DEFAULT_STATUS_PATH
    )

    fun readFromFile(
        file: File = File(DEFAULT_STATUS_PATH),
        expectedApiVersion: Int? = null
    ): ZygiskBackendStatus {
        return runCatching {
            if (!file.exists()) {
                return ZygiskBackendStatus(
                    state = ZygiskBackendState.NOT_INSTALLED,
                    expectedApiVersion = expectedApiVersion,
                    sourcePath = file.absolutePath
                )
            }
            if (!file.canRead()) {
                return ZygiskBackendStatus(
                    state = ZygiskBackendState.ERROR,
                    expectedApiVersion = expectedApiVersion,
                    error = "无权读取 ${file.name}",
                    sourcePath = file.absolutePath
                )
            }
            parse(
                rawJson = file.readText(Charsets.UTF_8),
                expectedApiVersion = expectedApiVersion,
                sourcePath = file.absolutePath
            )
        }.getOrElse { tr ->
            ZygiskBackendStatus(
                state = ZygiskBackendState.ERROR,
                expectedApiVersion = expectedApiVersion,
                error = LogRedactor.redact("读取失败: ${tr.message ?: tr.javaClass.simpleName}"),
                sourcePath = file.absolutePath
            )
        }
    }
}
