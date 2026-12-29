package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsTest {
    private fun sample(t: Long, values: Map<String, Double>) =
        TimedSample("01XX", t, 1_700_000_000_000 + t, values)

    @Test fun interpolationAndSustainedBoostError() {
        val samples = listOf(
            sample(-400, mapOf("0187_map_a_kpa" to 128.0)),
            sample(0, mapOf("0170_cmd_kpa" to 160.0, "0149" to 30.0, "010C" to 1500.0)),
            sample(400, mapOf("0187_map_a_kpa" to 130.0)),
            sample(1000, mapOf("0170_cmd_kpa" to 165.0, "0149" to 32.0, "010C" to 1550.0)),
            sample(1400, mapOf("0187_map_a_kpa" to 135.0)),
            sample(2000, mapOf("0170_cmd_kpa" to 160.0, "0149" to 30.0, "010C" to 1560.0)),
            sample(2400, mapOf("0187_map_a_kpa" to 158.0))
        )
        assertEquals(132.5, Diagnostics.interpolate(
            listOf(400L to 130.0, 1400L to 135.0), 900)!!, 0.001)
        val result = Diagnostics.sustainedError(samples, "0170_cmd_kpa", "0187_map_a_kpa",
            20.0, minPedalPercent = 20.0)
        assertEquals(3, result.interpolatedSamples)
        assertTrue(result.worstError!! < -25.0)
        assertEquals(1000L, result.longestBelowThresholdMs)
    }

    @Test fun warmIdleStatsAndDpfCurve() {
        val samples = (0..4).map { i ->
            sample(i * 1000L, mapOf(
                "010D" to 0.0, "0149" to 0.0, "010C" to 800.0 + i,
                "0105" to 90.0, "015C" to 95.0,
                "0166_maf_gps" to 3.0 + i * 0.2,
                "016D_act_kpa" to 39800.0 + i * 100,
                "017A_delta_kpa" to -0.1 + i * 0.05,
                "0178_egt1_c" to 220.0 + i
            ))
        } + sample(9000, mapOf("010D" to 50.0, "0149" to 40.0, "010C" to 2000.0,
            "0105" to 90.0, "0166_maf_gps" to 55.0, "017A_delta_kpa" to 8.0,
            "0178_egt1_c" to 500.0))
        val idle = Diagnostics.warmIdleStats(samples)
        assertEquals(5, idle.getValue("0166_maf_gps").count)
        assertEquals(3.4, idle.getValue("0166_maf_gps").median!!, 0.001)
        val curve = Diagnostics.dpfCurve(samples)
        assertTrue(curve.any { it.mafBinGps == 0 && it.count == 5 })
        assertTrue(curve.any { it.mafBinGps == 50 && it.deltaMedianKpa == 8.0 })
    }

    @Test fun conditionWarnings() {
        val before = BaselineSnapshot.initial141()
        val warnings = Diagnostics.conditionWarnings(before, "Freddo, veicolo fermo",
            mapOf("0105" to 20.0, "dpf_distance_since_regen_km" to 20.0))
        assertTrue(warnings.any { it.contains("termiche") })
        assertTrue(warnings.any { it.contains("rigenerazione") })
    }

    @Test fun freezeFrameParserAndWhitelist() {
        assertEquals("P1140", Obd.freezeDtc("42 02 00 11 40"))
        assertEquals("", Obd.freezeDtc("42 02 00 00 00"))
        assertNull(Obd.freezeDtc("NO DATA"))
        assertEquals(800.0, Obd.freezeValue(0x0C, "42 0C 00 0C 80")!!, 0.001)
        assertTrue(Obd.allowed("020200"))
        assertFalse(Obd.allowed("020300"))
        assertFalse(Obd.allowed("04"))
    }
}
