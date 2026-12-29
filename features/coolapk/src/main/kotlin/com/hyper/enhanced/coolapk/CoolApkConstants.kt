package com.hyper.enhanced.coolapk

import com.hyper.enhanced.contract.HookConfigKeys

/**
 * Constants and JSON configuration keys for the CoolApk ad-purifier Hook module.
 *
 * Upstream core ported from `yylsping/coolapk-purifier` (v2.11.0, MIT License).
 */
object CoolApkConstants {
    const val PKG_COOLAPK = "com.coolapk.market"
    const val PKG_COOLAPK_PURIFIER_STANDALONE = "io.github.yylsping.coolapkpurifier"

    const val PLUGIN_ID = "coolapk"
    const val UNIT_ID = "coolapk_purifier"

    const val CONFIG_FILE_NAME = HookConfigKeys.HOOK_CONFIG_FILENAME
    const val STATUS_FILE_NAME = HookConfigKeys.HOOK_STATUS_FILENAME

    // Three-layer gate keys (must stay 1:1 with HostCatalogRegistry.HookJsonKeys)
    const val KEY_GLOBAL_ENABLED = HookConfigKeys.KEY_GLOBAL_ENABLED
    const val KEY_MASTER_ENABLED = "coolapkMasterEnabled"

    // Sub-feature keys (aligned 1:1 with CoolapkPurifier v2.11.0 12 features)
    const val KEY_REMOVE_SPLASH_ADS = "coolapkRemoveSplashAds"
    const val KEY_REMOVE_FEED_SPONSOR = "coolapkRemoveFeedSponsor"
    const val KEY_REMOVE_REPLY_SPONSOR = "coolapkRemoveReplySponsor"
    const val KEY_REMOVE_DETAIL_SPONSOR = "coolapkRemoveDetailSponsor"
    const val KEY_REMOVE_RELATED_DATA = "coolapkRemoveRelatedData"
    const val KEY_REMOVE_SAME_TOPIC_FEED = "coolapkRemoveSameTopicFeed"
    const val KEY_REMOVE_TOPIC_DEVICE_RECOMMEND = "coolapkRemoveTopicDeviceRecommend"
    const val KEY_REMOVE_AUTO_COMMENT = "coolapkRemoveAutoComment"
    const val KEY_REMOVE_SEARCH_HOT_WORDS = "coolapkRemoveSearchHotWords"
    const val KEY_REMOVE_SEARCH_HOT_RANKINGS = "coolapkRemoveSearchHotRankings"
    const val KEY_BLOCK_SELF_UPDATE = "coolapkBlockSelfUpdate"
    const val KEY_HIDDEN_BOTTOM_NAV_MASK = "coolapkHiddenBottomNavMask"

    // Bottom navigation item bitmask constants (matching BottomNavigationSelection.Item)
    const val NAV_BIT_HOME = 1 shl 0       // 1 - 首页 (page)
    const val NAV_BIT_DIGITAL = 1 shl 1    // 2 - 数码 (page)
    const val NAV_BIT_POST = 1 shl 2       // 4 - 发布 (action button, not a page)
    const val NAV_BIT_DISCOVERY = 1 shl 3  // 8 - 发现 (page)
    const val NAV_BIT_MINE = 1 shl 4       // 16 - 我的 (page)
    const val NAV_ALL_BITS = 31
    const val NAV_PAGE_BITS = 27           // HOME | DIGITAL | DISCOVERY | MINE

    /** Audited CoolApk version codes covered by bundled `coolapk_target_manifest.json`. */
    val AUDITED_VERSION_CODES: Set<Long> = setOf(
        2608212L, // 16.6.1
        2609151L, // 16.6.2
        2609291L, // 16.6.4
        2610162L, // 16.6.5
        2610291L, // 16.7.0
        2611121L, // 16.7.3
        2611261L, // 16.7.4
        2612081L  // 16.7.5
    )

    const val AUDITED_VERSION_LABEL = "16.6.1 ~ 16.7.5"
}
