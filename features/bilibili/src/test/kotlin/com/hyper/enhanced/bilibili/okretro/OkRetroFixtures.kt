package com.hyper.enhanced.bilibili.okretro

class GeneralResponse(
    @JvmField val data: Any?
)

class Response(
    private var body: Any?
) {
    fun body(): Any? = body
}
