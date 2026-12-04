package com.recall.android.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.ClozeParser
import com.recall.android.domain.model.FieldDefinition
import com.recall.android.domain.model.InlineMarkdown
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier

private val BILINGUAL_CONTEXT_FIELD_KEYS: Set<String> = setOf(
    "exampleFront",
    "exampleBack",
    "explanation",
    "exampleSR",
    "exampleRU",
)

/**
 * Dynamic schema-driven card fields editor powered by [NoteTypeBlueprint].
 *
 * Works seamlessly across:
 * - Basic (Front / Back + grouped optional bilingual Examples & Explanation)
 * - Cloze (with quick `{{c1::...}}` & `{{cN::answer::hint}}` insertion toolbar + blank count)
 * - Language Triple (4 fields)
 * - Serbian Travel (6 core fields + grouped optional bilingual Пример SR / Перевод RU)
 *
 * Includes inline Markdown & Cloze live preview toggle plus [TagChipsEditor].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardFieldsEditor(
    blueprint: NoteTypeBlueprint,
    values: Map<String, String>,
    onValueChange: (key: String, value: String) -> Unit,
    modifier: Modifier = Modifier,
    tags: List<String>? = null,
    onTagsChange: ((List<String>) -> Unit)? = null,
    tagSuggestions: List<String> = emptyList(),
    showPreview: Boolean = false,
    onTogglePreview: (() -> Unit)? = null,
    headerAction: (@Composable () -> Unit)? = null,
) {
    val palette = LocalRecallColors.current
    var formattingHelpExpanded by remember { mutableStateOf(false) }
    val isClozeType = blueprint.id == NoteTypeIdentifier.CLOZE

    val primaryFields = remember(blueprint) {
        blueprint.fields.filterNot { it.key in BILINGUAL_CONTEXT_FIELD_KEYS }
    }
    val contextFields = remember(blueprint) {
        blueprint.fields.filter { it.key in BILINGUAL_CONTEXT_FIELD_KEYS }
    }
    val filledContextCount = remember(contextFields, values) {
        contextFields.count { field -> !values[field.key].orEmpty().trim().isEmpty() }
    }
    var contextGroupExpanded by remember(blueprint.id) { mutableStateOf(true) }

    LaunchedEffect(filledContextCount) {
        if (filledContextCount > 0) {
            contextGroupExpanded = true
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        // Optional header strip (template name + AI Edit / Live preview pills)
        if (onTogglePreview != null || headerAction != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = blueprint.name,
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (headerAction != null) {
                        headerAction()
                    }
                    if (onTogglePreview != null) {
                        LiquidGlassPill(
                            tint = if (showPreview) {
                                palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.14f)
                            } else {
                                palette.surfaceElevated.copy(alpha = 0.65f)
                            },
                            contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                            onClick = onTogglePreview,
                        ) {
                            Icon(
                                imageVector = if (showPreview) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = if (showPreview) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (showPreview) "Hide preview" else "Live preview",
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = if (showPreview) palette.accent else palette.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Live rendered front/back preview card
        AnimatedVisibility(visible = showPreview) {
            CardLivePreviewCard(
                blueprint = blueprint,
                values = values,
                isClozeType = isClozeType,
            )
        }

        // Core card fields
        primaryFields.forEach { field ->
            FieldEditorItem(
                field = field,
                value = values[field.key].orEmpty(),
                isClozeField = isClozeType && field.key == "text",
                onValueChange = { onValueChange(field.key, it) },
            )
        }

        // Grouped optional bilingual example & explanation fields
        if (contextFields.isNotEmpty()) {
            LiquidGlassCard(
                tint = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.52f else 0.62f),
                cornerRadius = RecallRadii.card,
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RecallRadii.small))
                            .clickable { contextGroupExpanded = !contextGroupExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Examples & Context",
                                style = RecallTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                            )
                            if (!contextGroupExpanded) {
                                Text(
                                    text = contextFields.joinToString(" · ") { it.displayName },
                                    style = RecallTypography.caption2,
                                    color = palette.textTertiary,
                                )
                            }
                        }
                        LiquidGlassPill(
                            tint = if (filledContextCount > 0) {
                                palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f)
                            } else {
                                palette.surfaceElevated.copy(alpha = 0.7f)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = if (filledContextCount > 0) {
                                    "$filledContextCount / ${contextFields.size}"
                                } else {
                                    "Optional"
                                },
                                style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                                color = if (filledContextCount > 0) palette.accent else palette.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = if (contextGroupExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    AnimatedVisibility(visible = contextGroupExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.m)) {
                            HorizontalDivider(color = palette.separator)
                            contextFields.forEach { field ->
                                FieldEditorItem(
                                    field = field,
                                    value = values[field.key].orEmpty(),
                                    isClozeField = false,
                                    showMarkdownHelpers = false,
                                    onValueChange = { onValueChange(field.key, it) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Collapsible inline Markdown formatting guide (1:1 iOS `formattingHelp`)
        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(RecallRadii.small))
                    .clickable { formattingHelpExpanded = !formattingHelpExpanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.TextFields,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Text formatting",
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (formattingHelpExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = formattingHelpExpanded) {
                LiquidGlassCard(
                    tint = palette.surfaceElevated.copy(alpha = 0.55f),
                    cornerRadius = RecallRadii.small,
                    contentPadding = PaddingValues(RecallSpacing.s),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                        FormattingExampleRow(sample = "**Bold**", syntax = "Type **text**", palette = palette)
                        FormattingExampleRow(sample = "_Italic_", syntax = "Type _text_", palette = palette)
                        FormattingExampleRow(sample = "`Code`", syntax = "Type `text`", palette = palette)
                        if (isClozeType) {
                            FormattingExampleRow(
                                sample = "{{c1::Paris}}",
                                syntax = "Type {{c1::answer}} or {{c1::answer::hint}}",
                                palette = palette,
                                isCloze = true,
                            )
                        }
                        Text(
                            text = "HTML tags are shown as plain text.",
                            style = RecallTypography.caption,
                            color = palette.textTertiary,
                        )
                    }
                }
            }
        }

        if (tags != null && onTagsChange != null) {
            TagChipsEditor(
                tags = tags,
                onTagsChange = onTagsChange,
                suggestions = tagSuggestions,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldEditorItem(
    field: FieldDefinition,
    value: String,
    isClozeField: Boolean,
    showMarkdownHelpers: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    val nextClozeGroup = remember(value, isClozeField) {
        if (!isClozeField) 1 else (ClozeParser.groups(value).maxOrNull() ?: 0) + 1
    }
    val clozeCount = remember(value, isClozeField) {
        if (!isClozeField) 0 else ClozeParser.parse(value).size
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = field.displayName,
                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textSecondary,
                )
                if (field.isRequired) {
                    Text(
                        text = " *",
                        style = RecallTypography.caption,
                        color = palette.accent,
                    )
                }
            }
            if (isClozeField && clozeCount > 0) {
                Text(
                    text = "$clozeCount cloze blank${if (clozeCount == 1) "" else "s"}",
                    style = RecallTypography.caption2,
                    color = palette.accent,
                )
            }
        }

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = field.placeholder ?: "Enter text here",
                    color = palette.textTertiary,
                )
            },
            textStyle = RecallTypography.body.copy(color = palette.textPrimary),
            minLines = if (isClozeField) 3 else 2,
            maxLines = 8,
            shape = RoundedCornerShape(RecallRadii.control),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.separator,
                focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.72f),
                unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.48f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // Quick helper bar for Cloze deletions + inline markdown formatting
        if (showMarkdownHelpers || isClozeField) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
            ) {
                if (isClozeField) {
                    val sameGroup = (nextClozeGroup - 1).coerceAtLeast(1)
                    LiquidGlassPill(
                        tint = palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        onClick = {
                            val snippet = "{{c$nextClozeGroup::answer}}"
                            onValueChange(appendToken(value, snippet))
                        },
                    ) {
                        Text(
                            text = "+ {{c$nextClozeGroup::…}}",
                            style = RecallTypography.caption2.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.accent,
                        )
                    }
                    if (clozeCount > 0) {
                        LiquidGlassPill(
                            tint = palette.surfaceElevated.copy(alpha = 0.7f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                            onClick = {
                                val snippet = "{{c$sameGroup::answer}}"
                                onValueChange(appendToken(value, snippet))
                            },
                        ) {
                            Text(
                                text = "+ Same c$sameGroup",
                                style = RecallTypography.caption2.copy(fontFamily = FontFamily.Monospace),
                                color = palette.textPrimary,
                            )
                        }
                    }
                    LiquidGlassPill(
                        tint = palette.surfaceElevated.copy(alpha = 0.7f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        onClick = {
                            val snippet = "{{c$nextClozeGroup::answer::hint}}"
                            onValueChange(appendToken(value, snippet))
                        },
                    ) {
                        Text(
                            text = "+ With hint",
                            style = RecallTypography.caption2,
                            color = palette.textSecondary,
                        )
                    }
                }

                if (showMarkdownHelpers) {
                    // Inline markdown quick helpers
                    LiquidGlassPill(
                        tint = palette.surfaceElevated.copy(alpha = 0.55f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        onClick = { onValueChange(appendToken(value, "**bold**")) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatBold,
                            contentDescription = "Insert bold",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    LiquidGlassPill(
                        tint = palette.surfaceElevated.copy(alpha = 0.55f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        onClick = { onValueChange(appendToken(value, "_italic_")) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatItalic,
                            contentDescription = "Insert italic",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    LiquidGlassPill(
                        tint = palette.surfaceElevated.copy(alpha = 0.55f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        onClick = { onValueChange(appendToken(value, "`code`")) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = "Insert inline code",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardLivePreviewCard(
    blueprint: NoteTypeBlueprint,
    values: Map<String, String>,
    isClozeType: Boolean,
) {
    val palette = LocalRecallColors.current
    val frontPrimary = blueprint.front.fieldKeys
        .filterNot { it in BILINGUAL_CONTEXT_FIELD_KEYS }
        .mapNotNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString("\n")
    val frontContext = blueprint.front.fieldKeys
        .filter { it in BILINGUAL_CONTEXT_FIELD_KEYS }
        .mapNotNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString("\n")
    val backPrimary = blueprint.back.fieldKeys
        .filterNot { it in BILINGUAL_CONTEXT_FIELD_KEYS }
        .mapNotNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString("\n")
    val backExamples = blueprint.back.fieldKeys
        .filter { it in BILINGUAL_CONTEXT_FIELD_KEYS && it != "explanation" }
        .mapNotNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString("\n")
    val backExplanation = blueprint.back.fieldKeys
        .filter { it == "explanation" }
        .mapNotNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString("\n")

    LiquidGlassCard(
        elevated = true,
        tint = palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.07f),
        contentPadding = PaddingValues(RecallSpacing.m),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
            Text(
                text = "FRONT PREVIEW",
                style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
                color = palette.accent,
            )
            Text(
                text = if (frontPrimary.isEmpty() && frontContext.isEmpty()) {
                    AnnotatedString("Enter text to preview front side")
                } else {
                    renderEditorStyledText(
                        source = frontPrimary.ifEmpty { frontContext },
                        palette = palette,
                        isCloze = isClozeType,
                        revealed = false,
                    )
                },
                style = RecallTypography.cardTitle,
                color = if (frontPrimary.isEmpty() && frontContext.isEmpty()) palette.textTertiary else palette.textPrimary,
            )
            if (frontPrimary.isNotEmpty() && frontContext.isNotEmpty()) {
                Text(
                    text = renderEditorStyledText(
                        source = frontContext,
                        palette = palette,
                        isCloze = false,
                        revealed = true,
                    ),
                    style = RecallTypography.body.copy(fontStyle = FontStyle.Italic),
                    color = palette.textSecondary,
                )
            }

            HorizontalDivider(color = palette.separator)

            Text(
                text = "BACK PREVIEW",
                style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
                color = palette.mastered,
            )
            Text(
                text = if (backPrimary.isEmpty() && backExamples.isEmpty() && backExplanation.isEmpty()) {
                    AnnotatedString("Enter text to preview back side")
                } else {
                    renderEditorStyledText(
                        source = backPrimary.ifEmpty { backExamples.ifEmpty { backExplanation } },
                        palette = palette,
                        isCloze = isClozeType,
                        revealed = true,
                    )
                },
                style = RecallTypography.body,
                color = if (backPrimary.isEmpty() && backExamples.isEmpty() && backExplanation.isEmpty()) {
                    palette.textTertiary
                } else {
                    palette.textPrimary
                },
            )
            if (backPrimary.isNotEmpty() && backExamples.isNotEmpty()) {
                Text(
                    text = renderEditorStyledText(
                        source = backExamples,
                        palette = palette,
                        isCloze = false,
                        revealed = true,
                    ),
                    style = RecallTypography.body.copy(fontStyle = FontStyle.Italic),
                    color = palette.textSecondary,
                )
            }
            if ((backPrimary.isNotEmpty() || backExamples.isNotEmpty()) && backExplanation.isNotEmpty()) {
                Text(
                    text = renderEditorStyledText(
                        source = backExplanation,
                        palette = palette,
                        isCloze = false,
                        revealed = true,
                    ),
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun FormattingExampleRow(
    sample: String,
    syntax: String,
    palette: RecallPalette,
    isCloze: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Text(
            text = renderEditorStyledText(sample, palette, isCloze = isCloze, revealed = true),
            style = RecallTypography.body,
            color = palette.textPrimary,
        )
        Text(
            text = syntax,
            style = RecallTypography.caption.copy(fontFamily = FontFamily.Monospace),
            color = palette.textSecondary,
        )
    }
}

internal fun renderEditorStyledText(
    source: String,
    palette: RecallPalette,
    isCloze: Boolean,
    revealed: Boolean,
): AnnotatedString {
    val segments = if (isCloze || ClozeParser.containsCloze(source)) {
        ClozeParser.renderSegments(source, activeGroup = null, revealed = revealed)
    } else {
        InlineMarkdown.parse(source)
    }
    return buildAnnotatedString {
        for (segment in segments) {
            val start = length
            append(segment.text)
            val end = length
            if (segment.bold || segment.italic || segment.code || segment.isClozeBlank || segment.isClozeRevealed) {
                addStyle(
                    SpanStyle(
                        fontWeight = if (segment.bold || segment.isClozeBlank || segment.isClozeRevealed) {
                            FontWeight.Bold
                        } else {
                            null
                        },
                        fontStyle = if (segment.italic) FontStyle.Italic else null,
                        fontFamily = if (segment.code) FontFamily.Monospace else null,
                        color = when {
                            segment.isClozeBlank || segment.isClozeRevealed -> palette.accent
                            else -> Color.Unspecified
                        },
                        background = when {
                            segment.code -> palette.surfaceElevated
                            segment.isClozeBlank || segment.isClozeRevealed -> palette.accent.copy(
                                alpha = if (palette.isDark) 0.24f else 0.14f,
                            )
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

private fun appendToken(current: String, token: String): String = when {
    current.isEmpty() -> token
    current.endsWith(" ") || current.endsWith("\n") -> current + token
    else -> "$current $token"
}
