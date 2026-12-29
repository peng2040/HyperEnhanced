package com.hyper.enhanced.bilibili.reply

class MainListReply(
    private val cmPresent: Boolean
) {
    fun hasCm(): Boolean = cmPresent
    fun toBuilder(): Builder = Builder(cmPresent)

    class Builder(private var cmPresent: Boolean) {
        fun clearCm(): Builder {
            cmPresent = false
            return this
        }

        fun build(): MainListReply = MainListReply(cmPresent)
    }
}
