package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsAndFastReviewTest {
    private val now = 1_700_000_000_000L

    @Test
    fun fastReviewNeverMetersNewCardsAndIsAlwaysDue() {
        val fast = FastReviewScheduler()
        assertFalse(fast.metersNewCards)

        val fresh = fast.newReviewState(now)
        assertEquals(CardLearningState.NOT_STUDIED, fresh.state)
        assertTrue(fast.isDue(fresh, now - 10_000L))

        val afterAgain = fast.apply(Rating.AGAIN, fresh, fast.defaultConfig, now)
        assertEquals(CardLearningState.REVIEW, afterAgain.state)
        assertEquals(1, afterAgain.repetitions)
        assertEquals(0.0, afterAgain.intervalSeconds, 0.001)
        assertTrue(fast.isDue(afterAgain, now))

        val previews = fast.previewIntervals(fresh, fast.defaultConfig, now)
        assertTrue(previews.values.all { it == 0.0 })
    }

    @Test
    fun languageMedicalMathPresetsMatchExpectedConfigs() {
        val lang = LanguageLearningScheduler()
        assertEquals(listOf(60.0, 600.0, 3_600.0), lang.defaultConfig.list(SM2Scheduler.Key.LEARNING_STEPS, emptyList()))
        assertEquals(3.0, lang.defaultConfig.double(SM2Scheduler.Key.EASY_INTERVAL, 0.0), 0.001)

        val med = MedicalLearningScheduler()
        assertEquals(listOf(600.0), med.defaultConfig.list(SM2Scheduler.Key.LEARNING_STEPS, emptyList()))
        assertEquals(90.0, med.defaultConfig.double(SM2Scheduler.Key.MAX_INTERVAL, 0.0), 0.001)

        val math = MathLearningScheduler()
        assertEquals(listOf(600.0, 86_400.0), math.defaultConfig.list(SM2Scheduler.Key.LEARNING_STEPS, emptyList()))
        assertEquals(2.2, math.newReviewState(now).easeFactor, 0.001)
        assertEquals(3.0, math.defaultConfig.double(SM2Scheduler.Key.GRADUATING_INTERVAL, 0.0), 0.001)
    }

    @Test
    fun registryAndCatalogExposeAllBuiltins() {
        val registry = SchedulerRegistry.shared
        for (preset in LearningAlgorithmCatalog.all) {
            assertNotNull("Scheduler missing for ${preset.id}", registry.scheduler(preset.id))
            assertTrue(preset.isAvailable(registry))
            assertFalse(preset.isLocked(registry))
        }
        assertEquals("Removes the daily new-card limit", LearningAlgorithmPreset.recommendedLimitText(9_999))
        assertEquals("Recommended: 10 new cards per day", LearningAlgorithmPreset.recommendedLimitText(10))
    }
}
