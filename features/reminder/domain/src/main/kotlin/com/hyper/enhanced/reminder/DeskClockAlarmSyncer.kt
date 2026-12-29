package com.hyper.enhanced.reminder

import android.content.Context
import com.hyper.enhanced.contract.ExternalCourseSource
import com.hyper.enhanced.platform.rootapi.PortColumnType
import com.hyper.enhanced.platform.rootapi.PortContentValue
import com.hyper.enhanced.platform.rootapi.ScopedBroadcastPort
import com.hyper.enhanced.platform.rootapi.ScopedContentPort
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class DeskClockAlarmRow(
    val id: Long,
    val hour: Int,
    val minutes: Int,
    val enabled: Boolean,
    val alarmTime: Long,
    val externalId: Int,
    val message: String
)

data class SmartAlarmSyncResult(
    val success: Boolean,
    val sourceLabel: String,
    val tableName: String,
    val plan: SmartAlarmPlan,
    val countdown: CountdownEvaluation,
    val config: SmartClassAlarmConfig,
    val summaryMessage: String,
    val errorMessage: String? = null
)

object DeskClockAlarmSyncer {

    const val EXTERNAL_ID_MORNING = ReminderFeatureManifest.EXTERNAL_ID_MORNING
    const val EXTERNAL_ID_NOON = ReminderFeatureManifest.EXTERNAL_ID_NOON
    private const val DEFAULT_ALERT_URI = "content://settings/system/alarm_alert"
    private val syncMutex = Mutex()

    @Volatile
    private var defaultContentPort: ScopedContentPort? = null

    @Volatile
    private var defaultBroadcastPort: ScopedBroadcastPort? = null

    @Volatile
    private var defaultExternalCourseSource: ExternalCourseSource? = null

    @Volatile
    private var defaultExternalSourceLabel: String = "外部同步课表"

    fun setPorts(
        contentPort: ScopedContentPort?,
        broadcastPort: ScopedBroadcastPort?
    ) {
        defaultContentPort = contentPort
        defaultBroadcastPort = broadcastPort
    }

    fun setExternalCourseSource(
        source: ExternalCourseSource?,
        displayLabel: String = "外部同步课表"
    ) {
        defaultExternalCourseSource = source
        defaultExternalSourceLabel = displayLabel.ifBlank { "外部同步课表" }
    }

    suspend fun previewPlan(
        context: Context,
        configOverride: SmartClassAlarmConfig? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): SmartAlarmSyncResult {
        val store = ReminderStore(context)
        val config = configOverride ?: store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = ExternalCourseLoader.loadCoursesForDates(
            store = store,
            dates = dates,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = defaultExternalSourceLabel,
            zoneId = zoneId
        )
        val plan = ClassAlarmPlanner.buildPlan(source.items, config, now)
        val countdown = ClassCountdownPlanner.evaluate(source.items, config, now)
        val summary = buildSummary(plan, countdown)
        return SmartAlarmSyncResult(
            success = true,
            sourceLabel = source.sourceLabel,
            tableName = source.tableName,
            plan = plan,
            countdown = countdown,
            config = config,
            summaryMessage = summary
        )
    }

    /**
     * 严格只读的指定日期早午闹钟与课程倒计时 Dry-Run 预演接口。
     * 绝不写入小米时钟、绝不修改本地配置、绝不发送广播或通知。
     */
    suspend fun dryRunForDate(
        context: Context,
        targetDate: LocalDate? = null,
        referenceTime: LocalTime? = null,
        configOverride: SmartClassAlarmConfig? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): ClassReminderDryRunReport {
        val resolvedDate = targetDate ?: LocalDate.now(zoneId)
        return ClassReminderDryRunPlanner.dryRunFromStore(
            store = ReminderStore(context),
            targetDate = resolvedDate,
            referenceTime = referenceTime,
            configOverride = configOverride,
            zoneId = zoneId,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = defaultExternalSourceLabel
        )
    }

    suspend fun syncToDeskClock(
        context: Context,
        forceManual: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
        contentPort: ScopedContentPort? = defaultContentPort,
        broadcastPort: ScopedBroadcastPort? = defaultBroadcastPort,
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): SmartAlarmSyncResult = syncMutex.withLock {
        syncToDeskClockLocked(
            context = context,
            forceManual = forceManual,
            zoneId = zoneId,
            contentPort = contentPort,
            broadcastPort = broadcastPort,
            externalCourseSource = externalCourseSource
        )
    }

