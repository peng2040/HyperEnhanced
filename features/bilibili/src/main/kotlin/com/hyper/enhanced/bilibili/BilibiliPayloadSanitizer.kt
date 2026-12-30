package com.hyper.enhanced.bilibili

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Reflective Fail-Open payload sanitizer for Bilibili JSON models and gRPC protobuf replies.
 *
 * Every reflection lookup is cached and guarded with `runCatching`. Whenever a field or
 * method is absent or changed due to Bilibili version drift, the object is left completely
 * untouched (Fail-Open) so organic videos, dynamics, comments, and search results are never lost.
 */
object BilibiliPayloadSanitizer {

    data class SanitizeResult(
        val payload: Any?,
        val removedCount: Int,
        val touchedSurface: String? = null
    )

    private object MissingSentinel

    private val methodCache = ConcurrentHashMap<String, Any>()
    private val fieldCache = ConcurrentHashMap<String, Any>()

    /**
     * Entry point for sanitizing any decoded response object (retrofit2.Response,
     * HTTP GeneralResponse, PegasusFeedResponse, StoryFeedResponse, Splash responses,
     * or Moss / kntr.base.moss gRPC replies including R8-obfuscated `K*Reply`).
     */
    fun sanitizePayload(payload: Any?, config: BilibiliConfig): SanitizeResult {
        if (payload == null || !config.hasAnyActiveFeature) {
            return SanitizeResult(payload, 0)
        }
        val className = payload.javaClass.name

        // Unwrap retrofit2.Response.body() if present
        if (className == "retrofit2.Response" || (className.endsWith(".Response") && findZeroArgMethod(payload.javaClass, "body") != null)) {
            val body = invokeZeroArg(payload, "body")
            if (body != null && body !== payload) {
                val inner = sanitizePayload(body, config)
                if (inner.removedCount > 0 && inner.payload !== body) {
                    writeField(payload, "body", inner.payload)
                }
                return SanitizeResult(payload, inner.removedCount, inner.touchedSurface)
            }
            return SanitizeResult(payload, 0)
        }

        // Unwrap GeneralResponse.data if present
        if (className.endsWith(".GeneralResponse") || className == "com.bilibili.okretro.GeneralResponse") {
            val data = readProperty(payload, "data", "getData")
            if (data != null && data !== payload) {
                val inner = sanitizePayload(data, config)
                if (inner.removedCount > 0 && inner.payload !== data) {
                    writeField(payload, "data", inner.payload)
                }
                return SanitizeResult(payload, inner.removedCount, inner.touchedSurface)
            }
            return SanitizeResult(payload, 0)
        }

        // 1. Splash commercial ad payloads
        if (config.effectiveRemoveSplashAds && isSplashPayloadClass(className)) {
            return sanitizeSplashPayload(payload)
        }

        // 2. Home feed & story commercial cards
        if (config.effectiveRemoveFeedAds && isFeedPayloadClass(className)) {
            return sanitizeFeedPayload(payload)
        }

        // 3. Dynamic & search page commercial cards
        if (config.effectiveRemoveDynamicSearchAds) {
            if (isDynamicPayloadClass(className)) {
                return sanitizeDynamicPayload(payload)
            }
            if (isSearchPayloadClass(className)) {
                return sanitizeSearchPayload(payload)
            }
        }

        // 4. Video player / detail / completion / reply commercial promotions
        if (config.effectiveRemovePlayerDetailAds) {
            if (isDetailPayloadClass(className)) {
                return sanitizeDetailPayload(payload)
            }
            if (isReplyPayloadClass(className)) {
                return sanitizeReplyPayload(payload)
            }
        }

        return SanitizeResult(payload, 0)
    }

    /**
     * Checks whether a single `SplashOrder` or `SplashShowStrategy` represents a
     * commercial splash ad (never blocks non-commercial brand/event splashes).
     */
    fun isCommercialSplashOrder(order: Any?): Boolean {
        if (order == null) return false
        val name = order.javaClass.name
        if (name.endsWith("BrandSplashData") || name.endsWith("EventSplashData")) {
            return false
        }
        val nestedOrder = readProperty(order, "splashContent", "getSplashContent")
        if (nestedOrder != null && nestedOrder !== order && isCommercialSplashOrder(nestedOrder)) {
            return true
        }
        return BilibiliAdClassifier.isSplashAd(extractSplashSignals(order))
    }

