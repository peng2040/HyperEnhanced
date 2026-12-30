package com.hyper.enhanced.xiaoai.hook

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiHookQueryAndPolicyTest {

    @Test
    fun parsesMusicPlayInstructionAndBuildsQuery() {
        val raw = """
            {
              "mediaType": "music",
              "packageName": "smart",
              "query": "播放周杰伦的晴天",
              "playIndex": 0,
              "items": [
                {"audio_name": "晴天", "artist_name": "周杰伦", "album_name": "叶惠美"}
              ]
            }
        """.trimIndent()
        val parsed = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(raw)
        assertNotNull(parsed)
        assertEquals("晴天", parsed!!.song)
        assertEquals("周杰伦", parsed.artist)
        assertEquals("周杰伦 晴天", XiaoAiMusicQueryExtractor.buildSearchQuery(parsed))
    }

    @Test
    fun respectsExplicitCpAndCustomSourcePolicy() {
        assertTrue(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("qq_music", "com.salt.music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("smart", "com.salt.music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("com.salt.music", "com.salt.music"))

        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "smart",
                defaultCustomPkg = "com.salt.music",
                isRequestedPkgInstalled = true,
                explicitCpSpecified = false
            )
        )
        assertFalse(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "com.tencent.qqmusic",
                defaultCustomPkg = "com.salt.music",
                isRequestedPkgInstalled = true,
                explicitCpSpecified = true
            )
        )
    }

    @Test
    fun injectsFallbackPlayInstructionUsingOrgJson() {
        val updated = XiaoAiMusicQueryExtractor.ensurePlayInstructionInSearchResponse(
            responseJson = """{"status":"ok"}""",
            defaultCustomPkg = "com.salt.music",
            fallbackRequest = MusicPlayRequest(song = "稻香", artist = "周杰伦")
        )
        val obj = JSONObject(updated!!)
        assertEquals("music", obj.getString("mediaType"))
        val instruction = obj.getJSONObject("playInstruction")
        assertEquals("com.salt.music", instruction.getString("packageName"))
        assertEquals("周杰伦 稻香", instruction.getString("query"))
    }

    @Test
    fun buildsSettingsPatchJsWithExpectedFlags() {
        val js = XiaoAiHookPlugin.buildXiaoAiSettingsPatchJs(reviveAcademic = true, takeoverReminder = false)
        assertTrue(js.contains("reviveAcademic: true"))
        assertTrue(js.contains("takeoverReminder: false"))
        assertTrue(js.contains("HyperEnhancedBridge.openIcsImport"))
    }

    @Test
    fun redirectsVirtualOfficialMiuiPlayerAndNormalizesGenericPlayPhrase() {
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "com.miui.player",
                defaultCustomPkg = "com.md3music.md3music",
                isRequestedPkgInstalled = false,
                explicitCpSpecified = false
            )
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "com.miui.player",
                defaultCustomPkg = "com.md3music.md3music",
                isRequestedPkgInstalled = true,
                explicitCpSpecified = false
            )
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.buildSearchQuery(MusicPlayRequest(rawQuery = "播放音乐"))
        )
    }

    @Test
    fun normalizesSongListPackagesAndRespectsInstalledOtherOfficialCp() {
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayFavorites", "")
        )
        assertEquals(
            "com.tencent.qqmusic",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayFavorites", "com.tencent.qqmusic")
        )
        assertEquals(
            "com.tencent.qqmusic",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayFavorites", "qq_music")
        )
        assertEquals(
            "com.miui.player",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayFavorites", "com.miui.player")
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayLocalMusic", "")
        )
        assertEquals(
            "com.netease.cloudmusic",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayLocalMusic", "netease")
        )
        assertEquals(
            "com.netease.cloudmusic",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage(
                "AudioPlayer.PlayLocalMusic",
                "com.netease.cloudmusic"
            )
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage("AudioPlayer.PlayLocalMusic", "unknown_cp")
        )

        assertFalse(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "com.netease.cloudmusic",
                defaultCustomPkg = "com.md3music.md3music",
                isRequestedPkgInstalled = true,
                explicitCpSpecified = true
            )
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                requestedPkg = "com.netease.cloudmusic",
                defaultCustomPkg = "com.md3music.md3music",
                isRequestedPkgInstalled = false,
                explicitCpSpecified = true
            )
        )
    }

    @Test
    fun parsesMusicPlayHelperDataJsonWithOriginSongFallbackAndEmptyInputs() {
        val fullJson = """
            [
              {"origin_song": "七里香", "song": "七里香 (Live)", "artist": "周杰伦", "album_name": "七里香"}
            ]
        """.trimIndent()
        val parsed = XiaoAiMusicQueryExtractor.parseMusicPlayHelperDataJson(fullJson, "com.miui.player")
        assertEquals("七里香", parsed.song)
        assertEquals("周杰伦", parsed.artist)
        assertEquals("七里香", parsed.album)
        assertEquals("com.miui.player", parsed.requestedPackage)

        val fallbackSongJson = """
            [
              {"origin_song": "", "song": "稻香", "artist": "周杰伦", "album_name": "魔杰座"}
            ]
        """.trimIndent()
        val fallbackParsed = XiaoAiMusicQueryExtractor.parseMusicPlayHelperDataJson(
            fallbackSongJson,
            "com.netease.cloudmusic"
        )
        assertEquals("稻香", fallbackParsed.song)
        assertEquals("周杰伦", fallbackParsed.artist)
        assertEquals("魔杰座", fallbackParsed.album)
        assertEquals("com.netease.cloudmusic", fallbackParsed.requestedPackage)

        val emptyParsed = XiaoAiMusicQueryExtractor.parseMusicPlayHelperDataJson("", " com.tencent.qqmusic ")
        assertEquals("", emptyParsed.song)
        assertEquals("com.tencent.qqmusic", emptyParsed.requestedPackage)

        val invalidParsed = XiaoAiMusicQueryExtractor.parseMusicPlayHelperDataJson("{not-an-array", "smart")
        assertEquals("", invalidParsed.song)
        assertEquals("smart", invalidParsed.requestedPackage)
    }
}
