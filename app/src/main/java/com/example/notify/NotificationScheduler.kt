package com.example.notify

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.NotificationSettingsConfig
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Keeps the periodic [DailyReminderWorker] in sync with the notification preferences:
 * cancelled when reminders are disabled and re-queued (24h cadence, anchored to the
 * configured reminder time) whenever the settings change.
 */
object NotificationScheduler {
    const val UNIQUE_WORK_NAME = "daily_study_reminder"

    suspend fun sync(context: Context, settings: NotificationSettingsConfig) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val preferences = UserPreferencesRepository(context)
        if (!settings.notificationsEnabled) {
            preferences.setReminderWorkTimeKey("")
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        StudyNotifications.ensureChannel(context)
        // Only the reminder time determines the request; other settings changes
        // (goal, quota alert) must not cancel a possibly running reminder run.
        val timeKey = "${settings.reminderHour}:${settings.reminderMinute}"
        // Compare against the *persisted* key: an in-memory guard would be
        // empty on every process start and re-enqueue (cancelling a pending
        // reminder) on each app launch.
        if (timeKey == preferences.reminderWorkTimeKey.first()) return
        val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(
                initialDelayMillis(settings.reminderHour, settings.reminderMinute),
                TimeUnit.MILLISECONDS
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            // CANCEL_AND_REENQUEUE instead of UPDATE: UPDATE preserves the existing
            // run cycle, so a changed reminder time would only take effect after the
            // next run. Re-enqueueing recalculates the initial delay from the new time.
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            request
        )
        preferences.setReminderWorkTimeKey(timeKey)
    }

    /** Milliseconds from [now] until the next occurrence of the local reminder time. */
    fun initialDelayMillis(
        hour: Int,
        minute: Int,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val target = now.clone() as Calendar
        target.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        target.set(Calendar.MINUTE, minute.coerceIn(0, 59))
        target.set(Calendar.SECOND, 0)
        target.set(Calendar.MILLISECOND, 0)
        if (!target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
    }
}
