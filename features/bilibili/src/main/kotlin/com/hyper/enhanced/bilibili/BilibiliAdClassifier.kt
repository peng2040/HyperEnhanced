package com.hyper.enhanced.bilibili

import java.util.Locale

/**
 * Pure structural ad classifier for Bilibili payloads.
 *
 * Strict Fail-Open invariants:
 * - Only inspects structured protocol fields (`card_goto`, `card_type`, `is_ad`, `ad_cb`,
 *   `cm_mark`, `creative_id`, protobuf commercial module types).
 * - NEVER matches user-controlled text (titles, descriptions, author names, comments)
 *   with broad keyword regexes.
 * - Organic items sitting in recyclable `is_ad_loc` ad slots (without actual creative/adCb)
 *   are ALWAYS preserved.
 * - Missing, null, or unrecognized fields default to `false` (keep native content).
 */
object BilibiliAdClassifier {

    val COMMERCIAL_SPLASH_TYPES: Set<String> = setOf(
        "ad",
        "ad_splash",
        "commercial",
        "cm_splash",
        "brand_ad",
        "topview"
    )

    val COMMERCIAL_FEED_GOTOS: Set<String> = setOf(
        "ad_av",
        "ad_web",
        "ad_web_s",
        "ad_web_gif",
        "ad_player",
        "ad_large_cover",
        "ad_inline_3d",
        "ad_inline_eggs",
        "ad_inline_av",
        "ad_inline_live",
        "ad_inline_ogv",
        "ad_inline_gesture",
        "ad_inline_choose",
        "ad_inline_choose_team",
        "cm_v1",
        "cm_v2",
        "cm_double_v9"
    )

    val COMMERCIAL_FEED_CARD_TYPES: Set<String> = setOf(
        "cm_v1",
        "cm_v2",
        "cm_double_v7",
        "cm_double_v9",
        "cm_stock",
        "ad_web_s",
        "ad_av"
    )

    val COMMERCIAL_DYNAMIC_TYPES: Set<String> = setOf(
        "dynamic_type_ad",
        "dyn_ad",
        "ad"
    )

    const val DYNAMIC_TYPE_AD_ENUM_VALUE = 15

    val COMMERCIAL_SEARCH_TYPES: Set<String> = setOf(
        "ad_av",
        "ad_web",
        "ad_web_s",
        "ad_inline_av",
        "ad_inline_live",
        "ad_game",
        "ad_ogv",
        "cm_v1",
        "cm_v2",
        "esports_ad",
        "brand_ad",
        "game_ad"
    )

    val COMMERCIAL_DETAIL_GOTOS: Set<String> = setOf(
        "cm",
        "ad",
        "ad_av",
        "ad_web",
        "ad_web_s",
        "ad_inline_av",
        "ad_player",
        "game_ad",
        "special_ad"
    )

    val COMMERCIAL_DETAIL_MODULE_TYPES: Set<String> = setOf(
        "ad",
        "cm",
        "cm_double",
        "cm_stock",
        "module_type_ad",
        "module_ad",
        "module_type_sneaking_ad",
        "module_sneaking_ad"
    )

    data class SplashAdSignals(
        val isAd: Boolean = false,
        val isAdLoc: Boolean = false,
        val isEmptyAd: Boolean = false,
        val creativeId: Long = 0L,
        val adCb: String? = null,
        val cmMark: Int = 0,
        val cardType: String? = null
    )

    data class FeedItemSignals(
        val cardGoto: String? = null,
        val cardType: String? = null,
        val isAd: Boolean = false,
        val isAdLoc: Boolean = false,
        val isAdCard: Boolean = false,
        val isNaturalAdCard: Boolean = false,
        val hasCmInfo: Boolean = false,
        val cmMark: Int = 0,
        val creativeId: Long = 0L,
        val adCb: String? = null,
        val hasCreativeContent: Boolean = false
    )

