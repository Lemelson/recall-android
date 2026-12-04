package com.recall.android.data.repository

import androidx.room.withTransaction
import com.recall.android.data.local.DeckEntity
import com.recall.android.data.local.EntityMappers
import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.EntityMappers.toEntity
import com.recall.android.data.local.RecallDatabase
import com.recall.android.data.local.ReviewLogEntity
import com.recall.android.data.local.StudySessionEntity
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.DailyQueuePlan
import com.recall.android.domain.model.DeckStatistics
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.StudySession
import com.recall.android.domain.repository.StudySchedulingService
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class RoomStudySchedulingService(
    private val db: RecallDatabase,
    private val schedulers: SchedulerRegistry = SchedulerRegistry.shared,
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : StudySchedulingService {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val reviewStateDao = db.reviewStateDao()
    private val studySessionDao = db.studySessionDao()
    private val reviewLogDao = db.reviewLogDao()

    override suspend fun deckStatistics(deckId: String, nowMillis: Long): DeckStatistics {
        val deck = deckDao.getDeck(deckId) ?: return DeckStatistics.EMPTY
        val cards = cardDao.getCardsWithStatesByDeck(deckId).map { it.toDomain() }

        var notStudied = 0
        var learning = 0
        var mastered = 0
        for (item in cards) {
            when (item.primaryBucket) {
                CardLearningState.Bucket.NOT_STUDIED -> notStudied += 1
                CardLearningState.Bucket.LEARNING -> learning += 1
                CardLearningState.Bucket.MASTERED -> mastered += 1
            }
        }

        val plan = if (deck.isArchived) DailyQueuePlan.NONE else queuePlan(deck, nowMillis)

        return DeckStatistics(
            totalCards = cards.size,
            notStudied = notStudied,
            learning = learning,
            mastered = mastered,
            todayNew = plan.newCards,
            todayLearning = plan.learning,
            todayReview = plan.review,
        )
    }

    override fun observeDeckStatistics(deckId: String): Flow<DeckStatistics> =
        combine(
            deckDao.observeDeck(deckId),
            cardDao.observeCardsWithStates(deckId),
            reviewStateDao.observeByDeck(deckId),
            reviewLogDao.observeByDeck(deckId),
        ) { deck, cards, states, logs ->
            if (deck == null) return@combine DeckStatistics.EMPTY
            val nowMillis = nowProvider()

            var notStudied = 0
            var learning = 0
            var mastered = 0
            for (item in cards) {
                val domain = item.toDomain()
                when (domain.primaryBucket) {
                    CardLearningState.Bucket.NOT_STUDIED -> notStudied += 1
                    CardLearningState.Bucket.LEARNING -> learning += 1
                    CardLearningState.Bucket.MASTERED -> mastered += 1
                }
            }

            val plan = if (deck.isArchived) {
                DailyQueuePlan.NONE
            } else {
                val startOfDay = startOfDayMillis(nowMillis)
                var dueLearning = 0
                var dueReview = 0
                var availableNew = 0
                for (st in states) {
                    if (st.isSuspended) continue
                    when (st.stateRaw) {
                        CardLearningState.NOT_STUDIED.rawValue -> availableNew += 1
                        CardLearningState.LEARNING.rawValue -> if (st.dueAtMillis <= nowMillis) dueLearning += 1
                        CardLearningState.REVIEW.rawValue,
                        CardLearningState.MASTERED.rawValue,
                        -> if (st.dueAtMillis <= nowMillis) dueReview += 1
                    }
                }
                var introducedToday = 0
                var reviewsDoneToday = 0
                for (log in logs) {
                    if (log.timestampMillis < startOfDay) continue
                    when (log.stateBeforeRaw) {
                        CardLearningState.NOT_STUDIED.rawValue -> introducedToday += 1
                        CardLearningState.REVIEW.rawValue,
                        CardLearningState.MASTERED.rawValue,
                        -> reviewsDoneToday += 1
                    }
                }
                val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))
                DailyQueuePlan.compute(
                    dueLearning = dueLearning,
                    dueReview = dueReview,
                    notStudied = availableNew,
                    newLimit = deck.newCardsPerDayLimit,
                    introducedToday = introducedToday,
                    reviewLimit = deck.reviewsPerDayLimit,
                    reviewsDoneToday = reviewsDoneToday,
                    metersNewCards = scheduler.metersNewCards,
                )
            }

            DeckStatistics(
                totalCards = cards.size,
                notStudied = notStudied,
                learning = learning,
                mastered = mastered,
                todayNew = plan.newCards,
                todayLearning = plan.learning,
                todayReview = plan.review,
            )
        }

    override suspend fun todayQueue(deckId: String, nowMillis: Long): List<ReviewState> {
        val deck = deckDao.getDeck(deckId) ?: return emptyList()
        if (deck.isArchived) return emptyList()

        val plan = queuePlan(deck, nowMillis)
        val learning = reviewStateDao.getDueLearning(deckId, nowMillis).map { it.toDomain() }
        val review = if (plan.review > 0) {
            reviewStateDao.getDueReview(deckId, nowMillis, plan.review).map { it.toDomain() }
        } else {
            emptyList()
        }
        val news = if (plan.newCards > 0) {
            reviewStateDao.getNotStudied(deckId, plan.newCards).map { it.toDomain() }
        } else {
            emptyList()
        }
        return learning + review + news
    }

    override suspend fun previewIntervals(
        reviewState: ReviewState,
        deckId: String,
        nowMillis: Long,
    ): Map<Rating, Double> {
        val deck = deckDao.getDeck(deckId)
        val schedulerId = deck?.let { SchedulerIdentifier(it.schedulerType) } ?: SchedulerIdentifier.SM2
        val scheduler = schedulers.schedulerOrDefault(schedulerId)
        val config = deck?.let { resolveConfig(it, scheduler.defaultConfig) } ?: scheduler.defaultConfig
        return scheduler.previewIntervals(reviewState.snapshot, config, nowMillis)
    }

    override suspend fun startSession(deckId: String, nowMillis: Long): StudySession {
        val session = StudySession(
            id = UUID.randomUUID().toString(),
            deckId = deckId,
            startedAtMillis = nowMillis,
        )
        studySessionDao.upsert(session.toEntity())
        return session
    }

    override suspend fun endSession(sessionId: String, nowMillis: Long) {
        studySessionDao.endSession(sessionId, nowMillis)
    }

    override suspend fun grade(
        reviewStateId: String,
        rating: Rating,
        sessionId: String?,
        responseTimeMs: Int,
        nowMillis: Long,
    ): ReviewLog = db.withTransaction {
        val stateEntity = reviewStateDao.getById(reviewStateId)
            ?: throw IllegalArgumentException("ReviewState not found: $reviewStateId")
        val deckEntity = deckDao.getDeck(stateEntity.deckId)
            ?: throw IllegalArgumentException("Deck not found: ${stateEntity.deckId}")

        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deckEntity.schedulerType))
        val config = resolveConfig(deckEntity, scheduler.defaultConfig)

        val currentState = stateEntity.toDomain()
        val before = currentState.snapshot
        val after = scheduler.apply(rating, before, config, nowMillis)

        val updatedState = currentState.copy(snapshot = after)
        reviewStateDao.upsert(updatedState.toEntity())

        val log = ReviewLog(
            id = UUID.randomUUID().toString(),
            cardId = currentState.cardId,
            deckId = currentState.deckId,
            reviewStateId = currentState.id,
            sessionId = sessionId,
            rating = rating,
            direction = currentState.direction,
            stateBefore = before.state,
            timestampMillis = nowMillis,
            intervalBeforeSeconds = before.intervalSeconds,
            intervalAfterSeconds = after.intervalSeconds,
            responseTimeMs = responseTimeMs.coerceAtLeast(0),
        )
        reviewLogDao.insert(log.toEntity())

        if (sessionId != null) {
            val wasLearning = before.state == CardLearningState.NOT_STUDIED ||
                before.state == CardLearningState.LEARNING
            val nowGraduated = after.state == CardLearningState.REVIEW ||
                after.state == CardLearningState.MASTERED
            val learnedDelta = if (wasLearning && nowGraduated) 1 else 0
            studySessionDao.addCounters(sessionId, reviewedDelta = 1, learnedDelta = learnedDelta)
        }

        log
    }

    override suspend fun undoGrade(reviewLogId: String, previousState: ReviewState) {
        db.withTransaction {
            val existingLog = reviewLogDao.getById(reviewLogId)
            val currentState = reviewStateDao.getById(previousState.id)?.toDomain()

            reviewStateDao.upsert(previousState.toEntity())
            reviewLogDao.deleteById(reviewLogId)

            val sessionId = existingLog?.sessionId
            if (sessionId != null) {
                val session = studySessionDao.getById(sessionId)
                if (session != null) {
                    val beforeState = CardLearningState.fromRaw(existingLog.stateBeforeRaw)
                        ?: previousState.snapshot.state
                    val afterState = currentState?.snapshot?.state
                    val wasLearning = beforeState == CardLearningState.NOT_STUDIED ||
                        beforeState == CardLearningState.LEARNING
                    val hadGraduated = afterState == CardLearningState.REVIEW ||
                        afterState == CardLearningState.MASTERED
                    val newReviewed = (session.cardsReviewed - 1).coerceAtLeast(0)
                    val newLearned = if (wasLearning && hadGraduated) {
                        (session.cardsLearned - 1).coerceAtLeast(0)
                    } else {
                        session.cardsLearned
                    }
                    studySessionDao.upsert(
                        session.copy(
                            cardsReviewed = newReviewed,
                            cardsLearned = newLearned,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Learn-ahead check: returns true if a freshly graded learning card is due within
     * the session's learn-ahead horizon (default 20 minutes) so the study UI re-queues it.
     */
    fun shouldRequeueInSession(
        updatedState: ReviewState,
        nowMillis: Long = nowProvider(),
        learnAheadMillis: Long = DEFAULT_LEARN_AHEAD_MILLIS,
    ): Boolean {
        if (updatedState.isSuspended) return false
        return updatedState.snapshot.state == CardLearningState.LEARNING &&
            updatedState.snapshot.dueAtMillis <= nowMillis + learnAheadMillis
    }

    private suspend fun queuePlan(deck: DeckEntity, nowMillis: Long): DailyQueuePlan {
        val startOfDay = startOfDayMillis(nowMillis)
        val introducedToday = reviewLogDao.countIntroducedSince(deck.id, startOfDay)
        val reviewsDoneToday = reviewLogDao.countReviewsDoneSince(deck.id, startOfDay)
        val dueLearning = reviewStateDao.countDueLearning(deck.id, nowMillis)
        val dueReview = reviewStateDao.countDueReview(deck.id, nowMillis)
        val notStudied = reviewStateDao.countNotStudied(deck.id)
        val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))

        return DailyQueuePlan.compute(
            dueLearning = dueLearning,
            dueReview = dueReview,
            notStudied = notStudied,
            newLimit = deck.newCardsPerDayLimit,
            introducedToday = introducedToday,
            reviewLimit = deck.reviewsPerDayLimit,
            reviewsDoneToday = reviewsDoneToday,
            metersNewCards = scheduler.metersNewCards,
        )
    }

    private fun resolveConfig(deck: DeckEntity, fallback: SchedulerConfig): SchedulerConfig {
        val stored = EntityMappers.decodeSchedulerConfig(deck.schedulerConfigJson)
        return if (stored.values.isEmpty() && stored.intervals.isEmpty()) fallback else stored
    }

    private fun startOfDayMillis(nowMillis: Long): Long {
        val zone = zoneIdProvider()
        val localDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return localDate.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    companion object {
        const val DEFAULT_LEARN_AHEAD_MILLIS: Long = 20L * 60L * 1000L
    }
}
