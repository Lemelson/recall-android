package com.recall.android.feature.decks

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.adaptive.centeredGutter
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.CardStatePill
import com.recall.android.designsystem.components.DeckProgressBar
import com.recall.android.designsystem.components.EmptyStateGlassCard
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.components.StatColumn
import com.recall.android.designsystem.components.StateLegendItem
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.glass.RecallSectionHeader
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.CardWithReviewStates
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckStatistics
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.StudySchedulingService
import kotlinx.coroutines.launch

private enum class CardSortOption(val title: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    STATE("By state"),
}

private enum class CardFilterOption(val title: String) {
    ALL("All"),
    NOT_STUDIED("Not studied"),
    LEARNING("Learning"),
    MASTERED("Mastered"),
}

/**
 * Deck detail screen with 1:1 Recall iOS parity:
 * - Deck summary header with accent badge, tappable Learning Algorithm pill, and Today hero card
 * - Study CTA button with live due count
 * - Quick Action strip: Add Cards / AI Generate / Import
 * - Cards breakdown (`Not studied`, `Learning`, `Mastered`) + 3-segment [DeckProgressBar]
 * - Searchable, sortable, filterable (state + tags) [CardListRow] list with state pills,
 *   Edit / Move / Freeze / Reset / Delete actions
 */
