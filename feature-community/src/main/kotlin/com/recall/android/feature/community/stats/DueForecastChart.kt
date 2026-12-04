package com.recall.android.feature.community.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.ForecastDay
import com.recall.android.domain.model.Rating
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 7-day due forecast vertical bar chart drawn with Compose [Canvas],
 * showing due counts above each bar and weekday labels (`Today`, `Tue`, …) underneath.
 * 1:1 parity with iOS `ForecastBars`.
 */
@Composable
fun DueForecastChart(
    forecastDays: List<ForecastDay>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val sevenDays = remember(forecastDays) {
        if (forecastDays.size >= 7) {
            forecastDays.take(7)
        } else {
            val today = LocalDate.now()
            val byOffset = forecastDays.associateBy { it.dayOffset }
            (0 until 7).map { offset ->
                byOffset[offset] ?: ForecastDay(
                    dayOffset = offset,
                    dayEpochDay = today.plusDays(offset.toLong()).toEpochDay(),
                    dueCount = 0,
                )
            }
        }
    }

    val maxCount = remember(sevenDays) { max(sevenDays.maxOfOrNull { it.dueCount } ?: 0, 1) }
    val totalDue = remember(sevenDays) { sevenDays.sumOf { it.dueCount } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "7-day forecast: $totalDue reviews due across the next 7 days, ${sevenDays.firstOrNull()?.dueCount ?: 0} due today"
            },
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
    ) {
        // Count labels above bars
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            sevenDays.forEach { day ->
                Text(
                    text = if (day.dueCount > 0) day.dueCount.toString() else " ",
                    style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                    color = if (day.dayOffset == 0) palette.accent else palette.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Bars drawn cleanly on Compose Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
        ) {
            val count = sevenDays.size
            val gapPx = RecallSpacing.xs.toPx()
            val slotWidth = (size.width - gapPx * (count - 1)) / count
            val barWidth = (slotWidth * 0.68f).coerceAtLeast(10.dp.toPx())
            val minBarHeight = 5.dp.toPx()
            val maxBarHeight = size.height - 4.dp.toPx()
            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            // Subtle baseline
            drawLine(
                color = palette.separator,
                start = Offset(0f, size.height - 1.dp.toPx()),
                end = Offset(size.width, size.height - 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )

            sevenDays.forEachIndexed { index, day ->
                val fraction = if (day.dueCount > 0) day.dueCount.toFloat() / maxCount.toFloat() else 0f
                val barHeight = if (day.dueCount > 0) {
                    minBarHeight + (maxBarHeight - minBarHeight) * fraction
                } else {
                    minBarHeight
                }
                val slotStart = index * (slotWidth + gapPx)
                val left = slotStart + (slotWidth - barWidth) / 2f
                val top = size.height - barHeight - 2.dp.toPx()
                val barColor = when {
                    day.dueCount == 0 -> palette.surfaceElevated
                    index == 0 -> palette.accent
                    else -> palette.accent.copy(alpha = 0.48f)
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner,
                )
            }
        }

        // Day labels below bars
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            sevenDays.forEachIndexed { index, day ->
                val label = if (index == 0) {
                    "Today"
                } else {
                    day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                }
                Text(
                    text = label,
                    style = RecallTypography.caption2,
                    color = if (index == 0) palette.textPrimary else palette.textTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 30-day answer breakdown displaying a Canvas Retention % ring alongside the 4-rating
 * stacked bar (`Again`, `Hard`, `Good`, `Easy`) and per-rating counts/percentages.
 */
@Composable
fun RatingBreakdownSection(
    distribution: Map<Rating, Int>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val again = distribution[Rating.AGAIN] ?: 0
    val hard = distribution[Rating.HARD] ?: 0
    val good = distribution[Rating.GOOD] ?: 0
    val easy = distribution[Rating.EASY] ?: 0
    val total = again + hard + good + easy
    val retention = if (total > 0) (total - again).toFloat() / total.toFloat() else 0f
    val retentionPercent = (retention * 100f).roundToInt()

    val entries = remember(again, hard, good, easy, palette) {
        listOf(
            Triple(Rating.AGAIN, again, palette.rating.again),
            Triple(Rating.HARD, hard, palette.rating.hard),
            Triple(Rating.GOOD, good, palette.rating.good),
            Triple(Rating.EASY, easy, palette.rating.easy),
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Answer breakdown: $retentionPercent% recalled. $again again, $hard hard, $good good, $easy easy."
            },
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            // Retention circular ring drawn via Canvas
            Box(
                modifier = Modifier.size(68.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(68.dp)) {
                    val strokeWidth = 7.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    val topLeft = Offset(inset, inset)
                    drawArc(
                        color = palette.surfaceElevated,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                    if (total > 0) {
                        drawArc(
                            color = palette.learning,
                            startAngle = -90f,
                            sweepAngle = 360f * retention,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$retentionPercent%",
                        style = RecallTypography.subheadline.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "recalled",
                        style = RecallTypography.caption2,
                        color = palette.textTertiary,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                // Stacked horizontal proportion bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (total > 0) {
                        entries.forEach { (_, count, color) ->
                            if (count > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(count.toFloat())
                                        .height(10.dp)
                                        .background(color),
                                )
                            }
                        }
                    }
                }

                // 2×2 legend grid with counts & percentages
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        RatingLegendCell(
                            title = Rating.AGAIN.title,
                            count = again,
                            total = total,
                            color = palette.rating.again,
                            modifier = Modifier.weight(1f),
                        )
                        RatingLegendCell(
                            title = Rating.HARD.title,
                            count = hard,
                            total = total,
                            color = palette.rating.hard,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        RatingLegendCell(
                            title = Rating.GOOD.title,
                            count = good,
                            total = total,
                            color = palette.rating.good,
                            modifier = Modifier.weight(1f),
                        )
                        RatingLegendCell(
                            title = Rating.EASY.title,
                            count = easy,
                            total = total,
                            color = palette.rating.easy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingLegendCell(
    title: String,
    count: Int,
    total: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val pct = if (total > 0) ((count.toFloat() / total.toFloat()) * 100f).roundToInt() else 0
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = title,
            style = RecallTypography.caption,
            color = palette.textSecondary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = "$count ($pct%)",
            style = RecallTypography.caption.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
