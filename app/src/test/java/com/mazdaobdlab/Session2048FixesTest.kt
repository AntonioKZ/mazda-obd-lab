package com.mazdaobdlab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class Session2048FixesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun udsPendingNrc78BeforePositiveDtcIsSkipped() {
        // Real session 2048 pattern: PCM/SRS first answer 7F 19 78, then positive DTC list.
        val pcm = IsoReply.parse("7E8", "1902FF",
            "7E8 03 7F 19 78\r7E8 07 59 02 FF 11 40 00 49")
        assertEquals(1, pcm.pendingResponses)
        assertEquals(listOf("P1140:00"), pcm.faults()?.map { it.code })
        assertTrue(pcm.faults()!!.single().activeLike)

        val srs = IsoReply.parse("73F", "1902FF",
            "73F 03 7F 19 78\r73F 07 59 02 CA 01 01 00 40")
        assertEquals(1, srs.pendingResponses)
        assertEquals("P0101:00", srs.faults()?.single()?.code)
        assertEquals(Finding.INCOMPLETE, srs.faults()?.single()?.finding)
        assertFalse(srs.faults()!!.single().activeLike)
        assertTrue(srs.faults()!!.single().message.contains("non guasto attivo"))
        assertTrue(srs.faults()!!.single().message.contains("flag 40"))

        val onlyPending = IsoReply.parse("7E8", "1902FF", "7E8 03 7F 19 78")
        assertNull(onlyPending.bytes)
        assertTrue(onlyPending.problem.contains("NRC 78"))
    }

    @Test fun msClusterCandidateExcludedFromDefaultPlans() {
        assertEquals("candidate_unconfirmed_duplicate_hs", Station.MS_IC.addressStatus)
        assertFalse(Inspection.plan(CheckKind.MS).any { it.station == Station.MS_IC })
        assertFalse(Inspection.plan(CheckKind.ALL).any { it.station == Station.MS_IC })
        assertTrue(Inspection.plan(CheckKind.SINGLE, Station.MS_IC).isNotEmpty())
        assertTrue(Inspection.plan(CheckKind.MS).any { it.station == Station.CLIMATE })
    }

    @Test fun coreOnlyPlanHasNoRotatingPidsAndIsFaster() {
        val supported = setOf(0x05, 0x0C, 0x0D, 0x49, 0x66, 0x69, 0x6D, 0x70, 0x78, 0x87, 0x8B)
        val core = ScanPlan(supported, focus = true, coreOnly = true)
        assertEquals(listOf(0x70, 0x87, 0x6D, 0x0C, 0x49, 0x0D, 0x05), core.cycle(0))
        assertEquals(listOf(0x70, 0x87, 0x6D, 0x0C, 0x49, 0x0D), core.cycle(1))
        assertEquals(0L, core.delayMs)
        // Session 2048 median latency was about 56 ms/command.
        val coreCycleMs = core.cycle(1).size * 56L + core.delayMs
        assertTrue(coreCycleMs < 500)
        assertTrue(1000.0 / coreCycleMs > 2.0)
        val diagnostic = ScanPlan(supported, focus = true)
        assertTrue(diagnostic.cycle(1).size > core.cycle(1).size)
    }

    @Test fun statisticsCountOnlyFreshResponses() {
        val samples = mutableListOf<TimedSample>()
        // Fresh requested/actual at t=0 and t=1000; many stale context copies between.
        samples += TimedSample("0187", -50, -50,
            mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0),
            setOf("0187_map_a_kpa"))
        samples += TimedSample("0170", 0, 0,
            mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0),
            setOf("0170_cmd_kpa"))
        samples += TimedSample("0187", 50, 50,
            mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0),
            setOf("0187_map_a_kpa"))
        repeat(20) { i ->
            samples += TimedSample("0166", 100L + i, 100L + i,
                mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0,
                    "0166_maf_gps" to 10.0, "017A_delta_kpa" to 2.0, "010C" to 800.0, "0105" to 90.0),
                emptySet())
        }
        samples += TimedSample("0170", 1000, 1000,
            mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0),
            setOf("0170_cmd_kpa"))
        samples += TimedSample("0187", 1050, 1050,
            mapOf("0170_cmd_kpa" to 200.0, "0187_map_a_kpa" to 100.0, "0149" to 50.0),
            setOf("0187_map_a_kpa"))
        val error = Diagnostics.sustainedError(samples, "0170_cmd_kpa", "0187_map_a_kpa", 20.0, 20.0)
        assertEquals(2, error.interpolatedSamples)

        val idleSamples = listOf(
            TimedSample("0166", 0, 0, mapOf("010C" to 800.0, "010D" to 0.0, "0105" to 90.0, "0149" to 0.0, "0166_maf_gps" to 3.0),
                setOf("0166_maf_gps")),
            TimedSample("010C", 100, 100, mapOf("010C" to 800.0, "010D" to 0.0, "0105" to 90.0, "0149" to 0.0, "0166_maf_gps" to 3.0),
                setOf("010C")),
            TimedSample("010D", 200, 200, mapOf("010C" to 800.0, "010D" to 0.0, "0105" to 90.0, "0149" to 0.0, "0166_maf_gps" to 3.0),
                setOf("010D"))
        )
        assertEquals(1, Diagnostics.warmIdleStats(idleSamples)["0166_maf_gps"]?.count)

        val curveSamples = listOf(
            TimedSample("0166", 0, 0, mapOf("0166_maf_gps" to 25.0), setOf("0166_maf_gps")),
            TimedSample("017A", 100, 100, mapOf("0166_maf_gps" to 25.0, "017A_delta_kpa" to 4.0),
                setOf("017A_delta_kpa")),
            TimedSample("010C", 200, 200, mapOf("0166_maf_gps" to 25.0, "017A_delta_kpa" to 4.0),
                setOf("010C"))
        )
        assertEquals(1, Diagnostics.dpfCurve(curveSamples).single().count)
    }

    @Test fun tripCoverageGeneratesOnlyMissingSnapshotSegments() {
        fun snapshot(utc: Long, speed: Double) = JSONObject()
            .put("type", "decoded_snapshot").put("utc_ms", utc).put("source", "OBD")
            .put("values", JSONObject().put("010D", speed)).toString()
        val events = listOf(
            snapshot(1_000, 0.0), snapshot(2_000, 36.0), snapshot(3_000, 36.0),
            snapshot(20_000, 72.0), snapshot(21_000, 72.0)
        ).joinToString("\n").toByteArray()
        val recorded = "utc_ms,source,segment_index,010D\n1000,OBD,0,0\n2000,OBD,0,36\n3000,OBD,0,36\n"
        val coverage = SessionLogger.tripCoverage(events, listOf("segmento-1.csv" to recorded))
        assertEquals(5, coverage.snapshotSamples)
        assertEquals(3, coverage.coveredSnapshots)
        assertEquals(2, coverage.missingSnapshots)
        assertEquals(1, coverage.missingSegments)
        assertTrue(coverage.generatedTrip!!.first.contains("generated_missing_snapshot_segments"))
        assertFalse(coverage.generatedTrip.first.contains("\n2000,"))
        assertTrue(coverage.generatedTrip.first.contains("20000"))
        assertEquals(60.0, coverage.json.getDouble("coverage_percent"), 0.001)
    }

    @Test fun duplicateExportIgnoresUiEventsAndBaselineAutoOriginIsDeclared() {
        val base = folder.newFolder("export")
        var wall = 1_767_000_000_000L
        var elapsed = 10_000L
        val log = SessionLogger.create(File(base, "session-logs"), "1.5.2", 11, "76", "abc1234",
            JSONObject(), 1_000_000, wallClock = { wall += 1000; wall },
            elapsedClock = { elapsed += 100; elapsed })
        log.log("obd_command", mapOf("command" to "010C", "raw" to "41 0C 00"))
        val baseline = BaselineSnapshot.initial141()
        val out = ByteArrayOutputStream()
        log.exportZip(out, "baseline.json" to baseline.json().toString().toByteArray(), "initial_reference_auto")
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(out.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes(); zip.closeEntry()
            }
        }
        val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        assertTrue(manifest.getJSONObject("presence").getBoolean("baseline"))
        assertEquals("initial_reference_auto", manifest.getString("baseline_origin"))
        assertEquals("abc1234", manifest.getJSONObject("app").getString("commit"))
        assertFalse(log.hasNewDataSinceExport())
        log.log("tab_changed", mapOf("to" to 0))
        log.log("activity_foreground")
        assertFalse(log.hasNewDataSinceExport())
        log.log("decoded_snapshot", mapOf("source" to "OBD", "values" to mapOf("010D" to 0.0)))
        assertTrue(log.hasNewDataSinceExport())
        log.close()
    }

    @Test fun baselineStoreAutoSelectedLatestInitial() {
        val store = BaselineStore(folder.newFolder("baselines"))
        val initial = store.autoBaseline()
        assertEquals("initial_reference_auto", initial.third)
        assertEquals(BaselineSnapshot.initial141().id, initial.first.id)

        val newer = BaselineSnapshot.initial141().copy(id = "baseline-newer", label = "Nuova",
            createdUtcMs = initial.first.createdUtcMs + 1000)
        store.save(newer)
        assertEquals("latest_saved_auto", store.autoBaseline().third)
        assertEquals("baseline-newer", store.autoBaseline().first.id)

        store.select(initial.first.id)
        assertEquals("selected_auto", store.autoBaseline().third)
        assertEquals(initial.first.id, store.autoBaseline().first.id)
    }

    @Test fun actualGearDecodedAndEstimateIsTransparent() {
        val gear2 = Powertrain.read(0xA4, "41 A4 03 20 07 9B")
        assertEquals(2.0, gear2.values["01A4_gear_actual"]!!, 0.001)
        assertEquals(1.947, gear2.values["01A4_gear_ratio"]!!, 0.001)
        val neutral = Powertrain.read(0xA4, "41 A4 03 00 0E 74")
        assertEquals(0.0, neutral.values["01A4_gear_actual"]!!, 0.001)
        val uncertain = Powertrain.read(0xA4, "41 A4 03 02 0E 74")
        assertFalse(uncertain.values.containsKey("01A4_gear_actual"))

        val estimator = GearEstimator()
        val estimated = estimator.estimate(rpm = 2013.0, speedKmh = 50.0)
        assertEquals(3, estimated.gear)
        assertTrue(estimated.source.contains("non letta"))
        assertEquals("?", estimator.estimate(rpm = 1500.0, speedKmh = 30.0).label)
        assertEquals(0, estimator.estimate(rpm = 800.0, speedKmh = 0.0).gear)
        val before = estimator.centers().getValue(3)
        estimator.learn(3, rpm = 2100.0, speedKmh = 50.0)
        assertTrue(estimator.centers().getValue(3) > before)
        val learned = estimator.centers().getValue(3)
        estimator.learn(3, rpm = 800.0, speedKmh = 50.0) // clutch/transient rejected
        assertEquals(learned, estimator.centers().getValue(3), 0.001)
    }

    @Test fun consumptionCalculationsStopsAndSeparateResets() {
        val trip = ConsumptionAccumulator()
        trip.add(0, 0.0, 0.6)
        trip.add(10_000, 36.0, 3.6) // avg 18 km/h for 10 s = 0.05 km; avg flow 2.1 L/h
        trip.add(20_000, 36.0, 3.6) // 0.1 km, 0.01 L
        trip.add(30_000, 0.0, 0.6)
        trip.add(36_000, 0.0, 0.6) // stop >5 s counted once
        val summary = trip.current()
        assertEquals(0.20, summary.distanceKm, 0.001)
        assertEquals(36.0, summary.maxSpeedKmh, 0.001)
        assertTrue(summary.averageConsumptionL100!! > 0)
        assertEquals(1, summary.stops)
        assertEquals(10.0, ConsumptionMath.instantL100(5.0, 50.0)!!, 0.001)
        assertNull(ConsumptionMath.instantL100(5.0, 2.0))
        assertEquals(24.0, ConsumptionMath.estimatedLitresInTank(50.0, 48.0)!!, 0.001)
        assertEquals(480.0, ConsumptionMath.estimatedRangeKm(50.0, 48.0, 5.0)!!, 0.001)
        assertEquals(17.4, ConsumptionMath.cost(10.0, 1.74)!!, 0.001)
        assertTrue(ConsumptionMath.litresPerHourFromGramsPerSecond(1.0)!! > 4.3)
        trip.reset()
        assertEquals(0.0, trip.current().distanceKm, 0.001)
        assertEquals(0, trip.current().stops)
    }

    @Test fun guideMissingBeforeExport() {
        val missing = GuideLogic.missingBeforeExport(GuideProcedure.BASELINE, GuideState())
        assertTrue(missing.any { it.contains("Baseline") })
        assertFalse(missing.any { it.contains("Export unico") })
        assertTrue(GuideLogic.missingBeforeExport(GuideProcedure.EXPORT_ONLY, GuideState()).isEmpty())
    }
}
