package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BrickHelpContent
import com.example.ai.BrickQuizSet
import com.example.ai.LernsteinAiService
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.data.StagedUploadItem
import com.example.data.StudyDatabase
import com.example.data.StudyRepository
import com.example.data.UploadMaterialKind
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "LernsteinViewModel"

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

data class SubjectSummary(
    val name: String,
    val topicCount: Int,
    val masteredBricks: Int,
    val totalBricks: Int
)

data class LernsteinUiState(
    val allDecks: List<DeckWithBricks> = emptyList(),
    val subjects: List<SubjectSummary> = emptyList(),
    val selectedSubject: String? = null,
    val visibleDecks: List<DeckWithBricks> = emptyList(),
    val activeDeck: DeckWithBricks? = null,
    val isShowingAllSubjectsOverview: Boolean = false,
    val layoutMode: BrickLayoutMode = BrickLayoutMode.WALL,
    val stagedUploads: List<StagedUploadItem> = emptyList(),
    val stagedSubjectOverride: String? = null,
    val stagedMaterialKind: UploadMaterialKind = UploadMaterialKind.THEORY_SHEET,
    val stagedTargetDeckId: Long? = null,
    val isUploadSheetOpen: Boolean = false,
    val isAnalyzingSheet: Boolean = false,
    val analysisError: String? = null,
    val selectedBrickId: Long? = null,
    val helpState: HelpUiState = HelpUiState.Idle,
    val quizState: QuizUiState = QuizUiState.Idle
) {
    val selectedBrick: LearningBrickEntity?
        get() = activeDeck?.bricks?.firstOrNull { it.id == selectedBrickId }
}

class LernsteinViewModel(application: Application) : AndroidViewModel(application) {

    private val database = StudyDatabase.getInstance(application)
    private val aiService = LernsteinAiService()
    private val repository = StudyRepository(
        context = application,
        studyDao = database.studyDao(),
        aiService = aiService
    )
    private val preferences = UserPreferencesRepository(application)

    private val _isAnalyzingSheet = MutableStateFlow(false)
    private val _analysisError = MutableStateFlow<String?>(null)
    private val _selectedBrickId = MutableStateFlow<Long?>(null)
    private val _helpState = MutableStateFlow<HelpUiState>(HelpUiState.Idle)
    private val _quizState = MutableStateFlow<QuizUiState>(QuizUiState.Idle)
    private val _stagedUploads = MutableStateFlow<List<StagedUploadItem>>(emptyList())
    private val _stagedSubjectOverride = MutableStateFlow<String?>(null)
    private val _stagedMaterialKind = MutableStateFlow(UploadMaterialKind.THEORY_SHEET)
    private val _stagedTargetDeckId = MutableStateFlow<Long?>(null)
    private val _isUploadSheetOpen = MutableStateFlow(false)
    private val _isShowingSubjectsOverview = MutableStateFlow(false)
    private val _backupEvents = Channel<String>(Channel.BUFFERED)
    val backupEvents = _backupEvents.receiveAsFlow()

    private data class TransientState(
        val isAnalyzing: Boolean,
        val analysisError: String?,
        val selectedBrickId: Long?,
        val helpState: HelpUiState,
        val quizState: QuizUiState,
        val isShowingSubjectsOverview: Boolean
    )

    private data class StagingState(
        val items: List<StagedUploadItem>,
        val subjectOverride: String?,
        val materialKind: UploadMaterialKind,
        val targetDeckId: Long?,
        val isOpen: Boolean
    )

    private val transientFlow = combine(
        _isAnalyzingSheet,
        _analysisError,
        _selectedBrickId,
        _helpState,
        _quizState,
        _isShowingSubjectsOverview
    ) { values ->
        TransientState(
            isAnalyzing = values[0] as Boolean,
            analysisError = values[1] as String?,
            selectedBrickId = values[2] as Long?,
            helpState = values[3] as HelpUiState,
            quizState = values[4] as QuizUiState,
            isShowingSubjectsOverview = values[5] as Boolean
        )
    }

    private val stagingFlow = combine(
        _stagedUploads,
        _stagedSubjectOverride,
        _stagedMaterialKind,
        _stagedTargetDeckId,
        _isUploadSheetOpen
    ) { items, subjectOverride, materialKind, targetDeckId, isOpen ->
        StagingState(items, subjectOverride, materialKind, targetDeckId, isOpen)
    }

