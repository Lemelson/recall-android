package com.recall.android.feature.study

import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.CardWithReviewStates
import com.recall.android.domain.model.DailyReviewCount
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckBreakdownStat
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.DeckRating
import com.recall.android.domain.model.DeckStatistics
import com.recall.android.domain.model.ForecastDay
import com.recall.android.domain.model.LeaderboardEntry
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.ReviewStateSnapshot
import com.recall.android.domain.model.StudySession
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.SpeechService
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.repository.StudySchedulingService
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudySessionControllerTest {

    @Test
    fun loadsSingleDeckQueueAndPreviewIntervalsAndTutorial() = runTest {
        val env = TestStudyEnv(studyTutorialCompleted = false)
        val deck = env.addDeck("deck-1", "Spanish Basics")
        env.addCardWithState(
            cardId = "c1",
            deckId = deck.id,
            front = "Hola",
            back = "Hello",
            state = CardLearningState.NOT_STUDIED,
        )
        env.addCardWithState(
            cardId = "c2",
            deckId = deck.id,
            front = "Gracias",
            back = "Thank you",
            state = CardLearningState.LEARNING,
        )
        env.addCardWithState(
            cardId = "c3",
            deckId = deck.id,
            front = "Adios",
            back = "Goodbye",
            state = CardLearningState.REVIEW,
        )

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        val state = controller.uiState.value
        assertFalse(state.isLoading)
        assertEquals("Spanish Basics", state.sessionTitle)
        assertEquals(3, state.totalCount)
        assertEquals(1, state.currentPosition)
        assertEquals(QueueBreakdown(newCount = 1, learningCount = 1, reviewCount = 1), state.remainingBreakdown)
        assertEquals("1m", state.previewIntervals[Rating.AGAIN])
        assertEquals("10m", state.previewIntervals[Rating.HARD])
        assertEquals("1d", state.previewIntervals[Rating.GOOD])
        assertEquals("4d", state.previewIntervals[Rating.EASY])
        assertTrue(state.showTutorial)
        assertEquals(1, env.scheduling.startedSessionDeckIds.size)

        controller.dismissTutorial()
        advanceUntilIdle()
        assertFalse(controller.uiState.value.showTutorial)
        assertTrue(env.settings.current.studyTutorialCompleted)
    }

    @Test
    fun loadsAllDueQueuePrioritizingLearningOverReviewAndNew() = runTest {
        val env = TestStudyEnv()
        val deckA = env.addDeck("deck-a", "Deck A")
        val deckB = env.addDeck("deck-b", "Deck B")

        env.addCardWithState("c-new", deckA.id, "New Q", "New A", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c-rev", deckA.id, "Rev Q", "Rev A", CardLearningState.REVIEW)
        env.addCardWithState("c-learn", deckB.id, "Learn Q", "Learn A", CardLearningState.LEARNING)

        val controller = env.createController(StudySessionTarget.AllDue, this)
        controller.start()
        advanceUntilIdle()

        val state = controller.uiState.value
        assertEquals("All Due", state.sessionTitle)
        assertEquals(listOf("c-learn", "c-rev", "c-new"), state.queue.map { it.card.id })
    }

    @Test
    fun learnAheadRequeuesShortLearningStepAndGraduatesLongReview() = runTest {
        val env = TestStudyEnv()
        val deck = env.addDeck("deck-1", "Serbian")
        env.addCardWithState("c1", deck.id, "Hvala", "Thank you", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c2", deck.id, "Molim", "Please", CardLearningState.NOT_STUDIED)

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        // Rate c1 as AGAIN -> fake scheduler puts it in LEARNING with 60s (<= 20 min) -> must re-queue!
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.AGAIN))

        var state = controller.uiState.value
        assertEquals(3, state.totalCount) // original 2 + 1 re-queued c1
        assertEquals("c2", state.currentItem?.card?.id)
        assertEquals("c1", state.queue.last().card.id)
        assertEquals(1, state.reviewedCount)
        assertEquals(0, state.learnedCount)

        // Rate c2 as GOOD -> graduates to REVIEW (1 day > 20 min) -> NOT re-queued, learnedCount = 1
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.GOOD))

        state = controller.uiState.value
        assertEquals(3, state.totalCount)
        assertEquals("c1", state.currentItem?.card?.id) // now reviewing the re-queued c1!
        assertEquals(2, state.reviewedCount)
        assertEquals(1, state.learnedCount)

        // Now pass re-queued c1 as EASY -> graduates and finishes session!
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.EASY))

        state = controller.uiState.value
        assertTrue(state.isFinished)
        assertEquals(3, state.reviewedCount)
        assertEquals(2, state.learnedCount)
    }

    @Test
    fun undoRestoresPreviousSnapshotRemovesRequeuedTailAndReopensFinishedSession() = runTest {
        val env = TestStudyEnv()
        val deck = env.addDeck("deck-1", "Vocab")
        val rs1 = env.addCardWithState("c1", deck.id, "One", "1", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c2", deck.id, "Two", "2", CardLearningState.NOT_STUDIED)

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        // Grade c1 AGAIN (re-queues at tail)
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.AGAIN))
        assertEquals(3, controller.uiState.value.totalCount)
        assertEquals("c2", controller.uiState.value.currentItem?.card?.id)

        // Undo -> calls schedulingService.undoGrade with original snapshot, removes re-queued copy, restores c1 at head
        assertTrue(controller.undoSuspending())

        var state = controller.uiState.value
        assertEquals(2, state.totalCount)
        assertEquals(0, state.currentIndex)
        assertEquals("c1", state.currentItem?.card?.id)
        assertEquals(rs1.snapshot, state.currentItem?.reviewState?.snapshot)
        assertTrue(state.isRevealed)
        assertEquals(0, state.reviewedCount)
        assertEquals(0, state.ratingCounts[Rating.AGAIN])
        assertEquals(1, env.scheduling.undoneLogIds.size)

        // Finish both cards cleanly, then undo from summary screen
        assertTrue(controller.gradeSuspending(Rating.GOOD))
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.EASY))
        assertTrue(controller.uiState.value.isFinished)

        assertTrue(controller.undoSuspending())
        state = controller.uiState.value
        assertFalse(state.isFinished)
        assertEquals("c2", state.currentItem?.card?.id)
        assertEquals(1, state.reviewedCount)
        assertEquals(1, state.learnedCount)
    }

    @Test
    fun typedAnswerModeEvaluatesExactMatchDiacriticsAndSerbianMultiScript() = runTest {
        val env = TestStudyEnv()
        val deck = env.addDeck(
            id = "deck-sr",
            name = "Serbian Travel",
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL,
        )
        env.addSerbianTravelCard(
            cardId = "sr1",
            deckId = deck.id,
            cueRu = "Спасибо",
            cueEn = "Thank you",
            cyrillic = "Хвала пуно",
            latin = "Hvala puno",
            pronunciation = "ХВА-ла ПУ-но",
            usage = "Вежливая благодарность",
        )
        env.addSerbianTravelCard(
            cardId = "sr2",
            deckId = deck.id,
            cueRu = "Добрый вечер",
            cueEn = "Good evening",
            cyrillic = "Добро вече",
            latin = "Dobro veče",
            pronunciation = "ДО-бро ВЕ-че",
            usage = "Приветствие после 18:00",
        )

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        // Enable typed mode and type Latinica with different case & trailing exclamation mark
        controller.toggleTypedMode()
        assertTrue(controller.uiState.value.isTypedModeEnabled)

        controller.updateTypedGuess("  hvala puno!  ")
        controller.submitTypedAnswer()

        val eval1 = controller.uiState.value.typedEvaluation
        assertNotNull(eval1)
        assertTrue(eval1!!.isCorrect)

        // Advance to card 2 and test diacritic sensitivity (vece != veče)
        assertTrue(controller.gradeSuspending(Rating.GOOD))
        controller.updateTypedGuess("Dobro vece")
        controller.submitTypedAnswer()

        val eval2 = controller.uiState.value.typedEvaluation
        assertNotNull(eval2)
        assertFalse(eval2!!.isCorrect)
        assertEquals(
            listOf(
                AnswerDiffToken("dobro", AnswerDiffToken.Kind.MATCH),
                AnswerDiffToken("vece", AnswerDiffToken.Kind.MISMATCH),
            ),
            eval2.diffTokens,
        )
    }

    @Test
    fun speakPronunciationCheckEvaluatesSpokenTranscriptAndErrors() = runTest {
        val env = TestStudyEnv()
        val deck = env.addDeck(
            id = "deck-sr",
            name = "Serbian Travel",
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL,
        )
        env.addSerbianTravelCard(
            cardId = "sr1",
            deckId = deck.id,
            cueRu = "Сколько стоит?",
            cueEn = "How much?",
            cyrillic = "Колико кошта?",
            latin = "Koliko košta?",
            pronunciation = "КО-ли-ко КОШ-та",
            usage = "В магазине или на рынке",
        )

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()
        controller.reveal()

        // Listening + partial result
        controller.onSpeechListeningStarted()
        assertTrue(controller.uiState.value.pronunciationState is PronunciationCheckState.Listening)
        controller.onSpeechPartialResult("Koliko")
        assertEquals(
            PronunciationCheckState.Listening("Koliko"),
            controller.uiState.value.pronunciationState,
        )

        // Matching spoken transcript
        controller.onSpeechResult("Koliko košta")
        val matchResult = controller.uiState.value.pronunciationState as PronunciationCheckState.Evaluated
        assertTrue(matchResult.isMatch)
        assertEquals(100, matchResult.similarityPercent)

        // Mismatched spoken transcript
        controller.onSpeechResult("Koliko dana")
        val mismatchResult = controller.uiState.value.pronunciationState as PronunciationCheckState.Evaluated
        assertFalse(mismatchResult.isMatch)
        assertTrue(mismatchResult.diffTokens.any { it.kind == AnswerDiffToken.Kind.MISMATCH })

        // Error state + clear
        controller.onSpeechError("Microphone permission denied.")
        assertTrue(controller.uiState.value.pronunciationState is PronunciationCheckState.Error)
        controller.clearPronunciationState()
        assertEquals(PronunciationCheckState.Idle, controller.uiState.value.pronunciationState)
    }

    @Test
    fun sessionSummaryTracksRatingBreakdownAccuracyDurationStreakAndSocialSync() = runTest {
        val env = TestStudyEnv()
        env.stats.streak = StreakSummary(current = 5, longest = 12)
        val deck = env.addDeck("deck-1", "Bio")
        env.addCardWithState("c1", deck.id, "Q1", "A1", CardLearningState.REVIEW)
        env.addCardWithState("c2", deck.id, "Q2", "A2", CardLearningState.REVIEW)
        env.addCardWithState("c3", deck.id, "Q3", "A3", CardLearningState.REVIEW)
        env.addCardWithState("c4", deck.id, "Q4", "A4", CardLearningState.REVIEW)

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        env.advanceTimeMillis(15_000L)
        controller.reveal()
        controller.gradeSuspending(Rating.HARD) // success

        env.advanceTimeMillis(20_000L)
        controller.reveal()
        controller.gradeSuspending(Rating.GOOD) // success

        env.advanceTimeMillis(10_000L)
        controller.reveal()
        controller.gradeSuspending(Rating.EASY) // success

        env.advanceTimeMillis(20_000L)
        controller.reveal()
        controller.gradeSuspending(Rating.AGAIN) // fail + re-queued!

        // Pass the re-queued c4
        env.advanceTimeMillis(15_000L)
        controller.reveal()
        controller.gradeSuspending(Rating.GOOD) // success -> finishes!

        val state = controller.uiState.value
        assertTrue(state.isFinished)
        assertEquals(5, state.reviewedCount)
        assertEquals(1, state.ratingCounts[Rating.AGAIN])
        assertEquals(1, state.ratingCounts[Rating.HARD])
        assertEquals(2, state.ratingCounts[Rating.GOOD])
        assertEquals(1, state.ratingCounts[Rating.EASY])
        assertEquals(80, state.accuracyPercent) // 4/5 = 80%
        assertEquals(80_000L, state.elapsedMillis)
        assertEquals(5, state.streakSummary.current)
        assertEquals(5, env.social.recordedReviewCountTotal)
        assertEquals(1, env.scheduling.endedSessionIds.size)
    }

    @Test
    fun cardActionsFreezeResetDeleteAndCramRestartWorkImmediately() = runTest {
        val env = TestStudyEnv()
        val deck1 = env.addDeck("d1", "Deck 1")
        val deck2 = env.addDeck("d2", "Deck 2")
        env.addCardWithState("c1", deck1.id, "Q1", "A1", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c2", deck1.id, "Q2", "A2", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c3", deck1.id, "Q3", "A3", CardLearningState.NOT_STUDIED)
        env.addCardWithState("c4", deck1.id, "Q4", "A4", CardLearningState.NOT_STUDIED)

        val controller = env.createController(StudySessionTarget.SingleDeck(deck1.id), this)
        controller.start()
        advanceUntilIdle()

        // Freeze c1 -> immediately dropped from queue
        controller.toggleFreezeCurrentCardSuspending()
        assertEquals("c2", controller.uiState.value.currentItem?.card?.id)
        assertTrue(env.cards.frozenCardIds.contains("c1"))

        // Move c2 to deck2 -> removed from single-deck queue
        controller.moveCurrentCardSuspending(deck2.id)
        assertEquals("c3", controller.uiState.value.currentItem?.card?.id)

        // Delete c3 -> removed from queue
        controller.deleteCurrentCardSuspending()
        assertEquals("c4", controller.uiState.value.currentItem?.card?.id)
        assertNull(env.cards.getCard("c3"))

        // Reset progress on c4 -> skips c4 and finishes session
        controller.resetCurrentCardProgressSuspending()
        assertTrue(controller.uiState.value.isFinished)

        // Cram Again -> loads remaining non-suspended card(s) in deck1 (c4; c1 is frozen, c2 moved, c3 deleted)
        controller.restartCramSession()
        advanceUntilIdle()
        val cramState = controller.uiState.value
        assertFalse(cramState.isFinished)
        assertTrue(cramState.isCramMode)
        assertEquals(listOf("c4"), cramState.queue.map { it.card.id })
    }

    @Test
    fun hardOnNewCardTriggersLearnAheadRequeueWithinTwentyMinutes() = runTest {
        val env = TestStudyEnv()
        val deck = env.addDeck("d-hard", "Hard Learning")
        env.addCardWithState("c1", deck.id, "Front", "Back", CardLearningState.NOT_STUDIED)

        val controller = env.createController(StudySessionTarget.SingleDeck(deck.id), this)
        controller.start()
        advanceUntilIdle()

        // HARD on a NOT_STUDIED card schedules a 10m learning step (<= 20m) -> re-queued!
        controller.reveal()
        assertTrue(controller.gradeSuspending(Rating.HARD))
        assertFalse(controller.uiState.value.isFinished)
        assertEquals(2, controller.uiState.value.totalCount)
        assertEquals("c1", controller.uiState.value.currentItem?.card?.id)
    }

    // region Fakes of :core-domain interfaces

    private class TestStudyEnv(
        studyTutorialCompleted: Boolean = true,
    ) {
        var nowMillis: Long = 1_700_000_000_000L
        val decks = FakeDeckRepository()
        val cards = FakeCardRepository()
        val scheduling = FakeStudySchedulingService(cards)
        val settings = FakeSettingsRepository(UserSettings(studyTutorialCompleted = studyTutorialCompleted))
        val stats = FakeStatsRepository()
        val social = FakeSocialRepository()
        val speech = FakeSpeechService()
        val haptics = FakeHapticsService()

        fun advanceTimeMillis(delta: Long) {
            nowMillis += delta
        }

        fun addDeck(
            id: String,
            name: String,
            noteTypeId: NoteTypeIdentifier = NoteTypeIdentifier.BASIC,
        ): Deck {
            val deck = Deck(
                id = id,
                name = name,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                noteTypeId = noteTypeId,
            )
            decks.put(deck)
            return deck
        }

        fun addCardWithState(
            cardId: String,
            deckId: String,
            front: String,
            back: String,
            state: CardLearningState,
        ): ReviewState {
            val card = Card(
                id = cardId,
                deckId = deckId,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                noteTypeId = NoteTypeIdentifier.BASIC,
                fieldValues = mapOf(
                    "front" to CardContent.text(front),
                    "back" to CardContent.text(back),
                ),
            )
            val rs = ReviewState(
                id = "rs-$cardId",
                cardId = cardId,
                deckId = deckId,
                direction = ReviewDirection.FORWARD,
                isSuspended = false,
                snapshot = ReviewStateSnapshot(
                    state = state,
                    dueAtMillis = nowMillis - 1000L,
                    intervalSeconds = if (state == CardLearningState.REVIEW) 86_400.0 else 0.0,
                ),
            )
            cards.put(card, listOf(rs))
            return rs
        }

        fun addSerbianTravelCard(
            cardId: String,
            deckId: String,
            cueRu: String,
            cueEn: String,
            cyrillic: String,
            latin: String,
            pronunciation: String,
            usage: String,
        ): ReviewState {
            val card = Card(
                id = cardId,
                deckId = deckId,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL,
                fieldValues = mapOf(
                    "cueRU" to CardContent.text(cueRu),
                    "cueEN" to CardContent.text(cueEn),
                    "serbianCyrillic" to CardContent.text(cyrillic),
                    "serbianLatin" to CardContent.text(latin),
                    "pronunciation" to CardContent.text(pronunciation),
                    "usage" to CardContent.text(usage),
                ),
            )
            val rs = ReviewState(
                id = "rs-$cardId",
                cardId = cardId,
                deckId = deckId,
                direction = ReviewDirection.FORWARD,
                isSuspended = false,
                snapshot = ReviewStateSnapshot(
                    state = CardLearningState.NOT_STUDIED,
                    dueAtMillis = nowMillis,
                ),
            )
            cards.put(card, listOf(rs))
            return rs
        }

        fun createController(
            target: StudySessionTarget,
            scope: kotlinx.coroutines.CoroutineScope,
        ): StudySessionController = StudySessionController(
            target = target,
            schedulingService = scheduling,
            deckRepository = decks,
            cardRepository = cards,
            settingsRepository = settings,
            statsRepository = stats,
            socialRepository = social,
            speechService = speech,
            hapticsService = haptics,
            scope = scope,
            clockMillis = { nowMillis },
        )
    }

    private class FakeDeckRepository : DeckRepository {
        private val store = MutableStateFlow<LinkedHashMap<String, Deck>>(LinkedHashMap())

        fun put(deck: Deck) {
            store.value = LinkedHashMap(store.value).apply { put(deck.id, deck) }
        }

        override fun observeDecks(includeArchived: Boolean): Flow<List<Deck>> =
            store.map { map -> map.values.filter { includeArchived || !it.isArchived } }

        override fun observeDeck(deckId: String): Flow<Deck?> = store.map { it[deckId] }

        override suspend fun getDeck(deckId: String): Deck? = store.value[deckId]

        override suspend fun createDeck(
            name: String,
            schedulerType: SchedulerIdentifier,
            noteTypeId: NoteTypeIdentifier,
            newCardsPerDayLimit: Int,
            reviewsPerDayLimit: Int,
            colorHex: String?,
        ): Deck = error("Not needed in study tests")

        override suspend fun renameDeck(deckId: String, newName: String) = Unit
        override suspend fun updateDeckOptions(
            deckId: String,
            schedulerType: SchedulerIdentifier,
            schedulerConfig: SchedulerConfig,
            newCardsPerDayLimit: Int,
            reviewsPerDayLimit: Int,
            colorHex: String?,
        ) = Unit

        override suspend fun applyPreset(deckId: String, preset: LearningAlgorithmPreset) = Unit
        override suspend fun setArchived(deckId: String, archived: Boolean) = Unit
        override suspend fun duplicateDeck(deckId: String): Deck = error("Not needed")
        override suspend fun deleteDeck(deckId: String) = Unit
    }

    private class FakeCardRepository : CardRepository {
        private val cardsById = LinkedHashMap<String, CardWithReviewStates>()
        val frozenCardIds = mutableSetOf<String>()

        fun put(card: Card, states: List<ReviewState>) {
            cardsById[card.id] = CardWithReviewStates(card, states)
        }

        fun updateReviewState(updated: ReviewState) {
            val existing = cardsById[updated.cardId] ?: return
            val nextStates = existing.reviewStates.map { if (it.id == updated.id) updated else it }
            cardsById[updated.cardId] = existing.copy(reviewStates = nextStates)
        }

        fun findReviewState(reviewStateId: String): ReviewState? =
            cardsById.values.flatMap { it.reviewStates }.firstOrNull { it.id == reviewStateId }

        override fun observeCards(deckId: String): Flow<List<CardWithReviewStates>> =
            flowOf(cardsById.values.filter { it.card.deckId == deckId })

        override fun observeCard(cardId: String): Flow<CardWithReviewStates?> = flowOf(cardsById[cardId])

        override suspend fun getCard(cardId: String): CardWithReviewStates? = cardsById[cardId]

        override suspend fun addCard(
            deckId: String,
            fieldValues: CardFieldValues,
            reverse: Boolean,
            tags: List<String>,
        ): Card = error("Not needed")

        override suspend fun addCards(
            deckId: String,
            rows: List<CardFieldValues>,
            reverse: Boolean,
            tagsByRow: List<List<String>>,
        ): Int = 0

        override suspend fun updateCard(cardId: String, fieldValues: CardFieldValues, tags: List<String>?) = Unit

        override suspend fun moveCard(cardId: String, targetDeckId: String) {
            val existing = cardsById[cardId] ?: return
            cardsById[cardId] = existing.copy(
                card = existing.card.copy(deckId = targetDeckId),
                reviewStates = existing.reviewStates.map { it.copy(deckId = targetDeckId) },
            )
        }

        override suspend fun setFrozen(cardId: String, frozen: Boolean) {
            val existing = cardsById[cardId] ?: return
            if (frozen) frozenCardIds += cardId else frozenCardIds -= cardId
            cardsById[cardId] = existing.copy(
                card = existing.card.copy(isFrozen = frozen),
                reviewStates = existing.reviewStates.map { it.copy(isSuspended = frozen) },
            )
        }

        override suspend fun resetProgress(cardId: String) {
            val existing = cardsById[cardId] ?: return
            cardsById[cardId] = existing.copy(
                reviewStates = existing.reviewStates.map {
                    it.copy(snapshot = ReviewStateSnapshot(state = CardLearningState.NOT_STUDIED, dueAtMillis = 0L))
                },
            )
        }

        override suspend fun deleteCard(cardId: String) {
            cardsById.remove(cardId)
        }
    }

    private class FakeStudySchedulingService(
        private val cards: FakeCardRepository,
    ) : StudySchedulingService {
        private var nextSessionSeq = 1
        private var nextLogSeq = 1
        val startedSessionDeckIds = mutableListOf<String>()
        val endedSessionIds = mutableListOf<String>()
        val undoneLogIds = mutableListOf<String>()

        override suspend fun deckStatistics(deckId: String, nowMillis: Long): DeckStatistics = DeckStatistics.EMPTY
        override fun observeDeckStatistics(deckId: String): Flow<DeckStatistics> = flowOf(DeckStatistics.EMPTY)

        override suspend fun todayQueue(deckId: String, nowMillis: Long): List<ReviewState> {
            return cards.observeCards(deckId).let {
                val collected = mutableListOf<ReviewState>()
                it.collect { list ->
                    collected += list.flatMap { cw -> cw.reviewStates }.filter { rs -> !rs.isSuspended }
                }
                collected
            }
        }

        override suspend fun previewIntervals(
            reviewState: ReviewState,
            deckId: String,
            nowMillis: Long,
        ): Map<Rating, Double> = mapOf(
            Rating.AGAIN to 60.0,
            Rating.HARD to 600.0,
            Rating.GOOD to 86_400.0,
            Rating.EASY to 4.0 * 86_400.0,
        )

        override suspend fun startSession(deckId: String, nowMillis: Long): StudySession {
            startedSessionDeckIds += deckId
            return StudySession(
                id = "sess-${nextSessionSeq++}",
                deckId = deckId,
                startedAtMillis = nowMillis,
            )
        }

        override suspend fun endSession(sessionId: String, nowMillis: Long) {
            endedSessionIds += sessionId
        }

        override suspend fun grade(
            reviewStateId: String,
            rating: Rating,
            sessionId: String?,
            responseTimeMs: Int,
            nowMillis: Long,
        ): ReviewLog {
            val current = requireNotNull(cards.findReviewState(reviewStateId)) {
                "Unknown reviewStateId=$reviewStateId"
            }
            val isReviewCard = current.snapshot.state == CardLearningState.REVIEW ||
                current.snapshot.state == CardLearningState.MASTERED
            val (nextState, nextInterval) = when (rating) {
                Rating.AGAIN -> CardLearningState.LEARNING to 60.0
                Rating.HARD -> if (isReviewCard) {
                    CardLearningState.REVIEW to (1.2 * 86_400.0)
                } else {
                    CardLearningState.LEARNING to 600.0
                }
                Rating.GOOD -> CardLearningState.REVIEW to 86_400.0
                Rating.EASY -> CardLearningState.REVIEW to 4.0 * 86_400.0
            }
            val updated = current.copy(
                snapshot = current.snapshot.copy(
                    state = nextState,
                    intervalSeconds = nextInterval,
                    dueAtMillis = nowMillis + (nextInterval * 1000.0).toLong(),
                    lastReviewedAtMillis = nowMillis,
                    repetitions = if (rating == Rating.AGAIN) 0 else current.snapshot.repetitions + 1,
                    lapses = if (rating == Rating.AGAIN) current.snapshot.lapses + 1 else current.snapshot.lapses,
                ),
            )
            cards.updateReviewState(updated)
            return ReviewLog(
                id = "log-${nextLogSeq++}",
                cardId = current.cardId,
                deckId = current.deckId,
                reviewStateId = current.id,
                sessionId = sessionId,
                rating = rating,
                direction = current.direction,
                stateBefore = current.snapshot.state,
                timestampMillis = nowMillis,
                intervalBeforeSeconds = current.snapshot.intervalSeconds,
                intervalAfterSeconds = nextInterval,
                responseTimeMs = responseTimeMs,
            )
        }

        override suspend fun undoGrade(reviewLogId: String, previousState: ReviewState) {
            undoneLogIds += reviewLogId
            cards.updateReviewState(previousState)
        }
    }

    private class FakeSettingsRepository(initial: UserSettings) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        val current: UserSettings get() = flow.value

        override fun observeSettings(): Flow<UserSettings> = flow
        override suspend fun getSettings(): UserSettings = flow.value
        override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
            flow.value = transform(flow.value)
        }

        override suspend fun eraseAllStudyData() = Unit
    }

    private class FakeStatsRepository : StatsRepository {
        var streak = StreakSummary(current = 1, longest = 1)
        override fun observeDailyReviewCounts(daysBack: Int): Flow<List<DailyReviewCount>> = flowOf(emptyList())
        override fun observeForecast(daysAhead: Int): Flow<List<ForecastDay>> = flowOf(emptyList())
        override fun observeDeckBreakdown(): Flow<List<DeckBreakdownStat>> = flowOf(emptyList())
        override fun observeStreak(availableFreezes: Int): Flow<StreakSummary> = flowOf(streak)
        override suspend fun getRecentRatingDistribution(daysBack: Int): Map<Rating, Int> = emptyMap()
        override suspend fun getAllReviewLogs(): List<ReviewLog> = emptyList()
        override suspend fun exportReviewLogsCsv(): String = ""
    }

    private class FakeSocialRepository : SocialRepository {
        override val isRemote: Boolean = true
        var recordedReviewCountTotal: Int = 0
        override suspend fun catalog(): List<PublishedDeck> = emptyList()
        override suspend fun searchCatalog(query: String): List<PublishedDeck> = emptyList()
        override suspend fun publishDeck(deckId: String, category: String, summary: String?): PublishedDeck = error("unused")
        override suspend fun unpublishDeck(deckId: String) = Unit
        override suspend fun rateDeck(catalogDeckId: String, stars: Int) = Unit
        override suspend fun ratingSummary(catalogDeckId: String): DeckRating = DeckRating(catalogDeckId)
        override suspend fun comments(catalogDeckId: String): List<DeckComment> = emptyList()
        override suspend fun addComment(catalogDeckId: String, text: String): DeckComment = error("unused")
        override suspend fun deleteComment(commentId: String) = Unit
        override suspend fun recordStudyActivity(dayEpochMillis: Long, reviewCount: Int) {
            recordedReviewCountTotal += reviewCount
        }

        override suspend fun leaderboard(): List<LeaderboardEntry> = emptyList()
    }

    private class FakeSpeechService : SpeechService {
        val spoken = mutableListOf<Pair<String, String>>()
        override fun isLanguageAvailable(languageCode: String): Boolean = true
        override fun speak(text: String, languageCode: String) {
            spoken += text to languageCode
        }

        override fun stop() = Unit
    }

    private class FakeHapticsService : HapticsService {
        override var isEnabled: Boolean = true
        override fun impact(style: HapticsService.Impact) = Unit
        override fun selection() = Unit
        override fun notify(type: HapticsService.Notify) = Unit
    }

    // endregion
}
