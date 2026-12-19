package com.example.notify

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.UpdateSettingsConfig
import java.util.concurrent.TimeUnit

/**
 * Keeps the periodic [UpdateCheckWorker] in sync with the update settings:
 * cancelled when automatic checks are disabled or no repository is configured,
 * otherwise kept running on a fixed hourly cycle (WorkManager's floor for
 * periodic work is 15 minutes). The worker reads repo and language from
 * preferences at runtime. UPDATE keeps an already scheduled cycle untouched
 * while replacing it as soon as the interval itself changes.
 */
object UpdateCheckScheduler {
    const val UNIQUE_WORK_NAME = "github_update_check"
    private const val INTERVAL_MINUTES = 60L
    private const val INITIAL_DELAY_MINUTES = 10L

    /** Repo the check is currently scheduled for; skips redundant re-enqueues. */
    @Volatile
    private var scheduledFor: String? = null

    fun sync(context: Context, settings: UpdateSettingsConfig) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!settings.autoCheckUpdates || settings.githubRepo.isBlank()) {
            scheduledFor = null
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        if (settings.githubRepo == scheduledFor) return
        scheduledFor = settings.githubRepo
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setInitialDelay(INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            // The check talks to the GitHub API - only run when online so an
            // offline device does not accumulate failing runs.
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