    private suspend fun syncToDeskClockLocked(
        context: Context,
        forceManual: Boolean,
        zoneId: ZoneId,
        contentPort: ScopedContentPort?,
        broadcastPort: ScopedBroadcastPort?,
        externalCourseSource: ExternalCourseSource?
    ): SmartAlarmSyncResult {
        val store = ReminderStore(context)
        var config = store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = ExternalCourseLoader.loadCoursesForDates(
            store = store,
            dates = dates,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = defaultExternalSourceLabel,
            zoneId = zoneId
        )

        if (forceManual) {
            config = config.copy(
                morningSuppressedDate = "",
                noonSuppressedDate = "",
                dismissedCountdownCourseId = "",
                dismissedCountdownCourseIds = emptySet()
            )
            store.saveSmartAlarmConfig(config)
        }

        val countdown = ClassCountdownPlanner.evaluate(source.items, config, now)
        applyCountdownState(context, countdown)

        if (contentPort == null || broadcastPort == null) {
            val plan = ClassAlarmPlanner.buildPlan(source.items, config, now)
            if (config.countdownEnabled) {
                ClassReminderScheduler.scheduleNextSmartSync(context, plan.nextRolloverEpochMillis)
            }
            return SmartAlarmSyncResult(
                success = false,
                sourceLabel = source.sourceLabel,
                tableName = source.tableName,
                plan = plan,
                countdown = countdown,
                config = config,
                summaryMessage = buildSummary(plan, countdown),
                errorMessage = "未注入小米时钟 Root 端口，无法写入闹钟"
            )
        }

        val queryRes = queryManagedAlarmsResult(contentPort)
        if (queryRes.isFailure) {
            val plan = ClassAlarmPlanner.buildPlan(source.items, config, now)
            ClassReminderScheduler.scheduleNextSmartSync(context, plan.nextRolloverEpochMillis)
            return SmartAlarmSyncResult(
                success = false,
                sourceLabel = source.sourceLabel,
                tableName = source.tableName,
                plan = plan,
                countdown = countdown,
                config = config,
                summaryMessage = buildSummary(plan, countdown),
                errorMessage = "查询小米时钟闹钟表失败，已跳过写入以防重复：${queryRes.exceptionOrNull()?.message.orEmpty()}"
            )
        }
        val allRowsByExtId = queryRes.getOrThrow()
        val existing = mutableMapOf<Int, DeskClockAlarmRow>()
        for ((extId, rows) in allRowsByExtId) {
            if (rows.isEmpty()) continue
            val sorted = rows.sortedByDescending { it.id }
            existing[extId] = sorted.first()
            // Deduplicate any stale ghost rows sharing the same managed external_id
            for (dup in sorted.drop(1)) {
                contentPort.deleteScopedContent(
                    ruleId = ReminderFeatureManifest.RULE_DESKCLOCK_ALARM,
                    rowId = dup.id,
                    externalIdColumn = "external_id",
                    externalIds = ReminderFeatureManifest.MANAGED_EXTERNAL_IDS
                )
            }
        }

        // Respect manual disable done by user inside Xiaomi DeskClock for the exact same date & time
        if (!forceManual) {
            val prePlan = ClassAlarmPlanner.buildPlan(source.items, config, now)
            val existingMorning = existing[EXTERNAL_ID_MORNING]
            if (prePlan.morning.shouldEnable &&
                existingMorning != null &&
                !existingMorning.enabled &&
                config.lastSyncedMorningDate == prePlan.morning.targetDate.toString() &&
                config.lastSyncedMorningTime == prePlan.morning.timeText &&
                prePlan.morning.triggerEpochMillis > now.toInstant().toEpochMilli()
            ) {
                config = config.copy(morningSuppressedDate = prePlan.morning.targetDate.toString())
            }
            val existingNoon = existing[EXTERNAL_ID_NOON]
            if (prePlan.noon.shouldEnable &&
                existingNoon != null &&
                !existingNoon.enabled &&
                config.lastSyncedNoonDate == prePlan.noon.targetDate.toString() &&
                config.lastSyncedNoonTime == prePlan.noon.timeText &&
                prePlan.noon.triggerEpochMillis > now.toInstant().toEpochMilli()
            ) {
                config = config.copy(noonSuppressedDate = prePlan.noon.targetDate.toString())
            }
        }

        val plan = ClassAlarmPlanner.buildPlan(source.items, config, now)
        val (morningOk, morningErr) = upsertAlarmSlot(
            contentPort = contentPort,
            externalId = EXTERNAL_ID_MORNING,
            slotPlan = plan.morning,
            existingRow = existing[EXTERNAL_ID_MORNING]
        )
        val (noonOk, noonErr) = upsertAlarmSlot(
            contentPort = contentPort,
            externalId = EXTERNAL_ID_NOON,
            slotPlan = plan.noon,
            existingRow = existing[EXTERNAL_ID_NOON]
        )

        // Notify Xiaomi DeskClock AlarmInitReceiver to recalculate system next alert
        broadcastPort.sendScopedBroadcast(ReminderFeatureManifest.BROADCAST_DESKCLOCK_ALARM_CHANGED)

        // Re-read latest user preferences under lock so concurrent UI/dismiss edits aren't clobbered
        val latest = store.loadSmartAlarmConfig()
        val summary = buildSummary(plan, countdown)
        val savedConfig = latest.copy(
            morningSuppressedDate = if (forceManual) "" else config.morningSuppressedDate,
            noonSuppressedDate = if (forceManual) "" else config.noonSuppressedDate,
            lastSyncedMorningDate = if (morningOk) {
                if (plan.morning.shouldEnable) plan.morning.targetDate.toString() else ""
            } else latest.lastSyncedMorningDate,
            lastSyncedMorningTime = if (morningOk) {
                if (plan.morning.shouldEnable) plan.morning.timeText else ""
            } else latest.lastSyncedMorningTime,
            lastSyncedNoonDate = if (noonOk) {
                if (plan.noon.shouldEnable) plan.noon.targetDate.toString() else ""
            } else latest.lastSyncedNoonDate,
            lastSyncedNoonTime = if (noonOk) {
                if (plan.noon.shouldEnable) plan.noon.timeText else ""
            } else latest.lastSyncedNoonTime,
            lastSyncSummary = summary,
            lastSyncEpochMillis = System.currentTimeMillis()
        )
        store.saveSmartAlarmConfig(savedConfig)
        ClassReminderScheduler.scheduleNextSmartSync(context, plan.nextRolloverEpochMillis)

        val combinedError = listOfNotNull(morningErr, noonErr).joinToString("；").takeIf { it.isNotBlank() }
        return SmartAlarmSyncResult(
            success = morningOk && noonOk,
            sourceLabel = source.sourceLabel,
            tableName = source.tableName,
            plan = plan,
            countdown = countdown,
            config = savedConfig,
            summaryMessage = summary,
            errorMessage = combinedError
        )
    }

