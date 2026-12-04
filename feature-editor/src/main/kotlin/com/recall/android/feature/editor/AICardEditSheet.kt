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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private data class AIEditPreset(
    val chipLabel: String,
    val promptInstruction: String,
)

private val AI_EDIT_PRESETS = listOf(
    AIEditPreset(
        chipLabel = "+ Пример в предложении",
        promptInstruction = "Добавь естественный пример употребления в предложении с переводом",
    ),
    AIEditPreset(
        chipLabel = "+ Подробное пояснение",
        promptInstruction = "Добавь понятное пояснение грамматики и контекста, когда это уместно",
    ),
    AIEditPreset(
        chipLabel = "+ Упростить",
        promptInstruction = "Упрости формулировку карточки, сделай её короче и легче для запоминания",
    ),
    AIEditPreset(
        chipLabel = "+ Произношение",
        promptInstruction = "Добавь или улучши подсказку произношения и ударение",
    ),
)

/**
 * Bottom sheet for editing or enriching a card via AI (Claude Opus 5.5 by default)
 * using either typed instructions, quick preset chips, or Spokenly-style Deepgram Nova-3
 * voice dictation. Previews all updated fields before applying them to the card editor.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AICardEditSheet(
    blueprint: NoteTypeBlueprint,
    currentValues: Map<String, String>,
    aiCardService: AICardService,
    existingFieldContents: CardFieldValues = emptyMap(),
    settingsRepository: SettingsRepository? = null,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
    onApply: (updatedValues: Map<String, String>) -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val settings by remember(settingsRepository) {
        settingsRepository?.observeSettings() ?: flowOf(null)
    }.collectAsState(initial = null)
    val badges = remember(settings) { resolveActiveAIModelBadges(settings) }

    var instruction by remember { mutableStateOf("") }
    var isEditing by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var editJob by remember { mutableStateOf<Job?>(null) }
    var previewValues by remember { mutableStateOf<Map<String, String>?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val dictation = rememberSpokenlyDictationController(
        aiCardService = aiCardService,
        hapticsService = hapticsService,
        onBeforeStart = { errorMessage = null },
        onTranscript = { transcript ->
            val trimmed = transcript.trim()
            if (trimmed.isNotEmpty()) {
                instruction = if (instruction.isBlank()) trimmed else "$instruction $trimmed"
            }
        },
        onError = { err -> errorMessage = err },
    )

    LaunchedEffect(isEditing) {
        if (isEditing) {
            elapsedSeconds = 0L
            while (true) {
                delay(1_000L)
                elapsedSeconds += 1L
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            editJob?.cancel()
        }
    }

    fun runAIEdit() {
        val trimmedInstruction = instruction.trim()
        if (trimmedInstruction.isEmpty() || isEditing) return

        val existingFields: CardFieldValues = buildMap {
            for (field in blueprint.fields) {
                val text = currentValues[field.key].orEmpty().trim()
                val existingContent = existingFieldContents[field.key]
                if (text.isNotEmpty()) {
                    put(field.key, existingContent?.copy(text = text) ?: CardContent.text(text))
                } else if (existingContent != null && !existingContent.copy(text = "").isEmpty) {
                    put(field.key, existingContent.copy(text = ""))
                }
            }
        }

        errorMessage = null
        isEditing = true
        editJob?.cancel()
        editJob = scope.launch {
            try {
                val updated = aiCardService.editCard(
                    existingFields = existingFields,
                    blueprint = blueprint,
                    instruction = trimmedInstruction,
                )
                isEditing = false
                previewValues = updated.mapValues { it.value.text }
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
            } catch (_: CancellationException) {
                isEditing = false
            } catch (err: Exception) {
                isEditing = false
                errorMessage = err.message ?: "AI edit failed. Please try again."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    fun cancelAIEdit() {
        editJob?.cancel()
        editJob = null
        isEditing = false
        hapticsService?.selection()
    }

    val canRun = instruction.trim().isNotEmpty() && !isEditing && !dictation.isRecording && !dictation.isTranscribing

    ModalBottomSheet(
        onDismissRequest = {
            if (dictation.isRecording) dictation.onCancelRecording()
            editJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "AI Edit",
                onDismiss = {
                    if (dictation.isRecording) dictation.onCancelRecording()
                    editJob?.cancel()
                    onDismiss()
                },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                ActiveAIModelBadgeRow(
                    llmLabel = badges.llmLabel,
                    sttLabel = badges.sttLabel,
                )

                // Spokenly-style Deepgram Nova-3 voice dictation trigger
                SpokenlyDictationBar(
                    controller = dictation,
                    sttLabel = badges.sttLabel,
                    idleLabel = "Dictate",
                    enabled = !isEditing,
                )

                // Instruction text box
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "What should AI change or add?",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                    OutlinedTextField(
                        value = instruction,
                        onValueChange = {
                            instruction = it
                            errorMessage = null
                        },
                        placeholder = {
                            Text(
                                text = "Например: добавь пример в предложении на сербском с переводом на русский и поясни, когда это уместно",
                                color = palette.textTertiary,
                            )
                        },
                        textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                        minLines = 3,
                        maxLines = 6,
                        enabled = !isEditing,
                        shape = RoundedCornerShape(RecallRadii.control),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.separator,
                            focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.72f),
                            unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.48f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Quick one-tap preset chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    AI_EDIT_PRESETS.forEach { preset ->
                        val isActive = instruction.contains(preset.promptInstruction, ignoreCase = true)
                        LiquidGlassPill(
                            tint = if (isActive) {
                                palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                            } else {
                                palette.surfaceElevated.copy(alpha = 0.65f)
                            },
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                            onClick = if (!isEditing) {
                                {
                                    instruction = if (instruction.isBlank()) {
                                        preset.promptInstruction
                                    } else if (isActive) {
                                        instruction
                                    } else {
                                        "${instruction.trimEnd('.', ' ')}. ${preset.promptInstruction}"
                                    }
                                    errorMessage = null
                                    hapticsService?.selection()
                                }
                            } else {
                                null
                            },
                        ) {
                            Text(
                                text = preset.chipLabel,
                                style = RecallTypography.caption.copy(
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isActive) palette.accent else palette.textPrimary,
                            )
                        }
                    }
                }

                // Error banner
                if (errorMessage != null) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = RecallTypography.caption,
                            color = palette.warning,
                        )
                    }
                }

                // Active AI editing progress indicator
                AnimatedVisibility(visible = isEditing) {
                    LiquidGlassCard(
                        elevated = true,
                        tint = palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.07f),
                        contentPadding = PaddingValues(RecallSpacing.m),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.4.dp,
                                color = palette.accent,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${badges.llmLabel} is updating your card…",
                                    style = RecallTypography.body.copy(fontWeight = FontWeight.Medium),
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "${formatTimer(elapsedSeconds.toInt())} elapsed",
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                            }
                            TextButton(onClick = { cancelAIEdit() }) {
                                Text(
                                    text = "Cancel",
                                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.error,
                                )
                            }
                        }
                    }
                }

                // Updated fields preview before applying
                val resultFields = previewValues
                if (resultFields != null && !isEditing) {
                    AIEditPreviewCard(
                        blueprint = blueprint,
                        originalValues = currentValues,
                        updatedValues = resultFields,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RecallSecondaryButton(
                            text = "Retry",
                            icon = Icons.Rounded.Refresh,
                            enabled = canRun,
                            contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
                            onClick = { runAIEdit() },
                        )
                        RecallPrimaryButton(
                            text = "Apply",
                            icon = Icons.Rounded.Check,
                            onClick = {
                                val merged = buildMap {
                                    putAll(currentValues)
                                    for (field in blueprint.fields) {
                                        val updated = resultFields[field.key]
                                        if (updated != null) {
                                            put(field.key, updated)
                                        }
                                    }
                                    // Preserve any additional keys returned by the model
                                    resultFields.forEach { (k, v) ->
                                        if (k !in this && v.isNotBlank()) {
                                            put(k, v)
                                        }
                                    }
                                }
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                onApply(merged)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (!isEditing) {
                    val aiGradient = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF8C4DF2), Color(0xFFD94099), Color(0xFFFA8C40)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .alpha(if (canRun) 1f else 0.45f)
                            .background(aiGradient)
                            .clickable(enabled = canRun) { runAIEdit() }
                            .padding(vertical = RecallSpacing.m),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(RecallSpacing.xs))
                        Text(
                            text = "Edit card with AI",
                            style = RecallTypography.button,
                            color = Color.White,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(RecallSpacing.s))
            }
        }
    }
}

@Composable
private fun AIEditPreviewCard(
    blueprint: NoteTypeBlueprint,
    originalValues: Map<String, String>,
    updatedValues: Map<String, String>,
) {
    val palette = LocalRecallColors.current
    val visibleFields = remember(blueprint, updatedValues) {
        blueprint.fields.filter { field ->
            updatedValues[field.key]?.trim()?.isNotEmpty() == true
        }
    }
    val changedCount = remember(visibleFields, originalValues, updatedValues) {
        visibleFields.count { field ->
            originalValues[field.key].orEmpty().trim() != updatedValues[field.key].orEmpty().trim()
        }
    }

    LiquidGlassCard(
        elevated = true,
        tint = palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.07f),
        contentPadding = PaddingValues(RecallSpacing.m),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "UPDATED CARD PREVIEW",
                    style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent,
                )
                Text(
                    text = when (changedCount) {
                        0 -> "No changes"
                        1 -> "1 field updated"
                        else -> "$changedCount fields updated"
                    },
                    style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                    color = if (changedCount > 0) palette.success else palette.textSecondary,
                )
            }

            if (visibleFields.isEmpty()) {
                Text(
                    text = "AI returned empty fields. Try rephrasing your instruction.",
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                )
            } else {
                visibleFields.forEachIndexed { index, field ->
                    if (index > 0) {
                        HorizontalDivider(color = palette.separator)
                    }
                    val before = originalValues[field.key].orEmpty().trim()
                    val after = updatedValues[field.key].orEmpty().trim()
                    val isAdded = before.isEmpty() && after.isNotEmpty()
                    val isModified = before.isNotEmpty() && before != after

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = field.displayName,
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textSecondary,
                            )
                            if (isAdded || isModified) {
                                val badgeColor = if (isAdded) palette.success else palette.accent
                                LiquidGlassPill(
                                    tint = badgeColor.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = if (isAdded) "Added" else "Updated",
                                        style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
                                        color = badgeColor,
                                    )
                                }
                            }
                        }

                        if (isModified) {
                            Text(
                                text = before,
                                style = RecallTypography.caption.copy(
                                    textDecoration = TextDecoration.LineThrough,
                                ),
                                color = palette.textTertiary,
                            )
                        }

                        Text(
                            text = after,
                            style = RecallTypography.body,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }
    }
}
