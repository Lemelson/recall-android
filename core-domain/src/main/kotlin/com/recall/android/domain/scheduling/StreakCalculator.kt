package com.recall.android.domain.scheduling

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * Study streak summary computed over active calendar days.
 */
@Serializable
data class StreakSummary(
    val current: Int,
    val longest: Int,
    val freezesUsedInCurrentStreak: Int = 0,
    val isFrozenToday: Boolean = false,
)

/**
 * Pure study streak calculator with optional streak-freeze support.
 *
 * When `availableFreezes == 0`, behavior matches iOS `StreakCalculator.swift` 1:1:
 * - Not having studied today yet does not break the streak until the day ends.
 * - Longest streak is the longest run of consecutive active days across all history.
 *
 * When `availableFreezes > 0`, each available freeze can bridge one missed day
 * inside the current streak (preserving continuity without inflating the active day count).
 */
object StreakCalculator {
    fun streaks(
        activeDays: Set<LocalDate>,
        today: LocalDate = LocalDate.now(),
        availableFreezes: Int = 0,
    ): StreakSummary {
        if (activeDays.isEmpty()) {
            return StreakSummary(current = 0, longest = 0)
        }

        val sortedDays = activeDays.sorted()
        val earliestActive = sortedDays.first()
        val maxFreezes = availableFreezes.coerceAtLeast(0)

        var current = 0
        var freezesUsed = 0
        var isFrozenToday = false

        var cursor = if (today in activeDays) today else today.minusDays(1)

        if (maxFreezes == 0) {
            while (cursor in activeDays) {
                current += 1
                cursor = cursor.minusDays(1)
            }
        } else {
            // Walk backwards, bridging missed days with freezes only if an active day exists earlier.
            var remainingFreezes = maxFreezes
            var pendingFreezes = 0
            var bridgedBeforeFirstActive = false

            while (!cursor.isBefore(earliestActive)) {
                if (cursor in activeDays) {
                    if (pendingFreezes > 0) {
                        freezesUsed += pendingFreezes
                        if (current == 0) {
                            bridgedBeforeFirstActive = true
                        }
                        pendingFreezes = 0
                    }
                    current += 1
                    cursor = cursor.minusDays(1)
                } else if (remainingFreezes > 0) {
                    remainingFreezes -= 1
                    pendingFreezes += 1
                    cursor = cursor.minusDays(1)
                } else {
                    break
                }
            }

            isFrozenToday = bridgedBeforeFirstActive && today !in activeDays && current > 0
        }

        // Longest streak across all history (exact consecutive active days, 1:1 with iOS).
        var longest = 0
        var run = 0
        var expected: LocalDate? = null
        for (day in sortedDays) {
            if (expected != null && day == expected) {
                run += 1
            } else {
                run = 1
            }
            longest = max(longest, run)
            expected = day.plusDays(1)
        }

        return StreakSummary(
            current = current,
            longest = max(longest, current),
            freezesUsedInCurrentStreak = freezesUsed,
            isFrozenToday = isFrozenToday,
        )
    }

    /** Convenience overload computing active days directly from review timestamps. */
    fun streaksFromTimestamps(
        reviewTimestampsMillis: Collection<Long>,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        availableFreezes: Int = 0,
    ): StreakSummary {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val activeDays = reviewTimestampsMillis
            .map { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            .toSet()
        return streaks(activeDays = activeDays, today = today, availableFreezes = availableFreezes)
    }
}
