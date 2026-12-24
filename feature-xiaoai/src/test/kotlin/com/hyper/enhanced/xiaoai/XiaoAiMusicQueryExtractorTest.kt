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
}
