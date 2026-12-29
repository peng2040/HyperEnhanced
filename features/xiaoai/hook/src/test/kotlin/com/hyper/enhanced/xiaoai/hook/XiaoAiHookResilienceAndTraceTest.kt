package com.hyper.enhanced.xiaoai.hook

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HookGuardPolicy
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class XiaoAiHookResilienceAndTraceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        SafeHookGuard.resetAll()
    }

    @Test
    fun traceRecorderRedactsPiiBoundsRingAndWritesAtomically() {
        val traceFile = File(tempFolder.root, "hyper_enhanced_xiaoai_music_trace.json")
        var clock = 1_798_047_000_000L
        val recorder = XiaoAiMusicRouteTraceRecorder(
            traceFile = traceFile,
            maxEntries = 3,
            clockMs = { clock++ },
            asyncWrite = false
        )

        recorder.recordHit(
            channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_LLM_MEDIA_TOOL,
            targetPackage = "com.salt.music",
            request = MusicPlayRequest(song = "晴天 token=abc123456", artist = "周杰伦"),
            reason = "redirect_llm_media_tool"
        )
        recorder.recordHit(
            channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_CLASSIC_AUTO_PLAY,
            targetPackage = "com.md3music.md3music",
            request = MusicPlayRequest(rawQuery = "联系 13812345678 放稻香"),
            reason = "redirect_classic_autoplay"
        )
        recorder.recordHit(
            channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_PLAYBACK_CONTROLLER,
            targetPackage = "com.salt.music",
            request = null,
            reason = "wake_playback_controller"
        )
        recorder.recordHit(
            channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_SONG_LIST,
            targetPackage = "com.salt.music",
            request = null,
            reason = "redirect_play_favorites"
        )

        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.size)
        // Newest-first order and oldest entry evicted
        assertEquals(XiaoAiMusicRouteTraceRecorder.CHANNEL_SONG_LIST, snapshot[0].channel)
        assertEquals("<resume>", snapshot[0].trackSummary)
        assertEquals(XiaoAiMusicRouteTraceRecorder.CHANNEL_PLAYBACK_CONTROLLER, snapshot[1].channel)
        assertEquals(XiaoAiMusicRouteTraceRecorder.CHANNEL_CLASSIC_AUTO_PLAY, snapshot[2].channel)
        assertFalse(snapshot[2].trackSummary.contains("13812345678"))
        assertTrue(snapshot[2].trackSummary.contains("<PHONE>"))

        assertTrue(traceFile.isFile)
        val parsed = JSONObject(traceFile.readText(Charsets.UTF_8))
        assertEquals(1, parsed.getInt("schemaVersion"))
        val arr = parsed.getJSONArray("entries")
        assertEquals(3, arr.length())
        assertEquals("SONG_LIST", arr.getJSONObject(0).getString("channel"))
        // Ensure no leftover .tmp files
        val leftoverTmps = tempFolder.root.listFiles { f -> f.name.endsWith(".tmp") }.orEmpty()
        assertTrue(leftoverTmps.isEmpty())
    }

    @Test
    fun traceSummaryRedactsCredentialsInSongField() {
        val summary = XiaoAiMusicRouteTraceRecorder.buildRedactedTrackSummary(
            MusicPlayRequest(song = "夜曲 access_key=supersecret99", artist = "周杰伦")
        )
        assertFalse(summary.contains("supersecret99"))
        assertTrue(summary.contains("<REDACTED>"))
    }

    @Test
    fun lockFreeConfigSnapshotPerformsZeroDiskReadsAfterWarmup() {
        val cfgFile = File(tempFolder.root, "xiaoai_cfg.json").apply {
            writeText(
                """{"globalEnabled":true,"xiaoAiMasterEnabled":true,"xiaoAiCustomMusicSources":true}""",
                Charsets.UTF_8
            )
        }
        var now = 10_000L
        val store = HostConfigStore(
            cePathProvider = { cfgFile.path },
            minRefreshIntervalMs = 5_000L,
            clockMs = { now },
            asyncRefreshEnabled = true
        )
        val initial = store.preloadHostConfig(XiaoAiHookPlugin.PKG_XIAOAI)
        assertTrue(initial.getBoolean("xiaoAiCustomMusicSources"))
        val readsAfterPreload = store.stats().diskReads
        val statsAfterPreload = store.stats().statChecks

        repeat(50) {
            now += 10L
            val snap = store.getHostConfigSnapshot(
                XiaoAiHookPlugin.PKG_XIAOAI,
                allowBlockingColdLoad = false
            )
            assertTrue(snap.getBoolean("xiaoAiCustomMusicSources"))
        }

        assertEquals(readsAfterPreload, store.stats().diskReads)
        assertEquals(statsAfterPreload, store.stats().statChecks)
    }

    @Test
    fun safeHookGuardProtectsXiaoAiUnitAgainstReentrancyAndCircuitBreaksOnFailures() {
        val statusFile = File(tempFolder.root, "hyper_enhanced_status_${XiaoAiHookPlugin.UNIT_ID}.json")
        val writer = HostStatusWriter(
            ceStatusPathProvider = { _, _ -> statusFile.path },
            debounceWindowMs = 5L,
            asyncEnabled = true
        )
        SafeHookGuard.configureUnit(
            XiaoAiHookPlugin.UNIT_ID,
            HookGuardPolicy(maxConsecutiveFailures = 2)
        )
        SafeHookGuard.bindUnitStatus(
            unitId = XiaoAiHookPlugin.UNIT_ID,
            packageName = XiaoAiHookPlugin.PKG_XIAOAI,
            statusWriter = writer,
            degradedState = HookHealthState.PARTIAL
        )

        // 1. Reentrant call bypasses Fail-Open
        var innerBypassed = false
        val outerRes = SafeHookGuard.guardCall(
            unitId = XiaoAiHookPlugin.UNIT_ID,
            actionName = "outer",
            bypass = { "outer-bypass" }
        ) {
            val innerRes = SafeHookGuard.guardCall(
                unitId = XiaoAiHookPlugin.UNIT_ID,
                actionName = "inner",
                bypass = {
                    innerBypassed = true
                    "inner-bypass"
                }
            ) {
                "inner-run"
            }
            assertEquals("inner-bypass", innerRes)
            "outer-run"
        }
        assertEquals("outer-run", outerRes)
        assertTrue(innerBypassed)

        // 2. Two consecutive exceptions trip circuit breaker and report degraded status asynchronously
        repeat(2) {
            val res = SafeHookGuard.guardCall(
                unitId = XiaoAiHookPlugin.UNIT_ID,
                actionName = "failing",
                bypass = { "fail-open" }
            ) {
                throw IllegalStateException("boom")
            }
            assertEquals("fail-open", res)
        }
        assertTrue(SafeHookGuard.isCircuitBroken(XiaoAiHookPlugin.UNIT_ID))
        assertTrue(writer.flush(2_000L))
        assertTrue(statusFile.isFile)
        val statusJson = JSONObject(statusFile.readText(Charsets.UTF_8))
        assertTrue(statusJson.getBoolean("circuitBroken"))
        assertEquals("PARTIAL", statusJson.getString("state"))

        // 3. Subsequent calls bypass immediately without invoking block
        var blockInvoked = false
        val bypassedRes = SafeHookGuard.guardCall(
            unitId = XiaoAiHookPlugin.UNIT_ID,
            actionName = "after-trip",
            bypass = { "bypassed" }
        ) {
            blockInvoked = true
            "ran"
        }
        assertFalse(blockInvoked)
        assertEquals("bypassed", bypassedRes)

        assertTrue(SafeHookGuard.resetCircuitBreaker(XiaoAiHookPlugin.UNIT_ID))
        assertFalse(SafeHookGuard.isCircuitBroken(XiaoAiHookPlugin.UNIT_ID))
    }
}
