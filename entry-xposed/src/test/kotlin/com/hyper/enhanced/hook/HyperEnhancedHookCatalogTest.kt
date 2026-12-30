package com.hyper.enhanced.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperEnhancedHookCatalogTest {

    @Test
    fun entryPointClassNameContractIsPreserved() {
        assertEquals(
            "com.hyper.enhanced.hook.HyperEnhancedHookEntry",
            HyperEnhancedHookEntry::class.java.name
        )
    }

    @Test
    fun catalogCoversAllExpectedJavaScopePackagesAndSystemServer() {
        val catalog = HyperEnhancedHookCatalog.buildDefault()

        val expectedSystemPlugins = setOf(
            "intent-resolver",
            "passkey",
            "superlyric",
            "system-tweaks-media-volume"
        )
        assertEquals(expectedSystemPlugins, catalog.systemServerPlugins.map { it.pluginId }.toSet())

        val expectedPackages = setOf(
            "com.android.calendar",
            "com.miui.voiceassist",
            "com.android.deskclock",
            "com.android.systemui",
            "com.android.settings",
            "com.miui.securitycenter",
            "com.xiaomi.scanner",
            "com.android.contacts",
            "com.android.intentresolver",
            "com.dragon.read",
            "com.coolapk.market",
            "tv.danmaku.bili",
            "com.apple.android.music",
            "cn.wenyu.bodian",
            "com.kugou.android",
            "com.kugou.android.lite",
            "com.luna.music",
            "com.maxmpz.audioplayer",
            "cmccwm.mobilemusic",
            "com.miui.player",
            "cn.kuwo.player",
            "cn.kuwo.kwmusiccar",
            "com.netease.cloudmusic",
            "com.tencent.qqmusic",
            "com.salt.music",
            "com.spotify.music"
        )
        assertEquals(expectedPackages, catalog.registeredPackages)

        // Multi-plugin hosts must both receive dispatch
        assertEquals(
            setOf("system-tweaks-media-volume", "systemui-icons"),
            catalog.pluginsForPackage("com.android.systemui").map { it.pluginId }.toSet()
        )
        assertEquals(
            setOf("passkey", "system-tweaks-settings-google"),
            catalog.pluginsForPackage("com.android.settings").map { it.pluginId }.toSet()
        )
        assertEquals(
            setOf("passkey", "system-tweaks-securitycenter-traffic"),
            catalog.pluginsForPackage("com.miui.securitycenter").map { it.pluginId }.toSet()
        )

        // All 14 plugins registered with unique IDs
        assertEquals(14, catalog.allPlugins.size)
    }
}
