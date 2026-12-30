package com.hyper.enhanced.platform.rootapi

import com.hyper.enhanced.root.ContentBindValue
import com.hyper.enhanced.root.ContentColumnType
import com.hyper.enhanced.root.DiagnosticsLogWhitelist
import com.hyper.enhanced.root.RootAction
import com.hyper.enhanced.root.RootDispatchResult
import com.hyper.enhanced.root.RootGateway

/**
 * 唯一默认实现：所有操作仅经由 [RootGateway.dispatch] 执行，禁止直连 `libsu` 或 Shell。
 */
class GatewayBackedRootPorts(
    private val callerId: String
) : HostConfigSyncPort,
    HostProcessControlPort,
    SelfPermissionPort,
    ScopedStoragePort,
    ScopedBroadcastPort,
    ScopedContentPort,
    ScopedDiagnosticsLogPort,
    ScopedPackageResolverPort {

    suspend fun isRootGranted(): Boolean = RootGateway.isRootGranted(callerId)

    override suspend fun writeSystemHookConfig(content: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.WriteSystemHookConfig(content),
            callerId
        ).toPortResult()
    }

    override suspend fun writeHostHookConfig(
        targetPackage: String,
        content: String,
        includeDeviceProtected: Boolean
    ): RootPortResult {
        return RootGateway.dispatch(
            RootAction.WriteHostHookConfig(
                targetPackage = targetPackage,
                content = content,
                includeDeviceProtected = includeDeviceProtected
            ),
            callerId
        ).toPortResult()
    }

    override suspend fun isHostDataDirPresent(targetPackage: String): Boolean {
        return RootGateway.dispatch(
            RootAction.CheckHostDataDirPresent(targetPackage),
            callerId
        ).isSuccess
    }

    override suspend fun forceStopHostPackage(targetPackage: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.ForceStopHostPackage(targetPackage),
            callerId
        ).toPortResult()
    }

    override suspend fun restartSystemUi(): RootPortResult {
        return RootGateway.dispatch(RootAction.RestartSystemUi, callerId).toPortResult()
    }

    override suspend fun rebootDevice(): RootPortResult {
        return RootGateway.dispatch(RootAction.RebootDevice, callerId).toPortResult()
    }

    override suspend fun grantSelfPermissions(
        permissions: List<String>,
        appOps: Map<String, String>,
        selfPackageName: String
    ): RootPortResult {
        return RootGateway.dispatch(
            RootAction.GrantSelfPermissions(
                selfPackageName = selfPackageName,
                permissions = permissions,
                appOps = appOps
            ),
            callerId
        ).toPortResult()
    }

    override suspend fun writeScopedFile(slotId: String, content: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.WriteScopedFile(slotId = slotId, content = content),
            callerId
        ).toPortResult()
    }

    override suspend fun readScopedFile(slotId: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.ReadScopedFile(slotId = slotId),
            callerId
        ).toPortResult()
    }

    override suspend fun deleteScopedFile(slotId: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.DeleteScopedFile(slotId = slotId),
            callerId
        ).toPortResult()
    }

    override suspend fun sendScopedBroadcast(broadcastId: String): RootPortResult {
        return RootGateway.dispatch(
            RootAction.SendScopedBroadcast(broadcastId = broadcastId),
            callerId
        ).toPortResult()
    }

    override suspend fun queryScopedContent(
        ruleId: String,
        externalIdColumn: String,
        externalIds: Set<Int>
    ): RootPortResult {
        return RootGateway.dispatch(
            RootAction.QueryScopedContent(
                ruleId = ruleId,
                externalIdColumn = externalIdColumn,
                externalIds = externalIds
            ),
            callerId
        ).toPortResult()
    }

    override suspend fun upsertScopedContent(
        ruleId: String,
        existingRowId: Long?,
        externalId: Int,
        externalIdColumn: String,
        values: List<PortContentValue>,
        uriColumnChecks: Map<String, List<String>>
    ): RootPortResult {
        val mappedValues = values.map { bind ->
            ContentBindValue(
                column = bind.column,
                type = when (bind.type) {
                    PortColumnType.INT -> ContentColumnType.INT
                    PortColumnType.LONG -> ContentColumnType.LONG
                    PortColumnType.STRING -> ContentColumnType.STRING
                },
                value = bind.value
            )
        }
        return RootGateway.dispatch(
            RootAction.UpsertScopedContent(
                ruleId = ruleId,
                existingRowId = existingRowId,
                externalId = externalId,
                externalIdColumn = externalIdColumn,
                values = mappedValues,
                uriColumnChecks = uriColumnChecks
            ),
            callerId
        ).toPortResult()
    }

    override suspend fun deleteScopedContent(
        ruleId: String,
        rowId: Long,
        externalIdColumn: String,
        externalIds: Set<Int>
    ): RootPortResult {
        return RootGateway.dispatch(
            RootAction.DeleteScopedContent(
                ruleId = ruleId,
                rowId = rowId,
                externalIdColumn = externalIdColumn,
                externalIds = externalIds
            ),
            callerId
        ).toPortResult()
    }

    override suspend fun readScopedLogcat(
        tags: Set<String>,
        maxLines: Int,
        minLevel: String
    ): RootPortResult {
        return RootGateway.dispatch(
            RootAction.ReadScopedLogcat(
                tags = tags,
                maxLines = maxLines,
                minLevel = minLevel
            ),
            callerId
        ).toPortResult()
    }

    override fun allowedTags(): Set<String> = DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS

    override suspend fun dumpPackageResolvers(): RootPortResult {
        return RootGateway.dispatch(RootAction.DumpPackageResolvers, callerId).toPortResult()
    }

    private fun RootDispatchResult.toPortResult(): RootPortResult {
        return RootPortResult(
            isSuccess = isSuccess,
            code = code,
            stdout = stdout,
            stderr = stderr,
            rejectedByPolicy = rejectedByPolicy
        )
    }

    companion object {
        fun forCaller(callerId: String): GatewayBackedRootPorts = GatewayBackedRootPorts(callerId)
    }
}
