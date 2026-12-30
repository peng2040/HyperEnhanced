package com.hyper.enhanced.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicHookCatalogTest {

    @Test
    fun publicCatalogRegistersOnlyFirstPartySystemScopes() {
        val catalog = HyperEnhancedHookCatalog.buildDefault()
        assertTrue(
            "publicStable must keep system_server plugins (incl. SuperLyric system service)",
            catalog.systemServerPlugins.isNotEmpty()
        )
        val expected = setOf(
            "com.android.systemui",
            "com.android.calendar",
            "com.miui.voiceassist",
            "com.android.deskclock",
            "com.android.settings",
            "com.miui.securitycenter",
            "com.xiaomi.scanner",
            "com.android.contacts",
            "com.android.intentresolver"
        )
        assertEquals(expected, catalog.registeredPackages)

        val forbidden = listOf(
            "com.dragon.read",
            "com.coolapk.market",
            "tv.danmaku.bili",
            "com.miui.player",
            "com.netease.cloudmusic",
            "com.tencent.qqmusic",
            "com.spotify.music"
        )
        for (pkg in forbidden) {
            assertFalse("publicStable must exclude $pkg", pkg in catalog.registeredPackages)
        }
    }
}
