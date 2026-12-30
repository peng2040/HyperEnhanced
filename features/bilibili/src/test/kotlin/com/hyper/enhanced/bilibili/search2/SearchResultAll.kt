package com.hyper.enhanced.bilibili.search2

class SearchAdItem

class FakeSearchCmItem(
    private val cmPresent: Boolean
) {
    fun hasCm(): Boolean = cmPresent
}

class SearchResultAll(
    private var a: List<Any>
) {
    fun getItems(): List<Any> = a
}
