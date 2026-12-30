package com.hyper.enhanced.root

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.logging.LogRedactor
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicReference

/**
 * 业务无关的 Root 执行网关。
 *
 * 核心安全不变量：
 * 1. [freezePolicy] 在进程生命周期内仅允许调用一次，二次调用抛 [IllegalStateException]。
 * 2. 策略冻结前 fail-closed，拒绝一切非 [RootAction.CheckRootGranted] 请求。
 * 3. 硬性安全底线由 [RootHardSafety] 强制执行，不可被任何 Feature 策略覆盖。
 * 4. 所有请求（无论允许/拒绝）均记录至容量为 [MAX_AUDIT_RECORDS] 的环形审计缓冲。
 */
object RootGateway {

    private const val TAG = "RootGateway"
    private const val MAX_AUDIT_RECORDS = 100

    private val policyRef = AtomicReference<RootPolicySnapshot?>(null)

    @Volatile
    private var executor: RootShellExecutor = LibSuRootShellExecutor

    private val auditLock = Any()
    private val auditLog = ArrayDeque<RootAuditRecord>(MAX_AUDIT_RECORDS)

    fun init() {
        executor.init()
    }

    /**
     * 启动期一次性冻结全量 Root 策略快照。
     * @throws IllegalStateException 若策略已经被冻结。
     */
    fun freezePolicy(snapshot: RootPolicySnapshot) {
        if (!policyRef.compareAndSet(null, snapshot)) {
            throw IllegalStateException("RootGateway policy is already frozen and cannot be overwritten")
        }
        HyperLog.i(
            TAG,
            "Root policy frozen: callers=${snapshot.callers.size}, probes=${snapshot.healthProbes.size}"
        )
    }

    fun isPolicyFrozen(): Boolean = policyRef.get() != null

    fun currentPolicy(): RootPolicySnapshot? = policyRef.get()

    suspend fun isRootGranted(callerId: String): Boolean {
        return dispatch(RootAction.CheckRootGranted, callerId).isSuccess
    }

    fun recentAuditLogs(): List<RootAuditRecord> = synchronized(auditLock) {
        auditLog.toList()
    }

    fun shellQuote(value: String): String = RootPolicyEngine.shellQuote(value)

    fun escapeContentBindValue(input: String): String = RootPolicyEngine.escapeContentBindValue(input)

    internal fun resetForTesting(
        snapshot: RootPolicySnapshot? = null,
        customExecutor: RootShellExecutor? = null
    ) {
        policyRef.set(snapshot)
        executor = customExecutor ?: LibSuRootShellExecutor
        synchronized(auditLock) {
            auditLog.clear()
        }
    }

    suspend fun dispatch(action: RootAction, callerId: String): RootDispatchResult {
        val startedAt = System.currentTimeMillis()
        val actionName = action.auditName
        val snapshot = policyRef.get()

        val policyError = RootPolicyEngine.validate(snapshot, action, callerId)
        if (policyError != null) {
            val safeError = LogRedactor.redactPayload(policyError, maxChars = 320)
            HyperLog.w(TAG, "Denied $callerId -> $actionName: $safeError")
            val rejected = RootDispatchResult(
                isSuccess = false,
                code = -403,
                stderr = listOf(safeError),
                rejectedByPolicy = true
            )
            recordAudit(
                callerId = callerId,
                actionName = actionName,
                level = action.level,
                allowed = false,
                success = false,
                exitCode = rejected.code,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                rejectReason = safeError
            )
            return rejected
        }

        val result = executeAuthorized(snapshot, action, callerId)
        recordAudit(
            callerId = callerId,
            actionName = actionName,
            level = action.level,
            allowed = true,
            success = result.isSuccess,
            exitCode = result.code,
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
            rejectReason = null
        )
        return result
    }

