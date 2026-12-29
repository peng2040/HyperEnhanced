package com.hyper.enhanced.logging

/**
 * Logging severity levels ordered from most verbose to highest severity.
 * Provides compatibility mapping with the 0..3 UI log level index.
 */
enum class LogLevel(val priority: Int, val shortTag: String) {
    VERBOSE(2, "V"),
    DEBUG(3, "D"),
    INFO(4, "I"),
    WARN(5, "W"),
    ERROR(6, "E");

    fun toIndex(): Int = when (this) {
        INFO -> 0
        WARN -> 1
        ERROR -> 2
        DEBUG, VERBOSE -> 3
    }

    fun toSuperLyricIndex(): Int = toIndex()

    companion object {
        /**
         * Unified 0..3 index mapping:
         * 0 -> INFO, 1 -> WARN, 2 -> ERROR, 3 -> DEBUG.
         */
        fun fromIndex(index: Int): LogLevel = when (index) {
            0 -> INFO
            1 -> WARN
            2 -> ERROR
            3 -> DEBUG
            else -> INFO
        }

        /**
         * Matches SuperLyricConfigParser.toHookToolLogLevel:
         * 0 -> INFO, 1 -> WARN, 2 -> ERROR, 3 -> DEBUG.
         */
        fun fromSuperLyricIndex(index: Int): LogLevel = fromIndex(index)
    }
}