    data class DynamicItemSignals(
        val cardTypeName: String? = null,
        val cardTypeValue: Int = -1,
        val hasModuleAd: Boolean = false,
        val hasModuleSneakingAd: Boolean = false
    )

    data class SearchItemSignals(
        val cardType: String? = null,
        val gotoType: String? = null,
        val linkType: String? = null,
        val itemClassName: String? = null,
        val hasCm: Boolean = false,
        val isAd: Boolean = false,
        val creativeId: Long = 0L,
        val adCb: String? = null
    )

    data class DetailAdSignals(
        val gotoType: String? = null,
        val moduleTypeName: String? = null,
        val relateCardTypeName: String? = null,
        val hasCm: Boolean = false,
        val hasCmStock: Boolean = false,
        val isAd: Boolean = false,
        val cmMark: Int = 0,
        val creativeId: Long = 0L,
        val adCb: String? = null
    )

    fun isSplashAd(signals: SplashAdSignals): Boolean {
        if (signals.isEmptyAd) return true
        if (signals.isAd) return true
        if (!signals.adCb.isNullOrBlank()) return true
        if (signals.cmMark > 0) return true
        if (signals.isAdLoc && signals.creativeId > 0L) return true
        val normalizedType = normalize(signals.cardType)
        return normalizedType in COMMERCIAL_SPLASH_TYPES
    }

    fun isFeedItemAd(signals: FeedItemSignals): Boolean {
        if (signals.isAdCard || signals.isNaturalAdCard) return true
        if (signals.hasCmInfo || signals.cmMark > 0) return true

        val gotoNorm = normalize(signals.cardGoto)
        if (gotoNorm in COMMERCIAL_FEED_GOTOS) return true

        val cardTypeNorm = normalize(signals.cardType)
        if (cardTypeNorm in COMMERCIAL_FEED_CARD_TYPES) return true

        // Recyclable ad_loc slots may carry an organic video with isAd=false & creativeId=0.
        // Only classify as ad when explicit commercial payload markers are present.
        if (signals.isAd) return true
        if (signals.creativeId > 0L) return true
        if (!signals.adCb.isNullOrBlank()) return true
        if (signals.hasCreativeContent) return true
        return false
    }

    fun isDynamicItemAd(signals: DynamicItemSignals): Boolean {
        if (signals.hasModuleAd || signals.hasModuleSneakingAd) return true
        if (signals.cardTypeValue == DYNAMIC_TYPE_AD_ENUM_VALUE) return true
        val typeNorm = normalize(signals.cardTypeName)
        return typeNorm in COMMERCIAL_DYNAMIC_TYPES
    }

    fun isSearchItemAd(signals: SearchItemSignals): Boolean {
        if (signals.hasCm) return true
        val cls = signals.itemClassName.orEmpty()
        if (cls.endsWith(".SearchAdItem") || cls == "SearchAdItem") return true
        if (signals.isAd) return true
        if (signals.creativeId > 0L) return true
        if (!signals.adCb.isNullOrBlank()) return true
        if (normalize(signals.cardType) in COMMERCIAL_SEARCH_TYPES) return true
        if (normalize(signals.gotoType) in COMMERCIAL_SEARCH_TYPES) return true
        if (normalize(signals.linkType) in COMMERCIAL_SEARCH_TYPES) return true
        return false
    }

    fun isPlayerDetailAd(signals: DetailAdSignals): Boolean {
        if (signals.hasCm || signals.hasCmStock) return true
        if (signals.isAd) return true
        if (signals.cmMark > 0) return true
        if (signals.creativeId > 0L) return true
        if (!signals.adCb.isNullOrBlank()) return true
        if (normalize(signals.gotoType) in COMMERCIAL_DETAIL_GOTOS) return true
        if (normalize(signals.moduleTypeName) in COMMERCIAL_DETAIL_MODULE_TYPES) return true
        if (normalize(signals.relateCardTypeName) in COMMERCIAL_DETAIL_MODULE_TYPES) return true
        return false
    }

    private fun normalize(raw: String?): String =
        raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
}
