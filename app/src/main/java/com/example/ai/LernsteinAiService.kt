package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.BrickType
import com.example.data.CefrLevels
import com.example.data.LearningFocusMode
import com.example.data.UploadMaterialKind
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "LernsteinAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 35_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ParsedBrick(
    val title: String,
    val learningGoal: String,
    val difficulty: Int,
    val orderIndex: Int,
    val brickType: BrickType = BrickType.THEORY,
    val taskContext: String? = null,
    val targetPhrase: String? = null,
    val nativeTranslation: String? = null,
    val pronunciation: String? = null,
    val exampleSentence: String? = null,
    val exampleTranslation: String? = null
)

data class ParsedStudyDeck(
    val deckTitle: String,
    val subject: String,
    val bricks: List<ParsedBrick>,
    val deckKind: String = "STANDARD",
    val targetLanguage: String = "",
    val languageLevel: String = ""
)

enum class QuizQuestionType {
    MULTIPLE_CHOICE,
    ORDER_TILES,
    TYPED_ANSWER
}

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val feedback: String,
    val type: QuizQuestionType = QuizQuestionType.MULTIPLE_CHOICE,
    val orderedTokens: List<String> = emptyList(),
    val acceptedAnswers: List<String> = emptyList(),
    val hint: String = ""
)

data class BrickHelpContent(
    val explanation: String,
    val mnemonic: String,
    val concreteExample: String = "",
    val commonMistake: String = "",
    val lang: String = "",
    val version: Int = CURRENT_HELP_VERSION
) {
    fun toJsonString(): String = JSONObject().apply {
        put("explanation", explanation)
        put("mnemonic", mnemonic)
        if (concreteExample.isNotBlank()) put("concreteExample", concreteExample)
        if (commonMistake.isNotBlank()) put("commonMistake", commonMistake)
        put("lang", lang)
        put("version", version)
    }.toString()

    companion object {
        const val CURRENT_HELP_VERSION = 2

        fun fromJsonString(
            jsonStr: String,
            fallbackLang: String = "",
            defaultVersion: Int = 1
        ): BrickHelpContent {
            val json = JSONObject(jsonStr)
            return BrickHelpContent(
                explanation = json.getString("explanation"),
                mnemonic = json.getString("mnemonic"),
                concreteExample = json.optString("concreteExample", "").trim().takeUnless { it == "null" }.orEmpty(),
                commonMistake = json.optString("commonMistake", "").trim().takeUnless { it == "null" }.orEmpty(),
                lang = json.optString("lang", fallbackLang).ifBlank { fallbackLang },
                version = json.optInt("version", defaultVersion)
            )
        }
    }
}

data class BrickQuizSet(
    val questions: List<QuizQuestion>,
    val lang: String = "",
    val version: Int = CURRENT_QUIZ_VERSION,
    /**
     * True for deterministic quizzes built by [com.example.data.BrickQuizFallback].
     * Those are assembled from a single brick and can legitimately contain just
     * one question (no siblings to distract from), so the validator accepts
     * them with a lowered threshold instead of rejecting - and thereby
     * re-triggering AI generation - on every open.
     */
    val isFallback: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        val quizArray = JSONArray()
        questions.forEach { q ->
            quizArray.put(
                JSONObject().apply {
                    put("type", q.type.name)
                    put("question", q.question)
                    put("options", JSONArray(q.options))
                    put("correctIndex", q.correctIndex)
                    if (q.orderedTokens.isNotEmpty()) {
                        put("orderedTokens", JSONArray(q.orderedTokens))
                    }
                    if (q.acceptedAnswers.isNotEmpty()) {
                        put("acceptedAnswers", JSONArray(q.acceptedAnswers))
                    }
                    if (q.hint.isNotBlank()) {
                        put("hint", q.hint)
                    }
                    put("feedback", q.feedback)
                }
            )
        }
        put("quizQuestions", quizArray)
        put("lang", lang)
        put("version", version)
        if (isFallback) put("fallback", true)
    }.toString()

    companion object {
        const val CURRENT_QUIZ_VERSION = 3

        fun fromJsonString(
            jsonStr: String,
            fallbackLang: String = "",
            defaultVersion: Int = 1
        ): BrickQuizSet {
            val json = JSONObject(jsonStr)
            val quizArr = json.optJSONArray("quizQuestions") ?: JSONArray()
            val questions = parseQuizArray(quizArr)
            if (questions.isEmpty()) {
                throw IllegalStateException("No quiz questions found.")
            }
            val rawVersion = json.optInt("version", defaultVersion)
            val isFallback = json.optBoolean("fallback", false)
            // Legacy all-MC quizzes predate the mixed-question format and are
            // forced to version 1 so they get regenerated - but a deterministic
            // fallback must be exempt, otherwise it would be rejected forever
            // and re-trigger AI generation on every open.
            val effectiveVersion = if (
                !isFallback && questions.all { it.type == QuizQuestionType.MULTIPLE_CHOICE }
            ) {
                1
            } else {
                rawVersion
            }
            return BrickQuizSet(
                questions = questions,
                lang = json.optString("lang", fallbackLang).ifBlank { fallbackLang },
                version = effectiveVersion,
                isFallback = isFallback
            )
        }

        fun fromLegacyHelpJsonOrNull(jsonStr: String): BrickQuizSet? {
            return runCatching {
                val json = JSONObject(jsonStr)
                val quizArr = json.optJSONArray("quizQuestions") ?: return@runCatching null
                val questions = parseQuizArray(quizArr)
                val lang = json.optString("lang", "").trim()
                if (questions.isEmpty()) null else BrickQuizSet(questions, lang = lang, version = 1)
            }.getOrNull()
        }

        fun parseQuizArray(quizArr: JSONArray): List<QuizQuestion> =
            (0 until quizArr.length()).mapNotNull { idx ->
                val obj = quizArr.optJSONObject(idx) ?: return@mapNotNull null
                val rawType = obj.optString("type", QuizQuestionType.MULTIPLE_CHOICE.name).trim().uppercase()
                var qType = runCatching { QuizQuestionType.valueOf(rawType) }
                    .getOrDefault(QuizQuestionType.MULTIPLE_CHOICE)

                // Keep positional alignment with the model's array: blank/null
                // entries are only filtered for non-MC types, where no answer
                // key has to be mapped onto an option index.
                val optsArr = obj.optJSONArray("options")
                val rawOptions = if (optsArr != null) {
                    (0 until optsArr.length()).map { oIdx -> optsArr.optString(oIdx, "").trim() }
                } else {
                    emptyList()
                }
                val usableOptions = rawOptions.filter { it.isNotBlank() && it != "null" }

                val tokensArr = obj.optJSONArray("orderedTokens")
                val orderedTokens = if (tokensArr != null) {
                    (0 until tokensArr.length()).mapNotNull { tIdx ->
                        tokensArr.optString(tIdx, "").trim().takeIf { it.isNotBlank() && it != "null" }
                    }
                } else {
                    emptyList()
                }

                val answersArr = obj.optJSONArray("acceptedAnswers")
                val acceptedAnswers = if (answersArr != null) {
                    (0 until answersArr.length()).mapNotNull { aIdx ->
                        answersArr.optString(aIdx, "").trim().takeIf { it.isNotBlank() && it != "null" }
                    }
                } else {
                    emptyList()
                }

                // Gracefully downgrade incomplete non-MC questions if options exist
                if (qType == QuizQuestionType.ORDER_TILES && orderedTokens.size < 2) {
                    if (usableOptions.size >= 2) qType = QuizQuestionType.MULTIPLE_CHOICE else return@mapNotNull null
                }
                if (qType == QuizQuestionType.TYPED_ANSWER && acceptedAnswers.isEmpty()) {
                    if (usableOptions.size >= 2) qType = QuizQuestionType.MULTIPLE_CHOICE else return@mapNotNull null
                }
                if (qType == QuizQuestionType.MULTIPLE_CHOICE && usableOptions.size < 2) {
                    return@mapNotNull null
                }

                val options: List<String>
                val safeCorrect: Int
                if (qType == QuizQuestionType.MULTIPLE_CHOICE) {
                    // Never clamp a broken answer key: an out-of-range or missing
                    // correctIndex would silently mark a distractor as correct, so
                    // the whole question is rejected instead of "fixed".
                    if (!obj.has("correctIndex")) return@mapNotNull null
                    val rawCorrect = obj.optInt("correctIndex", Int.MIN_VALUE)
                    if (rawCorrect !in rawOptions.indices) return@mapNotNull null
                    val correctText = rawOptions[rawCorrect]
                    if (correctText.isBlank() || correctText == "null") return@mapNotNull null
                    val distinct = LinkedHashMap<String, String>(usableOptions.size)
                    usableOptions.forEach { option ->
                        val key = QuizValidator.normalizeOption(option)
                        if (!distinct.containsKey(key)) distinct[key] = option
                    }
                    if (distinct.size < 2) return@mapNotNull null
                    options = distinct.values.toList()
                    val correctKey = QuizValidator.normalizeOption(correctText)
                    val mapped = options.indexOfFirst { QuizValidator.normalizeOption(it) == correctKey }
                    if (mapped < 0) return@mapNotNull null
                    safeCorrect = mapped
                } else {
                    options = usableOptions
                    safeCorrect = 0
                }

                val prompt = obj.optString("question", "").trim()
                if (prompt.isBlank()) return@mapNotNull null

                QuizQuestion(
                    question = prompt,
                    options = options,
                    correctIndex = safeCorrect,
                    feedback = obj.optString("feedback", "").trim(),
                    type = qType,
                    orderedTokens = orderedTokens,
                    acceptedAnswers = acceptedAnswers,
                    hint = obj.optString("hint", "").trim().takeUnless { it == "null" }.orEmpty()
                ).takeIf { QuizValidator.isUsableQuestion(it) }
            }
    }
}

