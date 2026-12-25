package com.hyper.enhanced.ics

import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object IcsParser {

    private val DATE_TIME_BASIC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val DATE_BASIC = DateTimeFormatter.ofPattern("yyyyMMdd")
    private const val MAX_OCCURRENCES_PER_EVENT = 400

    fun parse(content: String, defaultZoneId: ZoneId = ZoneId.of("Asia/Shanghai")): Pair<String?, List<IcsEvent>> {
        val unfoldedLines = unfoldLines(content)
        var calendarName: String? = null
        val events = mutableListOf<IcsEvent>()

        var inEvent = false
        var inAlarm = false

        var uid: String? = null
        var summary: String? = null
        var location = ""
        var description = ""
        var startMillis: Long? = null
        var endMillis: Long? = null
        var durationMillis: Long? = null
        var tzId = defaultZoneId.id
        var allDay = false
        var rawRRule: String? = null
        val exDates = mutableListOf<Long>()
        val alarmList = mutableListOf<Int>()

        fun resetEvent() {
            uid = null
            summary = null
            location = ""
            description = ""
            startMillis = null
            endMillis = null
            durationMillis = null
            tzId = defaultZoneId.id
            allDay = false
            rawRRule = null
            exDates.clear()
            alarmList.clear()
        }

        for (rawLine in unfoldedLines) {
            val line = rawLine.trimEnd()
            if (line.isEmpty()) continue

            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    inAlarm = false
                    resetEvent()
                }
                line.equals("END:VEVENT", ignoreCase = true) -> {
                    val start = startMillis
                    val title = summary?.trim().orEmpty()
                    if (inEvent && start != null && title.isNotEmpty()) {
                        val end = endMillis ?: (start + (durationMillis ?: if (allDay) 86_400_000L else 2_700_000L))
                        val resolvedUid = uid?.takeIf { it.isNotBlank() }
                            ?: deterministicUid(title, start, end, location)
                        val zone = runCatching { ZoneId.of(tzId) }.getOrDefault(defaultZoneId)
                        val parsedRule = rawRRule?.let { parseRRule(it, zone) }
                        events += IcsEvent(
                            uid = resolvedUid,
                            summary = title,
                            location = location.trim(),
                            description = description.trim(),
                            startEpochMillis = start,
                            endEpochMillis = if (end >= start) end else start + 2_700_000L,
                            timeZoneId = zone.id,
                            allDay = allDay,
                            rawRRule = rawRRule,
                            rrule = parsedRule,
                            exDateMillis = exDates.toList(),
                            alarmMinutes = alarmList.firstOrNull(),
                            alarmMinutesList = alarmList.distinct()
                        )
                    }
                    inEvent = false
                    inAlarm = false
                }
                line.equals("BEGIN:VALARM", ignoreCase = true) && inEvent -> {
                    inAlarm = true
                }
                line.equals("END:VALARM", ignoreCase = true) && inEvent -> {
                    inAlarm = false
                }
                else -> {
                    val prop = parsePropertyLine(line) ?: continue
                    if (!inEvent) {
                        if (prop.name.equals("X-WR-CALNAME", ignoreCase = true)) {
                            calendarName = unescapeText(prop.value)
                        }
                        continue
                    }
                    if (inAlarm) {
                        if (prop.name.equals("TRIGGER", ignoreCase = true)) {
                            parseTriggerMinutes(prop.value)?.let { alarmList += it }
                        }
                        continue
                    }
                    when (prop.name.uppercase()) {
                        "UID" -> uid = prop.value.trim()
                        "SUMMARY" -> summary = unescapeText(prop.value)
                        "LOCATION" -> location = unescapeText(prop.value)
                        "DESCRIPTION" -> description = unescapeText(prop.value)
                        "DTSTART" -> {
                            val parsed = parseDateTime(prop.value, prop.params, defaultZoneId)
                            if (parsed != null) {
                                startMillis = parsed.epochMillis
                                tzId = parsed.zoneId.id
                                allDay = parsed.allDay
                            }
                        }
                        "DTEND" -> {
                            val parsed = parseDateTime(prop.value, prop.params, runCatching { ZoneId.of(tzId) }.getOrDefault(defaultZoneId))
                            if (parsed != null) {
                                endMillis = parsed.epochMillis
                            }
                        }
                        "DURATION" -> {
                            durationMillis = parseDurationMillis(prop.value)
                        }
                        "RRULE" -> rawRRule = prop.value.trim()
                        "EXDATE" -> {
                            val eventZone = runCatching { ZoneId.of(tzId) }.getOrDefault(defaultZoneId)
                            prop.value.split(",").forEach { token ->
                                parseDateTime(token.trim(), prop.params, eventZone)?.let {
                                    exDates += it.epochMillis
                                }
                            }
                        }
                    }
                }
            }
        }
        return calendarName to events
    }

    fun expandOccurrences(event: IcsEvent): List<Pair<Long, Long>> {
        val duration = (event.endEpochMillis - event.startEpochMillis).coerceAtLeast(60_000L)
        val rule = event.rrule ?: return listOf(event.startEpochMillis to event.endEpochMillis)
        val zone = runCatching { ZoneId.of(event.timeZoneId) }.getOrDefault(ZoneId.of("Asia/Shanghai"))
        val startZdt = Instant.ofEpochMilli(event.startEpochMillis).atZone(zone)
        val exSet = event.exDateMillis.toHashSet()
        val exDays = event.exDateMillis.map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.toHashSet()

        val result = mutableListOf<Pair<Long, Long>>()
        val maxCount = (rule.count ?: MAX_OCCURRENCES_PER_EVENT).coerceAtMost(MAX_OCCURRENCES_PER_EVENT)
        val until = rule.untilEpochMillis ?: startZdt.plusYears(1).toInstant().toEpochMilli()
        val interval = rule.interval.coerceAtLeast(1)
        var generatedCount = 0

        when (rule.freq.uppercase()) {
            "WEEKLY" -> {
                val targetDays = if (rule.byDay.isNotEmpty()) {
                    rule.byDay.distinct().sorted()
                } else {
                    listOf(startZdt.dayOfWeek.value)
                }
                val startWeekMonday = startZdt.toLocalDate().with(DayOfWeek.MONDAY)
                var weekStep = 0
                while (generatedCount < maxCount && weekStep < 120) {
                    val weekMonday = startWeekMonday.plusWeeks(weekStep.toLong() * interval)
                    var exceededUntil = false
                    for (dayIso in targetDays) {
                        val candidateDate = weekMonday.plusDays((dayIso - 1).toLong())
                        val candidateZdt = ZonedDateTime.of(candidateDate, startZdt.toLocalTime(), zone)
                        val millis = candidateZdt.toInstant().toEpochMilli()
                        if (millis < event.startEpochMillis) continue
                        if (millis > until) {
                            exceededUntil = true
                            break
                        }
                        generatedCount++
                        if (millis !in exSet && !(event.allDay && candidateDate in exDays)) {
                            result += millis to (millis + duration)
                        }
                        if (generatedCount >= maxCount) break
                    }
                    if (exceededUntil) break
                    weekStep++
                }
            }
            "DAILY" -> {
                var dayStep = 0
                while (generatedCount < maxCount && dayStep < MAX_OCCURRENCES_PER_EVENT) {
                    val candidateZdt = startZdt.plusDays(dayStep.toLong() * interval)
                    val millis = candidateZdt.toInstant().toEpochMilli()
                    if (millis > until) break
                    generatedCount++
                    if (millis !in exSet) {
                        result += millis to (millis + duration)
                    }
                    dayStep++
                }
            }
            else -> {
                result += event.startEpochMillis to event.endEpochMillis
            }
        }
        return if (result.isEmpty()) listOf(event.startEpochMillis to event.endEpochMillis) else result
    }

    internal fun unfoldLines(content: String): List<String> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val rawLines = normalized.split("\n")
        val out = ArrayList<String>(rawLines.size)
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out[out.lastIndex] + line.substring(1)
            } else {
                out.add(line)
            }
        }
        return out
    }

    internal fun unescapeText(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private data class PropertyLine(
        val name: String,
        val params: Map<String, String>,
        val value: String
    )

    private fun parsePropertyLine(line: String): PropertyLine? {
        var inQuotes = false
        var colonIdx = -1
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ':' -> if (!inQuotes) {
                    colonIdx = i
                    break
                }
            }
        }
        if (colonIdx <= 0) return null
        val left = line.substring(0, colonIdx)
        val value = line.substring(colonIdx + 1)
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var partInQuotes = false
        for (ch in left) {
            when {
                ch == '"' -> {
                    partInQuotes = !partInQuotes
                    cur.append(ch)
                }
                ch == ';' && !partInQuotes -> {
                    parts += cur.toString()
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
        }
        parts += cur.toString()
        val name = parts.first().trim()
        val params = mutableMapOf<String, String>()
        for (i in 1 until parts.size) {
            val eqIdx = parts[i].indexOf('=')
            if (eqIdx > 0) {
                val k = parts[i].substring(0, eqIdx).trim().uppercase()
                val v = parts[i].substring(eqIdx + 1).trim().trim('"')
                params[k] = v
            }
        }
        return PropertyLine(name, params, value)
    }

    private data class ParsedDateTime(
        val epochMillis: Long,
        val zoneId: ZoneId,
        val allDay: Boolean
    )

    private fun parseDateTime(
        rawValue: String,
        params: Map<String, String>,
        defaultZoneId: ZoneId
    ): ParsedDateTime? {
        val v = rawValue.trim()
        if (v.isEmpty()) return null
        val tzParam = params["TZID"]
        val resolvedZone = tzParam?.let { resolveZone(it, defaultZoneId) } ?: defaultZoneId
        val isDateOnly = params["VALUE"].equals("DATE", ignoreCase = true) || v.length == 8

        return runCatching {
            when {
                isDateOnly -> {
                    val date = LocalDate.parse(v.take(8), DATE_BASIC)
                    val utcZone = ZoneId.of("UTC")
                    val millis = date.atStartOfDay(utcZone).toInstant().toEpochMilli()
                    ParsedDateTime(millis, utcZone, true)
                }
                v.endsWith("Z", ignoreCase = true) -> {
                    val ldt = LocalDateTime.parse(v.dropLast(1), DATE_TIME_BASIC)
                    val instant = ldt.toInstant(ZoneOffset.UTC)
                    ParsedDateTime(instant.toEpochMilli(), defaultZoneId, false)
                }
                else -> {
                    val ldt = LocalDateTime.parse(v.take(15), DATE_TIME_BASIC)
                    val zdt = ldt.atZone(resolvedZone)
                    ParsedDateTime(zdt.toInstant().toEpochMilli(), resolvedZone, false)
                }
            }
        }.getOrNull()
    }

    private fun resolveZone(tzid: String, fallbackZone: ZoneId = ZoneId.of("Asia/Shanghai")): ZoneId {
        return runCatching { ZoneId.of(tzid) }.getOrElse {
            when {
                tzid.contains("Shanghai", ignoreCase = true) ||
                    tzid.contains("China", ignoreCase = true) ||
                    tzid.contains("Beijing", ignoreCase = true) -> ZoneId.of("Asia/Shanghai")
                else -> fallbackZone
            }
        }
    }

    private fun parseRRule(raw: String, zone: ZoneId): IcsRRule? {
        val map = raw.split(";")
            .mapNotNull { token ->
                val idx = token.indexOf('=')
                if (idx > 0) token.substring(0, idx).uppercase() to token.substring(idx + 1).trim() else null
            }
            .toMap()
        val freq = map["FREQ"] ?: return null
        val interval = map["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = map["COUNT"]?.toIntOrNull()?.takeIf { it > 0 }
        val until = map["UNTIL"]?.let { rawUntil ->
            val trimmed = rawUntil.trim()
            if (trimmed.length == 8) {
                runCatching {
                    val date = LocalDate.parse(trimmed, DATE_BASIC)
                    date.atTime(23, 59, 59, 999_000_000).atZone(zone).toInstant().toEpochMilli()
                }.getOrNull()
            } else {
                parseDateTime(trimmed, emptyMap(), zone)?.epochMillis
            }
        }
        val byDay = map["BYDAY"]?.split(",")?.mapNotNull { dayToken ->
            when (dayToken.takeLast(2).uppercase()) {
                "MO" -> 1
                "TU" -> 2
                "WE" -> 3
                "TH" -> 4
                "FR" -> 5
                "SA" -> 6
                "SU" -> 7
                else -> null
            }
        }.orEmpty()
        return IcsRRule(freq = freq, interval = interval, count = count, untilEpochMillis = until, byDay = byDay)
    }

    private fun parseTriggerMinutes(raw: String): Int? {
        val m = Regex("-?P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?)?", RegexOption.IGNORE_CASE)
            .find(raw.trim()) ?: return null
        val days = m.groupValues[1].toIntOrNull() ?: 0
        val hours = m.groupValues[2].toIntOrNull() ?: 0
        val mins = m.groupValues[3].toIntOrNull() ?: 0
        val total = days * 1440 + hours * 60 + mins
        return total.takeIf { it > 0 }
    }

    private fun parseDurationMillis(raw: String): Long? {
        val trimmed = raw.trim().uppercase()
        Regex("P(\\d+)W").matchEntire(trimmed)?.let { m ->
            val weeks = m.groupValues[1].toLongOrNull() ?: 0L
            if (weeks > 0L) return weeks * 7L * 86_400_000L
        }
        val m = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?").matchEntire(trimmed)
            ?: return null
        val days = m.groupValues[1].toLongOrNull() ?: 0L
        val hours = m.groupValues[2].toLongOrNull() ?: 0L
        val mins = m.groupValues[3].toLongOrNull() ?: 0L
        val secs = m.groupValues[4].toLongOrNull() ?: 0L
        val totalSec = days * 86_400L + hours * 3_600L + mins * 60L + secs
        return if (totalSec > 0L) totalSec * 1_000L else null
    }

    private fun deterministicUid(summary: String, start: Long, end: Long, location: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$summary|$start|$end|$location".toByteArray(Charsets.UTF_8))
        return "he-" + digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
