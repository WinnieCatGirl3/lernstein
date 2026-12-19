package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.StringRes
import com.example.R
import com.example.ai.BrickHelpContent
import com.example.ai.BrickQuizInput
import com.example.ai.BrickQuizSet
import com.example.ai.BrickTranslationInput
import com.example.ai.LernsteinAiService
import com.example.ai.MultimodalInput
import com.example.ai.QuizValidator
import com.example.util.LocaleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val TAG = "StudyRepository"

/** AI generation attempts before the deterministic fallback quiz is used. */
private const val MAX_GENERATION_ATTEMPTS = 2

private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay safely under Gemini's 20 MB inline limit
private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024 // Cap backup JSON imports at 5 MB
private const val MAX_BACKUP_DECKS = 200
private const val MAX_BACKUP_BRICKS_PER_DECK = 150
private const val MAX_BACKUP_CLASS_ROOMS = 100
private const val MAX_BACKUP_STUDENTS_PER_ROOM = 150
private const val MAX_IMAGE_DIMENSION_SINGLE = 1600
private const val MAX_IMAGE_DIMENSION_MULTI = 1280

data class StagedUploadItem(
    val uri: Uri,
    val label: String,
    val isPdf: Boolean
)

data class SavedDeckInfo(
    val deckId: Long,
    val subject: String,
    /** Title as persisted - reading it back from uiState right after insert would be stale. */
    val title: String
)