data class BrickQuizInput(
    val brickId: Long,
    val orderIndex: Int,
    val title: String,
    val learningGoal: String,
    val brickType: BrickType,
    val taskContext: String?,
    val targetPhrase: String? = null,
    val nativeTranslation: String? = null,
    val exampleSentence: String? = null
)

data class BrickTranslationInput(
    val brickId: Long,
    val title: String,
    val learningGoal: String,
    val taskContext: String?,
    val targetPhrase: String? = null,
    val nativeTranslation: String? = null,
    val exampleTranslation: String? = null
)

data class TranslatedBrickItem(
    val brickId: Long,
    val title: String,
    val learningGoal: String,
    val taskContext: String?,
    val nativeTranslation: String? = null,
    val exampleTranslation: String? = null
)

data class TranslatedStudyDeck(
    val deckTitle: String,
    val subject: String,
    val bricks: List<TranslatedBrickItem>
)

sealed interface MultimodalInput {
    data class ImageBitmap(val bitmap: Bitmap) : MultimodalInput
    data class DocumentBytes(val bytes: ByteArray, val mimeType: String) : MultimodalInput
}

class LernsteinAiService {

    companion object {
        fun languageNameFor(code: String): String = when (code.lowercase()) {
            "en" -> "English"
            "fr" -> "French"
            "es" -> "Spanish"
            "it" -> "Italian"
            "pt" -> "Portuguese"
            "ja" -> "Japanese"
            else -> "German"
        }

        fun canDoPrefixFor(code: String): String = when (code.lowercase()) {
            "en" -> "I can"
            "fr" -> "Je peux"
            "es" -> "Puedo"
            else -> "Ich kann"
        }

        private fun defaultDeckTitleFor(code: String): String = when (code.lowercase()) {
            "en" -> "Study Sheet"
            "fr" -> "Fiche de révision"
            "es" -> "Ficha de estudio"
            else -> "Lernzettel"
        }

        private fun defaultSubjectFor(code: String): String = when (code.lowercase()) {
            "en" -> "General"
            "fr" -> "Général"
            "es" -> "General"
            else -> "Allgemein"
        }

        private fun sampleSubjectsFor(code: String): String = when (code.lowercase()) {
            "en" -> "\"Biology\", \"Mathematics\", \"Computer Science\", \"History\""
            "fr" -> "\"Biologie\", \"Mathématiques\", \"Informatique\", \"Histoire\""
            "es" -> "\"Biología\", \"Matemáticas\", \"Informática\", \"Historia\""
            else -> "\"Biologie\", \"Mathematik\", \"Informatik\", \"Geschichte\""
        }

        private fun localizedAiError(code: String, key: String, detail: String = ""): String {
            return when (code.lowercase()) {
                "en" -> when (key) {
                    "min_page" -> "At least one page is required."
                    "empty_deck" -> "The AI returned an empty response."
                    "empty_help" -> "The AI did not return a study explanation."
                    "empty_quiz" -> "The AI did not return any quiz questions."
                    "empty_batch_quiz" -> "The AI did not return any batch quiz questions."
                    "empty_translation" -> "The AI returned an empty translation."
                    "no_bricks" -> "No learning bricks could be recognized from the uploaded material."
                    "app_check" -> "Security check (App Check) failed: $detail"
                    else -> detail
                }
                "fr" -> when (key) {
                    "min_page" -> "Au moins une page est requise."
                    "empty_deck" -> "L'IA a renvoyé une réponse vide."
                    "empty_help" -> "L'IA n'a renvoyé aucune aide à l'étude."
                    "empty_quiz" -> "L'IA n'a renvoyé aucune question de quiz."
                    "empty_batch_quiz" -> "L'IA n'a renvoyé aucune question de quiz groupé."
                    "empty_translation" -> "L'IA a renvoyé une traduction vide."
                    "no_bricks" -> "Aucune brique d'apprentissage n'a pu être extraite du document."
                    "app_check" -> "Échec de la vérification de sécurité (App Check) : $detail"
                    else -> detail
                }
                "es" -> when (key) {
                    "min_page" -> "Se requiere al menos una página."
                    "empty_deck" -> "La IA devolvió una respuesta vacía."
                    "empty_help" -> "La IA no devolvió ninguna ayuda de estudio."
                    "empty_quiz" -> "La IA no devolvió ninguna pregunta de quiz."
                    "empty_batch_quiz" -> "La IA no devolvió preguntas de quiz en lote."
                    "empty_translation" -> "La IA devolvió una traducción vacía."
                    "no_bricks" -> "No se pudieron extraer bloques de aprendizaje del material."
                    "app_check" -> "Error de verificación de seguridad (App Check): $detail"
                    else -> detail
                }
                else -> when (key) {
                    "min_page" -> "Mindestens eine Seite ist erforderlich."
                    "empty_deck" -> "Die KI hat eine leere Antwort zurückgegeben."
                    "empty_help" -> "Die KI hat keine Lernhilfe zurückgegeben."
                    "empty_quiz" -> "Die KI hat keine Quizfragen zurückgegeben."
                    "empty_batch_quiz" -> "Die KI hat keine Batch-Quizfragen zurückgegeben."
                    "empty_translation" -> "Die KI hat eine leere Übersetzung zurückgegeben."
                    "no_bricks" -> "Es konnten keine Lern-Bausteine aus der Vorlage erkannt werden."
                    "app_check" -> "Sicherheitsprüfung (App Check) fehlgeschlagen: $detail"
                    else -> detail
                }
            }
        }

        fun buildSheetAnalysisPrompt(
            pageCount: Int,
            existingSubjects: List<String>,
            subjectOverride: String?,
            materialKind: UploadMaterialKind,
            profile: UserProfileConfig = UserProfileConfig(),
            targetLanguageCode: String? = null
        ): String {
            val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
            val langName = languageNameFor(langCode)
            val canDoPrefix = canDoPrefixFor(langCode)
            val sampleSubjects = sampleSubjectsFor(langCode)
            val cleanTargetLang = targetLanguageCode?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

            if (cleanTargetLang != null) {
                val targetLangName = languageNameFor(cleanTargetLang)
                val subjectRule = when {
                    !subjectOverride.isNullOrBlank() ->
                        "You MUST assign this material to the subject \"$subjectOverride\" (subject = \"$subjectOverride\")."
                    else ->
                        "Use the localized name of $targetLangName as \"subject\" in $langName (e.g., \"Spanisch\" / \"Spanish\")."
                }
                val sourceScope = if (pageCount > 1) "all $pageCount uploaded pages" else "the uploaded language worksheet or vocabulary photo"
                val profileInstruction = buildProfileTailoringInstruction(profile)
                return """
Carefully analyze $sourceScope as a $targetLangName language learning unit for a learner whose interface language is $langName.
Profile tailoring: $profileInstruction
Extract 6 to 12 progressive vocabulary, phrase, or grammar bricks from the sheet.

CRITICAL BILINGUAL RULES:
- deckTitle: Short topic title strictly in $langName (max 5 words).
- subject: $subjectRule
- For each brick:
  - targetPhrase: The exact word, expression, or grammar pattern to learn strictly in $targetLangName (preserved authentically!).
  - title: Put the same concise $targetLangName expression here.
  - nativeTranslation: Accurate meaning/translation strictly in $langName.
  - pronunciation: Helpful phonetic hint or IPA/reading guide (or kana/romaji if applicable), or null if obvious.
  - exampleSentence: One natural short example sentence strictly in $targetLangName using the phrase.
  - exampleTranslation: Translation of exampleSentence strictly in $langName.
  - learningGoal: One concise sentence strictly in $langName starting with "$canDoPrefix ..." describing when to use this phrase/rule.
  - difficulty: 1 = foundation, 2 = core, 3 = advanced.
  - orderIndex: Sequential integer starting at 1.
  - brickType: "WORKSHEET" if it is a concrete sheet exercise, otherwise "THEORY".
  - taskContext: Optional concise summary of any concrete exercise strictly in $langName.

Respond exclusively in the defined JSON schema.
""".trimIndent()
            }

            val subjectInstruction = when {
                !subjectOverride.isNullOrBlank() ->
                    "You MUST assign this material to the subject \"$subjectOverride\" (subject = \"$subjectOverride\")."
                existingSubjects.isNotEmpty() ->
                    "Existing user subjects: ${existingSubjects.joinToString(", ")}. If the content matches one of these subjects, reuse its exact name in \"subject\"; only create a new subject name in $langName (e.g. $sampleSubjects) if none fits."
                else ->
                    "Determine the matching school subject or topic area strictly in $langName (e.g. $sampleSubjects)."
            }

            val kindInstruction = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "This is a study/summary sheet. Create knowledge bricks with brickType = \"THEORY\"."
                UploadMaterialKind.WORKSHEET ->
                    "This is a worksheet with exercises or problems. Extract each task area as a practice brick with brickType = \"WORKSHEET\", write learningGoal as \"$canDoPrefix ...\" in $langName, and put a concise summary of the concrete worksheet task in taskContext (in $langName)."
                UploadMaterialKind.MIXED ->
                    "The pages contain both study notes and worksheet tasks. Label theory bricks with brickType = \"THEORY\" and worksheet tasks with brickType = \"WORKSHEET\" (including taskContext in $langName)."
            }

            val profileInstruction = buildProfileTailoringInstruction(profile)
            val sourceScope = if (pageCount > 1) {
                "all $pageCount uploaded pages"
            } else {
                "the uploaded document or photo"
            }

            return """
Carefully analyze $sourceScope as one cohesive topic.
$kindInstruction
Profile tailoring: $profileInstruction
CRITICAL LANGUAGE REQUIREMENT: Write EVERY output text field (deckTitle, subject unless fixed above, every brick.title, every brick.learningGoal starting with "$canDoPrefix ...", and taskContext) 100% strictly in $langName! Even if the uploaded pages are written in a different language, translate and formulate all output text strictly in $langName without mixing languages.
Break the full content across all pages into 6 to 12 logical, progressive learning bricks.

Extraction rules:
1. deckTitle: A short, clear topic title for the whole topic (max 5 words, strictly in $langName).
2. subject: $subjectInstruction
3. bricks: An ordered list of learning bricks from foundation to advanced:
   - title: Short brick name (2 to 5 words, strictly in $langName).
   - learningGoal: One concise sentence strictly in $langName, starting with "$canDoPrefix ...".
   - difficulty: 1 = foundation/basics, 2 = core/application, 3 = advanced/transfer.
   - Distribute difficulty levels (1, 2, and 3) evenly across the bricks so all three tiers are well represented.
   - orderIndex: Sequential integer starting at 1 in a logical learning order.
   - brickType: "THEORY" for concepts/notes or "WORKSHEET" for concrete worksheet exercises.
   - taskContext: Optional (especially for WORKSHEET): brief summary of the specific exercise from the sheet (strictly in $langName).

Respond exclusively in the defined JSON schema, strictly in $langName.
""".trimIndent()
        }

