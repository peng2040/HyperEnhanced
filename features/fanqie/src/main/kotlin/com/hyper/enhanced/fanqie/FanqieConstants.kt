package com.hyper.enhanced.fanqie

object FanqieConstants {
    const val PKG_FANQIE = "com.dragon.read"
    const val PKG_STANDALONE = "dev.operit.fanqiehook"

    const val CONFIG_FILE_NAME = "hyper_enhanced_hook_config.json"
    const val STATUS_FILE_NAME = "hyper_enhanced_hook_status.json"
    const val LOG_FILE_NAME = "hyper_enhanced_fanqie.log"

    const val KEY_GLOBAL_ENABLED = "globalEnabled"
    const val KEY_MASTER_ENABLED = "fanqieMasterEnabled"
    const val KEY_BLOCK_ADS = "fanqieBlockAds"
    const val KEY_PURIFY_UI = "fanqiePurifyUi"
    const val KEY_UNLOCK_LOCAL_VIP = "fanqieUnlockLocalVip"
    const val KEY_ANTI_DETECT = "fanqieAntiDetect"

    val AUDITED_VERSION_CODES: Set<Long> = setOf(
        73532L,
        73718L,
        73732L,
        73917L,
        73967L,
        73932L,
        74132L,
        74332L,
        74532L
    )
}
