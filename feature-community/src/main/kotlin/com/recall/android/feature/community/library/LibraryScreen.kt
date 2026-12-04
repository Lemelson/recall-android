package com.recall.android.feature.community.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.CardStatePill
import com.recall.android.designsystem.components.EmptyStateGlassCard
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.components.StreakFlameBadge
import com.recall.android.designsystem.adaptive.centeredGutter
import com.recall.android.designsystem.adaptive.rememberRecallScreenInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.RecallDeckBadge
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
import com.recall.android.designsystem.tokens.colorFromHex
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.LeaderboardEntry
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.ShareCode
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.launch
import java.util.Locale

enum class LibraryTab(val title: String) {
    STARTER("Starter"),
    COMMUNITY("Community"),
    LEADERBOARD("Leaderboard"),
}

/**
 * Library tab screen with 1:1 parity to iOS `LibraryView.swift` plus Nibomo-inspired
 * Streak Freeze shield display in the Leaderboard section:
 * - Segmented filter pills: **Starter Decks** (10 bundled decks with categories, language flags/emojis,
 *   card counts, one-tap Add), **Community Catalog** (search, star rating, downloads, inspect & import),
 *   and **Leaderboard** (live user streak among clearly-labeled sample/community learners + Streak Freeze shield).
 * - Top action button: **Add by Code** (`AddByCodeSheet`) via [SharingRepository].
 */
