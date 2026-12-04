package com.recall.android.feature.community.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

data class WhatsNewItem(
    val icon: ImageVector,
    val title: String,
    val detail: String,
)

object WhatsNewCatalog {
    const val CURRENT_WHATS_NEW_VERSION = 1

    val items: List<WhatsNewItem> = listOf(
        WhatsNewItem(
            icon = Icons.Rounded.Palette,
            title = "Liquid Glass & Material You",
            detail = "Refractive Liquid Glass surfaces with adaptive Light/Dark themes and optional Android 12+ Material You Dynamic Color.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.Tune,
            title = "Deck options & algorithm tuning",
            detail = "Daily limits, learning steps and per-deck scheduler settings — SM-2, FSRS-5, FSRS-6 or presets, adjustable any time.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.Shield,
            title = "Streak Freezes & Progress",
            detail = "Keep your daily study streak safe with automatic Streak Freezes, 16-week activity heatmaps, and 7-day forecasts.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.LocalOffer,
            title = "Tags, search & archive",
            detail = "Tag cards, search and filter them inside a deck, and archive whole decks without losing progress.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.AccountCircle,
            title = "Profiles, publishing & leaderboard",
            detail = "Use an offline profile, or connect to a configured community service for accounts, publishing and the streak leaderboard.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.Download,
            title = "Smarter imports & cloze cards",
            detail = "Anki (.apkg), CSV, Quizlet, PDF and paste imports warn about skipped rows, and cloze deletions get their own template.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.Key,
            title = "Your own AI key",
            detail = "Add a personal OpenRouter key stored securely in Android Keystore to use your own OpenRouter account, or pick any model.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.NotificationsActive,
            title = "Reminders that tell the truth",
            detail = "The daily reminder toggle reflects real Android notification permissions and turns itself off if access is revoked.",
        ),
        WhatsNewItem(
            icon = Icons.Rounded.TableChart,
            title = "Export your study history",
            detail = "Download every review as RFC-4180 CSV from Progress or Settings — your data stays yours.",
        ),
    )
}

/**
 * Modal bottom sheet presenting What's New release highlights, 1:1 parity with iOS `WhatsNewSheet.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(
    appVersion: String = "0.1.0",
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        modifier = modifier,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "What's new",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Version $appVersion",
                        style = RecallTypography.caption,
                        color = palette.textTertiary,
                    )
                }

                WhatsNewCatalog.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = item.title,
                                style = RecallTypography.cardTitle,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = item.detail,
                                style = RecallTypography.body,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(RecallSpacing.xs))

                RecallPrimaryButton(
                    text = "Continue",
                    onClick = onDismiss,
                )

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}
