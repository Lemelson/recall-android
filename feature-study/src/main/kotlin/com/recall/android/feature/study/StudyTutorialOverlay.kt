package com.recall.android.feature.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallRating
import com.recall.android.designsystem.components.RecallRatingBar
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * First-run non-intrusive Liquid Glass coachmark overlay explaining spaced repetition,
 * flip/swipe gestures, and the 4 rating buttons.
 *
 * Mirrors iOS `StudyTutorialOverlay.swift` 1:1 while adding swipe + pronunciation tips.
 * Dismissing calls [onDismiss] which persists `studyTutorialCompleted = true` in `SettingsRepository`.
 */
@Composable
fun StudyTutorialOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val demoIntervals = remember {
        mapOf(
            RecallRating.AGAIN to "1m",
            RecallRating.HARD to "8m",
            RecallRating.GOOD to "15m",
            RecallRating.EASY to "4d",
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
            ) {
                RecallGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close tutorial",
                    tint = palette.textSecondary,
                    onClick = onDismiss,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(RecallSpacing.s))

                // Main Liquid Glass tutorial card (consumes taps inside card except CTA)
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    elevated = true,
                    contentPadding = PaddingValues(RecallSpacing.xl),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        Text(
                            text = "Quick tutorial",
                            style = RecallTypography.callout.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.14f))
                                .padding(horizontal = RecallSpacing.m, vertical = 6.dp),
                        )

                        Text(
                            text = "What is Spaced Repetition?",
                            style = RecallTypography.screenTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                        )

                        HorizontalDivider(color = palette.separator, thickness = 1.dp)

                        Text(
                            text = "Spaced repetition schedules each card right before you forget it, using smart intervals.",
                            style = RecallTypography.body,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                        )

                        // Gesture & pronunciation cheat sheet
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            TutorialTipRow(
                                icon = Icons.Rounded.TouchApp,
                                text = "Tap the card to flip and reveal the answer",
                            )
                            TutorialTipRow(
                                icon = Icons.Rounded.Swipe,
                                text = "Swipe left for Again or right for Good after flipping",
                            )
                            TutorialTipRow(
                                icon = Icons.Rounded.Mic,
                                text = "Use Listen & Speak to practice pronunciation aloud",
                            )
                        }

                        // Diagram: Easy 1d -> Time for next card review
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(RecallRadii.control))
                                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f))
                                    .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Easy",
                                    style = RecallTypography.sectionTitle.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent,
                                )
                                Text(
                                    text = "4d",
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )

                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = palette.accent, fontWeight = FontWeight.SemiBold)) {
                                        append("Time ")
                                    }
                                    withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.SemiBold)) {
                                        append("until your next review")
                                    }
                                },
                                style = RecallTypography.callout,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(RecallRadii.control))
                                    .background(palette.surfaceElevated.copy(alpha = 0.85f))
                                    .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
                            )
                        }

                        RecallPrimaryButton(
                            text = "Got it",
                            onClick = onDismiss,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }

            // Bottom 4-button rating bar preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = RecallSpacing.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = palette.accent, fontWeight = FontWeight.SemiBold)) {
                            append("Rate your recall ")
                        }
                        withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.SemiBold)) {
                            append("after each flip")
                        }
                    },
                    style = RecallTypography.callout,
                )

                RecallRatingBar(
                    intervals = demoIntervals,
                    onRate = { onDismiss() },
                )
            }
        }
    }
}

@Composable
private fun TutorialTipRow(
    icon: ImageVector,
    text: String,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RecallRadii.small))
            .background(palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.55f else 0.72f))
            .padding(horizontal = RecallSpacing.s, vertical = RecallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = RecallTypography.caption,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
