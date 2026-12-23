package com.hyper.enhanced.ics

import kotlinx.serialization.Serializable

@Serializable
enum class ImportDedupMode {
    REPLACE_BY_UID_OR_SOURCE,
    APPEND
}

@Serializable
data class IcsRRule(
    val freq: String,
    val interval: Int = 1,
    val count: Int? = null,
    val untilEpochMillis: Long? = null,
    val byDay: List<Int> = emptyList() // ISO-8601 dayOfWeek: 1=Mon .. 7=Sun
)

@Serializable
data class IcsEvent(
    val uid: String,
    val summary: String,
    val location: String = "",
    val description: String = "",
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val timeZoneId: String = "Asia/Shanghai",
    val allDay: Boolean = false,
    val rawRRule: String? = null,
    val rrule: IcsRRule? = null,
    val exDateMillis: List<Long> = emptyList(),
    val alarmMinutes: Int? = null,
    val alarmMinutesList: List<Int> = emptyList()
)

@Serializable
data class EventOccurrence(
    val uid: String,
    val title: String,
    val location: String,
    val teacher: String,
    val description: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val timeZoneId: String,
    val weekIndex: Int,
    val dayOfWeek: Int // 1=Mon .. 7=Sun
)

@Serializable
data class SectionSlot(
    val index: Int,
    val startTime: String, // HH:mm
    val endTime: String    // HH:mm
)

@Serializable
data class ParsedCourse(
    val id: String,
    val uid: String,
    val name: String,
    val location: String,
    val teacher: String,
    val dayOfWeek: Int, // 1=Mon .. 7=Sun
    val startTime: String, // HH:mm
    val endTime: String,   // HH:mm
    val startSection: Int,
    val endSection: Int,
    val weeks: List<Int>,
    val occurrences: List<EventOccurrence>
)

@Serializable
data class CourseScheduleModel(
    val name: String,
    val semesterStartDate: String, // yyyy-MM-dd (Monday of week 1)
    val totalWeeks: Int,
    val sectionSlots: List<SectionSlot>,
    val courses: List<ParsedCourse>,
    val rawEvents: List<IcsEvent>,
    val warnings: List<String> = emptyList()
)
