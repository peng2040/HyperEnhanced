package com.hyper.enhanced.bilibili.pegasus

class PegasusFeedResponse(
    @JvmField val items: MutableList<FeedItem>
)

class FeedItem(
    @JvmField val cardGoto: String? = null,
    @JvmField val cardType: String? = null,
    @JvmField val isAd: Boolean = false,
    @JvmField val isAdLoc: Boolean = false,
    @JvmField val creativeId: Long = 0L,
    @JvmField val adCb: String? = null
)
