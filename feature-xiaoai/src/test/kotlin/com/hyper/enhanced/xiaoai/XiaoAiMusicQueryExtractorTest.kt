package com.hyper.enhanced.xiaoai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiMusicQueryExtractorTest {

    @Test
    fun buildSearchQuery_combinesArtistAndSongAndAvoidsDuplicateArtist() {
        assertEquals(
            "周杰伦 晴天",
            XiaoAiMusicQueryExtractor.buildSearchQuery(
                MusicPlayRequest(song = "《晴天》", artist = "“周杰伦”")
            )
        )
        assertEquals(
            "周杰伦 稻香",
            XiaoAiMusicQueryExtractor.buildSearchQuery(
                MusicPlayRequest(song = "周杰伦 稻香", artist = "周杰伦")
            )
        )
        assertEquals(
            "林俊杰",
            XiaoAiMusicQueryExtractor.buildSearchQuery(
                MusicPlayRequest(artist = "林俊杰")
            )
        )
        assertEquals(
            "范特西",
            XiaoAiMusicQueryExtractor.buildSearchQuery(
                MusicPlayRequest(album = "范特西")
            )
        )
        assertEquals(
            "放松的轻音乐",
            XiaoAiMusicQueryExtractor.buildSearchQuery(
                MusicPlayRequest(rawQuery = "  \"放松的轻音乐\"  ")
            )
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.buildSearchQuery(MusicPlayRequest())
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.buildSearchQuery(MusicPlayRequest(rawQuery = "放首歌"))
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.buildSearchQuery(MusicPlayRequest(rawQuery = "  随便放点音乐  "))
        )
        assertEquals(
            "",
            XiaoAiMusicQueryExtractor.buildSearchQuery(MusicPlayRequest(rawQuery = "Play Music"))
        )
    }

    @Test
    fun parseMusicPlayInstructionJson_extractsExpectedFields() {
        val json = """
            {
              "version": "1.0",
              "action": "play_list",
              "mediaType": "music",
              "packageName": "com.miui.player",
              "playIndex": 1,
              "items": [
                {"audio_name": "Track0", "artist_name": "Artist0"},
                {"audio_name": "晴天", "artist_name": "周杰伦", "album_name": "叶惠美"}
              ]
            }
        """.trimIndent()
        val parsed = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(json)
        assertNotNull(parsed)
        assertEquals("com.miui.player", parsed!!.requestedPackage)
        assertEquals("晴天", parsed.song)
        assertEquals("周杰伦", parsed.artist)
        assertEquals("叶惠美", parsed.album)
        assertTrue(parsed.hasSearchIntent())
    }

    @Test
    fun parseMusicPlayInstructionJson_handlesNonMusicEmptyAndInvalidInputs() {
        assertNull(
            XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(
                """{"mediaType":"video","packageName":"com.miui.video"}"""
            )
        )
        assertNull(XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson("not-json"))
        val emptyItems = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(
            """{"mediaType":"music","packageName":"com.miui.player","query":"放首歌","items":[]}"""
        )
        assertNotNull(emptyItems)
        assertEquals("com.miui.player", emptyItems!!.requestedPackage)
        assertEquals("放首歌", emptyItems.rawQuery)
    }

    @Test
    fun shouldRedirectToCustomApp_coversOfficialSmartInstalledAndExplicitCases() {
        val md3 = "com.md3music.md3music"
        assertFalse(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("com.miui.player", "smart", false)
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("com.miui.player", md3, false)
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("com.miui.player", md3, true, explicitCpSpecified = false)
        )
        assertFalse(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("com.tencent.qqmusic", md3, true, explicitCpSpecified = true)
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("com.tencent.qqmusic", md3, false, explicitCpSpecified = true)
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp("", md3, true)
        )
        assertTrue(
            XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(md3, md3, true)
        )
    }

    @Test
    fun isExplicitOtherCpSpecified_ignoresNeutralAndDefaultCustomApp() {
        val md3 = "com.md3music.md3music"
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified(null, md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("", md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("smart", md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("intelligent_select", md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("default", md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("MD3music", md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified(md3, md3, "MD3music"))
        assertFalse(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("unknown_cp", md3, "MD3music"))

        assertTrue(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("qq", md3, "MD3music"))
        assertTrue(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("xiaowei", md3, "MD3music"))
        assertTrue(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("com.tencent.qqmusic", md3, "MD3music"))
        assertTrue(XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified("com.spotify.music", md3, "MD3music"))
    }

    @Test
    fun ensurePlayInstructionInSearchResponse_injectsWhenMissingAndPreservesExisting() {
        val md3 = "com.md3music.md3music"
        val fallback = MusicPlayRequest(song = "晴天", artist = "周杰伦", album = "叶惠美")

        val existing = """{"mediaType":"music","playInstruction":{"version":"1.0","mediaType":"music","packageName":"com.tencent.qqmusic","items":[]}}"""
        assertEquals(
            existing,
            XiaoAiMusicQueryExtractor.ensurePlayInstructionInSearchResponse(existing, md3, fallback)
        )

        val emptySearch = """{"mediaType":"music","searchResult":{"data":{"musics":[]}}}"""
        val patched = XiaoAiMusicQueryExtractor.ensurePlayInstructionInSearchResponse(emptySearch, md3, fallback)
        assertNotNull(patched)
        assertTrue(patched!!.contains("\"searchResult\""))
        assertTrue(patched.contains("\"playInstruction\""))

        val instructionStart = patched.indexOf("\"playInstruction\":") + "\"playInstruction\":".length
        val instructionJson = patched.substring(instructionStart, patched.lastIndexOf('}'))
        val reparsed = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(instructionJson)
        assertNotNull(reparsed)
        assertEquals(md3, reparsed!!.requestedPackage)
        assertEquals("晴天", reparsed.song)
        assertEquals("周杰伦", reparsed.artist)
        assertEquals("叶惠美", reparsed.album)
    }
}
