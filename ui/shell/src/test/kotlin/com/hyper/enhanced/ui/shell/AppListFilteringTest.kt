package com.hyper.enhanced.ui.shell

import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.RegisteredSchemeTarget
import com.hyper.enhanced.data.api.SchemeRuleAction
import com.hyper.enhanced.data.api.SchemeRuleEntry
import com.hyper.enhanced.ui.shell.settings.AppListFilter
import com.hyper.enhanced.ui.shell.settings.AppListSort
import com.hyper.enhanced.ui.shell.settings.SchemeListFilter
import com.hyper.enhanced.ui.shell.settings.SchemeListSort
import com.hyper.enhanced.ui.shell.settings.filterAndSortApps
import com.hyper.enhanced.ui.shell.settings.filterAndSortSchemes
import org.junit.Assert.assertEquals
import org.junit.Test

class AppListFilteringTest {

    private val sampleApps = listOf(
        FilterableAppItem("com.zeta.chat", "Zeta", isSystemApp = false),
        FilterableAppItem("com.alpha.notes", "Alpha", isSystemApp = false),
        FilterableAppItem("com.android.browser", "浏览器", isSystemApp = true),
        FilterableAppItem("com.miui.mishare", "小米互传", isSystemApp = true),
        FilterableAppItem("tv.danmaku.bili", "哔哩哔哩", isSystemApp = false)
    )

    private val selected = setOf("com.zeta.chat", "com.miui.mishare")

    private fun runFilter(
        filter: AppListFilter,
        sort: AppListSort,
        query: String = ""
    ): List<String> = filterAndSortApps(
        items = sampleApps,
        filter = filter,
        sort = sort,
        query = query,
        labelSelector = { it.label },
        packageSelector = { it.packageName },
        isSystemSelector = { it.isSystemApp },
        isSelectedSelector = { it.packageName in selected }
    ).map { it.packageName }

    @Test
    fun filterModesPartitionUserSystemSelectedAndAll() {
        assertEquals(
            listOf("com.zeta.chat", "com.alpha.notes", "tv.danmaku.bili"),
            runFilter(AppListFilter.USER, AppListSort.SELECTED_FIRST)
        )
        assertEquals(
            listOf("com.miui.mishare", "com.android.browser"),
            runFilter(AppListFilter.SYSTEM, AppListSort.SELECTED_FIRST)
        )
        assertEquals(
            listOf("com.zeta.chat", "com.miui.mishare"),
            runFilter(AppListFilter.SELECTED, AppListSort.NAME_ASC)
        )
        assertEquals(5, runFilter(AppListFilter.ALL, AppListSort.NAME_ASC).size)
    }

    @Test
    fun sortModesAndCaseInsensitiveQueryWorkTogether() {
        assertEquals(
            listOf("com.zeta.chat", "com.miui.mishare", "com.alpha.notes", "tv.danmaku.bili", "com.android.browser"),
            runFilter(AppListFilter.ALL, AppListSort.SELECTED_FIRST)
        )
        assertEquals(
            listOf("com.alpha.notes", "com.android.browser", "com.miui.mishare", "com.zeta.chat", "tv.danmaku.bili"),
            runFilter(AppListFilter.ALL, AppListSort.PACKAGE_ASC)
        )
        assertEquals(
            listOf("com.alpha.notes"),
            runFilter(AppListFilter.USER, AppListSort.NAME_ASC, query = " ALPHA ")
        )
        assertEquals(
            listOf("com.miui.mishare"),
            runFilter(AppListFilter.ALL, AppListSort.NAME_ASC, query = "MISHARE")
        )
        assertEquals(
            emptyList<String>(),
            runFilter(AppListFilter.USER, AppListSort.NAME_ASC, query = "mishare")
        )
    }

