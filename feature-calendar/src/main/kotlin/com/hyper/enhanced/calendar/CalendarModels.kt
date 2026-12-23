package com.hyper.enhanced.calendar

data class CalendarAccountInfo(
    val id: Long,
    val accountName: String,
    val accountType: String,
    val displayName: String,
    val isPrimary: Boolean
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
