package com.recall.android.feature.community.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.adaptive.centeredGutter
import com.recall.android.designsystem.adaptive.rememberRecallScreenInsets
import com.recall.android.designsystem.adaptive.rememberRecallWindowSize
import com.recall.android.designsystem.glass.LiquidGlassBackground
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.glass.LiquidGlassTopBar
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.designsystem.tokens.parseHexColor
import com.recall.android.domain.ai.AIModelCatalog
import com.recall.android.domain.ai.AIQuotaStatus
import com.recall.android.domain.model.AIProvider
import com.recall.android.domain.model.AIUsageSummary
import com.recall.android.domain.model.TranscriptionProvider
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.model.UserSettings
import com.recall.android.domain.repository.AICardService
import com.recall.android.domain.repository.AuthRepository
import com.recall.android.domain.repository.HapticsService
import com.recall.android.domain.repository.ReminderService
import com.recall.android.domain.repository.SecureKeyStore
import com.recall.android.domain.repository.SettingsRepository
import com.recall.android.domain.repository.StatsRepository
import com.recall.android.domain.scheduling.LearningAlgorithmCatalog
import com.recall.android.domain.scheduling.LearningAlgorithmPreset
import com.recall.android.domain.scheduling.SchedulerIdentifier
import com.recall.android.feature.community.stats.launchCsvShareSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val SUGGESTED_OPENROUTER_MODELS: List<Pair<String, String>> = listOf(
    UserSettings.DEFAULT_OPENROUTER_MODEL to "DeepSeek V4 Flash (Default)",
    "openai/gpt-4.1-mini" to "GPT-4.1 Mini",
    "anthropic/claude-3.5-haiku" to "Claude 3.5 Haiku",
    "google/gemini-2.5-flash" to "Gemini 2.5 Flash",
)

