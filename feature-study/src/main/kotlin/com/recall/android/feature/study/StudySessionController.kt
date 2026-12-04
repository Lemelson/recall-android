package com.recall.android.feature.study

import com.recall.android.domain.model.Card
import com.recall.android.domain.model.CardLearningState
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.model.Rating
import com.recall.android.domain.model.ReviewLog
import com.recall.android.domain.model.ReviewState
import com.recall.android.domain.model.StudyCardPresentation
import com.recall.android.domain.model.StudySession
import com.recall.android.domain.model.TypedAnswerEvaluator
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.repository.SpeechService
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.repository.StudySchedulingService
import com.recall.android.domain.scheduling.IntervalFormatter
import com.recall.android.domain.scheduling.StreakSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Target scope for a study session: either a single deck or all due cards across active decks.
 */
sealed interface StudySessionTarget {
    data class SingleDeck(val deckId: String) : StudySessionTarget
    data object AllDue : StudySessionTarget
}

/**
 * One resolved item in the active study queue.
 */
data class StudyQueueItem(
    val reviewState: ReviewState,
    val card: Card,
    val deck: Deck,
) {
    val blueprint: NoteTypeBlueprint
        get() = NoteTypeRegistry.shared.blueprintOrBasic(card.noteTypeId)

    val presentation: StudyCardPresentation
        get() = StudyCardPresentation.create(
            blueprint = blueprint,
            values = card.fieldValues,
            direction = reviewState.direction,
        )
}

/**
 * Remaining queue breakdown displayed in the study top bar pill (`new / learning / review`).
 */
data class QueueBreakdown(
    val newCount: Int = 0,
    val learningCount: Int = 0,
    val reviewCount: Int = 0,
) {
    val total: Int
        get() = newCount + learningCount + reviewCount
}

/**
 * Word-level diff token used for both typed-answer feedback and spoken pronunciation check.
 */
data class AnswerDiffToken(
    val text: String,
    val kind: Kind,
) {
    enum class Kind {
        MATCH,
        MISMATCH,
        MISSING,
    }
}

/**
 * Evaluation result for Typed Answer mode.
 */
data class TypedAnswerEvaluation(
    val guess: String,
    val expectedAnswer: String,
    val isCorrect: Boolean,
    val diffTokens: List<AnswerDiffToken>,
)

/**
 * Loopky-inspired Speak pronunciation check state.
 */
sealed interface PronunciationCheckState {
    data object Idle : PronunciationCheckState
    data class Listening(val partialTranscript: String = "") : PronunciationCheckState
    data class Evaluated(
        val transcript: String,
        val expectedAnswer: String,
        val isMatch: Boolean,
        val similarityPercent: Int,
        val diffTokens: List<AnswerDiffToken>,
    ) : PronunciationCheckState
    data class Error(val message: String) : PronunciationCheckState
}

/**
 * Immutable UI state emitted by [StudySessionController].
 */
