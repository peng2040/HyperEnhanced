package com.hyper.enhanced.root

import java.util.ArrayDeque

enum class RootCapabilityLevel {
    READ_ONLY,
    HOST_CONFIG_WRITE,
    FEATURE_DATA_WRITE,
    PRIVILEGED_CONTROL
}

enum class RootCaller {
    APP_INIT,
    APP_ENVIRONMENT,
    APP_REPOSITORY,
    FEATURE_CALENDAR,
    FEATURE_XIAOAI,
    FEATURE_REMINDER
}

enum class XiaoAiCourseFileSlot(val targetPath: String) {
    INJECTED_COURSE("/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"),
    PENDING_CLOUD_IMPORT("/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json")
}

enum class AllowedRootBroadcast(
    val action: String,
    val targetPackage: String
) {
    XIAOAI_UPDATE_COURSE_DATA(
        action = "com.miui.data.action.UPDATE_COURSE_DATA",
        targetPackage = HyperOsEnvironment.PKG_XIAOAI
    ),
    XIAOAI_TIMETABLE_REFRESH(
        action = "com.xiaomi.voiceassistant.timeTableWidget.refresh",
        targetPackage = HyperOsEnvironment.PKG_XIAOAI
    ),
    XIAOAI_WIDGET_CONFIG_CHANGED(
        action = "com.miui.timetable.config.action.APPWIDGET_CONFIG_CHANGED",
        targetPackage = HyperOsEnvironment.PKG_XIAOAI
    ),
    DESKCLOCK_ALARM_CHANGED(
        action = "miui.intent.action.ALARM_CHANGED",
        targetPackage = HyperOsEnvironment.PKG_DESKCLOCK
    )
}

sealed interface RootAction {
    val level: RootCapabilityLevel

    data object CheckRootGranted : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data class ReadWhitelistedProp(val propName: String) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data object ReadScopeHookHealth : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data class CheckHostDataDirPresent(val targetPackage: String) : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data class WriteSystemHookConfig(val content: String) : RootAction {
        override val level = RootCapabilityLevel.HOST_CONFIG_WRITE
    }

    data class WriteHostHookConfig(
        val targetPackage: String,
        val content: String,
        val includeDeviceProtected: Boolean = false
    ) : RootAction {
        override val level = RootCapabilityLevel.HOST_CONFIG_WRITE
    }

    data class WriteXiaoAiCourseFile(
        val slot: XiaoAiCourseFileSlot,
        val content: String
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data object RollbackXiaoAiInjectedCourse : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data class SendWhitelistedBroadcast(val broadcast: AllowedRootBroadcast) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data object ReadXiaoAiCourseDataXml : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data object QueryManagedDeskClockAlarms : RootAction {
        override val level = RootCapabilityLevel.READ_ONLY
    }

    data class UpsertManagedDeskClockAlarm(
        val existingRowId: Long?,
        val externalId: Int,
        val hour: Int,
        val minutes: Int,
        val alarmTime: Long,
        val enabled: Boolean,
        val message: String,
        val alertUri: String,
        val resetSkipTime: Boolean
    ) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data class DeleteManagedDeskClockAlarm(val rowId: Long) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data class GrantSelfPermissions(val selfPackageName: String) : RootAction {
        override val level = RootCapabilityLevel.FEATURE_DATA_WRITE
    }

    data class ForceStopHostPackage(val targetPackage: String) : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
    }

    data object RestartSystemUi : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
    }

    data object RebootDevice : RootAction {
        override val level = RootCapabilityLevel.PRIVILEGED_CONTROL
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
    val caller: RootCaller,
    val actionName: String,
    val level: RootCapabilityLevel,
    val allowed: Boolean,
    val success: Boolean,
    val exitCode: Int,
    val durationMs: Long,
    val rejectReason: String? = null
)

internal interface RootShellExecutor {
    fun init()
    suspend fun isRootGranted(): Boolean
    suspend fun exec(vararg commands: String): RootCommandResult
    suspend fun writeFileForPackage(targetPackage: String, targetPath: String, content: String): RootCommandResult
    suspend fun writeDeviceProtectedFileForPackage(targetPackage: String, targetPath: String, content: String): RootCommandResult
    suspend fun writeSystemConfig(targetPath: String, content: String): RootCommandResult
}

