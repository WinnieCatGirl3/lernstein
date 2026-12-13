package com.example.ui.components

import com.example.ai.QuizQuestion
import kotlin.random.Random

data class ShuffledQuizQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val feedback: String
)

fun QuizQuestion.shuffled(random: Random = Random.Default): ShuffledQuizQuestion {
    if (options.isEmpty()) {
        return ShuffledQuizQuestion(
            prompt = question,
            options = emptyList(),
            correctIndex = 0,
            feedback = feedback
        )
    }
    val safeCorrect = correctIndex.coerceIn(0, options.lastIndex)
    val indexed = options.mapIndexed { idx, text -> idx to text }.shuffled(random)
    val newCorrectIdx = indexed.indexOfFirst { it.first == safeCorrect }.coerceAtLeast(0)
    return ShuffledQuizQuestion(
        prompt = question,
        options = indexed.map { it.second },
        correctIndex = newCorrectIdx,
        feedback = feedback
    )
}
