package com.hyper.enhanced

import com.hyper.enhanced.data.api.HmaOssBackupEntry
import com.hyper.enhanced.data.api.HmaOssConfigCodec
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.HmaOssStateView
import com.hyper.enhanced.platform.rootapi.HmaOssConfigPort

internal data class HmaOssOpOutcome(
    val ok: Boolean,
    val message: String,
    val state: HmaOssStateView
)

internal class HmaOssController(
    private val port: HmaOssConfigPort
) {
    suspend fun refreshState(appInstalled: Boolean): HmaOssStateView {
        val res = port.readHmaOssState()
        if (!res.isSuccess) {
            return HmaOssStateView(
                probed = true,
                appInstalled = appInstalled,
                lastError = res.outputText.ifBlank { "读取 HMA-OSS 状态失败（请检查 Root 权限）" }
            )
        }
        return parseState(res.stdout, appInstalled)
    }

    suspend fun saveConfig(
        config: HmaOssConfigModel,
        appInstalled: Boolean,
        createBackup: Boolean = true
    ): HmaOssOpOutcome {
        val encoded = runCatching { HmaOssConfigCodec.encodeConfig(config) }.getOrElse { err ->
            val current = refreshState(appInstalled)
            return HmaOssOpOutcome(
                ok = false,
                message = "配置编码失败：${err.message.orEmpty()}",
                state = current.copy(lastError = err.message)
            )
        }

        val writeRes = port.writeHmaOssConfig(content = encoded, createBackup = createBackup)
        val refreshed = refreshState(appInstalled)
        if (!writeRes.isSuccess) {
            val detail = when {
                writeRes.stderr.any { it.contains("HMA_RUNTIME_DIR_MISSING") } ->
                    "未找到 HMA-OSS 运行时目录，请确认已刷入 hma_oss_zygisk 并重启手机"
                else -> writeRes.outputText.ifBlank { "写入 HMA-OSS 配置失败" }
            }
            return HmaOssOpOutcome(ok = false, message = detail, state = refreshed.copy(lastError = detail))
        }
        return HmaOssOpOutcome(
            ok = true,
            message = "已写入并触发 HMA-OSS 热重载（已自动备份）",
            state = refreshed
        )
    }

    suspend fun restoreBackup(
        backupName: String,
        appInstalled: Boolean
    ): HmaOssOpOutcome {
        val res = port.restoreHmaOssBackup(backupName)
        val refreshed = refreshState(appInstalled)
        if (!res.isSuccess) {
            val detail = res.outputText.ifBlank { "恢复备份失败" }
            return HmaOssOpOutcome(ok = false, message = detail, state = refreshed.copy(lastError = detail))
        }
        return HmaOssOpOutcome(
            ok = true,
            message = "已恢复备份 $backupName 并触发热重载",
            state = refreshed
        )
    }

    private fun parseState(lines: List<String>, appInstalled: Boolean): HmaOssStateView {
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

        val modPropLines = sections["MOD_PROP"].orEmpty()
        var moduleInstalled = false
        var moduleVersion = ""
        for (line in modPropLines) {
            if (line.startsWith("id=")) moduleInstalled = true
            if (line.startsWith("version=")) moduleVersion = line.removePrefix("version=").trim()
        }

        val runtimeDir = sections["RUNTIME_DIR"].orEmpty()
            .firstOrNull { it.isNotBlank() }?.trim().orEmpty()

        val statusRaw = sections["STATUS_JSON"].orEmpty().joinToString("\n").trim()
        val (workMode, managerUid) = HmaOssConfigCodec.parseStatus(statusRaw)

        val presetRaw = sections["PRESET_JSON"].orEmpty().joinToString("\n").trim()
        val presets = HmaOssConfigCodec.parsePresetCache(presetRaw)

        val configRaw = sections["CONFIG_JSON"].orEmpty().joinToString("\n").trim()
        val parsedConfigResult = if (configRaw.isNotEmpty()) {
            HmaOssConfigCodec.parseConfig(configRaw)
        } else {
            null
        }
        val configPresent = parsedConfigResult?.isSuccess == true
        val configModel = parsedConfigResult?.getOrNull() ?: HmaOssConfigModel()
        val parseError = parsedConfigResult?.exceptionOrNull()?.let {
            "现有 config.json 解析失败：${it.message.orEmpty()}"
        }

        val backups = sections["BACKUPS"].orEmpty().mapNotNull { row ->
            val parts = row.split('|')
            if (parts.size < 3) return@mapNotNull null
            val name = parts[0].trim()
            if (name.isEmpty()) return@mapNotNull null
            HmaOssBackupEntry(
                fileName = name,
                sizeBytes = parts[1].toLongOrNull() ?: 0L,
                modifiedEpochSec = parts[2].toLongOrNull() ?: 0L
            )
        }

        return HmaOssStateView(
            loading = false,
            isBusy = false,
            probed = true,
            moduleInstalled = moduleInstalled,
            moduleVersion = moduleVersion,
            appInstalled = appInstalled,
            workMode = workMode,
            managerUid = managerUid,
            runtimeDir = runtimeDir,
            configPresent = configPresent,
            config = configModel,
            presets = presets,
            backups = backups,
            lastError = parseError
        )
    }
}
