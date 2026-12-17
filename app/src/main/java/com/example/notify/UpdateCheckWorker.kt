package com.example.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.UserPreferencesRepository
import com.example.update.GitHubUpdateChecker
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.flow.first

/**
 * Background update check: queries the configured GitHub repository for a newer
 * release and posts at most one notification per released version. The tag that
 * was already announced is persisted in [UserPreferencesRepository.updateNotifiedTag]
 * so repeated checks for the same release stay silent.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val preferences = UserPreferencesRepository(applicationContext)
            val settings = preferences.updateSettings.first()
            if (!settings.autoCheckUpdates || settings.githubRepo.isBlank()) {
                return Result.success()
            }

            val appLanguage = preferences.userProfile.first().appLanguage
            val result = GitHubUpdateChecker.checkLatestRelease(
                repoSlug = settings.githubRepo,
                context = applicationContext,
                appLanguage = appLanguage
            )
            if (result is UpdateCheckResult.UpdateAvailable) {
                val notifiedTag = preferences.updateNotifiedTag.first()
                if (result.info.latestVersion != notifiedTag) {
                    val posted = StudyNotifications.showUpdateAvailable(
                        context = applicationContext,
                        appLanguage = appLanguage,
                        version = result.info.latestVersion
                    )
                    // Only remember the tag once the user could actually see it,
                    // so the notification reappears after permission is granted.
                    if (posted) preferences.setUpdateNotifiedTag(result.info.latestVersion)
                }
            }
            Result.success()
        } catch (t: Throwable) {
            Result.retry()
        }
    }
}
