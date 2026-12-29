package com.hyper.enhanced.bilibili

import org.json.JSONObject

/**
 * Three-layer gated configuration snapshot for Bilibili ad purifier.
 */
data class BilibiliConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val removeSplashAds: Boolean = true,
    val removeFeedAds: Boolean = true,
    val removeDynamicSearchAds: Boolean = true,
    val removePlayerDetailAds: Boolean = true
) {
    val isMasterActive: Boolean get() = globalEnabled && masterEnabled

    val effectiveRemoveSplashAds: Boolean get() = isMasterActive && removeSplashAds
    val effectiveRemoveFeedAds: Boolean get() = isMasterActive && removeFeedAds
    val effectiveRemoveDynamicSearchAds: Boolean get() = isMasterActive && removeDynamicSearchAds
    val effectiveRemovePlayerDetailAds: Boolean get() = isMasterActive && removePlayerDetailAds

    val hasAnyActiveFeature: Boolean
        get() = effectiveRemoveSplashAds ||
            effectiveRemoveFeedAds ||
            effectiveRemoveDynamicSearchAds ||
            effectiveRemovePlayerDetailAds

    val needsMossGrpcPipeline: Boolean
        get() = effectiveRemoveSplashAds ||
            effectiveRemoveDynamicSearchAds ||
            effectiveRemovePlayerDetailAds
}

object BilibiliConfigParser {
    fun parse(raw: String?): BilibiliConfig {
        if (raw.isNullOrBlank()) return BilibiliConfig()
        return runCatching {
            parseJson(JSONObject(raw))
        }.getOrDefault(BilibiliConfig())
    }

    fun parseJson(json: JSONObject): BilibiliConfig = BilibiliConfig(
        globalEnabled = json.optBoolean(BilibiliConstants.KEY_GLOBAL_ENABLED, true),
        masterEnabled = json.optBoolean(BilibiliConstants.KEY_MASTER_ENABLED, true),
        removeSplashAds = json.optBoolean(BilibiliConstants.KEY_REMOVE_SPLASH_ADS, true),
        removeFeedAds = json.optBoolean(BilibiliConstants.KEY_REMOVE_FEED_ADS, true),
        removeDynamicSearchAds = json.optBoolean(BilibiliConstants.KEY_REMOVE_DYNAMIC_SEARCH_ADS, true),
        removePlayerDetailAds = json.optBoolean(BilibiliConstants.KEY_REMOVE_PLAYER_DETAIL_ADS, true)
    )
}
