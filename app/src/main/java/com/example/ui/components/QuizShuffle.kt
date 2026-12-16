package com.example.ui.components

import com.example.ai.QuizQuestion
import com.example.ai.QuizQuestionType
import java.text.Normalizer
import kotlin.random.Random

data class QuizTile(
    val id: Int,
    val text: String
)

data class ShuffledQuizQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val feedback: String,
    val type: QuizQuestionType = QuizQuestionType.MULTIPLE_CHOICE,
    val orderedTokens: List<String> = emptyList(),
    val shuffledTiles: List<QuizTile> = emptyList(),
    val acceptedAnswers: List<String> = emptyList(),
    val hint: String = ""
)

fun QuizQuestion.shuffled(random: Random = Random.Default): ShuffledQuizQuestion {
    if (type == QuizQuestionType.ORDER_TILES && orderedTokens.isNotEmpty()) {
        val indexedTiles = orderedTokens.mapIndexed { idx, token -> QuizTile(id = idx, text = token) }
        var mixed = indexedTiles.shuffled(random)
        if (indexedTiles.size >= 2 && mixed.map { it.text } == orderedTokens) {
            mixed = indexedTiles.drop(1) + indexedTiles.first()
        }
        return ShuffledQuizQuestion(
            prompt = question,
            options = emptyList(),
            correctIndex = 0,
            feedback = feedback,
            type = type,
            orderedTokens = orderedTokens,
            shuffledTiles = mixed,
            acceptedAnswers = acceptedAnswers,
            hint = hint
        )
    }

    if (type == QuizQuestionType.TYPED_ANSWER || options.isEmpty()) {
        return ShuffledQuizQuestion(
            prompt = question,
            options = emptyList(),
            correctIndex = 0,
            feedback = feedback,
            type = type,
            orderedTokens = orderedTokens,
            shuffledTiles = emptyList(),
            acceptedAnswers = acceptedAnswers,
            hint = hint
        )
    }

    val safeCorrect = correctIndex.coerceIn(0, options.lastIndex)
    val indexed = options.mapIndexed { idx, text -> idx to text }.shuffled(random)
    val newCorrectIdx = indexed.indexOfFirst { it.first == safeCorrect }.coerceAtLeast(0)
    return ShuffledQuizQuestion(
        prompt = question,
        options = indexed.map { it.second },
        correctIndex = newCorrectIdx,
        feedback = feedback,
        type = type,
        orderedTokens = orderedTokens,
        shuffledTiles = emptyList(),
        acceptedAnswers = acceptedAnswers,
        hint = hint
    )
}

fun normalizeChallengeAnswer(raw: String, stripDiacritics: Boolean = false): String {
    val unified = raw
        .replace('’', '\'')
        .replace('‘', '\'')
        .replace('“', '"')
        .replace('”', '"')
        .trim()
        .replace(Regex("\\s+"), " ")
        .trimEnd('.', '!', '?', ',', ';', ':')
        .lowercase()
    if (!stripDiacritics) return unified
    val decomposed = Normalizer.normalize(unified, Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
}

fun isTypedAnswerMatch(userInput: String, acceptedAnswers: List<String>): Boolean {
    val normalizedInput = normalizeChallengeAnswer(userInput, stripDiacritics = false)
    if (normalizedInput.isBlank()) return false
    val asciiInput = normalizeChallengeAnswer(userInput, stripDiacritics = true)
    return acceptedAnswers.any { candidate ->
        val normCandidate = normalizeChallengeAnswer(candidate, stripDiacritics = false)
        val asciiCandidate = normalizeChallengeAnswer(candidate, stripDiacritics = true)
        normCandidate.isNotBlank() && (normalizedInput == normCandidate || asciiInput == asciiCandidate)
    }
}

fun isSentenceMatch(
    userInput: String,
    orderedTokens: List<String>,
    acceptedAnswers: List<String> = emptyList()
): Boolean {
    val candidates = mutableListOf<String>()
    if (orderedTokens.isNotEmpty()) {
        candidates.add(orderedTokens.joinToString(" "))
        candidates.add(
            orderedTokens.joinToString(" ") { token ->
                token.trim(',', '¿', '?', '¡', '!', '.', ';', ':', '„', '“', '"')
            }
        )
    }
    candidates.addAll(acceptedAnswers)
    if (isTypedAnswerMatch(userInput, candidates)) return true

    // Compare with punctuation completely collapsed to spaces
    fun cleanSentence(text: String, stripDiacritics: Boolean): String {
        val noPunctuation = text.replace(Regex("[,;¿¡\"'„“”?!.:]+"), " ")
        return normalizeChallengeAnswer(noPunctuation, stripDiacritics)
    }

    val inputClean = cleanSentence(userInput, false)
    val inputCleanAscii = cleanSentence(userInput, true)
    if (inputClean.isBlank()) return false

    return candidates.any { candidate ->
        val candClean = cleanSentence(candidate, false)
        val candCleanAscii = cleanSentence(candidate, true)
        candClean.isNotBlank() && (inputClean == candClean || inputCleanAscii == candCleanAscii)
    }
}

