package com.recall.android.data.local

import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.CardWithReviewStates
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.ReviewStateSnapshot
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.model.StudySession
import com.recall.android.domain.model.ThemeMode
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

object EntityMappers {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val fieldValuesSerializer = MapSerializer(String.serializer(), CardContent.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())
    private val doubleMapSerializer = MapSerializer(String.serializer(), Double.serializer())

    fun encodeSchedulerConfig(config: SchedulerConfig): String =
        json.encodeToString(SchedulerConfig.serializer(), config)

    fun decodeSchedulerConfig(raw: String): SchedulerConfig =
        runCatching { json.decodeFromString(SchedulerConfig.serializer(), raw) }
            .getOrDefault(SchedulerConfig())

    fun encodeFieldValues(values: CardFieldValues): String =
        json.encodeToString(fieldValuesSerializer, values)

    fun decodeFieldValues(raw: String): CardFieldValues =
        runCatching { json.decodeFromString(fieldValuesSerializer, raw) }
            .getOrDefault(emptyMap())

    fun encodeTags(tags: List<String>): String =
        json.encodeToString(stringListSerializer, tags)

    fun decodeTags(raw: String): List<String> =
        runCatching { json.decodeFromString(stringListSerializer, raw) }
            .getOrDefault(emptyList())

    fun encodeDoubleMap(map: Map<String, Double>): String =
        json.encodeToString(doubleMapSerializer, map)

    fun decodeDoubleMap(raw: String): Map<String, Double> =
        runCatching { json.decodeFromString(doubleMapSerializer, raw) }
            .getOrDefault(emptyMap())

    fun encodeSharedDeckPayload(payload: SharedDeckPayload?): String? =
        payload?.let { json.encodeToString(SharedDeckPayload.serializer(), it) }

    fun decodeSharedDeckPayload(raw: String?): SharedDeckPayload? =
        raw?.let { runCatching { json.decodeFromString(SharedDeckPayload.serializer(), it) }.getOrNull() }

    // MARK: Deck

    fun DeckEntity.toDomain(): Deck = Deck(
        id = id,
        name = name,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        newCardsPerDayLimit = newCardsPerDayLimit,
        reviewsPerDayLimit = reviewsPerDayLimit,
        parentFolderId = parentFolderId,
        sourceLibraryId = sourceLibraryId,
        colorHex = colorHex,
        isPublished = isPublished,
        publishedAtMillis = publishedAtMillis,
        ratingSum = ratingSum,
        ratingCount = ratingCount,
        studiersCount = studiersCount,
        isArchived = isArchived,
        shareCode = shareCode,
        sharedAtMillis = sharedAtMillis,
        authorProfileId = authorProfileId,
        schedulerType = SchedulerIdentifier(schedulerType),
        schedulerConfig = decodeSchedulerConfig(schedulerConfigJson),
        noteTypeId = NoteTypeIdentifier(noteTypeId),
    )

    fun Deck.toEntity(): DeckEntity = DeckEntity(
        id = id,
        name = name,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        newCardsPerDayLimit = newCardsPerDayLimit,
        reviewsPerDayLimit = reviewsPerDayLimit,
        parentFolderId = parentFolderId,
        sourceLibraryId = sourceLibraryId,
        colorHex = colorHex,
        isPublished = isPublished,
        publishedAtMillis = publishedAtMillis,
        ratingSum = ratingSum,
        ratingCount = ratingCount,
        studiersCount = studiersCount,
        isArchived = isArchived,
        shareCode = shareCode,
        sharedAtMillis = sharedAtMillis,
        authorProfileId = authorProfileId,
        schedulerType = schedulerType.rawValue,
        schedulerConfigJson = encodeSchedulerConfig(schedulerConfig),
        noteTypeId = noteTypeId.rawValue,
    )

    // MARK: Card & ReviewState

    fun CardEntity.toDomain(): Card = Card(
        id = id,
        deckId = deckId,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        noteTypeId = NoteTypeIdentifier(noteTypeId),
        fieldValues = decodeFieldValues(fieldValuesJson),
        tags = decodeTags(tagsJson),
        isFrozen = isFrozen,
    )

    fun Card.toEntity(): CardEntity = CardEntity(
        id = id,
        deckId = deckId,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        noteTypeId = noteTypeId.rawValue,
        fieldValuesJson = encodeFieldValues(fieldValues),
        tagsJson = encodeTags(tags),
        isFrozen = isFrozen,
    )

