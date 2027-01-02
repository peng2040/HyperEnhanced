package com.hyper.enhanced.mcp

import com.hyper.enhanced.logging.HyperLog
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.security.MessageDigest

/**
 * Local loopback MCP Streamable HTTP server powered by the official MCP Kotlin SDK + Ktor CIO.
 * Always binds to `127.0.0.1` and enforces constant-time Bearer token verification.
 */
class XiaoAiMcpServerEngine(
    private val port: Int = XiaoAiMcpConfig.FIXED_PORT,
    private val bearerToken: String,
    private val host: String = XiaoAiMcpConfig.DEFAULT_HOST,
    private val endpointPath: String = XiaoAiMcpConfig.ENDPOINT_PATH,
    private val toolProvider: XiaoAiMcpToolProvider = DefaultXiaoAiMcpToolProvider()
) {
    @Volatile
    private var serverEngine: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    val isRunning: Boolean
        get() = serverEngine != null

    @Synchronized
    fun start(): Int {
        serverEngine?.let { existing ->
            return runBlocking { existing.engine.resolvedConnectors().firstOrNull()?.port ?: port }
        }
        require(host == "127.0.0.1" || host == "::1") {
            "MCP server must only bind to loopback address, got: $host"
        }
        require(bearerToken.isNotBlank()) { "MCP bearer token must not be blank" }
        val expectedBytes = "Bearer $bearerToken".toByteArray(Charsets.UTF_8)

        val engine = embeddedServer(
            factory = CIO,
            host = host,
            port = port
        ) {
            intercept(ApplicationCallPipeline.Plugins) {
                val reqPath = call.request.path()
                if (reqPath == endpointPath || reqPath.startsWith("$endpointPath/")) {
                    val hostHeader = call.request.headers[HttpHeaders.Host].orEmpty()
                    val originHeader = call.request.headers[HttpHeaders.Origin]
                    if (!isAllowedLoopbackHost(hostHeader) || (originHeader != null && !isAllowedLoopbackOrigin(originHeader))) {
                        call.respondText(
                            text = """{"error":"forbidden_origin_or_host"}""",
                            status = HttpStatusCode.Forbidden
                        )
                        finish()
                        return@intercept
                    }
                    val authHeader = call.request.headers[HttpHeaders.Authorization].orEmpty()
                    val actualBytes = authHeader.toByteArray(Charsets.UTF_8)
                    val matched = actualBytes.size == expectedBytes.size &&
                        MessageDigest.isEqual(actualBytes, expectedBytes)
                    if (!matched) {
                        call.respondText(
                            text = """{"error":"unauthorized"}""",
                            status = HttpStatusCode.Unauthorized
                        )
                        finish()
                        return@intercept
                    }
                }
            }

            mcpStreamableHttp(
                path = endpointPath
            ) {
                createMcpServer()
            }
        }

        engine.start(wait = false)
        serverEngine = engine
        val boundPort = runBlocking {
            engine.engine.resolvedConnectors().firstOrNull()?.port ?: port
        }
        HyperLog.i(TAG, "Started HyperEnhanced MCP server at http://$host:$boundPort$endpointPath")
        return boundPort
    }

    @Synchronized
    fun stop() {
        val engine = serverEngine ?: return
        serverEngine = null
        try {
            engine.stop(gracePeriodMillis = 300L, timeoutMillis = 1500L)
            HyperLog.i(TAG, "Stopped HyperEnhanced MCP server")
        } catch (t: Throwable) {
            HyperLog.e(TAG, "Error stopping MCP server: ${t.message}", t)
        }
    }

    fun actualPort(): Int? {
        val engine = serverEngine ?: return null
        return runBlocking { engine.engine.resolvedConnectors().firstOrNull()?.port }
    }

    private fun createMcpServer(): Server {
        val server = Server(
            serverInfo = Implementation(
                name = XiaoAiMcpConfig.SERVER_NAME,
                version = XiaoAiMcpConfig.SERVER_VERSION
            ),
            options = ServerOptions(
                capabilities = ServerCapabilities(
                    tools = ServerCapabilities.Tools(listChanged = false)
                )
            )
        )

        server.addTool(
            name = TOOL_PING,
            description = "检查 HyperEnhanced 本机 MCP 服务连通状态与端口信息。",
            inputSchema = ToolSchema()
        ) { _ ->
            jsonOk(
                buildJsonObject {
                    put("status", "ok")
                    put("server", XiaoAiMcpConfig.SERVER_NAME)
                    put("version", XiaoAiMcpConfig.SERVER_VERSION)
                    put("port", actualPort() ?: port)
                    put("timestampMs", System.currentTimeMillis())
                }.toString()
            )
        }

        server.addTool(
            name = TOOL_LIST_MUSIC_APPS,
            description = "列出本机可供超级小爱路由的第三方/本地音乐播放器。",
            inputSchema = ToolSchema()
        ) { _ ->
            runToolSafely(TOOL_LIST_MUSIC_APPS) {
                val apps = toolProvider.listMusicApps()
                val arr = JsonArray(
                    apps.map { item ->
                        buildJsonObject {
                            put("packageName", item.packageName)
                            put("label", item.label)
                            put("versionName", item.versionName)
                            put("autoDetected", item.autoDetected)
                        }
                    }
                )
                buildJsonObject {
                    put("count", apps.size)
                    put("apps", arr)
                }.toString()
            }
        }

        server.addTool(
            name = TOOL_PLAY_MUSIC,
            description = "在本地自定义音乐播放器中搜索并播放歌曲、歌手或关键词；若未提供搜索词则续播。",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    putJsonObject("query") {
                        put("type", "string")
                        put("description", "综合搜索关键词（可选）")
                    }
                    putJsonObject("song") {
                        put("type", "string")
                        put("description", "歌曲名（可选）")
                    }
                    putJsonObject("artist") {
                        put("type", "string")
                        put("description", "歌手名（可选）")
                    }
                    putJsonObject("packageName") {
                        put("type", "string")
                        put("description", "目标播放器包名（可选，留空自动选择首个可用播放器）")
                    }
                }
            )
        ) { request ->
            runToolSafely(TOOL_PLAY_MUSIC) {
                val args = request.arguments
                val query = args.optString("query")
                val song = args.optString("song")
                val artist = args.optString("artist")
                val targetPkg = args.optString("packageName").ifBlank { null }
                val outcome = if (query.isBlank() && song.isBlank() && artist.isBlank()) {
                    toolProvider.resumeMusic(targetPkg)
                } else {
                    toolProvider.playMusic(query, song, artist, targetPkg)
                }
                outcome.toJsonString()
            }
        }

        server.addTool(
            name = TOOL_RESUME_MUSIC,
            description = "继续播放/唤醒本地自定义音乐播放器。",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    putJsonObject("packageName") {
                        put("type", "string")
                        put("description", "目标播放器包名（可选，留空自动选择首个可用播放器）")
                    }
                }
            )
        ) { request ->
            runToolSafely(TOOL_RESUME_MUSIC) {
                val targetPkg = request.arguments.optString("packageName").ifBlank { null }
                toolProvider.resumeMusic(targetPkg).toJsonString()
            }
        }

        server.addTool(
            name = TOOL_GET_SCHEDULE,
            description = "查询指定偏移日期的课程表（dayOffset: 0=今天，1=明天，范围 -1..7）。",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    putJsonObject("dayOffset") {
                        put("type", "integer")
                        put("description", "相对今天的日期偏移，0 为今天，1 为明天（默认 0，范围 -1..7）")
                    }
                }
            )
        ) { request ->
            runToolSafely(TOOL_GET_SCHEDULE) {
                val dayOffset = (request.arguments.optInt("dayOffset") ?: 0).coerceIn(-1, 7)
                val courses = toolProvider.getScheduleForDay(dayOffset)
                buildJsonObject {
                    put("dayOffset", dayOffset)
                    put("count", courses.size)
                    put("courses", JsonArray(courses.map { it.toJsonObject() }))
                }.toString()
            }
        }

        server.addTool(
            name = TOOL_GET_NEXT_CLASS,
            description = "查询下一节即将开始或正在进行的课程。",
            inputSchema = ToolSchema()
        ) { _ ->
            runToolSafely(TOOL_GET_NEXT_CLASS) {
                val next = toolProvider.getNextClass()
                buildJsonObject {
                    put("hasNextClass", next != null)
                    if (next != null) {
                        put("course", next.toJsonObject())
                    }
                }.toString()
            }
        }

        server.addTool(
            name = TOOL_GET_ALARM_STATUS,
            description = "查询早课/午休智能起床闹钟及上课倒计时提醒的配置与最近同步状态。",
            inputSchema = ToolSchema()
        ) { _ ->
            runToolSafely(TOOL_GET_ALARM_STATUS) {
                toolProvider.getAlarmStatus().toJsonString()
            }
        }

        server.addTool(
            name = TOOL_UPDATE_CLASS_ALARM,
            description = "调整早课/午休智能闹钟与上课倒计时提醒的开关或提前分钟数（5..120）。",
            inputSchema = ToolSchema(
                properties = buildJsonObject {
                    putJsonObject("morningEnabled") { put("type", "boolean") }
                    putJsonObject("morningLeadMinutes") { put("type", "integer") }
                    putJsonObject("noonEnabled") { put("type", "boolean") }
                    putJsonObject("noonLeadMinutes") { put("type", "integer") }
                    putJsonObject("countdownEnabled") { put("type", "boolean") }
                    putJsonObject("countdownLeadMinutes") { put("type", "integer") }
                }
            )
        ) { request ->
            runToolSafely(TOOL_UPDATE_CLASS_ALARM) {
                val args = request.arguments
                val patch = McpAlarmPatch(
                    morningEnabled = args.optBoolean("morningEnabled"),
                    morningLeadMinutes = args.optInt("morningLeadMinutes")?.coerceIn(MIN_LEAD_MIN, MAX_LEAD_MIN),
                    noonEnabled = args.optBoolean("noonEnabled"),
                    noonLeadMinutes = args.optInt("noonLeadMinutes")?.coerceIn(MIN_LEAD_MIN, MAX_LEAD_MIN),
                    countdownEnabled = args.optBoolean("countdownEnabled"),
                    countdownLeadMinutes = args.optInt("countdownLeadMinutes")?.coerceIn(MIN_LEAD_MIN, MAX_LEAD_MIN)
                )
                toolProvider.updateAlarmConfig(patch).toJsonString()
            }
        }

        return server
    }

    private inline fun runToolSafely(toolName: String, block: () -> String): CallToolResult {
        return try {
            jsonOk(block())
        } catch (t: Throwable) {
            HyperLog.e(TAG, "$toolName failed: ${t.message}", t)
            CallToolResult(
                content = listOf(
                    TextContent(
                        text = buildJsonObject {
                            put("error", t.message ?: t.javaClass.simpleName)
                        }.toString()
                    )
                ),
                isError = true
            )
        }
    }

    private fun jsonOk(text: String): CallToolResult =
        CallToolResult(content = listOf(TextContent(text = text)))

    private fun JsonObject?.optString(key: String): String =
        (this?.get(key) as? JsonPrimitive)?.content?.trim().orEmpty()

    private fun JsonObject?.optInt(key: String): Int? =
        (this?.get(key) as? JsonPrimitive)?.intOrNull

    private fun JsonObject?.optBoolean(key: String): Boolean? =
        (this?.get(key) as? JsonPrimitive)?.booleanOrNull

    private fun McpMusicPlayOutcome.toJsonString(): String = buildJsonObject {
        put("dispatched", dispatched)
        put("targetPackage", targetPackage)
        put("strategy", strategy)
        put("message", message)
    }.toString()

    private fun McpCourseItem.toJsonObject(): JsonObject = buildJsonObject {
        put("title", title)
        put("location", location)
        put("teacher", teacher)
        put("startTime", startTime)
        put("endTime", endTime)
        put("dayOfWeek", dayOfWeek)
        if (startEpochMillis > 0L) put("startEpochMillis", startEpochMillis)
        if (endEpochMillis > 0L) put("endEpochMillis", endEpochMillis)
    }

    private fun McpAlarmStatus.toJsonString(): String = buildJsonObject {
        put("morningEnabled", morningEnabled)
        put("morningLeadMinutes", morningLeadMinutes)
        put("noonEnabled", noonEnabled)
        put("noonLeadMinutes", noonLeadMinutes)
        put("countdownEnabled", countdownEnabled)
        put("countdownLeadMinutes", countdownLeadMinutes)
        put("lastSyncedMorning", lastSyncedMorning)
        put("lastSyncedNoon", lastSyncedNoon)
        put("lastSyncSummary", lastSyncSummary)
    }.toString()

    companion object {
        private const val TAG = "XiaoAiMcpServer"
        private const val MIN_LEAD_MIN = 5
        private const val MAX_LEAD_MIN = 120

        internal fun isAllowedLoopbackHost(hostHeader: String): Boolean {
            val h = hostHeader.trim().lowercase()
            if (h.isEmpty()) return true
            val hostOnly = if (h.startsWith("[")) {
                h.substringBefore(']').plus("]")
            } else {
                h.substringBefore(':')
            }
            return hostOnly == "127.0.0.1" || hostOnly == "localhost" || hostOnly == "[::1]"
        }

        internal fun isAllowedLoopbackOrigin(originHeader: String): Boolean {
            val origin = originHeader.trim().lowercase()
            if (origin.isEmpty()) return true
            val uri = runCatching { java.net.URI(origin) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase() ?: return false
            return host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"
        }

        const val TOOL_PING = "ping"
        const val TOOL_LIST_MUSIC_APPS = "list_music_apps"
        const val TOOL_PLAY_MUSIC = "play_music"
        const val TOOL_RESUME_MUSIC = "resume_music"
        const val TOOL_GET_SCHEDULE = "get_schedule"
        const val TOOL_GET_NEXT_CLASS = "get_next_class"
        const val TOOL_GET_ALARM_STATUS = "get_alarm_status"
        const val TOOL_UPDATE_CLASS_ALARM = "update_class_alarm"
    }
}
