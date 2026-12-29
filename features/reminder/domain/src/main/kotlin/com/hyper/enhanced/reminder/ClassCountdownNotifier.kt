package com.hyper.enhanced.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.hyper.enhanced.contract.BridgeRoute

object ClassCountdownNotifier {

    const val CHANNEL_ID = "hyper_enhanced_class_countdown"
    private const val CHANNEL_NAME = "实时上课倒计时"
    const val NOTIFICATION_ID = 41099
    private const val REQUEST_CODE_DISMISS = 41091
    private const val REQUEST_CODE_OPEN_CONTROL = 41092

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "课前实时上课倒计时，开课后自动关闭"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun showCountdown(context: Context, info: ActiveCountdownInfo) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val dismissIntent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ClassReminderScheduler.ACTION_DISMISS_COUNTDOWN
            putExtra(ClassReminderScheduler.EXTRA_COURSE_ID, info.courseId)
        }
        val dismissPi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DISMISS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openControlIntent = Intent().apply {
            component = ComponentName(context.packageName, BridgeRoute.ACTIVITY_CLASS)
            putExtra(BridgeRoute.EXTRA_MODE, BridgeRoute.MODE_CLASS_ALARM_CONTROL)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_CONTROL,
            openControlIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailParts = buildList {
            add("${info.startTimeText} 上课")
            if (info.location.isNotBlank()) add("教室 ${info.location}")
            if (info.teacher.isNotBlank()) add(info.teacher)
        }
        val subtitle = detailParts.joinToString(" · ")

        val extras = Bundle().apply {
            putBoolean("android.requestPromotedOngoing", true)
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("即将上课 · ${info.title}")
            .setContentText(subtitle)
            .setSubText("上课倒计时")
            .setWhen(info.startEpochMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_EVENT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(contentPi)
            .addExtras(extras)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "关闭本次倒计时",
                    dismissPi
                ).build()
            )

        // Android 16+ Live Update / Promoted Ongoing short critical chip
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                val method = Notification.Builder::class.java.getMethod(
                    "setShortCriticalText",
                    String::class.java
                )
                method.invoke(builder, info.title.take(6))
            }
        }

        nm.notify(NOTIFICATION_ID, builder.build())
    }

    fun cancelCountdown(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID)
    }
}
