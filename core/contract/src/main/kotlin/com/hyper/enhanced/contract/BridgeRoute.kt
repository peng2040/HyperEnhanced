package com.hyper.enhanced.contract

/**
 * Single source of truth for module bridge Activity routing constants.
 */
object BridgeRoute {
    const val MODULE_PACKAGE = "com.hyper.enhanced"
    const val PUBLIC_MODULE_PACKAGE = "io.github.peng2040.hyperenhanced"
    val ALL_MODULE_PACKAGES: List<String> = listOf(PUBLIC_MODULE_PACKAGE, MODULE_PACKAGE)
    const val ACTIVITY_CLASS = "com.hyper.enhanced.IcsImportActivity"
    const val EXTRA_MODE = "he_bridge_mode"

    const val MODE_CALENDAR_IMPORT = "calendar_import"
    const val MODE_CALENDAR_PRESETS = "calendar_presets"
    const val MODE_CALENDAR_EXPORT = "calendar_export"
    const val MODE_XIAOAI_IMPORT = "xiaoai_import"
    const val MODE_CLASS_ALARM_CONTROL = "class_alarm_control"

    val ALL_MODES: Set<String> = setOf(
        MODE_CALENDAR_IMPORT,
        MODE_CALENDAR_PRESETS,
        MODE_CALENDAR_EXPORT,
        MODE_XIAOAI_IMPORT,
        MODE_CLASS_ALARM_CONTROL
    )

    fun isSupportedMode(mode: String?): Boolean = mode != null && mode in ALL_MODES
}
