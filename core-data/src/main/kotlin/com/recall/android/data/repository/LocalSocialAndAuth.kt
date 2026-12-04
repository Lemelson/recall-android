package com.recall.android.data.repository

import androidx.room.withTransaction
import com.recall.android.data.local.DeckCommentEntity
import com.recall.android.data.local.DeckRatingEntity
import com.recall.android.data.local.EntityMappers
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.EntityMappers.toEntity
import com.recall.android.data.local.PublishedDeckEntity
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.StarterDecksCatalog
import com.recall.android.data.local.UserProfileEntity
import com.recall.android.domain.model.CredentialsValidator
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.DeckRating
import com.recall.android.domain.model.LeaderboardEntry
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.ProfileUpdate
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.model.SharedCardPayload
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.repository.AuthRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.StreakCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.util.UUID

sealed class SocialException(message: String) : Exception(message) {
    class NotConfigured : SocialException("Remote social service is not configured.")
    class NotSignedIn : SocialException("You must sign in to perform this action.")
    class EmailConfirmationRequired : SocialException("Please confirm your email address to complete sign up.")
    class InvalidCredentials(detail: String) : SocialException(detail)
    class InvalidResponse(detail: String = "Unexpected response from server.") : SocialException(detail)
    class SecureStorage : SocialException("Could not access secure session storage.")
    class Http(val statusCode: Int, val detail: String?) :
        SocialException("Request failed ($statusCode)${detail?.let { ": $it" }.orEmpty()}")
}

sealed class SharingException(message: String) : Exception(message) {
    class NotConfigured : SharingException("Cloud code sharing is not configured.")
    class AuthenticationRequired : SharingException("Sign in to publish a share code.")
    class CodeNotFound : SharingException("No shared deck was found for that code.")
    class UnsupportedFormat(val version: Int) : SharingException(
        "This deck was created with a newer Recall format (v$version). Update the app to import it.",
    )
    class InvalidResponse(detail: String = "Unexpected response from sharing service.") : SharingException(detail)
    class Http(val statusCode: Int, val detail: String?) :
        SharingException("Sharing request failed ($statusCode)${detail?.let { ": $it" }.orEmpty()}")
}

