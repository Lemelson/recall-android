package com.recall.android.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.glass.GlassElevation
import com.recall.android.designsystem.glass.LiquidGlassStyle
import com.recall.android.designsystem.glass.liquidGlassShadow
import com.recall.android.designsystem.glass.liquidGlassOverlay
import com.recall.android.designsystem.glass.liquidGlassSurface
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * Prominent accent-tinted Liquid Glass action button (e.g. "Study cards", "Create new deck").
 * Mirrors iOS `PrimaryActionButton` (`.buttonStyle(.glassProminent)`).
 */
@Composable
fun RecallPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    cornerRadius: Dp = RecallRadii.control,
) {
    val palette = LocalRecallColors.current
    val resolvedTint = tint ?: palette.accent
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !loading) 0.97f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "RecallPrimaryButtonScale",
    )

    val effectiveEnabled = enabled && !loading
    val glassTint = resolvedTint.copy(alpha = if (palette.isDark) 0.90f else 0.96f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (effectiveEnabled) 1f else 0.48f)
            .liquidGlassShadow(
                shape = shape,
                elevation = if (effectiveEnabled) GlassElevation.Raised else GlassElevation.Flat,
                // Jewel glow: the button casts its own colour
                color = resolvedTint.copy(alpha = if (palette.isDark) 0.42f else 0.36f),
            )
            .clip(shape)
            .liquidGlassOverlay(
                cornerRadius = cornerRadius,
                tintColor = glassTint,
                palette = palette,
                rimIntensity = 1.15f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                enabled = effectiveEnabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = palette.onAccent,
                strokeWidth = 2.2.dp,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(RecallSpacing.xs))
                }
                Text(
                    text = text,
                    style = RecallTypography.button,
                    color = palette.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Floating translucent Liquid Glass pill/control button (e.g. "Add cards", secondary actions).
 * Mirrors iOS `FloatingGlassButton` (`.buttonStyle(.glass)`).
 */
@Composable
fun RecallSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    enabled: Boolean = true,
    cornerRadius: Dp = RecallRadii.pill,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = RecallSpacing.xl,
        vertical = RecallSpacing.s,
    ),
) {
    val palette = LocalRecallColors.current
    val contentColor = tint ?: palette.textPrimary
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "RecallSecondaryButtonScale",
    )

    val style = remember(cornerRadius, tint, palette) {
        LiquidGlassStyle(
            cornerRadius = cornerRadius,
            frostRadius = 16.dp,
            refraction = 0.24f,
            curve = 0.30f,
            dispersion = 0.06f,
            tint = if (tint != null) {
                tint.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
            } else {
                palette.glassPillSurface
            },
            elevated = true,
        )
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .liquidGlassShadow(
                shape = shape,
                elevation = if (enabled) GlassElevation.Resting else GlassElevation.Flat,
            )
            .liquidGlassSurface(style = style, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = contentColor.copy(alpha = 0.18f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(RecallSpacing.xs))
        }
        Text(
            text = text,
            style = RecallTypography.button,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Circular Liquid Glass icon button (toolbar, close sheet, study controls).
 * Mirrors iOS `GlassIconButton` (44dp touch target, required TalkBack [contentDescription]).
 */
@Composable
fun RecallGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 44.dp,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalRecallColors.current
    val resolvedIconColor = when {
        tint != null -> tint
        selected -> palette.accent
        else -> palette.textPrimary
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.91f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "RecallGlassIconButtonScale",
    )

    val style = remember(selected, tint, palette) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.pill,
            frostRadius = 14.dp,
            refraction = 0.26f,
            curve = 0.32f,
            dispersion = 0.06f,
            tint = if (selected) {
                (tint ?: palette.accent).copy(alpha = if (palette.isDark) 0.28f else 0.16f)
            } else {
                palette.glassPillSurface
            },
            elevated = true,
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.40f)
            .liquidGlassShadow(
                shape = CircleShape,
                elevation = if (enabled) GlassElevation.Resting else GlassElevation.Flat,
            )
            .liquidGlassSurface(style = style, shape = CircleShape)
            .semantics {
                this.contentDescription = contentDescription
                if (selected) this.selected = true
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = resolvedIconColor.copy(alpha = 0.22f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedIconColor,
            modifier = Modifier.size((size.value * 0.46f).dp),
        )
    }
}

/**
 * Error-tinted Liquid Glass button for destructive confirmations (delete deck, reset progress, wipe data).
 */
@Composable
fun RecallDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
    cornerRadius: Dp = RecallRadii.control,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "RecallDestructiveButtonScale",
    )

    val containerTint = if (prominent) {
        palette.error.copy(alpha = if (palette.isDark) 0.88f else 0.92f)
    } else {
        palette.error.copy(alpha = if (palette.isDark) 0.20f else 0.13f)
    }
    val labelColor = if (prominent) Color.White else palette.error

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .liquidGlassShadow(
                shape = shape,
                elevation = when {
                    !enabled -> GlassElevation.Flat
                    prominent -> GlassElevation.Raised
                    else -> GlassElevation.Resting
                },
                color = palette.error.copy(alpha = if (prominent) 0.34f else 0.16f),
            )
            .clip(shape)
            .liquidGlassOverlay(
                cornerRadius = cornerRadius,
                tintColor = containerTint,
                palette = palette,
                rimIntensity = 1.05f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = palette.error.copy(alpha = 0.24f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(RecallSpacing.xs))
        }
        Text(
            text = text,
            style = RecallTypography.button,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
