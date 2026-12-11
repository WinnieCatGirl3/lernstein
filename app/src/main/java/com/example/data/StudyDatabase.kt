package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class StudyTypeConverters {
    @TypeConverter
    fun fromBrickStatus(status: BrickStatus): String = status.name

    @TypeConverter
    fun toBrickStatus(value: String): BrickStatus =
        runCatching { BrickStatus.valueOf(value) }.getOrDefault(BrickStatus.NOT_LEARNED)
}

@Database(
    entities = [StudyDeckEntity::class, LearningBrickEntity::class],
    version = 1,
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
                ).build().also { instance = it }
            }
    }
}
