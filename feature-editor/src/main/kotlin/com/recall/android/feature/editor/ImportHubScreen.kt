package com.recall.android.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.AnkiApkgImporter
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.PdfTextExtractor
import com.recall.android.domain.repository.SharingRepository

/**
 * Unified Import Hub screen matching iOS `ImportSourcePickerView`:
 * - Source picker for PDF, CSV/Excel, Paste notes, Anki `.apkg`, Quizlet, and `.recalldeck`
 * - Supports launching either scoped to a specific [deckId] or from Home (with deck selector chips)
 * - Routes directly into [PasteImportContent] (Paste / CSV / Quizlet) or [FileImportScreen] (Anki / PDF / `.recalldeck`)
 */
@Composable
fun ImportHubScreen(
    deckId: String?,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    sharingRepository: SharingRepository,
    ankiApkgImporter: AnkiApkgImporter,
    pdfTextExtractor: PdfTextExtractor,
    aiCardService: AICardService,
    hapticsService: HapticsService? = null,
    onNavigateBack: () -> Unit,
    onOpenAICreateWithText: (deckId: String, initialText: String) -> Unit,
    onImported: (addedCount: Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val allDecks by deckRepository.observeDecks(includeArchived = false).collectAsState(initial = emptyList())
    var selectedDeckId by remember(deckId) { mutableStateOf(deckId) }
    var activeSource by remember { mutableStateOf<ImportSourceKind?>(null) }

    val activeDeck = remember(allDecks, selectedDeckId) {
        allDecks.firstOrNull { it.id == selectedDeckId } ?: allDecks.firstOrNull()
    }

    when (val source = activeSource) {
        null -> {
            LiquidGlassBackground(modifier = modifier) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LiquidGlassTopBar(
                        title = "Import cards",
                        subtitle = activeDeck?.name,
                        navigationIcon = {
                            RecallGlassIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                onClick = onNavigateBack,
                            )
                        },
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(RecallSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        // Target deck selector when launched without a fixed deckId
                        if (deckId == null && allDecks.isNotEmpty()) {
                            item(key = "deck_selector") {
                                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                                    Text(
                                        text = "Import into deck",
                                        style = RecallTypography.caption,
                                        color = palette.textSecondary,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                                        items(allDecks, key = { it.id }) { candidate ->
                                            val selected = candidate.id == activeDeck?.id
                                            LiquidGlassPill(
                                                tint = if (selected) {
                                                    palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.16f)
                                                } else {
                                                    palette.surfaceElevated.copy(alpha = 0.65f)
                                                },
                                                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 7.dp),
                                                onClick = {
                                                    selectedDeckId = candidate.id
                                                    hapticsService?.selection()
                                                },
                                            ) {
                                                Text(
                                                    text = candidate.name,
                                                    style = RecallTypography.caption.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    ),
                                                    color = if (selected) palette.accent else palette.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(RecallSpacing.xs))
                                }
                            }
                        }

                        item(key = "header_text") {
                            Text(
                                text = "You can import cards from:",
                                style = RecallTypography.body,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(bottom = RecallSpacing.xxs),
                            )
                        }

                        items(ImportSourceKind.entries, key = { it.name }) { item ->
                            val enabled = activeDeck != null || item == ImportSourceKind.RECALL_DECK
                            ImportSourceRowCard(
                                source = item,
                                enabled = enabled,
                                onClick = {
                                    hapticsService?.selection()
                                    activeSource = item
                                },
                            )
                        }

                        item { Spacer(modifier = Modifier.height(RecallSpacing.xl)) }
                    }
                }
            }
        }

        ImportSourceKind.PASTE,
        ImportSourceKind.CSV,
        ImportSourceKind.QUIZLET,
        -> {
            val targetDeck = activeDeck
            if (targetDeck == null) {
                activeSource = null
            } else {
                LiquidGlassBackground(modifier = modifier) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LiquidGlassTopBar(
                            title = source.title,
                            subtitle = targetDeck.name,
                            navigationIcon = {
                                RecallGlassIconButton(
                                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to import sources",
                                    onClick = { activeSource = null },
                                )
                            },
                        )
                        PasteImportContent(
                            deck = targetDeck,
                            source = source,
                            cardRepository = cardRepository,
                            hapticsService = hapticsService,
                            onFinished = { added ->
                                onImported(added)
                                onNavigateBack()
                            },
                        )
                    }
                }
            }
        }

        ImportSourceKind.ANKI,
        ImportSourceKind.PDF,
        ImportSourceKind.RECALL_DECK,
        -> {
            FileImportScreen(
                deck = activeDeck,
                source = source,
                cardRepository = cardRepository,
                sharingRepository = sharingRepository,
                ankiApkgImporter = ankiApkgImporter,
                pdfTextExtractor = pdfTextExtractor,
                aiCardService = aiCardService,
                hapticsService = hapticsService,
                onNavigateBack = { activeSource = null },
                onOpenAICreateWithText = { extracted ->
                    val targetId = activeDeck?.id ?: return@FileImportScreen
                    onOpenAICreateWithText(targetId, extracted)
                },
                onImported = onImported,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ImportSourceRowCard(
    source: ImportSourceKind,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val badgeColor = Color(source.tintHex)

    LiquidGlassCard(
        contentPadding = PaddingValues(RecallSpacing.m),
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(badgeColor, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = sourceIcon(source),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = source.title,
                    style = RecallTypography.cardTitle,
                    color = if (enabled) palette.textPrimary else palette.textTertiary,
                )
                Text(
                    text = source.subtitle,
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
            )
        }
    }
}

private fun sourceIcon(source: ImportSourceKind): ImageVector = when (source) {
    ImportSourceKind.PDF -> Icons.Rounded.PictureAsPdf
    ImportSourceKind.CSV -> Icons.Rounded.TableChart
    ImportSourceKind.PASTE -> Icons.AutoMirrored.Rounded.Subject
    ImportSourceKind.ANKI -> Icons.Rounded.AutoAwesome
    ImportSourceKind.QUIZLET -> Icons.Rounded.Quiz
    ImportSourceKind.RECALL_DECK -> Icons.Rounded.Download
}
