package com.recall.android.feature.decks

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.adaptive.rememberRecallScreenInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.DeckProgressBar
import com.recall.android.designsystem.components.DueCountChip
import com.recall.android.designsystem.components.EmptyStateGlassCard
import com.recall.android.designsystem.components.RecallDeckBadge
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.StatColumn
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckStatistics
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.StudySchedulingService
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Primary Decks home screen with Liquid Glass aesthetics and 1:1 Recall iOS parity:
 * - Floating Liquid Glass top bar with Import & Create Deck actions
 * - Due Today summary hero card across active decks + instant Study CTA
 * - Search bar, Tag filter chips, Active/Archived segmented toggle
 * - [DeckRowCard] list with color accent, emoji/initial icon, tags, 3-segment progress bar,
 *   live due pill, quick study action, and full context menu
 */
@Composable
fun DecksHomeScreen(
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    schedulingService: StudySchedulingService,
    settingsRepository: SettingsRepository,
    sharingRepository: SharingRepository,
    socialRepository: SocialRepository,
    hapticsService: HapticsService? = null,
    onOpenDeck: (deckId: String) -> Unit,
    onQuickStudy: (deckId: String) -> Unit,
    onOpenImport: (deckId: String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()

    val allDecks by deckRepository.observeDecks(includeArchived = true).collectAsState(initial = emptyList())
    val settings by settingsRepository.observeSettings().collectAsState(initial = null)

    // Combine live DeckStatistics + card tags for every deck in one reactive snapshot
    val deckMetaFlow = remember(allDecks) {
        if (allDecks.isEmpty()) {
            flowOf(emptyMap<String, DeckRowMeta>())
        } else {
            val flows = allDecks.map { deck ->
                combine(
                    schedulingService.observeDeckStatistics(deck.id),
                    cardRepository.observeCards(deck.id),
                ) { stats, cards ->
                    val tags = cards.flatMap { it.card.tags }
                        .distinct()
                        .sortedWith(String.CASE_INSENSITIVE_ORDER)
                    deck.id to DeckRowMeta(
                        stats = stats,
                        cardCount = cards.size,
                        tags = tags,
                    )
                }
            }
            combine(flows) { entries -> entries.toMap() }
        }
    }
    val deckMetaMap by deckMetaFlow.collectAsState(initial = emptyMap())

    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Active, 1 = Archived
    var selectedTag by remember { mutableStateOf<String?>(null) }

    var showNewDeckSheet by remember { mutableStateOf(false) }
    var renamingDeck by remember { mutableStateOf<Deck?>(null) }
    var optionsDeck by remember { mutableStateOf<Deck?>(null) }
    var algorithmPickerDeck by remember { mutableStateOf<Deck?>(null) }
    var sharingDeck by remember { mutableStateOf<Deck?>(null) }
    var deletingDeck by remember { mutableStateOf<Deck?>(null) }
    var publishGateDeck by remember { mutableStateOf<Deck?>(null) }
    var dialogTitle by remember { mutableStateOf<String?>(null) }
    var dialogMessage by remember { mutableStateOf<String?>(null) }

    val activeDecks = remember(allDecks) { allDecks.filter { !it.isArchived } }
    val archivedDecks = remember(allDecks) { allDecks.filter { it.isArchived } }

    // Aggregate Due Today hero metrics across active decks
    val totalTodayNew = activeDecks.sumOf { deckMetaMap[it.id]?.stats?.todayNew ?: 0 }
    val totalTodayLearning = activeDecks.sumOf { deckMetaMap[it.id]?.stats?.todayLearning ?: 0 }
    val totalTodayReview = activeDecks.sumOf { deckMetaMap[it.id]?.stats?.todayReview ?: 0 }
    val totalDueToday = totalTodayNew + totalTodayLearning + totalTodayReview
    val nextDueDeck = remember(activeDecks, deckMetaMap) {
        activeDecks.firstOrNull { (deckMetaMap[it.id]?.stats?.todayTotal ?: 0) > 0 }
    }

    val allTags = remember(deckMetaMap, selectedTab, activeDecks, archivedDecks) {
        val relevant = if (selectedTab == 0) activeDecks else archivedDecks
        relevant.flatMap { deckMetaMap[it.id]?.tags.orEmpty() }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    val displayedDecks = remember(allDecks, selectedTab, searchQuery, selectedTag, deckMetaMap) {
        val base = if (selectedTab == 0) activeDecks else archivedDecks
        val trimmedQuery = searchQuery.trim()
        base.filter { deck ->
            val tags = deckMetaMap[deck.id]?.tags.orEmpty()
            val matchesTag = selectedTag == null || tags.contains(selectedTag)
            val matchesSearch = trimmedQuery.isEmpty() ||
                deck.name.contains(trimmedQuery, ignoreCase = true) ||
                tags.any { it.contains(trimmedQuery, ignoreCase = true) }
            matchesTag && matchesSearch
        }
    }

    fun showInfo(title: String, message: String) {
        dialogTitle = title
        dialogMessage = message
    }

    fun performPublish(deck: Deck) {
        scope.launch {
            runCatching {
                socialRepository.publishDeck(deck.id)
            }.onSuccess { published ->
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                val codeSuffix = published.shareCode?.let { " Deck code: $it." }.orEmpty()
                val localSuffix = if (!socialRepository.isRemote) {
                    " Stored in your Library on this device."
                } else {
                    ""
                }
                showInfo(
                    "Publishing",
                    "\"${deck.name}\" is now in Library -> Your published decks.$codeSuffix$localSuffix",
                )
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                showInfo("Publishing", err.message ?: "Couldn't publish deck.")
            }
        }
    }

    fun performUnpublish(deck: Deck) {
        scope.launch {
            runCatching {
                socialRepository.unpublishDeck(deck.id)
            }.onSuccess {
                hapticsService?.selection()
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                showInfo("Publishing", err.message ?: "Couldn't unpublish deck.")
            }
        }
    }

    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)
    val fullWidth: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    LiquidGlassBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = "Decks",
                subtitle = if (activeDecks.isNotEmpty()) {
                    "$totalDueToday card${if (totalDueToday == 1) "" else "s"} due today"
                } else {
                    null
                },
                actions = {
                    RecallGlassIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Import cards",
                        onClick = {
                            hapticsService?.selection()
                            onOpenImport(activeDecks.firstOrNull()?.id)
                        },
                    )
                    RecallGlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "New deck",
                        tint = palette.accent,
                        onClick = {
                            hapticsService?.selection()
                            showNewDeckSheet = true
                        },
                    )
                },
            )

            if (allDecks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = screenInsets.start,
                            end = screenInsets.end,
                            top = RecallSpacing.l,
                            bottom = screenInsets.bottom,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateGlassCard(
                        title = "No decks yet",
                        message = "Create your first flashcard deck or import from Anki, CSV, Quizlet, or PDF.",
                        icon = Icons.Rounded.LibraryAdd,
                        actionLabel = "New deck",
                        onAction = { showNewDeckSheet = true },
                        modifier = Modifier.widthIn(max = windowSize.readingMaxWidth),
                    )
                }
            } else {
                // One column on phones, two on the unfolded inner screen. Headers span the row.
                LazyVerticalGrid(
                    columns = GridCells.Fixed(windowSize.gridColumns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = screenInsets.start,
                        end = screenInsets.end,
                        top = RecallSpacing.m,
                        bottom = screenInsets.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                    horizontalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
                ) {
                    // Due Today Hero Card
                    item(key = "due_today_hero", span = fullWidth) {
                        DueTodayHeroCard(
                            totalDue = totalDueToday,
                            todayNew = totalTodayNew,
                            todayLearning = totalTodayLearning,
                            todayReview = totalTodayReview,
                            nextDueDeckName = nextDueDeck?.name,
                            onStudyNext = nextDueDeck?.let { dueDeck ->
                                {
                                    hapticsService?.impact(HapticsService.Impact.MEDIUM)
                                    onQuickStudy(dueDeck.id)
                                }
                            },
                        )
                    }

                    // Search Bar
                    item(key = "search_bar", span = fullWidth) {
                        RecallGlassSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Search decks or tags",
                        )
                    }

                    // Active / Archived toggle (when archived decks exist or user switched)
                    if (archivedDecks.isNotEmpty() || selectedTab == 1) {
                        item(key = "active_archived_toggle", span = fullWidth) {
                            SegmentedTogglePill(
                                options = listOf(
                                    "Active" to activeDecks.size,
                                    "Archived" to archivedDecks.size,
                                ),
                                selectedIndex = selectedTab,
                                onSelect = { idx ->
                                    selectedTab = idx
                                    selectedTag = null
                                    hapticsService?.selection()
                                },
                            )
                        }
                    }

                    // Tag filter chips
                    if (allTags.isNotEmpty()) {
                        item(key = "tag_filter_chips", span = fullWidth) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                item(key = "tag_all") {
                                    val isSelected = selectedTag == null
                                    LiquidGlassPill(
                                        tint = if (isSelected) {
                                            palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.16f)
                                        } else {
                                            palette.glassPillSurface
                                        },
                                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                                        onClick = {
                                            selectedTag = null
                                            hapticsService?.selection()
                                        },
                                    ) {
                                        Text(
                                            text = "All tags",
                                            style = RecallTypography.caption.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isSelected) palette.accent else palette.textSecondary,
                                        )
                                    }
                                }
                                items(allTags, key = { "tag_$it" }) { tag ->
                                    val isSelected = selectedTag == tag
                                    LiquidGlassPill(
                                        tint = if (isSelected) {
                                            palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.16f)
                                        } else {
                                            palette.glassPillSurface
                                        },
                                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                                        onClick = {
                                            selectedTag = if (isSelected) null else tag
                                            hapticsService?.selection()
                                        },
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = RecallTypography.caption.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isSelected) palette.accent else palette.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (displayedDecks.isEmpty()) {
                        item(key = "empty_filter", span = fullWidth) {
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "No decks match \"$searchQuery\"."
                                    selectedTag != null -> "No decks contain cards tagged \"#$selectedTag\"."
                                    selectedTab == 1 -> "No archived decks."
                                    else -> "All decks are archived."
                                },
                                style = RecallTypography.body,
                                color = palette.textSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = RecallSpacing.xl),
                            )
                        }
                    } else {
                        gridItems(displayedDecks, key = { it.id }) { deck ->
                            val meta = deckMetaMap[deck.id] ?: DeckRowMeta()
                            DeckRowCard(
                                deck = deck,
                                stats = meta.stats,
                                cardCount = meta.cardCount,
                                tags = meta.tags,
                                onClick = { onOpenDeck(deck.id) },
                                onQuickStudy = {
                                    hapticsService?.impact(HapticsService.Impact.MEDIUM)
                                    onQuickStudy(deck.id)
                                },
                                onRename = { renamingDeck = deck },
                                onOptions = { optionsDeck = deck },
                                onDuplicate = {
                                    scope.launch {
                                        runCatching {
                                            deckRepository.duplicateDeck(deck.id)
                                        }.onSuccess { copy ->
                                            hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                            showInfo("Deck duplicated", "\"${copy.name}\" was created.")
                                        }.onFailure { err ->
                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                            showInfo(
                                                "Couldn't duplicate deck",
                                                err.message ?: "Please try again.",
                                            )
                                        }
                                    }
                                },
                                onShare = { sharingDeck = deck },
                                onTogglePublish = {
                                    if (deck.isPublished) {
                                        performUnpublish(deck)
                                    } else if (settings?.allowPublishing == true) {
                                        performPublish(deck)
                                    } else {
                                        publishGateDeck = deck
                                    }
                                },
                                onToggleArchive = {
                                    scope.launch {
                                        runCatching {
                                            deckRepository.setArchived(deck.id, !deck.isArchived)
                                        }.onSuccess {
                                            hapticsService?.selection()
                                        }.onFailure { err ->
                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                            showInfo(
                                                "Couldn't update deck",
                                                err.message ?: "Please try again.",
                                            )
                                        }
                                    }
                                },
                                onDelete = { deletingDeck = deck },
                                modifier = Modifier.alpha(if (deck.isArchived) 0.78f else 1f),
                            )
                        }
                    }

                    // Quiet list footer: the natural end of the page, so nothing floats over
                    // the last deck and no dead band is reserved above the tab bar.
                    item(key = "deck_actions_footer", span = fullWidth) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = RecallSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(
                                RecallSpacing.s,
                                Alignment.CenterHorizontally,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RecallSecondaryButton(
                                text = "New deck",
                                icon = Icons.Rounded.Add,
                                tint = palette.accent,
                                contentPadding = PaddingValues(
                                    horizontal = RecallSpacing.l,
                                    vertical = RecallSpacing.s,
                                ),
                                onClick = {
                                    hapticsService?.impact(HapticsService.Impact.LIGHT)
                                    showNewDeckSheet = true
                                },
                            )
                            RecallSecondaryButton(
                                text = "Import",
                                icon = Icons.Rounded.Download,
                                contentPadding = PaddingValues(
                                    horizontal = RecallSpacing.l,
                                    vertical = RecallSpacing.s,
                                ),
                                onClick = {
                                    hapticsService?.selection()
                                    onOpenImport(activeDecks.firstOrNull()?.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Sheets
    if (showNewDeckSheet) {
        NewDeckSheet(
            deckRepository = deckRepository,
            defaultSchedulerId = settings?.defaultSchedulerId ?: SchedulerIdentifier.SM2,
            hapticsService = hapticsService,
            onDismiss = { showNewDeckSheet = false },
            onCreated = { created -> onOpenDeck(created.id) },
        )
    }

    renamingDeck?.let { deck ->
        RenameDeckSheet(
            deck = deck,
            deckRepository = deckRepository,
            hapticsService = hapticsService,
            onDismiss = { renamingDeck = null },
        )
    }

    optionsDeck?.let { deck ->
        DeckOptionsSheet(
            deck = deck,
            deckRepository = deckRepository,
            hapticsService = hapticsService,
            onOpenAlgorithmPicker = {
                optionsDeck = null
                algorithmPickerDeck = deck
            },
            onDismiss = { optionsDeck = null },
        )
    }

    algorithmPickerDeck?.let { deck ->
        LearningAlgorithmPickerSheet(
            deck = deck,
            deckRepository = deckRepository,
            hapticsService = hapticsService,
            onDismiss = { algorithmPickerDeck = null },
        )
    }

    sharingDeck?.let { deck ->
        ShareDeckSheet(
            deck = deck,
            cardCount = deckMetaMap[deck.id]?.cardCount ?: 0,
            sharingRepository = sharingRepository,
            socialRepository = socialRepository,
            settingsRepository = settingsRepository,
            hapticsService = hapticsService,
            onDismiss = { sharingDeck = null },
        )
    }

    // Delete confirmation dialog
    deletingDeck?.let { deck ->
        val cardCount = deckMetaMap[deck.id]?.cardCount ?: 0
        AlertDialog(
            onDismissRequest = { deletingDeck = null },
            title = { Text("Delete \"${deck.name}\"?") },
            text = {
                Text(
                    "This permanently removes the deck and its $cardCount card${if (cardCount == 1) "" else "s"}. This can't be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingDeck = null
                        scope.launch {
                            runCatching {
                                if (deck.isPublished) {
                                    runCatching { socialRepository.unpublishDeck(deck.id) }
                                }
                                deckRepository.deleteDeck(deck.id)
                            }.onSuccess {
                                hapticsService?.notify(HapticsService.Notify.WARNING)
                            }.onFailure { err ->
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                showInfo(
                                    "Couldn't delete deck",
                                    "\"${deck.name}\" was not deleted. ${err.message.orEmpty()}",
                                )
                            }
                        }
                    },
                ) {
                    Text("Delete deck", color = palette.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDeck = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Publish settings gate dialog (1:1 iOS behavior)
    publishGateDeck?.let { deck ->
        AlertDialog(
            onDismissRequest = { publishGateDeck = null },
            title = { Text("Publishing is turned off") },
            text = {
                Text(
                    if (socialRepository.isRemote) {
                        "\"Allow publishing my decks\" is off in Settings -> Community. Turning it on lets you upload selected decks and profile attribution to the community catalog."
                    } else {
                        "\"Allow publishing my decks\" is off in Settings -> Community. In this build, published decks stay in your Library on this device."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        publishGateDeck = null
                        scope.launch {
                            runCatching {
                                settingsRepository.updateSettings { it.copy(allowPublishing = true) }
                            }.onSuccess {
                                performPublish(deck)
                            }.onFailure { err ->
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                showInfo("Couldn't save the change", err.message ?: "Please try again.")
                            }
                        }
                    },
                ) {
                    Text("Turn on & publish")
                }
            },
            dismissButton = {
                TextButton(onClick = { publishGateDeck = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Generic info / error alert
    if (dialogTitle != null && dialogMessage != null) {
        AlertDialog(
            onDismissRequest = {
                dialogTitle = null
                dialogMessage = null
            },
            title = { Text(dialogTitle.orEmpty()) },
            text = { Text(dialogMessage.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialogTitle = null
                        dialogMessage = null
                    },
                ) {
                    Text("OK")
                }
            },
        )
    }
}

private data class DeckRowMeta(
    val stats: DeckStatistics = DeckStatistics.EMPTY,
    val cardCount: Int = 0,
    val tags: List<String> = emptyList(),
)

@Composable
private fun DueTodayHeroCard(
    totalDue: Int,
    todayNew: Int,
    todayLearning: Int,
    todayReview: Int,
    nextDueDeckName: String?,
    onStudyNext: (() -> Unit)?,
) {
    val palette = LocalRecallColors.current

    LiquidGlassCard(
        elevated = true,
        tint = if (totalDue > 0) {
            palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f)
        } else {
            null
        },
        contentPadding = PaddingValues(RecallSpacing.l),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(targetState = totalDue, label = "HeroDueCount") { due ->
                    Text(
                        text = due.toString(),
                        style = RecallTypography.bigNumber,
                        color = palette.textPrimary,
                    )
                }
                Text(
                    text = if (totalDue == 0) "All caught up for today" else "cards due today",
                    style = RecallTypography.body,
                    color = palette.textSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatColumn(
                    value = todayNew,
                    title = "Not studied",
                    icon = Icons.Rounded.AddBox,
                    color = palette.notStudied,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(palette.separator),
                )
                StatColumn(
                    value = todayLearning,
                    title = "Learning",
                    icon = Icons.Rounded.Schedule,
                    color = palette.learning,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(palette.separator),
                )
                StatColumn(
                    value = todayReview,
                    title = "To review",
                    icon = Icons.Rounded.School,
                    color = palette.mastered,
                )
            }

            if (onStudyNext != null && totalDue > 0) {
                RecallPrimaryButton(
                    text = if (nextDueDeckName != null) "Study · $nextDueDeckName" else "Study now",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onStudyNext,
                )
            }
        }
    }
}

/**
 * Reusable Liquid Glass deck list card displaying color accent, emoji/initial badge,
 * title, tags, 3-segment [DeckProgressBar], live [DueCountChip], quick Study button,
 * and full context menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DeckRowCard(
    deck: Deck,
    stats: DeckStatistics,
    cardCount: Int,
    tags: List<String>,
    onClick: () -> Unit,
    onQuickStudy: () -> Unit,
    onRename: () -> Unit,
    onOptions: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onTogglePublish: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val accentColor = remember(deck.id, deck.colorHex) { deckAccentColor(deck) }
    val iconText = remember(deck.name) { deckIconLabel(deck) }
    var menuExpanded by remember { mutableStateOf(false) }
    val maxVisibleTags = if (rememberRecallWindowSize().isCompactCover) 2 else 3

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuExpanded = true },
            ),
        contentPadding = PaddingValues(RecallSpacing.m),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            // Jewel-tinted identity tile with leading emoji or initial
            RecallDeckBadge(label = iconText, accentColor = accentColor)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Text(
                        text = deck.name,
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    DueCountChip(
                        count = stats.todayTotal,
                        label = "due",
                        accentColor = accentColor,
                    )
                }

                // Subtitle: card count + note type + scheduler
                Text(
                    text = buildString {
                        append("$cardCount card${if (cardCount == 1) "" else "s"}")
                        append(" · ")
                        append(noteTypeShortLabel(deck.noteTypeId))
                        if (deck.isArchived) append(" · Archived")
                    },
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // Tag chips (up to 3 + overflow)
                if (tags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Chips share the row and ellipsize inside their own capsule, so a long
                        // tag can never push a neighbour off the card on narrow screens.
                        tags.take(maxVisibleTags).forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = RecallTypography.caption2,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .background(palette.surfaceElevated, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (tags.size > maxVisibleTags) {
                            Text(
                                text = "+${tags.size - maxVisibleTags}",
                                style = RecallTypography.caption2,
                                color = palette.textTertiary,
                            )
                        }
                    }
                }

                // 3-segment mastery progress bar
                DeckProgressBar(
                    notStudied = stats.notStudied,
                    learning = stats.learning,
                    mastered = stats.mastered,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            // Quick Study + Context Menu column
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Box {
                    RecallGlassIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "Deck actions",
                        size = 36.dp,
                        tint = palette.textSecondary,
                        onClick = { menuExpanded = true },
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Deck options") },
                            leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOptions()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            },
                        )
                        if (cardCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Share deck…") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onShare()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (deck.isPublished) "Unpublish" else "Publish to library")
                                },
                                leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePublish()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (deck.isArchived) "Unarchive" else "Archive") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (deck.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleArchive()
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Delete", color = palette.error) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = palette.error)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }

                if (!deck.isArchived && stats.todayTotal > 0) {
                    RecallGlassIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Study ${deck.name}",
                        size = 36.dp,
                        tint = accentColor,
                        selected = true,
                        onClick = onQuickStudy,
                    )
                }
            }
        }
    }
}
