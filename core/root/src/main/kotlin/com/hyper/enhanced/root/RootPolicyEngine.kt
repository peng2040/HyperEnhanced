package com.hyper.enhanced.root

import com.hyper.enhanced.contract.ContentProviderRuleSpec
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.RootFileSlotSpec

/**
 * 业务无关的 Root 策略校验与安全脚本构建引擎。
 *
 * 所有策略校验均先执行 [RootHardSafety] 不可覆盖的硬性安全底线，再执行冻结快照中的调用方白名单校验。
 */
internal object RootPolicyEngine {

    private val ALLOWED_APPOP_MODES = setOf("allow", "ignore", "deny", "default")
    val SAFE_SYSTEMLESS_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    const val SYSTEMLESS_MODULE_DIR = "/data/adb/modules/he_systemless_api"
    const val SYSTEMLESS_MOUNT_SCRIPT = "$SYSTEMLESS_MODULE_DIR/systemless_mount.sh"
    const val SYSTEMLESS_API_DIR = "/data/system/hyper_enhanced/systemless_api"
    const val SYSTEMLESS_MOUNTS_DIR = "$SYSTEMLESS_API_DIR/mounts.d"
    const val SYSTEMLESS_MOUNT_STATUS_PATH = "$SYSTEMLESS_API_DIR/mount_status.json"
    const val ZYGISK_STATUS_PATH = "/data/system/hyper_enhanced/zygisk_status.json"
    const val FP_CALIBRATION_DIR = "/data/system/hyper_enhanced/fp_calibration"
    const val FP_PROFILES_DIR = "$FP_CALIBRATION_DIR/profiles"
    const val FP_PROFILES_META_PATH = "$FP_CALIBRATION_DIR/profiles_meta.json"
    const val FP_PERSIST_DIR = "/mnt/vendor/persist/fingerprint"
    const val HMA_OSS_MODULE_DIR = "/data/adb/modules/hma_oss_zygisk"
    const val HMA_OSS_BACKUP_DIR = "/data/system/hyper_enhanced/backups/hma_oss"
    val SAFE_HMA_BACKUP_NAME_REGEX = Regex("^config_[0-9A-Za-z_-]{1,64}\\.json$")
    const val MAX_HMA_CONFIG_BYTES = 2_000_000
    const val PIF_BACKUP_DIR = "/data/system/hyper_enhanced/backups/pif"
    val SAFE_PIF_BACKUP_NAME_REGEX = Regex("^pif_[0-9A-Za-z_-]{1,64}\\.(prop|json|bak)$")
    const val MAX_PIF_CONFIG_BYTES = 65_536
    val ALLOWED_PIF_PATHS: List<String> = listOf(
        "/data/adb/pif.prop",
        "/data/adb/pif.json",
        "/data/adb/modules/playintegrityfix/custom.pif.prop",
        "/data/adb/modules/playintegrityfix/custom.pif.json"
    )
    private val ALLOWED_PIF_PATH_SET: Set<String> = ALLOWED_PIF_PATHS.toSet()