@Composable
fun LibraryScreen(
    socialRepository: SocialRepository,
    sharingRepository: SharingRepository,
    deckRepository: DeckRepository,
    statsRepository: StatsRepository,
    settingsRepository: SettingsRepository,
    hapticsService: HapticsService? = null,
    onDeckImported: (Deck) -> Unit = {},
    onOpenDeck: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by settingsRepository.observeSettings().collectAsState(initial = UserSettings())
    val localDecks by deckRepository.observeDecks(includeArchived = false).collectAsState(initial = emptyList())
    val streakSummary by remember(settings.streakFreezesAvailable) {
        statsRepository.observeStreak(availableFreezes = settings.streakFreezesAvailable)
    }.collectAsState(initial = StreakSummary(current = 0, longest = 0))

    val installedLibraryIds = remember(localDecks) {
        localDecks.mapNotNull { it.sourceLibraryId }.toSet()
    }
    val userPublishedDecks = remember(localDecks) {
        localDecks.filter { it.isPublished }
    }

    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.STARTER) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var remoteCatalog by remember { mutableStateOf<List<PublishedDeck>>(emptyList()) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var searchResults by remember { mutableStateOf<List<PublishedDeck>?>(null) }

    var leaderboardEntries by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }
    var leaderboardError by remember { mutableStateOf<String?>(null) }

    var detailDeck by remember { mutableStateOf<PublishedDeck?>(null) }
    var showingAddByCode by remember { mutableStateOf(false) }

    // Tracks in-flight one-tap installs by deck ID
    val installingIds = remember { mutableStateMapOf<String, Boolean>() }

    // Load catalog and leaderboard
    LaunchedEffect(socialRepository.isRemote) {
        runCatching { socialRepository.catalog() }
            .onSuccess { list ->
                remoteCatalog = list
                catalogError = null
            }
            .onFailure {
                remoteCatalog = emptyList()
                if (socialRepository.isRemote) {
                    catalogError = "Couldn't load community decks. Offline starter decks are still available."
                }
            }
    }

    LaunchedEffect(selectedTab, streakSummary.current) {
        if (selectedTab == LibraryTab.LEADERBOARD) {
            runCatching { socialRepository.leaderboard() }
                .onSuccess { entries ->
                    leaderboardEntries = entries
                    leaderboardError = null
                }
                .onFailure { err ->
                    leaderboardError = err.message ?: "Couldn't load leaderboard."
                }
        }
    }

    val mergedCatalog = remember(remoteCatalog) {
        StarterDecksCatalog.mergeWithCatalog(remoteCatalog)
    }

    val starterDecks = remember(mergedCatalog, selectedCategory) {
        val curated = mergedCatalog.filter { it.curated }
        if (selectedCategory == null) curated else curated.filter { it.category == selectedCategory }
    }

    // Community search via SocialRepository when query is non-blank
    LaunchedEffect(searchQuery, mergedCatalog) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            searchResults = null
        } else {
            val repoMatches = runCatching { socialRepository.searchCatalog(trimmed) }.getOrDefault(emptyList())
            val localMatches = mergedCatalog.filter { deck ->
                deck.title.contains(trimmed, ignoreCase = true) ||
                    deck.category.contains(trimmed, ignoreCase = true) ||
                    deck.authorName.contains(trimmed, ignoreCase = true) ||
                    deck.summary.orEmpty().contains(trimmed, ignoreCase = true)
            }
            val merged = LinkedHashMap<String, PublishedDeck>()
            for (d in localMatches) merged[d.id] = d
            for (d in repoMatches) merged[d.id] = d
            searchResults = merged.values.toList()
        }
    }

    val communityCatalogDecks = remember(mergedCatalog, searchResults, searchQuery) {
        if (searchQuery.isNotBlank()) {
            searchResults.orEmpty()
        } else {
            val nonCurated = mergedCatalog.filter { !it.curated }
            nonCurated.ifEmpty { mergedCatalog }
        }
    }

    fun oneTapAddDeck(deck: PublishedDeck) {
        if (installingIds[deck.id] == true) return
        installingIds[deck.id] = true
        scope.launch {
            runCatching {
                val payload = StarterDecksCatalog.installPayloadFor(deck)
                sharingRepository.importDeck(payload, sourceLibraryId = deck.id)
            }.onSuccess { imported ->
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                onDeckImported(imported)
                snackbarHostState.showSnackbar("“${imported.name}” added to your decks.")
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                snackbarHostState.showSnackbar(err.message ?: "Couldn't add deck.")
            }
            installingIds.remove(deck.id)
        }
    }

    val screenInsets = rememberRecallScreenInsets()

    LiquidGlassBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                LiquidGlassTopBar(
                    title = "Library",
                    subtitle = "Starter decks, community & streaks",
                    actions = {
                        LiquidGlassPill(
                            tint = palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                            contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 7.dp),
                            onClick = {
                                hapticsService?.selection()
                                showingAddByCode = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pin,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(RecallSpacing.xxs))
                            Text(
                                text = "Add by code",
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.accent,
                            )
                        }
                    },
                )

                // Segmented filter tabs
                LibrarySegmentedTabs(
                    selected = selectedTab,
                    onSelect = { tab ->
                        hapticsService?.selection()
                        selectedTab = tab
                    },
                    modifier = Modifier
                        .padding(
                            start = screenInsets.start,
                            end = screenInsets.end,
                            top = RecallSpacing.s,
                            bottom = RecallSpacing.s,
                        )
                        .widthIn(max = 520.dp)
                        .fillMaxWidth(),
                )

                AnimatedContent(
                    targetState = selectedTab,
                    label = "LibraryTabContent",
                    modifier = Modifier.weight(1f),
                ) { tab ->
                    when (tab) {
                        LibraryTab.STARTER -> StarterDecksTabContent(
                            decks = starterDecks,
                            selectedCategory = selectedCategory,
                            onSelectCategory = { cat ->
                                hapticsService?.selection()
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                            installedIds = installedLibraryIds,
                            installingIds = installingIds,
                            catalogError = catalogError,
                            onInspectDeck = { deck ->
                                hapticsService?.selection()
                                detailDeck = deck
                            },
                            onQuickAddDeck = ::oneTapAddDeck,
                        )

                        LibraryTab.COMMUNITY -> CommunityCatalogTabContent(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            decks = communityCatalogDecks,
                            userPublishedDecks = userPublishedDecks,
                            installedIds = installedLibraryIds,
                            isRemote = socialRepository.isRemote,
                            catalogError = catalogError,
                            onInspectDeck = { deck ->
                                hapticsService?.selection()
                                detailDeck = deck
                            },
                            onOpenUserDeck = onOpenDeck,
                        )

                        LibraryTab.LEADERBOARD -> LeaderboardTabContent(
                            entries = leaderboardEntries,
                            streakSummary = streakSummary,
                            freezesAvailable = settings.streakFreezesAvailable,
                            isRemote = socialRepository.isRemote,
                            errorMessage = leaderboardError,
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = screenInsets.floatingBottom,
                        start = screenInsets.start,
                        end = screenInsets.end,
                    ),
            )
        }
    }

    detailDeck?.let { deck ->
        CommunityDeckDetailSheet(
            deck = deck,
            isInstalled = deck.id in installedLibraryIds,
            socialRepository = socialRepository,
            sharingRepository = sharingRepository,
            hapticsService = hapticsService,
            onImported = { imported ->
                onDeckImported(imported)
                scope.launch {
                    snackbarHostState.showSnackbar("“${imported.name}” added to your decks.")
                }
            },
            onDismiss = { detailDeck = null },
        )
    }

    if (showingAddByCode) {
        AddByCodeSheet(
            sharingRepository = sharingRepository,
            hapticsService = hapticsService,
            onInstalled = { imported ->
                showingAddByCode = false
                onDeckImported(imported)
                scope.launch {
                    snackbarHostState.showSnackbar("“${imported.name}” added to your decks.")
                }
            },
            onDismiss = { showingAddByCode = false },
        )
    }
}