@Composable
fun DeckDetailScreen(
    deckId: String,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    schedulingService: StudySchedulingService,
    settingsRepository: SettingsRepository,
    sharingRepository: SharingRepository,
    socialRepository: SocialRepository,
    hapticsService: HapticsService? = null,
    onNavigateBack: () -> Unit,
    onStartStudy: (deckId: String) -> Unit,
    onAddCard: (deckId: String) -> Unit,
    onEditCard: (deckId: String, cardId: String) -> Unit,
    onOpenAICreate: (deckId: String) -> Unit,
    onOpenImport: (deckId: String) -> Unit,
    onMoveCard: ((cardId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()

    val deck by deckRepository.observeDeck(deckId).collectAsState(initial = null)
    val cards by cardRepository.observeCards(deckId).collectAsState(initial = emptyList())
    val stats by schedulingService.observeDeckStatistics(deckId).collectAsState(initial = DeckStatistics.EMPTY)
    val settings by settingsRepository.observeSettings().collectAsState(initial = null)
    val allDecks by deckRepository.observeDecks(includeArchived = false).collectAsState(initial = emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(CardSortOption.NEWEST) }
    var filterOption by remember { mutableStateOf(CardFilterOption.ALL) }
    var selectedTag by remember { mutableStateOf<String?>(null) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showAlgorithmSheet by remember { mutableStateOf(false) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showAddOptionsSheet by remember { mutableStateOf(false) }
    var showDeleteDeckDialog by remember { mutableStateOf(false) }
    var showPublishGateDialog by remember { mutableStateOf(false) }

    var movingCard by remember { mutableStateOf<CardWithReviewStates?>(null) }
    var deletingCard by remember { mutableStateOf<CardWithReviewStates?>(null) }
    var feedbackTitle by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val allTags = remember(cards) {
        cards.flatMap { it.card.tags }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    val displayedCards = remember(cards, filterOption, selectedTag, searchQuery, sortOption) {
        val query = searchQuery.trim()
        val filtered = cards.filter { item ->
            val matchesState = when (filterOption) {
                CardFilterOption.ALL -> true
                CardFilterOption.NOT_STUDIED -> item.primaryBucket == CardLearningState.Bucket.NOT_STUDIED
                CardFilterOption.LEARNING -> item.primaryBucket == CardLearningState.Bucket.LEARNING
                CardFilterOption.MASTERED -> item.primaryBucket == CardLearningState.Bucket.MASTERED
            }
            val matchesTag = selectedTag == null || item.card.tags.contains(selectedTag)
            val matchesSearch = query.isEmpty() ||
                item.card.frontPreview.contains(query, ignoreCase = true) ||
                item.card.backPreview.contains(query, ignoreCase = true) ||
                item.card.tags.any { it.contains(query, ignoreCase = true) }
            matchesState && matchesTag && matchesSearch
        }
        when (sortOption) {
            CardSortOption.NEWEST -> filtered.sortedByDescending { it.card.createdAtMillis }
            CardSortOption.OLDEST -> filtered.sortedBy { it.card.createdAtMillis }
            CardSortOption.STATE -> filtered.sortedBy { it.primaryLearningState.rawValue }
        }
    }

    val currentDeck = deck

    fun performPublish(target: Deck) {
        scope.launch {
            runCatching {
                socialRepository.publishDeck(target.id)
            }.onSuccess { published ->
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                val codePart = published.shareCode?.let { " Deck code: $it." }.orEmpty()
                feedbackTitle = "Publishing"
                feedbackMessage = "\"${target.name}\" is now in Library -> Your published decks.$codePart"
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                feedbackTitle = "Publishing"
                feedbackMessage = err.message ?: "Couldn't publish deck."
            }
        }
    }

    LiquidGlassBackground(modifier = modifier) {
        if (currentDeck == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                LiquidGlassTopBar(
                    title = "Deck",
                    navigationIcon = {
                        RecallGlassIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            onClick = onNavigateBack,
                        )
                    },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(RecallSpacing.l),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateGlassCard(
                        title = "Deck not found",
                        message = "This deck may have been deleted.",
                        icon = Icons.Rounded.Style,
                        actionLabel = "Go back",
                        onAction = onNavigateBack,
                    )
                }
            }
            return@LiquidGlassBackground
        }

        val deckAccent = remember(currentDeck.id, currentDeck.colorHex) { deckAccentColor(currentDeck) }

        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = currentDeck.name,
                subtitle = "${cards.size} card${if (cards.size == 1) "" else "s"} · ${noteTypeShortLabel(currentDeck.noteTypeId)}",
                navigationIcon = {
                    RecallGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                    )
                },
                actions = {
                    RecallGlassIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "Share deck",
                        enabled = cards.isNotEmpty(),
                        onClick = {
                            hapticsService?.selection()
                            showShareSheet = true
                        },
                    )
                    Box {
                        RecallGlassIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "More deck actions",
                            onClick = { showOverflowMenu = true },
                        )
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Deck options") },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showOptionsSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Rename deck") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showRenameSheet = true
                                },
                            )
                            if (cards.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(if (currentDeck.isPublished) "Unpublish" else "Publish to library")
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        if (currentDeck.isPublished) {
                                            scope.launch {
                                                runCatching { socialRepository.unpublishDeck(currentDeck.id) }
                                                    .onSuccess { hapticsService?.selection() }
                                                    .onFailure { err ->
                                                        feedbackTitle = "Publishing"
                                                        feedbackMessage = err.message ?: "Couldn't unpublish."
                                                    }
                                            }
                                        } else if (settings?.allowPublishing == true) {
                                            performPublish(currentDeck)
                                        } else {
                                            showPublishGateDialog = true
                                        }
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (currentDeck.isArchived) "Unarchive" else "Archive") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (currentDeck.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    scope.launch {
                                        runCatching {
                                            deckRepository.setArchived(currentDeck.id, !currentDeck.isArchived)
                                        }.onSuccess {
                                            hapticsService?.selection()
                                        }
                                    }
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Delete deck", color = palette.error) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = palette.error)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteDeckDialog = true
                                },
                            )
                        }
                    }
                },
            )

            // Clears the floating "Add cards" pill on every navigation mode (gesture or 3-button)
            // and keeps the deck a centred reading column on the unfolded inner screen.
            val windowSize = rememberRecallWindowSize()
            val navigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val sideGutter = windowSize.screenPadding +
                centeredGutter(windowSize.width - windowSize.screenPadding * 2, 720.dp)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = sideGutter,
                    end = sideGutter,
                    top = RecallSpacing.m,
                    bottom = navigationBarInset + 82.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                // Header: algorithm pill + note type badge
                item(key = "deck_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        LiquidGlassPill(
                            tint = deckAccent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                            contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                            onClick = {
                                hapticsService?.selection()
                                showAlgorithmSheet = true
                            },
                        ) {
                            Icon(
                                imageVector = schedulerIcon(currentDeck.schedulerType),
                                contentDescription = null,
                                tint = deckAccent,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = schedulerDisplayTitle(currentDeck.schedulerType),
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = deckAccent,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Change learning algorithm",
                                tint = deckAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }

                        LiquidGlassPill(
                            tint = palette.surfaceElevated.copy(alpha = 0.7f),
                            contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                            onClick = { showOptionsSheet = true },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Options",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }

                // Today Hero Card with Study CTA
                item(key = "today_card") {
                    LiquidGlassCard(
                        elevated = true,
                        tint = deckAccent.copy(alpha = if (palette.isDark) 0.12f else 0.06f),
                        contentPadding = PaddingValues(RecallSpacing.l),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(RecallSpacing.l),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AnimatedContent(targetState = stats.todayTotal, label = "DeckDueCount") { due ->
                                    Text(
                                        text = due.toString(),
                                        style = RecallTypography.bigNumber,
                                        color = palette.textPrimary,
                                    )
                                }
                                Text(
                                    text = "cards for today",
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
                                    value = stats.todayNew,
                                    title = "Not studied",
                                    icon = Icons.Rounded.AddBox,
                                    color = palette.notStudied,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(36.dp)
                                        .background(palette.separator),
                                )
                                StatColumn(
                                    value = stats.todayLearning,
                                    title = "Learning",
                                    icon = Icons.Rounded.Schedule,
                                    color = palette.learning,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(36.dp)
                                        .background(palette.separator),
                                )
                                StatColumn(
                                    value = stats.todayReview,
                                    title = "To review",
                                    icon = Icons.Rounded.School,
                                    color = palette.mastered,
                                )
                            }

                            RecallPrimaryButton(
                                text = if (stats.todayTotal > 0) {
                                    "Study cards (${stats.todayTotal})"
                                } else {
                                    "All caught up"
                                },
                                icon = Icons.Rounded.PlayArrow,
                                tint = deckAccent,
                                enabled = stats.todayTotal > 0 && !currentDeck.isArchived,
                                onClick = {
                                    hapticsService?.impact(HapticsService.Impact.MEDIUM)
                                    onStartStudy(currentDeck.id)
                                },
                            )
                        }
                    }
                }

                // Quick Action Strip: Add Cards / AI Generate / Import
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        QuickActionTile(
                            title = "Add Cards",
                            icon = Icons.Rounded.Add,
                            tint = palette.accent,
                            onClick = {
                                hapticsService?.selection()
                                onAddCard(currentDeck.id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionAITile(
                            title = "AI Generate",
                            onClick = {
                                hapticsService?.selection()
                                onOpenAICreate(currentDeck.id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            title = "Import",
                            icon = Icons.Rounded.Download,
                            tint = palette.mastered,
                            onClick = {
                                hapticsService?.selection()
                                onOpenImport(currentDeck.id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Cards breakdown & controls
                item(key = "cards_summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                        RecallSectionHeader(
                            title = "Cards in deck (${cards.size})",
                            trailing = {
                                Box {
                                    LiquidGlassPill(
                                        tint = palette.surfaceElevated.copy(alpha = 0.72f),
                                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
                                        onClick = { showSortMenu = true },
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = "Sort cards",
                                            tint = palette.textPrimary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = sortOption.title,
                                            style = RecallTypography.caption,
                                            color = palette.textPrimary,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                    ) {
                                        CardSortOption.entries.forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option.title) },
                                                trailingIcon = if (option == sortOption) {
                                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    sortOption = option
                                                    showSortMenu = false
                                                },
                                            )
                                        }
                                    }
                                }
                            },
                        )

                        DeckProgressBar(
                            notStudied = stats.notStudied,
                            learning = stats.learning,
                            mastered = stats.mastered,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                        ) {
                            StateLegendItem(
                                color = palette.notStudied,
                                count = stats.notStudied,
                                title = "Not studied",
                            )
                            StateLegendItem(
                                color = palette.learning,
                                count = stats.learning,
                                title = "Learning",
                            )
                            StateLegendItem(
                                color = palette.mastered,
                                count = stats.mastered,
                                title = "Mastered",
                            )
                        }

                        RecallGlassSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Search cards or tags",
                        )

                        // State filter chips + Tag chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            items(CardFilterOption.entries, key = { it.name }) { option ->
                                val selected = filterOption == option
                                LiquidGlassPill(
                                    tint = if (selected) {
                                        palette.accent.copy(alpha = if (palette.isDark) 0.26f else 0.16f)
                                    } else {
                                        palette.surfaceElevated.copy(alpha = 0.65f)
                                    },
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                                    onClick = {
                                        filterOption = option
                                        hapticsService?.selection()
                                    },
                                ) {
                                    Text(
                                        text = option.title,
                                        style = RecallTypography.caption.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) palette.accent else palette.textPrimary,
                                    )
                                }
                            }
                            items(allTags, key = { "card_tag_$it" }) { tag ->
                                val selected = selectedTag == tag
                                LiquidGlassPill(
                                    tint = if (selected) {
                                        deckAccent.copy(alpha = if (palette.isDark) 0.26f else 0.16f)
                                    } else {
                                        palette.surfaceElevated.copy(alpha = 0.55f)
                                    },
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                                    onClick = {
                                        selectedTag = if (selected) null else tag
                                        hapticsService?.selection()
                                    },
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = RecallTypography.caption,
                                        color = if (selected) deckAccent else palette.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Card list or empty message
                if (displayedCards.isEmpty()) {
                    item(key = "empty_cards") {
                        val message = when {
                            cards.isEmpty() -> "No cards yet. Tap \"Add cards\" to create or import your first cards."
                            searchQuery.isNotBlank() -> "No cards match \"$searchQuery\"."
                            selectedTag != null -> "No cards tagged \"#$selectedTag\" here. Try a different filter."
                            else -> "No ${filterOption.title.lowercase()} cards. Try a different filter."
                        }
                        Text(
                            text = message,
                            style = RecallTypography.body,
                            color = palette.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = RecallSpacing.xl),
                        )
                    }
                } else {
                    items(displayedCards, key = { it.card.id }) { item ->
                        CardListRow(
                            item = item,
                            onEdit = { onEditCard(currentDeck.id, item.card.id) },
                            onMove = {
                                if (onMoveCard != null) {
                                    onMoveCard(item.card.id)
                                } else {
                                    movingCard = item
                                }
                            },
                            onToggleFreeze = {
                                scope.launch {
                                    runCatching {
                                        cardRepository.setFrozen(item.card.id, !item.card.isFrozen)
                                    }.onSuccess {
                                        hapticsService?.selection()
                                    }.onFailure { err ->
                                        feedbackTitle = "Couldn't update card"
                                        feedbackMessage = err.message ?: "Please try again."
                                    }
                                }
                            },
                            onResetProgress = {
                                scope.launch {
                                    runCatching {
                                        cardRepository.resetProgress(item.card.id)
                                    }.onSuccess {
                                        hapticsService?.selection()
                                    }.onFailure { err ->
                                        feedbackTitle = "Couldn't reset progress"
                                        feedbackMessage = err.message ?: "Please try again."
                                    }
                                }
                            },
                            onDelete = { deletingCard = item },
                        )
                    }
                }
            }
        }

        // Bottom floating "Add cards" pill (1:1 iOS `FloatingGlassButton`)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = RecallSpacing.m),
        ) {
            RecallSecondaryButton(
                text = "Add cards",
                icon = Icons.Rounded.Add,
                tint = palette.accent,
                onClick = {
                    hapticsService?.impact(HapticsService.Impact.LIGHT)
                    showAddOptionsSheet = true
                },
            )
        }

        // Sheets & Dialogs
        if (showAddOptionsSheet) {
            AddCardsOptionsSheet(
                onAI = { onOpenAICreate(currentDeck.id) },
                onManual = { onAddCard(currentDeck.id) },
                onBulk = { onOpenImport(currentDeck.id) },
                onDismiss = { showAddOptionsSheet = false },
            )
        }

        if (showOptionsSheet) {
            DeckOptionsSheet(
                deck = currentDeck,
                deckRepository = deckRepository,
                hapticsService = hapticsService,
                onOpenAlgorithmPicker = {
                    showOptionsSheet = false
                    showAlgorithmSheet = true
                },
                onDismiss = { showOptionsSheet = false },
            )
        }

        if (showAlgorithmSheet) {
            LearningAlgorithmPickerSheet(
                deck = currentDeck,
                deckRepository = deckRepository,
                hapticsService = hapticsService,
                onDismiss = { showAlgorithmSheet = false },
            )
        }

        if (showRenameSheet) {
            RenameDeckSheet(
                deck = currentDeck,
                deckRepository = deckRepository,
                hapticsService = hapticsService,
                onDismiss = { showRenameSheet = false },
            )
        }

        if (showShareSheet) {
            ShareDeckSheet(
                deck = currentDeck,
                cardCount = cards.size,
                sharingRepository = sharingRepository,
                socialRepository = socialRepository,
                settingsRepository = settingsRepository,
                hapticsService = hapticsService,
                onDismiss = { showShareSheet = false },
            )
        }

        // Built-in Move Card picker sheet when caller doesn't provide a custom handler
        movingCard?.let { cardItem ->
            DeckMoveCardFallbackSheet(
                cardItem = cardItem,
                compatibleDecks = allDecks.filter { it.noteTypeId == cardItem.card.noteTypeId },
                onSelectDeck = { targetDeck ->
                    movingCard = null
                    if (targetDeck.id != currentDeck.id) {
                        scope.launch {
                            runCatching {
                                cardRepository.moveCard(cardItem.card.id, targetDeck.id)
                            }.onSuccess {
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                            }.onFailure { err ->
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                feedbackTitle = "Couldn't move card"
                                feedbackMessage = err.message ?: "Please try again."
                            }
                        }
                    }
                },
                onDismiss = { movingCard = null },
            )
        }

        // Confirm delete card
        deletingCard?.let { cardItem ->
            AlertDialog(
                onDismissRequest = { deletingCard = null },
                title = { Text("Delete this card?") },
                text = { Text("This removes the card and its progress. This can't be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deletingCard = null
                            scope.launch {
                                runCatching {
                                    cardRepository.deleteCard(cardItem.card.id)
                                }.onSuccess {
                                    hapticsService?.notify(HapticsService.Notify.WARNING)
                                }.onFailure { err ->
                                    feedbackTitle = "Couldn't delete card"
                                    feedbackMessage = err.message ?: "Please try again."
                                }
                            }
                        },
                    ) {
                        Text("Delete card", color = palette.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingCard = null }) {
                        Text("Cancel")
                    }
                },
            )
        }

        // Confirm delete deck
        if (showDeleteDeckDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDeckDialog = false },
                title = { Text("Delete \"${currentDeck.name}\"?") },
                text = {
                    Text(
                        "This permanently removes the deck and its ${cards.size} card${if (cards.size == 1) "" else "s"}. This can't be undone.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteDeckDialog = false
                            scope.launch {
                                runCatching {
                                    if (currentDeck.isPublished) {
                                        runCatching { socialRepository.unpublishDeck(currentDeck.id) }
                                    }
                                    deckRepository.deleteDeck(currentDeck.id)
                                }.onSuccess {
                                    hapticsService?.notify(HapticsService.Notify.WARNING)
                                    onNavigateBack()
                                }.onFailure { err ->
                                    hapticsService?.notify(HapticsService.Notify.ERROR)
                                    feedbackTitle = "Couldn't delete deck"
                                    feedbackMessage = err.message ?: "Please try again."
                                }
                            }
                        },
                    ) {
                        Text("Delete deck", color = palette.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDeckDialog = false }) {
                        Text("Cancel")
                    }
                },
            )
        }

        if (showPublishGateDialog) {
            AlertDialog(
                onDismissRequest = { showPublishGateDialog = false },
                title = { Text("Publishing is turned off") },
                text = {
                    Text(
                        if (socialRepository.isRemote) {
                            "\"Allow publishing my decks\" is off in Settings -> Community. Turning it on lets you upload this deck to the community catalog."
                        } else {
                            "\"Allow publishing my decks\" is off in Settings -> Community. In this build, published decks stay in your Library on this device."
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showPublishGateDialog = false
                            scope.launch {
                                runCatching {
                                    settingsRepository.updateSettings { it.copy(allowPublishing = true) }
                                }.onSuccess {
                                    performPublish(currentDeck)
                                }
                            }
                        },
                    ) {
                        Text("Turn on & publish")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPublishGateDialog = false }) {
                        Text("Cancel")
                    }
                },
            )
        }

        if (feedbackTitle != null && feedbackMessage != null) {
            AlertDialog(
                onDismissRequest = {
                    feedbackTitle = null
                    feedbackMessage = null
                },
                title = { Text(feedbackTitle.orEmpty()) },
                text = { Text(feedbackMessage.orEmpty()) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            feedbackTitle = null
                            feedbackMessage = null
                        },
                    ) {
                        Text("OK")
                    }
                },
            )
        }
    }
}

