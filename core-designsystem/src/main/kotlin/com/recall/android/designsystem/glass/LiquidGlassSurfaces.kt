package com.recall.android.designsystem.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * Full-screen adaptive canvas with subtle ambient aurora mesh orbs behind screens.
 *
 * Wraps the background layer with [recallLiquefiable] and provides [LocalLiquidState]
 * so all nested [LiquidGlassCard], [LiquidGlassPill], [LiquidGlassFloatingTabBar],
 * and [LiquidGlassTopBar] surfaces genuinely refract and glow in both Light and Dark themes.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    showAmbientAurora: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalRecallColors.current
    val liquidState = rememberRecallLiquidState()

    Box(modifier = modifier.fillMaxSize()) {
        // Liquefiable background canvas (base color + soft ambient aurora blobs)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .recallLiquefiable(liquidState),
        ) {
            if (showAmbientAurora) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w > 0f && h > 0f) {
                        // Top-left primary accent orb
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(palette.auroraPrimary, Color.Transparent),
                                center = Offset(w * 0.16f, h * 0.12f),
                                radius = w * 0.78f,
                            ),
                            radius = w * 0.78f,
                            center = Offset(w * 0.16f, h * 0.12f),
                        )
                        // Mid-right secondary violet orb
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(palette.auroraSecondary, Color.Transparent),
                                center = Offset(w * 0.88f, h * 0.36f),
                                radius = w * 0.70f,
                            ),
                            radius = w * 0.70f,
                            center = Offset(w * 0.88f, h * 0.36f),
                        )
                        // Bottom-center teal glow (gives the floating tab bar something lush to refract)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(palette.auroraTertiary, Color.Transparent),
                                center = Offset(w * 0.45f, h * 0.90f),
                                radius = w * 0.72f,
                            ),
                            radius = w * 0.72f,
                            center = Offset(w * 0.45f, h * 0.90f),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalLiquidState provides liquidState) {
            content()
        }
    }
}

/**
 * Translucent Liquid Glass card container with SDF bevel rim, backdrop refraction,
 * soft elevation shadow, and optional tactile spring press feedback when [onClick] is set.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = RecallRadii.card,
    tint: Color? = null,
    elevated: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(RecallSpacing.m),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "LiquidGlassCardScale",
    )

    val style = remember(cornerRadius, tint, elevated) {
        LiquidGlassStyle(
            cornerRadius = cornerRadius,
            frostRadius = if (elevated) 18.dp else 14.dp,
            refraction = if (elevated) 0.24f else 0.18f,
            curve = 0.26f,
            dispersion = if (elevated) 0.06f else 0.04f,
            tint = tint,
            elevated = elevated,
        )
    }

    val shadowElevation = if (elevated) 14.dp else 6.dp
    val clickableMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = palette.accent.copy(alpha = 0.20f)),
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
            .liquidGlassSurface(style = style, shape = shape)
            .then(clickableMod)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Opaque flat content card matching iOS `View.recallCard()` — ideal for long-form flashcard text
 * where maximum reading legibility beats glass translucency.
 */
@Composable
fun RecallFlatCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = RecallRadii.card,
    containerColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(RecallSpacing.m),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val bg = containerColor ?: palette.surface

    val clickableMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .then(clickableMod)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Full-capsule Liquid Glass pill container (badges, chips, floating filters, compact actions).
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = RecallSpacing.m,
        vertical = RecallSpacing.xs,
    ),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalRecallColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.96f else 1f,
        animationSpec = RecallMotion.tactilePressSpring(),
        label = "LiquidGlassPillScale",
    )

    val style = remember(tint) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.pill,
            frostRadius = 14.dp,
            refraction = 0.24f,
            curve = 0.30f,
            dispersion = 0.06f,
            tint = tint ?: palette.glassPillSurface,
            elevated = true,
        )
    }

    val clickableMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = palette.accent.copy(alpha = 0.22f)),
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
            .liquidGlassSurface(style = style, shape = CircleShape)
            .then(clickableMod)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * Descriptor for a destination inside [LiquidGlassFloatingTabBar].
 */
@Immutable
data class LiquidGlassTabItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val badgeCount: Int = 0,
)

