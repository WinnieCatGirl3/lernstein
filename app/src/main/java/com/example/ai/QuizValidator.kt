package com.example.ai

/**
 * Deterministic validation for AI-generated quiz content.
 *
 * The AI only *authors* quiz material; whether a quiz is actually playable is
 * decided here by pure code. Questions that would be unanswerable or
 * nonsensical (out-of-range answer key, duplicate options, missing tokens,
 * blank prompt, ...) are rejected so callers can regenerate or fall back to a
 * programmatically built quiz (see com.example.data.BrickQuizFallback).
 */
object QuizValidator {

    /** Minimum number of usable questions a quiz set must contain. */
    const val MIN_QUESTIONS = 2

    const val MIN_MC_OPTIONS = 2
    const val MAX_MC_OPTIONS = 8

    const val MIN_ORDER_TOKENS = 2
    const val MAX_ORDER_TOKENS = 12

    const val MAX_ACCEPTED_ANSWERS = 5

    /** Generous cap; longer prompts indicate runaway model output. */
    const val MAX_PROMPT_LENGTH = 1000

    fun isUsableQuestion(question: QuizQuestion): Boolean {
        val prompt = question.question.trim()
        if (prompt.isEmpty() || prompt.length > MAX_PROMPT_LENGTH) return false
        return when (question.type) {
            QuizQuestionType.MULTIPLE_CHOICE -> isUsableMultipleChoice(question)
            QuizQuestionType.ORDER_TILES ->
                question.orderedTokens.size in MIN_ORDER_TOKENS..MAX_ORDER_TOKENS &&
                    question.orderedTokens.all { it.isNotBlank() }
            QuizQuestionType.TYPED_ANSWER ->
                question.acceptedAnswers.isNotEmpty() &&
                    question.acceptedAnswers.size <= MAX_ACCEPTED_ANSWERS &&
                    question.acceptedAnswers.all { it.isNotBlank() }
        }
    }

    private fun isUsableMultipleChoice(question: QuizQuestion): Boolean {
        val options = question.options
        if (options.size < MIN_MC_OPTIONS || options.size > MAX_MC_OPTIONS) return false
        if (question.correctIndex !in options.indices) return false
        if (options.any { it.isBlank() }) return false
        // Options must be pairwise distinct, otherwise "which one is correct"
        // becomes ambiguous for the learner.
        return options.map { normalizeOption(it) }.distinct().size == options.size
    }

    fun filterUsable(questions: List<QuizQuestion>): List<QuizQuestion> =
        questions.filter { isUsableQuestion(it) }

    fun isUsableSet(
        set: BrickQuizSet?,
        expectedLang: String? = null,
        minQuestions: Int = MIN_QUESTIONS,
        requireCurrentVersion: Boolean = true
    ): Boolean {
        if (set == null) return false
        if (!expectedLang.isNullOrBlank() && !set.lang.equals(expectedLang, ignoreCase = true)) {
            return false
        }
        if (requireCurrentVersion && set.version < BrickQuizSet.CURRENT_QUIZ_VERSION) return false
        // AI output must provide a real quiz; a deterministic fallback is built
        // from one brick and can only ever yield a single question - that is
        // still playable, so rejecting it would re-trigger AI generation on
        // every single open (see BrickQuizSet.isFallback).
        val requiredQuestions = if (set.isFallback) 1 else minQuestions
        if (set.questions.size < requiredQuestions) return false
        return set.questions.all { isUsableQuestion(it) }
    }

    /** Normalization used for duplicate detection (options must be pairwise distinct). */
    fun normalizeOption(text: String): String =
        text.trim().lowercase().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
}
