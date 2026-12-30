package com.hyper.enhanced.bilibili

import com.hyper.enhanced.bilibili.dynamic.DynAllReply
import com.hyper.enhanced.bilibili.dynamic.DynamicItem
import com.hyper.enhanced.bilibili.dynamic.DynamicList
import com.hyper.enhanced.bilibili.dynamic.DynamicModule
import com.hyper.enhanced.bilibili.okretro.GeneralResponse
import com.hyper.enhanced.bilibili.okretro.Response
import com.hyper.enhanced.bilibili.pegasus.FakePegasusFeedResponse
import com.hyper.enhanced.bilibili.pegasus.FeedItem
import com.hyper.enhanced.bilibili.pegasus.PegasusFeedResponse
import com.hyper.enhanced.bilibili.reply.FakeTopCard
import com.hyper.enhanced.bilibili.reply.KMainListReply
import com.hyper.enhanced.bilibili.reply.MainListReply
import com.hyper.enhanced.bilibili.search.SearchAllResponse
import com.hyper.enhanced.bilibili.search.SearchItem
import com.hyper.enhanced.bilibili.search2.FakeSearchCmItem
import com.hyper.enhanced.bilibili.search2.SearchAdItem
import com.hyper.enhanced.bilibili.search2.SearchResultAll
import com.hyper.enhanced.bilibili.splash.BrandSplashData
import com.hyper.enhanced.bilibili.splash.EventSplashData
import com.hyper.enhanced.bilibili.splash.SplashOrder
import com.hyper.enhanced.bilibili.splash.SplashShowResponse
import com.hyper.enhanced.bilibili.splash.SplashShowStrategy
import com.hyper.enhanced.bilibili.view.RelateItem
import com.hyper.enhanced.bilibili.view.ViewReply
import com.hyper.enhanced.bilibili.viewunite.FakeKIntro
import com.hyper.enhanced.bilibili.viewunite.FakeKModule
import com.hyper.enhanced.bilibili.viewunite.FakeKRelates
import com.hyper.enhanced.bilibili.viewunite.FakeKTab
import com.hyper.enhanced.bilibili.viewunite.FakeKTabModule
import com.hyper.enhanced.bilibili.viewunite.FakeRelateCard
import com.hyper.enhanced.bilibili.viewunite.KViewReply
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BilibiliPurifierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // ==================== Three-Layer Gate & Config Mapping ====================

    @Test
    fun parseDefaultsEnableAllFourHighValueSurfaces() {
        val blank = BilibiliConfigParser.parse(null)
        val invalid = BilibiliConfigParser.parse("not-json")

        for (cfg in listOf(blank, invalid)) {
            assertTrue(cfg.isMasterActive)
            assertTrue(cfg.effectiveRemoveSplashAds)
            assertTrue(cfg.effectiveRemoveFeedAds)
            assertTrue(cfg.effectiveRemoveDynamicSearchAds)
            assertTrue(cfg.effectiveRemovePlayerDetailAds)
            assertTrue(cfg.hasAnyActiveFeature)
            assertTrue(cfg.needsMossGrpcPipeline)
        }
    }

    @Test
    fun threeLayerGateDisablesAllSurfacesWhenGlobalOrMasterOff() {
        val globalOff = BilibiliConfigParser.parse(
            """
            {
              "globalEnabled": false,
              "bilibiliMasterEnabled": true,
              "bilibiliRemoveSplashAds": true,
              "bilibiliRemoveFeedAds": true,
              "bilibiliRemoveDynamicSearchAds": true,
              "bilibiliRemovePlayerDetailAds": true
            }
            """.trimIndent()
        )
        assertFalse(globalOff.isMasterActive)
        assertFalse(globalOff.hasAnyActiveFeature)
        assertFalse(globalOff.needsMossGrpcPipeline)

        val masterOff = BilibiliConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "bilibiliMasterEnabled": false,
              "bilibiliRemoveSplashAds": true
            }
            """.trimIndent()
        )
        assertFalse(masterOff.isMasterActive)
        assertFalse(masterOff.hasAnyActiveFeature)

        val allSubOff = BilibiliConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "bilibiliMasterEnabled": true,
              "bilibiliRemoveSplashAds": false,
              "bilibiliRemoveFeedAds": false,
              "bilibiliRemoveDynamicSearchAds": false,
              "bilibiliRemovePlayerDetailAds": false
            }
            """.trimIndent()
        )
        assertTrue(allSubOff.isMasterActive)
        assertFalse(allSubOff.hasAnyActiveFeature)
    }

    @Test
    fun feedOnlyEnabledSkipsMossGrpcPipeline() {
        val feedOnly = BilibiliConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "bilibiliMasterEnabled": true,
              "bilibiliRemoveSplashAds": false,
              "bilibiliRemoveFeedAds": true,
              "bilibiliRemoveDynamicSearchAds": false,
              "bilibiliRemovePlayerDetailAds": false
            }
            """.trimIndent()
        )
        assertTrue(feedOnly.hasAnyActiveFeature)
        assertTrue(feedOnly.effectiveRemoveFeedAds)
        assertFalse(feedOnly.needsMossGrpcPipeline)
    }

    // ==================== Fail-Open Structural Ad Classification ====================

    @Test
    fun feedClassifierPreservesOrganicVideoInRecyclableAdLocSlot() {
        // Real Bilibili edge case: normal video occupying a recyclable ad_loc slot
        val organicInAdLoc = BilibiliAdClassifier.FeedItemSignals(
            cardGoto = "av",
            cardType = "small_cover_v2",
            isAd = false,
            isAdLoc = true,
            creativeId = 0L,
            adCb = "",
            hasCreativeContent = false
        )
        assertFalse(BilibiliAdClassifier.isFeedItemAd(organicInAdLoc))

        // Unknown / empty signals must fail open (never misclassify)
        assertFalse(BilibiliAdClassifier.isFeedItemAd(BilibiliAdClassifier.FeedItemSignals()))

        // Explicit commercial cardGoto & creative adInfo are caught
        assertTrue(
            BilibiliAdClassifier.isFeedItemAd(
                BilibiliAdClassifier.FeedItemSignals(cardGoto = "ad_web_s", cardType = "cm_v2")
            )
        )
        assertTrue(
            BilibiliAdClassifier.isFeedItemAd(
                BilibiliAdClassifier.FeedItemSignals(
                    cardGoto = "av",
                    isAdLoc = true,
                    creativeId = 987654L,
                    adCb = "encrypted_ad_cb"
                )
            )
        )
    }

    @Test
    fun splashDynamicSearchAndDetailClassifiersStrictlyFailOpen() {
        // Splash: brand/empty entry preserved, commercial splash blocked
        assertFalse(BilibiliAdClassifier.isSplashAd(BilibiliAdClassifier.SplashAdSignals()))
        assertFalse(
            BilibiliAdClassifier.isSplashAd(
                BilibiliAdClassifier.SplashAdSignals(isAdLoc = true, creativeId = 0L)
            )
        )
        assertTrue(
            BilibiliAdClassifier.isSplashAd(
                BilibiliAdClassifier.SplashAdSignals(isAd = true, adCb = "cb_token")
            )
        )

        // Dynamic: normal AV/WORD/DRAW dynamics preserved, DYNAMIC_TYPE_AD / MODULE_TYPE_AD blocked
        assertFalse(
            BilibiliAdClassifier.isDynamicItemAd(
                BilibiliAdClassifier.DynamicItemSignals(cardTypeName = "DYNAMIC_TYPE_AV", cardTypeValue = 8)
            )
        )
        assertTrue(
            BilibiliAdClassifier.isDynamicItemAd(
                BilibiliAdClassifier.DynamicItemSignals(cardTypeName = "DYNAMIC_TYPE_AD", cardTypeValue = 15)
            )
        )
        assertTrue(
            BilibiliAdClassifier.isDynamicItemAd(
                BilibiliAdClassifier.DynamicItemSignals(cardTypeName = "DYNAMIC_TYPE_WORD", hasModuleAd = true)
            )
        )

        // Search: normal video/bangumi preserved, commercial ad_web / creativeId blocked
        assertFalse(
            BilibiliAdClassifier.isSearchItemAd(
                BilibiliAdClassifier.SearchItemSignals(gotoType = "av", cardType = "video")
            )
        )
        assertTrue(
            BilibiliAdClassifier.isSearchItemAd(
                BilibiliAdClassifier.SearchItemSignals(gotoType = "ad_inline_av")
            )
        )

        // Player/Detail: normal related video preserved, cmMark / isAd / adCb blocked
        assertFalse(
            BilibiliAdClassifier.isPlayerDetailAd(
                BilibiliAdClassifier.DetailAdSignals(gotoType = "av", isAd = false, cmMark = 0)
            )
        )
        assertTrue(
            BilibiliAdClassifier.isPlayerDetailAd(
                BilibiliAdClassifier.DetailAdSignals(gotoType = "av", cmMark = 1)
            )
        )
        assertTrue(
            BilibiliAdClassifier.isPlayerDetailAd(
                BilibiliAdClassifier.DetailAdSignals(moduleTypeName = "CM_DOUBLE")
            )
        )
    }

    // ==================== Reflective Payload Sanitizer (All 4 Surfaces + Fail-Open) ====================

    @Test
    fun sanitizerFiltersCommercialFeedItemsAndPreservesOrganicContent() {
        val organicItem = FeedItem(
            cardGoto = "av",
            cardType = "small_cover_v2",
            isAd = false,
            isAdLoc = true,
            creativeId = 0L,
            adCb = ""
        )
        val commercialItem = FeedItem(
            cardGoto = "ad_web_s",
            cardType = "cm_v2",
            isAd = true,
            isAdLoc = true,
            creativeId = 10023L,
            adCb = "cb_01"
        )
        val feedResponse = PegasusFeedResponse(mutableListOf(organicItem, commercialItem))

        val enabledConfig = BilibiliConfig(globalEnabled = true, masterEnabled = true, removeFeedAds = true)
        val result = BilibiliPayloadSanitizer.sanitizePayload(feedResponse, enabledConfig)

        assertEquals(1, result.removedCount)
        assertEquals("feed", result.touchedSurface)
        assertEquals(1, feedResponse.items.size)
        assertSame(organicItem, feedResponse.items.first())
    }

    @Test
    fun sanitizerFiltersDynamicSearchAndPlayerDetailPayloads() {
        // Dynamic
        val organicDyn = DynamicItem(cardType = "DYNAMIC_TYPE_AV", cardTypeValue = 8)
        val adDyn = DynamicItem(cardType = "DYNAMIC_TYPE_AD", cardTypeValue = 15)
        val moduleAdDyn = DynamicItem(
            cardType = "DYNAMIC_TYPE_WORD",
            modules = listOf(DynamicModule(moduleType = "MODULE_TYPE_AD", moduleAdFlag = true))
        )
        val dynReply = DynAllReply(DynamicList(mutableListOf(organicDyn, adDyn, moduleAdDyn)))
        val dynRes = BilibiliPayloadSanitizer.sanitizePayload(dynReply, BilibiliConfig())
        assertEquals(2, dynRes.removedCount)
        assertEquals(1, dynReply.dynamicList.list.size)
        assertSame(organicDyn, dynReply.dynamicList.list.first())

        // Search
        val organicSearch = SearchItem(cardType = "video", gotoType = "av", isAd = false)
        val adSearch = SearchItem(cardType = "ad_web_s", gotoType = "ad_web", isAd = true)
        val searchReply = SearchAllResponse(mutableListOf(organicSearch, adSearch))
        val searchRes = BilibiliPayloadSanitizer.sanitizePayload(searchReply, BilibiliConfig())
        assertEquals(1, searchRes.removedCount)
        assertEquals(1, searchReply.items.size)
        assertSame(organicSearch, searchReply.items.first())

        // Video Detail + Relates
        val organicRelate = RelateItem(gotoType = "av", isAd = false, cmMark = 0)
        val adRelate = RelateItem(gotoType = "cm", isAd = true, cmMark = 1, adCb = "ad_cb")
        val viewReply = ViewReply(
            cms = mutableListOf("cm_banner"),
            relates = mutableListOf(organicRelate, adRelate)
        )
        val detailRes = BilibiliPayloadSanitizer.sanitizePayload(viewReply, BilibiliConfig())
        assertEquals(2, detailRes.removedCount)
        assertTrue(viewReply.cms.isEmpty())
        assertEquals(1, viewReply.relates.size)
        assertSame(organicRelate, viewReply.relates.first())

        // Reply commercial cm block
        val replyWithCm = MainListReply(cmPresent = true)
        val replyRes = BilibiliPayloadSanitizer.sanitizePayload(replyWithCm, BilibiliConfig())
        assertEquals(1, replyRes.removedCount)
        assertFalse((replyRes.payload as MainListReply).hasCm())
    }

    @Test
    fun sanitizerIsZeroSideEffectWhenFeatureDisabledOrClassUnknown() {
        val commercialItem = FeedItem(cardGoto = "ad_web_s", isAd = true)
        val feedResponse = PegasusFeedResponse(mutableListOf(commercialItem))

        val disabledConfig = BilibiliConfig(globalEnabled = true, masterEnabled = true, removeFeedAds = false)
        val disabledResult = BilibiliPayloadSanitizer.sanitizePayload(feedResponse, disabledConfig)
        assertEquals(0, disabledResult.removedCount)
        assertEquals(1, feedResponse.items.size)

        val unknownObject = Any()
        val unknownResult = BilibiliPayloadSanitizer.sanitizePayload(unknownObject, BilibiliConfig())
        assertEquals(0, unknownResult.removedCount)
        assertSame(unknownObject, unknownResult.payload)
    }

    @Test
    fun sanitizerHandlesSplashPayloadAndKeepsNonAdEntry() {
        val nonAd = FakeSplashEntry(isAd = false, isAdLoc = false, adCb = null)
        val commercialAd = FakeSplashEntry(isAd = true, isAdLoc = true, adCb = "splash_cb")
        val splashData = FakeSplashData(mutableListOf(nonAd, commercialAd))

        val result = BilibiliPayloadSanitizer.sanitizePayload(splashData, BilibiliConfig())
        assertEquals(1, result.removedCount)
        assertEquals(1, splashData.splashList.size)
        assertSame(nonAd, splashData.splashList.first())
    }

    @Test
    fun methodReferenceRoundTripAndStatusWriterSchema() {
        val resolver = BilibiliTargetResolver(javaClass.classLoader!!, null, "8.10.0-8100000")
        val method = SampleTarget::class.java.getDeclaredMethod("handle", Any::class.java)
        val encoded = resolver.encodeMethodRef(method)
        val decoded = resolver.decodeMethodRef(encoded)
        assertEquals(method, decoded)

        val dir = tempFolder.newFolder("bili_files")
        val statusWriter = HostStatusWriter(
            pidProvider = { 2002 },
            clockMs = { 1798047000000L },
            ceStatusPathProvider = { _, unitId ->
                File(dir, "hyper_enhanced_status_$unitId.json").absolutePath
            },
            deStatusPathProvider = { _, unitId ->
                File(dir, "de_status_$unitId.json").absolutePath
            },
            asyncEnabled = false
        )
        val written = statusWriter.writeUnitStatus(
            packageName = BilibiliConstants.PKG_BILIBILI,
            unitId = BilibiliConstants.UNIT_ID,
            state = HookHealthState.PARTIAL,
            error = "部分广告位版本漂移降级：splash"
        )
        assertNotNull(written)
        val json = JSONObject(written!!.readText(Charsets.UTF_8))
        assertEquals(BilibiliConstants.UNIT_ID, json.getString("unitId"))
        assertTrue(json.getBoolean("ok"))
        assertTrue(json.getBoolean("partial"))
        assertEquals("PARTIAL", json.getString("state"))
    }

    @Test
    fun sanitizerUnwrapsRetrofitResponseAndGeneralResponse() {
        val organic = FeedItem(cardGoto = "av", isAd = false)
        val ad = FeedItem(cardGoto = "ad_web_s", isAd = true, creativeId = 555L)
        val feed = PegasusFeedResponse(mutableListOf(organic, ad))
        val general = GeneralResponse(feed)
        val retrofit = Response(general)

        val result = BilibiliPayloadSanitizer.sanitizePayload(retrofit, BilibiliConfig())
        assertEquals(1, result.removedCount)
        assertEquals("feed", result.touchedSurface)
        assertEquals(1, feed.items.size)
        assertSame(organic, feed.items.first())
    }

    @Test
    fun sanitizerDetectsBasicIndexItemMethodsAndSplashOrderWhileKeepingBrandSplash() {
        val organic = FakeBasicIndexItem(adCard = false, naturalAdCard = false, cmInfo = null)
        val adByMethod = FakeBasicIndexItem(adCard = true, naturalAdCard = false, cmInfo = null)
        val adByNatural = FakeBasicIndexItem(adCard = false, naturalAdCard = true, cmInfo = null)
        val adByCmInfo = FakeBasicIndexItem(adCard = false, naturalAdCard = false, cmInfo = Any())
        val feed = FakePegasusFeedResponse(mutableListOf(organic, adByMethod, adByNatural, adByCmInfo))
        val feedRes = BilibiliPayloadSanitizer.sanitizePayload(feed, BilibiliConfig())
        assertEquals(3, feedRes.removedCount)
        assertEquals(1, feed.items.size)

        val commercialOrder = SplashOrder(isAd = true, adCb = "cb_917", splashCreativeId = 123L)
        val nonAdOrder = SplashOrder(isAd = false, adCb = null, splashCreativeId = 0L)
        assertTrue(BilibiliPayloadSanitizer.isCommercialSplashOrder(commercialOrder))
        assertFalse(BilibiliPayloadSanitizer.isCommercialSplashOrder(nonAdOrder))
        assertTrue(BilibiliPayloadSanitizer.isCommercialSplashOrder(SplashShowStrategy(commercialOrder)))
        assertFalse(BilibiliPayloadSanitizer.isCommercialSplashOrder(BrandSplashData(isAd = true)))
        assertFalse(BilibiliPayloadSanitizer.isCommercialSplashOrder(EventSplashData(isAd = true)))

        val showResp = SplashShowResponse(mutableListOf(SplashShowStrategy(commercialOrder), SplashShowStrategy(nonAdOrder)))
        val splashRes = BilibiliPayloadSanitizer.sanitizePayload(showResp, BilibiliConfig())
        assertEquals(1, splashRes.removedCount)
        assertEquals(1, showResp.strategyList.size)
        assertSame(nonAdOrder, showResp.strategyList.first().splashContent)
    }

    @Test
    fun sanitizerHandlesObfuscatedKViewReplyKMainListReplyDynamicSneakingAdAndSearchAdItem() {
        // KViewReply with obfuscated field names (a/b) and immutable list
        val organicCard = FakeRelateCard(relateCardType = "AV", cm = null, cmStock = null)
        val adCard = FakeRelateCard(relateCardType = "CM_STOCK", cm = null, cmStock = Any())
        val adCardCm = FakeRelateCard(relateCardType = "AV", cm = Any(), cmStock = null)
        val relates = FakeKRelates(java.util.Collections.unmodifiableList(listOf(organicCard, adCard, adCardCm)))
        val intro = FakeKIntro(listOf(FakeKModule(relates)))
        val tab = FakeKTab(listOf(FakeKTabModule(intro)))
        val kViewReply = KViewReply(a = Any(), b = tab)

        val viewRes = BilibiliPayloadSanitizer.sanitizePayload(kViewReply, BilibiliConfig())
        assertEquals(3, viewRes.removedCount) // top cm + 2 relate ad cards
        assertEquals(null, kViewReply.getCm())
        assertEquals(1, relates.getCards().size)
        assertSame(organicCard, relates.getCards().first())

        // Dynamic ModuleSneakingAd
        val sneakingDyn = DynamicItem(
            cardType = "DYNAMIC_TYPE_WORD",
            modules = listOf(DynamicModule(moduleType = "MODULE_TYPE_SNEAKING_AD", moduleSneakingAdFlag = true))
        )
        val dynReply = DynAllReply(DynamicList(mutableListOf(DynamicItem(cardType = "DYNAMIC_TYPE_AV"), sneakingDyn)))
        val dynRes = BilibiliPayloadSanitizer.sanitizePayload(dynReply, BilibiliConfig())
        assertEquals(1, dynRes.removedCount)
        assertEquals(1, dynReply.dynamicList.list.size)

        // SearchAdItem class name & Item.hasCm()
        val organicSearch = SearchItem(cardType = "video", gotoType = "av", isAd = false)
        val searchAd = SearchAdItem()
        val cmSearch = FakeSearchCmItem(cmPresent = true)
        val searchAll = SearchResultAll(java.util.Collections.unmodifiableList(listOf(organicSearch, searchAd, cmSearch)))
        val searchRes = BilibiliPayloadSanitizer.sanitizePayload(searchAll, BilibiliConfig())
        assertEquals(2, searchRes.removedCount)
        assertEquals(1, searchAll.getItems().size)
        assertSame(organicSearch, searchAll.getItems().first())

        // KMainListReply with obfuscated fields + subjectTopCards
        val keepTop = FakeTopCard(cm = null)
        val adTop = FakeTopCard(cm = Any())
        val kReply = KMainListReply(a = Any(), b = java.util.Collections.unmodifiableList(listOf(keepTop, adTop)))
        val replyRes = BilibiliPayloadSanitizer.sanitizePayload(kReply, BilibiliConfig())
        assertEquals(2, replyRes.removedCount)
        assertEquals(null, kReply.getCm())
        assertEquals(1, kReply.getSubjectTopCards().size)
        assertSame(keepTop, kReply.getSubjectTopCards().first())
    }

    @Test
    fun targetResolverMatchesKntrMossCallbackAndClassicServiceSignatures() {
        val resolver = BilibiliTargetResolver(javaClass.classLoader!!, null, "9.17.0-9170300")
        assertTrue(resolver.isKntrMossCallbackInterface(FakeKntrCallback::class.java))
        assertFalse(resolver.isKntrMossCallbackInterface(FakeNonKntrCallback::class.java))
        assertTrue(resolver.declaresOnNextObject(FakeMossHandler::class.java))
    }

    @Test
    fun hostConfigStoreLoadsBilibiliConfigFromFile() {
        val dir = tempFolder.newFolder("bili_host")
        val filesDir = File(dir, "files").apply { mkdirs() }
        val cfgFile = File(filesDir, BilibiliConstants.CONFIG_FILE_NAME)
        cfgFile.writeText(
            """{"globalEnabled":true,"bilibiliMasterEnabled":true,"bilibiliRemoveSplashAds":false,"bilibiliRemovePlayerDetailAds":true}""",
            Charsets.UTF_8
        )
        val store = HostConfigStore(asyncRefreshEnabled = false)
        val parsed = BilibiliConfigParser.parseJson(store.getFileSnapshot(cfgFile))
        assertFalse(parsed.effectiveRemoveSplashAds)
        assertTrue(parsed.effectiveRemoveFeedAds)
        assertTrue(parsed.effectiveRemoveDynamicSearchAds)
        assertTrue(parsed.effectiveRemovePlayerDetailAds)
    }

    private class SampleTarget {
        @Suppress("unused")
        fun handle(payload: Any): Any = payload
    }
}

private class FakeSplashEntry(
    @JvmField val isAd: Boolean = false,
    @JvmField val isAdLoc: Boolean = false,
    @JvmField val adCb: String? = null
)

private class FakeSplashData(
    @JvmField val splashList: MutableList<FakeSplashEntry>
)

private class FakeBasicIndexItem(
    private val adCard: Boolean,
    private val naturalAdCard: Boolean,
    @JvmField val cmInfo: Any?
) {
    fun isAdCard(): Boolean = adCard
    fun isNatualAdCard(): Boolean = naturalAdCard
}

private interface FakeKntrCallback {
    fun onNext(value: Any)
    fun onError(error: Throwable)
}

private interface FakeNonKntrCallback {
    fun onNext(value: Any)
}

private interface FakeMossHandler {
    fun onNext(value: Any)
}
