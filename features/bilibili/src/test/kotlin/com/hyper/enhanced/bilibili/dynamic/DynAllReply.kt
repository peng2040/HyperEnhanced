package com.hyper.enhanced.bilibili.dynamic

class DynAllReply(
    @JvmField val dynamicList: DynamicList
)

class DynamicList(
    @JvmField val list: MutableList<DynamicItem>
)

class DynamicItem(
    @JvmField val cardType: String? = null,
    @JvmField val cardTypeValue: Int = -1,
    @JvmField val modules: List<DynamicModule> = emptyList()
)

class DynamicModule(
    @JvmField val moduleType: String? = null,
    private val moduleAdFlag: Boolean = false,
    private val moduleSneakingAdFlag: Boolean = false
) {
    fun hasModuleAd(): Boolean = moduleAdFlag
    fun hasModuleSneakingAd(): Boolean = moduleSneakingAdFlag
}
