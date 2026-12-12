package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class TripStatsTest {
    @Test fun integratesAdjacentPairs() {
        val stats = TripStats()
        stats.add(0, 0.0, 2.0)
        stats.add(10000, 72.0, 5.2)
        assertEquals(0.1, stats.distance, 1e-8)
        assertEquals(0.01, stats.litres, 1e-8)
        assertEquals(10.0, stats.consumption!!, 1e-8)
    }

    @Test fun skipsGapsAndMissingFlow() {
        val stats = TripStats()
        stats.add(0, 72.0, 3.0)
        stats.add(20000, 72.0, 3.0)
        stats.add(30000, 72.0, null)
        assertEquals(0.2, stats.distance, 1e-8)
        assertEquals(0.0, stats.litres, 1e-8)
        assertNull(stats.consumption)
    }
}
