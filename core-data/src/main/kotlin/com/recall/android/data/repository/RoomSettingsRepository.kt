package com.recall.android.data.repository

import androidx.room.withTransaction
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.EntityMappers.toEntity
import com.recall.android.data.local.RecallDatabase
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSettingsRepository(
    private val db: RecallDatabase,
    private val onAfterErase: (suspend () -> Unit)? = null,
) : SettingsRepository {
    private val settingsDao = db.userSettingsDao()

    suspend fun ensureInitialized(): UserSettings {
        val existing = settingsDao.getSettings()
        if (existing != null) return existing.toDomain()
        val defaults = UserSettings()
        settingsDao.upsert(defaults.toEntity())
        return defaults
    }

    override fun observeSettings(): Flow<UserSettings> =
        settingsDao.observeSettings().map { it?.toDomain() ?: UserSettings() }

    override suspend fun getSettings(): UserSettings =
        settingsDao.getSettings()?.toDomain() ?: UserSettings()

    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        db.withTransaction {
            val current = settingsDao.getSettings()?.toDomain() ?: UserSettings()
            val updated = transform(current)
            settingsDao.upsert(updated.toEntity())
        }
    }

    override suspend fun eraseAllStudyData() {
        db.withTransaction {
            db.reviewLogDao().deleteAll()
            db.reviewStateDao().deleteAll()
            db.studySessionDao().deleteAll()
            db.cardDao().deleteAll()
            db.deckDao().deleteAll()
            db.socialDao().deleteAllPublishedDecks()
            db.socialDao().deleteAllComments()
            db.socialDao().deleteAllRatings()
            db.userProfileDao().deleteAll()
            db.aiUsageDao().deleteAll()
            settingsDao.deleteAll()
            settingsDao.upsert(UserSettings().toEntity())
        }
        onAfterErase?.invoke()
    }
}
