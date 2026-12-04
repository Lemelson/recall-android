package com.recall.android.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.glass.GlassElevation
import com.recall.android.designsystem.glass.LiquidGlassStyle
import com.recall.android.designsystem.glass.liquidGlassShadow
import com.recall.android.designsystem.glass.liquidGlassSurface
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * UI-level rating options mirroring Recall's 4-grade study bar (Again / Hard / Good / Easy).
 */
enum class RecallRating(val label: String) {
    AGAIN("Again"),
    HARD("Hard"),
    GOOD("Good"),
    EASY("Easy");

    fun color(palette: RecallPalette): Color = when (this) {
        AGAIN -> palette.rating.again
        HARD -> palette.rating.hard
        GOOD -> palette.rating.good
        EASY -> palette.rating.easy
    }
}

/**
 * 4-button Liquid Glass rating bar (`Again`, `Hard`, `Good`, `Easy`) displaying a live formatted
 * next-review interval preview above each label, with tactile spring press animation.
 */
@Composable
fun RecallRatingBar(
    againInterval: String,
    hardInterval: String,
    goodInterval: String,
    easyInterval: String,
    onAgain: () -> Unit,
    onHard: () -> Unit,
    onGood: () -> Unit,
    onEasy: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalRecallColors.current
    // Folded cover screen: tighter gaps so all four grades keep a full, unclipped label.
    val compact = rememberRecallWindowSize().isCompactCover

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else RecallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RecallRatingButton(
            label = RecallRating.AGAIN.label,
            intervalPreview = againInterval,
            accentColor = palette.rating.again,
            enabled = enabled,
            onClick = onAgain,
            modifier = Modifier.weight(1f),
        )
        RecallRatingButton(
            label = RecallRating.HARD.label,
            intervalPreview = hardInterval,
            accentColor = palette.rating.hard,
            enabled = enabled,
            onClick = onHard,
            modifier = Modifier.weight(1f),
        )
        RecallRatingButton(
            label = RecallRating.GOOD.label,
            intervalPreview = goodInterval,
            accentColor = palette.rating.good,
            enabled = enabled,
            onClick = onGood,
            modifier = Modifier.weight(1f),
        )
        RecallRatingButton(
            label = RecallRating.EASY.label,
            intervalPreview = easyInterval,
            accentColor = palette.rating.easy,
            enabled = enabled,
            onClick = onEasy,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Map-driven overload of [RecallRatingBar] for ViewModels emitting `Map<RecallRating, String>`.
 */
@Composable
fun RecallRatingBar(
    intervals: Map<RecallRating, String>,
    onRate: (RecallRating) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    RecallRatingBar(
        againInterval = intervals[RecallRating.AGAIN].orEmpty(),
        hardInterval = intervals[RecallRating.HARD].orEmpty(),
        goodInterval = intervals[RecallRating.GOOD].orEmpty(),
        easyInterval = intervals[RecallRating.EASY].orEmpty(),
        onAgain = { onRate(RecallRating.AGAIN) },
        onHard = { onRate(RecallRating.HARD) },
        onGood = { onRate(RecallRating.GOOD) },
        onEasy = { onRate(RecallRating.EASY) },
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * Individual Liquid Glass study rating button with interval preview above the rating label
 * and tactile spring compression on press.
 */
@Composable
fun RecallRatingButton(
    label: String,
    intervalPreview: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(RecallRadii.control)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.92f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "RatingButtonScale_$label",
    )

    val compact = rememberRecallWindowSize().isCompactCover
    val glassTint = accentColor.copy(alpha = if (palette.isDark) 0.26f else 0.15f)
    val style = remember(glassTint) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.control,
            frostRadius = 12.dp,
            refraction = 0.22f,
            curve = 0.28f,
            dispersion = 0.05f,
            tint = glassTint,
            elevated = true,
        )
    }

    val accessibilityText = if (intervalPreview.isNotBlank()) {
        "$label, next review in $intervalPreview"
    } else {
        label
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 58.dp else 64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .liquidGlassShadow(
                shape = shape,
                elevation = if (enabled) GlassElevation.Resting else GlassElevation.Flat,
                color = accentColor.copy(alpha = if (palette.isDark) 0.30f else 0.24f),
            )
            .liquidGlassSurface(style = style, shape = shape)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityText
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = accentColor.copy(alpha = 0.28f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (compact) 2.dp else RecallSpacing.xxs, vertical = RecallSpacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (intervalPreview.isNotBlank()) {
            Text(
                text = intervalPreview,
                style = RecallTypography.caption2,
                color = accentColor.copy(alpha = if (palette.isDark) 0.82f else 0.78f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
        Text(
            text = label,
            style = RecallTypography.subheadline.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 14.sp else 15.sp,
            ),
            color = accentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
