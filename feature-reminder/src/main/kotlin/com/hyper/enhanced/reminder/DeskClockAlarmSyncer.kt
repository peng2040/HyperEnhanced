package com.hyper.enhanced.reminder

import android.content.Context
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.root.RootShell
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    const val EXTERNAL_ID_MORNING = 910401
    const val EXTERNAL_ID_NOON = 910402
    private const val ALARM_URI = "content://com.android.deskclock/alarm"
    private const val DEFAULT_ALERT_URI = "content://settings/system/alarm_alert"
    private const val ACTION_MIUI_ALARM_CHANGED = "miui.intent.action.ALARM_CHANGED"
    private val syncMutex = Mutex()

    suspend fun previewPlan(
        context: Context,
        configOverride: SmartClassAlarmConfig? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SmartAlarmSyncResult {
        val store = ReminderStore(context)
        val config = configOverride ?: store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = XiaoAiActiveCourseLoader.loadCoursesForDates(store, dates, zoneId)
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

    suspend fun syncToDeskClock(
        context: Context,
        forceManual: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SmartAlarmSyncResult = syncMutex.withLock {
        syncToDeskClockLocked(context, forceManual, zoneId)
    }

    private suspend fun syncToDeskClockLocked(
        context: Context,
        forceManual: Boolean,
        zoneId: ZoneId
    ): SmartAlarmSyncResult {
        val store = ReminderStore(context)
        var config = store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = XiaoAiActiveCourseLoader.loadCoursesForDates(store, dates, zoneId)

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

        if (!RootShell.isRootGranted()) {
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
                errorMessage = "未获取 KernelSU Root 权限，无法写入小米时钟闹钟"
            )
        }

        val queryRes = queryManagedAlarmsResult()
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
                RootShell.exec("content delete --uri $ALARM_URI/${dup.id}")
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
        val (morningOk, morningErr) = upsertAlarmSlot(EXTERNAL_ID_MORNING, plan.morning, existing[EXTERNAL_ID_MORNING])
        val (noonOk, noonErr) = upsertAlarmSlot(EXTERNAL_ID_NOON, plan.noon, existing[EXTERNAL_ID_NOON])

        // Notify Xiaomi DeskClock AlarmInitReceiver to recalculate system next alert
        RootShell.sendBroadcastAsRoot(ACTION_MIUI_ALARM_CHANGED, HyperOsEnvironment.PKG_DESKCLOCK)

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
        zoneId: ZoneId = ZoneId.systemDefault()
    ): CountdownEvaluation = syncMutex.withLock {
        val store = ReminderStore(context)
        val config = store.loadSmartAlarmConfig()
        val now = ZonedDateTime.now(zoneId)
        val dates = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
        val source = XiaoAiActiveCourseLoader.loadCoursesForDates(store, dates, zoneId)
        val eval = ClassCountdownPlanner.evaluate(source.items, config, now)
        applyCountdownState(context, eval)
        eval
    }

    suspend fun dismissCountdownCourse(
        context: Context,
        courseId: String,
        zoneId: ZoneId = ZoneId.systemDefault()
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
        val source = XiaoAiActiveCourseLoader.loadCoursesForDates(store, dates, zoneId)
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
        zoneId: ZoneId = ZoneId.systemDefault()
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
        syncToDeskClockLocked(context, forceManual = true, zoneId = zoneId)
    }

    private suspend fun upsertAlarmSlot(
        externalId: Int,
        slotPlan: PlannedSlotAlarm,
        existingRow: DeskClockAlarmRow?
    ): Pair<Boolean, String?> {
        val enabledInt = if (slotPlan.shouldEnable) 1 else 0
        val hour = slotPlan.triggerTime?.hour ?: existingRow?.hour ?: if (slotPlan.slot == AlarmSlot.MORNING) 7 else 14
        val minutes = slotPlan.triggerTime?.minute ?: existingRow?.minutes ?: if (slotPlan.slot == AlarmSlot.MORNING) 20 else 5
        val alarmTime = if (slotPlan.shouldEnable) slotPlan.triggerEpochMillis else 0L
        val escapedMessage = escapeContentBindValue(slotPlan.label.take(48))
        val escapedAlert = escapeContentBindValue(DEFAULT_ALERT_URI)

        if (existingRow == null) {
            if (!slotPlan.shouldEnable) {
                // Keep DeskClock alarm list clean when this slot doesn't need to be enabled yet
                return true to null
            }
            val cmd = buildString {
                append("content insert --uri $ALARM_URI ")
                append("--bind hour:i:$hour ")
                append("--bind minutes:i:$minutes ")
                append("--bind daysofweek:i:0 ")
                append("--bind alarmtime:l:$alarmTime ")
                append("--bind enabled:i:1 ")
                append("--bind vibrate:i:1 ")
                append("--bind 'message:s:$escapedMessage' ")
                append("--bind 'alert:s:$escapedAlert' ")
                append("--bind type:i:0 ")
                append("--bind deleteAfterUse:i:0 ")
                append("--bind skiptime:i:0 ")
                append("--bind external_id:i:$externalId")
            }
            val res = RootShell.exec(cmd)
            return if (res.isSuccess) {
                true to null
            } else {
                false to "写入${if (slotPlan.slot == AlarmSlot.MORNING) "早课" else "午休"}闹钟失败：${res.outputText.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(120)}"
            }
        } else {
            val timeChanged = existingRow.hour != hour || existingRow.minutes != minutes
            val cmd = buildString {
                append("content update --uri $ALARM_URI/${existingRow.id} ")
                append("--bind hour:i:$hour ")
                append("--bind minutes:i:$minutes ")
                append("--bind daysofweek:i:0 ")
                append("--bind alarmtime:l:$alarmTime ")
                append("--bind enabled:i:$enabledInt ")
                append("--bind 'message:s:$escapedMessage' ")
                append("--bind type:i:0 ")
                append("--bind deleteAfterUse:i:0 ")
                if (timeChanged) {
                    append("--bind skiptime:i:0 ")
                }
                append("--bind external_id:i:$externalId")
            }
            val res = RootShell.exec(cmd)
            return if (res.isSuccess) {
                true to null
            } else {
                false to "更新${if (slotPlan.slot == AlarmSlot.MORNING) "早课" else "午休"}闹钟失败：${res.outputText.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(120)}"
            }
        }
    }

    internal suspend fun queryManagedAlarmsResult(): Result<Map<Int, List<DeskClockAlarmRow>>> {
        val cmd = "content query --uri $ALARM_URI --where \"external_id IN ($EXTERNAL_ID_MORNING,$EXTERNAL_ID_NOON)\""
        val res = RootShell.exec(cmd)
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
