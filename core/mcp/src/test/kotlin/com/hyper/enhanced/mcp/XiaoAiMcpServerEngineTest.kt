package com.hyper.enhanced.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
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
    fun masksTokenAndMergesServersJsonWithoutLosingExistingEntries() {
        assertEquals("••••", XiaoAiMcpConfig.maskToken("short"))
        assertEquals("abcd••••wxyz", XiaoAiMcpConfig.maskToken("abcd1234567890wxyz"))

        val existing = """
            {
              "mcpServers": {
                "OtherServer": {"url": "https://example.com/mcp"},
                "HyperEnhanced": {"url": "http://127.0.0.1:12345/mcp"}
              },
              "extraFlag": true
            }
        """.trimIndent()
        val merged = json.parseToJsonElement(
            XiaoAiMcpConfig.mergeIntoXiaoAiServersJson(existingJson = existing, token = "tok-new")
        ).jsonObject
        assertTrue(merged["extraFlag"]!!.jsonPrimitive.boolean)
        val servers = merged["mcpServers"]!!.jsonObject
        assertEquals("https://example.com/mcp", servers["OtherServer"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        val he = servers["HyperEnhanced"]!!.jsonObject
        assertEquals("http://127.0.0.1:28765/mcp", he["url"]!!.jsonPrimitive.content)
        assertEquals("Bearer tok-new", he["headers"]!!.jsonObject["Authorization"]!!.jsonPrimitive.content)
    }

    @Test
    fun rejectsUnauthorizedRequestsAndServesAllEightTools() {
        val token = "test-secret-token"
        val fakeProvider = object : XiaoAiMcpToolProvider {
            private var alarmState = McpAlarmStatus(
                morningEnabled = true,
                morningLeadMinutes = 40,
                noonEnabled = true,
                noonLeadMinutes = 25,
                countdownEnabled = true,
                countdownLeadMinutes = 30,
                lastSyncedMorning = "2026-12-31 07:20",
                lastSyncSummary = "synced"
            )

            override fun listMusicApps(): List<McpMusicAppItem> = listOf(
                McpMusicAppItem(
                    packageName = "com.salt.music",
                    label = "椒盐音乐",
                    versionName = "10.0.0",
                    autoDetected = true
                )
            )

            override fun playMusic(
                query: String,
                song: String,
                artist: String,
                targetPackage: String?
            ): McpMusicPlayOutcome = McpMusicPlayOutcome(
                dispatched = true,
                targetPackage = targetPackage ?: "com.salt.music",
                strategy = "play_from_search",
                message = "playing:$artist $song $query".trim()
            )

            override fun resumeMusic(targetPackage: String?): McpMusicPlayOutcome =
                McpMusicPlayOutcome(
                    dispatched = true,
                    targetPackage = targetPackage ?: "com.salt.music",
                    strategy = "media_button_play",
                    message = "resumed"
                )

            override suspend fun getScheduleForDay(dayOffset: Int): List<McpCourseItem> =
                if (dayOffset == 1) {
                    listOf(
                        McpCourseItem(
                            title = "高等数学",
                            location = "教A-201",
                            teacher = "张教授",
                            startTime = "08:00",
                            endTime = "09:40",
                            dayOfWeek = 4
                        )
                    )
                } else {
                    emptyList()
                }

            override suspend fun getNextClass(): McpCourseItem = McpCourseItem(
                title = "大学物理",
                location = "教B-302",
                startTime = "10:00",
                endTime = "11:40",
                dayOfWeek = 3
            )

            override fun getAlarmStatus(): McpAlarmStatus = alarmState

            override fun updateAlarmConfig(patch: McpAlarmPatch): McpAlarmStatus {
                alarmState = alarmState.copy(
                    morningEnabled = patch.morningEnabled ?: alarmState.morningEnabled,
                    morningLeadMinutes = patch.morningLeadMinutes ?: alarmState.morningLeadMinutes,
                    noonEnabled = patch.noonEnabled ?: alarmState.noonEnabled,
                    noonLeadMinutes = patch.noonLeadMinutes ?: alarmState.noonLeadMinutes,
                    countdownEnabled = patch.countdownEnabled ?: alarmState.countdownEnabled,
                    countdownLeadMinutes = patch.countdownLeadMinutes ?: alarmState.countdownLeadMinutes
                )
                return alarmState
            }
        }

        val engine = XiaoAiMcpServerEngine(
            port = 0,
            bearerToken = token,
            toolProvider = fakeProvider
        )
        val boundPort = engine.start()
        val endpoint = XiaoAiMcpConfig.endpointUrl(boundPort)
        try {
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
                assertTrue(resp.body.string().contains("HyperEnhanced"))
            }

            fun postRpc(payload: String): JsonObject {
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
                    return json.parseToJsonElement(extractJsonRpcPayload(resp.body.string())).jsonObject
                }
            }

            fun callTool(id: Int, name: String, argumentsJson: String = "{}"): JsonObject {
                val result = postRpc(
                    """{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$name","arguments":$argumentsJson}}"""
                )["result"]!!.jsonObject
                assertFalse(result["isError"]?.jsonPrimitive?.content == "true")
                val text = result["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
                return json.parseToJsonElement(text).jsonObject
            }

            val listNames = postRpc("""{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""")["result"]!!
                .jsonObject["tools"]!!.jsonArray
                .map { it.jsonObject["name"]!!.jsonPrimitive.content }
                .toSet()
            assertEquals(
                setOf(
                    "ping",
                    "list_music_apps",
                    "play_music",
                    "resume_music",
                    "get_schedule",
                    "get_next_class",
                    "get_alarm_status",
                    "update_class_alarm"
                ),
                listNames
            )

            assertEquals("ok", callTool(3, "ping")["status"]!!.jsonPrimitive.content)
            assertEquals("com.salt.music", callTool(4, "list_music_apps")["apps"]!!.jsonArray[0].jsonObject["packageName"]!!.jsonPrimitive.content)

            val playRes = callTool(5, "play_music", """{"song":"七里香","artist":"周杰伦"}""")
            assertTrue(playRes["dispatched"]!!.jsonPrimitive.boolean)
            assertEquals("play_from_search", playRes["strategy"]!!.jsonPrimitive.content)

            val resumeFallback = callTool(6, "play_music", """{}""")
            assertEquals("media_button_play", resumeFallback["strategy"]!!.jsonPrimitive.content)

            val resumeRes = callTool(7, "resume_music", """{"packageName":"com.salt.music"}""")
            assertTrue(resumeRes["dispatched"]!!.jsonPrimitive.boolean)

            val tomorrow = callTool(8, "get_schedule", """{"dayOffset":1}""")
            assertEquals(1, tomorrow["count"]!!.jsonPrimitive.int)
            assertEquals("高等数学", tomorrow["courses"]!!.jsonArray[0].jsonObject["title"]!!.jsonPrimitive.content)

            val nextClass = callTool(9, "get_next_class")
            assertTrue(nextClass["hasNextClass"]!!.jsonPrimitive.boolean)
            assertEquals("大学物理", nextClass["course"]!!.jsonObject["title"]!!.jsonPrimitive.content)

            val statusBefore = callTool(10, "get_alarm_status")
            assertEquals(40, statusBefore["morningLeadMinutes"]!!.jsonPrimitive.int)

            // Verify leadMinutes clamping (999 -> 120) and boolean toggle
            val updated = callTool(
                11,
                "update_class_alarm",
                """{"morningEnabled":false,"morningLeadMinutes":999,"noonLeadMinutes":1}"""
            )
            assertFalse(updated["morningEnabled"]!!.jsonPrimitive.boolean)
            assertEquals(120, updated["morningLeadMinutes"]!!.jsonPrimitive.int)
            assertEquals(5, updated["noonLeadMinutes"]!!.jsonPrimitive.int)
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

    @Test
    fun validatesLoopbackHostAndOriginHeaders() {
        assertTrue(XiaoAiMcpServerEngine.isAllowedLoopbackHost("127.0.0.1:28765"))
        assertTrue(XiaoAiMcpServerEngine.isAllowedLoopbackHost("localhost:28765"))
        assertTrue(XiaoAiMcpServerEngine.isAllowedLoopbackHost("[::1]:28765"))
        assertFalse(XiaoAiMcpServerEngine.isAllowedLoopbackHost("evil.example:28765"))
        assertFalse(XiaoAiMcpServerEngine.isAllowedLoopbackHost("127.0.0.1.evil.com"))

        assertTrue(XiaoAiMcpServerEngine.isAllowedLoopbackOrigin("http://127.0.0.1:28765"))
        assertTrue(XiaoAiMcpServerEngine.isAllowedLoopbackOrigin("https://localhost:3000"))
        assertFalse(XiaoAiMcpServerEngine.isAllowedLoopbackOrigin("https://attacker.example"))
        assertFalse(XiaoAiMcpServerEngine.isAllowedLoopbackOrigin("null"))
    }
}