    suspend fun refreshCountdownOnly(
        context: Context,
        zoneId: ZoneId = ZoneId.systemDefault(),
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): CountdownEvaluation = syncMutex.withLock {
        val store = ReminderStore(context)
        val config = store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = ExternalCourseLoader.loadCoursesForDates(
            store = store,
            dates = dates,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = defaultExternalSourceLabel,
            zoneId = zoneId
        )
        val eval = ClassCountdownPlanner.evaluate(source.items, config, now)
        applyCountdownState(context, eval)
        eval
    }

    suspend fun dismissCountdownCourse(
        context: Context,
        courseId: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): CountdownEvaluation = syncMutex.withLock {
        val store = ReminderStore(context)
        val current = store.loadSmartAlarmConfig()
        val updatedIds = if (courseId.isNotBlank()) {
            (current.dismissedCountdownCourseIds + courseId).toList().takeLast(20).toSet()
        } else {
            current.dismissedCountdownCourseIds
        }
        val updated = current.copy(
            dismissedCountdownCourseId = courseId,
            dismissedCountdownCourseIds = updatedIds
        )
        store.saveSmartAlarmConfig(updated)
        ClassCountdownNotifier.cancelCountdown(context)
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = ExternalCourseLoader.loadCoursesForDates(
            store = store,
            dates = dates,
            externalCourseSource = externalCourseSource,
            externalSourceLabel = defaultExternalSourceLabel,
            zoneId = zoneId
        )
        val eval = ClassCountdownPlanner.evaluate(source.items, updated, now)
        applyCountdownState(context, eval)
        eval
    }

