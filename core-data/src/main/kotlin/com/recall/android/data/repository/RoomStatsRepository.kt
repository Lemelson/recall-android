package com.recall.android.data.repository

import com.recall.android.data.local.EntityMappers.toDomain
import com.recall.android.data.local.RecallDatabase
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.DailyQueuePlan
import com.recall.android.domain.model.DailyReviewCount
import com.recall.android.domain.model.DeckBreakdownStat
import com.recall.android.domain.model.ForecastDay
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewLogCsvExporter
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import com.recall.android.domain.scheduling.StreakCalculator
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class RoomStatsRepository(
    private val db: RecallDatabase,
    private val schedulers: SchedulerRegistry = SchedulerRegistry.shared,
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : StatsRepository {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val reviewStateDao = db.reviewStateDao()
    private val reviewLogDao = db.reviewLogDao()

    override fun observeDailyReviewCounts(daysBack: Int): Flow<List<DailyReviewCount>> {
        val windowDays = daysBack.coerceAtLeast(1)
        val zone = zoneIdProvider()
        val today = Instant.ofEpochMilli(nowProvider()).atZone(zone).toLocalDate()
        val startDate = today.minusDays((windowDays - 1).toLong())
        val sinceMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli()

        return reviewLogDao.observeSince(sinceMillis).map { logs ->
            val currentZone = zoneIdProvider()
            val currentToday = Instant.ofEpochMilli(nowProvider()).atZone(currentZone).toLocalDate()
            val windowStart = currentToday.minusDays((windowDays - 1).toLong())

            val countByDay = HashMap<Long, Int>()
            val timeByDay = HashMap<Long, Long>()
            for (log in logs) {
                val epochDay = Instant.ofEpochMilli(log.timestampMillis)
                    .atZone(currentZone)
                    .toLocalDate()
                    .toEpochDay()
                countByDay[epochDay] = (countByDay[epochDay] ?: 0) + 1
                timeByDay[epochDay] = (timeByDay[epochDay] ?: 0L) + log.responseTimeMs.coerceAtLeast(0).toLong()
            }

            (0 until windowDays).map { offset ->
                val day = windowStart.plusDays(offset.toLong()).toEpochDay()
                DailyReviewCount(
                    dayEpochDay = day,
                    count = countByDay[day] ?: 0,
                    studyTimeMs = timeByDay[day] ?: 0L,
                )
            }
        }
    }

    override fun observeForecast(daysAhead: Int): Flow<List<ForecastDay>> {
        val horizon = daysAhead.coerceAtLeast(1)
        return reviewStateDao.observeScheduledActiveStates().map { states ->
            val zone = zoneIdProvider()
            val today = Instant.ofEpochMilli(nowProvider()).atZone(zone).toLocalDate()
            val buckets = IntArray(horizon)

            for (state in states) {
                val dueDate = Instant.ofEpochMilli(state.dueAtMillis).atZone(zone).toLocalDate()
                val rawOffset = ChronoUnit.DAYS.between(today, dueDate).toInt()
                val index = rawOffset.coerceAtLeast(0)
                if (index < horizon) {
                    buckets[index] += 1
                }
            }

            (0 until horizon).map { offset ->
                ForecastDay(
                    dayOffset = offset,
                    dayEpochDay = today.plusDays(offset.toLong()).toEpochDay(),
                    dueCount = buckets[offset],
                )
            }
        }
    }

    override fun observeDeckBreakdown(): Flow<List<DeckBreakdownStat>> {
        val zone = zoneIdProvider()
        val thirtyDaysAgoMillis = Instant.ofEpochMilli(nowProvider())
            .atZone(zone)
            .toLocalDate()
            .minusDays(30)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

        return combine(
            deckDao.observeActiveDecks(),
            cardDao.observeAllCardsWithStates(),
            reviewLogDao.observeSince(thirtyDaysAgoMillis),
        ) { decks, allCards, recentLogs ->
            val nowMillis = nowProvider()
            val currentZone = zoneIdProvider()
            val startOfTodayMillis = Instant.ofEpochMilli(nowMillis)
                .atZone(currentZone)
                .toLocalDate()
                .atStartOfDay(currentZone)
                .toInstant()
                .toEpochMilli()

            val cardsByDeck = allCards.groupBy { it.card.deckId }
            val logsByDeck = recentLogs.groupBy { it.deckId }

            decks.map { deck ->
                val deckCards = cardsByDeck[deck.id].orEmpty().map { it.toDomain() }
                var notStudied = 0
                var learning = 0
                var mastered = 0
                var dueLearning = 0
                var dueReview = 0
                var availableNew = 0

                for (cardWithStates in deckCards) {
                    when (cardWithStates.primaryBucket) {
                        CardLearningState.Bucket.NOT_STUDIED -> notStudied += 1
                        CardLearningState.Bucket.LEARNING -> learning += 1
                        CardLearningState.Bucket.MASTERED -> mastered += 1
                    }
                    for (state in cardWithStates.reviewStates) {
                        if (state.isSuspended) continue
                        when (state.snapshot.state) {
                            CardLearningState.NOT_STUDIED -> availableNew += 1
                            CardLearningState.LEARNING ->
                                if (state.snapshot.dueAtMillis <= nowMillis) dueLearning += 1
                            CardLearningState.REVIEW,
                            CardLearningState.MASTERED,
                            -> if (state.snapshot.dueAtMillis <= nowMillis) dueReview += 1
                        }
                    }
                }

                val deckLogs = logsByDeck[deck.id].orEmpty()
                var introducedToday = 0
                var reviewsDoneToday = 0
                var totalRecent = 0
                var successRecent = 0

                for (log in deckLogs) {
                    totalRecent += 1
                    if (log.ratingRaw != Rating.AGAIN.rawValue) {
                        successRecent += 1
                    }
                    if (log.timestampMillis >= startOfTodayMillis) {
                        when (log.stateBeforeRaw) {
                            CardLearningState.NOT_STUDIED.rawValue -> introducedToday += 1
                            CardLearningState.REVIEW.rawValue,
                            CardLearningState.MASTERED.rawValue,
                            -> reviewsDoneToday += 1
                        }
                    }
                }

                val scheduler = schedulers.schedulerOrDefault(SchedulerIdentifier(deck.schedulerType))
                val plan = DailyQueuePlan.compute(
                    dueLearning = dueLearning,
                    dueReview = dueReview,
                    notStudied = availableNew,
                    newLimit = deck.newCardsPerDayLimit,
                    introducedToday = introducedToday,
                    reviewLimit = deck.reviewsPerDayLimit,
                    reviewsDoneToday = reviewsDoneToday,
                    metersNewCards = scheduler.metersNewCards,
                )

                val retention = if (totalRecent > 0) {
                    successRecent.toDouble() / totalRecent.toDouble()
                } else {
                    null
                }

                DeckBreakdownStat(
                    deckId = deck.id,
                    deckName = deck.name,
                    totalCards = deckCards.size,
                    notStudied = notStudied,
                    learning = learning,
                    mastered = mastered,
                    dueToday = plan.total,
                    retentionRate = retention,
                )
            }
        }
    }

    override fun observeStreak(availableFreezes: Int): Flow<StreakSummary> =
        reviewLogDao.observeAllTimestamps().map { timestamps ->
            StreakCalculator.streaksFromTimestamps(
                reviewTimestampsMillis = timestamps,
                nowMillis = nowProvider(),
                zoneId = zoneIdProvider(),
                availableFreezes = availableFreezes,
            )
        }

    override suspend fun getRecentRatingDistribution(daysBack: Int): Map<Rating, Int> {
        val zone = zoneIdProvider()
        val cutoffMillis = Instant.ofEpochMilli(nowProvider())
            .atZone(zone)
            .toLocalDate()
            .minusDays(daysBack.coerceAtLeast(1).toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

        val logs = reviewLogDao.getSince(cutoffMillis)
        val counts = LinkedHashMap<Rating, Int>().apply {
            for (rating in Rating.entries) put(rating, 0)
        }
        for (log in logs) {
            val rating = Rating.fromRaw(log.ratingRaw) ?: continue
            counts[rating] = (counts[rating] ?: 0) + 1
        }
        return counts
    }

    suspend fun getRecentRetentionRate(daysBack: Int = 30): Double? {
        val distribution = getRecentRatingDistribution(daysBack)
        val total = distribution.values.sum()
        if (total == 0) return null
        val successes = total - (distribution[Rating.AGAIN] ?: 0)
        return successes.toDouble() / total.toDouble()
    }

    override suspend fun getAllReviewLogs(): List<ReviewLog> =
        reviewLogDao.getAllSorted().map { it.toDomain() }

    override suspend fun exportReviewLogsCsv(): String {
        val logs = getAllReviewLogs()
        val deckNamesById = deckDao.getAllDecks().associate { it.id to it.name }
        return ReviewLogCsvExporter.export(logs, deckNamesById)
    }
}