    fun validate(
        snapshot: RootPolicySnapshot?,
        action: RootAction,
        callerId: String
    ): String? {
        if (action is RootAction.CheckRootGranted) {
            return null
        }

        // 未冻结前 fail-closed：拒绝一切非 CheckRootGranted 动作
        if (snapshot == null) {
            return "RootGateway 策略尚未冻结（fail-closed），拒绝 $callerId 执行 ${action.actionLabel()}"
        }

        val callerPolicy = snapshot.callerPolicy(callerId)
            ?: return "RootGateway 策略拒绝：未注册调用方 $callerId 无权执行 ${action.actionLabel()}"

        return when (action) {
            RootAction.CheckRootGranted -> null

            is RootAction.ReadWhitelistedProp -> {
                when {
                    !RootHardSafety.PROP_NAME_REGEX.matches(action.propName) ->
                        "RootGateway 安全底线拒绝：非法系统属性名 ${action.propName}"
                    action.propName !in callerPolicy.allowedSystemProps ->
                        "RootGateway 策略拒绝：调用方 $callerId 无权读取系统属性 ${action.propName}"
                    else -> null
                }
            }

            is RootAction.ReadScopedLogcat -> validateScopedLogcat(snapshot, action, callerId)

            RootAction.ScanHealthFiles -> {
                val allowed = callerId in snapshot.healthScanCallers || callerPolicy.healthProbes.isNotEmpty()
                if (!allowed) {
                    "RootGateway 策略拒绝：调用方 $callerId 无权扫描健康状态文件"
                } else null
            }

            RootAction.DumpPackageResolvers -> {
                if (callerId !in snapshot.packageResolverDumpCallers) {
                    "RootGateway 策略拒绝：调用方 $callerId 无权只读导出包解析表"
                } else null
            }

            is RootAction.CheckHostDataDirPresent -> {
                when {
                    !RootHardSafety.isSafePackageName(action.targetPackage) ->
                        "RootGateway 安全底线拒绝：非法包名 ${action.targetPackage}"
                    action.targetPackage !in callerPolicy.allowedHostPackages ->
                        "RootGateway 策略拒绝：调用方 $callerId 目标包不在白名单中 ${action.targetPackage}"
                    else -> null
                }
            }

            is RootAction.WriteSystemHookConfig -> {
                if (callerId !in snapshot.systemConfigWriterCallers) {
                    "RootGateway 策略拒绝：调用方 $callerId 无权写入系统级 Hook 配置"
                } else null
            }

            is RootAction.WriteHostHookConfig -> {
                when {
                    !RootHardSafety.isSafePackageName(action.targetPackage) ->
                        "RootGateway 安全底线拒绝：非法包名 ${action.targetPackage}"
                    action.targetPackage !in callerPolicy.allowedHostPackages ->
                        "RootGateway 策略拒绝：调用方 $callerId 禁止向宿主 ${action.targetPackage} 写入配置"
                    action.includeDeviceProtected && action.targetPackage !in callerPolicy.deConfigHostPackages ->
                        "RootGateway 策略拒绝：宿主 ${action.targetPackage} 不允许写入 DE 存储配置"
                    else -> null
                }
            }

            is RootAction.WriteScopedFile -> validateFileSlot(callerPolicy, action.slotId, SlotOp.WRITE)
            is RootAction.ReadScopedFile -> validateFileSlot(callerPolicy, action.slotId, SlotOp.READ)
            is RootAction.DeleteScopedFile -> validateFileSlot(callerPolicy, action.slotId, SlotOp.DELETE)

            is RootAction.SendScopedBroadcast -> {
                val b = callerPolicy.allowedBroadcastsById[action.broadcastId]
                    ?: return "RootGateway 策略拒绝：调用方 $callerId 无权发送广播 ${action.broadcastId}"
                when {
                    !RootHardSafety.isSafePackageName(b.targetPackage) ->
                        "RootGateway 安全底线拒绝：非法广播目标包 ${b.targetPackage}"
                    !RootHardSafety.BROADCAST_ACTION_REGEX.matches(b.action) ->
                        "RootGateway 安全底线拒绝：非法广播 action ${b.action}"
                    else -> null
                }
            }

            is RootAction.QueryScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById[action.ruleId]
                    ?: return "RootGateway 策略拒绝：调用方 $callerId 无权查询内容规则 ${action.ruleId}"
                validateContentRuleBase(rule, requireFlag = ContentOp.QUERY)
                    ?: if (!RootHardSafety.COLUMN_NAME_REGEX.matches(action.externalIdColumn)) {
                        "RootGateway 安全底线拒绝：非法 external_id 列名 ${action.externalIdColumn}"
                    } else {
                        val allowedIds = resolveManagedIds(rule, callerPolicy)
                        if (action.externalIds.isNotEmpty() && !allowedIds.containsAll(action.externalIds)) {
                            "RootGateway 策略拒绝：查询包含未授权 external_id ${action.externalIds - allowedIds}"
                        } else null
                    }
            }

            is RootAction.UpsertScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById[action.ruleId]
                    ?: return "RootGateway 策略拒绝：调用方 $callerId 无权写入内容规则 ${action.ruleId}"
                validateContentRuleBase(rule, requireFlag = ContentOp.UPSERT)?.let { return it }
                val allowedIds = resolveManagedIds(rule, callerPolicy)
                when {
                    action.existingRowId != null && action.existingRowId <= 0L ->
                        "RootGateway 策略拒绝：非法行 ID=${action.existingRowId}"
                    !RootHardSafety.COLUMN_NAME_REGEX.matches(action.externalIdColumn) ->
                        "RootGateway 安全底线拒绝：非法 external_id 列名 ${action.externalIdColumn}"
                    allowedIds.isEmpty() || action.externalId !in allowedIds ->
                        "RootGateway 策略拒绝：未授权 external_id=${action.externalId}"
                    action.values.isEmpty() ->
                        "RootGateway 策略拒绝：写入内容为空"
                    else -> validateBindValues(rule, action)
                }
            }

