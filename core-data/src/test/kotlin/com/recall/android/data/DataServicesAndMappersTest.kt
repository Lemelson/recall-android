package com.recall.android.data

import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.EntityMappers.toEntity
import com.recall.android.data.services.AndroidSpeechService
import com.recall.android.data.services.WorkManagerReminderService
import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.ReviewStateSnapshot
import com.recall.android.domain.model.ThemeMode
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DataServicesAndMappersTest {
    @Test
    fun speechServiceSerbianFallsBackToCroatian() {
        val candidates = AndroidSpeechService.buildCandidateLocales("sr-RS").map { it.toLanguageTag() }
        assertEquals("sr-RS", candidates[0])
        assertTrue("Expected hr-HR fallback in $candidates", "hr-HR" in candidates)
    }

    @Test
    fun reminderServiceComputesNextDelayCorrectly() {
        val morning = LocalDateTime.of(2026, 5, 1, 9, 0)
        val sameDayDelay = WorkManagerReminderService.computeInitialDelayMillis(20, 0, now = morning)
        assertEquals(11L * 3600L * 1000L, sameDayDelay)

        val lateNight = LocalDateTime.of(2026, 5, 1, 22, 0)
        val nextDayDelay = WorkManagerReminderService.computeInitialDelayMillis(20, 0, now = lateNight)
        assertEquals(22L * 3600L * 1000L, nextDayDelay)
    }

    @Test
    fun entityMappersRoundTripDeckCardReviewStateAndSettings() {
        val deck = Deck(
            id = "deck-1",
            name = "Serbian Travel",
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L,
            newCardsPerDayLimit = 15,
            reviewsPerDayLimit = 100,
            colorHex = "#4A90E2",
            schedulerType = SchedulerIdentifier.FSRS6,
            schedulerConfig = SchedulerConfig(
                values = mapOf("desiredRetention" to 0.9),
                intervals = mapOf("learningSteps" to listOf(60.0, 600.0)),
            ),
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL,
        )
        assertEquals(deck, deck.toEntity().toDomain())

        val card = Card(
            id = "card-1",
            deckId = "deck-1",
            createdAtMillis = 1000L,
            updatedAtMillis = 1500L,
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL,
            fieldValues = mapOf(
                "cueRU" to CardContent.text("Спасибо"),
                "serbianLatin" to CardContent.text("Hvala"),
            ),
            tags = listOf("serbian", "travel"),
            isFrozen = true,
        )
        assertEquals(card, card.toEntity().toDomain())

        val state = ReviewState(
            id = "rs-1",
            cardId = "card-1",
            deckId = "deck-1",
            direction = ReviewDirection.REVERSE,
            isSuspended = false,
            snapshot = ReviewStateSnapshot(
                state = CardLearningState.REVIEW,
                dueAtMillis = 5000L,
                intervalSeconds = 86_400.0,
                easeFactor = 2.6,
                repetitions = 4,
                lapses = 1,
                lastReviewedAtMillis = 4000L,
                schedulerState = mapOf("stability" to 12.5, "difficulty" to 4.2),
            ),
        )
        assertEquals(state, state.toEntity().toDomain())

        val settings = UserSettings(
            themeMode = ThemeMode.DARK,
            useDynamicColor = false,
            dailyReminderEnabled = true,
            reminderHour = 19,
            reminderMinute = 30,
            defaultSchedulerId = SchedulerIdentifier.FSRS,
            openRouterModel = "deepseek/deepseek-v4-flash-0731",
            onboardingCompleted = true,
            streakFreezesAvailable = 2,
            hapticsEnabled = false,
            ttsAutoPlay = true,
            allowPublishing = true,
        )
        assertEquals(settings, settings.toEntity().toDomain())
    }
}