/**
 * Settings screen with 1:1 parity to iOS `SettingsView.swift` plus Android-native
 * Material You Dynamic Color, Android Keystore AI key management, weekly AI quota bars,
 * Material 3 TimePicker reminders, and Open Source Licenses links.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    authRepository: AuthRepository,
    secureKeyStore: SecureKeyStore,
    reminderService: ReminderService,
    aiCardService: AICardService? = null,
    statsRepository: StatsRepository? = null,
    hapticsService: HapticsService? = null,
    appVersion: String = "0.1.0",
    buildNumber: String = "1",
    onShareExportCsv: ((String) -> Unit)? = null,
    onDataErased: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by settingsRepository.observeSettings().collectAsState(initial = UserSettings())
    val currentUser by authRepository.observeCurrentUser().collectAsState(initial = null)
    var profileOverride by remember { mutableStateOf<UserProfile?>(null) }
    val activeUser = profileOverride ?: currentUser

    // Sheets & dialogs state
    var showingProfileSheet by remember { mutableStateOf(false) }
    var showingSignInSheet by remember { mutableStateOf(false) }
    var showingAppearanceSheet by remember { mutableStateOf(false) }
    var showingSchedulerSheet by remember { mutableStateOf(false) }
    var showingTimePicker by remember { mutableStateOf(false) }
    var showingWhatsNew by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentKind?>(null) }
    var showingNotificationsDenied by remember { mutableStateOf(false) }
    var showingEraseConfirm by remember { mutableStateOf(false) }
    var showingEraseSuccess by remember { mutableStateOf(false) }

    // AI Key & Quota state (raw keys are NEVER logged)
    var hasStoredAnthropicKey by remember { mutableStateOf(false) }
    var maskedAnthropicKey by remember { mutableStateOf<String?>(null) }
    var hasStoredOpenRouterKey by remember { mutableStateOf(false) }
    var maskedOpenRouterKey by remember { mutableStateOf<String?>(null) }
    var hasStoredDeepgramKey by remember { mutableStateOf(false) }
    var maskedDeepgramKey by remember { mutableStateOf<String?>(null) }

    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKeyDraft by remember { mutableStateOf(false) }
    var deepgramKeyDraft by remember { mutableStateOf("") }
    var showDeepgramKeyDraft by remember { mutableStateOf(false) }

    val activeModelId = if (settings.aiProvider == AIProvider.ANTHROPIC) {
        settings.anthropicModel
    } else {
        settings.openRouterModel
    }
    var customModelDraft by remember(settings.aiProvider, activeModelId) { mutableStateOf(activeModelId) }
    var quotaStatus by remember { mutableStateOf<AIQuotaStatus?>(null) }
    var weeklyUsage by remember { mutableStateOf<AIUsageSummary?>(null) }

    var copiedDiagnostics by remember { mutableStateOf(false) }
    var exportingCsv by remember { mutableStateOf(false) }

    suspend fun refreshAiState() {
        val savedAnthropic = runCatching {
            secureKeyStore.getSecret(SecureKeyStore.KEY_ANTHROPIC_API_KEY)
        }.getOrNull()?.trim().orEmpty()
        hasStoredAnthropicKey = savedAnthropic.isNotEmpty()
        maskedAnthropicKey = if (savedAnthropic.isNotEmpty()) maskSecretKey(savedAnthropic) else null

        val savedOpenRouter = runCatching {
            secureKeyStore.getSecret(SecureKeyStore.KEY_OPENROUTER_API_KEY)
        }.getOrNull()?.trim().orEmpty()
        hasStoredOpenRouterKey = savedOpenRouter.isNotEmpty()
        maskedOpenRouterKey = if (savedOpenRouter.isNotEmpty()) maskSecretKey(savedOpenRouter) else null

        val savedDeepgram = runCatching {
            secureKeyStore.getSecret(SecureKeyStore.KEY_DEEPGRAM_API_KEY)
        }.getOrNull()?.trim().orEmpty()
        hasStoredDeepgramKey = savedDeepgram.isNotEmpty()
        maskedDeepgramKey = if (savedDeepgram.isNotEmpty()) maskSecretKey(savedDeepgram) else null

        if (aiCardService != null) {
            quotaStatus = runCatching { aiCardService.getQuotaStatus() }.getOrNull()
            weeklyUsage = runCatching { aiCardService.getWeeklyUsage() }.getOrNull()
        }
    }

    // Reconcile notification authorization & load AI key/quota status on appear
    LaunchedEffect(Unit) {
        refreshAiState()
        if (settings.dailyReminderEnabled) {
            val authState = runCatching { reminderService.authorizationState() }.getOrNull()
            if (authState == ReminderService.AuthorizationState.DENIED) {
                runCatching {
                    reminderService.cancelDailyReminder()
                    settingsRepository.updateSettings { it.copy(dailyReminderEnabled = false) }
                }
            }
        }
    }

    // Keep haptics service synchronized with user settings
    LaunchedEffect(settings.hapticsEnabled) {
        hapticsService?.isEnabled = settings.hapticsEnabled
    }

    val defaultSchedulerTitle = remember(settings.defaultSchedulerId) {
        LearningAlgorithmCatalog.preset(settings.defaultSchedulerId)?.title
            ?: settings.defaultSchedulerId.rawValue
    }

    val formattedReminderTime = remember(settings.reminderHour, settings.reminderMinute) {
        String.format(Locale.US, "%02d:%02d", settings.reminderHour, settings.reminderMinute)
    }

    val windowSize = rememberRecallWindowSize()
    val screenInsets = rememberRecallScreenInsets(windowSize)
    // Settings is a form: on the unfolded inner screen keep it a centred, comfortable column.
    val centering = centeredGutter(
        available = windowSize.width - screenInsets.start - screenInsets.end,
        maxWidth = windowSize.listMaxWidth,
    )

    LiquidGlassBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                LiquidGlassTopBar(
                    title = "Settings",
                    subtitle = "Profile, AI, study & data",
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = screenInsets.start + centering,
                        end = screenInsets.end + centering,
                        top = RecallSpacing.m,
                        bottom = screenInsets.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(RecallSpacing.l),
                ) {
                    // 1. PROFILE
                    item(key = "section_profile") {
                        SettingsSectionBlock(title = "PROFILE") {
                            if (activeUser != null) {
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        hapticsService?.selection()
                                        showingProfileSheet = true
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(activeUser.avatarColorHex)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(text = activeUser.emojiAvatar, fontSize = 25.sp)
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = activeUser.displayName,
                                                style = RecallTypography.cardTitle,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (activeUser.isRemote) Icons.Rounded.Cloud else Icons.Rounded.Smartphone,
                                                    contentDescription = null,
                                                    tint = palette.textSecondary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = if (activeUser.isRemote) "Cloud account" else "Offline profile",
                                                    style = RecallTypography.caption,
                                                    color = palette.textSecondary,
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = palette.textTertiary,
                                        )
                                    }
                                }
                            } else {
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        hapticsService?.selection()
                                        showingSignInSheet = true
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.m),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PersonAdd,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = if (authRepository.isRemote) "Sign in" else "Set up offline profile",
                                                style = RecallTypography.cardTitle,
                                                color = palette.textPrimary,
                                            )
                                            Text(
                                                text = if (authRepository.isRemote) {
                                                    "Use your configured community account"
                                                } else {
                                                    "Stored only on this device"
                                                },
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
                        }
                    }

                    // 2. APPEARANCE
                    item(key = "section_appearance") {
                        SettingsSectionBlock(title = "APPEARANCE") {
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    hapticsService?.selection()
                                    showingAppearanceSheet = true
                                },
                            ) {
                                val dynamicLabel = if (settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "${settings.themeMode.title} · Material You"
                                } else {
                                    settings.themeMode.title
                                }
                                SettingsNavRow(
                                    title = "Theme & Dynamic Color",
                                    icon = Icons.Rounded.Palette,
                                    value = dynamicLabel,
                                )
                            }
                        }
                    }

                    // 3. AI & VOICE SETTINGS (Claude API + OpenRouter + Deepgram Nova-3)
                    item(key = "section_ai") {
                        SettingsSectionBlock(title = "AI & VOICE") {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                val isAnthropic = settings.aiProvider == AIProvider.ANTHROPIC
                                val activeKeyStoreId = if (isAnthropic) {
                                    SecureKeyStore.KEY_ANTHROPIC_API_KEY
                                } else {
                                    SecureKeyStore.KEY_OPENROUTER_API_KEY
                                }
                                val hasStoredActiveKey = if (isAnthropic) hasStoredAnthropicKey else hasStoredOpenRouterKey
                                val maskedActiveKey = if (isAnthropic) maskedAnthropicKey else maskedOpenRouterKey
                                val providerLabel = if (isAnthropic) "Claude API (Anthropic)" else "OpenRouter"
                                val keyHint = if (isAnthropic) "Paste sk-ant-… Anthropic key" else "Paste sk-or-… OpenRouter key"
                                val keyConsoleUrl = if (isAnthropic) "https://console.anthropic.com/settings/keys" else "https://openrouter.ai/keys"
                                val keyConsoleLabel = if (isAnthropic) "Get a key at console.anthropic.com" else "Get a key at openrouter.ai/keys"
                                val suggestedModels = AIModelCatalog.modelsFor(settings.aiProvider)

                                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                                    // Provider selector
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Text(
                                            text = "AI Provider",
                                            style = RecallTypography.cardTitle,
                                            color = palette.textPrimary,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        AIProvider.entries.forEach { provider ->
                                            val selected = settings.aiProvider == provider
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) {
                                                            palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                                        } else {
                                                            palette.surfaceElevated.copy(alpha = 0.65f)
                                                        },
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (selected) palette.accent else palette.separator,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable(role = Role.Button) {
                                                        hapticsService?.selection()
                                                        apiKeyDraft = ""
                                                        scope.launch {
                                                            settingsRepository.updateSettings { it.copy(aiProvider = provider) }
                                                            refreshAiState()
                                                        }
                                                    }
                                                    .padding(horizontal = RecallSpacing.s, vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = if (provider == AIProvider.ANTHROPIC) "Claude API" else "OpenRouter",
                                                    style = RecallTypography.caption.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    ),
                                                    color = if (selected) palette.accent else palette.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    // Model Selector chips
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        suggestedModels.forEach { option ->
                                            val isSelected = activeModelId == option.id
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) {
                                                            palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                                        } else {
                                                            palette.surfaceElevated.copy(alpha = 0.65f)
                                                        },
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (isSelected) palette.accent else palette.separator,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable(role = Role.Button) {
                                                        hapticsService?.selection()
                                                        customModelDraft = option.id
                                                        scope.launch {
                                                            settingsRepository.updateSettings { current ->
                                                                if (isAnthropic) {
                                                                    current.copy(anthropicModel = option.id)
                                                                } else {
                                                                    current.copy(openRouterModel = option.id)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = RecallSpacing.s, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = if (option.isDefault) "${option.displayName} (Default)" else option.displayName,
                                                    style = RecallTypography.caption.copy(
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    ),
                                                    color = if (isSelected) palette.accent else palette.textSecondary,
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        OutlinedTextField(
                                            value = customModelDraft,
                                            onValueChange = { customModelDraft = it },
                                            label = { Text(if (isAnthropic) "Claude model ID" else "OpenRouter model ID") },
                                            singleLine = true,
                                            textStyle = RecallTypography.caption.copy(
                                                fontFamily = FontFamily.Monospace,
                                                color = palette.textPrimary,
                                            ),
                                            shape = RoundedCornerShape(RecallRadii.control),
                                            modifier = Modifier.weight(1f),
                                        )
                                        val modelChanged = customModelDraft.trim().isNotEmpty() &&
                                            customModelDraft.trim() != activeModelId
                                        if (modelChanged) {
                                            TextButton(
                                                onClick = {
                                                    val nextModel = customModelDraft.trim()
                                                    scope.launch {
                                                        settingsRepository.updateSettings { current ->
                                                            if (isAnthropic) {
                                                                current.copy(anthropicModel = nextModel)
                                                            } else {
                                                                current.copy(openRouterModel = nextModel)
                                                            }
                                                        }
                                                        hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                                        snackbarHostState.showSnackbar("AI model updated.")
                                                    }
                                                },
                                            ) {
                                                Text("Apply", color = palette.accent, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Active LLM API key
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "$providerLabel key",
                                            style = RecallTypography.cardTitle,
                                            color = palette.textPrimary,
                                        )
                                    }

                                    if (hasStoredActiveKey && maskedActiveKey != null) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(RecallRadii.small))
                                                .background(palette.learning.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                                                .padding(horizontal = RecallSpacing.s, vertical = RecallSpacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Personal key active",
                                                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.learning,
                                                )
                                                Text(
                                                    text = maskedActiveKey,
                                                    style = RecallTypography.caption.copy(fontFamily = FontFamily.Monospace),
                                                    color = palette.textSecondary,
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        runCatching {
                                                            secureKeyStore.removeSecret(activeKeyStoreId)
                                                        }.onSuccess {
                                                            apiKeyDraft = ""
                                                            refreshAiState()
                                                            hapticsService?.notify(HapticsService.Notify.WARNING)
                                                            snackbarHostState.showSnackbar("$providerLabel key removed.")
                                                        }.onFailure {
                                                            snackbarHostState.showSnackbar("Couldn't remove saved key.")
                                                        }
                                                    }
                                                },
                                            ) {
                                                Text("Clear", color = palette.error)
                                            }
                                        }
                                    } else {
                                        val isBundledReady = quotaStatus?.isConfigured == true
                                        Text(
                                            text = if (isBundledReady) {
                                                "Ready — using device local key. Paste your own key below to override."
                                            } else {
                                                "Add your $providerLabel key to enable AI card generation & editing."
                                            },
                                            style = RecallTypography.caption,
                                            color = if (isBundledReady) palette.learning else palette.textSecondary,
                                        )
                                    }

                                    OutlinedTextField(
                                        value = apiKeyDraft,
                                        onValueChange = { apiKeyDraft = it },
                                        placeholder = {
                                            Text(
                                                text = if (hasStoredActiveKey) "Paste new key to replace" else keyHint,
                                                color = palette.textTertiary,
                                            )
                                        },
                                        singleLine = true,
                                        visualTransformation = if (showApiKeyDraft) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        textStyle = RecallTypography.body.copy(
                                            fontFamily = FontFamily.Monospace,
                                            color = palette.textPrimary,
                                        ),
                                        trailingIcon = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = {
                                                        val pasted = readClipboardText(context)?.trim().orEmpty()
                                                        if (pasted.isNotEmpty()) {
                                                            apiKeyDraft = pasted
                                                            hapticsService?.selection()
                                                        }
                                                    },
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentPaste,
                                                        contentDescription = "Paste API key",
                                                        tint = palette.textSecondary,
                                                    )
                                                }
                                                IconButton(onClick = { showApiKeyDraft = !showApiKeyDraft }) {
                                                    Icon(
                                                        imageVector = if (showApiKeyDraft) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = if (showApiKeyDraft) "Hide key" else "Show key",
                                                        tint = palette.textSecondary,
                                                    )
                                                }
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            autoCorrectEnabled = false,
                                            imeAction = ImeAction.Done,
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                val trimmed = apiKeyDraft.trim()
                                                if (trimmed.isNotEmpty()) {
                                                    scope.launch {
                                                        runCatching {
                                                            secureKeyStore.putSecret(activeKeyStoreId, trimmed)
                                                        }.onSuccess {
                                                            apiKeyDraft = ""
                                                            showApiKeyDraft = false
                                                            refreshAiState()
                                                            hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                                            snackbarHostState.showSnackbar("$providerLabel key saved in Keystore.")
                                                        }.onFailure {
                                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                                            snackbarHostState.showSnackbar("Couldn't save key to Android Keystore.")
                                                        }
                                                    }
                                                }
                                            },
                                        ),
                                        shape = RoundedCornerShape(RecallRadii.control),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = palette.accent,
                                            unfocusedBorderColor = palette.separator,
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clickable(role = Role.Button) {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(keyConsoleUrl)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    runCatching { context.startActivity(intent) }
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = keyConsoleLabel,
                                                style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                                color = palette.accent,
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                tint = palette.accent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }

                                        if (apiKeyDraft.trim().isNotEmpty()) {
                                            LiquidGlassPill(
                                                tint = palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f),
                                                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = 6.dp),
                                                onClick = {
                                                    val trimmed = apiKeyDraft.trim()
                                                    scope.launch {
                                                        runCatching {
                                                            secureKeyStore.putSecret(activeKeyStoreId, trimmed)
                                                        }.onSuccess {
                                                            apiKeyDraft = ""
                                                            showApiKeyDraft = false
                                                            refreshAiState()
                                                            hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                                            snackbarHostState.showSnackbar("$providerLabel key saved in Keystore.")
                                                        }.onFailure {
                                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                                            snackbarHostState.showSnackbar("Couldn't save key to Android Keystore.")
                                                        }
                                                    }
                                                },
                                            ) {
                                                Text(
                                                    text = "Save key",
                                                    style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                                    color = palette.accent,
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Voice Dictation (Deepgram Nova-3 / Spokenly parity)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Mic,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Voice Dictation (Spokenly)",
                                            style = RecallTypography.cardTitle,
                                            color = palette.textPrimary,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                                    ) {
                                        TranscriptionProvider.entries.forEach { txProvider ->
                                            val selected = settings.transcriptionProvider == txProvider
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) {
                                                            palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                                                        } else {
                                                            palette.surfaceElevated.copy(alpha = 0.65f)
                                                        },
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (selected) palette.accent else palette.separator,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable(role = Role.Button) {
                                                        hapticsService?.selection()
                                                        scope.launch {
                                                            settingsRepository.updateSettings {
                                                                it.copy(transcriptionProvider = txProvider)
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = RecallSpacing.s, vertical = 7.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = if (txProvider == TranscriptionProvider.DEEPGRAM) {
                                                        "Deepgram Nova-3"
                                                    } else {
                                                        "OpenRouter Whisper"
                                                    },
                                                    style = RecallTypography.caption.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    ),
                                                    color = if (selected) palette.accent else palette.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    if (settings.transcriptionProvider == TranscriptionProvider.DEEPGRAM) {
                                        if (hasStoredDeepgramKey && maskedDeepgramKey != null) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(RecallRadii.small))
                                                    .background(palette.learning.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
                                                    .padding(horizontal = RecallSpacing.s, vertical = RecallSpacing.xs),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Deepgram key active (Nova-3)",
                                                        style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                                        color = palette.learning,
                                                    )
                                                    Text(
                                                        text = maskedDeepgramKey.orEmpty(),
                                                        style = RecallTypography.caption.copy(fontFamily = FontFamily.Monospace),
                                                        color = palette.textSecondary,
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        scope.launch {
                                                            runCatching {
                                                                secureKeyStore.removeSecret(SecureKeyStore.KEY_DEEPGRAM_API_KEY)
                                                            }.onSuccess {
                                                                deepgramKeyDraft = ""
                                                                refreshAiState()
                                                                snackbarHostState.showSnackbar("Deepgram key removed.")
                                                            }
                                                        }
                                                    },
                                                ) {
                                                    Text("Clear", color = palette.error)
                                                }
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = deepgramKeyDraft,
                                                onValueChange = { deepgramKeyDraft = it },
                                                placeholder = {
                                                    Text(
                                                        text = "Optional Deepgram API key (auto-detect RU/EN/SR)",
                                                        color = palette.textTertiary,
                                                    )
                                                },
                                                singleLine = true,
                                                visualTransformation = if (showDeepgramKeyDraft) {
                                                    VisualTransformation.None
                                                } else {
                                                    PasswordVisualTransformation()
                                                },
                                                textStyle = RecallTypography.caption.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    color = palette.textPrimary,
                                                ),
                                                trailingIcon = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        if (deepgramKeyDraft.trim().isNotEmpty()) {
                                                            TextButton(
                                                                onClick = {
                                                                    val trimmed = deepgramKeyDraft.trim()
                                                                    scope.launch {
                                                                        runCatching {
                                                                            secureKeyStore.putSecret(
                                                                                SecureKeyStore.KEY_DEEPGRAM_API_KEY,
                                                                                trimmed,
                                                                            )
                                                                        }.onSuccess {
                                                                            deepgramKeyDraft = ""
                                                                            refreshAiState()
                                                                            hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                                                            snackbarHostState.showSnackbar("Deepgram key saved.")
                                                                        }
                                                                    }
                                                                },
                                                            ) {
                                                                Text("Save", color = palette.accent, fontWeight = FontWeight.SemiBold)
                                                            }
                                                        }
                                                        IconButton(onClick = { showDeepgramKeyDraft = !showDeepgramKeyDraft }) {
                                                            Icon(
                                                                imageVector = if (showDeepgramKeyDraft) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                                contentDescription = null,
                                                                tint = palette.textSecondary,
                                                            )
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(RecallRadii.control),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }

                                    Text(
                                        text = "All API keys are hardware-encrypted in Android Keystore, never logged, and never included in exported decks.",
                                        style = RecallTypography.caption2,
                                        color = palette.textTertiary,
                                    )

                                    // Live Weekly AI Quota Usage Bar
                                    if (quotaStatus != null || weeklyUsage != null) {
                                        HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                        WeeklyAIQuotaCard(
                                            quota = quotaStatus,
                                            usage = weeklyUsage,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. STUDY & REMINDERS
                    item(key = "section_study") {
                        SettingsSectionBlock(title = "STUDY & REMINDERS") {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs)) {
                                    // Daily Reminder toggle
                                    SettingsToggleRow(
                                        title = "Daily study reminder",
                                        subtitle = "Receive a notification to study cards",
                                        icon = if (settings.dailyReminderEnabled) {
                                            Icons.Rounded.NotificationsActive
                                        } else {
                                            Icons.Rounded.NotificationsOff
                                        },
                                        checked = settings.dailyReminderEnabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                if (enabled) {
                                                    val authState = runCatching { reminderService.authorizationState() }
                                                        .getOrDefault(ReminderService.AuthorizationState.AUTHORIZED)
                                                    if (authState == ReminderService.AuthorizationState.DENIED) {
                                                        hapticsService?.notify(HapticsService.Notify.WARNING)
                                                        showingNotificationsDenied = true
                                                    } else {
                                                        runCatching {
                                                            reminderService.scheduleDailyReminder(
                                                                hour = settings.reminderHour,
                                                                minute = settings.reminderMinute,
                                                            )
                                                            settingsRepository.updateSettings {
                                                                it.copy(dailyReminderEnabled = true)
                                                            }
                                                        }.onSuccess {
                                                            hapticsService?.selection()
                                                        }.onFailure { err ->
                                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                                            snackbarHostState.showSnackbar(
                                                                err.message ?: "Couldn't schedule reminder.",
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    runCatching {
                                                        reminderService.cancelDailyReminder()
                                                        settingsRepository.updateSettings {
                                                            it.copy(dailyReminderEnabled = false)
                                                        }
                                                    }.onSuccess {
                                                        hapticsService?.selection()
                                                    }
                                                }
                                            }
                                        },
                                    )

                                    AnimatedVisibility(visible = settings.dailyReminderEnabled) {
                                        Column {
                                            HorizontalDivider(
                                                color = palette.separator,
                                                thickness = 1.dp,
                                                modifier = Modifier.padding(vertical = RecallSpacing.xs),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(role = Role.Button) {
                                                        hapticsService?.selection()
                                                        showingTimePicker = true
                                                    },
                                            ) {
                                                SettingsNavRow(
                                                    title = "Every day at",
                                                    icon = Icons.Rounded.Schedule,
                                                    value = formattedReminderTime,
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Default scheduler picker
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) {
                                                hapticsService?.selection()
                                                showingSchedulerSheet = true
                                            },
                                    ) {
                                        SettingsNavRow(
                                            title = "Default algorithm",
                                            icon = Icons.Rounded.Tune,
                                            value = defaultSchedulerTitle,
                                        )
                                    }

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Haptics toggle
                                    SettingsToggleRow(
                                        title = "Haptic feedback",
                                        subtitle = "Tactile pulse on card flips and ratings",
                                        icon = Icons.Rounded.Vibration,
                                        checked = settings.hapticsEnabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                hapticsService?.isEnabled = enabled
                                                if (enabled) hapticsService?.selection()
                                                settingsRepository.updateSettings { it.copy(hapticsEnabled = enabled) }
                                            }
                                        },
                                    )

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Auto-play TTS toggle
                                    SettingsToggleRow(
                                        title = "Auto-play pronunciation",
                                        subtitle = "Speak language cards automatically when revealed",
                                        icon = Icons.Rounded.RecordVoiceOver,
                                        checked = settings.ttsAutoPlay,
                                        onCheckedChange = { enabled ->
                                            hapticsService?.selection()
                                            scope.launch {
                                                settingsRepository.updateSettings { it.copy(ttsAutoPlay = enabled) }
                                            }
                                        },
                                    )

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    // Publishing gate toggle
                                    SettingsToggleRow(
                                        title = "Allow publishing my decks",
                                        subtitle = if (authRepository.isRemote) {
                                            "Publishing uploads the selected deck, cards and profile attribution to the community catalog."
                                        } else {
                                            "Published decks stay in your Library on this device. Creating a short deck code is a separate upload."
                                        },
                                        icon = Icons.Rounded.Public,
                                        checked = settings.allowPublishing,
                                        onCheckedChange = { enabled ->
                                            hapticsService?.selection()
                                            scope.launch {
                                                settingsRepository.updateSettings { it.copy(allowPublishing = enabled) }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 5. ABOUT & DATA
                    item(key = "section_about") {
                        SettingsSectionBlock(title = "ABOUT & DATA") {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs)) {
                                    ClickableSettingsRow(
                                        title = "What's new",
                                        icon = Icons.Rounded.Campaign,
                                        onClick = {
                                            hapticsService?.selection()
                                            showingWhatsNew = true
                                        },
                                    )
                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                    ClickableSettingsRow(
                                        title = "Help center",
                                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                                        onClick = {
                                            hapticsService?.selection()
                                            activeLegalDoc = LegalDocumentKind.HELP
                                        },
                                    )
                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                    ClickableSettingsRow(
                                        title = "Privacy policy",
                                        icon = Icons.Rounded.Lock,
                                        onClick = {
                                            hapticsService?.selection()
                                            activeLegalDoc = LegalDocumentKind.PRIVACY
                                        },
                                    )
                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                    ClickableSettingsRow(
                                        title = "Terms of use",
                                        icon = Icons.Rounded.Description,
                                        onClick = {
                                            hapticsService?.selection()
                                            activeLegalDoc = LegalDocumentKind.TERMS
                                        },
                                    )
                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                    ClickableSettingsRow(
                                        title = "Open source licenses",
                                        icon = Icons.Rounded.Code,
                                        onClick = {
                                            hapticsService?.selection()
                                            activeLegalDoc = LegalDocumentKind.LICENSES
                                        },
                                    )

                                    if (statsRepository != null) {
                                        HorizontalDivider(color = palette.separator, thickness = 1.dp)
                                        ClickableSettingsRow(
                                            title = if (exportingCsv) "Exporting study history…" else "Export study history CSV",
                                            icon = Icons.Rounded.FileDownload,
                                            onClick = {
                                                if (exportingCsv) return@ClickableSettingsRow
                                                exportingCsv = true
                                                scope.launch {
                                                    runCatching { statsRepository.exportReviewLogsCsv() }
                                                        .onSuccess { csv ->
                                                            hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                                            if (onShareExportCsv != null) {
                                                                onShareExportCsv(csv)
                                                            } else {
                                                                launchCsvShareSheet(context, csv)
                                                            }
                                                        }
                                                        .onFailure { err ->
                                                            hapticsService?.notify(HapticsService.Notify.ERROR)
                                                            snackbarHostState.showSnackbar(
                                                                err.message ?: "Couldn't export study history.",
                                                            )
                                                        }
                                                    exportingCsv = false
                                                }
                                            },
                                        )
                                    }

                                    HorizontalDivider(color = palette.separator, thickness = 1.dp)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) {
                                                hapticsService?.notify(HapticsService.Notify.WARNING)
                                                showingEraseConfirm = true
                                            }
                                            .padding(vertical = RecallSpacing.s),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteForever,
                                            contentDescription = null,
                                            tint = palette.error,
                                            modifier = Modifier.size(21.dp),
                                        )
                                        Text(
                                            text = "Erase local data",
                                            style = RecallTypography.body.copy(fontWeight = FontWeight.Medium),
                                            color = palette.error,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. VERSION FOOTER
                    item(key = "version_footer") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "Recall Android · Version $appVersion ($buildNumber)",
                                style = RecallTypography.caption,
                                color = palette.textTertiary,
                            )
                            TextButton(
                                onClick = {
                                    val diagnostics = "Recall Android $appVersion ($buildNumber) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                                    copyToClipboard(context, "Recall diagnostics", diagnostics)
                                    hapticsService?.selection()
                                    scope.launch {
                                        copiedDiagnostics = true
                                        delay(1600L)
                                        copiedDiagnostics = false
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (copiedDiagnostics) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (copiedDiagnostics) "Copied" else "Copy diagnostics",
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = screenInsets.floatingBottom,
                        start = screenInsets.start,
                        end = screenInsets.end,
                    ),
            )
        }
    }

    // Profile Sheet
    if (showingProfileSheet && activeUser != null) {
        ProfileSheet(
            profile = activeUser,
            authRepository = authRepository,
            hapticsService = hapticsService,
            onProfileUpdated = { updated -> profileOverride = updated },
            onDismiss = { showingProfileSheet = false },
        )
    }

    // Sign In Sheet
    if (showingSignInSheet) {
        SignInSheet(
            authRepository = authRepository,
            hapticsService = hapticsService,
            onSignedIn = { signedIn -> profileOverride = signedIn },
            onDismiss = { showingSignInSheet = false },
        )
    }

    // Appearance Sheet
    if (showingAppearanceSheet) {
        AppearanceSheet(
            settings = settings,
            onSelectThemeMode = { mode ->
                hapticsService?.selection()
                scope.launch {
                    settingsRepository.updateSettings { it.copy(themeMode = mode) }
                }
            },
            onToggleDynamicColor = { enabled ->
                hapticsService?.selection()
                scope.launch {
                    settingsRepository.updateSettings { it.copy(useDynamicColor = enabled) }
                }
            },
            onDismiss = { showingAppearanceSheet = false },
        )
    }

    // Default Scheduler Picker Sheet
    if (showingSchedulerSheet) {
        DefaultSchedulerPickerSheet(
            selectedId = settings.defaultSchedulerId,
            onSelect = { preset ->
                hapticsService?.selection()
                showingSchedulerSheet = false
                scope.launch {
                    settingsRepository.updateSettings { it.copy(defaultSchedulerId = preset.id) }
                }
            },
            onDismiss = { showingSchedulerSheet = false },
        )
    }

    // Material 3 TimePicker Dialog for daily reminder
    if (showingTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = settings.reminderHour,
            initialMinute = settings.reminderMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showingTimePicker = false },
            title = { Text("Daily reminder time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hour = timePickerState.hour
                        val minute = timePickerState.minute
                        showingTimePicker = false
                        scope.launch {
                            runCatching {
                                reminderService.scheduleDailyReminder(hour = hour, minute = minute)
                                settingsRepository.updateSettings {
                                    it.copy(reminderHour = hour, reminderMinute = minute)
                                }
                            }.onSuccess {
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                            }.onFailure { err ->
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                snackbarHostState.showSnackbar(err.message ?: "Couldn't update reminder time.")
                            }
                        }
                    },
                ) {
                    Text("Save", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showingTimePicker = false }) { Text("Cancel") }
            },
        )
    }

    // Notifications Denied Dialog
    if (showingNotificationsDenied) {
        AlertDialog(
            onDismissRequest = { showingNotificationsDenied = false },
            title = { Text("Notifications are disabled") },
            text = {
                Text("Allow notifications for Recall in Android Settings to receive a daily study reminder.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showingNotificationsDenied = false
                        openAppNotificationSettings(context)
                    },
                ) {
                    Text("Open Settings", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showingNotificationsDenied = false }) { Text("Cancel") }
            },
        )
    }

    // What's New Sheet
    if (showingWhatsNew) {
        WhatsNewSheet(
            appVersion = appVersion,
            onDismiss = { showingWhatsNew = false },
        )
    }

    // Legal Document Sheet (Privacy / Terms / Help / Open Source Licenses)
    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            kind = doc,
            onDismiss = { activeLegalDoc = null },
        )
    }

    // Erase Local Data Confirmation Dialog
    if (showingEraseConfirm) {
        AlertDialog(
            onDismissRequest = { showingEraseConfirm = false },
            title = { Text("Erase local data?") },
            text = {
                Text(
                    "This removes all decks, cards, study history, settings, the local profile, saved API keys and saved account session from this device. It does not delete exported files, backups or a cloud account.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showingEraseConfirm = false
                        scope.launch {
                            runCatching {
                                reminderService.cancelDailyReminder()
                                secureKeyStore.clearAll()
                                runCatching { authRepository.signOut() }
                                settingsRepository.eraseAllStudyData()
                            }.onSuccess {
                                apiKeyDraft = ""
                                profileOverride = null
                                refreshAiState()
                                hapticsService?.notify(HapticsService.Notify.WARNING)
                                onDataErased()
                                showingEraseSuccess = true
                            }.onFailure { err ->
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                snackbarHostState.showSnackbar(
                                    err.message ?: "Couldn't finish erasing all local data.",
                                )
                            }
                        }
                    },
                ) {
                    Text("Erase from this device", color = palette.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showingEraseConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showingEraseSuccess) {
        AlertDialog(
            onDismissRequest = { showingEraseSuccess = false },
            title = { Text("Local data erased") },
            text = {
                Text("Recall decks, study history, settings, saved keys and the saved account session were removed from this device.")
            },
            confirmButton = {
                TextButton(onClick = { showingEraseSuccess = false }) {
                    Text("OK", color = palette.accent)
                }
            },
        )
    }
}

@Composable
private fun WeeklyAIQuotaCard(
    quota: AIQuotaStatus?,
    usage: AIUsageSummary?,
) {
    val palette = LocalRecallColors.current
    val genUsed = quota?.weeklyGenerationRequests ?: usage?.generationRequests ?: 0
    val genLimit = quota?.weeklyGenerationLimit
    val dictationMinutesUsed = ((quota?.weeklyTranscriptionSeconds ?: usage?.transcriptionSeconds ?: 0.0) / 60.0)
    val dictationLimitMinutes = quota?.weeklyTranscriptionLimitSeconds?.let { it / 60.0 }
    val tokensUsed = quota?.weeklyTokensUsed ?: usage?.tokensUsed ?: 0

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Weekly AI usage",
                style = RecallTypography.subheadline,
                color = palette.textPrimary,
            )
            if (tokensUsed > 0) {
                Text(
                    text = "${formatCompactCount(tokensUsed)} tokens",
                    style = RecallTypography.caption2,
                    color = palette.textTertiary,
                )
            }
        }

        // Card generations progress bar
        QuotaMeterRow(
            icon = Icons.Rounded.AutoAwesome,
            label = "Card generations",
            valueLabel = if (genLimit != null && genLimit > 0) {
                "$genUsed / $genLimit"
            } else {
                "$genUsed used (unlimited)"
            },
            progress = if (genLimit != null && genLimit > 0) {
                (genUsed.toFloat() / genLimit.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            showBar = genLimit != null && genLimit > 0,
            isExceeded = quota?.isGenerationQuotaExceeded == true,
        )

        // Voice dictation minutes progress bar
        QuotaMeterRow(
            icon = Icons.Rounded.Mic,
            label = "Voice dictation",
            valueLabel = if (dictationLimitMinutes != null && dictationLimitMinutes > 0.0) {
                String.format(Locale.US, "%.1f / %.0f min", dictationMinutesUsed, dictationLimitMinutes)
            } else {
                String.format(Locale.US, "%.1f min used", dictationMinutesUsed)
            },
            progress = if (dictationLimitMinutes != null && dictationLimitMinutes > 0.0) {
                (dictationMinutesUsed / dictationLimitMinutes).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            },
            showBar = dictationLimitMinutes != null && dictationLimitMinutes > 0.0,
            isExceeded = quota?.isTranscriptionQuotaExceeded == true,
        )
    }
}

@Composable
private fun QuotaMeterRow(
    icon: ImageVector,
    label: String,
    valueLabel: String,
    progress: Float,
    showBar: Boolean,
    isExceeded: Boolean,
) {
    val palette = LocalRecallColors.current
    val tint = if (isExceeded) palette.error else palette.accent
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = RecallTypography.caption,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueLabel,
                style = RecallTypography.caption.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isExceeded) palette.error else palette.textPrimary,
            )
        }
        if (showBar) {
            LinearProgressIndicator(
                progress = { progress },
                color = tint,
                trackColor = palette.surfaceElevated,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefaultSchedulerPickerSheet(
    selectedId: SchedulerIdentifier,
    onSelect: (LearningAlgorithmPreset) -> Unit,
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
                title = "Default algorithm",
                onDismiss = onDismiss,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            ) {
                LearningAlgorithmCatalog.all.forEach { preset ->
                    val isSelected = preset.id == selectedId
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = if (isSelected) palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f) else null,
                        onClick = { onSelect(preset) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = preset.title,
                                    style = RecallTypography.cardTitle,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = preset.summary,
                                    style = RecallTypography.caption,
                                    color = palette.textSecondary,
                                )
                                preset.recommendedNewCardsPerDay?.let { limit ->
                                    Text(
                                        text = LearningAlgorithmPreset.recommendedLimitText(limit),
                                        style = RecallTypography.caption2,
                                        color = palette.accent,
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}

@Composable
private fun SettingsSectionBlock(
    title: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Text(
            text = title,
            style = RecallTypography.caption2.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp,
            ),
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = RecallSpacing.xs),
        )
        content()
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    icon: ImageVector,
    value: String? = null,
) {
    val palette = LocalRecallColors.current
    // The folded cover screen cannot fit a long title and its value on one line without
    // clipping one of them ("Theme & Dynamic…"), so the value drops beneath the title there.
    val stackValue = value != null && rememberRecallWindowSize().isCompactCover
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = RecallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier.size(21.dp),
        )
        if (stackValue) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = RecallTypography.body,
                    color = palette.textPrimary,
                )
                Text(
                    text = value.orEmpty(),
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            // The title is measured first and is never truncated; the value takes what is
            // left and is the one to ellipsize.
            Text(
                text = title,
                style = RecallTypography.body,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = value == null),
            )
            if (value != null) {
                Text(
                    text = value,
                    style = RecallTypography.caption,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ClickableSettingsRow(
    title: String,
    icon: ImageVector,
    value: String? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 2.dp),
    ) {
        SettingsNavRow(title = title, icon = icon, value = value)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalRecallColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = RecallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier.size(21.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = RecallTypography.body,
                color = palette.textPrimary,
            )
            Text(
                text = subtitle,
                style = RecallTypography.caption,
                color = palette.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
            ),
        )
    }
}

private fun maskSecretKey(raw: String): String {
    if (raw.length <= 10) return "••••••••"
    val prefix = raw.take(6)
    val suffix = raw.takeLast(4)
    return "$prefix••••••$suffix"
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fk", count / 1_000.0)
    else -> count.toString()
}

private fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
