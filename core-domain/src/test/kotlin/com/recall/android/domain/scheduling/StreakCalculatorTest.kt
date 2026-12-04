package com.recall.android.domain.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class StreakCalculatorTest {
    private val today = LocalDate.of(2026, 12, 10)

    @Test
    fun emptyHistoryReturnsZero() {
        val summary = StreakCalculator.streaks(emptySet(), today, availableFreezes = 2)
        assertEquals(0, summary.current)
        assertEquals(0, summary.longest)
        assertEquals(0, summary.freezesUsedInCurrentStreak)
        assertFalse(summary.isFrozenToday)
    }

    @Test
    fun activeTodayAndConsecutiveDaysWithoutFreeze() {
        val days = setOf(today, today.minusDays(1), today.minusDays(2))
        val summary = StreakCalculator.streaks(days, today, availableFreezes = 0)
        assertEquals(3, summary.current)
        assertEquals(3, summary.longest)
    }

    @Test
    fun yesterdayActiveKeepsStreakAliveBeforeTodayStudy() {
        val days = setOf(today.minusDays(1), today.minusDays(2))
        val summary = StreakCalculator.streaks(days, today, availableFreezes = 0)
        assertEquals(2, summary.current)
        assertEquals(2, summary.longest)
    }

    @Test
    fun missedYesterdayBreaksStreakWithoutFreeze() {
        val days = setOf(today.minusDays(2), today.minusDays(3), today.minusDays(4))
        val summary = StreakCalculator.streaks(days, today, availableFreezes = 0)
        assertEquals(0, summary.current)
        assertEquals(3, summary.longest)
    }

    @Test
    fun streakFreezeBridgesSingleMissedDayInCurrentStreak() {
        // Studied today, skipped yesterday, studied 2 & 3 days ago
        val days = setOf(today, today.minusDays(2), today.minusDays(3))
        val summary = StreakCalculator.streaks(days, today, availableFreezes = 1)
        assertEquals(3, summary.current)
        assertEquals(3, summary.longest)
        assertEquals(1, summary.freezesUsedInCurrentStreak)
        assertFalse(summary.isFrozenToday)
    }

    @Test
    fun streakFreezeProtectsMissedYesterdayBeforeTodayStudy() {
        // Neither today nor yesterday studied; 2 & 3 days ago studied
        val days = setOf(today.minusDays(2), today.minusDays(3))
        val summary = StreakCalculator.streaks(days, today, availableFreezes = 1)
        assertEquals(2, summary.current)
        assertEquals(2, summary.longest)
        assertEquals(1, summary.freezesUsedInCurrentStreak)
        assertTrue(summary.isFrozenToday)
    }

    @Test
    fun timestampsOverloadConvertsWithZone() {
        val zone = ZoneOffset.UTC
        val tToday = today.atTime(14, 0).toInstant(zone).toEpochMilli()
        val tYesterday = today.minusDays(1).atTime(9, 0).toInstant(zone).toEpochMilli()
        val summary = StreakCalculator.streaksFromTimestamps(
            reviewTimestampsMillis = listOf(tToday, tYesterday),
            nowMillis = tToday,
            zoneId = zone,
        )
        assertEquals(2, summary.current)
        assertEquals(2, summary.longest)
    }
}
