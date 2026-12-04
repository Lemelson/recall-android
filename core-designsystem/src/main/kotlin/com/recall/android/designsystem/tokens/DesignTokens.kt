package com.recall.android.designsystem.tokens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 8dp grid spacing tokens — 1:1 parity with iOS `DS.Spacing`.
 */
object RecallSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val s: Dp = 12.dp
    val m: Dp = 16.dp
    val l: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

/**
 * Corner radius tokens — 1:1 parity with iOS `DS.Radius`, plus full pill radius.
 */
object RecallRadii {
    val small: Dp = 12.dp
    val control: Dp = 16.dp
    val card: Dp = 20.dp
    val sheet: Dp = 28.dp
    val pill: Dp = 999.dp
}

/**
 * Spring physics tokens matching iOS `DS.Motion`.
 */
object RecallMotion {
    fun <T> standardSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 320f,
    )

    fun <T> snappySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 500f,
    )

    fun <T> revealSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 260f,
    )

    fun <T> tactilePressSpring(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )
}

/**
 * Adaptive rating colors for FSRS/SM-2 study buttons and review breakdown charts.
 * Exact 1:1 sRGB values from iOS `DesignTokens.swift` (`Rating.color`).
 *
 * Note: In iOS Recall, `again` is red, `hard` is orange/amber, `good` is sky blue,
 * and `easy` is emerald green.
 */
@Immutable
data class RatingColors(
    val again: Color,
    val hard: Color,
    val good: Color,
    val easy: Color,
) {
    companion object {
        val Light = RatingColors(
            again = Color(red = 0.83f, green = 0.24f, blue = 0.27f),
            hard = Color(red = 0.85f, green = 0.48f, blue = 0.09f),
            good = Color(red = 0.12f, green = 0.55f, blue = 0.82f),
            easy = Color(red = 0.15f, green = 0.60f, blue = 0.34f),
        )

        val Dark = RatingColors(
            again = Color(red = 0.94f, green = 0.36f, blue = 0.38f),
            hard = Color(red = 0.96f, green = 0.62f, blue = 0.26f),
            good = Color(red = 0.30f, green = 0.72f, blue = 0.95f),
            easy = Color(red = 0.30f, green = 0.80f, blue = 0.50f),
        )
    }
}

/**
 * Semantic color palette for Recall Android, mirroring iOS `DesignTokens.swift` 1:1
 * and extending it with Liquid Glass surface, specular rim, and ambient aurora tokens.
 */
