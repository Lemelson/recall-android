package com.recall.android.feature.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.importers.ImportException
import com.recall.android.domain.importers.ImportOptions
import com.recall.android.domain.importers.ImportResult
import com.recall.android.domain.importers.ImporterIdentifier
import com.recall.android.domain.importers.ImporterRegistry
import com.recall.android.domain.importers.PasteImporter
import com.recall.android.domain.importers.SeparatorSniffer
import com.recall.android.domain.model.CardContent
import com.recall.android.domain.model.CardFieldValues
import com.recall.android.domain.model.Deck
import com.recall.android.domain.repository.CardRepository
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

/**
 * Available import sources shown in [ImportHubScreen] (1:1 parity with iOS `ImportSource`).
 */
enum class ImportSourceKind(
    val title: String,
    val subtitle: String,
    val tintHex: Long,
) {
    PDF(
        title = "PDF",
        subtitle = "Textbook, lecture slides in PDF -> AI flashcards",
        tintHex = 0xFFE64036,
    ),
    CSV(
        title = "CSV (Docs, Excel, etc.)",
        subtitle = "Any .csv or .tsv spreadsheet with auto separator sniffing",
        tintHex = 0xFF33A866,
    ),
    PASTE(
        title = "Paste notes",
        subtitle = "Copy and paste structured text or word lists",
        tintHex = 0xFF667085,
    ),
    ANKI(
        title = "Anki",
        subtitle = "Import .apkg and .colpkg archives on device",
        tintHex = 0xFF3385F5,
    ),
    QUIZLET(
        title = "Quizlet",
        subtitle = "Paste exported terms & definitions from Quizlet",
        tintHex = 0xFF4A54F0,
    ),
    RECALL_DECK(
        title = "Recall deck",
        subtitle = ".recalldeck file shared from another device",
        tintHex = 0xFF619EFF,
    );

    val importerId: ImporterIdentifier
        get() = if (this == CSV) ImporterIdentifier.CSV else ImporterIdentifier.PASTE
}

private enum class ColumnSeparator(val title: String, val char: Char) {
    TAB("Tab", '\t'),
    COMMA("Comma", ','),
    SEMICOLON("Semicolon", ';'),
}

/**
 * Modal bottom sheet wrapper around [PasteImportContent] for standalone Paste / CSV / Quizlet imports.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteImportSheet(
    deck: Deck,
    cardRepository: CardRepository,
    initialSource: ImportSourceKind = ImportSourceKind.PASTE,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
    onImported: (addedCount: Int) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = initialSource.title,
                onDismiss = onDismiss,
            )
            PasteImportContent(
                deck = deck,
                source = initialSource,
                cardRepository = cardRepository,
                hapticsService = hapticsService,
                onFinished = { added ->
                    onImported(added)
                    onDismiss()
                },
            )
        }
    }
}

/**
 * Full Paste / CSV / Quizlet importer UI with:
 * - SAF `.csv`/`.tsv`/`.txt` picker (when [source] is CSV)
 * - Automatic [SeparatorSniffer.sniff] detection + manual segmented override
 * - Header row auto-detection heuristic + toggle
 * - Live parsed card preview
 * - Honest warning banner displaying [ImportResult.warningSummary] and expandable row warnings
 */
