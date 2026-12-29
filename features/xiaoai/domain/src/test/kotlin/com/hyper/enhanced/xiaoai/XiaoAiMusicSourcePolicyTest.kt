package com.hyper.enhanced.xiaoai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiMusicSourcePolicyTest {

    @Test
    fun resolveEffectivePackages_mergesIncludeAndAutoDetectedWithStableOrder() {
        val installed = setOf(
            "com.md3music.md3music",
            "com.custom.player",
            "com.apple.android.music",
            "com.miui.player"
        )
        val result = XiaoAiMusicSourcePolicy.resolveEffectivePackages(
            autoDetectedPackages = listOf("com.md3music.md3music", "com.apple.android.music"),
            includePackages = listOf("com.custom.player", "com.md3music.md3music"),
            excludePackages = emptyList(),
            installedPackages = installed
        )
        assertEquals(
            listOf("com.custom.player", "com.md3music.md3music", "com.apple.android.music"),
            result
        )
    }

    @Test
    fun resolveEffectivePackages_respectsExcludeOverIncludeAndAutoDetected() {
        val installed = setOf(
            "com.md3music.md3music",
            "com.noise.audio",
            "com.custom.player"
        )
        val result = XiaoAiMusicSourcePolicy.resolveEffectivePackages(
            autoDetectedPackages = listOf("com.md3music.md3music", "com.noise.audio"),
            includePackages = listOf("com.custom.player", "com.noise.audio"),
            excludePackages = listOf("com.noise.audio"),
            installedPackages = installed
        )
        assertEquals(
            listOf("com.custom.player", "com.md3music.md3music"),
            result
        )
    }

    @Test
    fun resolveEffectivePackages_filtersOfficialSmartSelfXiaoAiAndUninstalled() {
        val installed = setOf(
            "smart",
            "com.miui.player",
            "com.tencent.qqmusic",
            "com.netease.cloudmusic",
            "com.kugou.android",
            "cn.kuwo.player",
            "com.miui.voiceassist",
            "com.hyper.enhanced",
            "com.md3music.md3music"
        )
        val result = XiaoAiMusicSourcePolicy.resolveEffectivePackages(
            autoDetectedPackages = listOf(
                "com.miui.player",
                "com.tencent.qqmusic",
                "com.miui.voiceassist",
                "com.hyper.enhanced",
                "com.md3music.md3music",
                "com.removed.player"
            ),
            includePackages = listOf(
                "",
                "smart",
                "com.netease.cloudmusic",
                "com.kugou.android",
                "cn.kuwo.player",
                "com.not.installed"
            ),
            excludePackages = emptyList(),
            installedPackages = installed
        )
        assertEquals(listOf("com.md3music.md3music"), result)
    }

    @Test
    fun isCustomMusicPackage_distinguishesCustomFromOfficialAndSmart() {
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage(null))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage(""))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("smart"))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("com.miui.player"))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("com.tencent.qqmusic"))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("com.netease.cloudmusic"))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("com.kugou.android"))
        assertFalse(XiaoAiMusicSourcePolicy.isCustomMusicPackage("cn.kuwo.player"))
        assertTrue(XiaoAiMusicSourcePolicy.isCustomMusicPackage("com.md3music.md3music"))
    }
}
