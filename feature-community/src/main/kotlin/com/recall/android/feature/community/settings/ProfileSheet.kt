package com.recall.android.feature.community.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.android.designsystem.components.RecallDestructiveButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSheetHeader
import com.recall.android.designsystem.glass.LiquidGlassCard
import com.recall.android.designsystem.glass.LiquidGlassSheetContainer
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallAvatarPalette
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.designsystem.tokens.parseHexColor
import com.recall.android.domain.model.CredentialsValidator
import com.recall.android.domain.model.ProfileUpdate
import com.recall.android.domain.model.UserProfile
import com.recall.android.domain.repository.AuthRepository
import com.recall.android.domain.repository.HapticsService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val AVATAR_EMOJIS: List<String> = listOf(
    "🦊", "🐼", "🦉", "🐸", "🐙", "🦋", "🐯", "🦄",
    "🐧", "🐢", "🦜", "🐝", "🦁", "🐳", "🦔", "🐨",
    "🌵", "🍄", "🌙", "⚡️", "🔥", "🌊", "🎯", "🚀",
)

/**
 * Modal bottom sheet for editing the learner's profile (display name, emoji avatar picker,
 * [RecallAvatarPalette] color picker, bio, account metadata, sign out, delete account).
 * 1:1 parity with iOS `ProfileView.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileSheet(
    profile: UserProfile,
    authRepository: AuthRepository,
    hapticsService: HapticsService? = null,
    onProfileUpdated: (UserProfile?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var displayName by remember(profile.id) { mutableStateOf(profile.displayName) }
    var avatarEmoji by remember(profile.id) { mutableStateOf(profile.emojiAvatar) }
    var avatarColorHex by remember(profile.id) { mutableStateOf(profile.avatarColorHex) }
    var bio by remember(profile.id) { mutableStateOf(profile.bio.orEmpty()) }

    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDeleteAccount by remember { mutableStateOf(false) }

    val hasChanges = remember(displayName, avatarEmoji, avatarColorHex, bio, profile) {
        displayName.trim() != profile.displayName ||
            avatarEmoji != profile.emojiAvatar ||
            avatarColorHex != profile.avatarColorHex ||
            bio.trim() != profile.bio.orEmpty()
    }

    val joinedText = remember(profile.joinedAtMillis) {
        if (profile.joinedAtMillis > 0L) {
            runCatching {
                Instant.ofEpochMilli(profile.joinedAtMillis)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
            }.getOrNull()
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        modifier = modifier,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = "Profile",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                // Avatar preview
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(parseHexColor(avatarColorHex)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = avatarEmoji, fontSize = 44.sp)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (authRepository.isRemote) Icons.Rounded.Cloud else Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (authRepository.isRemote) {
                            "Cloud account"
                        } else {
                            "Offline profile — stored on this device"
                        },
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                }

                // Name
                ProfileFieldSection(label = "NAME") {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        placeholder = { Text("Display name", color = palette.textTertiary) },
                        singleLine = true,
                        textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                        shape = RoundedCornerShape(RecallRadii.control),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.separator,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Emoji picker
                ProfileFieldSection(label = "AVATAR") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        AVATAR_EMOJIS.forEach { emoji ->
                            val isSelected = avatarEmoji == emoji
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) palette.accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        width = if (isSelected) 2.dp else 0.dp,
                                        color = if (isSelected) palette.accent else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .semantics {
                                        contentDescription = "Avatar $emoji"
                                        selected = isSelected
                                    }
                                    .clickable(role = Role.Button) {
                                        hapticsService?.selection()
                                        avatarEmoji = emoji
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = emoji, fontSize = 23.sp)
                            }
                        }
                    }
                }

                // Color palette picker from RecallAvatarPalette
                ProfileFieldSection(label = "COLOR") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                        verticalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                    ) {
                        RecallAvatarPalette.hexStrings.forEach { hex ->
                            val isSelected = avatarColorHex.equals(hex, ignoreCase = true)
                            val color = parseHexColor(hex)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 0.dp,
                                        color = if (isSelected) Color.White else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .semantics {
                                        contentDescription = "${RecallAvatarPalette.accessibilityName(hex)} avatar color"
                                        selected = isSelected
                                    }
                                    .clickable(role = Role.Button) {
                                        hapticsService?.selection()
                                        avatarColorHex = hex
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Bio
                ProfileFieldSection(label = "BIO") {
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        placeholder = { Text("A line about you (optional)", color = palette.textTertiary) },
                        minLines = 2,
                        maxLines = 4,
                        textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                        shape = RoundedCornerShape(RecallRadii.control),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.separator,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Account metadata
                if (!profile.email.isNullOrBlank() || joinedText != null) {
                    ProfileFieldSection(label = "ACCOUNT") {
                        Column(verticalArrangement = Arrangement.spacedBy(RecallSpacing.s)) {
                            if (!profile.email.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text("Email", style = RecallTypography.body, color = palette.textPrimary)
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = profile.email.orEmpty(),
                                        style = RecallTypography.caption,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                            if (!profile.email.isNullOrBlank() && joinedText != null) {
                                HorizontalDivider(color = palette.separator, thickness = 1.dp)
                            }
                            if (joinedText != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text("Joined", style = RecallTypography.body, color = palette.textPrimary)
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = joinedText,
                                        style = RecallTypography.caption,
                                        color = palette.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                        textAlign = TextAlign.Center,
                    )
                }

                RecallPrimaryButton(
                    text = when {
                        saving -> "Saving…"
                        saved -> "Saved"
                        else -> "Save changes"
                    },
                    icon = Icons.Rounded.Check,
                    tint = if (saved) palette.success else palette.accent,
                    enabled = !saving && !deletingAccount && hasChanges && displayName.isNotBlank(),
                    loading = saving,
                    onClick = {
                        saving = true
                        errorMessage = null
                        scope.launch {
                            val trimmedBio = bio.trim()
                            runCatching {
                                authRepository.updateProfile(
                                    ProfileUpdate(
                                        displayName = displayName.trim(),
                                        emojiAvatar = avatarEmoji,
                                        avatarColorHex = avatarColorHex,
                                        bio = trimmedBio.ifEmpty { null },
                                        clearBio = trimmedBio.isEmpty(),
                                    ),
                                )
                            }.onSuccess { updated ->
                                onProfileUpdated(updated)
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                saved = true
                                saving = false
                                delay(1400L)
                                saved = false
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Couldn't save profile."
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                                saving = false
                            }
                        }
                    },
                )

                RecallDestructiveButton(
                    text = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    enabled = !saving && !deletingAccount,
                    onClick = { confirmSignOut = true },
                )

                RecallDestructiveButton(
                    text = if (deletingAccount) "Deleting account…" else "Delete account",
                    icon = Icons.Rounded.PersonOff,
                    enabled = !saving && !deletingAccount,
                    onClick = { confirmDeleteAccount = true },
                )

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = {
                Text(
                    if (authRepository.isRemote) {
                        "This removes the saved session from this device. Your account and cloud data remain. Decks and progress stored here are not affected."
                    } else {
                        "Your profile stays on this device — signing back in brings it back. Decks and progress are not affected."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        scope.launch {
                            runCatching { authRepository.signOut() }
                                .onSuccess {
                                    hapticsService?.notify(HapticsService.Notify.WARNING)
                                    onProfileUpdated(null)
                                    onDismiss()
                                }
                                .onFailure { err ->
                                    if (authRepository.isRemote) {
                                        onProfileUpdated(null)
                                        onDismiss()
                                    } else {
                                        errorMessage = err.message ?: "Sign out failed."
                                    }
                                }
                        }
                    },
                ) {
                    Text("Sign out", color = palette.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmDeleteAccount) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAccount = false },
            title = {
                Text(if (authRepository.isRemote) "Delete cloud account?" else "Delete offline profile?")
            },
            text = {
                Text(
                    if (authRepository.isRemote) {
                        "This permanently deletes your community account and signs you out. Decks and study progress stored on this device are not deleted."
                    } else {
                        "This permanently deletes the offline profile from this device. Decks and study progress are not deleted."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAccount = false
                        deletingAccount = true
                        errorMessage = null
                        scope.launch {
                            runCatching { authRepository.deleteAccount() }
                                .onSuccess {
                                    hapticsService?.notify(HapticsService.Notify.WARNING)
                                    onProfileUpdated(null)
                                    onDismiss()
                                }
                                .onFailure { err ->
                                    errorMessage = err.message ?: "Couldn't delete account."
                                    hapticsService?.notify(HapticsService.Notify.ERROR)
                                }
                            deletingAccount = false
                        }
                    },
                ) {
                    Text("Delete permanently", color = palette.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAccount = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ProfileFieldSection(
    label: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalRecallColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Text(
            text = label,
            style = RecallTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textTertiary,
        )
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/**
 * Modal sign-in / create-account sheet matching iOS `SignInSheet.swift` 1:1.
 * Validates email & password with [CredentialsValidator] and honestly labels offline profiles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInSheet(
    authRepository: AuthRepository,
    hapticsService: HapticsService? = null,
    onSignedIn: (UserProfile) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var isSignUp by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val emailValid = CredentialsValidator.isValidEmail(email)
    val passwordValid = CredentialsValidator.isValidPassword(password)
    val formValid = emailValid && passwordValid

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        modifier = modifier,
    ) {
        LiquidGlassSheetContainer(showDragHandle = true) {
            RecallSheetHeader(
                title = if (isSignUp) "Create account" else "Sign in",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RecallSpacing.l, vertical = RecallSpacing.m),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
            ) {
                // Mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(false to "Sign in", true to "Create account").forEach { (signUpFlag, title) ->
                        val active = isSignUp == signUpFlag
                        val bg by animateColorAsState(
                            targetValue = if (active) palette.accent else Color.Transparent,
                            label = "AuthModeBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (active) palette.onAccent else palette.textSecondary,
                            label = "AuthModeFg",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(bg)
                                .clickable(role = Role.Tab) {
                                    isSignUp = signUpFlag
                                    errorMessage = null
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = title,
                                style = RecallTypography.subheadline,
                                color = fg,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                    },
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        autoCorrectEnabled = false,
                    ),
                    textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                    shape = RoundedCornerShape(RecallRadii.control),
                    isError = email.isNotEmpty() && !emailValid,
                    supportingText = if (email.isNotEmpty() && !emailValid) {
                        { Text("Enter a valid email address, like name@example.com.") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("Password (min ${CredentialsValidator.MINIMUM_PASSWORD_LENGTH} characters)") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = palette.textSecondary,
                            )
                        }
                    },
                    textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                    shape = RoundedCornerShape(RecallRadii.control),
                    isError = password.isNotEmpty() && !passwordValid,
                    supportingText = if (password.isNotEmpty() && !passwordValid) {
                        { Text("Password needs at least ${CredentialsValidator.MINIMUM_PASSWORD_LENGTH} characters.") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = RecallTypography.caption,
                        color = palette.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                RecallPrimaryButton(
                    text = when {
                        loading -> "One moment…"
                        isSignUp -> "Create account"
                        else -> "Sign in"
                    },
                    enabled = formValid && !loading,
                    loading = loading,
                    onClick = {
                        loading = true
                        errorMessage = null
                        scope.launch {
                            runCatching {
                                if (isSignUp) {
                                    authRepository.signUp(email.trim(), password)
                                } else {
                                    authRepository.signIn(email.trim(), password)
                                }
                            }.onSuccess { user ->
                                hapticsService?.notify(HapticsService.Notify.SUCCESS)
                                onSignedIn(user)
                                onDismiss()
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Authentication failed."
                                hapticsService?.notify(HapticsService.Notify.ERROR)
                            }
                            loading = false
                        }
                    },
                )

                if (!authRepository.isRemote) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Smartphone,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(15.dp),
                        )
                        Text(
                            text = "Offline profile — stored on this device. Your email is saved as a profile label. The password is checked for length only and is not stored or sent.",
                            style = RecallTypography.caption,
                            color = palette.textTertiary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(RecallSpacing.m))
            }
        }
    }
}
