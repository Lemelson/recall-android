package com.recall.android.feature.community.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.DailyReviewCount
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * 16-week study activity heatmap drawn cleanly with Compose [Canvas],
 * matching iOS `ActivityHeatmap` 1:1:
 * - Month labels across the top aligned to the week column where the month changes
 * - 16 columns (weeks) × 7 rows (Monday..Sunday) of crisp rounded tiles
 * - Future days in the current week omitted cleanly
 * - Intensity legend (`Less … More`) underneath on the right
 */
@Composable
fun ActivityHeatmapChart(
    dailyCounts: List<DailyReviewCount>,
    modifier: Modifier = Modifier,
    weeks: Int = 16,
    today: LocalDate = LocalDate.now(),
) {
    val palette = LocalRecallColors.current
    val safeWeeks = weeks.coerceAtLeast(1)

    val countsByDate = remember(dailyCounts) {
        dailyCounts.associate { it.date to it.count }
    }

    val weekStarts = remember(today, safeWeeks) {
        val currentWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ((safeWeeks - 1) downTo 0).map { offset ->
            currentWeekStart.minusWeeks(offset.toLong())
        }
    }

    val monthLabels = remember(weekStarts) {
        buildList {
            for (index in 1 until weekStarts.size) {
                val month = weekStarts[index].month
                val previous = weekStarts[index - 1].month
                if (month != previous) {
                    add(index to month.getDisplayName(TextStyle.SHORT, Locale.getDefault()))
                }
            }
        }
    }

    val a11ySummary = remember(countsByDate, safeWeeks) {
        val total = countsByDate.values.sum()
        val activeDays = countsByDate.values.count { it > 0 }
        "Activity over the last $safeWeeks weeks: $total reviews across $activeDays active day${if (activeDays == 1) "" else "s"}"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = a11ySummary
            },
    ) {
        val gap: Dp = 3.dp
        val maxAvailable = maxWidth
        // Adapt tile size cleanly to available card width, capped near iOS's 14dp crisp tiles
        val cellSize: Dp = remember(maxAvailable, safeWeeks) {
            val totalGap = gap * (safeWeeks - 1)
            val computed = (maxAvailable - totalGap) / safeWeeks
            computed.coerceIn(10.dp, 18.dp)
        }
        val gridWidth: Dp = cellSize * safeWeeks + gap * (safeWeeks - 1)
        val gridHeight: Dp = cellSize * 7 + gap * 6

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Month labels row aligned to week columns
            Box(
                modifier = Modifier
                    .width(gridWidth)
                    .height(16.dp),
            ) {
                monthLabels.forEach { (colIndex, label) ->
                    val xOffset = (cellSize + gap) * colIndex
                    Text(
                        text = label,
                        style = RecallTypography.caption2,
                        color = palette.textTertiary,
                        maxLines = 1,
                        modifier = Modifier.offset(x = xOffset),
                    )
                }
            }

            // Heatmap tiles grid drawn on Compose Canvas
            Canvas(
                modifier = Modifier
                    .width(gridWidth)
                    .height(gridHeight),
            ) {
                val cellPx = cellSize.toPx()
                val gapPx = gap.toPx()
                val cornerPx = 3.dp.toPx()
                val tileSize = Size(cellPx, cellPx)
                val corner = CornerRadius(cornerPx, cornerPx)

                weekStarts.forEachIndexed { colIndex, weekStart ->
                    val left = colIndex * (cellPx + gapPx)
                    for (dayOffset in 0 until 7) {
                        val day = weekStart.plusDays(dayOffset.toLong())
                        if (day.isAfter(today)) continue
                        val count = countsByDate[day] ?: 0
                        val top = dayOffset * (cellPx + gapPx)
                        drawRoundRect(
                            color = heatmapTileColor(count, palette),
                            topLeft = Offset(left, top),
                            size = tileSize,
                            cornerRadius = corner,
                        )
                    }
                }
            }

            // Intensity legend: Less [][][][] More
            Row(
                modifier = Modifier.width(gridWidth),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Less",
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
                Spacer(modifier = Modifier.width(RecallSpacing.xxs))
                val samples = remember { listOf(0, 1, 5, 15) }
                samples.forEachIndexed { idx, sampleCount ->
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(heatmapTileColor(sampleCount, palette)),
                    )
                    if (idx < samples.lastIndex) {
                        Spacer(modifier = Modifier.width(gap))
                    }
                }
                Spacer(modifier = Modifier.width(RecallSpacing.xxs))
                Text(
                    text = "More",
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
            }
        }
    }
}

private fun heatmapTileColor(count: Int, palette: RecallPalette): Color = when {
    count <= 0 -> palette.surfaceElevated
    count <= 4 -> palette.learning.copy(alpha = 0.35f)
    count <= 14 -> palette.learning.copy(alpha = 0.65f)
    else -> palette.learning
}
