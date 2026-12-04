package com.recall.android.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import kotlinx.coroutines.launch

/**
 * Unified Add & Edit card screen with 1:1 parity to iOS `AddCardsView` & `EditCardView`:
 * - Add mode (`cardId == null`): continuous flow creation (saves card, keeps sticky tags,
 *   increments added badge, clears fields for next card).
 * - Edit mode (`cardId != null`): pre-populates card fields & tags, offers Move Card action,
 *   saves updates and navigates back on success.
 * - Optional AI Card Editor (`aiCardService != null`): opens [AICardEditSheet] with Spokenly-style
 *   Deepgram Nova-3 voice dictation & Claude Opus 5.5 editing for both new drafts and existing cards.
 */
@Composable
fun AddEditCardScreen(
    deckId: String,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    cardId: String? = null,
    hapticsService: HapticsService? = null,
    onNavigateBack: () -> Unit,
    onCardSaved: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    aiCardService: AICardService? = null,
    settingsRepository: SettingsRepository? = null,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()
    val isEditMode = cardId != null

    val deck by deckRepository.observeDeck(deckId).collectAsState(initial = null)
    val existingDeckCards by cardRepository.observeCards(deckId).collectAsState(initial = emptyList())
    val existingCardWithStates by remember(cardId) {
        if (cardId != null) cardRepository.observeCard(cardId) else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)

    var values by remember(deckId, cardId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var tags by remember(deckId, cardId) { mutableStateOf<List<String>>(emptyList()) }
    var reverse by remember(deckId) { mutableStateOf(false) }
    var initializedReverse by remember(deckId) { mutableStateOf(false) }
    var initializedEditCard by remember(cardId) { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var showAIEditSheet by remember { mutableStateOf(false) }
    var addedCount by remember(deckId) { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Populate default reverse preference from deck config / language template
    LaunchedEffect(deck) {
        val currentDeck = deck ?: return@LaunchedEffect
        if (!isEditMode && !initializedReverse) {
            val savedDefault = currentDeck.schedulerConfig["defaultReverseCards"]
            reverse = when {
                savedDefault != null -> savedDefault >= 0.5
                currentDeck.noteTypeId == NoteTypeIdentifier.LANGUAGE_TRIPLE ||
                    currentDeck.noteTypeId == NoteTypeIdentifier.SERBIAN_TRAVEL -> true
                else -> false
            }
            initializedReverse = true
        }
    }

    // Populate fields when editing an existing card
    LaunchedEffect(existingCardWithStates) {
        val loaded = existingCardWithStates?.card ?: return@LaunchedEffect
        if (isEditMode && !initializedEditCard) {
            values = loaded.fieldValues.mapValues { it.value.text }
            tags = loaded.tags
            initializedEditCard = true
        }
    }

    val blueprint = existingCardWithStates?.card?.noteType ?: deck?.noteType
    val tagSuggestions = remember(existingDeckCards) {
        existingDeckCards.flatMap { it.card.tags }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    val canSave = remember(blueprint, values, saving) {
        if (blueprint == null || saving) return@remember false
        val required = blueprint.fields.filter { it.isRequired }
        val toCheck = if (required.isEmpty()) blueprint.fields.take(1) else required
        toCheck.all { field -> !values[field.key].orEmpty().trim().isEmpty() }
    }

    fun performSave() {
        val activeBlueprint = blueprint ?: return
        if (!canSave) return
        val existingContents = existingCardWithStates?.card?.fieldValues.orEmpty()
        val fieldValues: CardFieldValues = buildMap {
            for (field in activeBlueprint.fields) {
                val trimmed = values[field.key].orEmpty().trim()
                val existingContent = existingContents[field.key]
                if (trimmed.isNotEmpty()) {
                    put(field.key, existingContent?.copy(text = trimmed) ?: CardContent.text(trimmed))
                } else if (existingContent != null && !existingContent.copy(text = "").isEmpty) {
                    put(field.key, existingContent.copy(text = ""))
                }
            }
        }
        saving = true
        errorMessage = null
        scope.launch {
            if (cardId != null) {
                runCatching {
                    cardRepository.updateCard(
                        cardId = cardId,
                        fieldValues = fieldValues,
                        tags = tags,
                    )
                }.onSuccess {
                    saving = false
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                    onCardSaved?.invoke()
                    onNavigateBack()
                }.onFailure { err ->
                    saving = false
                    hapticsService?.notify(HapticsService.Notify.ERROR)
                    errorMessage = err.message ?: "Couldn't save the card. Your edits are still here — try again."
                }
            } else {
                runCatching {
                    cardRepository.addCard(
                        deckId = deckId,
                        fieldValues = fieldValues,
                        reverse = reverse && activeBlueprint.supportsReverse,
                        tags = tags,
                    )
                }.onSuccess {
                    saving = false
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                    addedCount += 1
                    // Sticky tags (like Anki/iOS): clear only field values for rapid batch entry
                    values = emptyMap()
                    onCardSaved?.invoke()
                }.onFailure { err ->
                    saving = false
                    hapticsService?.notify(HapticsService.Notify.ERROR)
                    errorMessage = err.message ?: "Couldn't add the card. Please try again."
                }
            }
        }
    }

    LiquidGlassBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = if (isEditMode) "Edit card" else "Add cards",
                subtitle = when {
                    isEditMode -> deck?.name
                    addedCount > 0 -> "$addedCount added · ${deck?.name.orEmpty()}"
                    else -> deck?.name
                },
                navigationIcon = {
                    RecallGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                    )
                },
                actions = {
                    if (aiCardService != null && blueprint != null) {
                        RecallGlassIconButton(
                            icon = Icons.Rounded.AutoAwesome,
                            contentDescription = "AI Edit card",
                            tint = if (palette.isDark) Color(0xFFC4A0FF) else Color(0xFF8C4DF2),
                            onClick = {
                                showAIEditSheet = true
                                hapticsService?.selection()
                            },
                        )
                    }
                    if (isEditMode && existingCardWithStates != null) {
                        RecallGlassIconButton(
                            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                            contentDescription = "Move card to another deck",
                            onClick = { showMoveSheet = true },
                        )
                    }
                    RecallGlassIconButton(
                        icon = Icons.Rounded.Check,
                        contentDescription = if (isEditMode) "Save card" else "Save and add next",
                        tint = palette.accent,
                        selected = canSave,
                        enabled = canSave,
                        onClick = { performSave() },
                    )
                },
            )

            if (blueprint == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Loading card template…",
                        style = RecallTypography.body,
                        color = palette.textSecondary,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(RecallSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    CardFieldsEditor(
                        blueprint = blueprint,
                        values = values,
                        onValueChange = { key, text ->
                            values = values + (key to text)
                            errorMessage = null
                        },
                        tags = tags,
                        onTagsChange = { tags = it },
                        tagSuggestions = tagSuggestions,
                        showPreview = showPreview,
                        onTogglePreview = {
                            showPreview = !showPreview
                            hapticsService?.selection()
                        },
                        headerAction = if (aiCardService != null) {
                            {
                                val aiViolet = Color(0xFF8C4DF2)
                                LiquidGlassPill(
                                    tint = aiViolet.copy(alpha = if (palette.isDark) 0.28f else 0.14f),
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                                    onClick = {
                                        showAIEditSheet = true
                                        hapticsService?.selection()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (palette.isDark) Color(0xFFC4A0FF) else aiViolet,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "AI Edit",
                                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (palette.isDark) Color(0xFFD8C2FF) else aiViolet,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )

                    if (!isEditMode) {
                        Text(
                            text = "Tip: tap the checkmark or button below to save and immediately start the next card.",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                        )

                        if (blueprint.supportsReverse) {
                            HorizontalDivider(color = palette.separator)
                            LiquidGlassCard(contentPadding = PaddingValues(RecallSpacing.m)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Reverse cards",
                                            style = RecallTypography.body,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "Study this card in both directions",
                                            style = RecallTypography.caption,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = reverse,
                                        onCheckedChange = {
                                            reverse = it
                                            hapticsService?.selection()
                                        },
                                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                                    )
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = RecallTypography.caption,
                                color = palette.error,
                            )
                        }
                    }

                    RecallPrimaryButton(
                        text = if (isEditMode) "Save changes" else "Save & add next",
                        icon = Icons.Rounded.Check,
                        enabled = canSave,
                        loading = saving,
                        onClick = { performSave() },
                    )

                    Spacer(modifier = Modifier.height(RecallSpacing.xl))
                }
            }
        }
    }

    if (showAIEditSheet && aiCardService != null && blueprint != null) {
        AICardEditSheet(
            blueprint = blueprint,
            currentValues = values,
            existingFieldContents = existingCardWithStates?.card?.fieldValues.orEmpty(),
            aiCardService = aiCardService,
            settingsRepository = settingsRepository,
            hapticsService = hapticsService,
            onDismiss = { showAIEditSheet = false },
            onApply = { updatedValues ->
                values = updatedValues
                errorMessage = null
                showAIEditSheet = false
            },
        )
    }

    if (showMoveSheet && cardId != null && existingCardWithStates != null) {
        val loaded = existingCardWithStates!!.card
        MoveCardSheet(
            cardId = cardId,
            currentDeckId = loaded.deckId,
            noteTypeId = loaded.noteTypeId,
            deckRepository = deckRepository,
            cardRepository = cardRepository,
            hapticsService = hapticsService,
            onDismiss = { showMoveSheet = false },
            onMoved = {
                onCardSaved?.invoke()
                onNavigateBack()
            },
        )
    }
}
