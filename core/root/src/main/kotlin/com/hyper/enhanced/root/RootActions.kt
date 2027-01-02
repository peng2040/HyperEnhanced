package com.hyper.enhanced.root

enum class RootCapabilityLevel {
    READ_ONLY,
    HOST_CONFIG_WRITE,
    FEATURE_DATA_WRITE,
    PRIVILEGED_CONTROL
}

enum class ContentColumnType(val cliFlag: String) {
    INT("i"),
    LONG("l"),
    STRING("s")
}

data class ContentBindValue(
    val column: String,
    val type: ContentColumnType,
    val value: String
)

enum class SystemlessMountOp(val cliArg: String) {
    APPLY("apply"),
    STATUS("status"),
    SYNC("sync"),
    UMOUNT("umount")
}

enum class FpCalibrationOp {
    CREATE_PROFILE,
    DELETE_PROFILE,
    CLEAR_RUNTIME_CACHE,
    STOP_MFP_DAEMON,
    START_MFP_DAEMON,
    RESTART_MFP_DAEMON,
    LAUNCH_GOODIX_CALIBRATION,
    RESTORE_FACTORY_CALISTATE
}

/**
 * 通用、业务无关的 Root 原语动作集合。
 */
sealed interface RootAction {
    val level: RootCapabilityLevel
    val auditName: String

    data object CheckRootGranted : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "CheckRootGranted"
    }

    data class ReadWhitelistedProp(val propName: String) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadWhitelistedProp"
    }

    data class ReadScopedLogcat(
        val tags: Set<String>,
        val maxLines: Int = DiagnosticsLogWhitelist.DEFAULT_MAX_LINES,
        val minLevel: String = "I"
    ) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadScopedLogcat"
    }

    data object ScanHealthFiles : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ScanHealthFiles"
    }

    data object DumpPackageResolvers : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "DumpPackageResolvers"
    }

    data class CheckHostDataDirPresent(val targetPackage: String) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "CheckHostDataDirPresent"
    }

    data class WriteSystemHookConfig(val content: String) : RootAction {
        override val level = RootCapabilityLevel.HOST_CONFIG_WRITE
        override val auditName = "WriteSystemHookConfig"
    }

    data class WriteHostHookConfig(
        val targetPackage: String,
        val content: String,
        val includeDeviceProtected: Boolean = false
    ) : RootAction {
        override val level = RootCapabilityLevel.HOST_CONFIG_WRITE
        override val auditName = "WriteHostHookConfig"
    }

    data class WriteScopedFile(
        val slotId: String,
        val content: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "WriteScopedFile"
    }

    data class DeleteScopedFile(
        val slotId: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "DeleteScopedFile"
    }

    data class ReadScopedFile(
        val slotId: String
    ) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadScopedFile"
    }

    data class SendScopedBroadcast(
        val broadcastId: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "SendScopedBroadcast"
    }

    data class QueryScopedContent(
        val ruleId: String,
        val externalIdColumn: String = "external_id",
        val externalIds: Set<Int> = emptySet()
    ) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "QueryScopedContent"
    }

    data class UpsertScopedContent(
        val ruleId: String,
        val existingRowId: Long?,
        val externalId: Int,
        val externalIdColumn: String = "external_id",
        val values: List<ContentBindValue>,
        val uriColumnChecks: Map<String, List<String>> = emptyMap()
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "UpsertScopedContent"
    }

    data class DeleteScopedContent(
        val ruleId: String,
        val rowId: Long,
        val externalIdColumn: String = "external_id",
        val externalIds: Set<Int> = emptySet()
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "DeleteScopedContent"
    }

    data class GrantSelfPermissions(
        val selfPackageName: String,
        val permissions: List<String>,
        val appOps: Map<String, String> = emptyMap()
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "GrantSelfPermissions"
    }

    data class ForceStopHostPackage(val targetPackage: String) : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "ForceStopHostPackage"
    }

    data object RestartSystemUi : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "RestartSystemUi"
    }

    data object RebootDevice : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "RebootDevice"
    }

    data object ReadSystemlessBackendState : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadSystemlessBackendState"
    }

    data class RunSystemlessMount(
        val op: SystemlessMountOp,
        val ruleId: String? = null
    ) : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "RunSystemlessMount"
    }

    data class WriteSystemlessMountRule(
        val ruleId: String,
        val content: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "WriteSystemlessMountRule"
    }

    data class DeleteSystemlessMountRule(
        val ruleId: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "DeleteSystemlessMountRule"
    }

    data class WriteFpProfilesMeta(
        val content: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "WriteFpProfilesMeta"
    }

    data class ManageFpCalibration(
        val op: FpCalibrationOp,
        val profileId: String? = null
    ) : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "ManageFpCalibration"
    }

    data object ReadHmaOssState : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadHmaOssState"
    }

    data class WriteHmaOssConfig(
        val content: String,
        val createBackup: Boolean = true
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "WriteHmaOssConfig"
    }

    data class RestoreHmaOssBackup(
        val backupName: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "RestoreHmaOssBackup"
    }

    data object ReadPifState : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
        override val auditName = "ReadPifState"
    }

    data class WritePifConfig(
        val targetPath: String,
        val content: String,
        val createBackup: Boolean = true
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "WritePifConfig"
    }

    data class RestorePifBackup(
        val targetPath: String,
        val backupName: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
        override val auditName = "RestorePifBackup"
    }

    data object RestartGmsUnstable : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
        override val auditName = "RestartGmsUnstable"
    }
}

data class RootDispatchResult(
    val isSuccess: Boolean,
    val code: Int,
    val stdout: List<String> = emptyList(),
    val stderr: List<String> = emptyList(),
    val rejectedByPolicy: Boolean = false
) {
    val outputText: String get() = (stdout + stderr).joinToString("\n").trim()
}

data class RootAuditRecord(
    val timestampMs: Long,
    val callerId: String,
    val actionName: String,
    val level: RootCapabilityLevel,
    val allowed: Boolean,
    val success: Boolean,
    val exitCode: Int,
    val durationMs: Long,
    val rejectReason: String? = null
)
