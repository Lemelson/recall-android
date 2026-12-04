package com.recall.android.feature.community.stats

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.DeckProgressBar
import com.recall.android.designsystem.components.DueCountChip
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.adaptive.rememberRecallScreenInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.glass.RecallSectionHeader
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.DeckBreakdownStat
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Progress / Statistics screen with 1:1 parity to iOS `StatsView.swift` plus Nibomo-inspired
 * Streak Freeze display:
 * - Hero streak card: Current streak, Longest streak, Streak Freezes available (+ frozen-today shield), Total reviews all-time
 * - Today's Reviews & Study Minutes quick tiles
 * - 16-Week Activity Heatmap ([ActivityHeatmapChart])
 * - 7-Day Due Forecast ([DueForecastChart])
 * - 30-Day Answer Breakdown ([RatingBreakdownSection]) with Retention % ring
 * - Per-Deck Breakdown list -> opens [DeckStatsDetailScreen] (either inline or via [onOpenDeckStats])
 * - Export Study History CSV button (calls [StatsRepository.exportReviewLogsCsv] and opens Android Share sheet)
 */
@Composable
fun StatsScreen(
    statsRepository: StatsRepository,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    settingsRepository: SettingsRepository,
    hapticsService: HapticsService? = null,
    onOpenDeckStats: ((String) -> Unit)? = null,
    onShareCsv: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var inlineSelectedDeckId by rememberSaveable { mutableStateOf<String?>(null) }

    // If caller didn't supply external navigation for deck drill-down, handle it seamlessly inline.
    if (onOpenDeckStats == null && inlineSelectedDeckId != null) {
        DeckStatsDetailScreen(
            deckId = inlineSelectedDeckId!!,
            deckRepository = deckRepository,
            cardRepository = cardRepository,
            statsRepository = statsRepository,
            onBack = { inlineSelectedDeckId = null },
            modifier = modifier,
        )
        return
    }

    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by settingsRepository.observeSettings().collectAsState(initial = UserSettings())
    val dailyCounts by remember { statsRepository.observeDailyReviewCounts(daysBack = 112) }
        .collectAsState(initial = emptyList())
    val forecastDays by remember { statsRepository.observeForecast(daysAhead = 7) }
        .collectAsState(initial = emptyList())
    val deckBreakdown by remember { statsRepository.observeDeckBreakdown() }
        .collectAsState(initial = emptyList())
    val streak by remember(settings.streakFreezesAvailable) {
        statsRepository.observeStreak(availableFreezes = settings.streakFreezesAvailable)
    }.collectAsState(initial = StreakSummary(current = 0, longest = 0))

    var ratingDistribution by remember { mutableStateOf<Map<Rating, Int>>(emptyMap()) }
    var allTimeReviews by remember { mutableIntStateOf(0) }
    var exportingCsv by remember { mutableStateOf(false) }

    LaunchedEffect(dailyCounts) {
        ratingDistribution = runCatching { statsRepository.getRecentRatingDistribution(daysBack = 30) }
            .getOrDefault(emptyMap())
        allTimeReviews = runCatching { statsRepository.getAllReviewLogs().size }
            .getOrElse { dailyCounts.sumOf { it.count } }
    }

    val today = remember { LocalDate.now() }
    val todayEntry = remember(dailyCounts, today) {
        dailyCounts.firstOrNull { it.date == today }
    }
    val reviewsToday = todayEntry?.count ?: 0
    val studyMinutesTodayDisplay = remember(reviewsToday, todayEntry) {
        val minutes = ((todayEntry?.studyTimeMs ?: 0L) / 60_000L).toInt()
        if (reviewsToday > 0 && minutes == 0) "<1" else minutes.toString()
    }

    val recentTotal = remember(ratingDistribution) { ratingDistribution.values.sum() }
    val retentionPercent = remember(ratingDistribution, recentTotal) {
        if (recentTotal == 0) {
            null
        } else {
            val successes = recentTotal - (ratingDistribution[Rating.AGAIN] ?: 0)
            ((successes.toDouble() / recentTotal.toDouble()) * 100.0).roundToInt()
        }
    }

    fun exportCsv() {
        if (exportingCsv || allTimeReviews == 0) return
        exportingCsv = true
        scope.launch {
            runCatching { statsRepository.exportReviewLogsCsv() }
                .onSuccess { csv ->
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                    if (onShareCsv != null) {
                        onShareCsv(csv)
                    } else {
                        launchCsvShareSheet(context, csv)
                    }
                }
                .onFailure { err ->
                    hapticsService?.notify(HapticsService.Notify.ERROR)
                    snackbarHostState.showSnackbar(err.message ?: "Couldn't export study history.")
                }
            exportingCsv = false
        }
    }

    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)

    // Sections are shared by the phone list and the unfolded two-column dashboard.
    val streakSection: @Composable () -> Unit = {
        HeroStreakCard(
            streak = streak,
            freezesAvailable = settings.streakFreezesAvailable,
            allTimeReviews = allTimeReviews,
        )
    }
    val todaySection: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            TodayStatTile(
                value = reviewsToday.toString(),
                label = "Reviews today",
                icon = Icons.Rounded.Style,
                tint = palette.accent,
                modifier = Modifier.weight(1f),
            )
            TodayStatTile(
                value = studyMinutesTodayDisplay,
                label = "Minutes today",
                icon = Icons.Rounded.Schedule,
                tint = palette.learning,
                modifier = Modifier.weight(1f),
            )
        }
    }
    val heatmapSection: @Composable () -> Unit = {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            RecallSectionHeader(
                title = "Activity",
                trailing = if (streak.longest > 0) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Best: ${streak.longest}d",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                            )
                        }
                    }
                } else {
                    null
                },
            )
            Spacer(modifier = Modifier.height(RecallSpacing.m))
            ActivityHeatmapChart(
                dailyCounts = dailyCounts,
                weeks = 16,
                today = today,
            )
        }
    }
    val forecastSection: @Composable () -> Unit = {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            RecallSectionHeader(title = "Upcoming reviews")
            Spacer(modifier = Modifier.height(RecallSpacing.m))
            if (forecastDays.isEmpty() || forecastDays.all { it.dueCount == 0 }) {
                Text(
                    text = "Nothing scheduled yet — study a deck and the forecast will fill in.",
                    style = RecallTypography.body,
                    color = palette.textSecondary,
                )
            } else {
                DueForecastChart(forecastDays = forecastDays)
            }
        }
    }
    val answersSection: @Composable () -> Unit = {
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
            Spacer(modifier = Modifier.height(RecallSpacing.m))
            if (recentTotal == 0) {
                Text(
                    text = "No reviews in the last 30 days.",
                    style = RecallTypography.body,
                    color = palette.textSecondary,
                )
            } else {
                RatingBreakdownSection(distribution = ratingDistribution)
                Spacer(modifier = Modifier.height(RecallSpacing.s))
                Text(
                    text = "$allTimeReviews reviews all time",
                    style = RecallTypography.caption,
                    color = palette.textTertiary,
                )
            }
        }
    }
    val deckBreakdownSection: @Composable () -> Unit = {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            RecallSectionHeader(title = "Decks")
            Spacer(modifier = Modifier.height(RecallSpacing.s))
            deckBreakdown.forEachIndexed { index, stat ->
                DeckBreakdownRow(
                    stat = stat,
                    onClick = {
                        hapticsService?.selection()
                        if (onOpenDeckStats != null) {
                            onOpenDeckStats(stat.deckId)
                        } else {
                            inlineSelectedDeckId = stat.deckId
                        }
                    },
                )
                if (index < deckBreakdown.lastIndex) {
                    HorizontalDivider(
                        color = palette.separator,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = RecallSpacing.xs),
                    )
                }
            }
        }
    }
    val exportSection: @Composable () -> Unit = {
        Box(modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(), contentAlignment = Alignment.Center) {
        RecallSecondaryButton(
            text = if (exportingCsv) "Exporting CSV…" else "Export study history CSV",
            icon = Icons.Rounded.FileDownload,
            tint = palette.accent,
            enabled = allTimeReviews > 0 && !exportingCsv,
            onClick = ::exportCsv,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
        )
        }
    }

    LiquidGlassBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                LiquidGlassTopBar(
                    title = "Progress",
                    subtitle = if (allTimeReviews > 0) "$allTimeReviews reviews all time" else "Your study insights",
                    actions = {
                        RecallGlassIconButton(
                            icon = Icons.Rounded.FileDownload,
                            contentDescription = "Export study history CSV",
                            enabled = allTimeReviews > 0 && !exportingCsv,
                            onClick = ::exportCsv,
                        )
                    },
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = screenInsets.start,
                        end = screenInsets.end,
                        top = RecallSpacing.m,
                        bottom = screenInsets.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                ) {
                    if (allTimeReviews == 0 && dailyCounts.isEmpty()) {
                        item(key = "first_run_nudge") {
                            FirstRunNudgeCard()
                        }
                    }

                    if (windowSize.isUnfolded) {
                        // Unfolded dashboard: momentum on the left, outlook on the right.
                        item(key = "dashboard") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                                ) {
                                    streakSection()
                                    todaySection()
                                    heatmapSection()
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                                ) {
                                    forecastSection()
                                    answersSection()
                                }
                            }
                        }
                    } else {
                        item(key = "hero_streak_card") { streakSection() }
                        item(key = "today_tiles") { todaySection() }
                        item(key = "heatmap") { heatmapSection() }
                        item(key = "forecast") { forecastSection() }
                        item(key = "answers") { answersSection() }
                    }

                    if (deckBreakdown.isNotEmpty()) {
                        item(key = "decks_breakdown") { deckBreakdownSection() }
                    }

                    item(key = "export_csv") { exportSection() }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = screenInsets.floatingBottom,
                        start = screenInsets.start,
                        end = screenInsets.end,
                    ),
            )
        }
    }
}

