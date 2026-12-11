package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.BrickType
import com.example.data.UploadMaterialKind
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

data class BrickStudyAid(
    val explanation: String,
    val mnemonic: String,
    val quizQuestions: List<QuizQuestion>
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("explanation", explanation)
        root.put("mnemonic", mnemonic)
        val quizArray = JSONArray()
        quizQuestions.forEach { q ->
            val qObj = JSONObject()
            qObj.put("question", q.question)
            qObj.put("options", JSONArray(q.options))
            qObj.put("correctIndex", q.correctIndex)
            qObj.put("feedback", q.feedback)
            quizArray.put(qObj)
        }
        root.put("quizQuestions", quizArray)
        return root.toString()
    }

    companion object {
        fun fromJsonString(jsonStr: String): BrickStudyAid {
            val json = JSONObject(jsonStr)
            val explanation = json.getString("explanation")
            val mnemonic = json.getString("mnemonic")
            val quizArr = json.getJSONArray("quizQuestions")
            val questions = (0 until quizArr.length()).map { idx ->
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
            return BrickStudyAid(
                explanation = explanation,
                mnemonic = mnemonic,
                quizQuestions = questions
            )
        }
    }
}

sealed interface MultimodalInput {
    data class ImageBitmap(val bitmap: Bitmap) : MultimodalInput
    data class DocumentBytes(val bytes: ByteArray, val mimeType: String) : MultimodalInput
}

class LernsteinAiService {

    companion object {
        fun buildSheetAnalysisPrompt(
            pageCount: Int,
            existingSubjects: List<String>,
            subjectOverride: String?,
            materialKind: UploadMaterialKind
        ): String {
            val subjectInstruction = when {
                !subjectOverride.isNullOrBlank() ->
                    "Ordne dieses Material zwingend dem Fach \"$subjectOverride\" zu (subject = \"$subjectOverride\")."
                existingSubjects.isNotEmpty() ->
                    "Bereits vorhandene Fächer des Nutzers: ${existingSubjects.joinToString(", ")}. Wenn der Inhalt zu einem dieser Fächer passt, verwende exakt denselben Fachnamen in \"subject\"; erstelle nur dann einen neuen Fachnamen (z. B. \"Biologie\", \"Mathematik\", \"Informatik\", \"Geschichte\"), wenn keines passt."
                else ->
                    "Bestimme das passende Schulfach oder Themengebiet (z. B. \"Biologie\", \"Mathematik\", \"Geschichte\", \"Informatik\")."
            }

            val kindInstruction = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "Es handelt sich um einen Lernzettel mit Lernstoff. Erzeuge Wissens-Bausteine mit brickType = \"THEORY\"."
                UploadMaterialKind.WORKSHEET ->
                    "Es handelt sich um ein Arbeitsblatt mit Aufgaben oder Übungen. Extrahiere die Aufgabenbereiche als konkrete Übungs-Bausteine mit brickType = \"WORKSHEET\", formuliere learningGoal als \"Ich kann ...\"-Kompetenz und speichere in taskContext eine knappe Zusammenfassung der konkreten Aufgabe vom Arbeitsblatt."
                UploadMaterialKind.MIXED ->
                    "Die Seiten enthalten sowohl Lernzettel-Theorie als auch Arbeitsblatt-Aufgaben. Kennzeichne Theorie-Bausteine mit brickType = \"THEORY\" und Übungs-/Aufgaben-Bausteine vom Arbeitsblatt mit brickType = \"WORKSHEET\" (inklusive taskContext mit der konkreten Aufgabe)."
            }

            return """
Analysiere ${if (pageCount > 1) "alle $pageCount hochgeladenen Seiten" else "das hochgeladene Dokument bzw. Foto"} sorgfältig als zusammengehöriges Thema.
$kindInstruction
Zerlege den gesamten Stoff über alle Seiten hinweg in logische, aufeinander aufbauende Lern-Bausteine (4 bis 12 Bausteine).

Regeln für die Extraktion:
1. deckTitle: Ein kurzer, prägnanter Themen-Titel für das Gesamtthema (max. 5 Wörter, auf Deutsch).
2. subject: $subjectInstruction
3. bricks: Eine geordnete Liste von Lern-Bausteinen vom Fundament bis zur Vertiefung:
   - title: Kurzer Baustein-Name (2 bis 5 Wörter).
   - learningGoal: Ein prägnanter Satz, der mit "Ich kann " beginnt und beschreibt, was beherrscht werden muss.
   - difficulty: 1 = Grundlagen / Fundament, 2 = Aufbauwissen / Anwendung, 3 = Vertiefung / Transfer.
   - orderIndex: Fortlaufende Nummerierung ab 1 in didaktisch sinnvoller Reihenfolge.
   - brickType: "THEORY" für Theorie/Wissen oder "WORKSHEET" für konkrete Arbeitsblatt-Übungen.
   - taskContext: Optional (besonders bei WORKSHEET): knappe Zusammenfassung der zugehörigen Aufgabenstellung vom Blatt.

Antworte ausschließlich im definierten JSON-Schema auf Deutsch.
""".trimIndent()
        }