class LocalAuthRepository(
    private val db: RecallDatabase,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : AuthRepository {
    private val profileDao = db.userProfileDao()

    override val isRemote: Boolean = false

    override fun observeCurrentUser(): Flow<UserProfile?> =
        profileDao.observeSignedInProfile().map { it?.toDomain() }

    override suspend fun currentUser(): UserProfile? =
        profileDao.getSignedInProfile()?.toDomain()

    override suspend fun signIn(email: String, password: String): UserProfile =
        activateProfile(email, password)

    override suspend fun signUp(email: String, password: String): UserProfile =
        activateProfile(email, password)

    override suspend fun signOut() {
        val profile = profileDao.getFirstProfile() ?: return
        profileDao.upsert(profile.copy(isSignedIn = false))
    }

    override suspend fun deleteAccount() {
        val profile = profileDao.getSignedInProfile() ?: throw SocialException.NotSignedIn()
        profileDao.deleteById(profile.id)
    }

    override suspend fun updateProfile(update: ProfileUpdate): UserProfile {
        val profile = profileDao.getSignedInProfile() ?: throw SocialException.NotSignedIn()
        val newName = update.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: profile.displayName
        val newHandle = update.handle?.trim() ?: profile.handle
        val newBio = when {
            update.clearBio -> null
            update.bio != null -> update.bio?.trim()?.takeIf { it.isNotEmpty() }
            else -> profile.bio
        }
        val updated = profile.copy(
            displayName = newName,
            handle = newHandle,
            emojiAvatar = update.emojiAvatar ?: profile.emojiAvatar,
            avatarColorHex = update.avatarColorHex ?: profile.avatarColorHex,
            bio = newBio,
        )
        profileDao.upsert(updated)
        return updated.toDomain()
    }

    private suspend fun activateProfile(email: String, password: String): UserProfile {
        val trimmedEmail = email.trim()
        if (!CredentialsValidator.isValidEmail(trimmedEmail)) {
            throw SocialException.InvalidCredentials("Please enter a valid email address.")
        }
        if (!CredentialsValidator.isValidPassword(password)) {
            throw SocialException.InvalidCredentials(
                "Password must be at least ${CredentialsValidator.MINIMUM_PASSWORD_LENGTH} characters.",
            )
        }
        val existing = profileDao.getFirstProfile()
        val updated = if (existing != null) {
            existing.copy(email = trimmedEmail, isSignedIn = true, isRemote = false)
        } else {
            val suggested = UserProfile.suggestedName(trimmedEmail)
            UserProfileEntity(
                id = UUID.randomUUID().toString(),
                displayName = suggested,
                handle = suggested.lowercase().filter { it.isLetterOrDigit() || it == '_' },
                email = trimmedEmail,
                emojiAvatar = UserProfile.DEFAULT_AVATAR_EMOJI,
                avatarColorHex = UserProfile.DEFAULT_AVATAR_COLOR_HEX,
                joinedAtMillis = nowProvider(),
                isSignedIn = true,
                isRemote = false,
            )
        }
        profileDao.upsert(updated)
        return updated.toDomain()
    }
}

class LocalSocialRepository(
    private val db: RecallDatabase,
    private val starterCatalog: List<PublishedDeck> = StarterDecksCatalog.decks,
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : SocialRepository {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val reviewLogDao = db.reviewLogDao()
    private val profileDao = db.userProfileDao()
    private val socialDao = db.socialDao()

    override val isRemote: Boolean = false

    override suspend fun catalog(): List<PublishedDeck> {
        val localPublished = socialDao.getAllPublishedDecks().map { it.toDomain() }
        val seen = HashSet<String>(starterCatalog.size + localPublished.size)
        val merged = ArrayList<PublishedDeck>(starterCatalog.size + localPublished.size)
        for (deck in starterCatalog) {
            if (seen.add(deck.id)) merged += deck
        }
        for (deck in localPublished) {
            if (seen.add(deck.id)) merged += deck
        }
        return merged
    }

    override suspend fun searchCatalog(query: String): List<PublishedDeck> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return catalog().filter { deck ->
            deck.id.lowercase().contains(normalized) ||
                deck.title.lowercase().contains(normalized) ||
                deck.category.lowercase().contains(normalized) ||
                (deck.summary?.lowercase()?.contains(normalized) == true) ||
                deck.authorName.lowercase().contains(normalized)
        }
    }

    override suspend fun publishDeck(
        deckId: String,
        category: String,
        summary: String?,
    ): PublishedDeck = db.withTransaction {
        val deck = deckDao.getDeck(deckId)
            ?: throw IllegalArgumentException("Deck not found: $deckId")
        val cardsWithStates = cardDao.getCardsWithStatesByDeck(deckId)
        val profile = profileDao.getSignedInProfile()
        val now = nowProvider()

        val payload = buildSharedPayload(
            deck = deck.toDomain(),
            cardsWithStates = cardsWithStates.map { it.toDomain() },
            summary = summary,
            authorName = profile?.displayName,
            exportedAtMillis = now,
        )

        val isLanguageDeck = deck.schedulerType == SchedulerIdentifier.LANGUAGE.rawValue ||
            deck.noteTypeId == NoteTypeIdentifier.LANGUAGE_TRIPLE.rawValue ||
            deck.noteTypeId == NoteTypeIdentifier.SERBIAN_TRAVEL.rawValue
        val resolvedCategory = if (category == "Community" && isLanguageDeck) "Languages" else category
        val symbol = if (isLanguageDeck) "character.bubble.fill" else "rectangle.stack.fill"
        val tintHex = parseTintHex(deck.colorHex) ?: 0x6C5CE7L

        val existing = socialDao.getPublishedDeckByDeckId(deckId)
        val publishedEntity = PublishedDeckEntity(
            id = existing?.id ?: deckId.lowercase(),
            deckId = deckId,
            title = deck.name,
            category = resolvedCategory,
            symbol = symbol,
            tintHex = tintHex,
            summary = summary ?: payload.summary,
            authorName = profile?.displayName ?: "You",
            shareCode = deck.shareCode,
            cardCount = payload.cards.size,
            curated = false,
            schedulerType = deck.schedulerType,
            averageRating = existing?.averageRating ?: 0.0,
            ratingCount = existing?.ratingCount ?: 0,
            studiersCount = existing?.studiersCount ?: 0,
            publishedAtMillis = now,
            payloadJson = EntityMappers.encodeSharedDeckPayload(payload),
        )
        socialDao.upsertPublishedDeck(publishedEntity)
        deckDao.upsert(
            deck.copy(
                isPublished = true,
                publishedAtMillis = now,
                authorProfileId = profile?.id ?: deck.authorProfileId,
                updatedAtMillis = now,
            ),
        )
        publishedEntity.toDomain()
    }

    override suspend fun unpublishDeck(deckId: String) {
        db.withTransaction {
            socialDao.deletePublishedDeckByDeckId(deckId)
            val deck = deckDao.getDeck(deckId) ?: return@withTransaction
            deckDao.upsert(
                deck.copy(
                    isPublished = false,
                    publishedAtMillis = null,
                    updatedAtMillis = nowProvider(),
                ),
            )
        }
    }

    override suspend fun rateDeck(catalogDeckId: String, stars: Int) {
        val clamped = stars.coerceIn(1, 5)
        socialDao.upsertRating(
            DeckRatingEntity(
                catalogDeckId = catalogDeckId,
                stars = clamped,
                updatedAtMillis = nowProvider(),
            ),
        )
    }

    override suspend fun ratingSummary(catalogDeckId: String): DeckRating {
        val row = socialDao.getRating(catalogDeckId)
            ?: return DeckRating(deckId = catalogDeckId, average = 0.0, count = 0, yourStars = null)
        return DeckRating(
            deckId = catalogDeckId,
            average = row.stars.toDouble(),
            count = 1,
            yourStars = row.stars,
        )
    }

    override suspend fun comments(catalogDeckId: String): List<DeckComment> =
        socialDao.getComments(catalogDeckId).map { it.toDomain() }

    override suspend fun addComment(catalogDeckId: String, text: String): DeckComment {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 2_000) {
            throw SocialException.InvalidResponse("Comment must be between 1 and 2,000 characters.")
        }
        val authorName = profileDao.getSignedInProfile()?.displayName ?: "You"
        val entity = DeckCommentEntity(
            id = UUID.randomUUID().toString(),
            catalogDeckId = catalogDeckId,
            authorName = authorName,
            text = trimmed,
            createdAtMillis = nowProvider(),
            isMine = true,
        )
        socialDao.insertComment(entity)
        return entity.toDomain()
    }

    override suspend fun deleteComment(commentId: String) {
        socialDao.deleteCommentById(commentId)
    }

    override suspend fun recordStudyActivity(dayEpochMillis: Long, reviewCount: Int) {
        // Local streaks are derived directly from ReviewLog to keep a single source of truth.
    }

    override suspend fun leaderboard(): List<LeaderboardEntry> {
        val timestamps = reviewLogDao.getAllTimestamps()
        val streak = StreakCalculator.streaksFromTimestamps(
            reviewTimestampsMillis = timestamps,
            nowMillis = nowProvider(),
            zoneId = zoneIdProvider(),
        ).current

        val profile = profileDao.getSignedInProfile()
        val you = LeaderboardEntry(
            id = "local-user",
            displayName = profile?.displayName ?: "You",
            avatarEmoji = profile?.emojiAvatar ?: "🙂",
            streakDays = streak,
            isYou = true,
            isSample = false,
        )
        return (SAMPLE_LEADERBOARD_ENTRIES + you).sortedWith(
            compareByDescending<LeaderboardEntry> { it.streakDays }
                .thenByDescending { it.isYou },
        )
    }

    companion object {
        val SAMPLE_LEADERBOARD_ENTRIES: List<LeaderboardEntry> = listOf(
            LeaderboardEntry(id = "sample-1", displayName = "Maya", avatarEmoji = "🦉", streakDays = 21, isSample = true),
            LeaderboardEntry(id = "sample-2", displayName = "Tom", avatarEmoji = "🐢", streakDays = 12, isSample = true),
            LeaderboardEntry(id = "sample-3", displayName = "Ana", avatarEmoji = "🐝", streakDays = 6, isSample = true),
            LeaderboardEntry(id = "sample-4", displayName = "Leo", avatarEmoji = "🦁", streakDays = 3, isSample = true),
        )

        internal fun buildSharedPayload(
            deck: com.recall.android.domain.model.Deck,
            cardsWithStates: List<com.recall.android.domain.model.CardWithReviewStates>,
            summary: String? = null,
            authorName: String? = null,
            exportedAtMillis: Long = System.currentTimeMillis(),
        ): SharedDeckPayload {
            val sharedCards = cardsWithStates
                .sortedBy { it.card.createdAtMillis }
                .map { item ->
                    SharedCardPayload(
                        fields = item.card.fieldValues.mapValues { (_, content) -> content.text },
                        tags = item.card.tags,
                        reverse = if (item.reviewStates.any { it.direction == ReviewDirection.REVERSE }) true else null,
                    )
                }
            return SharedDeckPayload(
                name = deck.name,
                summary = summary,
                authorName = authorName,
                noteTypeId = deck.noteTypeId.rawValue,
                schedulerType = deck.schedulerType.rawValue,
                newCardsPerDayLimit = deck.newCardsPerDayLimit,
                reviewsPerDayLimit = deck.reviewsPerDayLimit,
                cards = sharedCards,
                exportedAt = SharedDeckPayload.formatExportedAt(exportedAtMillis),
            )
        }

        internal fun parseTintHex(value: String?): Long? {
            if (value == null) return null
            val cleaned = value.trim().removePrefix("#")
            if (cleaned.length != 6) return null
            return cleaned.toLongOrNull(16)
        }
    }
}