    internal fun isSplashPayloadClass(className: String): Boolean {
        if (className.contains("Activity") || className.contains("Fragment")) return false
        if (className.endsWith("BrandSplashData") || className.endsWith("EventSplashData")) return false
        return className.contains(".splash.", ignoreCase = true) ||
            className.endsWith("SplashData") ||
            className.endsWith("SplashShowData") ||
            className.endsWith("SplashListResponse") ||
            className.endsWith("SplashShowResponse") ||
            className.endsWith("SplashShowStrategy") ||
            className.endsWith("SplashOrder") ||
            className.endsWith("SplashListReply") ||
            className.endsWith("SplashShowReply")
    }

    internal fun isFeedPayloadClass(className: String): Boolean =
        (className.contains(".pegasus.", ignoreCase = true) &&
            (className.endsWith("PegasusFeedResponse") ||
                className.endsWith("FeedData") ||
                className.endsWith("IndexData") ||
                className.endsWith("FeedResponse"))) ||
            (className.contains(".story.", ignoreCase = true) && className.endsWith("StoryFeedResponse")) ||
            (className.contains(".viewunite.", ignoreCase = true) &&
                (className.endsWith("StoryReply") || className.endsWith("KStoryReply")))

    internal fun isDynamicPayloadClass(className: String): Boolean =
        className.contains(".dynamic.", ignoreCase = true) &&
            (className.endsWith("DynAllReply") ||
                className.endsWith("KDynAllReply") ||
                className.endsWith("DynVideoReply") ||
                className.endsWith("KDynVideoReply") ||
                className.endsWith("DynTabReply") ||
                className.endsWith("KDynTabReply"))

    internal fun isSearchPayloadClass(className: String): Boolean =
        (className.contains(".search.", ignoreCase = true) ||
            className.contains(".search2.", ignoreCase = true)) &&
            (className.endsWith("SearchAllResponse") ||
                className.endsWith("KSearchAllResponse") ||
                className.endsWith("SearchResultAll") ||
                className.endsWith("SearchByTypeResponse") ||
                className.endsWith("KSearchByTypeResponse"))

    internal fun isDetailPayloadClass(className: String): Boolean =
        (className.contains(".view.", ignoreCase = true) ||
            className.contains(".viewunite.", ignoreCase = true)) &&
            (className.endsWith("ViewReply") ||
                className.endsWith("KViewReply") ||
                className.endsWith("ViewProgressReply") ||
                className.endsWith("RelatesFeedReply") ||
                className.endsWith("KRelatesFeedReply") ||
                className.endsWith("FeedViewReply") ||
                className.endsWith("KFeedViewReply"))

    internal fun isReplyPayloadClass(className: String): Boolean =
        className.contains(".reply.", ignoreCase = true) &&
            (className.endsWith("MainListReply") ||
                className.endsWith("KMainListReply") ||
                className.endsWith("DetailListReply") ||
                className.endsWith("KDetailListReply"))

    // ==================== 1. Splash ====================

    private fun sanitizeSplashPayload(payload: Any): SanitizeResult {
        var removed = 0
        for (listName in listOf("splashList", "showList", "list", "strategyList")) {
            removed += filterListPropertyFlexible(
                owner = payload,
                getterNames = listOf("get${listName.replaceFirstChar { it.uppercaseChar() }}"),
                fieldNames = listOf(listName)
            ) { item -> isCommercialSplashOrder(item) }
        }
        // Protobuf clearShowList / clearList when present on SplashListReply / SplashShowReply
        val protoRemoved = sanitizeProtobufRepeatedField(
            payload = payload,
            listGetters = listOf("getListList", "getShowList"),
            removeMethods = listOf("removeList", "removeShow"),
            predicate = { item -> isCommercialSplashOrder(item) }
        )
        return SanitizeResult(protoRemoved.first, removed + protoRemoved.second, "splash")
    }

    private fun extractSplashSignals(item: Any): BilibiliAdClassifier.SplashAdSignals =
        BilibiliAdClassifier.SplashAdSignals(
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            isAdLoc = readBoolean(item, "isAdLoc", "is_ad_loc", "getIsAdLoc"),
            isEmptyAd = readBoolean(item, "isEmptyAd", "is_empty_ad", "getIsEmptyAd"),
            creativeId = maxOf(
                readLong(item, "creativeId", "creative_id", "getCreativeId"),
                readLong(item, "splashCreativeId", "splash_creative_id", "getSplashCreativeId")
            ),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb"),
            cmMark = readInt(item, "cmMark", "cm_mark", "getCmMark"),
            cardType = readString(item, "cardType", "card_type", "getCardType", "type")
        )

    // ==================== 2. Home Feed & Story ====================

