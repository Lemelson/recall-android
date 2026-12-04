package com.recall.android.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.launch

/**
 * Self-contained sheet for moving a card to another compatible deck (matching [noteTypeId]).
 * 1:1 parity with iOS `MoveCardSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveCardSheet(
    cardId: String,
    currentDeckId: String,
    noteTypeId: NoteTypeIdentifier,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
    onMoved: (targetDeckId: String) -> Unit = {},
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val decks by deckRepository.observeDecks(includeArchived = false).collectAsState(initial = emptyList())
    val compatibleDecks = remember(decks, noteTypeId) {
        decks.filter { it.noteTypeId == noteTypeId }
            .sortedBy { it.name.lowercase() }
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Move card",
                onDismiss = onDismiss,
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                if (errorMessage != null) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                            modifier = Modifier.padding(bottom = RecallSpacing.xs),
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
                }

                if (compatibleDecks.isEmpty()) {
                    item {
                        Text(
                            text = "No compatible decks available for this card template.",
                            style = RecallTypography.body,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(vertical = RecallSpacing.l),
                        )
                    }
                } else {
                    items(compatibleDecks, key = { it.id }) { target ->
                        val isCurrent = target.id == currentDeckId
                        LiquidGlassCard(
                            tint = if (isCurrent) {
                                palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.08f)
                            } else {
                                null
                            },
                            contentPadding = PaddingValues(RecallSpacing.m),
                            onClick = {
                                if (isCurrent) {
                                    onDismiss()
                                    return@LiquidGlassCard
                                }
                                errorMessage = null
                                scope.launch {
                                    runCatching {
                                        cardRepository.moveCard(cardId, target.id)
                                    }.onSuccess {
                                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                        onMoved(target.id)
                                        onDismiss()
                                    }.onFailure { err ->
                                        hapticsService?.notify(HapticsService.Notify.ERROR)
                                        errorMessage = err.message
                                            ?: "Couldn't move the card. It stayed in its current deck — try again."
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.name,
                                        style = RecallTypography.cardTitle,
                                        color = palette.textPrimary,
                                    )
                                    if (isCurrent) {
                                        Text(
                                            text = "Current deck",
                                            style = RecallTypography.caption,
                                            color = palette.textSecondary,
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Current deck",
                                        tint = palette.accent,
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(RecallSpacing.l)) }
            }
        }
    }
}
