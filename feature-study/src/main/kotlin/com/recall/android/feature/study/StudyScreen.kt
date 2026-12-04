package com.recall.android.feature.study

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.components.EmptyStateGlassCard
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallRating
import com.recall.android.designsystem.components.RecallRatingBar
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallMotion
import com.recall.android.designsystem.tokens.RecallPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewDirection
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.SpeechService
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.repository.StudySchedulingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Primary navigation entry point for studying a single deck or all due cards.
 * Instantiates and manages a [StudySessionController] bound to the composable's coroutine scope.
 */
@Composable
fun StudyRoute(
    target: StudySessionTarget,
    schedulingService: StudySchedulingService,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    settingsRepository: SettingsRepository,
    onClose: () -> Unit,
    onEditCard: (cardId: String, deckId: String) -> Unit,
    modifier: Modifier = Modifier,
    statsRepository: StatsRepository? = null,
    socialRepository: SocialRepository? = null,
    speechService: SpeechService? = null,
    hapticsService: HapticsService? = null,
    onMoveCardExternal: ((cardId: String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val controller = remember(target, schedulingService, deckRepository, cardRepository, settingsRepository) {
        StudySessionController(
            target = target,
            schedulingService = schedulingService,
            deckRepository = deckRepository,
            cardRepository = cardRepository,
            settingsRepository = settingsRepository,
            statsRepository = statsRepository,
            socialRepository = socialRepository,
            speechService = speechService,
            hapticsService = hapticsService,
            scope = scope,
        )
    }

    LaunchedEffect(controller) {
        controller.start()
    }

    DisposableEffect(controller) {
        onDispose {
            controller.abandon()
        }
    }

    StudyScreen(
        controller = controller,
        onClose = onClose,
        onEditCard = onEditCard,
        onMoveCardExternal = onMoveCardExternal,
        hapticsService = hapticsService,
        modifier = modifier,
    )
}

/**
 * Controller-driven study screen rendering the active flashcard session, celebratory summary,
 * first-run tutorial overlay, and card actions bottom sheet.
 */
@Composable
fun StudyScreen(
    controller: StudySessionController,
    onClose: () -> Unit,
    onEditCard: (cardId: String, deckId: String) -> Unit,
    modifier: Modifier = Modifier,
    onMoveCardExternal: ((cardId: String) -> Unit)? = null,
    hapticsService: HapticsService? = null,
) {
    val uiState by controller.uiState.collectAsState()
    val palette = LocalRecallColors.current
    var showCardActions by remember { mutableStateOf(false) }

    val speechLauncher = rememberSpeechRecognitionLauncher(
        onListeningStarted = controller::onSpeechListeningStarted,
        onPartialResult = controller::onSpeechPartialResult,
        onResult = controller::onSpeechResult,
        onError = controller::onSpeechError,
    )

    // Brief ambient color flash matching the chosen rating (1:1 iOS StudyView)
    LaunchedEffect(uiState.lastRatedFeedback) {
        if (uiState.lastRatedFeedback != null) {
            delay(320L)
            controller.clearLastRatedFeedback()
        }
    }

    val flashColor by animateColorAsState(
        targetValue = uiState.lastRatedFeedback?.ratingColor(palette)?.copy(alpha = 0.14f) ?: Color.Transparent,
        label = "RatingFlashColor",
    )

    LiquidGlassBackground(modifier = modifier) {
        // Ambient rating feedback wash
        if (flashColor != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(flashColor),
            )
        }

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }

            uiState.isFinished -> {
                StudySummaryScreen(
                    uiState = uiState,
                    onDone = onClose,
                    onCramAgain = controller::restartCramSession,
                    onUndoLast = controller::undo,
                )
            }

            uiState.currentItem == null -> {
                StudyEmptyQueueView(
                    deckTitle = uiState.sessionTitle,
                    onCramAgain = controller::restartCramSession,
                    onDone = onClose,
                )
            }

            else -> {
                val currentItem = uiState.currentItem!!
                StudyActiveSessionContent(
                    uiState = uiState,
                    currentItem = currentItem,
                    speechLauncher = speechLauncher,
                    controller = controller,
                    hapticsService = hapticsService,
                    onClose = onClose,
                    onOpenCardActions = { showCardActions = true },
                )
            }
        }

        // First-run Liquid Glass tutorial overlay
        AnimatedVisibility(
            visible = uiState.showTutorial,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            StudyTutorialOverlay(onDismiss = controller::dismissTutorial)
        }
    }

    // Card Actions bottom sheet
    val activeItem = uiState.currentItem
    if (showCardActions && activeItem != null) {
        CardActionsSheet(
            isFrozen = activeItem.card.isFrozen,
            currentDeckId = activeItem.deck.id,
            availableDecks = uiState.availableDecks,
            onDismiss = { showCardActions = false },
            onEditCard = { onEditCard(activeItem.card.id, activeItem.deck.id) },
            onMoveCardToDeck = { targetDeckId -> controller.moveCurrentCard(targetDeckId) },
            onToggleFreeze = controller::toggleFreezeCurrentCard,
            onResetProgress = controller::resetCurrentCardProgress,
            onDeleteCard = controller::deleteCurrentCard,
            onRequestExternalMove = onMoveCardExternal?.let { callback ->
                { callback(activeItem.card.id) }
            },
        )
    }

    // Session persistence error dialog
    uiState.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = controller::clearErrorMessage,
            title = { Text("Study data couldn't be saved") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = controller::clearErrorMessage) {
                    Text("OK")
                }
            },
        )
    }

    // Card action error dialog
    uiState.actionErrorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = controller::clearActionErrorMessage,
            title = { Text("Couldn't update the card") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = controller::clearActionErrorMessage) {
                    Text("OK")
                }
            },
        )
    }
}

