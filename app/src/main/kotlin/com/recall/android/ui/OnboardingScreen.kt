package com.recall.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.DeckAccentColors
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.launch

private data class OnboardingPageSpec(
    val badge: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val highlights: List<Pair<ImageVector, String>>,
)

/**
 * 3-page Liquid Glass swipeable onboarding mirroring iOS Recall:
 * 1. FSRS Spaced Repetition
 * 2. AI & Anki/PDF Import
 * 3. Liquid Glass & Community
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    hapticsService: HapticsService? = null,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    val pages = listOf(
        OnboardingPageSpec(
            badge = "SCIENCE-BACKED MEMORY",
            title = "FSRS Spaced Repetition",
            subtitle = "FSRS-5, FSRS-6, and SM-2 adapt to your memory curve so every review arrives at the exact moment before you forget.",
            icon = Icons.Rounded.Psychology,
            accent = palette.accent,
            highlights = listOf(
                Icons.Rounded.Style to "Basic, Language & Cloze cards",
                Icons.Rounded.Check to "4-grade recall intervals",
                Icons.Rounded.Mic to "Typed & spoken answer practice",
            ),
        ),
        OnboardingPageSpec(
            badge = "BUILD DECKS IN SECONDS",
            title = "AI & Anki / PDF Import",
            subtitle = "Generate cards from any topic, lecture notes, or voice dictation — or import Anki .apkg, PDFs, CSV, and Quizlet.",
            icon = Icons.Rounded.AutoAwesome,
            accent = DeckAccentColors.Purple,
            highlights = listOf(
                Icons.Rounded.Download to "Anki .apkg & Quizlet ready",
                Icons.Rounded.PictureAsPdf to "Extract flashcards from PDFs",
                Icons.Rounded.AutoAwesome to "Bring your own OpenRouter key",
            ),
        ),
        OnboardingPageSpec(
            badge = "CRAFTED FOR FOCUS",
            title = "Liquid Glass & Community",
            subtitle = "Refractive Liquid Glass with Material You, 16-week heatmaps, Streak Freezes, Starter Decks, and .recalldeck sharing.",
            icon = Icons.Rounded.Palette,
            accent = DeckAccentColors.Teal,
            highlights = listOf(
                Icons.Rounded.LocalFireDepartment to "Daily streaks & Streak Freezes",
                Icons.Rounded.Public to "Starter packs & community decks",
                Icons.Rounded.Shield to "Offline-first — your data stays yours",
            ),
        ),
    )

    val isLastPage = pagerState.currentPage == pages.lastIndex

    // Tighter gutters on the folded cover screen; a centred column on the unfolded inner screen.
    val windowSize = rememberRecallWindowSize()
    val gutter = if (windowSize.isCompactCover) RecallSpacing.m else RecallSpacing.l

    LiquidGlassBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = gutter, vertical = RecallSpacing.m),
        ) {
            // Top brand row + Skip pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(palette.accent, DeckAccentColors.Indigo),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Style,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Text(
                        text = "Recall",
                        style = RecallTypography.sectionTitle,
                        color = palette.textPrimary,
                    )
                }

                if (!isLastPage) {
                    LiquidGlassPill(
                        contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 7.dp),
                        onClick = {
                            hapticsService?.selection()
                            onComplete()
                        },
                    ) {
                        Text(
                            text = "Skip",
                            style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            // Swipeable 3-page showcase
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { pageIndex ->
                val spec = pages[pageIndex]
                OnboardingPageContent(
                    spec = spec,
                    pageIndex = pageIndex,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Page indicator capsule dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = RecallSpacing.m),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pages.indices.forEach { index ->
                    val selected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 28.dp else 8.dp,
                        animationSpec = RecallMotion.standardSpring(),
                        label = "OnboardingDotWidth",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) pages[pagerState.currentPage].accent else palette.textTertiary,
                        label = "OnboardingDotColor",
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }

            // Primary CTA
            RecallPrimaryButton(
                text = if (isLastPage) "Get Started" else "Continue",
                icon = if (isLastPage) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                tint = pages[pagerState.currentPage].accent,
                onClick = {
                    if (isLastPage) {
                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                        onComplete()
                    } else {
                        hapticsService?.selection()
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
            )
            Spacer(modifier = Modifier.height(RecallSpacing.xs))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingPageContent(
    spec: OnboardingPageSpec,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current

    Column(
        modifier = modifier.padding(vertical = RecallSpacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Hero Liquid Glass emblem card
        LiquidGlassCard(
            elevated = true,
            cornerRadius = RecallRadii.sheet,
            tint = spec.accent.copy(alpha = if (palette.isDark) 0.20f else 0.14f),
            contentPadding = PaddingValues(RecallSpacing.l),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    spec.accent,
                                    spec.accent.copy(alpha = 0.65f),
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }

                // Page-specific visual preview strip
                when (pageIndex) {
                    0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            PreviewRatingChip("Again", "1m", palette.rating.again, Modifier.weight(1f))
                            PreviewRatingChip("Hard", "10m", palette.rating.hard, Modifier.weight(1f))
                            PreviewRatingChip("Good", "4d", palette.rating.good, Modifier.weight(1f))
                            PreviewRatingChip("Easy", "9d", palette.rating.easy, Modifier.weight(1f))
                        }
                    }

                    1 -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf("Anki .apkg", "PDF", "AI + Voice", "CSV", "Quizlet", ".recalldeck").forEach { tag ->
                                LiquidGlassPill(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = tag,
                                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.textPrimary,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                        ) {
                            PreviewMetricPill(
                                title = "14d",
                                label = "Streak",
                                accent = DeckAccentColors.Amber,
                                modifier = Modifier.weight(1f),
                            )
                            PreviewMetricPill(
                                title = "92%",
                                label = "Retention",
                                accent = palette.success,
                                modifier = Modifier.weight(1f),
                            )
                            PreviewMetricPill(
                                title = "10+",
                                label = "Starter Packs",
                                accent = palette.accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(RecallSpacing.xl))

        Text(
            text = spec.badge,
            style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
            color = spec.accent,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(RecallSpacing.xs))

        Text(
            text = spec.title,
            style = RecallTypography.screenTitle,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(RecallSpacing.s))

        Text(
            text = spec.subtitle,
            style = RecallTypography.body,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(RecallSpacing.l))

        // Feature highlight bullets inside a subtle glass card
        LiquidGlassCard(
            cornerRadius = RecallRadii.card,
            contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                spec.highlights.forEach { (icon, text) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(spec.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = spec.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = text,
                            style = RecallTypography.callout,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRatingChip(
    label: String,
    interval: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(RecallRadii.small))
            .background(color.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
        Text(
            text = interval,
            style = RecallTypography.caption2,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun PreviewMetricPill(
    title: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(RecallRadii.small))
            .background(accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = RecallTypography.statNumber,
            color = accent,
        )
        Text(
            text = label,
            style = RecallTypography.caption2,
            color = palette.textSecondary,
        )
    }
}
