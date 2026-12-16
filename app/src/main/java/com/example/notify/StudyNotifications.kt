package com.example.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.util.LocaleHelper

/**
 * Central place for study-related notifications (daily reminder + quota reached).
 * All user facing text is resolved through [LocaleHelper] so notifications follow the
 * in-app language selection instead of the system locale.
 */
object StudyNotifications {
    const val CHANNEL_ID = "study_reminders"
    const val REMINDER_NOTIFICATION_ID = 4711
    const val GOAL_NOTIFICATION_ID = 4712

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    /** True when the app may post notifications (permission granted and not disabled). */
    fun canPost(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showDailyReminder(context: Context, appLanguage: String, remainingMinutes: Int) {
        notify(
            context = context,
            id = REMINDER_NOTIFICATION_ID,
            icon = android.R.drawable.ic_menu_my_calendar,
            title = LocaleHelper.getString(context, appLanguage, R.string.notification_reminder_title),
            text = LocaleHelper.getString(
                context,
                appLanguage,
                R.string.notification_reminder_text,
                remainingMinutes
            )
        )
    }

    fun showGoalReached(context: Context, appLanguage: String, studiedMinutes: Int) {
        notify(
            context = context,
            id = GOAL_NOTIFICATION_ID,
            icon = android.R.drawable.ic_menu_today,
            title = LocaleHelper.getString(context, appLanguage, R.string.notification_goal_reached_title),
            text = LocaleHelper.getString(
                context,
                appLanguage,
                R.string.notification_goal_reached_text,
                studiedMinutes
            )
        )
    }

    private fun notify(
        context: Context,
        id: Int,
        icon: Int,
        title: String,
        text: String
    ) {
        if (!canPost(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
