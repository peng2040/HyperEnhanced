package com.hyper.enhanced.bilibili.search

class SearchAllResponse(
    @JvmField val items: MutableList<SearchItem>
)

class SearchItem(
    @JvmField val cardType: String? = null,
    @JvmField val gotoType: String? = null,
    @JvmField val isAd: Boolean = false,
    @JvmField val creativeId: Long = 0L,
    @JvmField val adCb: String? = null
)
