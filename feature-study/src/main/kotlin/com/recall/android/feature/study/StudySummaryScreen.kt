package com.recall.android.feature.study

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.StreakFlameBadge
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.Rating
import kotlin.math.max

/**
 * Celebratory Liquid Glass summary screen shown at the end of a study session.
 * Displays reviewed count, accuracy/retention %, elapsed time, rating distribution bar,
 * streak flame badge, Undo last answer, Done, and Cram Again actions.
 */
@Composable
fun StudySummaryScreen(
    uiState: StudySessionUiState,
    onDone: () -> Unit,
    onCramAgain: () -> Unit,
    onUndoLast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val sealScale = remember { Animatable(0.65f) }
    LaunchedEffect(uiState.isFinished) {
        sealScale.animateTo(1f, animationSpec = RecallMotion.tactilePressSpring())
    }

    val durationText = remember(uiState.elapsedMillis) {
        formatSessionDuration(uiState.elapsedMillis)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = RecallSpacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(modifier = Modifier.height(RecallSpacing.l))

            // Celebratory completion seal
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .graphicsLayer {
                        scaleX = sealScale.value
                        scaleY = sealScale.value
                    }
                    .clip(CircleShape)
                    .background(palette.learning.copy(alpha = if (palette.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = palette.learning,
                    modifier = Modifier.size(48.dp),
                )
            }

            Spacer(modifier = Modifier.height(RecallSpacing.m))

            Text(
                text = "Session complete",
                style = RecallTypography.screenTitle,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(RecallSpacing.xxs))

            Text(
                text = uiState.sessionTitle,
                style = RecallTypography.body,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(RecallSpacing.m))

            // Streak flame badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                StreakFlameBadge(
                    streakDays = uiState.streakSummary.current,
                    isActiveToday = uiState.streakSummary.current > 0 || uiState.reviewedCount > 0,
                )
                if (uiState.learnedCount > 0) {
                    Text(
                        text = "· ${uiState.learnedCount} graduated",
                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.learning,
                    )
                }
            }

            Spacer(modifier = Modifier.height(RecallSpacing.l))

            // 3-metric Liquid Glass stat row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                SummaryStatCard(
                    value = uiState.reviewedCount.toString(),
                    label = "Reviewed",
                    color = palette.accent,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatCard(
                    value = "${uiState.accuracyPercent}%",
                    label = "Retention",
                    color = palette.learning,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatCard(
                    value = durationText,
                    label = "Time",
                    color = palette.mastered,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(RecallSpacing.m))

            // Rating distribution card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                elevated = true,
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                ) {
                    Text(
                        text = "Rating breakdown",
                        style = RecallTypography.subheadline,
                        color = palette.textPrimary,
                    )
                    RatingDistributionBar(ratingCounts = uiState.ratingCounts)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        RatingLegendChip(
                            label = "Again",
                            count = uiState.ratingCounts[Rating.AGAIN] ?: 0,
                            color = palette.rating.again,
                        )
                        RatingLegendChip(
                            label = "Hard",
                            count = uiState.ratingCounts[Rating.HARD] ?: 0,
                            color = palette.rating.hard,
                        )
                        RatingLegendChip(
                            label = "Good",
                            count = uiState.ratingCounts[Rating.GOOD] ?: 0,
                            color = palette.rating.good,
                        )
                        RatingLegendChip(
                            label = "Easy",
                            count = uiState.ratingCounts[Rating.EASY] ?: 0,
                            color = palette.rating.easy,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(RecallSpacing.l))
        }

        // Action buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = RecallSpacing.l),
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (uiState.canUndo) {
                RecallSecondaryButton(
                    text = "Undo last answer",
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    tint = palette.textSecondary,
                    onClick = onUndoLast,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                RecallSecondaryButton(
                    text = "Cram Again",
                    icon = Icons.Rounded.Replay,
                    tint = palette.accent,
                    onClick = onCramAgain,
                    modifier = Modifier.weight(1f),
                )
                RecallPrimaryButton(
                    text = "Done",
                    icon = Icons.Rounded.Check,
                    onClick = onDone,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = RecallSpacing.m, horizontal = RecallSpacing.xs),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    contentDescription = "$label: $value"
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
        ) {
            Text(
                text = value,
                style = RecallTypography.statNumber,
                color = color,
                maxLines = 1,
            )
            Text(
                text = label,
                style = RecallTypography.caption,
                color = palette.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RatingDistributionBar(
    ratingCounts: Map<Rating, Int>,
) {
    val palette = LocalRecallColors.current
    val again = (ratingCounts[Rating.AGAIN] ?: 0).coerceAtLeast(0)
    val hard = (ratingCounts[Rating.HARD] ?: 0).coerceAtLeast(0)
    val good = (ratingCounts[Rating.GOOD] ?: 0).coerceAtLeast(0)
    val easy = (ratingCounts[Rating.EASY] ?: 0).coerceAtLeast(0)
    val total = again + hard + good + easy

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(palette.surfaceElevated, CircleShape)
            .semantics {
                contentDescription = "Ratings: $again again, $hard hard, $good good, $easy easy"
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (total > 0) {
            if (again > 0) {
                Box(
                    modifier = Modifier
                        .weight(again.toFloat())
                        .fillMaxHeight()
                        .background(palette.rating.again),
                )
            }
            if (hard > 0) {
                Box(
                    modifier = Modifier
                        .weight(hard.toFloat())
                        .fillMaxHeight()
                        .background(palette.rating.hard),
                )
            }
            if (good > 0) {
                Box(
                    modifier = Modifier
                        .weight(good.toFloat())
                        .fillMaxHeight()
                        .background(palette.rating.good),
                )
            }
            if (easy > 0) {
                Box(
                    modifier = Modifier
                        .weight(easy.toFloat())
                        .fillMaxHeight()
                        .background(palette.rating.easy),
                )
            }
        }
    }
}

@Composable
private fun RatingLegendChip(
    label: String,
    count: Int,
    color: Color,
) {
    val palette = LocalRecallColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = "$count",
            style = RecallTypography.caption.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary,
        )
        Text(
            text = label,
            style = RecallTypography.caption2,
            color = palette.textSecondary,
        )
    }
}

internal fun formatSessionDuration(elapsedMillis: Long): String {
    val totalSeconds = max(0L, elapsedMillis / 1000L)
    return when {
        totalSeconds < 60L -> "${max(1L, totalSeconds)}s"
        totalSeconds < 3600L -> {
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            if (secs == 0L) "${mins}m" else "${mins}m ${secs}s"
        }
        else -> {
            val hours = totalSeconds / 3600L
            val mins = (totalSeconds % 3600L) / 60L
            "${hours}h ${mins}m"
        }
    }
}
