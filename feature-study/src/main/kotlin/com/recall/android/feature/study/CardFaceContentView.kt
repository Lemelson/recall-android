package com.recall.android.feature.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.CardFace
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.ClozeParser
import com.recall.android.domain.model.InlineMarkdown
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.StudyCardPresentation
import com.recall.android.domain.model.StyledSegment
import java.util.Locale

/**
 * Renders one side of a flashcard according to its [NoteTypeBlueprint]:
 * - Inline Markdown (`**bold**`, `*italic*`, `` `code` ``) and Cloze highlights (`[...]` / revealed answer)
 * - Single-field faces display large, centered hero typography
 * - Multi-field templates (e.g., Serbian Travel: Cyrillic + Latinica + pronunciation hint + usage context)
 *   separate primary scripts/cues from supporting pronunciation and context boxes with crisp visual hierarchy.
 */
@Composable
fun CardFaceContentView(
    blueprint: NoteTypeBlueprint,
    values: CardFieldValues,
    face: CardFace,
    isPrompt: Boolean,
    modifier: Modifier = Modifier,
    isCloze: Boolean = false,
    clozeActiveGroup: Int? = null,
    isRevealed: Boolean = !isPrompt,
) {
    val palette = LocalRecallColors.current
    val nonEmptyKeys = face.fieldKeys.filter { key ->
        !values[key]?.text.isNullOrBlank()
    }

    if (nonEmptyKeys.isEmpty()) return

    if (nonEmptyKeys.size == 1) {
        val key = nonEmptyKeys.first()
        val rawText = values[key]?.text.orEmpty()
        val styled = buildCardAnnotatedString(
            rawText = rawText,
            isCloze = isCloze,
            clozeActiveGroup = clozeActiveGroup,
            revealed = isRevealed,
            palette = palette,
        )
        HeroCardText(
            content = styled,
            isPrompt = isPrompt,
            modifier = modifier,
        )
        return
    }

    val isSerbianTravel = blueprint.id == NoteTypeIdentifier.SERBIAN_TRAVEL
    val isLanguageTriple = blueprint.id == NoteTypeIdentifier.LANGUAGE_TRIPLE

    // The first field that is neither an example nor a note is the face's headline.
    val heroKey = nonEmptyKeys.firstOrNull { supportingRoleFor(it) == null }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        nonEmptyKeys.forEachIndexed { index, key ->
            val label = blueprint.field(key)?.displayName ?: key
            val rawText = values[key]?.text.orEmpty()
            val annotated = buildCardAnnotatedString(
                rawText = rawText,
                isCloze = isCloze && key == "text",
                clozeActiveGroup = clozeActiveGroup,
                revealed = isRevealed,
                palette = palette,
            )

            when {
                // Supporting phonetic reading / pronunciation hint
                key == "pronunciation" -> {
                    SupportingHintCallout(
                        label = label,
                        content = annotated,
                        icon = Icons.Rounded.RecordVoiceOver,
                        tint = palette.accent,
                        isItalic = true,
                    )
                }

                // Example sentence / translation: quoted reading block
                supportingRoleFor(key) == SupportingRole.EXAMPLE -> {
                    SupportingDetailBlock(
                        label = label,
                        content = annotated,
                        icon = Icons.Rounded.FormatQuote,
                        tint = palette.accent,
                        accented = true,
                    )
                }

                // Explanation, usage context, notes, cloze back extra
                supportingRoleFor(key) == SupportingRole.NOTE -> {
                    SupportingDetailBlock(
                        label = label,
                        content = annotated,
                        icon = Icons.Rounded.Lightbulb,
                        tint = palette.textSecondary,
                        accented = false,
                    )
                }

                // Primary language script / bilingual cue fields (Serbian Travel / Language Triple)
                isSerbianTravel || isLanguageTriple -> {
                    LanguageFieldBlock(
                        label = label,
                        content = annotated,
                        isPrimary = index == 0,
                        isPrompt = isPrompt,
                    )
                }

                // Headline field of a generic template: no label, just the word or phrase
                key == heroKey -> {
                    HeroCardText(content = annotated, isPrompt = isPrompt)
                }

                // Remaining generic fields: quiet caption label over the value
                else -> {
                    GenericLabeledField(
                        label = label,
                        content = annotated,
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageFieldBlock(
    label: String,
    content: AnnotatedString,
    isPrimary: Boolean,
    isPrompt: Boolean,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label.uppercase(Locale.getDefault()),
            style = RecallTypography.caption2.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            ),
            color = palette.textTertiary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = content,
            style = when {
                isPrimary && isPrompt -> RecallTypography.screenTitle.copy(
                    fontSize = 26.sp,
                    lineHeight = 33.sp,
                )
                isPrimary -> RecallTypography.sectionTitle.copy(
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                )
                else -> RecallTypography.sectionTitle.copy(
                    fontSize = 19.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium,
                )
            },
            color = if (isPrimary) palette.textPrimary else palette.textPrimary.copy(alpha = 0.88f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private enum class SupportingRole { EXAMPLE, NOTE }

/** Classifies supporting fields by key so new note types pick up the right treatment. */
private fun supportingRoleFor(key: String): SupportingRole? {
    val k = key.lowercase(Locale.ROOT)
    return when {
        "example" in k -> SupportingRole.EXAMPLE
        "explanation" in k || "note" in k || "usage" in k || "extra" in k || "hint" in k -> SupportingRole.NOTE
        else -> null
    }
}

/**
 * Headline text of a card face. The size steps down as the text gets longer, so a single word
 * feels like a title while a full sentence still fits comfortably without shrinking to body.
 */
@Composable
private fun HeroCardText(
    content: AnnotatedString,
    isPrompt: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val length = content.length
    val style = when {
        length <= 28 -> RecallTypography.screenTitle.copy(
            fontSize = if (isPrompt) 30.sp else 28.sp,
            lineHeight = if (isPrompt) 38.sp else 36.sp,
            letterSpacing = (-0.5).sp,
            fontWeight = FontWeight.Bold,
        )
        length <= 90 -> RecallTypography.sectionTitle.copy(
            fontSize = 24.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.SemiBold,
        )
        length <= 220 -> RecallTypography.sectionTitle.copy(
            fontSize = 20.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Medium,
        )
        else -> RecallTypography.body.copy(fontSize = 17.sp, lineHeight = 26.sp)
    }
    Text(
        text = content,
        style = style,
        color = palette.textPrimary,
        // Long passages read better ranged left than centred
        textAlign = if (length <= 220) TextAlign.Center else TextAlign.Start,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Phonetic reading / pronunciation hint: a compact centred accent callout. */
@Composable
private fun SupportingHintCallout(
    label: String,
    content: AnnotatedString,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    isItalic: Boolean,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(RecallRadii.small + 2.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = if (palette.isDark) 0.13f else 0.07f))
            .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SupportingLabel(label = label, icon = icon, tint = tint)
        Text(
            text = content,
            style = RecallTypography.callout.copy(
                lineHeight = 24.sp,
                fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
            ),
            color = palette.textPrimary.copy(alpha = 0.92f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Example sentence or explanation: a ranged-left reading block with a small caps label.
 * [accented] blocks (examples) get a leading accent bar, like a pull quote; notes stay neutral
 * so a card with both reads as headline → example → footnote.
 */
@Composable
private fun SupportingDetailBlock(
    label: String,
    content: AnnotatedString,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    accented: Boolean,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(RecallRadii.small + 2.dp)
    val background = if (accented) {
        tint.copy(alpha = if (palette.isDark) 0.12f else 0.065f)
    } else {
        palette.textTertiary.copy(alpha = if (palette.isDark) 0.13f else 0.10f)
    }
    val barColor = tint.copy(alpha = if (palette.isDark) 0.85f else 0.75f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .drawBehind {
                if (accented) {
                    val barWidth = 3.dp.toPx()
                    val inset = 10.dp.toPx()
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(0f, inset),
                        size = Size(barWidth, (size.height - inset * 2).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(barWidth, barWidth),
                    )
                }
            }
            .padding(horizontal = 14.dp, vertical = RecallSpacing.s),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SupportingLabel(label = label, icon = icon, tint = tint)
        Text(
            text = content,
            style = RecallTypography.body.copy(fontSize = 16.sp, lineHeight = 24.sp),
            color = palette.textPrimary.copy(alpha = if (accented) 0.94f else 0.86f),
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SupportingLabel(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label.uppercase(Locale.getDefault()),
            style = RecallTypography.caption2.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun GenericLabeledField(
    label: String,
    content: AnnotatedString,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label.uppercase(Locale.getDefault()),
            style = RecallTypography.caption2.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            ),
            color = palette.textTertiary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = content,
            style = RecallTypography.cardTitle.copy(fontSize = 18.sp, lineHeight = 26.sp),
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Loopky-inspired Listen (TTS) + Speak (SpeechRecognizer check) pronunciation bar.
 */
@Composable
fun PronunciationControls(
    speech: StudyCardPresentation.Speech,
    isTtsAvailable: Boolean,
    isSpeechRecognitionAvailable: Boolean,
    pronunciationState: PronunciationCheckState,
    onListen: () -> Unit,
    onSpeakToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val isListening = pronunciationState is PronunciationCheckState.Listening

    val pulseAlpha = if (isListening) {
        val transition = rememberInfiniteTransition(label = "MicPulse")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(650),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "MicPulseAlpha",
        )
        value
    } else {
        1f
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Listen (TTS) pill
            LiquidGlassPill(
                tint = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.13f),
                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                onClick = if (isTtsAvailable) onListen else null,
                modifier = Modifier
                    .alpha(if (isTtsAvailable) 1f else 0.42f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (isTtsAvailable) {
                            "Listen pronunciation in ${speech.languageCode}"
                        } else {
                            "Pronunciation voice unavailable for ${speech.languageCode}"
                        }
                    },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Listen",
                    style = RecallTypography.subheadline,
                    color = palette.accent,
                )
            }

            // Speak (Voice pronunciation check) pill
            val speakColor = when {
                isListening -> palette.rating.again
                pronunciationState is PronunciationCheckState.Evaluated && pronunciationState.isMatch -> palette.success
                else -> palette.mastered
            }
            LiquidGlassPill(
                tint = speakColor.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                onClick = if (isSpeechRecognitionAvailable) onSpeakToggle else null,
                modifier = Modifier
                    .alpha(if (isSpeechRecognitionAvailable) pulseAlpha else 0.42f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (isListening) {
                            "Stop listening for pronunciation check"
                        } else {
                            "Speak to check pronunciation"
                        }
                    },
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = speakColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isListening) "Listening…" else "Speak",
                    style = RecallTypography.subheadline,
                    color = speakColor,
                )
            }
        }

        // Live listening transcript / evaluation feedback badge
        AnimatedVisibility(
            visible = pronunciationState !is PronunciationCheckState.Idle,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PronunciationFeedbackBanner(state = pronunciationState)
        }
    }
}

@Composable
private fun PronunciationFeedbackBanner(
    state: PronunciationCheckState,
) {
    val palette = LocalRecallColors.current
    when (state) {
        PronunciationCheckState.Idle -> Unit

        is PronunciationCheckState.Listening -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(RecallRadii.small))
                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                    .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = state.partialTranscript.ifBlank { "Say the phrase aloud…" },
                    style = RecallTypography.caption,
                    color = palette.textPrimary,
                )
            }
        }

        is PronunciationCheckState.Evaluated -> {
            val accentColor = if (state.isMatch) palette.success else palette.error
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(RecallRadii.small))
                    .background(accentColor.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                    .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(RecallRadii.small))
                    .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (state.isMatch) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (state.isMatch) {
                            "Great pronunciation · ${state.similarityPercent}%"
                        } else {
                            "Close · ${state.similarityPercent}% match"
                        },
                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = accentColor,
                    )
                }
                if (state.diffTokens.isNotEmpty()) {
                    Text(
                        text = buildDiffAnnotatedString(state.diffTokens, palette),
                        style = RecallTypography.caption,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        is PronunciationCheckState.Error -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(RecallRadii.small))
                    .background(palette.warning.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                    .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = state.message,
                    style = RecallTypography.caption,
                    color = palette.textPrimary,
                )
            }
        }
    }
}

/**
 * Renders Typed Answer evaluation (green exact match OR red diff showing mismatched/missing words).
 */
@Composable
fun TypedAnswerFeedbackBadge(
    evaluation: TypedAnswerEvaluation,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val accentColor = if (evaluation.isCorrect) palette.success else palette.error

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RecallRadii.small))
            .background(accentColor.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(RecallRadii.small))
            .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (evaluation.isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (evaluation.isCorrect) "Correct" else "Not quite — compare below",
                style = RecallTypography.subheadline,
                color = accentColor,
            )
        }
        if (!evaluation.isCorrect) {
            if (evaluation.diffTokens.isNotEmpty()) {
                Text(
                    text = buildDiffAnnotatedString(evaluation.diffTokens, palette),
                    style = RecallTypography.callout,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = "You typed: ${evaluation.guess}",
                    style = RecallTypography.caption,
                    color = palette.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Converts [InlineMarkdown] / [ClozeParser] [StyledSegment]s into a Compose [AnnotatedString].
 */
fun buildCardAnnotatedString(
    rawText: String,
    isCloze: Boolean,
    clozeActiveGroup: Int?,
    revealed: Boolean,
    palette: RecallPalette,
): AnnotatedString {
    val segments: List<StyledSegment> = if (isCloze || ClozeParser.containsCloze(rawText)) {
        ClozeParser.renderSegments(
            text = rawText,
            activeGroup = clozeActiveGroup,
            revealed = revealed,
        )
    } else {
        InlineMarkdown.parse(rawText)
    }

    return buildAnnotatedString {
        for (segment in segments) {
            val spanStyle = SpanStyle(
                fontWeight = if (segment.bold || segment.isClozeBlank || segment.isClozeRevealed) {
                    FontWeight.Bold
                } else {
                    null
                },
                fontStyle = if (segment.italic) FontStyle.Italic else null,
                fontFamily = if (segment.code) FontFamily.Monospace else null,
                color = when {
                    segment.isClozeBlank -> palette.accent
                    segment.isClozeRevealed -> palette.success
                    segment.code -> palette.accent
                    else -> Color.Unspecified
                },
                background = when {
                    segment.isClozeBlank -> palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
                    segment.isClozeRevealed -> palette.success.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
                    segment.code -> palette.surfaceElevated.copy(alpha = 0.85f)
                    else -> Color.Unspecified
                },
            )
            withStyle(spanStyle) {
                append(segment.text)
            }
        }
    }
}

/**
 * Builds a color-coded word diff [AnnotatedString] (green matches, red strikethrough mismatches,
 * muted underlined missing tokens).
 */
fun buildDiffAnnotatedString(
    tokens: List<AnswerDiffToken>,
    palette: RecallPalette,
): AnnotatedString = buildAnnotatedString {
    tokens.forEachIndexed { index, token ->
        if (index > 0) append(" ")
        when (token.kind) {
            AnswerDiffToken.Kind.MATCH -> {
                withStyle(SpanStyle(color = palette.success, fontWeight = FontWeight.SemiBold)) {
                    append(token.text)
                }
            }
            AnswerDiffToken.Kind.MISMATCH -> {
                withStyle(
                    SpanStyle(
                        color = palette.error,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.LineThrough,
                    ),
                ) {
                    append(token.text)
                }
            }
            AnswerDiffToken.Kind.MISSING -> {
                withStyle(
                    SpanStyle(
                        color = palette.warning,
                        fontStyle = FontStyle.Italic,
                        textDecoration = TextDecoration.Underline,
                    ),
                ) {
                    append("[${token.text}]")
                }
            }
        }
    }
}

/**
 * Resolves the best [StudyCardPresentation.Speech] for a card face:
 * prefers explicit blueprint speech (e.g. Serbian Travel `sr-RS`), falling back to plain text
 * with the device locale so Listen + Speak works on every deck.
 */
fun resolveFaceSpeech(
    explicitSpeech: StudyCardPresentation.Speech?,
    face: CardFace,
    values: CardFieldValues,
    isCloze: Boolean,
    revealed: Boolean,
): StudyCardPresentation.Speech? {
    if (explicitSpeech != null) return explicitSpeech
    val fallbackText = face.fieldKeys
        .mapNotNull { key -> values[key]?.text?.trim()?.takeIf { it.isNotEmpty() } }
        .joinToString(" ")
        .let { raw ->
            when {
                isCloze && revealed -> ClozeParser.renderAnswer(raw)
                isCloze -> ClozeParser.renderPrompt(raw)
                else -> raw
            }
        }
        .let(InlineMarkdown::plainText)
        .trim()
    if (fallbackText.isEmpty()) return null
    return StudyCardPresentation.Speech(
        text = fallbackText,
        languageCode = Locale.getDefault().toLanguageTag(),
    )
}