@Composable
private fun StudyActiveSessionContent(
    uiState: StudySessionUiState,
    currentItem: StudyQueueItem,
    speechLauncher: SpeechRecognitionLauncher,
    controller: StudySessionController,
    hapticsService: HapticsService?,
    onClose: () -> Unit,
    onOpenCardActions: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Swipe-to-rate state (left = Again, right = Good), active only when revealed
    val dragOffsetX = remember(uiState.currentIndex, currentItem.reviewState.id) { Animatable(0f) }
    val swipeThresholdPx = with(density) { 110.dp.toPx() }
    var crossedThresholdDirection by remember(uiState.currentIndex) { mutableStateOf(0) }

    // Adaptive metrics: tight gutters on the folded cover screen, a centred reading column
    // (card ≤ 560dp) with balanced margins on the unfolded inner screen.
    val windowSize = rememberRecallWindowSize()
    val gutter = windowSize.screenPadding
    val cardMaxWidth = windowSize.readingMaxWidth

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Thin animated session progress bar
        StudyProgressBar(progress = uiState.progressFraction)

        // Top bar: Close · Queue Pill (position + new/learning/review) · Undo · Typed · Actions
        StudyTopBar(
            uiState = uiState,
            onClose = onClose,
            onUndo = controller::undo,
            onToggleTypedMode = controller::toggleTypedMode,
            onOpenCardActions = onOpenCardActions,
            compact = windowSize.isCompactCover,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .padding(horizontal = gutter, vertical = RecallSpacing.xs),
        )

        // Center 3D-flippable, swipe-to-rate Liquid Glass Flashcard
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = gutter, vertical = RecallSpacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            // The card claims most of the free height so short prompts sit in generous,
            // centred whitespace instead of a small box floating mid-screen.
            val cardMinHeight = (maxHeight * 0.72f).coerceAtLeast(240.dp).let { if (it > 540.dp) 540.dp else it }

            val swipeProgress = (abs(dragOffsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)
            val swipeHintRating: Rating? = when {
                dragOffsetX.value < -18f -> Rating.AGAIN
                dragOffsetX.value > 18f -> Rating.GOOD
                else -> null
            }
            val swipeGlowTint = swipeHintRating?.ratingColor(palette)?.copy(
                alpha = (if (palette.isDark) 0.28f else 0.18f) * swipeProgress,
            )

            val swipeModifier = if (uiState.isRevealed) {
                Modifier.pointerInput(currentItem.reviewState.id, uiState.currentIndex) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            val next = dragOffsetX.value + dragAmount
                            val dir = when {
                                next <= -swipeThresholdPx -> -1
                                next >= swipeThresholdPx -> 1
                                else -> 0
                            }
                            if (dir != 0 && dir != crossedThresholdDirection) {
                                hapticsService?.selection()
                            }
                            crossedThresholdDirection = dir
                            scope.launch { dragOffsetX.snapTo(next) }
                        },
                        onDragCancel = {
                            crossedThresholdDirection = 0
                            scope.launch {
                                dragOffsetX.animateTo(0f, RecallMotion.standardSpring())
                            }
                        },
                        onDragEnd = {
                            val finalX = dragOffsetX.value
                            crossedThresholdDirection = 0
                            when {
                                finalX <= -swipeThresholdPx -> {
                                    controller.grade(Rating.AGAIN)
                                    scope.launch { dragOffsetX.animateTo(0f, RecallMotion.standardSpring()) }
                                }
                                finalX >= swipeThresholdPx -> {
                                    controller.grade(Rating.GOOD)
                                    scope.launch { dragOffsetX.animateTo(0f, RecallMotion.standardSpring()) }
                                }
                                else -> {
                                    scope.launch { dragOffsetX.animateTo(0f, RecallMotion.standardSpring()) }
                                }
                            }
                        },
                    )
                }
            } else {
                Modifier
            }

            Box(
                modifier = Modifier
                    .widthIn(max = cardMaxWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = dragOffsetX.value
                        rotationZ = (dragOffsetX.value / 28f).coerceIn(-12f, 12f)
                    }
                    .then(swipeModifier),
            ) {
                FlippableStudyCard(
                    item = currentItem,
                    minHeight = cardMinHeight,
                    isRevealed = uiState.isRevealed,
                    swipeGlowTint = swipeGlowTint,
                    typedEvaluation = uiState.typedEvaluation,
                    pronunciationState = uiState.pronunciationState,
                    speechLauncher = speechLauncher,
                    controller = controller,
                    onTapCard = {
                        if (!uiState.isRevealed) {
                            controller.reveal()
                        }
                    },
                )

                // Subtle swipe-to-rate directional indicator pill
                if (swipeHintRating != null && swipeProgress > 0.15f) {
                    val badgeColor = swipeHintRating.ratingColor(palette)
                    LiquidGlassPill(
                        tint = badgeColor.copy(alpha = if (palette.isDark) 0.36f else 0.22f),
                        modifier = Modifier
                            .align(if (swipeHintRating == Rating.AGAIN) Alignment.TopEnd else Alignment.TopStart)
                            .padding(RecallSpacing.m)
                            .alpha(swipeProgress),
                    ) {
                        Text(
                            text = swipeHintRating.title,
                            style = RecallTypography.subheadline.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor,
                        )
                    }
                }
            }
        }

        // Bottom controls area: Typed input + Show Answer -> RecallRatingBar
        StudyBottomControls(
            uiState = uiState,
            onTypedGuessChange = controller::updateTypedGuess,
            onSubmitTypedAnswer = controller::submitTypedAnswer,
            onReveal = controller::reveal,
            onRate = controller::grade,
            modifier = Modifier
                .widthIn(max = cardMaxWidth + gutter * 2)
                .fillMaxWidth()
                .padding(horizontal = gutter, vertical = RecallSpacing.s),
        )
    }
}

