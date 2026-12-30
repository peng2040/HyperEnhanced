package com.hyper.enhanced.intentresolver.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageResolversDumpParserTest {

    @Test
    fun parseSchemesExtractsDeduplicatedTargetsFromActivityTableOnly() {
        val dump = listOf(
            "Activity Resolver Table:",
            "  Full MIME Types:",
            "    image/*:",
            "      1234abcd com.example.gallery/.ViewActivity filter 1111",
            "  Schemes:",
            "    https:",
            "      abcd1234 com.android.browser/.BrowserActivity filter 2222",
            "      abcd5678 org.mozilla.firefox/org.mozilla.fenix.IntentReceiverActivity filter 3333",
            "      abcd1234 com.android.browser/.BrowserActivity filter 4444",
            "    Taobao:",
            "      deadbeef com.taobao.taobao/com.taobao.tao.TBMainActivity filter 5555",
            "    emptyscheme:",
            "  Non-Data Actions:",
            "    android.intent.action.MAIN:",
            "      9999aaaa com.example.launcher/.Main filter 6666",
            "Service Resolver Table:",
            "  Schemes:",
            "    ignoredservice:",
            "      8888bbbb com.example.svc/.MyService filter 7777"
        )

        val parsed = PackageResolversDumpParser.parseSchemes(dump)
        assertEquals(setOf("https", "taobao"), parsed.keys)
        assertEquals(
            listOf(
                PackageResolversDumpParser.ParsedSchemeTarget("com.android.browser", "com.android.browser.BrowserActivity"),
                PackageResolversDumpParser.ParsedSchemeTarget("org.mozilla.firefox", "org.mozilla.fenix.IntentReceiverActivity")
            ),
            parsed["https"]
        )
        assertEquals(
            listOf(
                PackageResolversDumpParser.ParsedSchemeTarget("com.taobao.taobao", "com.taobao.tao.TBMainActivity")
            ),
            parsed["taobao"]
        )
        assertTrue("Service Resolver Table must be ignored", "ignoredservice" !in parsed)
    }
}
