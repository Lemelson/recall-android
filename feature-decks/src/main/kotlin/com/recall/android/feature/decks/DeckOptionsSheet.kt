package com.recall.android.feature.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.glass.RecallSectionHeader
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallAvatarPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.designsystem.tokens.parseHexColor
import com.recall.android.domain.model.Deck
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerRegistry
import kotlinx.coroutines.launch

/**
 * Deck options bottom sheet:
 * - Daily new cards / reviews limits (clamped >= 0, persisted immediately)
 * - Deck accent color picker
 * - Default reverse-cards toggle (when note type supports reverse)
 * - Archive deck toggle
 * - Learning algorithm selector link + schema-driven [AlgorithmConfigForm]
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckOptionsSheet(
    deck: Deck,
    deckRepository: DeckRepository,
    hapticsService: HapticsService? = null,
    onOpenAlgorithmPicker: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var newCardsLimit by remember(deck.id, deck.newCardsPerDayLimit) {
        mutableIntStateOf(deck.newCardsPerDayLimit.coerceAtLeast(0))
    }
    var reviewsLimit by remember(deck.id, deck.reviewsPerDayLimit) {
        mutableIntStateOf(deck.reviewsPerDayLimit.coerceAtLeast(0))
    }
    var selectedColorHex by remember(deck.id, deck.colorHex) {
        mutableStateOf(deck.colorHex)
    }
    var reverseDefault by remember(deck.id, deck.schedulerConfig) {
        mutableStateOf(deck.defaultReverseCardsEnabled)
    }
    var isArchived by remember(deck.id, deck.isArchived) {
        mutableStateOf(deck.isArchived)
    }
    var currentConfig by remember(deck.id, deck.schedulerConfig) {
        mutableStateOf(deck.schedulerConfig)
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val scheduler = remember(deck.schedulerType) {
        SchedulerRegistry.shared.schedulerOrDefault(deck.schedulerType)
    }
    val algorithmTitle = remember(deck.schedulerType) {
        schedulerDisplayTitle(deck.schedulerType)
    }

    fun persistOptions(
        newLimit: Int = newCardsLimit,
        reviewLimit: Int = reviewsLimit,
        config: SchedulerConfig = currentConfig,
        colorHex: String? = selectedColorHex,
        notifySuccess: Boolean = false,
    ) {
        scope.launch {
            runCatching {
                deckRepository.updateDeckOptions(
                    deckId = deck.id,
                    schedulerType = deck.schedulerType,
                    schedulerConfig = config,
                    newCardsPerDayLimit = newLimit.coerceAtLeast(0),
                    reviewsPerDayLimit = reviewLimit.coerceAtLeast(0),
                    colorHex = colorHex,
                )
            }.onSuccess {
                if (notifySuccess) {
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                }
            }.onFailure { err ->
                errorMessage = "Couldn't save deck options. ${err.message.orEmpty()}"
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Deck options",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.l),
            ) {
                // Daily limits
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    RecallSectionHeader(title = "Daily limits")
                    LiquidGlassCard(contentPadding = PaddingValues(RecallSpacing.m)) {
                        LimitStepperRow(
                            title = "New cards per day",
                            value = newCardsLimit,
                            caption = "How many unseen cards enter study each day. 0 stops introducing new cards.",
                            onValueChange = { next ->
                                val clamped = next.coerceIn(0, 9_999)
                                newCardsLimit = clamped
                                persistOptions(newLimit = clamped)
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = RecallSpacing.m),
                            color = palette.separator,
                        )
                        LimitStepperRow(
                            title = "Reviews per day",
                            value = reviewsLimit,
                            caption = "Cap on due reviews per day. 0 means no limit.",
                            onValueChange = { next ->
                                val clamped = next.coerceIn(0, 9_999)
                                reviewsLimit = clamped
                                persistOptions(reviewLimit = clamped)
                            },
                        )
                    }
                }

                // Study & appearance
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    RecallSectionHeader(title = "Deck preferences")
                    LiquidGlassCard(contentPadding = PaddingValues(RecallSpacing.m)) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.m)) {
                            // Accent color picker
                            Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                                Text(
                                    text = "Accent color",
                                    style = RecallTypography.body,
                                    color = palette.textPrimary,
                                )
                                DeckColorSwatchesRow(
                                    selectedHex = selectedColorHex,
                                    onSelectHex = { hex ->
                                        selectedColorHex = hex
                                        hapticsService?.selection()
                                        persistOptions(colorHex = hex)
                                    },
                                )
                            }

                            if (deck.noteType.supportsReverse) {
                                HorizontalDivider(color = palette.separator)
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
                                            text = "Reverse cards by default",
                                            style = RecallTypography.body,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "Pre-enable bidirectional cards when adding or importing.",
                                            style = RecallTypography.caption,
                                            color = palette.textTertiary,
                                        )
                                    }
                                    Switch(
                                        checked = reverseDefault,
                                        onCheckedChange = { checked ->
                                            reverseDefault = checked
                                            val updated = currentConfig.withValue(
                                                DECK_OPTION_DEFAULT_REVERSE_KEY,
                                                if (checked) 1.0 else 0.0,
                                            )
                                            currentConfig = updated
                                            hapticsService?.selection()
                                            persistOptions(config = updated)
                                        },
                                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                                    )
                                }
                            }

                            HorizontalDivider(color = palette.separator)

                            // Archive switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Archive,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Archive this deck",
                                        style = RecallTypography.body,
                                        color = palette.textPrimary,
                                    )
                                    Text(
                                        text = "Archived decks move out of Home and are excluded from study and forecasts. Progress is kept.",
                                        style = RecallTypography.caption,
                                        color = palette.textTertiary,
                                    )
                                }
                                Switch(
                                    checked = isArchived,
                                    onCheckedChange = { checked ->
                                        isArchived = checked
                                        scope.launch {
                                            runCatching {
                                                deckRepository.setArchived(deck.id, checked)
                                            }.onSuccess {
                                                hapticsService?.selection()
                                            }.onFailure { err ->
                                                isArchived = !checked
                                                errorMessage = "The archive setting was not saved. ${err.message.orEmpty()}"
                                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                            }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                                )
                            }
                        }
                    }
                }

                // Algorithm settings
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    RecallSectionHeader(
                        title = "Algorithm settings",
                        trailing = {
                            LiquidGlassPill(
                                tint = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                                contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
                                onClick = onOpenAlgorithmPicker,
                            ) {
                                Text(
                                    text = algorithmTitle,
                                    style = RecallTypography.caption,
                                    color = palette.accent,
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Change algorithm",
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                    )
                    LiquidGlassCard(contentPadding = PaddingValues(RecallSpacing.m)) {
                        AlgorithmConfigForm(
                            scheduler = scheduler,
                            config = currentConfig,
                            onSave = { updatedConfig ->
                                // Preserve the defaultReverseCards key even if user reset scheduler defaults
                                val merged = if (deck.noteType.supportsReverse) {
                                    updatedConfig.withValue(
                                        DECK_OPTION_DEFAULT_REVERSE_KEY,
                                        if (reverseDefault) 1.0 else 0.0,
                                    )
                                } else {
                                    updatedConfig
                                }
                                currentConfig = merged
                                persistOptions(config = merged, notifySuccess = true)
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(RecallSpacing.xl))
            }
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Couldn't save deck options") },
            text = { Text(errorMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) {
                    Text("OK")
                }
            },
        )
    }
}

@Composable
private fun LimitStepperRow(
    title: String,
    value: Int,
    caption: String,
    onValueChange: (Int) -> Unit,
) {
    val palette = LocalRecallColors.current
    var textValue by remember(value) { mutableStateOf(value.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            Text(
                text = title,
                style = RecallTypography.body,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            RecallGlassIconButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Decrease $title",
                size = 36.dp,
                enabled = value > 0,
                onClick = {
                    val step = if (value >= 50) 10 else 5
                    onValueChange((value - step).coerceAtLeast(0))
                },
            )
            OutlinedTextField(
                value = textValue,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    textValue = digits
                    digits.toIntOrNull()?.let { onValueChange(it.coerceIn(0, 9_999)) }
                },
                singleLine = true,
                textStyle = RecallTypography.subheadline.copy(color = palette.textPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(RecallRadii.small),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.separator,
                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                ),
                modifier = Modifier.width(78.dp),
            )
            RecallGlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Increase $title",
                size = 36.dp,
                enabled = value < 9_999,
                onClick = {
                    val step = if (value >= 50) 10 else 5
                    onValueChange((value + step).coerceAtMost(9_999))
                },
            )
        }
        Text(
            text = caption,
            style = RecallTypography.caption,
            color = palette.textTertiary,
        )
    }
}

@Composable
internal fun DeckColorSwatchesRow(
    selectedHex: String?,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RecallAvatarPalette.hexStrings.forEach { hex ->
            val swatchColor = parseHexColor(hex)
            val isSelected = selectedHex?.removePrefix("#")?.equals(hex, ignoreCase = true) == true
            val label = RecallAvatarPalette.accessibilityName(hex)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatchColor, CircleShape)
                    .then(
                        if (isSelected) {
                            Modifier.border(2.5.dp, palette.textPrimary, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .semantics { contentDescription = label }
                    .clickable { onSelectHex(hex) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
