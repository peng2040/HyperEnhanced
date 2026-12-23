package com.hyper.enhanced.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ClassReminderScheduler.ACTION_SYNC_SMART_ALARMS,
            ClassReminderScheduler.ACTION_FIRE_CLASS_REMINDER,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val pending = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        DeskClockAlarmSyncer.syncToDeskClock(appContext, forceManual = false)
                    } catch (_: Throwable) {
                        ClassReminderScheduler.scheduleNextSmartSync(appContext)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
