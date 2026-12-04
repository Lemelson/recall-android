package com.recall.android.domain.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntervalFormatterTest {
    @Test
    fun shortFormattingCoversAllUnits() {
        assertEquals("<1m", IntervalFormatter.short(0.0))
        assertEquals("<1m", IntervalFormatter.short(45.0))
        assertEquals("1m", IntervalFormatter.short(60.0))
        assertEquals("10m", IntervalFormatter.short(600.0))
        assertEquals("1h", IntervalFormatter.short(3_600.0))
        assertEquals("1d", IntervalFormatter.short(86_400.0))
        assertEquals("4d", IntervalFormatter.short(4 * 86_400.0))
        assertEquals("2mo", IntervalFormatter.short(60 * 86_400.0))
        assertEquals("2.1mo", IntervalFormatter.short(63 * 86_400.0))
        assertEquals("1.2y", IntervalFormatter.short(438 * 86_400.0))
        assertEquals("10y", IntervalFormatter.short(3_650 * 86_400.0))
    }

    @Test
    fun parseShortHandlesAllSuffixesBareMinutesAndCommas() {
        assertEquals(30.0, IntervalFormatter.parseShort("30s")!!, 0.001)
        assertEquals(600.0, IntervalFormatter.parseShort("10m")!!, 0.001)
        assertEquals(600.0, IntervalFormatter.parseShort("10")!!, 0.001)
        assertEquals(7_200.0, IntervalFormatter.parseShort("2h")!!, 0.001)
        assertEquals(4 * 86_400.0, IntervalFormatter.parseShort("4d")!!, 0.001)
        assertEquals(45 * 86_400.0, IntervalFormatter.parseShort("1.5mo")!!, 0.001)
        assertEquals(45 * 86_400.0, IntervalFormatter.parseShort("1,5mo")!!, 0.001)
        assertEquals(365 * 86_400.0, IntervalFormatter.parseShort("1y")!!, 0.001)

        assertNull(IntervalFormatter.parseShort(""))
        assertNull(IntervalFormatter.parseShort("-5m"))
        assertNull(IntervalFormatter.parseShort("abc"))
    }
}