@Composable
private fun LibrarySegmentedTabs(
    selected: LibraryTab,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.glassSurface)
            .border(1.dp, palette.glassEdge, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LibraryTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) palette.accent else Color.Transparent,
                label = "SegmentBg_${tab.name}",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) palette.onAccent else palette.textSecondary,
                label = "SegmentText_${tab.name}",
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(bgColor)
                    .semantics { this.selected = isSelected }
                    .clickable(role = Role.Tab) { onSelect(tab) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tab.title,
                    style = RecallTypography.subheadline.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StarterDecksTabContent(
    decks: List<PublishedDeck>,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    installedIds: Set<String>,
    installingIds: Map<String, Boolean>,
    catalogError: String?,
    onInspectDeck: (PublishedDeck) -> Unit,
    onQuickAddDeck: (PublishedDeck) -> Unit,
) {
    val palette = LocalRecallColors.current
    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)
    val fullWidth: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(windowSize.gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = screenInsets.start,
            end = screenInsets.end,
            top = RecallSpacing.xs,
            bottom = screenInsets.bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
        horizontalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
    ) {
        if (catalogError != null) {
            item(key = "catalog_error", span = fullWidth) {
                CatalogNoticeBanner(text = catalogError)
            }
        }

        // Category filter pills
        item(key = "category_chips", span = fullWidth) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                CategoryFilterChip(
                    label = "All",
                    emoji = "✨",
                    tint = palette.accent,
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                )
                StarterDecksCatalog.categories.forEach { category ->
                    CategoryFilterChip(
                        label = category.title,
                        emoji = category.emoji,
                        tint = colorFromHex(category.tintHex),
                        selected = selectedCategory == category.id,
                        onClick = { onSelectCategory(category.id) },
                    )
                }
            }
        }

        item(key = "starter_header", span = fullWidth) {
            val heading = selectedCategory ?: "Starter decks"
            RecallSectionHeader(
                title = "$heading (${decks.size})",
                modifier = Modifier.padding(top = RecallSpacing.xxs),
            )
        }

        gridItems(items = decks, key = { it.id }) { deck ->
            StarterDeckCardRow(
                deck = deck,
                isInstalled = deck.id in installedIds,
                isInstalling = installingIds[deck.id] == true,
                onInspect = { onInspectDeck(deck) },
                onQuickAdd = { onQuickAddDeck(deck) },
            )
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    emoji: String,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val bg = if (selected) {
        tint.copy(alpha = if (palette.isDark) 0.30f else 0.18f)
    } else {
        palette.glassPillSurface
    }
    val borderColor = if (selected) tint else palette.separator

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = RecallSpacing.s, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = emoji, fontSize = 14.sp)
        Text(
            text = label,
            style = RecallTypography.caption.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) palette.textPrimary else palette.textSecondary,
        )
    }
}

