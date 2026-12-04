package com.recall.android.domain.scheduling

import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewStateSnapshot
import kotlinx.serialization.Serializable

/**
 * Type-safe identifier of a spaced-repetition scheduler (persisted on Deck).
 */
@Serializable
@JvmInline
value class SchedulerIdentifier(val rawValue: String) {
    companion object {
        val SM2 = SchedulerIdentifier("sm2")
        val FAST_REVIEW = SchedulerIdentifier("fastReview")
        val FSRS = SchedulerIdentifier("fsrs")
        val FSRS6 = SchedulerIdentifier("fsrs6")
        val LANGUAGE = SchedulerIdentifier("language")
        val MEDICAL = SchedulerIdentifier("medical")
        val MATH = SchedulerIdentifier("math")
    }
}

/**
 * Serializable generic algorithm configuration persisted on a Deck.
 * Each scheduler defines its own keys.
 */
@Serializable
data class SchedulerConfig(
    val values: Map<String, Double> = emptyMap(),
    val intervals: Map<String, List<Double>> = emptyMap(),
) {
    operator fun get(key: String): Double? = values[key]

    fun double(key: String, default: Double): Double = values[key] ?: default

    /**
     * Returns a list parameter; an empty stored list is treated as absent and
     * replaced by [default] so schedulers can safely index `steps[0]`.
     */
    fun list(key: String, default: List<Double>): List<Double> {
        val stored = intervals[key]
        return if (stored.isNullOrEmpty()) default else stored
    }

    fun withValue(key: String, value: Double): SchedulerConfig =
        copy(values = values + (key to value))

    fun withInterval(key: String, steps: List<Double>): SchedulerConfig =
        copy(intervals = intervals + (key to steps))
}

/**
 * Describes one configurable scheduler parameter for settings UI forms.
 */
data class SchedulerConfigField(
    val key: String,
    val displayName: String,
    val kind: Kind,
) {
    sealed interface Kind {
        data class Number(val min: Double, val max: Double, val step: Double) : Kind
        data object Duration : Kind
        data object DurationList : Kind
    }
}

data class SchedulerConfigSchema(
    val fields: List<SchedulerConfigField>,
)

/**
 * Spaced-repetition scheduler contract.
 * All scheduling calculations are pure functions over [ReviewStateSnapshot].
 */
interface Scheduler {
    val identifier: SchedulerIdentifier
    val displayName: String
    val explanation: String

    val defaultConfig: SchedulerConfig
    val configSchema: SchedulerConfigSchema

    /**
     * Whether new cards are metered by the deck's daily new-card limit.
     * Schedule-free cram modes return false so all new cards are immediately available.
     */
    val metersNewCards: Boolean
        get() = true

    fun newReviewState(nowMillis: Long): ReviewStateSnapshot

    fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig = defaultConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot

    /** Returns predicted next intervals (in seconds) for each rating button. */
    fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig = defaultConfig,
        nowMillis: Long,
    ): Map<Rating, Double>

    fun isDue(state: ReviewStateSnapshot, nowMillis: Long): Boolean =
        state.dueAtMillis <= nowMillis
}
