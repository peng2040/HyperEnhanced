package com.hyper.enhanced

import com.hyper.enhanced.data.api.PifBackupEntry
import com.hyper.enhanced.data.api.PifConfigCodec
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.PifStateView
import com.hyper.enhanced.data.api.PixelBetaCandidate
import com.hyper.enhanced.platform.rootapi.PifConfigPort
import java.net.HttpURLConnection
import java.net.URI

internal data class PifOpOutcome(
    val ok: Boolean,
    val message: String,
    val state: PifStateView
)

internal class PifController(
    private val port: PifConfigPort
) {
    suspend fun refreshState(
        previousCandidates: List<PixelBetaCandidate> = emptyList()
    ): PifStateView {
        val res = port.readPifState()
        if (!res.isSuccess) {
            return PifStateView(
                probed = true,
                fetchedCandidates = previousCandidates,
                lastError = res.outputText.ifBlank { "读取 PIF 状态失败（请检查 Root 权限）" }
            )
        }
        return parseState(res.stdout, previousCandidates)
    }

    suspend fun saveConfig(
        targetPath: String,
        model: PifConfigModel,
        format: PifFormat,
        previousCandidates: List<PixelBetaCandidate> = emptyList(),
        createBackup: Boolean = true
    ): PifOpOutcome {
        val encoded = runCatching { PifConfigCodec.encode(model, format) }.getOrElse { err ->
            val current = refreshState(previousCandidates)
            return PifOpOutcome(
                ok = false,
                message = "PIF 配置编码失败：${err.message.orEmpty()}",
                state = current.copy(lastError = err.message)
            )
        }

        val writeRes = port.writePifConfig(
            targetPath = targetPath,
            content = encoded,
            createBackup = createBackup
        )
        val refreshed = refreshState(previousCandidates)
        if (!writeRes.isSuccess) {
            val detail = writeRes.outputText.ifBlank { "写入 PIF 配置失败" }
            return PifOpOutcome(ok = false, message = detail, state = refreshed.copy(lastError = detail))
        }
        return PifOpOutcome(
            ok = true,
            message = "已写入 $targetPath（已自动备份）",
            state = refreshed
        )
    }

    suspend fun restoreBackup(
        targetPath: String,
        backupName: String,
        previousCandidates: List<PixelBetaCandidate> = emptyList()
    ): PifOpOutcome {
        val res = port.restorePifBackup(targetPath = targetPath, backupName = backupName)
        val refreshed = refreshState(previousCandidates)
        if (!res.isSuccess) {
            val detail = res.outputText.ifBlank { "恢复 PIF 备份失败" }
            return PifOpOutcome(ok = false, message = detail, state = refreshed.copy(lastError = detail))
        }
        return PifOpOutcome(
            ok = true,
            message = "已恢复备份 $backupName 到 $targetPath",
            state = refreshed
        )
    }

    suspend fun restartGmsUnstable(): Pair<Boolean, String> {
        val res = port.restartGmsUnstable()
        return if (res.isSuccess) {
            true to "已请求重启 com.google.android.gms.unstable"
        } else {
            false to (res.outputText.ifBlank { "重启 GMS Unstable 失败" })
        }
    }

    fun fetchLatestPixelBetaCandidates(): Result<List<PixelBetaCandidate>> = runCatching {
        val versionsHtml = httpGet("https://developer.android.com/about/versions")
        val otaPath = PifConfigCodec.extractLatestBetaOtaPagePath(versionsHtml)
            ?: "/about/versions/16/download-ota"
        val otaUrl = if (otaPath.startsWith("http")) otaPath else "https://developer.android.com$otaPath"
        val otaHtml = httpGet(otaUrl)
        val candidates = PifConfigCodec.parseGoogleBetaOtaHtml(otaHtml)
        require(candidates.isNotEmpty()) { "官方页面暂未解析到可用 Pixel Beta 指纹，可改用剪贴板/文件导入" }
        candidates
    }

    private fun httpGet(url: String): String {
        val uri = URI(url)
        require(uri.scheme.equals("https", ignoreCase = true)) { "仅允许 HTTPS 请求：$url" }
        require(uri.host.equals("developer.android.com", ignoreCase = true)) {
            "仅允许访问 developer.android.com：${uri.host}"
        }
        val conn = uri.toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 12_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 HyperEnhanced/1.1"
            )
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location").orEmpty()
                val nextUri = uri.resolve(location)
                require(
                    nextUri.scheme.equals("https", ignoreCase = true) &&
                        nextUri.host.equals("developer.android.com", ignoreCase = true)
                ) { "拒绝跨源重定向：$nextUri" }
                return httpGet(nextUri.toString())
            }
            if (code !in 200..299) {
                error("HTTP $code")
            }
            val maxBytes = 2 * 1024 * 1024
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        error("响应体超过 2MB 上限")
                    }
                    out.write(buffer, 0, read)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }

    private fun parseState(
        lines: List<String>,
        previousCandidates: List<PixelBetaCandidate>
    ): PifStateView {
        val sections = linkedMapOf<String, MutableList<String>>()
        var current = ""
        for (line in lines) {
            if (line.startsWith("===") && line.endsWith("===")) {
                current = line.removeSurrounding("===")
                sections.putIfAbsent(current, mutableListOf())
            } else if (current.isNotEmpty()) {
                sections.getOrPut(current) { mutableListOf() }.add(line)
            }
        }

        val foundPath = sections["TARGET_PATH"].orEmpty()
            .firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val targetPath = foundPath.ifEmpty { PifConfigCodec.DEFAULT_PIF_PROP_PATH }
        val rawContent = sections["CONTENT"].orEmpty().joinToString("\n").trim()

        val parsed = if (rawContent.isNotEmpty()) {
            PifConfigCodec.parseAuto(rawContent)
        } else {
            null
        }
        val pair = parsed?.getOrNull()
        val format = pair?.first ?: PifConfigCodec.formatForPath(targetPath)
        val model = pair?.second ?: PifConfigModel()
        val parseErr = parsed?.exceptionOrNull()?.let {
            "现有 PIF 文件解析失败：${it.message.orEmpty()}"
        }

        val backups = sections["BACKUPS"].orEmpty().mapNotNull { row ->
            val parts = row.split('|')
            if (parts.size < 3) return@mapNotNull null
            val name = parts[0].trim()
            if (name.isEmpty()) return@mapNotNull null
            PifBackupEntry(
                fileName = name,
                sizeBytes = parts[1].toLongOrNull() ?: 0L,
                modifiedEpochSec = parts[2].toLongOrNull() ?: 0L
            )
        }

        return PifStateView(
            loading = false,
            isBusy = false,
            fetchingOnline = false,
            probed = true,
            targetPath = targetPath,
            format = format,
            filePresent = foundPath.isNotEmpty() && rawContent.isNotEmpty(),
            config = model,
            backups = backups,
            fetchedCandidates = previousCandidates,
            lastError = parseErr
        )
    }
}