        fun buildLanguageCoursePrompt(
            targetLanguageCode: String,
            cefrLevel: String,
            topicOrFocus: String,
            profile: UserProfileConfig = UserProfileConfig()
        ): String {
            val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
            val uiLangName = languageNameFor(langCode)
            val canDoPrefix = canDoPrefixFor(langCode)
            val targetLangName = languageNameFor(targetLanguageCode)
            // Steps beyond C2 (S8, S9, ...) are generated at C2 difficulty.
            val cleanLevel = CefrLevels.aiLevel(cefrLevel)
            val isAbsoluteBeginner = cleanLevel == "A0"
            val defaultFocus = if (isAbsoluteBeginner) {
                "First steps from zero: pronunciation, greetings, essential words & simple sentences"
            } else {
                "Intensive everyday communication, core patterns & practical dialogues"
            }
            val focusText = topicOrFocus.trim().ifBlank { defaultFocus }
            val profileInstruction = buildProfileTailoringInstruction(profile)

            val levelCurriculumGuidance = if (isAbsoluteBeginner) {
                """
ABSOLUTE BEGINNER (A0 - ZERO PRIOR KNOWLEDGE) CURRICULUM RULES:
- Assume the learner knows ZERO words, ZERO grammar, and NO pronunciation/script rules in $targetLangName!
- Bricks 1–4 (Tier 1 - Pure Foundations): Start at absolute zero with essential greetings, politeness, yes/no, key sounds/spelling patterns, or core survival words (1–3 words per brick). Explain EVERY new sound clearly for a $uiLangName speaker.
- Bricks 5–9 (Tier 2 - Building First Sentences): Introduce simple everyday building blocks (I am / I would like / Where is / numbers / key nouns) and include a short literal word-for-word breakdown inside learningGoal or taskContext strictly in $uiLangName so the learner immediately understands WHY the phrase works.
- Bricks 10–14 (Tier 3 - Guided Intensive Practice): Combine the exact words learned in Bricks 1–9 into realistic short exchanges, polite requests, and guided mini-dialogues. Never jump into unexplained advanced grammar or long complex clauses!
""".trimIndent()
            } else {
                """
INTENSIVE $cleanLevel CURRICULUM PROGRESSION:
- Bricks 1–5 (Tier 1 - Core Vocabulary & Essential Structures): High-frequency expressions, key verbs/patterns, and pronunciation traps for $cleanLevel.
- Bricks 6–10 (Tier 2 - Sentence Patterns & Nuances): Natural sentence builders, register variations, and practical combinations with clear grammar takeaways in $uiLangName.
- Bricks 11–14 (Tier 3 - Intensive Applied Communication): Realistic dialogues, situational drills, and active response tasks combining earlier bricks.
""".trimIndent()
            }

            return """
Create an intensive, deeply structured $targetLangName language learning path (CEFR level: $cleanLevel) focused on "$focusText" for a learner whose interface language is $uiLangName.
Profile tailoring: $profileInstruction
Build 14 progressive, intensive learning bricks designed as a step-by-step guided path (no wall/skipping ahead).

$levelCurriculumGuidance

CRITICAL BILINGUAL RULES:
1. deckTitle: Short, motivating unit title strictly in $uiLangName (max 6 words, e.g., "$targetLangName $cleanLevel: ...").
2. subject: Localized name of $targetLangName strictly in $uiLangName (e.g., "Spanisch", "Englisch", "Spanish", "French").
3. bricks: Exactly 14 ordered bricks progressing smoothly from difficulty 1 (bricks 1–5) to difficulty 2 (bricks 6–10) to difficulty 3 (bricks 11–14):
   - targetPhrase: The key word, phrase, or sentence pattern strictly in $targetLangName.
   - title: Keep identical to targetPhrase (concise phrase/word strictly in $targetLangName).
   - nativeTranslation: Accurate, natural translation strictly in $uiLangName (for A0, include helpful literal gloss in parentheses if different from word order).
   - pronunciation: Clear, learner-friendly phonetic reading guide + syllable stress (plus romaji/kana if Japanese) tailored for a $uiLangName speaker.
   - exampleSentence: One natural, level-appropriate sentence strictly in $targetLangName using targetPhrase (keep very short and simple for A0/A1).
   - exampleTranslation: Clear translation of exampleSentence strictly in $uiLangName.
   - learningGoal: One concise sentence strictly in $uiLangName starting with "$canDoPrefix ..." stating what the learner can say or understand.
   - difficulty: 1 (bricks 1–5), 2 (bricks 6–10), 3 (bricks 11–14).
   - orderIndex: 1 to 14 sequentially.
   - brickType: Use "THEORY" for concept/vocabulary/pattern bricks (9 bricks) and "WORKSHEET" for active sentence-building or mini-dialogue drills (5 bricks, e.g., bricks 4, 7, 10, 13, 14) with a clear beginner-friendly exercise or word-by-word explanation in taskContext strictly in $uiLangName.

Respond exclusively in the defined JSON schema.
""".trimIndent()
        }

