package com.hyper.enhanced.reminder

import android.content.Context
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ReminderStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private fun storeFile(): File = File(context.filesDir, "hyper_enhanced_reminders.json")
    private fun smartAlarmFile(): File = File(context.filesDir, "hyper_enhanced_smart_alarm.json")

    fun loadSmartAlarmConfig(): SmartClassAlarmConfig {
        val file = smartAlarmFile()
        if (!file.exists()) return SmartClassAlarmConfig()
        return runCatching {
            json.decodeFromString<SmartClassAlarmConfig>(file.readText(Charsets.UTF_8))
        }.getOrElse { SmartClassAlarmConfig() }
    }

    fun saveSmartAlarmConfig(config: SmartClassAlarmConfig) {
        writeFileAtomically(smartAlarmFile(), json.encodeToString(config))
    }

    fun load(): ReminderConfig {
        val file = storeFile()
        if (!file.exists()) return ReminderConfig()
        return runCatching {
            json.decodeFromString<ReminderConfig>(file.readText(Charsets.UTF_8))
        }.getOrElse { ReminderConfig() }
    }

    fun save(config: ReminderConfig) {
        writeFileAtomically(storeFile(), json.encodeToString(config))
    }

    private fun writeFileAtomically(target: File, text: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    fun mergeFromSchedule(
        schedule: CourseScheduleModel,
        dedupMode: ImportDedupMode,
        enabled: Boolean,
        leadMinutes: Int
    ): ReminderConfig {
        val current = load()
        val incoming = schedule.courses.flatMap { course ->
            course.occurrences.map { occ ->
                ScheduledClassItem(
                    id = "${occ.uid}_${occ.startEpochMillis}",
                    uid = occ.uid,
                    title = occ.title,
                    location = occ.location,
                    teacher = occ.teacher,
                    startEpochMillis = occ.startEpochMillis,
                    endEpochMillis = occ.endEpochMillis,
                    weekIndex = occ.weekIndex,
                    dayOfWeek = occ.dayOfWeek
                )
            }
        }
        val merged = when (dedupMode) {
            ImportDedupMode.REPLACE_BY_UID_OR_SOURCE -> {
                val incomingUids = incoming.map { it.uid }.toHashSet()
                val kept = current.items.filterNot { it.uid in incomingUids }
                (kept + incoming).distinctBy { it.id }.sortedBy { it.startEpochMillis }
            }
            ImportDedupMode.APPEND -> {
                (current.items + incoming).distinctBy { it.id }.sortedBy { it.startEpochMillis }
            }
        }
        val updated = current.copy(
            enabled = enabled,
            leadMinutes = leadMinutes,
            items = merged,
            lastUpdatedEpochMillis = System.currentTimeMillis()
        )
        save(updated)
        return updated
    }

    fun updateSettings(enabled: Boolean, leadMinutes: Int): ReminderConfig {
        val updated = load().copy(
            enabled = enabled,
            leadMinutes = leadMinutes.coerceIn(1, 180),
            lastUpdatedEpochMillis = System.currentTimeMillis()
        )
        save(updated)
        return updated
    }

    fun clearAll(): ReminderConfig {
        val cleared = load().copy(items = emptyList(), lastUpdatedEpochMillis = System.currentTimeMillis())
        save(cleared)
        return cleared
    }
}
