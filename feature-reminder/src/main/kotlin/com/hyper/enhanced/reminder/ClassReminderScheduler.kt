package com.hyper.enhanced.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object ClassReminderScheduler {

    const val ACTION_FIRE_CLASS_REMINDER = "com.hyper.enhanced.action.FIRE_CLASS_REMINDER"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_TEACHER = "extra_teacher"
    const val EXTRA_START_MILLIS = "extra_start_millis"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
    private const val REQUEST_CODE_NEXT_ALARM = 41001

    fun rescheduleNext(context: Context): NextReminderPlan? {
        val store = ReminderStore(context)
        val config = store.load()
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return null
        cancelPending(context, alarmManager)
        if (!config.enabled || config.items.isEmpty()) return null

        val next = ReminderScheduleLogic.findNextReminder(
            items = config.items,
            leadMinutes = config.leadMinutes,
            nowEpochMillis = System.currentTimeMillis()
        ) ?: return null

        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_FIRE_CLASS_REMINDER
            putExtra(EXTRA_TITLE, next.item.title)
            putExtra(EXTRA_LOCATION, next.item.location)
            putExtra(EXTRA_TEACHER, next.item.teacher)
            putExtra(EXTRA_START_MILLIS, next.item.startEpochMillis)
            putExtra(EXTRA_LEAD_MINUTES, next.leadMinutes)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerEpochMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerEpochMillis, pi)
        }
        return next
    }

    fun cancelPending(context: Context, alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)) {
        val am = alarmManager ?: return
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_FIRE_CLASS_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }
}
