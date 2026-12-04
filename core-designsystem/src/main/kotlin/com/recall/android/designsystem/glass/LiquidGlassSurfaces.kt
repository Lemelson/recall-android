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
import androidx.compose.foundation.layout.widthIn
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
import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.adaptive.LocalRecallChromeInsets
import com.recall.android.designsystem.adaptive.RecallChromeDefaults
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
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
        // Liquefiable canvas: vertical base gradient + soft ambient aurora lighting
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(palette.backgroundTop, palette.background)),
                )
                .recallLiquefiable(liquidState),
        ) {
            if (showAmbientAurora) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w > 0f && h > 0f) {
                        // Orbs scale with the shorter side so wide (unfolded) canvases stay lit
                        // edge to edge instead of leaving a flat right half.
                        val unit = maxOf(w, h * 0.62f)
                        drawAuroraOrb(palette.auroraPrimary, Offset(w * 0.16f, h * 0.10f), unit * 0.86f)
                        drawAuroraOrb(palette.auroraSecondary, Offset(w * 0.92f, h * 0.38f), unit * 0.78f)
                        drawAuroraOrb(palette.auroraTertiary, Offset(w * 0.42f, h * 0.94f), unit * 0.80f)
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
 * One ambient light source. Eased colour stops approximate a gaussian falloff, so the orb reads
 * as diffuse light with no visible disc edge.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAuroraOrb(
    color: Color,
    center: Offset,
    radius: Float,
) {
    if (color.alpha <= 0f || radius <= 0f) return
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to color,
                0.38f to color.copy(alpha = color.alpha * 0.56f),
                0.72f to color.copy(alpha = color.alpha * 0.18f),
                1.00f to color.copy(alpha = 0f),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * Glass elevation hierarchy. Each level pairs a tight contact shadow (crisp separation from the
 * canvas) with a wide ambient shadow (depth), both drawn only *outside* the shape.
 */
enum class GlassElevation(
    internal val contactBlur: Dp,
    internal val contactOffset: Dp,
    internal val contactStrength: Float,
    internal val ambientBlur: Dp,
    internal val ambientOffset: Dp,
    internal val ambientStrength: Float,
    internal val legacyElevation: Dp,
) {
    /** No shadow: glass nested inside other glass. */
    Flat(0.dp, 0.dp, 0f, 0.dp, 0.dp, 0f, 0.dp),

    /** Content cards resting on the canvas. */
    Resting(2.dp, 1.dp, 0.55f, 14.dp, 6.dp, 0.55f, 4.dp),

    /** Hero cards, pills, buttons, top bars. */
    Raised(3.dp, 1.dp, 0.65f, 22.dp, 10.dp, 0.75f, 8.dp),

    /** Navigation capsule, rail, sheets: the top of the stack. */
    Floating(4.dp, 2.dp, 0.75f, 34.dp, 16.dp, 1.0f, 16.dp),
}

/**
 * Soft GPU-accelerated drop shadow for translucent glass.
 *
 * Uses native RenderNode elevation with tinted ambient/spot shadow colors so rendering stays
 * 100% hardware-accelerated (no CPU `BlurMaskFilter` / `ClipOp.Difference` stalls inside nested
 * `GraphicsLayer` captures).
 */
fun Modifier.liquidGlassShadow(
    shape: Shape,
    elevation: GlassElevation = GlassElevation.Resting,
    color: Color? = null,
): Modifier = composed {
    if (elevation == GlassElevation.Flat) return@composed this
    val palette = LocalRecallColors.current
    val baseShadow = color ?: palette.glassShadow
    if (baseShadow.alpha <= 0f) return@composed this

    val shadowAlpha = if (palette.isDark) {
        (baseShadow.alpha * elevation.ambientStrength * 0.72f).coerceIn(0.08f, 0.55f)
    } else {
        (baseShadow.alpha * elevation.ambientStrength * 0.55f).coerceIn(0.04f, 0.24f)
    }
    val tinted = baseShadow.copy(alpha = shadowAlpha)

    this.shadow(
        elevation = elevation.legacyElevation,
        shape = shape,
        clip = false,
        ambientColor = tinted,
        spotColor = tinted,
    )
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
            frostRadius = if (elevated) 16.dp else 12.dp,
            refraction = if (elevated) 0.24f else 0.18f,
            curve = 0.26f,
            dispersion = if (elevated) 0.06f else 0.04f,
            tint = tint,
            elevated = elevated,
        )
    }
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
            .liquidGlassShadow(
                shape = shape,
                elevation = if (elevated) GlassElevation.Raised else GlassElevation.Resting,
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
            .liquidGlassShadow(shape = shape, elevation = GlassElevation.Resting)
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

    val style = remember(tint, palette) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.pill,
            frostRadius = 12.dp,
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
            .liquidGlassShadow(
                shape = CircleShape,
                // Interactive pills lift off the surface; passive badges stay nearly flush.
                elevation = if (onClick != null) GlassElevation.Resting else GlassElevation.Flat,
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
 * Signature floating Liquid Glass capsule bottom bar with an animated sliding glass lens
 * indicator behind the selected tab. Used on phones and the folded cover screen.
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
    val outerStyle = rememberNavigationGlassStyle()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = RecallSpacing.m,
                end = RecallSpacing.m,
                top = RecallSpacing.xs,
                bottom = RecallChromeDefaults.TabBarBottomMargin,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(RecallChromeDefaults.TabBarHeight)
                .liquidGlassShadow(shape = CircleShape, elevation = GlassElevation.Floating)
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
                        tintColor = navigationIndicatorTint(),
                        palette = palette,
                        rimIntensity = 1.2f,
                    ),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    NavigationGlassItem(
                        item = item,
                        isSelected = index == safeSelectedIndex,
                        onClick = { onSelect(index) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/**
 * Floating vertical Liquid Glass navigation rail for wide canvases (unfolded foldables, small
 * tablets). Same material, items and sliding lens indicator as [LiquidGlassFloatingTabBar],
 * docked to the leading edge and vertically centred where a thumb naturally rests.
 */
@Composable
fun LiquidGlassNavigationRail(
    items: List<LiquidGlassTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val palette = LocalRecallColors.current
    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val outerStyle = rememberNavigationGlassStyle()
    val railShape = RoundedCornerShape(RecallRadii.sheet)
    // Short windows (landscape, split-screen) get a denser rail so it never outgrows the screen
    val slotHeight = if (rememberRecallWindowSize().height < 440.dp) 54.dp else 68.dp

    Box(
        modifier = modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = RecallChromeDefaults.RailStartMargin, top = RecallSpacing.m, bottom = RecallSpacing.m),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .width(RecallChromeDefaults.RailWidth)
                .height(slotHeight * items.size + 12.dp)
                .liquidGlassShadow(shape = railShape, elevation = GlassElevation.Floating)
                .liquidGlassSurface(
                    style = outerStyle.copy(cornerRadius = RecallRadii.sheet),
                    shape = railShape,
                )
                .padding(6.dp),
        ) {
            val indicatorOffset by animateDpAsState(
                targetValue = slotHeight * safeSelectedIndex,
                animationSpec = RecallMotion.standardSpring(),
                label = "NavigationRailIndicatorOffset",
            )
            val indicatorShape = RoundedCornerShape(RecallRadii.sheet - 6.dp)

            Box(
                modifier = Modifier
                    .offset(y = indicatorOffset)
                    .fillMaxWidth()
                    .height(slotHeight)
                    .clip(indicatorShape)
                    .liquidGlassOverlay(
                        cornerRadius = RecallRadii.sheet - 6.dp,
                        tintColor = navigationIndicatorTint(),
                        palette = palette,
                        rimIntensity = 1.2f,
                    ),
            )

            Column(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { index, item ->
                    NavigationGlassItem(
                        item = item,
                        isSelected = index == safeSelectedIndex,
                        onClick = { onSelect(index) },
                        clipShape = indicatorShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slotHeight),
                    )
                }
            }
        }
    }
}

/** Clear optical glass shared by the tab bar and the rail: the top of the elevation stack. */
@Composable
private fun rememberNavigationGlassStyle(): LiquidGlassStyle {
    val palette = LocalRecallColors.current
    return remember(palette) {
        LiquidGlassStyle(
            cornerRadius = RecallRadii.pill,
            frostRadius = 14.dp,
            refraction = 0.30f,
            curve = 0.32f,
            dispersion = 0.08f,
            tint = palette.glassSurfaceElevated.copy(alpha = if (palette.isDark) 0.66f else 0.74f),
            elevated = true,
            clarity = 0.6f,
        )
    }
}

@Composable
private fun navigationIndicatorTint(): Color {
    val palette = LocalRecallColors.current
    return palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.14f)
}

