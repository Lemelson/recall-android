package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewStateSnapshot
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

/**
 * FSRS-5 (Free Spaced Repetition Scheduler) memory-model scheduler.
 * Exact 1:1 port of iOS `FSRSScheduler.swift` (19 default weights w0..w18,
 * power forgetting curve R(t) = (1 + FACTOR * t / S)^DECAY with DECAY = -0.5).
 */
open class FSRSScheduler(
    private val weights: DoubleArray = DEFAULT_FSRS5_WEIGHTS,
    override val identifier: SchedulerIdentifier = SchedulerIdentifier.FSRS,
    override val displayName: String = "Adaptive (FSRS-5)",
    override val explanation: String =
        "Memory-model scheduler (FSRS-5): shows each card right when you're about to forget it, " +
            "achieving the same retention with noticeably fewer reviews than SM-2.",
) : Scheduler {

    object Key {
        const val DESIRED_RETENTION = "desiredRetention"
        const val MASTERED_THRESHOLD = "masteredThresholdDays"
        const val MAX_INTERVAL = "maxIntervalDays"
        const val LEARNING_STEPS = "learningSteps"
        const val RELEARNING_STEPS = "relearningSteps"
    }

    object StateKey {
        const val STABILITY = "stability"
        const val DIFFICULTY = "difficulty"
        const val STEP = "step"
        const val RELEARNING = "relearning"
    }

    protected open val decay: Double = DEFAULT_FSRS5_DECAY
    protected val factor: Double
        get() = 0.9.pow(1.0 / decay) - 1.0

    override val defaultConfig: SchedulerConfig = SchedulerConfig(
        values = mapOf(
            Key.DESIRED_RETENTION to 0.9,
            Key.MASTERED_THRESHOLD to 21.0,
            Key.MAX_INTERVAL to 365.0 * 10.0,
        ),
        intervals = mapOf(
            Key.LEARNING_STEPS to listOf(60.0, 600.0), // 1m, 10m
            Key.RELEARNING_STEPS to listOf(600.0),     // 10m
        ),
    )

    override val configSchema: SchedulerConfigSchema = SchedulerConfigSchema(
        fields = listOf(
            SchedulerConfigField(
                key = Key.DESIRED_RETENTION,
                displayName = "Desired retention",
                kind = SchedulerConfigField.Kind.Number(min = 0.7, max = 0.97, step = 0.01),
            ),
            SchedulerConfigField(
                key = Key.LEARNING_STEPS,
                displayName = "Learning steps",
                kind = SchedulerConfigField.Kind.DurationList,
            ),
            SchedulerConfigField(
                key = Key.MASTERED_THRESHOLD,
                displayName = "Mastered after",
                kind = SchedulerConfigField.Kind.Number(min = 7.0, max = 180.0, step = 1.0),
            ),
            SchedulerConfigField(
                key = Key.MAX_INTERVAL,
                displayName = "Maximum interval",
                kind = SchedulerConfigField.Kind.Number(min = 30.0, max = 36_500.0, step = 1.0),
            ),
        ),
    )

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        ReviewStateSnapshot(
            state = CardLearningState.NOT_STUDIED,
            dueAtMillis = nowMillis,
            intervalSeconds = 0.0,
            easeFactor = 2.5,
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
        CardLearningState.NOT_STUDIED -> applyFirstRating(rating, state, config, nowMillis)
        CardLearningState.LEARNING -> applyLearning(rating, state, config, nowMillis)
        CardLearningState.REVIEW, CardLearningState.MASTERED -> applyReview(rating, state, config, nowMillis)
    }

    private fun applyFirstRating(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val next = state.copy(
            lastReviewedAtMillis = nowMillis,
            schedulerState = state.schedulerState + mapOf(
                StateKey.STABILITY to initialStability(rating),
                StateKey.DIFFICULTY to initialDifficulty(rating),
            ),
        )
        val steps = config.list(Key.LEARNING_STEPS, listOf(60.0, 600.0))
        return when (rating) {
            Rating.AGAIN -> moveToStep(next, steps, step = 0, nowMillis = nowMillis)
            Rating.HARD -> {
                val second = if (steps.size > 1) steps[1] else steps[0]
                scheduleLearning(next, intervalSeconds = (steps[0] + second) / 2.0, step = 0, nowMillis = nowMillis)
            }
            Rating.GOOD -> {
                if (steps.size > 1) {
                    moveToStep(next, steps, step = 1, nowMillis = nowMillis)
                } else {
                    graduate(next, config, nowMillis)
                }
            }
            Rating.EASY -> graduate(next, config, nowMillis)
        }
    }

    private fun applyLearning(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val (s, d) = memoryState(state)
        val next = state.copy(
            lastReviewedAtMillis = nowMillis,
            schedulerState = state.schedulerState + mapOf(
                StateKey.STABILITY to shortTermStability(s, rating),
                StateKey.DIFFICULTY to nextDifficulty(d, rating),
            ),
        )

        val isRelearning = state.schedulerState.containsKey(StateKey.RELEARNING)
        val steps = if (isRelearning) {
            config.list(Key.RELEARNING_STEPS, listOf(600.0))
        } else {
            config.list(Key.LEARNING_STEPS, listOf(60.0, 600.0))
        }
        val step = (state.schedulerState[StateKey.STEP] ?: 0.0).toInt()

        return when (rating) {
            Rating.AGAIN -> moveToStep(next, steps, step = 0, nowMillis = nowMillis)
            Rating.HARD -> {
                val current = steps[min(step, steps.size - 1)]
                val following = if (step + 1 < steps.size) steps[step + 1] else current
                scheduleLearning(next, intervalSeconds = (current + following) / 2.0, step = step, nowMillis = nowMillis)
            }
            Rating.GOOD -> {
                if (step + 1 < steps.size) {
                    moveToStep(next, steps, step = step + 1, nowMillis = nowMillis)
                } else {
                    graduate(next, config, nowMillis)
                }
            }
            Rating.EASY -> graduate(next, config, nowMillis)
        }
    }

    private fun applyReview(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val (s, d) = memoryState(state)
        val elapsedSeconds = max(0.0, (nowMillis - (state.lastReviewedAtMillis ?: nowMillis)) / 1000.0)
        val elapsedDays = elapsedSeconds / DAY_SECONDS
        val r = retrievability(elapsedDays = elapsedDays, stability = s)

        val updatedDifficulty = nextDifficulty(d, rating)

        return if (rating == Rating.AGAIN) {
            val lapsedStability = min(s, forgetStability(s = s, d = d, r = r))
            val relearn = config.list(Key.RELEARNING_STEPS, listOf(600.0))
            val lapsedState = state.copy(
                state = CardLearningState.LEARNING,
                repetitions = 0,
                lapses = state.lapses + 1,
                lastReviewedAtMillis = nowMillis,
                schedulerState = state.schedulerState + mapOf(
                    StateKey.DIFFICULTY to updatedDifficulty,
                    StateKey.STABILITY to max(MIN_STABILITY, lapsedStability),
                    StateKey.RELEARNING to 1.0,
                ),
            )
            moveToStep(lapsedState, relearn, step = 0, nowMillis = nowMillis)
        } else {
            val newStability = recallStability(s = s, d = d, r = r, rating = rating)
            val recalledState = state.copy(
                repetitions = state.repetitions + 1,
                lastReviewedAtMillis = nowMillis,
                schedulerState = state.schedulerState + mapOf(
                    StateKey.DIFFICULTY to updatedDifficulty,
                    StateKey.STABILITY to max(MIN_STABILITY, newStability),
                ),
            )
            finishReview(recalledState, config, nowMillis)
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

    // --- FSRS formulas ---

    protected val w: DoubleArray
        get() = weights

    /** Forgetting curve R(t, S) = (1 + FACTOR * t / S)^DECAY. Equals 0.9 when t == S. */
    fun retrievability(elapsedDays: Double, stability: Double): Double {
        val safeS = max(stability, MIN_STABILITY)
        val safeElapsed = max(0.0, elapsedDays)
        return (1.0 + factor * safeElapsed / safeS).pow(decay)
    }

    fun initialStability(rating: Rating): Double = when (rating) {
        Rating.AGAIN -> w[0]
        Rating.HARD -> w[1]
        Rating.GOOD -> w[2]
        Rating.EASY -> w[3]
    }

    /** D0(G) = w4 - exp(w5 * (G - 1)) + 1, clamped to [1, 10]. */
    fun initialDifficulty(rating: Rating): Double {
        val g = gradeValue(rating).toDouble()
        return clampDifficulty(w[4] - exp(w[5] * (g - 1.0)) + 1.0)
    }

    /** Linear damped difficulty shift with mean reversion toward D0(Easy). */
    fun nextDifficulty(d: Double, rating: Rating): Double {
        val g = gradeValue(rating).toDouble()
        val delta = -w[6] * (g - 3.0)
        val damped = d + delta * (10.0 - d) / 9.0
        val target = clampDifficulty(w[4] - exp(w[5] * 3.0) + 1.0)
        return clampDifficulty(w[7] * target + (1.0 - w[7]) * damped)
    }

    /** Post-recall stability for Hard / Good / Easy in review phase. */
    fun recallStability(s: Double, d: Double, r: Double, rating: Rating): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        val growth = exp(w[8]) * (11.0 - d) * s.pow(-w[9]) * (exp(w[10] * (1.0 - r)) - 1.0)
        return s * (1.0 + growth * hardPenalty * easyBonus)
    }

    /** Post-lapse stability after Again in review phase. */
    fun forgetStability(s: Double, d: Double, r: Double): Double =
        w[11] * d.pow(-w[12]) * ((s + 1.0).pow(w[13]) - 1.0) * exp(w[14] * (1.0 - r))

    /** Same-day short-term stability update inside learning/relearning steps (FSRS-5). */
    open fun shortTermStability(s: Double, rating: Rating): Double {
        val g = gradeValue(rating).toDouble()
        return max(MIN_STABILITY, s * exp(w[17] * (g - 3.0 + w[18])))
    }

    /** Review interval in days when recall probability drops to `desiredRetention`. */
    fun intervalDays(stability: Double, config: SchedulerConfig): Double {
        val retention = config.double(Key.DESIRED_RETENTION, 0.9)
        val raw = stability / factor * (retention.pow(1.0 / decay) - 1.0)
        val maxDays = config.double(Key.MAX_INTERVAL, 3650.0)
        return min(max(round(raw), 1.0), maxDays)
    }

    protected fun gradeValue(rating: Rating): Int = when (rating) {
        Rating.AGAIN -> 1
        Rating.HARD -> 2
        Rating.GOOD -> 3
        Rating.EASY -> 4
    }

    protected fun clampDifficulty(d: Double): Double = min(max(d, 1.0), 10.0)

    private fun memoryState(state: ReviewStateSnapshot): Pair<Double, Double> {
        val s = state.schedulerState[StateKey.STABILITY]
            ?: max(state.intervalSeconds / DAY_SECONDS, initialStability(Rating.GOOD))
        val d = state.schedulerState[StateKey.DIFFICULTY] ?: initialDifficulty(Rating.GOOD)
        return max(s, MIN_STABILITY) to d
    }

    private fun moveToStep(
        state: ReviewStateSnapshot,
        steps: List<Double>,
        step: Int,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val bounded = min(step, max(steps.size - 1, 0))
        val interval = if (steps.isEmpty()) 60.0 else steps[bounded]
        return scheduleLearning(state, intervalSeconds = interval, step = bounded, nowMillis = nowMillis)
    }

    private fun scheduleLearning(
        state: ReviewStateSnapshot,
        intervalSeconds: Double,
        step: Int,
        nowMillis: Long,
    ): ReviewStateSnapshot = state.copy(
        state = CardLearningState.LEARNING,
        intervalSeconds = intervalSeconds,
        dueAtMillis = SM2Scheduler.addSeconds(nowMillis, intervalSeconds),
        schedulerState = state.schedulerState + (StateKey.STEP to step.toDouble()),
    )

    private fun graduate(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = finishReview(
        state = state.copy(repetitions = max(1, state.repetitions + 1)),
        config = config,
        nowMillis = nowMillis,
    )

    private fun finishReview(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot {
        val stability = state.schedulerState[StateKey.STABILITY] ?: initialStability(Rating.GOOD)
        val days = intervalDays(stability, config)
        val intervalSeconds = days * DAY_SECONDS
        val masteredThreshold = config.double(Key.MASTERED_THRESHOLD, 21.0)
        val cleanedState = state.schedulerState - StateKey.STEP - StateKey.RELEARNING
        return state.copy(
            state = if (days >= masteredThreshold) CardLearningState.MASTERED else CardLearningState.REVIEW,
            intervalSeconds = intervalSeconds,
            dueAtMillis = SM2Scheduler.addSeconds(nowMillis, intervalSeconds),
            schedulerState = cleanedState,
        )
    }

    companion object {
        const val MIN_STABILITY = 0.01
        private const val DAY_SECONDS = 86_400.0
        private const val DEFAULT_FSRS5_DECAY = -0.5

        /** Official FSRS-5 19 default weights (w0..w18) matching iOS `FSRSScheduler.weights`. */
        val DEFAULT_FSRS5_WEIGHTS: DoubleArray = doubleArrayOf(
            0.40255, 1.18385, 3.173, 15.69105, 7.1949,
            0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
            1.01925, 1.9395, 0.11, 0.29605, 2.2698,
            0.2315, 2.9898, 0.51655, 0.6621,
        )
    }
}

/**
 * FSRS-6 (21-parameter) memory-model scheduler.
 * Extends FSRS-5 with:
 * - Trainable forgetting-curve power decay `decay = -w[20]` (default `-0.1542`)
 * - Stability-damped same-day short-term stability `s * exp(w[17] * (G - 3 + w[18])) * s^(-w[19])`,
 *   with a non-decreasing floor (`sinc >= 1.0`) for Good and Easy ratings.
 */
class FSRS6Scheduler(
    weights: DoubleArray = DEFAULT_FSRS6_WEIGHTS,
) : FSRSScheduler(
    weights = weights.also {
        require(it.size == 21) { "FSRS-6 requires exactly 21 weights (got ${it.size})" }
    },
    identifier = SchedulerIdentifier.FSRS6,
    displayName = "Adaptive (FSRS-6)",
    explanation =
        "21-parameter FSRS-6 memory model with a trainable forgetting-curve slope and " +
            "stability-damped same-day short-term stability.",
) {
    override val decay: Double = -weights[20]

    override fun shortTermStability(s: Double, rating: Rating): Double {
        val g = gradeValue(rating).toDouble()
        val safeS = max(s, MIN_STABILITY)
        var sinc = exp(w[17] * (g - 3.0 + w[18])) * safeS.pow(-w[19])
        if (rating == Rating.GOOD || rating == Rating.EASY) {
            sinc = max(1.0, sinc)
        }
        return max(MIN_STABILITY, safeS * sinc)
    }

    companion object {
        /** Official FSRS-6 21 default weights (w0..w20) from open-spaced-repetition. */
        val DEFAULT_FSRS6_WEIGHTS: DoubleArray = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133,
            0.8334, 3.0194, 0.001, 1.8722, 0.1666,
            0.796, 1.4835, 0.0614, 0.2629, 1.6483,
            0.6014, 1.8729, 0.5425, 0.0912, 0.0658,
            0.1542,
        )
    }
}
