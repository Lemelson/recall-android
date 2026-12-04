package com.recall.android.feature.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.Deck
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.coroutines.launch

/**
 * Full-height Liquid Glass bottom sheet for choosing among all 7 Recall learning algorithms:
 * Fast review, SM-2, FSRS-5, FSRS-6, Language learning, Medical learning, and Problem solving (Math).
 *
 * Applies the selected preset atomically via [DeckRepository.applyPreset].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearningAlgorithmPickerSheet(
    deck: Deck,
    deckRepository: DeckRepository,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
    onPresetApplied: (LearningAlgorithmPreset) -> Unit = {},
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var selectedId by remember(deck.id, deck.schedulerType) { mutableStateOf(deck.schedulerType) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Choose learning algorithm",
                onDismiss = onDismiss,
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                if (errorMessage != null) {
                    item {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = RecallTypography.caption,
                            color = palette.error,
                        )
                    }
                }

                items(LearningAlgorithmCatalog.all, key = { it.id.rawValue }) { preset ->
                    val isLocked = preset.isLocked()
                    val isSelected = selectedId == preset.id && !isLocked
                    AlgorithmPresetCard(
                        preset = preset,
                        isSelected = isSelected,
                        isLocked = isLocked,
                        onClick = {
                            if (isLocked) {
                                hapticsService?.notify(HapticsService.Notify.WARNING)
                                return@AlgorithmPresetCard
                            }
                            if (preset.id == selectedId) return@AlgorithmPresetCard
                            val previous = selectedId
                            selectedId = preset.id
                            errorMessage = null
                            scope.launch {
                                runCatching {
                                    deckRepository.applyPreset(deck.id, preset)
                                }.onSuccess {
                                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                    onPresetApplied(preset)
                                }.onFailure { err ->
                                    selectedId = previous
                                    errorMessage = err.message ?: "Couldn't switch learning algorithm."
                                    hapticsService?.notify(HapticsService.Notify.ERROR)
                                }
                            }
                        },
                    )
                }

                item { Spacer(modifier = Modifier.height(RecallSpacing.l)) }
            }
        }
    }
}

@Composable
private fun AlgorithmPresetCard(
    preset: LearningAlgorithmPreset,
    isSelected: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val borderColor = if (isSelected) palette.accent else Color.Transparent

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected) 2.dp else 0.dp,
                color = borderColor,
                shape = RoundedCornerShape(RecallRadii.card),
            ),
        elevated = isSelected,
        tint = if (isSelected) {
            palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f)
        } else {
            null
        },
        contentPadding = PaddingValues(RecallSpacing.l),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .background(
                            color = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f),
                            shape = RoundedCornerShape(14.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = schedulerIcon(preset.id),
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Text(
                    text = preset.title,
                    style = RecallTypography.sectionTitle.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )

                SelectionBadge(isSelected = isSelected, isLocked = isLocked)
            }

            if (!preset.baseFamily.isNullOrBlank()) {
                LiquidGlassPill(
                    tint = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = preset.baseFamily.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.accent,
                    )
                }
            }

            Text(
                text = preset.summary,
                style = RecallTypography.body,
                color = palette.textSecondary,
            )

            preset.recommendedNewCardsPerDay?.let { recommended ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = LearningAlgorithmPreset.recommendedLimitText(recommended),
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionBadge(isSelected: Boolean, isLocked: Boolean) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(10.dp)
    when {
        isLocked -> {
            val lockTint = Color(0xFF9E8CFA)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(lockTint.copy(alpha = 0.18f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked",
                    tint = lockTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        isSelected -> {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(palette.accent, shape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = palette.onAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        else -> {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .border(1.5.dp, palette.separator, shape),
            )
        }
    }
}
