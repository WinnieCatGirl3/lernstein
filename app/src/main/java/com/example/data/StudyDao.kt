package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyDao {
    @Transaction
    @Query("SELECT * FROM study_decks ORDER BY createdAt DESC")
    fun observeDecksWithBricks(): Flow<List<DeckWithBricks>>

    @Transaction
    @Query("SELECT * FROM study_decks ORDER BY createdAt DESC")
    suspend fun getAllDecksWithBricksSnapshot(): List<DeckWithBricks>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeck(deck: StudyDeckEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBricks(bricks: List<LearningBrickEntity>)

    @Transaction
    suspend fun insertDeckWithBricks(
        deck: StudyDeckEntity,
        bricksFactory: (deckId: Long) -> List<LearningBrickEntity>
    ): Long {
        val deckId = insertDeck(deck)
        insertBricks(bricksFactory(deckId))
        return deckId
    }

    @Query("SELECT COALESCE(MAX(orderIndex), 0) FROM learning_bricks WHERE deckId = :deckId")
    suspend fun getMaxOrderIndex(deckId: Long): Int

    @Query("UPDATE study_decks SET subject = :subject, title = :title WHERE id = :deckId")
    suspend fun updateDeckMetadata(
        deckId: Long,
        subject: String,
        title: String
    )

    @Query("UPDATE study_decks SET translationsJson = :translationsJson WHERE id = :deckId")
    suspend fun updateDeckTranslations(
        deckId: Long,
        translationsJson: String
    )

    @Query("UPDATE learning_bricks SET status = :status, updatedAt = :updatedAt WHERE id = :brickId")
    suspend fun updateBrickStatus(
        brickId: Long,
        status: BrickStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM learning_bricks WHERE deckId = :deckId ORDER BY orderIndex ASC")
    suspend fun getBricksForDeck(deckId: Long): List<LearningBrickEntity>

    @Query("UPDATE learning_bricks SET cachedHelpJson = :helpJson WHERE id = :brickId")
    suspend fun updateBrickHelp(
        brickId: Long,
        helpJson: String
    )

    @Query("UPDATE learning_bricks SET cachedQuizJson = :quizJson WHERE id = :brickId")
    suspend fun updateBrickQuiz(
        brickId: Long,
        quizJson: String
    )

    @Query("UPDATE study_decks SET classRoomId = :classRoomId WHERE id = :deckId")
    suspend fun updateDeckClassRoom(deckId: Long, classRoomId: Long?)

    @Query("UPDATE study_decks SET cloudId = :cloudId WHERE id = :deckId")
    suspend fun updateDeckCloudId(deckId: Long, cloudId: String)

    @Transaction
    @Query("SELECT * FROM study_decks WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getDeckWithBricksByCloudId(cloudId: String): DeckWithBricks?

    @Transaction
    @Query("SELECT * FROM study_decks WHERE classRoomId = :classRoomId ORDER BY createdAt DESC")
    suspend fun getDecksWithBricksForClassRoom(classRoomId: Long): List<DeckWithBricks>

    @Query("UPDATE learning_bricks SET cloudKey = :cloudKey WHERE id = :brickId")
    suspend fun updateBrickCloudKey(brickId: Long, cloudKey: String)

    @Query(
        "UPDATE learning_bricks SET status = :status, teacherReview = :teacherReview, " +
            "teacherFeedback = :teacherFeedback, updatedAt = :updatedAt WHERE id = :brickId"
    )
    suspend fun updateBrickStatusAndReview(
        brickId: Long,
        status: BrickStatus,
        teacherReview: TeacherBrickReview,
        teacherFeedback: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE study_decks SET classRoomId = NULL WHERE classRoomId = :classRoomId")
    suspend fun clearClassRoomFromDecks(classRoomId: Long)

    @Query(
        "UPDATE learning_bricks SET title = :title, learningGoal = :learningGoal, " +
            "difficulty = :difficulty, brickType = :brickType, taskContext = :taskContext, " +
            "updatedAt = :updatedAt WHERE id = :brickId"
    )
    suspend fun updateBrickDetails(
        brickId: Long,
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE learning_bricks SET title = :title, learningGoal = :learningGoal, " +
            "difficulty = :difficulty, brickType = :brickType, taskContext = :taskContext, " +
            "targetPhrase = :targetPhrase, nativeTranslation = :nativeTranslation, " +
            "pronunciation = :pronunciation, exampleSentence = :exampleSentence, " +
            "exampleTranslation = :exampleTranslation, updatedAt = :updatedAt WHERE id = :brickId"
    )
    suspend fun updateLanguageBrickDetails(
        brickId: Long,
        title: String,
        learningGoal: String,
        difficulty: Int,
        brickType: BrickType,
        taskContext: String?,
        targetPhrase: String?,
        nativeTranslation: String?,
        pronunciation: String?,
        exampleSentence: String?,
        exampleTranslation: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE study_decks SET deckKind = :deckKind, targetLanguage = :targetLanguage, languageLevel = :languageLevel WHERE id = :deckId")
    suspend fun updateDeckLanguageMetadata(
        deckId: Long,
        deckKind: String,
        targetLanguage: String,
        languageLevel: String
    )

    @Query("DELETE FROM study_decks WHERE id = :deckId")
    suspend fun deleteDeckById(deckId: Long)

    @Transaction
    @Query("SELECT * FROM class_rooms ORDER BY createdAt DESC")
    fun observeClassRoomsWithDetails(): Flow<List<ClassRoomWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_rooms ORDER BY createdAt DESC")
    suspend fun getClassRoomsSnapshot(): List<ClassRoomWithDetails>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassRoom(classRoom: ClassRoomEntity): Long

    @Query("DELETE FROM class_rooms WHERE id = :classRoomId")
    suspend fun deleteClassRoomById(classRoomId: Long)

    @Query("SELECT * FROM class_rooms WHERE joinCode = :joinCode COLLATE NOCASE LIMIT 1")
    suspend fun getClassRoomByJoinCode(joinCode: String): ClassRoomEntity?

    @Query("SELECT * FROM class_rooms WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getClassRoomByCloudId(cloudId: String): ClassRoomEntity?

    @Query(
        "UPDATE class_rooms SET cloudId = :cloudId, teacherId = :teacherId, name = :name, " +
            "subject = :subject, joinCode = :joinCode, notes = :notes, isJoinedAsStudent = :isJoinedAsStudent " +
            "WHERE id = :classRoomId"
    )
    suspend fun updateClassRoomMetadata(
        classRoomId: Long,
        cloudId: String,
        teacherId: String,
        name: String,
        subject: String,
        joinCode: String,
        notes: String,
        isJoinedAsStudent: Boolean
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassStudent(student: ClassStudentEntity): Long

    @Query("SELECT * FROM class_students WHERE classRoomId = :classRoomId")
    suspend fun getStudentsForClassRoom(classRoomId: Long): List<ClassStudentEntity>

    @Query("UPDATE class_students SET progressPercent = :progressPercent WHERE id = :studentId")
    suspend fun updateClassStudentProgress(studentId: Long, progressPercent: Int)

    @Query("UPDATE class_students SET progressPercent = :progressPercent, note = :note WHERE id = :studentId")
    suspend fun updateClassStudentDetails(studentId: Long, progressPercent: Int, note: String)

    @Query(
        "UPDATE class_students SET progressPercent = :progressPercent, brickStatesJson = :brickStatesJson " +
            "WHERE id = :studentId"
    )
    suspend fun updateClassStudentBrickStates(
        studentId: Long,
        progressPercent: Int,
        brickStatesJson: String
    )

    @Query(
        "UPDATE class_students SET studentUid = :studentUid, name = :name, progressPercent = :progressPercent, " +
            "note = :note, brickStatesJson = :brickStatesJson WHERE id = :studentId"
    )
    suspend fun updateClassStudentFromCloud(
        studentId: Long,
        studentUid: String,
        name: String,
        progressPercent: Int,
        note: String,
        brickStatesJson: String = ""
    )

    @Query("SELECT * FROM class_rooms WHERE id = :classRoomId LIMIT 1")
    suspend fun getClassRoomById(classRoomId: Long): ClassRoomEntity?

    @Query("SELECT * FROM class_students WHERE id = :studentId LIMIT 1")
    suspend fun getClassStudentById(studentId: Long): ClassStudentEntity?

    @Transaction
    @Query("SELECT * FROM study_decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeckWithBricksById(deckId: Long): DeckWithBricks?

    @Query("DELETE FROM class_students WHERE id = :studentId")
    suspend fun deleteClassStudentById(studentId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyStat(stat: DailyStudyStatEntity)

    @Query("SELECT * FROM daily_study_stats WHERE day = :day LIMIT 1")
    suspend fun getDailyStat(day: String): DailyStudyStatEntity?

    @Query("SELECT * FROM daily_study_stats ORDER BY day DESC LIMIT :limit")
    fun observeRecentDailyStats(limit: Int): Flow<List<DailyStudyStatEntity>>

    @Query(
        "UPDATE daily_study_stats SET totalSeconds = totalSeconds + :seconds, updatedAt = :updatedAt " +
            "WHERE day = :day"
    )
    suspend fun addStudySecondsToDay(day: String, seconds: Long, updatedAt: Long): Int

    /**
     * Atomically adds [seconds] to the row for [day], creating it when missing.
     * Returns the total study seconds stored for that day afterwards.
     */
    @Transaction
    suspend fun addStudySeconds(day: String, seconds: Long): Long {
        if (seconds <= 0L) return getDailyStat(day)?.totalSeconds ?: 0L
        val updated = addStudySecondsToDay(day, seconds, System.currentTimeMillis())
        if (updated == 0) {
            insertDailyStat(
                DailyStudyStatEntity(
                    day = day,
                    totalSeconds = seconds,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        return getDailyStat(day)?.totalSeconds ?: seconds
    }
}