/**
 * Reusable card row inside [DeckDetailScreen] showing formatted front/back text,
 * [CardStatePill], frozen/bidirectional indicators, tag chips, and context menu.
 */
@Composable
fun CardListRow(
    item: CardWithReviewStates,
    onEdit: () -> Unit,
    onMove: () -> Unit,
    onToggleFreeze: () -> Unit,
    onResetProgress: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val card = item.card
    var menuExpanded by remember { mutableStateOf(false) }

    val detailText = remember(card) {
        val blueprint = card.noteType
        val keys = blueprint.back.fieldKeys
        if (keys.size <= 1) {
            card.backPreview
        } else {
            keys.mapNotNull { key ->
                val value = card.fieldValues[key]?.text?.trim().orEmpty()
                if (value.isEmpty()) return@mapNotNull null
                val name = blueprint.field(key)?.displayName ?: key
                "$name: $value"
            }.joinToString("  ")
        }
    }

    val isCloze = card.noteTypeId == NoteTypeIdentifier.CLOZE
    val styledTitle = remember(card.listTitle, palette, isCloze) {
        buildStyledCardPreview(card.listTitle, palette, isCloze = isCloze)
    }

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(RecallSpacing.s),
        onClick = onEdit,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    CardStatePill(bucket = item.primaryBucket.toUiBucket())

                    if (card.isFrozen) {
                        CardStatePill(
                            label = "Frozen",
                            color = palette.mastered,
                            icon = Icons.Rounded.AcUnit,
                        )
                    }
                    if (item.isBidirectional) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Bidirectional card",
                            tint = palette.textTertiary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Text(
                    text = styledTitle,
                    style = RecallTypography.cardTitle,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (detailText.isNotEmpty()) {
                    Text(
                        text = detailText,
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (card.tags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        card.tags.take(3).forEach { tag ->
                            Text(
                                text = tag,
                                style = RecallTypography.caption2,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(palette.surfaceElevated, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (card.tags.size > 3) {
                            Text(
                                text = "+${card.tags.size - 3}",
                                style = RecallTypography.caption2,
                                color = palette.textTertiary,
                            )
                        }
                    }
                }
            }

            Box {
                RecallGlassIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "Card actions",
                    size = 34.dp,
                    tint = palette.textSecondary,
                    onClick = { menuExpanded = true },
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit card") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Move card") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (card.isFrozen) "Unfreeze card" else "Freeze card") },
                        leadingIcon = { Icon(Icons.Rounded.AcUnit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onToggleFreeze()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Reset progress") },
                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onResetProgress()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Delete card", color = palette.error) },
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
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = RecallRadii.control,
        contentPadding = PaddingValues(vertical = RecallSpacing.s, horizontal = RecallSpacing.xs),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionAITile(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = Brush.linearGradient(
        colors = listOf(Color(0xFF8C4DF2), Color(0xFFD94099), Color(0xFFFA8C40)),
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(RecallRadii.control))
            .background(gradient)
            .clickable(onClick = onClick)
            .padding(vertical = RecallSpacing.s, horizontal = RecallSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckMoveCardFallbackSheet(
    cardItem: CardWithReviewStates,
    compatibleDecks: List<Deck>,
    onSelectDeck: (Deck) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(title = "Move card", onDismiss = onDismiss)
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                items(compatibleDecks, key = { it.id }) { target ->
                    val isCurrent = target.id == cardItem.card.deckId
                    LiquidGlassCard(
                        contentPadding = PaddingValues(RecallSpacing.m),
                        onClick = { onSelectDeck(target) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = target.name,
                                style = RecallTypography.cardTitle,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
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
        }
    }
}
