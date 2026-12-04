package com.recall.android.feature.decks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallAvatarPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.importers.RecallDeckCodec
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.repository.DeckRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Bottom sheet for creating a new deck:
 * - Deck title & optional description
 * - Card template / note type picker (`Basic`, `Language Triple`, `Serbian Travel`, `Cloze`)
 * - Accent color picker
 * - Initial tags chips
 * - Expandable Advanced section for choosing any available learning algorithm
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewDeckSheet(
    deckRepository: DeckRepository,
    defaultSchedulerId: SchedulerIdentifier = SchedulerIdentifier.SM2,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
    onCreated: (Deck) -> Unit = {},
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var noteTypeId by remember { mutableStateOf(NoteTypeIdentifier.BASIC) }
    var schedulerType by remember { mutableStateOf(defaultSchedulerId) }
    var selectedColorHex by remember { mutableStateOf(RecallAvatarPalette.hexStrings.first()) }
    var tags by remember { mutableStateOf<List<String>>(emptyList()) }
    var tagInput by remember { mutableStateOf("") }
    var showingAdvanced by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val availablePresets = remember { LearningAlgorithmCatalog.all.filter { !it.isLocked() } }
    val noteTypes = remember { NoteTypeRegistry.shared.all }
    val selectedPreset = remember(schedulerType) { LearningAlgorithmCatalog.preset(schedulerType) }
    val canCreate = title.trim().isNotEmpty() && !isCreating

    fun commitTagInput() {
        val parsed = tagInput.split(',')
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotEmpty() }
        if (parsed.isNotEmpty()) {
            tags = (tags + parsed).distinct()
        }
        tagInput = ""
    }

    fun submitCreate() {
        if (!canCreate) return
        commitTagInput()
        isCreating = true
        errorMessage = null
        scope.launch {
            runCatching {
                deckRepository.createDeck(
                    name = title.trim(),
                    schedulerType = schedulerType,
                    noteTypeId = noteTypeId,
                    newCardsPerDayLimit = selectedPreset?.recommendedNewCardsPerDay ?: 20,
                    colorHex = selectedColorHex,
                )
            }.onSuccess { created ->
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                isCreating = false
                onCreated(created)
                onDismiss()
            }.onFailure { err ->
                isCreating = false
                errorMessage = "The deck wasn't created. ${err.message.orEmpty()}"
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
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
                title = "New deck",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                Text(
                    text = "Create your own deck. You get the best results from the cards you create yourself.",
                    style = RecallTypography.callout,
                    color = palette.textSecondary,
                )

                // Title
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMessage = null
                    },
                    label = { Text("Deck name") },
                    placeholder = { Text("e.g. 🇷🇸 Serbian Travel") },
                    singleLine = true,
                    textStyle = RecallTypography.cardTitle.copy(color = palette.textPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitCreate() }),
                    shape = RoundedCornerShape(RecallRadii.control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.separator,
                        focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                        unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Optional description
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("What will you study in this deck?") },
                    maxLines = 2,
                    textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                    shape = RoundedCornerShape(RecallRadii.control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.separator,
                        focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.50f),
                        unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Note type picker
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
                        noteTypes.forEach { blueprint ->
                            val selected = blueprint.id == noteTypeId
                            LiquidGlassPill(
                                tint = if (selected) {
                                    palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                } else {
                                    palette.surfaceElevated.copy(alpha = 0.65f)
                                },
                                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 8.dp),
                                onClick = {
                                    noteTypeId = blueprint.id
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
                                    text = noteTypeShortLabel(blueprint.id),
                                    style = RecallTypography.caption.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) palette.accent else palette.textPrimary,
                                )
                            }
                        }
                    }
                    val chosenBlueprint = NoteTypeRegistry.shared.blueprintOrBasic(noteTypeId)
                    Text(
                        text = "Fields: ${chosenBlueprint.fields.joinToString(" · ") { it.displayName }}",
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                }

                // Accent color picker
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                    Text(
                        text = "Accent color",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                    DeckColorSwatchesRow(
                        selectedHex = selectedColorHex,
                        onSelectHex = {
                            selectedColorHex = it
                            hapticsService?.selection()
                        },
                    )
                }

                // Optional tags
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                    Text(
                        text = "Tags (optional)",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        tags.forEach { tag ->
                            LiquidGlassPill(
                                tint = palette.surfaceElevated.copy(alpha = 0.8f),
                                contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 5.dp),
                                onClick = { tags = tags - tag },
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = RecallTypography.caption,
                                    color = palette.textPrimary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove tag $tag",
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        OutlinedTextField(
                            value = tagInput,
                            onValueChange = { raw ->
                                if (raw.contains(',')) {
                                    tagInput = raw
                                    commitTagInput()
                                } else {
                                    tagInput = raw
                                }
                            },
                            placeholder = { Text("Add tag (comma or Enter)") },
                            singleLine = true,
                            textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitTagInput() }),
                            shape = RoundedCornerShape(RecallRadii.small),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.separator,
                                focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.50f),
                                unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        RecallGlassIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Add tag",
                            enabled = tagInput.trim().isNotEmpty(),
                            onClick = { commitTagInput() },
                        )
                    }
                }

                // Advanced options: Learning algorithm
                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RecallRadii.small))
                            .clickable { showingAdvanced = !showingAdvanced }
                            .padding(vertical = RecallSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Advanced options · ${schedulerDisplayTitle(schedulerType)}",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showingAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textSecondary,
                        )
                    }

                    AnimatedVisibility(visible = showingAdvanced) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                            ) {
                                availablePresets.forEach { preset ->
                                    val selected = preset.id == schedulerType
                                    LiquidGlassPill(
                                        tint = if (selected) {
                                            palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                        } else {
                                            palette.surfaceElevated.copy(alpha = 0.65f)
                                        },
                                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 7.dp),
                                        onClick = {
                                            schedulerType = preset.id
                                            hapticsService?.selection()
                                        },
                                    ) {
                                        Icon(
                                            imageVector = schedulerIcon(preset.id),
                                            contentDescription = null,
                                            tint = if (selected) palette.accent else palette.textSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = preset.title,
                                            style = RecallTypography.caption,
                                            color = if (selected) palette.accent else palette.textPrimary,
                                        )
                                    }
                                }
                            }
                            selectedPreset?.recommendedNewCardsPerDay?.let { rec ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = LearningAlgorithmPreset.recommendedLimitText(rec),
                                        style = RecallTypography.caption,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                if (errorMessage != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = RecallTypography.caption,
                            color = palette.error,
                        )
                    }
                }

                RecallPrimaryButton(
                    text = "Create new deck",
                    enabled = canCreate,
                    loading = isCreating,
                    onClick = { submitCreate() },
                )

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