        fun buildAppendWorksheetPrompt(
            pageCount: Int,
            deckTitle: String,
            subject: String,
            existingBrickTitles: List<String>,
            materialKind: UploadMaterialKind
        ): String {
            val existingList = if (existingBrickTitles.isEmpty()) {
                "Noch keine."
            } else {
                existingBrickTitles.joinToString("; ")
            }
            val kindHint = when (materialKind) {
                UploadMaterialKind.THEORY_SHEET ->
                    "Es handelt sich um ergänzende Lernzettel-Seiten (brickType = \"THEORY\")."
                UploadMaterialKind.WORKSHEET ->
                    "Es handelt sich um ein Arbeitsblatt mit Übungsaufgaben (brickType = \"WORKSHEET\"). Extrahiere die einzelnen Aufgaben/Aufgabengruppen als Übungs-Bausteine und halte in taskContext die jeweilige Aufgabenstellung fest."
                UploadMaterialKind.MIXED ->
                    "Die Seiten enthalten Theorie und Arbeitsblatt-Aufgaben. Nutze brickType = \"THEORY\" für Theorie und \"WORKSHEET\" für Aufgaben (mit taskContext)."
            }

            return """
Der Nutzer erweitert das bestehende Lern-Thema "$deckTitle" (Fach: $subject) um ${if (pageCount > 1) "$pageCount neue Seiten" else "eine neue Seite"}.
$kindHint

Bereits vorhandene Bausteine in diesem Thema: $existingList

Aufgabe:
Extrahiere 2 bis 8 neue, ergänzende Lern- oder Übungs-Bausteine aus den hochgeladenen Seiten, sodass die Arbeitsblatt-Aufgaben bzw. neuen Inhalte direkt mitgelernt und abgehakt werden können. Vermeide exakte Duplikate der bereits vorhandenen Bausteine, sofern das Arbeitsblatt nicht gezielt neue Übungen dazu liefert.
- deckTitle: "$deckTitle"
- subject: "$subject"
- bricks: Neue Bausteine mit orderIndex ab 1, brickType ("WORKSHEET" oder "THEORY") und taskContext (konkrete Aufgabe vom Arbeitsblatt, falls vorhanden).

Antworte ausschließlich im definierten JSON-Schema auf Deutsch.
""".trimIndent()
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

    private val studyAidSchema = Schema.obj(
        properties = mapOf(
            "explanation" to Schema.string(description = "Klare, alltagsnahe Kurzerklärung oder Lösungsweg in 3-5 Sätzen"),
            "mnemonic" to Schema.string(description = "Einprägsame Eselsbrücke, Merkregel oder typische Stolperfalle"),
            "quizQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Präzise Verständnisfrage zum Thema"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "3 bis 4 Antwortmöglichkeiten"
                        ),
                        "correctIndex" to Schema.integer(description = "0-basierter Index der richtigen Antwort"),
                        "feedback" to Schema.string(description = "Kurze Erklärung, warum die Antwort richtig ist")
                    )
                ),
                description = "Genau 3 schnelle Quizfragen zum Testen"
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

    private fun studyAidConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = studyAidSchema
        temperature = 0.3f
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

    private val primaryAidModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = studyAidConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAidModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = studyAidConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientOrMalformedOutputFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is JSONException || e is UnknownException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun formatErrorMessage(e: Exception): String {
        val base = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e::class.simpleName.orEmpty()
        val causeMsg = e.cause?.localizedMessage?.takeIf { it.isNotBlank() && it != base }
        return if (causeMsg != null) "$base ($causeMsg)" else base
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
        materialKind: UploadMaterialKind
    ): ParsedStudyDeck {
        require(inputs.isNotEmpty()) { "Mindestens eine Seite ist erforderlich." }

        val prompt = buildMultimodalContent(
            inputs = inputs,
            promptText = buildSheetAnalysisPrompt(
                pageCount = inputs.size,
                existingSubjects = existingSubjects,
                subjectOverride = subjectOverride,
                materialKind = materialKind
            )
        )

        return executeDeckAnalysis(prompt, subjectOverride, materialKind)
    }

