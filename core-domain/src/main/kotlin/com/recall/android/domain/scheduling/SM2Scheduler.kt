package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewStateSnapshot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Classic SM-2 spaced repetition with learning and relearning steps.
 * Exact 1:1 port of iOS `SM2Scheduler.swift`.
 *
 * New card defaults: Again 1m / Hard 8m / Good 15m / Easy 4d.
 */
class SM2Scheduler : Scheduler {
    override val identifier: SchedulerIdentifier = SchedulerIdentifier.SM2
    override val displayName: String = "Spaced repetition"
    override val explanation: String =
        "Classic spaced repetition (SM-2). New cards pass through short learning steps, " +
            "then intervals grow based on how easily you recall them. A lapse returns the card to short relearning."

    object Key {
        const val STARTING_EASE = "startingEase"
        const val MIN_EASE = "minEase"
        const val EASY_BONUS = "easyBonus"
        const val HARD_MULTIPLIER = "hardMultiplier"
        const val HARD_EASE_DELTA = "hardEaseDelta"
        const val EASY_EASE_DELTA = "easyEaseDelta"
        const val LAPSE_EASE_DELTA = "lapseEaseDelta"
        const val GRADUATING_INTERVAL = "graduatingIntervalDays"
        const val EASY_INTERVAL = "easyIntervalDays"
        const val MASTERED_THRESHOLD = "masteredThresholdDays"
        const val LAPSE_NEW_INTERVAL_FACTOR = "lapseNewIntervalFactor"
        const val MAX_INTERVAL = "maxIntervalDays"
        const val LEARNING_STEPS = "learningSteps"
        const val RELEARNING_STEPS = "relearningSteps"
    }

    private object StateKey {
        const val STEP = "step"
        const val LAPSED_INTERVAL = "lapsedInterval"
    }

    override val defaultConfig: SchedulerConfig = SchedulerConfig(
        values = mapOf(
            Key.STARTING_EASE to 2.5,
            Key.MIN_EASE to 1.3,
            Key.EASY_BONUS to 1.3,
            Key.HARD_MULTIPLIER to 1.2,
            Key.HARD_EASE_DELTA to 0.15,
            Key.EASY_EASE_DELTA to 0.15,
            Key.LAPSE_EASE_DELTA to 0.20,
            Key.GRADUATING_INTERVAL to 1.0,
            Key.EASY_INTERVAL to 4.0,
            Key.MASTERED_THRESHOLD to 21.0,
            Key.LAPSE_NEW_INTERVAL_FACTOR to 0.0,
            Key.MAX_INTERVAL to 365.0 * 10.0,
        ),
        intervals = mapOf(
            Key.LEARNING_STEPS to listOf(60.0, 900.0), // 1m, 15m
            Key.RELEARNING_STEPS to listOf(600.0),     // 10m
        ),
    )

    override val configSchema: SchedulerConfigSchema = SchedulerConfigSchema(
        fields = listOf(
            SchedulerConfigField(
                key = Key.LEARNING_STEPS,
                displayName = "Learning steps",
                kind = SchedulerConfigField.Kind.DurationList,
            ),
            SchedulerConfigField(
                key = Key.GRADUATING_INTERVAL,
                displayName = "Graduating interval",
                kind = SchedulerConfigField.Kind.Number(min = 1.0, max = 30.0, step = 1.0),
            ),
            SchedulerConfigField(
                key = Key.EASY_INTERVAL,
                displayName = "Easy interval",
                kind = SchedulerConfigField.Kind.Number(min = 1.0, max = 60.0, step = 1.0),
            ),
            SchedulerConfigField(
                key = Key.STARTING_EASE,
                displayName = "Starting ease",
                kind = SchedulerConfigField.Kind.Number(min = 1.3, max = 4.0, step = 0.1),
            ),
            SchedulerConfigField(
                key = Key.MASTERED_THRESHOLD,
                displayName = "Mastered after",
                kind = SchedulerConfigField.Kind.Number(min = 7.0, max = 180.0, step = 1.0),
            ),
        ),
    )

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        ReviewStateSnapshot(
            state = CardLearningState.NOT_STUDIED,
            dueAtMillis = nowMillis,
            intervalSeconds = 0.0,
            easeFactor = defaultConfig.double(Key.STARTING_EASE, 2.5),
            repetitions = 0,
            lapses = 0,
            lastReviewedAtMillis = null,
            schedulerState = mapOf(StateKey.STEP to 0.0),
        )

