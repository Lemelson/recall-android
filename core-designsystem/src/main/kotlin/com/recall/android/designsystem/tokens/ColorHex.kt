package com.recall.android.designsystem.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Default Recall accent color (`#2E75F5`), used as safe fallback when parsing malformed hex strings.
 */
internal const val DEFAULT_ACCENT_HEX_INT: Long = 0xFF2E75F5L

/**
 * Creates a Compose [Color] from a 24-bit RGB integer (`0xRRGGBB`), matching iOS `Color(dsHex:)`.
 */
fun colorFromHex(rgb: Long): Color {
    val red = ((rgb shr 16) and 0xFF).toInt()
    val green = ((rgb shr 8) and 0xFF).toInt()
    val blue = (rgb and 0xFF).toInt()
    return Color(red = red, green = green, blue = blue, alpha = 0xFF)
}

/**
 * Creates a Compose [Color] from an unsigned 24-bit RGB value (`0xRRGGBBu`).
 */
fun colorFromHex(rgb: UInt): Color = colorFromHex(rgb.toLong())

/**
 * Parses `#RRGGBB`, `RRGGBB`, `#AARRGGBB`, or `AARRGGBB` into a [Color].
 * Never throws: returns [fallback] (Recall accent blue by default) for invalid inputs,
 * matching iOS `Color(dsHexString:)`.
 */
fun parseHexColor(
    hex: String,
    fallback: Color = Color(DEFAULT_ACCENT_HEX_INT),
): Color {
    val cleaned = hex.trim().removePrefix("#")
    val parsed = cleaned.toLongOrNull(16) ?: return fallback
    return when (cleaned.length) {
        6 -> colorFromHex(parsed)
        8 -> Color(
            alpha = ((parsed shr 24) and 0xFF).toInt(),
            red = ((parsed shr 16) and 0xFF).toInt(),
            green = ((parsed shr 8) and 0xFF).toInt(),
            blue = (parsed and 0xFF).toInt(),
        )
        else -> fallback
    }
}

/**
 * Formats this [Color] as `#RRGGBB` (or `RRGGBB` / `#AARRGGBB`).
 */
fun Color.toHexString(
    includeHash: Boolean = true,
    includeAlpha: Boolean = false,
): String {
    val argb = toArgb()
    val prefix = if (includeHash) "#" else ""
    return if (includeAlpha) {
        String.format("%s%08X", prefix, argb)
    } else {
        String.format("%s%06X", prefix, argb and 0xFFFFFF)
    }
}

/**
 * Avatar and deck accent palette matching iOS `DSAvatarPalette` 1:1.
 * Strings are stored as `RRGGBB` (no `#`) to match profile persistence.
 */
object RecallAvatarPalette {
    val hexStrings: List<String> = listOf(
        "2E75F5", // Blue (accent)
        "E8537A", // Pink
        "2ECC71", // Green
        "B14CE0", // Purple
        "1FA2A6", // Teal
        "F5A623", // Amber
        "6C5CE7", // Indigo
        "E17055", // Terracotta
    )

    val colors: List<Color> = hexStrings.map { parseHexColor(it) }

    fun accessibilityName(hex: String): String = when (hex.trim().removePrefix("#").uppercase()) {
        "2E75F5" -> "Blue"
        "E8537A" -> "Pink"
        "2ECC71" -> "Green"
        "B14CE0" -> "Purple"
        "1FA2A6" -> "Teal"
        "F5A623" -> "Amber"
        "6C5CE7" -> "Indigo"
        "E17055" -> "Terracotta"
        else -> "Color"
    }
}
