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

    @Test fun realCafPaddingAndMasksAreDecoded() {
        val egr = Powertrain.read(0x69, "009 \r0: 41 69 3F 00 00 80 \r1: 5B 5B 80 00 00 00 00 \r\r").values
        assertEquals(0.0, egr.getValue("0169_cmd_pct"), 0.001)
        assertEquals(35.686, egr.getValue("0169_b_cmd_pct"), 0.001)
        assertEquals(0.0, egr.getValue("0169_b_err_pct"), 0.001)
        val boost = Powertrain.read(0x70, "00C 0: 41 70 05 0C 85 00 1: 00 00 00 00 00 00 00").values
        assertEquals(setOf("0170_cmd_kpa"), boost.keys)
        assertEquals(100.15625, boost.getValue("0170_cmd_kpa"), 0.001)
        assertEquals(89.0196, Powertrain.read(0x71,
            "008\r0: 41 71 03 E3 E3 00\r1: 00 00 00 00 00 00 00").values.getValue("0171_cmd_pct"), 0.001)
        val egt = Powertrain.read(0x78, "00B\r0: 41 78 0F 05 2F 03\r1: 91 02 13 02 11 00 00").values
        assertEquals(92.7, egt.getValue("0178_egt1_c"), 0.001)
        assertEquals(12.9, egt.getValue("0178_egt4_c"), 0.001)
        assertEquals(-0.18, Powertrain.read(0x7A,
            "009\r0: 41 7A 01 FF EE 00\r1: 00 00 00 00 00 00 00").values.getValue("017A_delta_kpa"), 0.001)
        assertEquals(4.8125, Powertrain.read(0x66, "41 66 01 00 9A 00 00").values.getValue("0166_maf_gps"), 0.001)
    }

    @Test fun extendedGroupedAndScalarDecoders() {
        assertEquals(26.1, Obd.decode(0x3C, "41 3C 02 95")!!, 0.001)
        assertEquals(-2.21875, Obd.decode(0x5D, "41 5D 67 E4")!!, 0.001)
        assertEquals(21.4, Obd.decode(0x9E, "41 9E 00 6B")!!, 0.001)
        assertEquals(8.0, Obd.decode(0xA2, "41 A2 01 00")!!, 0.001)
        assertEquals(14.0, Powertrain.read(0x68,
            "009\r0: 41 68 07 36 36 49\r1: 00 00 00 00 00 00 00").values.getValue("0168_iat_b1s1_c"), 0.001)
        assertEquals(99.93, Powertrain.read(0x73, "41 73 01 27 09 00 00")
            .values.getValue("0173_exhaust_pressure_b1_kpa"), 0.001)
        assertTrue(Powertrain.read(0x83, "00B\r0: 41 83 01 FF FF 00\r1: 00 00 00 00 00 00 00").values.isEmpty())
        val after = Powertrain.read(0x8B, "41 8B 5D 00 0D 00 00 01 42").values
        assertEquals(13.0 * 100.0 / 255.0, after.getValue("018B_regen_trigger_pct"), 0.001)
        assertEquals(13.0, after.getValue("018B_regen_trigger_raw_byte"), 0.001)
        val trigger45 = Powertrain.read(0x8B, "41 8B 5D 00 2D 00 00 01 42").values
        assertEquals(17.6470588, trigger45.getValue("018B_regen_trigger_pct"), 0.0001)
        assertEquals(45.0, trigger45.getValue("018B_regen_trigger_raw_byte"), 0.001)
        assertEquals(322.0, after.getValue("018B_regen_avg_distance_km"), 0.001)
        assertFalse(after.containsKey("018B_regen_avg_time_min"))
        assertEquals(0.12, Powertrain.read(0x9D, "41 9D 00 06 00 06")
            .values.getValue("019D_engine_fuel_gps"), 0.001)
        val transmission = Powertrain.read(0xA4, "41 A4 03 30 0E 74").values
        assertEquals(48.0, transmission.getValue("01A4_state_raw"), 0.001)
        assertEquals(3.7, transmission.getValue("01A4_gear_ratio"), 0.001)
        val saturatedEgr = Powertrain.read(0x69, "41 69 07 80 80 FF 00 00 80")
        assertTrue("0169_a_err_pct" in saturatedEgr.unreliable)
        assertTrue(Powertrain.read(0x8C, "41 8C 33 00 20 3B 7C 00 00 00 00 20 1C FF FF 00 00 00 00").values.isEmpty())
        assertTrue(Powertrain.read(0x92, "41 92 0F 01").values.isEmpty())
    }

    @Test fun simulatorAndSelectedPlanOnlyUseDeclaredRequests() {
        val sim = Simulator(extended = true) { 0L }
        val ids = Obd.scan(sim::query)
        for (id in Powertrain.groups.keys) {
            assertTrue(id in ids)
            assertTrue(Obd.command(id), Powertrain.read(id, sim.query(Obd.command(id))).values.isNotEmpty())
        }
        val plan = ScanPlan(ids, true)
        assertEquals(listOf(0x70, 0x87, 0x6D, 0x0C, 0x49, 0x0D, 0x05), plan.each)
        assertEquals(plan.each, plan.cycle(0).take(plan.each.size))
        assertEquals(plan.each.size + 2, plan.cycle(0).size)
        assertTrue(plan.cycle(0).size < ScanPlan(ids, false).cycle(0).size)
        val requests = (0 until ids.size * 4).flatMap { plan.cycle(it) }
        assertEquals(ids, requests.toSet())
        assertTrue(plan.cycle(0).size < ids.size)
        assertTrue(requests.all { Obd.allowed(Obd.command(it)) })
        assertEquals(listOf(0x0C), ScanPlan(setOf(0x0C), true).cycle(3))
        assertEquals(columns.size, columns.toSet().size)
        assertEquals(9, columns.indexOf("010B"))
        assertTrue("01A6" in columns)
        assertTrue("0169_b_cmd_pct" in columns)
        assertTrue("018B_regen_trigger_pct" in columns)
        assertTrue("018B_regen_trigger_raw_byte" in columns)
    }

    @Test fun groupedSupportGates018BAnd0170() {
        val dpf = Powertrain.read(0x8B, "41 8B 5D 00 2D 00 00 01 42").values
        assertEquals(45 * 100.0 / 255.0, dpf["018B_regen_trigger_pct"]!!, 1e-9)
        assertEquals(322.0, dpf["018B_regen_avg_distance_km"]!!, 0.0)
        assertFalse("018B_regen_avg_time_min" in dpf)
        assertEquals(0.0, dpf["018B_nox_regen_active"]!!, 0.0)
        val boost = Powertrain.read(0x70, "41 70 05 1F 40 00 00 00 00 00 00 01").values
        assertEquals(250.0, boost["0170_cmd_kpa"]!!, 0.0)
        assertFalse("0170_act_kpa" in boost)
        assertFalse("0170_b_cmd_kpa" in boost)
    }
}
