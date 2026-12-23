package com.hyper.enhanced.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.hyper.enhanced.root.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object CalendarIcsExporter {

    private val UTC_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val LOCAL_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    suspend fun exportCalendarToIcs(
        context: Context,
        calendarId: Long,
        calendarName: String
    ): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                RootShell.grantModulePermissions(context.packageName)
            }
            require(context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
                "缺少日历读取权限"
            }

            val events = mutableListOf<CalendarExportEvent>()
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.UID_2445,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.EVENT_TIMEZONE,
                CalendarContract.Events.ALL_DAY,
                CalendarContract.Events.RRULE,
                CalendarContract.Events.DURATION
            )
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0",
                arrayOf(calendarId.toString()),
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val eventId = c.getLong(0)
                    val uid = c.getString(1)?.takeIf { it.isNotBlank() } ?: "he-exp-$calendarId-$eventId@hyperenhanced"
                    val title = c.getString(2).orEmpty().ifBlank { "无标题日程" }
                    val location = c.getString(3).orEmpty()
                    val description = c.getString(4).orEmpty()
                    val dtStart = c.getLong(5)
                    val dtEndRaw = c.getLong(6)
                    val tz = c.getString(7)?.takeIf { it.isNotBlank() } ?: "Asia/Shanghai"
                    val allDay = c.getInt(8) == 1
                    val rrule = c.getString(9)?.takeIf { it.isNotBlank() }
                    val duration = c.getString(10)?.takeIf { it.isNotBlank() }
                    val dtEnd = if (dtEndRaw > dtStart) {
                        dtEndRaw
                    } else if (allDay) {
                        dtStart + 86_400_000L
                    } else {
                        dtStart + parseDurationMillis(duration)
                    }
                    val alarms = queryAlarmMinutes(context, eventId)
                    events += CalendarExportEvent(
                        uid = uid,
                        title = title,
                        location = location,
                        description = description,
                        startEpochMillis = dtStart,
                        endEpochMillis = dtEnd,
                        timeZoneId = tz,
                        allDay = allDay,
                        rrule = rrule,
                        duration = duration,
                        alarmMinutes = alarms
                    )
                }
            }
            val ics = buildIcsContent(calendarName = calendarName, events = events)
            ics to events.size
        }
    }

    fun buildIcsContent(
        calendarName: String,
        events: List<CalendarExportEvent>,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        val stamp = UTC_FMT.format(Instant.ofEpochMilli(nowEpochMillis))
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//HyperEnhanced//HyperOS Calendar Export//ZH")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("X-WR-CALNAME:${escapeText(calendarName)}")
        sb.appendLine("X-WR-TIMEZONE:Asia/Shanghai")

        for (ev in events) {
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${escapeText(ev.uid)}")
            sb.appendLine("DTSTAMP:$stamp")
            if (ev.allDay) {
                val startDate = Instant.ofEpochMilli(ev.startEpochMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val endDate = Instant.ofEpochMilli(ev.endEpochMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    .let { if (it.isAfter(startDate)) it else startDate.plusDays(1) }
                sb.appendLine("DTSTART;VALUE=DATE:${DATE_FMT.format(startDate)}")
                sb.appendLine("DTEND;VALUE=DATE:${DATE_FMT.format(endDate)}")
            } else {
                val zone = runCatching { ZoneId.of(ev.timeZoneId) }.getOrDefault(ZoneId.of("Asia/Shanghai"))
                val startLocal = Instant.ofEpochMilli(ev.startEpochMillis).atZone(zone)
                val endLocal = Instant.ofEpochMilli(ev.endEpochMillis).atZone(zone)
                sb.appendLine("DTSTART;TZID=${zone.id}:${LOCAL_FMT.format(startLocal)}")
                sb.appendLine("DTEND;TZID=${zone.id}:${LOCAL_FMT.format(endLocal)}")
            }
            if (!ev.rrule.isNullOrBlank()) {
                sb.appendLine("RRULE:${ev.rrule}")
            }
            sb.appendLine("SUMMARY:${escapeText(ev.title)}")
            if (ev.location.isNotBlank()) {
                sb.appendLine("LOCATION:${escapeText(ev.location)}")
            }
            if (ev.description.isNotBlank()) {
                sb.appendLine("DESCRIPTION:${escapeText(ev.description)}")
            }
            for (mins in ev.alarmMinutes.distinct().filter { it > 0 }) {
                sb.appendLine("BEGIN:VALARM")
                sb.appendLine("ACTION:DISPLAY")
                sb.appendLine("DESCRIPTION:${escapeText(ev.title)}")
                sb.appendLine("TRIGGER:-PT${mins}M")
                sb.appendLine("END:VALARM")
            }
            sb.appendLine("END:VEVENT")
        }

        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun queryAlarmMinutes(context: Context, eventId: Long): List<Int> {
        val list = mutableListOf<Int>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Reminders.CONTENT_URI,
                arrayOf(CalendarContract.Reminders.MINUTES),
                "${CalendarContract.Reminders.EVENT_ID} = ?",
                arrayOf(eventId.toString()),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val m = c.getInt(0)
                    if (m > 0) list += m
                }
            }
        }
        return list
    }

    private fun parseDurationMillis(duration: String?): Long {
        if (duration.isNullOrBlank()) return 3_600_000L
        val secMatch = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?").matchEntire(duration.trim())
            ?: return 3_600_000L
        val d = secMatch.groupValues[1].toLongOrNull() ?: 0L
        val h = secMatch.groupValues[2].toLongOrNull() ?: 0L
        val m = secMatch.groupValues[3].toLongOrNull() ?: 0L
        val s = secMatch.groupValues[4].toLongOrNull() ?: 0L
        val total = ((d * 86400L) + (h * 3600L) + (m * 60L) + s) * 1000L
        return total.coerceAtLeast(60_000L)
    }

    internal fun escapeText(input: String): String {
        return input
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
    }
}
