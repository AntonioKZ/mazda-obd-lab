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
    @Test fun documentedAdapterErrors() {
        val replies = listOf("BUS BUSY", "data error", "<DATA ERROR", "410C1234 <DATA ERROR", "410C1234 <RX ERROR")
        for (reply in replies) {
            val s = BenchmarkSummary().add(10, "010C\r$reply\r>", null)
            assertEquals(1L, s.errors)
            assertEquals(1L, s.attempts)
        }
        assertEquals(0L, BenchmarkSummary().add(10, "410C1234", null).errors)
        val mixed = BenchmarkSummary().add(10, "NO DATA\rBUS BUSY\rDATA ERROR", null)
        assertEquals(1L, mixed.errors)
        assertEquals(1L, mixed.noData)
    }
    @Test(expected = IllegalArgumentException::class)
    fun negativeDurationRejected() { BenchmarkSummary().add(-1, null, null) }
}