            is RootAction.DeleteScopedContent -> {
                val rule = callerPolicy.allowedContentRulesById[action.ruleId]
                    ?: return "RootGateway 策略拒绝：调用方 $callerId 无权删除内容规则 ${action.ruleId}"
                validateContentRuleBase(rule, requireFlag = ContentOp.DELETE)?.let { return it }
                val allowedIds = resolveManagedIds(rule, callerPolicy)
                when {
                    action.rowId <= 0L ->
                        "RootGateway 策略拒绝：非法行 ID=${action.rowId}"
                    !RootHardSafety.COLUMN_NAME_REGEX.matches(action.externalIdColumn) ->
                        "RootGateway 安全底线拒绝：非法 external_id 列名 ${action.externalIdColumn}"
                    allowedIds.isEmpty() ->
                        "RootGateway 策略拒绝：规则 ${rule.ruleId} 未配置受控 external_id 白名单"
                    action.externalIds.isNotEmpty() && !allowedIds.containsAll(action.externalIds) ->
                        "RootGateway 策略拒绝：删除包含未授权 external_id ${action.externalIds - allowedIds}"
                    else -> null
                }
            }

            is RootAction.GrantSelfPermissions -> {
                when {
                    // 硬性安全底线：不可被任何策略覆盖
                    action.selfPackageName != RootHardSafety.SELF_PACKAGE_NAME ->
                        "RootGateway 安全底线拒绝：仅允许为 ${RootHardSafety.SELF_PACKAGE_NAME} 授权，拒绝 ${action.selfPackageName}"
                    callerId !in snapshot.grantSelfPermissionCallers ->
                        "RootGateway 策略拒绝：调用方 $callerId 无权授予自身权限"
                    action.permissions.isEmpty() && action.appOps.isEmpty() ->
                        "RootGateway 策略拒绝：权限与 appOps 列表均为空"
                    action.permissions.any { !RootHardSafety.PERMISSION_NAME_REGEX.matches(it) } ->
                        "RootGateway 安全底线拒绝：包含非法权限名"
                    action.appOps.entries.any { (op, mode) ->
                        !RootHardSafety.APPOP_NAME_REGEX.matches(op) || mode !in ALLOWED_APPOP_MODES
                    } ->
                        "RootGateway 安全底线拒绝：包含非法 appOp 或模式"
                    else -> null
                }
            }

            is RootAction.ForceStopHostPackage -> {
                when {
                    // 硬性安全底线：不可被任何策略覆盖
                    action.targetPackage in RootHardSafety.PROTECTED_FORCE_STOP_PACKAGES ->
                        "RootGateway 安全底线拒绝：禁止强停受保护系统包 ${action.targetPackage}"
                    !RootHardSafety.isSafePackageName(action.targetPackage) ->
                        "RootGateway 安全底线拒绝：非法包名 ${action.targetPackage}"
                    action.targetPackage !in callerPolicy.forceStoppablePackages ->
                        "RootGateway 策略拒绝：调用方 $callerId 禁止强停包 ${action.targetPackage}"
                    action.targetPackage !in callerPolicy.allowedHostPackages ->
                        "RootGateway 策略拒绝：目标包不在调用方 $callerId 宿主白名单中 ${action.targetPackage}"
                    else -> null
                }
            }

