package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class PowertrainTest {
    private val turbo = "00C\r0: 41 70 03 19 00 18\r1: 00 00 00 00 00 00\r>"

    @Test fun oneFrameTwoPressuresAndNoImplicitZero() {
        val fields = Powertrain.read(0x70, turbo).values
        assertEquals(200.0, fields.getValue("0170_cmd_kpa"), 0.0001)
        assertEquals(192.0, fields.getValue("0170_act_kpa"), 0.0001)
        assertEquals(mapOf("0170_act_kpa" to 0.0),
            Powertrain.read(0x70, "417002000000000000000000").values)
        val rail = Powertrain.read(0x6D, "41 6D 03 27 10 26 48 00 00 00 00 00 00").values
        assertEquals(mapOf("016D_cmd_kpa" to 100000.0, "016D_act_kpa" to 98000.0), rail)
    }

    @Test fun badLengthsWrongIdsFaultsAndContradictions() {
        for (bad in listOf("NO DATA", turbo.replace("1:", "2:"), turbo.replace("00C", "00B"),
            turbo.replace("70", "71"), "41 70 03 19 00", "41 70 07 19 00 18 00 00 00 00 00 03",
            "417003190018000000000000\r417003190017000000000000",
            "CAN ERROR\r417003190018000000000000")) {
            assertTrue(bad, Powertrain.read(0x70, bad).values.isEmpty())
        }
        assertTrue(Powertrain.read(0x71, "41 71 07 20 30 00 00 03").values.isEmpty())
        for (id in Powertrain.groups.keys) {
            assertTrue(Powertrain.read(id, "41 %02X 01".format(id)).values.isEmpty())
            assertTrue(Powertrain.read(id, "NO DATA").values.isEmpty())
        }
    }

    @Test fun independentMaskBitsAndUnits() {
        assertEquals(mapOf("0166_maf_gps" to 10.0), Powertrain.read(0x66, "41 66 01 01 40 02 00").values)
        assertEquals(mapOf("0169_act_pct" to 100.0), Powertrain.read(0x69, "41 69 02 00 FF 80 00 00 00").values)
        assertEquals(mapOf("0171_cmd_pct" to 0.0), Powertrain.read(0x71, "41 71 01 00 FF 00 00 00").values)
        assertEquals(mapOf("0178_egt2_c" to 260.0), Powertrain.read(0x78, "41 78 02 00 00 0B B8 00 00 00 00").values)
        val dpf = "41 7A 06 00 00 27 10 25 1C"
        assertNull(Obd.decode(0x7A, dpf))
        assertEquals(mapOf("017A_in_kpa" to 100.0, "017A_out_kpa" to 95.0), Powertrain.read(0x7A, dpf).values)
        assertEquals(-0.2, Obd.decode(0x7A, "41 7A 01 FF EC 00 00 00 00")!!, 0.001)
    }

    @Test fun simulatorAndSelectedPlanOnlyUseDeclaredRequests() {
        val sim = Simulator(extended = true) { 0L }
        val ids = Obd.scan(sim::query)
        for (id in Powertrain.groups.keys - 0x7A) {
            assertTrue(id in ids)
            assertTrue(Obd.command(id), Powertrain.read(id, sim.query(Obd.command(id))).values.isNotEmpty())
        }
        val plan = ScanPlan(ids, true)
        assertTrue(plan.each.containsAll(listOf(0x70, 0x71, 0x6D, 0x0C, 0x0D, 0x5E)))
        assertTrue(plan.each.size < ScanPlan(ids, false).each.size)
        val requests = (0 until ids.size).flatMap { plan.cycle(it) }
        assertEquals(ids, requests.toSet())
        assertTrue(requests.all { Obd.allowed(Obd.command(it)) })
        assertEquals(listOf(0x0C), ScanPlan(setOf(0x0C), true).cycle(3))
        assertEquals(columns.size, columns.toSet().size)
        assertEquals("010B", columns[8])
        assertEquals("01A6", columns[26])
    }
}
