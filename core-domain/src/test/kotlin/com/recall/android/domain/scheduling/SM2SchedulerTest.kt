package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SM2SchedulerTest {
    private val scheduler = SM2Scheduler()
    private val config = scheduler.defaultConfig
    private val now = 1_700_000_000_000L
    private val daySec = 86_400.0

    @Test
    fun newCardPreviewIntervalsMatchReference() {
        val state = scheduler.newReviewState(now)
        val previews = scheduler.previewIntervals(state, config, now)

        assertEquals(60.0, previews[Rating.AGAIN]!!, 0.001)       // 1m
        assertEquals(480.0, previews[Rating.HARD]!!, 0.001)       // 8m = (1m + 15m)/2
        assertEquals(900.0, previews[Rating.GOOD]!!, 0.001)       // 15m
        assertEquals(4 * daySec, previews[Rating.EASY]!!, 0.001)  // 4d
    }

    @Test
    fun learningStepsGraduateOnSecondGood() {
        val fresh = scheduler.newReviewState(now)
        val afterFirstGood = scheduler.apply(Rating.GOOD, fresh, config, now)
        assertEquals(CardLearningState.LEARNING, afterFirstGood.state)
        assertEquals(900.0, afterFirstGood.intervalSeconds, 0.001)
        assertEquals(1.0, afterFirstGood.schedulerState["step"]!!, 0.001)

        val t2 = now + 900_000L
        val graduated = scheduler.apply(Rating.GOOD, afterFirstGood, config, t2)
        assertEquals(CardLearningState.REVIEW, graduated.state)
        assertEquals(daySec, graduated.intervalSeconds, 0.001)
        assertEquals(1, graduated.repetitions)
        assertFalse(graduated.schedulerState.containsKey("step"))
    }

    @Test
    fun reviewRatingsAdjustIntervalAndEaseAndClampMinEase() {
        val reviewState = scheduler.apply(Rating.EASY, scheduler.newReviewState(now), config, now)
        assertEquals(CardLearningState.REVIEW, reviewState.state)
        assertEquals(4 * daySec, reviewState.intervalSeconds, 0.001)

        val t2 = now + (4 * daySec * 1000).toLong()
        val afterGood = scheduler.apply(Rating.GOOD, reviewState, config, t2)
        assertEquals(10 * daySec, afterGood.intervalSeconds, 0.001) // 4 * 2.5 = 10d
        assertEquals(CardLearningState.REVIEW, afterGood.state)

        val t3 = t2 + (10 * daySec * 1000).toLong()
        val afterSecondGood = scheduler.apply(Rating.GOOD, afterGood, config, t3)
        assertEquals(25 * daySec, afterSecondGood.intervalSeconds, 0.001) // 10 * 2.5 = 25d >= 21d
        assertEquals(CardLearningState.MASTERED, afterSecondGood.state)

        // Repeated Hard clamps ease at minEase (1.3)
        var hardState = reviewState
        repeat(20) {
            hardState = scheduler.apply(Rating.HARD, hardState, config, t2)
        }
        assertEquals(1.3, hardState.easeFactor, 0.0001)
    }

    @Test
    fun easyReviewIncreasesEaseAndAppliesEasyBonus() {
        val graduated = scheduler.apply(Rating.EASY, scheduler.newReviewState(now), config, now)
        val afterEasy = scheduler.apply(Rating.EASY, graduated, config, now)
        // ease = 2.5 + 0.15 = 2.65; days = 4 * 2.65 * 1.3 = 13.78
        assertEquals(2.65, afterEasy.easeFactor, 0.0001)
        assertEquals(4.0 * 2.65 * 1.3 * daySec, afterEasy.intervalSeconds, 1.0)
    }

    @Test
    fun lapseEntersRelearningAndPreservesLapsedIntervalFactor() {
        val mastered = scheduler.newReviewState(now).copy(
            state = CardLearningState.MASTERED,
            intervalSeconds = 40 * daySec,
            easeFactor = 2.5,
            repetitions = 5,
            lapses = 0,
        )

        val lapsed = scheduler.apply(Rating.AGAIN, mastered, config, now)
        assertEquals(CardLearningState.LEARNING, lapsed.state)
        assertEquals(1, lapsed.lapses)
        assertEquals(0, lapsed.repetitions)
        assertEquals(2.3, lapsed.easeFactor, 0.0001)
        assertEquals(600.0, lapsed.intervalSeconds, 0.001) // 10m relearning step

        val customConfig = config.withValue(SM2Scheduler.Key.LAPSE_NEW_INTERVAL_FACTOR, 0.5)
        val regraduated = scheduler.apply(Rating.GOOD, lapsed, customConfig, now + 600_000L)
        assertEquals(CardLearningState.REVIEW, regraduated.state)
        assertEquals(20 * daySec, regraduated.intervalSeconds, 0.001) // 40d * 0.5 = 20d
        assertTrue(regraduated.schedulerState.isEmpty())
    }

    @Test
    fun maxIntervalIsClamped() {
        val cappedConfig = config.withValue(SM2Scheduler.Key.MAX_INTERVAL, 30.0)
        val state = scheduler.newReviewState(now).copy(
            state = CardLearningState.MASTERED,
            intervalSeconds = 25 * daySec,
            easeFactor = 2.5,
            repetitions = 4,
        )
        val next = scheduler.apply(Rating.GOOD, state, cappedConfig, now)
        assertEquals(30 * daySec, next.intervalSeconds, 0.001)
    }
}
