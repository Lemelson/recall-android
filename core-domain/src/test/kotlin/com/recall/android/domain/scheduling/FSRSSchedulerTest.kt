package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FSRSSchedulerTest {
    private val fsrs5 = FSRSScheduler()
    private val fsrs6 = FSRS6Scheduler()
    private val now = 1_700_000_000_000L
    private val dayMs = 86_400_000L

    @Test
    fun retrievabilityAtStabilityEqualsDesiredNinetyPercent() {
        assertEquals(0.9, fsrs5.retrievability(elapsedDays = 10.0, stability = 10.0), 1e-6)
        assertEquals(0.9, fsrs6.retrievability(elapsedDays = 10.0, stability = 10.0), 1e-6)
        assertEquals(1.0, fsrs5.retrievability(elapsedDays = 0.0, stability = 10.0), 1e-6)
        assertEquals(1.0, fsrs6.retrievability(elapsedDays = 0.0, stability = 10.0), 1e-6)
    }

    @Test
    fun fsrs5FirstRatingInitializesStabilityAndDifficulty() {
        val fresh = fsrs5.newReviewState(now)
        val afterGood = fsrs5.apply(Rating.GOOD, fresh, fsrs5.defaultConfig, now)

        assertEquals(CardLearningState.LEARNING, afterGood.state)
        assertEquals(600.0, afterGood.intervalSeconds, 0.001) // step 1 = 10m
        assertEquals(FSRSScheduler.DEFAULT_FSRS5_WEIGHTS[2], afterGood.schedulerState[FSRSScheduler.StateKey.STABILITY]!!, 1e-6)
        assertTrue(afterGood.schedulerState[FSRSScheduler.StateKey.DIFFICULTY]!! in 1.0..10.0)
    }

    @Test
    fun fsrs5GraduatesAndGrowsStabilityOverTime() {
        var state = fsrs5.newReviewState(now)
        // Step 1 -> Step 2 -> Graduate
        state = fsrs5.apply(Rating.GOOD, state, fsrs5.defaultConfig, now)
        val t1 = now + 600_000L
        state = fsrs5.apply(Rating.GOOD, state, fsrs5.defaultConfig, t1)
        assertEquals(CardLearningState.REVIEW, state.state)
        val firstInterval = state.intervalSeconds
        assertTrue(firstInterval >= 86_400.0)

        // Review on due date with Good -> interval grows significantly
        val t2 = state.dueAtMillis
        val afterReview = fsrs5.apply(Rating.GOOD, state, fsrs5.defaultConfig, t2)
        assertTrue(afterReview.intervalSeconds > firstInterval)
        assertEquals(2, afterReview.repetitions)
    }

    @Test
    fun fsrs5LapseDropsStabilityAndEntersRelearning() {
        var state = fsrs5.apply(Rating.EASY, fsrs5.newReviewState(now), fsrs5.defaultConfig, now)
        val stabilityBefore = state.schedulerState[FSRSScheduler.StateKey.STABILITY]!!
        val lapsed = fsrs5.apply(Rating.AGAIN, state, fsrs5.defaultConfig, now + 10 * dayMs)

        assertEquals(CardLearningState.LEARNING, lapsed.state)
        assertEquals(1, lapsed.lapses)
        assertEquals(0, lapsed.repetitions)
        assertEquals(1.0, lapsed.schedulerState[FSRSScheduler.StateKey.RELEARNING]!!, 0.001)
        assertTrue(lapsed.schedulerState[FSRSScheduler.StateKey.STABILITY]!! <= stabilityBefore)
    }

    @Test
    fun higherDesiredRetentionProducesShorterIntervals() {
        val lowRetention = fsrs5.defaultConfig.withValue(FSRSScheduler.Key.DESIRED_RETENTION, 0.80)
        val highRetention = fsrs5.defaultConfig.withValue(FSRSScheduler.Key.DESIRED_RETENTION, 0.95)

        val lowDays = fsrs5.intervalDays(stability = 20.0, config = lowRetention)
        val highDays = fsrs5.intervalDays(stability = 20.0, config = highRetention)
        assertTrue("Expected $highDays < $lowDays", highDays < lowDays)
    }

    @Test
    fun fsrs6ShortTermStabilityIsNonDecreasingOnGoodAndEasy() {
        val largeS = 50.0
        val afterGood = fsrs6.shortTermStability(largeS, Rating.GOOD)
        val afterEasy = fsrs6.shortTermStability(largeS, Rating.EASY)
        val afterAgain = fsrs6.shortTermStability(largeS, Rating.AGAIN)

        assertTrue(afterGood >= largeS)
        assertTrue(afterEasy >= largeS)
        assertTrue(afterAgain < largeS)
        assertTrue(afterAgain >= FSRSScheduler.MIN_STABILITY)
    }

    @Test
    fun fsrs6Uses21ParameterDecayAndDiffersFromFsrs5() {
        val fresh = fsrs6.newReviewState(now)
        val graduated6 = fsrs6.apply(Rating.EASY, fresh, fsrs6.defaultConfig, now)
        val graduated5 = fsrs5.apply(Rating.EASY, fsrs5.newReviewState(now), fsrs5.defaultConfig, now)

        assertEquals(SchedulerIdentifier.FSRS6, fsrs6.identifier)
        assertTrue(graduated6.intervalSeconds != graduated5.intervalSeconds)
        assertEquals(CardLearningState.REVIEW, graduated6.state)
    }

    @Test(expected = IllegalArgumentException::class)
    fun fsrs6RejectsWrongWeightCount() {
        FSRS6Scheduler(DoubleArray(19) { 1.0 })
    }
}
