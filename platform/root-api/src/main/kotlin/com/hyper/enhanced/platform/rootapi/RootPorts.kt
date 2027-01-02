package com.hyper.enhanced.platform.rootapi

/**
 * 面向业务域与组装壳的最小权限 Root 调用结果模型，完全隐藏 `libsu` 与 Shell 细节。
 */
data class RootPortResult(
    val isSuccess: Boolean,
    val code: Int,
    val stdout: List<String> = emptyList(),
    val stderr: List<String> = emptyList(),
    val rejectedByPolicy: Boolean = false
) {
    val outputText: String get() = (stdout + stderr).joinToString("\n").trim()
}

enum class PortColumnType {
    INT,
    LONG,
    STRING
}

data class PortContentValue(
    val column: String,
    val type: PortColumnType,
    val value: String
)

/** 写系统配置 / 写 CE/DE 宿主配置 / 检查宿主数据目录。 */
interface HostConfigSyncPort {
    suspend fun writeSystemHookConfig(content: String): RootPortResult
    suspend fun writeHostHookConfig(
        targetPackage: String,
        content: String,
        includeDeviceProtected: Boolean = false
    ): RootPortResult
    suspend fun isHostDataDirPresent(targetPackage: String): Boolean
}

/** 强停白名单宿主 / 重启 SystemUI / 重启设备。 */
interface HostProcessControlPort {
    suspend fun forceStopHostPackage(targetPackage: String): RootPortResult
    suspend fun restartSystemUi(): RootPortResult
    suspend fun rebootDevice(): RootPortResult
}

/** 授予自身运行权限。 */
interface SelfPermissionPort {
    suspend fun grantSelfPermissions(
        permissions: List<String>,
        appOps: Map<String, String> = emptyMap(),
        selfPackageName: String = DEFAULT_SELF_PACKAGE
    ): RootPortResult

    companion object {
        const val DEFAULT_SELF_PACKAGE = "com.hyper.enhanced"
    }
}

/** 读写/删除受策略保护的文件槽位。 */
interface ScopedStoragePort {
    suspend fun writeScopedFile(slotId: String, content: String): RootPortResult
    suspend fun readScopedFile(slotId: String): RootPortResult
    suspend fun deleteScopedFile(slotId: String): RootPortResult
}

/** 发送策略白名单内的广播。 */
interface ScopedBroadcastPort {
    suspend fun sendScopedBroadcast(broadcastId: String): RootPortResult
}

/** 查询/Upsert/删除受策略保护的 ContentProvider 记录。 */
interface ScopedContentPort {
    suspend fun queryScopedContent(
        ruleId: String,
        externalIdColumn: String = "external_id",
        externalIds: Set<Int> = emptySet()
    ): RootPortResult

    suspend fun upsertScopedContent(
        ruleId: String,
        existingRowId: Long?,
        externalId: Int,
        externalIdColumn: String = "external_id",
        values: List<PortContentValue>,
        uriColumnChecks: Map<String, List<String>> = emptyMap()
    ): RootPortResult

    suspend fun deleteScopedContent(
        ruleId: String,
        rowId: Long,
        externalIdColumn: String = "external_id",
        externalIds: Set<Int> = emptySet()
    ): RootPortResult
}

/** 只读抓取固定白名单 Tag 的宿主 logcat 片段（返回值强制经 LogRedactor 脱敏）。 */
interface ScopedDiagnosticsLogPort {
    suspend fun readScopedLogcat(
        tags: Set<String>,
        maxLines: Int = DEFAULT_MAX_LINES,
        minLevel: String = "I"
    ): RootPortResult

    fun allowedTags(): Set<String>

    companion object {
        const val DEFAULT_MAX_LINES = 120
        const val MAX_LINES_LIMIT = 500
    }
}

/** 只读导出系统包解析表（`dumpsys package resolvers`），用于扫描全注册 Scheme。 */
interface ScopedPackageResolverPort {
    suspend fun dumpPackageResolvers(): RootPortResult
}

enum class SystemlessMountPortOp {
    APPLY,
    STATUS,
    SYNC,
    UMOUNT
}

enum class FpCalibrationPortOp {
    CREATE_PROFILE,
    DELETE_PROFILE,
    CLEAR_RUNTIME_CACHE,
    STOP_MFP_DAEMON,
    START_MFP_DAEMON,
    RESTART_MFP_DAEMON,
    LAUNCH_GOODIX_CALIBRATION,
    RESTORE_FACTORY_CALISTATE
}

/** 面向业务的 HE-systemless-API 强类型网关端口。 */
interface SystemlessApiPort {
    suspend fun readSystemlessBackendState(): RootPortResult
    suspend fun runSystemlessMount(op: SystemlessMountPortOp, ruleId: String? = null): RootPortResult
    suspend fun writeSystemlessMountRule(ruleId: String, content: String): RootPortResult
    suspend fun deleteSystemlessMountRule(ruleId: String): RootPortResult
    suspend fun writeFpProfilesMeta(content: String): RootPortResult
    suspend fun manageFpCalibration(op: FpCalibrationPortOp, profileId: String? = null): RootPortResult
}

/** 面向业务的 HMA-OSS 配置强类型网关端口。 */
interface HmaOssConfigPort {
    suspend fun readHmaOssState(): RootPortResult
    suspend fun writeHmaOssConfig(content: String, createBackup: Boolean = true): RootPortResult
    suspend fun restoreHmaOssBackup(backupName: String): RootPortResult
}

/** 面向业务的 PIF (`pif.prop` / `pif.json`) 强类型网关端口。 */
interface PifConfigPort {
    suspend fun readPifState(): RootPortResult
    suspend fun writePifConfig(targetPath: String, content: String, createBackup: Boolean = true): RootPortResult
    suspend fun restorePifBackup(targetPath: String, backupName: String): RootPortResult
    suspend fun restartGmsUnstable(): RootPortResult
}
