package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "FirestoreRepository"

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "student",
    val schoolDomain: String? = null,
    val schoolClass: String? = null,
    val learningFocus: String = "balanced",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreClassroom(
    @DocumentId val id: String = "",
    val classId: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val name: String = "",
    val subject: String = "",
    val joinCode: String = "",
    val memberUids: List<String> = emptyList(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreClassStudentProgress(
    @DocumentId val id: String = "",
    val studentUid: String = "",
    val teacherId: String = "",
    val studentName: String = "",
    val progressPercent: Int = 0,
    val completedOutsideApp: Boolean = false,
    val teacherNote: String = "",
    val brickStates: Map<String, Any>? = null,
    val teacherReviews: Map<String, Any>? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSharedBrick(
    val brickKey: String = "",
    val title: String = "",
    val learningGoal: String = "",
    val difficulty: Int = 1,
    val orderIndex: Int = 1,
    val brickType: String = "THEORY",
    val taskContext: String? = null,
    val targetPhrase: String? = null,
    val nativeTranslation: String? = null,
    val pronunciation: String? = null,
    val exampleSentence: String? = null,
    val exampleTranslation: String? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSharedDeck(
    @DocumentId val id: String = "",
    val deckCloudId: String = "",
    val classId: String = "",
    val teacherId: String = "",
    val title: String = "",
    val subject: String = "",
    val deckKind: String = "STANDARD",
    val targetLanguage: String = "",
    val languageLevel: String = "",
    val bricks: List<FirestoreSharedBrick> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class TeacherCloudClassroomBundle(
    val classroom: FirestoreClassroom,
    val students: List<FirestoreClassStudentProgress>,
    val sharedDecks: List<FirestoreSharedDeck>
)

data class StudentCloudClassroomBundle(
    val classroom: FirestoreClassroom,
    val myProgress: FirestoreClassStudentProgress?,
    val sharedDecks: List<FirestoreSharedDeck>
)

fun extractStudentBrickStates(progress: FirestoreClassStudentProgress?): Map<String, StudentBrickState> {
    if (progress == null) return emptyMap()
    val result = linkedMapOf<String, StudentBrickState>()

    // 1. Student-writable brickStates: strictly ignore any teacherReview/teacherFeedback fields inside
    progress.brickStates?.forEach { (key, value) ->
        val entry = value as? Map<*, *> ?: return@forEach
        val status = runCatching {
            BrickStatus.valueOf((entry["status"] as? String).orEmpty())
        }.getOrDefault(BrickStatus.NOT_LEARNED)
        val updatedAt = (entry["updatedAt"] as? Number)?.toLong() ?: 0L
        val deckCloudId = (entry["deckCloudId"] as? String).orEmpty()
        result[key] = StudentBrickState(
            brickKey = (entry["brickKey"] as? String)?.ifBlank { key } ?: key,
            deckCloudId = deckCloudId,
            status = status,
            teacherReview = TeacherBrickReview.NONE,
            teacherFeedback = null,
            updatedAt = updatedAt
        )
    }

    // 2. Authoritative teacher-only teacherReviews map (enforced by Firestore rules)
    progress.teacherReviews?.forEach { (key, value) ->
        val entry = value as? Map<*, *> ?: return@forEach
        val revStatus = runCatching {
            BrickStatus.valueOf((entry["status"] as? String).orEmpty())
        }.getOrDefault(BrickStatus.NOT_LEARNED)
        val review = runCatching {
            TeacherBrickReview.valueOf((entry["teacherReview"] as? String).orEmpty())
        }.getOrDefault(TeacherBrickReview.NONE)
        val feedback = (entry["teacherFeedback"] as? String)?.takeIf { it.isNotBlank() && it != "null" }
        val revUpdatedAt = (entry["updatedAt"] as? Number)?.toLong() ?: 0L
        val deckCloudId = (entry["deckCloudId"] as? String).orEmpty()
        val brickKey = (entry["brickKey"] as? String)?.ifBlank { key } ?: key

        val existing = result[key]
        if (existing == null) {
            result[key] = StudentBrickState(
                brickKey = brickKey,
                deckCloudId = deckCloudId,
                status = revStatus,
                teacherReview = review,
                teacherFeedback = feedback,
                updatedAt = revUpdatedAt
            )
        } else {
            val effectiveStatus = if (revUpdatedAt >= existing.updatedAt) revStatus else existing.status
            result[key] = existing.copy(
                deckCloudId = existing.deckCloudId.ifBlank { deckCloudId },
                status = effectiveStatus,
                teacherReview = review,
                teacherFeedback = feedback,
                updatedAt = maxOf(existing.updatedAt, revUpdatedAt)
            )
        }
    }
    return result
}

class FirestoreRepository(
    private val db: FirebaseFirestore
) {
    companion object {
        fun create(context: Context): FirestoreRepository {
            val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            return FirestoreRepository(db)
        }
    }

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeId(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)

    private fun authUidFlow(): Flow<String?> = callbackFlow {
        trySend(auth.currentUser?.uid)
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTeacherClassroomsWithStudents(): Flow<List<TeacherCloudClassroomBundle>> {
        return authUidFlow().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                db.collection("classrooms")
                    .whereEqualTo("teacherId", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.documents
                            .mapNotNull { doc ->
                                doc.toObject(
                                    FirestoreClassroom::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                            }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .flatMapLatest { classrooms ->
                        if (classrooms.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            val perClassFlows = classrooms.map { classroom ->
                                val classDocId = classroom.classId.ifBlank { classroom.id }
                                val classRef = db.collection("classrooms").document(classDocId)
                                val studentsFlow = classRef.collection("studentProgress")
                                    .whereEqualTo("teacherId", uid)
                                    .snapshots()
                                    .map { progressSnap ->
                                        progressSnap.documents.mapNotNull { sDoc ->
                                            sDoc.toObject(
                                                FirestoreClassStudentProgress::class.java,
                                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                            )
                                        }.sortedBy { it.studentName.lowercase() }
                                    }
                                    .catch { e ->
                                        if (e is CancellationException) throw e
                                        handleFirestoreError(e, OperationType.LIST, "classrooms/$classDocId/studentProgress")
                                        emit(emptyList())
                                    }

                                val decksFlow = classRef.collection("sharedDecks")
                                    .snapshots()
                                    .map { decksSnap ->
                                        decksSnap.documents.mapNotNull { dDoc ->
                                            dDoc.toObject(
                                                FirestoreSharedDeck::class.java,
                                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                            )
                                        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                                    }
                                    .catch { e ->
                                        if (e is CancellationException) throw e
                                        handleFirestoreError(e, OperationType.LIST, "classrooms/$classDocId/sharedDecks")
                                        emit(emptyList())
                                    }

                                combine(studentsFlow, decksFlow) { students, sharedDecks ->
                                    TeacherCloudClassroomBundle(
                                        classroom = classroom,
                                        students = students,
                                        sharedDecks = sharedDecks
                                    )
                                }
                            }
                            combine(perClassFlows) { array -> array.toList() }
                        }
                    }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.LIST, "classrooms")
                        emit(emptyList())
                    }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStudentClassrooms(): Flow<List<StudentCloudClassroomBundle>> {
        return authUidFlow().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                db.collection("classrooms")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.documents
                            .mapNotNull { doc ->
                                doc.toObject(
                                    FirestoreClassroom::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                            }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .flatMapLatest { classrooms ->
                        if (classrooms.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            val perClassFlows = classrooms.map { classroom ->
                                val classDocId = classroom.classId.ifBlank { classroom.id }
                                val classRef = db.collection("classrooms").document(classDocId)
                                val progressFlow = classRef.collection("studentProgress")
                                    .document(uid)
                                    .snapshots()
                                    .map { progressDoc ->
                                        if (!progressDoc.exists()) {
                                            null
                                        } else {
                                            progressDoc.toObject(
                                                FirestoreClassStudentProgress::class.java,
                                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                            )
                                        }
                                    }
                                    .catch { e ->
                                        if (e is CancellationException) throw e
                                        handleFirestoreError(e, OperationType.GET, "classrooms/$classDocId/studentProgress/$uid")
                                        emit(null)
                                    }

                                val sharedDecksFlow = classRef.collection("sharedDecks")
                                    .snapshots()
                                    .map { decksSnap ->
                                        decksSnap.documents.mapNotNull { dDoc ->
                                            dDoc.toObject(
                                                FirestoreSharedDeck::class.java,
                                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                            )
                                        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                                    }
                                    .catch { e ->
                                        if (e is CancellationException) throw e
                                        handleFirestoreError(e, OperationType.LIST, "classrooms/$classDocId/sharedDecks")
                                        emit(emptyList())
                                    }

                                combine(progressFlow, sharedDecksFlow) { myProgress, sharedDecks ->
                                    StudentCloudClassroomBundle(
                                        classroom = classroom,
                                        myProgress = myProgress,
                                        sharedDecks = sharedDecks
                                    )
                                }
                            }
                            combine(perClassFlows) { array -> array.toList() }
                        }
                    }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.LIST, "classrooms")
                        emit(emptyList())
                    }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUserProfile(): Flow<FirestoreUserProfile?> {
        return authUidFlow().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(null)
            } else {
                db.collection("users").document(uid)
                    .snapshots()
                    .map { snapshot ->
                        if (!snapshot.exists()) {
                            null
                        } else {
                            snapshot.toObject(
                                FirestoreUserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }
                    }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.GET, "users/$uid")
                        emit(null)
                    }
            }
        }
    }

    suspend fun fetchUserProfile(): Result<FirestoreUserProfile?> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/$uid"
        return try {
            val snapshot = db.collection("users").document(uid).get().await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                val profile = snapshot.toObject(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(profile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveUserProfile(
        displayName: String,
        email: String,
        role: String,
        schoolDomain: String?,
        schoolClass: String?,
        learningFocus: String,
        allowTeacherRoleWrite: Boolean = false,
        allowAdminRoleWrite: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val docRef = db.collection("users").document(uid)
        val path = docRef.path
        return try {
            val snapshot = docRef.get().await()
            val cleanName = displayName.trim().ifBlank { "Lernstein Nutzer" }.take(80)
            val cleanEmail = email.trim().ifBlank { "unknown@lernstein.app" }.take(120)
            val cleanRole = when {
                allowAdminRoleWrite && role == "admin" -> "admin"
                allowTeacherRoleWrite && role == "teacher" -> "teacher"
                role == "language" -> "language"
                else -> "student"
            }
            val existingRole = snapshot.getString("role")
            val allowRoleChange = (allowAdminRoleWrite && cleanRole == "admin") ||
                (allowTeacherRoleWrite && cleanRole == "teacher") ||
                (cleanRole == "language" && existingRole !in listOf("teacher", "admin"))
            val cleanFocus = if (learningFocus in listOf("balanced", "exam", "step_by_step")) learningFocus else "balanced"

            if (!snapshot.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "role" to cleanRole,
                    "learningFocus" to cleanFocus,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!schoolDomain.isNullOrBlank()) {
                    createPayload["schoolDomain"] = schoolDomain.trim().take(120)
                }
                if (!schoolClass.isNullOrBlank()) {
                    createPayload["schoolClass"] = schoolClass.trim().take(60)
                }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "learningFocus" to cleanFocus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (allowRoleChange) {
                    updatePayload["role"] = cleanRole
                }
                if (!schoolDomain.isNullOrBlank()) {
                    updatePayload["schoolDomain"] = schoolDomain.trim().take(120)
                }
                if (!schoolClass.isNullOrBlank()) {
                    updatePayload["schoolClass"] = schoolClass.trim().take(60)
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createClassroom(
        classId: String,
        name: String,
        subject: String,
        teacherName: String,
        joinCode: String,
        notes: String
    ): Result<Unit> {
        val cleanClassId = classId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val cleanJoinCode = joinCode.trim().uppercase().replace(Regex("[^a-zA-Z0-9_\\-]"), "-")
        val path = "classrooms/$cleanClassId"
        return try {
            val uid = requireUserId()
            val classRef = db.collection("classrooms").document(cleanClassId)
            val codeRef = db.collection("classroomCodes").document(cleanJoinCode)

            val classPayload = mapOf(
                "classId" to cleanClassId,
                "teacherId" to uid,
                "teacherName" to teacherName.trim().ifBlank { "Lehrkraft" }.take(80),
                "name" to name.trim().take(100),
                "subject" to subject.trim().take(60),
                "joinCode" to cleanJoinCode.take(10),
                "memberUids" to emptyList<String>(),
                "notes" to notes.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val codePayload = mapOf(
                "joinCode" to cleanJoinCode.take(10),
                "classId" to cleanClassId,
                "teacherId" to uid,
                "name" to name.trim().take(100),
                "subject" to subject.trim().take(60),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.runBatch { batch ->
                batch.set(classRef, classPayload)
                batch.set(codeRef, codePayload)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinClassroomByCode(
        joinCode: String,
        studentName: String
    ): Result<FirestoreClassroom?> {
        val cleanCode = joinCode.trim().uppercase().replace(Regex("[^a-zA-Z0-9_\\-]"), "-")
        if (cleanCode.length < 4) return Result.success(null)
        val lookupPath = "classroomCodes/$cleanCode"
        return try {
            val uid = requireUserId()
            val codeSnapshot = db.collection("classroomCodes").document(cleanCode).get().await()
            if (!codeSnapshot.exists()) {
                return Result.success(null)
            }
            val classId = codeSnapshot.getString("classId") ?: return Result.success(null)
            val teacherId = codeSnapshot.getString("teacherId") ?: return Result.success(null)
            val className = codeSnapshot.getString("name") ?: "Klasse"
            val subject = codeSnapshot.getString("subject") ?: "Allgemein"

            val classRef = db.collection("classrooms").document(classId)
            classRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val existingProgress = classRef.collection("studentProgress")
                .whereEqualTo("studentUid", uid)
                .limit(1)
                .get()
                .await()
            if (existingProgress.isEmpty) {
                classRef.collection("studentProgress").document(uid).set(
                    mapOf(
                        "studentUid" to uid,
                        "teacherId" to teacherId,
                        "studentName" to studentName.trim().ifBlank { "Schüler" }.take(80),
                        "progressPercent" to 0,
                        "completedOutsideApp" to false,
                        "teacherNote" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                FirestoreClassroom(
                    id = classId,
                    classId = classId,
                    teacherId = teacherId,
                    name = className,
                    subject = subject,
                    joinCode = cleanCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lookupPath)
            Result.failure(e)
        }
    }

    suspend fun deleteClassroom(classId: String, joinCode: String): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanCode = joinCode.trim().uppercase().replace(Regex("[^a-zA-Z0-9_\\-]"), "-")
        if (cleanClassId.isBlank()) return Result.success(Unit)
        val path = "classrooms/$cleanClassId"
        return try {
            val uid = requireUserId()
            val classRef = db.collection("classrooms").document(cleanClassId)
            val progressDocs = classRef.collection("studentProgress")
                .whereEqualTo("teacherId", uid)
                .get()
                .await()
            val sharedDeckDocs = classRef.collection("sharedDecks")
                .get()
                .await()
            val refsToDelete = buildList {
                progressDocs.documents.forEach { add(it.reference) }
                sharedDeckDocs.documents.forEach { add(it.reference) }
                add(classRef)
                if (cleanCode.isNotBlank()) {
                    add(db.collection("classroomCodes").document(cleanCode))
                }
            }
            refsToDelete.chunked(450).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { ref -> batch.delete(ref) }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun removeStudentFromClassroom(classId: String, studentUid: String): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanStudentUid = sanitizeId(studentUid)
        if (cleanClassId.isBlank() || cleanStudentUid.isBlank()) return Result.success(Unit)
        val path = "classrooms/$cleanClassId/studentProgress/$cleanStudentUid"
        return try {
            requireUserId()
            val classRef = db.collection("classrooms").document(cleanClassId)
            val progressRef = classRef.collection("studentProgress").document(cleanStudentUid)
            db.runBatch { batch ->
                batch.delete(progressRef)
                batch.update(
                    classRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(cleanStudentUid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishSharedDeckToClassroom(
        classId: String,
        deckCloudId: String,
        title: String,
        subject: String,
        bricks: List<LearningBrickEntity>,
        deckKind: String = "STANDARD",
        targetLanguage: String = "",
        languageLevel: String = ""
    ): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanDeckId = sanitizeId(deckCloudId)
        if (cleanClassId.isBlank() || cleanDeckId.isBlank()) return Result.success(Unit)
        val path = "classrooms/$cleanClassId/sharedDecks/$cleanDeckId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("classrooms").document(cleanClassId)
                .collection("sharedDecks").document(cleanDeckId)

            val brickMaps = bricks.sortedBy { it.orderIndex }.take(100).mapIndexed { idx, brick ->
                val bKey = brick.cloudKey.ifBlank { "b_${brick.orderIndex}_${brick.id}_${idx + 1}" }
                    .let { sanitizeId(it) }
                val map = mutableMapOf<String, Any>(
                    "brickKey" to bKey,
                    "title" to brick.title.trim().ifBlank { "Baustein ${idx + 1}" }.take(150),
                    "learningGoal" to brick.learningGoal.trim().ifBlank { brick.title }.take(500),
                    "difficulty" to brick.difficulty.coerceIn(1, 3),
                    "orderIndex" to brick.orderIndex,
                    "brickType" to brick.brickType.name
                )
                if (!brick.taskContext.isNullOrBlank()) {
                    map["taskContext"] = brick.taskContext.trim().take(1000)
                }
                if (!brick.targetPhrase.isNullOrBlank()) {
                    map["targetPhrase"] = brick.targetPhrase.trim().take(300)
                }
                if (!brick.nativeTranslation.isNullOrBlank()) {
                    map["nativeTranslation"] = brick.nativeTranslation.trim().take(300)
                }
                if (!brick.pronunciation.isNullOrBlank()) {
                    map["pronunciation"] = brick.pronunciation.trim().take(200)
                }
                if (!brick.exampleSentence.isNullOrBlank()) {
                    map["exampleSentence"] = brick.exampleSentence.trim().take(500)
                }
                if (!brick.exampleTranslation.isNullOrBlank()) {
                    map["exampleTranslation"] = brick.exampleTranslation.trim().take(500)
                }
                map
            }

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "deckCloudId" to cleanDeckId,
                    "classId" to cleanClassId,
                    "teacherId" to uid,
                    "title" to title.trim().ifBlank { "Checkliste" }.take(120),
                    "subject" to subject.trim().ifBlank { "Allgemein" }.take(60),
                    "deckKind" to deckKind,
                    "targetLanguage" to targetLanguage,
                    "languageLevel" to languageLevel,
                    "bricks" to brickMaps,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "title" to title.trim().ifBlank { "Checkliste" }.take(120),
                    "subject" to subject.trim().ifBlank { "Allgemein" }.take(60),
                    "deckKind" to deckKind,
                    "targetLanguage" to targetLanguage,
                    "languageLevel" to languageLevel,
                    "bricks" to brickMaps,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSharedDeckFromClassroom(classId: String, deckCloudId: String): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanDeckId = sanitizeId(deckCloudId)
        if (cleanClassId.isBlank() || cleanDeckId.isBlank()) return Result.success(Unit)
        val path = "classrooms/$cleanClassId/sharedDecks/$cleanDeckId"
        return try {
            requireUserId()
            db.collection("classrooms").document(cleanClassId)
                .collection("sharedDecks").document(cleanDeckId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudentBrickState(
        classId: String,
        studentUid: String,
        studentName: String,
        brickKey: String,
        deckCloudId: String,
        status: BrickStatus,
        teacherReview: TeacherBrickReview,
        teacherFeedback: String?,
        overallProgressPercent: Int,
        isTeacherReviewWrite: Boolean = false
    ): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanStudentUid = sanitizeId(studentUid)
        val safeBrickKey = sanitizeId(brickKey)
        val safeDeckId = sanitizeId(deckCloudId)
        if (cleanClassId.isBlank() || cleanStudentUid.isBlank() || safeBrickKey.isBlank()) {
            return Result.success(Unit)
        }
        val path = "classrooms/$cleanClassId/studentProgress/$cleanStudentUid"
        return try {
            val uid = requireUserId()
            val classRef = db.collection("classrooms").document(cleanClassId)
            val docRef = classRef.collection("studentProgress").document(cleanStudentUid)

            val targetMapField = if (isTeacherReviewWrite) "teacherReviews" else "brickStates"
            val entryMap = mutableMapOf<String, Any>(
                "brickKey" to safeBrickKey,
                "deckCloudId" to safeDeckId,
                "status" to status.name,
                "updatedAt" to System.currentTimeMillis()
            )
            if (isTeacherReviewWrite) {
                entryMap["teacherReview"] = teacherReview.name
                if (!teacherFeedback.isNullOrBlank()) {
                    entryMap["teacherFeedback"] = teacherFeedback.trim().take(200)
                }
            }

            // Security rules are not filters: constrain lookups so the query proves
            // teacher access (teacherId == auth.uid) when acting on another user.
            var progressQuery = classRef.collection("studentProgress")
                .whereEqualTo("studentUid", cleanStudentUid)
            if (isTeacherReviewWrite || cleanStudentUid != uid) {
                progressQuery = progressQuery.whereEqualTo("teacherId", uid)
            }
            val existing = progressQuery
                .limit(1)
                .get()
                .await()

            if (existing.isEmpty) {
                val teacherId = classRef.get().await().getString("teacherId").orEmpty().ifBlank { uid }
                val payload = mutableMapOf<String, Any>(
                    "studentUid" to cleanStudentUid,
                    "teacherId" to teacherId,
                    "studentName" to studentName.trim().ifBlank { "Schüler" }.take(80),
                    "progressPercent" to overallProgressPercent.coerceIn(0, 100),
                    "completedOutsideApp" to false,
                    targetMapField to mapOf(safeBrickKey to entryMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isTeacherReviewWrite) {
                    payload["teacherNote"] = ""
                }
                docRef.set(payload).await()
            } else {
                val targetRef = existing.documents.first().reference
                val updatePayload = mutableMapOf<String, Any>(
                    "$targetMapField.$safeBrickKey" to entryMap,
                    "progressPercent" to overallProgressPercent.coerceIn(0, 100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (studentName.isNotBlank()) {
                    updatePayload["studentName"] = studentName.trim().take(80)
                }
                targetRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudentProgress(
        classId: String,
        studentUid: String,
        studentName: String,
        progressPercent: Int,
        completedOutsideApp: Boolean,
        teacherNote: String
    ): Result<Unit> {
        val cleanClassId = sanitizeId(classId)
        val cleanStudentUid = sanitizeId(studentUid)
        val path = "classrooms/$cleanClassId/studentProgress/$cleanStudentUid"
        return try {
            val uid = requireUserId()
            val classRef = db.collection("classrooms").document(cleanClassId)
            val docRef = classRef.collection("studentProgress").document(cleanStudentUid)

            // See updateStudentBrickState: constrain lookups for teacher writes.
            var progressQuery = classRef.collection("studentProgress")
                .whereEqualTo("studentUid", cleanStudentUid)
            if (cleanStudentUid != uid) {
                progressQuery = progressQuery.whereEqualTo("teacherId", uid)
            }
            val existing = progressQuery
                .limit(1)
                .get()
                .await()
            if (existing.isEmpty) {
                val payload = mapOf(
                    "studentUid" to cleanStudentUid,
                    "teacherId" to uid,
                    "studentName" to studentName.trim().ifBlank { "Schüler" }.take(80),
                    "progressPercent" to progressPercent.coerceIn(0, 100),
                    "completedOutsideApp" to completedOutsideApp,
                    "teacherNote" to teacherNote.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val targetRef = existing.documents.first().reference
                val updatePayload = mapOf(
                    "studentName" to studentName.trim().ifBlank { "Schüler" }.take(80),
                    "progressPercent" to progressPercent.coerceIn(0, 100),
                    "completedOutsideApp" to completedOutsideApp,
                    "teacherNote" to teacherNote.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                targetRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncDeckToCloud(deckWithBricks: DeckWithBricks): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val deckId = "deck_${deckWithBricks.deck.id}"
        val deckRef = db.collection("users").document(uid).collection("decks").document(deckId)
        val path = deckRef.path
        return try {
            val masteredCount = deckWithBricks.bricks.count { it.status == BrickStatus.MASTERED }
            val snap = deckRef.get().await()
            val sourceNote = "${deckWithBricks.deck.subject.trim()}: ${deckWithBricks.deck.title.trim()}".take(1000)
            if (!snap.exists()) {
                val createDeck = mapOf(
                    "userId" to uid,
                    "deckId" to deckId,
                    "title" to deckWithBricks.deck.title.trim().take(120),
                    "subject" to deckWithBricks.deck.subject.trim().take(60),
                    "sourceNote" to sourceNote,
                    "brickCount" to deckWithBricks.bricks.size,
                    "masteredCount" to masteredCount,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                deckRef.set(createDeck).await()
            } else {
                val updateDeck = mapOf(
                    "title" to deckWithBricks.deck.title.trim().take(120),
                    "subject" to deckWithBricks.deck.subject.trim().take(60),
                    "sourceNote" to sourceNote,
                    "brickCount" to deckWithBricks.bricks.size,
                    "masteredCount" to masteredCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                deckRef.update(updateDeck).await()
            }

            deckWithBricks.bricks.forEach { brick ->
                val brickDocId = "brick_${brick.id}"
                val brickRef = deckRef.collection("bricks").document(brickDocId)
                val diffLabel = when (brick.difficulty) {
                    1 -> "easy"
                    3 -> "hard"
                    else -> "medium"
                }
                val brickSnap = brickRef.get().await()
                if (!brickSnap.exists()) {
                    val createBrick = mapOf(
                        "brickId" to brickDocId,
                        "deckId" to deckId,
                        "stepNumber" to brick.orderIndex,
                        "title" to brick.title.trim().take(150),
                        "summary" to brick.learningGoal.trim().ifBlank { brick.title }.take(1000),
                        "mastered" to (brick.status == BrickStatus.MASTERED),
                        "difficulty" to diffLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    brickRef.set(createBrick).await()
                } else {
                    val updateBrick = mapOf(
                        "stepNumber" to brick.orderIndex,
                        "title" to brick.title.trim().take(150),
                        "summary" to brick.learningGoal.trim().ifBlank { brick.title }.take(1000),
                        "mastered" to (brick.status == BrickStatus.MASTERED),
                        "difficulty" to diffLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    brickRef.update(updateBrick).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserDeckFromCloud(localDeckId: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val deckDocId = "deck_$localDeckId"
        val deckRef = db.collection("users").document(uid).collection("decks").document(deckDocId)
        val path = deckRef.path
        return try {
            val brickDocs = deckRef.collection("bricks").get().await()
            val refsToDelete = buildList {
                brickDocs.documents.forEach { add(it.reference) }
                add(deckRef)
            }
            refsToDelete.chunked(450).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { ref -> batch.delete(ref) }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
