package com.hyper.enhanced.root

/**
 * 固定白名单宿主 logcat 诊断读取策略常量。
 * 严格禁止任意 shell 参数、命令拼接或非白名单 Tag 读取。
 */
object DiagnosticsLogWhitelist {
    const val MIN_LINES_LIMIT = 1
    const val DEFAULT_MAX_LINES = 120
    const val MAX_LINES_LIMIT = 500
    const val MAX_TAGS_PER_REQUEST = 16
    const val MAX_LINE_CHARS = 1024

    val ALLOWED_LEVELS: Set<String> = setOf("V", "D", "I", "W", "E", "F", "S")

    val ALLOWED_LOGCAT_TAGS: Set<String> = linkedSetOf(
        "HyperEnhanced",
        "RootGateway",
        "DebugAction",
        "CLI",
        "Calendar",
        "XiaoAi",
        "DeskClock",
        "Passkey",
        "Native",
        "SystemUI",
        "Zygisk",
        "CoolApk",
        "Bilibili",
        "SuperLyric",
        "Fanqie",
        "SystemTweaks",
        "IntentResolver"
    )

    fun isAllowedTag(tag: String, snapshotAllowed: Set<String> = ALLOWED_LOGCAT_TAGS): Boolean {
        return RootHardSafety.isSafeLogcatTag(tag) &&
            tag in ALLOWED_LOGCAT_TAGS &&
            tag in snapshotAllowed
    }
}
