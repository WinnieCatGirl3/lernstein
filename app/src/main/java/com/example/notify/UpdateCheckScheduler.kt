package com.example.notify

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.UpdateSettingsConfig
import java.util.concurrent.TimeUnit

/**
 * Keeps the periodic [UpdateCheckWorker] in sync with the update settings:
 * cancelled when automatic checks are disabled or no repository is configured,
 * otherwise kept running on a fixed 6-hour cycle. The worker reads repo and
 * language from preferences at runtime, so the request itself never changes
 * and KEEP preserves the cycle across app launches.
 */
object UpdateCheckScheduler {
    const val UNIQUE_WORK_NAME = "github_update_check"
    private const val INTERVAL_HOURS = 6L
    private const val INITIAL_DELAY_MINUTES = 10L

    fun sync(context: Context, settings: UpdateSettingsConfig) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (!settings.autoCheckUpdates || settings.githubRepo.isBlank()) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setInitialDelay(INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
