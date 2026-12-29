package com.hyper.enhanced.coolapk

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CoolApkPurifierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseDefaultsMatchUpstreamSafeDefaults() {
        val blank = CoolApkConfigParser.parse(null)
        val malformed = CoolApkConfigParser.parse("{bad-json")

        for (cfg in listOf(blank, malformed)) {
            assertTrue(cfg.isMasterActive)
            assertTrue(cfg.effectiveRemoveSplashAds)
            assertTrue(cfg.effectiveRemoveFeedSponsor)
            assertTrue(cfg.effectiveRemoveReplySponsor)
            assertFalse(cfg.effectiveRemoveDetailSponsor)
            assertFalse(cfg.effectiveRemoveRelatedData)
            assertFalse(cfg.effectiveRemoveSameTopicFeed)
            assertFalse(cfg.effectiveRemoveTopicDeviceRecommend)
            assertFalse(cfg.effectiveRemoveAutoComment)
            assertFalse(cfg.effectiveRemoveSearchHotWords)
            assertFalse(cfg.effectiveRemoveSearchHotRankings)
            assertFalse(cfg.effectiveBlockSelfUpdate)
            assertEquals(0, cfg.effectiveHiddenBottomNavMask)
            assertTrue(cfg.hasAnyActiveFeature)
        }
    }

    @Test
    fun threeLayerGateDisablesAllFeaturesWhenGlobalOrMasterOff() {
        val globalOff = CoolApkConfigParser.parse(
            """
            {
              "globalEnabled": false,
              "coolapkMasterEnabled": true,
              "coolapkRemoveSplashAds": true,
              "coolapkRemoveFeedSponsor": true,
              "coolapkHiddenBottomNavMask": 4
            }
            """.trimIndent()
        )
        assertFalse(globalOff.isMasterActive)
        assertFalse(globalOff.hasAnyActiveFeature)
        assertEquals(0, globalOff.effectiveHiddenBottomNavMask)

        val masterOff = CoolApkConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "coolapkMasterEnabled": false,
              "coolapkRemoveSplashAds": true,
              "coolapkHiddenBottomNavMask": 4
            }
            """.trimIndent()
        )
        assertFalse(masterOff.isMasterActive)
        assertFalse(masterOff.hasAnyActiveFeature)
        assertEquals(0, masterOff.effectiveHiddenBottomNavMask)

        val allSubOff = CoolApkConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "coolapkMasterEnabled": true,
              "coolapkRemoveSplashAds": false,
              "coolapkRemoveFeedSponsor": false,
              "coolapkRemoveReplySponsor": false,
              "coolapkHiddenBottomNavMask": 0
            }
            """.trimIndent()
        )
        assertTrue(allSubOff.isMasterActive)
        assertFalse(allSubOff.hasAnyActiveFeature)
    }

    @Test
    fun bottomNavOnlyActiveStillPassesGateAndSanitizesInvalidMask() {
        val navOnly = CoolApkConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "coolapkMasterEnabled": true,
              "coolapkRemoveSplashAds": false,
              "coolapkRemoveFeedSponsor": false,
              "coolapkRemoveReplySponsor": false,
              "coolapkHiddenBottomNavMask": 4
            }
            """.trimIndent()
        )
        assertTrue(navOnly.hasAnyActiveFeature)
        assertEquals(CoolApkConstants.NAV_BIT_POST, navOnly.effectiveHiddenBottomNavMask)

        // Hiding all 4 page tabs (mask=27 or 31) is invalid and must fail-open to 0
        val hideAllPages = CoolApkConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "coolapkMasterEnabled": true,
              "coolapkRemoveSplashAds": false,
              "coolapkRemoveFeedSponsor": false,
              "coolapkRemoveReplySponsor": false,
              "coolapkHiddenBottomNavMask": 27
            }
            """.trimIndent()
        )
        assertEquals(0, hideAllPages.effectiveHiddenBottomNavMask)
        assertFalse(hideAllPages.hasAnyActiveFeature)

        assertEquals(0, CoolApkConfig.sanitizeBottomNavMask(-1))
        assertEquals(0, CoolApkConfig.sanitizeBottomNavMask(31))
        assertEquals(0, CoolApkConfig.sanitizeBottomNavMask(64))
        assertEquals(
            CoolApkConstants.NAV_BIT_DIGITAL or CoolApkConstants.NAV_BIT_POST,
            CoolApkConfig.sanitizeBottomNavMask(
                CoolApkConstants.NAV_BIT_DIGITAL or CoolApkConstants.NAV_BIT_POST
            )
        )
    }

    @Test
    fun upstreamPurifierJsonMappingCoversAllTwelveSwitches() {
        val cfg = CoolApkConfig(
            globalEnabled = true,
            masterEnabled = true,
            removeSplashAds = true,
            removeFeedSponsor = false,
            removeReplySponsor = true,
            removeDetailSponsor = true,
            removeRelatedData = true,
            removeSameTopicFeed = true,
            removeTopicDeviceRecommend = true,
            removeAutoComment = true,
            removeSearchHotWords = true,
            removeSearchHotRankings = true,
            blockSelfUpdate = true,
            hiddenBottomNavMask = CoolApkConstants.NAV_BIT_POST
        )
        val root = JSONObject(String(CoolApkConfigParser.toUpstreamPurifierJsonBytes(cfg), Charsets.UTF_8))
        assertEquals(2, root.getInt("schema"))
        assertEquals("none", root.getString("pendingAdaptation"))
        assertEquals(CoolApkConstants.NAV_BIT_POST, root.getInt("hiddenBottomNavigationItems"))

        val options = root.getJSONObject("options")
        assertTrue(options.getBoolean("remove_splash_ads"))
        assertFalse(options.getBoolean("remove_feed_sponsor"))
        assertTrue(options.getBoolean("remove_reply_sponsor"))
        assertTrue(options.getBoolean("remove_detail_sponsor"))
        assertTrue(options.getBoolean("remove_related_data"))
        assertTrue(options.getBoolean("remove_same_topic_feed"))
        assertTrue(options.getBoolean("remove_topic_device_recommend"))
        assertTrue(options.getBoolean("remove_auto_comment"))
        assertTrue(options.getBoolean("remove_search_hot_words"))
        assertTrue(options.getBoolean("remove_search_hot_rankings"))
        assertTrue(options.getBoolean("block_self_update"))
    }

    @Test
    fun exclusiveUnitStatusWriterWritesExpectedSchema() {
        val dir = tempFolder.newFolder("coolapk_files")
        val statusWriter = HostStatusWriter(
            pidProvider = { 1001 },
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
            packageName = CoolApkConstants.PKG_COOLAPK,
            unitId = CoolApkConstants.UNIT_ID,
            state = HookHealthState.OK
        )
        assertNotNull(written)
        val json = JSONObject(written!!.readText(Charsets.UTF_8))
        assertEquals(CoolApkConstants.UNIT_ID, json.getString("unitId"))
        assertTrue(json.getBoolean("ok"))
        assertFalse(json.getBoolean("partial"))
        assertEquals("OK", json.getString("state"))
    }

    @Test
    fun bundledTargetManifestAssetContainsValidatedProfiles() {
        val stream = javaClass.classLoader?.getResourceAsStream("coolapk_target_manifest.json")
        assertNotNull("coolapk_target_manifest.json must be packaged in module assets", stream)
        val root = JSONObject(stream!!.bufferedReader(Charsets.UTF_8).use { it.readText() })
        assertEquals(1, root.getInt("schema"))
        val profiles = root.getJSONArray("profiles")
        assertTrue(profiles.length() >= CoolApkConstants.AUDITED_VERSION_CODES.size)
        val versionCodes = HashSet<Long>()
        for (i in 0 until profiles.length()) {
            val profile = profiles.getJSONObject(i)
            assertEquals("validated", profile.getString("status"))
            versionCodes.add(profile.getLong("versionCode"))
        }
        for (audited in CoolApkConstants.AUDITED_VERSION_CODES) {
            assertTrue("Missing audited versionCode=$audited in manifest", audited in versionCodes)
        }
    }

    @Test
    fun hostConfigStoreLoadsCoolApkConfigFromFile() {
        val dir = tempFolder.newFolder("host_data")
        val filesDir = File(dir, "files").apply { mkdirs() }
        val cfgFile = File(filesDir, CoolApkConstants.CONFIG_FILE_NAME)
        cfgFile.writeText(
            """{"globalEnabled":true,"coolapkMasterEnabled":true,"coolapkBlockSelfUpdate":true}""",
            Charsets.UTF_8
        )
        val store = HostConfigStore(asyncRefreshEnabled = false)
        val parsed = CoolApkConfigParser.parseJson(store.getFileSnapshot(cfgFile))
        assertTrue(parsed.effectiveBlockSelfUpdate)
        assertTrue(parsed.effectiveRemoveSplashAds)
        assertFalse(parsed.effectiveRemoveAutoComment)
    }
}
