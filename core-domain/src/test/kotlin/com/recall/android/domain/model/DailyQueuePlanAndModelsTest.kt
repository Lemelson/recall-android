package com.recall.android.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQueuePlanAndModelsTest {
    @Test
    fun dailyQueuePlanRespectsNewAndReviewLimitsAndCramMode() {
        val metered = DailyQueuePlan.compute(
            dueLearning = 3,
            dueReview = 50,
            notStudied = 100,
            newLimit = 20,
            introducedToday = 5,
            reviewLimit = 30,
            reviewsDoneToday = 10,
            metersNewCards = true,
        )
        assertEquals(3, metered.learning)
        assertEquals(20, metered.review)
        assertEquals(15, metered.newCards)
        assertEquals(38, metered.total)

        // Unlimited reviews when reviewLimit == 0, disabled new when newLimit == 0
        val unlimitedReviews = DailyQueuePlan.compute(
            dueLearning = 2,
            dueReview = 45,
            notStudied = 10,
            newLimit = 0,
            introducedToday = 0,
            reviewLimit = 0,
            reviewsDoneToday = 99,
            metersNewCards = true,
        )
        assertEquals(45, unlimitedReviews.review)
        assertEquals(0, unlimitedReviews.newCards)

        // Cram mode ignores newLimit == 0
        val cram = DailyQueuePlan.compute(
            dueLearning = 0,
            dueReview = 5,
            notStudied = 80,
            newLimit = 0,
            introducedToday = 20,
            reviewLimit = 0,
            reviewsDoneToday = 0,
            metersNewCards = false,
        )
        assertEquals(80, cram.newCards)
        assertEquals(85, cram.total)
        assertEquals(0, DailyQueuePlan.NONE.total)
    }

    @Test
    fun reviewLogCsvExporterFormatsAndEscapesRfc4180() {
        val log = ReviewLog(
            id = "log-1",
            cardId = "card-1",
            deckId = "deck-1",
            rating = Rating.GOOD,
            direction = ReviewDirection.FORWARD,
            stateBefore = CardLearningState.REVIEW,
            timestampMillis = 1_700_000_000_000L,
            intervalBeforeSeconds = 86_400.0,
            intervalAfterSeconds = 2.5 * 86_400.0,
            responseTimeMs = 1420,
        )
        val csv = ReviewLogCsvExporter.export(listOf(log), mapOf("deck-1" to "Serbian, \"Travel\""))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals(ReviewLogCsvExporter.HEADER, lines[0])
        assertTrue(lines[1].contains("\"Serbian, \"\"Travel\"\"\""))
        assertTrue(lines[1].contains(",1.00,2.50,1420"))
    }

    @Test
    fun shareCodeAndCredentialsValidatorWorkAsExpected() {
        val generated = ShareCode.generate()
        assertTrue(generated.isPlausible)
        assertEquals(ShareCode.LENGTH, generated.rawValue.length)

        val cleaned = ShareCode.fromUserInput("ab23-cd45 ")
        assertEquals("AB23CD45", cleaned.rawValue)
        assertTrue(cleaned.isPlausible)

        assertTrue(CredentialsValidator.isValidEmail("user@example.com"))
        assertFalse(CredentialsValidator.isValidEmail("bad@"))
        assertFalse(CredentialsValidator.isValidEmail("bad@domain"))
        assertFalse(CredentialsValidator.isValidEmail("user name@example.com"))
        assertTrue(CredentialsValidator.isValidPassword("12345678"))
        assertFalse(CredentialsValidator.isValidPassword("1234567"))
    }
}