@Composable
private fun FirstRunNudgeCard() {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevated = true,
        contentPadding = PaddingValues(RecallSpacing.l),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Your progress starts here",
                style = RecallTypography.sectionTitle,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Study a deck and your streak, activity and recall stats will appear on this screen.",
                style = RecallTypography.body,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HeroStreakCard(
    streak: StreakSummary,
    freezesAvailable: Int,
    allTimeReviews: Int,
) {
    val palette = LocalRecallColors.current
    val freezeCyan = if (palette.isDark) Color(0xFF56CCF2) else Color(0xFF0E94C4)
    val flameColor = if (streak.current > 0) palette.rating.hard else palette.textTertiary

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevated = true,
        tint = if (streak.isFrozenToday) {
            freezeCyan.copy(alpha = if (palette.isDark) 0.18f else 0.10f)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(flameColor.copy(alpha = if (palette.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = flameColor,
                    modifier = Modifier.size(32.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${streak.current}",
                    style = RecallTypography.screenTitle.copy(fontFeatureSettings = "tnum"),
                    color = palette.textPrimary,
                )
                Text(
                    text = if (streak.current == 1) "day current streak" else "days current streak",
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                )
            }

            if (streak.isFrozenToday) {
                LiquidGlassPill(
                    tint = freezeCyan.copy(alpha = if (palette.isDark) 0.26f else 0.16f),
                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AcUnit,
                        contentDescription = null,
                        tint = freezeCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Frozen",
                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = freezeCyan,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(RecallSpacing.m))
        HorizontalDivider(color = palette.separator, thickness = 1.dp)
        Spacer(modifier = Modifier.height(RecallSpacing.s))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HeroMiniMetric(
                value = "${streak.longest}d",
                label = "Longest",
                icon = Icons.Rounded.EmojiEvents,
                tint = palette.warning,
                modifier = Modifier.weight(1f),
            )
            HeroMiniMetric(
                value = "$freezesAvailable",
                label = if (freezesAvailable == 1) "Freeze" else "Freezes",
                icon = Icons.Rounded.Shield,
                tint = freezeCyan,
                modifier = Modifier.weight(1f),
            )
            HeroMiniMetric(
                value = "$allTimeReviews",
                label = "All-time",
                icon = Icons.Rounded.History,
                tint = palette.accent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroMiniMetric(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = value,
                style = RecallTypography.cardTitle.copy(fontFeatureSettings = "tnum"),
                color = palette.textPrimary,
                maxLines = 1,
            )
        }
        Text(
            text = label,
            style = RecallTypography.caption2,
            color = palette.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun TodayStatTile(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
        contentPadding = PaddingValues(RecallSpacing.m),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            Column {
                Text(
                    text = value,
                    style = RecallTypography.statNumber,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DeckBreakdownRow(
    stat: DeckBreakdownStat,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = RecallSpacing.xs)
            .semantics(mergeDescendants = true) {
                contentDescription = "${stat.deckName}, ${stat.totalCards} cards: ${stat.mastered} mastered, ${stat.learning} learning, ${stat.notStudied} not studied, ${stat.dueToday} due"
            },
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            Text(
                text = stat.deckName,
                style = RecallTypography.cardTitle,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (stat.dueToday > 0) {
                DueCountChip(count = stat.dueToday, label = "due")
            }
            Text(
                text = "${stat.totalCards} cards",
                style = RecallTypography.caption,
                color = palette.textSecondary,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        DeckProgressBar(
            notStudied = stat.notStudied,
            learning = stat.learning,
            mastered = stat.mastered,
        )
        stat.retentionRate?.let { rate ->
            val pct = (rate * 100.0).roundToInt()
            Text(
                text = "$pct% retention · ${stat.mastered} mastered",
                style = RecallTypography.caption2,
                color = palette.textTertiary,
            )
        }
    }
}

internal fun launchCsvShareSheet(context: Context, csvContent: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, "Recall study history.csv")
        putExtra(Intent.EXTRA_TEXT, csvContent)
    }
    val chooser = Intent.createChooser(sendIntent, "Export study history CSV").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}
