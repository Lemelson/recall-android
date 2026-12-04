package com.recall.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserSettings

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
    version = 2,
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
        const val DATABASE_VERSION = 2

        val MIGRATION_1_2_STATEMENTS: List<String> = listOf(
            "ALTER TABLE user_settings ADD COLUMN aiProviderRaw TEXT NOT NULL DEFAULT '${AIProvider.ANTHROPIC.rawValue}'",
            "ALTER TABLE user_settings ADD COLUMN anthropicModel TEXT NOT NULL DEFAULT '${UserSettings.DEFAULT_ANTHROPIC_MODEL}'",
            "ALTER TABLE user_settings ADD COLUMN transcriptionProviderRaw TEXT NOT NULL DEFAULT '${TranscriptionProvider.DEEPGRAM.rawValue}'",
            "ALTER TABLE user_settings ADD COLUMN deepgramModel TEXT NOT NULL DEFAULT '${UserSettings.DEFAULT_DEEPGRAM_MODEL}'",
            "ALTER TABLE user_settings ADD COLUMN deepgramLanguageHints TEXT NOT NULL DEFAULT '${UserSettings.DEFAULT_DEEPGRAM_LANGUAGE_HINTS}'",
        )

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (sql in MIGRATION_1_2_STATEMENTS) {
                    db.execSQL(sql)
                }
            }
        }

        fun create(context: Context): RecallDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RecallDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()

        fun createInMemory(context: Context): RecallDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                RecallDatabase::class.java,
            )
                .addMigrations(MIGRATION_1_2)
                .allowMainThreadQueries()
                .build()
    }
}
