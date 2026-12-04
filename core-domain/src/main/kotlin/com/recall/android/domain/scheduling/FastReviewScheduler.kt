package com.recall.android.domain.scheduling

import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewStateSnapshot

/**
 * Schedule-free cram mode ("Fast review").
 * Exact 1:1 port of iOS `FastReviewScheduler.swift`.
 * Cards are always available on demand and new cards are not metered by daily limits.
 */
class FastReviewScheduler : Scheduler {
    override val identifier: SchedulerIdentifier = SchedulerIdentifier.FAST_REVIEW
    override val displayName: String = "Fast review"
    override val explanation: String =
        "Review cards without any schedules, one by one. Cards are always available on demand " +
            "so you can refresh material at your own pace without spaced repetition intervals."

    override val defaultConfig: SchedulerConfig = SchedulerConfig()
    override val configSchema: SchedulerConfigSchema = SchedulerConfigSchema(emptyList())
    override val metersNewCards: Boolean = false

    override fun newReviewState(nowMillis: Long): ReviewStateSnapshot =
        ReviewStateSnapshot(
            state = CardLearningState.NOT_STUDIED,
            dueAtMillis = nowMillis,
            intervalSeconds = 0.0,
            easeFactor = 2.5,
            repetitions = 0,
            lapses = 0,
            lastReviewedAtMillis = null,
            schedulerState = emptyMap(),
        )

    override fun apply(
        rating: Rating,
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): ReviewStateSnapshot = state.copy(
        state = CardLearningState.REVIEW,
        dueAtMillis = nowMillis,
        intervalSeconds = 0.0,
        repetitions = state.repetitions + 1,
        lastReviewedAtMillis = nowMillis,
    )

    override fun previewIntervals(
        state: ReviewStateSnapshot,
        config: SchedulerConfig,
        nowMillis: Long,
    ): Map<Rating, Double> = Rating.entries.associateWith { 0.0 }

    override fun isDue(state: ReviewStateSnapshot, nowMillis: Long): Boolean = true
}
