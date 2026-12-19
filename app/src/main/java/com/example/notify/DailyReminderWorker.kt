package com.example.notify

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.StudyDatabase
import com.example.data.StudyTimer
import com.example.data.UserPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.math.ceil

/**
 * Periodic worker that posts the daily study reminder (or a quota-reached summary)
 * at the user configured time. Scheduled by [NotificationScheduler].
 */
class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        return try {
            val preferences = UserPreferencesRepository(context)
            val settings = preferences.notificationSettings.first()
            if (!settings.notificationsEnabled) return Result.success()

            val appLanguage = preferences.userProfile.first().appLanguage
            // Prefer the signed-in user, but fall back to the last known session:
            // after a restart Firebase may not have restored the auth state yet,
            // and the per-user database (not the shared one) holds the stats.
            val uid = Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: preferences.lastUserId.first().takeIf { it.isNotBlank() }
                ?: return Result.success()
            val dao = StudyDatabase.getInstance(context, uid).studyDao()

            val day = StudyTimer.dayKey()
            val studiedSeconds = dao.getDailyStat(day)?.totalSeconds ?: 0L
            val studiedMinutes = ceil(studiedSeconds / 60.0).toLong()

            StudyNotifications.ensureChannel(context)
            if (studiedSeconds >= settings.dailyGoalSeconds) {
                if (settings.quotaAlertEnabled) {
                    StudyNotifications.showGoalReached(
                        context = context,
                        appLanguage = appLanguage,
                        studiedMinutes = studiedMinutes.toInt()
                    )
                }
            } else {
                val remaining = settings.dailyGoalSeconds - studiedSeconds
                val remainingMinutes = ceil(remaining / 60.0).toInt().coerceAtLeast(1)
                StudyNotifications.showDailyReminder(
                    context = context,
                    appLanguage = appLanguage,
                    remainingMinutes = remainingMinutes
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Daily reminder failed (attempt ${runAttemptCount + 1}): ${t.message}")
            // Bounded retries: a missed reminder must not be retried forever;
            // the next 24h period will run a fresh attempt anyway.
            if (runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
        }
    }

    private companion object {
        const val TAG = "DailyReminderWorker"
        const val MAX_ATTEMPTS = 3
    }
}
