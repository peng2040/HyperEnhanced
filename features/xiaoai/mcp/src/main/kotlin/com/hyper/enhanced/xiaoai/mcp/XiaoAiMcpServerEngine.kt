package com.hyper.enhanced.xiaoai.mcp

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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest

data class McpMusicAppItem(
    val packageName: String,
    val label: String,
    val versionName: String,
    val autoDetected: Boolean
)

/**
 * Local loopback MCP Streamable HTTP server powered by the official MCP Kotlin SDK + Ktor CIO.
 * Always binds to `127.0.0.1` and enforces constant-time Bearer token verification.
 */
class XiaoAiMcpServerEngine(
    private val port: Int = XiaoAiMcpConfig.FIXED_PORT,
    private val bearerToken: String,
    private val host: String = XiaoAiMcpConfig.DEFAULT_HOST,
    private val endpointPath: String = XiaoAiMcpConfig.ENDPOINT_PATH,
    private val listMusicAppsProvider: () -> List<McpMusicAppItem> = { emptyList() }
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
            val payload = buildJsonObject {
                put("status", "ok")
                put("server", XiaoAiMcpConfig.SERVER_NAME)
                put("version", XiaoAiMcpConfig.SERVER_VERSION)
                put("port", actualPort() ?: port)
                put("timestampMs", System.currentTimeMillis())
            }
            CallToolResult(content = listOf(TextContent(text = payload.toString())))
        }

        server.addTool(
            name = TOOL_LIST_MUSIC_APPS,
            description = "列出本机可供超级小爱路由的第三方/本地音乐播放器。",
            inputSchema = ToolSchema()
        ) { _ ->
            val apps = try {
                listMusicAppsProvider()
            } catch (t: Throwable) {
                HyperLog.e(TAG, "list_music_apps failed: ${t.message}", t)
                return@addTool CallToolResult(
                    content = listOf(TextContent(text = """{"error":"${t.message.orEmpty()}"}""")),
                    isError = true
                )
            }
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
            val payload = buildJsonObject {
                put("count", apps.size)
                put("apps", arr)
            }
            CallToolResult(content = listOf(TextContent(text = payload.toString())))
        }

        return server
    }

    companion object {
        private const val TAG = "XiaoAiMcpServer"
        const val TOOL_PING = "ping"
        const val TOOL_LIST_MUSIC_APPS = "list_music_apps"
    }
}