    private suspend fun executeAuthorized(
        snapshot: RootPolicySnapshot?,
        action: RootAction,
        callerId: String
    ): RootDispatchResult {
        if (action is RootAction.CheckRootGranted) {
            val granted = executor.isRootGranted()
            return RootDispatchResult(isSuccess = granted, code = if (granted) 0 else 1)
        }

        val frozen = requireNotNull(snapshot) { "Policy snapshot missing after validation" }
        val callerPolicy = requireNotNull(frozen.callerPolicy(callerId)) {
            "Caller policy missing after validation for $callerId"
        }

        return when (action) {
            RootAction.CheckRootGranted -> error("Handled above")

            is RootAction.ReadWhitelistedProp -> {
                executor.exec("getprop ${RootPolicyEngine.shellQuote(action.propName)}")
                    .toDispatchResult()
            }

            is RootAction.ReadScopedLogcat -> {
                val cmd = RootPolicyEngine.buildScopedLogcatCommand(action)
                val raw = executor.exec(cmd)
                RootDispatchResult(
                    isSuccess = raw.isSuccess,
                    code = raw.code,
                    stdout = raw.stdout
                        .takeLast(action.maxLines)
                        .map { LogRedactor.redactPayload(it, maxChars = DiagnosticsLogWhitelist.MAX_LINE_CHARS) },
                    stderr = raw.stderr
                        .map { LogRedactor.redactPayload(it, maxChars = DiagnosticsLogWhitelist.MAX_LINE_CHARS) },
                    rejectedByPolicy = false
                )
            }

            RootAction.ScanHealthFiles -> {
                val probes = if (callerId in frozen.healthScanCallers) {
                    frozen.healthProbes
                } else {
                    callerPolicy.healthProbes
                }
                if (probes.isEmpty()) {
                    RootDispatchResult(isSuccess = true, code = 0, stdout = emptyList())
                } else {
                    val script = RootPolicyEngine.buildHealthScanScript(probes)
                    executor.exec(script).toDispatchResult()
                }
            }

            RootAction.DumpPackageResolvers -> {
                executor.exec("dumpsys package resolvers").toDispatchResult()
            }

            is RootAction.CheckHostDataDirPresent -> {
                val qCe = RootPolicyEngine.shellQuote("/data/data/${action.targetPackage}")
                val qDe = RootPolicyEngine.shellQuote("/data/user_de/0/${action.targetPackage}")
                executor.exec("[ -d $qCe ] || [ -d $qDe ]").toDispatchResult()
            }

            is RootAction.WriteSystemHookConfig -> {
                executor.writeSystemConfig(
                    targetPath = HookConfigKeys.SYSTEM_HOOK_CONFIG_PATH,
                    content = action.content
                ).toDispatchResult()
            }

            is RootAction.WriteHostHookConfig -> {
                val cePath = HookConfigKeys.hostCeConfigPath(action.targetPackage)
                val ceRes = executor.writeFileForPackage(
                    targetPackage = action.targetPackage,
                    targetPath = cePath,
                    content = action.content
                )
                if (!action.includeDeviceProtected) {
                    return ceRes.toDispatchResult()
                }
                val dePath = HookConfigKeys.hostDeConfigPath(action.targetPackage)
                val deRes = executor.writeDeviceProtectedFileForPackage(
                    targetPackage = action.targetPackage,
                    targetPath = dePath,
                    content = action.content
                )
                val combinedSuccess = ceRes.isSuccess && deRes.isSuccess
                RootDispatchResult(
                    isSuccess = combinedSuccess,
                    code = when {
                        combinedSuccess -> 0
                        !ceRes.isSuccess -> ceRes.code
                        else -> deRes.code
                    },
                    stdout = ceRes.stdout + deRes.stdout,
                    stderr = ceRes.stderr + deRes.stderr,
                    rejectedByPolicy = false
                )
            }

            is RootAction.WriteScopedFile -> {
                val slot = callerPolicy.allowedFileSlotsById.getValue(action.slotId)
                when {
                    RootHardSafety.isSafeSystemPath(slot.path) ->
                        executor.writeSystemConfig(slot.path, action.content).toDispatchResult()
                    slot.deviceProtected || slot.path.startsWith("/data/user_de/0/") ->
                        executor.writeDeviceProtectedFileForPackage(
                            targetPackage = slot.targetPackage,
                            targetPath = slot.path,
                            content = action.content
                        ).toDispatchResult()
                    else ->
                        executor.writeFileForPackage(
                            targetPackage = slot.targetPackage,
                            targetPath = slot.path,
                            content = action.content
                        ).toDispatchResult()
                }
            }

            is RootAction.DeleteScopedFile -> {
                val slot = callerPolicy.allowedFileSlotsById.getValue(action.slotId)
                executor.exec("rm -f ${RootPolicyEngine.shellQuote(slot.path)}").toDispatchResult()
            }

            is RootAction.ReadScopedFile -> {
                val slot = callerPolicy.allowedFileSlotsById.getValue(action.slotId)
                executor.exec("cat ${RootPolicyEngine.shellQuote(slot.path)}").toDispatchResult()
            }

            is RootAction.SendScopedBroadcast -> {
                val b = callerPolicy.allowedBroadcastsById.getValue(action.broadcastId)
                executor.exec(
                    "am broadcast -a ${RootPolicyEngine.shellQuote(b.action)} -p ${RootPolicyEngine.shellQuote(b.targetPackage)}"
                ).toDispatchResult()
            }

            is RootAction.QueryScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById.getValue(action.ruleId)
                executor.exec(
                    RootPolicyEngine.buildQueryContentCommand(rule, action, callerPolicy)
                ).toDispatchResult()
            }

            is RootAction.UpsertScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById.getValue(action.ruleId)
                executor.exec(
                    RootPolicyEngine.buildUpsertContentCommand(rule, action, callerPolicy)
                ).toDispatchResult()
            }

