package com.recall.android.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * UI representation of the 3 card learning buckets matching iOS `CardLearningState.Bucket`.
 */
enum class CardLearningBucket(
    val title: String,
    val icon: ImageVector,
) {
    NOT_STUDIED("Not studied", Icons.Rounded.AddBox),
    LEARNING("Learning", Icons.Rounded.Schedule),
    MASTERED("Mastered", Icons.Rounded.School);

    fun color(palette: RecallPalette): Color = when (this) {
        NOT_STUDIED -> palette.notStudied
        LEARNING -> palette.learning
        MASTERED -> palette.mastered
    }
}

/**
 * Deck / catalog identity tile: an emoji or initial on a jewel-tinted squircle.
 *
 * - soft (default): translucent accent wash with a hairline accent edge — for the user's decks
 * - [solid]: saturated accent gradient with a top specular edge — for catalog / starter tiles
 */
@Composable
fun RecallDeckBadge(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    solid: Boolean = false,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(size * 0.30f)
    val fill = if (solid) {
        Brush.linearGradient(
            colors = listOf(
                lerp(accentColor, Color.White, 0.16f),
                accentColor,
                lerp(accentColor, Color.Black, 0.14f),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = if (palette.isDark) 0.34f else 0.20f),
                accentColor.copy(alpha = if (palette.isDark) 0.16f else 0.09f),
            ),
        )
    }
    val edge = if (solid) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.46f), Color.White.copy(alpha = 0.04f)))
    } else {
        Brush.verticalGradient(
            listOf(
                accentColor.copy(alpha = if (palette.isDark) 0.52f else 0.30f),
                accentColor.copy(alpha = if (palette.isDark) 0.14f else 0.10f),
            ),
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) {
        // Emoji / multi-codepoint glyphs render a touch larger than a single initial
        val isGlyph = label.length > 1
        Text(
            text = label,
            style = RecallTypography.sectionTitle.copy(
                fontSize = (size.value * if (isGlyph) 0.48f else 0.42f).sp,
                lineHeight = (size.value * 0.62f).sp,
                fontWeight = FontWeight.Bold,
            ),
            color = if (solid) Color.White else accentColor,
            maxLines = 1,
        )
    }
}

/**
 * 3-segment deck mastery progress bar (`mastered` / `learning` / `notStudied`),
 * matching iOS `DeckProgressBar` 1:1.
 */
@Composable
fun DeckProgressBar(
    notStudied: Int,
    learning: Int,
    mastered: Int,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val palette = LocalRecallColors.current
    val safeMastered = mastered.coerceAtLeast(0)
    val safeLearning = learning.coerceAtLeast(0)
    val safeNotStudied = notStudied.coerceAtLeast(0)
    val total = safeMastered + safeLearning + safeNotStudied

    val a11yDescription =
        "$safeMastered mastered, $safeLearning learning, $safeNotStudied not studied"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(palette.textTertiary.copy(alpha = if (palette.isDark) 0.22f else 0.16f), CircleShape)
            .semantics { contentDescription = a11yDescription },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (total > 0) {
            if (safeMastered > 0) {
                Box(
                    modifier = Modifier
                        .weight(safeMastered.toFloat())
                        .fillMaxHeight()
                        .background(palette.mastered, CircleShape),
                )
            }
            if (safeLearning > 0) {
                Box(
                    modifier = Modifier
                        .weight(safeLearning.toFloat())
                        .fillMaxHeight()
                        .background(palette.learning, CircleShape),
                )
            }
            if (safeNotStudied > 0) {
                Box(
                    modifier = Modifier
                        .weight(safeNotStudied.toFloat())
                        .fillMaxHeight()
                        .background(palette.notStudied.copy(alpha = 0.55f), CircleShape),
                )
            }
        }
    }
}

/**
 * Compact Liquid Glass pill displaying a card's learning state bucket (and optional count).
 */
@Composable
fun CardStatePill(
    bucket: CardLearningBucket,
    modifier: Modifier = Modifier,
    count: Int? = null,
) {
    val palette = LocalRecallColors.current
    val label = if (count != null) "${bucket.title} · $count" else bucket.title
    CardStatePill(
        label = label,
        color = bucket.color(palette),
        icon = bucket.icon,
        modifier = modifier,
    )
}