    override fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = when (state.state) {
        CardLearningState.NOT_STUDIED,
        CardLearningState.LEARNING,
        -> applyLearning(rating, state, config, nowMillis)

        CardLearningState.REVIEW,
        CardLearningState.MASTERED,
        -> applyReview(rating, state, config, nowMillis)
    }

    private fun applyLearning(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val isRelearning = state.schedulerState.containsKey(StateKey.LAPSED_INTERVAL)
        val steps = if (isRelearning) {
            config.list(Key.RELEARNING_STEPS, listOf(600.0))
        } else {
            config.list(Key.LEARNING_STEPS, listOf(60.0, 900.0))
        }
        val stepCount = max(steps.size, 1)
        val step = (state.schedulerState[StateKey.STEP] ?: 0.0).toInt()

        return when (rating) {
            Rating.AGAIN -> scheduleLearning(
                state = state.copy(state = CardLearningState.LEARNING, lastReviewedAtMillis = nowMillis),
                intervalSeconds = steps[0],
                step = 0,
                nowMillis = nowMillis,
            )

            Rating.HARD -> {
                val current = steps[min(step, stepCount - 1)]
                val following = if (step + 1 < stepCount) steps[step + 1] else current
                val interval = (current + following) / 2.0 // 8m for [1m, 15m]
                scheduleLearning(
                    state = state.copy(state = CardLearningState.LEARNING, lastReviewedAtMillis = nowMillis),
                    intervalSeconds = interval,
                    step = step,
                    nowMillis = nowMillis,
                )
            }

            Rating.GOOD -> {
                if (step + 1 < stepCount) {
                    val nextStep = step + 1
                    scheduleLearning(
                        state = state.copy(state = CardLearningState.LEARNING, lastReviewedAtMillis = nowMillis),
                        intervalSeconds = steps[nextStep],
                        step = nextStep,
                        nowMillis = nowMillis,
                    )
                } else {
                    graduate(
                        state = state.copy(lastReviewedAtMillis = nowMillis),
                        intervalDays = graduatingIntervalDays(state, config),
                        config = config,
                        nowMillis = nowMillis,
                    )
                }
            }

            Rating.EASY -> graduate(
                state = state.copy(lastReviewedAtMillis = nowMillis),
                intervalDays = config.double(Key.EASY_INTERVAL, 4.0),
                config = config,
                nowMillis = nowMillis,
            )
        }
    }

