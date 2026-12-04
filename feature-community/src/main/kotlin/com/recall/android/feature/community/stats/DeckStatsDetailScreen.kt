package com.recall.android.feature.community.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.adaptive.centeredGutter
import com.recall.android.designsystem.adaptive.rememberRecallScreenInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.DeckProgressBar
import com.recall.android.designsystem.components.DueCountChip
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.StateLegendItem
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.glass.RecallSectionHeader
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.DailyReviewCount
import com.recall.android.domain.model.ForecastDay
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.scheduling.IntervalFormatter
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.SchedulerIdentifier
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Per-deck statistics drill-down screen with 1:1 parity to iOS `DeckStatsDetailView.swift`:
 * mastery progress bar, due count, retention %, average ease / FSRS stability,
 * 16-week activity heatmap, 7-day due forecast, and 30-day answer breakdown.
 */
@Composable
fun DeckStatsDetailScreen(
    deckId: String,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    statsRepository: StatsRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val deck by remember(deckId) { deckRepository.observeDeck(deckId) }.collectAsState(initial = null)
    val cards by remember(deckId) { cardRepository.observeCards(deckId) }.collectAsState(initial = emptyList())
    var deckLogs by remember(deckId) { mutableStateOf<List<ReviewLog>>(emptyList()) }

    LaunchedEffect(deckId, cards.size) {
        deckLogs = runCatching { statsRepository.getAllReviewLogs() }
            .getOrDefault(emptyList())
            .filter { it.deckId == deckId }
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zoneId) }
    val nowMillis = remember(cards, deckLogs) { System.currentTimeMillis() }

    // 3-bucket card tally matching iOS `DeckBucketTally`
    val bucketCounts = remember(cards) {
        var notStudied = 0
        var learning = 0
        var mastered = 0
        for (item in cards) {
            when (item.primaryBucket) {
                CardLearningState.Bucket.NOT_STUDIED -> notStudied++
                CardLearningState.Bucket.LEARNING -> learning++
                CardLearningState.Bucket.MASTERED -> mastered++
            }
        }
        Triple(notStudied, learning, mastered)
    }

    // Active non-suspended review states for due forecast & memory metrics
    val activeStates = remember(cards) {
        cards.flatMap { it.reviewStates }.filter { !it.isSuspended }
    }

    val dueTodayCount = remember(activeStates, nowMillis) {
        activeStates.count { rs ->
            rs.snapshot.state != CardLearningState.NOT_STUDIED && rs.snapshot.dueAtMillis <= nowMillis
        }
    }

    // Average ease (SM-2) or stability in days (FSRS/FSRS-6) over studied states
    val memoryMetric = remember(activeStates, deck?.schedulerType) {
        val studied = activeStates.filter { it.snapshot.state != CardLearningState.NOT_STUDIED }
        val isFsrs = deck?.schedulerType == SchedulerIdentifier.FSRS ||
            deck?.schedulerType == SchedulerIdentifier.FSRS6
        if (studied.isEmpty()) {
            Triple(if (isFsrs) "Avg stability" else "Avg ease", "—", "Study cards to populate")
        } else {
            val stabilities = studied.mapNotNull { it.snapshot.schedulerState["stability"] ?: it.snapshot.schedulerState["s"] }
            if (isFsrs && stabilities.isNotEmpty()) {
                val avgStabilityDays = stabilities.average()
                val formatted = IntervalFormatter.short(avgStabilityDays * 86_400.0)
                Triple("Avg stability", formatted, "Memory half-life (FSRS)")
            } else {
                val avgEase = studied.map { it.snapshot.easeFactor }.average()
                val avgIntervalSec = studied.map { it.snapshot.intervalSeconds }.average()
                val intervalLabel = if (avgIntervalSec > 0) "Avg interval ${IntervalFormatter.short(avgIntervalSec)}" else "Ease factor"
                Triple("Avg ease", String.format(Locale.US, "%.2fx", avgEase), intervalLabel)
            }
        }
    }

    // 16-week daily review counts for this deck
    val dailyCounts = remember(deckLogs, today, zoneId) {
        val cutoffDay = today.minusWeeks(16)
        deckLogs
            .groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zoneId).toLocalDate() }
            .filterKeys { !it.isBefore(cutoffDay) }
            .map { (date, logsForDay) ->
                DailyReviewCount(
                    dayEpochDay = date.toEpochDay(),
                    count = logsForDay.size,
                    studyTimeMs = logsForDay.sumOf { it.responseTimeMs.toLong() },
                )
            }
    }

    // 7-day due forecast for this deck
    val forecastDays = remember(activeStates, today, zoneId) {
        val buckets = IntArray(7)
        for (rs in activeStates) {
            if (rs.snapshot.state == CardLearningState.NOT_STUDIED) continue
            val dueDate = Instant.ofEpochMilli(rs.snapshot.dueAtMillis).atZone(zoneId).toLocalDate()
            val offset = ChronoUnit.DAYS.between(today, dueDate).toInt().coerceAtLeast(0)
            if (offset < 7) buckets[offset] += 1
        }
        (0 until 7).map { offset ->
            ForecastDay(
                dayOffset = offset,
                dayEpochDay = today.plusDays(offset.toLong()).toEpochDay(),
                dueCount = buckets[offset],
            )
        }
    }

    // 30-day rating distribution & retention
    val recent30Distribution = remember(deckLogs, today, zoneId) {
        val cutoffMillis = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val recent = deckLogs.filter { it.timestampMillis >= cutoffMillis }
        Rating.entries.associateWith { rating -> recent.count { it.rating == rating } }
    }
    val recent30Total = remember(recent30Distribution) { recent30Distribution.values.sum() }
    val retentionPercent = remember(recent30Distribution, recent30Total) {
        if (recent30Total == 0) {
            null
        } else {
            val successes = recent30Total - (recent30Distribution[Rating.AGAIN] ?: 0)
            ((successes.toDouble() / recent30Total.toDouble()) * 100.0).roundToInt()
        }
    }

    val schedulerName = remember(deck?.schedulerType) {
        deck?.schedulerType?.let { id -> LearningAlgorithmCatalog.preset(id)?.title ?: id.rawValue }
    }

    LiquidGlassBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = deck?.name ?: "Deck stats",
                subtitle = schedulerName,
                navigationIcon = {
                    RecallGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                    )
                },
                actions = {
                    DueCountChip(count = dueTodayCount, label = "due")
                },
            )

            val windowSize = rememberRecallWindowSize()
            val screenInsets = rememberRecallScreenInsets(windowSize)
            val centering = centeredGutter(
                available = windowSize.width - screenInsets.start - screenInsets.end,
                maxWidth = windowSize.listMaxWidth,
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = screenInsets.start + centering,
                    end = screenInsets.end + centering,
                    top = RecallSpacing.m,
                    bottom = screenInsets.bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                // Card composition & mastery progress
                item(key = "composition") {
                    val total = cards.size
                    val masteredPct = if (total > 0) ((bucketCounts.third.toFloat() / total) * 100f).roundToInt() else 0
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        RecallSectionHeader(
                            title = "Mastery",
                            trailing = {
                                Text(
                                    text = "$masteredPct% · $total cards",
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                            },
                        )
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        DeckProgressBar(
                            notStudied = bucketCounts.first,
                            learning = bucketCounts.second,
                            mastered = bucketCounts.third,
                            height = 10.dp,
                        )
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StateLegendItem(
                                color = palette.notStudied,
                                count = bucketCounts.first,
                                title = "New",
                            )
                            StateLegendItem(
                                color = palette.learning,
                                count = bucketCounts.second,
                                title = "Learning",
                            )
                            StateLegendItem(
                                color = palette.mastered,
                                count = bucketCounts.third,
                                title = "Mastered",
                            )
                        }
                    }
                }

                // Memory KPIs: Retention, Avg Ease/Stability, All-time Reviews
                item(key = "kpis") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        DeckStatMetricCard(
                            title = "Retention",
                            value = retentionPercent?.let { "$it%" } ?: "—",
                            subtitle = "Last 30 days",
                            icon = Icons.Rounded.CheckCircle,
                            tint = palette.learning,
                            modifier = Modifier.weight(1f),
                        )
                        DeckStatMetricCard(
                            title = memoryMetric.first,
                            value = memoryMetric.second,
                            subtitle = memoryMetric.third,
                            icon = Icons.Rounded.Psychology,
                            tint = palette.accent,
                            modifier = Modifier.weight(1f),
                        )
                        DeckStatMetricCard(
                            title = "Reviews",
                            value = deckLogs.size.toString(),
                            subtitle = "All time",
                            icon = Icons.Rounded.History,
                            tint = palette.mastered,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 16-Week Activity Heatmap
                item(key = "activity") {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        RecallSectionHeader(title = "Activity")
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        if (deckLogs.isEmpty()) {
                            Text(
                                text = "No reviews in this deck yet — study it and the heatmap will fill in.",
                                style = RecallTypography.body,
                                color = palette.textSecondary,
                            )
                        } else {
                            ActivityHeatmapChart(dailyCounts = dailyCounts, weeks = 16, today = today)
                        }
                    }
                }

                // 7-Day Due Forecast
                item(key = "forecast") {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        RecallSectionHeader(title = "Upcoming reviews")
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        when {
                            deck?.isArchived == true -> {
                                Text(
                                    text = "This deck is archived — it isn't scheduled for study.",
                                    style = RecallTypography.body,
                                    color = palette.textSecondary,
                                )
                            }
                            forecastDays.all { it.dueCount == 0 } -> {
                                Text(
                                    text = "Nothing scheduled yet — study this deck and the forecast will fill in.",
                                    style = RecallTypography.body,
                                    color = palette.textSecondary,
                                )
                            }
                            else -> {
                                DueForecastChart(forecastDays = forecastDays)
                            }
                        }
                    }
                }

                // 30-Day Answer Breakdown
                item(key = "answers") {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        RecallSectionHeader(
                            title = "Answers · 30 days",
                            trailing = retentionPercent?.let { pct ->
                                {
                                    Text(
                                        text = "$pct% recalled",
                                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.learning,
                                    )
                                }
                            },
                        )
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        if (recent30Total == 0) {
                            Text(
                                text = "No reviews in the last 30 days.",
                                style = RecallTypography.body,
                                color = palette.textSecondary,
                            )
                        } else {
                            RatingBreakdownSection(distribution = recent30Distribution)
                            Spacer(modifier = Modifier.height(RecallSpacing.xs))
                            Text(
                                text = "${deckLogs.size} reviews all time in this deck",
                                style = RecallTypography.caption,
                                color = palette.textTertiary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckStatMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(RecallSpacing.s),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.height(18.dp),
            )
            Text(
                text = value,
                style = RecallTypography.statNumber,
                color = palette.textPrimary,
                maxLines = 1,
            )
            Text(
                text = title,
                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = RecallTypography.caption2,
                color = palette.textTertiary,
                maxLines = 1,
            )
        }
    }
}