    private fun applyCountdownState(context: Context, eval: CountdownEvaluation) {
        if (eval.shouldShow && eval.active != null) {
            ClassCountdownNotifier.showCountdown(context, eval.active)
        } else {
            ClassCountdownNotifier.cancelCountdown(context)
        }
        val nextMs = eval.nextTriggerEpochMillis
        if (nextMs != null) {
            ClassReminderScheduler.scheduleNextCountdownCheck(context, nextMs)
        } else {
            ClassReminderScheduler.cancelCountdownCheck(context)
        }
    }

    suspend fun disableAllManagedAlarms(
        context: Context,
        zoneId: ZoneId = ZoneId.systemDefault(),
        contentPort: ScopedContentPort? = defaultContentPort,
        broadcastPort: ScopedBroadcastPort? = defaultBroadcastPort,
        externalCourseSource: ExternalCourseSource? = defaultExternalCourseSource
    ): SmartAlarmSyncResult = syncMutex.withLock {
        val store = ReminderStore(context)
        val updated = store.loadSmartAlarmConfig().copy(
            morningEnabled = false,
            noonEnabled = false,
            countdownEnabled = false,
            morningSuppressedDate = "",
            noonSuppressedDate = "",
            dismissedCountdownCourseId = "",
            dismissedCountdownCourseIds = emptySet()
        )
        store.saveSmartAlarmConfig(updated)
        ClassCountdownNotifier.cancelCountdown(context)
        ClassReminderScheduler.cancelCountdownCheck(context)
        syncToDeskClockLocked(
            context = context,
            forceManual = true,
            zoneId = zoneId,
            contentPort = contentPort,
            broadcastPort = broadcastPort,
            externalCourseSource = externalCourseSource
        )
    }

    internal suspend fun upsertAlarmSlot(
        contentPort: ScopedContentPort,
        externalId: Int,
        slotPlan: PlannedSlotAlarm,
        existingRow: DeskClockAlarmRow?
    ): Pair<Boolean, String?> {
        val hour = slotPlan.triggerTime?.hour ?: existingRow?.hour ?: if (slotPlan.slot == AlarmSlot.MORNING) 7 else 14
        val minutes = slotPlan.triggerTime?.minute ?: existingRow?.minutes ?: if (slotPlan.slot == AlarmSlot.MORNING) 20 else 5
        val alarmTime = if (slotPlan.shouldEnable) slotPlan.triggerEpochMillis else 0L
        val enabledInt = if (slotPlan.shouldEnable) 1 else 0
        val label = slotPlan.label.take(48)

        if (existingRow == null) {
            if (!slotPlan.shouldEnable) {
                // Keep DeskClock alarm list clean when this slot doesn't need to be enabled yet
                return true to null
            }
            val values = listOf(
                PortContentValue("hour", PortColumnType.INT, hour.toString()),
                PortContentValue("minutes", PortColumnType.INT, minutes.toString()),
                PortContentValue("daysofweek", PortColumnType.INT, "0"),
                PortContentValue("alarmtime", PortColumnType.LONG, alarmTime.toString()),
                PortContentValue("enabled", PortColumnType.INT, enabledInt.toString()),
                PortContentValue("vibrate", PortColumnType.INT, "1"),
                PortContentValue("message", PortColumnType.STRING, label),
                PortContentValue("alert", PortColumnType.STRING, DEFAULT_ALERT_URI),
                PortContentValue("type", PortColumnType.INT, "0"),
                PortContentValue("deleteAfterUse", PortColumnType.INT, "0"),
                PortContentValue("skiptime", PortColumnType.INT, "0")
            )
            val res = contentPort.upsertScopedContent(
                ruleId = ReminderFeatureManifest.RULE_DESKCLOCK_ALARM,
                existingRowId = null,
                externalId = externalId,
                externalIdColumn = "external_id",
                values = values,
                uriColumnChecks = mapOf("alert" to ReminderFeatureManifest.ALLOWED_ALERT_URI_PREFIXES)
            )
            return if (res.isSuccess) {
                true to null
            } else {
                false to "写入${if (slotPlan.slot == AlarmSlot.MORNING) "早课" else "午休"}闹钟失败：${res.outputText.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(120)}"
            }
        } else {
            val timeChanged = existingRow.hour != hour || existingRow.minutes != minutes
            val values = buildList {
                add(PortContentValue("hour", PortColumnType.INT, hour.toString()))
                add(PortContentValue("minutes", PortColumnType.INT, minutes.toString()))
                add(PortContentValue("daysofweek", PortColumnType.INT, "0"))
                add(PortContentValue("alarmtime", PortColumnType.LONG, alarmTime.toString()))
                add(PortContentValue("enabled", PortColumnType.INT, enabledInt.toString()))
                add(PortContentValue("message", PortColumnType.STRING, label))
                add(PortContentValue("type", PortColumnType.INT, "0"))
                add(PortContentValue("deleteAfterUse", PortColumnType.INT, "0"))
                if (timeChanged) {
                    add(PortContentValue("skiptime", PortColumnType.INT, "0"))
                }
            }
            val res = contentPort.upsertScopedContent(
                ruleId = ReminderFeatureManifest.RULE_DESKCLOCK_ALARM,
                existingRowId = existingRow.id,
                externalId = externalId,
                externalIdColumn = "external_id",
                values = values
            )
            return if (res.isSuccess) {
                true to null
            } else {
                false to "更新${if (slotPlan.slot == AlarmSlot.MORNING) "早课" else "午休"}闹钟失败：${res.outputText.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(120)}"
            }
        }
    }

