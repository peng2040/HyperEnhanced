package com.hyper.enhanced.ics

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object CourseScheduleMapper {

    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE

    private val TEACHER_REGEX = Regex("(?:教师|老师|任课教师|Teacher)[：:\\s]+([^\\n,;；，]+)", RegexOption.IGNORE_CASE)
    private val SECTION_RANGE_REGEX = Regex("(?:节次[：:\\s]+(\\d{1,2})(?:\\s*[-~到至]\\s*(\\d{1,2}))?|第?(\\d{1,2})\\s*[-~到至]\\s*(\\d{1,2})\\s*节)")
    private val WEEK_START_REGEX = Regex("周次[：:\\s]+(\\d{1,2})")

    fun parseToSchedule(
        icsContent: String,
        fallbackName: String = "导入课程表",
        defaultZoneId: ZoneId = ZoneId.of("Asia/Shanghai")
    ): CourseScheduleModel {
        val (calName, events) = IcsParser.parse(icsContent, defaultZoneId)
        val scheduleName = calName?.takeIf { it.isNotBlank() } ?: fallbackName
        if (events.isEmpty()) {
            return CourseScheduleModel(
                name = scheduleName,
                semesterStartDate = LocalDate.now(defaultZoneId).with(DayOfWeek.MONDAY).format(DATE_FMT),
                totalWeeks = 1,
                sectionSlots = emptyList(),
                courses = emptyList(),
                rawEvents = emptyList(),
                warnings = listOf("未在 .ics 文件中解析到有效日程事件")
            )
        }

        val expandedRaw = events.flatMap { event ->
            val zone = runCatching { ZoneId.of(event.timeZoneId) }.getOrDefault(defaultZoneId)
            val teacher = extractTeacher(event.description, event.location)
            IcsParser.expandOccurrences(event).map { (startMs, endMs) ->
                val startZdt = Instant.ofEpochMilli(startMs).atZone(zone)
                Triple(event, teacher, Pair(startMs to endMs, startZdt))
            }
        }

        val inferredSemesterMonday = expandedRaw
            .mapNotNull { (event, _, timeData) ->
                val declaredWeek = extractStartWeek(event.description) ?: return@mapNotNull null
                val eventMonday = timeData.second.toLocalDate().with(DayOfWeek.MONDAY)
                eventMonday.minusWeeks((declaredWeek - 1).toLong())
            }
            .minOrNull()
        val earliestDate = expandedRaw.minOf { it.third.second.toLocalDate() }
        val semesterMonday = inferredSemesterMonday ?: earliestDate.with(DayOfWeek.MONDAY)

        val allOccurrences = expandedRaw.map { (event, teacher, timeData) ->
            val (bounds, startZdt) = timeData
            val weekIndex = (ChronoUnit.DAYS.between(semesterMonday, startZdt.toLocalDate()) / 7L).toInt() + 1
            EventOccurrence(
                uid = event.uid,
                title = event.summary,
                location = event.location,
                teacher = teacher,
                description = event.description,
                startEpochMillis = bounds.first,
                endEpochMillis = bounds.second,
                timeZoneId = event.timeZoneId,
                weekIndex = weekIndex.coerceAtLeast(1),
                dayOfWeek = startZdt.dayOfWeek.value
            )
        }.sortedBy { it.startEpochMillis }

        val maxWeek = allOccurrences.maxOfOrNull { it.weekIndex }?.coerceAtLeast(1) ?: 1

        // Build ordered unique time slots
        val distinctTimePairs = allOccurrences
            .map { occ ->
                val zone = runCatching { ZoneId.of(occ.timeZoneId) }.getOrDefault(defaultZoneId)
                val s = Instant.ofEpochMilli(occ.startEpochMillis).atZone(zone).format(TIME_FMT)
                val e = Instant.ofEpochMilli(occ.endEpochMillis).atZone(zone).format(TIME_FMT)
                s to e
            }
            .distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))

        val sectionSlots = distinctTimePairs.mapIndexed { idx, (s, e) ->
            SectionSlot(index = idx + 1, startTime = s, endTime = e)
        }
        val slotIndexByPair = sectionSlots.associateBy({ it.startTime to it.endTime }, { it.index })

        // Group into logical courses by (name, dayOfWeek, startTime, endTime, location)
        data class CourseKey(
            val name: String,
            val dayOfWeek: Int,
            val startTime: String,
            val endTime: String,
            val location: String
        )

        val grouped = allOccurrences.groupBy { occ ->
            val zone = runCatching { ZoneId.of(occ.timeZoneId) }.getOrDefault(defaultZoneId)
            val s = Instant.ofEpochMilli(occ.startEpochMillis).atZone(zone).format(TIME_FMT)
            val e = Instant.ofEpochMilli(occ.endEpochMillis).atZone(zone).format(TIME_FMT)
            CourseKey(occ.title, occ.dayOfWeek, s, e, occ.location)
        }

        val courses = grouped.entries.mapIndexed { idx, (key, occs) ->
            val firstOcc = occs.first()
            val explicitRange = extractSectionRange(firstOcc.description)
            val inferredSlot = slotIndexByPair[key.startTime to key.endTime] ?: (idx + 1)
            val startSection = explicitRange?.first ?: inferredSlot
            val endSection = explicitRange?.second ?: inferredSlot
            ParsedCourse(
                id = "course_${idx + 1}_${firstOcc.uid.take(12)}",
                uid = firstOcc.uid,
                name = key.name,
                location = key.location,
                teacher = firstOcc.teacher,
                dayOfWeek = key.dayOfWeek,
                startTime = key.startTime,
                endTime = key.endTime,
                startSection = startSection,
                endSection = endSection.coerceAtLeast(startSection),
                weeks = occs.map { it.weekIndex }.distinct().sorted(),
                occurrences = occs.sortedBy { it.startEpochMillis }
            )
        }.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }, { it.name }))

        val resolvedSectionSlots = buildSectionSlots(courses, sectionSlots)

        return CourseScheduleModel(
            name = scheduleName,
            semesterStartDate = semesterMonday.format(DATE_FMT),
            totalWeeks = maxWeek,
            sectionSlots = resolvedSectionSlots,
            courses = courses,
            rawEvents = events
        )
    }

    private fun buildSectionSlots(
        courses: List<ParsedCourse>,
        fallbackSlots: List<SectionSlot>
    ): List<SectionSlot> {
        val maxSec = courses.maxOfOrNull { it.endSection } ?: return fallbackSlots
        if (maxSec <= 0) return fallbackSlots

        val byIndex = mutableMapOf<Int, Pair<Int, Int>>()
        val periodSamples = mutableListOf<Int>()
        val breakSamples = mutableListOf<Int>()
        val orderedCourses = courses.sortedWith(
            compareBy<ParsedCourse> { it.endSection - it.startSection }.thenBy { it.startSection }
        )
        for (c in orderedCourses) {
            val count = (c.endSection - c.startSection + 1).coerceAtLeast(1)
            val startMin = parseHhMm(c.startTime) ?: continue
            val endMin = parseHhMm(c.endTime) ?: continue
            if (endMin <= startMin) continue

            if (count == 1) {
                byIndex.putIfAbsent(c.startSection, startMin to endMin)
                periodSamples += (endMin - startMin)
            } else {
                val total = endMin - startMin
                val gapTotal5 = 5 * (count - 1)
                val gapTotal10 = 10 * (count - 1)
                val (breakMin, periodMin) = when {
                    total > gapTotal5 && (total - gapTotal5) % count == 0 ->
                        5 to (total - gapTotal5) / count
                    total > gapTotal10 && (total - gapTotal10) % count == 0 ->
                        10 to (total - gapTotal10) / count
                    else ->
                        5 to ((total - gapTotal5) / count).coerceAtLeast(15)
                }
                periodSamples += periodMin
                breakSamples += breakMin
                for (offset in 0 until count) {
                    val s = startMin + offset * (periodMin + breakMin)
                    val e = if (offset == count - 1) endMin else (s + periodMin).coerceAtMost(endMin - 1)
                    if (e > s) {
                        byIndex.putIfAbsent(c.startSection + offset, s to e)
                    }
                }
            }
        }

        val dominantPeriodMin = periodSamples
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?.coerceIn(25, 60)
            ?: 40
        val dominantBreakMin = breakSamples
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?.coerceIn(5, 15)
            ?: 5

        // Fill missing section gaps strictly monotonically between nearest known bounds
        var idx = 1
        while (idx <= maxSec) {
            if (idx in byIndex) {
                idx++
                continue
            }
            val gapStart = idx
            while (idx <= maxSec && idx !in byIndex) idx++
            val gapEnd = idx - 1
            val gapCount = gapEnd - gapStart + 1

            val prevEnd = byIndex[gapStart - 1]?.second
            val nextStart = byIndex[gapEnd + 1]?.first

            when {
                prevEnd != null && nextStart != null && nextStart > prevEnd -> {
                    val needed = gapCount * dominantPeriodMin + gapCount * dominantBreakMin
                    if (prevEnd + needed < nextStart) {
                        var cursor = prevEnd + dominantBreakMin
                        for (k in 0 until gapCount) {
                            val s = cursor
                            val e = s + dominantPeriodMin
                            byIndex[gapStart + k] = s to e
                            cursor = e + dominantBreakMin
                        }
                    } else {
                        val span = nextStart - prevEnd
                        val step = span / (gapCount + 1)
                        val dur = (step - 5).coerceIn(20, 45).coerceAtMost((span / gapCount - 1).coerceAtLeast(1))
                        for (k in 0 until gapCount) {
                            val s = prevEnd + ((span - gapCount * dur) / (gapCount + 1)) * (k + 1) + k * dur
                            val e = (s + dur).coerceAtMost(nextStart - 1)
                            byIndex[gapStart + k] = s to e.coerceAtLeast(s + 1)
                        }
                    }
                }
                prevEnd != null -> {
                    var cursor = prevEnd + dominantBreakMin
                    for (k in 0 until gapCount) {
                        byIndex[gapStart + k] = cursor to (cursor + dominantPeriodMin)
                        cursor += dominantPeriodMin + dominantBreakMin
                    }
                }
                nextStart != null -> {
                    var cursor = nextStart - dominantBreakMin
                    for (k in gapCount - 1 downTo 0) {
                        val e = cursor
                        val s = (e - dominantPeriodMin).coerceAtLeast(0)
                        byIndex[gapStart + k] = s to e.coerceAtLeast(s + 1)
                        cursor = s - dominantBreakMin
                    }
                }
                else -> {
                    val baseMin = 8 * 60 + (gapStart - 1) * (dominantPeriodMin + dominantBreakMin)
                    for (k in 0 until gapCount) {
                        val s = baseMin + k * (dominantPeriodMin + dominantBreakMin)
                        byIndex[gapStart + k] = s to (s + dominantPeriodMin)
                    }
                }
            }
        }

        // Standard university timetables with evening classes (19:00+) typically have 3 evening slots (total 15)
        var finalMaxSec = maxSec
        val eveningCount = (1..finalMaxSec).count { sec -> (byIndex[sec]?.first ?: 0) >= 19 * 60 }
        if (eveningCount == 2 && finalMaxSec < 15) {
            val lastEnd = byIndex[finalMaxSec]?.second
            if (lastEnd != null && lastEnd + dominantBreakMin + dominantPeriodMin <= 22 * 60 + 30) {
                finalMaxSec += 1
                val s = lastEnd + dominantBreakMin
                byIndex[finalMaxSec] = s to (s + dominantPeriodMin)
            }
        }

        return (1..finalMaxSec).map { secIdx ->
            val pair = byIndex[secIdx] ?: ((8 * 60 + (secIdx - 1) * 50) to (8 * 60 + (secIdx - 1) * 50 + 40))
            SectionSlot(index = secIdx, startTime = formatHhMm(pair.first), endTime = formatHhMm(pair.second))
        }
    }

    private fun parseHhMm(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun formatHhMm(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    internal fun extractStartWeek(description: String): Int? {
        val w = WEEK_START_REGEX.find(description)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        return w.takeIf { it in 1..30 }
    }

    internal fun extractTeacher(description: String, location: String): String {
        TEACHER_REGEX.find(description)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotEmpty()) return it
        }
        TEACHER_REGEX.find(location)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotEmpty()) return it
        }
        return ""
    }

    internal fun extractSectionRange(description: String): Pair<Int, Int>? {
        val m = SECTION_RANGE_REGEX.find(description) ?: return null
        val start = (m.groupValues[1].ifEmpty { m.groupValues[3] }).toIntOrNull() ?: return null
        val end = (m.groupValues[2].ifEmpty { m.groupValues[4] }).toIntOrNull() ?: start
        return if (start in 1..20 && end in start..20) start to end else null
    }
}