internal object LibSuRootShellExecutor : RootShellExecutor {
    override fun init() = RootShell.init()
    override suspend fun isRootGranted(): Boolean = RootShell.isRootGranted()
    override suspend fun exec(vararg commands: String): RootCommandResult = RootShell.exec(*commands)
    override suspend fun writeFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = RootShell.writeFileForPackage(targetPackage, targetPath, content)

    override suspend fun writeDeviceProtectedFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = RootShell.writeDeviceProtectedFileForPackage(targetPackage, targetPath, content)

    override suspend fun writeSystemConfig(
        targetPath: String,
        content: String
    ): RootCommandResult = RootShell.writeSystemConfig(targetPath, content)
}

object RootRouter {

    const val SELF_PACKAGE_NAME = "com.hyper.enhanced"
    const val SYSTEM_HOOK_CONFIG_PATH = "/data/system/hyper_enhanced/hook_config.json"
    const val HOOK_CONFIG_FILE_NAME = "hyper_enhanced_hook_config.json"
    const val XIAOAI_COURSE_DATA_XML_PATH = "/data/data/com.miui.voiceassist/shared_prefs/CourseData.xml"
    const val DESKCLOCK_ALARM_URI = "content://com.android.deskclock/alarm"
    const val MANAGED_ALARM_EXTERNAL_ID_MORNING = 910401
    const val MANAGED_ALARM_EXTERNAL_ID_NOON = 910402

    private const val MAX_AUDIT_RECORDS = 100

    val ALLOWED_HOST_PACKAGES: Set<String> = buildSet {
        add(HyperOsEnvironment.PKG_SYSTEMUI)
        add(HyperOsEnvironment.PKG_MIUI_HOME)
        add(HyperOsEnvironment.PKG_CALENDAR)
        add(HyperOsEnvironment.PKG_XIAOAI)
        add(HyperOsEnvironment.PKG_DESKCLOCK)
        add(HyperOsEnvironment.PKG_SETTINGS)
        add(HyperOsEnvironment.PKG_SECURITY_CENTER)
        add(HyperOsEnvironment.PKG_XIAOMI_SCANNER)
        add(HyperOsEnvironment.PKG_CONTACTS)
        add(HyperOsEnvironment.PKG_FANQIE)
        addAll(HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES)
    }

    val DE_CONFIG_HOST_PACKAGES: Set<String> = setOf(
        HyperOsEnvironment.PKG_SYSTEMUI,
        HyperOsEnvironment.PKG_MIUI_HOME,
        HyperOsEnvironment.PKG_SETTINGS,
        HyperOsEnvironment.PKG_SECURITY_CENTER,
        HyperOsEnvironment.PKG_CONTACTS
    )

    val FORCE_STOPPABLE_HOST_PACKAGES: Set<String> =
        ALLOWED_HOST_PACKAGES - HyperOsEnvironment.PKG_SYSTEMUI - HyperOsEnvironment.PKG_SYSTEM

    private val ALLOWED_SYSTEM_PROPS: Set<String> = setOf(
        "ro.mi.os.version.name",
        "rust.runtime_active",
        "rust.runtime_version"
    )

    private val MANAGED_ALARM_EXTERNAL_IDS: Set<Int> = setOf(
        MANAGED_ALARM_EXTERNAL_ID_MORNING,
        MANAGED_ALARM_EXTERNAL_ID_NOON
    )

    private val ALLOWED_ALERT_URI_PREFIXES: List<String> = listOf(
        "content://settings/system/alarm_alert",
        "content://media/",
        "content://com.android.deskclock/"
    )

    @Volatile
    private var executor: RootShellExecutor = LibSuRootShellExecutor

    private val auditLock = Any()
    private val auditLog = ArrayDeque<RootAuditRecord>(MAX_AUDIT_RECORDS)

    fun init() {
        executor.init()
    }

    suspend fun isRootGranted(caller: RootCaller): Boolean {
        return dispatch(RootAction.CheckRootGranted, caller).isSuccess
    }

    fun recentAuditLogs(): List<RootAuditRecord> = synchronized(auditLock) {
        auditLog.toList()
    }