/**
 * Custom-colored compact Liquid Glass pill for card or deck states (e.g. "New", "Suspended", "Due").
 */
@Composable
fun CardStatePill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val palette = LocalRecallColors.current
    val pillTint = color.copy(alpha = if (palette.isDark) 0.22f else 0.13f)

    LiquidGlassPill(
        modifier = modifier,
        tint = pillTint,
        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(RecallSpacing.xxs))
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = RecallTypography.caption,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Legend row item (colored dot + count + title) matching iOS `StateLegendItem`.
 */
@Composable
fun StateLegendItem(
    color: Color,
    count: Int,
    title: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, CircleShape),
        )
        Text(
            text = count.toString(),
            style = RecallTypography.caption,
            color = palette.textPrimary,
        )
        Text(
            text = title,
            style = RecallTypography.caption,
            color = palette.textSecondary,
        )
    }
}

/**
 * Compact stat column (icon + numeric value + caption) matching iOS `StatColumn`.
 */
@Composable
fun StatColumn(
    value: Int,
    title: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$title: $value"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = value.toString(),
                style = RecallTypography.statNumber,
                color = palette.textPrimary,
            )
        }
        Text(
            text = title,
            style = RecallTypography.caption,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Glowing flame badge displaying the learner's current daily review streak inside a Liquid Glass pill.
 */
@Composable
fun StreakFlameBadge(
    streakDays: Int,
    modifier: Modifier = Modifier,
    isActiveToday: Boolean = streakDays > 0,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalRecallColors.current
    val flameColor = if (isActiveToday && streakDays > 0) {
        palette.rating.hard
    } else {
        palette.textTertiary
    }
    val tint = if (isActiveToday && streakDays > 0) {
        flameColor.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
    } else {
        palette.glassPillSurface
    }
    val dayWord = if (streakDays == 1) "day" else "days"

    LiquidGlassPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$streakDays $dayWord streak"
        },
        tint = tint,
        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
        onClick = onClick,
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint = flameColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(RecallSpacing.xxs))
        Text(
            text = streakDays.toString(),
            style = RecallTypography.subheadline.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = if (isActiveToday && streakDays > 0) flameColor else palette.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Centered Liquid Glass card for empty decks, zero search results, or finished study queues.
 */
@Composable
fun EmptyStateGlassCard(
    title: String,
    message: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalRecallColors.current

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        elevated = true,
        contentPadding = PaddingValues(RecallSpacing.xl),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(
                        brush = Brush.linearGradient(
                            listOf(
                                palette.accent.copy(alpha = if (palette.isDark) 0.32f else 0.18f),
                                palette.accent.copy(alpha = if (palette.isDark) 0.12f else 0.07f),
                            ),
                        ),
                        shape = CircleShape,
                    )
                    .border(
                        1.dp,
                        palette.accent.copy(alpha = if (palette.isDark) 0.36f else 0.22f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(28.dp),
                )
            }

            Spacer(modifier = Modifier.height(RecallSpacing.m))

            Text(
                text = title,
                style = RecallTypography.sectionTitle,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(RecallSpacing.xs))

            Text(
                text = message,
                style = RecallTypography.body,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )

            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(RecallSpacing.l))
                RecallPrimaryButton(
                    text = actionLabel,
                    onClick = onAction,
                )
            }
        }
    }
}

/**
 * Compact tabular chip displaying how many cards are due for review.
 */
@Composable
fun DueCountChip(
    count: Int,
    modifier: Modifier = Modifier,
    label: String? = "due",
    accentColor: Color? = null,
) {
    val palette = LocalRecallColors.current
    val hasDue = count > 0
    val resolvedAccent = accentColor ?: palette.accent
    val fgColor = if (hasDue) resolvedAccent else palette.textSecondary
    val tint = if (hasDue) {
        resolvedAccent.copy(alpha = if (palette.isDark) 0.22f else 0.13f)
    } else {
        palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.72f else 0.85f)
    }

    LiquidGlassPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = if (label != null) "$count $label" else "$count due"
        },
        tint = tint,
        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
    ) {
        Text(
            text = count.toString(),
            style = RecallTypography.caption.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = fgColor,
            maxLines = 1,
        )
        if (!label.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = RecallTypography.caption,
                color = fgColor.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
