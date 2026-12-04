package com.recall.android.domain.repository

import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIDictationResult
import com.recall.android.domain.ai.AIGenerationResult
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.importers.AnkiExtractionResult
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.CardWithReviewStates
import com.recall.android.domain.model.DailyReviewCount
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckBreakdownStat
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.DeckRating
import com.recall.android.domain.model.DeckStatistics
import com.recall.android.domain.model.ForecastDay
import com.recall.android.domain.model.LeaderboardEntry
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.ProfileUpdate
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.ShareCode
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.model.StudySession
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.flow.Flow

/**
 * Deck CRUD, preset application, archiving, duplication, and observation.
 */
interface DeckRepository {
    fun observeDecks(includeArchived: Boolean = false): Flow<List<Deck>>
    fun observeDeck(deckId: String): Flow<Deck?>
    suspend fun getDeck(deckId: String): Deck?

    suspend fun createDeck(
        name: String,
        schedulerType: SchedulerIdentifier = SchedulerIdentifier.SM2,
        noteTypeId: NoteTypeIdentifier = NoteTypeIdentifier.BASIC,
        newCardsPerDayLimit: Int = 20,
        reviewsPerDayLimit: Int = 0,
        colorHex: String? = null,
    ): Deck

    suspend fun renameDeck(deckId: String, newName: String)

    suspend fun updateDeckOptions(
        deckId: String,
        schedulerType: SchedulerIdentifier,
        schedulerConfig: SchedulerConfig,
        newCardsPerDayLimit: Int,
        reviewsPerDayLimit: Int,
        colorHex: String? = null,
    )

    suspend fun applyPreset(deckId: String, preset: LearningAlgorithmPreset)
    suspend fun setArchived(deckId: String, archived: Boolean)
    suspend fun duplicateDeck(deckId: String): Deck
    suspend fun deleteDeck(deckId: String)
}

/**
 * Card CRUD, bulk import, freezing, moving, and progress reset.
 */
interface CardRepository {
    fun observeCards(deckId: String): Flow<List<CardWithReviewStates>>
    fun observeCard(cardId: String): Flow<CardWithReviewStates?>
    suspend fun getCard(cardId: String): CardWithReviewStates?

    suspend fun addCard(
        deckId: String,
        fieldValues: CardFieldValues,
        reverse: Boolean = false,
        tags: List<String> = emptyList(),
    ): Card

    suspend fun addCards(
        deckId: String,
        rows: List<CardFieldValues>,
        reverse: Boolean = false,
        tagsByRow: List<List<String>> = emptyList(),
    ): Int

    suspend fun updateCard(
        cardId: String,
        fieldValues: CardFieldValues,
        tags: List<String>? = null,
    )

    suspend fun moveCard(cardId: String, targetDeckId: String)
    suspend fun setFrozen(cardId: String, frozen: Boolean)
    suspend fun resetProgress(cardId: String)
    suspend fun deleteCard(cardId: String)
}

/**
 * Study session execution, queue construction, grading, undo, and interval previews.
 */
interface StudySchedulingService {
    suspend fun deckStatistics(deckId: String, nowMillis: Long = System.currentTimeMillis()): DeckStatistics
    fun observeDeckStatistics(deckId: String): Flow<DeckStatistics>

    suspend fun todayQueue(deckId: String, nowMillis: Long = System.currentTimeMillis()): List<ReviewState>

    suspend fun previewIntervals(
        reviewState: ReviewState,
        deckId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Map<Rating, Double>

    suspend fun startSession(deckId: String, nowMillis: Long = System.currentTimeMillis()): StudySession
    suspend fun endSession(sessionId: String, nowMillis: Long = System.currentTimeMillis())

    suspend fun grade(
        reviewStateId: String,
        rating: Rating,
        sessionId: String? = null,
        responseTimeMs: Int = 0,
        nowMillis: Long = System.currentTimeMillis(),
    ): ReviewLog

    /** Reverts a single graded review (undo button in study view). */
    suspend fun undoGrade(reviewLogId: String, previousState: ReviewState)
}

/**
 * Aggregated study statistics, heatmaps, forecasts, streaks, and CSV backup export.
 */
interface StatsRepository {
    fun observeDailyReviewCounts(daysBack: Int = 112): Flow<List<DailyReviewCount>>
    fun observeForecast(daysAhead: Int = 14): Flow<List<ForecastDay>>
    fun observeDeckBreakdown(): Flow<List<DeckBreakdownStat>>
    fun observeStreak(availableFreezes: Int = 0): Flow<StreakSummary>
    suspend fun getRecentRatingDistribution(daysBack: Int = 30): Map<Rating, Int>
    suspend fun getAllReviewLogs(): List<ReviewLog>
    suspend fun exportReviewLogsCsv(): String
}

/**
 * Persistent user settings and data erasure.
 */
interface SettingsRepository {
    fun observeSettings(): Flow<UserSettings>
    suspend fun getSettings(): UserSettings
    suspend fun updateSettings(transform: (UserSettings) -> UserSettings)
    suspend fun eraseAllStudyData()
}

/**
 * Community catalog, deck publishing, ratings, comments, and streak leaderboard.
 */
interface SocialRepository {
    val isRemote: Boolean