    internal fun setExecutorForTesting(customExecutor: RootShellExecutor?) {
        executor = customExecutor ?: LibSuRootShellExecutor
        synchronized(auditLock) {
            auditLog.clear()
        }
    }

    suspend fun dispatch(action: RootAction, caller: RootCaller): RootDispatchResult {
        val startedAt = System.currentTimeMillis()
        val actionName = action::class.simpleName ?: "UnknownAction"

        val policyError = validatePolicy(action, caller)
        if (policyError != null) {
            val result = RootDispatchResult(
                isSuccess = false,
                code = -403,
                stderr = listOf(policyError),
                rejectedByPolicy = true
            )
            recordAudit(
                caller = caller,
                actionName = actionName,
                level = action.level,
                allowed = false,
                success = false,
                exitCode = result.code,
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                rejectReason = policyError
            )
            return result
        }

        val result = executeAuthorized(action)
        recordAudit(
            caller = caller,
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

    internal fun validatePolicy(action: RootAction, caller: RootCaller): String? {
        if (!isCallerAuthorized(action, caller)) {
            return "RootRouter 策略拒绝：调用方 $caller 无权执行 ${action::class.simpleName}"
        }
        return when (action) {
            RootAction.CheckRootGranted,
            RootAction.ReadScopeHookHealth,
            RootAction.RollbackXiaoAiInjectedCourse,
            RootAction.ReadXiaoAiCourseDataXml,
            RootAction.QueryManagedDeskClockAlarms,
            RootAction.RestartSystemUi,
            RootAction.RebootDevice -> null

            is RootAction.ReadWhitelistedProp -> {
                if (action.propName !in ALLOWED_SYSTEM_PROPS) {
                    "RootRouter 策略拒绝：不允许读取未白名单系统属性 ${action.propName}"
                } else null
            }

            is RootAction.CheckHostDataDirPresent -> {
                if (action.targetPackage !in ALLOWED_HOST_PACKAGES) {
                    "RootRouter 策略拒绝：目标包不在宿主白名单中 ${action.targetPackage}"
                } else null
            }

            is RootAction.WriteSystemHookConfig -> null

            is RootAction.WriteHostHookConfig -> {
                when {
                    action.targetPackage !in ALLOWED_HOST_PACKAGES ->
                        "RootRouter 策略拒绝：禁止向非白名单宿主写入配置 ${action.targetPackage}"
                    action.includeDeviceProtected && action.targetPackage !in DE_CONFIG_HOST_PACKAGES ->
                        "RootRouter 策略拒绝：宿主 ${action.targetPackage} 不允许写入 DE 存储配置"
                    else -> null
                }
            }

            is RootAction.WriteXiaoAiCourseFile -> null

            is RootAction.SendWhitelistedBroadcast -> null

            is RootAction.UpsertManagedDeskClockAlarm -> {
                when {
                    action.externalId !in MANAGED_ALARM_EXTERNAL_IDS ->
                        "RootRouter 策略拒绝：非法托管闹钟 external_id=${action.externalId}"
                    action.existingRowId != null && action.existingRowId <= 0L ->
                        "RootRouter 策略拒绝：非法闹钟行 ID=${action.existingRowId}"
                    action.hour !in 0..23 || action.minutes !in 0..59 ->
                        "RootRouter 策略拒绝：非法闹钟时间 ${action.hour}:${action.minutes}"
                    action.alarmTime < 0L ->
                        "RootRouter 策略拒绝：非法闹钟时间戳 ${action.alarmTime}"
                    ALLOWED_ALERT_URI_PREFIXES.none { action.alertUri.startsWith(it) } ->
                        "RootRouter 策略拒绝：非法闹钟铃声 URI ${action.alertUri}"
                    else -> null
                }
            }

            is RootAction.DeleteManagedDeskClockAlarm -> {
                if (action.rowId <= 0L) {
                    "RootRouter 策略拒绝：非法闹钟行 ID=${action.rowId}"
                } else null
            }

            is RootAction.GrantSelfPermissions -> {
                if (action.selfPackageName != SELF_PACKAGE_NAME) {
                    "RootRouter 策略拒绝：仅允许为自身包名 $SELF_PACKAGE_NAME 授予权限，拒绝 ${action.selfPackageName}"
                } else null
            }

            is RootAction.ForceStopHostPackage -> {
                if (action.targetPackage !in FORCE_STOPPABLE_HOST_PACKAGES) {
                    "RootRouter 策略拒绝：禁止强停非白名单或常驻系统包 ${action.targetPackage}"
                } else null
            }
        }
    }

    private fun isCallerAuthorized(action: RootAction, caller: RootCaller): Boolean {
        return when (caller) {
            RootCaller.APP_INIT -> action is RootAction.CheckRootGranted

            RootCaller.APP_ENVIRONMENT -> action is RootAction.CheckRootGranted ||
                action is RootAction.ReadWhitelistedProp ||
                action is RootAction.ReadScopeHookHealth

            RootCaller.APP_REPOSITORY -> action is RootAction.CheckRootGranted ||
                action is RootAction.CheckHostDataDirPresent ||
                action is RootAction.WriteSystemHookConfig ||
                action is RootAction.WriteHostHookConfig ||
                action is RootAction.GrantSelfPermissions ||
                action is RootAction.ForceStopHostPackage ||
                action is RootAction.RestartSystemUi ||
                action is RootAction.RebootDevice

            RootCaller.FEATURE_CALENDAR -> action is RootAction.GrantSelfPermissions

            RootCaller.FEATURE_XIAOAI -> action is RootAction.CheckRootGranted ||
                action is RootAction.WriteXiaoAiCourseFile ||
                action is RootAction.RollbackXiaoAiInjectedCourse ||
                (action is RootAction.SendWhitelistedBroadcast &&
                    action.broadcast.targetPackage == HyperOsEnvironment.PKG_XIAOAI)

            RootCaller.FEATURE_REMINDER -> action is RootAction.CheckRootGranted ||
                action is RootAction.ReadXiaoAiCourseDataXml ||
                action is RootAction.QueryManagedDeskClockAlarms ||
                action is RootAction.UpsertManagedDeskClockAlarm ||
                action is RootAction.DeleteManagedDeskClockAlarm ||
                (action is RootAction.SendWhitelistedBroadcast &&
                    action.broadcast == AllowedRootBroadcast.DESKCLOCK_ALARM_CHANGED)
        }
    }

    private suspend fun executeAuthorized(action: RootAction): RootDispatchResult {
        return when (action) {
            RootAction.CheckRootGranted -> {
                val granted = executor.isRootGranted()
                RootDispatchResult(isSuccess = granted, code = if (granted) 0 else 1)
            }

            is RootAction.ReadWhitelistedProp -> {
                executor.exec("getprop ${shellQuote(action.propName)}").toDispatchResult()
            }

            RootAction.ReadScopeHookHealth -> {
                executor.exec(buildScopeHealthScript()).toDispatchResult()
            }

            is RootAction.CheckHostDataDirPresent -> {
                val qCe = shellQuote("/data/data/${action.targetPackage}")
                val qDe = shellQuote("/data/user_de/0/${action.targetPackage}")
                executor.exec("[ -d $qCe ] || [ -d $qDe ]").toDispatchResult()
            }

            is RootAction.WriteSystemHookConfig -> {
                executor.writeSystemConfig(
                    targetPath = SYSTEM_HOOK_CONFIG_PATH,
                    content = action.content
                ).toDispatchResult()
            }

            is RootAction.WriteHostHookConfig -> {
                val cePath = "/data/data/${action.targetPackage}/files/$HOOK_CONFIG_FILE_NAME"
                val ceRes = executor.writeFileForPackage(
                    targetPackage = action.targetPackage,
                    targetPath = cePath,
                    content = action.content
                )
                if (!action.includeDeviceProtected) {
                    return ceRes.toDispatchResult()
                }
                val dePath = "/data/user_de/0/${action.targetPackage}/files/$HOOK_CONFIG_FILE_NAME"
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

            is RootAction.WriteXiaoAiCourseFile -> {
                executor.writeFileForPackage(
                    targetPackage = HyperOsEnvironment.PKG_XIAOAI,
                    targetPath = action.slot.targetPath,
                    content = action.content
                ).toDispatchResult()
            }

            RootAction.RollbackXiaoAiInjectedCourse -> {
                executor.exec("rm -f ${shellQuote(XiaoAiCourseFileSlot.INJECTED_COURSE.targetPath)}")
                    .toDispatchResult()
            }

            is RootAction.SendWhitelistedBroadcast -> {
                val b = action.broadcast
                executor.exec(
                    "am broadcast -a ${shellQuote(b.action)} -p ${shellQuote(b.targetPackage)}"
                ).toDispatchResult()
            }

            RootAction.ReadXiaoAiCourseDataXml -> {
                executor.exec("cat ${shellQuote(XIAOAI_COURSE_DATA_XML_PATH)}").toDispatchResult()
            }

            RootAction.QueryManagedDeskClockAlarms -> {
                val cmd = "content query --uri $DESKCLOCK_ALARM_URI " +
                    "--where \"external_id IN ($MANAGED_ALARM_EXTERNAL_ID_MORNING,$MANAGED_ALARM_EXTERNAL_ID_NOON)\""
                executor.exec(cmd).toDispatchResult()
            }

            is RootAction.UpsertManagedDeskClockAlarm -> {
                executor.exec(buildUpsertAlarmCommand(action)).toDispatchResult()
            }

            is RootAction.DeleteManagedDeskClockAlarm -> {
                val cmd = "content delete --uri $DESKCLOCK_ALARM_URI/${action.rowId} " +
                    "--where \"external_id IN ($MANAGED_ALARM_EXTERNAL_ID_MORNING,$MANAGED_ALARM_EXTERNAL_ID_NOON)\""
                executor.exec(cmd).toDispatchResult()
            }

            is RootAction.GrantSelfPermissions -> {
                val qPkg = shellQuote(SELF_PACKAGE_NAME)
                executor.exec(
                    "pm grant $qPkg android.permission.READ_CALENDAR",
                    "pm grant $qPkg android.permission.WRITE_CALENDAR",
                    "pm grant $qPkg android.permission.POST_NOTIFICATIONS",
                    "appops set $qPkg SCHEDULE_EXACT_ALARM allow"
                ).toDispatchResult()
            }

            is RootAction.ForceStopHostPackage -> {
                executor.exec("am force-stop ${shellQuote(action.targetPackage)}").toDispatchResult()
            }

            RootAction.RestartSystemUi -> {
                executor.exec("pkill -x com.android.systemui || killall com.android.systemui")
                    .toDispatchResult()
            }

            RootAction.RebootDevice -> {
                executor.exec("svc power reboot || reboot").toDispatchResult()
            }
        }
    }

    fun escapeContentBindValue(input: String): String {
        return input
            .replace("'", "")
            .replace("\"", "")
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
            .replace("\\", "\\\\")
            .replace(":", "\\:")
    }

    private fun buildUpsertAlarmCommand(action: RootAction.UpsertManagedDeskClockAlarm): String {
        val enabledInt = if (action.enabled) 1 else 0
        val escapedMessage = escapeContentBindValue(action.message.take(48))
        val escapedAlert = escapeContentBindValue(action.alertUri)
        return if (action.existingRowId == null) {
            buildString {
                append("content insert --uri $DESKCLOCK_ALARM_URI ")
                append("--bind hour:i:${action.hour} ")
                append("--bind minutes:i:${action.minutes} ")
                append("--bind daysofweek:i:0 ")
                append("--bind alarmtime:l:${action.alarmTime} ")
                append("--bind enabled:i:$enabledInt ")
                append("--bind vibrate:i:1 ")
                append("--bind 'message:s:$escapedMessage' ")
                append("--bind 'alert:s:$escapedAlert' ")
                append("--bind type:i:0 ")
                append("--bind deleteAfterUse:i:0 ")
                append("--bind skiptime:i:0 ")
                append("--bind external_id:i:${action.externalId}")
            }
        } else {
            buildString {
                append("content update --uri $DESKCLOCK_ALARM_URI/${action.existingRowId} ")
                append("--where \"external_id IN ($MANAGED_ALARM_EXTERNAL_ID_MORNING,$MANAGED_ALARM_EXTERNAL_ID_NOON)\" ")
                append("--bind hour:i:${action.hour} ")
                append("--bind minutes:i:${action.minutes} ")
                append("--bind daysofweek:i:0 ")
                append("--bind alarmtime:l:${action.alarmTime} ")
                append("--bind enabled:i:$enabledInt ")
                append("--bind 'message:s:$escapedMessage' ")
                append("--bind type:i:0 ")
                append("--bind deleteAfterUse:i:0 ")
                if (action.resetSkipTime) {
                    append("--bind skiptime:i:0 ")
                }
                append("--bind external_id:i:${action.externalId}")
            }
        }
    }

    private fun buildScopeHealthScript(): String {
        return listOf(
            "read_status() {",
            "  key=\"\$1\"",
            "  p=\"\$2\"",
            "  if [ -r \"\$p\" ]; then",
            "    printf '%s=%s\\n' \"\$key\" \"\$(cat \"\$p\" 2>/dev/null | tr -d '\\r\\n')\"",
            "  fi",
            "}",
            "read_status \"system\" \"/data/system/hyper_enhanced/hook_status.json\"",
            "read_status \"com.android.calendar\" \"/data/data/com.android.calendar/files/hyper_enhanced_hook_status.json\"",
            "read_status \"com.miui.voiceassist\" \"/data/data/com.miui.voiceassist/files/hyper_enhanced_hook_status.json\"",
            "read_status \"com.android.deskclock\" \"/data/data/com.android.deskclock/files/hyper_enhanced_hook_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"com.android.settings\" \"/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"com.android.settings\" \"/data/data/com.android.settings/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"com.miui.securitycenter\" \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"com.miui.securitycenter\" \"/data/data/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.PKG_MIUI_HOME}\" \"/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.PKG_MIUI_HOME}\" \"/data/data/com.miui.home/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "read_status \"com.xiaomi.scanner\" \"/data/data/com.xiaomi.scanner/files/hyper_enhanced_hook_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.contacts/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.PKG_CONTACTS}\" \"/data/user_de/0/com.android.contacts/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.PKG_CONTACTS}\" \"/data/data/com.android.contacts/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.android.contacts/files/hyper_enhanced_contacts_offline_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.KEY_CONTACTS_OFFLINE_HEALTH}\" \"/data/user_de/0/com.android.contacts/files/hyper_enhanced_contacts_offline_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.KEY_CONTACTS_OFFLINE_HEALTH}\" \"/data/data/com.android.contacts/files/hyper_enhanced_contacts_offline_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.android.settings/files/hyper_enhanced_settings_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.KEY_SETTINGS_HEALTH}\" \"/data/user_de/0/com.android.settings/files/hyper_enhanced_settings_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.KEY_SETTINGS_HEALTH}\" \"/data/data/com.android.settings/files/hyper_enhanced_settings_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.KEY_SECURITY_CENTER_TRAFFIC_HEALTH}\" \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.KEY_SECURITY_CENTER_TRAFFIC_HEALTH}\" \"/data/data/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\"",
            "fi",
            "read_status \"${HyperOsEnvironment.KEY_SUPERLYRIC_SYSTEM_HEALTH}\" \"/data/system/hyper_enhanced/superlyric_status.json\"",
            "read_status \"${HyperOsEnvironment.KEY_SYSTEM_MEDIA_VOLUME_HEALTH}\" \"/data/system/hyper_enhanced/media_volume_steps_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.systemui/files/hyper_enhanced_media_volume_status.json\" ]; then",
            "  read_status \"${HyperOsEnvironment.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH}\" \"/data/user_de/0/com.android.systemui/files/hyper_enhanced_media_volume_status.json\"",
            "else",
            "  read_status \"${HyperOsEnvironment.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH}\" \"/data/data/com.android.systemui/files/hyper_enhanced_media_volume_status.json\"",
            "fi",
            "read_status \"com.dragon.read\" \"/data/data/com.dragon.read/files/hyper_enhanced_hook_status.json\"",
            *HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES.map { pkg ->
                "read_status \"$pkg\" \"/data/data/$pkg/files/hyper_enhanced_hook_status.json\""
            }.toTypedArray()
        ).joinToString("\n")
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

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
        caller: RootCaller,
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
                    caller = caller,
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