    private fun sanitizeFeedPayload(payload: Any): SanitizeResult {
        var removed = 0
        val feedPredicate: (Any) -> Boolean = { item ->
            BilibiliAdClassifier.isFeedItemAd(extractFeedSignals(item))
        }
        for (listName in listOf("items", "itemList", "cards", "storyCardWrappers")) {
            removed += filterListPropertyFlexible(
                owner = payload,
                getterNames = listOf(
                    "get${listName.replaceFirstChar { it.uppercaseChar() }}List",
                    "get${listName.replaceFirstChar { it.uppercaseChar() }}"
                ),
                fieldNames = listOf(listName),
                predicate = feedPredicate
            )
        }
        // Also unwrap nested `data` if PegasusFeedResponse / StoryFeedResponse holds inner data
        val nested = readProperty(payload, "data", "getData")
        if (nested != null && nested !== payload) {
            for (listName in listOf("items", "itemList", "cards")) {
                removed += filterListPropertyFlexible(
                    owner = nested,
                    getterNames = listOf("get${listName.replaceFirstChar { it.uppercaseChar() }}"),
                    fieldNames = listOf(listName),
                    predicate = feedPredicate
                )
            }
        }
        return SanitizeResult(payload, removed, "feed")
    }

    private fun extractFeedSignals(item: Any): BilibiliAdClassifier.FeedItemSignals {
        val adInfo = readProperty(item, "adInfo", "ad_info", "getAdInfo")
        val cmInfo = readProperty(item, "cmInfo", "cm_info", "getCmInfo")
        val creativeContent = adInfo?.let {
            readProperty(it, "creativeContent", "creative_content", "getCreativeContent")
        }
        return BilibiliAdClassifier.FeedItemSignals(
            cardGoto = readString(item, "cardGoto", "card_goto", "getCardGoto", "goTo", "goto"),
            cardType = readString(item, "cardType", "card_type", "getCardType"),
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd") ||
                (adInfo != null && readBoolean(adInfo, "isAd", "is_ad", "getIsAd")),
            isAdLoc = readBoolean(item, "isAdLoc", "is_ad_loc", "getIsAdLoc") ||
                (adInfo != null && readBoolean(adInfo, "isAdLoc", "is_ad_loc", "getIsAdLoc")),
            isAdCard = readBoolean(item, "isAdCard"),
            isNaturalAdCard = readBoolean(item, "isNatualAdCard", "isNaturalAdCard"),
            hasCmInfo = cmInfo != null,
            cmMark = readInt(item, "cmMark", "cm_mark", "getCmMark"),
            creativeId = maxOf(
                readLong(item, "creativeId", "creative_id", "getCreativeId"),
                adInfo?.let { readLong(it, "creativeId", "creative_id", "getCreativeId") } ?: 0L
            ),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb")
                ?: adInfo?.let { readString(it, "adCb", "ad_cb", "getAdCb") },
            hasCreativeContent = creativeContent != null
        )
    }

    // ==================== 3. Dynamic & Search ====================

    private fun sanitizeDynamicPayload(payload: Any): SanitizeResult {
        var removed = 0
        val dynamicListObj = readProperty(payload, "dynamicList", "getDynamicList")
        if (dynamicListObj != null) {
            removed += filterListPropertyFlexible(
                owner = dynamicListObj,
                getterNames = listOf("getListList", "getList"),
                fieldNames = listOf("list", "listList")
            ) { item ->
                BilibiliAdClassifier.isDynamicItemAd(extractDynamicSignals(item))
            }
            val (updatedList, protoRemoved) = sanitizeProtobufRepeatedField(
                payload = dynamicListObj,
                listGetters = listOf("getListList"),
                removeMethods = listOf("removeList"),
                predicate = { item -> BilibiliAdClassifier.isDynamicItemAd(extractDynamicSignals(item)) }
            )
            if (protoRemoved > 0 && updatedList !== dynamicListObj) {
                val rebuilt = replaceProtobufSubMessage(payload, "setDynamicList", updatedList)
                return SanitizeResult(rebuilt ?: payload, removed + protoRemoved, "dynamic")
            }
            removed += protoRemoved
        }
        return SanitizeResult(payload, removed, "dynamic")
    }

