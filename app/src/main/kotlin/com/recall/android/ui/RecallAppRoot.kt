package com.recall.android.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.recall.android.BuildConfig
import com.recall.android.MainActivity
import com.recall.android.data.di.RecallDataContainer
import com.recall.android.designsystem.adaptive.LocalRecallChromeInsets
import com.recall.android.designsystem.adaptive.RecallChromeDefaults
import com.recall.android.designsystem.adaptive.RecallChromeInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassFloatingTabBar
import com.recall.android.designsystem.glass.LiquidGlassNavigationRail
import com.recall.android.designsystem.glass.LiquidGlassTabItem
import com.recall.android.designsystem.glass.LocalLiquidState
import com.recall.android.designsystem.glass.recallLiquefiable
import com.recall.android.designsystem.glass.rememberRecallLiquidState
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.domain.importers.RecallDeckCodec
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.HapticsService
import com.recall.android.feature.community.library.LibraryScreen
import com.recall.android.feature.community.settings.SettingsScreen
import com.recall.android.feature.community.settings.WhatsNewCatalog
import com.recall.android.feature.community.settings.WhatsNewSheet
import com.recall.android.feature.community.stats.StatsScreen
import com.recall.android.feature.decks.DeckDetailScreen
import com.recall.android.feature.decks.DecksHomeScreen
import com.recall.android.feature.editor.AICreateScreen
import com.recall.android.feature.editor.AddEditCardScreen
import com.recall.android.feature.editor.ImportHubScreen
import com.recall.android.feature.study.StudyRoute
import com.recall.android.feature.study.StudySessionTarget
import com.recall.android.widget.updateRecallWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Canonical navigation routes for Recall Android.
 */
object RecallRoutes {
    const val DECKS = "decks"
    const val LIBRARY = "library"
    const val STATS = "stats"
    const val SETTINGS = "settings"

    const val DECK_DETAIL_PATTERN = "deck/{deckId}"
    const val STUDY_DECK_PATTERN = "study/deck/{deckId}"
    const val STUDY_ALL = "study/all"
    const val EDITOR_ADD_PATTERN = "editor/add/{deckId}"
    const val EDITOR_EDIT_PATTERN = "editor/edit/{deckId}/{cardId}"
    const val EDITOR_AI_PATTERN = "editor/ai/{deckId}?initialText={initialText}"
    const val EDITOR_IMPORT_PATTERN = "editor/import?deckId={deckId}"

    val ROOT_TAB_ROUTES: List<String> = listOf(DECKS, LIBRARY, STATS, SETTINGS)

    fun deckDetail(deckId: String): String = "deck/${Uri.encode(deckId)}"

    fun studyDeck(deckId: String): String = "study/deck/${Uri.encode(deckId)}"

    fun addCard(deckId: String): String = "editor/add/${Uri.encode(deckId)}"

    fun editCard(deckId: String, cardId: String): String =
        "editor/edit/${Uri.encode(deckId)}/${Uri.encode(cardId)}"

    fun aiCreate(deckId: String, initialText: String? = null): String {
        val base = "editor/ai/${Uri.encode(deckId)}"
        return if (!initialText.isNullOrBlank()) {
            "$base?initialText=${Uri.encode(initialText)}"
        } else {
            base
        }
    }

    fun importHub(deckId: String? = null): String =
        if (!deckId.isNullOrBlank()) {
            "editor/import?deckId=${Uri.encode(deckId)}"
        } else {
            "editor/import"
        }
}

/**
 * Optional navigation request delivered from launcher extras, widgets, or debug tooling.
 */
data class AppLaunchRequest(
    val startTab: String? = null,
    val deckQuery: String? = null,
    val requestId: Long = System.nanoTime(),
)

private sealed interface IncomingImportDialogState {
    data class Success(val deck: Deck) : IncomingImportDialogState
    data class Failure(val message: String) : IncomingImportDialogState
}

/**
 * Root composable for Recall Android.
 *
 * Hosts:
 * - First-run 3-page Liquid Glass [OnboardingScreen]
 * - [LiquidGlassBackground] + live [LocalLiquidState] backdrop refraction for [LiquidGlassFloatingTabBar]
 * - Full [NavHost] wiring all 4 primary tabs and pushed full-screen routes (Deck Detail, Study, Editor, AI Create, Import)
 * - Auto-shown [WhatsNewSheet] once per version after onboarding completes
 * - Incoming `.recalldeck` `ACTION_VIEW` URI import handler
 */