    suspend fun analyzeMaterialsForExistingDeck(
        inputs: List<MultimodalInput>,
        deckTitle: String,
        subject: String,
        existingBrickTitles: List<String>,
        materialKind: UploadMaterialKind
    ): List<ParsedBrick> {
        require(inputs.isNotEmpty()) { "Mindestens eine Seite ist erforderlich." }

        val prompt = buildMultimodalContent(
            inputs = inputs,
            promptText = buildAppendWorksheetPrompt(
                pageCount = inputs.size,
                deckTitle = deckTitle,
                subject = subject,
                existingBrickTitles = existingBrickTitles,
                materialKind = materialKind
            )
        )

        return executeDeckAnalysis(prompt, subjectOverride = subject, fallbackMaterialKind = materialKind).bricks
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
        fallbackMaterialKind: UploadMaterialKind
    ): ParsedStudyDeck = runWithFallback(
        primary = primaryDeckModel,
        fallback = fallbackDeckModel
    ) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        val jsonString = buffer.toString()
        if (jsonString.isBlank()) {
            throw IllegalStateException("Die KI hat eine leere Antwort zurückgegeben.")
        }
        parseDeckJson(jsonString, subjectOverride, fallbackMaterialKind)
    }

    suspend fun generateStudyAid(
        deckTitle: String,
        subject: String,
        brickTitle: String,
        learningGoal: String,
        brickType: BrickType,
        taskContext: String?
    ): BrickStudyAid {
        val worksheetBlock = if (brickType == BrickType.WORKSHEET) {
            val contextDetail = taskContext?.takeIf { it.isNotBlank() } ?: learningGoal
            """
Hinweis: Dies ist ein Übungs-Baustein von einem Arbeitsblatt!
Aufgabenstellung / Kontext: $contextDetail
Erkläre in "explanation" einen klaren Schritt-für-Schritt-Lösungsweg bzw. Ansatz für diese Aufgabe (ohne nur das Endergebnis hinzuschreiben), nenne in "mnemonic" die wichtigste Regel oder typische Fehlerquelle/Stolperfalle und stelle 3 passende Kontrollfragen.
""".trimIndent()
        } else {
            ""
        }

        val promptContent: Content = content {
            text(
                """
Du bist ein geduldiger, motivierender Lern-Coach.
Erstelle für folgenden Lern-Baustein aus dem Thema "$deckTitle" (Fach: $subject) eine maßgeschneiderte Lernhilfe auf Deutsch:

Baustein: $brickTitle
Lernziel: $learningGoal
$worksheetBlock

Liefere im definierten JSON-Schema:
1. explanation: Eine leicht verständliche, präzise Erklärung bzw. Schritt-für-Schritt-Hilfe (3 bis 5 Sätze) mit einem anschaulichen Beispiel.
2. mnemonic: Eine kreative Eselsbrücke, Merkregel oder typische Stolperfalle.
3. quizQuestions: Genau 3 kurze, eindeutige Multiple-Choice-Quizfragen (jeweils 3 bis 4 Antwortoptionen, korrekter 0-basierter Index und kurzes Feedback).
""".trimIndent()
            )
        }

        return runWithFallback(
            primary = primaryAidModel,
            fallback = fallbackAidModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val jsonString = buffer.toString()
            if (jsonString.isBlank()) {
                throw IllegalStateException("Die KI hat keine Lernhilfe zurückgegeben.")
            }
            BrickStudyAid.fromJsonString(jsonString)
        }
    }

    private fun parseDeckJson(
        jsonStr: String,
        subjectOverride: String?,
        fallbackMaterialKind: UploadMaterialKind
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
        val bricks = (0 until bricksArray.length()).map { idx ->
            val obj = bricksArray.getJSONObject(idx)
            val rawGoal = obj.getString("learningGoal").trim()
            val formattedGoal = if (rawGoal.startsWith("Ich kann", ignoreCase = true)) {
                rawGoal
            } else {
                "Ich kann $rawGoal"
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
