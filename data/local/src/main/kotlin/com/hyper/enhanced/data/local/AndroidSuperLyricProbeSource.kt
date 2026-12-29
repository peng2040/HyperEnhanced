package com.hyper.enhanced.data.local

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import com.hchen.superlyricapi.SuperLyric
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.SuperLyricApiAppItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.SuperLyricProbeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Serializable

/**
 * Encapsulates `com.hchen.superlyricapi.SuperLyric` behind the pure :data:api
 * [SuperLyricProbeSource] contract so :ui:* carries zero superlyricapi dependency.
 */
class AndroidSuperLyricProbeSource(
    private val context: Context
) : SuperLyricProbeSource {

    override suspend fun probe(): SuperLyricProbeSnapshot = withContext(Dispatchers.IO) {
        val apiApps = scanSuperLyricApiApps(context.packageManager, context.packageName)
        runCatching {
            val available = SuperLyric.isAvailable()
            if (!available) {
                return@runCatching SuperLyricProbeSnapshot(
                    online = false,
                    title = "歌词服务未就绪",
                    summary = "请在 LSPosed 勾选 system 作用域并冷重启手机（点击重新检测）",
                    apiApps = apiApps
                )
            }
            val apiVersion = runCatching { SuperLyric.serverApiVersion() }.getOrDefault(0)
            val latest = runCatching { SuperLyric.receiver().latest() }.getOrNull()
            val lastStop = if (latest == null) {
                runCatching { SuperLyric.receiver().lastStop() }.getOrNull()
            } else null

            val trackTitle = latest?.lyric?.title?.ifBlank { "未知曲目" }
            val lineCount = latest?.lyric?.lineCount ?: 0
            val publisher = latest?.publisher?.takeIf { it.isNotBlank() }
            val sessionText = when {
                latest != null -> "当前曲目：$trackTitle · $lineCount 行 · ${publisher ?: "未知源"}"
                lastStop != null -> "当前无在播歌词（上次会话已结束）"
                else -> "服务空闲 · 暂无曲目推送"
            }
            if (apiVersion > 0) {
                SuperLyricProbeSnapshot(
                    online = true,
                    title = "歌词服务在线 · API v$apiVersion",
                    summary = "$sessionText（点击重新检测）",
                    apiVersion = apiVersion,
                    currentTrackTitle = trackTitle,
                    currentLineCount = lineCount,
                    currentPublisher = publisher,
                    apiApps = apiApps
                )
            } else {
                SuperLyricProbeSnapshot(
                    online = true,
                    title = "歌词服务在线 · 兼容 3.x",
                    summary = "$sessionText（点击重新检测）",
                    apiVersion = 0,
                    currentTrackTitle = trackTitle,
                    currentLineCount = lineCount,
                    currentPublisher = publisher,
                    apiApps = apiApps
                )
            }
        }.getOrElse { t ->
            SuperLyricProbeSnapshot(
                online = false,
                title = "状态探测异常",
                summary = t.message ?: t.javaClass.simpleName,
                apiApps = apiApps
            )
        }
    }

    private fun scanSuperLyricApiApps(
        pm: PackageManager,
        selfPackage: String
    ): List<SuperLyricApiAppItem> = runCatching {
        val flags = PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
        pm.getInstalledApplications(flags).mapNotNull { info ->
            val pkg = info.packageName
            if (pkg == selfPackage || pkg == HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE) {
                return@mapNotNull null
            }
            val meta = info.metaData ?: return@mapNotNull null
            if (!readMetaBoolean(meta, "superlyricapi")) return@mapNotNull null
            val ver = readMetaInt(meta, "superlyricapi_version_code")
            val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg)
            SuperLyricApiAppItem(packageName = pkg, label = label, apiVersion = ver)
        }.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    private fun readMetaBoolean(meta: Bundle, key: String): Boolean {
        val raw = meta.getSerializable(key, Serializable::class.java) ?: return false
        return when (raw) {
            is Boolean -> raw
            is String -> raw.trim().equals("true", ignoreCase = true)
            is Number -> raw.toInt() != 0
            else -> false
        }
    }

    private fun readMetaInt(meta: Bundle, key: String): Int {
        val raw = meta.getSerializable(key, Serializable::class.java) ?: return 0
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: 0
            else -> 0
        }
    }
}
