package com.hyper.enhanced.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ClassReminderScheduler.ACTION_FIRE_CLASS_REMINDER -> {
                val title = intent.getStringExtra(ClassReminderScheduler.EXTRA_TITLE).orEmpty()
                if (title.isNotBlank()) {
                    ReminderNotifier.showClassReminder(
                        context = context,
                        title = title,
                        location = intent.getStringExtra(ClassReminderScheduler.EXTRA_LOCATION).orEmpty(),
                        teacher = intent.getStringExtra(ClassReminderScheduler.EXTRA_TEACHER).orEmpty(),
                        startEpochMillis = intent.getLongExtra(ClassReminderScheduler.EXTRA_START_MILLIS, System.currentTimeMillis()),
                        leadMinutes = intent.getIntExtra(ClassReminderScheduler.EXTRA_LEAD_MINUTES, 15)
                    )
                }
                ClassReminderScheduler.rescheduleNext(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                ClassReminderScheduler.rescheduleNext(context)
            }
        }
    }
}
