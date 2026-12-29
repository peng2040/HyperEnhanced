package com.hyper.enhanced.contract

/**
 * Immutable build metadata exposed by the composition root.
 */
data class AppBuildInfo(
    val versionName: String,
    val versionCode: Long,
    val buildChannel: String = "release",
    val isPrivateBuild: Boolean = false,
    val isFirstPartyOnly: Boolean = false
)
