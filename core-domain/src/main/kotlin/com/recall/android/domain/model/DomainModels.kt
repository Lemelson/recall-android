package com.recall.android.domain.model

import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
enum class ThemeMode(val rawValue: String, val title: String) {
    @SerialName("system")
    SYSTEM("system", "System"),

    @SerialName("light")
    LIGHT("light", "Light"),

    @SerialName("dark")
    DARK("dark", "Dark");

    companion object {
        fun fromRaw(raw: String): ThemeMode = entries.firstOrNull { it.rawValue == raw } ?: SYSTEM
    }
}

@Serializable
data class Deck(
    val id: String,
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
    val schedulerType: SchedulerIdentifier = SchedulerIdentifier.SM2,
    val schedulerConfig: SchedulerConfig = SchedulerConfig(),
    val noteTypeId: NoteTypeIdentifier = NoteTypeIdentifier.BASIC,
) {
    val averageRating: Double
        get() = if (ratingCount > 0) ratingSum.toDouble() / ratingCount.toDouble() else 0.0

    val noteType: NoteTypeBlueprint
        get() = NoteTypeRegistry.shared.blueprintOrBasic(noteTypeId)
}

@Serializable
data class Card(
    val id: String,
    val deckId: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val noteTypeId: NoteTypeIdentifier = NoteTypeIdentifier.BASIC,
    val fieldValues: CardFieldValues = emptyMap(),
    val tags: List<String> = emptyList(),
    val isFrozen: Boolean = false,
) {
    val noteType: NoteTypeBlueprint
        get() = NoteTypeRegistry.shared.blueprintOrBasic(noteTypeId)

    val frontPreview: String
        get() = fieldValues.renderedText(noteType.front)

    val backPreview: String
        get() = fieldValues.renderedText(noteType.back)

    val listTitle: String
        get() {
            val front = frontPreview.trim()
            return front.ifEmpty { backPreview }
        }
}

@Serializable
data class ReviewState(
    val id: String,
    val cardId: String,
    val deckId: String,
    val direction: ReviewDirection = ReviewDirection.FORWARD,
    val isSuspended: Boolean = false,
    val snapshot: ReviewStateSnapshot,
)

@Serializable
data class CardWithReviewStates(
    val card: Card,
    val reviewStates: List<ReviewState>,
) {
    val primaryReviewState: ReviewState?
        get() = reviewStates.firstOrNull { it.direction == ReviewDirection.FORWARD }
            ?: reviewStates.firstOrNull()

    val primaryLearningState: CardLearningState
        get() = primaryReviewState?.snapshot?.state ?: CardLearningState.NOT_STUDIED

    val primaryBucket: CardLearningState.Bucket
        get() = primaryLearningState.bucket

    val isBidirectional: Boolean
        get() = reviewStates.any { it.direction == ReviewDirection.REVERSE }
}

@Serializable
data class StudySession(
    val id: String,
    val deckId: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val cardsReviewed: Int = 0,
    val cardsLearned: Int = 0,
)

@Serializable
data class ReviewLog(
    val id: String,
    val cardId: String,
    val deckId: String,
    val reviewStateId: String? = null,
    val sessionId: String? = null,
    val rating: Rating,
    val direction: ReviewDirection = ReviewDirection.FORWARD,
    val stateBefore: CardLearningState = CardLearningState.NOT_STUDIED,
    val timestampMillis: Long,
    val intervalBeforeSeconds: Double = 0.0,
    val intervalAfterSeconds: Double = 0.0,
    val responseTimeMs: Int = 0,
)

@Serializable
enum class AIProvider(val rawValue: String, val displayName: String) {
    @SerialName("anthropic")
    ANTHROPIC("anthropic", "Claude API (Anthropic)"),

    @SerialName("openrouter")
    OPENROUTER("openrouter", "OpenRouter");

    companion object {
        fun fromRaw(raw: String): AIProvider =
            entries.firstOrNull { it.rawValue.equals(raw, ignoreCase = true) } ?: ANTHROPIC
    }
}

