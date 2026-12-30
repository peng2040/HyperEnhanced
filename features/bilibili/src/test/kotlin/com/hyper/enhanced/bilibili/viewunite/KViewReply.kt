package com.hyper.enhanced.bilibili.viewunite

class FakeRelateCard(
    private val relateCardType: String,
    private val cm: Any?,
    private val cmStock: Any?
) {
    fun getRelateCardType(): String = relateCardType
    fun hasCm(): Boolean = cm != null
    fun getCm(): Any? = cm
    fun hasCmStock(): Boolean = cmStock != null
    fun getCmStock(): Any? = cmStock
}

class FakeKRelates(
    private var a: List<FakeRelateCard>
) {
    fun getCards(): List<FakeRelateCard> = a
}

class FakeKModule(
    private val a: FakeKRelates
) {
    fun getRelates(): FakeKRelates = a
}

class FakeKIntro(
    private val a: List<FakeKModule>
) {
    fun getModules(): List<FakeKModule> = a
}

class FakeKTabModule(
    private val a: FakeKIntro
) {
    fun getIntroduction(): FakeKIntro = a
}

class FakeKTab(
    private val a: List<FakeKTabModule>
) {
    fun getTabModule(): List<FakeKTabModule> = a
}

class KViewReply(
    private var a: Any?,
    private val b: FakeKTab
) {
    fun getCm(): Any? = a
    fun getTab(): FakeKTab = b
}
