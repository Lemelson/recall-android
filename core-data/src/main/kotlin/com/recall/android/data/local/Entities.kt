package com.recall.android.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.ThemeMode
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.scheduling.SchedulerIdentifier

@Entity(
    tableName = "decks",
    indices = [
        Index(value = ["isArchived", "updatedAtMillis"]),
        Index(value = ["sourceLibraryId"]),
    ],
)
data class DeckEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val newCardsPerDayLimit: Int = 20,
    val reviewsPerDayLimit: Int = 0,
    val parentFolderId: String? = null,
    val sourceLibraryId: String? = null,
    val colorHex: String? = null,
    val isPublished: Boolean = false,
    val publishedAtMillis: Long? = null,
    val ratingSum: Int = 0,
    val ratingCount: Int = 0,
    val studiersCount: Int = 0,
    val isArchived: Boolean = false,
    val shareCode: String? = null,
    val sharedAtMillis: Long? = null,
    val authorProfileId: String? = null,
    val schedulerType: String = SchedulerIdentifier.SM2.rawValue,
    val schedulerConfigJson: String = "{}",
    val noteTypeId: String = NoteTypeIdentifier.BASIC.rawValue,
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["deckId", "createdAtMillis"]),
    ],
)
data class CardEntity(
    @PrimaryKey val id: String,
    val deckId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val noteTypeId: String = NoteTypeIdentifier.BASIC.rawValue,
    val fieldValuesJson: String = "{}",
    val tagsJson: String = "[]",
    val isFrozen: Boolean = false,
)

@Entity(
    tableName = "review_states",
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["cardId"]),
        Index(value = ["deckId", "isSuspended", "stateRaw", "dueAtMillis"]),
        Index(value = ["isSuspended", "dueAtMillis"]),
    ],
)
data class ReviewStateEntity(
    @PrimaryKey val id: String,
    val cardId: String,
    val deckId: String,
    val directionRaw: String,
    val isSuspended: Boolean = false,
    val stateRaw: String,
    val dueAtMillis: Long,
    val intervalSeconds: Double = 0.0,
    val easeFactor: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val lastReviewedAtMillis: Long? = null,
    val schedulerStateJson: String = "{}",
)

@Entity(
    tableName = "study_sessions",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["deckId", "startedAtMillis"]),
    ],
)
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val deckId: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val cardsReviewed: Int = 0,
    val cardsLearned: Int = 0,
)

@Entity(
    tableName = "review_logs",
    indices = [
        Index(value = ["deckId", "timestampMillis", "stateBeforeRaw"]),
        Index(value = ["cardId"]),
        Index(value = ["timestampMillis"]),
    ],
)
data class ReviewLogEntity(
    @PrimaryKey val id: String,
    val cardId: String,
    val deckId: String,
    val reviewStateId: String? = null,
    val sessionId: String? = null,
    val ratingRaw: String,
    val directionRaw: String,
    val stateBeforeRaw: String,
    val timestampMillis: Long,
    val intervalBeforeSeconds: Double = 0.0,
    val intervalAfterSeconds: Double = 0.0,
    val responseTimeMs: Int = 0,
)

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val themeModeRaw: String = ThemeMode.SYSTEM.rawValue,
    val useDynamicColor: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val defaultSchedulerId: String = SchedulerIdentifier.SM2.rawValue,
    val openRouterModel: String = UserSettings.DEFAULT_OPENROUTER_MODEL,
    val lastSeenWhatsNewVersion: Int = 0,
    val onboardingCompleted: Boolean = false,
    val studyTutorialCompleted: Boolean = false,
    val streakFreezesAvailable: Int = 1,
    val hapticsEnabled: Boolean = true,
    val ttsAutoPlay: Boolean = false,
    val allowPublishing: Boolean = false,
    val aiProviderRaw: String = AIProvider.ANTHROPIC.rawValue,
    val anthropicModel: String = UserSettings.DEFAULT_ANTHROPIC_MODEL,
    val transcriptionProviderRaw: String = TranscriptionProvider.DEEPGRAM.rawValue,
    val deepgramModel: String = UserSettings.DEFAULT_DEEPGRAM_MODEL,
    val deepgramLanguageHints: String = UserSettings.DEFAULT_DEEPGRAM_LANGUAGE_HINTS,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val handle: String = "",
    val email: String? = null,
    val emojiAvatar: String = UserProfile.DEFAULT_AVATAR_EMOJI,
    val avatarColorHex: String = UserProfile.DEFAULT_AVATAR_COLOR_HEX,
    val bio: String? = null,
    val joinedAtMillis: Long = 0L,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalReviews: Int = 0,
    val isSignedIn: Boolean = false,
    val isRemote: Boolean = false,
)

@Entity(
    tableName = "published_decks",
    indices = [
        Index(value = ["deckId"]),
        Index(value = ["publishedAtMillis"]),
    ],
)
data class PublishedDeckEntity(
    @PrimaryKey val id: String,
    val deckId: String? = null,
    val title: String,
    val category: String = "Community",
    val symbol: String = "rectangle.stack.fill",
    val tintHex: Long = 0x6C5CE7L,
    val summary: String? = null,
    val authorName: String = "Recall team",
    val shareCode: String? = null,
    val cardCount: Int = 0,
    val curated: Boolean = false,
    val schedulerType: String = SchedulerIdentifier.SM2.rawValue,
    val averageRating: Double = 0.0,
    val ratingCount: Int = 0,
    val studiersCount: Int = 0,
    val publishedAtMillis: Long = 0L,
    val payloadJson: String? = null,
)

@Entity(tableName = "deck_ratings")
data class DeckRatingEntity(
    @PrimaryKey val catalogDeckId: String,
    val stars: Int,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "deck_comments",
    indices = [
        Index(value = ["catalogDeckId", "createdAtMillis"]),
    ],
)
data class DeckCommentEntity(
    @PrimaryKey val id: String,
    val catalogDeckId: String,
    val authorName: String,
    val text: String,
    val createdAtMillis: Long,
    val isMine: Boolean = true,
)

@Entity(tableName = "ai_usage")
data class AIUsageEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val weekStartMillis: Long,
    val transcriptionSeconds: Double = 0.0,
    val generationRequests: Int = 0,
    val tokensUsed: Int = 0,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

data class CardWithStatesRelation(
    @Embedded val card: CardEntity,
    @Relation(parentColumn = "id", entityColumn = "cardId")
    val reviewStates: List<ReviewStateEntity>,
)
