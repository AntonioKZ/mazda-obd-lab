package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class SimulatorTest {
    private var time = 0L
    private val sim = Simulator { time }

    private fun read(pid: Int) = requireNotNull(Obd.decode(pid, sim.query(Obd.command(pid))))

    @Test fun scanFollowsContinuationBitsThroughOdometer() {
        val sent = mutableListOf<String>()
        val supported = Obd.scan {
            sent.add(it)
            sim.query(it)
        }
        assertEquals(listOf("0100", "0120", "0140", "0160", "0180", "01A0"), sent)
        assertEquals(setOf(0x04, 0x05, 0x0C, 0x0D, 0x2F, 0x5E, 0x7A, 0x7C, 0xA6), supported)
        assertTrue(Obd.metrics.keys.containsAll(supported))
        assertFalse(0x0F in supported)
        assertEquals(134567.8, read(0xA6), 0.0001)
    }

    @Test fun scanStopsWithoutContinuation() {
        val supported = Obd.scan {
            assertEquals("0100", it)
            "0100\rSEARCHING...\r41 00 08 18 00 00\r"
        }
        assertEquals(setOf(5, 12, 13), supported)
    }

    @Test fun demoUsesRealDecodersAndAdvancesWithClock() {
        assertEquals(87.0, read(5), 0.0)
        assertEquals(1872.0, read(12), 0.0)
        assertEquals(54.0, read(13), 0.0)
        assertEquals(60.0, read(0x2F), 0.001)
        assertEquals(3.0, read(0x5E), 0.001)
        assertEquals(5.0, read(0x7A), 0.001)
        assertEquals(260.0, read(0x7C), 0.001)
        time = 15_000_000_000L
        assertEquals(90.0, read(13), 0.0)
        time = 60_000_000_000L
        assertEquals(134568.7, read(0xA6), 0.0001)
    }

    @Test fun oneMinuteTripAgreesWithOdometerAndFuelRate() {
        val start = read(0xA6)
        val trip = TripStats()
        for (second in 0..60) {
            time = second * 1_000_000_000L
            trip.add(second * 1000L, read(13), read(0x5E))
        }
        assertEquals(read(0xA6) - start, trip.distance, 0.001)
        assertEquals(0.05, trip.litres, 0.0001)
        assertEquals(5.556, requireNotNull(trip.consumption), 0.01)
    }

    @Test fun missingOrCorruptDataNeverBecomesZero() {
        listOf("NO DATA", "7F 01 12", "41 0C 00", "41 0C 01 GG", "41 0D 00 00").forEach {
            assertNull(it, Obd.decode(12, it))
        }
        assertNull(Obd.decode(0xA6, "41 A6 01 02 03"))
        assertNull(Obd.decode(0x7A, "41 7A 00 01 F4 00 00 00 00"))
        assertNull(Obd.decode(0x7C, "41 7C 00 0B B8 00 00 00 00 00 00"))
    }

    @Test fun dtcsDistinguishEmptyFromInvalid() {
        assertEquals(listOf("P0133", "P2002"), Obd.dtcs("03", sim.query("03")))
        for (command in listOf("07", "0A")) {
            assertEquals(emptyList<String>(), Obd.dtcs(command, sim.query(command)))
        }
        assertNull(Obd.dtcs("03", "NO DATA"))
        assertNull(Obd.dtcs("03", "43 02 01 33"))
        assertNull(Obd.dtcs("03", "47 00"))
    }

    @Test fun onlyWhitelistedSingleRequestsPass() {
        Obd.initCommands.forEach { assertTrue(Obd.allowed(it)) }
        assertTrue(LiveDiesel.permitted("ATSH7E0"))
        assertFalse(Obd.allowed("ATSH7E0"))
        for (bad in listOf("", "04", "08", "2E0000", "ATSH720", "22042B", "22F469", "010D\r04", "03\n", "010D;04")) {
            assertFalse(bad, Obd.allowed(bad))
            assertThrows(IllegalArgumentException::class.java) { sim.query(bad) }
        }
    }
}