@Serializable
enum class TranscriptionProvider(val rawValue: String, val displayName: String) {
    @SerialName("deepgram")
    DEEPGRAM("deepgram", "Deepgram Nova-3 (Spokenly)"),

    @SerialName("whisper")
    OPENROUTER_WHISPER("whisper", "OpenRouter Whisper");

    companion object {
        fun fromRaw(raw: String): TranscriptionProvider =
            entries.firstOrNull { it.rawValue.equals(raw, ignoreCase = true) } ?: DEEPGRAM
    }
}

@Serializable
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val defaultSchedulerId: SchedulerIdentifier = SchedulerIdentifier.SM2,
    val openRouterModel: String = DEFAULT_OPENROUTER_MODEL,
    val lastSeenWhatsNewVersion: Int = 0,
    val onboardingCompleted: Boolean = false,
    val studyTutorialCompleted: Boolean = false,
    val streakFreezesAvailable: Int = 1,
    val hapticsEnabled: Boolean = true,
    val ttsAutoPlay: Boolean = false,
    val allowPublishing: Boolean = false,
    val aiProvider: AIProvider = AIProvider.ANTHROPIC,
    val anthropicModel: String = DEFAULT_ANTHROPIC_MODEL,
    val transcriptionProvider: TranscriptionProvider = TranscriptionProvider.DEEPGRAM,
    val deepgramModel: String = DEFAULT_DEEPGRAM_MODEL,
    val deepgramLanguageHints: String = DEFAULT_DEEPGRAM_LANGUAGE_HINTS,
) {
    companion object {
        const val DEFAULT_OPENROUTER_MODEL = "deepseek/deepseek-v4-flash-0731"
        const val DEFAULT_TRANSCRIPTION_MODEL = "openai/whisper-large-v3-turbo"
        const val DEFAULT_ANTHROPIC_MODEL = "claude-opus-5-5"
        const val DEFAULT_DEEPGRAM_MODEL = "nova-3"
        const val DEFAULT_DEEPGRAM_LANGUAGE_HINTS = "ru,en,sr"
    }
}

@Serializable
data class UserProfile(
    val id: String,
    val displayName: String,
    val handle: String = "",
    val email: String? = null,
    val emojiAvatar: String = DEFAULT_AVATAR_EMOJI,
    val avatarColorHex: String = DEFAULT_AVATAR_COLOR_HEX,
    val bio: String? = null,
    val joinedAtMillis: Long = 0L,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalReviews: Int = 0,
    val isSignedIn: Boolean = false,
    val isRemote: Boolean = false,
) {
    companion object {
        const val DEFAULT_AVATAR_EMOJI = "🦊"
        const val DEFAULT_AVATAR_COLOR_HEX = "2E75F5"

        fun suggestedName(fromEmail: String): String {
            val local = fromEmail.substringBefore('@').trim()
            return local.ifEmpty { "Learner" }
        }
    }
}

@Serializable
data class ProfileUpdate(
    val displayName: String? = null,
    val handle: String? = null,
    val emojiAvatar: String? = null,
    val avatarColorHex: String? = null,
    val bio: String? = null,
    val clearBio: Boolean = false,
)

@Serializable
data class PublishedDeck(
    val id: String,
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
    val payload: SharedDeckPayload? = null,
)

@Serializable
data class DeckRating(
    val deckId: String,
    val average: Double = 0.0,
    val count: Int = 0,
    val yourStars: Int? = null,
)

@Serializable
data class DeckComment(
    val id: String,
    val deckId: String,
    val authorName: String,
    val text: String,
    val createdAtMillis: Long,
    val isMine: Boolean = false,
)

@Serializable
data class LeaderboardEntry(
    val id: String,
    val displayName: String,
    val avatarEmoji: String,
    val streakDays: Int,
    val isYou: Boolean = false,
    val isSample: Boolean = false,
)

@Serializable
data class AIUsageSummary(
    val weekStartMillis: Long,
    val transcriptionSeconds: Double = 0.0,
    val generationRequests: Int = 0,
    val tokensUsed: Int = 0,
)

/**
 * Per-deck summary statistics for deck list and deck detail views.
 */
