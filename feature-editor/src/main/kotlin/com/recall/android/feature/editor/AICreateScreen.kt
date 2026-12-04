package com.recall.android.feature.editor

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.recall.android.designsystem.components.EmptyStateGlassCard
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.ai.AICardGenerationMode
import com.recall.android.domain.ai.AICardGenerationRequest
import com.recall.android.domain.ai.AIGeneratedCard
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.ai.CardText
import com.recall.android.domain.ai.DuplicateDetector
import com.recall.android.domain.ai.DuplicateMatch
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.NoteTypeBlueprint
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class AIGenMode(val title: String) {
    DESCRIBE("Describe"),
    PASTE("Paste text"),
}

private const val MAX_RECORDING_SECONDS = 300

/**
 * AI Flashcard generator screen (1:1 parity with iOS `AICreateView`):
 * - Topic prompt ("Describe") or multi-block notes / PDF text ("Paste text")
 * - Card count slider (`5..100`)
 * - Note type selector (defaults to deck's blueprint, supports Basic, Language Triple, Serbian Travel, Cloze)
 * - Live remaining weekly quota badge
 * - Voice dictation via Android `RecognizerIntent` (instant) AND Whisper audio capture via [AICardService.transcribeAudio]
 * - Cancelable generation overlay with live elapsed timer
 * - Automatic near-duplicate check via [DuplicateDetector] -> [DuplicateReviewSheet]
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AICreateScreen(
    deckId: String,
    deckRepository: DeckRepository,
    cardRepository: CardRepository,
    aiCardService: AICardService,
    initialText: String? = null,
    hapticsService: HapticsService? = null,
    onNavigateBack: () -> Unit,
    onCardsAdded: (count: Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val deck by deckRepository.observeDeck(deckId).collectAsState(initial = null)
    val existingCards by cardRepository.observeCards(deckId).collectAsState(initial = emptyList())

    var quotaStatus by remember { mutableStateOf<AIQuotaStatus?>(null) }
    var mode by remember(initialText) {
        mutableStateOf(if (!initialText.isNullOrBlank()) AIGenMode.PASTE else AIGenMode.DESCRIBE)
    }
    var instruction by remember { mutableStateOf("") }
    var pasteText by remember { mutableStateOf("") }
    var blocks by remember(initialText) {
        mutableStateOf(
            if (!initialText.isNullOrBlank()) listOf(initialText) else emptyList(),
        )
    }
    var desiredCount by remember { mutableIntStateOf(20) }
    var selectedNoteTypeId by remember(deckId) { mutableStateOf<NoteTypeIdentifier?>(null) }
    var reverseCards by remember(deckId) { mutableStateOf(false) }
    var reverseInitialized by remember(deckId) { mutableStateOf(false) }

    var isGenerating by remember { mutableStateOf(false) }
    var generationElapsedSeconds by remember { mutableLongStateOf(0L) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Duplicate review state
    var generatedCards by remember { mutableStateOf<List<AIGeneratedCard>>(emptyList()) }
    var duplicateMatches by remember { mutableStateOf<List<DuplicateMatch>>(emptyList()) }
    var showDuplicateReview by remember { mutableStateOf(false) }

    // Whisper audio recording + system speech dictation state
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedSeconds by remember { mutableIntStateOf(0) }
    var isTranscribing by remember { mutableStateOf(false) }
    var dictationTargetMode by remember { mutableStateOf<AIGenMode?>(null) }
    var recorderHolder by remember { mutableStateOf<AudioCaptureSession?>(null) }

    LaunchedEffect(Unit) {
        quotaStatus = runCatching { aiCardService.getQuotaStatus() }.getOrNull()
    }

    LaunchedEffect(deck) {
        val loadedDeck = deck ?: return@LaunchedEffect
        if (selectedNoteTypeId == null) {
            selectedNoteTypeId = loadedDeck.noteTypeId
        }
        if (!reverseInitialized) {
            val savedDefault = loadedDeck.schedulerConfig["defaultReverseCards"]
            reverseCards = when {
                savedDefault != null -> savedDefault >= 0.5
                loadedDeck.noteType.supportsReverse && loadedDeck.noteTypeId != NoteTypeIdentifier.BASIC -> true
                else -> false
            }
            reverseInitialized = true
        }
    }

    // Live elapsed timer during AI generation
    LaunchedEffect(isGenerating) {
        if (isGenerating) {
            generationElapsedSeconds = 0L
            while (true) {
                delay(1_000L)
                generationElapsedSeconds += 1L
            }
        }
    }

    fun appendDictatedText(transcript: String, target: AIGenMode) {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return
        if (target == AIGenMode.DESCRIBE) {
            instruction = if (instruction.isBlank()) trimmed else "$instruction $trimmed"
        } else {
            pasteText = if (pasteText.isBlank()) trimmed else "$pasteText $trimmed"
        }
    }

    fun stopWhisperRecordingAndTranscribe() {
        val session = recorderHolder
        recorderHolder = null
        isRecording = false
        val target = dictationTargetMode ?: mode
        dictationTargetMode = null
        if (session == null) return

        val file = session.stopAndGetFile()
        if (file == null || !file.exists() || file.length() == 0L) {
            errorMessage = "Recording was empty — try speaking again."
            return
        }
        hapticsService?.impact(HapticsService.Impact.LIGHT)
        isTranscribing = true
        errorMessage = null
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val data = file.readBytes()
                    file.delete()
                    data
                }
                aiCardService.transcribeAudio(bytes, mimeType = "audio/mp4")
            }.onSuccess { result ->
                isTranscribing = false
                appendDictatedText(result.transcript, target)
                quotaStatus = runCatching { aiCardService.getQuotaStatus() }.getOrNull()
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
            }.onFailure { err ->
                isTranscribing = false
                errorMessage = err.message ?: "Voice transcription failed."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    // Live recording timer with auto-stop at cap
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingElapsedSeconds = 0
            while (isRecording) {
                delay(1_000L)
                recordingElapsedSeconds += 1
                if (recordingElapsedSeconds >= MAX_RECORDING_SECONDS) {
                    stopWhisperRecordingAndTranscribe()
                    break
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            generationJob?.cancel()
            recorderHolder?.cancelAndDelete()
            recorderHolder = null
        }
    }

    fun startWhisperRecording() {
        val quota = quotaStatus
        if (quota != null && !quota.hasPersonalKey && quota.isTranscriptionQuotaExceeded) {
            errorMessage = "Weekly dictation allowance reached. Add a personal OpenRouter key in Settings or use device speech."
            hapticsService?.notify(HapticsService.Notify.WARNING)
            return
        }
        val target = mode
        runCatching {
            AudioCaptureSession.start(context)
        }.onSuccess { session ->
            recorderHolder = session
            dictationTargetMode = target
            isRecording = true
            errorMessage = null
            hapticsService?.impact(HapticsService.Impact.MEDIUM)
        }.onFailure { err ->
            errorMessage = "Couldn't start audio recording: ${err.message.orEmpty()}"
            hapticsService?.notify(HapticsService.Notify.ERROR)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startWhisperRecording()
        } else {
            errorMessage = "Microphone permission is needed to record voice dictation."
        }
    }

    // Native Android RecognizerIntent launcher (instant zero-quota speech-to-text)
    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                appendDictatedText(spoken, mode)
                hapticsService?.selection()
            }
        }
    }

    fun launchSystemVoiceDictation() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe the flashcards you want to create")
        }
        runCatching {
            speechRecognizerLauncher.launch(intent)
        }.onFailure {
            errorMessage = "System voice recognition isn't available on this device. Use Whisper Dictate instead."
        }
    }

    val activeBlueprint: NoteTypeBlueprint = remember(selectedNoteTypeId, deck) {
        val id = selectedNoteTypeId ?: deck?.noteTypeId ?: NoteTypeIdentifier.BASIC
        NoteTypeRegistry.shared.blueprintOrBasic(id)
    }

    val canGenerate = remember(isGenerating, mode, instruction, blocks, pasteText) {
        if (isGenerating) return@remember false
        when (mode) {
            AIGenMode.DESCRIBE -> instruction.trim().isNotEmpty()
            AIGenMode.PASTE -> blocks.isNotEmpty() || pasteText.trim().isNotEmpty()
        }
    }

    fun saveCardsToDeck(cardsToSave: List<AIGeneratedCard>) {
        if (cardsToSave.isEmpty()) {
            onNavigateBack()
            return
        }
        val rows: List<CardFieldValues> = cardsToSave.map { card ->
            card.fields.mapValues { CardContent.text(it.value) }
        }
        scope.launch {
            runCatching {
                cardRepository.addCards(
                    deckId = deckId,
                    rows = rows,
                    reverse = reverseCards && activeBlueprint.supportsReverse,
                )
            }.onSuccess { added ->
                if (added == 0) {
                    errorMessage = "All generated cards already exist in this deck."
                    hapticsService?.notify(HapticsService.Notify.WARNING)
                } else {
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                    onCardsAdded(added)
                    onNavigateBack()
                }
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                errorMessage = err.message ?: "Couldn't save the generated cards."
            }
        }
    }

    fun handleGeneratedCards(cards: List<AIGeneratedCard>) {
        generatedCards = cards
        val promptKeys = activeBlueprint.front.fieldKeys
        val answerKeys = activeBlueprint.back.fieldKeys
        val candidates = cards.map { gen ->
            CardText(
                id = gen.id,
                prompts = promptKeys.mapNotNull { gen.fields[it] },
                answers = answerKeys.mapNotNull { gen.fields[it] },
            )
        }
        val existingTexts = existingCards.map { item ->
            CardText(
                id = item.card.id,
                prompts = promptKeys.mapNotNull { item.card.fieldValues[it]?.text },
                answers = answerKeys.mapNotNull { item.card.fieldValues[it]?.text },
            )
        }
        val matches = DuplicateDetector.findDuplicates(
            candidates = candidates,
            existing = existingTexts,
        )
        if (matches.isEmpty()) {
            saveCardsToDeck(cards)
        } else {
            duplicateMatches = matches
            showDuplicateReview = true
        }
    }

    fun startGeneration() {
        if (!canGenerate) return
        val quota = quotaStatus
        if (quota != null && !quota.hasPersonalKey && quota.isGenerationQuotaExceeded) {
            errorMessage = "Weekly AI generation limit reached (${quota.weeklyGenerationLimit ?: 0} per week). Add a personal OpenRouter key in Settings to continue."
            hapticsService?.notify(HapticsService.Notify.WARNING)
            return
        }

        errorMessage = null
        isGenerating = true

        val promptKeys = activeBlueprint.front.fieldKeys
        val existingPrompts = existingCards.mapNotNull { item ->
            promptKeys.mapNotNull { key ->
                item.card.fieldValues[key]?.text?.trim()?.takeIf(String::isNotEmpty)
            }.joinToString(" / ").takeIf(String::isNotEmpty)
        }

        val genMode = when (mode) {
            AIGenMode.DESCRIBE -> AICardGenerationMode.Prompt(instruction.trim())
            AIGenMode.PASTE -> {
                val combined = (blocks + pasteText)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n\n")
                AICardGenerationMode.SourceText(combined)
            }
        }

        val request = AICardGenerationRequest(
            mode = genMode,
            desiredCount = desiredCount,
            fields = activeBlueprint.fields,
            existingPrompts = existingPrompts,
        )

        generationJob = scope.launch {
            try {
                val result = aiCardService.generateCards(request)
                isGenerating = false
                quotaStatus = runCatching { aiCardService.getQuotaStatus() }.getOrNull()
                handleGeneratedCards(result.cards)
            } catch (_: CancellationException) {
                isGenerating = false
            } catch (err: Exception) {
                isGenerating = false
                errorMessage = err.message ?: "AI generation failed. Please try again."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        isGenerating = false
        hapticsService?.selection()
    }

    LiquidGlassBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = "Create with AI",
                subtitle = deck?.name,
                navigationIcon = {
                    RecallGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                    )
                },
                actions = {
                    quotaStatus?.let { quota ->
                        QuotaBadgePill(quota = quota)
                    }
                },
            )

            if (quotaStatus != null && quotaStatus?.isConfigured == false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(RecallSpacing.l),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateGlassCard(
                        title = "AI isn't set up",
                        message = "AI card generation and Whisper dictation need an OpenRouter API key. Add yours in Settings -> AI — it takes a minute.",
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(RecallSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    // Mode segmented toggle: Describe / Paste text
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceElevated.copy(alpha = 0.72f), CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AIGenMode.entries.forEach { option ->
                            val selected = option == mode
                            LiquidGlassPill(
                                modifier = Modifier.weight(1f),
                                tint = if (selected) {
                                    palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                } else {
                                    Color.Transparent
                                },
                                contentPadding = PaddingValues(vertical = 8.dp),
                                onClick = if (!isRecording) {
                                    {
                                        mode = option
                                        hapticsService?.selection()
                                    }
                                } else {
                                    null
                                },
                            ) {
                                Text(
                                    text = option.title,
                                    style = RecallTypography.caption.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) palette.accent else palette.textSecondary,
                                )
                            }
                        }
                    }

                    // Input section
                    if (mode == AIGenMode.DESCRIBE) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            Text(
                                text = "Tell the AI what to make",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                            )
                            OutlinedTextField(
                                value = instruction,
                                onValueChange = { instruction = it },
                                placeholder = {
                                    Text(
                                        "e.g. I'm learning Serbian (native Russian). Make basic travel phrases with pronunciation.",
                                        color = palette.textTertiary,
                                    )
                                },
                                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                                minLines = 4,
                                maxLines = 8,
                                shape = RoundedCornerShape(RecallRadii.control),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.separator,
                                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.72f),
                                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.48f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            if (blocks.isNotEmpty()) {
                                blocks.forEachIndexed { idx, block ->
                                    LiquidGlassCard(
                                        cornerRadius = RecallRadii.small,
                                        contentPadding = PaddingValues(RecallSpacing.s),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Description,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = block,
                                                style = RecallTypography.caption,
                                                color = palette.textSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            RecallGlassIconButton(
                                                icon = Icons.Rounded.Close,
                                                contentDescription = "Remove text block",
                                                size = 28.dp,
                                                onClick = { blocks = blocks.filterIndexed { i, _ -> i != idx } },
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Paste source notes or textbook excerpt (you can add multiple blocks)",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                            )
                            OutlinedTextField(
                                value = pasteText,
                                onValueChange = { pasteText = it },
                                placeholder = {
                                    Text("Paste notes, an article, or a word list…", color = palette.textTertiary)
                                },
                                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                                minLines = 4,
                                maxLines = 10,
                                shape = RoundedCornerShape(RecallRadii.control),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.separator,
                                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.72f),
                                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.48f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (pasteText.trim().isNotEmpty()) {
                                RecallSecondaryButton(
                                    text = "Add text block",
                                    icon = Icons.Rounded.Add,
                                    tint = palette.accent,
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 8.dp),
                                    onClick = {
                                        val trimmed = pasteText.trim()
                                        if (trimmed.isNotEmpty()) {
                                            blocks = blocks + trimmed
                                            pasteText = ""
                                            hapticsService?.selection()
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Voice Dictation controls (Whisper recording + Native Android speech recognizer)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        RecallSecondaryButton(
                            text = when {
                                isRecording -> "Stop (${formatTimer(recordingElapsedSeconds)})"
                                isTranscribing -> "Transcribing…"
                                else -> "Whisper Dictate"
                            },
                            icon = if (isRecording) Icons.Rounded.StopCircle else Icons.Rounded.Mic,
                            tint = if (isRecording) palette.error else palette.accent,
                            enabled = !isTranscribing,
                            contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 9.dp),
                            onClick = {
                                if (isRecording) {
                                    stopWhisperRecordingAndTranscribe()
                                } else {
                                    val hasPermission = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPermission) {
                                        startWhisperRecording()
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                        )

                        RecallGlassIconButton(
                            icon = Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Quick Android voice dictation",
                            enabled = !isRecording && !isTranscribing,
                            onClick = { launchSystemVoiceDictation() },
                        )

                        if (isTranscribing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                        }
                    }

                    // Note Type selector (including Serbian Travel!)
                    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                        Text(
                            text = "Card template",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            NoteTypeRegistry.shared.all.forEach { blueprint ->
                                val selected = blueprint.id == activeBlueprint.id
                                LiquidGlassPill(
                                    tint = if (selected) {
                                        palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                    } else {
                                        palette.surfaceElevated.copy(alpha = 0.65f)
                                    },
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 7.dp),
                                    onClick = {
                                        selectedNoteTypeId = blueprint.id
                                        if (!blueprint.supportsReverse) reverseCards = false
                                        hapticsService?.selection()
                                    },
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = when (blueprint.id) {
                                            NoteTypeIdentifier.BASIC -> "Basic"
                                            NoteTypeIdentifier.LANGUAGE_TRIPLE -> "Language Triple"
                                            NoteTypeIdentifier.SERBIAN_TRAVEL -> "Serbian Travel"
                                            NoteTypeIdentifier.CLOZE -> "Cloze"
                                            else -> blueprint.name
                                        },
                                        style = RecallTypography.caption.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) palette.accent else palette.textPrimary,
                                    )
                                }
                            }
                        }
                        Text(
                            text = "AI fields: ${activeBlueprint.fields.joinToString(" · ") { it.displayName }}",
                            style = RecallTypography.caption2,
                            color = palette.textTertiary,
                        )
                    }

                    // Card count slider (5..100, step 5)
                    LiquidGlassCard(contentPadding = PaddingValues(RecallSpacing.m)) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Cards to generate",
                                    style = RecallTypography.body,
                                    color = palette.textPrimary,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                ) {
                                    RecallGlassIconButton(
                                        icon = Icons.Rounded.Remove,
                                        contentDescription = "Fewer cards",
                                        size = 32.dp,
                                        enabled = desiredCount > 5,
                                        onClick = { desiredCount = (desiredCount - 5).coerceAtLeast(5) },
                                    )
                                    Text(
                                        text = desiredCount.toString(),
                                        style = RecallTypography.statNumber,
                                        color = palette.accent,
                                    )
                                    RecallGlassIconButton(
                                        icon = Icons.Rounded.Add,
                                        contentDescription = "More cards",
                                        size = 32.dp,
                                        enabled = desiredCount < 100,
                                        onClick = { desiredCount = (desiredCount + 5).coerceAtMost(100) },
                                    )
                                }
                            }
                            Slider(
                                value = desiredCount.toFloat(),
                                onValueChange = { raw ->
                                    desiredCount = (((raw / 5f).roundToInt() * 5).coerceIn(5, 100))
                                },
                                valueRange = 5f..100f,
                                steps = 18,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.surfaceElevated,
                                ),
                            )
                        }
                    }

                    // Reverse toggle
                    if (activeBlueprint.supportsReverse) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Create reverse cards too",
                                    style = RecallTypography.body,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "Studies each generated card in both directions.",
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                            }
                            Switch(
                                checked = reverseCards,
                                onCheckedChange = { reverseCards = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = RecallTypography.caption,
                                color = palette.warning,
                            )
                        }
                    }

                    // Signature Gradient Generate Button
                    val aiGradient = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF8C4DF2), Color(0xFFD94099), Color(0xFFFA8C40)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .alpha(if (canGenerate) 1f else 0.45f)
                            .background(aiGradient)
                            .clickable(enabled = canGenerate) { startGeneration() }
                            .padding(vertical = RecallSpacing.m),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(RecallSpacing.xs))
                        Text(
                            text = "Generate with AI",
                            style = RecallTypography.button,
                            color = Color.White,
                        )
                    }

                    // Quota footnote
                    quotaStatus?.let { quota ->
                        val quotaNote = if (quota.hasPersonalKey) {
                            "Requests use your personal OpenRouter key; Recall only tracks usage on this device."
                        } else {
                            val limit = quota.weeklyGenerationLimit
                            val remaining = if (limit != null) {
                                (limit - quota.weeklyGenerationRequests).coerceAtLeast(0)
                            } else {
                                null
                            }
                            if (remaining != null) {
                                "$remaining of $limit AI generations left this week"
                            } else {
                                "${quota.weeklyGenerationRequests} AI generations used this week"
                            }
                        }
                        Text(
                            text = quotaNote,
                            style = RecallTypography.caption,
                            color = palette.textTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(RecallSpacing.xl))
                }
            }
        }

        // Cancelable generation overlay
        if (isGenerating) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassCard(
                    elevated = true,
                    contentPadding = PaddingValues(RecallSpacing.xl),
                    modifier = Modifier.padding(RecallSpacing.xl),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        CircularProgressIndicator(color = palette.accent)
                        Text(
                            text = if (generationElapsedSeconds < 30L) {
                                "DeepSeek is writing your cards…"
                            } else {
                                "DeepSeek is still reasoning on a privacy-preserving endpoint…"
                            },
                            style = RecallTypography.body,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "${formatTimer(generationElapsedSeconds.toInt())} elapsed · you can cancel safely",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                        )
                        TextButton(onClick = { cancelGeneration() }) {
                            Text(
                                text = "Cancel",
                                style = RecallTypography.button,
                                color = palette.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDuplicateReview && duplicateMatches.isNotEmpty()) {
        DuplicateReviewSheet(
            matches = duplicateMatches,
            hapticsService = hapticsService,
            onFinish = { droppedIds ->
                showDuplicateReview = false
                val kept = generatedCards.filterNot { it.id in droppedIds }
                saveCardsToDeck(kept)
            },
            onCancel = {
                showDuplicateReview = false
                generatedCards = emptyList()
                duplicateMatches = emptyList()
                hapticsService?.selection()
            },
        )
    }
}

@Composable
private fun QuotaBadgePill(quota: AIQuotaStatus) {
    val palette = LocalRecallColors.current
    val text = when {
        quota.hasPersonalKey -> "Personal key"
        quota.weeklyGenerationLimit != null -> {
            val remaining = (quota.weeklyGenerationLimit!! - quota.weeklyGenerationRequests).coerceAtLeast(0)
            "$remaining left/wk"
        }
        else -> "AI Ready"
    }
    val color = if (!quota.hasPersonalKey && quota.isGenerationQuotaExceeded) {
        palette.warning
    } else {
        palette.accent
    }
    LiquidGlassPill(
        tint = color.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

private fun formatTimer(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", safe / 60, safe % 60)
}

/**
 * Lightweight Android `MediaRecorder` wrapper capturing M4A/AAC audio for Whisper transcription.
 */
private class AudioCaptureSession private constructor(
    private val recorder: MediaRecorder,
    private val outputFile: File,
) {
    fun stopAndGetFile(): File? {
        return try {
            recorder.stop()
            recorder.release()
            outputFile
        } catch (_: Exception) {
            runCatching { recorder.release() }
            outputFile.delete()
            null
        }
    }

    fun cancelAndDelete() {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        outputFile.delete()
    }

    companion object {
        @Suppress("DEPRECATION")
        fun start(context: Context): AudioCaptureSession {
            val file = File(context.cacheDir, "ai_dictation_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(64_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            return AudioCaptureSession(recorder, file)
        }
    }
}
