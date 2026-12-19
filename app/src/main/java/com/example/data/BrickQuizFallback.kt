package com.example.data

import com.example.ai.BrickQuizSet
import com.example.ai.QuizQuestion
import com.example.ai.QuizQuestionType

/**
 * Deterministic fallback quizzes for when AI generation fails or its output
 * does not pass [com.example.ai.QuizValidator].
 *
 * Everything is built from data that is already stored on the brick itself
 * (and its sibling bricks), so the learner always gets an answerable quiz
 * instead of a broken one - no AI call required.
 */
object BrickQuizFallback {

    /** Localized prompt templates (with a %1$s placeholder) and feedback text. */
    data class Strings(
        val meaningPrompt: String,
        val typedPrompt: String,
        val orderPrompt: String,
        val titlePrompt: String,
        val feedback: String
    )

    fun build(
        brick: LearningBrickEntity,
        siblingBricks: List<LearningBrickEntity>,
        lang: String,
        strings: Strings
    ): BrickQuizSet {
        val questions = mutableListOf<QuizQuestion>()
        val ownTitle = brick.title.relevantText()
        val phrase = brick.targetPhrase?.relevantText()
        val goal = brick.learningGoal.relevantText()
        val meaning = brick.nativeTranslation?.relevantText() ?: goal

        // 1) Meaning multiple choice, distracted by sibling translations/titles.
        if (phrase != null && meaning != null) {
            val distractors = siblingBricks
                .mapNotNull { sibling -> sibling.nativeTranslation?.relevantText() ?: sibling.title.relevantText() }
                .filterNot { it.equals(meaning, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(3)
            val options = (listOf(meaning) + distractors).distinctBy { it.lowercase() }
            if (options.size >= 2) {
                questions += QuizQuestion(
                    question = fill(strings.meaningPrompt, phrase),
                    options = options,
                    correctIndex = 0,
                    feedback = strings.feedback,
                    type = QuizQuestionType.MULTIPLE_CHOICE
                )
            }
        }

        // 2) Typed answer: produce the target phrase from memory.
        if (phrase != null) {
            questions += QuizQuestion(
                question = fill(strings.typedPrompt, meaning ?: ownTitle ?: phrase),
                options = emptyList(),
                correctIndex = 0,
                feedback = strings.feedback,
                type = QuizQuestionType.TYPED_ANSWER,
                acceptedAnswers = listOf(phrase),
                hint = brick.pronunciation?.relevantText().orEmpty()
            )
        }

        // 3) Ordering: rebuild the example sentence from its words.
        val example = brick.exampleSentence?.relevantText()
        if (example != null) {
            val tokens = example.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.size >= 2) {
                questions += QuizQuestion(
                    question = fill(strings.orderPrompt, meaning ?: goal ?: ownTitle ?: example),
                    options = emptyList(),
                    correctIndex = 0,
                    feedback = strings.feedback,
                    type = QuizQuestionType.ORDER_TILES,
                    orderedTokens = tokens
                )
            }
        }

        // 4) Bricks without a phrase: match the learning goal to the concept.
        if (questions.size < 2 && goal != null && ownTitle != null) {
            val distractors = siblingBricks.mapNotNull { it.title.relevantText() }
                .filterNot { it.equals(ownTitle, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(3)
            val options = (listOf(ownTitle) + distractors).distinctBy { it.lowercase() }
            if (options.size >= 2) {
                questions += QuizQuestion(
                    question = fill(strings.titlePrompt, goal),
                    options = options,
                    correctIndex = 0,
                    feedback = strings.feedback,
                    type = QuizQuestionType.MULTIPLE_CHOICE
                )
            }
        }

        // 5) Last resort: typed recall of the concept title.
        if (questions.size < 2 && goal != null && ownTitle != null) {
            questions += QuizQuestion(
                question = fill(strings.typedPrompt, goal),
                options = emptyList(),
                correctIndex = 0,
                feedback = strings.feedback,
                type = QuizQuestionType.TYPED_ANSWER,
                acceptedAnswers = listOf(ownTitle)
            )
        }

        return BrickQuizSet(
            questions = questions,
            lang = lang,
            version = BrickQuizSet.CURRENT_QUIZ_VERSION,
            isFallback = true
        )
    }

    private fun String.relevantText(): String? =
        trim().takeIf { it.isNotBlank() && it != "null" }

    private fun fill(template: String, arg: String): String =
        template.replace("%1\$s", arg).replace("%s", arg)
}
