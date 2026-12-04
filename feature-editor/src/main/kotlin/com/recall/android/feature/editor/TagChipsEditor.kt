package com.recall.android.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

/**
 * Tag chips editor matching iOS `TagChipsEditor`:
 * - Wrapping Liquid Glass chips with one-tap removal
 * - Enter or comma commits new tags; leading `#` and duplicates are automatically stripped
 * - Optional quick suggestion chips from existing deck tags
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChipsEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    suggestions: List<String> = emptyList(),
    label: String = "Tags",
) {
    val palette = LocalRecallColors.current
    var input by remember { mutableStateOf("") }

    fun commitInput() {
        val pieces = input.split(',')
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() }
        if (pieces.isNotEmpty()) {
            val updated = tags.toMutableList()
            for (piece in pieces) {
                if (updated.none { it.equals(piece, ignoreCase = false) }) {
                    updated += piece
                }
            }
            onTagsChange(updated)
        }
        input = ""
    }

    val remainingSuggestions = remember(suggestions, tags) {
        suggestions.filter { s -> tags.none { it == s } }.take(8)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Text(
            text = label,
            style = RecallTypography.caption,
            color = palette.textSecondary,
        )

        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                tags.forEach { tag ->
                    LiquidGlassPill(
                        tint = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                        onClick = { onTagsChange(tags.filterNot { it == tag }) },
                    ) {
                        Text(
                            text = "#$tag",
                            style = RecallTypography.caption,
                            color = palette.accent,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove tag $tag",
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { raw ->
                    if (raw.contains(',')) {
                        input = raw
                        commitInput()
                    } else {
                        input = raw
                    }
                },
                placeholder = { Text("Add tag (Enter or comma)", color = palette.textTertiary) },
                singleLine = true,
                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commitInput() }),
                shape = RoundedCornerShape(RecallRadii.small),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.separator,
                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                ),
                modifier = Modifier.weight(1f),
            )
            RecallGlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Add tag",
                tint = palette.accent,
                enabled = input.trim().isNotEmpty(),
                onClick = { commitInput() },
            )
        }

        if (remainingSuggestions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
            ) {
                remainingSuggestions.forEach { suggestion ->
                    LiquidGlassPill(
                        tint = palette.surfaceElevated.copy(alpha = 0.65f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        onClick = { onTagsChange(tags + suggestion) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = suggestion,
                            style = RecallTypography.caption2,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
