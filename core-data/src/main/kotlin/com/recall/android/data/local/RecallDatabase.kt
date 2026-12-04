package com.recall.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class RecallTypeConverters {
    @TypeConverter
    fun fromStringList(value: List<String>?): String =
        EntityMappers.encodeTags(value.orEmpty())

    @TypeConverter
    fun toStringList(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList() else EntityMappers.decodeTags(raw)

    @TypeConverter
    fun fromDoubleMap(value: Map<String, Double>?): String =
        EntityMappers.encodeDoubleMap(value.orEmpty())

    @TypeConverter
    fun toDoubleMap(raw: String?): Map<String, Double> =
        if (raw.isNullOrBlank()) emptyMap() else EntityMappers.decodeDoubleMap(raw)
}

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        ReviewStateEntity::class,
        StudySessionEntity::class,
        ReviewLogEntity::class,
        UserSettingsEntity::class,
        UserProfileEntity::class,
        PublishedDeckEntity::class,
        DeckRatingEntity::class,
        DeckCommentEntity::class,
        AIUsageEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(RecallTypeConverters::class)
abstract class RecallDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun reviewStateDao(): ReviewStateDao
    abstract fun studySessionDao(): StudySessionDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun userSettingsDao(): UserSettingsDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun socialDao(): SocialDao
    abstract fun aiUsageDao(): AIUsageDao

    companion object {
        const val DATABASE_NAME = "recall_android.db"

        fun create(context: Context): RecallDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RecallDatabase::class.java,
                DATABASE_NAME,
            )
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()

        fun createInMemory(context: Context): RecallDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                RecallDatabase::class.java,
            )
                .allowMainThreadQueries()
                .build()
    }
}
