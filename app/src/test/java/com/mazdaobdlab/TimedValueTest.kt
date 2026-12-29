package com.mazdaobdlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class TimedValueTest {
    @Test fun freshValueReplacesPrevious() {
        val old = TimedValue(10.0, 100L, 100L, ValueQuality.FRESH)
        val merged = TimedValue.merge(old, 12.5, "41 0D 0C", 900L)
        assertEquals(12.5, merged.value!!, 0.0)
        assertEquals(900L, merged.sampledAtMs)
        assertEquals(ValueQuality.FRESH, merged.quality)
    }

    @Test fun noDataKeepsLastValueAndTimestamp() {
        val old = TimedValue(10.0, 100L, 100L, ValueQuality.FRESH)
        val merged = TimedValue.merge(old, null, "NO DATA", 2_100L)
        assertEquals(10.0, merged.value!!, 0.0)
        assertEquals(100L, merged.sampledAtMs)
        assertEquals(2_100L, merged.attemptedAtMs)
        assertEquals(ValueQuality.NO_DATA, merged.quality)
        assertEquals("NO DATA · ultimo 2,0 s fa", merged.qualityLabel(2_100L))
    }

    @Test fun qualityBecomesStaleAfterThreshold() {
        val value = TimedValue(10.0, 1_000L, 1_000L, ValueQuality.FRESH)
        assertEquals(ValueQuality.FRESH, value.effectiveQuality(5_999L))
        assertEquals(ValueQuality.STALE, value.effectiveQuality(6_001L))
        assertTrue(value.qualityLabel(6_001L).startsWith("vecchio"))
        assertEquals(ValueQuality.FRESH, value.effectiveQuality(20_000L, freshMs = 25_000L))
    }

    @Test fun adapterVoltageParsingIsBounded() {
        assertEquals(14.2, parseAdapterVoltage("14.2V")!!, 0.0)
        assertEquals(13.9, parseAdapterVoltage("13,9 V")!!, 0.0)
        assertNull(parseAdapterVoltage("99V"))
        assertNull(parseAdapterVoltage("NO DATA"))
    }
}
