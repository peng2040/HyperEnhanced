package com.hyper.enhanced.coolapk

import io.github.yylsping.coolapkpurifier.CoolapkPurifierBridge
import org.json.JSONObject

/**
 * Three-layer gated configuration snapshot for CoolApk purifier.
 *
 * Defaults match upstream `yylsping/coolapk-purifier` v2.11.0 safe defaults:
 * core ads (splash, feed sponsor, reply sponsor) enabled; optional UI / ranking /
 * self-update / bottom-nav customization disabled by default.
 */
data class CoolApkConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val removeSplashAds: Boolean = true,
    val removeFeedSponsor: Boolean = true,
    val removeReplySponsor: Boolean = true,
    val removeDetailSponsor: Boolean = false,
    val removeRelatedData: Boolean = false,
    val removeSameTopicFeed: Boolean = false,
    val removeTopicDeviceRecommend: Boolean = false,
    val removeAutoComment: Boolean = false,
    val removeSearchHotWords: Boolean = false,
    val removeSearchHotRankings: Boolean = false,
    val blockSelfUpdate: Boolean = false,
    val hiddenBottomNavMask: Int = 0
) {
    val isMasterActive: Boolean get() = globalEnabled && masterEnabled

    val effectiveRemoveSplashAds: Boolean get() = isMasterActive && removeSplashAds
    val effectiveRemoveFeedSponsor: Boolean get() = isMasterActive && removeFeedSponsor
    val effectiveRemoveReplySponsor: Boolean get() = isMasterActive && removeReplySponsor
    val effectiveRemoveDetailSponsor: Boolean get() = isMasterActive && removeDetailSponsor
    val effectiveRemoveRelatedData: Boolean get() = isMasterActive && removeRelatedData
    val effectiveRemoveSameTopicFeed: Boolean get() = isMasterActive && removeSameTopicFeed
    val effectiveRemoveTopicDeviceRecommend: Boolean get() = isMasterActive && removeTopicDeviceRecommend
    val effectiveRemoveAutoComment: Boolean get() = isMasterActive && removeAutoComment
    val effectiveRemoveSearchHotWords: Boolean get() = isMasterActive && removeSearchHotWords
    val effectiveRemoveSearchHotRankings: Boolean get() = isMasterActive && removeSearchHotRankings
    val effectiveBlockSelfUpdate: Boolean get() = isMasterActive && blockSelfUpdate

    val effectiveHiddenBottomNavMask: Int
        get() = if (isMasterActive) sanitizeBottomNavMask(hiddenBottomNavMask) else 0

    val hasAnyActiveFeature: Boolean
        get() = effectiveRemoveSplashAds ||
            effectiveRemoveFeedSponsor ||
            effectiveRemoveReplySponsor ||
            effectiveRemoveDetailSponsor ||
            effectiveRemoveRelatedData ||
            effectiveRemoveSameTopicFeed ||
            effectiveRemoveTopicDeviceRecommend ||
            effectiveRemoveAutoComment ||
            effectiveRemoveSearchHotWords ||
            effectiveRemoveSearchHotRankings ||
            effectiveBlockSelfUpdate ||
            effectiveHiddenBottomNavMask != 0

    companion object {
        fun sanitizeBottomNavMask(mask: Int): Int =
            if (CoolapkPurifierBridge.isValidBottomNavigationMask(mask)) mask else 0
    }
}

object CoolApkConfigParser {
    fun parse(raw: String?): CoolApkConfig {
        if (raw.isNullOrBlank()) return CoolApkConfig()
        return runCatching {
            parseJson(JSONObject(raw))
        }.getOrDefault(CoolApkConfig())
    }

    fun parseJson(json: JSONObject): CoolApkConfig {
        val rawMask = json.optInt(CoolApkConstants.KEY_HIDDEN_BOTTOM_NAV_MASK, 0)
        return CoolApkConfig(
            globalEnabled = json.optBoolean(CoolApkConstants.KEY_GLOBAL_ENABLED, true),
            masterEnabled = json.optBoolean(CoolApkConstants.KEY_MASTER_ENABLED, true),
            removeSplashAds = json.optBoolean(CoolApkConstants.KEY_REMOVE_SPLASH_ADS, true),
            removeFeedSponsor = json.optBoolean(CoolApkConstants.KEY_REMOVE_FEED_SPONSOR, true),
            removeReplySponsor = json.optBoolean(CoolApkConstants.KEY_REMOVE_REPLY_SPONSOR, true),
            removeDetailSponsor = json.optBoolean(CoolApkConstants.KEY_REMOVE_DETAIL_SPONSOR, false),
            removeRelatedData = json.optBoolean(CoolApkConstants.KEY_REMOVE_RELATED_DATA, false),
            removeSameTopicFeed = json.optBoolean(CoolApkConstants.KEY_REMOVE_SAME_TOPIC_FEED, false),
            removeTopicDeviceRecommend = json.optBoolean(
                CoolApkConstants.KEY_REMOVE_TOPIC_DEVICE_RECOMMEND,
                false
            ),
            removeAutoComment = json.optBoolean(CoolApkConstants.KEY_REMOVE_AUTO_COMMENT, false),
            removeSearchHotWords = json.optBoolean(CoolApkConstants.KEY_REMOVE_SEARCH_HOT_WORDS, false),
            removeSearchHotRankings = json.optBoolean(
                CoolApkConstants.KEY_REMOVE_SEARCH_HOT_RANKINGS,
                false
            ),
            blockSelfUpdate = json.optBoolean(CoolApkConstants.KEY_BLOCK_SELF_UPDATE, false),
            hiddenBottomNavMask = CoolApkConfig.sanitizeBottomNavMask(rawMask)
        )
    }

    /**
     * Translates HyperEnhanced's gated [CoolApkConfig] into upstream `PurifierConfig`
     * schema-2 JSON bytes consumed by `CoolapkPurifierBridge`.
     */
    fun toUpstreamPurifierJsonBytes(config: CoolApkConfig): ByteArray {
        val options = JSONObject()
            .put("remove_splash_ads", config.effectiveRemoveSplashAds)
            .put("remove_feed_sponsor", config.effectiveRemoveFeedSponsor)
            .put("remove_reply_sponsor", config.effectiveRemoveReplySponsor)
            .put("remove_auto_comment", config.effectiveRemoveAutoComment)
            .put("remove_topic_device_recommend", config.effectiveRemoveTopicDeviceRecommend)
            .put("remove_related_data", config.effectiveRemoveRelatedData)
            .put("remove_same_topic_feed", config.effectiveRemoveSameTopicFeed)
            .put("remove_detail_sponsor", config.effectiveRemoveDetailSponsor)
            .put("remove_search_hot_words", config.effectiveRemoveSearchHotWords)
            .put("remove_search_hot_rankings", config.effectiveRemoveSearchHotRankings)
            .put("block_self_update", config.effectiveBlockSelfUpdate)

        val root = JSONObject()
            .put("schema", 2)
            .put("revision", 1L)
            .put("pendingAdaptation", "none")
            .put("hiddenBottomNavigationItems", config.effectiveHiddenBottomNavMask)
            .put("options", options)

        return root.toString().toByteArray(Charsets.UTF_8)
    }
}
