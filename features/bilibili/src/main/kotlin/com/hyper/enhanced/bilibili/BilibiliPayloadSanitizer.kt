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
     * Entry point for sanitizing any decoded response object (HTTP GeneralResponse,
     * PegasusFeedResponse, SplashData, or Moss gRPC reply).
     */
    fun sanitizePayload(payload: Any?, config: BilibiliConfig): SanitizeResult {
        if (payload == null || !config.hasAnyActiveFeature) {
            return SanitizeResult(payload, 0)
        }
        val className = payload.javaClass.name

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

        // 2. Home feed commercial cards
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

    internal fun isSplashPayloadClass(className: String): Boolean =
        (className.contains(".splash.", ignoreCase = true) || className.endsWith("SplashData") ||
            className.endsWith("SplashShowData") || className.endsWith("SplashListReply") ||
            className.endsWith("SplashShowReply")) &&
            !className.contains("Activity") &&
            !className.contains("Fragment")

    internal fun isFeedPayloadClass(className: String): Boolean =
        className.contains(".pegasus.", ignoreCase = true) &&
            (className.endsWith("PegasusFeedResponse") ||
                className.endsWith("FeedData") ||
                className.endsWith("IndexData") ||
                className.endsWith("FeedResponse"))

    internal fun isDynamicPayloadClass(className: String): Boolean =
        className.contains(".dynamic.", ignoreCase = true) &&
            (className.endsWith("DynAllReply") ||
                className.endsWith("DynVideoReply") ||
                className.endsWith("DynTabReply"))

    internal fun isSearchPayloadClass(className: String): Boolean =
        className.contains(".search.", ignoreCase = true) &&
            (className.endsWith("SearchAllResponse") ||
                className.endsWith("SearchResultAll") ||
                className.endsWith("SearchByTypeResponse"))

    internal fun isDetailPayloadClass(className: String): Boolean =
        (className.contains(".view.", ignoreCase = true) ||
            className.contains(".viewunite.", ignoreCase = true)) &&
            (className.endsWith("ViewReply") || className.endsWith("ViewProgressReply"))

    internal fun isReplyPayloadClass(className: String): Boolean =
        className.contains(".reply.", ignoreCase = true) &&
            (className.endsWith("MainListReply") || className.endsWith("DetailListReply"))

    // ==================== 1. Splash ====================

    private fun sanitizeSplashPayload(payload: Any): SanitizeResult {
        var removed = 0
        for (listName in listOf("splashList", "showList", "list", "strategyList")) {
            removed += filterMutableListProperty(payload, listName) { item ->
                BilibiliAdClassifier.isSplashAd(extractSplashSignals(item))
            }
        }
        // Protobuf clearShowList / clearList when present on SplashListReply / SplashShowReply
        val protoRemoved = sanitizeProtobufRepeatedField(
            payload = payload,
            listGetters = listOf("getListList", "getShowList"),
            removeMethods = listOf("removeList", "removeShow"),
            predicate = { item -> BilibiliAdClassifier.isSplashAd(extractSplashSignals(item)) }
        )
        return SanitizeResult(protoRemoved.first, removed + protoRemoved.second, "splash")
    }

    private fun extractSplashSignals(item: Any): BilibiliAdClassifier.SplashAdSignals =
        BilibiliAdClassifier.SplashAdSignals(
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            isAdLoc = readBoolean(item, "isAdLoc", "is_ad_loc", "getIsAdLoc"),
            creativeId = readLong(item, "creativeId", "creative_id", "getCreativeId"),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb"),
            cmMark = readInt(item, "cmMark", "cm_mark", "getCmMark"),
            cardType = readString(item, "cardType", "card_type", "getCardType", "type")
        )

    // ==================== 2. Home Feed ====================

    private fun sanitizeFeedPayload(payload: Any): SanitizeResult {
        var removed = 0
        for (listName in listOf("items", "itemList", "cards")) {
            removed += filterMutableListProperty(payload, listName) { item ->
                BilibiliAdClassifier.isFeedItemAd(extractFeedSignals(item))
            }
        }
        // Also unwrap nested `data` if PegasusFeedResponse holds FeedData
        val nested = readProperty(payload, "data", "getData")
        if (nested != null && nested !== payload) {
            for (listName in listOf("items", "itemList", "cards")) {
                removed += filterMutableListProperty(nested, listName) { item ->
                    BilibiliAdClassifier.isFeedItemAd(extractFeedSignals(item))
                }
            }
        }
        return SanitizeResult(payload, removed, "feed")
    }

    private fun extractFeedSignals(item: Any): BilibiliAdClassifier.FeedItemSignals {
        val adInfo = readProperty(item, "adInfo", "ad_info", "getAdInfo")
        val creativeContent = adInfo?.let {
            readProperty(it, "creativeContent", "creative_content", "getCreativeContent")
        }
        return BilibiliAdClassifier.FeedItemSignals(
            cardGoto = readString(item, "cardGoto", "card_goto", "getCardGoto", "goto"),
            cardType = readString(item, "cardType", "card_type", "getCardType"),
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd") ||
                (adInfo != null && readBoolean(adInfo, "isAd", "is_ad", "getIsAd")),
            isAdLoc = readBoolean(item, "isAdLoc", "is_ad_loc", "getIsAdLoc") ||
                (adInfo != null && readBoolean(adInfo, "isAdLoc", "is_ad_loc", "getIsAdLoc")),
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
            removed += filterMutableListProperty(dynamicListObj, "list", "listList") { item ->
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
        val modules = readList(item, "modules", "modulesList", "getModulesList")
        val hasModuleAd = modules.filterNotNull().any { mod ->
            val modType = readProperty(mod, "moduleType", "getModuleType")
            val modTypeName = (modType as? Enum<*>)?.name ?: (modType as? String)
            val hasAdGetter = readBoolean(mod, "hasModuleAd")
            hasAdGetter || modTypeName?.equals("MODULE_TYPE_AD", ignoreCase = true) == true ||
                modTypeName?.equals("module_ad", ignoreCase = true) == true
        }
        return BilibiliAdClassifier.DynamicItemSignals(
            cardTypeName = cardTypeName,
            cardTypeValue = cardTypeValue,
            hasModuleAd = hasModuleAd
        )
    }

    private fun sanitizeSearchPayload(payload: Any): SanitizeResult {
        var removed = 0
        for (listName in listOf("items", "itemList", "result")) {
            removed += filterMutableListProperty(payload, listName) { item ->
                BilibiliAdClassifier.isSearchItemAd(extractSearchSignals(item))
            }
        }
        val (updated, protoRemoved) = sanitizeProtobufRepeatedField(
            payload = payload,
            listGetters = listOf("getItemList", "getItemsList"),
            removeMethods = listOf("removeItem", "removeItems"),
            predicate = { item -> BilibiliAdClassifier.isSearchItemAd(extractSearchSignals(item)) }
        )
        return SanitizeResult(updated, removed + protoRemoved, "search")
    }

    private fun extractSearchSignals(item: Any): BilibiliAdClassifier.SearchItemSignals =
        BilibiliAdClassifier.SearchItemSignals(
            cardType = readString(item, "cardType", "card_type", "getCardType"),
            gotoType = readString(item, "goto", "gotoType", "getGoto", "cardGoto", "getCardGoto"),
            linkType = readString(item, "linktype", "linkType", "getLinktype"),
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            creativeId = readLong(item, "creativeId", "creative_id", "getCreativeId"),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb")
        )

    // ==================== 4. Video Player / Detail / Completion / Reply ====================

    private fun sanitizeDetailPayload(payload: Any): SanitizeResult {
        var removed = 0
        var current: Any = payload

        // Clear explicit commercial cm/cms/cmConfig/cmIpad fields via mutable list or protobuf builder
        removed += filterMutableListProperty(current, "cms", "cmsList") { true }
        removed += filterMutableListProperty(current, "relates", "relatesList") { item ->
            BilibiliAdClassifier.isPlayerDetailAd(extractDetailSignals(item))
        }

        // Protobuf ViewReply / ViewUniteReply: clearCms, clearCmConfig, clearCmIpad & filter commercial relates
        val builder = invokeZeroArg(current, "toBuilder")
        if (builder != null) {
            var builderChanged = false
            for (clearMethod in listOf("clearCms", "clearCmConfig", "clearCmIpad")) {
                val countBefore = when (clearMethod) {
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
                    if (BilibiliAdClassifier.isPlayerDetailAd(extractDetailSignals(item))) {
                        if (invokeIntArg(builder, "removeRelates", index)) {
                            removed++
                            builderChanged = true
                        }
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

    private fun sanitizeReplyPayload(payload: Any): SanitizeResult {
        var removed = 0
        var current: Any = payload
        val builder = invokeZeroArg(current, "toBuilder")
        if (builder != null && readBoolean(current, "hasCm")) {
            if (invokeZeroArg(builder, "clearCm") != null) {
                val built = invokeZeroArg(builder, "build")
                if (built != null) {
                    current = built
                    removed++
                }
            }
        }
        return SanitizeResult(current, removed, "reply_cm")
    }

    private fun extractDetailSignals(item: Any): BilibiliAdClassifier.DetailAdSignals {
        val modTypeObj = readProperty(item, "type", "moduleType", "getType", "getModuleType")
        val modTypeName = when (modTypeObj) {
            is Enum<*> -> modTypeObj.name
            is String -> modTypeObj
            else -> null
        }
        return BilibiliAdClassifier.DetailAdSignals(
            gotoType = readString(item, "goto", "gotoType", "getGoto", "cardGoto", "getCardGoto"),
            moduleTypeName = modTypeName,
            isAd = readBoolean(item, "isAd", "is_ad", "getIsAd"),
            cmMark = readInt(item, "cmMark", "cm_mark", "getCmMark"),
            creativeId = readLong(item, "creativeId", "creative_id", "getCreativeId"),
            adCb = readString(item, "adCb", "ad_cb", "getAdCb")
        )
    }

    // ==================== Fail-Open Reflection Utilities ====================

    private fun filterMutableListProperty(
        owner: Any,
        vararg names: String,
        predicate: (Any) -> Boolean
    ): Int {
        for (name in names) {
            val value = readProperty(owner, name) ?: continue
            if (value is MutableList<*>) {
                var removed = 0
                val iterator = value.iterator()
                while (iterator.hasNext()) {
                    val element = iterator.next() ?: continue
                    val isAd = runCatching { predicate(element) }.getOrDefault(false)
                    if (isAd) {
                        runCatching {
                            iterator.remove()
                            removed++
                        }
                    }
                }
                return removed
            }
        }
        return 0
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
