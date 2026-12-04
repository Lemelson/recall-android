package com.recall.android.feature.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallDestructiveButton
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.Deck

private enum class CardActionsSheetMode {
    MAIN,
    PICK_DECK,
    CONFIRM_DELETE,
}

/**
 * Liquid Glass bottom sheet for in-session card actions:
 * Edit Card, Move Card (inline deck picker or external callback), Suspend/Unfreeze Card,
 * Reset Progress, and Delete Card (with inline confirmation).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardActionsSheet(
    isFrozen: Boolean,
    currentDeckId: String,
    availableDecks: List<Deck>,
    onDismiss: () -> Unit,
    onEditCard: () -> Unit,
    onMoveCardToDeck: (targetDeckId: String) -> Unit,
    onToggleFreeze: () -> Unit,
    onResetProgress: () -> Unit,
    onDeleteCard: () -> Unit,
    onRequestExternalMove: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalRecallColors.current
    var mode by remember { mutableStateOf(CardActionsSheetMode.MAIN) }
    val destinationDecks = remember(availableDecks, currentDeckId) {
        availableDecks.filter { it.id != currentDeckId && !it.isArchived }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            when (mode) {
                CardActionsSheetMode.MAIN -> {
                    RecallSheetHeader(
                        title = "Card Actions",
                        onDismiss = onDismiss,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(RecallSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        CardActionRow(
                            title = "Edit card",
                            icon = Icons.Rounded.Edit,
                            tint = palette.textPrimary,
                            onClick = {
                                onDismiss()
                                onEditCard()
                            },
                        )

                        CardActionRow(
                            title = "Move card",
                            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                            tint = palette.textPrimary,
                            subtitle = if (destinationDecks.isEmpty() && onRequestExternalMove == null) {
                                "No other decks available"
                            } else {
                                null
                            },
                            enabled = destinationDecks.isNotEmpty() || onRequestExternalMove != null,
                            onClick = {
                                if (onRequestExternalMove != null) {
                                    onDismiss()
                                    onRequestExternalMove()
                                } else {
                                    mode = CardActionsSheetMode.PICK_DECK
                                }
                            },
                        )

                        CardActionRow(
                            title = if (isFrozen) "Unfreeze card" else "Suspend / Freeze card",
                            icon = if (isFrozen) {
                                Icons.Rounded.PlayCircleOutline
                            } else {
                                Icons.Rounded.PauseCircleOutline
                            },
                            tint = palette.textPrimary,
                            onClick = {
                                onDismiss()
                                onToggleFreeze()
                            },
                        )

                        CardActionRow(
                            title = "Reset progress",
                            icon = Icons.Rounded.RestartAlt,
                            tint = palette.warning,
                            onClick = {
                                onDismiss()
                                onResetProgress()
                            },
                        )

                        CardActionRow(
                            title = "Delete card",
                            icon = Icons.Rounded.DeleteOutline,
                            tint = palette.error,
                            onClick = { mode = CardActionsSheetMode.CONFIRM_DELETE },
                        )

                        Spacer(modifier = Modifier.height(RecallSpacing.xs))
                    }
                }

                CardActionsSheetMode.PICK_DECK -> {
                    RecallSheetHeader(
                        title = "Move to Deck",
                        onDismiss = onDismiss,
                        trailingAction = {
                            RecallGlassIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to card actions",
                                tint = palette.textSecondary,
                                onClick = { mode = CardActionsSheetMode.MAIN },
                            )
                        },
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(RecallSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        items(destinationDecks, key = { it.id }) { deck ->
                            CardActionRow(
                                title = deck.name,
                                icon = Icons.Rounded.Folder,
                                tint = palette.accent,
                                onClick = {
                                    onDismiss()
                                    onMoveCardToDeck(deck.id)
                                },
                            )
                        }
                    }
                }

                CardActionsSheetMode.CONFIRM_DELETE -> {
                    RecallSheetHeader(
                        title = "Delete Card?",
                        onDismiss = onDismiss,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(RecallSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        Text(
                            text = "This permanently removes the card and its review history from this deck.",
                            style = RecallTypography.body,
                            color = palette.textSecondary,
                        )
                        RecallDestructiveButton(
                            text = "Delete Card",
                            icon = Icons.Rounded.DeleteOutline,
                            prominent = true,
                            onClick = {
                                onDismiss()
                                onDeleteCard()
                            },
                        )
                        RecallSecondaryButton(
                            text = "Cancel",
                            onClick = { mode = CardActionsSheetMode.MAIN },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardActionRow(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(RecallRadii.control)
    val effectiveTint = if (enabled) tint else palette.textTertiary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.72f else 0.85f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(RecallSpacing.m))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = RecallTypography.cardTitle,
                color = effectiveTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = RecallTypography.caption,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
