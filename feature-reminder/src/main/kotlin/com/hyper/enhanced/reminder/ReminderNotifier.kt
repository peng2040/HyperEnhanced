package com.hyper.enhanced.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReminderNotifier {

    const val CHANNEL_ID = "hyper_enhanced_class_reminder"
    private const val CHANNEL_NAME = "上课前提醒"
    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "HyperEnhanced 上课前精准提醒通知"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 260, 140, 260)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        nm.createNotificationChannel(channel)
    }

    fun showClassReminder(
        context: Context,
        title: String,
        location: String,
        teacher: String,
        startEpochMillis: Long,
        leadMinutes: Int
    ) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val startTime = Instant.ofEpochMilli(startEpochMillis)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FMT)
        val detailParts = buildList {
            add("上课时间 $startTime")
            if (location.isNotBlank()) add("教室 $location")
            if (teacher.isNotBlank()) add("教师 $teacher")
        }
        val contentText = detailParts.joinToString(" · ")
        val notification = android.app.Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("即将上课（提前 ${leadMinutes} 分钟）：$title")
            .setContentText(contentText)
            .setStyle(android.app.Notification.BigTextStyle().bigText(contentText))
            .setAutoCancel(true)
            .setCategory(android.app.Notification.CATEGORY_REMINDER)
            .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
            .build()
        val notifId = (title.hashCode() xor startEpochMillis.toInt()) and 0x7FFFFFFF
        nm.notify(notifId, notification)
    }
}
