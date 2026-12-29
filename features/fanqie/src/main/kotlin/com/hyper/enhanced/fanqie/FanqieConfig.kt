package com.hyper.enhanced.fanqie

import org.json.JSONObject
import java.io.File

data class FanqieConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val blockAds: Boolean = true,
    val purifyUi: Boolean = true,
    val unlockLocalVip: Boolean = true,
    val antiDetect: Boolean = true
) {
    val isMasterActive: Boolean get() = globalEnabled && masterEnabled
    val effectiveBlockAds: Boolean get() = isMasterActive && blockAds
    val effectivePurifyUi: Boolean get() = isMasterActive && purifyUi
    val effectiveUnlockLocalVip: Boolean get() = isMasterActive && unlockLocalVip
    val effectiveAntiDetect: Boolean get() = isMasterActive && antiDetect
    val hasAnyActiveFeature: Boolean
        get() = effectiveBlockAds ||
            effectivePurifyUi ||
            effectiveUnlockLocalVip ||
            effectiveAntiDetect
}

object FanqieConfigParser {
    fun parseJson(json: JSONObject?): FanqieConfig {
        if (json == null) return FanqieConfig()
        return FanqieConfig(
            globalEnabled = json.optBoolean(FanqieConstants.KEY_GLOBAL_ENABLED, true),
            masterEnabled = json.optBoolean(FanqieConstants.KEY_MASTER_ENABLED, true),
            blockAds = json.optBoolean(FanqieConstants.KEY_BLOCK_ADS, true),
            purifyUi = json.optBoolean(FanqieConstants.KEY_PURIFY_UI, true),
            unlockLocalVip = json.optBoolean(FanqieConstants.KEY_UNLOCK_LOCAL_VIP, true),
            antiDetect = json.optBoolean(FanqieConstants.KEY_ANTI_DETECT, true)
        )
    }

    fun parse(raw: String?): FanqieConfig {
        if (raw.isNullOrBlank()) return FanqieConfig()
        return runCatching {
            parseJson(JSONObject(raw))
        }.getOrDefault(FanqieConfig())
    }

    fun loadFromHostDataDir(dataDir: String?): FanqieConfig {
        if (dataDir.isNullOrBlank()) return FanqieConfig()
        val file = File(dataDir, "files/${FanqieConstants.CONFIG_FILE_NAME}")
        if (!file.isFile || !file.canRead()) return FanqieConfig()
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        return parse(raw)
    }
}
