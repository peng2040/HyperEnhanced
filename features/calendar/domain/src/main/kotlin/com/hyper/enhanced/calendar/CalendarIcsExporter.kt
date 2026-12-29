package com.hyper.enhanced.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.hyper.enhanced.platform.rootapi.SelfPermissionPort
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

    @Volatile
    private var defaultPermissionPort: SelfPermissionPort? = null

    fun setSelfPermissionPort(port: SelfPermissionPort?) {
        defaultPermissionPort = port
    }

    suspend fun exportCalendarToIcs(
        context: Context,
        calendarId: Long,
        calendarName: String,
        permissionPort: SelfPermissionPort? = defaultPermissionPort
    ): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                permissionPort?.grantSelfPermissions(
                    permissions = CalendarFeatureManifest.DEFAULT_SELF_PERMISSIONS,
                    appOps = CalendarFeatureManifest.DEFAULT_SELF_APP_OPS,
                    selfPackageName = context.packageName
                )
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
                CalendarContract.Events.DURATION,
                CalendarContract.Events.EXDATE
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
                    val exDate = c.getString(11)?.takeIf { it.isNotBlank() }
                    val dtEnd = if (dtEndRaw > dtStart) {
                        dtEndRaw
                    } else if (!duration.isNullOrBlank()) {
                        dtStart + parseDurationMillis(duration)
                    } else if (allDay) {
                        dtStart + 86_400_000L
                    } else {
                        dtStart + 3_600_000L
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
                        alarmMinutes = alarms,
                        exDate = exDate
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
        fun line(text: String) {
            sb.append(text).append("\r\n")
        }
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//HyperEnhanced//HyperOS Calendar Export//ZH")
        line("CALSCALE:GREGORIAN")
        line("X-WR-CALNAME:${escapeText(calendarName)}")
        line("X-WR-TIMEZONE:Asia/Shanghai")

        for (ev in events) {
            line("BEGIN:VEVENT")
            line("UID:${escapeText(ev.uid)}")
            line("DTSTAMP:$stamp")
            if (ev.allDay) {
                val startDate = Instant.ofEpochMilli(ev.startEpochMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val endDate = Instant.ofEpochMilli(ev.endEpochMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    .let { if (it.isAfter(startDate)) it else startDate.plusDays(1) }
                line("DTSTART;VALUE=DATE:${DATE_FMT.format(startDate)}")
                line("DTEND;VALUE=DATE:${DATE_FMT.format(endDate)}")
            } else {
                val zone = runCatching { ZoneId.of(ev.timeZoneId) }.getOrDefault(ZoneId.of("Asia/Shanghai"))
                val startLocal = Instant.ofEpochMilli(ev.startEpochMillis).atZone(zone)
                val endLocal = Instant.ofEpochMilli(ev.endEpochMillis).atZone(zone)
                line("DTSTART;TZID=${zone.id}:${LOCAL_FMT.format(startLocal)}")
                line("DTEND;TZID=${zone.id}:${LOCAL_FMT.format(endLocal)}")
            }
            if (!ev.rrule.isNullOrBlank()) {
                line("RRULE:${ev.rrule}")
            }
            if (!ev.exDate.isNullOrBlank()) {
                line("EXDATE:${ev.exDate}")
            }
            line("SUMMARY:${escapeText(ev.title)}")
            if (ev.location.isNotBlank()) {
                line("LOCATION:${escapeText(ev.location)}")
            }
            if (ev.description.isNotBlank()) {
                line("DESCRIPTION:${escapeText(ev.description)}")
            }
            for (mins in ev.alarmMinutes.distinct().filter { it > 0 }) {
                line("BEGIN:VALARM")
                line("ACTION:DISPLAY")
                line("DESCRIPTION:${escapeText(ev.title)}")
                line("TRIGGER:-PT${mins}M")
                line("END:VALARM")
            }
            line("END:VEVENT")
        }

        line("END:VCALENDAR")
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

    internal fun parseDurationMillis(duration: String?): Long {
        if (duration.isNullOrBlank()) return 3_600_000L
        val raw = duration.trim().uppercase()
        Regex("P(\\d+)W").matchEntire(raw)?.let { m ->
            val w = m.groupValues[1].toLongOrNull() ?: 0L
            if (w > 0L) return w * 7L * 86_400_000L
        }
        // Compatibility for legacy non-standard Android/HyperEnhanced "P<n>S" durations without 'T'
        Regex("P(\\d+)S").matchEntire(raw)?.let { m ->
            val s = m.groupValues[1].toLongOrNull() ?: 0L
            if (s > 0L) return (s * 1000L).coerceAtLeast(60_000L)
        }
        val secMatch = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?").matchEntire(raw)
            ?: return 3_600_000L
        val d = secMatch.groupValues[1].toLongOrNull() ?: 0L
        val h = secMatch.groupValues[2].toLongOrNull() ?: 0L
        val m = secMatch.groupValues[3].toLongOrNull() ?: 0L
        val s = secMatch.groupValues[4].toLongOrNull() ?: 0L
        val total = ((d * 86400L) + (h * 3600L) + (m * 60L) + s) * 1000L
        return if (total > 0L) total.coerceAtLeast(60_000L) else 3_600_000L
    }

    internal fun escapeText(input: String): String {
        return input
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\r", "\\n")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
    }
}