@Serializable
data class DeckStatistics(
    val totalCards: Int,
    val notStudied: Int,
    val learning: Int,
    val mastered: Int,
    val todayNew: Int,
    val todayLearning: Int,
    val todayReview: Int,
) {
    val todayTotal: Int
        get() = todayNew + todayLearning + todayReview

    companion object {
        val EMPTY = DeckStatistics(
            totalCards = 0,
            notStudied = 0,
            learning = 0,
            mastered = 0,
            todayNew = 0,
            todayLearning = 0,
            todayReview = 0,
        )
    }
}

@Serializable
data class DailyReviewCount(
    val dayEpochDay: Long,
    val count: Int,
    val studyTimeMs: Long = 0L,
) {
    val date: LocalDate
        get() = LocalDate.ofEpochDay(dayEpochDay)
}

@Serializable
data class ForecastDay(
    val dayOffset: Int,
    val dayEpochDay: Long,
    val dueCount: Int,
) {
    val date: LocalDate
        get() = LocalDate.ofEpochDay(dayEpochDay)
}

@Serializable
data class DeckBreakdownStat(
    val deckId: String,
    val deckName: String,
    val totalCards: Int,
    val notStudied: Int,
    val learning: Int,
    val mastered: Int,
    val dueToday: Int,
    val retentionRate: Double? = null,
)

/**
 * Pure daily queue-limit arithmetic shared by deck statistics and study queue construction.
 * Operates on review states (directions), not cards, so bidirectional cards yield two states.
 */
@Serializable
data class DailyQueuePlan(
    val learning: Int,
    val review: Int,
    val newCards: Int,
) {
    val total: Int
        get() = learning + review + newCards

    companion object {
        val NONE = DailyQueuePlan(learning = 0, review = 0, newCards = 0)

        /**
         * Computes today's queue segment counts matching iOS `DailyQueuePlan` 1:1.
         *
         * @param dueLearning available (non-suspended) learning states due now
         * @param dueReview available review/mastered states due now
         * @param notStudied available not-studied states
         * @param newLimit daily new-card cap (0 disables introducing new cards today)
         * @param introducedToday today's review logs with `stateBefore == NOT_STUDIED`
         * @param reviewLimit daily review cap (0 means unlimited)
         * @param reviewsDoneToday today's review logs with `stateBefore == REVIEW || MASTERED`
         * @param metersNewCards false for schedule-free cram schedulers (ignores [newLimit])
         */
        fun compute(
            dueLearning: Int,
            dueReview: Int,
            notStudied: Int,
            newLimit: Int,
            introducedToday: Int,
            reviewLimit: Int,
            reviewsDoneToday: Int,
            metersNewCards: Boolean = true,
        ): DailyQueuePlan {
            val learningCount = dueLearning.coerceAtLeast(0)
            val reviewCount = if (reviewLimit > 0) {
                minOf(dueReview.coerceAtLeast(0), (reviewLimit - reviewsDoneToday).coerceAtLeast(0))
            } else {
                dueReview.coerceAtLeast(0)
            }
            val newCount = if (metersNewCards) {
                if (newLimit > 0) {
                    minOf(notStudied.coerceAtLeast(0), (newLimit - introducedToday).coerceAtLeast(0))
                } else {
                    0
                }
            } else {
                notStudied.coerceAtLeast(0)
            }
            return DailyQueuePlan(
                learning = learningCount,
                review = reviewCount,
                newCards = newCount,
            )
        }
    }
}

/**
 * Portable card inside a `.recalldeck` payload (compatible with iOS `SharedCard`).
 * Study progress is intentionally omitted so recipients start fresh.
 */
@Serializable
data class SharedCardPayload(
    val fields: Map<String, String>,
    val tags: List<String> = emptyList(),
    val reverse: Boolean? = null,
) {
    companion object {
        fun basic(front: String, back: String, tags: List<String> = emptyList(), reverse: Boolean? = null) =
            SharedCardPayload(
                fields = mapOf("front" to front, "back" to back),
                tags = tags,
                reverse = reverse,
            )
    }
}

