package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ai.BrickStudyAid
import com.example.ai.LernsteinAiService
import com.example.ai.MultimodalInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay safely under Gemini's 20 MB inline limit
private const val MAX_IMAGE_DIMENSION_SINGLE = 1600
private const val MAX_IMAGE_DIMENSION_MULTI = 1280

data class StagedUploadItem(
    val uri: Uri,
    val label: String,
    val isPdf: Boolean
)

data class SavedDeckInfo(
    val deckId: Long,
    val subject: String
)

class StudyRepository(
    private val context: Context,
    private val studyDao: StudyDao,
    private val aiService: LernsteinAiService
) {
    val decksWithBricks: Flow<List<DeckWithBricks>> = studyDao.observeDecksWithBricks().map { list ->
        list.map { deckWithBricks ->
            deckWithBricks.copy(
                bricks = deckWithBricks.bricks.sortedBy { it.orderIndex }
            )
        }
    }

    fun describeUri(uri: Uri, fallbackIndex: Int): StagedUploadItem {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(uri)
        val rawMime = resolver.getType(uri).orEmpty()
        val isPdf = rawMime.equals("application/pdf", ignoreCase = true) ||
            displayName?.endsWith(".pdf", ignoreCase = true) == true
        val label = when {
            !displayName.isNullOrBlank() -> displayName
            isPdf -> "Dokument $fallbackIndex.pdf"
            else -> "Seite $fallbackIndex"
        }
        return StagedUploadItem(uri = uri, label = label, isPdf = isPdf)
    }

    suspend fun analyzeAndSaveUris(
        uris: List<Uri>,
        existingSubjects: List<String>,
        subjectOverride: String?,
        materialKind: UploadMaterialKind
    ): SavedDeckInfo {
        val inputs = loadInputsWithBudget(uris)

        val parsedDeck = aiService.analyzeStudyMaterials(
            inputs = inputs,
            existingSubjects = existingSubjects,
            subjectOverride = subjectOverride,
            materialKind = materialKind
        )
        val matchedSubject = existingSubjects.firstOrNull {
            it.equals(parsedDeck.subject, ignoreCase = true)
        } ?: parsedDeck.subject

        val deckId = studyDao.insertDeckWithBricks(
            deck = StudyDeckEntity(
                title = parsedDeck.deckTitle,
                subject = matchedSubject
            ),
            bricksFactory = { createdDeckId ->
                parsedDeck.bricks.map { brick ->
                    LearningBrickEntity(
                        deckId = createdDeckId,
                        title = brick.title,
                        learningGoal = brick.learningGoal,
                        difficulty = brick.difficulty,
                        orderIndex = brick.orderIndex,
                        status = BrickStatus.NOT_LEARNED,
                        brickType = brick.brickType,
                        taskContext = brick.taskContext
                    )
                }
            }
        )
        return SavedDeckInfo(deckId = deckId, subject = matchedSubject)
    }

    suspend fun appendMaterialsToExistingDeck(
        deckId: Long,
        deckTitle: String,
        subject: String,
        existingBricks: List<LearningBrickEntity>,
        uris: List<Uri>,
        materialKind: UploadMaterialKind
    ): Int {
        val inputs = loadInputsWithBudget(uris)
        val newParsedBricks = aiService.analyzeMaterialsForExistingDeck(
            inputs = inputs,
            deckTitle = deckTitle,
            subject = subject,
            existingBrickTitles = existingBricks.map { it.title },
            materialKind = materialKind
        )
        val baseOrder = studyDao.getMaxOrderIndex(deckId)
        val entities = newParsedBricks.mapIndexed { idx, brick ->
            LearningBrickEntity(
                deckId = deckId,
                title = brick.title,
                learningGoal = brick.learningGoal,
                difficulty = brick.difficulty,
                orderIndex = baseOrder + idx + 1,
                status = BrickStatus.NOT_LEARNED,
                brickType = brick.brickType,
                taskContext = brick.taskContext
            )
        }
        if (entities.isNotEmpty()) {
            studyDao.insertBricks(entities)
        }
        return entities.size
    }

    private suspend fun loadInputsWithBudget(uris: List<Uri>): List<MultimodalInput> {
        val maxDimension = if (uris.size > 3) MAX_IMAGE_DIMENSION_MULTI else MAX_IMAGE_DIMENSION_SINGLE
        return withContext(Dispatchers.IO) {
            var runningBytes = 0
            uris.map { uri ->
                val (input, approxBytes) = loadMultimodalInput(uri, maxDimension)
                runningBytes += approxBytes
                if (runningBytes > MAX_INLINE_BYTES) {
                    throw IllegalArgumentException(
                        "Die Dateien sind zusammen größer als 18 MB. Bitte wähle weniger oder kleinere Dateien."
                    )
                }
                input
            }
        }
    }

    suspend fun updateDeckMetadata(deckId: Long, subject: String, title: String) {
        val cleanSubject = subject.trim().ifBlank { "Allgemein" }
        val cleanTitle = title.trim().ifBlank { "Lernzettel" }
        studyDao.updateDeckMetadata(deckId = deckId, subject = cleanSubject, title = cleanTitle)
    }

    suspend fun updateBrickStatus(brickId: Long, status: BrickStatus) {
        studyDao.updateBrickStatus(brickId = brickId, status = status)
    }

    suspend fun deleteDeck(deckId: Long) {
        studyDao.deleteDeckById(deckId)
    }

    suspend fun getOrGenerateStudyAid(
        deck: StudyDeckEntity,
        brick: LearningBrickEntity,
        forceRefresh: Boolean = false
    ): BrickStudyAid {
        if (!forceRefresh && !brick.cachedHelpJson.isNullOrBlank()) {
            runCatching { BrickStudyAid.fromJsonString(brick.cachedHelpJson) }
                .getOrNull()
                ?.let { return it }
        }

        val aid = aiService.generateStudyAid(
            deckTitle = deck.title,
            subject = deck.subject,
            brickTitle = brick.title,
            learningGoal = brick.learningGoal,
            brickType = brick.brickType,
            taskContext = brick.taskContext
        )
        studyDao.updateBrickHelp(brickId = brick.id, helpJson = aid.toJsonString())
        return aid
    }

    private fun loadMultimodalInput(uri: Uri, maxDimension: Int): Pair<MultimodalInput, Int> {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
        val mimeType = when {
            !rawMime.isNullOrBlank() -> rawMime
            queryDisplayName(uri)?.endsWith(".pdf", ignoreCase = true) == true -> "application/pdf"
            else -> "image/jpeg"
        }

        if (mimeType.startsWith("image/")) {
            val bitmap = decodeScaledBitmap(uri, maxDimension)
                ?: throw IllegalStateException("Das Bild konnte nicht geladen werden.")
            val compressedSize = ByteArrayOutputStream().use { baos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                baos.size()
            }
            return MultimodalInput.ImageBitmap(bitmap) to compressedSize
        }

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(chunk)
                if (read <= 0) break
                total += read
                if (total > MAX_INLINE_BYTES) {
                    throw IllegalArgumentException(
                        "Die Datei ist größer als 18 MB. Bitte wähle eine kleinere Datei."
                    )
                }
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: throw IllegalStateException("Die ausgewählte Datei konnte nicht gelesen werden.")

        if (bytes.isEmpty()) {
            throw IllegalStateException("Die ausgewählte Datei ist leer.")
        }
        return MultimodalInput.DocumentBytes(bytes = bytes, mimeType = mimeType) to bytes.size
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val largest = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largest / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= maxDimension) return decoded

        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val matrix = Matrix().apply { postScale(scale, scale) }
        val scaled = Bitmap.createBitmap(
            decoded,
            0,
            0,
            decoded.width,
            decoded.height,
            matrix,
            true
        )
        if (scaled != decoded) {
            decoded.recycle()
        }
        return scaled
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
    }
}
