package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.platform.rootapi.RootPortResult
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class XiaoAiMusicRouteTraceReaderTest {

    @Test
    fun parsesRedactsSortsAndLimitsTraceEntries() {
        val raw = """
            {
              "schemaVersion": 1,
              "updatedAtMs": 1798047005000,
              "entries": [
                {
                  "timestampMs": 1798047001000,
                  "channel": "CLASSIC_AUTO_PLAY",
                  "trackSummary": "周杰伦 · 晴天 token=secret123456",
                  "targetPackage": "com.salt.music",
                  "reason": "redirect_default_custom"
                },
                {
                  "timestampMs": 1798047005000,
                  "channel": "LLM_MEDIA_TOOL",
                  "trackSummary": "陈奕迅 · 富士山下 13812345678",
                  "targetPackage": "com.md3music.md3music",
                  "reason": "redirect_default_custom"
                },
                {
                  "timestampMs": 1798047003000,
                  "channel": "PLAYBACK_CONTROLLER",
                  "trackSummary": "<resume>",
                  "targetPackage": "com.salt.music",
                  "reason": "wake_no_active_session"
                }
              ]
            }
        """.trimIndent()

        val parsed = XiaoAiMusicRouteTraceReader.parseTraceJson(raw, limit = 2)
        assertEquals(2, parsed.size)
        assertEquals("LLM_MEDIA_TOOL", parsed[0].channel)
        assertEquals("com.md3music.md3music", parsed[0].targetPackage)
        assertFalse(parsed[0].trackSummary.contains("13812345678"))
        assertTrue(parsed[0].trackSummary.contains("<PHONE>"))

        assertEquals("PLAYBACK_CONTROLLER", parsed[1].channel)

        val all = XiaoAiMusicRouteTraceReader.parseTraceJson(raw, limit = 20)
        assertEquals(3, all.size)
        assertFalse(all[2].trackSummary.contains("secret123456"))
        assertTrue(all[2].trackSummary.contains("<REDACTED>"))
    }

    @Test
    fun readsViaScopedStoragePortUsingReadOnlyTraceSlot() = runTest {
        val requestedSlots = mutableListOf<String>()
        val payload = """
            {
              "schemaVersion": 1,
              "entries": [
                {
                  "timestampMs": 1798047009000,
                  "channel": "SONG_LIST",
                  "trackSummary": "<resume>",
                  "targetPackage": "com.salt.music",
                  "reason": "redirect_song_list"
                }
              ]
            }
        """.trimIndent()

        val fakeStorage = object : ScopedStoragePort {
            override suspend fun writeScopedFile(slotId: String, content: String) =
                RootPortResult(false, -403, rejectedByPolicy = true)

            override suspend fun readScopedFile(slotId: String): RootPortResult {
                requestedSlots += slotId
                return if (slotId == XiaoAiFeatureManifest.SLOT_MUSIC_ROUTE_TRACE) {
                    RootPortResult(true, 0, stdout = payload.lines())
                } else {
                    RootPortResult(false, -403, rejectedByPolicy = true)
                }
            }

            override suspend fun deleteScopedFile(slotId: String) =
                RootPortResult(false, -403, rejectedByPolicy = true)
        }

        val records = XiaoAiMusicRouteTraceReader.readRecentTraces(fakeStorage)
        assertEquals(listOf(XiaoAiFeatureManifest.SLOT_MUSIC_ROUTE_TRACE), requestedSlots)
        assertEquals(1, records.size)
        assertEquals("SONG_LIST", records[0].channel)
        assertEquals("com.salt.music", records[0].targetPackage)

        val text = XiaoAiMusicRouteTraceReader.formatSummaryText(records, ZoneId.of("Asia/Shanghai"))
        assertTrue(text.contains("SONG_LIST -> com.salt.music"))
    }

    @Test
    fun returnsEmptyGracefullyOnMissingOrCorruptTraceJson() {
        assertTrue(XiaoAiMusicRouteTraceReader.parseTraceJson("").isEmpty())
        assertTrue(XiaoAiMusicRouteTraceReader.parseTraceJson("{invalid").isEmpty())
        assertEquals("暂无小爱点歌路由命中轨迹", XiaoAiMusicRouteTraceReader.formatSummaryText(emptyList()))
    }
}