        fun buildAppendWorksheetPrompt(
            pageCount: Int,
            deckTitle: String,
            subject: String,
            existingBrickTitles: List<String>,
            materialKind: UploadMaterialKind,
            profile: UserProfileConfig = UserProfileConfig()
        ): String {
            val existingList = if (existingBrickTitles.isEmpty()) {
                "None yet."
            } else {
                existingBrickTitles.joinToString("; ")
            }
            val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
            val langName = languageNameFor(langCode)
            val canDoPrefix = canDoPrefixFor(langCode)
            val kindHint = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "These are supplementary study notes (brickType = \"THEORY\")."
                UploadMaterialKind.WORKSHEET ->
                    "This is a worksheet with practice problems (brickType = \"WORKSHEET\"). Extract each task/task group as a practice brick and summarize each problem in taskContext."
                UploadMaterialKind.MIXED ->
                    "The pages contain both study notes and worksheet tasks. Use brickType = \"THEORY\" for theory and \"WORKSHEET\" for exercises (with taskContext)."
            }
            val profileInstruction = buildProfileTailoringInstruction(profile)
            val pagesPhrase = if (pageCount > 1) "$pageCount new pages" else "one new page"

            return """
The user is extending the existing topic "$deckTitle" (Subject: $subject) with $pagesPhrase.
$kindHint
Profile tailoring: $profileInstruction
CRITICAL LANGUAGE REQUIREMENT: Write all new bricks (title, learningGoal starting with "$canDoPrefix ...", and taskContext) 100% strictly in $langName! Even if the uploaded pages are in another language, output strictly in $langName without mixing languages.

Already existing bricks in this topic: $existingList

Task:
Extract 2 to 8 new, complementary learning or practice bricks from the uploaded pages. Avoid exact duplicates of existing bricks unless the new pages provide distinct new tasks.
- deckTitle: "$deckTitle"
- subject: "$subject"
- bricks: New bricks strictly in $langName with orderIndex starting at 1, brickType ("WORKSHEET" or "THEORY"), and taskContext (strictly in $langName, if applicable).

Respond exclusively in the defined JSON schema, strictly in $langName.
""".trimIndent()
        }

        private fun buildProfileTailoringInstruction(profile: UserProfileConfig): String {
            val gradeHint = if (profile.role == UserRole.STUDENT) {
                profile.gradeLevel.takeIf { it.isNotBlank() }?.let {
                    "Grade / level: $it."
                }.orEmpty()
            } else {
                ""
            }
            val roleHint = when (profile.role) {
                UserRole.STUDENT, UserRole.ADMIN -> when (profile.focusMode) {
                    LearningFocusMode.BALANCED ->
                        "Student profile: Write clearly, encouragingly, and use relatable everyday examples."
                    LearningFocusMode.EXAM_PREP ->
                        "Student profile (Exam Prep): Focus on exam-relevant core points, crisp definitions, and common test pitfalls."
                    LearningFocusMode.STEP_BY_STEP ->
                        "Student profile (Step by Step): Explain in small, accessible steps without assuming prior knowledge."
                }
                UserRole.TEACHER -> when (profile.focusMode) {
                    LearningFocusMode.BALANCED ->
                        "Teacher profile: Structure pedagogically for classroom instruction, highlighting competencies and typical student misconceptions."
                    LearningFocusMode.EXAM_PREP ->
                        "Teacher profile (Exam Prep): Emphasize testable competencies, grading criteria, and frequent student errors."
                    LearningFocusMode.STEP_BY_STEP ->
                        "Teacher profile (Scaffolding & Differentiation): Build step-by-step progression from foundation to transfer."
                }
                UserRole.LANGUAGE_LEARNER -> when (profile.focusMode) {
                    LearningFocusMode.BALANCED ->
                        "Language learner profile: Teach with zero-assumption clarity, natural spoken examples, clear pronunciation cues, and literal word-order hints."
                    LearningFocusMode.EXAM_PREP ->
                        "Language learner profile (Intensive Drill): Focus on active recall, accurate phrasing, common false friends, and crisp grammar checks."
                    LearningFocusMode.STEP_BY_STEP ->
                        "Language learner profile (Absolute Beginner Step-by-Step): Explain from absolute scratch in tiny digestible steps without assuming any prior grammar or vocabulary."
                }
            }
            return listOf(roleHint, gradeHint).filter { it.isNotBlank() }.joinToString(" ")
        }
    }

    private val deckSchema = Schema.obj(
        properties = mapOf(
            "deckTitle" to Schema.string(description = "Short topic title in the requested output language"),
            "subject" to Schema.string(description = "School subject or domain in the requested output language"),
            "bricks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short brick name in the requested output language (or target language phrase if language deck)"),
                        "learningGoal" to Schema.string(description = "Can-do learning goal statement in the requested output language"),
                        "difficulty" to Schema.integer(description = "Difficulty tier 1 (foundation), 2 (intermediate), or 3 (advanced)"),
                        "orderIndex" to Schema.integer(description = "Didactic sequence order starting at 1"),
                        "brickType" to Schema.enumeration(
                            values = listOf("THEORY", "WORKSHEET"),
                            description = "THEORY for study notes, WORKSHEET for practice tasks"
                        ),
                        "taskContext" to Schema.string(
                            description = "Concrete exercise prompt from the worksheet in the requested output language",
                            nullable = true
                        ),
                        "targetPhrase" to Schema.string(
                            description = "Target-language word, phrase, or grammar pattern when generating/scanning language learning decks",
                            nullable = true
                        ),
                        "nativeTranslation" to Schema.string(
                            description = "Meaning of targetPhrase in the user's interface language",
                            nullable = true
                        ),
                        "pronunciation" to Schema.string(
                            description = "Concise pronunciation or phonetic guide for targetPhrase",
                            nullable = true
                        ),
                        "exampleSentence" to Schema.string(
                            description = "Natural example sentence in the target language",
                            nullable = true
                        ),
                        "exampleTranslation" to Schema.string(
                            description = "Translation of exampleSentence in the user's interface language",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf(
                        "taskContext",
                        "targetPhrase",
                        "nativeTranslation",
                        "pronunciation",
                        "exampleSentence",
                        "exampleTranslation"
                    )
                ),
                description = "Ordered list of extracted learning bricks"
            )
        )
    )

    private val helpSchema = Schema.obj(
        properties = mapOf(
            "explanation" to Schema.string(description = "Deep, clear step-by-step or word-by-word explanation in 4-6 sentences in the requested language"),
            "concreteExample" to Schema.string(description = "Worked practice example, mini-dialogue, or solved sample problem in the requested language"),
            "commonMistake" to Schema.string(description = "Typical pitfall, misconception, or false friend to avoid in the requested language"),
            "mnemonic" to Schema.string(description = "Memorable mnemonic or rule of thumb in the requested language")
        ),
        optionalProperties = listOf("concreteExample", "commonMistake")
    )

    private val quizQuestionSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = listOf("MULTIPLE_CHOICE", "ORDER_TILES", "TYPED_ANSWER"),
                description = "Challenge format: MULTIPLE_CHOICE, ORDER_TILES, or TYPED_ANSWER"
            ),
            "question" to Schema.string(description = "Precise, demanding task prompt in the requested language"),
            "options" to Schema.array(
                items = Schema.string(),
                description = "4 plausible answer choices for MULTIPLE_CHOICE (empty array for ORDER_TILES / TYPED_ANSWER)"
            ),
            "correctIndex" to Schema.integer(description = "0-based index of the correct answer for MULTIPLE_CHOICE (0 otherwise)"),
            "orderedTokens" to Schema.array(
                items = Schema.string(),
                description = "Exact ordered sequence of 4 to 8 words/phrases/steps for ORDER_TILES (empty array otherwise)"
            ),
            "acceptedAnswers" to Schema.array(
                items = Schema.string(),
                description = "1 to 3 valid short exact answers for TYPED_ANSWER (empty array otherwise)"
            ),
            "hint" to Schema.string(
                description = "Optional brief clue for TYPED_ANSWER or ORDER_TILES without giving away the answer",
                nullable = true
            ),
            "feedback" to Schema.string(description = "Clear 1-2 sentence explanation of why the answer is correct, in the requested language")
        ),
        optionalProperties = listOf("orderedTokens", "acceptedAnswers", "hint")
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "quizQuestions" to Schema.array(
                items = quizQuestionSchema,
                description = "4 to 5 varied, challenging tasks mixing MULTIPLE_CHOICE, ORDER_TILES, and TYPED_ANSWER"
            )
        )
    )

    private val batchQuizSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "orderIndex" to Schema.integer(description = "orderIndex of the matching brick"),
                        "quizQuestions" to Schema.array(
                            items = quizQuestionSchema,
                            description = "Exactly 4 varied, challenging tasks for this brick mixing MULTIPLE_CHOICE, ORDER_TILES, and TYPED_ANSWER"
                        )
                    )
                ),
                description = "Varied multi-format challenges per brick"
            )
        )
    )

    private val deckTranslationSchema = Schema.obj(
        properties = mapOf(
            "deckTitle" to Schema.string(description = "Translated topic title in the target language"),
            "subject" to Schema.string(description = "Translated subject name in the target language"),
            "bricks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "brickId" to Schema.integer(description = "Original brickId unchanged"),
                        "title" to Schema.string(description = "Translated brick title in the target language (keep foreign targetPhrase unchanged for language bricks)"),
                        "learningGoal" to Schema.string(description = "Translated can-do learning goal in the target language"),
                        "taskContext" to Schema.string(
                            description = "Translated taskContext in the target language, or null if absent",
                            nullable = true
                        ),
                        "nativeTranslation" to Schema.string(
                            description = "Translated meaning of the foreign phrase in the target UI language, or null",
                            nullable = true
                        ),
                        "exampleTranslation" to Schema.string(
                            description = "Translated meaning of the example sentence in the target UI language, or null",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf("taskContext", "nativeTranslation", "exampleTranslation")
                ),
                description = "Translated bricks preserving every brickId"
            )
        )
    )

    private fun deckConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = deckSchema
        temperature = 0.2f
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun helpConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = helpSchema
        temperature = 0.3f
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun quizConfig(level: ThinkingLevel, maxTokens: Int = 6144) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = quizSchema
        temperature = 0.25f
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun batchQuizConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = batchQuizSchema
        temperature = 0.25f
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun translationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = deckTranslationSchema
        temperature = 0.1f
        maxOutputTokens = 6144
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryDeckModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = deckConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDeckModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = deckConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryHelpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = helpConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackHelpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = helpConfig(ThinkingLevel.LOW)
        )
    }

    private val primaryQuizModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quizConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackQuizModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW)
        )
    }

    private val primaryBatchQuizModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = batchQuizConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackBatchQuizModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = batchQuizConfig(ThinkingLevel.LOW)
        )
    }

    private val primaryTranslationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = translationConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fallbackTranslationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = translationConfig(ThinkingLevel.LOW)
        )
    }

    private fun isTransientOrMalformedOutputFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is JSONException || e is UnknownException) {
            return true
        }
        val combined = listOfNotNull(e.message, e.cause?.message).joinToString(" ").lowercase()
        if ("app check" in combined || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combined)) {
            return false
        }
        if ("eof" in combined || "unexpected" in combined) {
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combined) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combined }
        }
        return false
    }

    private fun formatErrorMessage(e: Exception, appLanguage: String): String {
        val messages = generateSequence<Throwable>(e) { it.cause }
            .take(4)
            .mapNotNull { t ->
                t.localizedMessage?.trim()?.takeIf { it.isNotBlank() }
                    ?: t::class.simpleName
            }
            .distinct()
            .toList()
        val raw = messages.joinToString(" → ")
        val lower = raw.lowercase()
        return if ("app check" in lower || "appcheck" in lower || "attestation" in lower || "recaptcha" in lower) {
            Log.e(TAG, "App Check attestation failed: $raw")
            localizedAiError(appLanguage, "app_check", raw)
        } else {
            raw
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        appLanguage: String,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientOrMalformedOutputFailure(e)) {
                throw IllegalStateException(formatErrorMessage(e, appLanguage), e)
            }
            Log.w(TAG, "Primary model failed (${formatErrorMessage(e, appLanguage)}); falling back to $FALLBACK_MODEL", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(formatErrorMessage(e, appLanguage), e)
        }
    }

    suspend fun analyzeStudyMaterials(
        inputs: List<MultimodalInput>,
        existingSubjects: List<String>,
        subjectOverride: String?,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig(),
        targetLanguageCode: String? = null,
        targetLanguageLevel: String? = null
    ): ParsedStudyDeck {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        require(inputs.isNotEmpty()) { localizedAiError(langCode, "min_page") }

        val prompt = buildMultimodalContent(
            inputs = inputs,
            promptText = buildSheetAnalysisPrompt(
                pageCount = inputs.size,
                existingSubjects = existingSubjects,
                subjectOverride = subjectOverride,
                materialKind = materialKind,
                profile = profile,
                targetLanguageCode = targetLanguageCode
            )
        )

        val parsed = executeDeckAnalysis(prompt, subjectOverride, materialKind, langCode)
        val cleanTarget = targetLanguageCode?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        return if (cleanTarget != null) {
            parsed.copy(
                deckKind = "LANGUAGE",
                targetLanguage = cleanTarget,
                // Never blank: a language deck without a level is invisible to
                // the CEFR step UI and can never trigger an automatic level-up.
                // The caller (upload sheet) preselects a level; A0 is the safe
                // default when none was chosen.
                languageLevel = targetLanguageLevel?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: "A0"
            )
        } else {
            parsed
        }
    }

    suspend fun generateLanguageCourse(
        targetLanguageCode: String,
        cefrLevel: String,
        topicOrFocus: String,
        profile: UserProfileConfig = UserProfileConfig()
    ): ParsedStudyDeck {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val cleanTarget = targetLanguageCode.trim().lowercase().ifBlank { "en" }
        val cleanLevel = cefrLevel.trim().uppercase().ifBlank { "A0" }
        val prompt = content {
            text(
                buildLanguageCoursePrompt(
                    targetLanguageCode = cleanTarget,
                    cefrLevel = cleanLevel,
                    topicOrFocus = topicOrFocus,
                    profile = profile
                )
            )
        }
        return executeDeckAnalysis(
            prompt = prompt,
            subjectOverride = null,
            fallbackMaterialKind = UploadMaterialKind.THEORY_SHEET,
            appLanguage = langCode
        ).copy(
            deckKind = "LANGUAGE",
            targetLanguage = cleanTarget,
            languageLevel = cleanLevel
        )
    }

    suspend fun analyzeMaterialsForExistingDeck(
        inputs: List<MultimodalInput>,
        deckTitle: String,
        subject: String,
        existingBrickTitles: List<String>,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig()
    ): List<ParsedBrick> {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        require(inputs.isNotEmpty()) { localizedAiError(langCode, "min_page") }

        val prompt = buildMultimodalContent(
            inputs = inputs,
            promptText = buildAppendWorksheetPrompt(
                pageCount = inputs.size,
                deckTitle = deckTitle,
                subject = subject,
                existingBrickTitles = existingBrickTitles,
                materialKind = materialKind,
                profile = profile
            )
        )

        return executeDeckAnalysis(
            prompt = prompt,
            subjectOverride = subject,
            fallbackMaterialKind = materialKind,
            appLanguage = langCode
        ).bricks
    }

    private fun buildMultimodalContent(
        inputs: List<MultimodalInput>,
        promptText: String
    ): Content = content {
        inputs.forEachIndexed { idx, input ->
            if (inputs.size > 1) {
                text("Page ${idx + 1}:")
            }
            when (input) {
                is MultimodalInput.ImageBitmap -> image(input.bitmap)
                is MultimodalInput.DocumentBytes -> inlineData(input.bytes, input.mimeType)
            }
        }
        text(promptText)
    }

    private suspend fun executeDeckAnalysis(
        prompt: Content,
        subjectOverride: String?,
        fallbackMaterialKind: UploadMaterialKind,
        appLanguage: String
    ): ParsedStudyDeck = runWithFallback(
        primary = primaryDeckModel,
        fallback = fallbackDeckModel,
        appLanguage = appLanguage
    ) { model ->
        val response = model.generateContent(prompt)
        val jsonString = response.text.orEmpty()
        if (jsonString.isBlank()) {
            throw IllegalStateException(localizedAiError(appLanguage, "empty_deck"))
        }
        parseDeckJson(jsonString, subjectOverride, fallbackMaterialKind, appLanguage)
    }

    suspend fun generateBrickHelp(
        deckTitle: String,
        subject: String,
        brickTitle: String,
        learningGoal: String,
        brickType: BrickType,
        taskContext: String?,
        profile: UserProfileConfig = UserProfileConfig(),
        targetLanguageCode: String = "",
        targetPhrase: String? = null,
        nativeTranslation: String? = null,
        exampleSentence: String? = null
    ): BrickHelpContent {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val cleanTargetLang = targetLanguageCode.trim().lowercase().takeIf { it.isNotBlank() }
        val worksheetBlock = if (brickType == BrickType.WORKSHEET) {
            val contextDetail = taskContext?.takeIf { it.isNotBlank() } ?: learningGoal
            """
Note: This is a practice brick from a worksheet.
Task / Context: $contextDetail
In "explanation", give a clear step-by-step approach for solving this problem (without only giving the final answer). In "mnemonic", name the key rule or common mistake strictly in $langName.
""".trimIndent()
        } else {
            ""
        }

        val languageCoachBlock = if (cleanTargetLang != null && !targetPhrase.isNullOrBlank()) {
            val tName = languageNameFor(cleanTargetLang)
            """
Language learning brick (Target language: $tName):
- Expression/Pattern ($tName): $targetPhrase
- Meaning ($langName): ${nativeTranslation ?: learningGoal}
${exampleSentence?.let { "- Example ($tName): $it" }.orEmpty()}
Teach like to a beginner who may have zero prior knowledge: in "explanation", give a clear word-by-word breakdown, explain when/how to say it, and note pronunciation/sound tips strictly in $langName (quoting short $tName words only where helpful). In "mnemonic", give a vivid sound/word memory hook in $langName.
""".trimIndent()
        } else {
            ""
        }

        val personaIntro = if (profile.role == UserRole.TEACHER) {
            "You are an experienced subject didactics expert supporting a teacher with lesson preparation."
        } else {
            "You are a patient, encouraging study coach."
        }
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val mnemonicInstruction = if (profile.role == UserRole.TEACHER) {
            "2. mnemonic: A concise teaching tip, common student misconception, or memorable board rule, written strictly in $langName."
        } else {
            "2. mnemonic: A creative memory hook, rule of thumb, or typical pitfall, written strictly in $langName."
        }

        val languageStrictness = if (cleanTargetLang != null) {
            "CRITICAL LANGUAGE REQUIREMENT: Write all explanatory prose in \"explanation\" and \"mnemonic\" strictly in $langName, quoting the $targetPhrase expression in ${languageNameFor(cleanTargetLang)} where needed."
        } else {
            "CRITICAL LANGUAGE REQUIREMENT: Write BOTH \"explanation\" and \"mnemonic\" 100% strictly in $langName! Even if the brick or topic title below contains terms from another language, translate and write your entire output strictly in $langName without mixing languages."
        }

        val promptContent: Content = content {
            text(
                """
$personaIntro
$profileInstruction
$languageStrictness

Topic: "$deckTitle" (Subject: $subject)
Brick: $brickTitle
Learning goal: $learningGoal
$worksheetBlock
$languageCoachBlock

Return the defined JSON schema strictly in $langName:
1. explanation: A thorough, accessible step-by-step or word-by-word explanation (4 to 6 sentences) strictly in $langName.
2. concreteExample: A concrete worked example, mini-dialogue, or solved practice case showing the concept in action.
3. commonMistake: One typical mistake, misconception, or false friend learners fall into and how to avoid it, strictly in $langName.
$mnemonicInstruction
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryHelpModel,
            fallback = fallbackHelpModel,
            appLanguage = langCode
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException(localizedAiError(langCode, "empty_help"))
            }
            BrickHelpContent.fromJsonString(
                jsonStr = jsonString,
                fallbackLang = langCode,
                defaultVersion = BrickHelpContent.CURRENT_HELP_VERSION
            ).copy(lang = langCode, version = BrickHelpContent.CURRENT_HELP_VERSION)
        }
    }

    suspend fun generateBrickQuiz(
        deckTitle: String,
        subject: String,
        brickTitle: String,
        learningGoal: String,
        brickType: BrickType,
        taskContext: String?,
        profile: UserProfileConfig = UserProfileConfig(),
        targetLanguageCode: String = "",
        targetPhrase: String? = null,
        nativeTranslation: String? = null,
        exampleSentence: String? = null
    ): BrickQuizSet {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val cleanTargetLang = targetLanguageCode.trim().lowercase().takeIf { it.isNotBlank() }
        val contextLine = if (brickType == BrickType.WORKSHEET && !taskContext.isNullOrBlank()) {
            "Worksheet task: $taskContext\n"
        } else {
            ""
        }

        val promptText = if (cleanTargetLang != null && !targetPhrase.isNullOrBlank()) {
            val targetName = languageNameFor(cleanTargetLang)
            """
Create 5 varied, genuinely challenging active-recall tasks for a learner studying $targetName (UI language: $langName).
Stay anchored in what this brick teaches, while demanding real understanding, transfer, and active production (NOT trivial 1-click guesswork):
- $targetName phrase: "$targetPhrase"
- Meaning ($langName): "${nativeTranslation ?: learningGoal}"
${exampleSentence?.let { "- Example: \"$it\"" }.orEmpty()}
${contextLine}Profile tailoring: $profileInstruction

Include a balanced mix of ALL 3 question types in quizQuestions:
1. MULTIPLE_CHOICE (Transfer / Situational usage): A realistic situation or dialogue gap with 4 plausible $targetName or $langName options where distractors reflect real confusions.
2. ORDER_TILES (Sentence / Phrase Assembly): Put 4 to 7 sequential $targetName words/tokens in `orderedTokens` so the learner must reconstruct a meaningful phrase or sentence (set `options` = [], `correctIndex` = 0).
3. MULTIPLE_CHOICE (Error Spotting / Nuance): Ask which option contains an error, wrong register, or false friend (4 plausible options).
4. TYPED_ANSWER (Active Recall without choices): Ask the learner to type the $targetName word/phrase or missing gap word from memory! Provide 1–3 valid variants in `acceptedAnswers` and a brief clue in `hint` (set `options` = [], `correctIndex` = 0).
5. TYPED_ANSWER or MULTIPLE_CHOICE (Deep Application): A second active production or contrasting usage challenge.

Keep all instructions, hints, and feedback strictly in $langName.

STRICT VALIDITY RULES (a quiz violating them is discarded and regenerated):
- MULTIPLE_CHOICE: `correctIndex` MUST be an integer in 0..options.size-1 pointing exactly at the correct option; all options must be pairwise distinct, non-empty strings.
- ORDER_TILES and TYPED_ANSWER: `options` must be [] and `correctIndex` must be 0.
- No blank fields, no "null" placeholders, no duplicated questions; at least 3 valid questions in total.
""".trimIndent()
        } else {
            """
Create 5 varied, genuinely challenging tasks strictly in $langName for this study brick.
CRITICAL LANGUAGE REQUIREMENT: Every question, option, token, accepted answer, hint, and feedback MUST be written 100% strictly in $langName without mixing languages!
Avoid shallow definition-recall questions; demand transfer, application, error spotting, ordering, and active recall!

Brick: "$brickTitle" (Topic: "$deckTitle", Subject: $subject)
Profile tailoring: $profileInstruction
Learning goal: $learningGoal
${contextLine}Include ALL 3 question types in quizQuestions:
1. MULTIPLE_CHOICE (Applied Scenario): A realistic problem or transfer case with 4 plausible options (no obvious wrong choices).
2. ORDER_TILES (Step Sequence / Logic / Derivation): Put 4 to 7 ordered steps, stages, or formula parts in `orderedTokens` that the learner must put into exact logical sequence (set `options` = [], `correctIndex` = 0).
3. MULTIPLE_CHOICE (Error Spotting / Misconception): Ask which statement or solution step contains a subtle error or why a common misconception fails.
4. TYPED_ANSWER (Active Recall without choices): Ask for a concise term, result, value, or missing keyword the learner must type themselves (`acceptedAnswers`: 1–3 valid short answers, `hint`: brief clue, `options` = [], `correctIndex` = 0).
5. MULTIPLE_CHOICE or TYPED_ANSWER (Synthesis): Combine the concept with a second step or edge case.

STRICT VALIDITY RULES (a quiz violating them is discarded and regenerated):
- MULTIPLE_CHOICE: `correctIndex` MUST be an integer in 0..options.size-1 pointing exactly at the correct option; all options must be pairwise distinct, non-empty strings.
- ORDER_TILES and TYPED_ANSWER: `options` must be [] and `correctIndex` must be 0.
- No blank fields, no "null" placeholders, no duplicated questions; at least 3 valid questions in total.
""".trimIndent()
        }

        val promptContent: Content = content { text(promptText) }

        return runWithFallback(
            primary = primaryQuizModel,
            fallback = fallbackQuizModel,
            appLanguage = langCode
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException(localizedAiError(langCode, "empty_quiz"))
            }
            BrickQuizSet.fromJsonString(
                jsonStr = jsonString,
                fallbackLang = langCode,
                defaultVersion = BrickQuizSet.CURRENT_QUIZ_VERSION
            ).copy(lang = langCode, version = BrickQuizSet.CURRENT_QUIZ_VERSION)
        }
    }

    suspend fun generateBatchDeckQuizzes(
        deckTitle: String,
        subject: String,
        bricks: List<BrickQuizInput>,
        profile: UserProfileConfig = UserProfileConfig(),
        targetLanguageCode: String = ""
    ): Map<Long, BrickQuizSet> {
        if (bricks.isEmpty()) return emptyMap()
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val cleanTargetLang = targetLanguageCode.trim().lowercase().takeIf { it.isNotBlank() }
        val bricksSummary = bricks.joinToString("\n") { b ->
            val langExtra = if (!b.targetPhrase.isNullOrBlank()) {
                " | Target phrase: ${b.targetPhrase} | Meaning: ${b.nativeTranslation.orEmpty()}"
            } else {
                ""
            }
            val extra = if (b.brickType == BrickType.WORKSHEET && !b.taskContext.isNullOrBlank()) {
                " | Worksheet task: ${b.taskContext}"
            } else {
                ""
            }
            "- orderIndex=${b.orderIndex}: ${b.title} (${b.learningGoal}$langExtra$extra)"
        }

        val languageRule = if (cleanTargetLang != null) {
            val targetName = languageNameFor(cleanTargetLang)
            "This is a $targetName language course for a $langName speaker. Write all instructions, hints, and feedback strictly in $langName, testing authentic $targetName usage, sentence construction, and active recall."
        } else {
            "CRITICAL LANGUAGE REQUIREMENT: Every question, option, token, accepted answer, hint, and feedback MUST be written strictly in $langName without mixing languages."
        }

        val promptContent: Content = content {
            text(
                """
For each of the following learning bricks in the topic "$deckTitle" (Subject: $subject), generate exactly 4 varied, challenging tasks — NOT just shallow multiple choice!
$languageRule
Profile tailoring: $profileInstruction
$bricksSummary

Each brick MUST include this 4-task mix in quizQuestions:
1. MULTIPLE_CHOICE (Transfer / Context, 4 plausible options)
2. ORDER_TILES (Sentence building or logical step ordering, 4–6 items in `orderedTokens`, `options` = [], `correctIndex` = 0)
3. MULTIPLE_CHOICE (Error spotting / subtle contrast, 4 plausible options)
4. TYPED_ANSWER (Active recall where learner types a short word/phrase/answer without options, 1–3 variants in `acceptedAnswers`, optional `hint`, `options` = [], `correctIndex` = 0)

STRICT VALIDITY RULES (a quiz violating them is discarded and regenerated):
- MULTIPLE_CHOICE: `correctIndex` MUST be an integer in 0..options.size-1 pointing exactly at the correct option; all options must be pairwise distinct, non-empty strings.
- ORDER_TILES and TYPED_ANSWER: `options` must be [] and `correctIndex` must be 0.
- No blank fields, no "null" placeholders, no duplicated questions; every brick needs at least 3 valid questions.

Return the defined JSON schema with matching orderIndex and quizQuestions.
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryBatchQuizModel,
            fallback = fallbackBatchQuizModel,
            appLanguage = langCode
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException(localizedAiError(langCode, "empty_batch_quiz"))
            }
            val root = JSONObject(jsonString)
            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val byOrder = bricks.associateBy { it.orderIndex }
            val result = mutableMapOf<Long, BrickQuizSet>()
            for (i in 0 until itemsArr.length()) {
                val itemObj = itemsArr.getJSONObject(i)
                val orderIdx = itemObj.optInt("orderIndex", -1)
                val targetBrick = byOrder[orderIdx] ?: continue
                val quizArr = itemObj.optJSONArray("quizQuestions") ?: continue
                val questions = BrickQuizSet.parseQuizArray(quizArr)
                if (questions.isNotEmpty()) {
                    result[targetBrick.brickId] = BrickQuizSet(
                        questions = questions,
                        lang = langCode,
                        version = BrickQuizSet.CURRENT_QUIZ_VERSION
                    )
                }
            }
            result
        }
    }

    suspend fun translateStudyDeck(
        deckTitle: String,
        subject: String,
        bricks: List<BrickTranslationInput>,
        targetLang: String,
        courseTargetLanguage: String = ""
    ): TranslatedStudyDeck {
        val langCode = targetLang.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val canDoPrefix = canDoPrefixFor(langCode)
        val isLanguageCourse = courseTargetLanguage.isNotBlank()
        val bricksPayload = JSONArray().apply {
            bricks.forEach { b ->
                put(
                    JSONObject().apply {
                        put("brickId", b.brickId)
                        put("title", b.title)
                        put("learningGoal", b.learningGoal)
                        if (!b.taskContext.isNullOrBlank()) {
                            put("taskContext", b.taskContext)
                        }
                        if (!b.targetPhrase.isNullOrBlank()) {
                            put("targetPhrase", b.targetPhrase)
                        }
                        if (!b.nativeTranslation.isNullOrBlank()) {
                            put("nativeTranslation", b.nativeTranslation)
                        }
                        if (!b.exampleTranslation.isNullOrBlank()) {
                            put("exampleTranslation", b.exampleTranslation)
                        }
                    }
                )
            }
        }.toString()

        val languageCourseRule = if (isLanguageCourse) {
            val studiedName = languageNameFor(courseTargetLanguage)
            "- IMPORTANT: This is a $studiedName language deck! Keep targetPhrase / title in $studiedName UNCHANGED; only translate deckTitle, subject, learningGoal, taskContext, nativeTranslation, and exampleTranslation into $langName."
        } else {
            "- Output EVERY translated field (deckTitle, subject, brick.title, brick.learningGoal, brick.taskContext) 100% strictly in $langName."
        }

        val promptContent: Content = content {
            text(
                """
Translate this study deck header and all of its bricks faithfully into $langName.
CRITICAL LANGUAGE REQUIREMENT:
$languageCourseRule
- If a field is already written in $langName, preserve or refine it cleanly into natural $langName so there is zero language mixing.
- Every translated learningGoal MUST begin with "$canDoPrefix ".
- Keep every numeric brickId exactly unchanged.
- Keep technical terms accurate for the school subject.

Input JSON:
deckTitle: "$deckTitle"
subject: "$subject"
bricks: $bricksPayload
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryTranslationModel,
            fallback = fallbackTranslationModel,
            appLanguage = langCode
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException(localizedAiError(langCode, "empty_translation"))
            }
            val root = JSONObject(jsonString)
            val translatedTitle = root.optString("deckTitle", deckTitle).trim().ifBlank { deckTitle }
            val translatedSubject = root.optString("subject", subject).trim().ifBlank { subject }
            val itemsArr = root.optJSONArray("bricks") ?: JSONArray()
            val translatedBricks = (0 until itemsArr.length()).mapNotNull { i ->
                val obj = itemsArr.optJSONObject(i) ?: return@mapNotNull null
                val brickId = obj.optLong("brickId", -1L)
                if (brickId <= 0L) return@mapNotNull null
                val rawGoal = obj.optString("learningGoal", "").trim()
                val formattedGoal = formatCanDoGoal(rawGoal, canDoPrefix)
                val taskContext = obj.optString("taskContext", "").trim().takeIf {
                    it.isNotBlank() && it != "null"
                }
                val nativeTranslation = obj.optString("nativeTranslation", "").trim().takeIf {
                    it.isNotBlank() && it != "null"
                }
                val exampleTranslation = obj.optString("exampleTranslation", "").trim().takeIf {
                    it.isNotBlank() && it != "null"
                }
                TranslatedBrickItem(
                    brickId = brickId,
                    title = obj.optString("title", "").trim(),
                    learningGoal = formattedGoal,
                    taskContext = taskContext,
                    nativeTranslation = nativeTranslation,
                    exampleTranslation = exampleTranslation
                )
            }
            TranslatedStudyDeck(
                deckTitle = translatedTitle,
                subject = translatedSubject,
                bricks = translatedBricks
            )
        }
    }

    private fun formatCanDoGoal(rawGoal: String, expectedPrefix: String): String {
        val clean = rawGoal.trim()
        if (clean.isBlank()) return ""
        val hasExpectedPrefix = clean.startsWith(expectedPrefix, ignoreCase = true)
        return if (hasExpectedPrefix) {
            clean
        } else {
            // Strip any foreign prefix if translation missed converting it
            val stripped = listOf("Ich kann ", "I can ", "Je peux ", "Puedo ")
                .firstOrNull { clean.startsWith(it, ignoreCase = true) }
                ?.let { clean.substring(it.length).trimStart() }
                ?: clean
            "$expectedPrefix $stripped"
        }
    }

    private fun parseDeckJson(
        jsonStr: String,
        subjectOverride: String?,
        fallbackMaterialKind: UploadMaterialKind,
        appLanguage: String = "de"
    ): ParsedStudyDeck {
        val json = JSONObject(jsonStr)
        val deckTitle = json.getString("deckTitle").trim().ifBlank { defaultDeckTitleFor(appLanguage) }
        val rawSubject = json.optString("subject", defaultSubjectFor(appLanguage))
            .trim()
            .ifBlank { defaultSubjectFor(appLanguage) }
        val finalSubject = subjectOverride?.trim()?.takeIf { it.isNotBlank() } ?: rawSubject
        val bricksArray = json.getJSONArray("bricks")
        val defaultType = if (fallbackMaterialKind == UploadMaterialKind.WORKSHEET) {
            BrickType.WORKSHEET
        } else {
            BrickType.THEORY
        }
        val expectedPrefix = canDoPrefixFor(appLanguage)
        val bricks = (0 until bricksArray.length()).map { idx ->
            val obj = bricksArray.getJSONObject(idx)
            val rawGoal = obj.getString("learningGoal").trim()
            val formattedGoal = formatCanDoGoal(rawGoal, expectedPrefix)
            val rawType = obj.optString("brickType", defaultType.name)
            val parsedType = runCatching { BrickType.valueOf(rawType) }.getOrDefault(defaultType)
            val taskContext = obj.optString("taskContext", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val targetPhrase = obj.optString("targetPhrase", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val nativeTranslation = obj.optString("nativeTranslation", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val pronunciation = obj.optString("pronunciation", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val exampleSentence = obj.optString("exampleSentence", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val exampleTranslation = obj.optString("exampleTranslation", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            val rawTitle = obj.getString("title").trim()
            ParsedBrick(
                title = targetPhrase ?: rawTitle,
                learningGoal = formattedGoal,
                difficulty = obj.optInt("difficulty", 1).coerceIn(1, 3),
                orderIndex = obj.optInt("orderIndex", idx + 1),
                brickType = parsedType,
                taskContext = taskContext,
                targetPhrase = targetPhrase,
                nativeTranslation = nativeTranslation,
                pronunciation = pronunciation,
                exampleSentence = exampleSentence,
                exampleTranslation = exampleTranslation
            )
        }.sortedBy { it.orderIndex }

        if (bricks.isEmpty()) {
            throw IllegalStateException(localizedAiError(appLanguage, "no_bricks"))
        }

        return ParsedStudyDeck(
            deckTitle = deckTitle,
            subject = finalSubject,
            bricks = bricks
        )
    }
}