    private fun extractDynamicSignals(item: Any): BilibiliAdClassifier.DynamicItemSignals {
        val cardTypeObj = readProperty(item, "cardType", "getCardType")
        val cardTypeName = when (cardTypeObj) {
            is Enum<*> -> cardTypeObj.name
            is String -> cardTypeObj
            else -> null
        }
        val cardTypeValue = readInt(item, "cardTypeValue", "getCardTypeValue", default = -1)
        val modules = readList(item, "modules", "modulesList", "getModulesList", "getModules")
        var hasModuleAd = false
        var hasModuleSneakingAd = false
        for (mod in modules.filterNotNull()) {
            val modType = readProperty(mod, "moduleType", "getModuleType")
            val modTypeName = (modType as? Enum<*>)?.name ?: (modType as? String)
            if (readBoolean(mod, "hasModuleAd") ||
                readProperty(mod, "getModuleAd") != null ||
                modTypeName?.equals("MODULE_TYPE_AD", ignoreCase = true) == true ||
                modTypeName?.equals("module_ad", ignoreCase = true) == true
            ) {
                hasModuleAd = true
            }
            if (readBoolean(mod, "hasModuleSneakingAd") ||
                readProperty(mod, "getModuleSneakingAd") != null ||
                modTypeName?.equals("MODULE_TYPE_SNEAKING_AD", ignoreCase = true) == true ||
                modTypeName?.equals("module_sneaking_ad", ignoreCase = true) == true
            ) {
                hasModuleSneakingAd = true
            }
        }
        return BilibiliAdClassifier.DynamicItemSignals(
            cardTypeName = cardTypeName,
            cardTypeValue = cardTypeValue,
            hasModuleAd = hasModuleAd,
            hasModuleSneakingAd = hasModuleSneakingAd
        )
    }

    private fun sanitizeSearchPayload(payload: Any): SanitizeResult {
        var removed = 0
        val searchPredicate: (Any) -> Boolean = { item ->
            BilibiliAdClassifier.isSearchItemAd(extractSearchSignals(item))
        }
        removed += filterListPropertyFlexible(
            owner = payload,
            getterNames = listOf("getItemList", "getItemsList", "getItem", "getItems"),
            fieldNames = listOf("items", "itemList", "item", "result"),
            predicate = searchPredicate
        )
        val (updated, protoRemoved) = sanitizeProtobufRepeatedField(
            payload = payload,
            listGetters = listOf("getItemList", "getItemsList"),
            removeMethods = listOf("removeItem", "removeItems"),
            predicate = searchPredicate
        )
        return SanitizeResult(updated, removed + protoRemoved, "search")
    }

    private fun extractSearchSignals(item: Any): BilibiliAdClassifier.SearchItemSignals =
        BilibiliAdClassifier.SearchItemSignals(
            cardType = readString(item, "cardType", "card_type", "getCardType"),
            gotoType = readString(item, "goto", "gotoType", "getGoto", "cardGoto", "getCardGoto"),
            linkType = readString(item, "linktype", "linkType", "getLinktype"),
            itemClassName = item.javaClass.name,
            hasCm = readBoolean(item, "hasCm") || readProperty(item, "getCm") != null,
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            creativeId = readLong(item, "creativeId", "creative_id", "getCreativeId"),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb")
        )

    // ==================== 4. Video Player / Detail / Completion / Reply ====================

    private fun sanitizeDetailPayload(payload: Any): SanitizeResult {
        var removed = 0
        var current: Any = payload
        val relatePredicate: (Any) -> Boolean = { item ->
            BilibiliAdClassifier.isPlayerDetailAd(extractDetailSignals(item))
        }

        // Clear explicit commercial cm/cms/cmConfig/cmIpad fields via mutable list or reference-identity replacement
        removed += filterListPropertyFlexible(
            owner = current,
            getterNames = listOf("getCmsList", "getCms"),
            fieldNames = listOf("cms", "cmsList")
        ) { true }
        removed += filterListPropertyFlexible(
            owner = current,
            getterNames = listOf("getRelatesList", "getRelates"),
            fieldNames = listOf("relates", "relatesList"),
            predicate = relatePredicate
        )

        // Kotlin KViewReply / KRelatesFeedReply: clear nullable `cm` via reference identity
        val className = current.javaClass.name
        if (className.endsWith("KViewReply") || className.endsWith("ViewReply")) {
            if (clearObjectPropertyByGetter(current, "getCm")) {
                removed++
            }
            // Traverse viewunite Tab -> TabModule -> IntroductionTab -> Module -> Relates -> cards
            removed += sanitizeViewUniteRelatesInPlace(current, relatePredicate)
        }

        // Protobuf ViewReply / viewunite.ViewReply / RelatesFeedReply: toBuilder path
        val builder = invokeZeroArg(current, "toBuilder")
        if (builder != null) {
            var builderChanged = false
            for (clearMethod in listOf("clearCm", "clearCms", "clearCmConfig", "clearCmIpad")) {
                val countBefore = when (clearMethod) {
                    "clearCm" -> if (readBoolean(current, "hasCm")) 1 else 0
                    "clearCms" -> readInt(current, "getCmsCount", default = 0)
                    "clearCmConfig" -> if (readBoolean(current, "hasCmConfig")) 1 else 0
                    "clearCmIpad" -> if (readBoolean(current, "hasCmIpad")) 1 else 0
                    else -> 0
                }
                if (countBefore > 0 && invokeZeroArg(builder, clearMethod) != null) {
                    removed += countBefore
                    builderChanged = true
                }
            }
            val relates = readList(current, "getRelatesList")
            if (relates.isNotEmpty()) {
                for (index in relates.indices.reversed()) {
                    val item = relates[index] ?: continue
                    if (relatePredicate(item)) {
                        if (invokeIntArg(builder, "removeRelates", index)) {
                            removed++
                            builderChanged = true
                        }
                    }
                }
            }
            // Protobuf viewunite Tab -> TabModule -> IntroductionTab -> Module -> Relates -> cards
            val tabObj = readProperty(current, "getTab")
            if (tabObj != null && invokeZeroArg(tabObj, "toBuilder") != null) {
                val (updatedTab, tabRemoved) = sanitizeViewUniteTabProtobuf(tabObj, relatePredicate)
                if (tabRemoved > 0 && updatedTab !== tabObj) {
                    val tabSetter = findSingleArgMethod(builder.javaClass, "setTab", updatedTab.javaClass)
                    if (tabSetter != null && runCatching { tabSetter.invoke(builder, updatedTab) }.isSuccess) {
                        removed += tabRemoved
                        builderChanged = true
                    }
                }
            }
            if (builderChanged) {
                val built = invokeZeroArg(builder, "build")
                if (built != null) {
                    current = built
                }
            }
        }
        return SanitizeResult(current, removed, "player_detail")
    }