@Composable
private fun StarterDeckCardRow(
    deck: PublishedDeck,
    isInstalled: Boolean,
    isInstalling: Boolean,
    onInspect: () -> Unit,
    onQuickAdd: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val accent = remember(deck.tintHex) { colorFromHex(deck.tintHex) }
    val emoji = remember(deck.id, deck.title, deck.category) { StarterDecksCatalog.emojiForDeck(deck) }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onInspect,
        contentPadding = PaddingValues(RecallSpacing.m),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            RecallDeckBadge(label = emoji, accentColor = accent, size = 48.dp, solid = true)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = deck.title,
                    style = RecallTypography.cardTitle,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Text(
                        text = deck.category,
                        style = RecallTypography.caption,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = "·",
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                    Text(
                        text = "${deck.cardCount} cards",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (!deck.summary.isNullOrBlank()) {
                    Text(
                        text = deck.summary.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // One-tap Add pill
            val pillColor = if (isInstalled) palette.learning else palette.accent
            LiquidGlassPill(
                tint = pillColor.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 8.dp),
                onClick = if (isInstalling) null else onQuickAdd,
            ) {
                Icon(
                    imageVector = if (isInstalled) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = if (isInstalled) "Installed" else "Add ${deck.title}",
                    tint = pillColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = when {
                        isInstalling -> "…"
                        isInstalled -> "Added"
                        else -> "Add"
                    },
                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = pillColor,
                )
            }
        }
    }
}

@Composable
private fun CommunityCatalogTabContent(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    decks: List<PublishedDeck>,
    userPublishedDecks: List<Deck>,
    installedIds: Set<String>,
    isRemote: Boolean,
    catalogError: String?,
    onInspectDeck: (PublishedDeck) -> Unit,
    onOpenUserDeck: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)
    val fullWidth: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(windowSize.gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = screenInsets.start,
            end = screenInsets.end,
            top = RecallSpacing.xs,
            bottom = screenInsets.bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
        horizontalArrangement = Arrangement.spacedBy(windowSize.gridSpacing),
    ) {
        // Search field
        item(key = "community_search", span = fullWidth) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = "Search community decks",
                        style = RecallTypography.body,
                        color = palette.textTertiary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = palette.textTertiary,
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.separator,
                    focusedContainerColor = palette.glassSurfaceElevated,
                    unfocusedContainerColor = palette.glassSurface,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (catalogError != null) {
            item(key = "community_error", span = fullWidth) {
                CatalogNoticeBanner(text = catalogError)
            }
        }

        // User's own published decks (matching iOS `publishedSection`)
        if (userPublishedDecks.isNotEmpty() && searchQuery.isBlank()) {
            item(key = "published_header", span = fullWidth) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    RecallSectionHeader(title = "Your published decks (${userPublishedDecks.size})")
                    Text(
                        text = if (isRemote) {
                            "Published to the community catalog."
                        } else {
                            "Stored only in your Library on this device."
                        },
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                }
            }

            gridItems(items = userPublishedDecks, key = { "published_${it.id}" }) { localDeck ->
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tint = palette.learning.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                    onClick = { onOpenUserDeck(localDeck.id) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = palette.learning,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = localDeck.name,
                                style = RecallTypography.cardTitle,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val codeSuffix = localDeck.shareCode?.let { " · $it" }.orEmpty()
                            Text(
                                text = "Published$codeSuffix",
                                style = RecallTypography.caption,
                                color = palette.learning,
                            )
                        }
                    }
                }
            }
        }

        item(key = "catalog_header", span = fullWidth) {
            RecallSectionHeader(
                title = if (searchQuery.isNotBlank()) {
                    "Results (${decks.size})"
                } else {
                    "Community catalog (${decks.size})"
                },
                modifier = Modifier.padding(top = RecallSpacing.xxs),
            )
        }

        if (decks.isEmpty()) {
            item(key = "community_empty", span = fullWidth) {
                EmptyStateGlassCard(
                    title = if (searchQuery.isNotBlank()) "No matching decks" else "Catalog is empty",
                    message = if (searchQuery.isNotBlank()) {
                        "No decks match “$searchQuery”. Try a broader topic or language."
                    } else {
                        "Published decks from the community will appear here."
                    },
                    icon = Icons.Rounded.Explore,
                )
            }
        } else {
            gridItems(items = decks, key = { "catalog_${it.id}" }) { deck ->
                CommunityCatalogCardRow(
                    deck = deck,
                    isInstalled = deck.id in installedIds,
                    onClick = { onInspectDeck(deck) },
                )
            }
        }
    }
}