    fun ReviewStateEntity.toDomain(): ReviewState = ReviewState(
        id = id,
        cardId = cardId,
        deckId = deckId,
        direction = ReviewDirection.fromRaw(directionRaw) ?: ReviewDirection.FORWARD,
        isSuspended = isSuspended,
        snapshot = ReviewStateSnapshot(
            state = CardLearningState.fromRaw(stateRaw) ?: CardLearningState.NOT_STUDIED,
            dueAtMillis = dueAtMillis,
            intervalSeconds = intervalSeconds,
            easeFactor = easeFactor,
            repetitions = repetitions,
            lapses = lapses,
            lastReviewedAtMillis = lastReviewedAtMillis,
            schedulerState = decodeDoubleMap(schedulerStateJson),
        ),
    )

    fun ReviewState.toEntity(): ReviewStateEntity = ReviewStateEntity(
        id = id,
        cardId = cardId,
        deckId = deckId,
        directionRaw = direction.rawValue,
        isSuspended = isSuspended,
        stateRaw = snapshot.state.rawValue,
        dueAtMillis = snapshot.dueAtMillis,
        intervalSeconds = snapshot.intervalSeconds,
        easeFactor = snapshot.easeFactor,
        repetitions = snapshot.repetitions,
        lapses = snapshot.lapses,
        lastReviewedAtMillis = snapshot.lastReviewedAtMillis,
        schedulerStateJson = encodeDoubleMap(snapshot.schedulerState),
    )

    fun CardWithStatesRelation.toDomain(): CardWithReviewStates = CardWithReviewStates(
        card = card.toDomain(),
        reviewStates = reviewStates
            .sortedBy { it.directionRaw }
            .map { it.toDomain() },
    )

    // MARK: StudySession & ReviewLog

    fun StudySessionEntity.toDomain(): StudySession = StudySession(
        id = id,
        deckId = deckId,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis,
        cardsReviewed = cardsReviewed,
        cardsLearned = cardsLearned,
    )

    fun StudySession.toEntity(): StudySessionEntity = StudySessionEntity(
        id = id,
        deckId = deckId,
        startedAtMillis = startedAtMillis,
        endedAtMillis = endedAtMillis,
        cardsReviewed = cardsReviewed,
        cardsLearned = cardsLearned,
    )

    fun ReviewLogEntity.toDomain(): ReviewLog = ReviewLog(
        id = id,
        cardId = cardId,
        deckId = deckId,
        reviewStateId = reviewStateId,
        sessionId = sessionId,
        rating = Rating.fromRaw(ratingRaw) ?: Rating.GOOD,
        direction = ReviewDirection.fromRaw(directionRaw) ?: ReviewDirection.FORWARD,
        stateBefore = CardLearningState.fromRaw(stateBeforeRaw) ?: CardLearningState.NOT_STUDIED,
        timestampMillis = timestampMillis,
        intervalBeforeSeconds = intervalBeforeSeconds,
        intervalAfterSeconds = intervalAfterSeconds,
        responseTimeMs = responseTimeMs,
    )

    fun ReviewLog.toEntity(): ReviewLogEntity = ReviewLogEntity(
        id = id,
        cardId = cardId,
        deckId = deckId,
        reviewStateId = reviewStateId,
        sessionId = sessionId,
        ratingRaw = rating.rawValue,
        directionRaw = direction.rawValue,
        stateBeforeRaw = stateBefore.rawValue,
        timestampMillis = timestampMillis,
        intervalBeforeSeconds = intervalBeforeSeconds,
        intervalAfterSeconds = intervalAfterSeconds,
        responseTimeMs = responseTimeMs,
    )

    // MARK: UserSettings & UserProfile

