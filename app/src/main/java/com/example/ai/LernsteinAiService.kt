package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.BrickType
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
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    val taskContext: String? = null
)

data class ParsedStudyDeck(
    val deckTitle: String,
    val subject: String,
    val bricks: List<ParsedBrick>
)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val feedback: String
)

data class BrickHelpContent(
    val explanation: String,
    val mnemonic: String,
    val lang: String = "de"
) {
    fun toJsonString(): String = JSONObject().apply {
        put("explanation", explanation)
        put("mnemonic", mnemonic)
        put("lang", lang)
    }.toString()

    companion object {
        fun fromJsonString(jsonStr: String, fallbackLang: String = "de"): BrickHelpContent {
            val json = JSONObject(jsonStr)
            return BrickHelpContent(
                explanation = json.getString("explanation"),
                mnemonic = json.getString("mnemonic"),
                lang = json.optString("lang", fallbackLang).ifBlank { fallbackLang }
            )
        }
    }
}

data class BrickQuizSet(
    val questions: List<QuizQuestion>,
    val lang: String = "de"
) {
    fun toJsonString(): String = JSONObject().apply {
        val quizArray = JSONArray()
        questions.forEach { q ->
            quizArray.put(
                JSONObject().apply {
                    put("question", q.question)
                    put("options", JSONArray(q.options))
                    put("correctIndex", q.correctIndex)
                    put("feedback", q.feedback)
                }
            )
        }
        put("quizQuestions", quizArray)
        put("lang", lang)
    }.toString()

    companion object {
        fun fromJsonString(jsonStr: String, fallbackLang: String = "de"): BrickQuizSet {
            val json = JSONObject(jsonStr)
            val quizArr = json.optJSONArray("quizQuestions") ?: JSONArray()
            val questions = parseQuizArray(quizArr)
            if (questions.isEmpty()) {
                throw IllegalStateException("Keine Quizfragen gefunden.")
            }
            return BrickQuizSet(
                questions = questions,
                lang = json.optString("lang", fallbackLang).ifBlank { fallbackLang }
            )
        }

        fun fromLegacyHelpJsonOrNull(jsonStr: String): BrickQuizSet? {
            return runCatching {
                val json = JSONObject(jsonStr)
                val quizArr = json.optJSONArray("quizQuestions") ?: return@runCatching null
                val questions = parseQuizArray(quizArr)
                val lang = json.optString("lang", "de").ifBlank { "de" }
                if (questions.isEmpty()) null else BrickQuizSet(questions, lang = lang)
            }.getOrNull()
        }

        fun parseQuizArray(quizArr: JSONArray): List<QuizQuestion> =
            (0 until quizArr.length()).map { idx ->
                val obj = quizArr.getJSONObject(idx)
                val optsArr = obj.getJSONArray("options")
                val options = (0 until optsArr.length()).map { oIdx -> optsArr.getString(oIdx) }
                val rawCorrect = obj.optInt("correctIndex", 0)
                val safeCorrect = if (options.isEmpty()) 0 else rawCorrect.coerceIn(0, options.lastIndex)
                QuizQuestion(
                    question = obj.getString("question"),
                    options = options,
                    correctIndex = safeCorrect,
                    feedback = obj.getString("feedback")
                )
            }
    }
}

data class BrickQuizInput(
    val brickId: Long,
    val orderIndex: Int,
    val title: String,
    val learningGoal: String,
    val brickType: BrickType,
    val taskContext: String?
)

sealed interface MultimodalInput {
    data class ImageBitmap(val bitmap: Bitmap) : MultimodalInput
    data class DocumentBytes(val bytes: ByteArray, val mimeType: String) : MultimodalInput
}

class LernsteinAiService {