@Immutable
data class RecallPalette(
    val isDark: Boolean,
    // Core surfaces & borders (1:1 iOS DesignTokens.swift)
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val separator: Color,
    // Text hierarchy (1:1 iOS DesignTokens.swift)
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    // Brand accent & feedback (1:1 iOS DesignTokens.swift)
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val error: Color,
    val warning: Color,
    // Card learning state buckets (1:1 iOS DesignTokens.swift)
    val notStudied: Color,
    val learning: Color,
    val mastered: Color,
    // Rating button colors
    val rating: RatingColors,
    // Liquid Glass surface & optical tokens
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassPillSurface: Color,
    val glassSpecularTop: Color,
    val glassSpecularBottom: Color,
    val glassShadow: Color,
    // Subtle ambient mesh gradient orbs behind glass layers
    val auroraPrimary: Color,
    val auroraSecondary: Color,
    val auroraTertiary: Color,
) {
    companion object {
        val Light = RecallPalette(
            isDark = false,
            background = Color(red = 0.958f, green = 0.960f, blue = 0.972f),
            surface = Color.White,
            surfaceElevated = Color(red = 0.922f, green = 0.928f, blue = 0.945f),
            separator = Color.Black.copy(alpha = 0.10f),
            textPrimary = Color.Black.copy(alpha = 0.88f),
            textSecondary = Color.Black.copy(alpha = 0.55f),
            textTertiary = Color.Black.copy(alpha = 0.36f),
            accent = Color(red = 0.180f, green = 0.460f, blue = 0.960f),
            onAccent = Color.White,
            success = Color(red = 0.13f, green = 0.62f, blue = 0.29f),
            error = Color(red = 0.86f, green = 0.20f, blue = 0.20f),
            warning = Color(red = 0.85f, green = 0.48f, blue = 0.09f),
            notStudied = Color(red = 0.50f, green = 0.51f, blue = 0.55f),
            learning = Color(red = 0.13f, green = 0.62f, blue = 0.29f),
            mastered = Color(red = 0.13f, green = 0.44f, blue = 0.92f),
            rating = RatingColors.Light,
            glassSurface = Color.White.copy(alpha = 0.66f),
            glassSurfaceElevated = Color.White.copy(alpha = 0.80f),
            glassPillSurface = Color.White.copy(alpha = 0.72f),
            glassSpecularTop = Color.White.copy(alpha = 0.92f),
            glassSpecularBottom = Color(red = 0.12f, green = 0.16f, blue = 0.28f).copy(alpha = 0.10f),
            glassShadow = Color(red = 0.10f, green = 0.15f, blue = 0.30f).copy(alpha = 0.10f),
            auroraPrimary = Color(red = 0.24f, green = 0.54f, blue = 0.98f).copy(alpha = 0.14f),
            auroraSecondary = Color(red = 0.48f, green = 0.36f, blue = 0.96f).copy(alpha = 0.10f),
            auroraTertiary = Color(red = 0.14f, green = 0.74f, blue = 0.66f).copy(alpha = 0.09f),
        )

        val Dark = RecallPalette(
            isDark = true,
            background = Color(red = 0.043f, green = 0.047f, blue = 0.055f),
            surface = Color(red = 0.106f, green = 0.110f, blue = 0.125f),
            surfaceElevated = Color(red = 0.149f, green = 0.153f, blue = 0.169f),
            separator = Color.White.copy(alpha = 0.08f),
            textPrimary = Color.White.copy(alpha = 0.95f),
            textSecondary = Color.White.copy(alpha = 0.58f),
            textTertiary = Color.White.copy(alpha = 0.38f),
            accent = Color(red = 0.380f, green = 0.620f, blue = 1.000f),
            onAccent = Color.White,
            success = Color(red = 0.30f, green = 0.80f, blue = 0.42f),
            error = Color(red = 1.00f, green = 0.42f, blue = 0.42f),
            warning = Color(red = 0.96f, green = 0.62f, blue = 0.26f),
            notStudied = Color(red = 0.56f, green = 0.57f, blue = 0.60f),
            learning = Color(red = 0.30f, green = 0.80f, blue = 0.42f),
            mastered = Color(red = 0.32f, green = 0.60f, blue = 1.00f),
            rating = RatingColors.Dark,
            glassSurface = Color(red = 0.13f, green = 0.14f, blue = 0.18f).copy(alpha = 0.62f),
            glassSurfaceElevated = Color(red = 0.18f, green = 0.19f, blue = 0.24f).copy(alpha = 0.74f),
            glassPillSurface = Color(red = 0.16f, green = 0.17f, blue = 0.22f).copy(alpha = 0.70f),
            glassSpecularTop = Color.White.copy(alpha = 0.28f),
            glassSpecularBottom = Color.White.copy(alpha = 0.06f),
            glassShadow = Color.Black.copy(alpha = 0.50f),
            auroraPrimary = Color(red = 0.24f, green = 0.48f, blue = 0.98f).copy(alpha = 0.22f),
            auroraSecondary = Color(red = 0.54f, green = 0.28f, blue = 0.92f).copy(alpha = 0.16f),
            auroraTertiary = Color(red = 0.10f, green = 0.66f, blue = 0.58f).copy(alpha = 0.13f),
        )
    }
}

/**
 * CompositionLocal providing the active [RecallPalette].
 */
val LocalRecallColors = staticCompositionLocalOf<RecallPalette> { RecallPalette.Dark }

/**
 * Curated deck & profile accent colors matching iOS `DSAvatarPalette`.
 */
object DeckAccentColors {
    val Blue: Color = colorFromHex(0x2E75F5)
    val Pink: Color = colorFromHex(0xE8537A)
    val Green: Color = colorFromHex(0x2ECC71)
    val Purple: Color = colorFromHex(0xB14CE0)
    val Teal: Color = colorFromHex(0x1FA2A6)
    val Amber: Color = colorFromHex(0xF5A623)
    val Indigo: Color = colorFromHex(0x6C5CE7)
    val Terracotta: Color = colorFromHex(0xE17055)

    val all: List<Color> = listOf(Blue, Pink, Green, Purple, Teal, Amber, Indigo, Terracotta)

    val hexStrings: List<String> = RecallAvatarPalette.hexStrings

    fun forIndex(index: Int): Color = all[index.floorMod(all.size)]

    fun forKey(key: String): Color {
        val hash = key.fold(0) { acc, ch -> (acc * 31 + ch.code) }
        return forIndex(hash)
    }

    private fun Int.floorMod(mod: Int): Int = ((this % mod) + mod) % mod
}

/**
 * Typography scale matching iOS `DesignTokens.swift` (`Font.ds*`) — scales with Android font scale.
 */
@Immutable
object RecallTypography {
    val bigNumber = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 64.sp,
        lineHeight = 70.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum",
    )

    val statNumber = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )

    val screenTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    )

    val sectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    )

    val cardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )

    val button = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )

    val body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )

    val callout = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )

    val subheadline = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    val caption2 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    )

    fun toMaterialTypography(): Typography = Typography(
        displayLarge = bigNumber,
        headlineLarge = screenTitle,
        headlineSmall = sectionTitle,
        titleLarge = sectionTitle,
        titleMedium = cardTitle,
        titleSmall = subheadline,
        bodyLarge = body,
        bodyMedium = callout,
        bodySmall = caption,
        labelLarge = button,
        labelMedium = caption,
        labelSmall = caption2,
    )
}