/** One destination (icon, due dot, label) shared by the tab bar and the rail. */
@Composable
private fun NavigationGlassItem(
    item: LiquidGlassTabItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    clipShape: Shape = CircleShape,
) {
    val palette = LocalRecallColors.current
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
        modifier = modifier
            .clip(clipShape)
            .semantics { selected = isSelected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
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
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
                if (item.badgeCount > 0) {
                    // Due dot with a canvas-coloured ring so it stays legible over the icon
                    Box(
                        modifier = Modifier
                            .offset(x = 5.dp, y = (-3).dp)
                            .size(10.dp)
                            .background(palette.surface, CircleShape)
                            .padding(1.5.dp)
                            .background(palette.rating.again, CircleShape),
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = item.label,
                style = RecallTypography.caption2.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    val chrome = LocalRecallChromeInsets.current
    val gutter = rememberRecallWindowSize().screenPadding

    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassShadow(shape = shape, elevation = GlassElevation.Raised)
            .liquidGlassSurface(style = style, shape = shape)
            .statusBarsPadding()
            .padding(
                // Clear the floating navigation rail when one is shown
                start = chrome.start + gutter,
                end = gutter,
                top = RecallSpacing.s,
                bottom = RecallSpacing.s,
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
                    style = if (subtitle != null) {
                        RecallTypography.sectionTitle.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                    } else {
                        RecallTypography.screenTitle
                    },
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
            .liquidGlassShadow(shape = shape, elevation = GlassElevation.Floating)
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
                        .size(width = 36.dp, height = 4.dp)
                        .background(palette.textTertiary.copy(alpha = 0.32f), CircleShape),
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