@Composable
private fun CommunityCatalogCardRow(
    deck: PublishedDeck,
    isInstalled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val accent = remember(deck.tintHex) { colorFromHex(deck.tintHex) }
    val emoji = remember(deck.id, deck.title, deck.category) { StarterDecksCatalog.emojiForDeck(deck) }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
        ) {
            RecallDeckBadge(label = emoji, accentColor = accent, size = 44.dp)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Text(
                        text = deck.title,
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isInstalled) {
                        CardStatePill(label = "Installed", color = palette.learning)
                    }
                }

                Text(
                    text = "By ${deck.authorName} · ${deck.category}",
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!deck.summary.isNullOrBlank()) {
                    Text(
                        text = deck.summary.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Metrics row: cards, rating, downloads/studiers, curated badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Style,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${deck.cardCount} cards",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                        )
                    }

                    if (deck.ratingCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f (%d)", deck.averageRating, deck.ratingCount),
                                style = RecallTypography.caption,
                                color = palette.textPrimary,
                            )
                        }
                    } else if (deck.curated) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Curated",
                                style = RecallTypography.caption,
                                color = palette.accent,
                            )
                        }
                    }

                    if (deck.studiersCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Group,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "${deck.studiersCount}",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardTabContent(
    entries: List<LeaderboardEntry>,
    streakSummary: StreakSummary,
    freezesAvailable: Int,
    isRemote: Boolean,
    errorMessage: String?,
) {
    val palette = LocalRecallColors.current
    val freezeCyan = if (palette.isDark) Color(0xFF56CCF2) else Color(0xFF0E94C4)
    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)
    // A ranking is a reading column: keep it centred instead of stretching across the fold.
    val centering = centeredGutter(
        available = windowSize.width - screenInsets.start - screenInsets.end,
        maxWidth = windowSize.listMaxWidth,
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = screenInsets.start + centering,
            end = screenInsets.end + centering,
            top = RecallSpacing.xs,
            bottom = screenInsets.bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        // Nibomo-inspired Streak & Streak Freeze Shield Hero Banner
        item(key = "streak_shield_card") {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                elevated = true,
                tint = if (streakSummary.isFrozenToday) {
                    freezeCyan.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                } else {
                    null
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    StreakFlameBadge(
                        streakDays = streakSummary.current,
                        isActiveToday = streakSummary.current > 0,
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (streakSummary.current == 1) "1 day streak" else "${streakSummary.current} days streak",
                            style = RecallTypography.cardTitle,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (streakSummary.isFrozenToday) {
                                "Streak Freeze active today — your streak is protected"
                            } else {
                                "Best streak: ${streakSummary.longest}d · Freezes auto-protect missed days"
                            },
                            style = RecallTypography.caption,
                            color = if (streakSummary.isFrozenToday) freezeCyan else palette.textSecondary,
                        )
                    }

                    // Streak Freeze Shield Indicator
                    LiquidGlassPill(
                        tint = freezeCyan.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = if (streakSummary.isFrozenToday) Icons.Rounded.AcUnit else Icons.Rounded.Shield,
                            contentDescription = "Streak freezes",
                            tint = freezeCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$freezesAvailable",
                            style = RecallTypography.subheadline.copy(fontWeight = FontWeight.Bold),
                            color = freezeCyan,
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            item(key = "leaderboard_error") {
                CatalogNoticeBanner(text = errorMessage)
            }
        }

        if (entries.isEmpty()) {
            item(key = "leaderboard_empty") {
                EmptyStateGlassCard(
                    title = "No streak rankings yet",
                    message = "Complete a study session to place your streak on the board.",
                    icon = Icons.Rounded.EmojiEvents,
                )
            }
        } else {
            item(key = "leaderboard_list") {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.xs),
                ) {
                    entries.forEachIndexed { index, entry ->
                        LeaderboardRow(
                            rank = index + 1,
                            entry = entry,
                            showFreezeShield = entry.isYou && (freezesAvailable > 0 || streakSummary.isFrozenToday),
                            isFrozenToday = entry.isYou && streakSummary.isFrozenToday,
                            freezeCyan = freezeCyan,
                        )
                        if (index < entries.lastIndex) {
                            HorizontalDivider(color = palette.separator, thickness = 1.dp)
                        }
                    }
                }
            }
        }

        if (!isRemote) {
            item(key = "sample_disclaimer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RecallSpacing.xs),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp),
                    )
                    Text(
                        text = "Rows marked “Sample” are examples — the real community leaderboard arrives with the community server. Your streak is real.",
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    entry: LeaderboardEntry,
    showFreezeShield: Boolean,
    isFrozenToday: Boolean,
    freezeCyan: Color,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = RecallSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Text(
            text = "#$rank",
            style = RecallTypography.statNumber,
            color = if (rank == 1) palette.accent else palette.textTertiary,
            modifier = Modifier.width(42.dp),
        )
        Text(
            text = entry.avatarEmoji,
            fontSize = 24.sp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (entry.isYou) "${entry.displayName} (you)" else entry.displayName,
                    style = RecallTypography.cardTitle,
                    color = if (entry.isYou) palette.accent else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showFreezeShield) {
                    Icon(
                        imageVector = if (isFrozenToday) Icons.Rounded.AcUnit else Icons.Rounded.Shield,
                        contentDescription = if (isFrozenToday) "Streak frozen today" else "Streak freeze ready",
                        tint = freezeCyan,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            if (entry.isSample) {
                Text(
                    text = "Sample profile — preview data",
                    style = RecallTypography.caption,
                    color = palette.textTertiary,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (entry.streakDays > 0) palette.learning else palette.textTertiary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "${entry.streakDays}d",
                style = RecallTypography.cardTitle,
                color = if (entry.streakDays > 0) palette.learning else palette.textTertiary,
            )
        }
    }
}

@Composable
private fun CatalogNoticeBanner(text: String) {
    val palette = LocalRecallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RecallRadii.small))
            .background(palette.warning.copy(alpha = if (palette.isDark) 0.18f else 0.12f))
            .padding(RecallSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = palette.warning,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = RecallTypography.caption,
            color = palette.warning,
        )
    }
}

