package com.hyper.enhanced.ui.shell

import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.ui.shell.settings.AppListFilter
import com.hyper.enhanced.ui.shell.settings.AppListSort
import com.hyper.enhanced.ui.shell.settings.filterAndSortApps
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
}