    private fun sanitizeViewUniteRelatesInPlace(
        viewReply: Any,
        predicate: (Any) -> Boolean
    ): Int {
        val tab = readProperty(viewReply, "getTab") ?: return 0
        // Skip immutable protobuf messages handled by toBuilder path
        if (findZeroArgMethod(viewReply.javaClass, "toBuilder") != null) return 0
        val tabModules = readList(tab, "getTabModuleList", "getTabModule")
        var removed = 0
        for (tabModule in tabModules.filterNotNull()) {
            val intro = readProperty(tabModule, "getIntroduction") ?: continue
            val modules = readList(intro, "getModulesList", "getModules")
            for (module in modules.filterNotNull()) {
                val relates = readProperty(module, "getRelates") ?: continue
                removed += filterListPropertyFlexible(
                    owner = relates,
                    getterNames = listOf("getCardsList", "getCards"),
                    fieldNames = listOf("cards", "cardsList"),
                    predicate = predicate
                )
            }
        }
        return removed
    }

    private fun sanitizeViewUniteTabProtobuf(
        tab: Any,
        predicate: (Any) -> Boolean
    ): Pair<Any, Int> {
        val tabBuilder = invokeZeroArg(tab, "toBuilder") ?: return tab to 0
        val tabModules = readList(tab, "getTabModuleList")
        var totalRemoved = 0
        var tabChanged = false
        for (ti in tabModules.indices) {
            val tabModule = tabModules[ti] ?: continue
            if (!readBoolean(tabModule, "hasIntroduction")) continue
            val intro = readProperty(tabModule, "getIntroduction") ?: continue
            val introBuilder = invokeZeroArg(intro, "toBuilder") ?: continue
            val modules = readList(intro, "getModulesList")
            var introChanged = false
            for (mi in modules.indices) {
                val mod = modules[mi] ?: continue
                if (!readBoolean(mod, "hasRelates")) continue
                val relates = readProperty(mod, "getRelates") ?: continue
                val (updatedRelates, relRemoved) = sanitizeProtobufRepeatedField(
                    payload = relates,
                    listGetters = listOf("getCardsList"),
                    removeMethods = listOf("removeCards"),
                    predicate = predicate
                )
                if (relRemoved > 0 && updatedRelates !== relates) {
                    val modBuilder = invokeZeroArg(mod, "toBuilder") ?: continue
                    val setRelates = findSingleArgMethod(modBuilder.javaClass, "setRelates", updatedRelates.javaClass)
                        ?: continue
                    if (runCatching { setRelates.invoke(modBuilder, updatedRelates) }.isSuccess) {
                        val rebuiltMod = invokeZeroArg(modBuilder, "build") ?: continue
                        val setMod = findIntAndArgMethod(introBuilder.javaClass, "setModules", rebuiltMod.javaClass)
                        if (setMod != null && runCatching { setMod.invoke(introBuilder, mi, rebuiltMod) }.isSuccess) {
                            totalRemoved += relRemoved
                            introChanged = true
                        }
                    }
                }
            }
            if (introChanged) {
                val rebuiltIntro = invokeZeroArg(introBuilder, "build") ?: continue
                val tmBuilder = invokeZeroArg(tabModule, "toBuilder") ?: continue
                val setIntro = findSingleArgMethod(tmBuilder.javaClass, "setIntroduction", rebuiltIntro.javaClass)
                    ?: continue
                if (runCatching { setIntro.invoke(tmBuilder, rebuiltIntro) }.isSuccess) {
                    val rebuiltTm = invokeZeroArg(tmBuilder, "build") ?: continue
                    val setTm = findIntAndArgMethod(tabBuilder.javaClass, "setTabModule", rebuiltTm.javaClass)
                    if (setTm != null && runCatching { setTm.invoke(tabBuilder, ti, rebuiltTm) }.isSuccess) {
                        tabChanged = true
                    }
                }
            }
        }
        if (!tabChanged) return tab to 0
        val rebuiltTab = invokeZeroArg(tabBuilder, "build") ?: return tab to 0
        return rebuiltTab to totalRemoved
    }

