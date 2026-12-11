package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BrickStudyAid
import com.example.ai.LernsteinAiService
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.data.StudyDatabase
import com.example.data.StudyRepository
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "LernsteinViewModel"

sealed interface StudyAidUiState {
    data object Idle : StudyAidUiState
    data object Loading : StudyAidUiState
    data class Ready(val aid: BrickStudyAid) : StudyAidUiState
    data class Error(val message: String) : StudyAidUiState
}

data class LernsteinUiState(
    val decks: List<DeckWithBricks> = emptyList(),
    val activeDeck: DeckWithBricks? = null,
    val layoutMode: BrickLayoutMode = BrickLayoutMode.WALL,
    val isAnalyzingSheet: Boolean = false,
    val analysisError: String? = null,
    val selectedBrickId: Long? = null,
    val studyAidState: StudyAidUiState = StudyAidUiState.Idle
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
    private val _studyAidState = MutableStateFlow<StudyAidUiState>(StudyAidUiState.Idle)

    private data class TransientState(
        val isAnalyzing: Boolean,
        val analysisError: String?,
        val selectedBrickId: Long?,
        val studyAidState: StudyAidUiState
    )

    private val transientFlow = combine(
        _isAnalyzingSheet,
        _analysisError,
        _selectedBrickId,
        _studyAidState
    ) { isAnalyzing, error, brickId, aidState ->
        TransientState(isAnalyzing, error, brickId, aidState)
    }

    val uiState: StateFlow<LernsteinUiState> = combine(
        repository.decksWithBricks,
        preferences.selectedDeckId,
        preferences.layoutMode,
        transientFlow
    ) { decks, preferredDeckId, layoutMode, transient ->
        val activeDeck = decks.firstOrNull { it.deck.id == preferredDeckId } ?: decks.firstOrNull()
        LernsteinUiState(
            decks = decks,
            activeDeck = activeDeck,
            layoutMode = layoutMode,
            isAnalyzingSheet = transient.isAnalyzing,
            analysisError = transient.analysisError,
            selectedBrickId = transient.selectedBrickId,
            studyAidState = transient.studyAidState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LernsteinUiState()
    )

    fun analyzeUploadedUri(uri: Uri) {
        if (_isAnalyzingSheet.value) return
        viewModelScope.launch {
            _isAnalyzingSheet.value = true
            _analysisError.value = null
            try {
                val newDeckId = repository.analyzeAndSaveUri(uri)
                preferences.setSelectedDeckId(newDeckId)
                _selectedBrickId.value = null
                _studyAidState.value = StudyAidUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Sheet analysis timed out", e)
                _analysisError.value = "Die Analyse hat zu lange gedauert. Bitte versuche es erneut."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sheet analysis failed", e)
                _analysisError.value = e.localizedMessage
                    ?: "Der Lernzettel konnte nicht analysiert werden."
            } finally {
                _isAnalyzingSheet.value = false
            }
        }
    }

    fun dismissAnalysisError() {
        _analysisError.value = null
    }

    fun selectDeck(deckId: Long) {
        viewModelScope.launch {
            preferences.setSelectedDeckId(deckId)
            _selectedBrickId.value = null
            _studyAidState.value = StudyAidUiState.Idle
        }
    }

    fun deleteActiveDeck() {
        val deckId = uiState.value.activeDeck?.deck?.id ?: return
        viewModelScope.launch {
            repository.deleteDeck(deckId)
            preferences.setSelectedDeckId(null)
            _selectedBrickId.value = null
            _studyAidState.value = StudyAidUiState.Idle
        }
    }

    fun setLayoutMode(mode: BrickLayoutMode) {
        viewModelScope.launch {
            preferences.setLayoutMode(mode)
        }
    }

    fun openBrick(brick: LearningBrickEntity) {
        _selectedBrickId.value = brick.id
        val cached = brick.cachedHelpJson?.let { raw ->
            runCatching { BrickStudyAid.fromJsonString(raw) }.getOrNull()
        }
        _studyAidState.value = if (cached != null) {
            StudyAidUiState.Ready(cached)
        } else {
            StudyAidUiState.Idle
        }
    }

    fun closeBrick() {
        _selectedBrickId.value = null
        _studyAidState.value = StudyAidUiState.Idle
    }

    fun cycleBrickStatus(brick: LearningBrickEntity) {
        setBrickStatus(brick.id, brick.status.next())
    }

    fun setBrickStatus(brickId: Long, status: BrickStatus) {
        viewModelScope.launch {
            repository.updateBrickStatus(brickId = brickId, status = status)
        }
    }

    fun generateStudyAid(brick: LearningBrickEntity, forceRefresh: Boolean = false) {
        val deck = uiState.value.activeDeck?.deck ?: return
        viewModelScope.launch {
            _studyAidState.value = StudyAidUiState.Loading
            try {
                val aid = repository.getOrGenerateStudyAid(
                    deck = deck,
                    brick = brick,
                    forceRefresh = forceRefresh
                )
                _studyAidState.value = StudyAidUiState.Ready(aid)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Study aid generation timed out", e)
                _studyAidState.value = StudyAidUiState.Error(
                    "Zeitüberschreitung bei der KI-Erklärung. Bitte erneut versuchen."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study aid generation failed", e)
                _studyAidState.value = StudyAidUiState.Error(
                    e.localizedMessage ?: "Die Lernhilfe konnte nicht erstellt werden."
                )
            }
        }
    }
}
