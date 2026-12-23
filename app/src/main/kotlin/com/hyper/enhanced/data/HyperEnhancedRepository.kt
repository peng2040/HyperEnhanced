package com.hyper.enhanced.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.hyper.enhanced.calendar.CalendarImportResult
import com.hyper.enhanced.calendar.CalendarImporter
import com.hyper.enhanced.ics.CourseScheduleMapper
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.NextReminderPlan
import com.hyper.enhanced.reminder.ReminderConfig
import com.hyper.enhanced.reminder.ReminderNotifier
import com.hyper.enhanced.reminder.ReminderStore
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.root.RootShell
import com.hyper.enhanced.xiaoai.XiaoAiCourseImporter
import com.hyper.enhanced.xiaoai.XiaoAiImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ModulePreferences(
    val importToCalendar: Boolean = true,
    val importToXiaoAi: Boolean = true,
    val enableModuleReminder: Boolean = true,
    val leadMinutes: Int = 15,
    val dedupMode: ImportDedupMode = ImportDedupMode.REPLACE_BY_UID_OR_SOURCE
)

data class CombinedImportReport(
    val scheduleName: String,
    val courseCount: Int,
    val calendarResult: CalendarImportResult?,
    val xiaoAiResult: XiaoAiImportResult?,
    val nextReminder: NextReminderPlan?
)

class HyperEnhancedRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
    private val reminderStore = ReminderStore(context)

    fun loadPreferences(): ModulePreferences {
        val modeName = prefs.getString("dedup_mode", ImportDedupMode.REPLACE_BY_UID_OR_SOURCE.name)
        val mode = runCatching { ImportDedupMode.valueOf(modeName.orEmpty()) }
            .getOrDefault(ImportDedupMode.REPLACE_BY_UID_OR_SOURCE)
        return ModulePreferences(
            importToCalendar = prefs.getBoolean("import_calendar", true),
            importToXiaoAi = prefs.getBoolean("import_xiaoai", true),
            enableModuleReminder = prefs.getBoolean("enable_reminder", true),
            leadMinutes = prefs.getInt("lead_minutes", 15).coerceIn(1, 180),
            dedupMode = mode
        )
    }

    fun savePreferences(updated: ModulePreferences) {
        prefs.edit()
            .putBoolean("import_calendar", updated.importToCalendar)
            .putBoolean("import_xiaoai", updated.importToXiaoAi)
            .putBoolean("enable_reminder", updated.enableModuleReminder)
            .putInt("lead_minutes", updated.leadMinutes.coerceIn(1, 180))
            .putString("dedup_mode", updated.dedupMode.name)
            .apply()
        reminderStore.updateSettings(updated.enableModuleReminder, updated.leadMinutes)
        ClassReminderScheduler.rescheduleNext(context)
    }

    fun loadReminderConfig(): ReminderConfig = reminderStore.load()

    fun clearReminders(): ReminderConfig {
        val cleared = reminderStore.clearAll()
        ClassReminderScheduler.cancelPending(context)
        return cleared
    }

    fun sendTestReminder() {
        val prefsNow = loadPreferences()
        ReminderNotifier.showClassReminder(
            context = context,
            title = "高等数学（测试提醒）",
            location = "教三-201",
            teacher = "HyperEnhanced",
            startEpochMillis = System.currentTimeMillis() + prefsNow.leadMinutes * 60_000L,
            leadMinutes = prefsNow.leadMinutes
        )
    }

    suspend fun probeEnvironment(lsposedActive: Boolean): EnvironmentStatus {
        return HyperOsEnvironment.probe(context, lsposedActive)
    }

    suspend fun grantAllPermissionsViaRoot(): Boolean {
        return RootShell.grantModulePermissions(context.packageName).isSuccess
    }

    suspend fun parseUri(uri: Uri): Result<CourseScheduleModel> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(uri)?.removeSuffix(".ics")?.removeSuffix(".ICS")
                ?.takeIf { it.isNotBlank() } ?: "导入课程表"
            val content = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("无法读取所选 .ics 文件内容")
            CourseScheduleMapper.parseToSchedule(content, fallbackName = fileName)
        }
    }

    suspend fun executeImport(
        schedule: CourseScheduleModel,
        toCalendar: Boolean,
        toXiaoAi: Boolean,
        enableReminder: Boolean,
        leadMinutes: Int,
        dedupMode: ImportDedupMode
    ): CombinedImportReport {
        val calResult = if (toCalendar) {
            CalendarImporter.importSchedule(
                context = context,
                schedule = schedule,
                dedupMode = dedupMode,
                reminderMinutes = leadMinutes
            )
        } else null

        val xiaoAiResult = if (toXiaoAi) {
            XiaoAiCourseImporter.importSchedule(schedule)
        } else null

        reminderStore.mergeFromSchedule(
            schedule = schedule,
            dedupMode = dedupMode,
            enabled = enableReminder,
            leadMinutes = leadMinutes
        )
        val nextPlan = if (enableReminder) {
            ClassReminderScheduler.rescheduleNext(context)
        } else {
            ClassReminderScheduler.cancelPending(context)
            null
        }

        return CombinedImportReport(
            scheduleName = schedule.name,
            courseCount = schedule.courses.size,
            calendarResult = calResult,
            xiaoAiResult = xiaoAiResult,
            nextReminder = nextPlan
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
