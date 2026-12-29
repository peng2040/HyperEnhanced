package com.hyper.enhanced.bilibili.view

class ViewReply(
    @JvmField val cms: MutableList<Any> = mutableListOf(),
    @JvmField val relates: MutableList<RelateItem> = mutableListOf()
)

class RelateItem(
    @JvmField val gotoType: String? = null,
    @JvmField val isAd: Boolean = false,
    @JvmField val cmMark: Int = 0,
    @JvmField val adCb: String? = null
)
