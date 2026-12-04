package com.recall.android.designsystem.tokens

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/**
 * Appearance preference for Recall Android (mirrors iOS Settings → Appearance).
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * Convenient accessor for Recall design tokens inside any `@Composable` function.
 */
object RecallThemeTokens {
    val colors: RecallPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalRecallColors.current

    val spacing: RecallSpacing = RecallSpacing
    val radii: RecallRadii = RecallRadii
    val typography: RecallTypography = RecallTypography
}

/**
 * Root theme for Recall Android.
 *
 * Provides [LocalRecallColors] (exact 1:1 adaptive Light/Dark tokens from iOS Recall),
 * Material 3 [ColorScheme] with optional Material You Dynamic Color on Android 12+ (API 31+),
 * and [RecallTypography].
 */
@Composable
fun RecallTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val basePalette = if (darkTheme) RecallPalette.Dark else RecallPalette.Light
    val context = LocalContext.current

    val materialColorScheme: ColorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        basePalette.toMaterialColorScheme()
    }

    // When Material You dynamic color is enabled, harmonize accent & aurora tint with system palette
    // while keeping Recall's crisp semantic colors (mastered/learning/rating/error) intact.
    val resolvedPalette = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        basePalette.copy(
            accent = materialColorScheme.primary,
            onAccent = materialColorScheme.onPrimary,
            auroraPrimary = materialColorScheme.primary.copy(alpha = basePalette.auroraPrimary.alpha),
            auroraSecondary = materialColorScheme.tertiary.copy(alpha = basePalette.auroraSecondary.alpha),
        )
    } else {
        basePalette
    }

    CompositionLocalProvider(
        LocalRecallColors provides resolvedPalette,
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = RecallTypography.toMaterialTypography(),
            content = content,
        )
    }
}

private fun RecallPalette.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.20f),
        onPrimaryContainer = accent,
        secondary = mastered,
        onSecondary = onAccent,
        tertiary = learning,
        onTertiary = onAccent,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = separator,
        outlineVariant = separator,
        error = error,
        onError = onAccent,
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent.copy(alpha = 0.14f),
        onPrimaryContainer = accent,
        secondary = mastered,
        onSecondary = onAccent,
        tertiary = learning,
        onTertiary = onAccent,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        outline = separator,
        outlineVariant = separator,
        error = error,
        onError = onAccent,
    )
}
