package com.example.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BrickHelpContent
import com.example.ai.BrickQuizSet
import com.example.ai.LernsteinAiService
import com.example.ai.QuizQuestion
import com.example.ai.QuizValidator
import com.example.R
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.BrickType
import com.example.data.ClassRoomWithDetails
import com.example.data.ClassStudentEntity
import com.example.data.DailyStudyStatEntity
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.data.LearningFocusMode
import com.example.data.MainNavTab
import com.example.data.NotificationSettingsConfig
import com.example.data.StagedUploadItem
import com.example.data.StudyDatabase
import com.example.data.StudyDeckEntity
import com.example.data.StudyRepository
import com.example.data.StudyTimer
import com.example.data.TeacherBrickReview
import com.example.data.UploadMaterialKind
import com.example.data.UserPreferencesRepository
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.example.data.decodeStudentBrickStates
import com.example.data.findLevelUpCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

import androidx.annotation.StringRes
import com.example.auth.detectSchoolDomain
import com.example.auth.hasFirebaseAdminClaim
import com.example.auth.hasFirebaseLanguageClaim
import com.example.auth.hasFirebaseTeacherClaim
import com.example.auth.isKeycloakOidcUser
import com.example.data.DeckTranslationCache
import com.example.data.FirestoreRepository
import com.example.data.UpdateSettingsConfig
import com.example.data.resolveStudentBrickState
import com.example.data.sanitizeCloudKey
import com.example.notify.NotificationScheduler
import com.example.notify.StudyNotifications
import com.example.notify.UpdateCheckScheduler
import com.example.update.AppUpdateInfo
import com.example.update.GitHubUpdateChecker
import com.example.update.UpdateCheckResult
import com.example.util.LocaleHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.firstOrNull
import java.util.Collections
import kotlin.math.ceil

private const val TAG = "LernsteinViewModel"
private const val DAILY_STATS_HISTORY_DAYS = 7

/** Hard cap for topic quiz generation so the sheet can never hang in Loading. */
private const val TOPIC_QUIZ_TIMEOUT_MS = 120_000L

/** How long a failed deck translation is skipped before it is retried. */
private const val TRANSLATION_RETRY_BACKOFF_MS = 5 * 60_000L

sealed interface HelpUiState {
    data object Idle : HelpUiState
    data object Loading : HelpUiState
    data class Ready(val help: BrickHelpContent) : HelpUiState
    data class Error(val message: String) : HelpUiState
}

sealed interface QuizUiState {
    data object Idle : QuizUiState
    data object Loading : QuizUiState
    data class Ready(val quiz: BrickQuizSet) : QuizUiState
    data class Error(val message: String) : QuizUiState
}

data class TopicQuizItem(
    val brickId: Long,
    val brickTitle: String,
    val brickType: BrickType,
    val alreadyMastered: Boolean,
    val question: QuizQuestion
)

sealed interface TopicQuizUiState {
    data object Closed : TopicQuizUiState
    data object Loading : TopicQuizUiState
    data class Ready(
        val items: List<TopicQuizItem>,
        val roundId: Long = System.nanoTime()
    ) : TopicQuizUiState
    data class Error(val message: String) : TopicQuizUiState
}

/**
 * Automatic progression to the next CEFR level once a language course is fully
 * mastered: the next level course is generated in the background and a
 * celebration banner offers to open it. The finished level stays untouched.
 */
data class LevelUpUiState(
    val phase: Phase,
    val completedDeckId: Long,
    val fromLevel: String,
    val toLevel: String,
    val targetLanguage: String = "",
    val newDeckId: Long? = null,
    val newSubject: String = ""
) {
    enum class Phase { GENERATING, READY, FAILED }
}

data class SubjectSummary(
    val name: String,
    val topicCount: Int,
    val masteredBricks: Int,
    val totalBricks: Int
)

/** Live study timer state exposed to the UI (statistics screen + quota progress). */
data class StudyTimerUiState(
    val todaySeconds: Long = 0L,
    val sessionSeconds: Long = 0L,
    val isRunning: Boolean = false
)

data class BrickFilterState(
    val query: String = "",
    val subject: String? = null,
    val deckId: Long? = null,
    val status: BrickStatus? = null,
    val brickType: BrickType? = null
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || subject != null || deckId != null || status != null || brickType != null
}

data class LernsteinUiState(
    val allDecks: List<DeckWithBricks> = emptyList(),
    val subjects: List<SubjectSummary> = emptyList(),
    val selectedSubject: String? = null,
    val visibleDecks: List<DeckWithBricks> = emptyList(),
    val activeDeck: DeckWithBricks? = null,
    val isShowingAllSubjectsOverview: Boolean = false,
    val isShowingStatistics: Boolean = false,
    val isShowingSearch: Boolean = false,
    val isShowingClassManagement: Boolean = false,
    val isRoleSheetOpen: Boolean = false,
    val userProfile: UserProfileConfig = UserProfileConfig(),
    val classRooms: List<ClassRoomWithDetails> = emptyList(),
    val searchFilter: BrickFilterState = BrickFilterState(),
    val layoutMode: BrickLayoutMode = BrickLayoutMode.PATH,
    val stagedUploads: List<StagedUploadItem> = emptyList(),
    val stagedSubjectOverride: String? = null,
    val stagedMaterialKind: UploadMaterialKind = UploadMaterialKind.THEORY_SHEET,
    val stagedTargetDeckId: Long? = null,
    val stagedTargetClassRoomId: Long? = null,
    val stagedTargetLanguage: String? = null,
    val stagedTargetLevel: String? = null,
    val isUploadSheetOpen: Boolean = false,
    val isLanguageCourseSheetOpen: Boolean = false,
    val preselectedCourseLanguage: String? = null,
    val isAnalyzingSheet: Boolean = false,
    val analysisError: String? = null,
    val selectedBrickId: Long? = null,
    val helpState: HelpUiState = HelpUiState.Idle,
    val quizState: QuizUiState = QuizUiState.Idle,
    val topicQuizState: TopicQuizUiState = TopicQuizUiState.Closed,
    val levelUpState: LevelUpUiState? = null,
    val mainNavTab: MainNavTab = MainNavTab.LEARN,
    val updateSettings: UpdateSettingsConfig = UpdateSettingsConfig(),
    val isCheckingUpdates: Boolean = false,
    val updateCheckResult: UpdateCheckResult? = null,
    val availableAppUpdate: AppUpdateInfo? = null,
    val keycloakPendingTeacherRole: Boolean = false
) {
    val selectedBrick: LearningBrickEntity?
        get() = allDecks
            .asSequence()
            .flatMap { it.bricks.asSequence() }
            .firstOrNull { it.id == selectedBrickId }
}

