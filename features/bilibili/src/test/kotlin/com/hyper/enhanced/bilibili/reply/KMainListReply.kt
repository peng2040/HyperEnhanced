package com.hyper.enhanced.bilibili.reply

class FakeTopCard(
    private val cm: Any?
) {
    fun hasCm(): Boolean = cm != null
    fun getCm(): Any? = cm
}

class KMainListReply(
    private var a: Any?,
    private var b: List<FakeTopCard>
) {
    fun getCm(): Any? = a
    fun getSubjectTopCards(): List<FakeTopCard> = b
}
