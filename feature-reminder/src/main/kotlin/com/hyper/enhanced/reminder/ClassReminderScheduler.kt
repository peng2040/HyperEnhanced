package com.hyper.enhanced.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object ClassReminderScheduler {

    const val ACTION_FIRE_CLASS_REMINDER = "com.hyper.enhanced.action.FIRE_CLASS_REMINDER"
    const val ACTION_SYNC_SMART_ALARMS = "com.hyper.enhanced.action.SYNC_SMART_ALARMS"
    const val ACTION_UPDATE_COUNTDOWN = "com.hyper.enhanced.action.UPDATE_CLASS_COUNTDOWN"
    const val ACTION_DISMISS_COUNTDOWN = "com.hyper.enhanced.action.DISMISS_CLASS_COUNTDOWN"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_TEACHER = "extra_teacher"
    const val EXTRA_START_MILLIS = "extra_start_millis"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
    const val EXTRA_COURSE_ID = "extra_course_id"
    private const val REQUEST_CODE_NEXT_ALARM = 41001
    private const val REQUEST_CODE_SMART_SYNC = 41002
    private const val REQUEST_CODE_COUNTDOWN = 41003

    fun scheduleNextSmartSync(context: Context, triggerEpochMillis: Long? = null) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val smartCfg = ReminderStore(context).loadSmartAlarmConfig()
        if (!smartCfg.morningEnabled && !smartCfg.noonEnabled && !smartCfg.countdownEnabled) {
            cancelSmartSync(context, alarmManager)
            return
        }

        // Preserve existing precise rollover schedule when called without an explicit target timestamp
        // (e.g., cold process start or preference save).
        if (triggerEpochMillis == null) {
            val probeIntent = Intent(context, ClassReminderReceiver::class.java).apply {
                action = ACTION_SYNC_SMART_ALARMS
            }
            val existingPi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_SMART_SYNC,
                probeIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existingPi != null) return
        }

        cancelSmartSync(context, alarmManager)
        val now = System.currentTimeMillis()
        val targetMillis = (triggerEpochMillis ?: (now + 3 * 60 * 60_000L)).coerceAtLeast(now + 120_000L)
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_SYNC_SMART_ALARMS
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SMART_SYNC,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMillis, pi)
        }
    }

    fun scheduleNextCountdownCheck(context: Context, triggerEpochMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelCountdownCheck(context, alarmManager)
        val now = System.currentTimeMillis()
        val targetMillis = triggerEpochMillis.coerceAtLeast(now + 5_000L)
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_UPDATE_COUNTDOWN
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_COUNTDOWN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetMillis, pi)
        }
    }

    fun cancelCountdownCheck(context: Context, alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)) {
        val am = alarmManager ?: return
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_UPDATE_COUNTDOWN
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_COUNTDOWN,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun cancelSmartSync(context: Context, alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)) {
        val am = alarmManager ?: return
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_SYNC_SMART_ALARMS
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SMART_SYNC,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun rescheduleNext(context: Context): NextReminderPlan? {
        // Legacy standalone class reminder notifications have been superseded by
        // smart wakeup alarms (M2) and live class countdown (M3).
        cancelPending(context)
        scheduleNextSmartSync(context)
        return null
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
