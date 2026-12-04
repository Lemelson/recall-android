package com.recall.android.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.importers.AnkiExtractionResult
import com.recall.android.domain.importers.AnkiImportMapper
import com.recall.android.domain.importers.RecallDeckCodec
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.AnkiApkgImporter
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.PdfTextExtractor
import com.recall.android.domain.repository.SharingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PDF_CHARACTER_LIMIT = 24_000

/**
 * File-based importer screen handling Android SAF picking for:
 * - Anki `.apkg` / `.colpkg` via [AnkiApkgImporter]
 * - PDF -> AI via [PdfTextExtractor] -> [AICardService]
 * - `.recalldeck` via [RecallDeckCodec] (merge into current deck OR import as a new deck)
 */
@Composable
fun FileImportScreen(
    deck: Deck?,
    source: ImportSourceKind,
    cardRepository: CardRepository,
    sharingRepository: SharingRepository,
    ankiApkgImporter: AnkiApkgImporter,
    pdfTextExtractor: PdfTextExtractor,
    aiCardService: AICardService,
    hapticsService: HapticsService? = null,
    onNavigateBack: () -> Unit,
    onOpenAICreateWithText: (extractedText: String) -> Unit,
    onImported: (addedCount: Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LiquidGlassBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiquidGlassTopBar(
                title = when (source) {
                    ImportSourceKind.ANKI -> "Anki import"
                    ImportSourceKind.PDF -> "PDF import"
                    ImportSourceKind.RECALL_DECK -> "Recall deck"
                    else -> source.title
                },
                subtitle = deck?.name,
                navigationIcon = {
                    RecallGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                    )
                },
            )

            when (source) {
                ImportSourceKind.ANKI -> AnkiImportBody(
                    deck = deck,
                    cardRepository = cardRepository,
                    ankiApkgImporter = ankiApkgImporter,
                    hapticsService = hapticsService,
                    onImported = onImported,
                )

                ImportSourceKind.PDF -> PdfImportBody(
                    pdfTextExtractor = pdfTextExtractor,
                    aiCardService = aiCardService,
                    hapticsService = hapticsService,
                    onOpenAICreateWithText = onOpenAICreateWithText,
                )

                ImportSourceKind.RECALL_DECK -> RecallDeckImportBody(
                    deck = deck,
                    cardRepository = cardRepository,
                    sharingRepository = sharingRepository,
                    hapticsService = hapticsService,
                    onImported = onImported,
                )

                else -> Unit
            }
        }
    }
}

