package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BaselineGuideTest {
    @Test fun baselineRoundTripCompareAndDtc() {
        val before = BaselineSnapshot("b1", "Dopo meccanico", 1000, 127935.0, "Caldo", "ok", "OBD",
            mapOf("dpf_pm_acc_g_l" to 0.5, "coolant" to 90.0),
            mapOf("PCM" to "SW A"), mapOf("PCM" to listOf("P2000")))
        val parsed = BaselineSnapshot.parse(before.json().toString())
        assertEquals(before.label, parsed.label)
        assertEquals(0.5, parsed.metrics["dpf_pm_acc_g_l"]!!, 0.001)
        val after = before.copy(metrics = mapOf("dpf_pm_acc_g_l" to 0.65, "coolant" to 92.0),
            dtc = mapOf("PCM" to listOf("P2000", "P1260")))
        val diffs = BaselineCompare.compare(before, after, 20.0)
        assertTrue(diffs.first { it.key == "dpf_pm_acc_g_l" }.warning)
        assertFalse(diffs.first { it.key == "coolant" }.warning)
        assertTrue(BaselineCompare.dtcChanges(before, after).any { it.contains("P1260") })
    }

    @Test fun storeAndFuelEvents() {
        val dir = Files.createTempDirectory("sky-d-baseline").toFile()
        try {
            val store = BaselineStore(dir)
            store.save(BaselineSnapshot.initial141())
            assertEquals(1, store.list().size)
            store.addFuelEvent(FuelFilterEvent(2000, 127935.0, "Poca acqua", true, "meccanico"))
            assertEquals("Poca acqua", store.fuelEvents().single().waterFound)
            assertEquals(1, store.list().size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun guideProcedures() {
        assertFalse(GuideLogic.complete(GuideProcedure.BASELINE, GuideState()))
        assertTrue(GuideLogic.complete(GuideProcedure.BASELINE, GuideState(
            connected = true, ecuDone = setOf("ALL"), dtcDone = true,
            liveStopped = true, baselineSaved = true, exportedWithoutNewData = true)))
        assertTrue(GuideLogic.complete(GuideProcedure.EXPORT_ONLY,
            GuideState(exportedWithoutNewData = true)))
    }

    @Test fun ecuPlansSeparateAndAll() {
        assertTrue(Inspection.plan(CheckKind.PCM).any { it.request == Inspection.DTC })
        assertTrue(Inspection.plan(CheckKind.SINGLE, Station.ABS).all { it.station == Station.ABS })
        val all = Inspection.plan(CheckKind.ALL)
        assertTrue(all.any { it.station == Station.ENGINE && it.request == Diesel.PM.request })
        assertTrue(all.any { it.station == Station.CLIMATE })
        assertTrue(all.indexOfFirst { it.station.bus == "MS" } > all.indexOfLast { it.station.bus == "HS" })
        assertTrue(Inspection.permitted(Inspection.BOOT))
        assertTrue(Inspection.permitted(Inspection.PART))
        assertFalse(Inspection.permitted("22F190"))
        assertFalse(Inspection.permitted("14FFFFFF"))
    }

    @Test fun simulatorAllAndSingle() {
        val rows = mutableListOf<ScanRow>()
        Inspection.run(CheckKind.ALL, ScanDemo()::send, { rows.add(it) })
        assertTrue(rows.any { it.step.station == Station.CLIMATE })
        assertTrue(rows.any { it.step.request == Inspection.BOOT && it.reply.software() != null })
        val single = mutableListOf<ScanRow>()
        Inspection.run(CheckKind.SINGLE, ScanDemo()::send, { single.add(it) }, Station.SRS)
        assertTrue(single.filter { it.step.request != Inspection.SPEED }.all { it.step.station == Station.SRS })
    }
}
