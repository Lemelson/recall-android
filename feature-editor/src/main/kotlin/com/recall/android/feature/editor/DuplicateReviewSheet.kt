package com.recall.android.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.RecallDestructiveButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.ai.DuplicateMatch
import com.recall.android.domain.repository.HapticsService
import kotlin.math.roundToInt

/**
 * Anki-style near-duplicate review sheet (1:1 parity with iOS `DuplicateReviewView`):
 * - Displays each flagged [DuplicateMatch] one by one ("Review duplicates 1/N")
 * - Tap the card pair to flip/reveal both card backs simultaneously
 * - Overlapping tokens are highlighted in warm marker amber/yellow
 * - User decides Skip (Drop) or Keep; invokes [onFinish] with candidate IDs to drop
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateReviewSheet(
    matches: List<DuplicateMatch>,
    hapticsService: HapticsService? = null,
    onFinish: (droppedCandidateIds: Set<String>) -> Unit,
    onCancel: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var index by remember(matches) { mutableIntStateOf(0) }
    var revealed by remember(matches) { mutableStateOf(false) }
    var droppedIds by remember(matches) { mutableStateOf<Set<String>>(emptySet()) }

    val currentMatch = matches.getOrNull(index)

    fun decide(keep: Boolean) {
        val match = currentMatch ?: return
        val nextDropped = if (keep) droppedIds else droppedIds + match.candidate.id
        droppedIds = nextDropped
        hapticsService?.selection()
        if (index + 1 < matches.size) {
            index += 1
            revealed = false
        } else {
            onFinish(nextDropped)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Review duplicates ${(index + 1).coerceAtMost(matches.size)}/${matches.size}",
                onDismiss = onCancel,
            )

            if (currentMatch != null) {
                val overlapPercent = (currentMatch.score * 100.0).roundToInt().coerceIn(0, 100)
                val overlapWords = remember(currentMatch) {
                    currentMatch.overlappingWords.map { it.lowercase() }.toSet()
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(RecallSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "$overlapPercent% overlap",
                                style = RecallTypography.cardTitle,
                                color = palette.warning,
                            )
                        }
                        Text(
                            text = "This new card looks similar to one already in the deck. Tap the cards to ${if (revealed) "hide" else "show"} backs.",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(RecallSpacing.xxs))

                        DuplicateCardPreview(
                            label = "NEW CARD",
                            tint = palette.accent,
                            front = currentMatch.candidate.front,
                            back = currentMatch.candidate.back,
                            overlapWords = overlapWords,
                            revealed = revealed,
                            palette = palette,
                            onClick = { revealed = !revealed },
                        )

                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(20.dp),
                        )

                        DuplicateCardPreview(
                            label = "ALREADY IN DECK",
                            tint = palette.mastered,
                            front = currentMatch.match.front,
                            back = currentMatch.match.back,
                            overlapWords = overlapWords,
                            revealed = revealed,
                            palette = palette,
                            onClick = { revealed = !revealed },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        RecallDestructiveButton(
                            text = "Skip",
                            icon = Icons.Rounded.Delete,
                            modifier = Modifier.weight(1f),
                            onClick = { decide(keep = false) },
                        )
                        RecallPrimaryButton(
                            text = "Keep",
                            icon = Icons.Rounded.Check,
                            tint = palette.learning,
                            modifier = Modifier.weight(1f),
                            onClick = { decide(keep = true) },
                        )
                    }

                    Spacer(modifier = Modifier.height(RecallSpacing.s))
                }
            }
        }
    }
}

@Composable
private fun DuplicateCardPreview(
    label: String,
    tint: Color,
    front: String,
    back: String,
    overlapWords: Set<String>,
    revealed: Boolean,
    palette: RecallPalette,
    onClick: () -> Unit,
) {
    val frontMarked = remember(front, overlapWords, palette) {
        buildMarkerAnnotatedString(front, overlapWords, palette)
    }
    val backMarked = remember(back, overlapWords, palette) {
        buildMarkerAnnotatedString(back, overlapWords, palette)
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = tint.copy(alpha = 0.45f),
                shape = RoundedCornerShape(RecallRadii.card),
            ),
        contentPadding = PaddingValues(RecallSpacing.m),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            Text(
                text = label,
                style = RecallTypography.caption2.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                ),
                color = tint,
            )
            Text(
                text = frontMarked,
                style = RecallTypography.cardTitle,
                color = palette.textPrimary,
            )
            AnimatedVisibility(visible = revealed) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                    HorizontalDivider(color = palette.separator)
                    Text(
                        text = backMarked,
                        style = RecallTypography.body,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}

private fun buildMarkerAnnotatedString(
    text: String,
    overlapWords: Set<String>,
    palette: RecallPalette,
): AnnotatedString = buildAnnotatedString {
    if (text.isEmpty() || overlapWords.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    val highlightBg = Color(0xFFFFD54F).copy(alpha = if (palette.isDark) 0.42f else 0.55f)
    val highlightFg = if (palette.isDark) Color.White else Color(0xFF1A1A1A)

    val current = StringBuilder()
    var lastIsWord: Boolean? = null

    fun flush(isWord: Boolean) {
        if (current.isEmpty()) return
        val piece = current.toString()
        val start = length
        append(piece)
        val end = length
        if (isWord && overlapWords.contains(piece.lowercase())) {
            addStyle(
                SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold,
                ),
                start = start,
                end = end,
            )
        }
        current.setLength(0)
    }

    for (ch in text) {
        val isWord = ch.isLetterOrDigit()
        if (lastIsWord != null && lastIsWord != isWord) {
            flush(lastIsWord)
        }
        current.append(ch)
        lastIsWord = isWord
    }
    lastIsWord?.let { flush(it) }
}
