package com.hyper.enhanced.bilibili.splash

class SplashOrder(
    @JvmField val isAd: Boolean = false,
    @JvmField val adCb: String? = null,
    @JvmField val splashCreativeId: Long = 0L
)

class SplashShowStrategy(
    @JvmField val splashContent: SplashOrder
)

class SplashShowResponse(
    @JvmField val strategyList: MutableList<SplashShowStrategy>
)

class BrandSplashData(
    @JvmField val isAd: Boolean = false
)

class EventSplashData(
    @JvmField val isAd: Boolean = false
)