    private fun sanitizeReplyPayload(payload: Any): SanitizeResult {
        var removed = 0
        var current: Any = payload
        val topCardPredicate: (Any) -> Boolean = { card ->
            readBoolean(card, "hasCm") || readProperty(card, "getCm") != null
        }

        val builder = invokeZeroArg(current, "toBuilder")
        if (builder != null) {
            var builderChanged = false
            if (readBoolean(current, "hasCm") && invokeZeroArg(builder, "clearCm") != null) {
                removed++
                builderChanged = true
            }
            val topCards = readList(current, "getSubjectTopCardsList")
            for (index in topCards.indices.reversed()) {
                val card = topCards[index] ?: continue
                if (topCardPredicate(card) && invokeIntArg(builder, "removeSubjectTopCards", index)) {
                    removed++
                    builderChanged = true
                }
            }
            if (builderChanged) {
                val built = invokeZeroArg(builder, "build")
                if (built != null) {
                    current = built
                }
            }
            return SanitizeResult(current, removed, "reply_cm")
        }

        // Kotlin KMainListReply / KDetailListReply (R8-obfuscated fields)
        if (clearObjectPropertyByGetter(current, "getCm")) {
            removed++
        }
        removed += filterListPropertyFlexible(
            owner = current,
            getterNames = listOf("getSubjectTopCardsList", "getSubjectTopCards"),
            fieldNames = listOf("subjectTopCards"),
            predicate = topCardPredicate
        )
        return SanitizeResult(current, removed, "reply_cm")
    }

    private fun extractDetailSignals(item: Any): BilibiliAdClassifier.DetailAdSignals {
        val modTypeObj = readProperty(item, "type", "moduleType", "getType", "getModuleType")
        val modTypeName = when (modTypeObj) {
            is Enum<*> -> modTypeObj.name
            is String -> modTypeObj
            else -> null
        }
        val relateTypeObj = readProperty(item, "relateCardType", "getRelateCardType")
        val relateTypeName = when (relateTypeObj) {
            is Enum<*> -> relateTypeObj.name
            is String -> relateTypeObj
            else -> null
        }
        return BilibiliAdClassifier.DetailAdSignals(
            gotoType = readString(item, "goto", "gotoType", "getGoto", "cardGoto", "getCardGoto"),
            moduleTypeName = modTypeName,
            relateCardTypeName = relateTypeName,
            hasCm = readBoolean(item, "hasCm") || readProperty(item, "getCm") != null,
            hasCmStock = readBoolean(item, "hasCmStock") || readProperty(item, "getCmStock") != null,
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            cmMark = readInt(item, "cmMark", "cm_mark", "getCmMark"),
            creativeId = readLong(item, "creativeId", "creative_id", "getCreativeId"),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb")
        )
    }

    // ==================== Fail-Open Reflection Utilities ====================

