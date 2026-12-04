package com.recall.android.feature.community.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography

enum class LegalDocumentKind(val title: String) {
    PRIVACY("Privacy Policy"),
    TERMS("Terms of Use"),
    HELP("Help Center"),
    LICENSES("Open Source Licenses"),
}

data class LegalDocLink(
    val title: String,
    val url: String,
)

data class LegalDocSection(
    val heading: String,
    val body: String,
    val links: List<LegalDocLink> = emptyList(),
)

/**
 * Offline-readable Privacy Policy, Terms of Use, Help Center, and Open Source Licenses sheet.
 * Includes direct links to both `Lemelson/recall-android` and `Lemelson/recall-app`.
 * 1:1 parity with iOS `LegalDocumentView.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDocumentSheet(
    kind: LegalDocumentKind,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sections = remember(kind) { sectionsFor(kind) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        modifier = modifier,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = kind.title,
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                sections.forEach { section ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                            if (section.heading.isNotBlank()) {
                                Text(
                                    text = section.heading,
                                    style = RecallTypography.cardTitle,
                                    color = palette.textPrimary,
                                )
                            }
                            Text(
                                text = section.body,
                                style = RecallTypography.body,
                                color = palette.textSecondary,
                            )
                            section.links.forEach { link ->
                                Row(
                                    modifier = Modifier
                                        .clickable(role = Role.Button) {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = link.title,
                                        style = RecallTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.accent,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Opens in browser",
                                        tint = palette.accent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

private fun sectionsFor(kind: LegalDocumentKind): List<LegalDocSection> = when (kind) {
    LegalDocumentKind.PRIVACY -> listOf(
        LegalDocSection(
            heading = "",
            body = "Effective August 8, 2026. Recall is offline-first, but some features send data to services you choose to use. This policy explains those cases.",
        ),
        LegalDocSection(
            heading = "Stored on your device",
            body = "Decks, cards, study history, settings, AI usage counters and an optional offline profile are stored in the app's local Room database. A personal OpenRouter API key and, in builds with cloud accounts, the account session are stored in Android Keystore via EncryptedSharedPreferences and are never written to logs or exported decks.",
        ),
        LegalDocSection(
            heading = "AI features",
            body = "When you start AI card generation, Recall sends your instructions, source text and requested card structure to OpenRouter. When you start dictation, Recall sends the recorded audio. Recall requests only Zero Data Retention endpoints and denies providers that collect request data; a request fails when no compatible endpoint exists. Do not submit sensitive personal information.",
            links = listOf(
                LegalDocLink(
                    title = "Read OpenRouter's privacy policy",
                    url = "https://openrouter.ai/privacy/",
                ),
            ),
        ),
        LegalDocSection(
            heading = "Notifications",
            body = "If you enable study reminders, they are scheduled locally on your device via Android WorkManager / NotificationManager. No reminder data is sent anywhere.",
        ),
        LegalDocSection(
            heading = "File sharing",
            body = "When you export a deck or study history CSV, Recall creates the exported content locally and passes it to the destination you choose in Android's share sheet. Recall does not upload file exports automatically.",
        ),
        LegalDocSection(
            heading = "Deck codes and community",
            body = "If the build is connected to a community service, creating a short deck code uploads the selected deck and cards so anyone with the exact code can import a copy. Publishing uploads the selected deck, cards and profile attribution to the community catalog. Account features can also send your email, public profile, ratings, comments and streak activity to the configured Supabase service.",
        ),
        LegalDocSection(
            heading = "Deleting data",
            body = "“Erase local data” in Settings removes Recall data, saved keys and the saved account session from this device. It does not delete exported files, device backups or a cloud account. To delete a cloud account and its associated community data, open Profile and choose “Delete account.” Data already copied by another person cannot be recalled.",
        ),
    )

    LegalDocumentKind.TERMS -> listOf(
        LegalDocSection(
            heading = "",
            body = "Effective August 8, 2026. By using Recall you agree to these terms.",
        ),
        LegalDocSection(
            heading = "Your content",
            body = "You own the decks and cards you create. You are responsible for the content you import, generate and share, and for having the right to use it.",
        ),
        LegalDocSection(
            heading = "Acceptable use",
            body = "Don't use Recall to create or distribute unlawful, infringing or harmful content, and don't attempt to disrupt the app or its AI provider.",
        ),
        LegalDocSection(
            heading = "AI output",
            body = "AI-generated cards may contain mistakes. Always review generated content before relying on it, especially for medical, legal or safety-critical topics.",
        ),
        LegalDocSection(
            heading = "Third-party services",
            body = "AI, cloud-account and community features depend on third-party services and their terms. Availability, model output and network access are not guaranteed.",
        ),
        LegalDocSection(
            heading = "Back up important decks",
            body = "Device data can be lost if the app or device is erased. Export important decks and keep the files somewhere you control.",
        ),
        LegalDocSection(
            heading = "Changes",
            body = "We may update these terms as the app evolves. Continued use after an update means you accept the revised terms.",
        ),
    )

    LegalDocumentKind.HELP -> listOf(
        LegalDocSection(
            heading = "Getting started",
            body = "Create a deck from the Home tab, then add cards manually, by importing (CSV, Anki .apkg, PDF or a shared .recalldeck), or with AI. Tap “Study cards” to begin a session.",
        ),
        LegalDocSection(
            heading = "How scheduling works",
            body = "Each card is scheduled with spaced repetition. Rate how well you recalled it (Again / Hard / Good / Easy) and Recall picks the next review date. Pick an algorithm (SM-2, FSRS-5, FSRS-6, or presets) per deck or set your default in Settings.",
        ),
        LegalDocSection(
            heading = "Streak Freezes",
            body = "Available Streak Freezes automatically bridge a missed study day so your current streak stays intact while you recover.",
        ),
        LegalDocSection(
            heading = "Importing & sharing",
            body = "Use a .recalldeck file for an offline backup you control, or enter an 8-character code in Library → Add by code when community sharing is configured.",
        ),
        LegalDocSection(
            heading = "AI and dictation",
            body = "AI features require an OpenRouter key. Add your personal key in Settings → AI Settings; it is stored encrypted in Android Keystore and never included in exports.",
        ),
        LegalDocSection(
            heading = "Deleting data",
            body = "Settings → Erase local data clears local decks, history, settings and saved keys from this device. It does not delete a cloud account; use Profile → Delete account for that.",
        ),
    )

    LegalDocumentKind.LICENSES -> listOf(
        LegalDocSection(
            heading = "Recall Source Repositories",
            body = "Recall is developed across Android (Jetpack Compose) and iOS (SwiftUI) with shared spaced-repetition scheduling semantics, `.recalldeck` format parity, and offline-first architecture.",
            links = listOf(
                LegalDocLink(
                    title = "github.com/Lemelson/recall-android",
                    url = "https://github.com/Lemelson/recall-android",
                ),
                LegalDocLink(
                    title = "github.com/Lemelson/recall-app",
                    url = "https://github.com/Lemelson/recall-app",
                ),
            ),
        ),
        LegalDocSection(
            heading = "Spaced Repetition Algorithms",
            body = "FSRS-5 and FSRS-6 memory models are inspired by the open-source Free Spaced Repetition Scheduler (FSRS) research and specification by Jarrett Ye & Open Spaced Repetition.",
        ),
        LegalDocSection(
            heading = "Open Source Android Libraries",
            body = "• Jetpack Compose, Material 3, Room, WorkManager, Glance, Security Crypto — Apache License 2.0 (Google / AOSP)\n• Kotlin Coroutines & Kotlinx Serialization — Apache License 2.0 (JetBrains)\n• OkHttp — Apache License 2.0 (Square, Inc.)\n• PdfBox-Android — Apache License 2.0 (TomRoush / Apache Software Foundation)",
        ),
    )
}
