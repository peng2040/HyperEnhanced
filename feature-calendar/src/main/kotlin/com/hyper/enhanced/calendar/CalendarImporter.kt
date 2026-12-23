package com.hyper.enhanced.calendar

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CalendarImporter {

    const val MODULE_SOURCE_TAG = "com.hyper.enhanced"

    suspend fun listWritableCalendars(context: Context): List<CalendarAccountInfo> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            RootShell.grantModulePermissions(context.packageName)
        }
        if (!hasCalendarPermission(context)) return@withContext emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.DELETED} = 0"
        val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        val result = mutableListOf<CalendarAccountInfo>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                args,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val accName = cursor.getString(1).orEmpty()
                    val accType = cursor.getString(2).orEmpty()
                    val displayName = cursor.getString(3).orEmpty().ifBlank { accName }
                    val isPrimary = cursor.getInt(4) == 1
                    result += CalendarAccountInfo(id, accName, accType, displayName, isPrimary)
                }
            }
        }
        result
    }

    suspend fun importSchedule(
        context: Context,
        schedule: CourseScheduleModel,
        dedupMode: ImportDedupMode,
        reminderMinutes: Int,
        preferredCalendarId: Long? = null
    ): CalendarImportResult = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            RootShell.grantModulePermissions(context.packageName)
        }
        if (!hasCalendarPermission(context)) {
            return@withContext CalendarImportResult(
                success = false,
                calendarId = -1L,
                calendarDisplayName = "",
                insertedCount = 0,
                replacedCount = 0,
                reminderMinutes = reminderMinutes,
                errorMessage = "缺少日历读写权限，请在设置页点击一键 Root 授权或手动授予日历权限"
            )
        }

        val calendars = listWritableCalendars(context)
        val target = calendars.firstOrNull { it.id == preferredCalendarId }
            ?: calendars.firstOrNull { it.accountType == "com.xiaomi" }
            ?: calendars.firstOrNull()
            ?: return@withContext CalendarImportResult(
                success = false,
                calendarId = -1L,
                calendarDisplayName = "",
                insertedCount = 0,
                replacedCount = 0,
                reminderMinutes = reminderMinutes,
                errorMessage = "未找到可写入的小米日历账户，请先打开一次系统日历"
            )

        val resolver = context.contentResolver
        var replacedCount = 0
        if (dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE) {
            replacedCount = runCatching {
                resolver.delete(
                    CalendarContract.Events.CONTENT_URI,
                    "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ?",
                    arrayOf(target.id.toString(), MODULE_SOURCE_TAG)
                )
            }.getOrDefault(0)
        }

        var inserted = 0
        val effectiveReminder = reminderMinutes.coerceIn(1, 180)
        for (event in schedule.rawEvents) {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, target.id)
                put(CalendarContract.Events.TITLE, event.summary)
                put(CalendarContract.Events.EVENT_LOCATION, event.location)
                put(CalendarContract.Events.DESCRIPTION, event.description)
                put(CalendarContract.Events.DTSTART, event.startEpochMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, event.timeZoneId)
                put(CalendarContract.Events.ALL_DAY, if (event.allDay) 1 else 0)
                put(CalendarContract.Events.HAS_ALARM, 1)
                put(CalendarContract.Events.UID_2445, event.uid)
                put(CalendarContract.Events.CUSTOM_APP_PACKAGE, MODULE_SOURCE_TAG)
                put(CalendarContract.Events.CUSTOM_APP_URI, "hyperenhanced://course/${event.uid}")
                if (!event.rawRRule.isNullOrBlank()) {
                    val durationSec = ((event.endEpochMillis - event.startEpochMillis) / 1000L).coerceAtLeast(60L)
                    put(CalendarContract.Events.RRULE, event.rawRRule)
                    put(CalendarContract.Events.DURATION, "P${durationSec}S")
                } else {
                    put(CalendarContract.Events.DTEND, event.endEpochMillis)
                }
            }

            val insertedUri = runCatching {
                resolver.insert(CalendarContract.Events.CONTENT_URI, values)
            }.getOrNull()
            val eventId = insertedUri?.lastPathSegment?.toLongOrNull() ?: continue
            inserted++

            val minutesList = event.alarmMinutesList.ifEmpty { listOf(effectiveReminder) }
            for (minutes in minutesList) {
                val reminderValues = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, eventId)
                    put(CalendarContract.Reminders.MINUTES, minutes)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                runCatching {
                    resolver.insert(CalendarContract.Reminders.CONTENT_URI, reminderValues)
                }
            }
        }

        CalendarImportResult(
            success = inserted > 0 || schedule.rawEvents.isEmpty(),
            calendarId = target.id,
            calendarDisplayName = target.displayName,
            insertedCount = inserted,
            replacedCount = replacedCount,
            reminderMinutes = effectiveReminder,
            errorMessage = if (inserted == 0 && schedule.rawEvents.isNotEmpty()) "未能向小米日历写入事件" else null
        )
    }

    private fun hasCalendarPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
}
