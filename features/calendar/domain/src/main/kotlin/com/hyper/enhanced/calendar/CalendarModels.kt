package com.hyper.enhanced.calendar

data class CalendarAccountInfo(
    val id: Long,
    val accountName: String,
    val accountType: String,
    val displayName: String,
    val isPrimary: Boolean,
    val color: Int = 0xFF2563EB.toInt(),
    val eventCount: Int = 0,
    val isManagedCollection: Boolean = false
)

data class CalendarCollectionInfo(
    val calendarId: Long,
    val collectionKey: String,
    val displayName: String,
    val color: Int,
    val eventCount: Int
)

data class CalendarPresetSpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultColor: Int,
    val onlineIcsUrl: String? = null
)

data class CalendarImportResult(
    val success: Boolean,
    val calendarId: Long,
    val calendarDisplayName: String,
    val insertedCount: Int,
    val replacedCount: Int,
    val reminderMinutes: Int,
    val errorMessage: String? = null
)

data class CalendarExportEvent(
    val uid: String,
    val title: String,
    val location: String,
    val description: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val timeZoneId: String,
    val allDay: Boolean,
    val rrule: String?,
    val duration: String?,
    val alarmMinutes: List<Int>,
    val exDate: String? = null
)