    private val sampleSchemes = listOf(
        RegisteredSchemeItem(
            scheme = "weixin",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.tencent.mm", "微信", ".ui.LauncherUI", isSystemApp = false),
                RegisteredSchemeTarget("com.tencent.mm", "微信", ".plugin.webview.StubUI", isSystemApp = false)
            )
        ),
        RegisteredSchemeItem(
            scheme = "https",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.android.browser", "浏览器", ".BrowserActivity", isSystemApp = true),
                RegisteredSchemeTarget("com.edge.browser", "Edge", ".Main", isSystemApp = false),
                RegisteredSchemeTarget("org.mozilla.firefox", "Firefox", ".App", isSystemApp = false)
            )
        ),
        RegisteredSchemeItem(
            scheme = "tel",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.contacts", "电话", ".DialtactsActivity", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "alipay",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.eg.android.AlipayGphone", "支付宝", ".AlipayLogin", isSystemApp = false)
            )
        ),
        RegisteredSchemeItem(
            scheme = "mailto",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.email", "电子邮件", ".MailActivity", isSystemApp = true),
                RegisteredSchemeTarget("com.google.android.gm", "Gmail", ".ConversationListActivity", isSystemApp = false)
            )
        )
    )

    private val sampleSchemeRules = mapOf(
        "alipay" to SchemeRuleEntry(
            scheme = "alipay",
            action = SchemeRuleAction.BLOCK_EXTERNAL
        ),
        "https" to SchemeRuleEntry(
            scheme = "https",
            action = SchemeRuleAction.PIN_TARGET,
            pinnedTargetPackage = "com.edge.browser"
        ),
        "weixin" to SchemeRuleEntry(
            scheme = "weixin",
            action = SchemeRuleAction.ALLOW
        )
    )

    private fun runSchemeFilter(
        filter: SchemeListFilter,
        sort: SchemeListSort,
        query: String = "",
        allowProtected: Boolean = false
    ): List<String> = filterAndSortSchemes(
        items = sampleSchemes,
        rules = sampleSchemeRules,
        allowProtectedSystemSchemes = allowProtected,
        filter = filter,
        sort = sort,
        query = query
    ).map { it.scheme }

    @Test
    fun schemeFilterModesPartitionAllUserConfiguredAndProtected() {
        assertEquals(
            listOf("alipay", "https", "weixin", "mailto", "tel"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.CONFIGURED_FIRST)
        )
        assertEquals(
            listOf("alipay", "https", "weixin", "mailto"),
            runSchemeFilter(SchemeListFilter.USER_APPS, SchemeListSort.CONFIGURED_FIRST)
        )
        assertEquals(
            listOf("alipay", "https"),
            runSchemeFilter(SchemeListFilter.CONFIGURED, SchemeListSort.CONFIGURED_FIRST)
        )
        assertEquals(
            listOf("mailto", "tel"),
            runSchemeFilter(SchemeListFilter.PROTECTED, SchemeListSort.CONFIGURED_FIRST)
        )
    }

    @Test
    fun schemeSortModesOrderAndDeduplicateTargetPackages() {
        assertEquals(
            listOf("alipay", "https", "mailto", "tel", "weixin"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC)
        )
        // https: 3 distinct pkgs; mailto: 2 distinct pkgs;
        // alipay/weixin/tel: 1 distinct pkg each (weixin has 2 activities of same pkg),
        // tie-break: configured first (alipay), then scheme asc (tel, weixin)
        assertEquals(
            listOf("https", "mailto", "alipay", "tel", "weixin"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.TARGET_COUNT_DESC)
        )
    }

    @Test
    fun schemeSearchMatchesSuffixTargetsAndPolicyKeywords() {
        assertEquals(
            listOf("weixin"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = " WEIXIN:// ")
        )
        assertEquals(
            listOf("weixin"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "webview.stubui")
        )
        assertEquals(
            listOf("mailto"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "gmail")
        )
        assertEquals(
            listOf("https"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "COM.EDGE.BROWSER")
        )
        assertEquals(
            listOf("alipay"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "禁止")
        )
        assertEquals(
            listOf("mailto", "tel"),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "已保护", allowProtected = false)
        )
        assertEquals(
            emptyList<String>(),
            runSchemeFilter(SchemeListFilter.ALL, SchemeListSort.SCHEME_ASC, query = "已保护", allowProtected = true)
        )
    }
}
