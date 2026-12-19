package com.mazdaobdlab
import org.junit.Test
import org.junit.Assert.*

class BenchmarkSummaryTest {
    @Test fun emptyAndMixedReplies() {
        assertNull(BenchmarkSummary().meanMs)
        val s = BenchmarkSummary().add(20, "410C1234", null)
            .add(100, "NO DATA\r>", null).add(30, null, "timeout")
            .add(50, "CAN ERROR", null)
        assertEquals(4L, s.attempts)
        assertEquals(1L, s.noData)
        assertEquals(2L, s.errors)
        assertEquals(50.0, s.meanMs!!, 0.001)
    }
    @Test(expected = IllegalArgumentException::class)
    fun negativeDurationRejected() { BenchmarkSummary().add(-1, null, null) }
}
