package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.lernsteinDataStore by preferencesDataStore(name = "lernstein_prefs")

data class UserProfileConfig(
    val role: UserRole = UserRole.STUDENT,
    val profileName: String = "",
    val gradeLevel: String = "",
    val focusMode: LearningFocusMode = LearningFocusMode.BALANCED,
    val appLanguage: String = "de",
    val isProfileNameFromKeycloak: Boolean = false,
    val isGradeLevelFromKeycloak: Boolean = false
)

data class UpdateSettingsConfig(
    val autoCheckUpdates: Boolean = true,
    val githubRepo: String = BuildConfig.GITHUB_REPO
)

/**
 * Daily study quota + notification preferences.
 *
 * @property notificationsEnabled master switch for the daily reminder worker
 * @property dailyGoalMinutes daily study quota in minutes (goal notifications + progress UI)
 * @property quotaAlertEnabled post an immediate notification once the daily quota is reached
 * @property reminderHour local hour of the daily reminder (0-23)
 * @property reminderMinute local minute of the daily reminder (0-59)
 */
data class NotificationSettingsConfig(
    val notificationsEnabled: Boolean = true,
    val dailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES,
    val quotaAlertEnabled: Boolean = true,
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
    val reminderMinute: Int = DEFAULT_REMINDER_MINUTE
) {
    val dailyGoalSeconds: Long
        get() = dailyGoalMinutes.coerceAtLeast(1) * 60L

    companion object {
        const val DEFAULT_DAILY_GOAL_MINUTES = 30
        const val DEFAULT_REMINDER_HOUR = 18
        const val DEFAULT_REMINDER_MINUTE = 0
        val GOAL_MINUTE_OPTIONS = listOf(10, 15, 20, 30, 45, 60, 90, 120)
    }
}

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SELECTED_DECK_ID = longPreferencesKey("selected_deck_id")
        val SELECTED_SUBJECT = stringPreferencesKey("selected_subject")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val USER_ROLE = stringPreferencesKey("user_role")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val GRADE_LEVEL = stringPreferencesKey("grade_level")
        val LEARNING_FOCUS = stringPreferencesKey("learning_focus")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val OIDC_PROVIDER_ID = stringPreferencesKey("oidc_provider_id")
        val KEYCLOAK_TEACHER_HINT = booleanPreferencesKey("keycloak_teacher_hint")
        val KEYCLOAK_ADMIN_HINT = booleanPreferencesKey("keycloak_admin_hint")
        val KEYCLOAK_LANGUAGE_HINT = booleanPreferencesKey("keycloak_language_hint")
        val KEYCLOAK_PROFILE_NAME = stringPreferencesKey("keycloak_profile_name")
        val KEYCLOAK_GRADE_LEVEL = stringPreferencesKey("keycloak_grade_level")
        val LAST_USER_ID = stringPreferencesKey("last_user_id")
        val UPDATE_NOTIFIED_TAG = stringPreferencesKey("update_notified_tag")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val QUOTA_ALERT_ENABLED = booleanPreferencesKey("quota_alert_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val LEVEL_UP_DISMISSED = stringPreferencesKey("level_up_dismissed_decks")
        /** Reminder time ("hour:minute") the daily reminder work is enqueued for. */
        val REMINDER_WORK_TIME_KEY = stringPreferencesKey("reminder_work_time_key")
    }

    val selectedDeckId: Flow<Long?> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_DECK_ID]
    }

    val selectedSubject: Flow<String?> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_SUBJECT]
    }

    val layoutMode: Flow<BrickLayoutMode> = context.lernsteinDataStore.data.map { prefs ->
        val raw = prefs[Keys.LAYOUT_MODE] ?: BrickLayoutMode.PATH.name
        runCatching { BrickLayoutMode.valueOf(raw) }.getOrDefault(BrickLayoutMode.PATH)
    }

    val userProfile: Flow<UserProfileConfig> = context.lernsteinDataStore.data.map { prefs ->
        val role = runCatching {
            UserRole.valueOf(prefs[Keys.USER_ROLE] ?: UserRole.STUDENT.name)
        }.getOrDefault(UserRole.STUDENT)
        val focus = runCatching {
            LearningFocusMode.valueOf(prefs[Keys.LEARNING_FOCUS] ?: LearningFocusMode.BALANCED.name)
        }.getOrDefault(LearningFocusMode.BALANCED)
        val lang = prefs[Keys.APP_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "de"
        val keycloakName = prefs[Keys.KEYCLOAK_PROFILE_NAME].orEmpty()
        val keycloakGrade = prefs[Keys.KEYCLOAK_GRADE_LEVEL].orEmpty()
        UserProfileConfig(
            role = role,
            profileName = keycloakName.ifBlank { prefs[Keys.PROFILE_NAME].orEmpty() },
            gradeLevel = keycloakGrade.ifBlank { prefs[Keys.GRADE_LEVEL].orEmpty() },
            focusMode = focus,
            appLanguage = lang,
            isProfileNameFromKeycloak = keycloakName.isNotBlank(),
            isGradeLevelFromKeycloak = keycloakGrade.isNotBlank()
        )
    }

    // distinctUntilChanged: the DataStore re-emits on *every* preference edit,
    // and the collectors re-schedule WorkManager work on each emission - that
    // would cancel a running reminder for an unrelated settings change.
    val updateSettings: Flow<UpdateSettingsConfig> = context.lernsteinDataStore.data.map { prefs ->
        val savedRepo = prefs[Keys.GITHUB_REPO]?.trim().orEmpty()
        UpdateSettingsConfig(
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            githubRepo = savedRepo.ifBlank { BuildConfig.GITHUB_REPO }
        )
    }.distinctUntilChanged()

    val notificationSettings: Flow<NotificationSettingsConfig> =
        context.lernsteinDataStore.data.map { prefs ->
            NotificationSettingsConfig(
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES]
                    ?: NotificationSettingsConfig.DEFAULT_DAILY_GOAL_MINUTES)
                    .coerceIn(1, 600),
                quotaAlertEnabled = prefs[Keys.QUOTA_ALERT_ENABLED] ?: true,
                reminderHour = (prefs[Keys.REMINDER_HOUR]
                    ?: NotificationSettingsConfig.DEFAULT_REMINDER_HOUR).coerceIn(0, 23),
                reminderMinute = (prefs[Keys.REMINDER_MINUTE]
                    ?: NotificationSettingsConfig.DEFAULT_REMINDER_MINUTE).coerceIn(0, 59)
            )
        }.distinctUntilChanged()

    val oidcProviderId: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        val saved = prefs[Keys.OIDC_PROVIDER_ID]?.trim().orEmpty()
        saved.ifBlank { BuildConfig.OIDC_PROVIDER_ID.ifBlank { "oidc.keycloak" } }
    }

    val keycloakTeacherHint: Flow<Boolean> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.KEYCLOAK_TEACHER_HINT] ?: false
    }

    val keycloakAdminHint: Flow<Boolean> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.KEYCLOAK_ADMIN_HINT] ?: false
    }

    val keycloakLanguageHint: Flow<Boolean> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.KEYCLOAK_LANGUAGE_HINT] ?: false
    }

    val keycloakProfileName: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.KEYCLOAK_PROFILE_NAME].orEmpty()
    }

    val keycloakGradeLevel: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.KEYCLOAK_GRADE_LEVEL].orEmpty()
    }

    /** Comma-separated deck ids whose level-up celebration banner was dismissed. */
    val levelUpDismissedDeckIds: Flow<Set<Long>> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.LEVEL_UP_DISMISSED]
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
    }

    suspend fun dismissLevelUp(deckId: Long) {
        context.lernsteinDataStore.edit { prefs ->
            val current = prefs[Keys.LEVEL_UP_DISMISSED]
                .orEmpty()
                .split(',')
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableSet()
            current.add(deckId)
            prefs[Keys.LEVEL_UP_DISMISSED] = current.joinToString(",")
        }
    }

    /**
     * Uid of the last signed-in user. Background workers (e.g. the daily
     * reminder) use it to open the right per-user database when Firebase has
     * not restored the auth state yet.
     */
    val lastUserId: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.LAST_USER_ID].orEmpty()
    }

    /** Release tag for which an update notification was already shown. */
    val updateNotifiedTag: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.UPDATE_NOTIFIED_TAG].orEmpty()
    }

    suspend fun setUpdateNotifiedTag(tag: String) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.UPDATE_NOTIFIED_TAG] = tag
        }
    }

    /**
     * Reminder time currently enqueued in WorkManager. Persisted so the first
     * sync after a process start can skip a redundant CANCEL_AND_REENQUEUE -
     * which would otherwise cancel a pending reminder run on every app launch.
     */
    val reminderWorkTimeKey: Flow<String> = context.lernsteinDataStore.data.map { prefs ->
        prefs[Keys.REMINDER_WORK_TIME_KEY].orEmpty()
    }

    suspend fun setReminderWorkTimeKey(timeKey: String) {
        context.lernsteinDataStore.edit { prefs ->
            if (timeKey.isBlank()) {
                prefs.remove(Keys.REMINDER_WORK_TIME_KEY)
            } else {
                prefs[Keys.REMINDER_WORK_TIME_KEY] = timeKey
            }
        }
    }

    suspend fun setSelectedDeckId(deckId: Long?) {
        context.lernsteinDataStore.edit { prefs ->
            if (deckId == null) {
                prefs.remove(Keys.SELECTED_DECK_ID)
            } else {
                prefs[Keys.SELECTED_DECK_ID] = deckId
            }
        }
    }

    suspend fun setSelectedSubject(subject: String?) {
        context.lernsteinDataStore.edit { prefs ->
            if (subject.isNullOrBlank()) {
                prefs.remove(Keys.SELECTED_SUBJECT)
            } else {
                prefs[Keys.SELECTED_SUBJECT] = subject.trim()
            }
        }
    }

    suspend fun setLayoutMode(mode: BrickLayoutMode) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.LAYOUT_MODE] = mode.name
        }
    }

    suspend fun setUserRole(role: UserRole) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.USER_ROLE] = role.name
        }
    }

    suspend fun setProfileName(name: String) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.PROFILE_NAME] = name.trim()
        }
    }

    suspend fun setGradeLevel(gradeLevel: String) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.GRADE_LEVEL] = gradeLevel.trim()
        }
    }

    suspend fun setLearningFocus(focus: LearningFocusMode) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.LEARNING_FOCUS] = focus.name
        }
    }

    suspend fun setAppLanguage(lang: String) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = lang.lowercase()
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(1, 600)
        }
    }

    suspend fun setQuotaAlertEnabled(enabled: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.QUOTA_ALERT_ENABLED] = enabled
        }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setGitHubRepo(repo: String) {
        context.lernsteinDataStore.edit { prefs ->
            val trimmed = repo.trim()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.GITHUB_REPO)
            } else {
                prefs[Keys.GITHUB_REPO] = trimmed
            }
        }
    }

    suspend fun setOidcProviderId(providerId: String) {
        context.lernsteinDataStore.edit { prefs ->
            val trimmed = providerId.trim()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.OIDC_PROVIDER_ID)
            } else {
                val normalized = if (trimmed.startsWith("oidc.")) trimmed else "oidc.$trimmed"
                prefs[Keys.OIDC_PROVIDER_ID] = normalized
            }
        }
    }

    suspend fun setKeycloakTeacherHint(isTeacher: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.KEYCLOAK_TEACHER_HINT] = isTeacher
        }
    }

    suspend fun setKeycloakAdminHint(isAdmin: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.KEYCLOAK_ADMIN_HINT] = isAdmin
        }
    }

    suspend fun setKeycloakLanguageHint(isLanguageLearner: Boolean) {
        context.lernsteinDataStore.edit { prefs ->
            prefs[Keys.KEYCLOAK_LANGUAGE_HINT] = isLanguageLearner
        }
    }

    suspend fun setKeycloakProfileName(name: String?) {
        context.lernsteinDataStore.edit { prefs ->
            val trimmed = name?.trim().orEmpty()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.KEYCLOAK_PROFILE_NAME)
            } else {
                prefs[Keys.KEYCLOAK_PROFILE_NAME] = trimmed
                prefs[Keys.PROFILE_NAME] = trimmed
            }
        }
    }

    suspend fun setKeycloakGradeLevel(gradeLevel: String?) {
        context.lernsteinDataStore.edit { prefs ->
            val trimmed = gradeLevel?.trim().orEmpty()
            if (trimmed.isBlank()) {
                prefs.remove(Keys.KEYCLOAK_GRADE_LEVEL)
            } else {
                prefs[Keys.KEYCLOAK_GRADE_LEVEL] = trimmed
                prefs[Keys.GRADE_LEVEL] = trimmed
            }
        }
    }

    suspend fun ensureSessionForUser(userId: String) {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) return
        context.lernsteinDataStore.edit { prefs ->
            val previousUid = prefs[Keys.LAST_USER_ID]
            if (previousUid != cleanUid) {
                clearSessionKeys(prefs)
                prefs[Keys.LAST_USER_ID] = cleanUid
            }
        }
    }

    suspend fun clearUserSession() {
        context.lernsteinDataStore.edit { prefs ->
            clearSessionKeys(prefs)
            prefs.remove(Keys.LAST_USER_ID)
        }
    }

    private fun clearSessionKeys(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs.remove(Keys.SELECTED_DECK_ID)
        prefs.remove(Keys.SELECTED_SUBJECT)
        prefs.remove(Keys.USER_ROLE)
        prefs.remove(Keys.PROFILE_NAME)
        prefs.remove(Keys.GRADE_LEVEL)
        prefs.remove(Keys.LEARNING_FOCUS)
        prefs.remove(Keys.KEYCLOAK_TEACHER_HINT)
        prefs.remove(Keys.KEYCLOAK_ADMIN_HINT)
        prefs.remove(Keys.KEYCLOAK_LANGUAGE_HINT)
        prefs.remove(Keys.KEYCLOAK_PROFILE_NAME)
        prefs.remove(Keys.KEYCLOAK_GRADE_LEVEL)
        // Per-user state: deck ids restart at 1 in each account's own database,
        // so inherited dismissal ids would swallow the next user's level-up
        // celebration, and a stale tag would silence their update notification.
        prefs.remove(Keys.LEVEL_UP_DISMISSED)
        prefs.remove(Keys.UPDATE_NOTIFIED_TAG)
    }
}
