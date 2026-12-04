package com.recall.android.domain.scheduling

/**
 * Presentation metadata for an algorithm option in the "Choose learning algorithm" screen.
 */
data class LearningAlgorithmPreset(
    val id: SchedulerIdentifier,
    val title: String,
    val summary: String,
    val iconKey: String,
    val baseFamily: String? = null,
    val isPremium: Boolean = false,
    val recommendedNewCardsPerDay: Int? = null,
) {
    fun isAvailable(registry: SchedulerRegistry = SchedulerRegistry.shared): Boolean =
        registry.scheduler(id) != null

    fun isLocked(registry: SchedulerRegistry = SchedulerRegistry.shared): Boolean =
        isPremium || !isAvailable(registry)

    companion object {
        fun recommendedLimitText(limit: Int): String =
            if (limit >= 9_999) {
                "Removes the daily new-card limit"
            } else {
                "Recommended: $limit new cards per day"
            }
    }
}

object LearningAlgorithmCatalog {
    val all: List<LearningAlgorithmPreset> = listOf(
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.FAST_REVIEW,
            title = "Fast review",
            summary = "Review cards without any schedules, just one-by-one. Cards are always available to study on demand, letting you refresh material at your own pace without following spaced repetition intervals.",
            iconKey = "fast_review",
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.SM2,
            title = "General spaced repetition",
            summary = "An intelligent system that schedules reviews based on how well you remember each card. Easier cards appear less often, while challenging ones are shown more often—helping you learn efficiently and retain knowledge over the long term.",
            iconKey = "sm2",
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.FSRS,
            title = "Adaptive (FSRS-5)",
            summary = "The modern memory-model algorithm. It tracks how stable each card is in your memory and schedules the review for the exact moment you're about to forget — the same retention with noticeably fewer reviews than classic spaced repetition.",
            iconKey = "fsrs",
            baseFamily = "Spaced repetition",
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.FSRS6,
            title = "Adaptive (FSRS-6)",
            summary = "The latest 21-parameter FSRS-6 memory model with a trainable forgetting-curve slope and refined same-day short-term stability for even sharper scheduling.",
            iconKey = "fsrs6",
            baseFamily = "Spaced repetition",
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.LANGUAGE,
            title = "Language learning",
            summary = "A spaced repetition variation designed for learning new words. New cards are shown frequently at first, then reviewed at longer intervals to help you remember them long term.",
            iconKey = "language",
            baseFamily = "Spaced repetition",
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.MEDICAL,
            title = "Medical learning",
            summary = "This spaced repetition preset is based on techniques used by top-performing medical students. It removes daily limits and avoids over-repeating cards, helping you cover large volumes of material efficiently in the short term.",
            iconKey = "medical",
            baseFamily = "Spaced repetition",
            recommendedNewCardsPerDay = 9_999,
        ),
        LearningAlgorithmPreset(
            id = SchedulerIdentifier.MATH,
            title = "Problem solving",
            summary = "Built for math and other exact sciences where every review means re-deriving a solution. Fewer, further-spaced repetitions: a quick check right away, re-solve the problem the next day, then growing intervals.",
            iconKey = "math",
            baseFamily = "Spaced repetition",
            recommendedNewCardsPerDay = 10,
        ),
    )

    fun preset(id: SchedulerIdentifier): LearningAlgorithmPreset? =
        all.firstOrNull { it.id == id }
}
