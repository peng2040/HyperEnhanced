package com.hyper.enhanced.platform.hookcatalog

/**
 * 宿主重启生效策略声明。
 */
enum class HostRestartPolicy {
    FORCE_STOP_HOST,
    RESTART_SYSTEM_UI,
    REBOOT_DEVICE,
    NONE
}

/**
 * 单个 Hook 单元在宿主侧的健康状态文件元信息。
 */
data class UnitStatusSpec(
    val unitId: String,
    val healthKey: String,
    val ceStatusPath: String? = null,
    val deStatusPath: String? = null,
    val deviceProtected: Boolean = false,
    val optional: Boolean = false
)

/**
 * 宿主包画像元数据（无 Root / 无 Compose / 无具体业务逻辑）。
 */
data class HostPackageProfile(
    val packageName: String,
    val ceConfigPath: String? = null,
    val deConfigPath: String? = null,
    val restartPolicy: HostRestartPolicy = HostRestartPolicy.FORCE_STOP_HOST,
    val isSystemServer: Boolean = false,
    val unitStatusSpecs: List<UnitStatusSpec> = emptyList()
)