    /**
     * Filters a list property either in-place (for mutable lists) or by locating the
     * exact backing field via reference identity (`field.get(owner) === originalList`),
     * enabling zero-hardcode updates on R8-obfuscated Kotlin `K*Reply` classes.
     */
    private fun filterListPropertyFlexible(
        owner: Any,
        getterNames: List<String>,
        fieldNames: List<String>,
        predicate: (Any) -> Boolean
    ): Int {
        var original: List<*>? = null
        for (getter in getterNames) {
            val v = readProperty(owner, getter)
            if (v is List<*>) {
                original = v
                break
            }
        }
        if (original == null) {
            for (fieldName in fieldNames) {
                val field = findField(owner.javaClass, fieldName) ?: continue
                val v = runCatching { field.get(owner) }.getOrNull()
                if (v is List<*>) {
                    original = v
                    break
                }
            }
        }
        val list = original ?: return 0
        if (list.isEmpty()) return 0

        val toKeep = ArrayList<Any?>(list.size)
        var removed = 0
        for (element in list) {
            if (element != null && runCatching { predicate(element) }.getOrDefault(false)) {
                removed++
            } else {
                toKeep.add(element)
            }
        }
        if (removed == 0) return 0

        // Try in-place mutation first if mutable
        if (list is MutableList<*>) {
            val mutResult = runCatching {
                val it = list.iterator()
                while (it.hasNext()) {
                    val el = it.next()
                    if (el != null && runCatching { predicate(el) }.getOrDefault(false)) {
                        it.remove()
                    }
                }
            }
            if (mutResult.isSuccess) return removed
        }

        // Fallback: replace the exact field holding this list reference (handles R8-obfuscated fields)
        return if (replaceFieldByIdentity(owner, list, toKeep)) removed else 0
    }

    /**
     * Clears a nullable object property by invoking [getterName] and nulling the unique
     * non-static declared field whose current value is reference-identical to the returned object.
     */
    private fun clearObjectPropertyByGetter(owner: Any, getterName: String): Boolean {
        val currentVal = invokeZeroArg(owner, getterName) ?: return false
        return replaceFieldByIdentity(owner, currentVal, null)
    }