/**
 * Portable deck payload for `.recalldeck` files and server code-sharing.
 * Wire JSON keys match iOS `SharedDeck.swift` 1:1 (including `noteTypeID` and ISO-8601 `exportedAt`).
 */
@Serializable
data class SharedDeckPayload(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val name: String,
    val summary: String? = null,
    val authorName: String? = null,
    @SerialName("noteTypeID")
    val noteTypeId: String = NoteTypeIdentifier.BASIC.rawValue,
    val schedulerType: String = SchedulerIdentifier.SM2.rawValue,
    val newCardsPerDayLimit: Int? = null,
    val reviewsPerDayLimit: Int? = null,
    val cards: List<SharedCardPayload>,
    val exportedAt: String = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC)),
) {
    /** Non-null if this payload was created by a newer format version than this build supports. */
    val unsupportedFormatVersion: Int?
        get() = if (formatVersion > CURRENT_FORMAT_VERSION) formatVersion else null

    val exportedAtMillis: Long?
        get() = runCatching { Instant.parse(exportedAt).toEpochMilli() }.getOrNull()

    companion object {
        const val CURRENT_FORMAT_VERSION = 2

        fun formatExportedAt(epochMillis: Long): String =
            DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(epochMillis))
    }
}

/**
 * Short human-dictatable deck sharing code (8 chars, ambiguous 0/O/1/I/L omitted).
 * Exact 1:1 parity with iOS `ShareCode`.
 */
@Serializable
@JvmInline
value class ShareCode(val rawValue: String) {
    val isPlausible: Boolean
        get() = rawValue.length == LENGTH && rawValue.all { it in ALPHABET }

    companion object {
        const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
        const val LENGTH = 8

        fun fromUserInput(input: String): ShareCode {
            val cleaned = input.uppercase(Locale.US).filter { it in ALPHABET }
            return ShareCode(cleaned)
        }

        fun generate(random: kotlin.random.Random = kotlin.random.Random.Default): ShareCode {
            val chars = CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }
            return ShareCode(String(chars))
        }
    }
}

/**
 * Shared email/password validation rules matching iOS `CredentialsValidator`.
 */
object CredentialsValidator {
    const val MINIMUM_PASSWORD_LENGTH = 8

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        if (' ' in trimmed) return false
        val parts = trimmed.split('@')
        if (parts.size != 2 || parts[0].isEmpty()) return false
        val domain = parts[1]
        return '.' in domain && !domain.startsWith('.') && !domain.endsWith('.')
    }

    fun isValidPassword(password: String): Boolean = password.length >= MINIMUM_PASSWORD_LENGTH
}

/**
 * Pure RFC-4180 CSV exporter for [ReviewLog] backup, matching iOS `ReviewLogCSV` 1:1.
 */
object ReviewLogCsvExporter {
    const val HEADER =
        "timestamp,deck,card_id,rating,direction,state_before,interval_before_days,interval_after_days,response_ms"

    private const val SECONDS_PER_DAY = 86_400.0

    fun export(logs: List<ReviewLog>, deckNamesById: Map<String, String>): String {
        val sorted = logs.sortedBy { it.timestampMillis }
        val lines = ArrayList<String>(sorted.size + 1)
        lines += HEADER
        for (log in sorted) {
            lines += row(log, deckNamesById[log.deckId])
        }
        return lines.joinToString("\n") + "\n"
    }

    fun row(log: ReviewLog, deckName: String?): String = listOf(
        DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(log.timestampMillis)),
        escape(deckName.orEmpty()),
        log.cardId,
        log.rating.rawValue,
        log.direction.rawValue,
        log.stateBefore.rawValue,
        String.format(Locale.US, "%.2f", log.intervalBeforeSeconds / SECONDS_PER_DAY),
        String.format(Locale.US, "%.2f", log.intervalAfterSeconds / SECONDS_PER_DAY),
        log.responseTimeMs.toString(),
    ).joinToString(",")

    fun escape(field: String): String {
        val needsQuotes = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return field
        return "\"" + field.replace("\"", "\"\"") + "\""
    }
}