    suspend fun catalog(): List<PublishedDeck>
    suspend fun searchCatalog(query: String): List<PublishedDeck>
    suspend fun publishDeck(deckId: String, category: String = "Community", summary: String? = null): PublishedDeck
    suspend fun unpublishDeck(deckId: String)

    suspend fun rateDeck(catalogDeckId: String, stars: Int)
    suspend fun ratingSummary(catalogDeckId: String): DeckRating

    suspend fun comments(catalogDeckId: String): List<DeckComment>
    suspend fun addComment(catalogDeckId: String, text: String): DeckComment
    suspend fun deleteComment(commentId: String)

    suspend fun recordStudyActivity(dayEpochMillis: Long, reviewCount: Int)
    suspend fun leaderboard(): List<LeaderboardEntry>
}

/**
 * Local offline profile or remote cloud authentication.
 */
interface AuthRepository {
    val isRemote: Boolean

    fun observeCurrentUser(): Flow<UserProfile?>
    suspend fun currentUser(): UserProfile?
    suspend fun signIn(email: String, password: String): UserProfile
    suspend fun signUp(email: String, password: String): UserProfile
    suspend fun signOut()
    suspend fun deleteAccount()
    suspend fun updateProfile(update: ProfileUpdate): UserProfile
}

/**
 * Deck sharing via `.recalldeck` files and short share codes.
 */
interface SharingRepository {
    val isRemoteCodeSharingConfigured: Boolean

    suspend fun exportDeck(deckId: String): SharedDeckPayload
    suspend fun importDeck(payload: SharedDeckPayload, sourceLibraryId: String? = null): Deck
    suspend fun publishShareCode(deckId: String): ShareCode
    suspend fun fetchByShareCode(code: ShareCode): SharedDeckPayload
}

/**
 * AI card generation, AI card editing, voice dictation transcription, and usage quota tracking.
 */
interface AICardService {
    suspend fun generateCards(request: AICardGenerationRequest): AIGenerationResult

    /**
     * Edits an existing card's fields according to a natural-language user [instruction]
     * (typed or dictated), returning the updated [CardFieldValues] conforming to [blueprint].
     */
    suspend fun editCard(
        existingFields: CardFieldValues,
        blueprint: NoteTypeBlueprint,
        instruction: String,
    ): CardFieldValues = throw UnsupportedOperationException("AI card editing is not supported by this service.")

    suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String = "audio/mp4"): AIDictationResult
    suspend fun getQuotaStatus(): AIQuotaStatus
    suspend fun getWeeklyUsage(): AIUsageSummary
}

/**
 * Binary `.apkg` / `.colpkg` archive extractor (implemented on Android/JVM with ZIP + SQLite).
 */
interface AnkiApkgImporter {
    suspend fun extract(apkgBytes: ByteArray): AnkiExtractionResult
}

/**
 * PDF text extraction service (implemented via PdfBox on Android).
 */
interface PdfTextExtractor {
    suspend fun extractText(pdfBytes: ByteArray, maxPages: Int = 50): String
}

/**
 * On-device text-to-speech pronunciation service.
 */
interface SpeechService {
    fun isLanguageAvailable(languageCode: String): Boolean
    fun speak(text: String, languageCode: String)
    fun stop()
}

/**
 * Tactile feedback service.
 */
interface HapticsService {
    enum class Impact { LIGHT, MEDIUM, HEAVY, SOFT, RIGID }
    enum class Notify { SUCCESS, WARNING, ERROR }

    var isEnabled: Boolean
    fun impact(style: Impact)
    fun selection()
    fun notify(type: Notify)
}

/**
 * Daily study reminder notification scheduler.
 */
interface ReminderService {
    enum class AuthorizationState { NOT_DETERMINED, DENIED, AUTHORIZED }

    suspend fun authorizationState(): AuthorizationState
    suspend fun scheduleDailyReminder(hour: Int, minute: Int)
    suspend fun cancelDailyReminder()
}

/**
 * Hardware-backed encrypted key/secret storage (Android Keystore / EncryptedSharedPreferences).
 */
interface SecureKeyStore {
    suspend fun getSecret(key: String): String?
    suspend fun putSecret(key: String, value: String)
    suspend fun removeSecret(key: String)
    suspend fun clearAll()

    companion object {
        const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
        const val KEY_ANTHROPIC_API_KEY = "anthropic_api_key"
        const val KEY_DEEPGRAM_API_KEY = "deepgram_api_key"
        const val KEY_AUTH_ACCESS_TOKEN = "auth_access_token"
        const val KEY_AUTH_REFRESH_TOKEN = "auth_refresh_token"
    }
}
