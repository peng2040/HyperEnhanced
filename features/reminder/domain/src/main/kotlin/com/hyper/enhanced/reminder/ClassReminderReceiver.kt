package com.hyper.enhanced.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8_000L) {
                    when (action) {
                        ClassReminderScheduler.ACTION_UPDATE_COUNTDOWN -> {
                            DeskClockAlarmSyncer.refreshCountdownOnly(appContext)
                        }
                        ClassReminderScheduler.ACTION_DISMISS_COUNTDOWN -> {
                            val courseId = intent.getStringExtra(ClassReminderScheduler.EXTRA_COURSE_ID).orEmpty()
                            DeskClockAlarmSyncer.dismissCountdownCourse(appContext, courseId)
                        }
                        ClassReminderScheduler.ACTION_SYNC_SMART_ALARMS,
                        ClassReminderScheduler.ACTION_FIRE_CLASS_REMINDER,
                        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
                        Intent.ACTION_BOOT_COMPLETED,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED,
                        Intent.ACTION_MY_PACKAGE_REPLACED -> {
                            DeskClockAlarmSyncer.syncToDeskClock(appContext, forceManual = false)
                        }
                    }
                }
            } catch (_: Throwable) {
                if (action == ClassReminderScheduler.ACTION_UPDATE_COUNTDOWN) {
                    ClassReminderScheduler.scheduleNextCountdownCheck(
                        appContext,
                        System.currentTimeMillis() + 15 * 60_000L
                    )
                } else {
                    ClassReminderScheduler.scheduleNextSmartSync(
                        appContext,
                        System.currentTimeMillis() + 15 * 60_000L
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