@Composable
fun PasteImportContent(
    deck: Deck,
    source: ImportSourceKind,
    cardRepository: CardRepository,
    hapticsService: HapticsService? = null,
    onFinished: (addedCount: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawText by remember(source) { mutableStateOf("") }
    var separator by remember(source) {
        mutableStateOf(if (source == ImportSourceKind.CSV) ColumnSeparator.COMMA else ColumnSeparator.TAB)
    }
    var manuallySetSeparator by remember(source) { mutableStateOf(false) }
    var fileLoaded by remember(source) { mutableStateOf(false) }
    var loadedFileName by remember(source) { mutableStateOf<String?>(null) }
    var skipHeaderRow by remember(source) { mutableStateOf(false) }
    var reverse by remember(deck.id) {
        mutableStateOf((deck.schedulerConfig["defaultReverseCards"] ?: 0.0) >= 0.5)
    }

    var preview by remember { mutableStateOf<ImportResult?>(null) }
    var warningsExpanded by remember { mutableStateOf(false) }
    var fileError by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var completionSummary by remember { mutableStateOf<String?>(null) }
    var lastAddedCount by remember { mutableStateOf(0) }

    val importer = remember(source) {
        ImporterRegistry.shared.importer(source.importerId) ?: PasteImporter()
    }
    val blueprint = deck.noteType
    val fieldKeys = remember(blueprint) {
        blueprint.fields.map { it.key }.ifEmpty { listOf("front", "back") }
    }

    // Re-parse reactively whenever text, separator, or header toggle changes
    LaunchedEffect(rawText, separator, skipHeaderRow, deck.id) {
        importError = null
        if (rawText.trim().isEmpty()) {
            preview = null
            return@LaunchedEffect
        }
        val options = ImportOptions(
            fieldSeparator = separator.char,
            fieldKeys = fieldKeys,
            skipsHeaderRow = skipHeaderRow,
            requiredFieldKeys = blueprint.fields.filter { it.isRequired }.map { it.key },
            fieldDisplayNames = blueprint.fields.associate { it.key to it.displayName },
        )
        runCatching {
            importer.parse(rawText, options)
        }.onSuccess { result ->
            preview = result
        }.onFailure { err ->
            preview = null
            importError = when (err) {
                is ImportException.NoUsableRows ->
                    "No cards found in this text — check the column separator."
                is ImportException.Empty ->
                    "There's nothing to import — the text is empty."
                else -> err.message ?: "Couldn't parse this text."
            }
        }
    }

    val csvFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        fileError = null
        scope.launch {
            runCatching {
                val fileName = queryDisplayName(context, uri)
                val content = withContext(Dispatchers.IO) { readUtfOrFallbackText(context, uri) }
                fileName to content
            }.onSuccess { (fileName, content) ->
                if (content.trim().isEmpty()) {
                    fileError = "The file is empty — there's nothing to import."
                    return@onSuccess
                }
                loadedFileName = fileName
                rawText = content
                val ext = fileName?.substringAfterLast('.', "")
                SeparatorSniffer.sniff(ext, content)?.let { sniffed ->
                    ColumnSeparator.entries.firstOrNull { it.char == sniffed }?.let { matched ->
                        separator = matched
                        manuallySetSeparator = false
                    }
                }
                skipHeaderRow = looksLikeHeaderRow(content, separator.char, deck)
                fileLoaded = true
                hapticsService?.selection()
            }.onFailure { err ->
                fileError = "Couldn't read the file: ${err.message.orEmpty()}"
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    val instructionText = remember(source, blueprint) {
        when (source) {
            ImportSourceKind.QUIZLET ->
                "In Quizlet open a set -> ··· -> Export. Keep \"Tab\" between term and definition and \"New line\" between cards, copy, then paste below."
            ImportSourceKind.CSV ->
                "Columns follow this deck template's field order: ${blueprint.fields.joinToString(", ") { it.displayName }}."
            else ->
                "Paste one card per line separated by tab, comma, or semicolon. Separator is auto-detected."
        }
    }

    val placeholderText = remember(source) {
        when (source) {
            ImportSourceKind.CSV -> "Front,Back\nКако да стигнем до…?,How do I get to…?"
            ImportSourceKind.QUIZLET -> "term\tdefinition, one card per line"
            else -> "Front\tBack, one card per line"
        }
    }

    fun runImport() {
        val parsed = preview ?: return
        if (parsed.cards.isEmpty() || importing) return
        importing = true
        importError = null
        scope.launch {
            val rows: List<CardFieldValues> = parsed.cards.map { draft ->
                draft.fieldValues.mapValues { CardContent.text(it.value) }
            }
            val tagsByRow = parsed.cards.map { it.tags }
            runCatching {
                cardRepository.addCards(
                    deckId = deck.id,
                    rows = rows,
                    reverse = reverse && blueprint.supportsReverse,
                    tagsByRow = tagsByRow,
                )
            }.onSuccess { added ->
                importing = false
                val duplicates = (rows.size - added).coerceAtLeast(0)
                if (added == 0) {
                    importError = "All ${rows.size} cards already exist in this deck."
                    hapticsService?.notify(HapticsService.Notify.WARNING)
                } else {
                    lastAddedCount = added
                    hapticsService?.notify(HapticsService.Notify.SUCCESS)
                    val skippedNote = parsed.warningSummary?.let { " ($it)" }.orEmpty()
                    completionSummary = if (duplicates == 0) {
                        "Added $added card${if (added == 1) "" else "s"} to \"${deck.name}\"$skippedNote."
                    } else {
                        "Added $added card${if (added == 1) "" else "s"} to \"${deck.name}\". Skipped $duplicates exact duplicate${if (duplicates == 1) "" else "s"}$skippedNote."
                    }
                }
            }.onFailure { err ->
                importing = false
                hapticsService?.notify(HapticsService.Notify.ERROR)
                importError = err.message ?: "Couldn't import the cards. Please try again."
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(RecallSpacing.m),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        // Instruction banner
        LiquidGlassCard(
            tint = palette.surfaceElevated.copy(alpha = 0.65f),
            cornerRadius = RecallRadii.small,
            contentPadding = PaddingValues(RecallSpacing.s),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = instructionText,
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                )
            }
        }

        if (source == ImportSourceKind.CSV) {
            RecallSecondaryButton(
                text = if (loadedFileName != null) "Loaded: $loadedFileName" else "Choose .csv / .tsv file",
                icon = Icons.Rounded.UploadFile,
                tint = palette.accent,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    csvFilePicker.launch(
                        arrayOf(
                            "text/csv",
                            "text/comma-separated-values",
                            "text/tab-separated-values",
                            "text/plain",
                            "*/*",
                        ),
                    )
                },
            )
        }

        // Multiline paste / edit box
        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs)) {
            Text(
                text = if (source == ImportSourceKind.CSV) "…or paste CSV / TSV content" else "Paste your notes",
                style = RecallTypography.caption,
                color = palette.textSecondary,
            )
            OutlinedTextField(
                value = rawText,
                onValueChange = { updated ->
                    val wasEmpty = rawText.isBlank()
                    rawText = updated
                    if (wasEmpty && updated.isNotBlank() && !manuallySetSeparator) {
                        SeparatorSniffer.sniff(null, updated)?.let { sniffed ->
                            ColumnSeparator.entries.firstOrNull { it.char == sniffed }?.let { matched ->
                                separator = matched
                            }
                        }
                        if (looksLikeHeaderRow(updated, separator.char, deck)) {
                            skipHeaderRow = true
                            fileLoaded = true
                        }
                    }
                },
                placeholder = { Text(placeholderText, color = palette.textTertiary) },
                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                minLines = 6,
                maxLines = 12,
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

        // Column separator segmented control
        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
            Text(
                text = "Column separator",
                style = RecallTypography.caption,
                color = palette.textSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceElevated.copy(alpha = 0.7f), CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ColumnSeparator.entries.forEach { option ->
                    val selected = option == separator
                    LiquidGlassPill(
                        modifier = Modifier.weight(1f),
                        tint = if (selected) {
                            palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                        } else {
                            Color.Transparent
                        },
                        contentPadding = PaddingValues(vertical = 8.dp),
                        onClick = {
                            separator = option
                            manuallySetSeparator = true
                            hapticsService?.selection()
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
        }

        // Header row toggle (shown once file is loaded or header detected)
        if (fileLoaded || source == ImportSourceKind.CSV) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "First row is a header",
                    style = RecallTypography.body,
                    color = palette.textPrimary,
                )
                Switch(
                    checked = skipHeaderRow,
                    onCheckedChange = { skipHeaderRow = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                )
            }
        }

        if (blueprint.supportsReverse) {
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

        // Honest skipped / malformed row warning banner (`ImportResult.warningSummary`)
        val activePreview = preview
        if (activePreview != null) {
            val warningSummary = activePreview.warningSummary
            if (warningSummary != null) {
                LiquidGlassCard(
                    tint = palette.warning.copy(alpha = if (palette.isDark) 0.20f else 0.12f),
                    cornerRadius = RecallRadii.small,
                    contentPadding = PaddingValues(RecallSpacing.s),
                    onClick = { warningsExpanded = !warningsExpanded },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                text = warningSummary,
                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.warning,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (warningsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        AnimatedVisibility(visible = warningsExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                activePreview.warnings.take(10).forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = RecallTypography.caption2,
                                        color = palette.textSecondary,
                                    )
                                }
                                if (activePreview.warnings.size > 10) {
                                    Text(
                                        text = "+${activePreview.warnings.size - 10} more skipped rows",
                                        style = RecallTypography.caption2,
                                        color = palette.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live preview of detected cards
            if (activePreview.cards.isNotEmpty()) {
                LiquidGlassCard(
                    tint = palette.learning.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                    contentPadding = PaddingValues(RecallSpacing.m),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = palette.learning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "${activePreview.cards.size} card${if (activePreview.cards.size == 1) "" else "s"} detected",
                                style = RecallTypography.subheadline,
                                color = palette.learning,
                            )
                        }

                        activePreview.cards.take(3).forEachIndexed { idx, draft ->
                            if (idx > 0) HorizontalDivider(color = palette.separator)
                            val firstVal = blueprint.front.fieldKeys
                                .mapNotNull { draft.fieldValues[it]?.takeIf(String::isNotBlank) }
                                .joinToString(" · ")
                            val secondVal = blueprint.back.fieldKeys
                                .mapNotNull { draft.fieldValues[it]?.takeIf(String::isNotBlank) }
                                .joinToString(" · ")
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = firstVal.ifEmpty { "(empty front)" },
                                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (secondVal.isNotEmpty()) {
                                    Text(
                                        text = secondVal,
                                        style = RecallTypography.caption,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (fileError != null) {
            Row(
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
                    text = fileError.orEmpty(),
                    style = RecallTypography.caption,
                    color = palette.warning,
                )
            }
        }

        if (importError != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = palette.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = importError.orEmpty(),
                    style = RecallTypography.caption,
                    color = palette.error,
                )
            }
        }

        RecallPrimaryButton(
            text = if (activePreview != null && activePreview.cards.isNotEmpty()) {
                "Import ${activePreview.cards.size} card${if (activePreview.cards.size == 1) "" else "s"}"
            } else {
                "Import cards"
            },
            icon = Icons.Rounded.Description,
            enabled = activePreview != null && activePreview.cards.isNotEmpty() && !importing,
            loading = importing,
            onClick = { runImport() },
        )

        Spacer(modifier = Modifier.height(RecallSpacing.l))
    }

    if (completionSummary != null) {
        AlertDialog(
            onDismissRequest = {
                completionSummary = null
                onFinished(lastAddedCount)
            },
            title = { Text("Import complete") },
            text = { Text(completionSummary.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        completionSummary = null
                        onFinished(lastAddedCount)
                    },
                ) {
                    Text("Done")
                }
            },
        )
    }
}

private fun looksLikeHeaderRow(content: String, separator: Char, deck: Deck): Boolean {
    val firstLine = content.lineSequence().firstOrNull { it.trim().isNotEmpty() } ?: return false
    val known = mutableSetOf("front", "back", "term", "definition", "question", "answer")
    for (field in deck.noteType.fields) {
        known += field.key.lowercase()
        known += field.displayName.lowercase()
    }
    val cells = firstLine.split(separator)
        .map { it.trim(' ', '\t', '"', '\uFEFF').lowercase() }
        .filter { it.isNotEmpty() }
    return cells.isNotEmpty() && cells.all { it in known }
}

internal fun queryDisplayName(context: Context, uri: Uri): String? {
    val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return it.getString(idx)
        }
    }
    return uri.lastPathSegment
}

private fun readUtfOrFallbackText(context: Context, uri: Uri): String {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: error("Unable to open selected file")
    // Handle UTF-16 BOM if exported by Excel/Numbers
    if (bytes.size >= 2) {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        if ((b0 == 0xFF && b1 == 0xFE) || (b0 == 0xFE && b1 == 0xFF)) {
            return String(bytes, Charsets.UTF_16)
        }
    }
    val utf8 = bytes.toString(Charsets.UTF_8)
    // Strip UTF-8 BOM if present
    val cleaned = utf8.removePrefix("\uFEFF")
    return if (!cleaned.contains('\uFFFD')) {
        cleaned
    } else {
        runCatching { String(bytes, Charset.forName("windows-1252")) }
            .getOrElse { String(bytes, Charsets.ISO_8859_1) }
    }
}