    private fun replaceFieldByIdentity(owner: Any, expectedRef: Any, replacement: Any?): Boolean {
        var cur: Class<*>? = owner.javaClass
        var matchedField: Field? = null
        while (cur != null && cur != Any::class.java) {
            for (field in cur.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(field.modifiers)) continue
                if (field.type.isPrimitive) continue
                runCatching { field.isAccessible = true }
                val value = runCatching { field.get(owner) }.getOrNull()
                if (value === expectedRef) {
                    if (matchedField != null) return false // Ambiguous: fail-open
                    matchedField = field
                }
            }
            cur = cur.superclass
        }
        val target = matchedField ?: return false
        return runCatching {
            target.set(owner, replacement)
            true
        }.getOrDefault(false)
    }

    private fun findIntAndArgMethod(clazz: Class<*>, name: String, argClass: Class<*>): Method? {
        val key = "${clazz.name}#$name(I,${argClass.name})"
        val cached = methodCache.computeIfAbsent(key) {
            val found = runCatching {
                clazz.methods.firstOrNull { m ->
                    m.name == name &&
                        m.parameterCount == 2 &&
                        m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                        m.parameterTypes[1].isAssignableFrom(argClass)
                }?.apply { isAccessible = true }
            }.getOrNull()
            found ?: MissingSentinel
        }
        return cached as? Method
    }

    private fun sanitizeProtobufRepeatedField(
        payload: Any,
        listGetters: List<String>,
        removeMethods: List<String>,
        predicate: (Any) -> Boolean
    ): Pair<Any, Int> {
        val builder = invokeZeroArg(payload, "toBuilder") ?: return payload to 0
        var removed = 0
        for (i in listGetters.indices) {
            val getter = listGetters[i]
            val remover = removeMethods.getOrNull(i) ?: continue
            val list = readList(payload, getter)
            if (list.isEmpty()) continue
            for (idx in list.indices.reversed()) {
                val item = list[idx] ?: continue
                val isAd = runCatching { predicate(item) }.getOrDefault(false)
                if (isAd && invokeIntArg(builder, remover, idx)) {
                    removed++
                }
            }
        }
        if (removed == 0) return payload to 0
        val rebuilt = invokeZeroArg(builder, "build") ?: return payload to 0
        return rebuilt to removed
    }

    private fun replaceProtobufSubMessage(parent: Any, setterName: String, child: Any): Any? {
        val builder = invokeZeroArg(parent, "toBuilder") ?: return null
        val setter = findSingleArgMethod(builder.javaClass, setterName, child.javaClass) ?: return null
        return runCatching {
            setter.invoke(builder, child)
            invokeZeroArg(builder, "build")
        }.getOrNull()
    }

    private fun readProperty(owner: Any, vararg names: String): Any? {
        val clazz = owner.javaClass
        for (name in names) {
            val method = findZeroArgMethod(clazz, name)
            if (method != null) {
                val value = runCatching { method.invoke(owner) }.getOrNull()
                if (value != null) return value
            }
            val field = findField(clazz, name)
            if (field != null) {
                val value = runCatching { field.get(owner) }.getOrNull()
                if (value != null) return value
            }
        }
        return null
    }

    private fun readString(owner: Any, vararg names: String): String? =
        readProperty(owner, *names) as? String

    private fun readBoolean(owner: Any, vararg names: String): Boolean {
        val clazz = owner.javaClass
        for (name in names) {
            val method = findZeroArgMethod(clazz, name)
            if (method != null) {
                val value = runCatching { method.invoke(owner) }.getOrNull()
                if (value is Boolean) return value
            }
            val field = findField(clazz, name)
            if (field != null) {
                val value = runCatching { field.get(owner) }.getOrNull()
                if (value is Boolean) return value
            }
        }
        return false
    }

    private fun readLong(owner: Any, vararg names: String): Long {
        val clazz = owner.javaClass
        for (name in names) {
            val method = findZeroArgMethod(clazz, name)
            if (method != null) {
                val value = runCatching { method.invoke(owner) }.getOrNull()
                if (value is Number) return value.toLong()
            }
            val field = findField(clazz, name)
            if (field != null) {
                val value = runCatching { field.get(owner) }.getOrNull()
                if (value is Number) return value.toLong()
            }
        }
        return 0L
    }

    private fun readInt(owner: Any, vararg names: String, default: Int = 0): Int {
        val clazz = owner.javaClass
        for (name in names) {
            val method = findZeroArgMethod(clazz, name)
            if (method != null) {
                val value = runCatching { method.invoke(owner) }.getOrNull()
                if (value is Number) return value.toInt()
            }
            val field = findField(clazz, name)
            if (field != null) {
                val value = runCatching { field.get(owner) }.getOrNull()
                if (value is Number) return value.toInt()
            }
        }
        return default
    }

    private fun readList(owner: Any, vararg names: String): List<Any?> {
        val raw = readProperty(owner, *names)
        return raw as? List<*> ?: emptyList()
    }

    private fun writeField(owner: Any, fieldName: String, value: Any?) {
        val field = findField(owner.javaClass, fieldName) ?: return
        runCatching { field.set(owner, value) }
    }

    private fun invokeZeroArg(owner: Any, methodName: String): Any? {
        val method = findZeroArgMethod(owner.javaClass, methodName) ?: return null
        return runCatching { method.invoke(owner) }.getOrNull()
    }

    private fun invokeIntArg(owner: Any, methodName: String, arg: Int): Boolean {
        val key = "${owner.javaClass.name}#$methodName(I)"
        val cached = methodCache.computeIfAbsent(key) {
            runCatching {
                owner.javaClass.getMethod(methodName, Int::class.javaPrimitiveType).apply {
                    isAccessible = true
                }
            }.getOrNull() ?: MissingSentinel
        }
        val method = cached as? Method ?: return false
        return runCatching {
            method.invoke(owner, arg)
            true
        }.getOrDefault(false)
    }

    private fun findZeroArgMethod(clazz: Class<*>, name: String): Method? {
        val key = "${clazz.name}#$name()"
        val cached = methodCache.computeIfAbsent(key) {
            val found = runCatching {
                clazz.getMethod(name).apply { isAccessible = true }
            }.getOrNull() ?: runCatching {
                var cur: Class<*>? = clazz
                var hit: Method? = null
                while (cur != null && cur != Any::class.java && hit == null) {
                    hit = runCatching {
                        cur.getDeclaredMethod(name).apply { isAccessible = true }
                    }.getOrNull()
                    cur = cur.superclass
                }
                hit
            }.getOrNull()
            found ?: MissingSentinel
        }
        return cached as? Method
    }

    private fun findSingleArgMethod(clazz: Class<*>, name: String, argClass: Class<*>): Method? {
        val key = "${clazz.name}#$name(${argClass.name})"
        val cached = methodCache.computeIfAbsent(key) {
            val found = runCatching {
                clazz.methods.firstOrNull { m ->
                    m.name == name &&
                        m.parameterCount == 1 &&
                        m.parameterTypes[0].isAssignableFrom(argClass)
                }?.apply { isAccessible = true }
            }.getOrNull()
            found ?: MissingSentinel
        }
        return cached as? Method
    }

    private fun findField(clazz: Class<*>, name: String): Field? {
        val key = "${clazz.name}.$name"
        val cached = fieldCache.computeIfAbsent(key) {
            var cur: Class<*>? = clazz
            var found: Field? = null
            while (cur != null && cur != Any::class.java && found == null) {
                found = runCatching {
                    cur.getDeclaredField(name).apply { isAccessible = true }
                }.getOrNull()
                cur = cur.superclass
            }
            found ?: MissingSentinel
        }
        return cached as? Field
    }
}