    fun UserSettingsEntity.toDomain(): UserSettings = UserSettings(
        themeMode = ThemeMode.fromRaw(themeModeRaw),
        useDynamicColor = useDynamicColor,
        dailyReminderEnabled = dailyReminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        defaultSchedulerId = SchedulerIdentifier(defaultSchedulerId),
        openRouterModel = openRouterModel,
        lastSeenWhatsNewVersion = lastSeenWhatsNewVersion,
        onboardingCompleted = onboardingCompleted,
        studyTutorialCompleted = studyTutorialCompleted,
        streakFreezesAvailable = streakFreezesAvailable,
        hapticsEnabled = hapticsEnabled,
        ttsAutoPlay = ttsAutoPlay,
        allowPublishing = allowPublishing,
        aiProvider = AIProvider.fromRaw(aiProviderRaw),
        anthropicModel = anthropicModel,
        transcriptionProvider = TranscriptionProvider.fromRaw(transcriptionProviderRaw),
        deepgramModel = deepgramModel,
        deepgramLanguageHints = deepgramLanguageHints,
    )

    fun UserSettings.toEntity(): UserSettingsEntity = UserSettingsEntity(
        id = UserSettingsEntity.SINGLETON_ID,
        themeModeRaw = themeMode.rawValue,
        useDynamicColor = useDynamicColor,
        dailyReminderEnabled = dailyReminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        defaultSchedulerId = defaultSchedulerId.rawValue,
        openRouterModel = openRouterModel,
        lastSeenWhatsNewVersion = lastSeenWhatsNewVersion,
        onboardingCompleted = onboardingCompleted,
        studyTutorialCompleted = studyTutorialCompleted,
        streakFreezesAvailable = streakFreezesAvailable,
        hapticsEnabled = hapticsEnabled,
        ttsAutoPlay = ttsAutoPlay,
        allowPublishing = allowPublishing,
        aiProviderRaw = aiProvider.rawValue,
        anthropicModel = anthropicModel,
        transcriptionProviderRaw = transcriptionProvider.rawValue,
        deepgramModel = deepgramModel,
        deepgramLanguageHints = deepgramLanguageHints,
    )

    fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
        id = id,
        displayName = displayName,
        handle = handle,
        email = email,
        emojiAvatar = emojiAvatar,
        avatarColorHex = avatarColorHex,
        bio = bio,
        joinedAtMillis = joinedAtMillis,
        currentStreak = currentStreak,
        longestStreak = longestStreak,
        totalReviews = totalReviews,
        isSignedIn = isSignedIn,
        isRemote = isRemote,
    )

    fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
        id = id,
        displayName = displayName,
        handle = handle,
        email = email,
        emojiAvatar = emojiAvatar,
        avatarColorHex = avatarColorHex,
        bio = bio,
        joinedAtMillis = joinedAtMillis,
        currentStreak = currentStreak,
        longestStreak = longestStreak,
        totalReviews = totalReviews,
        isSignedIn = isSignedIn,
        isRemote = isRemote,
    )

    // MARK: Community & AIUsage

    fun PublishedDeckEntity.toDomain(): PublishedDeck = PublishedDeck(
        id = id,
        deckId = deckId,
        title = title,
        category = category,
        symbol = symbol,
        tintHex = tintHex,
        summary = summary,
        authorName = authorName,
        shareCode = shareCode,
        cardCount = cardCount,
        curated = curated,
        schedulerType = schedulerType,
        averageRating = averageRating,
        ratingCount = ratingCount,
        studiersCount = studiersCount,
        publishedAtMillis = publishedAtMillis,
        payload = decodeSharedDeckPayload(payloadJson),
    )

    fun PublishedDeck.toEntity(): PublishedDeckEntity = PublishedDeckEntity(
        id = id,
        deckId = deckId,
        title = title,
        category = category,
        symbol = symbol,
        tintHex = tintHex,
        summary = summary,
        authorName = authorName,
        shareCode = shareCode,
        cardCount = cardCount,
        curated = curated,
        schedulerType = schedulerType,
        averageRating = averageRating,
        ratingCount = ratingCount,
        studiersCount = studiersCount,
        publishedAtMillis = publishedAtMillis,
        payloadJson = encodeSharedDeckPayload(payload),
    )

    fun DeckCommentEntity.toDomain(): DeckComment = DeckComment(
        id = id,
        deckId = catalogDeckId,
        authorName = authorName,
        text = text,
        createdAtMillis = createdAtMillis,
        isMine = isMine,
    )

    fun AIUsageEntity.toDomain(): AIUsageSummary = AIUsageSummary(
        weekStartMillis = weekStartMillis,
        transcriptionSeconds = transcriptionSeconds,
        generationRequests = generationRequests,
        tokensUsed = tokensUsed,
    )
}