@Composable
fun RecallAppRoot(
    container: RecallDataContainer,
    incomingDeckUri: Uri? = null,
    onConsumeIncomingDeckUri: () -> Unit = {},
    launchRequest: AppLaunchRequest? = null,
    onConsumeLaunchRequest: () -> Unit = {},
    skipOnboardingOverride: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by container.settingsRepository.observeSettings().collectAsState(initial = null)

    // Keep haptics service synchronized with persisted settings
    LaunchedEffect(settings?.hapticsEnabled) {
        settings?.let { container.hapticsService.isEnabled = it.hapticsEnabled }
    }

    // Wait briefly for initial Room settings emission to avoid flashing Onboarding on returning launches
    val resolvedSettings = settings ?: if (skipOnboardingOverride) {
        UserSettings(onboardingCompleted = true)
    } else {
        null
    }
    if (resolvedSettings == null) {
        LiquidGlassBackground(modifier = modifier.fillMaxSize()) {}
        return
    }

    // 3-page Liquid Glass Onboarding gate
    if (!skipOnboardingOverride && !resolvedSettings.onboardingCompleted) {
        OnboardingScreen(
            hapticsService = container.hapticsService,
            onComplete = {
                scope.launch {
                    container.settingsRepository.updateSettings { current ->
                        current.copy(onboardingCompleted = true)
                    }
                }
            },
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Large extracted PDF text handoff buffer so huge payloads never exceed NavArgument limits
    var pendingAiInitialText by remember { mutableStateOf<String?>(null) }
    var incomingImportDialog by remember { mutableStateOf<IncomingImportDialogState?>(null) }
    var whatsNewDismissedThisSession by remember { mutableStateOf(false) }

    // Live due badge across active decks for the Decks floating tab indicator
    val activeDecks by container.deckRepository
        .observeDecks(includeArchived = false)
        .collectAsState(initial = emptyList())
    val totalDueTodayFlow = remember(activeDecks) {
        if (activeDecks.isEmpty()) {
            flowOf(0)
        } else {
            val flows = activeDecks.map { deck ->
                container.studySchedulingService.observeDeckStatistics(deck.id)
            }
            combine(flows) { stats -> stats.sumOf { it.todayTotal } }
        }
    }
    val totalDueToday by totalDueTodayFlow.collectAsState(initial = 0)

    // Handle widget / debug launch tab navigation requests
    LaunchedEffect(launchRequest?.requestId, activeDecks.size) {
        val req = launchRequest ?: return@LaunchedEffect
        val targetTab = req.startTab?.lowercase()?.trim()
        val deckQuery = req.deckQuery?.trim()?.takeIf { it.isNotEmpty() }

        // If a specific deck is requested (e.g. Study Serbian deck), wait until starter decks load.
        if (deckQuery != null && activeDecks.isEmpty()) {
            return@LaunchedEffect
        }

        val matchedDeck = deckQuery?.let { q ->
            activeDecks.firstOrNull { it.name.contains(q, ignoreCase = true) }
        }

        val targetRoute = when {
            targetTab == MainActivity.TAB_STUDY && matchedDeck != null -> RecallRoutes.studyDeck(matchedDeck.id)
            targetTab == MainActivity.TAB_DECKS && matchedDeck != null -> RecallRoutes.deckDetail(matchedDeck.id)
            targetTab == MainActivity.TAB_DECKS -> RecallRoutes.DECKS
            targetTab == MainActivity.TAB_LIBRARY -> RecallRoutes.LIBRARY
            targetTab == MainActivity.TAB_STATS -> RecallRoutes.STATS
            targetTab == MainActivity.TAB_SETTINGS -> RecallRoutes.SETTINGS
            targetTab == MainActivity.TAB_STUDY -> RecallRoutes.STUDY_ALL
            matchedDeck != null -> RecallRoutes.studyDeck(matchedDeck.id)
            else -> null
        }
        if (targetRoute != null) {
            if (targetRoute in RecallRoutes.ROOT_TAB_ROUTES) {
                navController.navigate(targetRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            } else {
                navController.navigate(targetRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = false
                    }
                    launchSingleTop = true
                }
            }
        }
        onConsumeLaunchRequest()
    }

    // Handle incoming `.recalldeck` ACTION_VIEW content/file URI
    LaunchedEffect(incomingDeckUri) {
        val uri = incomingDeckUri ?: return@LaunchedEffect
        onConsumeIncomingDeckUri()
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Couldn't open the selected .recalldeck file.")
                val payload = RecallDeckCodec.decodeFromBytes(bytes)
                container.sharingRepository.importDeck(payload)
            }
        }
        result.onSuccess { importedDeck ->
            container.hapticsService.notify(HapticsService.Notify.SUCCESS)
            incomingImportDialog = IncomingImportDialogState.Success(importedDeck)
            scope.launch { updateRecallWidgets(context) }
        }.onFailure { err ->
            container.hapticsService.notify(HapticsService.Notify.ERROR)
            incomingImportDialog = IncomingImportDialogState.Failure(
                err.message ?: "Couldn't import this .recalldeck file.",
            )
        }
    }

    val currentWhatsNewKey = remember {
        computeWhatsNewVersionKey(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            catalogVersion = WhatsNewCatalog.CURRENT_WHATS_NEW_VERSION,
        )
    }
    val shouldShowWhatsNew = !skipOnboardingOverride &&
        !whatsNewDismissedThisSession &&
        resolvedSettings.onboardingCompleted &&
        resolvedSettings.lastSeenWhatsNewVersion != currentWhatsNewKey

    val rootTabIndex = RecallRoutes.ROOT_TAB_ROUTES.indexOf(currentRoute)
    val showFloatingTabBar = rootTabIndex >= 0

    val tabItems = remember(totalDueToday) {
        listOf(
            LiquidGlassTabItem(
                label = "Decks",
                icon = Icons.Outlined.Style,
                selectedIcon = Icons.Rounded.Style,
                badgeCount = totalDueToday,
            ),
            LiquidGlassTabItem(
                label = "Library",
                icon = Icons.Outlined.Explore,
                selectedIcon = Icons.Rounded.Explore,
            ),
            LiquidGlassTabItem(
                label = "Stats",
                icon = Icons.Outlined.BarChart,
                selectedIcon = Icons.Rounded.BarChart,
            ),
            LiquidGlassTabItem(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                selectedIcon = Icons.Rounded.Settings,
            ),
        )
    }

    val rootLiquidState = rememberRecallLiquidState()

    // Adaptive chrome: floating capsule on phones / folded cover, floating rail when unfolded.
    val windowSize = rememberRecallWindowSize()
    val useNavigationRail = windowSize.isUnfolded
    val rootTabChrome = if (useNavigationRail) {
        RecallChromeInsets.NavigationRail
    } else {
        RecallChromeInsets.FloatingTabBar
    }
    val palette = LocalRecallColors.current
    val navigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val onSelectTab: (Int) -> Unit = { index ->
        val targetRoute = RecallRoutes.ROOT_TAB_ROUTES.getOrNull(index)
        if (targetRoute != null && targetRoute != currentRoute) {
            container.hapticsService.selection()
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LiquidGlassBackground(modifier = modifier.fillMaxSize()) {
        // Screen content captured by rootLiquidState so LiquidGlassFloatingTabBar refracts live pixels behind it
        Box(
            modifier = Modifier
                .fillMaxSize()
                .recallLiquefiable(rootLiquidState),
        ) {
            NavHost(
                navController = navController,
                startDestination = RecallRoutes.DECKS,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(RecallRoutes.DECKS) {
                    RootTabChrome(rootTabChrome) {
                        DecksHomeScreen(
                            deckRepository = container.deckRepository,
                            cardRepository = container.cardRepository,
                            schedulingService = container.studySchedulingService,
                            settingsRepository = container.settingsRepository,
                            sharingRepository = container.sharingRepository,
                            socialRepository = container.socialRepository,
                            hapticsService = container.hapticsService,
                            onOpenDeck = { deckId ->
                                navController.navigate(RecallRoutes.deckDetail(deckId))
                            },
                            onQuickStudy = { deckId ->
                                navController.navigate(RecallRoutes.studyDeck(deckId))
                            },
                            onOpenImport = { deckId ->
                                navController.navigate(RecallRoutes.importHub(deckId))
                            },
                        )
                    }
                }

                composable(
                    route = RecallRoutes.DECK_DETAIL_PATTERN,
                    arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
                ) { entry ->
                    val deckId = Uri.decode(entry.arguments?.getString("deckId").orEmpty())
                    DeckDetailScreen(
                        deckId = deckId,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        schedulingService = container.studySchedulingService,
                        settingsRepository = container.settingsRepository,
                        sharingRepository = container.sharingRepository,
                        socialRepository = container.socialRepository,
                        hapticsService = container.hapticsService,
                        onNavigateBack = { navController.popBackStack() },
                        onStartStudy = { id ->
                            navController.navigate(RecallRoutes.studyDeck(id))
                        },
                        onAddCard = { id ->
                            navController.navigate(RecallRoutes.addCard(id))
                        },
                        onEditCard = { dId, cId ->
                            navController.navigate(RecallRoutes.editCard(dId, cId))
                        },
                        onOpenAICreate = { id ->
                            pendingAiInitialText = null
                            navController.navigate(RecallRoutes.aiCreate(id))
                        },
                        onOpenImport = { id ->
                            navController.navigate(RecallRoutes.importHub(id))
                        },
                    )
                }

                composable(
                    route = RecallRoutes.STUDY_DECK_PATTERN,
                    arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
                ) { entry ->
                    val deckId = Uri.decode(entry.arguments?.getString("deckId").orEmpty())
                    StudyRoute(
                        target = StudySessionTarget.SingleDeck(deckId),
                        schedulingService = container.studySchedulingService,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        settingsRepository = container.settingsRepository,
                        statsRepository = container.statsRepository,
                        socialRepository = container.socialRepository,
                        speechService = container.speechService,
                        hapticsService = container.hapticsService,
                        onClose = {
                            scope.launch { updateRecallWidgets(context) }
                            if (!navController.popBackStack()) {
                                navController.navigate(RecallRoutes.DECKS) {
                                    popUpTo(navController.graph.findStartDestination().id)
                                    launchSingleTop = true
                                }
                            }
                        },
                        onEditCard = { cardId, dId ->
                            navController.navigate(RecallRoutes.editCard(dId, cardId))
                        },
                    )
                }

                composable(RecallRoutes.STUDY_ALL) {
                    StudyRoute(
                        target = StudySessionTarget.AllDue,
                        schedulingService = container.studySchedulingService,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        settingsRepository = container.settingsRepository,
                        statsRepository = container.statsRepository,
                        socialRepository = container.socialRepository,
                        speechService = container.speechService,
                        hapticsService = container.hapticsService,
                        onClose = {
                            scope.launch { updateRecallWidgets(context) }
                            if (!navController.popBackStack()) {
                                navController.navigate(RecallRoutes.DECKS) {
                                    popUpTo(navController.graph.findStartDestination().id)
                                    launchSingleTop = true
                                }
                            }
                        },
                        onEditCard = { cardId, dId ->
                            navController.navigate(RecallRoutes.editCard(dId, cardId))
                        },
                    )
                }

                composable(
                    route = RecallRoutes.EDITOR_ADD_PATTERN,
                    arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
                ) { entry ->
                    val deckId = Uri.decode(entry.arguments?.getString("deckId").orEmpty())
                    AddEditCardScreen(
                        deckId = deckId,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        cardId = null,
                        hapticsService = container.hapticsService,
                        onNavigateBack = { navController.popBackStack() },
                        onCardSaved = {
                            scope.launch { updateRecallWidgets(context) }
                        },
                        aiCardService = container.aiCardService,
                        settingsRepository = container.settingsRepository,
                    )
                }

                composable(
                    route = RecallRoutes.EDITOR_EDIT_PATTERN,
                    arguments = listOf(
                        navArgument("deckId") { type = NavType.StringType },
                        navArgument("cardId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val deckId = Uri.decode(entry.arguments?.getString("deckId").orEmpty())
                    val cardId = Uri.decode(entry.arguments?.getString("cardId").orEmpty())
                    AddEditCardScreen(
                        deckId = deckId,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        cardId = cardId,
                        hapticsService = container.hapticsService,
                        onNavigateBack = { navController.popBackStack() },
                        onCardSaved = {
                            scope.launch { updateRecallWidgets(context) }
                        },
                        aiCardService = container.aiCardService,
                        settingsRepository = container.settingsRepository,
                    )
                }

                composable(
                    route = RecallRoutes.EDITOR_AI_PATTERN,
                    arguments = listOf(
                        navArgument("deckId") { type = NavType.StringType },
                        navArgument("initialText") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val deckId = Uri.decode(entry.arguments?.getString("deckId").orEmpty())
                    val argText = entry.arguments?.getString("initialText")?.let(Uri::decode)
                    val initialText = remember(entry.id) {
                        val buffered = pendingAiInitialText
                        pendingAiInitialText = null
                        buffered ?: argText
                    }
                    AICreateScreen(
                        deckId = deckId,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        aiCardService = container.aiCardService,
                        initialText = initialText,
                        hapticsService = container.hapticsService,
                        settingsRepository = container.settingsRepository,
                        onNavigateBack = { navController.popBackStack() },
                        onCardsAdded = {
                            scope.launch { updateRecallWidgets(context) }
                            navController.popBackStack()
                        },
                    )
                }

                composable(
                    route = RecallRoutes.EDITOR_IMPORT_PATTERN,
                    arguments = listOf(
                        navArgument("deckId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    val deckId = entry.arguments?.getString("deckId")?.let(Uri::decode)
                    ImportHubScreen(
                        deckId = deckId,
                        deckRepository = container.deckRepository,
                        cardRepository = container.cardRepository,
                        sharingRepository = container.sharingRepository,
                        ankiApkgImporter = container.ankiApkgImporter,
                        pdfTextExtractor = container.pdfTextExtractor,
                        aiCardService = container.aiCardService,
                        hapticsService = container.hapticsService,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenAICreateWithText = { targetDeckId, extractedText ->
                            pendingAiInitialText = extractedText
                            val inlineParam = if (extractedText.length <= 512) extractedText else null
                            navController.navigate(RecallRoutes.aiCreate(targetDeckId, inlineParam))
                        },
                        onImported = {
                            scope.launch { updateRecallWidgets(context) }
                        },
                    )
                }

                composable(RecallRoutes.LIBRARY) {
                    RootTabChrome(rootTabChrome) {
                        LibraryScreen(
                            socialRepository = container.socialRepository,
                            sharingRepository = container.sharingRepository,
                            deckRepository = container.deckRepository,
                            statsRepository = container.statsRepository,
                            settingsRepository = container.settingsRepository,
                            hapticsService = container.hapticsService,
                            onDeckImported = {
                                scope.launch { updateRecallWidgets(context) }
                            },
                            onOpenDeck = { deckId ->
                                navController.navigate(RecallRoutes.deckDetail(deckId))
                            },
                        )
                    }
                }

                composable(RecallRoutes.STATS) {
                    RootTabChrome(rootTabChrome) {
                        StatsScreen(
                            statsRepository = container.statsRepository,
                            deckRepository = container.deckRepository,
                            cardRepository = container.cardRepository,
                            settingsRepository = container.settingsRepository,
                            hapticsService = container.hapticsService,
                            onShareCsv = { csv -> shareCsvViaFileProvider(context, csv) },
                        )
                    }
                }

                composable(RecallRoutes.SETTINGS) {
                    RootTabChrome(rootTabChrome) {
                        SettingsScreen(
                            settingsRepository = container.settingsRepository,
                            authRepository = container.authRepository,
                            secureKeyStore = container.secureKeyStore,
                            reminderService = container.reminderService,
                            aiCardService = container.aiCardService,
                            statsRepository = container.statsRepository,
                            hapticsService = container.hapticsService,
                            appVersion = BuildConfig.VERSION_NAME,
                            buildNumber = BuildConfig.VERSION_CODE.toString(),
                            onShareExportCsv = { csv -> shareCsvViaFileProvider(context, csv) },
                            onDataErased = {
                                scope.launch { updateRecallWidgets(context) }
                                navController.navigate(RecallRoutes.DECKS) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }
            }

            // Soft fade under the floating capsule: scrolling content dissolves into the canvas
            // instead of peeking out, hard-edged, in the strip below the pill.
            AnimatedVisibility(
                visible = showFloatingTabBar && !useNavigationRail,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(
                            navigationBarInset +
                                RecallChromeDefaults.TabBarBottomMargin +
                                RecallChromeDefaults.TabBarHeight +
                                28.dp,
                        )
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.42f to palette.background.copy(alpha = 0.72f),
                                1.00f to palette.background.copy(alpha = 0.96f),
                            ),
                        ),
                )
            }
        }

        // Floating Liquid Glass navigation (refracting live pixels from rootLiquidState)
        CompositionLocalProvider(LocalLiquidState provides rootLiquidState) {
            AnimatedVisibility(
                visible = showFloatingTabBar && !useNavigationRail,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                LiquidGlassFloatingTabBar(
                    items = tabItems,
                    selectedIndex = rootTabIndex.coerceAtLeast(0),
                    onSelect = onSelectTab,
                )
            }

            AnimatedVisibility(
                visible = showFloatingTabBar && useNavigationRail,
                enter = fadeIn() + slideInHorizontally { -it / 2 },
                exit = fadeOut() + slideOutHorizontally { -it / 2 },
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                LiquidGlassNavigationRail(
                    items = tabItems,
                    selectedIndex = rootTabIndex.coerceAtLeast(0),
                    onSelect = onSelectTab,
                )
            }
        }
    }

    // Auto-shown What's New sheet when version changes after onboarding completes
    if (shouldShowWhatsNew) {
        WhatsNewSheet(
            appVersion = BuildConfig.VERSION_NAME,
            onDismiss = {
                whatsNewDismissedThisSession = true
                scope.launch {
                    container.settingsRepository.updateSettings { current ->
                        current.copy(lastSeenWhatsNewVersion = currentWhatsNewKey)
                    }
                }
            },
        )
    }

    // Incoming `.recalldeck` file import confirmation / error dialog
    when (val dialog = incomingImportDialog) {
        is IncomingImportDialogState.Success -> {
            AlertDialog(
                onDismissRequest = { incomingImportDialog = null },
                title = { Text("Deck imported") },
                text = {
                    Text("\"${dialog.deck.name}\" has been added to your Decks.")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val deckId = dialog.deck.id
                            incomingImportDialog = null
                            navController.navigate(RecallRoutes.deckDetail(deckId)) {
                                launchSingleTop = true
                            }
                        },
                    ) {
                        Text("Open deck")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { incomingImportDialog = null }) {
                        Text("Done")
                    }
                },
            )
        }

        is IncomingImportDialogState.Failure -> {
            AlertDialog(
                onDismissRequest = { incomingImportDialog = null },
                title = { Text("Couldn't import deck") },
                text = { Text(dialog.message) },
                confirmButton = {
                    TextButton(onClick = { incomingImportDialog = null }) {
                        Text("OK")
                    }
                },
            )
        }

        null -> Unit
    }
}

/**
 * Tells a root tab screen how much room the floating navigation takes (bottom capsule or
 * leading rail). Pushed screens sit outside it and keep the full canvas.
 */
@Composable
private fun RootTabChrome(
    insets: RecallChromeInsets,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalRecallChromeInsets provides insets, content = content)
}

/**
 * Derives a stable integer key from `BuildConfig.VERSION_NAME` / `VERSION_CODE` and
 * [WhatsNewCatalog.CURRENT_WHATS_NEW_VERSION] so bumping either version triggers [WhatsNewSheet] once.
 */
internal fun computeWhatsNewVersionKey(
    versionName: String,
    versionCode: Int,
    catalogVersion: Int,
): Int {
    val parts = versionName.split('.').mapNotNull { segment ->
        segment.takeWhile { it.isDigit() }.toIntOrNull()
    }
    val semverKey = when {
        parts.size >= 3 -> parts[0] * 10_000 + parts[1] * 100 + parts[2]
        parts.size == 2 -> parts[0] * 10_000 + parts[1] * 100
        parts.size == 1 -> parts[0] * 10_000
        else -> 0
    }
    return semverKey * 100 + maxOf(versionCode, catalogVersion)
}

/**
 * Exports RFC-4180 CSV study history via FileProvider attachment, falling back to plain text share.
 */
private fun shareCsvViaFileProvider(context: Context, csvContent: String) {
    runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "recall-study-history.csv").apply {
            writeText(csvContent, Charsets.UTF_8)
        }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrNull()

        val sendIntent = if (contentUri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Recall study history.csv")
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Recall study history.csv")
                putExtra(Intent.EXTRA_TEXT, csvContent)
            }
        }
        val chooser = Intent.createChooser(sendIntent, "Export study history CSV").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
