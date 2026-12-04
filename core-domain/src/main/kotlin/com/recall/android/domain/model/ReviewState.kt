package com.recall.android.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Direction of a card review. Bidirectional (reverse) cards maintain two independent states.
 */
@Serializable
enum class ReviewDirection(val rawValue: String) {
    @SerialName("forward")
    FORWARD("forward"),

    @SerialName("reverse")
    REVERSE("reverse");

    companion object {
        fun fromRaw(raw: String): ReviewDirection? = entries.firstOrNull { it.rawValue == raw }
    }
}

/**
 * Learning state shared across all schedulers (drives "Not studied / Learning / Mastered" UI).
 * Individual schedulers decide when a card transitions between states.
 */
@Serializable
enum class CardLearningState(val rawValue: String) {
    @SerialName("notStudied")
    NOT_STUDIED("notStudied"),

    @SerialName("learning")
    LEARNING("learning"),

    @SerialName("review")
    REVIEW("review"),

    @SerialName("mastered")
    MASTERED("mastered");

    /** Three-bucket grouping used for deck breakdown counters. */
    @Serializable
    enum class Bucket(val rawValue: String) {
        @SerialName("notStudied")
        NOT_STUDIED("notStudied"),

        @SerialName("learning")
        LEARNING("learning"),

        @SerialName("mastered")
        MASTERED("mastered");
    }

    val bucket: Bucket
        get() = when (this) {
            NOT_STUDIED -> Bucket.NOT_STUDIED
            LEARNING, REVIEW -> Bucket.LEARNING
            MASTERED -> Bucket.MASTERED
        }

    companion object {
        fun fromRaw(raw: String): CardLearningState? = entries.firstOrNull { it.rawValue == raw }
    }
}

/**
 * Pure immutable snapshot of a card's review state, operated on by schedulers.
 * Decoupled from persistence entities so every scheduling algorithm is a pure function.
 */
@Serializable
data class ReviewStateSnapshot(
    val state: CardLearningState = CardLearningState.NOT_STUDIED,
    val dueAtMillis: Long,
    val intervalSeconds: Double = 0.0,
    val easeFactor: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val lastReviewedAtMillis: Long? = null,
    val schedulerState: Map<String, Double> = emptyMap(),
) {
    val dueInstant: Instant
        get() = Instant.ofEpochMilli(dueAtMillis)

    val lastReviewedInstant: Instant?
        get() = lastReviewedAtMillis?.let(Instant::ofEpochMilli)
}
