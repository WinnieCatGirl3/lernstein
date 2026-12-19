package com.example.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.AppNavRequest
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
    const val UPDATE_NOTIFICATION_ID = 4713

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

    /**
     * Announces a newer release found by the background update check.
     * Returns true when the notification was actually posted - callers use this
     * to remember the announced version and avoid duplicate announcements.
     * Tapping runs the in-app update check, which then shows the update dialog.
     */
    fun showUpdateAvailable(context: Context, appLanguage: String, version: String): Boolean =
        notify(
            context = context,
            id = UPDATE_NOTIFICATION_ID,
            icon = android.R.drawable.stat_sys_download,
            title = LocaleHelper.getString(context, appLanguage, R.string.update_notify_title),
            text = LocaleHelper.getString(context, appLanguage, R.string.update_notify_text, version),
            navTarget = AppNavRequest.Target.UPDATE
        )

    /**
     * Tapping the notification opens (or brings to the front) the app and,
     * when [navTarget] is set, navigates accordingly. CLEAR_TOP + SINGLE_TOP
     * reuses an already running instance instead of stacking a second MainActivity.
     */
    private fun appPendingIntent(
        context: Context,
        requestCode: Int,
        navTarget: AppNavRequest.Target? = AppNavRequest.Target.STATISTICS
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            navTarget?.let { putExtra(AppNavRequest.EXTRA_TARGET, it.name) }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Posts the notification; returns true when it was actually shown. */
    private fun notify(
        context: Context,
        id: Int,
        icon: Int,
        title: String,
        text: String,
        navTarget: AppNavRequest.Target? = AppNavRequest.Target.STATISTICS
    ): Boolean {
        if (!canPost(context)) return false
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(appPendingIntent(context, id, navTarget))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        }.getOrDefault(false)
    }
}
