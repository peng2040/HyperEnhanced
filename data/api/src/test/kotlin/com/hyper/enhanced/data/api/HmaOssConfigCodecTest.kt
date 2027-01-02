package com.hyper.enhanced.data.api

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HmaOssConfigCodecTest {

    @Test
    fun roundTripPreservesUnknownAndAdvancedFields() {
        val raw = """
            {
              "configVersion": 95,
              "detailLog": true,
              "errorOnlyLog": false,
              "maxLogSize": 1024,
              "forceMountData": true,
              "disableActivityLaunchProtection": true,
              "altAppDataIsolation": true,
              "altVoldAppDataIsolation": false,
              "skipSystemAppDataIsolation": true,
              "defaultConfig": {"useWhitelist": true, "excludeSystemApps": false},
              "ignoredPackagesForPresets": ["com.example.ignore"],
              "settingsTemplates": {"tplA": {"settingsList": [{"name": "adb_enabled", "type": "global", "value": "0"}]}},
              "disabledHooks": [{"className": "android.app.Foo", "methodName": "bar", "argumentCount": 2}],
              "templates": {
                "默认隐藏": {
                  "isWhitelist": false,
                  "appList": ["com.resukisu.resukisu", "com.hyper.enhanced"]
                }
              },
              "scope": {
                "com.example.bank": {
                  "useWhitelist": false,
                  "excludeSystemApps": true,
                  "hideInstallationSource": true,
                  "hideSystemInstallationSource": false,
                  "excludeTargetInstallationSource": false,
                  "invertActivityLaunchProtection": true,
                  "excludeVoldIsolation": false,
                  "restrictedZygotePermissions": [1, 2],
                  "applyTemplates": ["默认隐藏"],
                  "applyPresets": ["root_apps"],
                  "applySettingTemplates": ["tplA"],
                  "applySettingsPresets": ["dev_opts"],
                  "extraSettings": {"settingsList": [{"name": "foo", "type": "secure", "value": "1"}]},
                  "extraAppList": ["bin.mt.plus"],
                  "extraOppositeAppList": []
                }
              }
            }
        """.trimIndent()

        val parsed = HmaOssConfigCodec.parseConfig(raw).getOrThrow()
        assertEquals(95, parsed.configVersion)
        assertTrue(parsed.detailLog)
        assertEquals(1024, parsed.maxLogSize)
        assertTrue(parsed.disableActivityLaunchProtection)
        assertTrue(parsed.altAppDataIsolation)
        assertEquals(listOf("com.resukisu.resukisu", "com.hyper.enhanced"), parsed.templates["默认隐藏"]?.appList)
        assertTrue(parsed.scope["com.example.bank"]?.hideInstallationSource == true)

        val updated = parsed.copy(detailLog = false)
        val encoded = HmaOssConfigCodec.encodeConfig(updated)
        val json = JSONObject(encoded)

        assertFalse(json.getBoolean("detailLog"))
        assertNotNull(json.optJSONObject("defaultConfig"))
        assertEquals(1, json.getJSONArray("ignoredPackagesForPresets").length())
        assertTrue(json.getJSONObject("settingsTemplates").has("tplA"))
        assertEquals(1, json.getJSONArray("disabledHooks").length())

        val bank = json.getJSONObject("scope").getJSONObject("com.example.bank")
        assertEquals(2, bank.getJSONArray("restrictedZygotePermissions").length())
        assertEquals("tplA", bank.getJSONArray("applySettingTemplates").getString(0))
        assertEquals("dev_opts", bank.getJSONArray("applySettingsPresets").getString(0))
        assertEquals(1, bank.getJSONObject("extraSettings").getJSONArray("settingsList").length())
    }

    @Test
    fun parsePresetCacheAndCollectRecommended() {
        val raw = """
            {
              "cache": {
                "root_apps": ["com.resukisu.resukisu"],
                "xposed": ["com.hyper.enhanced", "com.lidesheng.hyperlyric"],
                "detector_apps": ["icu.nullptr.applistdetector"]
              },
              "riskyPackageCache": ["com.tencent.mm", "com.eg.android.AlipayGphone"]
            }
        """.trimIndent()

        val cache = HmaOssConfigCodec.parsePresetCache(raw)
        assertEquals(3, cache.categories.size)
        assertEquals(2, cache.riskyPackages.size)

        val recommended = HmaOssConfigCodec.collectRecommendedHidePackages(cache)
        assertEquals(
            listOf("com.hyper.enhanced", "com.lidesheng.hyperlyric", "com.resukisu.resukisu"),
            recommended
        )
    }

    @Test
    fun mergeImportedConfigSupportsMergeAndOverwrite() {
        val current = HmaOssConfigModel(
            templates = mapOf("T1" to HmaOssTemplate(isWhitelist = false, appList = listOf("a", "b"))),
            scope = mapOf("bank.a" to HmaOssScopeEntry(applyTemplates = listOf("T1")))
        )
        val imported = HmaOssConfigModel(
            configVersion = 93,
            templates = mapOf(
                "T1" to HmaOssTemplate(isWhitelist = true, appList = listOf("b", "c")),
                "T2" to HmaOssTemplate(isWhitelist = false, appList = listOf("d"))
            ),
            scope = mapOf(
                "bank.a" to HmaOssScopeEntry(applyTemplates = listOf("T2")),
                "bank.b" to HmaOssScopeEntry(applyTemplates = listOf("T1"))
            )
        )

        val merged = HmaOssConfigCodec.mergeImportedConfig(current, imported, overwrite = false)
        assertFalse(merged.templates["T1"]!!.isWhitelist)
        assertEquals(listOf("a", "b", "c"), merged.templates["T1"]!!.appList)
        assertEquals(listOf("d"), merged.templates["T2"]!!.appList)
        assertEquals(listOf("T1", "T2"), merged.scope["bank.a"]!!.applyTemplates)
        assertEquals(listOf("T1"), merged.scope["bank.b"]!!.applyTemplates)
        assertEquals(95, merged.configVersion)

        val overwritten = HmaOssConfigCodec.mergeImportedConfig(current, imported, overwrite = true)
        assertTrue(overwritten.templates["T1"]!!.isWhitelist)
        assertEquals(listOf("b", "c"), overwritten.templates["T1"]!!.appList)
        assertEquals(95, overwritten.configVersion)
    }

    @Test
    fun parseStatusAndInvalidConfigTolerance() {
        val (workMode, uid) = HmaOssConfigCodec.parseStatus("""{"workMode":1,"managerUid":10318}""")
        assertEquals(1, workMode)
        assertEquals(10318, uid)

        assertTrue(HmaOssConfigCodec.parseConfig("").isFailure)
        assertTrue(HmaOssConfigCodec.parseConfig("{not-json").isFailure)
        assertEquals(null to null, HmaOssConfigCodec.parseStatus("bad"))
    }
}