data class StudySessionUiState(
    val isLoading: Boolean = true,
    val sessionTitle: String = "",
    val queue: List<StudyQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val isRevealed: Boolean = false,
    val isFinished: Boolean = false,
    val isCramMode: Boolean = false,
    val previewIntervals: Map<Rating, String> = emptyMap(),
    val previewIntervalSeconds: Map<Rating, Double> = emptyMap(),
    val canUndo: Boolean = false,
    val isTypedModeEnabled: Boolean = false,
    val typedGuess: String = "",
    val typedEvaluation: TypedAnswerEvaluation? = null,
    val pronunciationState: PronunciationCheckState = PronunciationCheckState.Idle,
    val reviewedCount: Int = 0,
    val learnedCount: Int = 0,
    val ratingCounts: Map<Rating, Int> = Rating.entries.associateWith { 0 },
    val elapsedMillis: Long = 0L,
    val streakSummary: StreakSummary = StreakSummary(current = 0, longest = 0),
    val showTutorial: Boolean = false,
    val availableDecks: List<Deck> = emptyList(),
    val lastRatedFeedback: Rating? = null,
    val errorMessage: String? = null,
    val actionErrorMessage: String? = null,
    val isGrading: Boolean = false,
) {
    val currentItem: StudyQueueItem?
        get() = queue.getOrNull(currentIndex)

    val totalCount: Int
        get() = queue.size

    /** One-based visible card index; 0 when there is no current card. */
    val currentPosition: Int
        get() = if (currentItem == null) 0 else currentIndex + 1

    /** Zero-based completed progress matching iOS `StudySessionModel.progressFraction`. */
    val progressFraction: Float
        get() = if (totalCount > 0) (currentIndex.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

    val remainingBreakdown: QueueBreakdown
        get() {
            if (currentIndex >= queue.size) return QueueBreakdown()
            var newCards = 0
            var learning = 0
            var review = 0
            for (i in currentIndex until queue.size) {
                when (queue[i].reviewState.snapshot.state) {
                    CardLearningState.NOT_STUDIED -> newCards++
                    CardLearningState.LEARNING -> learning++
                    CardLearningState.REVIEW, CardLearningState.MASTERED -> review++
                }
            }
            return QueueBreakdown(
                newCount = newCards,
                learningCount = learning,
                reviewCount = review,
            )
        }

    /** Retention/accuracy percentage across rated cards (Hard/Good/Easy count as recalled). */
    val accuracyPercent: Int
        get() {
            if (reviewedCount <= 0) return 100
            val successes = (ratingCounts[Rating.HARD] ?: 0) +
                (ratingCounts[Rating.GOOD] ?: 0) +
                (ratingCounts[Rating.EASY] ?: 0)
            return ((successes.toDouble() / reviewedCount.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        }
}

/**
 * Pure word-level diff & similarity helper backing both Typed Answer feedback and
 * Speak pronunciation check, using [TypedAnswerEvaluator.normalize] to preserve diacritics.
 */
object AnswerFeedbackAnalyzer {
    fun evaluateTyped(guess: String, acceptedAnswers: List<String>): TypedAnswerEvaluation {
        val trimmedGuess = guess.trim()
        val bestExpected = selectClosestExpected(trimmedGuess, acceptedAnswers)
        val isCorrect = TypedAnswerEvaluator.isCorrect(trimmedGuess, acceptedAnswers)
        val diff = buildWordDiff(guess = trimmedGuess, expected = bestExpected)
        return TypedAnswerEvaluation(
            guess = trimmedGuess,
            expectedAnswer = bestExpected,
            isCorrect = isCorrect,
            diffTokens = diff,
        )
    }

    fun evaluateSpoken(transcript: String, acceptedAnswers: List<String>): PronunciationCheckState.Evaluated {
        val trimmedTranscript = transcript.trim()
        val bestExpected = selectClosestExpected(trimmedTranscript, acceptedAnswers)
        val exactMatch = TypedAnswerEvaluator.isCorrect(trimmedTranscript, acceptedAnswers)
        val similarity = computeSimilarityPercent(trimmedTranscript, bestExpected)
        val diff = buildWordDiff(guess = trimmedTranscript, expected = bestExpected)
        // Treat exact normalized match OR very high token/character match (>= 90%) as a pass
        // to stay resilient against minor speech-recognition inflection artifacts.
        val isMatch = exactMatch || similarity >= 90
        return PronunciationCheckState.Evaluated(
            transcript = trimmedTranscript,
            expectedAnswer = bestExpected,
            isMatch = isMatch,
            similarityPercent = if (exactMatch) 100 else similarity,
            diffTokens = diff,
        )
    }

    fun selectClosestExpected(input: String, acceptedAnswers: List<String>): String {
        if (acceptedAnswers.isEmpty()) return ""
        if (acceptedAnswers.size == 1) return acceptedAnswers.first()
        val normalizedInput = TypedAnswerEvaluator.normalize(input)
        acceptedAnswers.firstOrNull { TypedAnswerEvaluator.normalize(it) == normalizedInput }?.let { return it }
        return acceptedAnswers.maxByOrNull { candidate -> computeSimilarityPercent(input, candidate) }
            ?: acceptedAnswers.first()
    }

    fun buildWordDiff(guess: String, expected: String): List<AnswerDiffToken> {
        val guessWords = TypedAnswerEvaluator.normalize(guess).split(" ").filter { it.isNotEmpty() }
        val expectedWords = TypedAnswerEvaluator.normalize(expected).split(" ").filter { it.isNotEmpty() }
        if (guessWords.isEmpty() && expectedWords.isEmpty()) return emptyList()
        if (expectedWords.isEmpty()) {
            return guessWords.map { AnswerDiffToken(it, AnswerDiffToken.Kind.MISMATCH) }
        }
        if (guessWords.isEmpty()) {
            return expectedWords.map { AnswerDiffToken(it, AnswerDiffToken.Kind.MISSING) }
        }

        val tokens = mutableListOf<AnswerDiffToken>()
        val maxLen = max(guessWords.size, expectedWords.size)
        for (i in 0 until maxLen) {
            val g = guessWords.getOrNull(i)
            val e = expectedWords.getOrNull(i)
            when {
                g != null && e != null && g == e -> {
                    tokens += AnswerDiffToken(g, AnswerDiffToken.Kind.MATCH)
                }
                g != null && e != null -> {
                    tokens += AnswerDiffToken(g, AnswerDiffToken.Kind.MISMATCH)
                }
                g != null -> {
                    tokens += AnswerDiffToken(g, AnswerDiffToken.Kind.MISMATCH)
                }
                e != null -> {
                    tokens += AnswerDiffToken(e, AnswerDiffToken.Kind.MISSING)
                }
            }
        }
        return tokens
    }

    fun computeSimilarityPercent(guess: String, expected: String): Int {
        val a = TypedAnswerEvaluator.normalize(guess)
        val b = TypedAnswerEvaluator.normalize(expected)
        if (a.isEmpty() && b.isEmpty()) return 100
        if (a.isEmpty() || b.isEmpty()) return 0
        if (a == b) return 100
        val dist = levenshteinDistance(a, b)
        val maxLen = max(a.length, b.length)
        return (((maxLen - dist).toDouble() / maxLen.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    private fun levenshteinDistance(lhs: String, rhs: String): Int {
        val m = lhs.length
        val n = rhs.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (lhs[i - 1] == rhs[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}

/**
 * StateHolder / Controller for a live Recall study session.
 *
 * Mirrors iOS `StudySessionModel` 1:1 (queue loading, learn-ahead re-queue <= 20 min,
 * live interval previews, undo stack restoring prior `ReviewStateSnapshot` via
 * `StudySchedulingService.undoGrade`, typed-answer evaluation, freeze/reset/delete pruning)
 * and extends it with "Study All Due", "Cram Again", and Loopky-inspired Listen + Speak
 * pronunciation verification.
 */
class StudySessionController(
    private val target: StudySessionTarget,
    private val schedulingService: StudySchedulingService,
    private val deckRepository: DeckRepository,
    private val cardRepository: CardRepository,
    private val settingsRepository: SettingsRepository,
    private val statsRepository: StatsRepository? = null,
    private val socialRepository: SocialRepository? = null,
    private val speechService: SpeechService? = null,
    private val hapticsService: HapticsService? = null,
    private val scope: CoroutineScope,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private data class UndoEntry(
        val reviewStateId: String,
        val previousState: ReviewState,
        val item: StudyQueueItem,
        val log: ReviewLog,
        val rating: Rating,
        val graduated: Boolean,
        val requeued: Boolean,
        val wasRevealed: Boolean,
    )

    private val _uiState = MutableStateFlow(StudySessionUiState())
    val uiState: StateFlow<StudySessionUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<UndoEntry>()
    private val activeSessionsByDeckId = LinkedHashMap<String, StudySession>()

    private var startedAtMillis: Long = clockMillis()
    private var revealedAtMillis: Long? = null
    private var syncedReviewCount: Int = 0
    private var ttsAutoPlay: Boolean = false
    private var streakFreezesAvailable: Int = 0
    private var sessionInitialized: Boolean = false

    /**
     * Loads the due queue, starts the session record(s), checks tutorial status,
     * and calculates initial preview intervals.
     */
    fun start() {
        if (sessionInitialized) return
        sessionInitialized = true
        scope.launch {
            loadSession(cramMode = false)
        }
    }

    /**
     * Restarts the session in Cram mode over all non-suspended cards in the target deck(s),
     * even if they are not currently due.
     */
    fun restartCramSession() {
        scope.launch {
            closeActiveSessions()
            loadSession(cramMode = true)
        }
    }

    private suspend fun loadSession(cramMode: Boolean) {
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                actionErrorMessage = null,
                lastRatedFeedback = null,
                pronunciationState = PronunciationCheckState.Idle,
            )
        }
        undoStack.clear()
        activeSessionsByDeckId.clear()
        startedAtMillis = clockMillis()
        revealedAtMillis = null

        val settings = runCatching { settingsRepository.getSettings() }.getOrNull()
        ttsAutoPlay = settings?.ttsAutoPlay ?: false
        streakFreezesAvailable = settings?.streakFreezesAvailable ?: 0
        hapticsService?.isEnabled = settings?.hapticsEnabled ?: true

        val allActiveDecks = runCatching {
            deckRepository.observeDecks(includeArchived = false).first()
        }.getOrElse { emptyList() }

        val targetDecks: List<Deck>
        val title: String
        when (target) {
            is StudySessionTarget.SingleDeck -> {
                val deck = deckRepository.getDeck(target.deckId)
                    ?: allActiveDecks.firstOrNull { it.id == target.deckId }
                if (deck == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sessionTitle = "Study",
                            queue = emptyList(),
                            availableDecks = allActiveDecks,
                            errorMessage = "Deck could not be found.",
                        )
                    }
                    return
                }
                targetDecks = listOf(deck)
                title = deck.name
            }

            StudySessionTarget.AllDue -> {
                targetDecks = allActiveDecks
                title = "All Due"
            }
        }

        val now = clockMillis()
        val builtQueue = mutableListOf<StudyQueueItem>()
        var sessionStartError: String? = null

        for (deck in targetDecks) {
            val cardsById = runCatching {
                cardRepository.observeCards(deck.id).first()
            }.getOrElse { emptyList() }
                .associateBy { it.card.id }

            val reviewStates: List<ReviewState> = if (cramMode) {
                cardsById.values
                    .flatMap { it.reviewStates }
                    .filter { !it.isSuspended }
            } else {
                schedulingService.todayQueue(deck.id, now)
            }

            if (reviewStates.isEmpty()) continue

            val deckItems = mutableListOf<StudyQueueItem>()
            for (rs in reviewStates) {
                val card = cardsById[rs.cardId]?.card ?: cardRepository.getCard(rs.cardId)?.card
                if (card != null) {
                    deckItems += StudyQueueItem(reviewState = rs, card = card, deck = deck)
                }
            }

            if (deckItems.isNotEmpty()) {
                builtQueue += deckItems
                runCatching {
                    schedulingService.startSession(deck.id, now)
                }.onSuccess { session ->
                    activeSessionsByDeckId[deck.id] = session
                }.onFailure { err ->
                    sessionStartError =
                        "Recall couldn't start the session record. Your answers can still be saved. ${err.message.orEmpty()}".trim()
                }
            }
        }

        // In All Due mode, prioritize due learning -> due review -> new cards across decks
        // so short learning steps aren't buried behind another deck's new cards.
        val orderedQueue = if (target is StudySessionTarget.AllDue && !cramMode) {
            builtQueue.sortedBy { item ->
                when (item.reviewState.snapshot.state) {
                    CardLearningState.LEARNING -> 0
                    CardLearningState.REVIEW, CardLearningState.MASTERED -> 1
                    CardLearningState.NOT_STUDIED -> 2
                }
            }
        } else {
            builtQueue
        }

        val streak = runCatching {
            statsRepository?.observeStreak(streakFreezesAvailable)?.first()
        }.getOrNull() ?: StreakSummary(current = 0, longest = 0)

        val shouldShowTutorial = settings != null &&
            !settings.studyTutorialCompleted &&
            orderedQueue.isNotEmpty()

        val initialIntervalsRaw = orderedQueue.firstOrNull()?.let { firstItem ->
            fetchPreviewIntervals(firstItem)
        } ?: emptyMap()

        _uiState.value = StudySessionUiState(
            isLoading = false,
            sessionTitle = title,
            queue = orderedQueue,
            currentIndex = 0,
            isRevealed = false,
            isFinished = false,
            isCramMode = cramMode,
            previewIntervalSeconds = initialIntervalsRaw,
            previewIntervals = formatIntervals(initialIntervalsRaw),
            canUndo = false,
            isTypedModeEnabled = _uiState.value.isTypedModeEnabled,
            typedGuess = "",
            typedEvaluation = null,
            pronunciationState = PronunciationCheckState.Idle,
            reviewedCount = 0,
            learnedCount = 0,
            ratingCounts = Rating.entries.associateWith { 0 },
            elapsedMillis = 0L,
            streakSummary = streak,
            showTutorial = shouldShowTutorial,
            availableDecks = allActiveDecks,
            errorMessage = sessionStartError,
        )

        if (ttsAutoPlay) {
            orderedQueue.firstOrNull()?.presentation?.promptSpeech?.let { speech ->
                speakText(speech.text, speech.languageCode)
            }
        }
    }

    /**
     * Reveals the answer side of the current card and evaluates any typed guess.
     */
    fun reveal() {
        val state = _uiState.value
        val current = state.currentItem ?: return
        if (state.isRevealed) return

        revealedAtMillis = clockMillis()
        hapticsService?.impact(HapticsService.Impact.LIGHT)

        val typedEval = if (state.isTypedModeEnabled && state.typedGuess.isNotBlank()) {
            AnswerFeedbackAnalyzer.evaluateTyped(
                guess = state.typedGuess,
                acceptedAnswers = current.presentation.acceptedAnswers,
            )
        } else {
            null
        }

        _uiState.update {
            it.copy(
                isRevealed = true,
                typedEvaluation = typedEval,
            )
        }

        if (ttsAutoPlay) {
            current.presentation.answerSpeech?.let { speech ->
                speakText(speech.text, speech.languageCode)
            }
        }
    }

    /**
     * Grades the current card, applies learn-ahead re-queuing (<= 20 min learning step),
     * pushes an undo entry, updates counters, and advances or finishes the session.
     */
    fun grade(rating: Rating) {
        scope.launch {
            gradeSuspending(rating)
        }
    }

    /**
     * Suspending version of [grade] returning true if persisted, ideal for deterministic tests.
     */
    suspend fun gradeSuspending(rating: Rating): Boolean {
        val state = _uiState.value
        val current = state.currentItem ?: return false
        if (state.isGrading) return false

        _uiState.update { it.copy(isGrading = true) }

        val now = clockMillis()
        val beforeState = current.reviewState
        val wasLearning = beforeState.snapshot.state == CardLearningState.NOT_STUDIED ||
            beforeState.snapshot.state == CardLearningState.LEARNING
        val responseTimeMs = revealedAtMillis?.let { revealedAt ->
            (now - revealedAt).coerceIn(0L, MAX_RESPONSE_TIME_MS).toInt()
        } ?: 0

        val sessionId = activeSessionsByDeckId[current.deck.id]?.id
        val log: ReviewLog = try {
            schedulingService.grade(
                reviewStateId = beforeState.id,
                rating = rating,
                sessionId = sessionId,
                responseTimeMs = responseTimeMs,
                nowMillis = now,
            )
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    isGrading = false,
                    errorMessage = "Your answer wasn't saved. Please try again. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
            return false
        }

        speechService?.stop()
        hapticsService?.impact(rating.toHapticImpact())

        val afterState = resolveAfterState(beforeState, current.card.id, log, rating, now)
        val afterSnapshot = afterState.snapshot
        val graduated = wasLearning && (
            afterSnapshot.state == CardLearningState.REVIEW ||
                afterSnapshot.state == CardLearningState.MASTERED
        )

        // Anki / iOS Recall learn-ahead horizon: re-insert short learning steps (<= 20 min)
        // into the active session queue so the learner practices them again in this session.
        val requeued = afterSnapshot.state == CardLearningState.LEARNING &&
            afterSnapshot.intervalSeconds > 0.0 &&
            afterSnapshot.intervalSeconds <= REQUEUE_HORIZON_SECONDS

        val updatedQueue = state.queue.toMutableList()
        // Keep the historical slot updated with the graded ReviewState while retaining Undo's previousState
        updatedQueue[state.currentIndex] = current.copy(reviewState = afterState)
        if (requeued) {
            updatedQueue.add(current.copy(reviewState = afterState))
        }

        undoStack.addLast(
            UndoEntry(
                reviewStateId = beforeState.id,
                previousState = beforeState,
                item = current,
                log = log,
                rating = rating,
                graduated = graduated,
                requeued = requeued,
                wasRevealed = state.isRevealed,
            ),
        )

        val nextIndex = state.currentIndex + 1
        val newReviewed = state.reviewedCount + 1
        val newLearned = state.learnedCount + if (graduated) 1 else 0
        val newRatingCounts = state.ratingCounts.toMutableMap().apply {
            put(rating, (get(rating) ?: 0) + 1)
        }

        revealedAtMillis = null

        val reachedEnd = nextIndex >= updatedQueue.size
        val nextIntervalsRaw = if (!reachedEnd) {
            fetchPreviewIntervals(updatedQueue[nextIndex])
        } else {
            emptyMap()
        }

        val elapsed = max(0L, clockMillis() - startedAtMillis)
        _uiState.update {
            it.copy(
                queue = updatedQueue,
                currentIndex = nextIndex,
                isRevealed = false,
                previewIntervalSeconds = nextIntervalsRaw,
                previewIntervals = formatIntervals(nextIntervalsRaw),
                canUndo = undoStack.isNotEmpty(),
                typedGuess = "",
                typedEvaluation = null,
                pronunciationState = PronunciationCheckState.Idle,
                reviewedCount = newReviewed,
                learnedCount = newLearned,
                ratingCounts = newRatingCounts,
                elapsedMillis = elapsed,
                lastRatedFeedback = rating,
                errorMessage = null,
                isGrading = false,
            )
        }

        if (reachedEnd) {
            finishSuspending()
        } else if (ttsAutoPlay) {
            updatedQueue[nextIndex].presentation.promptSpeech?.let { speech ->
                speakText(speech.text, speech.languageCode)
            }
        }

        return true
    }

    /**
     * Reverts the most recent review via [StudySchedulingService.undoGrade] and restores
     * the card back at the head of the active queue in its exact pre-grade state.
     */
    fun undo() {
        scope.launch {
            undoSuspending()
        }
    }

    /**
     * Suspending version of [undo] returning true if an entry was undone.
     */
    suspend fun undoSuspending(): Boolean {
        val entry = undoStack.removeLastOrNull() ?: return false
        try {
            schedulingService.undoGrade(
                reviewLogId = entry.log.id,
                previousState = entry.previousState,
            )
        } catch (err: Throwable) {
            undoStack.addLast(entry)
            _uiState.update {
                it.copy(
                    errorMessage = "The last answer could not be undone. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
            return false
        }

        speechService?.stop()
        val state = _uiState.value
        val updatedQueue = state.queue.toMutableList()
        var currentIndex = state.currentIndex

        // If the undone grade appended a learn-ahead copy in the unseen tail, remove that tail copy first.
        if (entry.requeued) {
            val tailIndex = updatedQueue.indexOfLast { it.reviewState.id == entry.reviewStateId }
            if (tailIndex >= currentIndex) {
                updatedQueue.removeAt(tailIndex)
            }
        }

        val restoredItem = entry.item.copy(reviewState = entry.previousState)

        // Restore the undone card at its last seen occurrence (or re-insert at currentIndex if pruned).
        val priorPosition = updatedQueue.indexOfLast { it.reviewState.id == entry.reviewStateId }
        val targetIndex = if (priorPosition != -1) {
            updatedQueue[priorPosition] = restoredItem
            priorPosition
        } else {
            val insertAt = currentIndex.coerceIn(0, updatedQueue.size)
            updatedQueue.add(insertAt, restoredItem)
            insertAt
        }

        val newRatingCounts = state.ratingCounts.toMutableMap().apply {
            put(entry.rating, max(0, (get(entry.rating) ?: 0) - 1))
        }
        val intervalsRaw = fetchPreviewIntervals(restoredItem)

        revealedAtMillis = if (entry.wasRevealed) clockMillis() else null

        _uiState.update {
            it.copy(
                queue = updatedQueue,
                currentIndex = targetIndex,
                isFinished = false,
                isRevealed = entry.wasRevealed,
                previewIntervalSeconds = intervalsRaw,
                previewIntervals = formatIntervals(intervalsRaw),
                canUndo = undoStack.isNotEmpty(),
                typedGuess = "",
                typedEvaluation = null,
                pronunciationState = PronunciationCheckState.Idle,
                reviewedCount = max(0, it.reviewedCount - 1),
                learnedCount = max(0, it.learnedCount - if (entry.graduated) 1 else 0),
                ratingCounts = newRatingCounts,
                lastRatedFeedback = null,
                errorMessage = null,
            )
        }
        hapticsService?.selection()
        return true
    }

    /**
     * Toggles Typed Answer mode on/off.
     */
    fun toggleTypedMode() {
        hapticsService?.selection()
        _uiState.update {
            val nextEnabled = !it.isTypedModeEnabled
            it.copy(
                isTypedModeEnabled = nextEnabled,
                typedGuess = if (nextEnabled) it.typedGuess else "",
                typedEvaluation = if (nextEnabled) it.typedEvaluation else null,
            )
        }
    }

    /**
     * Updates the in-progress typed answer text.
     */
    fun updateTypedGuess(text: String) {
        _uiState.update { it.copy(typedGuess = text) }
    }

    /**
     * Submits the typed answer: reveals the card and evaluates the guess via [TypedAnswerEvaluator].
     */
    fun submitTypedAnswer() {
        reveal()
    }

    // region Loopky-inspired Listen + Speak pronunciation

    fun speakText(text: String, languageCode: String) {
        if (text.isBlank()) return
        speechService?.speak(text, languageCode)
        hapticsService?.selection()
    }

    fun stopSpeaking() {
        speechService?.stop()
    }

    fun isSpeechLanguageAvailable(languageCode: String): Boolean =
        speechService?.isLanguageAvailable(languageCode) ?: false

    fun onSpeechListeningStarted() {
        speechService?.stop()
        hapticsService?.impact(HapticsService.Impact.LIGHT)
        _uiState.update {
            it.copy(pronunciationState = PronunciationCheckState.Listening())
        }
    }

    fun onSpeechPartialResult(partialText: String) {
        _uiState.update {
            if (it.pronunciationState is PronunciationCheckState.Listening) {
                it.copy(pronunciationState = PronunciationCheckState.Listening(partialText))
            } else {
                it
            }
        }
    }

    /**
     * Compares a recognized speech transcript against expected answers for the active card face.
     *
     * @param transcript Recognized text from Android `SpeechRecognizer`.
     * @param expectedCandidates Optional explicit expected candidates (e.g., face speech text + accepted answers).
     */
    fun onSpeechResult(transcript: String, expectedCandidates: List<String> = emptyList()) {
        val current = _uiState.value.currentItem ?: return
        val candidates = expectedCandidates
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { defaultSpeechCandidates(current) }

        if (transcript.isBlank()) {
            _uiState.update {
                it.copy(
                    pronunciationState = PronunciationCheckState.Error(
                        "Didn't catch that. Tap Speak and try again.",
                    ),
                )
            }
            return
        }

        val evaluated = AnswerFeedbackAnalyzer.evaluateSpoken(
            transcript = transcript,
            acceptedAnswers = candidates,
        )
        if (evaluated.isMatch) {
            hapticsService?.notify(HapticsService.Notify.SUCCESS)
        } else {
            hapticsService?.impact(HapticsService.Impact.MEDIUM)
        }
        _uiState.update {
            it.copy(pronunciationState = evaluated)
        }
    }

    fun onSpeechError(message: String) {
        _uiState.update {
            it.copy(pronunciationState = PronunciationCheckState.Error(message))
        }
    }

    fun clearPronunciationState() {
        _uiState.update {
            it.copy(pronunciationState = PronunciationCheckState.Idle)
        }
    }

    // endregion

    // region Card Actions (Freeze/Suspend, Reset, Move, Delete, Refresh)

    fun toggleFreezeCurrentCard() {
        scope.launch {
            toggleFreezeCurrentCardSuspending()
        }
    }

    suspend fun toggleFreezeCurrentCardSuspending() {
        val current = _uiState.value.currentItem ?: return
        val freezing = !current.card.isFrozen
        try {
            cardRepository.setFrozen(current.card.id, freezing)
            hapticsService?.selection()
            if (freezing) {
                skipCurrentAndDropCard(cardId = current.card.id, dropAllForCard = true)
            } else {
                refreshCurrentCardSuspending()
            }
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    actionErrorMessage = "The frozen state was not saved. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    fun resetCurrentCardProgress() {
        scope.launch {
            resetCurrentCardProgressSuspending()
        }
    }

    suspend fun resetCurrentCardProgressSuspending() {
        val current = _uiState.value.currentItem ?: return
        try {
            cardRepository.resetProgress(current.card.id)
            hapticsService?.selection()
            skipCurrentAndDropCard(cardId = current.card.id, dropAllForCard = false)
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    actionErrorMessage = "The card's progress was not reset. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    fun moveCurrentCard(targetDeckId: String) {
        scope.launch {
            moveCurrentCardSuspending(targetDeckId)
        }
    }

    suspend fun moveCurrentCardSuspending(targetDeckId: String) {
        val current = _uiState.value.currentItem ?: return
        if (targetDeckId == current.deck.id) return
        try {
            cardRepository.moveCard(current.card.id, targetDeckId)
            hapticsService?.selection()
            if (target is StudySessionTarget.SingleDeck) {
                skipCurrentAndDropCard(cardId = current.card.id, dropAllForCard = true)
            } else {
                refreshCurrentCardSuspending()
            }
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    actionErrorMessage = "The card could not be moved. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    fun deleteCurrentCard() {
        scope.launch {
            deleteCurrentCardSuspending()
        }
    }

    suspend fun deleteCurrentCardSuspending() {
        val current = _uiState.value.currentItem ?: return
        try {
            cardRepository.deleteCard(current.card.id)
            hapticsService?.selection()
            skipCurrentAndDropCard(cardId = current.card.id, dropAllForCard = true)
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    actionErrorMessage = "The card could not be deleted. ${err.message.orEmpty()}".trim(),
                )
            }
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    /**
     * Refreshes the current card's fields/metadata after an external edit flow completes.
     */
    fun refreshCurrentCard() {
        scope.launch {
            refreshCurrentCardSuspending()
        }
    }

    suspend fun refreshCurrentCardSuspending() {
        val state = _uiState.value
        val current = state.currentItem ?: return
        val refreshed = cardRepository.getCard(current.card.id) ?: run {
            skipCurrentAndDropCard(cardId = current.card.id, dropAllForCard = true)
            return
        }
        val refreshedStatesById = refreshed.reviewStates.associateBy { it.id }
        val updatedQueue = state.queue.map { item ->
            if (item.card.id == refreshed.card.id) {
                item.copy(
                    card = refreshed.card,
                    reviewState = refreshedStatesById[item.reviewState.id] ?: item.reviewState,
                )
            } else {
                item
            }
        }
        val nextCurrent = updatedQueue.getOrNull(state.currentIndex)
        val intervalsRaw = nextCurrent?.let { fetchPreviewIntervals(it) } ?: emptyMap()
        _uiState.update {
            it.copy(
                queue = updatedQueue,
                previewIntervalSeconds = intervalsRaw,
                previewIntervals = formatIntervals(intervalsRaw),
            )
        }
    }

    // endregion

    // region Tutorial, Errors, Lifecycle

    fun dismissTutorial() {
        _uiState.update { it.copy(showTutorial = false) }
        scope.launch {
            runCatching {
                settingsRepository.updateSettings { it.copy(studyTutorialCompleted = true) }
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearActionErrorMessage() {
        _uiState.update { it.copy(actionErrorMessage = null) }
    }

    fun clearLastRatedFeedback() {
        _uiState.update { it.copy(lastRatedFeedback = null) }
    }

    /**
     * Called when leaving the study screen prematurely so active session records are cleanly closed.
     */
    fun abandon() {
        speechService?.stop()
        if (_uiState.value.isFinished) return
        scope.launch {
            closeActiveSessions()
        }
    }

    // endregion

    private suspend fun finishSuspending() {
        var closeError: String? = null
        val now = clockMillis()
        for (session in activeSessionsByDeckId.values) {
            runCatching {
                schedulingService.endSession(session.id, now)
            }.onFailure { err ->
                closeError =
                    "Your answers were saved, but Recall couldn't close the session summary. ${err.message.orEmpty()}".trim()
            }
        }

        val updatedStreak = runCatching {
            statsRepository?.observeStreak(streakFreezesAvailable)?.first()
        }.getOrNull() ?: _uiState.value.streakSummary.let { prev ->
            if (_uiState.value.reviewedCount > 0 && prev.current == 0) {
                prev.copy(current = 1, longest = max(1, prev.longest))
            } else {
                prev
            }
        }

        val reviewed = _uiState.value.reviewedCount
        val social = socialRepository
        if (social != null && social.isRemote && reviewed > syncedReviewCount) {
            val delta = reviewed - syncedReviewCount
            runCatching {
                social.recordStudyActivity(now, delta)
                syncedReviewCount = reviewed
            }
        }

        _uiState.update {
            it.copy(
                isRevealed = false,
                isFinished = true,
                elapsedMillis = max(0L, now - startedAtMillis),
                streakSummary = updatedStreak,
                errorMessage = closeError ?: it.errorMessage,
            )
        }

        if (closeError == null) {
            hapticsService?.notify(HapticsService.Notify.SUCCESS)
        } else {
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    private suspend fun closeActiveSessions() {
        val now = clockMillis()
        for (session in activeSessionsByDeckId.values) {
            runCatching { schedulingService.endSession(session.id, now) }
        }
        activeSessionsByDeckId.clear()
    }

    private suspend fun skipCurrentAndDropCard(cardId: String, dropAllForCard: Boolean) {
        val state = _uiState.value
        val current = state.currentItem ?: return
        val pruned = prunedQueue(state.queue, state.currentIndex) { item ->
            dropAllForCard && item.card.id == cardId
        }
        var newIndex = pruned.index
        if (!dropAllForCard && newIndex < pruned.queue.size && pruned.queue[newIndex].reviewState.id == current.reviewState.id) {
            newIndex += 1
        }
        val clampedIndex = newIndex.coerceIn(0, pruned.queue.size)
        val reachedEnd = clampedIndex >= pruned.queue.size
        val nextIntervalsRaw = if (!reachedEnd) {
            fetchPreviewIntervals(pruned.queue[clampedIndex])
        } else {
            emptyMap()
        }

        revealedAtMillis = null
        _uiState.update {
            it.copy(
                queue = pruned.queue,
                currentIndex = clampedIndex,
                isRevealed = false,
                previewIntervalSeconds = nextIntervalsRaw,
                previewIntervals = formatIntervals(nextIntervalsRaw),
                typedGuess = "",
                typedEvaluation = null,
                pronunciationState = PronunciationCheckState.Idle,
            )
        }
        if (reachedEnd) {
            finishSuspending()
        }
    }

    private suspend fun resolveAfterState(
        beforeState: ReviewState,
        cardId: String,
        log: ReviewLog,
        rating: Rating,
        nowMillis: Long,
    ): ReviewState {
        val persisted = runCatching {
            cardRepository.getCard(cardId)?.reviewStates?.firstOrNull { it.id == beforeState.id }
        }.getOrNull()

        if (persisted != null && persisted.snapshot != beforeState.snapshot) {
            return persisted
        }

        val intervalAfter = log.intervalAfterSeconds
        val inferredLearningState = when {
            rating == Rating.AGAIN -> CardLearningState.LEARNING
            intervalAfter > 0.0 && intervalAfter <= REQUEUE_HORIZON_SECONDS -> CardLearningState.LEARNING
            intervalAfter > REQUEUE_HORIZON_SECONDS -> CardLearningState.REVIEW
            else -> beforeState.snapshot.state
        }
        return beforeState.copy(
            snapshot = beforeState.snapshot.copy(
                state = inferredLearningState,
                intervalSeconds = intervalAfter,
                dueAtMillis = nowMillis + (intervalAfter * 1000.0).toLong(),
                lastReviewedAtMillis = nowMillis,
                repetitions = if (rating == Rating.AGAIN) 0 else beforeState.snapshot.repetitions + 1,
                lapses = if (rating == Rating.AGAIN) beforeState.snapshot.lapses + 1 else beforeState.snapshot.lapses,
            ),
        )
    }

    private suspend fun fetchPreviewIntervals(item: StudyQueueItem): Map<Rating, Double> =
        runCatching {
            schedulingService.previewIntervals(
                reviewState = item.reviewState,
                deckId = item.deck.id,
                nowMillis = clockMillis(),
            )
        }.getOrElse { emptyMap() }

    private fun formatIntervals(raw: Map<Rating, Double>): Map<Rating, String> =
        Rating.entries.associateWith { rating ->
            val seconds = raw[rating] ?: 0.0
            if (seconds > 0.0) IntervalFormatter.short(seconds) else ""
        }

    private fun defaultSpeechCandidates(item: StudyQueueItem): List<String> {
        val pres = item.presentation
        val list = mutableListOf<String>()
        pres.answerSpeech?.text?.takeIf { it.isNotBlank() }?.let { list += it }
        list += pres.acceptedAnswers
        pres.promptSpeech?.text?.takeIf { it.isNotBlank() }?.let { list += it }
        return list.distinct()
    }

    private fun Rating.toHapticImpact(): HapticsService.Impact = when (this) {
        Rating.AGAIN -> HapticsService.Impact.HEAVY
        Rating.HARD -> HapticsService.Impact.MEDIUM
        Rating.GOOD -> HapticsService.Impact.LIGHT
        Rating.EASY -> HapticsService.Impact.SOFT
    }

    companion object {
        /** Learn-ahead re-queue horizon (20 minutes in seconds), matching iOS & Anki. */
        const val REQUEUE_HORIZON_SECONDS: Double = 20.0 * 60.0

        /** Response-time measurement cap (5 minutes) so distractions don't skew analytics. */
        const val MAX_RESPONSE_TIME_MS: Long = 300_000L

        internal data class PrunedResult<T>(
            val queue: List<T>,
            val index: Int,
        )

        /**
         * Pure queue-pruning helper matching iOS `StudySessionModel.prunedQueue` 1:1.
         */
        internal fun <T> prunedQueue(
            queue: List<T>,
            index: Int,
            shouldDrop: (T) -> Boolean,
        ): PrunedResult<T> {
            val kept = ArrayList<T>(queue.size)
            var newIndex = index
            queue.forEachIndexed { pos, element ->
                if (shouldDrop(element)) {
                    if (pos < index) newIndex -= 1
                } else {
                    kept.add(element)
                }
            }
            return PrunedResult(
                queue = kept,
                index = newIndex.coerceIn(0, kept.size),
            )
        }
    }
}