    private fun applyReview(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val minEase = config.double(Key.MIN_EASE, 1.3)
        val intervalDays = state.intervalSeconds / DAY_SECONDS

        return when (rating) {
            Rating.AGAIN -> {
                val nextEase = max(minEase, state.easeFactor - config.double(Key.LAPSE_EASE_DELTA, 0.20))
                val relearn = config.list(Key.RELEARNING_STEPS, listOf(600.0))
                val relearnInterval = relearn[0]
                state.copy(
                    state = CardLearningState.LEARNING,
                    dueAtMillis = addSeconds(nowMillis, relearnInterval),
                    intervalSeconds = relearnInterval,
                    easeFactor = nextEase,
                    repetitions = 0,
                    lapses = state.lapses + 1,
                    lastReviewedAtMillis = nowMillis,
                    schedulerState = mapOf(
                        StateKey.STEP to 0.0,
                        StateKey.LAPSED_INTERVAL to state.intervalSeconds,
                    ),
                )
            }

            Rating.HARD -> {
                val nextEase = max(minEase, state.easeFactor - config.double(Key.HARD_EASE_DELTA, 0.15))
                val days = intervalDays * config.double(Key.HARD_MULTIPLIER, 1.2)
                finishReview(
                    state = state.copy(easeFactor = nextEase, lastReviewedAtMillis = nowMillis),
                    intervalDays = days,
                    repetitions = state.repetitions + 1,
                    config = config,
                    nowMillis = nowMillis,
                )
            }

            Rating.GOOD -> {
                val days = intervalDays * state.easeFactor
                finishReview(
                    state = state.copy(lastReviewedAtMillis = nowMillis),
                    intervalDays = days,
                    repetitions = state.repetitions + 1,
                    config = config,
                    nowMillis = nowMillis,
                )
            }

            Rating.EASY -> {
                val nextEase = state.easeFactor + config.double(Key.EASY_EASE_DELTA, 0.15)
                val days = intervalDays * nextEase * config.double(Key.EASY_BONUS, 1.3)
                finishReview(
                    state = state.copy(easeFactor = nextEase, lastReviewedAtMillis = nowMillis),
                    intervalDays = days,
                    repetitions = state.repetitions + 1,
                    config = config,
                    nowMillis = nowMillis,
                )
            }
        }
    }

    override fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): Map<Rating, Double> = Rating.entries.associateWith { rating ->
        val next = apply(rating, state, config, nowMillis)
        max(0.0, (next.dueAtMillis - nowMillis) / 1000.0)
    }

    private fun scheduleLearning(
        state: ReviewStateSnapshot,
        intervalSeconds: Double,
        step: Int,
        nowMillis: Long,
    ): ReviewStateSnapshot = state.copy(
        intervalSeconds = intervalSeconds,
        dueAtMillis = addSeconds(nowMillis, intervalSeconds),
        schedulerState = state.schedulerState + (StateKey.STEP to step.toDouble()),
    )

    private fun graduatingIntervalDays(state: ReviewStateSnapshot, config: SchedulerConfig): Double {
        val lapsed = state.schedulerState[StateKey.LAPSED_INTERVAL]
        if (lapsed != null) {
            val factor = config.double(Key.LAPSE_NEW_INTERVAL_FACTOR, 0.0)
            return max(1.0, (lapsed / DAY_SECONDS) * factor)
        }
        return config.double(Key.GRADUATING_INTERVAL, 1.0)
    }

    private fun graduate(
        state: ReviewStateSnapshot,
        intervalDays: Double,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = finishReview(
        state = state,
        intervalDays = intervalDays,
        repetitions = max(1, state.repetitions + 1),
        config = config,
        nowMillis = nowMillis,
    )

    private fun finishReview(
        state: ReviewStateSnapshot,
        intervalDays: Double,
        repetitions: Int,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val maxDays = config.double(Key.MAX_INTERVAL, 3650.0)
        val clampedDays = min(max(intervalDays, 1.0), maxDays)
        val intervalSeconds = clampedDays * DAY_SECONDS
        val masteredThreshold = config.double(Key.MASTERED_THRESHOLD, 21.0)
        val cleanedSchedulerState = state.schedulerState - StateKey.STEP - StateKey.LAPSED_INTERVAL
        return state.copy(
            state = if (clampedDays >= masteredThreshold) CardLearningState.MASTERED else CardLearningState.REVIEW,
            dueAtMillis = addSeconds(nowMillis, intervalSeconds),
            intervalSeconds = intervalSeconds,
            repetitions = repetitions,
            schedulerState = cleanedSchedulerState,
        )
    }

    companion object {
        private const val DAY_SECONDS = 86_400.0

        internal fun addSeconds(baseMillis: Long, seconds: Double): Long =
            baseMillis + (seconds * 1000.0).roundToLong()
    }
}
