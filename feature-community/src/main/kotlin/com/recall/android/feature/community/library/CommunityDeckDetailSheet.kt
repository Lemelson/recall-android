package com.recall.android.feature.community.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddToPhotos
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.CardStatePill
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.glass.RecallFlatCard
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.designsystem.tokens.colorFromHex
import com.recall.android.domain.model.Deck
import com.recall.android.domain.model.DeckComment
import com.recall.android.domain.model.DeckRating
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.SharingRepository
import com.recall.android.domain.repository.SocialRepository
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.SchedulerIdentifier
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Modal bottom sheet inspecting a Starter or Community catalog deck:
 * preview cards, author profile, star ratings (submit/update own rating),
 * comments list + add/delete comment, and one-tap Import Deck.
 *
 * 1:1 parity with iOS `CommunityDeckDetailView.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityDeckDetailSheet(
    deck: PublishedDeck,
    isInstalled: Boolean,
    socialRepository: SocialRepository,
    sharingRepository: SharingRepository,
    hapticsService: HapticsService? = null,
    onImported: (Deck) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var importing by remember(deck.id) { mutableStateOf(false) }
    var added by remember(deck.id) { mutableStateOf(false) }
    var importError by remember(deck.id) { mutableStateOf<String?>(null) }

    var rating by remember(deck.id) {
        mutableStateOf(
            DeckRating(
                deckId = deck.id,
                average = deck.averageRating,
                count = deck.ratingCount,
                yourStars = null,
            ),
        )
    }
    var comments by remember(deck.id) { mutableStateOf<List<DeckComment>>(emptyList()) }
    var commentText by remember(deck.id) { mutableStateOf("") }
    var submittingComment by remember(deck.id) { mutableStateOf(false) }
    var socialError by remember(deck.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(deck.id) {
        runCatching { socialRepository.ratingSummary(deck.id) }
            .onSuccess { summary -> rating = summary }
        runCatching { socialRepository.comments(deck.id) }
            .onSuccess { list -> comments = list }
    }

    val accentColor = remember(deck.tintHex) { colorFromHex(deck.tintHex) }
    val emoji = remember(deck.id, deck.title, deck.category) { StarterDecksCatalog.emojiForDeck(deck) }
    val previewCards = remember(deck) { deck.payload?.cards?.take(6).orEmpty() }
    val schedulerTitle = remember(deck.schedulerType) {
        LearningAlgorithmCatalog.preset(SchedulerIdentifier(deck.schedulerType))?.title
            ?: deck.schedulerType.uppercase(Locale.US)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Deck details",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.l),
            ) {
                // Hero emblem + title + author profile pill
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(accentColor, accentColor.copy(alpha = 0.72f)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = emoji, fontSize = 36.sp)
                    }

                    Spacer(modifier = Modifier.height(RecallSpacing.xxs))

                    Text(
                        text = deck.title,
                        style = RecallTypography.screenTitle,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center,
                    )

                    // Author profile row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = deck.authorName.firstOrNull()?.uppercase() ?: "R",
                                style = RecallTypography.caption2.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                            )
                        }
                        Text(
                            text = "By ${deck.authorName}",
                            style = RecallTypography.caption,
                            color = palette.textSecondary,
                        )
                        if (deck.curated) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Curated by Recall",
                                tint = palette.accent,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    if (isInstalled || added) {
                        Spacer(modifier = Modifier.height(RecallSpacing.xxs))
                        CardStatePill(
                            label = "Installed",
                            color = palette.learning,
                            icon = Icons.Rounded.Verified,
                        )
                    }
                }

                // Metadata stats row
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = RecallSpacing.m, horizontal = RecallSpacing.s),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DetailMetricCell(
                            value = deck.cardCount.toString(),
                            label = "Cards",
                            icon = Icons.Rounded.Style,
                            modifier = Modifier.weight(1f),
                        )
                        DetailMetricCell(
                            value = deck.category,
                            label = "Category",
                            icon = Icons.Rounded.Category,
                            modifier = Modifier.weight(1f),
                        )
                        if (deck.studiersCount > 0) {
                            DetailMetricCell(
                                value = deck.studiersCount.toString(),
                                label = "Downloads",
                                icon = Icons.Rounded.Group,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (rating.count > 0) {
                            DetailMetricCell(
                                value = String.format(Locale.US, "%.1f", rating.average),
                                label = "${rating.count} rating${if (rating.count == 1) "" else "s"}",
                                icon = Icons.Rounded.Star,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (deck.curated) {
                            DetailMetricCell(
                                value = "Curated",
                                label = "By Recall",
                                icon = Icons.Rounded.Verified,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Summary & scheduler tag
                if (!deck.summary.isNullOrBlank()) {
                    Text(
                        text = deck.summary.orEmpty(),
                        style = RecallTypography.body,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                Text(
                    text = "Default algorithm: $schedulerTitle",
                    style = RecallTypography.caption,
                    color = palette.textTertiary,
                )

                // One-tap Import Deck button
                val buttonText = when {
                    added -> "Added to your decks"
                    isInstalled -> "Add again"
                    else -> "Import deck"
                }
                val buttonIcon = when {
                    added -> Icons.Rounded.Check
                    isInstalled -> Icons.Rounded.AddToPhotos
                    else -> Icons.Rounded.Download
                }
                val buttonTint = when {
                    added -> palette.learning
                    isInstalled -> palette.textSecondary
                    else -> palette.accent
                }

                RecallPrimaryButton(
                    text = buttonText,
                    icon = buttonIcon,
                    tint = buttonTint,
                    enabled = !added && !importing,
                    loading = importing,
                    onClick = {
                        importing = true
                        importError = null
                        scope.launch {
                            runCatching {
                                val payload = StarterDecksCatalog.installPayloadFor(deck)
                                sharingRepository.importDeck(payload, sourceLibraryId = deck.id)
                            }.onSuccess { installedDeck ->
                                added = true
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                onImported(installedDeck)
                            }.onFailure { err ->
                                importError = err.message ?: "Couldn't import this deck. Please try again."
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                            }
                            importing = false
                        }
                    },
                )

                if (importError != null) {
                    Text(
                        text = importError.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = if (isInstalled && !added) {
                            "You already have this deck. Adding again installs a separate copy with fresh progress."
                        } else {
                            "The full deck is installed on your device and works offline. Your study progress starts fresh."
                        },
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                        textAlign = TextAlign.Center,
                    )
                }

                // Preview cards section
                if (previewCards.isNotEmpty()) {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Preview cards",
                                style = RecallTypography.cardTitle,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${previewCards.size} of ${deck.cardCount}",
                                style = RecallTypography.caption,
                                color = palette.textTertiary,
                            )
                        }
                        Spacer(modifier = Modifier.height(RecallSpacing.s))
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            previewCards.forEach { card ->
                                val (front, back) = remember(card) { StarterDecksCatalog.previewPair(card) }
                                RecallFlatCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    cornerRadius = RecallRadii.small,
                                    containerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                                    contentPadding = PaddingValues(
                                        horizontal = RecallSpacing.s,
                                        vertical = RecallSpacing.xs,
                                    ),
                                ) {
                                    Text(
                                        text = front,
                                        style = RecallTypography.subheadline,
                                        color = palette.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (back.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = back,
                                            style = RecallTypography.caption,
                                            color = palette.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Star rating section
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Your rating",
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(RecallSpacing.s))
                    RatingStarsControl(
                        stars = rating.yourStars,
                        onRate = { stars ->
                            socialError = null
                            scope.launch {
                                runCatching {
                                    socialRepository.rateDeck(deck.id, stars)
                                    socialRepository.ratingSummary(deck.id)
                                }.onSuccess { updated ->
                                    rating = updated
                                    hapticsService?.selection()
                                }.onFailure { err ->
                                    socialError = err.message ?: "Couldn't save rating."
                                    hapticsService?.notify(HapticsService.Notify.ERROR)
                                }
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(RecallSpacing.xs))
                    val ratingFootnote = if (socialRepository.isRemote) {
                        if (rating.count > 0) {
                            String.format(Locale.US, "Community rating: %.1f (%d)", rating.average, rating.count)
                        } else {
                            "No ratings yet — be the first."
                        }
                    } else {
                        "Stored only on this device."
                    }
                    Text(
                        text = ratingFootnote,
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                }

                // Comments / Notes section
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (socialRepository.isRemote) "Comments" else "Your notes",
                        style = RecallTypography.cardTitle,
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(RecallSpacing.s))

                    val canSubmit = commentText.trim().isNotEmpty() && !submittingComment
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        OutlinedTextField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            placeholder = {
                                Text(
                                    text = if (socialRepository.isRemote) "Add a comment" else "Add a note about this deck",
                                    style = RecallTypography.body,
                                    color = palette.textTertiary,
                                )
                            },
                            textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                            maxLines = 4,
                            shape = RoundedCornerShape(RecallRadii.control),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.separator,
                                focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.55f),
                                unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        IconButton(
                            enabled = canSubmit,
                            onClick = {
                                val text = commentText.trim()
                                if (text.isEmpty()) return@IconButton
                                submittingComment = true
                                socialError = null
                                scope.launch {
                                    runCatching {
                                        socialRepository.addComment(deck.id, text)
                                        socialRepository.comments(deck.id)
                                    }.onSuccess { updated ->
                                        comments = updated
                                        commentText = ""
                                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                    }.onFailure { err ->
                                        socialError = err.message ?: "Couldn't post comment."
                                        hapticsService?.notify(HapticsService.Notify.ERROR)
                                    }
                                    submittingComment = false
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Post",
                                tint = if (canSubmit) palette.accent else palette.textTertiary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(RecallSpacing.s))

                    if (comments.isEmpty()) {
                        Text(
                            text = if (socialRepository.isRemote) "No comments yet." else "No notes yet.",
                            style = RecallTypography.caption,
                            color = palette.textTertiary,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            comments.forEachIndexed { index, comment ->
                                CommentRow(
                                    comment = comment,
                                    onDelete = if (comment.isMine) {
                                        {
                                            scope.launch {
                                                runCatching {
                                                    socialRepository.deleteComment(comment.id)
                                                    socialRepository.comments(deck.id)
                                                }.onSuccess { updated ->
                                                    comments = updated
                                                    hapticsService?.selection()
                                                }.onFailure { err ->
                                                    socialError = err.message ?: "Couldn't delete comment."
                                                }
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                                if (index < comments.lastIndex) {
                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                }
                            }
                        }
                    }

                    if (!socialRepository.isRemote) {
                        Spacer(modifier = Modifier.height(RecallSpacing.xs))
                        Text(
                            text = "Stored only on this device.",
                            style = RecallTypography.caption,
                            color = palette.textTertiary,
                        )
                    }
                }

                AnimatedVisibility(visible = socialError != null) {
                    Text(
                        text = socialError.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

@Composable
private fun DetailMetricCell(
    value: String,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = value,
            style = RecallTypography.cardTitle,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = RecallTypography.caption2,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun RatingStarsControl(
    stars: Int?,
    onRate: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val activeStars = stars ?: 0
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        for (value in 1..5) {
            val filled = value <= activeStars
            Icon(
                imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = "Rate $value star${if (value == 1) "" else "s"}",
                tint = if (filled) palette.warning else palette.textTertiary,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onRate(value) }
                    .padding(2.dp),
            )
        }
        if (stars != null) {
            Spacer(modifier = Modifier.width(RecallSpacing.xs))
            Text(
                text = "$stars/5",
                style = RecallTypography.caption,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun CommentRow(
    comment: DeckComment,
    onDelete: (() -> Unit)?,
) {
    val palette = LocalRecallColors.current
    val dateText = remember(comment.createdAtMillis) {
        runCatching {
            val date = Instant.ofEpochMilli(comment.createdAtMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        }.getOrDefault("")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = RecallSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (comment.isMine) "${comment.authorName} (you)" else comment.authorName,
                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = if (comment.isMine) palette.accent else palette.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (dateText.isNotEmpty()) {
                Text(
                    text = dateText,
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete comment",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Text(
            text = comment.text,
            style = RecallTypography.body,
            color = palette.textPrimary,
        )
    }
}