/**
 * Signature iOS-26-style floating Liquid Glass capsule bottom bar with an animated sliding
 * glass lens indicator pill behind the selected tab.
 */
@Composable
fun LiquidGlassFloatingTabBar(
    items: List<LiquidGlassTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val palette = LocalRecallColors.current
    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)

    val outerStyle = remember(palette) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.pill,
            frostRadius = 20.dp,
            refraction = 0.28f,
            curve = 0.32f,
            dispersion = 0.07f,
            tint = palette.glassSurfaceElevated,
            elevated = true,
        )
    }

    val indicatorTint = if (palette.isDark) {
        palette.accent.copy(alpha = 0.24f)
    } else {
        palette.accent.copy(alpha = 0.14f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = palette.glassShadow,
                    spotColor = palette.glassShadow,
                )
                .liquidGlassSurface(style = outerStyle, shape = CircleShape)
                .padding(4.dp),
        ) {
            val slotWidth = maxWidth / items.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * safeSelectedIndex,
                animationSpec = RecallMotion.standardSpring(),
                label = "FloatingTabIndicatorOffset",
            )

            // Sliding inner Liquid Glass capsule indicator
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .liquidGlassOverlay(
                        cornerRadius = RecallRadii.pill,
                        tintColor = indicatorTint,
                        palette = palette,
                        rimIntensity = 1.2f,
                    ),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == safeSelectedIndex
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) palette.accent else palette.textSecondary,
                        label = "TabContentColor",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1.0f,
                        animationSpec = RecallMotion.tactilePressSpring(),
                        label = "TabIconScale",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.icon,
                                    contentDescription = item.label,
                                    tint = contentColor,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                )
                                if (item.badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 6.dp, y = (-3).dp)
                                            .size(8.dp)
                                            .background(palette.accent, CircleShape),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                style = RecallTypography.caption2,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating translucent Liquid Glass top bar with safe status bar insets, title,
 * optional subtitle, navigation icon, and trailing actions row.
 */
@Composable
fun LiquidGlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(
        topStart = 0.dp,
        topEnd = 0.dp,
        bottomStart = RecallRadii.card,
        bottomEnd = RecallRadii.card,
    )
    val style = remember(palette) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.card,
            frostRadius = 18.dp,
            refraction = 0.16f,
            curve = 0.22f,
            dispersion = 0.04f,
            tint = palette.glassSurfaceElevated,
            elevated = true,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
            .liquidGlassSurface(style = style, shape = shape)
            .statusBarsPadding()
            .padding(
                horizontal = RecallSpacing.m,
                vertical = RecallSpacing.s,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            if (navigationIcon != null) {
                navigationIcon()
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    style = if (subtitle != null) RecallTypography.sectionTitle else RecallTypography.screenTitle,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                content = actions,
            )
        }
    }
}

/**
 * Liquid Glass container for bottom sheets and modal drawers with top rounded corners,
 * frosted glass surface, and optional drag handle capsule.
 */
@Composable
fun LiquidGlassSheetContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = RecallRadii.sheet,
    showDragHandle: Boolean = true,
    tint: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(
        topStart = cornerRadius,
        topEnd = cornerRadius,
        bottomStart = 0.dp,
        bottomEnd = 0.dp,
    )
    val style = remember(cornerRadius, tint, palette) {
        LiquidGlassStyle(
            cornerRadius = cornerRadius,
            frostRadius = 22.dp,
            refraction = 0.18f,
            curve = 0.24f,
            dispersion = 0.05f,
            tint = tint ?: palette.glassSurfaceElevated,
            elevated = true,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = shape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
            .liquidGlassSurface(style = style, shape = shape)
            .navigationBarsPadding(),
    ) {
        if (showDragHandle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = RecallSpacing.xs, bottom = RecallSpacing.xxs),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .background(palette.textTertiary, CircleShape),
                )
            }
        }
        content()
    }
}

/**
 * Section header with optional trailing action — 1:1 parity with iOS `SectionHeader`.
 */
@Composable
fun RecallSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = RecallTypography.sectionTitle,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(RecallSpacing.s))
            trailing()
        }
    }
}
