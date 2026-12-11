package com.example.data

import android.content.Context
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

@Database(
    entities = [StudyDeckEntity::class, LearningBrickEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao

    companion object {
        @Volatile
        private var instance: StudyDatabase? = null

        fun getInstance(context: Context): StudyDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudyDatabase::class.java,
                    "lernstein_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
