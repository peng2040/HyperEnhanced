package com.hyper.enhanced.xiaoai.mcp

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.security.SecureRandom

object XiaoAiMcpConfig {
    const val SERVER_NAME = "HyperEnhanced"
    const val SERVER_VERSION = "1.0.0"
    const val DEFAULT_HOST = "127.0.0.1"
    const val FIXED_PORT = 28765
    const val ENDPOINT_PATH = "/mcp"

    private const val PREFS_NAME = "hyper_enhanced_xiaoai_mcp"
    private const val KEY_BEARER_TOKEN = "bearer_token"
    private const val TOKEN_BYTES = 24

    fun endpointUrl(port: Int = FIXED_PORT): String =
        "http://$DEFAULT_HOST:$port$ENDPOINT_PATH"

    fun generateBearerToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        val hex = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    fun getOrCreateBearerToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_BEARER_TOKEN, null)?.trim()
        if (!existing.isNullOrEmpty()) return existing
        val created = generateBearerToken()
        prefs.edit().putString(KEY_BEARER_TOKEN, created).apply()
        return created
    }

    fun rotateBearerToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val created = generateBearerToken()
        prefs.edit().putString(KEY_BEARER_TOKEN, created).apply()
        return created
    }

    fun maskToken(token: String): String {
        val trimmed = token.trim()
        if (trimmed.length <= 10) return "••••"
        return "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
    }

    fun buildXiaoAiImportJson(
        token: String,
        port: Int = FIXED_PORT,
        serverKey: String = SERVER_NAME
    ): String {
        val root = buildJsonObject {
            putJsonObject("mcpServers") {
                putJsonObject(serverKey) {
                    put("url", endpointUrl(port))
                    putJsonObject("headers") {
                        put("Authorization", "Bearer $token")
                    }
                }
            }
        }
        return root.toString()
    }

    fun mergeIntoXiaoAiServersJson(
        existingJson: String?,
        token: String,
        port: Int = FIXED_PORT,
        serverKey: String = SERVER_NAME
    ): String {
        val serverEntry = buildJsonObject {
            put("url", endpointUrl(port))
            putJsonObject("headers") {
                put("Authorization", "Bearer $token")
            }
        }
        if (existingJson.isNullOrBlank()) {
            return buildXiaoAiImportJson(token = token, port = port, serverKey = serverKey)
        }
        val parsedRoot = runCatching {
            Json.parseToJsonElement(existingJson).jsonObject
        }.getOrNull() ?: return buildXiaoAiImportJson(token = token, port = port, serverKey = serverKey)

        val existingServers = (parsedRoot["mcpServers"] as? JsonObject).orEmpty()
        val mergedServers = buildJsonObject {
            for ((k, v) in existingServers) {
                if (k != serverKey) put(k, v)
            }
            put(serverKey, serverEntry)
        }
        val mergedRoot = buildJsonObject {
            for ((k, v) in parsedRoot) {
                if (k != "mcpServers") put(k, v)
            }
            put("mcpServers", mergedServers)
        }
        return mergedRoot.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
