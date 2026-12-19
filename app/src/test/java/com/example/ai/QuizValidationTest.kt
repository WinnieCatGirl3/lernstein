package com.example.ai

import com.example.data.BrickQuizFallback
import com.example.data.LearningBrickEntity
import com.example.ui.components.shuffled
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Validates that AI quiz output can never produce an unanswerable question:
 * broken output is rejected at parse time, sets are checked deterministically,
 * and a programmatic fallback always yields a playable quiz.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuizValidationTest {

    private val fallbackStrings = BrickQuizFallback.Strings(
        meaningPrompt = "Was bedeutet %1\$s?",
        typedPrompt = "Schreibe die Antwort auf: %1\$s",
        orderPrompt = "Setze die Wörter in die richtigen Reihenfolge - gesucht ist: %1\$s",
        titlePrompt = "Welcher Begriff passt zu diesem Lernziel: %1\$s",
        feedback = "Richtig gelöst!"
    )

    private fun brick(
        id: Long = 1L,
        title: String = "Begriff",
        learningGoal: String = "Lernziel",
        targetPhrase: String? = null,
        nativeTranslation: String? = null,
        exampleSentence: String? = null
    ) = LearningBrickEntity(
        id = id,
        deckId = 10L,
        title = title,
        learningGoal = learningGoal,
        difficulty = 1,
        orderIndex = 0,
        targetPhrase = targetPhrase,
        nativeTranslation = nativeTranslation,
        exampleSentence = exampleSentence
    )

    private fun mcQuestion(
        options: List<String> = listOf("Hund", "Katze", "Maus", "Vogel"),
        correctIndex: Int = 1
    ) = QuizQuestion(
        question = "Was passt dazu?",
        options = options,
        correctIndex = correctIndex,
        feedback = "Ja!",
        type = QuizQuestionType.MULTIPLE_CHOICE
    )

    // --- parseQuizArray: never silently "fix" a broken answer key -------------

    @Test
    fun parseQuizArray_rejectsOutOfRangeCorrectIndexInsteadOfClamping() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"Frage?","options":["a","b","c","d"],""" +
                """"correctIndex":7,"feedback":"ok"}]"""
        )
        assertTrue(BrickQuizSet.parseQuizArray(arr).isEmpty())
    }

    @Test
    fun parseQuizArray_rejectsMissingCorrectIndex() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"Frage?","options":["a","b","c","d"],"feedback":"ok"}]"""
        )
        assertTrue(BrickQuizSet.parseQuizArray(arr).isEmpty())
    }

    @Test
    fun parseQuizArray_keepsValidQuestionWithIntactAnswerKey() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"Frage?","options":["a","b","c","d"],""" +
                """"correctIndex":2,"feedback":"ok"}]"""
        )
        val parsed = BrickQuizSet.parseQuizArray(arr)
        assertEquals(1, parsed.size)
        assertEquals(2, parsed[0].correctIndex)
        assertEquals("c", parsed[0].options[parsed[0].correctIndex])
    }

    @Test
    fun parseQuizArray_deduplicatesOptionsAndKeepsCorrectAnswerPointingAtIt() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"Frage?","options":["Gato","gato","Perro","Vaca"],""" +
                """"correctIndex":1,"feedback":"ok"}]"""
        )
        val parsed = BrickQuizSet.parseQuizArray(arr)
        assertEquals(1, parsed.size)
        val question = parsed[0]
        assertEquals(3, question.options.size)
        assertEquals("gato", question.options[question.correctIndex].lowercase())
        assertTrue(QuizValidator.isUsableQuestion(question))
    }

    @Test
    fun parseQuizArray_rejectsMcWithOnlyDuplicateOptions() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"Frage?","options":["A","a","A"],"correctIndex":0}]"""
        )
        assertTrue(BrickQuizSet.parseQuizArray(arr).isEmpty())
    }

    @Test
    fun parseQuizArray_rejectsBlankPrompt() {
        val arr = JSONArray(
            """[{"type":"MULTIPLE_CHOICE","question":"  ","options":["a","b"],"correctIndex":0}]"""
        )
        assertTrue(BrickQuizSet.parseQuizArray(arr).isEmpty())
    }

    // --- QuizValidator: sets are accepted or rejected as a whole ---------------

    @Test
    fun quizValidator_acceptsOnlyWellFormedSets() {
        val good = BrickQuizSet(
            questions = listOf(
                mcQuestion(),
                QuizQuestion(
                    question = "Tippe ein.",
                    options = emptyList(),
                    correctIndex = 0,
                    feedback = "",
                    type = QuizQuestionType.TYPED_ANSWER,
                    acceptedAnswers = listOf("Katze")
                )
            ),
            lang = "de",
            version = BrickQuizSet.CURRENT_QUIZ_VERSION
        )

        assertTrue(QuizValidator.isUsableSet(good, "de"))
        assertFalse("wrong language", QuizValidator.isUsableSet(good, "en"))
        assertFalse("stale version", QuizValidator.isUsableSet(good.copy(version = 1), "de"))
        assertFalse(
            "too few questions",
            QuizValidator.isUsableSet(good.copy(questions = good.questions.take(1)), "de")
        )
        assertFalse(
            "out-of-range correctIndex",
            QuizValidator.isUsableQuestion(mcQuestion(correctIndex = 9))
        )
        assertFalse(
            "duplicate options",
            QuizValidator.isUsableQuestion(mcQuestion(options = listOf("a", "a", "b", "c")))
        )
        assertFalse(
            "typed answer without answers",
            QuizValidator.isUsableQuestion(
                QuizQuestion(
                    question = "Tippe ein.",
                    options = emptyList(),
                    correctIndex = 0,
                    feedback = "",
                    type = QuizQuestionType.TYPED_ANSWER
                )
            )
        )
        assertFalse("null set", QuizValidator.isUsableSet(null, "de"))
    }

    @Test
    fun quizValidator_acceptsSingleQuestionFallbackButNotAiSet() {
        val single = BrickQuizSet(
            questions = listOf(mcQuestion()),
            lang = "de",
            version = BrickQuizSet.CURRENT_QUIZ_VERSION,
            isFallback = true
        )

        assertTrue(
            "cached one-question fallback must stay accepted",
            QuizValidator.isUsableSet(single, "de")
        )
        assertFalse(
            "AI sets still need the full minimum",
            QuizValidator.isUsableSet(single.copy(isFallback = false), "de")
        )
    }

    @Test
    fun brickQuizSet_roundTripKeepsFallbackFlagAndVersion() {
        val original = BrickQuizSet(
            questions = listOf(mcQuestion()),
            lang = "de",
            version = BrickQuizSet.CURRENT_QUIZ_VERSION,
            isFallback = true
        )

        val roundTrip = BrickQuizSet.fromJsonString(original.toJsonString(), fallbackLang = "de")

        assertTrue("fallback flag survives JSON", roundTrip.isFallback)
        assertTrue(
            "all-MC fallback must not be downgraded to legacy version 1",
            QuizValidator.isUsableSet(roundTrip, "de")
        )
    }

    // --- BrickQuizFallback: always produces an answerable quiz -----------------

    @Test
    fun brickQuizFallback_buildsAnswerableQuizForLanguageBrick() {
        val siblings = listOf(
            brick(id = 2L, targetPhrase = "Adiós", nativeTranslation = "Tschüss"),
            brick(id = 3L, targetPhrase = "Gracias", nativeTranslation = "Danke")
        )
        val fallback = BrickQuizFallback.build(
            brick = brick(
                targetPhrase = "Hola",
                nativeTranslation = "Hallo",
                exampleSentence = "Ich bin müde."
            ),
            siblingBricks = siblings,
            lang = "de",
            strings = fallbackStrings
        )

        assertTrue(QuizValidator.isUsableSet(fallback, "de"))

        val mc = fallback.questions.first { it.type == QuizQuestionType.MULTIPLE_CHOICE }
        assertEquals("Hallo", mc.options[mc.correctIndex])
        assertEquals(3, mc.options.size)

        val typed = fallback.questions.first { it.type == QuizQuestionType.TYPED_ANSWER }
        assertTrue(typed.acceptedAnswers.contains("Hola"))

        val order = fallback.questions.first { it.type == QuizQuestionType.ORDER_TILES }
        assertTrue(order.orderedTokens.size >= 2)

        // Shuffling must never lose the correct answer.
        val shuffled = mc.shuffled()
        assertEquals("Hallo", shuffled.options[shuffled.correctIndex])
    }

    @Test
    fun brickQuizFallback_buildsUsableQuizForTheoryBrickWithoutPhrase() {
        val fallback = BrickQuizFallback.build(
            brick = brick(title = "Summenregel", learningGoal = "Die Summenregel anwenden"),
            siblingBricks = listOf(
                brick(id = 2L, title = "Produktregel"),
                brick(id = 3L, title = "Quotientenregel")
            ),
            lang = "de",
            strings = fallbackStrings
        )

        assertTrue(QuizValidator.isUsableSet(fallback, "de"))
        val mc = fallback.questions.first()
        assertEquals(QuizQuestionType.MULTIPLE_CHOICE, mc.type)
        assertEquals("Summenregel", mc.options[mc.correctIndex])
    }

    @Test
    fun brickQuizFallback_alwaysProducesUsableQuestionsForMinimalBrick() {
        // No phrase, no example sentence, no siblings: still must be playable.
        val fallback = BrickQuizFallback.build(
            brick = brick(title = "Photosynthese", learningGoal = "Ablauf der Photosynthese"),
            siblingBricks = emptyList(),
            lang = "de",
            strings = fallbackStrings
        )

        assertTrue(fallback.questions.isNotEmpty())
        assertTrue(fallback.questions.all { QuizValidator.isUsableQuestion(it) })
        // A single brick without siblings cannot yield more than one question,
        // but it is still playable - so it passes with a lowered threshold.
        assertTrue(QuizValidator.isUsableSet(fallback, "de", minQuestions = 1))
    }
}