    internal suspend fun queryManagedAlarmsResult(
        contentPort: ScopedContentPort
    ): Result<Map<Int, List<DeskClockAlarmRow>>> {
        val res = contentPort.queryScopedContent(
            ruleId = ReminderFeatureManifest.RULE_DESKCLOCK_ALARM,
            externalIdColumn = "external_id",
            externalIds = ReminderFeatureManifest.MANAGED_EXTERNAL_IDS
        )
        if (!res.isSuccess) {
            return Result.failure(IllegalStateException(res.outputText.ifBlank { "code=${res.code}" }))
        }
        return Result.success(parseContentQueryRowsGrouped(res.stdout))
    }

    internal fun parseContentQueryRowsGrouped(lines: List<String>): Map<Int, List<DeskClockAlarmRow>> {
        val out = linkedMapOf<Int, MutableList<DeskClockAlarmRow>>()
        for (line in lines) {
            if (!line.startsWith("Row:")) continue
            val id = extractIntField(line, "_id")?.toLong() ?: continue
            val hour = extractIntField(line, "hour") ?: continue
            val minutes = extractIntField(line, "minutes") ?: continue
            val enabled = (extractIntField(line, "enabled") ?: 0) == 1
            val alarmTime = extractLongField(line, "alarmtime") ?: 0L
            val extId = extractIntField(line, "external_id") ?: continue
            val message = extractStringField(line, "message")
            val row = DeskClockAlarmRow(
                id = id,
                hour = hour,
                minutes = minutes,
                enabled = enabled,
                alarmTime = alarmTime,
                externalId = extId,
                message = message
            )
            out.getOrPut(extId) { mutableListOf() }.add(row)
        }
        return out
    }

    internal fun parseContentQueryRows(lines: List<String>): Map<Int, DeskClockAlarmRow> {
        return parseContentQueryRowsGrouped(lines).mapValues { (_, list) -> list.maxBy { it.id } }
    }

    private fun extractIntField(row: String, key: String): Int? {
        val regex = Regex("""\b$key=(-?\d+)""")
        return regex.find(row)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractLongField(row: String, key: String): Long? {
        val regex = Regex("""\b$key=(-?\d+)""")
        return regex.find(row)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    private fun extractStringField(row: String, key: String): String {
        val regex = Regex("""\b$key=(.*?)(?:,\s*[a-zA-Z_]+=|$)""")
        val raw = regex.find(row)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        return if (raw.equals("null", ignoreCase = true)) "" else raw
    }

    internal fun escapeContentBindValue(input: String): String {
        return input
            .replace("'", "")
            .replace("\"", "")
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
            .replace("\\", "\\\\")
            .replace(":", "\\:")
    }

    private fun buildSummary(plan: SmartAlarmPlan, countdown: CountdownEvaluation): String {
        val mPart = if (plan.morning.shouldEnable) "早课 ${plan.morning.timeText}" else "早课关闭"
        val nPart = if (plan.noon.shouldEnable) "午休 ${plan.noon.timeText}" else "午休关闭"
        val cPart = when {
            countdown.shouldShow -> "倒计时进行中"
            countdown.nextTriggerEpochMillis != null -> "倒计时待机"
            else -> "倒计时关闭"
        }
        return "$mPart · $nPart · $cPart"
    }
}
