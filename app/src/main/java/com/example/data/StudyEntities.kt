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
    val classRoomId: Long? = null
)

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
    val taskContext: String? = null
)

data class DeckWithBricks(
    @Embedded val deck: StudyDeckEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "deckId"
    )
    val bricks: List<LearningBrickEntity>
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
    val studentUid: String = ""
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