class LernsteinViewModel @JvmOverloads constructor(
    application: Application,
    private val currentUserId: String = ""
) : AndroidViewModel(application) {

    private val database = StudyDatabase.getInstance(
        application,
        currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
    )
    private val aiService = LernsteinAiService()
    private val repository = StudyRepository(
        context = application,
        studyDao = database.studyDao(),
        aiService = aiService
    )
    private val preferences = UserPreferencesRepository(application)
    private val firestoreRepository = FirestoreRepository.create(application)
    private var hasSyncedLegacyTeacherRooms = false

    private val studyTimer = StudyTimer(database.studyDao())

    private var startedActivityCount = 0
    private val activityLifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (startedActivityCount == 0) studyTimer.onAppForeground()
            startedActivityCount++
        }

        override fun onActivityStopped(activity: Activity) {
            startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
            if (startedActivityCount == 0) studyTimer.onAppBackground()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private val _notificationSettings = MutableStateFlow(NotificationSettingsConfig())
    val notificationSettings: StateFlow<NotificationSettingsConfig> = _notificationSettings.asStateFlow()

    private val _levelUpState = MutableStateFlow<LevelUpUiState?>(null)
    val levelUpState: StateFlow<LevelUpUiState?> = _levelUpState
    private val dismissedLevelUpDecks = mutableSetOf<Long>()
    private var levelUpDismissalsLoaded = false
    private var latestDecks: List<DeckWithBricks> = emptyList()

    val dailyStudyStats: StateFlow<List<DailyStudyStatEntity>> = database.studyDao()
        .observeRecentDailyStats(DAILY_STATS_HISTORY_DAYS)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val studyTimerState: StateFlow<StudyTimerUiState> = combine(
        studyTimer.todaySeconds,
        studyTimer.sessionSeconds,
        studyTimer.isRunning
    ) { today, session, running ->
        StudyTimerUiState(
            todaySeconds = today,
            sessionSeconds = session,
            isRunning = running
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyTimerUiState()
    )

    @Volatile
    private var currentLanguage: String = "de"
    private val inFlightTranslations = Collections.synchronizedSet(mutableSetOf<String>())
    /**
     * taskKey -> timestamp of the last failure. Entries expire after
     * [TRANSLATION_RETRY_BACKOFF_MS] so one transient error (offline, AI quota)
     * does not suppress the translation for the rest of the session.
     * Main-thread access only.
     */
    private val failedTranslations = mutableMapOf<String, Long>()

    private fun str(@StringRes resId: Int, vararg args: Any): String =
        LocaleHelper.getString(getApplication(), currentLanguage, resId, *args)

    init {
        // Celebrate the daily quota exactly once per day while the timer is running.
        studyTimer.onDailyGoalReached = { _, totalSeconds ->
            if (_notificationSettings.value.quotaAlertEnabled) {
                StudyNotifications.showGoalReached(
                    context = getApplication(),
                    appLanguage = currentLanguage,
                    studiedMinutes = ceil(totalSeconds / 60.0).toInt()
                )
            }
        }

        // Keep timer quota, notification channel and the reminder worker in sync.
        viewModelScope.launch {
            preferences.notificationSettings.collect { settings ->
                _notificationSettings.value = settings
                studyTimer.dailyGoalSeconds = settings.dailyGoalSeconds
                runCatching { NotificationScheduler.sync(getApplication(), settings) }
                    .onFailure { Log.w(TAG, "Notification scheduling failed: ${it.message}") }
            }
        }

        // One-shot navigation requests from notification taps (open statistics).
        viewModelScope.launch {
            AppNavRequest.pending.collect { target ->
                when (target) {
                    AppNavRequest.Target.STATISTICS -> {
                        setMainNavTab(MainNavTab.LEARN)
                        openStatistics()
                        AppNavRequest.consume()
                    }
                    AppNavRequest.Target.UPDATE -> {
                        checkForUpdates(isManual = false)
                        AppNavRequest.consume()
                    }
                    null -> Unit
                }
            }
        }

        // Keep the periodic background update check in sync with the settings.
        viewModelScope.launch {
            preferences.updateSettings.collect { updateCfg ->
                runCatching { UpdateCheckScheduler.sync(getApplication(), updateCfg) }
                    .onFailure { Log.w(TAG, "Update check scheduling failed: ${it.message}") }
            }
        }

        // Persisted level-up dismissals (kept across restarts).
        viewModelScope.launch {
            preferences.levelUpDismissedDeckIds.collect { ids ->
                val firstLoad = !levelUpDismissalsLoaded
                dismissedLevelUpDecks.addAll(ids)
                levelUpDismissalsLoaded = true
                if (firstLoad) {
                    maybeTriggerLevelUp(latestDecks.ifEmpty { uiState.value.allDecks })
                }
            }
        }

        // Automatic study time tracking: count while the app is visible.
        getApplication<Application>().registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
        studyTimer.onAppForeground()
    }

    init {
        // Keep repository language synced & translate any decks whose language differs from appLanguage
        viewModelScope.launch {
            combine(
                repository.decksWithBricks,
                preferences.userProfile,
                preferences.selectedDeckId
            ) { decks, profile, selectedDeckId ->
                Triple(decks, profile, selectedDeckId)
            }.collect { (decks, profile, selectedDeckId) ->
                val lang = LocaleHelper.normalizeLanguage(profile.appLanguage)
                currentLanguage = lang
                repository.currentAppLanguage = lang

                val now = System.currentTimeMillis()
                failedTranslations.entries.removeAll { now - it.value >= TRANSLATION_RETRY_BACKOFF_MS }

                val needsWork = decks
                    .sortedByDescending { it.deck.id == selectedDeckId }
                    .filter { DeckTranslationCache.needsTranslation(it, lang) }

                needsWork.forEach { deck ->
                    val sig = DeckTranslationCache.computeSignature(deck)
                    val taskKey = "${deck.deck.id}:$lang:$sig"
                    if (taskKey !in failedTranslations && inFlightTranslations.add(taskKey)) {
                        viewModelScope.launch {
                            try {
                                repository.translateAndCacheDeck(deck.deck.id, lang)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Deck translation skipped for $taskKey: ${e.message}")
                                failedTranslations[taskKey] = System.currentTimeMillis()
                            } finally {
                                inFlightTranslations.remove(taskKey)
                            }
                        }
                    }
                }

                // A fully mastered language course advances to the next CEFR level.
                latestDecks = decks
                maybeTriggerLevelUp(decks)
            }
        }

        // Real-time user profile + Firebase custom claim role enforcement
        viewModelScope.launch {
            var appliedInitialTab = false
            var createdMissingProfile = false
            val user = Firebase.auth.currentUser
            if (user != null) {
                preferences.ensureSessionForUser(user.uid)
            }
            val hasAdminClaim = hasFirebaseAdminClaim(user)
            val hasTeacherClaim = hasFirebaseTeacherClaim(user)
            val hasLanguageClaim = hasFirebaseLanguageClaim(user)

            firestoreRepository.observeUserProfile().collect { cloudProfile ->
                val activeUser = Firebase.auth.currentUser
                if (activeUser == null) return@collect

                val isOidc = isKeycloakOidcUser(activeUser)
                val hasKeycloakLanguageHint = isOidc && preferences.keycloakLanguageHint.firstOrNull() == true
                val hasLanguageRole = hasLanguageClaim || hasKeycloakLanguageHint

                if (cloudProfile != null) {
                    val resolvedRole = when {
                        hasAdminClaim || cloudProfile.role == "admin" -> UserRole.ADMIN
                        hasTeacherClaim || cloudProfile.role == "teacher" -> UserRole.TEACHER
                        hasLanguageRole || cloudProfile.role == "language" -> UserRole.LANGUAGE_LEARNER
                        else -> UserRole.STUDENT
                    }
                    preferences.setUserRole(resolvedRole)
                    when (resolvedRole) {
                        UserRole.ADMIN -> {
                            _isShowingClassManagement.value = false
                            if (!appliedInitialTab) {
                                _mainNavTab.value = MainNavTab.PROFILE
                                appliedInitialTab = true
                            }
                            if (hasAdminClaim && cloudProfile.role != "admin") {
                                syncProfileToCloud(
                                    allowAdminRoleWrite = true,
                                    forcedRole = UserRole.ADMIN
                                )
                            }
                        }
                        UserRole.TEACHER -> {
                            if (!appliedInitialTab) {
                                _mainNavTab.value = MainNavTab.CLASSES
                                appliedInitialTab = true
                            }
                            if (hasTeacherClaim && cloudProfile.role != "teacher") {
                                syncProfileToCloud(
                                    allowTeacherRoleWrite = true,
                                    forcedRole = UserRole.TEACHER
                                )
                            }
                        }
                        UserRole.LANGUAGE_LEARNER -> {
                            _isShowingClassManagement.value = false
                            if (!appliedInitialTab) {
                                if (_mainNavTab.value == MainNavTab.CLASSES) {
                                    _mainNavTab.value = MainNavTab.LANGUAGES
                                }
                                appliedInitialTab = true
                            }
                            if (hasLanguageRole && cloudProfile.role != "language") {
                                syncProfileToCloud(forcedRole = UserRole.LANGUAGE_LEARNER)
                            }
                        }
                        UserRole.STUDENT -> {
                            _isShowingClassManagement.value = false
                            if (!appliedInitialTab) {
                                appliedInitialTab = true
                            }
                        }
                    }

                    val keycloakName = if (isOidc) {
                        preferences.keycloakProfileName.firstOrNull()?.takeIf { it.isNotBlank() }
                            ?: activeUser.displayName?.takeIf { it.isNotBlank() }
                    } else null
                    val keycloakGrade = if (isOidc) {
                        preferences.keycloakGradeLevel.firstOrNull()?.takeIf { it.isNotBlank() }
                    } else null

                    if (keycloakName != null) {
                        if (preferences.keycloakProfileName.firstOrNull().isNullOrBlank()) {
                            preferences.setKeycloakProfileName(keycloakName)
                        }
                        preferences.setProfileName(keycloakName)
                    } else if (cloudProfile.displayName.isNotBlank()) {
                        preferences.setProfileName(cloudProfile.displayName)
                    }

                    if (keycloakGrade != null) {
                        preferences.setGradeLevel(keycloakGrade)
                    } else {
                        cloudProfile.schoolClass?.takeIf { it.isNotBlank() }?.let {
                            preferences.setGradeLevel(it)
                        }
                    }

                    val focus = when (cloudProfile.learningFocus) {
                        "exam" -> LearningFocusMode.EXAM_PREP
                        "step_by_step" -> LearningFocusMode.STEP_BY_STEP
                        else -> LearningFocusMode.BALANCED
                    }
                    preferences.setLearningFocus(focus)

                    if ((keycloakName != null && cloudProfile.displayName != keycloakName) ||
                        (keycloakGrade != null && cloudProfile.schoolClass != keycloakGrade)
                    ) {
                        syncProfileToCloud()
                    }
                } else if (!createdMissingProfile) {
                    createdMissingProfile = true
                    val resolvedRole = when {
                        hasAdminClaim -> UserRole.ADMIN
                        hasTeacherClaim -> UserRole.TEACHER
                        hasLanguageRole -> UserRole.LANGUAGE_LEARNER
                        else -> UserRole.STUDENT
                    }
                    preferences.setUserRole(resolvedRole)
                    when (resolvedRole) {
                        UserRole.ADMIN -> _mainNavTab.value = MainNavTab.PROFILE
                        UserRole.TEACHER -> _mainNavTab.value = MainNavTab.CLASSES
                        UserRole.LANGUAGE_LEARNER -> _mainNavTab.value = MainNavTab.LEARN
                        UserRole.STUDENT -> Unit
                    }
                    appliedInitialTab = true
                    val current = preferences.userProfile.firstOrNull() ?: UserProfileConfig()
                    if (isOidc && current.profileName.isBlank() && !activeUser.displayName.isNullOrBlank()) {
                        preferences.setKeycloakProfileName(activeUser.displayName!!)
                    } else if (current.profileName.isBlank() && !activeUser.displayName.isNullOrBlank()) {
                        preferences.setProfileName(activeUser.displayName!!)
                    }
                    syncProfileToCloud(
                        allowTeacherRoleWrite = hasTeacherClaim,
                        allowAdminRoleWrite = hasAdminClaim,
                        forcedRole = resolvedRole
                    )
                }
            }
        }

        // Real-time Firestore listener for Teacher-owned classrooms + students
        viewModelScope.launch {
            firestoreRepository.observeTeacherClassroomsWithStudents().collect { remoteList ->
                // Derive the uid from the *live* auth state only: the constructor
                // parameter stays non-blank after sign-out, and syncing an empty
                // remote list with a stale uid would wipe every local classroom.
                val uid = Firebase.auth.currentUser?.uid.orEmpty()
                if (uid.isNotBlank()) {
                    repository.syncTeacherCloudClassroomsToLocal(remoteList, uid)
                    if (!hasSyncedLegacyTeacherRooms) {
                        hasSyncedLegacyTeacherRooms = true
                        publishLegacyTeacherRoomsToCloud(uid)
                    }
                }
            }
        }

        // Real-time Firestore listener for Student-joined classrooms + own progress
        viewModelScope.launch {
            firestoreRepository.observeStudentClassrooms().collect { remoteList ->
                val uid = Firebase.auth.currentUser?.uid.orEmpty()
                if (uid.isNotBlank()) {
                    val fallbackName = uiState.value.userProfile.profileName.ifBlank {
                        Firebase.auth.currentUser?.displayName ?: str(R.string.role_student_fallback)
                    }
                    repository.syncStudentCloudClassroomsToLocal(remoteList, uid, fallbackName)
                }
            }
        }

        // Automatic GitHub update check on app startup
        viewModelScope.launch {
            val updateCfg = preferences.updateSettings.firstOrNull() ?: UpdateSettingsConfig()
            if (updateCfg.autoCheckUpdates && updateCfg.githubRepo.isNotBlank()) {
                checkForUpdates(isManual = false, repoOverride = updateCfg.githubRepo)
            }
        }
    }

    private suspend fun publishLegacyTeacherRoomsToCloud(uid: String) {
        val currentProfile = preferences.userProfile.firstOrNull() ?: return
        if (currentProfile.role != UserRole.TEACHER) return
        val teacherName = currentProfile.profileName.ifBlank {
            Firebase.auth.currentUser?.displayName ?: str(R.string.role_teacher_fallback)
        }
        val legacyRooms = repository.getClassRoomsSnapshot()
            .map { it.classRoom }
            .filter { it.cloudId.isBlank() && !it.isJoinedAsStudent && (it.teacherId.isBlank() || it.teacherId == uid) }
        for (room in legacyRooms) {
            val generatedCloudId = "class_${uid.take(8)}_${room.id}_${System.currentTimeMillis()}"
            val result = firestoreRepository.createClassroom(
                classId = generatedCloudId,
                name = room.name,
                subject = room.subject,
                teacherName = teacherName,
                joinCode = room.joinCode,
                notes = room.notes
            )
            if (result.isSuccess) {
                repository.updateClassRoomCloudMetadata(
                    classRoomId = room.id,
                    cloudId = generatedCloudId,
                    teacherId = uid,
                    name = room.name,
                    subject = room.subject,
                    joinCode = room.joinCode,
                    notes = room.notes,
                    isJoinedAsStudent = false
                )
                val assignedDecks = repository.getDecksWithBricksForClassRoom(room.id)
                for (assigned in assignedDecks) {
                    val ensured = repository.ensureDeckAndBrickCloudKeys(assigned.deck.id, uid) ?: continue
                    firestoreRepository.publishSharedDeckToClassroom(
                        classId = generatedCloudId,
                        deckCloudId = ensured.deck.cloudId,
                        title = ensured.deck.title,
                        subject = ensured.deck.subject,
                        bricks = ensured.bricks,
                        deckKind = ensured.deck.deckKind,
                        targetLanguage = ensured.deck.targetLanguage,
                        languageLevel = ensured.deck.languageLevel
                    )
                }
            }
        }
    }

    private fun syncProfileToCloud(
        allowTeacherRoleWrite: Boolean = false,
        allowAdminRoleWrite: Boolean = false,
        forcedRole: UserRole? = null
    ) {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser ?: return@launch
            val current = preferences.userProfile.firstOrNull() ?: uiState.value.userProfile
            val detectedDomain = detectSchoolDomain(user.email)
            val canWriteTeacher = allowTeacherRoleWrite || hasFirebaseTeacherClaim(user)
            val canWriteAdmin = allowAdminRoleWrite || hasFirebaseAdminClaim(user)
            val effectiveRole = forcedRole ?: current.role
            val roleValue = when (effectiveRole) {
                UserRole.ADMIN -> if (canWriteAdmin) "admin" else "student"
                UserRole.TEACHER -> if (canWriteTeacher) "teacher" else "student"
                UserRole.LANGUAGE_LEARNER -> "language"
                UserRole.STUDENT -> "student"
            }
            firestoreRepository.saveUserProfile(
                displayName = current.profileName.ifBlank { user.displayName.orEmpty() },
                email = user.email.orEmpty(),
                role = roleValue,
                schoolDomain = detectedDomain,
                schoolClass = if (effectiveRole == UserRole.STUDENT) current.gradeLevel else "",
                learningFocus = when (current.focusMode) {
                    LearningFocusMode.BALANCED -> "balanced"
                    LearningFocusMode.EXAM_PREP -> "exam"
                    LearningFocusMode.STEP_BY_STEP -> "step_by_step"
                },
                allowTeacherRoleWrite = canWriteTeacher,
                allowAdminRoleWrite = canWriteAdmin
            )
        }
    }

    private fun syncDeckIdToCloud(deckId: Long) {
        viewModelScope.launch {
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val deck = repository.ensureDeckAndBrickCloudKeys(deckId, uid) ?: return@launch
            firestoreRepository.syncDeckToCloud(deck)
            val assignedClassId = deck.deck.classRoomId
            if (assignedClassId != null && uid.isNotBlank()) {
                val room = repository.getClassRoomById(assignedClassId)
                if (room != null && room.cloudId.isNotBlank() && room.teacherId == uid) {
                    firestoreRepository.publishSharedDeckToClassroom(
                        classId = room.cloudId,
                        deckCloudId = deck.deck.cloudId,
                        title = deck.deck.title,
                        subject = deck.deck.subject,
                        bricks = deck.bricks,
                        deckKind = deck.deck.deckKind,
                        targetLanguage = deck.deck.targetLanguage,
                        languageLevel = deck.deck.languageLevel
                    )
                }
            }
        }
    }

    private suspend fun syncStudentBrickChangesToClassroom(deckId: Long, changedBrickIds: Set<Long>) {
        if (changedBrickIds.isEmpty()) return
        val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) return
        val deck = repository.ensureDeckAndBrickCloudKeys(deckId, uid) ?: return
        val classRoomId = deck.deck.classRoomId ?: return
        val room = repository.getClassRoomById(classRoomId) ?: return
        if (room.cloudId.isBlank()) return
        if (room.teacherId == uid && uiState.value.userProfile.role == UserRole.TEACHER) return

        val classDecks = repository.getDecksWithBricksForClassRoom(classRoomId)
        val allBricks = classDecks.flatMap { it.bricks }
        val overallPercent = if (allBricks.isEmpty()) {
            0
        } else {
            ((allBricks.count { it.status == BrickStatus.MASTERED } * 100f) / allBricks.size).toInt().coerceIn(0, 100)
        }
        val studentName = uiState.value.userProfile.profileName.ifBlank {
            Firebase.auth.currentUser?.displayName ?: str(R.string.role_student_fallback)
        }

        val targetBricks = deck.bricks.filter { it.id in changedBrickIds }
        for (brick in targetBricks) {
            firestoreRepository.updateStudentBrickState(
                classId = room.cloudId,
                studentUid = uid,
                studentName = studentName,
                brickKey = brick.cloudKey,
                deckCloudId = deck.deck.cloudId,
                status = brick.status,
                teacherReview = brick.teacherReview,
                teacherFeedback = brick.teacherFeedback,
                overallProgressPercent = overallPercent
            )
        }
    }

    private val _isAnalyzingSheet = MutableStateFlow(false)
    private val _analysisError = MutableStateFlow<String?>(null)
    private val _selectedBrickId = MutableStateFlow<Long?>(null)
    private val _helpState = MutableStateFlow<HelpUiState>(HelpUiState.Idle)
    private val _quizState = MutableStateFlow<QuizUiState>(QuizUiState.Idle)
    private val _topicQuizState = MutableStateFlow<TopicQuizUiState>(TopicQuizUiState.Closed)
    private val _stagedUploads = MutableStateFlow<List<StagedUploadItem>>(emptyList())
    private val _stagedSubjectOverride = MutableStateFlow<String?>(null)
    private val _stagedMaterialKind = MutableStateFlow(UploadMaterialKind.THEORY_SHEET)
    private val _stagedTargetDeckId = MutableStateFlow<Long?>(null)
    private val _stagedTargetClassRoomId = MutableStateFlow<Long?>(null)
    private val _stagedTargetLanguage = MutableStateFlow<String?>(null)
    /** CEFR level chosen for a target-language upload; A0 keeps the deck in the step/level-up flow. */
    private val _stagedTargetLevel = MutableStateFlow<String?>("A0")
    private val _isUploadSheetOpen = MutableStateFlow(false)
    private val _isLanguageCourseSheetOpen = MutableStateFlow(false)
    private val _preselectedCourseLanguage = MutableStateFlow<String?>(null)
    private val _isShowingSubjectsOverview = MutableStateFlow(false)
    private val _isShowingStatistics = MutableStateFlow(false)
    private val _isShowingSearch = MutableStateFlow(false)
    private val _isShowingClassManagement = MutableStateFlow(false)
    private val _isRoleSheetOpen = MutableStateFlow(false)
    private val _mainNavTab = MutableStateFlow(MainNavTab.LEARN)
    private val _searchFilter = MutableStateFlow(BrickFilterState())
    private val _isCheckingUpdates = MutableStateFlow(false)
    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult?>(null)
    private val _availableAppUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    private val _backupEvents = Channel<String>(Channel.BUFFERED)
    val backupEvents = _backupEvents.receiveAsFlow()

    private data class TransientState(
        val isAnalyzing: Boolean,
        val analysisError: String?,
        val selectedBrickId: Long?,
        val helpState: HelpUiState,
        val quizState: QuizUiState,
        val topicQuizState: TopicQuizUiState,
        val isShowingSubjectsOverview: Boolean,
        val isShowingStatistics: Boolean
    )

    private data class StagingState(
        val items: List<StagedUploadItem>,
        val subjectOverride: String?,
        val materialKind: UploadMaterialKind,
        val targetDeckId: Long?,
        val targetClassRoomId: Long?,
        val targetLanguage: String?,
        val targetLevel: String?,
        val isOpen: Boolean,
        val isLanguageCourseOpen: Boolean,
        val preselectedCourseLanguage: String?
    )

    private data class RoleState(
        val profile: UserProfileConfig,
        val classRooms: List<ClassRoomWithDetails>,
        val isRoleSheetOpen: Boolean,
        val isShowingClassManagement: Boolean,
        val keycloakTeacherHint: Boolean
    )

    private val transientFlow = combine(
        _isAnalyzingSheet,
        _analysisError,
        _selectedBrickId,
        _helpState,
        _quizState,
        _topicQuizState,
        _isShowingSubjectsOverview,
        _isShowingStatistics
    ) { values ->
        TransientState(
            isAnalyzing = values[0] as Boolean,
            analysisError = values[1] as String?,
            selectedBrickId = values[2] as Long?,
            helpState = values[3] as HelpUiState,
            quizState = values[4] as QuizUiState,
            topicQuizState = values[5] as TopicQuizUiState,
            isShowingSubjectsOverview = values[6] as Boolean,
            isShowingStatistics = values[7] as Boolean
        )
    }

    private val stagingFlow = combine(
        _stagedUploads,
        _stagedSubjectOverride,
        _stagedMaterialKind,
        _stagedTargetDeckId,
        _stagedTargetClassRoomId,
        _stagedTargetLanguage,
        _stagedTargetLevel,
        _isUploadSheetOpen,
        _isLanguageCourseSheetOpen,
        _preselectedCourseLanguage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        StagingState(
            items = values[0] as List<StagedUploadItem>,
            subjectOverride = values[1] as String?,
            materialKind = values[2] as UploadMaterialKind,
            targetDeckId = values[3] as Long?,
            targetClassRoomId = values[4] as Long?,
            targetLanguage = values[5] as String?,
            targetLevel = values[6] as String?,
            isOpen = values[7] as Boolean,
            isLanguageCourseOpen = values[8] as Boolean,
            preselectedCourseLanguage = values[9] as String?
        )
    }

    private val searchFlow = combine(
        _isShowingSearch,
        _searchFilter
    ) { isOpen, filter -> isOpen to filter }

    private data class UpdateUiState(
        val settings: UpdateSettingsConfig,
        val isChecking: Boolean,
        val checkResult: UpdateCheckResult?,
        val availableUpdate: AppUpdateInfo?
    )

    private val updateFlow = combine(
        preferences.updateSettings,
        _isCheckingUpdates,
        _updateCheckResult,
        _availableAppUpdate
    ) { settings, isChecking, checkResult, availableUpdate ->
        UpdateUiState(settings, isChecking, checkResult, availableUpdate)
    }

    private val roleFlow = combine(
        preferences.userProfile,
        repository.classRoomsWithDetails,
        _isRoleSheetOpen,
        _isShowingClassManagement,
        preferences.keycloakTeacherHint
    ) { profile, classRooms, isSheetOpen, isShowingClasses, keycloakHint ->
        RoleState(profile, classRooms, isSheetOpen, isShowingClasses, keycloakHint)
    }

    val uiState: StateFlow<LernsteinUiState> = combine(
        repository.decksWithBricks,
        preferences.selectedDeckId,
        preferences.selectedSubject,
        preferences.layoutMode,
        transientFlow,
        stagingFlow,
        searchFlow,
        roleFlow,
        _mainNavTab,
        updateFlow,
        _levelUpState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val rawDecks = values[0] as List<DeckWithBricks>
        val preferredDeckId = values[1] as Long?
        val preferredSubject = values[2] as String?
        val layoutMode = values[3] as BrickLayoutMode
        val transient = values[4] as TransientState
        val staging = values[5] as StagingState
        @Suppress("UNCHECKED_CAST")
        val searchState = values[6] as Pair<Boolean, BrickFilterState>
        val roleState = values[7] as RoleState
        val mainNavTab = values[8] as MainNavTab
        val updateState = values[9] as UpdateUiState
        val levelUpState = values[10] as LevelUpUiState?

        val activeLang = LocaleHelper.normalizeLanguage(roleState.profile.appLanguage)
        val localizedGeneral = LocaleHelper.getString(
            getApplication(),
            activeLang,
            R.string.default_subject_general
        )
        val decks = rawDecks.map { deckWithBricks ->
            DeckTranslationCache.projectForLanguage(
                deckWithBricks = deckWithBricks,
                targetLang = activeLang,
                localizedGeneralSubject = localizedGeneral
            )
        }

        val activeUid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
        val scopedClassRooms = when (roleState.profile.role) {
            UserRole.TEACHER -> roleState.classRooms.filter { room ->
                val tId = room.classRoom.teacherId
                (activeUid.isNotBlank() && tId == activeUid) ||
                    (tId.isBlank() && !room.classRoom.isJoinedAsStudent)
            }
            UserRole.LANGUAGE_LEARNER -> emptyList()
            else -> roleState.classRooms.filter { room ->
                room.classRoom.isJoinedAsStudent ||
                    (activeUid.isNotBlank() && room.students.any { it.studentUid == activeUid })
            }
        }
        val effectiveMainNavTab = when {
            roleState.profile.role == UserRole.LANGUAGE_LEARNER && mainNavTab == MainNavTab.CLASSES ->
                MainNavTab.LANGUAGES
            roleState.profile.role != UserRole.LANGUAGE_LEARNER && mainNavTab == MainNavTab.LANGUAGES ->
                MainNavTab.CLASSES
            else -> mainNavTab
        }

        val subjects = decks
            .groupBy { it.deck.subject.trim().ifBlank { localizedGeneral } }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (subjectName, subjectDecks) ->
                val allBricks = subjectDecks.flatMap { it.bricks }
                SubjectSummary(
                    name = subjectName,
                    topicCount = subjectDecks.size,
                    masteredBricks = allBricks.count { it.status == BrickStatus.MASTERED },
                    totalBricks = allBricks.size
                )
            }

        val validSelectedSubject = preferredSubject?.takeIf { sel ->
            subjects.any { it.name.equals(sel, ignoreCase = true) }
        }

        val visibleDecks = if (validSelectedSubject == null) {
            decks
        } else {
            decks.filter { it.deck.subject.equals(validSelectedSubject, ignoreCase = true) }
        }

        val activeDeck = visibleDecks.firstOrNull { it.deck.id == preferredDeckId }
            ?: decks.firstOrNull { it.deck.id == preferredDeckId }
            ?: visibleDecks.firstOrNull()
            ?: decks.firstOrNull()

        LernsteinUiState(
            allDecks = decks,
            subjects = subjects,
            selectedSubject = validSelectedSubject,
            visibleDecks = visibleDecks,
            activeDeck = activeDeck,
            isShowingAllSubjectsOverview = transient.isShowingSubjectsOverview && decks.isNotEmpty(),
            isShowingStatistics = transient.isShowingStatistics,
            isShowingSearch = searchState.first && decks.isNotEmpty(),
            isShowingClassManagement = roleState.isShowingClassManagement && roleState.profile.role == UserRole.TEACHER,
            isRoleSheetOpen = roleState.isRoleSheetOpen,
            userProfile = roleState.profile,
            classRooms = scopedClassRooms,
            searchFilter = searchState.second,
            layoutMode = layoutMode,
            stagedUploads = staging.items,
            stagedSubjectOverride = staging.subjectOverride,
            stagedMaterialKind = staging.materialKind,
            stagedTargetDeckId = staging.targetDeckId,
            stagedTargetClassRoomId = staging.targetClassRoomId,
            stagedTargetLanguage = staging.targetLanguage,
            stagedTargetLevel = staging.targetLevel,
            isUploadSheetOpen = staging.isOpen,
            isLanguageCourseSheetOpen = staging.isLanguageCourseOpen,
            preselectedCourseLanguage = staging.preselectedCourseLanguage,
            isAnalyzingSheet = transient.isAnalyzing,
            analysisError = transient.analysisError,
            selectedBrickId = transient.selectedBrickId,
            helpState = transient.helpState,
            quizState = transient.quizState,
            topicQuizState = transient.topicQuizState,
            levelUpState = levelUpState,
            mainNavTab = effectiveMainNavTab,
            updateSettings = updateState.settings,
            isCheckingUpdates = updateState.isChecking,
            updateCheckResult = updateState.checkResult,
            availableAppUpdate = updateState.availableUpdate,
            keycloakPendingTeacherRole = roleState.keycloakTeacherHint && roleState.profile.role != UserRole.TEACHER
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LernsteinUiState()
    )

    fun setMainNavTab(tab: MainNavTab) {
        _mainNavTab.value = tab
        _isShowingStatistics.value = false
        _isShowingSearch.value = false
        _isShowingSubjectsOverview.value = false
        if (tab != MainNavTab.LEARN) {
            _selectedBrickId.value = null
            _topicQuizState.value = TopicQuizUiState.Closed
        }
    }

    fun openUploadSheet(
        targetDeckId: Long? = null,
        initialKind: UploadMaterialKind? = null,
        targetClassRoomId: Long? = null
    ) {
        _stagedTargetDeckId.value = targetDeckId
        _stagedTargetClassRoomId.value = targetClassRoomId
        if (initialKind != null) {
            _stagedMaterialKind.value = initialKind
        }
        if (targetClassRoomId != null && _stagedSubjectOverride.value == null) {
            val room = uiState.value.classRooms.firstOrNull { it.classRoom.id == targetClassRoomId }?.classRoom
            if (room != null && room.subject.isNotBlank()) {
                _stagedSubjectOverride.value = room.subject
            }
        }
        _isUploadSheetOpen.value = true
    }

    fun closeUploadSheet() {
        _isUploadSheetOpen.value = false
    }

    fun addStagedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _stagedUploads.update { current ->
            val existingSet = current.map { it.uri }.toSet()
            val additions = uris.filterNot { it in existingSet }.mapIndexed { idx, uri ->
                repository.describeUri(uri, current.size + idx + 1)
            }
            current + additions
        }
        _isUploadSheetOpen.value = true
    }

    fun removeStagedUri(uri: Uri) {
        _stagedUploads.update { current -> current.filterNot { it.uri == uri } }
    }

    fun clearStagedUploads() {
        _stagedUploads.value = emptyList()
    }

    fun setStagedSubjectOverride(subject: String?) {
        _stagedSubjectOverride.value = subject?.trim()?.takeIf { it.isNotBlank() }
    }

    fun setStagedMaterialKind(kind: UploadMaterialKind) {
        _stagedMaterialKind.value = kind
    }

    fun setStagedTargetDeckId(deckId: Long?) {
        _stagedTargetDeckId.value = deckId
    }

    fun setStagedTargetClassRoomId(classRoomId: Long?) {
        _stagedTargetClassRoomId.value = classRoomId
    }

    fun setStagedTargetLanguage(lang: String?) {
        _stagedTargetLanguage.value = lang?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    }

    fun setStagedTargetLevel(level: String?) {
        _stagedTargetLevel.value = level?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: "A0"
    }

    fun openLanguageCourseSheet(initialTargetLanguage: String? = null) {
        _isUploadSheetOpen.value = false
        _preselectedCourseLanguage.value = initialTargetLanguage
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotBlank() }
        _isLanguageCourseSheetOpen.value = true
    }

    fun closeLanguageCourseSheet() {
        _isLanguageCourseSheetOpen.value = false
        _preselectedCourseLanguage.value = null
    }

    fun generateLanguageCourse(
        targetLanguageCode: String,
        cefrLevel: String,
        topic: String
    ) {
        if (_isAnalyzingSheet.value) return
        val existingSubjects = uiState.value.subjects.map { it.name }
        val targetClassRoomId = _stagedTargetClassRoomId.value
        _isLanguageCourseSheetOpen.value = false

        viewModelScope.launch {
            _isAnalyzingSheet.value = true
            _analysisError.value = null
            try {
                val activeProfile = uiState.value.userProfile
                val saved = repository.generateAndSaveLanguageCourse(
                    targetLanguageCode = targetLanguageCode,
                    cefrLevel = cefrLevel,
                    topic = topic,
                    existingSubjects = existingSubjects,
                    profile = activeProfile,
                    classRoomId = targetClassRoomId
                )
                preferences.setSelectedSubject(saved.subject)
                preferences.setSelectedDeckId(saved.deckId)
                _isShowingSubjectsOverview.value = false
                _isShowingStatistics.value = false
                _isShowingSearch.value = false
                _isShowingClassManagement.value = false
                if (targetClassRoomId == null) {
                    _mainNavTab.value = MainNavTab.LEARN
                }
                _stagedTargetClassRoomId.value = null
                _selectedBrickId.value = null
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle
                _topicQuizState.value = TopicQuizUiState.Closed

                syncDeckIdToCloud(saved.deckId)
                val deckInfo = uiState.value.allDecks.firstOrNull { it.deck.id == saved.deckId }?.deck
                viewModelScope.launch {
                    repository.prefetchMissingQuizzesForDeck(
                        deckId = saved.deckId,
                        deckTitle = deckInfo?.title ?: topic,
                        subject = deckInfo?.subject ?: saved.subject,
                        profile = activeProfile
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Language course generation timed out", e)
                _analysisError.value = str(R.string.error_analysis_timeout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Language course generation failed", e)
                _analysisError.value = e.localizedMessage
                    ?: str(R.string.error_analysis_failed)
            } finally {
                _isAnalyzingSheet.value = false
            }
        }
    }

    fun analyzeStagedUploads() {
        val items = _stagedUploads.value
        if (items.isEmpty() || _isAnalyzingSheet.value) return
        val existingSubjects = uiState.value.subjects.map { it.name }
        val subjectOverride = _stagedSubjectOverride.value
        val materialKind = _stagedMaterialKind.value
        val targetLanguage = _stagedTargetLanguage.value
        val targetLevel = _stagedTargetLevel.value
        val targetDeck = _stagedTargetDeckId.value?.let { targetId ->
            uiState.value.allDecks.firstOrNull { it.deck.id == targetId }
        }
        val targetClassRoomId = _stagedTargetClassRoomId.value
        _isUploadSheetOpen.value = false

        viewModelScope.launch {
            _isAnalyzingSheet.value = true
            _analysisError.value = null
            try {
                val savedDeckId: Long
                val savedSubject: String
                val savedTitle: String
                val activeProfile = uiState.value.userProfile
                if (targetDeck != null) {
                    repository.appendMaterialsToExistingDeck(
                        deckId = targetDeck.deck.id,
                        deckTitle = targetDeck.deck.title,
                        subject = targetDeck.deck.subject,
                        existingBricks = targetDeck.bricks,
                        uris = items.map { it.uri },
                        materialKind = materialKind,
                        profile = activeProfile
                    )
                    savedDeckId = targetDeck.deck.id
                    savedSubject = targetDeck.deck.subject
                    savedTitle = targetDeck.deck.title
                } else {
                    val saved = repository.analyzeAndSaveUris(
                        uris = items.map { it.uri },
                        existingSubjects = existingSubjects,
                        subjectOverride = subjectOverride,
                        materialKind = materialKind,
                        profile = activeProfile,
                        classRoomId = targetClassRoomId,
                        targetLanguageCode = targetLanguage,
                        targetLanguageLevel = targetLevel
                    )
                    savedDeckId = saved.deckId
                    savedSubject = saved.subject
                    savedTitle = saved.title
                }
                preferences.setSelectedSubject(savedSubject)
                preferences.setSelectedDeckId(savedDeckId)
                _isShowingSubjectsOverview.value = false
                _isShowingStatistics.value = false
                _isShowingSearch.value = false
                _isShowingClassManagement.value = false
                if (targetClassRoomId == null) {
                    _mainNavTab.value = MainNavTab.LEARN
                }
                _stagedUploads.value = emptyList()
                _stagedSubjectOverride.value = null
                _stagedTargetDeckId.value = null
                _stagedTargetClassRoomId.value = null
                _stagedTargetLanguage.value = null
                _stagedTargetLevel.value = "A0"
                _stagedMaterialKind.value = UploadMaterialKind.THEORY_SHEET
                _selectedBrickId.value = null
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle
                _topicQuizState.value = TopicQuizUiState.Closed

                syncDeckIdToCloud(savedDeckId)
                if (targetClassRoomId != null) {
                    _backupEvents.send(str(R.string.teacher_checklist_distributed))
                }

                // Pre-generate quiz questions in the background so they are ready when bricks are opened.
                // Use the values returned by the insert - reading them back from
                // uiState here would race the Room flow and see stale data.
                viewModelScope.launch {
                    repository.prefetchMissingQuizzesForDeck(
                        deckId = savedDeckId,
                        deckTitle = savedTitle,
                        subject = savedSubject,
                        profile = activeProfile
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Sheet analysis timed out", e)
                _analysisError.value = str(R.string.error_analysis_timeout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sheet analysis failed", e)
                _analysisError.value = e.localizedMessage
                    ?: str(R.string.error_analysis_failed)
            } finally {
                _isAnalyzingSheet.value = false
            }
        }
    }

    fun dismissAnalysisError() {
        _analysisError.value = null
    }

    fun selectSubject(subject: String?) {
        viewModelScope.launch {
            _isShowingStatistics.value = false
            _isShowingSearch.value = false
            _isShowingClassManagement.value = false
            if (subject == null) {
                preferences.setSelectedSubject(null)
                _isShowingSubjectsOverview.value = true
                _selectedBrickId.value = null
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle
                _topicQuizState.value = TopicQuizUiState.Closed
                return@launch
            }
            _isShowingSubjectsOverview.value = false
            preferences.setSelectedSubject(subject)
            val matchingDeck = uiState.value.allDecks.firstOrNull {
                it.deck.subject.equals(subject, ignoreCase = true)
            }
            preferences.setSelectedDeckId(matchingDeck?.deck?.id)
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
            _topicQuizState.value = TopicQuizUiState.Closed
        }
    }

    fun selectDeck(deckId: Long, subject: String? = null) {
        viewModelScope.launch {
            _isShowingStatistics.value = false
            _isShowingSearch.value = false
            _isShowingClassManagement.value = false
            _isShowingSubjectsOverview.value = false
            if (!subject.isNullOrBlank()) {
                preferences.setSelectedSubject(subject)
            }
            preferences.setSelectedDeckId(deckId)
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
            _topicQuizState.value = TopicQuizUiState.Closed
        }
    }

    fun closeSubjectsOverview() {
        _isShowingSubjectsOverview.value = false
    }

    fun openStatistics() {
        _selectedBrickId.value = null
        _topicQuizState.value = TopicQuizUiState.Closed
        _isShowingSearch.value = false
        _isShowingClassManagement.value = false
        _isShowingStatistics.value = true
    }

    fun closeStatistics() {
        _isShowingStatistics.value = false
    }

    fun openSearch() {
        _selectedBrickId.value = null
        _topicQuizState.value = TopicQuizUiState.Closed
        _isShowingStatistics.value = false
        _isShowingSubjectsOverview.value = false
        _isShowingClassManagement.value = false
        _isShowingSearch.value = true
    }

    fun closeSearch() {
        _isShowingSearch.value = false
    }

    fun openRoleSheet() {
        _selectedBrickId.value = null
        _topicQuizState.value = TopicQuizUiState.Closed
        _isShowingStatistics.value = false
        _isShowingSearch.value = false
        _mainNavTab.value = MainNavTab.PROFILE
    }

    fun closeRoleSheet() {
        _isRoleSheetOpen.value = false
    }

    fun updateProfileName(name: String) {
        viewModelScope.launch {
            val current = preferences.userProfile.firstOrNull()
            if (current?.isProfileNameFromKeycloak == true) return@launch
            preferences.setProfileName(name)
            syncProfileToCloud()
        }
    }

    fun updateGradeLevel(@Suppress("UNUSED_PARAMETER") gradeLevel: String) {
        // Klasse / Lernstufe wird ausschließlich über Keycloak bezogen und ist nicht manuell änderbar.
    }

    fun setLearningFocus(focus: LearningFocusMode) {
        viewModelScope.launch {
            preferences.setLearningFocus(focus)
            syncProfileToCloud()
        }
    }

    fun updateAppLanguage(lang: String) {
        viewModelScope.launch {
            val normalized = LocaleHelper.normalizeLanguage(lang)
            currentLanguage = normalized
            repository.currentAppLanguage = normalized
            failedTranslations.clear()
            preferences.setAppLanguage(normalized)
            syncProfileToCloud()
            val openBrickId = _selectedBrickId.value
            if (openBrickId != null) {
                val deckWithBricks = uiState.value.allDecks.firstOrNull { deck ->
                    deck.bricks.any { it.id == openBrickId }
                }
                val brick = deckWithBricks?.bricks?.firstOrNull { it.id == openBrickId }
                if (brick != null) {
                    val updatedProfile = uiState.value.userProfile.copy(appLanguage = normalized)
                    val cachedHelp = brick.cachedHelpJson?.let { raw ->
                        runCatching { BrickHelpContent.fromJsonString(raw) }.getOrNull()
                    }?.takeIf { it.lang.equals(normalized, ignoreCase = true) }
                    _helpState.value = if (cachedHelp != null) {
                        HelpUiState.Ready(cachedHelp)
                    } else {
                        HelpUiState.Idle
                    }
                    loadBrickQuiz(brick, forceRefresh = false, profileOverride = updatedProfile)
                }
            } else {
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle
            }
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoCheckUpdates(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setNotificationsEnabled(enabled)
        }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch {
            preferences.setDailyGoalMinutes(minutes)
        }
    }

    fun setQuotaAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setQuotaAlertEnabled(enabled)
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferences.setReminderTime(hour, minute)
        }
    }

    /** Any UI interaction keeps the automatic study time tracker alive. */
    fun noteStudyInteraction() {
        studyTimer.noteInteraction()
    }

    private fun maybeTriggerLevelUp(decks: List<DeckWithBricks>) {
        if (!levelUpDismissalsLoaded) return
        if (_levelUpState.value != null) return
        val candidate = findLevelUpCandidate(decks, dismissedLevelUpDecks) ?: return
        startLevelUpGeneration(candidate.first, candidate.second)
    }

    /**
     * Generates the course for [nextLevel] in the background. The completed
     * level deck is never modified - it stays fully intact next to the new one.
     */
    private fun startLevelUpGeneration(completedDeck: StudyDeckEntity, nextLevel: String) {
        val fromLevel = completedDeck.languageLevel.trim().uppercase()
        val targetLanguage = completedDeck.targetLanguage.trim().lowercase()

        // Guard against a manually created course racing the automatic one.
        val nextLevelExists = uiState.value.allDecks.any { other ->
            other.deck.deckKind == "LANGUAGE" &&
                other.deck.targetLanguage.equals(targetLanguage, ignoreCase = true) &&
                other.deck.languageLevel.trim().equals(nextLevel, ignoreCase = true)
        }
        if (nextLevelExists) return

        _levelUpState.value = LevelUpUiState(
            phase = LevelUpUiState.Phase.GENERATING,
            completedDeckId = completedDeck.id,
            fromLevel = fromLevel,
            toLevel = nextLevel,
            targetLanguage = targetLanguage
        )

        viewModelScope.launch {
            try {
                val activeProfile = uiState.value.userProfile
                val saved = repository.generateAndSaveLanguageCourse(
                    targetLanguageCode = targetLanguage,
                    cefrLevel = nextLevel,
                    topic = "",
                    existingSubjects = uiState.value.subjects.map { it.name },
                    profile = activeProfile,
                    classRoomId = null
                )
                syncDeckIdToCloud(saved.deckId)
                _levelUpState.value = LevelUpUiState(
                    phase = LevelUpUiState.Phase.READY,
                    completedDeckId = completedDeck.id,
                    fromLevel = fromLevel,
                    toLevel = nextLevel,
                    targetLanguage = targetLanguage,
                    newDeckId = saved.deckId,
                    newSubject = saved.subject
                )
                viewModelScope.launch {
                    runCatching {
                        repository.prefetchMissingQuizzesForDeck(
                            deckId = saved.deckId,
                            deckTitle = "",
                            subject = "",
                            profile = activeProfile
                        )
                    }.onFailure {
                        Log.w(TAG, "Level-up quiz prefetch failed: ${it.message}")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Level-up course generation timed out", e)
                _levelUpState.value = LevelUpUiState(
                    phase = LevelUpUiState.Phase.FAILED,
                    completedDeckId = completedDeck.id,
                    fromLevel = fromLevel,
                    toLevel = nextLevel,
                    targetLanguage = targetLanguage
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Level-up course generation failed", e)
                _levelUpState.value = LevelUpUiState(
                    phase = LevelUpUiState.Phase.FAILED,
                    completedDeckId = completedDeck.id,
                    fromLevel = fromLevel,
                    toLevel = nextLevel,
                    targetLanguage = targetLanguage
                )
            }
        }
    }

    fun retryLevelUp() {
        val current = _levelUpState.value ?: return
        if (current.phase != LevelUpUiState.Phase.FAILED) return
        val completedDeck = uiState.value.allDecks
            .firstOrNull { it.deck.id == current.completedDeckId }?.deck
        _levelUpState.value = null
        if (completedDeck != null) {
            startLevelUpGeneration(completedDeck, current.toLevel)
        } else {
            maybeTriggerLevelUp(uiState.value.allDecks)
        }
    }

    fun dismissLevelUp() {
        val current = _levelUpState.value ?: return
        dismissedLevelUpDecks.add(current.completedDeckId)
        _levelUpState.value = null
        viewModelScope.launch {
            runCatching { preferences.dismissLevelUp(current.completedDeckId) }
        }
        maybeTriggerLevelUp(uiState.value.allDecks)
    }

    fun openLevelUpDeck() {
        val current = _levelUpState.value ?: return
        if (current.phase != LevelUpUiState.Phase.READY) return
        val deckId = current.newDeckId ?: return
        viewModelScope.launch {
            preferences.setSelectedSubject(current.newSubject)
            preferences.setSelectedDeckId(deckId)
            _isShowingSubjectsOverview.value = false
            _isShowingStatistics.value = false
            _isShowingSearch.value = false
            _isShowingClassManagement.value = false
            _mainNavTab.value = MainNavTab.LEARN
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
            _topicQuizState.value = TopicQuizUiState.Closed
            _levelUpState.value = null
            maybeTriggerLevelUp(uiState.value.allDecks)
        }
    }

    fun setGitHubRepo(repo: String) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.ADMIN) {
                _backupEvents.send(str(R.string.error_only_admin_repo))
                return@launch
            }
            val trimmed = repo.trim()
            if (trimmed.isBlank()) {
                preferences.setGitHubRepo("")
                return@launch
            }
            val normalized = GitHubUpdateChecker.normalizeRepoSlug(trimmed)
            if (normalized.isBlank()) {
                _backupEvents.send(str(R.string.error_invalid_github_repo))
                return@launch
            }
            preferences.setGitHubRepo(normalized)
        }
    }

    fun checkForUpdates(isManual: Boolean = true, repoOverride: String? = null) {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            try {
                val allowedOverride = if (uiState.value.userProfile.role == UserRole.ADMIN) {
                    repoOverride
                } else {
                    null
                }
                val configuredRepo = allowedOverride
                    ?: preferences.updateSettings.firstOrNull()?.githubRepo
                    ?: uiState.value.updateSettings.githubRepo
                val result = GitHubUpdateChecker.checkLatestRelease(
                    repoSlug = configuredRepo,
                    context = getApplication(),
                    appLanguage = currentLanguage
                )
                _updateCheckResult.value = result
                if (result is UpdateCheckResult.UpdateAvailable) {
                    _availableAppUpdate.value = result.info
                } else if (isManual && result is UpdateCheckResult.Error) {
                    _backupEvents.send(result.message)
                }
            } finally {
                _isCheckingUpdates.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        _availableAppUpdate.value = null
    }

    fun openClassManagement() {
        _isRoleSheetOpen.value = false
        _selectedBrickId.value = null
        _topicQuizState.value = TopicQuizUiState.Closed
        _isShowingStatistics.value = false
        _isShowingSearch.value = false
        _isShowingSubjectsOverview.value = false
        _mainNavTab.value = MainNavTab.CLASSES
    }

    fun closeClassManagement() {
        _isShowingClassManagement.value = false
    }

    fun createClassRoom(name: String, subject: String, notes: String) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) {
                _backupEvents.send(str(R.string.error_only_teacher_create_class))
                return@launch
            }
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val cloudId = if (uid.isNotBlank()) "class_${uid.take(8)}_${System.currentTimeMillis()}" else ""
            val classRoomId = repository.createClassRoom(
                name = name,
                subject = subject,
                notes = notes,
                cloudId = cloudId,
                teacherId = uid
            )
            val room = repository.getClassRoomById(classRoomId) ?: return@launch
            if (uid.isBlank() || cloudId.isBlank()) return@launch

            val teacherName = uiState.value.userProfile.profileName.ifBlank {
                Firebase.auth.currentUser?.displayName ?: str(R.string.role_teacher_fallback)
            }
            val result = firestoreRepository.createClassroom(
                classId = cloudId,
                name = room.name,
                subject = room.subject,
                teacherName = teacherName,
                joinCode = room.joinCode,
                notes = room.notes
            )
            if (result.isFailure) {
                val errDetail = result.exceptionOrNull()?.localizedMessage ?: str(R.string.error_unknown)
                _backupEvents.send(str(R.string.error_class_cloud_sync_failed, errDetail))
            }
        }
    }

    fun deleteClassRoom(classRoomId: Long) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) {
                _backupEvents.send(str(R.string.error_only_teacher_delete_class))
                return@launch
            }
            val room = repository.getClassRoomById(classRoomId)
            repository.deleteClassRoom(classRoomId)
            if (room != null) {
                val targetCloudId = room.cloudId.ifBlank { "class_${room.id}" }
                firestoreRepository.deleteClassroom(targetCloudId, room.joinCode)
            }
        }
    }

    fun assignDeckToClassRoom(deckId: Long, classRoomId: Long?) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) {
                _backupEvents.send(str(R.string.error_only_teacher_assign_deck))
                return@launch
            }
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val previousDeck = repository.getDeckWithBricksById(deckId)
            val prevRoomId = previousDeck?.deck?.classRoomId
            repository.assignDeckToClassRoom(deckId = deckId, classRoomId = classRoomId)

            val updatedDeck = repository.ensureDeckAndBrickCloudKeys(deckId, uid)
            if (prevRoomId != null && prevRoomId != classRoomId && previousDeck.deck.cloudId.isNotBlank()) {
                val prevRoom = repository.getClassRoomById(prevRoomId)
                if (prevRoom != null && prevRoom.cloudId.isNotBlank() && prevRoom.teacherId == uid) {
                    firestoreRepository.deleteSharedDeckFromClassroom(prevRoom.cloudId, previousDeck.deck.cloudId)
                }
            }
            if (classRoomId != null && updatedDeck != null) {
                val newRoom = repository.getClassRoomById(classRoomId)
                if (newRoom != null && newRoom.cloudId.isNotBlank() && newRoom.teacherId == uid) {
                    firestoreRepository.publishSharedDeckToClassroom(
                        classId = newRoom.cloudId,
                        deckCloudId = updatedDeck.deck.cloudId,
                        title = updatedDeck.deck.title,
                        subject = updatedDeck.deck.subject,
                        bricks = updatedDeck.bricks,
                        deckKind = updatedDeck.deck.deckKind,
                        targetLanguage = updatedDeck.deck.targetLanguage,
                        languageLevel = updatedDeck.deck.languageLevel
                    )
                }
            }
        }
    }

    fun reviewStudentBrick(
        classRoomId: Long,
        student: ClassStudentEntity,
        deck: DeckWithBricks,
        brick: LearningBrickEntity,
        approve: Boolean,
        feedback: String? = null
    ) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) {
                _backupEvents.send(str(R.string.error_only_teacher_review_brick))
                return@launch
            }
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val ensuredDeck = repository.ensureDeckAndBrickCloudKeys(deck.deck.id, uid) ?: deck
            val targetBrick = ensuredDeck.bricks.firstOrNull { it.id == brick.id } ?: brick
            val brickKey = sanitizeCloudKey(
                targetBrick.cloudKey.ifBlank { "b_${targetBrick.orderIndex}_${targetBrick.id}" }
            )
            val deckCloudId = sanitizeCloudKey(
                ensuredDeck.deck.cloudId.ifBlank { "deck_${ensuredDeck.deck.id}" }
            )

            val newStatus = if (approve) BrickStatus.MASTERED else BrickStatus.IN_PROGRESS
            val newReview = if (approve) TeacherBrickReview.CONFIRMED else TeacherBrickReview.REJECTED

            val classDecks = repository.getDecksWithBricksForClassRoom(classRoomId)
            val stateMap = decodeStudentBrickStates(student.brickStatesJson).toMutableMap()
            stateMap[brickKey] = com.example.data.StudentBrickState(
                brickKey = brickKey,
                deckCloudId = deckCloudId,
                status = newStatus,
                teacherReview = newReview,
                teacherFeedback = feedback?.trim()?.takeIf { it.isNotBlank() },
                updatedAt = System.currentTimeMillis()
            )
            val allClassBricks = classDecks.flatMap { it.bricks }
            val masteredCount = allClassBricks.count { b ->
                val bKey = sanitizeCloudKey(b.cloudKey.ifBlank { "b_${b.orderIndex}_${b.id}" })
                resolveStudentBrickState(stateMap, bKey, deckCloudId)?.status == BrickStatus.MASTERED
            }
            val overallPercent = if (allClassBricks.isEmpty()) {
                if (approve) 100 else 0
            } else {
                ((masteredCount * 100f) / allClassBricks.size).toInt().coerceIn(0, 100)
            }

            repository.applyLocalStudentBrickReview(
                studentId = student.id,
                brickKey = brickKey,
                deckCloudId = deckCloudId,
                status = newStatus,
                review = newReview,
                feedback = feedback,
                overallProgressPercent = overallPercent
            )

            var room = repository.getClassRoomById(classRoomId)
            if (room != null && room.cloudId.isBlank() && uid.isNotBlank() && !room.isJoinedAsStudent) {
                val teacherName = uiState.value.userProfile.profileName.ifBlank {
                    Firebase.auth.currentUser?.displayName ?: str(R.string.role_teacher_fallback)
                }
                val generatedCloudId = "class_${uid.take(8)}_${room.id}_${System.currentTimeMillis()}"
                val createRes = firestoreRepository.createClassroom(
                    classId = generatedCloudId,
                    name = room.name,
                    subject = room.subject,
                    teacherName = teacherName,
                    joinCode = room.joinCode,
                    notes = room.notes
                )
                if (createRes.isSuccess) {
                    repository.updateClassRoomCloudMetadata(
                        classRoomId = room.id,
                        cloudId = generatedCloudId,
                        teacherId = uid,
                        name = room.name,
                        subject = room.subject,
                        joinCode = room.joinCode,
                        notes = room.notes,
                        isJoinedAsStudent = false
                    )
                    room = repository.getClassRoomById(classRoomId)
                }
            }

            val keysChanged = deck.deck.cloudId != ensuredDeck.deck.cloudId ||
                ensuredDeck.bricks.any { eb ->
                    deck.bricks.firstOrNull { it.id == eb.id }?.cloudKey != eb.cloudKey
                }
            if (room != null && room.cloudId.isNotBlank() && room.teacherId == uid && keysChanged) {
                firestoreRepository.publishSharedDeckToClassroom(
                    classId = room.cloudId,
                    deckCloudId = deckCloudId,
                    title = ensuredDeck.deck.title,
                    subject = ensuredDeck.deck.subject,
                    bricks = ensuredDeck.bricks,
                    deckKind = ensuredDeck.deck.deckKind,
                    targetLanguage = ensuredDeck.deck.targetLanguage,
                    languageLevel = ensuredDeck.deck.languageLevel
                )
            }

            if (student.studentUid.isBlank()) {
                _backupEvents.send(str(R.string.teacher_review_local_only_unlinked))
            } else if (room != null && room.cloudId.isNotBlank()) {
                val syncResult = firestoreRepository.updateStudentBrickState(
                    classId = room.cloudId,
                    studentUid = student.studentUid,
                    studentName = student.name,
                    brickKey = brickKey,
                    deckCloudId = deckCloudId,
                    status = newStatus,
                    teacherReview = newReview,
                    teacherFeedback = feedback,
                    overallProgressPercent = overallPercent,
                    isTeacherReviewWrite = true
                )
                syncResult.fold(
                    onSuccess = {
                        _backupEvents.send(
                            str(
                                if (approve) R.string.teacher_review_saved_confirmed else R.string.teacher_review_saved_revoked,
                                student.name
                            )
                        )
                    },
                    onFailure = { err ->
                        _backupEvents.send(
                            str(
                                R.string.teacher_review_cloud_error,
                                err.localizedMessage ?: str(R.string.error_unknown)
                            )
                        )
                    }
                )
            }
        }
    }

    fun addStudentToClass(classRoomId: Long, name: String, note: String) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) return@launch
            repository.addStudentToClass(classRoomId = classRoomId, name = name, note = note)
        }
    }

    private fun isOutsideAppNote(note: String): Boolean {
        return note.contains("Außerhalb der App", ignoreCase = true) ||
            note.contains("outside the app", ignoreCase = true) ||
            note.contains("hors appli", ignoreCase = true) ||
            note.contains("fuera de la app", ignoreCase = true)
    }

    fun updateStudentProgress(studentId: Long, progressPercent: Int) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) return@launch
            val cleanProgress = progressPercent.coerceIn(0, 100)
            repository.updateStudentProgress(studentId = studentId, progressPercent = cleanProgress)
            val student = repository.getClassStudentById(studentId)
            val room = student?.let { repository.getClassRoomById(it.classRoomId) }
            if (student != null && student.studentUid.isNotBlank() && room != null) {
                val targetCloudId = room.cloudId.ifBlank { "class_${room.id}" }
                firestoreRepository.updateStudentProgress(
                    classId = targetCloudId,
                    studentUid = student.studentUid,
                    studentName = student.name,
                    progressPercent = cleanProgress,
                    completedOutsideApp = isOutsideAppNote(student.note) || cleanProgress == 100,
                    teacherNote = student.note
                )
            }
        }
    }

    fun updateStudentDetails(
        studentId: Long,
        progressPercent: Int,
        note: String,
        studentUid: String? = null,
        classRoomId: Long? = null
    ) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) return@launch
            val cleanProgress = progressPercent.coerceIn(0, 100)
            repository.updateStudentDetails(studentId = studentId, progressPercent = cleanProgress, note = note)
            val student = repository.getClassStudentById(studentId)
            val resolvedStudentUid = studentUid?.takeIf { it.isNotBlank() } ?: student?.studentUid.orEmpty()
            val resolvedRoomId = classRoomId ?: student?.classRoomId
            val room = resolvedRoomId?.let { repository.getClassRoomById(it) }
            if (resolvedStudentUid.isNotBlank() && room != null) {
                val targetCloudId = room.cloudId.ifBlank { "class_${room.id}" }
                firestoreRepository.updateStudentProgress(
                    classId = targetCloudId,
                    studentUid = resolvedStudentUid,
                    studentName = student?.name ?: str(R.string.role_student_fallback),
                    progressPercent = cleanProgress,
                    completedOutsideApp = isOutsideAppNote(note) || cleanProgress == 100,
                    teacherNote = note
                )
            }
        }
    }

    fun deleteStudentFromClass(studentId: Long) {
        viewModelScope.launch {
            if (uiState.value.userProfile.role != UserRole.TEACHER) return@launch
            val student = repository.getClassStudentById(studentId)
            val room = student?.let { repository.getClassRoomById(it.classRoomId) }
            repository.deleteStudentFromClass(studentId)
            if (student != null && student.studentUid.isNotBlank() && room != null) {
                val targetCloudId = room.cloudId.ifBlank { "class_${room.id}" }
                firestoreRepository.removeStudentFromClassroom(targetCloudId, student.studentUid)
            }
        }
    }

    fun joinClassByCode(joinCode: String, studentName: String) {
        viewModelScope.launch {
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val effectiveName = studentName.trim().ifBlank {
                uiState.value.userProfile.profileName.ifBlank {
                    Firebase.auth.currentUser?.displayName ?: str(R.string.role_student_fallback)
                }
            }
            val cloudClass = firestoreRepository.joinClassroomByCode(joinCode, effectiveName).getOrNull()
            val resolvedClassName = if (cloudClass != null) {
                repository.upsertCloudJoinedClassRoom(
                    cloudId = cloudClass.classId,
                    teacherId = cloudClass.teacherId,
                    name = cloudClass.name,
                    subject = cloudClass.subject,
                    joinCode = cloudClass.joinCode,
                    notes = cloudClass.notes,
                    studentName = effectiveName,
                    studentUid = uid
                )
            } else {
                repository.joinClassByCode(joinCode, effectiveName, uid)
            }

            if (resolvedClassName != null) {
                _backupEvents.send(str(R.string.teacher_join_class_success, resolvedClassName))
                _isRoleSheetOpen.value = false
            } else {
                _backupEvents.send(str(R.string.teacher_join_class_not_found))
            }
        }
    }

    fun addManualBrickToActiveDeck(
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?
    ) {
        val deckId = uiState.value.activeDeck?.deck?.id ?: return
        viewModelScope.launch {
            repository.addManualBrickToDeck(
                deckId = deckId,
                title = title,
                learningGoal = learningGoal,
                difficulty = difficulty,
                brickType = brickType,
                taskContext = taskContext
            )
            syncDeckIdToCloud(deckId)
        }
    }

    fun updateBrickDetails(
        brickId: Long,
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?
    ) {
        viewModelScope.launch {
            repository.updateBrickDetails(
                brickId = brickId,
                title = title,
                learningGoal = learningGoal,
                difficulty = difficulty,
                brickType = brickType,
                taskContext = taskContext
            )
            val deckId = uiState.value.allDecks
                .firstOrNull { deck -> deck.bricks.any { it.id == brickId } }
                ?.deck
                ?.id
            if (deckId != null) {
                syncDeckIdToCloud(deckId)
            }
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _backupEvents.send(message)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchFilter.update { it.copy(query = query) }
    }

    fun setSearchSubjectFilter(subject: String?) {
        _searchFilter.update { current ->
            val cleanDeckId = if (subject == null) {
                current.deckId
            } else {
                val deckSubject = uiState.value.allDecks
                    .firstOrNull { it.deck.id == current.deckId }
                    ?.deck
                    ?.subject
                if (deckSubject != null && deckSubject.equals(subject, ignoreCase = true)) {
                    current.deckId
                } else {
                    null
                }
            }
            current.copy(subject = subject, deckId = cleanDeckId)
        }
    }

    fun setSearchDeckFilter(deckId: Long?) {
        _searchFilter.update { it.copy(deckId = deckId) }
    }

    fun setSearchStatusFilter(status: BrickStatus?) {
        _searchFilter.update { it.copy(status = status) }
    }

    fun setSearchTypeFilter(brickType: BrickType?) {
        _searchFilter.update { it.copy(brickType = brickType) }
    }

    fun resetSearchFilters() {
        _searchFilter.value = BrickFilterState()
    }

    fun updateActiveDeckMetadata(subject: String, title: String) {
        val deckId = uiState.value.activeDeck?.deck?.id ?: return
        viewModelScope.launch {
            val cleanSubject = subject.trim().ifBlank { str(R.string.default_subject_general) }
            repository.updateDeckMetadata(deckId = deckId, subject = cleanSubject, title = title)
            if (uiState.value.selectedSubject != null) {
                preferences.setSelectedSubject(cleanSubject)
            }
            syncDeckIdToCloud(deckId)
        }
    }

    fun deleteActiveDeck() {
        val deckSnapshot = uiState.value.activeDeck?.deck ?: return
        val deckId = deckSnapshot.id
        viewModelScope.launch {
            val uid = currentUserId.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
            val assignedClassRoomId = deckSnapshot.classRoomId
            val assignedRoom = assignedClassRoomId?.let { repository.getClassRoomById(it) }
            repository.deleteDeck(deckId)
            preferences.setSelectedDeckId(null)
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
            _topicQuizState.value = TopicQuizUiState.Closed
            if (uid.isNotBlank()) {
                firestoreRepository.deleteUserDeckFromCloud(deckId)
                if (assignedRoom != null &&
                    assignedRoom.cloudId.isNotBlank() &&
                    assignedRoom.teacherId == uid &&
                    deckSnapshot.cloudId.isNotBlank()
                ) {
                    firestoreRepository.deleteSharedDeckFromClassroom(
                        classId = assignedRoom.cloudId,
                        deckCloudId = deckSnapshot.cloudId
                    )
                }
            }
        }
    }

    fun setLayoutMode(mode: BrickLayoutMode) {
        viewModelScope.launch {
            preferences.setLayoutMode(mode)
        }
    }

    fun openBrick(brick: LearningBrickEntity) {
        _selectedBrickId.value = brick.id
        val targetLang = uiState.value.userProfile.appLanguage.lowercase().ifBlank { "de" }
        val cachedHelp = brick.cachedHelpJson?.let { raw ->
            runCatching { BrickHelpContent.fromJsonString(raw) }.getOrNull()
        }?.takeIf { it.lang.equals(targetLang, ignoreCase = true) }
        _helpState.value = if (cachedHelp != null) {
            HelpUiState.Ready(cachedHelp)
        } else {
            HelpUiState.Idle
        }

        val cachedQuiz = brick.cachedQuizJson?.let { raw ->
            runCatching { BrickQuizSet.fromJsonString(raw) }.getOrNull()
        }?.takeIf { QuizValidator.isUsableSet(it, targetLang) }
            ?: brick.cachedHelpJson?.let { raw ->
                BrickQuizSet.fromLegacyHelpJsonOrNull(raw)
            }?.takeIf { QuizValidator.isUsableSet(it, targetLang, requireCurrentVersion = false) }

        if (cachedQuiz != null) {
            _quizState.value = QuizUiState.Ready(cachedQuiz)
        } else {
            loadBrickQuiz(brick)
        }
    }

    fun closeBrick() {
        _selectedBrickId.value = null
        _helpState.value = HelpUiState.Idle
        _quizState.value = QuizUiState.Idle
    }

    fun cycleBrickStatus(brick: LearningBrickEntity) {
        val isTeacher = uiState.value.userProfile.role == UserRole.TEACHER
        val nextStatus = if (isTeacher) {
            brick.status.next()
        } else {
            brick.status.nextStudentSafe()
        }
        setBrickStatus(brick.id, nextStatus)
    }

    fun setBrickStatus(
        brickId: Long,
        status: BrickStatus,
        verifiedByQuiz: Boolean = false
    ) {
        val isTeacher = uiState.value.userProfile.role == UserRole.TEACHER
        if (status == BrickStatus.MASTERED && !isTeacher && !verifiedByQuiz) {
            notifyMessage(str(R.string.student_mastery_requires_quiz))
            return
        }
        viewModelScope.launch {
            val existingBrick = uiState.value.allDecks
                .asSequence()
                .flatMap { it.bricks.asSequence() }
                .firstOrNull { it.id == brickId }
            val preservedReview = if (isTeacher) TeacherBrickReview.NONE else (existingBrick?.teacherReview ?: TeacherBrickReview.NONE)
            val preservedFeedback = if (isTeacher) null else existingBrick?.teacherFeedback
            repository.updateBrickStatusAndReview(
                brickId = brickId,
                status = status,
                teacherReview = preservedReview,
                teacherFeedback = preservedFeedback
            )
            val deckId = uiState.value.allDecks
                .firstOrNull { deck -> deck.bricks.any { it.id == brickId } }
                ?.deck
                ?.id
            if (deckId != null) {
                syncDeckIdToCloud(deckId)
                syncStudentBrickChangesToClassroom(deckId, setOf(brickId))
            }
        }
    }

    fun generateBrickHelp(brick: LearningBrickEntity, forceRefresh: Boolean = false) {
        val deck = uiState.value.allDecks.firstOrNull { it.deck.id == brick.deckId }?.deck
            ?: uiState.value.activeDeck?.deck
            ?: return
        viewModelScope.launch {
            _helpState.value = HelpUiState.Loading
            try {
                val help = repository.getOrGenerateBrickHelp(
                    deck = deck,
                    brick = brick,
                    forceRefresh = forceRefresh,
                    profile = uiState.value.userProfile
                )
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Ready(help)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brick help generation timed out", e)
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Error(str(R.string.error_help_timeout))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brick help generation failed", e)
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Error(
                        e.localizedMessage ?: str(R.string.error_help_failed)
                    )
                }
            }
        }
    }

    fun loadBrickQuiz(
        brick: LearningBrickEntity,
        forceRefresh: Boolean = false,
        profileOverride: UserProfileConfig? = null
    ) {
        val deck = uiState.value.allDecks.firstOrNull { it.deck.id == brick.deckId }?.deck
            ?: uiState.value.activeDeck?.deck
            ?: return
        val activeProfile = profileOverride ?: uiState.value.userProfile
        viewModelScope.launch {
            _quizState.value = QuizUiState.Loading
            try {
                val quiz = repository.getOrGenerateBrickQuiz(
                    deck = deck,
                    brick = brick,
                    forceRefresh = forceRefresh,
                    profile = activeProfile
                )
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Ready(quiz)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brick quiz generation timed out", e)
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Error(str(R.string.error_quiz_timeout))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brick quiz generation failed", e)
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Error(
                        e.localizedMessage ?: str(R.string.error_quiz_failed)
                    )
                }
            }
        }
    }

    /** Bumped whenever a topic quiz starts or is closed; stale results are dropped. */
    private var topicQuizRequestSeq = 0L

    fun startTopicQuiz() {
        val activeDeck = uiState.value.activeDeck ?: return
        if (activeDeck.bricks.isEmpty()) return
        val requestedDeckId = activeDeck.deck.id
        val activeProfile = uiState.value.userProfile
        val targetLang = activeProfile.appLanguage.lowercase().ifBlank { "de" }
        val localizedGeneral = str(R.string.default_subject_general)
        val request = ++topicQuizRequestSeq

        viewModelScope.launch {
            _topicQuizState.value = TopicQuizUiState.Loading
            val result = try {
                withTimeout(TOPIC_QUIZ_TIMEOUT_MS) {
                    buildTopicQuizRound(
                        deck = activeDeck,
                        requestedDeckId = requestedDeckId,
                        profile = activeProfile,
                        targetLang = targetLang,
                        localizedGeneral = localizedGeneral
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Topic quiz generation timed out", e)
                TopicQuizUiState.Error(str(R.string.error_topic_quiz_timeout))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Topic quiz generation failed", e)
                TopicQuizUiState.Error(
                    e.localizedMessage ?: str(R.string.error_topic_quiz_failed)
                )
            }
            // Drop results that were cancelled meanwhile (quiz closed, new round
            // started) and settle into Closed when the deck is no longer active -
            // the sheet must never be left hanging in Loading.
            if (request != topicQuizRequestSeq) return@launch
            _topicQuizState.value = if (uiState.value.activeDeck?.deck?.id == requestedDeckId) {
                result
            } else {
                TopicQuizUiState.Closed
            }
        }
    }

    private suspend fun buildTopicQuizRound(
        deck: DeckWithBricks,
        requestedDeckId: Long,
        profile: UserProfileConfig,
        targetLang: String,
        localizedGeneral: String
    ): TopicQuizUiState {
        repository.prefetchMissingQuizzesForDeck(
            deckId = requestedDeckId,
            deckTitle = deck.deck.title,
            subject = deck.deck.subject,
            profile = profile
        )
        val latestDeckRaw = repository.getDeckWithBricksById(requestedDeckId)
        var latestBricks = if (latestDeckRaw != null) {
            DeckTranslationCache.projectForLanguage(latestDeckRaw, targetLang, localizedGeneral).bricks
        } else {
            deck.bricks
        }

        fun extractQuiz(brick: LearningBrickEntity): BrickQuizSet? {
            return brick.cachedQuizJson?.let { raw ->
                runCatching { BrickQuizSet.fromJsonString(raw) }.getOrNull()
            }?.takeIf { QuizValidator.isUsableSet(it, targetLang) }
        }

        var pairs = latestBricks.mapNotNull { brick ->
            extractQuiz(brick)?.takeIf { it.questions.isNotEmpty() }?.let { brick to it }
        }

        if (pairs.isEmpty()) {
            val prioritizedBricks = (
                latestBricks.filter { it.status != BrickStatus.MASTERED }.shuffled() +
                    latestBricks.filter { it.status == BrickStatus.MASTERED }.shuffled()
                ).take(3)
            prioritizedBricks.forEach { brick ->
                repository.getOrGenerateBrickQuiz(
                    deck = deck.deck,
                    brick = brick,
                    forceRefresh = false,
                    profile = profile
                )
            }
            val refreshedDeckRaw = repository.getDeckWithBricksById(requestedDeckId)
            latestBricks = if (refreshedDeckRaw != null) {
                DeckTranslationCache.projectForLanguage(refreshedDeckRaw, targetLang, localizedGeneral).bricks
            } else {
                repository.getBricksForDeckSnapshot(requestedDeckId)
            }
            pairs = latestBricks.mapNotNull { brick ->
                extractQuiz(brick)?.takeIf { it.questions.isNotEmpty() }?.let { brick to it }
            }
        }

        if (pairs.isEmpty()) {
            return TopicQuizUiState.Error(str(R.string.error_topic_quiz_failed))
        }

        val unmasteredPairs = pairs.filter { it.first.status != BrickStatus.MASTERED }.shuffled()
        val masteredPairs = pairs.filter { it.first.status == BrickStatus.MASTERED }.shuffled()
        val orderedPairs = (unmasteredPairs + masteredPairs).map { (brick, quizSet) ->
            brick to quizSet.questions.shuffled().toMutableList()
        }

        val roundItems = mutableListOf<TopicQuizItem>()
        val targetCount = 8
        while (roundItems.size < targetCount) {
            var addedInPass = false
            for ((brick, remainingQuestions) in orderedPairs) {
                if (roundItems.size >= targetCount) break
                val nextQuestion = remainingQuestions.removeFirstOrNull() ?: continue
                roundItems.add(
                    TopicQuizItem(
                        brickId = brick.id,
                        brickTitle = brick.title,
                        brickType = brick.brickType,
                        alreadyMastered = brick.status == BrickStatus.MASTERED,
                        question = nextQuestion
                    )
                )
                addedInPass = true
            }
            if (!addedInPass) break
        }

        return if (roundItems.isEmpty()) {
            TopicQuizUiState.Error(str(R.string.error_no_quiz_found))
        } else {
            TopicQuizUiState.Ready(roundItems)
        }
    }

    fun closeTopicQuiz() {
        // Invalidate any in-flight round so a late result cannot reopen the sheet.
        topicQuizRequestSeq++
        _topicQuizState.value = TopicQuizUiState.Closed
    }

    /**
     * Mastery earned in the topic quiz. Delegates to [setBrickStatus] so the
     * `student_mastery_requires_quiz` rule stays the single entry point for
     * MASTERED - the quiz result is what marks this as `verifiedByQuiz`.
     */
    fun markBricksMastered(brickIds: Set<Long>) {
        brickIds.forEach { brickId ->
            setBrickStatus(brickId, BrickStatus.MASTERED, verifiedByQuiz = true)
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val deckCount = repository.exportBackupToUri(uri)
                val msg = if (deckCount == 1) {
                    str(R.string.backup_export_success_one)
                } else {
                    str(R.string.backup_export_success_many, deckCount)
                }
                _backupEvents.send(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup export failed", e)
                val detail = e.localizedMessage ?: str(R.string.error_unknown)
                _backupEvents.send(str(R.string.backup_export_failed, detail))
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val importedCount = repository.importBackupFromUri(uri)
                val msg = when (importedCount) {
                    0 -> str(R.string.backup_import_none_new)
                    1 -> str(R.string.backup_import_success_one)
                    else -> str(R.string.backup_import_success_many, importedCount)
                }
                _backupEvents.send(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup import failed", e)
                val detail = e.localizedMessage ?: str(R.string.error_unknown)
                _backupEvents.send(str(R.string.backup_import_failed, detail))
            }
        }
    }

    override fun onCleared() {
        // The callbacks are registered on the process-wide Application and would
        // otherwise keep this ViewModel (and its database/repository/timer)
        // alive forever - and restart study tracking after shutdown().
        runCatching {
            getApplication<Application>().unregisterActivityLifecycleCallbacks(activityLifecycleCallbacks)
        }
        studyTimer.shutdown()
        super.onCleared()
    }
}