/**
 * Clean Liquid Glass sheet for renaming a deck.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenameDeckSheet(
    deck: Deck,
    deckRepository: DeckRepository,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var name by remember(deck.id, deck.name) { mutableStateOf(deck.name) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val canSave = name.trim().isNotEmpty() && !saving

    fun save() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        saving = true
        errorMessage = null
        scope.launch {
            runCatching {
                deckRepository.renameDeck(deck.id, trimmed)
            }.onSuccess {
                hapticsService?.selection()
                saving = false
                onDismiss()
            }.onFailure { err ->
                saving = false
                errorMessage = "\"${deck.name}\" was not renamed. ${err.message.orEmpty()}"
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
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
                title = "Rename deck",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text("Deck name") },
                    singleLine = true,
                    textStyle = RecallTypography.cardTitle.copy(color = palette.textPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    shape = RoundedCornerShape(RecallRadii.control),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.separator,
                        focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                        unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                    )
                }

                RecallPrimaryButton(
                    text = "Save name",
                    enabled = canSave,
                    loading = saving,
                    onClick = { save() },
                )

                Spacer(modifier = Modifier.height(RecallSpacing.s))
            }
        }
    }
}

/**
 * Deck sharing & publishing sheet matching iOS `ShareDeckSheet` + Android SAF export & Community publish:
 * 1. Export `.recalldeck` via Android Share intent or save to device via SAF `CreateDocument`
 * 2. Short 8-char share code via [SharingRepository] (with clipboard copy + update code)
 * 3. Publish / Unpublish to Community Library via [SocialRepository] (respecting `allowPublishing` gate)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareDeckSheet(
    deck: Deck,
    cardCount: Int,
    sharingRepository: SharingRepository,
    socialRepository: SocialRepository,
    settingsRepository: SettingsRepository,
    hapticsService: HapticsService? = null,
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val settings by settingsRepository.observeSettings().collectAsState(initial = null)
    var exportedPayload by remember(deck.id) { mutableStateOf<SharedDeckPayload?>(null) }
    var shareCode by remember(deck.id, deck.shareCode) { mutableStateOf(deck.shareCode) }
    var isPublished by remember(deck.id, deck.isPublished) { mutableStateOf(deck.isPublished) }
    var mintingCode by remember { mutableStateOf(false) }
    var publishingCommunity by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPublishGateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(deck.id) {
        runCatching {
            sharingRepository.exportDeck(deck.id)
        }.onSuccess { payload ->
            exportedPayload = payload
        }.onFailure { err ->
            errorMessage = err.message ?: "Couldn't prepare deck export."
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val payload = exportedPayload ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = RecallDeckCodec.encodeToBytes(payload)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("Couldn't open output stream")
                }
            }.onSuccess {
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                statusMessage = "Saved ${RecallDeckCodec.fileName(payload)} to device."
                errorMessage = null
            }.onFailure { err ->
                hapticsService?.notify(HapticsService.Notify.ERROR)
                errorMessage = "Couldn't save file: ${err.message.orEmpty()}"
            }
        }
    }

    fun launchAndroidShare() {
        val payload = exportedPayload ?: return
        scope.launch {
            runCatching {
                val fileName = RecallDeckCodec.fileName(payload)
                val bytes = RecallDeckCodec.encodeToBytes(payload)
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "shared_decks").apply { mkdirs() }
                    File(dir, fileName).apply { writeBytes(bytes) }
                }
                val authority = "${context.packageName}.fileprovider"
                val contentUri = runCatching {
                    FileProvider.getUriForFile(context, authority, file)
                }.getOrNull()

                val intent = if (contentUri != null) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        putExtra(Intent.EXTRA_SUBJECT, deck.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    // Graceful fallback when FileProvider authority isn't declared in host app yet
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, fileName)
                        putExtra(Intent.EXTRA_TEXT, RecallDeckCodec.encodeToString(payload))
                    }
                }
                context.startActivity(Intent.createChooser(intent, "Share ${deck.name}"))
            }.onSuccess {
                hapticsService?.impact(HapticsService.Impact.LIGHT)
            }.onFailure { err ->
                errorMessage = "Couldn't open share sheet: ${err.message.orEmpty()}"
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
        }
    }

    fun mintOrRefreshCode() {
        mintingCode = true
        errorMessage = null
        scope.launch {
            runCatching {
                sharingRepository.publishShareCode(deck.id)
            }.onSuccess { code ->
                shareCode = code.rawValue
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                statusMessage = "Deck code ready: ${code.rawValue}"
            }.onFailure { err ->
                errorMessage = err.message ?: "Couldn't generate a deck code."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
            mintingCode = false
        }
    }

    fun performCommunityPublish() {
        publishingCommunity = true
        errorMessage = null
        scope.launch {
            runCatching {
                socialRepository.publishDeck(deck.id, category = "Community", summary = null)
            }.onSuccess { published ->
                isPublished = true
                published.shareCode?.let { shareCode = it }
                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                statusMessage = if (socialRepository.isRemote) {
                    "\"${deck.name}\" is now live in the Community Library."
                } else {
                    "\"${deck.name}\" is now in Library -> Your published decks on this device."
                }
            }.onFailure { err ->
                errorMessage = err.message ?: "Couldn't publish deck."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
            publishingCommunity = false
        }
    }

    fun performCommunityUnpublish() {
        publishingCommunity = true
        errorMessage = null
        scope.launch {
            runCatching {
                socialRepository.unpublishDeck(deck.id)
            }.onSuccess {
                isPublished = false
                hapticsService?.selection()
                statusMessage = "\"${deck.name}\" was removed from the Community Library."
            }.onFailure { err ->
                errorMessage = err.message ?: "Couldn't unpublish deck."
                hapticsService?.notify(HapticsService.Notify.ERROR)
            }
            publishingCommunity = false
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
                title = "Share deck",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = deck.name,
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "$cardCount card${if (cardCount == 1) "" else "s"} · progress isn't shared, the recipient starts fresh",
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                }

                // 1. Share .recalldeck file
                ShareOptionCard(
                    icon = Icons.Rounded.Share,
                    title = "Send as .recalldeck file",
                    subtitle = "Nearby Share, Telegram, WhatsApp, email. Opens in Recall on another device.",
                    enabled = exportedPayload != null,
                    onClick = { launchAndroidShare() },
                )

                ShareOptionCard(
                    icon = Icons.Rounded.FileDownload,
                    title = "Save .recalldeck to device",
                    subtitle = "Export a portable backup file via Android storage.",
                    enabled = exportedPayload != null,
                    onClick = {
                        val fileName = exportedPayload?.let(RecallDeckCodec::fileName) ?: "Deck.recalldeck"
                        saveFileLauncher.launch(fileName)
                    },
                )

                // 2. Short share code section
                if (shareCode != null) {
                    LiquidGlassCard(
                        tint = palette.surfaceElevated.copy(alpha = 0.72f),
                        contentPadding = PaddingValues(RecallSpacing.m),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                        ) {
                            Text(
                                text = shareCode.orEmpty(),
                                style = RecallTypography.screenTitle.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 2.sp,
                                ),
                                color = palette.accent,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RecallSecondaryButton(
                                    text = if (copied) "Copied" else "Copy code",
                                    icon = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    tint = palette.accent,
                                    contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 8.dp),
                                    onClick = {
                                        copyToClipboard(context, "Recall deck code", shareCode.orEmpty())
                                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                        copied = true
                                        scope.launch {
                                            delay(1600)
                                            copied = false
                                        }
                                    },
                                )
                                if (sharingRepository.isRemoteCodeSharingConfigured) {
                                    RecallSecondaryButton(
                                        text = if (mintingCode) "Updating…" else "Update code",
                                        icon = Icons.Rounded.Refresh,
                                        enabled = !mintingCode,
                                        contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 8.dp),
                                        onClick = { mintOrRefreshCode() },
                                    )
                                }
                            }
                            Text(
                                text = "Anyone can add this deck via Library -> Add by code.",
                                style = RecallTypography.caption,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            deck.sharedAtMillis?.let { ts ->
                                val formatted = DateFormat.getDateTimeInstance(
                                    DateFormat.MEDIUM,
                                    DateFormat.SHORT,
                                ).format(Date(ts))
                                Text(
                                    text = "Code shares the deck as of $formatted.",
                                    style = RecallTypography.caption,
                                    color = palette.textTertiary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    ShareOptionCard(
                        icon = Icons.Rounded.Tag,
                        title = if (mintingCode) "Generating code…" else "Get a short share code",
                        subtitle = if (sharingRepository.isRemoteCodeSharingConfigured) {
                            "Uploads the deck and gives you an 8-character code to dictate or paste."
                        } else {
                            "Short codes aren't configured in this build. Send the deck as a file instead."
                        },
                        enabled = sharingRepository.isRemoteCodeSharingConfigured && !mintingCode,
                        onClick = { mintOrRefreshCode() },
                    )
                }

                // 3. Community Library publish / unpublish
                ShareOptionCard(
                    icon = Icons.Rounded.Public,
                    title = when {
                        publishingCommunity -> if (isPublished) "Unpublishing…" else "Publishing…"
                        isPublished -> "Unpublish from Community Library"
                        else -> "Publish to Community Library"
                    },
                    subtitle = if (isPublished) {
                        "Currently listed in Library. Tap to remove."
                    } else if (socialRepository.isRemote) {
                        "Share this deck with other Recall learners in the Community catalog."
                    } else {
                        "Publish to your local Library catalog on this device."
                    },
                    enabled = !publishingCommunity && cardCount > 0,
                    onClick = {
                        if (isPublished) {
                            performCommunityUnpublish()
                        } else if (settings?.allowPublishing == true) {
                            performCommunityPublish()
                        } else {
                            showPublishGateDialog = true
                        }
                    },
                )

                if (statusMessage != null) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.success,
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                    )
                }

                Spacer(modifier = Modifier.height(RecallSpacing.l))
            }
        }
    }

    if (showPublishGateDialog) {
        AlertDialog(
            onDismissRequest = { showPublishGateDialog = false },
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
                        showPublishGateDialog = false
                        scope.launch {
                            runCatching {
                                settingsRepository.updateSettings { it.copy(allowPublishing = true) }
                            }.onSuccess {
                                performCommunityPublish()
                            }.onFailure { err ->
                                errorMessage = "Couldn't enable publishing: ${err.message.orEmpty()}"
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
}

@Composable
private fun ShareOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalRecallColors.current
    LiquidGlassCard(
        tint = palette.surfaceElevated.copy(alpha = if (enabled) 0.72f else 0.42f),
        contentPadding = PaddingValues(RecallSpacing.m),
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) palette.accent else palette.textTertiary,
                modifier = Modifier.size(24.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = RecallTypography.cardTitle,
                    color = if (enabled) palette.textPrimary else palette.textTertiary,
                )
                Text(
                    text = subtitle,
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

/**
 * Bottom sheet for choosing how to add cards to a deck: Create with AI, Add manually, or Import in bulk.
 * 1:1 parity with iOS `AddCardsOptionsSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCardsOptionsSheet(
    onAI: () -> Unit,
    onManual: () -> Unit,
    onBulk: () -> Unit,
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
            RecallSheetHeader(
                title = "Add cards",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                // Signature gradient AI row
                val aiGradient = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF8C4DF2),
                        Color(0xFFD94099),
                        Color(0xFFFA8C40),
                    ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(RecallRadii.card))
                        .background(aiGradient)
                        .clickable {
                            onDismiss()
                            onAI()
                        }
                        .padding(RecallSpacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Create with AI",
                            style = RecallTypography.cardTitle,
                            color = Color.White,
                        )
                        Text(
                            text = "Generate cards from a topic, notes, or voice dictation",
                            style = RecallTypography.caption,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                    )
                }

                ShareOptionCard(
                    icon = Icons.Rounded.Style,
                    title = "Add manually",
                    subtitle = "Create flashcards one by one in flow mode",
                    enabled = true,
                    onClick = {
                        onDismiss()
                        onManual()
                    },
                )

                ShareOptionCard(
                    icon = Icons.Rounded.Download,
                    title = "Import in bulk",
                    subtitle = "Import from CSV, Quizlet, Anki (.apkg), PDF, or .recalldeck",
                    enabled = true,
                    onClick = {
                        onDismiss()
                        onBulk()
                    },
                )

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}
