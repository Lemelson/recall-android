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
            again = Color(0xFFD42B45),
            hard = Color(0xFFC86A06),
            good = Color(0xFF1277DC),
            easy = Color(0xFF0E9460),
        )

        // Jewel tones tuned for the obsidian canvas: ruby / amber / sapphire / emerald.
        val Dark = RatingColors(
            again = Color(0xFFFF5F74),
            hard = Color(0xFFFFAB45),
            good = Color(0xFF4DB8FF),
            easy = Color(0xFF3ADB93),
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
    // Upper stop of the canvas gradient ([background] is the lower, deeper stop).
    val backgroundTop: Color = background,
    // Hairline that separates glass from the canvas (dark ink on light, faint light on dark).
    val glassEdge: Color = separator,
) {
    companion object {
        /**
         * Light: a cool editorial canvas (#E9EEF5) so bright frosted-white glass reads as a
         * distinct, lifted layer instead of blending into a near-white page.
         */
        val Light = RecallPalette(
            isDark = false,
            background = Color(0xFFE9EEF5),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFE4E9F2),
            separator = Color(0xFF14203A).copy(alpha = 0.11f),
            textPrimary = Color(0xFF0A1020).copy(alpha = 0.94f),
            textSecondary = Color(0xFF18223C).copy(alpha = 0.66f),
            textTertiary = Color(0xFF18223C).copy(alpha = 0.46f),
            accent = Color(0xFF2563EB),
            onAccent = Color.White,
            success = Color(0xFF0E9460),
            error = Color(0xFFD42B45),
            warning = Color(0xFFC86A06),
            notStudied = Color(0xFF7C869B),
            learning = Color(0xFF0E9460),
            mastered = Color(0xFF2563EB),
            rating = RatingColors.Light,
            glassSurface = Color.White.copy(alpha = 0.84f),
            glassSurfaceElevated = Color.White.copy(alpha = 0.94f),
            glassPillSurface = Color.White.copy(alpha = 0.90f),
            glassSpecularTop = Color.White,
            glassSpecularBottom = Color(0xFF14203A).copy(alpha = 0.10f),
            glassShadow = Color(0xFF1B2B52).copy(alpha = 0.20f),
            auroraPrimary = Color(0xFF3B82F6).copy(alpha = 0.20f),
            auroraSecondary = Color(0xFF8B5CF6).copy(alpha = 0.15f),
            auroraTertiary = Color(0xFF22B8CF).copy(alpha = 0.13f),
            backgroundTop = Color(0xFFEEF2F8),
            glassEdge = Color(0xFF14203A).copy(alpha = 0.10f),
        )

        /**
         * Dark: obsidian / midnight-ink canvas (#0B0E17 → #07090F) with ink-navy glass, a crisp
         * specular rim and saturated jewel accents. No neutral grays, which read as milky.
         */
        val Dark = RecallPalette(
            isDark = true,
            background = Color(0xFF07090F),
            surface = Color(0xFF10141F),
            surfaceElevated = Color(0xFF1A2032),
            separator = Color(0xFFBFCBFF).copy(alpha = 0.10f),
            textPrimary = Color(0xFFF4F6FF).copy(alpha = 0.96f),
            textSecondary = Color(0xFFC9D2F0).copy(alpha = 0.68f),
            textTertiary = Color(0xFFC9D2F0).copy(alpha = 0.44f),
            accent = Color(0xFF5E96FF),
            onAccent = Color.White,
            success = Color(0xFF3ADB93),
            error = Color(0xFFFF6B7D),
            warning = Color(0xFFFFAB45),
            notStudied = Color(0xFF8792AD),
            learning = Color(0xFF3ADB93),
            mastered = Color(0xFF5E96FF),
            rating = RatingColors.Dark,
            glassSurface = Color(0xFF121827).copy(alpha = 0.74f),
            glassSurfaceElevated = Color(0xFF182036).copy(alpha = 0.84f),
            glassPillSurface = Color(0xFF1B2440).copy(alpha = 0.80f),
            glassSpecularTop = Color.White.copy(alpha = 0.34f),
            glassSpecularBottom = Color.White.copy(alpha = 0.05f),
            glassShadow = Color.Black.copy(alpha = 0.62f),
            auroraPrimary = Color(0xFF2456F0).copy(alpha = 0.34f),
            auroraSecondary = Color(0xFF7A3CF0).copy(alpha = 0.24f),
            auroraTertiary = Color(0xFF1B6FD8).copy(alpha = 0.18f),
            backgroundTop = Color(0xFF0B0E17),
            glassEdge = Color(0xFFBFCBFF).copy(alpha = 0.12f),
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