            is RootAction.DeleteScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById.getValue(action.ruleId)
                executor.exec(
                    RootPolicyEngine.buildDeleteContentCommand(rule, action, callerPolicy)
                ).toDispatchResult()
            }

            is RootAction.GrantSelfPermissions -> {
                val qPkg = RootPolicyEngine.shellQuote(RootHardSafety.SELF_PACKAGE_NAME)
                val commands = buildList {
                    for (perm in action.permissions) {
                        add("pm grant $qPkg ${RootPolicyEngine.shellQuote(perm)}")
                    }
                    for ((op, mode) in action.appOps) {
                        add("appops set $qPkg ${RootPolicyEngine.shellQuote(op)} ${RootPolicyEngine.shellQuote(mode)}")
                    }
                }
                executor.exec(*commands.toTypedArray()).toDispatchResult()
            }

            is RootAction.ForceStopHostPackage -> {
                executor.exec("am force-stop ${RootPolicyEngine.shellQuote(action.targetPackage)}")
                    .toDispatchResult()
            }

            RootAction.RestartSystemUi -> {
                val qSysUi = RootPolicyEngine.shellQuote(RootHardSafety.PKG_SYSTEMUI)
                executor.exec("pkill -x $qSysUi || killall $qSysUi").toDispatchResult()
            }

            RootAction.RebootDevice -> {
                executor.exec("svc power reboot || reboot").toDispatchResult()
            }
        }
    }

    private fun RootCommandResult.toDispatchResult(): RootDispatchResult {
        return RootDispatchResult(
            isSuccess = isSuccess,
            code = code,
            stdout = stdout,
            stderr = stderr,
            rejectedByPolicy = false
        )
    }

    private fun recordAudit(
        callerId: String,
        actionName: String,
        level: RootCapabilityLevel,
        allowed: Boolean,
        success: Boolean,
        exitCode: Int,
        durationMs: Long,
        rejectReason: String?
    ) {
        synchronized(auditLock) {
            if (auditLog.size >= MAX_AUDIT_RECORDS) {
                auditLog.removeFirst()
            }
            auditLog.addLast(
                RootAuditRecord(
                    timestampMs = System.currentTimeMillis(),
                    callerId = callerId,
                    actionName = actionName,
                    level = level,
                    allowed = allowed,
                    success = success,
                    exitCode = exitCode,
                    durationMs = durationMs,
                    rejectReason = rejectReason
                )
            )
        }
    }
}