    val uiState: StateFlow<LernsteinUiState> = combine(
        repository.decksWithBricks,
        preferences.selectedDeckId,
        preferences.selectedSubject,
        preferences.layoutMode,
        transientFlow,
        stagingFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val decks = values[0] as List<DeckWithBricks>
        val preferredDeckId = values[1] as Long?
        val preferredSubject = values[2] as String?
        val layoutMode = values[3] as BrickLayoutMode
        val transient = values[4] as TransientState
        val staging = values[5] as StagingState

        val subjects = decks
            .groupBy { it.deck.subject.trim().ifBlank { "Allgemein" } }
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
            ?: visibleDecks.firstOrNull()
            ?: decks.firstOrNull()

        LernsteinUiState(
            allDecks = decks,
            subjects = subjects,
            selectedSubject = validSelectedSubject,
            visibleDecks = visibleDecks,
            activeDeck = activeDeck,
            isShowingAllSubjectsOverview = transient.isShowingSubjectsOverview && decks.isNotEmpty(),
            layoutMode = layoutMode,
            stagedUploads = staging.items,
            stagedSubjectOverride = staging.subjectOverride,
            stagedMaterialKind = staging.materialKind,
            stagedTargetDeckId = staging.targetDeckId,
            isUploadSheetOpen = staging.isOpen,
            isAnalyzingSheet = transient.isAnalyzing,
            analysisError = transient.analysisError,
            selectedBrickId = transient.selectedBrickId,
            helpState = transient.helpState,
            quizState = transient.quizState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LernsteinUiState()
    )

    fun openUploadSheet(
        targetDeckId: Long? = null,
        initialKind: UploadMaterialKind? = null
    ) {
        _stagedTargetDeckId.value = targetDeckId
        if (initialKind != null) {
            _stagedMaterialKind.value = initialKind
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

    fun analyzeStagedUploads() {
        val items = _stagedUploads.value
        if (items.isEmpty() || _isAnalyzingSheet.value) return
        val existingSubjects = uiState.value.subjects.map { it.name }
        val subjectOverride = _stagedSubjectOverride.value
        val materialKind = _stagedMaterialKind.value
        val targetDeck = _stagedTargetDeckId.value?.let { targetId ->
            uiState.value.allDecks.firstOrNull { it.deck.id == targetId }
        }
        _isUploadSheetOpen.value = false

        viewModelScope.launch {
            _isAnalyzingSheet.value = true
            _analysisError.value = null
            try {
                val savedDeckId: Long
                val savedSubject: String
                val savedTitle: String
                if (targetDeck != null) {
                    repository.appendMaterialsToExistingDeck(
                        deckId = targetDeck.deck.id,
                        deckTitle = targetDeck.deck.title,
                        subject = targetDeck.deck.subject,
                        existingBricks = targetDeck.bricks,
                        uris = items.map { it.uri },
                        materialKind = materialKind
                    )
                    savedDeckId = targetDeck.deck.id
                    savedSubject = targetDeck.deck.subject
                    savedTitle = targetDeck.deck.title
                } else {
                    val saved = repository.analyzeAndSaveUris(
                        uris = items.map { it.uri },
                        existingSubjects = existingSubjects,
                        subjectOverride = subjectOverride,
                        materialKind = materialKind
                    )
                    savedDeckId = saved.deckId
                    savedSubject = saved.subject
                    savedTitle = uiState.value.allDecks.firstOrNull { it.deck.id == savedDeckId }?.deck?.title
                        ?: savedSubject
                }
                preferences.setSelectedSubject(savedSubject)
                preferences.setSelectedDeckId(savedDeckId)
                _isShowingSubjectsOverview.value = false
                _stagedUploads.value = emptyList()
                _stagedSubjectOverride.value = null
                _stagedTargetDeckId.value = null
                _stagedMaterialKind.value = UploadMaterialKind.THEORY_SHEET
                _selectedBrickId.value = null
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle

                // Pre-generate quiz questions in the background so they are ready when bricks are opened
                viewModelScope.launch {
                    val deckInfo = uiState.value.allDecks.firstOrNull { it.deck.id == savedDeckId }?.deck
                    repository.prefetchMissingQuizzesForDeck(
                        deckId = savedDeckId,
                        deckTitle = deckInfo?.title ?: savedTitle,
                        subject = deckInfo?.subject ?: savedSubject
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Sheet analysis timed out", e)
                _analysisError.value = "Die Analyse hat zu lange gedauert. Bitte versuche es erneut."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sheet analysis failed", e)
                _analysisError.value = e.localizedMessage
                    ?: "Das Material konnte nicht analysiert werden."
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
            if (subject == null) {
                preferences.setSelectedSubject(null)
                _isShowingSubjectsOverview.value = true
                _selectedBrickId.value = null
                _helpState.value = HelpUiState.Idle
                _quizState.value = QuizUiState.Idle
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
        }
    }

    fun selectDeck(deckId: Long, subject: String? = null) {
        viewModelScope.launch {
            _isShowingSubjectsOverview.value = false
            if (!subject.isNullOrBlank()) {
                preferences.setSelectedSubject(subject)
            }
            preferences.setSelectedDeckId(deckId)
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
        }
    }

    fun closeSubjectsOverview() {
        _isShowingSubjectsOverview.value = false
    }

    fun updateActiveDeckMetadata(subject: String, title: String) {
        val deckId = uiState.value.activeDeck?.deck?.id ?: return
        viewModelScope.launch {
            val cleanSubject = subject.trim().ifBlank { "Allgemein" }
            repository.updateDeckMetadata(deckId = deckId, subject = cleanSubject, title = title)
            if (uiState.value.selectedSubject != null) {
                preferences.setSelectedSubject(cleanSubject)
            }
        }
    }

    fun deleteActiveDeck() {
        val deckId = uiState.value.activeDeck?.deck?.id ?: return
        viewModelScope.launch {
            repository.deleteDeck(deckId)
            preferences.setSelectedDeckId(null)
            _selectedBrickId.value = null
            _helpState.value = HelpUiState.Idle
            _quizState.value = QuizUiState.Idle
        }
    }

    fun setLayoutMode(mode: BrickLayoutMode) {
        viewModelScope.launch {
            preferences.setLayoutMode(mode)
        }
    }

    fun openBrick(brick: LearningBrickEntity) {
        _selectedBrickId.value = brick.id
        val cachedHelp = brick.cachedHelpJson?.let { raw ->
            runCatching { BrickHelpContent.fromJsonString(raw) }.getOrNull()
        }
        _helpState.value = if (cachedHelp != null) {
            HelpUiState.Ready(cachedHelp)
        } else {
            HelpUiState.Idle
        }

        val cachedQuiz = brick.cachedQuizJson?.let { raw ->
            runCatching { BrickQuizSet.fromJsonString(raw) }.getOrNull()
        } ?: brick.cachedHelpJson?.let { raw ->
            BrickQuizSet.fromLegacyHelpJsonOrNull(raw)
        }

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
        setBrickStatus(brick.id, brick.status.next())
    }

    fun setBrickStatus(brickId: Long, status: BrickStatus) {
        viewModelScope.launch {
            repository.updateBrickStatus(brickId = brickId, status = status)
        }
    }

    fun generateBrickHelp(brick: LearningBrickEntity, forceRefresh: Boolean = false) {
        val deck = uiState.value.activeDeck?.deck ?: return
        viewModelScope.launch {
            _helpState.value = HelpUiState.Loading
            try {
                val help = repository.getOrGenerateBrickHelp(
                    deck = deck,
                    brick = brick,
                    forceRefresh = forceRefresh
                )
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Ready(help)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brick help generation timed out", e)
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Error(
                        "Zeitüberschreitung bei der KI-Erklärung. Bitte erneut versuchen."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brick help generation failed", e)
                if (_selectedBrickId.value == brick.id) {
                    _helpState.value = HelpUiState.Error(
                        e.localizedMessage ?: "Die Lernhilfe konnte nicht erstellt werden."
                    )
                }
            }
        }
    }

    fun loadBrickQuiz(brick: LearningBrickEntity, forceRefresh: Boolean = false) {
        val deck = uiState.value.activeDeck?.deck ?: return
        viewModelScope.launch {
            _quizState.value = QuizUiState.Loading
            try {
                val quiz = repository.getOrGenerateBrickQuiz(
                    deck = deck,
                    brick = brick,
                    forceRefresh = forceRefresh
                )
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Ready(quiz)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Brick quiz generation timed out", e)
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Error(
                        "Zeitüberschreitung beim Laden der Quizfragen. Bitte erneut versuchen."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Brick quiz generation failed", e)
                if (_selectedBrickId.value == brick.id) {
                    _quizState.value = QuizUiState.Error(
                        e.localizedMessage ?: "Die Quizfragen konnten nicht geladen werden."
                    )
                }
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val deckCount = repository.exportBackupToUri(uri)
                val msg = if (deckCount == 1) {
                    "Backup gespeichert (1 Thema)"
                } else {
                    "Backup gespeichert ($deckCount Themen)"
                }
                _backupEvents.send(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup export failed", e)
                _backupEvents.send(e.localizedMessage ?: "Backup konnte nicht gespeichert werden.")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val importedCount = repository.importBackupFromUri(uri)
                val msg = when (importedCount) {
                    0 -> "Alle Themen aus dem Backup sind bereits vorhanden."
                    1 -> "Backup importiert (1 Thema wiederhergestellt)"
                    else -> "Backup importiert ($importedCount Themen wiederhergestellt)"
                }
                _backupEvents.send(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup import failed", e)
                _backupEvents.send(e.localizedMessage ?: "Backup konnte nicht importiert werden.")
            }
        }
    }
}