class StudyRepository(
    private val context: Context,
    private val studyDao: StudyDao,
    private val aiService: LernsteinAiService
) {
    @Volatile
    var currentAppLanguage: String = "de"

    private fun str(
        @StringRes resId: Int,
        vararg args: Any,
        langOverride: String? = null
    ): String = LocaleHelper.getString(context, langOverride ?: currentAppLanguage, resId, *args)

    val decksWithBricks: Flow<List<DeckWithBricks>> = studyDao.observeDecksWithBricks().map { list ->
        list.map { deckWithBricks ->
            deckWithBricks.copy(
                bricks = deckWithBricks.bricks.sortedBy { it.orderIndex }
            )
        }
    }

    val classRoomsWithDetails: Flow<List<ClassRoomWithDetails>> = studyDao.observeClassRoomsWithDetails()

    fun describeUri(uri: Uri, fallbackIndex: Int, langOverride: String? = null): StagedUploadItem {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(uri)
        val rawMime = resolver.getType(uri).orEmpty()
        val isPdf = rawMime.equals("application/pdf", ignoreCase = true) ||
            displayName?.endsWith(".pdf", ignoreCase = true) == true
        val label = when {
            !displayName.isNullOrBlank() -> displayName
            isPdf -> str(R.string.upload_document_label, fallbackIndex, langOverride = langOverride)
            else -> str(R.string.upload_page_label, fallbackIndex, langOverride = langOverride)
        }
        return StagedUploadItem(uri = uri, label = label, isPdf = isPdf)
    }

    suspend fun analyzeAndSaveUris(
        uris: List<Uri>,
        existingSubjects: List<String>,
        subjectOverride: String?,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig(),
        classRoomId: Long? = null,
        targetLanguageCode: String? = null,
        targetLanguageLevel: String? = null
    ): SavedDeckInfo {
        val lang = LocaleHelper.normalizeLanguage(profile.appLanguage)
        val inputs = loadInputsWithBudget(uris, langOverride = lang)

        val parsedDeck = aiService.analyzeStudyMaterials(
            inputs = inputs,
            existingSubjects = existingSubjects,
            subjectOverride = subjectOverride,
            materialKind = materialKind,
            profile = profile,
            targetLanguageCode = targetLanguageCode,
            targetLanguageLevel = targetLanguageLevel
        )
        return persistParsedDeck(
            parsedDeck = parsedDeck,
            existingSubjects = existingSubjects,
            lang = lang,
            classRoomId = classRoomId
        )
    }

    suspend fun generateAndSaveLanguageCourse(
        targetLanguageCode: String,
        cefrLevel: String,
        topic: String,
        existingSubjects: List<String>,
        profile: UserProfileConfig = UserProfileConfig(),
        classRoomId: Long? = null
    ): SavedDeckInfo {
        val lang = LocaleHelper.normalizeLanguage(profile.appLanguage)
        val parsedDeck = aiService.generateLanguageCourse(
            targetLanguageCode = targetLanguageCode,
            cefrLevel = cefrLevel,
            topicOrFocus = topic,
            profile = profile
        )
        return persistParsedDeck(
            parsedDeck = parsedDeck,
            existingSubjects = existingSubjects,
            lang = lang,
            classRoomId = classRoomId
        )
    }

    private suspend fun persistParsedDeck(
        parsedDeck: com.example.ai.ParsedStudyDeck,
        existingSubjects: List<String>,
        lang: String,
        classRoomId: Long?
    ): SavedDeckInfo {
        val matchedSubject = existingSubjects.firstOrNull {
            it.equals(parsedDeck.subject, ignoreCase = true)
        } ?: parsedDeck.subject

        val now = System.currentTimeMillis()
        val deckCloudId = "deck_${now}"
        val deckId = studyDao.insertDeckWithBricks(
            deck = StudyDeckEntity(
                title = parsedDeck.deckTitle,
                subject = matchedSubject,
                classRoomId = classRoomId,
                cloudId = deckCloudId,
                sourceLanguage = lang,
                deckKind = parsedDeck.deckKind,
                targetLanguage = parsedDeck.targetLanguage,
                languageLevel = parsedDeck.languageLevel
            ),
            bricksFactory = { createdDeckId ->
                parsedDeck.bricks.mapIndexed { idx, brick ->
                    LearningBrickEntity(
                        deckId = createdDeckId,
                        title = brick.title,
                        learningGoal = brick.learningGoal,
                        difficulty = brick.difficulty,
                        orderIndex = brick.orderIndex,
                        status = BrickStatus.NOT_LEARNED,
                        brickType = brick.brickType,
                        taskContext = brick.taskContext,
                        cloudKey = "b_${now}_${idx + 1}",
                        targetPhrase = brick.targetPhrase,
                        nativeTranslation = brick.nativeTranslation,
                        pronunciation = brick.pronunciation,
                        exampleSentence = brick.exampleSentence,
                        exampleTranslation = brick.exampleTranslation
                    )
                }
            }
        )
        return SavedDeckInfo(deckId = deckId, subject = matchedSubject, title = parsedDeck.deckTitle)
    }

    suspend fun appendMaterialsToExistingDeck(
        deckId: Long,
        deckTitle: String,
        subject: String,
        existingBricks: List<LearningBrickEntity>,
        uris: List<Uri>,
        materialKind: UploadMaterialKind,
        profile: UserProfileConfig = UserProfileConfig()
    ): Int {
        val lang = LocaleHelper.normalizeLanguage(profile.appLanguage)
        val inputs = loadInputsWithBudget(uris, langOverride = lang)
        val newParsedBricks = aiService.analyzeMaterialsForExistingDeck(
            inputs = inputs,
            deckTitle = deckTitle,
            subject = subject,
            existingBrickTitles = existingBricks.map { it.title },
            materialKind = materialKind,
            profile = profile
        )
        val baseOrder = studyDao.getMaxOrderIndex(deckId)
        val now = System.currentTimeMillis()
        val entities = newParsedBricks.mapIndexed { idx, brick ->
            LearningBrickEntity(
                deckId = deckId,
                title = brick.title,
                learningGoal = brick.learningGoal,
                difficulty = brick.difficulty,
                orderIndex = baseOrder + idx + 1,
                status = BrickStatus.NOT_LEARNED,
                brickType = brick.brickType,
                taskContext = brick.taskContext,
                cloudKey = "b_${now}_${idx + 1}"
            )
        }
        if (entities.isNotEmpty()) {
            studyDao.insertBricks(entities)
            studyDao.updateDeckTranslations(deckId, "")
        }
        return entities.size
    }

    private suspend fun loadInputsWithBudget(
        uris: List<Uri>,
        langOverride: String? = null
    ): List<MultimodalInput> {
        val maxDimension = if (uris.size > 3) MAX_IMAGE_DIMENSION_MULTI else MAX_IMAGE_DIMENSION_SINGLE
        return withContext(Dispatchers.IO) {
            var runningBytes = 0
            uris.map { uri ->
                val (input, approxBytes) = loadMultimodalInput(uri, maxDimension, langOverride)
                runningBytes += approxBytes
                if (runningBytes > MAX_INLINE_BYTES) {
                    throw IllegalArgumentException(
                        str(R.string.error_files_too_large, langOverride = langOverride)
                    )
                }
                input
            }
        }
    }

    suspend fun updateDeckMetadata(deckId: Long, subject: String, title: String) {
        val cleanSubject = subject.trim().ifBlank { str(R.string.default_subject_general) }
        val cleanTitle = title.trim().ifBlank { str(R.string.default_deck_title) }
        studyDao.updateDeckMetadata(deckId = deckId, subject = cleanSubject, title = cleanTitle)
        studyDao.updateDeckTranslations(deckId = deckId, translationsJson = "")
    }

    suspend fun translateAndCacheDeck(deckId: Long, targetLang: String): Boolean {
        val normTarget = LocaleHelper.normalizeLanguage(targetLang)
        val latest = getDeckWithBricksById(deckId) ?: return false
        if (!DeckTranslationCache.needsTranslation(latest, normTarget)) {
            return false
        }
        val signature = DeckTranslationCache.computeSignature(latest)
        val translated = aiService.translateStudyDeck(
            deckTitle = latest.deck.title,
            subject = latest.deck.subject,
            bricks = latest.bricks.map { brick ->
                BrickTranslationInput(
                    brickId = brick.id,
                    title = brick.title,
                    learningGoal = brick.learningGoal,
                    taskContext = brick.taskContext,
                    targetPhrase = brick.targetPhrase,
                    nativeTranslation = brick.nativeTranslation,
                    exampleTranslation = brick.exampleTranslation
                )
            },
            targetLang = normTarget,
            courseTargetLanguage = latest.deck.targetLanguage
        )
        val brickOverlays = translated.bricks.associate { item ->
            item.brickId to TranslatedBrickOverlay(
                title = item.title,
                learningGoal = item.learningGoal,
                taskContext = item.taskContext,
                nativeTranslation = item.nativeTranslation,
                exampleTranslation = item.exampleTranslation
            )
        }
        val overlay = TranslatedDeckOverlay(
            signature = signature,
            title = translated.deckTitle,
            subject = translated.subject,
            bricks = brickOverlays
        )
        val updatedJson = DeckTranslationCache.mergeOverlay(
            existingRawJson = latest.deck.translationsJson,
            targetLang = normTarget,
            overlay = overlay
        )
        studyDao.updateDeckTranslations(deckId = deckId, translationsJson = updatedJson)
        return true
    }

    suspend fun updateBrickStatus(brickId: Long, status: BrickStatus) {
        studyDao.updateBrickStatus(brickId = brickId, status = status)
    }

    suspend fun updateBrickStatusAndReview(
        brickId: Long,
        status: BrickStatus,
        teacherReview: TeacherBrickReview,
        teacherFeedback: String?,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        studyDao.updateBrickStatusAndReview(
            brickId = brickId,
            status = status,
            teacherReview = teacherReview,
            teacherFeedback = teacherFeedback,
            updatedAt = updatedAt
        )
    }

    suspend fun deleteDeck(deckId: Long) {
        studyDao.deleteDeckById(deckId)
    }

    suspend fun getBricksForDeckSnapshot(deckId: Long): List<LearningBrickEntity> {
        return studyDao.getBricksForDeck(deckId)
    }

    suspend fun assignDeckToClassRoom(deckId: Long, classRoomId: Long?) {
        studyDao.updateDeckClassRoom(deckId = deckId, classRoomId = classRoomId)
    }

    suspend fun ensureDeckAndBrickCloudKeys(deckId: Long, uidPrefix: String): DeckWithBricks? {
        val deckWithBricks = studyDao.getDeckWithBricksById(deckId) ?: return null
        var changed = false
        val currentDeckCloudId = deckWithBricks.deck.cloudId
        if (currentDeckCloudId.isBlank()) {
            val prefix = uidPrefix.take(8).replace(Regex("[^a-zA-Z0-9_\\-]"), "").ifBlank { "local" }
            val generatedDeckId = sanitizeCloudKey("deck_${prefix}_${deckId}_${System.currentTimeMillis()}")
            studyDao.updateDeckCloudId(deckId, generatedDeckId)
            changed = true
        } else {
            val sanitizedDeckId = sanitizeCloudKey(currentDeckCloudId)
            if (sanitizedDeckId != currentDeckCloudId) {
                studyDao.updateDeckCloudId(deckId, sanitizedDeckId)
                changed = true
            }
        }
        deckWithBricks.bricks.forEachIndexed { idx, brick ->
            val currentKey = brick.cloudKey
            if (currentKey.isBlank()) {
                val key = sanitizeCloudKey("b_${brick.orderIndex}_${brick.id}_${idx + 1}")
                studyDao.updateBrickCloudKey(brick.id, key)
                changed = true
            } else {
                val sanitizedKey = sanitizeCloudKey(currentKey)
                if (sanitizedKey != currentKey) {
                    studyDao.updateBrickCloudKey(brick.id, sanitizedKey)
                    changed = true
                }
            }
        }
        val latest = if (changed) studyDao.getDeckWithBricksById(deckId) else deckWithBricks
        return latest?.copy(bricks = latest.bricks.sortedBy { it.orderIndex })
    }

    suspend fun getDecksWithBricksForClassRoom(classRoomId: Long): List<DeckWithBricks> {
        return studyDao.getDecksWithBricksForClassRoom(classRoomId).map {
            it.copy(bricks = it.bricks.sortedBy { b -> b.orderIndex })
        }
    }

    suspend fun addManualBrickToDeck(
        deckId: Long,
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?
    ) {
        val nextOrder = studyDao.getMaxOrderIndex(deckId) + 1
        val entity = LearningBrickEntity(
            deckId = deckId,
            title = title.trim().ifBlank { str(R.string.default_new_brick_title) },
            learningGoal = learningGoal.trim().ifBlank { str(R.string.default_new_brick_goal) },
            difficulty = difficulty.coerceIn(1, 3),
            orderIndex = nextOrder,
            status = BrickStatus.NOT_LEARNED,
            brickType = brickType,
            taskContext = taskContext?.trim()?.takeIf { it.isNotBlank() },
            cloudKey = "b_${System.currentTimeMillis()}_${nextOrder}"
        )
        studyDao.insertBricks(listOf(entity))
        studyDao.updateDeckTranslations(deckId, "")
    }

    suspend fun updateBrickDetails(
        brickId: Long,
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?
    ) {
        studyDao.updateBrickDetails(
            brickId = brickId,
            title = title.trim().ifBlank { str(R.string.default_new_brick_title) },
            learningGoal = learningGoal.trim().ifBlank { str(R.string.default_new_brick_goal) },
            difficulty = difficulty.coerceIn(1, 3),
            brickType = brickType,
            taskContext = taskContext?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun createClassRoom(
        name: String,
        subject: String,
        notes: String,
        cloudId: String = "",
        teacherId: String = ""
    ): Long {
        val cleanName = name.trim().ifBlank { str(R.string.default_new_class_name) }
        val cleanSubject = subject.trim().ifBlank { str(R.string.default_subject_general) }
        val codePrefix = cleanSubject
            .uppercase()
            .filter { it.isLetterOrDigit() }
            .take(3)
            .ifBlank { "KLS" }
        val suffixPool = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val codeSuffix = (1..3).map { suffixPool.random() }.joinToString("")
        return studyDao.insertClassRoom(
            ClassRoomEntity(
                name = cleanName,
                subject = cleanSubject,
                joinCode = "$codePrefix-$codeSuffix",
                notes = notes.trim(),
                cloudId = cloudId,
                teacherId = teacherId,
                isJoinedAsStudent = false
            )
        )
    }

    suspend fun updateClassRoomCloudMetadata(
        classRoomId: Long,
        cloudId: String,
        teacherId: String,
        name: String,
        subject: String,
        joinCode: String,
        notes: String,
        isJoinedAsStudent: Boolean
    ) {
        studyDao.updateClassRoomMetadata(
            classRoomId = classRoomId,
            cloudId = cloudId,
            teacherId = teacherId,
            name = name,
            subject = subject,
            joinCode = joinCode,
            notes = notes,
            isJoinedAsStudent = isJoinedAsStudent
        )
    }

    suspend fun getClassRoomsSnapshot(): List<ClassRoomWithDetails> = studyDao.getClassRoomsSnapshot()

    suspend fun deleteClassRoom(classRoomId: Long) {
        studyDao.clearClassRoomFromDecks(classRoomId)
        studyDao.deleteClassRoomById(classRoomId)
    }

    suspend fun addStudentToClass(classRoomId: Long, name: String, note: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        studyDao.insertClassStudent(
            ClassStudentEntity(
                classRoomId = classRoomId,
                name = cleanName,
                progressPercent = 0,
                note = note.trim()
            )
        )
    }

    suspend fun updateStudentProgress(studentId: Long, progressPercent: Int) {
        studyDao.updateClassStudentProgress(
            studentId = studentId,
            progressPercent = progressPercent.coerceIn(0, 100)
        )
    }

    suspend fun updateStudentDetails(studentId: Long, progressPercent: Int, note: String) {
        studyDao.updateClassStudentDetails(
            studentId = studentId,
            progressPercent = progressPercent.coerceIn(0, 100),
            note = note.trim()
        )
    }

    suspend fun deleteStudentFromClass(studentId: Long) {
        studyDao.deleteClassStudentById(studentId)
    }

    suspend fun getDeckWithBricksById(deckId: Long): DeckWithBricks? {
        return studyDao.getDeckWithBricksById(deckId)?.let { deckWithBricks ->
            deckWithBricks.copy(bricks = deckWithBricks.bricks.sortedBy { it.orderIndex })
        }
    }

    suspend fun getClassRoomById(classRoomId: Long): ClassRoomEntity? {
        return studyDao.getClassRoomById(classRoomId)
    }

    suspend fun getClassStudentById(studentId: Long): ClassStudentEntity? {
        return studyDao.getClassStudentById(studentId)
    }

    suspend fun joinClassByCode(joinCode: String, studentName: String, studentUid: String = ""): String? {
        val cleanCode = joinCode.trim()
        val cleanName = studentName.trim()
        if (cleanCode.isBlank() || cleanName.isBlank()) return null
        val classRoom = studyDao.getClassRoomByJoinCode(cleanCode) ?: return null
        if (!classRoom.isJoinedAsStudent) {
            studyDao.updateClassRoomMetadata(
                classRoomId = classRoom.id,
                cloudId = classRoom.cloudId,
                teacherId = classRoom.teacherId,
                name = classRoom.name,
                subject = classRoom.subject,
                joinCode = classRoom.joinCode,
                notes = classRoom.notes,
                isJoinedAsStudent = true
            )
        }
        val existingStudents = studyDao.getStudentsForClassRoom(classRoom.id)
        val alreadyListed = (studentUid.isNotBlank() && existingStudents.any { it.studentUid == studentUid }) ||
            existingStudents.any { it.name.equals(cleanName, ignoreCase = true) }
        if (!alreadyListed) {
            studyDao.insertClassStudent(
                ClassStudentEntity(
                    classRoomId = classRoom.id,
                    name = cleanName,
                    progressPercent = 0,
                    note = "",
                    studentUid = studentUid
                )
            )
        }
        return classRoom.name
    }

    suspend fun upsertCloudJoinedClassRoom(
        cloudId: String,
        teacherId: String,
        name: String,
        subject: String,
        joinCode: String,
        notes: String = "",
        studentName: String,
        studentUid: String = ""
    ): String {
        val cleanCode = joinCode.trim().uppercase()
        val cleanName = name.trim().ifBlank { str(R.string.default_class_subject) }
        val cleanSubject = subject.trim().ifBlank { str(R.string.default_subject_general) }
        val existing = (if (cloudId.isNotBlank()) studyDao.getClassRoomByCloudId(cloudId) else null)
            ?: studyDao.getClassRoomByJoinCode(cleanCode)

        val classRoomId = if (existing == null) {
            studyDao.insertClassRoom(
                ClassRoomEntity(
                    name = cleanName,
                    subject = cleanSubject,
                    joinCode = cleanCode,
                    notes = notes.trim(),
                    cloudId = cloudId,
                    teacherId = teacherId,
                    isJoinedAsStudent = true
                )
            )
        } else {
            if (!existing.isJoinedAsStudent || existing.cloudId != cloudId || existing.teacherId != teacherId) {
                studyDao.updateClassRoomMetadata(
                    classRoomId = existing.id,
                    cloudId = cloudId.ifBlank { existing.cloudId },
                    teacherId = teacherId.ifBlank { existing.teacherId },
                    name = cleanName,
                    subject = cleanSubject,
                    joinCode = cleanCode,
                    notes = notes.trim().ifBlank { existing.notes },
                    isJoinedAsStudent = true
                )
            }
            existing.id
        }

        val cleanStudent = studentName.trim().ifBlank { str(R.string.role_student_fallback) }
        val existingStudents = studyDao.getStudentsForClassRoom(classRoomId)
        val matchingStudent = (if (studentUid.isNotBlank()) {
            existingStudents.firstOrNull { it.studentUid == studentUid }
        } else null) ?: existingStudents.firstOrNull { it.name.equals(cleanStudent, ignoreCase = true) }

        if (matchingStudent == null) {
            studyDao.insertClassStudent(
                ClassStudentEntity(
                    classRoomId = classRoomId,
                    name = cleanStudent,
                    progressPercent = 0,
                    note = "",
                    studentUid = studentUid
                )
            )
        } else if (studentUid.isNotBlank() && matchingStudent.studentUid != studentUid) {
            studyDao.updateClassStudentFromCloud(
                studentId = matchingStudent.id,
                studentUid = studentUid,
                name = cleanStudent,
                progressPercent = matchingStudent.progressPercent,
                note = matchingStudent.note
            )
        }
        return existing?.name ?: cleanName
    }

    suspend fun applyLocalStudentBrickReview(
        studentId: Long,
        brickKey: String,
        deckCloudId: String,
        status: BrickStatus,
        review: TeacherBrickReview,
        feedback: String?,
        overallProgressPercent: Int
    ) {
        val student = studyDao.getClassStudentById(studentId) ?: return
        val safeBrickKey = sanitizeCloudKey(brickKey)
        val safeDeckId = sanitizeCloudKey(deckCloudId)
        val map = decodeStudentBrickStates(student.brickStatesJson).toMutableMap()
        map[safeBrickKey] = StudentBrickState(
            brickKey = safeBrickKey,
            deckCloudId = safeDeckId,
            status = status,
            teacherReview = review,
            teacherFeedback = feedback?.trim()?.takeIf { it.isNotBlank() },
            updatedAt = System.currentTimeMillis()
        )
        studyDao.updateClassStudentBrickStates(
            studentId = studentId,
            progressPercent = overallProgressPercent.coerceIn(0, 100),
            brickStatesJson = encodeStudentBrickStates(map)
        )
    }

    private suspend fun syncSharedDecksForClass(
        localClassId: Long,
        sharedDecks: List<FirestoreSharedDeck>,
        brickStates: Map<String, StudentBrickState>,
        isStudentView: Boolean
    ) {
        val remoteDeckIds = sharedDecks.map { it.deckCloudId.ifBlank { it.id } }.filter { it.isNotBlank() }.toSet()
        for (remoteDeck in sharedDecks) {
            val remoteDeckId = remoteDeck.deckCloudId.ifBlank { remoteDeck.id }
            if (remoteDeckId.isBlank()) continue
            val existingDeck = studyDao.getDeckWithBricksByCloudId(remoteDeckId)
            if (existingDeck == null) {
                studyDao.insertDeckWithBricks(
                    deck = StudyDeckEntity(
                        title = remoteDeck.title.ifBlank { str(R.string.default_deck_title) },
                        subject = remoteDeck.subject.ifBlank { str(R.string.default_subject_general) },
                        classRoomId = localClassId,
                        cloudId = remoteDeckId,
                        deckKind = remoteDeck.deckKind.ifBlank { "STANDARD" },
                        targetLanguage = remoteDeck.targetLanguage,
                        languageLevel = remoteDeck.languageLevel
                    ),
                    bricksFactory = { createdDeckId ->
                        remoteDeck.bricks.mapIndexed { idx, rBrick ->
                            val bKey = sanitizeCloudKey(rBrick.brickKey.ifBlank { "b_${rBrick.orderIndex}_${idx + 1}" })
                            val bState = resolveStudentBrickState(brickStates, bKey, remoteDeckId)
                            val parsedType = runCatching {
                                BrickType.valueOf(rBrick.brickType)
                            }.getOrDefault(BrickType.THEORY)
                            LearningBrickEntity(
                                deckId = createdDeckId,
                                title = rBrick.title.ifBlank { str(R.string.default_brick_title, idx + 1) },
                                learningGoal = rBrick.learningGoal,
                                difficulty = rBrick.difficulty.coerceIn(1, 3),
                                orderIndex = rBrick.orderIndex,
                                status = bState?.status ?: BrickStatus.NOT_LEARNED,
                                brickType = parsedType,
                                taskContext = rBrick.taskContext,
                                cloudKey = bKey,
                                teacherReview = bState?.teacherReview ?: TeacherBrickReview.NONE,
                                teacherFeedback = bState?.teacherFeedback,
                                updatedAt = bState?.updatedAt ?: System.currentTimeMillis(),
                                targetPhrase = rBrick.targetPhrase,
                                nativeTranslation = rBrick.nativeTranslation,
                                pronunciation = rBrick.pronunciation,
                                exampleSentence = rBrick.exampleSentence,
                                exampleTranslation = rBrick.exampleTranslation
                            )
                        }
                    }
                )
            } else {
                val deckEntity = existingDeck.deck
                if (deckEntity.classRoomId != localClassId) {
                    studyDao.updateDeckClassRoom(deckEntity.id, localClassId)
                }
                if (deckEntity.title != remoteDeck.title || deckEntity.subject != remoteDeck.subject) {
                    studyDao.updateDeckMetadata(
                        deckId = deckEntity.id,
                        subject = remoteDeck.subject.ifBlank { deckEntity.subject },
                        title = remoteDeck.title.ifBlank { deckEntity.title }
                    )
                }
                val remoteKind = remoteDeck.deckKind.ifBlank { "STANDARD" }
                if (deckEntity.deckKind != remoteKind ||
                    deckEntity.targetLanguage != remoteDeck.targetLanguage ||
                    deckEntity.languageLevel != remoteDeck.languageLevel
                ) {
                    studyDao.updateDeckLanguageMetadata(
                        deckId = deckEntity.id,
                        deckKind = remoteKind,
                        targetLanguage = remoteDeck.targetLanguage,
                        languageLevel = remoteDeck.languageLevel
                    )
                }

                val existingBricksBySanitizedKey = existingDeck.bricks.associateBy { sanitizeCloudKey(it.cloudKey) }
                val newEntities = mutableListOf<LearningBrickEntity>()
                remoteDeck.bricks.forEachIndexed { idx, rBrick ->
                    val bKey = sanitizeCloudKey(rBrick.brickKey.ifBlank { "b_${rBrick.orderIndex}_${idx + 1}" })
                    val bState = resolveStudentBrickState(brickStates, bKey, remoteDeckId)
                    val parsedType = runCatching {
                        BrickType.valueOf(rBrick.brickType)
                    }.getOrDefault(BrickType.THEORY)
                    val localBrick = existingBricksBySanitizedKey[bKey]
                        ?: existingDeck.bricks.firstOrNull {
                            it.orderIndex == rBrick.orderIndex && it.title.equals(rBrick.title, ignoreCase = true)
                        }
                    if (localBrick == null) {
                        newEntities.add(
                            LearningBrickEntity(
                                deckId = deckEntity.id,
                                title = rBrick.title.ifBlank { str(R.string.default_brick_title, idx + 1) },
                                learningGoal = rBrick.learningGoal,
                                difficulty = rBrick.difficulty.coerceIn(1, 3),
                                orderIndex = rBrick.orderIndex,
                                status = bState?.status ?: BrickStatus.NOT_LEARNED,
                                brickType = parsedType,
                                taskContext = rBrick.taskContext,
                                cloudKey = bKey,
                                teacherReview = bState?.teacherReview ?: TeacherBrickReview.NONE,
                                teacherFeedback = bState?.teacherFeedback,
                                updatedAt = bState?.updatedAt ?: System.currentTimeMillis(),
                                targetPhrase = rBrick.targetPhrase,
                                nativeTranslation = rBrick.nativeTranslation,
                                pronunciation = rBrick.pronunciation,
                                exampleSentence = rBrick.exampleSentence,
                                exampleTranslation = rBrick.exampleTranslation
                            )
                        )
                    } else {
                        if (localBrick.cloudKey != bKey && bKey.isNotBlank()) {
                            studyDao.updateBrickCloudKey(localBrick.id, bKey)
                        }
                        if (isStudentView &&
                            (localBrick.title != rBrick.title ||
                                localBrick.learningGoal != rBrick.learningGoal ||
                                localBrick.difficulty != rBrick.difficulty.coerceIn(1, 3) ||
                                localBrick.brickType != parsedType ||
                                localBrick.taskContext != rBrick.taskContext ||
                                localBrick.targetPhrase != rBrick.targetPhrase ||
                                localBrick.nativeTranslation != rBrick.nativeTranslation)
                        ) {
                            studyDao.updateLanguageBrickDetails(
                                brickId = localBrick.id,
                                title = rBrick.title.ifBlank { localBrick.title },
                                learningGoal = rBrick.learningGoal.ifBlank { localBrick.learningGoal },
                                difficulty = rBrick.difficulty.coerceIn(1, 3),
                                brickType = parsedType,
                                taskContext = rBrick.taskContext,
                                targetPhrase = rBrick.targetPhrase,
                                nativeTranslation = rBrick.nativeTranslation,
                                pronunciation = rBrick.pronunciation,
                                exampleSentence = rBrick.exampleSentence,
                                exampleTranslation = rBrick.exampleTranslation,
                                updatedAt = localBrick.updatedAt
                            )
                        }
                        if (isStudentView && bState != null) {
                            val remoteNewer = bState.updatedAt > localBrick.updatedAt
                            val stateDiffers = localBrick.teacherReview != bState.teacherReview ||
                                localBrick.teacherFeedback != bState.teacherFeedback ||
                                (bState.teacherReview != TeacherBrickReview.NONE && localBrick.status != bState.status)
                            if (remoteNewer || (bState.teacherReview != TeacherBrickReview.NONE && stateDiffers)) {
                                studyDao.updateBrickStatusAndReview(
                                    brickId = localBrick.id,
                                    status = bState.status,
                                    teacherReview = bState.teacherReview,
                                    teacherFeedback = bState.teacherFeedback,
                                    updatedAt = bState.updatedAt.coerceAtLeast(localBrick.updatedAt)
                                )
                            }
                        }
                    }
                }
                if (newEntities.isNotEmpty()) {
                    studyDao.insertBricks(newEntities)
                }
            }
        }

        // If a checklist was unassigned from this classroom by the teacher, unlink on student side
        if (isStudentView) {
            studyDao.getDecksWithBricksForClassRoom(localClassId)
                .filter { it.deck.cloudId.isNotBlank() && it.deck.cloudId !in remoteDeckIds }
                .forEach { studyDao.updateDeckClassRoom(it.deck.id, null) }
        }
    }

    suspend fun syncTeacherCloudClassroomsToLocal(
        remoteClassrooms: List<TeacherCloudClassroomBundle>,
        currentUid: String
    ) {
        val remoteCloudIds = remoteClassrooms.map { it.classroom.classId.ifBlank { it.classroom.id } }.toSet()
        for (bundle in remoteClassrooms) {
            val remoteClass = bundle.classroom
            val remoteStudents = bundle.students
            val remoteClassId = remoteClass.classId.ifBlank { remoteClass.id }
            val cleanCode = remoteClass.joinCode.trim().uppercase()
            val existing = (if (remoteClassId.isNotBlank()) studyDao.getClassRoomByCloudId(remoteClassId) else null)
                ?: studyDao.getClassRoomByJoinCode(cleanCode)

            val localClassId = if (existing == null) {
                studyDao.insertClassRoom(
                    ClassRoomEntity(
                        name = remoteClass.name.ifBlank { str(R.string.default_class_subject) },
                        subject = remoteClass.subject.ifBlank { str(R.string.default_subject_general) },
                        joinCode = cleanCode,
                        notes = remoteClass.notes,
                        cloudId = remoteClassId,
                        teacherId = remoteClass.teacherId.ifBlank { currentUid },
                        isJoinedAsStudent = currentUid in remoteClass.memberUids
                    )
                )
            } else {
                val targetJoinedFlag = existing.isJoinedAsStudent || (currentUid in remoteClass.memberUids)
                val targetTeacherId = remoteClass.teacherId.ifBlank { existing.teacherId.ifBlank { currentUid } }
                if (existing.cloudId != remoteClassId ||
                    existing.teacherId != targetTeacherId ||
                    existing.name != remoteClass.name ||
                    existing.subject != remoteClass.subject ||
                    existing.joinCode != cleanCode ||
                    existing.notes != remoteClass.notes ||
                    existing.isJoinedAsStudent != targetJoinedFlag
                ) {
                    studyDao.updateClassRoomMetadata(
                        classRoomId = existing.id,
                        cloudId = remoteClassId,
                        teacherId = targetTeacherId,
                        name = remoteClass.name.ifBlank { existing.name },
                        subject = remoteClass.subject.ifBlank { existing.subject },
                        joinCode = cleanCode.ifBlank { existing.joinCode },
                        notes = remoteClass.notes,
                        isJoinedAsStudent = targetJoinedFlag
                    )
                }
                existing.id
            }

            syncSharedDecksForClass(
                localClassId = localClassId,
                sharedDecks = bundle.sharedDecks,
                brickStates = emptyMap(),
                isStudentView = false
            )

            val existingStudents = studyDao.getStudentsForClassRoom(localClassId)
            val remoteStudentUids = remoteStudents.map { it.studentUid.ifBlank { it.id } }.filter { it.isNotBlank() }.toSet()

            for (remoteStudent in remoteStudents) {
                val sUid = remoteStudent.studentUid.ifBlank { remoteStudent.id }
                val sName = remoteStudent.studentName.ifBlank { str(R.string.role_student_fallback) }
                val brickStatesEncoded = encodeStudentBrickStates(extractStudentBrickStates(remoteStudent))
                val match = existingStudents.firstOrNull {
                    (sUid.isNotBlank() && it.studentUid == sUid) ||
                        (it.studentUid.isBlank() && it.name.equals(sName, ignoreCase = true))
                }
                if (match == null) {
                    studyDao.insertClassStudent(
                        ClassStudentEntity(
                            classRoomId = localClassId,
                            name = sName,
                            progressPercent = remoteStudent.progressPercent.coerceIn(0, 100),
                            note = remoteStudent.teacherNote,
                            studentUid = sUid,
                            brickStatesJson = brickStatesEncoded
                        )
                    )
                } else if (match.studentUid != sUid ||
                    match.name != sName ||
                    match.progressPercent != remoteStudent.progressPercent.coerceIn(0, 100) ||
                    match.note != remoteStudent.teacherNote ||
                    match.brickStatesJson != brickStatesEncoded
                ) {
                    studyDao.updateClassStudentFromCloud(
                        studentId = match.id,
                        studentUid = sUid,
                        name = sName,
                        progressPercent = remoteStudent.progressPercent.coerceIn(0, 100),
                        note = remoteStudent.teacherNote,
                        brickStatesJson = brickStatesEncoded
                    )
                }
            }

            // Remove cloud-synced students no longer present in Firestore for this classroom
            existingStudents
                .filter { it.studentUid.isNotBlank() && it.studentUid !in remoteStudentUids }
                .forEach { studyDao.deleteClassStudentById(it.id) }
        }

        // Remove stale cloud classrooms previously synced for this teacher if deleted elsewhere
        studyDao.getClassRoomsSnapshot()
            .filter {
                it.classRoom.teacherId == currentUid &&
                    it.classRoom.cloudId.isNotBlank() &&
                    it.classRoom.cloudId !in remoteCloudIds &&
                    !it.classRoom.isJoinedAsStudent
            }
            .forEach {
                studyDao.clearClassRoomFromDecks(it.classRoom.id)
                studyDao.deleteClassRoomById(it.classRoom.id)
            }
    }

    suspend fun syncStudentCloudClassroomsToLocal(
        remoteClassrooms: List<StudentCloudClassroomBundle>,
        currentUid: String,
        fallbackStudentName: String
    ) {
        val remoteCloudIds = remoteClassrooms.map { it.classroom.classId.ifBlank { it.classroom.id } }.toSet()
        for (bundle in remoteClassrooms) {
            val remoteClass = bundle.classroom
            val myProgress = bundle.myProgress
            val remoteClassId = remoteClass.classId.ifBlank { remoteClass.id }
            val cleanCode = remoteClass.joinCode.trim().uppercase()
            val existing = (if (remoteClassId.isNotBlank()) studyDao.getClassRoomByCloudId(remoteClassId) else null)
                ?: studyDao.getClassRoomByJoinCode(cleanCode)

            val localClassId = if (existing == null) {
                studyDao.insertClassRoom(
                    ClassRoomEntity(
                        name = remoteClass.name.ifBlank { str(R.string.default_class_subject) },
                        subject = remoteClass.subject.ifBlank { str(R.string.default_subject_general) },
                        joinCode = cleanCode,
                        notes = remoteClass.notes,
                        cloudId = remoteClassId,
                        teacherId = remoteClass.teacherId,
                        isJoinedAsStudent = true
                    )
                )
            } else {
                if (existing.cloudId != remoteClassId ||
                    existing.teacherId != remoteClass.teacherId ||
                    existing.name != remoteClass.name ||
                    existing.subject != remoteClass.subject ||
                    existing.joinCode != cleanCode ||
                    existing.notes != remoteClass.notes ||
                    !existing.isJoinedAsStudent
                ) {
                    studyDao.updateClassRoomMetadata(
                        classRoomId = existing.id,
                        cloudId = remoteClassId,
                        teacherId = remoteClass.teacherId.ifBlank { existing.teacherId },
                        name = remoteClass.name.ifBlank { existing.name },
                        subject = remoteClass.subject.ifBlank { existing.subject },
                        joinCode = cleanCode.ifBlank { existing.joinCode },
                        notes = remoteClass.notes,
                        isJoinedAsStudent = true
                    )
                }
                existing.id
            }

            val parsedBrickStates = extractStudentBrickStates(myProgress)
            syncSharedDecksForClass(
                localClassId = localClassId,
                sharedDecks = bundle.sharedDecks,
                brickStates = parsedBrickStates,
                isStudentView = remoteClass.teacherId != currentUid
            )

            if (myProgress != null) {
                val existingStudents = studyDao.getStudentsForClassRoom(localClassId)
                val sName = myProgress.studentName.ifBlank {
                    fallbackStudentName.ifBlank { str(R.string.role_student_fallback) }
                }
                val brickStatesEncoded = encodeStudentBrickStates(parsedBrickStates)
                val match = existingStudents.firstOrNull {
                    it.studentUid == currentUid || (it.studentUid.isBlank() && it.name.equals(sName, ignoreCase = true))
                }
                if (match == null) {
                    studyDao.insertClassStudent(
                        ClassStudentEntity(
                            classRoomId = localClassId,
                            name = sName,
                            progressPercent = myProgress.progressPercent.coerceIn(0, 100),
                            note = myProgress.teacherNote,
                            studentUid = currentUid,
                            brickStatesJson = brickStatesEncoded
                        )
                    )
                } else if (match.studentUid != currentUid ||
                    match.name != sName ||
                    match.progressPercent != myProgress.progressPercent.coerceIn(0, 100) ||
                    match.note != myProgress.teacherNote ||
                    match.brickStatesJson != brickStatesEncoded
                ) {
                    studyDao.updateClassStudentFromCloud(
                        studentId = match.id,
                        studentUid = currentUid,
                        name = sName,
                        progressPercent = myProgress.progressPercent.coerceIn(0, 100),
                        note = myProgress.teacherNote,
                        brickStatesJson = brickStatesEncoded
                    )
                }
            }
        }

        // Clean up student classrooms if the student was removed from a cloud class
        studyDao.getClassRoomsSnapshot()
            .filter {
                it.classRoom.isJoinedAsStudent &&
                    it.classRoom.teacherId != currentUid &&
                    it.classRoom.cloudId.isNotBlank() &&
                    it.classRoom.cloudId !in remoteCloudIds
            }
            .forEach {
                studyDao.clearClassRoomFromDecks(it.classRoom.id)
                studyDao.deleteClassRoomById(it.classRoom.id)
            }
    }

    suspend fun getOrGenerateBrickHelp(
        deck: StudyDeckEntity,
        brick: LearningBrickEntity,
        forceRefresh: Boolean = false,
        profile: UserProfileConfig = UserProfileConfig()
    ): BrickHelpContent {
        val targetLang = profile.appLanguage.lowercase().ifBlank { "de" }
        if (!forceRefresh && !brick.cachedHelpJson.isNullOrBlank()) {
            runCatching { BrickHelpContent.fromJsonString(brick.cachedHelpJson) }
                .getOrNull()
                ?.takeIf {
                    it.lang.equals(targetLang, ignoreCase = true) &&
                        it.version >= BrickHelpContent.CURRENT_HELP_VERSION
                }
                ?.let { return it }
        }

        val help = aiService.generateBrickHelp(
            deckTitle = deck.title,
            subject = deck.subject,
            brickTitle = brick.title,
            learningGoal = brick.learningGoal,
            brickType = brick.brickType,
            taskContext = brick.taskContext,
            profile = profile,
            targetLanguageCode = deck.targetLanguage,
            targetPhrase = brick.targetPhrase,
            nativeTranslation = brick.nativeTranslation,
            exampleSentence = brick.exampleSentence
        )
        studyDao.updateBrickHelp(brickId = brick.id, helpJson = help.toJsonString())
        return help
    }

    suspend fun getOrGenerateBrickQuiz(
        deck: StudyDeckEntity,
        brick: LearningBrickEntity,
        forceRefresh: Boolean = false,
        profile: UserProfileConfig = UserProfileConfig()
    ): BrickQuizSet {
        val targetLang = profile.appLanguage.lowercase().ifBlank { "de" }
        if (!forceRefresh) {
            if (!brick.cachedQuizJson.isNullOrBlank()) {
                runCatching { BrickQuizSet.fromJsonString(brick.cachedQuizJson) }
                    .getOrNull()
                    ?.takeIf { QuizValidator.isUsableSet(it, targetLang) }
                    ?.let { return it }
            }
        }

        // Programmatic flow: generate, validate, retry once - and only then fall
        // back to a deterministic quiz built from the brick's own data.
        repeat(MAX_GENERATION_ATTEMPTS) { attempt ->
            val generated = generateBrickQuizOrNull(deck, brick, profile, attempt)
            if (generated != null && QuizValidator.isUsableSet(generated, targetLang)) {
                studyDao.updateBrickQuiz(brickId = brick.id, quizJson = generated.toJsonString())
                return generated
            }
        }

        val fallback = buildFallbackQuiz(brick, targetLang)
        if (QuizValidator.isUsableSet(fallback, targetLang)) {
            Log.w(TAG, "Using deterministic fallback quiz for brick ${brick.id}")
            studyDao.updateBrickQuiz(brickId = brick.id, quizJson = fallback.toJsonString())
            return fallback
        }
        throw IllegalStateException(str(R.string.error_quiz_failed))
    }

    private suspend fun generateBrickQuizOrNull(
        deck: StudyDeckEntity,
        brick: LearningBrickEntity,
        profile: UserProfileConfig,
        attempt: Int
    ): BrickQuizSet? = try {
        aiService.generateBrickQuiz(
            deckTitle = deck.title,
            subject = deck.subject,
            brickTitle = brick.title,
            learningGoal = brick.learningGoal,
            brickType = brick.brickType,
            taskContext = brick.taskContext,
            profile = profile,
            targetLanguageCode = deck.targetLanguage,
            targetPhrase = brick.targetPhrase,
            nativeTranslation = brick.nativeTranslation,
            exampleSentence = brick.exampleSentence
        )
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "Brick quiz generation timed out (attempt ${attempt + 1})", e)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Brick quiz generation failed (attempt ${attempt + 1}): ${e.message}", e)
        null
    }

    private suspend fun buildFallbackQuiz(
        brick: LearningBrickEntity,
        targetLang: String
    ): BrickQuizSet {
        val siblings = runCatching { studyDao.getBricksForDeck(brick.deckId) }
            .getOrDefault(emptyList())
            .filter { it.id != brick.id }
        return fallbackQuizFor(brick, siblings, targetLang)
    }

    private fun fallbackQuizFor(
        brick: LearningBrickEntity,
        siblingBricks: List<LearningBrickEntity>,
        targetLang: String
    ): BrickQuizSet = BrickQuizFallback.build(
        brick = brick,
        siblingBricks = siblingBricks,
        lang = targetLang,
        strings = BrickQuizFallback.Strings(
            meaningPrompt = str(R.string.fallback_quiz_meaning_prompt, langOverride = targetLang),
            typedPrompt = str(R.string.fallback_quiz_typed_prompt, langOverride = targetLang),
            orderPrompt = str(R.string.fallback_quiz_order_prompt, langOverride = targetLang),
            titlePrompt = str(R.string.fallback_quiz_title_prompt, langOverride = targetLang),
            feedback = str(R.string.quiz_correct, langOverride = targetLang)
        )
    )

    suspend fun prefetchMissingQuizzesForDeck(
        deckId: Long,
        deckTitle: String,
        subject: String,
        profile: UserProfileConfig = UserProfileConfig()
    ) {
        val targetLang = profile.appLanguage.lowercase().ifBlank { "de" }
        val deckWithBricks = getDeckWithBricksById(deckId) ?: return
        val localizedDeck = DeckTranslationCache.projectForLanguage(
            deckWithBricks = deckWithBricks,
            targetLang = targetLang,
            localizedGeneralSubject = str(R.string.default_subject_general, langOverride = targetLang)
        )
        val effectiveTitle = deckTitle.ifBlank { localizedDeck.deck.title }
        val effectiveSubject = subject.ifBlank { localizedDeck.deck.subject }
        val bricks = localizedDeck.bricks
        val missing = bricks.filter { brick ->
            val cachedQuiz = brick.cachedQuizJson?.let { raw ->
                runCatching { BrickQuizSet.fromJsonString(raw) }.getOrNull()
            }
            !QuizValidator.isUsableSet(cachedQuiz, targetLang)
        }
        if (missing.isEmpty()) return

        missing.chunked(2).forEach { chunk ->
            val inputs = chunk.map { brick ->
                BrickQuizInput(
                    brickId = brick.id,
                    orderIndex = brick.orderIndex,
                    title = brick.title,
                    learningGoal = brick.learningGoal,
                    brickType = brick.brickType,
                    taskContext = brick.taskContext,
                    targetPhrase = brick.targetPhrase,
                    nativeTranslation = brick.nativeTranslation,
                    exampleSentence = brick.exampleSentence
                )
            }
            var pendingInputs = inputs
            val collected = mutableMapOf<Long, BrickQuizSet>()
            repeat(MAX_GENERATION_ATTEMPTS) {
                if (pendingInputs.isEmpty()) return@repeat
                val generatedMap = try {
                    aiService.generateBatchDeckQuizzes(
                        deckTitle = effectiveTitle,
                        subject = effectiveSubject,
                        bricks = pendingInputs,
                        profile = profile,
                        targetLanguageCode = localizedDeck.deck.targetLanguage
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Batch quiz generation failed: ${e.message}", e)
                    emptyMap()
                }
                generatedMap.forEach { (brickId, quizSet) ->
                    if (QuizValidator.isUsableSet(quizSet, targetLang)) {
                        collected[brickId] = quizSet
                    }
                }
                pendingInputs = pendingInputs.filter { it.brickId !in collected }
            }

            collected.forEach { (brickId, quizSet) ->
                studyDao.updateBrickQuiz(brickId = brickId, quizJson = quizSet.toJsonString())
            }

            // Bricks the AI could not deliver get a deterministic fallback quiz.
            if (pendingInputs.isNotEmpty()) {
                val bricksById = chunk.associateBy { it.id }
                pendingInputs.forEach { input ->
                    val brick = bricksById[input.brickId] ?: return@forEach
                    val fallback = fallbackQuizFor(
                        brick = brick,
                        siblingBricks = bricks.filter { sibling -> sibling.id != brick.id },
                        targetLang = targetLang
                    )
                    if (fallback.questions.isNotEmpty()) {
                        Log.w(TAG, "Using deterministic fallback quiz for brick ${brick.id}")
                        studyDao.updateBrickQuiz(brickId = brick.id, quizJson = fallback.toJsonString())
                    }
                }
            }
        }
    }

    suspend fun exportBackupToUri(uri: Uri): Int {
        val decks = studyDao.getAllDecksWithBricksSnapshot()
        val root = JSONObject().apply {
            // v2: deck/brick cloud linkage, class assignment, teacher review and
            // cached translations are included so a restore is lossless.
            put("formatVersion", 2)
            put("exportedAt", System.currentTimeMillis())
            val decksArray = JSONArray()
            decks.forEach { deckWithBricks ->
                val deckObj = JSONObject().apply {
                    put("title", deckWithBricks.deck.title)
                    put("subject", deckWithBricks.deck.subject)
                    put("createdAt", deckWithBricks.deck.createdAt)
                    if (deckWithBricks.deck.sourceLanguage.isNotBlank()) {
                        put("sourceLanguage", deckWithBricks.deck.sourceLanguage)
                    }
                    if (deckWithBricks.deck.deckKind != "STANDARD") {
                        put("deckKind", deckWithBricks.deck.deckKind)
                    }
                    if (deckWithBricks.deck.targetLanguage.isNotBlank()) {
                        put("targetLanguage", deckWithBricks.deck.targetLanguage)
                    }
                    if (deckWithBricks.deck.languageLevel.isNotBlank()) {
                        put("languageLevel", deckWithBricks.deck.languageLevel)
                    }
                    if (deckWithBricks.deck.classRoomId != null) {
                        put("classRoomId", deckWithBricks.deck.classRoomId)
                    }
                    if (deckWithBricks.deck.cloudId.isNotBlank()) {
                        put("cloudId", deckWithBricks.deck.cloudId)
                    }
                    if (deckWithBricks.deck.translationsJson.isNotBlank()) {
                        put("translationsJson", deckWithBricks.deck.translationsJson)
                    }
                    val bricksArray = JSONArray()
                    deckWithBricks.bricks.sortedBy { it.orderIndex }.forEach { brick ->
                        bricksArray.put(
                            JSONObject().apply {
                                put("title", brick.title)
                                put("learningGoal", brick.learningGoal)
                                put("difficulty", brick.difficulty)
                                put("orderIndex", brick.orderIndex)
                                put("status", brick.status.name)
                                put("brickType", brick.brickType.name)
                                if (!brick.taskContext.isNullOrBlank()) {
                                    put("taskContext", brick.taskContext)
                                }
                                if (!brick.targetPhrase.isNullOrBlank()) {
                                    put("targetPhrase", brick.targetPhrase)
                                }
                                if (!brick.nativeTranslation.isNullOrBlank()) {
                                    put("nativeTranslation", brick.nativeTranslation)
                                }
                                if (!brick.pronunciation.isNullOrBlank()) {
                                    put("pronunciation", brick.pronunciation)
                                }
                                if (!brick.exampleSentence.isNullOrBlank()) {
                                    put("exampleSentence", brick.exampleSentence)
                                }
                                if (!brick.exampleTranslation.isNullOrBlank()) {
                                    put("exampleTranslation", brick.exampleTranslation)
                                }
                                if (!brick.cachedHelpJson.isNullOrBlank()) {
                                    put("cachedHelpJson", brick.cachedHelpJson)
                                }
                                if (!brick.cachedQuizJson.isNullOrBlank()) {
                                    put("cachedQuizJson", brick.cachedQuizJson)
                                }
                                if (brick.cloudKey.isNotBlank()) {
                                    put("cloudKey", brick.cloudKey)
                                }
                                if (brick.teacherReview != TeacherBrickReview.NONE) {
                                    put("teacherReview", brick.teacherReview.name)
                                }
                                if (!brick.teacherFeedback.isNullOrBlank()) {
                                    put("teacherFeedback", brick.teacherFeedback)
                                }
                            }
                        )
                    }
                    put("bricks", bricksArray)
                }
                decksArray.put(deckObj)
            }
            put("decks", decksArray)

            // Classrooms with their students; decks reference them via classRoomId
            // and the importer remaps those ids to the ones generated on insert.
            val classRoomsArray = JSONArray()
            studyDao.getClassRoomsSnapshot().take(MAX_BACKUP_CLASS_ROOMS).forEach { roomWith ->
                val room = roomWith.classRoom
                classRoomsArray.put(
                    JSONObject().apply {
                        put("id", room.id)
                        put("name", room.name)
                        put("subject", room.subject)
                        put("joinCode", room.joinCode)
                        if (room.notes.isNotBlank()) put("notes", room.notes)
                        put("createdAt", room.createdAt)
                        if (room.cloudId.isNotBlank()) put("cloudId", room.cloudId)
                        if (room.teacherId.isNotBlank()) put("teacherId", room.teacherId)
                        if (room.isJoinedAsStudent) put("isJoinedAsStudent", true)
                        val studentsArray = JSONArray()
                        roomWith.students.take(MAX_BACKUP_STUDENTS_PER_ROOM).forEach { student ->
                            studentsArray.put(
                                JSONObject().apply {
                                    put("name", student.name)
                                    put("progressPercent", student.progressPercent)
                                    if (student.note.isNotBlank()) put("note", student.note)
                                    put("createdAt", student.createdAt)
                                    if (student.studentUid.isNotBlank()) {
                                        put("studentUid", student.studentUid)
                                    }
                                    if (student.brickStatesJson.isNotBlank()) {
                                        put("brickStatesJson", student.brickStatesJson)
                                    }
                                }
                            )
                        }
                        put("students", studentsArray)
                    }
                )
            }
            put("classRooms", classRoomsArray)
        }

        requireSafeContentUri(uri)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException(str(R.string.error_backup_write_failed))
        }
        return decks.size
    }

    suspend fun importBackupFromUri(uri: Uri): Int {
        requireSafeReadableUri(uri)
        val rawBytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BACKUP_BYTES) {
                        throw IllegalArgumentException(str(R.string.error_backup_too_large))
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: throw IllegalStateException(str(R.string.error_backup_read_failed))
        }
        val rawJson = rawBytes.toString(Charsets.UTF_8)
        if (rawJson.isBlank()) {
            throw IllegalStateException(str(R.string.error_backup_empty))
        }

        val root = JSONObject(rawJson)
        val decksArray = root.optJSONArray("decks")
            ?: throw IllegalStateException(str(R.string.error_backup_invalid))

        // Classrooms first: decks reference them through classRoomId, which has
        // to be remapped to the ids generated in this database (v2 backups).
        val classRoomIdMap = importClassRoomsFromBackup(root)

        val existingDecks = studyDao.getAllDecksWithBricksSnapshot()
        val existingKeys = existingDecks
            .map { Triple(it.deck.title.trim().lowercase(), it.deck.subject.trim().lowercase(), it.deck.createdAt) }
            .toMutableSet()
        val existingCloudIds = existingDecks
            .mapNotNull { it.deck.cloudId.trim().takeIf { cloudId -> cloudId.isNotBlank() } }
            .toMutableSet()

        var importedCount = 0
        val deckLimit = minOf(decksArray.length(), MAX_BACKUP_DECKS)
        for (i in 0 until deckLimit) {
            val deckObj = decksArray.getJSONObject(i)
            val title = deckObj.optString("title", "").trim().ifBlank { str(R.string.default_deck_title) }.take(120)
            val subject = deckObj.optString("subject", "").trim().ifBlank { str(R.string.default_subject_general) }.take(60)
            val createdAt = deckObj.optLong("createdAt", System.currentTimeMillis())
            val sourceLang = deckObj.optString("sourceLanguage", "").trim().take(8)
            val deckKind = deckObj.optString("deckKind", "STANDARD").trim().ifBlank { "STANDARD" }.take(24)
            val targetLanguage = deckObj.optString("targetLanguage", "").trim().take(8)
            val languageLevel = deckObj.optString("languageLevel", "").trim().take(8)
            val cloudId = deckObj.optString("cloudId", "").trim().take(64)
            val translationsJson = deckObj.optString("translationsJson", "").trim().take(64_000)
            // Remap the exported class id; null when the class was not part of
            // the backup (never keep a dangling reference).
            val classRoomId = if (deckObj.isNull("classRoomId")) {
                null
            } else {
                deckObj.optLong("classRoomId", -1L).takeIf { it >= 0 }?.let { classRoomIdMap[it] }
            }
            val key = Triple(title.lowercase(), subject.lowercase(), createdAt)
            // Dedupe by cloud id when the backup carries one: distinct decks can
            // legitimately share title+subject+createdAt, so the triple alone
            // would silently skip them. v1 backups fall back to the triple.
            val alreadyPresent = if (cloudId.isNotBlank()) {
                cloudId in existingCloudIds
            } else {
                key in existingKeys
            }
            if (alreadyPresent) {
                continue
            }
            existingKeys.add(key)
            if (cloudId.isNotBlank()) existingCloudIds.add(cloudId)

            val bricksArray = deckObj.optJSONArray("bricks") ?: JSONArray()
            val brickLimit = minOf(bricksArray.length(), MAX_BACKUP_BRICKS_PER_DECK)
            studyDao.insertDeckWithBricks(
                deck = StudyDeckEntity(
                    title = title,
                    subject = subject,
                    createdAt = createdAt,
                    classRoomId = classRoomId,
                    cloudId = cloudId,
                    sourceLanguage = sourceLang,
                    translationsJson = translationsJson,
                    deckKind = deckKind,
                    targetLanguage = targetLanguage,
                    languageLevel = languageLevel
                ),
                bricksFactory = { createdDeckId ->
                    (0 until brickLimit).map { bIdx ->
                        val bObj = bricksArray.getJSONObject(bIdx)
                        val status = runCatching {
                            BrickStatus.valueOf(bObj.optString("status", BrickStatus.NOT_LEARNED.name))
                        }.getOrDefault(BrickStatus.NOT_LEARNED)
                        val brickType = runCatching {
                            BrickType.valueOf(bObj.optString("brickType", BrickType.THEORY.name))
                        }.getOrDefault(BrickType.THEORY)
                        val taskContext = bObj.optString("taskContext", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(1000)
                        val targetPhrase = bObj.optString("targetPhrase", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(300)
                        val nativeTranslation = bObj.optString("nativeTranslation", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(300)
                        val pronunciation = bObj.optString("pronunciation", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(200)
                        val exampleSentence = bObj.optString("exampleSentence", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(500)
                        val exampleTranslation = bObj.optString("exampleTranslation", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(500)
                        val cachedHelp = bObj.optString("cachedHelpJson", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(32_000)
                        val cachedQuiz = bObj.optString("cachedQuizJson", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(32_000)
                        val cloudKey = bObj.optString("cloudKey", "").trim().take(128)
                        val teacherReview = runCatching {
                            TeacherBrickReview.valueOf(
                                bObj.optString("teacherReview", TeacherBrickReview.NONE.name)
                            )
                        }.getOrDefault(TeacherBrickReview.NONE)
                        val teacherFeedback = bObj.optString("teacherFeedback", "").trim().takeIf {
                            it.isNotBlank() && it != "null"
                        }?.take(2000)
                        LearningBrickEntity(
                            deckId = createdDeckId,
                            title = bObj.optString("title", str(R.string.default_brick_title, bIdx + 1)).trim().take(150),
                            learningGoal = bObj.optString("learningGoal", "").trim().take(1000),
                            difficulty = bObj.optInt("difficulty", 1).coerceIn(1, 3),
                            orderIndex = bObj.optInt("orderIndex", bIdx + 1),
                            status = status,
                            brickType = brickType,
                            taskContext = taskContext,
                            cachedHelpJson = cachedHelp,
                            cachedQuizJson = cachedQuiz,
                            cloudKey = cloudKey,
                            teacherReview = teacherReview,
                            teacherFeedback = teacherFeedback,
                            targetPhrase = targetPhrase,
                            nativeTranslation = nativeTranslation,
                            pronunciation = pronunciation,
                            exampleSentence = exampleSentence,
                            exampleTranslation = exampleTranslation
                        )
                    }
                }
            )
            importedCount += 1
        }
        return importedCount
    }

    /**
     * Restores the `classRooms` array of a v2 backup and returns a mapping of
     * the exported classroom ids to the ids in this database. Classrooms that
     * already exist (matched by cloud id, or name+subject+createdAt when the
     * backup predates cloud ids) are reused instead of duplicated, and only
     * newly inserted classrooms get their students imported.
     */
    private suspend fun importClassRoomsFromBackup(root: JSONObject): Map<Long, Long> {
        val roomsArray = root.optJSONArray("classRooms") ?: return emptyMap()
        val mapping = mutableMapOf<Long, Long>()
        val existingRooms = studyDao.getClassRoomsSnapshot()
        val byCloudId = existingRooms.mapNotNull { roomWith ->
            roomWith.classRoom.cloudId.trim().takeIf { it.isNotBlank() }?.let { it to roomWith.classRoom.id }
        }.toMap().toMutableMap()
        val byKey = existingRooms.associate {
            Triple(
                it.classRoom.name.trim().lowercase(),
                it.classRoom.subject.trim().lowercase(),
                it.classRoom.createdAt
            ) to it.classRoom.id
        }.toMutableMap()

        val roomLimit = minOf(roomsArray.length(), MAX_BACKUP_CLASS_ROOMS)
        for (i in 0 until roomLimit) {
            val roomObj = roomsArray.getJSONObject(i)
            val oldId = roomObj.optLong("id", -1L)
            if (oldId < 0) continue
            val name = roomObj.optString("name", "").trim().take(60)
            if (name.isBlank()) continue
            val subject = roomObj.optString("subject", "").trim().take(60)
            val joinCode = roomObj.optString("joinCode", "").trim().take(20)
            val notes = roomObj.optString("notes", "").trim().take(2000)
            val createdAt = roomObj.optLong("createdAt", System.currentTimeMillis())
            val cloudId = roomObj.optString("cloudId", "").trim().take(64)
            val teacherId = roomObj.optString("teacherId", "").trim().take(128)
            val isJoinedAsStudent = roomObj.optBoolean("isJoinedAsStudent", false)
            val key = Triple(name.lowercase(), subject.lowercase(), createdAt)

            val matchedId = if (cloudId.isNotBlank()) byCloudId[cloudId] else byKey[key]
            if (matchedId != null) {
                mapping[oldId] = matchedId
                continue
            }

            val newId = studyDao.insertClassRoom(
                ClassRoomEntity(
                    name = name,
                    subject = subject,
                    joinCode = joinCode,
                    notes = notes,
                    createdAt = createdAt,
                    cloudId = cloudId,
                    teacherId = teacherId,
                    isJoinedAsStudent = isJoinedAsStudent
                )
            )
            mapping[oldId] = newId
            if (cloudId.isNotBlank()) byCloudId[cloudId] = newId
            byKey[key] = newId

            val studentsArray = roomObj.optJSONArray("students") ?: JSONArray()
            val studentLimit = minOf(studentsArray.length(), MAX_BACKUP_STUDENTS_PER_ROOM)
            for (sIdx in 0 until studentLimit) {
                val sObj = studentsArray.getJSONObject(sIdx)
                val studentName = sObj.optString("name", "").trim().take(80)
                if (studentName.isBlank()) continue
                studyDao.insertClassStudent(
                    ClassStudentEntity(
                        classRoomId = newId,
                        name = studentName,
                        progressPercent = sObj.optInt("progressPercent", 0).coerceIn(0, 100),
                        note = sObj.optString("note", "").trim().take(500),
                        createdAt = sObj.optLong("createdAt", System.currentTimeMillis()),
                        studentUid = sObj.optString("studentUid", "").trim().take(128),
                        brickStatesJson = sObj.optString("brickStatesJson", "").trim().take(64_000)
                    )
                )
            }
        }
        return mapping
    }

    private fun requireSafeReadableUri(uri: Uri, langOverride: String? = null) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "content" && scheme != "android.resource") {
            throw IllegalArgumentException(str(R.string.error_file_unsupported_source, langOverride = langOverride))
        }
    }

    private fun requireSafeContentUri(uri: Uri, langOverride: String? = null) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "content") {
            throw IllegalArgumentException(str(R.string.error_file_unsupported_target, langOverride = langOverride))
        }
    }

    private fun loadMultimodalInput(
        uri: Uri,
        maxDimension: Int,
        langOverride: String? = null
    ): Pair<MultimodalInput, Int> {
        requireSafeReadableUri(uri, langOverride)
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
        val mimeType = when {
            !rawMime.isNullOrBlank() -> rawMime
            queryDisplayName(uri)?.endsWith(".pdf", ignoreCase = true) == true -> "application/pdf"
            else -> "image/jpeg"
        }

        if (mimeType.startsWith("image/")) {
            val bitmap = decodeScaledBitmap(uri, maxDimension)
                ?: throw IllegalStateException(str(R.string.error_image_load_failed, langOverride = langOverride))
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
                        str(R.string.error_file_too_large_single, langOverride = langOverride)
                    )
                }
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: throw IllegalStateException(str(R.string.error_file_read_failed, langOverride = langOverride))

        if (bytes.isEmpty()) {
            throw IllegalStateException(str(R.string.error_file_empty, langOverride = langOverride))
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