/**
 * Modal sheet for importing a shared deck via an 8-character [ShareCode],
 * 1:1 parity with iOS `AddByCodeSheet.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddByCodeSheet(
    sharingRepository: SharingRepository,
    hapticsService: HapticsService? = null,
    onInstalled: (Deck) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val code = remember(input) { ShareCode.fromUserInput(input) }
    val isConfigured = sharingRepository.isRemoteCodeSharingConfigured
    val canSubmit = !loading && code.isPlausible && isConfigured

    fun submitCode() {
        if (!canSubmit) return
        loading = true
        errorMessage = null
        scope.launch {
            runCatching {
                val payload = sharingRepository.fetchByShareCode(code)
                sharingRepository.importDeck(payload)
            }.onSuccess { deck ->
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                onInstalled(deck)
            }.onFailure { err ->
                errorMessage = err.message ?: "Couldn't fetch deck for code ${code.rawValue}."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
            loading = false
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
                title = "Add by code",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(RecallSpacing.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { raw ->
                        if (raw.length <= 12) {
                            input = raw.uppercase(Locale.US)
                            errorMessage = null
                        }
                    },
                    placeholder = {
                        Text(
                            text = "8-CHARACTER CODE",
                            style = RecallTypography.cardTitle.copy(
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                            ),
                            color = palette.textTertiary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    textStyle = RecallTypography.screenTitle.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        textAlign = TextAlign.Center,
                        color = palette.textPrimary,
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitCode() }),
                    shape = RoundedCornerShape(RecallRadii.control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.separator,
                        focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                        unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.50f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (input.isNotEmpty() && !code.isPlausible) {
                    Text(
                        text = "${code.rawValue.length} / ${ShareCode.LENGTH} valid characters (omits 0, O, 1, I, L)",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!isConfigured) {
                    Text(
                        text = "Deck codes need the community backend, which isn't set up in this build. Ask your friend to send the deck as a .recalldeck file instead — that always works.",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                        textAlign = TextAlign.Center,
                    )
                }

                RecallPrimaryButton(
                    text = if (loading) "Loading…" else "Get deck",
                    icon = Icons.Rounded.Download,
                    enabled = canSubmit,
                    loading = loading,
                    onClick = ::submitCode,
                )
            }
        }
    }
}
