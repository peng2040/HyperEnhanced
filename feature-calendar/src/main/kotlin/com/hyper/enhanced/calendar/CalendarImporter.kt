package com.hyper.enhanced.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.IcsEvent
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.root.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CalendarImporter {

    const val MODULE_SOURCE_TAG = "com.hyper.enhanced"
    const val COLLECTION_ACCOUNT_NAME = "HyperEnhanced"
    const val COLLECTION_NAME_PREFIX = "he_col_"

    val COLLECTION_PALETTE: List<Pair<String, Int>> = listOf(
        "钴蓝" to 0xFF2563EB.toInt(),
        "翠绿" to 0xFF059669.toInt(),
        "琥珀" to 0xFFD97706.toInt(),
        "绛紫" to 0xFF7C3AED.toInt(),
        "玫红" to 0xFFDB2777.toInt(),
        "青碧" to 0xFF0891B2.toInt()
    )

    private fun syncAdapterUri(baseUri: Uri): Uri {
        return baseUri.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, COLLECTION_ACCOUNT_NAME)
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
    }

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
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.NAME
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
                    val color = cursor.getInt(6)
                    val internalName = cursor.getString(7).orEmpty()
                    val managed = accName == COLLECTION_ACCOUNT_NAME && internalName.startsWith(COLLECTION_NAME_PREFIX)
                    val count = countEventsInCalendar(context, id)
                    result += CalendarAccountInfo(
                        id = id,
                        accountName = accName,
                        accountType = accType,
                        displayName = displayName,
                        isPrimary = isPrimary,
                        color = color,
                        eventCount = count,
                        isManagedCollection = managed
                    )
                }
            }
        }
        result
    }

    suspend fun listAllReadableCalendars(context: Context): List<CalendarAccountInfo> = withContext(Dispatchers.IO) {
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
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.NAME
        )
        val result = mutableListOf<CalendarAccountInfo>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.DELETED} = 0",
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val accName = cursor.getString(1).orEmpty()
                    val accType = cursor.getString(2).orEmpty()
                    val displayName = cursor.getString(3).orEmpty().ifBlank { accName }
                    val isPrimary = cursor.getInt(4) == 1
                    val color = cursor.getInt(5)
                    val internalName = cursor.getString(6).orEmpty()
                    val managed = accName == COLLECTION_ACCOUNT_NAME && internalName.startsWith(COLLECTION_NAME_PREFIX)
                    result += CalendarAccountInfo(
                        id = id,
                        accountName = accName,
                        accountType = accType,
                        displayName = displayName,
                        isPrimary = isPrimary,
                        color = color,
                        eventCount = countEventsInCalendar(context, id),
                        isManagedCollection = managed
                    )
                }
            }
        }
        result
    }

    suspend fun listManagedCollections(context: Context): List<CalendarCollectionInfo> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            RootShell.grantModulePermissions(context.packageName)
        }
        if (!hasCalendarPermission(context)) return@withContext emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.NAME,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR
        )
        val selection = "${CalendarContract.Calendars.ACCOUNT_NAME} = ? AND ${CalendarContract.Calendars.ACCOUNT_TYPE} = ? AND ${CalendarContract.Calendars.DELETED} = 0"
        val args = arrayOf(COLLECTION_ACCOUNT_NAME, CalendarContract.ACCOUNT_TYPE_LOCAL)

        val result = mutableListOf<CalendarCollectionInfo>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                args,
                "${CalendarContract.Calendars._ID} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val internalName = c.getString(1).orEmpty()
                    val key = internalName.removePrefix(COLLECTION_NAME_PREFIX)
                    val displayName = c.getString(2).orEmpty().ifBlank { key }
                    val color = c.getInt(3)
                    result += CalendarCollectionInfo(
                        calendarId = id,
                        collectionKey = key,
                        displayName = displayName,
                        color = color,
                        eventCount = countEventsInCalendar(context, id)
                    )
                }
            }
        }
        result
    }

    suspend fun deleteCollection(context: Context, calendarId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            RootShell.grantModulePermissions(context.packageName)
        }
        if (!hasCalendarPermission(context)) return@withContext false

        runCatching {
            val resolver = context.contentResolver
            resolver.delete(
                syncAdapterUri(CalendarContract.Events.CONTENT_URI),
                "${CalendarContract.Events.CALENDAR_ID} = ?",
                arrayOf(calendarId.toString())
            )
            val rows = resolver.delete(
                syncAdapterUri(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId)),
                null,
                null
            )
            rows > 0
        }.getOrDefault(false)
    }

    suspend fun importSchedule(
        context: Context,
        schedule: CourseScheduleModel,
        dedupMode: ImportDedupMode,
        reminderMinutes: Int,
        preferredCalendarId: Long? = null,
        collectionColor: Int = COLLECTION_PALETTE.first().second
    ): CalendarImportResult {
        if (preferredCalendarId != null) {
            return withContext(Dispatchers.IO) {
                if (!hasCalendarPermission(context)) {
                    RootShell.grantModulePermissions(context.packageName)
                }
                if (!hasCalendarPermission(context)) {
                    return@withContext CalendarImportResult(
                        success = false,
                        calendarId = preferredCalendarId,
                        calendarDisplayName = schedule.name,
                        insertedCount = 0,
                        replacedCount = 0,
                        reminderMinutes = reminderMinutes,
                        errorMessage = "缺少日历读写权限，请在模块中授予日历权限"
                    )
                }
                importIntoExistingCalendar(
                    context = context,
                    calendarId = preferredCalendarId,
                    calendarDisplayName = schedule.name,
                    events = schedule.rawEvents,
                    dedupMode = dedupMode,
                    reminderMinutes = reminderMinutes
                )
            }
        }
        val slug = sanitizeCollectionKey(schedule.name)
        return importEventsAsCollection(
            context = context,
            collectionKey = "ics_$slug",
            displayName = schedule.name,
            colorInt = collectionColor,
            events = schedule.rawEvents,
            reminderMinutes = reminderMinutes,
            replaceExisting = dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE
        )
    }

    suspend fun importEventsAsCollection(
        context: Context,
        collectionKey: String,
        displayName: String,
        colorInt: Int,
        events: List<IcsEvent>,
        reminderMinutes: Int = 15,
        replaceExisting: Boolean = true
    ): CalendarImportResult = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission(context)) {
            RootShell.grantModulePermissions(context.packageName)
        }
        if (!hasCalendarPermission(context)) {
            return@withContext CalendarImportResult(
                success = false,
                calendarId = -1L,
                calendarDisplayName = displayName,
                insertedCount = 0,
                replacedCount = 0,
                reminderMinutes = reminderMinutes,
                errorMessage = "缺少日历读写权限，请在模块中授予日历权限"
            )
        }

        val internalName = COLLECTION_NAME_PREFIX + sanitizeCollectionKey(collectionKey)
        val existingId = findManagedCalendarIdByName(context, internalName)
        val calId = if (existingId != null) {
            updateManagedCalendarMeta(context, existingId, displayName, colorInt)
            existingId
        } else {
            createManagedCalendar(context, internalName, displayName, colorInt)
        }

        if (calId == null || calId <= 0L) {
            return@withContext CalendarImportResult(
                success = false,
                calendarId = -1L,
                calendarDisplayName = displayName,
                insertedCount = 0,
                replacedCount = 0,
                reminderMinutes = reminderMinutes,
                errorMessage = "创建独立合订集子日历失败"
            )
        }

        importIntoExistingCalendar(
            context = context,
            calendarId = calId,
            calendarDisplayName = displayName,
            events = events,
            dedupMode = if (replaceExisting) ImportDedupMode.REPLACE_BY_UID_OR_SOURCE else ImportDedupMode.APPEND,
            reminderMinutes = reminderMinutes,
            collectionUriPrefix = "hyperenhanced://collection/$collectionKey/"
        )
    }

    private fun importIntoExistingCalendar(
        context: Context,
        calendarId: Long,
        calendarDisplayName: String,
        events: List<IcsEvent>,
        dedupMode: ImportDedupMode,
        reminderMinutes: Int,
        collectionUriPrefix: String = "hyperenhanced://course/"
    ): CalendarImportResult {
        val resolver = context.contentResolver
        var replacedCount = 0
        if (dedupMode == ImportDedupMode.REPLACE_BY_UID_OR_SOURCE) {
            replacedCount = runCatching {
                resolver.delete(
                    CalendarContract.Events.CONTENT_URI,
                    "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ?",
                    arrayOf(calendarId.toString(), MODULE_SOURCE_TAG)
                )
            }.getOrDefault(0)
        }

        var inserted = 0
        val effectiveReminder = reminderMinutes.coerceIn(0, 180)
        val utcFmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(java.time.ZoneOffset.UTC)
        val utcDayFmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'000000'Z'")
            .withZone(java.time.ZoneOffset.UTC)
        for (event in events) {
            val (normalizedStart, normalizedEnd) = if (event.allDay) {
                val zone = runCatching { java.time.ZoneId.of(event.timeZoneId) }
                    .getOrDefault(java.time.ZoneOffset.UTC)
                val s = if (event.startEpochMillis % 86_400_000L == 0L) {
                    event.startEpochMillis
                } else {
                    java.time.Instant.ofEpochMilli(event.startEpochMillis)
                        .atZone(zone)
                        .toLocalDate()
                        .atStartOfDay(java.time.ZoneOffset.UTC)
                        .toInstant()
                        .toEpochMilli()
                }
                val rawE = if (event.endEpochMillis % 86_400_000L == 0L) {
                    event.endEpochMillis
                } else {
                    java.time.Instant.ofEpochMilli(event.endEpochMillis)
                        .atZone(zone)
                        .toLocalDate()
                        .atStartOfDay(java.time.ZoneOffset.UTC)
                        .toInstant()
                        .toEpochMilli()
                }
                val e = if (rawE > s) rawE else s + 86_400_000L
                s to e
            } else {
                event.startEpochMillis to event.endEpochMillis
            }
            val hasReminders = !event.allDay && (event.alarmMinutesList.isNotEmpty() || effectiveReminder > 0)
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, event.summary)
                put(CalendarContract.Events.EVENT_LOCATION, event.location)
                put(CalendarContract.Events.DESCRIPTION, event.description)
                put(CalendarContract.Events.DTSTART, normalizedStart)
                put(CalendarContract.Events.EVENT_TIMEZONE, if (event.allDay) "UTC" else event.timeZoneId)
                put(CalendarContract.Events.ALL_DAY, if (event.allDay) 1 else 0)
                put(CalendarContract.Events.HAS_ALARM, if (hasReminders) 1 else 0)
                put(CalendarContract.Events.UID_2445, event.uid)
                put(CalendarContract.Events.CUSTOM_APP_PACKAGE, MODULE_SOURCE_TAG)
                put(CalendarContract.Events.CUSTOM_APP_URI, "$collectionUriPrefix${event.uid}")
                if (event.exDateMillis.isNotEmpty()) {
                    val fmt = if (event.allDay) utcDayFmt else utcFmt
                    val exDateCsv = event.exDateMillis
                        .distinct()
                        .sorted()
                        .joinToString(",") { ms -> fmt.format(java.time.Instant.ofEpochMilli(ms)) }
                    put(CalendarContract.Events.EXDATE, exDateCsv)
                }
                if (!event.rawRRule.isNullOrBlank()) {
                    val durationStr = if (event.allDay) {
                        val days = ((normalizedEnd - normalizedStart) / 86_400_000L).coerceAtLeast(1L)
                        "P${days}D"
                    } else {
                        val durationSec = ((normalizedEnd - normalizedStart) / 1000L).coerceAtLeast(60L)
                        "PT${durationSec}S"
                    }
                    put(CalendarContract.Events.RRULE, event.rawRRule)
                    put(CalendarContract.Events.DURATION, durationStr)
                } else {
                    put(CalendarContract.Events.DTEND, normalizedEnd)
                }
            }

            val insertedUri = runCatching {
                resolver.insert(CalendarContract.Events.CONTENT_URI, values)
            }.getOrNull()
            val eventId = insertedUri?.lastPathSegment?.toLongOrNull() ?: continue
            inserted++

            if (hasReminders) {
                val minutesList = event.alarmMinutesList.ifEmpty { listOf(effectiveReminder) }
                for (minutes in minutesList.filter { it > 0 }) {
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
        }

        return CalendarImportResult(
            success = inserted > 0 || events.isEmpty(),
            calendarId = calendarId,
            calendarDisplayName = calendarDisplayName,
            insertedCount = inserted,
            replacedCount = replacedCount,
            reminderMinutes = effectiveReminder,
            errorMessage = if (inserted == 0 && events.isNotEmpty()) "未能向小米日历写入事件" else null
        )
    }

    private fun findManagedCalendarIdByName(context: Context, internalName: String): Long? {
        return runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID),
                "${CalendarContract.Calendars.ACCOUNT_NAME} = ? AND ${CalendarContract.Calendars.ACCOUNT_TYPE} = ? AND ${CalendarContract.Calendars.NAME} = ? AND ${CalendarContract.Calendars.DELETED} = 0",
                arrayOf(COLLECTION_ACCOUNT_NAME, CalendarContract.ACCOUNT_TYPE_LOCAL, internalName),
                null
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        }.getOrNull()
    }

    private fun createManagedCalendar(
        context: Context,
        internalName: String,
        displayName: String,
        colorInt: Int
    ): Long? {
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, COLLECTION_ACCOUNT_NAME)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, internalName)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, displayName)
            put(CalendarContract.Calendars.CALENDAR_COLOR, colorInt)
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, COLLECTION_ACCOUNT_NAME)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, "Asia/Shanghai")
        }
        return runCatching {
            context.contentResolver.insert(syncAdapterUri(CalendarContract.Calendars.CONTENT_URI), values)
                ?.lastPathSegment?.toLongOrNull()
        }.getOrNull()
    }

    private fun updateManagedCalendarMeta(
        context: Context,
        calendarId: Long,
        displayName: String,
        colorInt: Int
    ) {
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, displayName)
            put(CalendarContract.Calendars.CALENDAR_COLOR, colorInt)
            put(CalendarContract.Calendars.VISIBLE, 1)
        }
        runCatching {
            context.contentResolver.update(
                syncAdapterUri(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId)),
                values,
                null,
                null
            )
        }
    }

    private fun countEventsInCalendar(context: Context, calendarId: Long): Int {
        return runCatching {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(CalendarContract.Events._ID),
                "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0",
                arrayOf(calendarId.toString()),
                null
            )?.use { it.count } ?: 0
        }.getOrDefault(0)
    }

    internal fun sanitizeCollectionKey(raw: String): String {
        val trimmed = raw.trim().ifBlank { "default" }
        val sb = StringBuilder()
        for (ch in trimmed) {
            if (ch.isLetterOrDigit() || ch == '_' || ch == '-') {
                sb.append(ch)
            } else {
                sb.append('_')
            }
        }
        val clean = sb.toString().replace(Regex("_+"), "_").trim('_')
        return (clean.ifBlank { "col_${trimmed.hashCode().toUInt()}" }).take(48)
    }

    private fun hasCalendarPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
}
