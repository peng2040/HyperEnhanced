package com.hyper.enhanced.contract

/**
 * Shared top-level Hook configuration and status file path conventions.
 * Intentionally excludes domain-specific preference keys.
 */
object HookConfigKeys {
    const val KEY_GLOBAL_ENABLED = "globalEnabled"
    const val HOOK_CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
    const val HOOK_STATUS_FILENAME = "hyper_enhanced_hook_status.json"
    const val SYSTEM_CONFIG_DIR = "/data/system/hyper_enhanced"
    const val SYSTEM_HOOK_CONFIG_PATH = "$SYSTEM_CONFIG_DIR/hook_config.json"

    private const val UNIT_STATUS_PREFIX = "hyper_enhanced_status_"
    private const val UNIT_STATUS_SUFFIX = ".json"
    private val UNSAFE_SEGMENT_CHARS = Regex("[^A-Za-z0-9_.-]")

    fun hostCeConfigPath(packageName: String): String =
        "/data/data/$packageName/files/$HOOK_CONFIG_FILENAME"

    fun hostDeConfigPath(packageName: String): String =
        "/data/user_de/0/$packageName/files/$HOOK_CONFIG_FILENAME"

    fun hostCeStatusPath(packageName: String, unitId: String? = null): String {
        val fileName = statusFileName(unitId)
        return "/data/data/$packageName/files/$fileName"
    }

    fun hostDeStatusPath(packageName: String, unitId: String? = null): String {
        val fileName = statusFileName(unitId)
        return "/data/user_de/0/$packageName/files/$fileName"
    }

    fun statusFileName(unitId: String?): String {
        val sanitized = unitId?.trim()?.takeIf { it.isNotEmpty() }?.let(::sanitizeUnitId)
        return if (sanitized == null) {
            HOOK_STATUS_FILENAME
        } else {
            "$UNIT_STATUS_PREFIX$sanitized$UNIT_STATUS_SUFFIX"
        }
    }

    fun sanitizeUnitId(unitId: String): String =
        UNSAFE_SEGMENT_CHARS.replace(unitId.trim(), "_").replace("..", "_")
}