@Composable
private fun AnkiImportBody(
    deck: Deck?,
    cardRepository: CardRepository,
    ankiApkgImporter: AnkiApkgImporter,
    hapticsService: HapticsService?,
    onImported: (Int) -> Unit,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var reverse by remember(deck?.id) {
        mutableStateOf(deck?.let { AnkiImportMapper.defaultReverse(it.noteTypeId) } ?: false)
    }
    var parsing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var extraction by remember { mutableStateOf<AnkiExtractionResult?>(null) }
    var importedCount by remember { mutableStateOf<Int?>(null) }
    var skippedCount by remember { mutableIntStateOf(0) }
    var duplicateCount by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { activeJob?.cancel() }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        activeJob?.cancel()
        errorMessage = null
        importedCount = null
        skippedCount = 0
        duplicateCount = 0
        extraction = null
        fileName = queryDisplayName(context, uri)
        parsing = true
        activeJob = scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Couldn't read selected file.")
                    ankiApkgImporter.extract(bytes)
                }
                extraction = parsed
                parsing = false
                if (parsed.notes.isEmpty()) {
                    errorMessage = "No usable notes were found inside this Anki package."
                } else {
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                }
            } catch (_: CancellationException) {
                parsing = false
            } catch (err: Exception) {
                parsing = false
                errorMessage = err.message ?: "Couldn't extract this Anki archive."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    fun saveExtracted() {
        val targetDeck = deck ?: run {
            errorMessage = "Select or create a deck first before importing Anki cards."
            return
        }
        val result = extraction ?: return
        val fields = targetDeck.noteType.fields
        val requiredKeys = fields.filter { it.isRequired }.map { it.key }
        var skipped = 0
        val rows = ArrayList<CardFieldValues>(result.notes.size)
        for (note in result.notes) {
            val mapped = AnkiImportMapper.fieldValues(note, fields)
            val cardValues = mapped.mapValues { CardContent.text(it.value) }
            if (requiredKeys.any { key -> cardValues[key]?.isEmpty != false }) {
                skipped += 1
                continue
            }
            rows += cardValues
        }
        if (rows.isEmpty()) {
            errorMessage = "None of these cards have the fields required by this deck's template."
            hapticsService?.notify(HapticsService.Notify.ERROR)
            return
        }
        saving = true
        errorMessage = null
        scope.launch {
            runCatching {
                cardRepository.addCards(
                    deckId = targetDeck.id,
                    rows = rows,
                    reverse = reverse && targetDeck.noteType.supportsReverse,
                )
            }.onSuccess { added ->
                saving = false
                importedCount = added
                skippedCount = skipped
                duplicateCount = (rows.size - added).coerceAtLeast(0)
                extraction = null
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                if (added > 0) onImported(added)
            }.onFailure { err ->
                saving = false
                errorMessage = err.message ?: "Couldn't save the imported cards."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(RecallSpacing.m),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        Text(
            text = "Pick an Anki export (.apkg or .colpkg). Cards are unpacked locally on your device — HTML is cleaned into front/back text and media is skipped.",
            style = RecallTypography.body,
            color = palette.textSecondary,
        )

        RecallPrimaryButton(
            text = if (parsing) "Reading archive…" else "Choose .apkg file",
            icon = Icons.Rounded.FolderOpen,
            loading = parsing,
            enabled = !parsing && !saving,
            onClick = { picker.launch(arrayOf("*/*")) },
        )

        extraction?.takeIf { it.notes.isNotEmpty() }?.let { parsed ->
            LiquidGlassCard(
                elevated = true,
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    fileName?.let {
                        Text(text = it, style = RecallTypography.cardTitle, color = palette.textPrimary)
                    }
                    Text(
                        text = "${parsed.notes.size} cards found",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )

                    parsed.notes.take(3).forEachIndexed { idx, note ->
                        if (idx > 0) HorizontalDivider(color = palette.separator)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = note.front,
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = note.back,
                                style = RecallTypography.caption,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Honest extraction notices
                    if (parsed.deckCount > 1 && deck != null) {
                        NoticeRow(
                            icon = Icons.Rounded.Layers,
                            text = "This file contains ${parsed.deckCount} decks — all decks will be merged into \"${deck.name}\".",
                            color = palette.textSecondary,
                        )
                    }
                    if (parsed.mediaSkippedCount > 0) {
                        NoticeRow(
                            icon = Icons.Rounded.ImageNotSupported,
                            text = "${parsed.mediaSkippedCount} cards had media that was skipped.",
                            color = palette.warning,
                        )
                    }
                    parsed.warnings.forEach { warning ->
                        NoticeRow(
                            icon = Icons.Rounded.WarningAmber,
                            text = warning,
                            color = palette.warning,
                        )
                    }

                    if (deck?.noteType?.supportsReverse == true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Reverse cards",
                                style = RecallTypography.body,
                                color = palette.textPrimary,
                            )
                            Switch(
                                checked = reverse,
                                onCheckedChange = { reverse = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                            )
                        }
                    }

                    RecallPrimaryButton(
                        text = "Add ${parsed.notes.size} cards",
                        icon = Icons.Rounded.Download,
                        loading = saving,
                        enabled = !saving && deck != null,
                        onClick = { saveExtracted() },
                    )
                }
            }
        }

        importedCount?.let { count ->
            LiquidGlassCard(
                tint = palette.learning.copy(alpha = if (palette.isDark) 0.16f else 0.08f),
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                    NoticeRow(
                        icon = Icons.Rounded.CheckCircle,
                        text = "Added $count card${if (count == 1) "" else "s"} to \"${deck?.name.orEmpty()}\".",
                        color = palette.learning,
                    )
                    if (skippedCount > 0) {
                        NoticeRow(
                            icon = Icons.Rounded.WarningAmber,
                            text = "$skippedCount cards skipped — missing fields required by this deck's template.",
                            color = palette.warning,
                        )
                    }
                    if (duplicateCount > 0) {
                        NoticeRow(
                            icon = Icons.Rounded.WarningAmber,
                            text = "$duplicateCount exact duplicates skipped.",
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            NoticeRow(
                icon = Icons.Rounded.ErrorOutline,
                text = errorMessage.orEmpty(),
                color = palette.error,
            )
        }

        Spacer(modifier = Modifier.height(RecallSpacing.xl))
    }
}

@Composable
private fun PdfImportBody(
    pdfTextExtractor: PdfTextExtractor,
    aiCardService: AICardService,
    hapticsService: HapticsService?,
    onOpenAICreateWithText: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var extracting by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var extractedText by remember { mutableStateOf<String?>(null) }
    var wasTruncated by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var quotaStatus by remember { mutableStateOf<AIQuotaStatus?>(null) }

    LaunchedEffect(Unit) {
        quotaStatus = runCatching { aiCardService.getQuotaStatus() }.getOrNull()
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorMessage = null
        extractedText = null
        wasTruncated = false
        fileName = queryDisplayName(context, uri)
        extracting = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Couldn't read PDF file.")
                    pdfTextExtractor.extractText(bytes, maxPages = 50)
                }
            }.onSuccess { raw ->
                extracting = false
                val cleaned = raw.trim()
                if (cleaned.isEmpty()) {
                    errorMessage = "This PDF has no extractable text (it may be a scanned image). Try a text-based PDF."
                    hapticsService?.notify(HapticsService.Notify.WARNING)
                } else {
                    wasTruncated = cleaned.length > PDF_CHARACTER_LIMIT
                    extractedText = cleaned.take(PDF_CHARACTER_LIMIT)
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                }
            }.onFailure { err ->
                extracting = false
                errorMessage = err.message ?: "Couldn't extract text from this PDF."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(RecallSpacing.m),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        Text(
            text = "Pick a PDF — a textbook chapter, lecture slides, or study notes. Text is extracted locally on your device, then AI turns it into flashcards.",
            style = RecallTypography.body,
            color = palette.textSecondary,
        )

        RecallPrimaryButton(
            text = if (extracting) "Extracting text…" else "Choose PDF",
            icon = Icons.Rounded.FolderOpen,
            loading = extracting,
            enabled = !extracting,
            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
        )

        extractedText?.let { text ->
            LiquidGlassCard(
                elevated = true,
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    fileName?.let {
                        Text(text = it, style = RecallTypography.cardTitle, color = palette.textPrimary)
                    }
                    Text(
                        text = "${text.length} characters${if (wasTruncated) " (long document, trimmed to $PDF_CHARACTER_LIMIT)" else ""}",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = text.take(280) + if (text.length > 280) "…" else "",
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (quotaStatus?.isConfigured != false) {
                        RecallPrimaryButton(
                            text = "Create cards with AI",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = { onOpenAICreateWithText(text) },
                        )
                    } else {
                        NoticeRow(
                            icon = Icons.Rounded.WarningAmber,
                            text = "AI isn't set up yet. Add your OpenRouter API key in Settings -> AI, or copy text and use Paste import.",
                            color = palette.warning,
                        )
                    }
                }
            }
        }

        if (errorMessage != null) {
            NoticeRow(
                icon = Icons.Rounded.ErrorOutline,
                text = errorMessage.orEmpty(),
                color = palette.error,
            )
        }

        Spacer(modifier = Modifier.height(RecallSpacing.xl))
    }
}

@Composable
private fun RecallDeckImportBody(
    deck: Deck?,
    cardRepository: CardRepository,
    sharingRepository: SharingRepository,
    hapticsService: HapticsService?,
    onImported: (Int) -> Unit,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loadedPayload by remember { mutableStateOf<SharedDeckPayload?>(null) }
    var busy by remember { mutableStateOf(false) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorMessage = null
        successMessage = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Couldn't read selected file.")
                    RecallDeckCodec.decodeFromBytes(bytes)
                }
            }.onSuccess { payload ->
                loadedPayload = payload
                hapticsService?.selection()
            }.onFailure { err ->
                loadedPayload = null
                errorMessage = err.message ?: "Couldn't decode this .recalldeck file."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(RecallSpacing.m),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        Text(
            text = "Pick a .recalldeck file exported from Recall on iOS or Android. Add its cards to this deck or install it as a new deck.",
            style = RecallTypography.body,
            color = palette.textSecondary,
        )

        RecallPrimaryButton(
            text = "Choose .recalldeck file",
            icon = Icons.Rounded.FolderOpen,
            enabled = !busy,
            onClick = { picker.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
        )

        loadedPayload?.let { payload ->
            LiquidGlassCard(
                elevated = true,
                contentPadding = PaddingValues(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                    Text(
                        text = payload.name,
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${payload.cards.size} cards ready to import",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )

                    if (deck != null) {
                        RecallPrimaryButton(
                            text = "Add ${payload.cards.size} cards to \"${deck.name}\"",
                            icon = Icons.Rounded.Download,
                            loading = busy,
                            enabled = !busy,
                            onClick = {
                                busy = true
                                errorMessage = null
                                scope.launch {
                                    runCatching {
                                        val rows = payload.cards.map { c ->
                                            c.fields.mapValues { CardContent.text(it.value) }
                                        }
                                        val tags = payload.cards.map { it.tags }
                                        val anyReverse = payload.cards.any { it.reverse == true }
                                        cardRepository.addCards(
                                            deckId = deck.id,
                                            rows = rows,
                                            reverse = anyReverse && deck.noteType.supportsReverse,
                                            tagsByRow = tags,
                                        )
                                    }.onSuccess { added ->
                                        busy = false
                                        loadedPayload = null
                                        successMessage = "Added $added cards to \"${deck.name}\"."
                                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                        onImported(added)
                                    }.onFailure { err ->
                                        busy = false
                                        errorMessage = err.message ?: "Couldn't merge cards."
                                        hapticsService?.notify(HapticsService.Notify.ERROR)
                                    }
                                }
                            },
                        )
                    }

                    RecallSecondaryButton(
                        text = "Import as new deck",
                        icon = Icons.Rounded.LibraryAdd,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            busy = true
                            errorMessage = null
                            scope.launch {
                                runCatching {
                                    sharingRepository.importDeck(payload)
                                }.onSuccess { importedDeck ->
                                    busy = false
                                    loadedPayload = null
                                    successMessage = "Imported new deck \"${importedDeck.name}\" (${payload.cards.size} cards)."
                                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                    onImported(payload.cards.size)
                                }.onFailure { err ->
                                    busy = false
                                    errorMessage = err.message ?: "Couldn't import deck."
                                    hapticsService?.notify(HapticsService.Notify.ERROR)
                                }
                            }
                        },
                    )
                }
            }
        }

        if (successMessage != null) {
            NoticeRow(
                icon = Icons.Rounded.CheckCircle,
                text = successMessage.orEmpty(),
                color = palette.learning,
            )
        }

        if (errorMessage != null) {
            NoticeRow(
                icon = Icons.Rounded.ErrorOutline,
                text = errorMessage.orEmpty(),
                color = palette.error,
            )
        }

        Spacer(modifier = Modifier.height(RecallSpacing.xl))
    }
}

@Composable
private fun NoticeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = RecallTypography.caption,
            color = color,
        )
    }
}
