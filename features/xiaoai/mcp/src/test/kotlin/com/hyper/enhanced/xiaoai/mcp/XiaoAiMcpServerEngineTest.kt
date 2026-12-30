package com.hyper.enhanced.xiaoai.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiMcpServerEngineTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient()
    private val jsonMedia = "application/json".toMediaType()

    @Test
    fun buildsStandardXiaoAiImportJsonWithFixedLoopbackPort() {
        val raw = XiaoAiMcpConfig.buildXiaoAiImportJson(token = "abc123")
        val obj = json.parseToJsonElement(raw).jsonObject
        val server = obj["mcpServers"]!!.jsonObject["HyperEnhanced"]!!.jsonObject
        assertEquals("http://127.0.0.1:28765/mcp", server["url"]!!.jsonPrimitive.content)
        val headers = server["headers"]!!.jsonObject
        assertEquals("Bearer abc123", headers["Authorization"]!!.jsonPrimitive.content)
    }

    @Test
    fun rejectsUnauthorizedRequestsAndServesInitializeListAndCall() {
        val token = "test-secret-token"
        val engine = XiaoAiMcpServerEngine(
            port = 0,
            bearerToken = token,
            listMusicAppsProvider = {
                listOf(
                    McpMusicAppItem(
                        packageName = "com.salt.music",
                        label = "椒盐音乐",
                        versionName = "10.0.0",
                        autoDetected = true
                    )
                )
            }
        )
        val boundPort = engine.start()
        val endpoint = XiaoAiMcpConfig.endpointUrl(boundPort)
        try {
            // 1. Missing token -> 401
            val initBody = """
                {
                  "jsonrpc": "2.0",
                  "id": 1,
                  "method": "initialize",
                  "params": {
                    "protocolVersion": "2025-03-26",
                    "capabilities": {},
                    "clientInfo": {"name": "test-client", "version": "1.0.0"}
                  }
                }
            """.trimIndent()

            httpClient.newCall(
                Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json, text/event-stream")
                    .post(initBody.toRequestBody(jsonMedia))
                    .build()
            ).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 2. Wrong token -> 401
            httpClient.newCall(
                Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer wrong")
                    .header("Accept", "application/json, text/event-stream")
                    .post(initBody.toRequestBody(jsonMedia))
                    .build()
            ).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 3. Initialize -> 200 + session id
            var sessionId: String? = null
            httpClient.newCall(
                Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json, text/event-stream")
                    .post(initBody.toRequestBody(jsonMedia))
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                sessionId = resp.header("Mcp-Session-Id")
                val bodyText = resp.body.string()
                assertTrue("initialize response should mention HyperEnhanced: $bodyText", bodyText.contains("HyperEnhanced"))
            }

            fun postRpc(payload: String): String {
                val builder = Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json, text/event-stream")
                    .post(payload.toRequestBody(jsonMedia))
                val sid = sessionId
                if (!sid.isNullOrBlank()) {
                    builder.header("Mcp-Session-Id", sid)
                }
                httpClient.newCall(builder.build()).execute().use { resp ->
                    assertEquals(200, resp.code)
                    return resp.body.string()
                }
            }

            // 4. tools/list
            val listText = postRpc("""{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""")
            val listPayload = extractJsonRpcPayload(listText)
            val toolNames = json.parseToJsonElement(listPayload)
                .jsonObject["result"]!!.jsonObject["tools"]!!.jsonArray
                .map { it.jsonObject["name"]!!.jsonPrimitive.content }
                .toSet()
            assertTrue(toolNames.contains("ping"))
            assertTrue(toolNames.contains("list_music_apps"))

            // 5. tools/call ping
            val pingRaw = postRpc("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"ping","arguments":{}}}""")
            val pingResultObj = json.parseToJsonElement(extractJsonRpcPayload(pingRaw))
                .jsonObject["result"]!!.jsonObject
            val pingContentText = pingResultObj["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
            val pingJson = json.parseToJsonElement(pingContentText).jsonObject
            assertEquals("ok", pingJson["status"]!!.jsonPrimitive.content)
            assertEquals("HyperEnhanced", pingJson["server"]!!.jsonPrimitive.content)

            // 6. tools/call list_music_apps
            val appsRaw = postRpc("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"list_music_apps","arguments":{}}}""")
            val appsResultObj = json.parseToJsonElement(extractJsonRpcPayload(appsRaw))
                .jsonObject["result"]!!.jsonObject
            assertFalse(appsResultObj["isError"]?.jsonPrimitive?.content == "true")
            val appsContentText = appsResultObj["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
            val appsJson = json.parseToJsonElement(appsContentText).jsonObject
            assertEquals("1", appsJson["count"]!!.jsonPrimitive.content)
            assertEquals(
                "com.salt.music",
                appsJson["apps"]!!.jsonArray[0].jsonObject["packageName"]!!.jsonPrimitive.content
            )
        } finally {
            engine.stop()
        }
    }

    private fun extractJsonRpcPayload(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) return trimmed
        return trimmed.lineSequence()
            .firstOrNull { it.startsWith("data:") }
            ?.removePrefix("data:")
            ?.trim()
            ?: trimmed
    }
}
