package com.recall.android.domain.scheduling

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Compact Anki-style interval formatting (`<1m`, `10m`, `1h`, `1d`, `4d`, `2.1mo`, `1.2y`)
 * and reverse parsing for learning step inputs.
 */
object IntervalFormatter {
    private const val MINUTE = 60.0
    private const val HOUR = 60.0 * MINUTE
    private const val DAY = 24.0 * HOUR
    private const val MONTH = 30.0 * DAY
    private const val YEAR = 365.0 * DAY

    fun short(intervalSeconds: Double): String {
        val seconds = max(0.0, intervalSeconds)
        return when {
            seconds < MINUTE -> "<1m"
            seconds < HOUR -> "${(seconds / MINUTE).roundToInt()}m"
            seconds < DAY -> "${(seconds / HOUR).roundToInt()}h"
            seconds < MONTH -> "${(seconds / DAY).roundToInt()}d"
            seconds < YEAR -> "${trimmed(seconds / MONTH)}mo"
            else -> "${trimmed(seconds / YEAR)}y"
        }
    }

    /**
     * Parses compact interval text (`10m`, `2h`, `4d`, `1.5mo`, `1y`, `30s`) into seconds.
     * Bare numbers without a suffix are treated as minutes (Anki convention).
     * Returns null if unrecognized or negative.
     */
    fun parseShort(text: String): Double? {
        val cleaned = text.trim().lowercase(Locale.US)
        if (cleaned.isEmpty()) return null

        val multipliers = listOf(
            "mo" to MONTH, // Check "mo" before "m" so "1mo" isn't parsed as minutes
            "s" to 1.0,
            "m" to MINUTE,
            "h" to HOUR,
            "d" to DAY,
            "y" to YEAR,
        )

        for ((suffix, multiplier) in multipliers) {
            if (cleaned.endsWith(suffix)) {
                val numberPart = cleaned.dropLast(suffix.length)
                val value = parseNumber(numberPart) ?: return null
                if (value < 0.0) return null
                return value * multiplier
            }
        }

        val bareMinutes = parseNumber(cleaned) ?: return null
        if (bareMinutes < 0.0) return null
        return bareMinutes * MINUTE
    }

    private fun trimmed(value: Double): String {
        val roundedTenth = (value * 10.0).roundToLong() / 10.0
        return if (roundedTenth >= 10.0 || roundedTenth == roundedTenth.toLong().toDouble()) {
            roundedTenth.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.1f", roundedTenth)
        }
    }

    private fun parseNumber(text: String): Double? =
        text.replace(',', '.').toDoubleOrNull()
}