@Composable
private fun StudyProgressBar(
    progress: Float,
) {
    val palette = LocalRecallColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = RecallMotion.standardSpring(),
        label = "StudyProgressFraction",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(palette.separator),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .fillMaxHeight()
                .background(
                    brush = Brush.horizontalGradient(listOf(palette.accent, palette.learning)),
                    shape = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50),
                ),
        )
    }
}

@Composable
private fun StudyTopBar(
    uiState: StudySessionUiState,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onToggleTypedMode: () -> Unit,
    onOpenCardActions: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val palette = LocalRecallColors.current
    val breakdown = uiState.remainingBreakdown
    // Folded cover screen: slightly smaller controls so the queue pill is never squeezed.
    val actionSize = if (compact) 36.dp else 40.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else RecallSpacing.xs),
    ) {
        RecallGlassIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = "End study session",
            onClick = onClose,
            size = if (compact) 38.dp else 44.dp,
        )

        // Center remaining queue pill (position + new / learning / review)
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassPill(
                contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription =
                        "Card ${uiState.currentPosition} of ${uiState.totalCount}. " +
                        "${breakdown.newCount} new, ${breakdown.learningCount} learning, ${breakdown.reviewCount} review remaining."
                },
            ) {
                Text(
                    text = "${uiState.currentPosition}/${uiState.totalCount}",
                    style = RecallTypography.caption.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(modifier = Modifier.width(RecallSpacing.xs))
                Box(
                    modifier = Modifier
                        .size(width = 1.dp, height = 12.dp)
                        .background(palette.separator),
                )
                Spacer(modifier = Modifier.width(RecallSpacing.xs))
                QueueBucketCount(count = breakdown.newCount, color = palette.accent)
                Text(
                    text = " · ",
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
                QueueBucketCount(count = breakdown.learningCount, color = palette.rating.hard)
                Text(
                    text = " · ",
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
                QueueBucketCount(count = breakdown.reviewCount, color = palette.learning)
            }
        }

        RecallGlassIconButton(
            icon = Icons.AutoMirrored.Rounded.Undo,
            contentDescription = "Undo last answer",
            tint = if (uiState.canUndo) palette.textPrimary else palette.textTertiary,
            enabled = uiState.canUndo,
            onClick = onUndo,
            size = actionSize,
        )

        RecallGlassIconButton(
            icon = Icons.Rounded.Keyboard,
            contentDescription = if (uiState.isTypedModeEnabled) {
                "Disable typed answer mode"
            } else {
                "Enable typed answer mode"
            },
            selected = uiState.isTypedModeEnabled,
            onClick = onToggleTypedMode,
            size = actionSize,
        )

        RecallGlassIconButton(
            icon = Icons.Rounded.MoreHoriz,
            contentDescription = "Card actions",
            onClick = onOpenCardActions,
            size = actionSize,
        )
    }
}

