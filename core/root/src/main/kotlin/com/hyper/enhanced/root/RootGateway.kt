package com.hyper.enhanced.root

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.logging.LogRedactor
import java.util.ArrayDeque
import java.util.Base64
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
                val qPkg = RootPolicyEngine.shellQuote(action.selfPackageName)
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

            RootAction.ReadSystemlessBackendState -> {
                executor.exec(buildReadSystemlessStateScript()).toDispatchResult()
            }

            is RootAction.RunSystemlessMount -> {
                val scriptPath = RootPolicyEngine.shellQuote(RootPolicyEngine.SYSTEMLESS_MOUNT_SCRIPT)
                val arg = action.op.cliArg
                val idPart = action.ruleId?.let { " ${RootPolicyEngine.shellQuote(it)}" }.orEmpty()
                val cmd = "[ -f $scriptPath ] || { echo 'MISSING_MODULE_SCRIPT'; exit 127; }; sh $scriptPath $arg$idPart"
                executor.exec(cmd).toDispatchResult()
            }

            is RootAction.WriteSystemlessMountRule -> {
                val dir = RootPolicyEngine.SYSTEMLESS_MOUNTS_DIR
                val target = "$dir/${action.ruleId}.conf"
                executor.writeSystemConfig(
                    targetPath = target,
                    content = action.content,
                    dirMode = "755",
                    fileMode = "644",
                    keepRootOwner = true
                ).toDispatchResult()
            }

            is RootAction.DeleteSystemlessMountRule -> {
                val target = "${RootPolicyEngine.SYSTEMLESS_MOUNTS_DIR}/${action.ruleId}.conf"
                executor.exec("rm -f ${RootPolicyEngine.shellQuote(target)}").toDispatchResult()
            }

            is RootAction.WriteFpProfilesMeta -> {
                val target = RootPolicyEngine.FP_PROFILES_META_PATH
                val normalized = action.content.trimEnd() + "\n"
                executor.writeSystemConfig(
                    targetPath = target,
                    content = normalized,
                    dirMode = "755",
                    fileMode = "644",
                    keepRootOwner = true
                ).toDispatchResult()
            }

            is RootAction.ManageFpCalibration -> {
                executor.exec(buildFpCalibrationScript(action)).toDispatchResult()
            }

            RootAction.ReadHmaOssState -> {
                executor.exec(buildReadHmaOssStateScript()).toDispatchResult()
            }

            is RootAction.WriteHmaOssConfig -> {
                executor.exec(buildWriteHmaOssConfigScript(action)).toDispatchResult()
            }

            is RootAction.RestoreHmaOssBackup -> {
                executor.exec(buildRestoreHmaOssBackupScript(action)).toDispatchResult()
            }

            RootAction.ReadPifState -> {
                executor.exec(buildReadPifStateScript()).toDispatchResult()
            }

            is RootAction.WritePifConfig -> {
                executor.exec(buildWritePifConfigScript(action)).toDispatchResult()
            }

            is RootAction.RestorePifBackup -> {
                executor.exec(buildRestorePifBackupScript(action)).toDispatchResult()
            }

            RootAction.RestartGmsUnstable -> {
                executor.exec("pkill -fx 'com\\.google\\.android\\.gms\\.unstable' 2>/dev/null || true; echo OK").toDispatchResult()
            }
        }
    }

    private fun buildReadPifStateScript(): String {
        val qBakDir = RootPolicyEngine.shellQuote(RootPolicyEngine.PIF_BACKUP_DIR)
        val probeLines = RootPolicyEngine.ALLOWED_PIF_PATHS.joinToString("\n") { path ->
            val q = RootPolicyEngine.shellQuote(path)
            "if [ -z \"\$found\" ] && [ -f $q ]; then found=$q; fi"
        }
        return """
            found=""
            $probeLines
            echo "===TARGET_PATH==="
            echo "${'$'}found"
            echo "===CONTENT==="
            if [ -n "${'$'}found" ]; then cat "${'$'}found"; echo ""; fi
            echo "===BACKUPS==="
            if [ -d $qBakDir ]; then
              for f in $qBakDir/pif_*; do
                [ -f "${'$'}f" ] || continue
                bn=$(basename "${'$'}f")
                sz=$(stat -c %s "${'$'}f" 2>/dev/null || echo 0)
                mt=$(stat -c %Y "${'$'}f" 2>/dev/null || echo 0)
                echo "${'$'}bn|${'$'}sz|${'$'}mt"
              done | sort -r
            fi
            echo "===END==="
        """.trimIndent()
    }

    private fun buildWritePifConfigScript(action: RootAction.WritePifConfig): String {
        val b64 = Base64.getEncoder().encodeToString(action.content.toByteArray(Charsets.UTF_8))
        val qTarget = RootPolicyEngine.shellQuote(action.targetPath)
        val qBakDir = RootPolicyEngine.shellQuote(RootPolicyEngine.PIF_BACKUP_DIR)
        val ext = if (action.targetPath.endsWith(".json", ignoreCase = true)) "json" else "prop"
        val doBackup = if (action.createBackup) "1" else "0"
        return """
            if [ -L $qTarget ]; then
              echo "PIF_TARGET_SYMLINK" >&2
              exit 57
            fi
            parent=$(dirname $qTarget)
            mkdir -p "${'$'}parent" || exit 51
            if [ "$doBackup" = "1" ] && [ -s $qTarget ]; then
              mkdir -p $qBakDir && chmod 0755 $qBakDir
              ts=$(date +%Y%m%d_%H%M%S)
              bak="$qBakDir/pif_${'$'}ts.$ext"
              cp -f $qTarget "${'$'}bak" && chmod 0600 "${'$'}bak"
              ls -1t $qBakDir/pif_* 2>/dev/null | tail -n +11 | xargs -r rm -f
            fi
            tmp="${'$'}parent/.pif.he.${'$'}${'$'}.tmp"
            rm -f "${'$'}tmp"
            cat <<'HE_B64_EOF' | base64 -d > "${'$'}tmp" || { rm -f "${'$'}tmp"; exit 52; }
$b64
HE_B64_EOF
            if [ ! -s "${'$'}tmp" ]; then
              rm -f "${'$'}tmp"
              echo "PIF_TMP_EMPTY" >&2
              exit 53
            fi
            mv -f "${'$'}tmp" $qTarget || { rm -f "${'$'}tmp"; exit 54; }
            chmod 0600 $qTarget 2>/dev/null || true
            echo "OK:$qTarget"
        """.trimIndent()
    }

    private fun buildRestorePifBackupScript(action: RootAction.RestorePifBackup): String {
        val qBak = RootPolicyEngine.shellQuote("${RootPolicyEngine.PIF_BACKUP_DIR}/${action.backupName}")
        val qTarget = RootPolicyEngine.shellQuote(action.targetPath)
        return """
            if [ -L $qTarget ]; then
              echo "PIF_TARGET_SYMLINK" >&2
              exit 57
            fi
            if [ ! -s $qBak ]; then
              echo "PIF_BACKUP_MISSING" >&2
              exit 55
            fi
            parent=$(dirname $qTarget)
            mkdir -p "${'$'}parent" || exit 51
            tmp="${'$'}parent/.pif.he.${'$'}${'$'}.restore.tmp"
            rm -f "${'$'}tmp"
            cp -f $qBak "${'$'}tmp" || { rm -f "${'$'}tmp"; exit 56; }
            chmod 0600 "${'$'}tmp" 2>/dev/null || true
            mv -f "${'$'}tmp" $qTarget || { rm -f "${'$'}tmp"; exit 54; }
            echo "OK:$qTarget"
        """.trimIndent()
    }

    private fun buildReadHmaOssStateScript(): String {
        val qModProp = RootPolicyEngine.shellQuote("${RootPolicyEngine.HMA_OSS_MODULE_DIR}/module.prop")
        val qBakDir = RootPolicyEngine.shellQuote(RootPolicyEngine.HMA_OSS_BACKUP_DIR)
        return """
            echo "===MOD_PROP==="
            if [ -f $qModProp ]; then cat $qModProp; echo ""; fi
            rt_dir=""
            for d in /data/misc/hide_my_applist_*; do
              if [ -d "${'$'}d" ]; then rt_dir="${'$'}d"; break; fi
            done
            echo "===RUNTIME_DIR==="
            echo "${'$'}rt_dir"
            echo "===STATUS_JSON==="
            if [ -n "${'$'}rt_dir" ] && [ -f "${'$'}rt_dir/status.json" ]; then cat "${'$'}rt_dir/status.json"; echo ""; fi
            echo "===PRESET_JSON==="
            if [ -n "${'$'}rt_dir" ] && [ -f "${'$'}rt_dir/preset_cache_v2.json" ]; then cat "${'$'}rt_dir/preset_cache_v2.json"; echo ""; fi
            echo "===CONFIG_JSON==="
            if [ -n "${'$'}rt_dir" ] && [ -f "${'$'}rt_dir/config.json" ]; then cat "${'$'}rt_dir/config.json"; echo ""; fi
            echo "===BACKUPS==="
            if [ -d $qBakDir ]; then
              for f in $qBakDir/config_*.json; do
                [ -f "${'$'}f" ] || continue
                bn=$(basename "${'$'}f")
                sz=$(stat -c %s "${'$'}f" 2>/dev/null || echo 0)
                mt=$(stat -c %Y "${'$'}f" 2>/dev/null || echo 0)
                echo "${'$'}bn|${'$'}sz|${'$'}mt"
              done | sort -r
            fi
            echo "===END==="
        """.trimIndent()
    }

    private fun buildWriteHmaOssConfigScript(action: RootAction.WriteHmaOssConfig): String {
        val b64 = Base64.getEncoder().encodeToString(action.content.toByteArray(Charsets.UTF_8))
        val qBakDir = RootPolicyEngine.shellQuote(RootPolicyEngine.HMA_OSS_BACKUP_DIR)
        val doBackup = if (action.createBackup) "1" else "0"
        return """
            rt_dir=""
            for d in /data/misc/hide_my_applist_*; do
              if [ -d "${'$'}d" ] && [ ! -L "${'$'}d" ]; then rt_dir="${'$'}d"; break; fi
            done
            if [ -z "${'$'}rt_dir" ]; then
              echo "HMA_RUNTIME_DIR_MISSING" >&2
              exit 41
            fi
            cfg="${'$'}rt_dir/config.json"
            if [ -L "${'$'}cfg" ]; then
              echo "HMA_CFG_SYMLINK" >&2
              exit 47
            fi
            tmp="${'$'}rt_dir/.config.json.he.${'$'}${'$'}.tmp"
            if [ "$doBackup" = "1" ] && [ -s "${'$'}cfg" ]; then
              mkdir -p $qBakDir && chmod 0755 $qBakDir
              ts=$(date +%Y%m%d_%H%M%S)
              bak="$qBakDir/config_${'$'}ts.json"
              cp -f "${'$'}cfg" "${'$'}bak" && chmod 0600 "${'$'}bak"
              ls -1t $qBakDir/config_*.json 2>/dev/null | tail -n +11 | xargs -r rm -f
            fi
            rm -f "${'$'}tmp"
            cat <<'HE_B64_EOF' | base64 -d > "${'$'}tmp" || { rm -f "${'$'}tmp"; exit 42; }
$b64
HE_B64_EOF
            if [ ! -s "${'$'}tmp" ]; then
              rm -f "${'$'}tmp"
              echo "HMA_TMP_EMPTY" >&2
              exit 43
            fi
            # 原位覆盖写入以保留 inode，触发 HMAService FileObserver(CLOSE_WRITE | ATTRIB) 热重载
            cat "${'$'}tmp" > "${'$'}cfg" || { rm -f "${'$'}tmp"; exit 44; }
            rm -f "${'$'}tmp"
            chown system:system "${'$'}cfg" 2>/dev/null || true
            chmod 0600 "${'$'}cfg" 2>/dev/null || true
            touch "${'$'}cfg" 2>/dev/null || true
            echo "OK:${'$'}cfg"
        """.trimIndent()
    }

    private fun buildRestoreHmaOssBackupScript(action: RootAction.RestoreHmaOssBackup): String {
        val qBak = RootPolicyEngine.shellQuote("${RootPolicyEngine.HMA_OSS_BACKUP_DIR}/${action.backupName}")
        return """
            if [ ! -s $qBak ]; then
              echo "HMA_BACKUP_MISSING" >&2
              exit 45
            fi
            rt_dir=""
            for d in /data/misc/hide_my_applist_*; do
              if [ -d "${'$'}d" ] && [ ! -L "${'$'}d" ]; then rt_dir="${'$'}d"; break; fi
            done
            if [ -z "${'$'}rt_dir" ]; then
              echo "HMA_RUNTIME_DIR_MISSING" >&2
              exit 41
            fi
            cfg="${'$'}rt_dir/config.json"
            if [ -L "${'$'}cfg" ]; then
              echo "HMA_CFG_SYMLINK" >&2
              exit 47
            fi
            cat $qBak > "${'$'}cfg" || exit 46
            chown system:system "${'$'}cfg" 2>/dev/null || true
            chmod 0600 "${'$'}cfg" 2>/dev/null || true
            touch "${'$'}cfg" 2>/dev/null || true
            echo "OK:${'$'}cfg"
        """.trimIndent()
    }

    private fun buildReadSystemlessStateScript(): String {
        val qModProp = RootPolicyEngine.shellQuote("${RootPolicyEngine.SYSTEMLESS_MODULE_DIR}/module.prop")
        val qZygiskJson = RootPolicyEngine.shellQuote(RootPolicyEngine.ZYGISK_STATUS_PATH)
        val qMountJson = RootPolicyEngine.shellQuote(RootPolicyEngine.SYSTEMLESS_MOUNT_STATUS_PATH)
        val qFpMeta = RootPolicyEngine.shellQuote(RootPolicyEngine.FP_PROFILES_META_PATH)
        val qFpProfiles = RootPolicyEngine.shellQuote(RootPolicyEngine.FP_PROFILES_DIR)
        val qFpPersist = RootPolicyEngine.shellQuote(RootPolicyEngine.FP_PERSIST_DIR)
        val qFpCali = RootPolicyEngine.shellQuote("${RootPolicyEngine.FP_PERSIST_DIR}/cali_data_0.so")
        return """
            echo "===MOD_PROP==="
            if [ -f $qModProp ]; then cat $qModProp; echo ""; fi
            echo "===ZYGISK_JSON==="
            if [ -f $qZygiskJson ]; then cat $qZygiskJson; echo ""; fi
            echo "===MOUNT_JSON==="
            if [ -f $qMountJson ]; then cat $qMountJson; echo ""; fi
            echo "===PROC_MOUNTS==="
            awk -v p=$qFpPersist '${'$'}2 == p || index(${'$'}2, "overlay_tmpfs") > 0 { print }' /proc/mounts 2>/dev/null || true
            echo "===FP_PROPS==="
            echo "vendor=$(getprop persist.vendor.sys.fp.vendor)"
            echo "calistate=$(getprop persist.vendor.sys.fp.calistate)"
            echo "===FP_SHA256==="
            if [ -f $qFpCali ]; then sha256sum $qFpCali 2>/dev/null | awk '{print ${'$'}1}'; fi
            echo "===FP_META==="
            if [ -f $qFpMeta ]; then cat $qFpMeta; echo ""; fi
            echo "===FP_PROFILES_FS==="
            if [ -d $qFpProfiles ]; then
              for d in $qFpProfiles/*; do
                [ -d "${'$'}d" ] || continue
                pid=$(basename "${'$'}d")
                f="${'$'}d/upper/cali_data_0.so"
                if [ -s "${'$'}f" ]; then
                  sz=$(stat -c %s "${'$'}f" 2>/dev/null || echo 0)
                  mt=$(stat -c %Y "${'$'}f" 2>/dev/null || echo 0)
                  echo "${'$'}pid|1|${'$'}sz|${'$'}mt"
                else
                  echo "${'$'}pid|0|0|0"
                fi
              done
            fi
            echo "===END==="
        """.trimIndent()
    }

    private fun buildFpCalibrationScript(action: RootAction.ManageFpCalibration): String {
        val fpPersist = RootPolicyEngine.FP_PERSIST_DIR
        val profilesDir = RootPolicyEngine.FP_PROFILES_DIR
        return when (action.op) {
            FpCalibrationOp.CREATE_PROFILE -> {
                val upper = RootPolicyEngine.shellQuote("$profilesDir/${action.profileId}/upper")
                "mkdir -p $upper && chmod 0755 $upper"
            }
            FpCalibrationOp.DELETE_PROFILE -> {
                val dir = RootPolicyEngine.shellQuote("$profilesDir/${action.profileId}")
                "rm -rf $dir"
            }
            FpCalibrationOp.CLEAR_RUNTIME_CACHE -> {
                // 硬编码白名单：仅清理动态校准缓存，严禁触碰 finger_*.so 与 auth_token_*.so
                "rm -f /data/vendor_de/0/fpdata/cali_*.so /data/vendor_de/0/fpdata/sys_cached_*.so"
            }
            FpCalibrationOp.STOP_MFP_DAEMON -> {
                "stop mfp-daemon"
            }
            FpCalibrationOp.START_MFP_DAEMON -> {
                "start mfp-daemon"
            }
            FpCalibrationOp.RESTART_MFP_DAEMON -> {
                "stop mfp-daemon && sleep 1 && start mfp-daemon"
            }
            FpCalibrationOp.LAUNCH_GOODIX_CALIBRATION -> {
                val qPersist = RootPolicyEngine.shellQuote(fpPersist)
                """
                if ! awk -v tgt=$qPersist '${'$'}2 == tgt { fs=${'$'}3 } END { exit (fs == "overlay" || fs == "tmpfs" ? 0 : 1) }' /proc/mounts; then
                  echo "OVERLAY_NOT_ACTIVE" >&2
                  exit 42
                fi
                am start --user 0 -n com.goodix.fingerprint.producttest/.SPMTActivity --ei spmttype 2 || am start --user 0 -n com.goodix.fingerprint.producttest/.MainActivity
                """.trimIndent()
            }
            FpCalibrationOp.RESTORE_FACTORY_CALISTATE -> {
                "setprop persist.vendor.sys.fp.calistate 1"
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