    companion object {
        fun languageNameFor(code: String): String = when (code.lowercase()) {
            "en" -> "English"
            "fr" -> "Français"
            "es" -> "Español"
            else -> "Deutsch"
        }

        fun canDoPrefixFor(code: String): String = when (code.lowercase()) {
            "en" -> "I can"
            "fr" -> "Je peux"
            "es" -> "Puedo"
            else -> "Ich kann"
        }

        fun buildSheetAnalysisPrompt(
            pageCount: Int,
            existingSubjects: List<String>,
            subjectOverride: String?,
            materialKind: UploadMaterialKind,
            profile: UserProfileConfig = UserProfileConfig()
        ): String {
            val subjectInstruction = when {
                !subjectOverride.isNullOrBlank() ->
                    "Ordne dieses Material zwingend dem Fach \"$subjectOverride\" zu (subject = \"$subjectOverride\")."
                existingSubjects.isNotEmpty() ->
                    "Bereits vorhandene Fächer des Nutzers: ${existingSubjects.joinToString(", ")}. Wenn der Inhalt zu einem dieser Fächer passt, verwende exakt denselben Fachnamen in \"subject\"; erstelle nur dann einen neuen Fachnamen (z. B. \"Biologie\", \"Mathematik\", \"Informatik\", \"Geschichte\"), wenn keines passt."
                else ->
                    "Bestimme das passende Schulfach oder Themengebiet (z. B. \"Biologie\", \"Mathematik\", \"Geschichte\", \"Informatik\")."
            }

            val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
            val langName = languageNameFor(langCode)
            val canDoPrefix = canDoPrefixFor(langCode)

            val kindInstruction = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "Es handelt sich um einen Lernzettel mit Lernstoff. Erzeuge Wissens-Bausteine mit brickType = \"THEORY\"."
                UploadMaterialKind.WORKSHEET ->
                    "Es handelt sich um ein Arbeitsblatt mit Aufgaben oder Übungen. Extrahiere die Aufgabenbereiche als konkrete Übungs-Bausteine mit brickType = \"WORKSHEET\", formuliere learningGoal als \"$canDoPrefix ...\"-Kompetenz (auf $langName) und speichere in taskContext eine knappe Zusammenfassung der konkreten Aufgabe vom Arbeitsblatt."
                UploadMaterialKind.MIXED ->
                    "Die Seiten enthalten sowohl Lernzettel-Theorie als auch Arbeitsblatt-Aufgaben. Kennzeichne Theorie-Bausteine mit brickType = \"THEORY\" und Übungs-/Aufgaben-Bausteine vom Arbeitsblatt mit brickType = \"WORKSHEET\" (inklusive taskContext mit der konkreten Aufgabe)."
            }

            val profileInstruction = buildProfileTailoringInstruction(profile)

            return """
Analysiere ${if (pageCount > 1) "alle $pageCount hochgeladenen Seiten" else "das hochgeladene Dokument bzw. Foto"} sorgfältig als zusammengehöriges Thema.
$kindInstruction
Profil-Anpassung: $profileInstruction
WICHTIGE SPRACHVORGABE: Generiere ALLE Ausgabefelder (deckTitle, brick.title, learningGoal als "$canDoPrefix ...", taskContext) konsequent in folgender Sprache: $langName!
Zerlege den gesamten Stoff über alle Seiten hinweg in logische, aufeinander aufbauende Lern-Bausteine (6 bis 12 Bausteine).

Regeln für die Extraktion:
1. deckTitle: Ein kurzer, prägnanter Themen-Titel für das Gesamtthema (max. 5 Wörter, auf $langName).
2. subject: $subjectInstruction
3. bricks: Eine geordnete Liste von Lern-Bausteinen vom Fundament bis zur Vertiefung:
   - title: Kurzer Baustein-Name (2 bis 5 Wörter, auf $langName).
   - learningGoal: Ein prägnanter Satz auf $langName, beginnend mit "$canDoPrefix ...".
   - difficulty: 1 = Grundlagen / Fundament, 2 = Aufbauwissen / Anwendung, 3 = Vertiefung / Transfer.
   - Wichtig: Verteile die Schwierigkeitsgrade (1, 2 und 3) ausgewogen und gleichmäßig über die Bausteine, sodass alle drei Stufen (Fundament, Aufbau, Vertiefung) angemessen und vergleichbar oft vertreten sind.
   - orderIndex: Fortlaufende Nummerierung ab 1 in didaktisch sinnvoller Reihenfolge.
   - brickType: "THEORY" für Theorie/Wissen oder "WORKSHEET" für konkrete Arbeitsblatt-Übungen.
   - taskContext: Optional (besonders bei WORKSHEET): knappe Zusammenfassung der zugehörigen Aufgabenstellung vom Blatt (auf $langName).

Antworte ausschließlich im definierten JSON-Schema auf $langName.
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
                "Noch keine."
            } else {
                existingBrickTitles.joinToString("; ")
            }
            val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
            val langName = languageNameFor(langCode)
            val canDoPrefix = canDoPrefixFor(langCode)
            val kindHint = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "Es handelt sich um ergänzende Lernzettel-Seiten (brickType = \"THEORY\")."
                UploadMaterialKind.WORKSHEET ->
                    "Es handelt sich um ein Arbeitsblatt mit Übungsaufgaben (brickType = \"WORKSHEET\"). Extrahiere die einzelnen Aufgaben/Aufgabengruppen als Übungs-Bausteine und halte in taskContext die jeweilige Aufgabenstellung fest."
                UploadMaterialKind.MIXED ->
                    "Die Seiten enthalten Theorie und Arbeitsblatt-Aufgaben. Nutze brickType = \"THEORY\" für Theorie und \"WORKSHEET\" für Aufgaben (mit taskContext)."
            }
            val profileInstruction = buildProfileTailoringInstruction(profile)

            return """
Der Nutzer erweitert das bestehende Lern-Thema "$deckTitle" (Fach: $subject) um ${if (pageCount > 1) "$pageCount neue Seiten" else "eine neue Seite"}.
$kindHint
Profil-Anpassung: $profileInstruction
WICHTIGE SPRACHVORGABE: Generiere alle neuen Bausteine (title, learningGoal beginnend mit "$canDoPrefix ...", taskContext) konsequent auf $langName!

Bereits vorhandene Bausteine in diesem Thema: $existingList

Aufgabe:
Extrahiere 2 bis 8 neue, ergänzende Lern- oder Übungs-Bausteine aus den hochgeladenen Seiten, sodass die Arbeitsblatt-Aufgaben bzw. neuen Inhalte direkt mitgelernt und abgehakt werden können. Vermeide exakte Duplikate der bereits vorhandenen Bausteine, sofern das Arbeitsblatt nicht gezielt neue Übungen dazu liefert.
- deckTitle: "$deckTitle"
- subject: "$subject"
- bricks: Neue Bausteine auf $langName mit orderIndex ab 1, brickType ("WORKSHEET" oder "THEORY") und taskContext (konkrete Aufgabe vom Arbeitsblatt, falls vorhanden).

Antworte ausschließlich im definierten JSON-Schema auf $langName.
""".trimIndent()
        }

        private fun buildProfileTailoringInstruction(profile: UserProfileConfig): String {
            val gradeHint = if (profile.role == UserRole.STUDENT) {
                profile.gradeLevel.takeIf { it.isNotBlank() }?.let {
                    "Niveau / Klassenstufe: $it."
                }.orEmpty()
            } else {
                ""
            }
            val roleHint = when (profile.role) {
                UserRole.STUDENT, UserRole.ADMIN -> when (profile.focusMode) {
                    LearningFocusMode.BALANCED ->
                        "Schüler-Profil: Formuliere verständlich, motivierend und mit alltagsnahen Beispielen."
                    LearningFocusMode.EXAM_PREP ->
                        "Schüler-Profil (Prüfungsfit): Fokus auf prüfungsrelevante Kernpunkte, klare Definitionen und typische Klausurfallen."
                    LearningFocusMode.STEP_BY_STEP ->
                        "Schüler-Profil (Schritt für Schritt): Erkläre kleinschrittig, einfach und ohne Vorwissen vorauszusetzen."
                }
                UserRole.TEACHER -> when (profile.focusMode) {
                    LearningFocusMode.BALANCED ->
                        "Lehrer-Profil: Strukturiere fachdidaktisch sauber für den Unterrichtseinsatz mit Fokus auf Kompetenzziele und typische Schüler-Fehlvorstellungen."
                    LearningFocusMode.EXAM_PREP ->
                        "Lehrer-Profil (Prüfungsvorbereitung): Betone abprüfbare Kompetenzen, Bewertungsmaßstäbe und häufige Fehlerquellen."
                    LearningFocusMode.STEP_BY_STEP ->
                        "Lehrer-Profil (Förderung & Differenzierung): Baue kleinschrittige Lern- und Übungsstufen vom Fundament bis zum Transfer auf."
                }
            }
            return listOf(roleHint, gradeHint).filter { it.isNotBlank() }.joinToString(" ")
        }
    }

    private val deckSchema = Schema.obj(
        properties = mapOf(
            "deckTitle" to Schema.string(description = "Kurzer Titel des Lernzettels"),
            "subject" to Schema.string(description = "Schulfach oder Fachgebiet"),
            "bricks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Kurzer Name des Lern-Bausteins"),
                        "learningGoal" to Schema.string(description = "Lernziel im Format 'Ich kann ...'"),
                        "difficulty" to Schema.integer(description = "Schwierigkeitsgrad 1 (Fundament), 2 (Aufbau) oder 3 (Vertiefung)"),
                        "orderIndex" to Schema.integer(description = "Didaktische Reihenfolge ab 1"),
                        "brickType" to Schema.enumeration(
                            values = listOf("THEORY", "WORKSHEET"),
                            description = "THEORY für Lernstoff, WORKSHEET für Arbeitsblatt-Aufgaben"
                        ),
                        "taskContext" to Schema.string(
                            description = "Konkrete Aufgabenstellung vom Arbeitsblatt",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf("taskContext")
                ),
                description = "Geordnete Liste der extrahierten Lern-Bausteine"
            )
        )
    )

    private val helpSchema = Schema.obj(
        properties = mapOf(
            "explanation" to Schema.string(description = "Klare, alltagsnahe Kurzerklärung oder Schritt-für-Schritt-Hilfe in 3-5 Sätzen"),
            "mnemonic" to Schema.string(description = "Einprägsame Eselsbrücke, Merkregel oder typische Stolperfalle")
        )
    )

    private val quizQuestionSchema = Schema.obj(
        properties = mapOf(
            "question" to Schema.string(description = "Präzise Verständnisfrage zum Baustein"),
            "options" to Schema.array(
                items = Schema.string(),
                description = "3 bis 4 kurze Antwortmöglichkeiten"
            ),
            "correctIndex" to Schema.integer(description = "0-basierter Index der richtigen Antwort"),
            "feedback" to Schema.string(description = "Kurze Erklärung, warum die Antwort richtig ist")
        )
    )

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "quizQuestions" to Schema.array(
                items = quizQuestionSchema,
                description = "Genau 3 kurze Multiple-Choice-Fragen zum Testen"
            )
        )
    )

    private val batchQuizSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "orderIndex" to Schema.integer(description = "orderIndex des zugehörigen Bausteins"),
                        "quizQuestions" to Schema.array(
                            items = quizQuestionSchema,
                            description = "Genau 2 kurze Multiple-Choice-Fragen für diesen Baustein"
                        )
                    )
                ),
                description = "Quizfragen je Baustein"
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

    private fun quizConfig(level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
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

    private fun formatErrorMessage(e: Exception): String {
        val base = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e::class.simpleName.orEmpty()
        val causeMsg = e.cause?.localizedMessage?.takeIf { it.isNotBlank() && it != base }
        val raw = if (causeMsg != null) "$base ($causeMsg)" else base
        val lower = raw.lowercase()
        return if ("app check" in lower || "appcheck" in lower || "attestation" in lower) {
            Log.e(TAG, "App Check attestation failed: $raw")
            "Sicherheitsprüfung (App Check) fehlgeschlagen. Bitte wende dich an einen Administrator."
        } else {
            raw
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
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
                throw IllegalStateException(formatErrorMessage(e), e)
            }
            Log.w(TAG, "Primary model failed (${formatErrorMessage(e)}); falling back to $FALLBACK_MODEL", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(formatErrorMessage(e), e)
        }
    }

    suspend fun analyzeStudyMaterials(
        inputs: List<MultimodalInput>,
        existingSubjects: List<String>,
        subjectOverride: String?,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig()
    ): ParsedStudyDeck {
        require(inputs.isNotEmpty()) { "Mindestens eine Seite ist erforderlich." }

        val prompt = buildMultimodalContent(
            inputs = inputs,
            promptText = buildSheetAnalysisPrompt(
                pageCount = inputs.size,
                existingSubjects = existingSubjects,
                subjectOverride = subjectOverride,
                materialKind = materialKind,
                profile = profile
            )
        )

        return executeDeckAnalysis(prompt, subjectOverride, materialKind, profile.appLanguage)
    }

    suspend fun analyzeMaterialsForExistingDeck(
        inputs: List<MultimodalInput>,
        deckTitle: String,
        subject: String,
        existingBrickTitles: List<String>,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig()
    ): List<ParsedBrick> {
        require(inputs.isNotEmpty()) { "Mindestens eine Seite ist erforderlich." }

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
            appLanguage = profile.appLanguage
        ).bricks
    }

    private fun buildMultimodalContent(
        inputs: List<MultimodalInput>,
        promptText: String
    ): Content = content {
        inputs.forEachIndexed { idx, input ->
            if (inputs.size > 1) {
                text("Seite ${idx + 1}:")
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
        fallback = fallbackDeckModel
    ) { model ->
        val response = model.generateContent(prompt)
        val jsonString = response.text.orEmpty()
        if (jsonString.isBlank()) {
            throw IllegalStateException("Die KI hat eine leere Antwort zurückgegeben.")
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
        profile: UserProfileConfig = UserProfileConfig()
    ): BrickHelpContent {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val worksheetBlock = if (brickType == BrickType.WORKSHEET) {
            val contextDetail = taskContext?.takeIf { it.isNotBlank() } ?: learningGoal
            """
Hinweis: Dies ist ein Übungs-Baustein von einem Arbeitsblatt!
Aufgabenstellung / Kontext: $contextDetail
Erkläre in "explanation" einen klaren Schritt-für-Schritt-Lösungsweg bzw. Ansatz für diese Aufgabe (ohne nur das Endergebnis hinzuschreiben) und nenne in "mnemonic" die wichtigste Regel oder typische Fehlerquelle/Stolperfalle (auf $langName).
""".trimIndent()
        } else {
            ""
        }

        val personaIntro = if (profile.role == UserRole.TEACHER) {
            "Du bist ein erfahrener Fachdidaktiker und unterstützt eine Lehrkraft bei der Unterrichtsvorbereitung."
        } else {
            "Du bist ein geduldiger, motivierender Lern-Coach."
        }
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val mnemonicInstruction = if (profile.role == UserRole.TEACHER) {
            "2. mnemonic: Ein kompakter Unterrichts-Tipp, eine typische Schüler-Fehlerquelle oder eine einprägsame Merkregel für die Tafel (auf $langName)."
        } else {
            "2. mnemonic: Eine kreative Eselsbrücke, Merkregel oder typische Stolperfalle (auf $langName)."
        }

        val promptContent: Content = content {
            text(
                """
$personaIntro
$profileInstruction
Erstelle für folgenden Lern-Baustein aus dem Thema "$deckTitle" (Fach: $subject) eine kurze, hilfreiche Erklärung in folgender Sprache: $langName.

Baustein: $brickTitle
Lernziel: $learningGoal
$worksheetBlock

Liefere im definierten JSON-Schema (beide Felder konsequent auf $langName):
1. explanation: Eine leicht verständliche, präzise Erklärung bzw. Schritt-für-Schritt-Hilfe (3 bis 5 Sätze) mit einem anschaulichen Beispiel (auf $langName).
$mnemonicInstruction
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryHelpModel,
            fallback = fallbackHelpModel
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException("Die KI hat keine Lernhilfe zurückgegeben.")
            }
            BrickHelpContent.fromJsonString(jsonString, fallbackLang = langCode).copy(lang = langCode)
        }
    }

    suspend fun generateBrickQuiz(
        deckTitle: String,
        subject: String,
        brickTitle: String,
        learningGoal: String,
        brickType: BrickType,
        taskContext: String?,
        profile: UserProfileConfig = UserProfileConfig()
    ): BrickQuizSet {
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val contextLine = if (brickType == BrickType.WORKSHEET && !taskContext.isNullOrBlank()) {
            "Arbeitsblatt-Aufgabe: $taskContext\n"
        } else {
            ""
        }

        val promptContent: Content = content {
            text(
                """
Erstelle genau 3 kurze, eindeutige Multiple-Choice-Quizfragen in folgender Sprache: $langName.
Baustein: "$brickTitle" (Thema: "$deckTitle", Fach: $subject).
Profil-Anpassung: $profileInstruction
Lernziel: $learningGoal
${contextLine}Alle Fragen, Antwortmöglichkeiten und Feedback-Texte müssen konsequent auf $langName formuliert sein. Jeweils 3 bis 4 knappe Antwortmöglichkeiten, korrekter 0-basierter Index und kurzes Feedback (1 Satz).
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryQuizModel,
            fallback = fallbackQuizModel
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException("Die KI hat keine Quizfragen zurückgegeben.")
            }
            BrickQuizSet.fromJsonString(jsonString, fallbackLang = langCode).copy(lang = langCode)
        }
    }

    suspend fun generateBatchDeckQuizzes(
        deckTitle: String,
        subject: String,
        bricks: List<BrickQuizInput>,
        profile: UserProfileConfig = UserProfileConfig()
    ): Map<Long, BrickQuizSet> {
        if (bricks.isEmpty()) return emptyMap()
        val langCode = profile.appLanguage.lowercase().ifBlank { "de" }
        val langName = languageNameFor(langCode)
        val profileInstruction = buildProfileTailoringInstruction(profile)
        val bricksSummary = bricks.joinToString("\n") { b ->
            val extra = if (b.brickType == BrickType.WORKSHEET && !b.taskContext.isNullOrBlank()) {
                " | Arbeitsblatt-Aufgabe: ${b.taskContext}"
            } else {
                ""
            }
            "- orderIndex=${b.orderIndex}: ${b.title} (${b.learningGoal}$extra)"
        }

        val promptContent: Content = content {
            text(
                """
Erstelle für diese Lern-Bausteine aus dem Thema "$deckTitle" (Fach: $subject) jeweils genau 2 kurze, knackige Multiple-Choice-Quizfragen konsequent auf $langName:
Profil-Anpassung: $profileInstruction
$bricksSummary

Liefere im definierten JSON-Schema für jeden Baustein den passenden orderIndex und quizQuestions auf $langName (3-4 kurze Optionen, correctIndex, kurzes Feedback).
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryBatchQuizModel,
            fallback = fallbackBatchQuizModel
        ) { model ->
            val response = model.generateContent(promptContent)
            val jsonString = response.text.orEmpty()
            if (jsonString.isBlank()) {
                throw IllegalStateException("Die KI hat keine Batch-Quizfragen zurückgegeben.")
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
                    result[targetBrick.brickId] = BrickQuizSet(questions, lang = langCode)
                }
            }
            result
        }
    }

    private fun parseDeckJson(
        jsonStr: String,
        subjectOverride: String?,
        fallbackMaterialKind: UploadMaterialKind,
        appLanguage: String = "de"
    ): ParsedStudyDeck {
        val json = JSONObject(jsonStr)
        val deckTitle = json.getString("deckTitle").trim().ifBlank { "Neuer Lernzettel" }
        val rawSubject = json.optString("subject", "Allgemein").trim().ifBlank { "Allgemein" }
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
            val hasKnownPrefix = rawGoal.startsWith("Ich kann", ignoreCase = true) ||
                rawGoal.startsWith("I can", ignoreCase = true) ||
                rawGoal.startsWith("Je peux", ignoreCase = true) ||
                rawGoal.startsWith("Puedo", ignoreCase = true)
            val formattedGoal = if (hasKnownPrefix) {
                rawGoal
            } else {
                "$expectedPrefix $rawGoal"
            }
            val rawType = obj.optString("brickType", defaultType.name)
            val parsedType = runCatching { BrickType.valueOf(rawType) }.getOrDefault(defaultType)
            val taskContext = obj.optString("taskContext", "").trim().takeIf {
                it.isNotBlank() && it != "null"
            }
            ParsedBrick(
                title = obj.getString("title").trim(),
                learningGoal = formattedGoal,
                difficulty = obj.optInt("difficulty", 1).coerceIn(1, 3),
                orderIndex = obj.optInt("orderIndex", idx + 1),
                brickType = parsedType,
                taskContext = taskContext
            )
        }.sortedBy { it.orderIndex }

        if (bricks.isEmpty()) {
            throw IllegalStateException("Es konnten keine Lern-Bausteine aus der Vorlage erkannt werden.")
        }

        return ParsedStudyDeck(
            deckTitle = deckTitle,
            subject = finalSubject,
            bricks = bricks
        )
    }
}
