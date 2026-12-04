package com.recall.android.domain.scheduling

import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewStateSnapshot

/**
 * Domain presets built on top of [SM2Scheduler] with tuned default configs.
 * Exact 1:1 port of iOS `PresetSchedulers.swift`.
 */

/** "Language learning" — frequent early steps for new words, then growing intervals. */
class LanguageLearningScheduler : Scheduler {
    private val core = SM2Scheduler()

    override val identifier: SchedulerIdentifier = SchedulerIdentifier.LANGUAGE
    override val displayName: String = "Language learning"
    override val explanation: String =
        "A spaced repetition variation for learning new words: fresh cards are shown frequently " +
            "(1m, 10m, 1h), then intervals grow for long-term retention."

    override val defaultConfig: SchedulerConfig = core.defaultConfig
        .withInterval(SM2Scheduler.Key.LEARNING_STEPS, listOf(60.0, 600.0, 3_600.0)) // 1m, 10m, 1h
        .withInterval(SM2Scheduler.Key.RELEARNING_STEPS, listOf(600.0))
        .withValue(SM2Scheduler.Key.GRADUATING_INTERVAL, 1.0)
        .withValue(SM2Scheduler.Key.EASY_INTERVAL, 3.0)

    override val configSchema: SchedulerConfigSchema = core.configSchema

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        core.newReviewState(nowMillis)

    override fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = core.apply(rating, state, config, nowMillis)

    override fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): Map<Rating, Double> = core.previewIntervals(state, config, nowMillis)
}

/** "Medical learning" — single short step and 90-day horizon for high-volume exam prep. */
class MedicalLearningScheduler : Scheduler {
    private val core = SM2Scheduler()

    override val identifier: SchedulerIdentifier = SchedulerIdentifier.MEDICAL
    override val displayName: String = "Medical learning"
    override val explanation: String =
        "Based on techniques used by top medical students: removes daily limits and avoids " +
            "over-repeating cards to cover large volumes before exams."

    override val defaultConfig: SchedulerConfig = core.defaultConfig
        .withInterval(SM2Scheduler.Key.LEARNING_STEPS, listOf(600.0)) // single 10m step
        .withInterval(SM2Scheduler.Key.RELEARNING_STEPS, listOf(600.0))
        .withValue(SM2Scheduler.Key.GRADUATING_INTERVAL, 1.0)
        .withValue(SM2Scheduler.Key.EASY_INTERVAL, 4.0)
        .withValue(SM2Scheduler.Key.MAX_INTERVAL, 90.0)

    override val configSchema: SchedulerConfigSchema = core.configSchema

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        core.newReviewState(nowMillis)

    override fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = core.apply(rating, state, config, nowMillis)

    override fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): Map<Rating, Double> = core.previewIntervals(state, config, nowMillis)
}

/** "Problem solving" — built for math & exact sciences where each review is expensive. */
class MathLearningScheduler : Scheduler {
    private val core = SM2Scheduler()

    override val identifier: SchedulerIdentifier = SchedulerIdentifier.MATH
    override val displayName: String = "Problem solving"
    override val explanation: String =
        "Built for math and exact sciences: quick check right away, re-solve the next day, " +
            "then steadily growing intervals with fewer total repetitions."

    override val defaultConfig: SchedulerConfig = core.defaultConfig
        .withInterval(SM2Scheduler.Key.LEARNING_STEPS, listOf(600.0, 86_400.0)) // 10m, 1d
        .withInterval(SM2Scheduler.Key.RELEARNING_STEPS, listOf(1_200.0))       // 20m
        .withValue(SM2Scheduler.Key.GRADUATING_INTERVAL, 3.0)
        .withValue(SM2Scheduler.Key.EASY_INTERVAL, 5.0)
        .withValue(SM2Scheduler.Key.STARTING_EASE, 2.2)

    override val configSchema: SchedulerConfigSchema = core.configSchema

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        core.newReviewState(nowMillis).copy(
            easeFactor = defaultConfig.double(SM2Scheduler.Key.STARTING_EASE, 2.2),
        )

    override fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = core.apply(rating, state, config, nowMillis)

    override fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): Map<Rating, Double> = core.previewIntervals(state, config, nowMillis)
}
