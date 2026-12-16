package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "study_decks")
data class StudyDeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String,
    val createdAt: Long = System.currentTimeMillis(),
    val classRoomId: Long? = null,
    val cloudId: String = "",
    val sourceLanguage: String = "",
    val translationsJson: String = "",
    val deckKind: String = "STANDARD",
    val targetLanguage: String = "",
    val languageLevel: String = ""
) {
    val isLanguageDeck: Boolean
        get() = deckKind == "LANGUAGE" && targetLanguage.isNotBlank()
}

@Entity(
    tableName = "learning_bricks",
    foreignKeys = [
        ForeignKey(
            entity = StudyDeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["deckId"])]
)
data class LearningBrickEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val title: String,
    val learningGoal: String,
    val difficulty: Int,
    val orderIndex: Int,
    val status: BrickStatus = BrickStatus.NOT_LEARNED,
    val cachedHelpJson: String? = null,
    val cachedQuizJson: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val brickType: BrickType = BrickType.THEORY,
    val taskContext: String? = null,
    val cloudKey: String = "",
    val teacherReview: TeacherBrickReview = TeacherBrickReview.NONE,
    val teacherFeedback: String? = null,
    val targetPhrase: String? = null,
    val nativeTranslation: String? = null,
    val pronunciation: String? = null,
    val exampleSentence: String? = null,
    val exampleTranslation: String? = null
) {
    val isLanguageBrick: Boolean
        get() = !targetPhrase.isNullOrBlank()
}

data class DeckWithBricks(
    @Embedded val deck: StudyDeckEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "deckId"
    )
    val bricks: List<LearningBrickEntity>
)

/**
 * Aggregated study time per local calendar day.
 *
 * @property day local day key in `yyyy-MM-dd` format (primary key)
 * @property totalSeconds accumulated study seconds for that day
 * @property updatedAt last modification timestamp (epoch millis)
 */
@Entity(tableName = "daily_study_stats")
data class DailyStudyStatEntity(
    @PrimaryKey val day: String,
    val totalSeconds: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "class_rooms")
data class ClassRoomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val subject: String,
    val joinCode: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val cloudId: String = "",
    val teacherId: String = "",
    val isJoinedAsStudent: Boolean = false
)

@Entity(
    tableName = "class_students",
    foreignKeys = [
        ForeignKey(
            entity = ClassRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["classRoomId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["classRoomId"])]
)
data class ClassStudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classRoomId: Long,
    val name: String,
    val progressPercent: Int = 0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val studentUid: String = "",
    val brickStatesJson: String = ""
)

data class ClassRoomWithDetails(
    @Embedded val classRoom: ClassRoomEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "classRoomId"
    )
    val students: List<ClassStudentEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "classRoomId"
    )
    val decks: List<StudyDeckEntity>
)

data class StudentBrickState(
    val brickKey: String,
    val deckCloudId: String,
    val status: BrickStatus,
    val teacherReview: TeacherBrickReview = TeacherBrickReview.NONE,
    val teacherFeedback: String? = null,
    val updatedAt: Long = 0L
)

fun sanitizeCloudKey(raw: String): String =
    raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)

fun resolveStudentBrickState(
    states: Map<String, StudentBrickState>,
    brickKey: String,
    deckCloudId: String = ""
): StudentBrickState? {
    if (states.isEmpty() || brickKey.isBlank()) return null
    states[brickKey]?.let { return it }
    val safeKey = sanitizeCloudKey(brickKey)
    states[safeKey]?.let { return it }
    val safeDeckId = sanitizeCloudKey(deckCloudId)
    return states.values.firstOrNull { state ->
        sanitizeCloudKey(state.brickKey) == safeKey &&
            (safeDeckId.isBlank() || state.deckCloudId.isBlank() || sanitizeCloudKey(state.deckCloudId) == safeDeckId)
    } ?: states.values.firstOrNull { state ->
        sanitizeCloudKey(state.brickKey) == safeKey
    }
}

fun decodeStudentBrickStates(rawJson: String): Map<String, StudentBrickState> {
    if (rawJson.isBlank()) return emptyMap()
    return runCatching {
        val root = org.json.JSONObject(rawJson)
        val result = linkedMapOf<String, StudentBrickState>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            val status = runCatching {
                BrickStatus.valueOf(obj.optString("status", BrickStatus.NOT_LEARNED.name))
            }.getOrDefault(BrickStatus.NOT_LEARNED)
            val review = runCatching {
                TeacherBrickReview.valueOf(obj.optString("teacherReview", TeacherBrickReview.NONE.name))
            }.getOrDefault(TeacherBrickReview.NONE)
            val feedback = obj.optString("teacherFeedback", "").takeIf { it.isNotBlank() && it != "null" }
            result[key] = StudentBrickState(
                brickKey = key,
                deckCloudId = obj.optString("deckCloudId", ""),
                status = status,
                teacherReview = review,
                teacherFeedback = feedback,
                updatedAt = obj.optLong("updatedAt", 0L)
            )
        }
        result
    }.getOrDefault(emptyMap())
}

fun encodeStudentBrickStates(states: Map<String, StudentBrickState>): String {
    if (states.isEmpty()) return ""
    val root = org.json.JSONObject()
    states.forEach { (key, state) ->
        root.put(
            key,
            org.json.JSONObject().apply {
                put("brickKey", state.brickKey)
                put("deckCloudId", state.deckCloudId)
                put("status", state.status.name)
                put("teacherReview", state.teacherReview.name)
                if (!state.teacherFeedback.isNullOrBlank()) {
                    put("teacherFeedback", state.teacherFeedback)
                }
                put("updatedAt", state.updatedAt)
            }
        )
    }
    return root.toString()
}
