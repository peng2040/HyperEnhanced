package com.hyper.enhanced.reminder

import kotlinx.serialization.Serializable

@Serializable
data class ScheduledClassItem(
    val id: String,
    val uid: String,
    val title: String,
    val location: String,
    val teacher: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val weekIndex: Int,
    val dayOfWeek: Int
)

@Serializable
data class ReminderConfig(
    val enabled: Boolean = true,
    val leadMinutes: Int = 15,
    val items: List<ScheduledClassItem> = emptyList(),
    val lastUpdatedEpochMillis: Long = 0L
)

data class NextReminderPlan(
    val item: ScheduledClassItem,
    val triggerEpochMillis: Long,
    val leadMinutes: Int
)

object ReminderScheduleLogic {

    fun findNextReminder(
        items: List<ScheduledClassItem>,
        leadMinutes: Int,
        nowEpochMillis: Long
    ): NextReminderPlan? {
        val leadMs = leadMinutes.coerceIn(1, 180) * 60_000L
        return items
            .asSequence()
            .filter { it.startEpochMillis > nowEpochMillis }
            .map { item ->
                val idealTrigger = item.startEpochMillis - leadMs
                val actualTrigger = if (idealTrigger <= nowEpochMillis) nowEpochMillis + 5_000L else idealTrigger
                NextReminderPlan(item = item, triggerEpochMillis = actualTrigger, leadMinutes = leadMinutes)
            }
            .minByOrNull { it.triggerEpochMillis }
    }

    fun upcomingItems(
        items: List<ScheduledClassItem>,
        nowEpochMillis: Long,
        limit: Int = 30
    ): List<ScheduledClassItem> {
        return items
            .filter { it.endEpochMillis > nowEpochMillis }
            .sortedBy { it.startEpochMillis }
            .take(limit)
    }
}
