package com.hyper.enhanced.bilibili

import com.hyper.enhanced.contract.HookConfigKeys

/**
 * Constants and JSON configuration keys for the Bilibili ad-purifier Hook module.
 *
 * Clean, lightweight GPL-3.0-or-later original implementation covering high-value
 * commercial ad surfaces only (no region unlocking, no AI/text filtering).
 */
object BilibiliConstants {
    const val PKG_BILIBILI = "tv.danmaku.bili"

    // Standalone counterpart module packages (for conflict detection)
    const val PKG_BILIBILI_INNOCENT_LAB_STANDALONE = "com.Bilibili_Innocent_Lab.xposedmodule"
    const val PKG_FUCKBILIADS_STANDALONE = "io.github.fesht377.biliads"
    const val PKG_BILIROAMING_STANDALONE = "me.iacn.biliroaming"

    const val PLUGIN_ID = "bilibili"
    const val UNIT_ID = "bilibili_purifier"

    const val CONFIG_FILE_NAME = HookConfigKeys.HOOK_CONFIG_FILENAME
    const val DEXKIT_CACHE_NAMESPACE = "bilibili_purifier_dexkit"

    // Three-layer gate keys (must stay 1:1 with HostCatalogRegistry.HookJsonKeys)
    const val KEY_GLOBAL_ENABLED = HookConfigKeys.KEY_GLOBAL_ENABLED
    const val KEY_MASTER_ENABLED = "bilibiliMasterEnabled"

    // Phase-1 four high-value commercial ad surfaces
    const val KEY_REMOVE_SPLASH_ADS = "bilibiliRemoveSplashAds"
    const val KEY_REMOVE_FEED_ADS = "bilibiliRemoveFeedAds"
    const val KEY_REMOVE_DYNAMIC_SEARCH_ADS = "bilibiliRemoveDynamicSearchAds"
    const val KEY_REMOVE_PLAYER_DETAIL_ADS = "bilibiliRemovePlayerDetailAds"

    const val AUDITED_VERSION_LABEL = "7.x ~ 8.x（协议结构自适应）"
}
