package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class StudyTypeConverters {
    @TypeConverter
    fun fromBrickStatus(status: BrickStatus): String = status.name

    @TypeConverter
    fun toBrickStatus(value: String): BrickStatus =
        runCatching { BrickStatus.valueOf(value) }.getOrDefault(BrickStatus.NOT_LEARNED)

    @TypeConverter
    fun fromBrickType(type: BrickType): String = type.name

    @TypeConverter
    fun toBrickType(value: String): BrickType =
        runCatching { BrickType.valueOf(value) }.getOrDefault(BrickType.THEORY)

    @TypeConverter
    fun fromTeacherBrickReview(review: TeacherBrickReview): String = review.name

    @TypeConverter
    fun toTeacherBrickReview(value: String): TeacherBrickReview =
        runCatching { TeacherBrickReview.valueOf(value) }.getOrDefault(TeacherBrickReview.NONE)
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN brickType TEXT NOT NULL DEFAULT 'THEORY'")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN taskContext TEXT")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN cachedQuizJson TEXT")
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE study_decks ADD COLUMN classRoomId INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS class_rooms (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "subject TEXT NOT NULL, " +
                "joinCode TEXT NOT NULL, " +
                "notes TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS class_students (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "classRoomId INTEGER NOT NULL, " +
                "name TEXT NOT NULL, " +
                "progressPercent INTEGER NOT NULL, " +
                "note TEXT NOT NULL, " +
                "createdAt INTEGER NOT NULL, " +
                "FOREIGN KEY(classRoomId) REFERENCES class_rooms(id) ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_class_students_classRoomId ON class_students(classRoomId)")
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE class_rooms ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE class_rooms ADD COLUMN teacherId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE class_rooms ADD COLUMN isJoinedAsStudent INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE class_students ADD COLUMN studentUid TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE study_decks ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN cloudKey TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN teacherReview TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN teacherFeedback TEXT")
        db.execSQL("ALTER TABLE class_students ADD COLUMN brickStatesJson TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE study_decks ADD COLUMN sourceLanguage TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE study_decks ADD COLUMN translationsJson TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE study_decks ADD COLUMN deckKind TEXT NOT NULL DEFAULT 'STANDARD'")
        db.execSQL("ALTER TABLE study_decks ADD COLUMN targetLanguage TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE study_decks ADD COLUMN languageLevel TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN targetPhrase TEXT")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN nativeTranslation TEXT")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN pronunciation TEXT")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN exampleSentence TEXT")
        db.execSQL("ALTER TABLE learning_bricks ADD COLUMN exampleTranslation TEXT")
    }
}

private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS daily_study_stats (" +
                "day TEXT NOT NULL PRIMARY KEY, " +
                "totalSeconds INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL)"
        )
    }
}

@Database(
    entities = [
        StudyDeckEntity::class,
        LearningBrickEntity::class,
        ClassRoomEntity::class,
        ClassStudentEntity::class,
        DailyStudyStatEntity::class
    ],
    version = 9,
    exportSchema = true
)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao

    companion object {
        private val instances = mutableMapOf<String, StudyDatabase>()

        fun getInstance(context: Context, userId: String = ""): StudyDatabase {
            val safeKey = userId.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(64)
            val dbName = if (safeKey.isBlank()) "lernstein_db" else "lernstein_db_$safeKey"
            return synchronized(this) {
                instances.getOrPut(dbName) {
                    Room.databaseBuilder(
                        context.applicationContext,
                        StudyDatabase::class.java,
                        dbName
                    )
                        .addMigrations(
                            MIGRATION_1_2,
                            MIGRATION_2_3,
                            MIGRATION_3_4,
                            MIGRATION_4_5,
                            MIGRATION_5_6,
                            MIGRATION_6_7,
                            MIGRATION_7_8,
                            MIGRATION_8_9
                        )
                        .build()
                }
            }
        }

        /**
         * Closes every cached per-user instance. Called on sign-out so switching
         * accounts does not accumulate open databases for the whole process life.
         */
        fun closeAll() {
            synchronized(this) {
                instances.values.forEach { instance ->
                    runCatching { instance.close() }
                        .onFailure { Log.w("StudyDatabase", "Closing DB failed: ${it.message}") }
                }
                instances.clear()
            }
        }
    }
}