            RootAction.RestartSystemUi -> {
                if (callerId !in snapshot.restartSystemUiCallers) {
                    "RootGateway 策略拒绝：调用方 $callerId 无权重启 SystemUI"
                } else null
            }

            RootAction.RebootDevice -> {
                if (callerId !in snapshot.rebootCallers) {
                    "RootGateway 策略拒绝：调用方 $callerId 无权重启设备"
                } else null
            }

            RootAction.ReadSystemlessBackendState -> {
                validateSystemlessCaller(snapshot, callerId)
            }

            is RootAction.RunSystemlessMount -> {
                validateSystemlessCaller(snapshot, callerId) ?: when (action.op) {
                    SystemlessMountOp.SYNC, SystemlessMountOp.UMOUNT -> {
                        val id = action.ruleId
                        if (id.isNullOrEmpty() || !SAFE_SYSTEMLESS_ID_REGEX.matches(id)) {
                            "RootGateway 安全底线拒绝：非法挂载规则 ID=${action.ruleId}"
                        } else null
                    }
                    SystemlessMountOp.APPLY, SystemlessMountOp.STATUS -> null
                }
            }

            is RootAction.WriteSystemlessMountRule -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: if (!SAFE_SYSTEMLESS_ID_REGEX.matches(action.ruleId)) {
                        "RootGateway 安全底线拒绝：非法挂载规则 ID=${action.ruleId}"
                    } else if (action.content.isBlank() || action.content.length > 8192) {
                        "RootGateway 策略拒绝：挂载规则内容为空或超长"
                    } else null
            }

            is RootAction.DeleteSystemlessMountRule -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: if (!SAFE_SYSTEMLESS_ID_REGEX.matches(action.ruleId)) {
                        "RootGateway 安全底线拒绝：非法挂载规则 ID=${action.ruleId}"
                    } else null
            }

            is RootAction.WriteFpProfilesMeta -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: if (action.content.isBlank() || action.content.length > 32768) {
                        "RootGateway 策略拒绝：指纹快照元数据为空或超长"
                    } else null
            }

            is RootAction.ManageFpCalibration -> {
                validateSystemlessCaller(snapshot, callerId) ?: when (action.op) {
                    FpCalibrationOp.CREATE_PROFILE, FpCalibrationOp.DELETE_PROFILE -> {
                        val pid = action.profileId
                        if (pid.isNullOrEmpty() || !SAFE_SYSTEMLESS_ID_REGEX.matches(pid)) {
                            "RootGateway 安全底线拒绝：非法指纹快照 ID=${action.profileId}"
                        } else null
                    }
                    FpCalibrationOp.CLEAR_RUNTIME_CACHE,
                    FpCalibrationOp.STOP_MFP_DAEMON,
                    FpCalibrationOp.START_MFP_DAEMON,
                    FpCalibrationOp.RESTART_MFP_DAEMON,
                    FpCalibrationOp.LAUNCH_GOODIX_CALIBRATION,
                    FpCalibrationOp.RESTORE_FACTORY_CALISTATE -> null
                }
            }

            RootAction.ReadHmaOssState -> {
                validateSystemlessCaller(snapshot, callerId)
            }

            is RootAction.WriteHmaOssConfig -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: when {
                        action.content.isBlank() -> "RootGateway 策略拒绝：HMA-OSS 配置内容为空"
                        action.content.length > MAX_HMA_CONFIG_BYTES -> "RootGateway 策略拒绝：HMA-OSS 配置超出大小限制"
                        else -> null
                    }
            }

            is RootAction.RestoreHmaOssBackup -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: if (!SAFE_HMA_BACKUP_NAME_REGEX.matches(action.backupName)) {
                        "RootGateway 安全底线拒绝：非法 HMA-OSS 备份文件名 ${action.backupName}"
                    } else null
            }

            RootAction.ReadPifState -> {
                validateSystemlessCaller(snapshot, callerId)
            }

            is RootAction.WritePifConfig -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: when {
                        action.targetPath !in ALLOWED_PIF_PATH_SET ->
                            "RootGateway 安全底线拒绝：禁止写入非白名单路径 ${action.targetPath}"
                        action.content.isBlank() ->
                            "RootGateway 策略拒绝：PIF 配置内容为空"
                        action.content.length > MAX_PIF_CONFIG_BYTES ->
                            "RootGateway 策略拒绝：PIF 配置超出大小限制"
                        else -> null
                    }
            }

            is RootAction.RestorePifBackup -> {
                validateSystemlessCaller(snapshot, callerId)
                    ?: when {
                        action.targetPath !in ALLOWED_PIF_PATH_SET ->
                            "RootGateway 安全底线拒绝：禁止写入非白名单路径 ${action.targetPath}"
                        !SAFE_PIF_BACKUP_NAME_REGEX.matches(action.backupName) ->
                            "RootGateway 安全底线拒绝：非法 PIF 备份文件名 ${action.backupName}"
                        else -> null
                    }
            }

            RootAction.RestartGmsUnstable -> {
                validateSystemlessCaller(snapshot, callerId)
            }
        }
    }

    private fun validateSystemlessCaller(snapshot: RootPolicySnapshot, callerId: String): String? {
        return if (callerId !in snapshot.systemlessApiCallers) {
            "RootGateway 策略拒绝：调用方 $callerId 无权调用 HE-systemless-API"
        } else null
    }

    private enum class SlotOp { READ, WRITE, DELETE }
    private enum class ContentOp { QUERY, UPSERT, DELETE }

    private fun validateFileSlot(
        callerPolicy: CallerPolicy,
        slotId: String,
        op: SlotOp
    ): String? {
        val slot = callerPolicy.allowedFileSlotsById[slotId]
            ?: return "RootGateway 策略拒绝：调用方 ${callerPolicy.callerId} 无权访问文件槽位 $slotId"
        return validateSlotSafetyAndPermission(slot, op)
    }

    private fun validateSlotSafetyAndPermission(slot: RootFileSlotSpec, op: SlotOp): String? {
        val allowed = when (op) {
            SlotOp.READ -> slot.allowRead
            SlotOp.WRITE -> slot.allowWrite
            SlotOp.DELETE -> slot.allowDelete
        }
        if (!allowed) {
            return "RootGateway 策略拒绝：文件槽位 ${slot.slotId} 不允许 $op"
        }
        if (!RootHardSafety.isSafeAbsolutePath(slot.path)) {
            return "RootGateway 安全底线拒绝：文件槽位路径非法或包含穿越 ${slot.path}"
        }
        val matchesPackageOrSystem =
            RootHardSafety.isSafePackageFilePath(slot.targetPackage, slot.path) ||
                RootHardSafety.isSafeSystemPath(slot.path)
        if (!matchesPackageOrSystem) {
            return "RootGateway 安全底线拒绝：文件槽位路径与目标包不匹配 ${slot.path}"
        }
        return null
    }

    private fun validateContentRuleBase(
        rule: ContentProviderRuleSpec,
        requireFlag: ContentOp
    ): String? {
        val flagOk = when (requireFlag) {
            ContentOp.QUERY -> rule.allowQuery
            ContentOp.UPSERT -> rule.allowUpsert
            ContentOp.DELETE -> rule.allowDelete
        }
        if (!flagOk) {
            return "RootGateway 策略拒绝：内容规则 ${rule.ruleId} 不允许 $requireFlag"
        }
        if (!RootHardSafety.isSafeContentUri(rule.uri)) {
            return "RootGateway 安全底线拒绝：非法 ContentProvider URI ${rule.uri}"
        }
        return null
    }

    private fun resolveManagedIds(
        rule: ContentProviderRuleSpec,
        callerPolicy: CallerPolicy
    ): Set<Int> = if (rule.managedExternalIds.isNotEmpty()) {
        rule.managedExternalIds
    } else {
        callerPolicy.allowedExternalIds
    }

    private fun validateBindValues(
        rule: ContentProviderRuleSpec,
        action: RootAction.UpsertScopedContent
    ): String? {
        for (bind in action.values) {
            if (!RootHardSafety.COLUMN_NAME_REGEX.matches(bind.column)) {
                return "RootGateway 安全底线拒绝：非法列名 ${bind.column}"
            }
            if (rule.allowedColumns.isNotEmpty() && bind.column !in rule.allowedColumns) {
                return "RootGateway 策略拒绝：列 ${bind.column} 不在规则 ${rule.ruleId} 白名单内"
            }
            when (bind.type) {
                ContentColumnType.INT -> if (bind.value.toIntOrNull() == null) {
                    return "RootGateway 策略拒绝：列 ${bind.column} INT 值非法 ${bind.value}"
                }
                ContentColumnType.LONG -> if (bind.value.toLongOrNull() == null) {
                    return "RootGateway 策略拒绝：列 ${bind.column} LONG 值非法 ${bind.value}"
                }
                ContentColumnType.STRING -> {
                    val uriPrefixes = action.uriColumnChecks[bind.column]
                    if (uriPrefixes != null && !RootHardSafety.isSafeAlertUriPrefix(bind.value, uriPrefixes)) {
                        return "RootGateway 策略拒绝：列 ${bind.column} URI 前缀不在白名单内 ${bind.value}"
                    }
                }
            }
        }
        return null
    }

    private fun validateScopedLogcat(
        snapshot: RootPolicySnapshot,
        action: RootAction.ReadScopedLogcat,
        callerId: String
    ): String? {
        if (callerId !in snapshot.diagnosticsLogCallers) {
            return "RootGateway 策略拒绝：调用方 $callerId 无权读取白名单宿主 logcat"
        }
        if (action.tags.isEmpty()) {
            return "RootGateway 策略拒绝：logcat Tag 列表不能为空"
        }
        if (action.tags.size > DiagnosticsLogWhitelist.MAX_TAGS_PER_REQUEST) {
            return "RootGateway 策略拒绝：logcat Tag 数量超限 (${action.tags.size})"
        }
        if (action.maxLines !in DiagnosticsLogWhitelist.MIN_LINES_LIMIT..DiagnosticsLogWhitelist.MAX_LINES_LIMIT) {
            return "RootGateway 安全底线拒绝：logcat 行数越界 (${action.maxLines})"
        }
        val normalizedLevel = action.minLevel.trim().uppercase()
        if (normalizedLevel !in DiagnosticsLogWhitelist.ALLOWED_LEVELS) {
            return "RootGateway 安全底线拒绝：非法 logcat 级别 ${action.minLevel}"
        }
        for (tag in action.tags) {
            if (!RootHardSafety.isSafeLogcatTag(tag)) {
                return "RootGateway 安全底线拒绝：非法 logcat Tag $tag"
            }
            if (tag !in DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS || tag !in snapshot.allowedLogcatTags) {
                return "RootGateway 策略拒绝：非白名单 logcat Tag $tag"
            }
        }
        return null
    }

    fun buildScopedLogcatCommand(action: RootAction.ReadScopedLogcat): String {
        val safeLevel = action.minLevel.trim().uppercase()
        val filters = action.tags
            .distinct()
            .sorted()
            .joinToString(" ") { shellQuote("$it:$safeLevel") }
        return "logcat -d -v time -t ${action.maxLines} $filters '*:S'"
    }

    fun buildHealthScanScript(probes: List<HealthProbeSpec>): String {
        val lines = mutableListOf(
            "read_status() {",
            "  key=\"\$1\"",
            "  p=\"\$2\"",
            "  if [ -r \"\$p\" ]; then",
            "    printf '%s=%s\\n' \"\$key\" \"\$(cat \"\$p\" 2>/dev/null | tr -d '\\r\\n')\"",
            "  fi",
            "}"
        )
        for (probe in probes) {
            val safeCe = probe.ceStatusPath?.takeIf(RootHardSafety::isSafeAbsolutePath)
            val safeDe = probe.deStatusPath?.takeIf(RootHardSafety::isSafeAbsolutePath)
            if (safeCe == null && safeDe == null) continue

            val qKey = shellQuote(probe.healthKey)
            when {
                safeDe != null && safeCe != null -> {
                    val qDe = shellQuote(safeDe)
                    val qCe = shellQuote(safeCe)
                    lines += "if [ -r $qDe ]; then"
                    lines += "  read_status $qKey $qDe"
                    lines += "else"
                    lines += "  read_status $qKey $qCe"
                    lines += "fi"
                }
                safeDe != null -> lines += "read_status $qKey ${shellQuote(safeDe)}"
                safeCe != null -> lines += "read_status $qKey ${shellQuote(safeCe)}"
            }
        }
        return lines.joinToString("\n")
    }

    fun buildQueryContentCommand(
        rule: ContentProviderRuleSpec,
        action: RootAction.QueryScopedContent,
        callerPolicy: CallerPolicy
    ): String {
        val targetIds = if (action.externalIds.isNotEmpty()) {
            action.externalIds
        } else {
            resolveManagedIds(rule, callerPolicy)
        }
        val base = "content query --uri ${shellQuote(rule.uri)}"
        if (targetIds.isEmpty()) return base
        val idList = targetIds.sorted().joinToString(",")
        return "$base --where ${shellQuote("${action.externalIdColumn} IN ($idList)")}"
    }

    fun buildUpsertContentCommand(
        rule: ContentProviderRuleSpec,
        action: RootAction.UpsertScopedContent,
        callerPolicy: CallerPolicy
    ): String {
        val managedIds = resolveManagedIds(rule, callerPolicy)
        val idList = managedIds.sorted().joinToString(",")
        return buildString {
            if (action.existingRowId == null) {
                append("content insert --uri ")
                append(shellQuote(rule.uri))
            } else {
                append("content update --uri ")
                append(shellQuote("${rule.uri}/${action.existingRowId}"))
                append(" --where ")
                append(shellQuote("${action.externalIdColumn} IN ($idList)"))
            }
            for (bind in action.values) {
                val safeVal = when (bind.type) {
                    ContentColumnType.INT -> bind.value.toInt().toString()
                    ContentColumnType.LONG -> bind.value.toLong().toString()
                    ContentColumnType.STRING -> escapeContentBindValue(bind.value)
                }
                append(" --bind ")
                append(shellQuote("${bind.column}:${bind.type.cliFlag}:$safeVal"))
            }
            append(" --bind ")
            append(shellQuote("${action.externalIdColumn}:i:${action.externalId}"))
        }
    }

    fun buildDeleteContentCommand(
        rule: ContentProviderRuleSpec,
        action: RootAction.DeleteScopedContent,
        callerPolicy: CallerPolicy
    ): String {
        val targetIds = if (action.externalIds.isNotEmpty()) {
            action.externalIds
        } else {
            resolveManagedIds(rule, callerPolicy)
        }
        val idList = targetIds.sorted().joinToString(",")
        return "content delete --uri ${shellQuote("${rule.uri}/${action.rowId}")} " +
            "--where ${shellQuote("${action.externalIdColumn} IN ($idList)")}"
    }

    fun shellQuote(value: String): String = RootHardSafety.shellQuote(value)

    fun escapeContentBindValue(input: String): String = RootHardSafety.escapeContentBindValue(input)

    private fun RootAction.actionLabel(): String = auditName
}
