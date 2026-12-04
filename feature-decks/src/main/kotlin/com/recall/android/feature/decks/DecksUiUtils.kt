package com.recall.android.feature.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.CardLearningBucket
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.DeckAccentColors
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.designsystem.tokens.parseHexColor
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.ClozeParser
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.domain.scheduling.SchedulerRegistry
import java.util.Locale

/**
 * Config key stored inside [com.recall.android.domain.scheduling.SchedulerConfig.values]
 * to persist a deck's default reverse-card preference without colliding with any scheduler key.
 */
const val DECK_OPTION_DEFAULT_REVERSE_KEY: String = "defaultReverseCards"

internal val Deck.defaultReverseCardsEnabled: Boolean
    get() = (schedulerConfig[DECK_OPTION_DEFAULT_REVERSE_KEY] ?: 0.0) >= 0.5

internal fun deckAccentColor(deck: Deck): Color {
    val hex = deck.colorHex?.takeIf { it.isNotBlank() }
    return if (hex != null) {
        parseHexColor(hex, fallback = DeckAccentColors.forKey(deck.id))
    } else {
        DeckAccentColors.forKey(deck.id)
    }
}

/**
 * Extracts a leading emoji/pictograph grapheme from a deck title if present,
 * otherwise returns the uppercase first letter (or "R" fallback).
 */
internal fun deckIconLabel(deck: Deck): String {
    val trimmed = deck.name.trim()
    if (trimmed.isEmpty()) return "R"
    val firstCp = trimmed.codePointAt(0)
    val charCount = Character.charCount(firstCp)
    val isEmojiOrSymbol = firstCp > 0x2000 && !Character.isLetterOrDigit(firstCp)
    if (isEmojiOrSymbol) {
        // Include optional variation selector / ZWJ continuation for basic emoji presentation
        var end = charCount
        while (end < trimmed.length) {
            val nextCp = trimmed.codePointAt(end)
            if (nextCp == 0xFE0F || nextCp == 0x200D) {
                end += Character.charCount(nextCp)
                if (nextCp == 0x200D && end < trimmed.length) {
                    end += Character.charCount(trimmed.codePointAt(end))
                }
            } else {
                break
            }
        }
        return trimmed.substring(0, end)
    }
    return trimmed.substring(0, charCount).uppercase(Locale.getDefault())
}

internal fun schedulerDisplayTitle(id: SchedulerIdentifier): String =
    LearningAlgorithmCatalog.preset(id)?.title
        ?: SchedulerRegistry.shared.scheduler(id)?.displayName
        ?: "Spaced repetition"

internal fun schedulerIcon(id: SchedulerIdentifier): ImageVector = when (id) {
    SchedulerIdentifier.FAST_REVIEW -> Icons.Rounded.Bolt
    SchedulerIdentifier.SM2 -> Icons.Rounded.Repeat
    SchedulerIdentifier.FSRS -> Icons.Rounded.Psychology
    SchedulerIdentifier.FSRS6 -> Icons.Rounded.AutoAwesome
    SchedulerIdentifier.LANGUAGE -> Icons.Rounded.Translate
    SchedulerIdentifier.MEDICAL -> Icons.Rounded.LocalHospital
    SchedulerIdentifier.MATH -> Icons.Rounded.Calculate
    else -> Icons.Rounded.Repeat
}

internal fun noteTypeShortLabel(id: NoteTypeIdentifier): String = when (id) {
    NoteTypeIdentifier.BASIC -> "Basic"
    NoteTypeIdentifier.LANGUAGE_TRIPLE -> "Language"
    NoteTypeIdentifier.SERBIAN_TRAVEL -> "Serbian Travel"
    NoteTypeIdentifier.CLOZE -> "Cloze"
    else -> id.rawValue
}

internal fun CardLearningState.Bucket.toUiBucket(): CardLearningBucket = when (this) {
    CardLearningState.Bucket.NOT_STUDIED -> CardLearningBucket.NOT_STUDIED
    CardLearningState.Bucket.LEARNING -> CardLearningBucket.LEARNING
    CardLearningState.Bucket.MASTERED -> CardLearningBucket.MASTERED
}

internal fun buildStyledCardPreview(
    text: String,
    palette: RecallPalette,
    isCloze: Boolean,
): AnnotatedString {
    val segments = if (isCloze || ClozeParser.containsCloze(text)) {
        ClozeParser.renderSegments(text, activeGroup = null, revealed = true)
    } else {
        com.recall.android.domain.model.InlineMarkdown.parse(text)
    }
    return buildAnnotatedString {
        for (segment in segments) {
            val start = length
            append(segment.text)
            val end = length
            if (segment.bold || segment.italic || segment.code || segment.isClozeRevealed || segment.isClozeBlank) {
                addStyle(
                    SpanStyle(
                        fontWeight = if (segment.bold || segment.isClozeRevealed || segment.isClozeBlank) {
                            FontWeight.Bold
                        } else {
                            null
                        },
                        fontStyle = if (segment.italic) FontStyle.Italic else null,
                        fontFamily = if (segment.code) FontFamily.Monospace else null,
                        color = when {
                            segment.isClozeRevealed || segment.isClozeBlank -> palette.accent
                            else -> Color.Unspecified
                        },
                        background = when {
                            segment.code -> palette.surfaceElevated
                            segment.isClozeRevealed -> palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f)
                            else -> Color.Unspecified
                        },
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}

@Composable
internal fun RecallGlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    LiquidGlassPill(
        modifier = modifier.fillMaxWidth(),
        tint = palette.glassSurfaceElevated,
        contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = RecallTypography.body,
                        color = palette.textTertiary,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = "Clear search",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SegmentedTogglePill(
    options: List<Pair<String, Int>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated.copy(alpha = 0.72f), CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, (label, count) ->
            val selected = index == selectedIndex
            LiquidGlassPill(
                modifier = Modifier.weight(1f),
                tint = if (selected) {
                    palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                } else {
                    Color.Transparent
                },
                contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 8.dp),
                onClick = { onSelect(index) },
            ) {
                Text(
                    text = "$label ($count)",
                    style = RecallTypography.caption.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (selected) palette.accent else palette.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