@Composable
private fun QueueBucketCount(
    count: Int,
    color: Color,
) {
    Text(
        text = count.toString(),
        style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
        color = color,
        maxLines = 1,
    )
}

@Composable
private fun FlippableStudyCard(
    item: StudyQueueItem,
    minHeight: Dp,
    isRevealed: Boolean,
    swipeGlowTint: Color?,
    typedEvaluation: TypedAnswerEvaluation?,
    pronunciationState: PronunciationCheckState,
    speechLauncher: SpeechRecognitionLauncher,
    controller: StudySessionController,
    onTapCard: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val density = LocalDensity.current.density

    val flipRotation by animateFloatAsState(
        targetValue = if (isRevealed) 180f else 0f,
        animationSpec = RecallMotion.revealSpring(),
        label = "FlashcardFlipRotationY",
    )
    val showingBack = flipRotation > 90f

    val presentation = remember(item.card.id, item.card.updatedAtMillis, item.reviewState.direction) {
        item.presentation
    }
    val blueprint = remember(item.card.noteTypeId) { item.blueprint }
    val promptSpeech = remember(presentation, item.card.fieldValues) {
        resolveFaceSpeech(
            explicitSpeech = presentation.promptSpeech,
            face = presentation.promptFace,
            values = item.card.fieldValues,
            isCloze = presentation.isCloze,
            revealed = false,
        )
    }
    val answerSpeech = remember(presentation, item.card.fieldValues) {
        resolveFaceSpeech(
            explicitSpeech = presentation.answerSpeech,
            face = presentation.answerFace,
            values = item.card.fieldValues,
            isCloze = presentation.isCloze,
            revealed = true,
        )
    }

    val cardPadding = if (rememberRecallWindowSize().isCompactCover) RecallSpacing.l else RecallSpacing.xl
    // Inner min height (card minus its padding): header pins to the top, the footer hint to
    // the bottom, and the content block is centred in whatever is left.
    val faceMinHeight = (minHeight - cardPadding * 2).coerceAtLeast(0.dp)

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationY = flipRotation
                cameraDistance = 14f * density
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapCard,
            ),
        elevated = true,
        tint = swipeGlowTint,
        contentPadding = PaddingValues(cardPadding),
    ) {
        if (!showingBack) {
            // FRONT FACE (Prompt)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = faceMinHeight)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardMetaHeader(
                    deckName = item.deck.name,
                    direction = item.reviewState.direction,
                    faceTag = "PROMPT",
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = RecallSpacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.l),
                ) {
                    CardFaceContentView(
                        blueprint = blueprint,
                        values = item.card.fieldValues,
                        face = presentation.promptFace,
                        isPrompt = true,
                        isCloze = presentation.isCloze,
                        clozeActiveGroup = presentation.clozeActiveGroup,
                        isRevealed = false,
                    )

                    // Show Listen + Speak on prompt face when explicit prompt speech is defined
                    // (e.g. Reverse Serbian Travel cards where Serbian is the prompt)
                    if (presentation.promptSpeech != null && promptSpeech != null) {
                        val expectedForPrompt = listOf(promptSpeech.text)
                        PronunciationControls(
                            speech = promptSpeech,
                            isTtsAvailable = controller.isSpeechLanguageAvailable(promptSpeech.languageCode),
                            isSpeechRecognitionAvailable = speechLauncher.isAvailable,
                            pronunciationState = pronunciationState,
                            onListen = { controller.speakText(promptSpeech.text, promptSpeech.languageCode) },
                            onSpeakToggle = {
                                if (pronunciationState is PronunciationCheckState.Listening) {
                                    speechLauncher.stopListening()
                                } else {
                                    speechLauncher.startListening(promptSpeech.languageCode, expectedForPrompt)
                                }
                            },
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flip,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Tap card to flip",
                        style = RecallTypography.caption2,
                        color = palette.textTertiary,
                    )
                }
            }
        } else {
            // BACK FACE (Answer) — counter-rotated 180° on Y so text reads naturally
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = faceMinHeight)
                    .graphicsLayer { rotationY = 180f }
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardMetaHeader(
                    deckName = item.deck.name,
                    direction = item.reviewState.direction,
                    faceTag = "ANSWER",
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = RecallSpacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    // Quiet prompt reminder, then one fading hairline: question above, answer below
                    if (!presentation.isCloze) {
                        Text(
                            text = item.card.frontPreview.takeIf { item.reviewState.direction == ReviewDirection.FORWARD }
                                ?: item.card.backPreview,
                            style = RecallTypography.callout.copy(fontSize = 15.sp, lineHeight = 21.sp),
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        PromptAnswerHairline(
                            modifier = Modifier.padding(top = RecallSpacing.xxs, bottom = RecallSpacing.xs),
                        )
                    }

                    // Typed answer match/diff feedback
                    if (typedEvaluation != null) {
                        TypedAnswerFeedbackBadge(evaluation = typedEvaluation)
                    }

                    // Full answer content (Markdown, Cloze revealed, Serbian Travel fields)
                    CardFaceContentView(
                        blueprint = blueprint,
                        values = item.card.fieldValues,
                        face = presentation.answerFace,
                        isPrompt = false,
                        isCloze = presentation.isCloze,
                        clozeActiveGroup = presentation.clozeActiveGroup,
                        isRevealed = true,
                    )

                    // Loopky-inspired Listen + Speak pronunciation practice
                    if (answerSpeech != null) {
                        val expectedCandidates = remember(answerSpeech, presentation.acceptedAnswers) {
                            (listOf(answerSpeech.text) + presentation.acceptedAnswers).distinct()
                        }
                        PronunciationControls(
                            speech = answerSpeech,
                            isTtsAvailable = controller.isSpeechLanguageAvailable(answerSpeech.languageCode),
                            isSpeechRecognitionAvailable = speechLauncher.isAvailable,
                            pronunciationState = pronunciationState,
                            onListen = { controller.speakText(answerSpeech.text, answerSpeech.languageCode) },
                            onSpeakToggle = {
                                if (pronunciationState is PronunciationCheckState.Listening) {
                                    speechLauncher.stopListening()
                                } else {
                                    speechLauncher.startListening(answerSpeech.languageCode, expectedCandidates)
                                }
                            },
                        )
                    }
                }

                // Balances the header so the answer block is optically centred
                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

/**
 * Single hairline between the prompt reminder and the answer. It fades out at both ends, so it
 * reads as a breath between question and answer rather than a ruled border.
 */
@Composable
private fun PromptAnswerHairline(modifier: Modifier = Modifier) {
    val palette = LocalRecallColors.current
    val ink = palette.textTertiary.copy(alpha = if (palette.isDark) 0.55f else 0.50f)
    Box(
        modifier = modifier
            .fillMaxWidth(0.46f)
            .height(1.dp)
            .background(
                Brush.horizontalGradient(listOf(Color.Transparent, ink, Color.Transparent)),
            ),
    )
}

@Composable
private fun CardMetaHeader(
    deckName: String,
    direction: ReviewDirection,
    faceTag: String,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = deckName,
            style = RecallTypography.caption.copy(fontWeight = FontWeight.Medium),
            color = palette.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(RecallSpacing.xs))
        val tag = if (direction == ReviewDirection.REVERSE) "$faceTag · REV" else faceTag
        // Tinted capsule: tells the faces apart at a glance without a heavy label
        Text(
            text = tag,
            style = RecallTypography.caption2.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
            ),
            color = palette.accent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .background(
                    color = palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.10f),
                    shape = CircleShape,
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun StudyBottomControls(
    uiState: StudySessionUiState,
    onTypedGuessChange: (String) -> Unit,
    onSubmitTypedAnswer: () -> Unit,
    onReveal: () -> Unit,
    onRate: (Rating) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current

    AnimatedContent(
        targetState = uiState.isRevealed,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "StudyBottomControlsTransition",
        modifier = modifier,
    ) { revealed ->
        if (revealed) {
            val mappedIntervals = remember(uiState.previewIntervals) {
                mapOf(
                    RecallRating.AGAIN to uiState.previewIntervals[Rating.AGAIN].orEmpty(),
                    RecallRating.HARD to uiState.previewIntervals[Rating.HARD].orEmpty(),
                    RecallRating.GOOD to uiState.previewIntervals[Rating.GOOD].orEmpty(),
                    RecallRating.EASY to uiState.previewIntervals[Rating.EASY].orEmpty(),
                )
            }
            RecallRatingBar(
                intervals = mappedIntervals,
                enabled = !uiState.isGrading,
                onRate = { recallRating -> onRate(recallRating.toDomainRating()) },
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                if (uiState.isTypedModeEnabled) {
                    TypedAnswerInputPill(
                        value = uiState.typedGuess,
                        onValueChange = onTypedGuessChange,
                        onSubmit = onSubmitTypedAnswer,
                    )
                }

                RecallPrimaryButton(
                    text = if (uiState.isTypedModeEnabled && uiState.typedGuess.isNotBlank()) {
                        "Check Answer"
                    } else {
                        "Show Answer"
                    },
                    icon = Icons.Rounded.Visibility,
                    onClick = if (uiState.isTypedModeEnabled) onSubmitTypedAnswer else onReveal,
                )
            }
        }
    }
}

@Composable
private fun TypedAnswerInputPill(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val shape = RoundedCornerShape(RecallRadii.control)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clip(shape)
            .background(palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.80f else 0.92f))
            .border(1.dp, palette.accent.copy(alpha = 0.35f), shape)
            .padding(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = "Type your answer…",
                style = RecallTypography.body,
                color = palette.textTertiary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = RecallTypography.body.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StudyEmptyQueueView(
    deckTitle: String,
    onCramAgain: () -> Unit,
    onDone: () -> Unit,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(RecallSpacing.m),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStateGlassCard(
            title = "Nothing due right now",
            message = "You're all caught up on $deckTitle. Come back later or run a cram session to practice ahead.",
            icon = Icons.Rounded.CheckCircle,
            actionLabel = "Done",
            onAction = onDone,
        )
        Spacer(modifier = Modifier.height(RecallSpacing.m))
        RecallSecondaryButton(
            text = "Cram Deck",
            icon = Icons.Rounded.Replay,
            tint = palette.accent,
            onClick = onCramAgain,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun Rating.ratingColor(palette: RecallPalette): Color = when (this) {
    Rating.AGAIN -> palette.rating.again
    Rating.HARD -> palette.rating.hard
    Rating.GOOD -> palette.rating.good
    Rating.EASY -> palette.rating.easy
}

private fun RecallRating.toDomainRating(): Rating = when (this) {
    RecallRating.AGAIN -> Rating.AGAIN
    RecallRating.HARD -> Rating.HARD
    RecallRating.GOOD -> Rating.GOOD
    RecallRating.EASY -> Rating.EASY
}
