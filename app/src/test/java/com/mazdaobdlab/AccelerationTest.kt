package com.mazdaobdlab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import kotlin.math.exp

class AccelerationTest {
    private fun sample(
        atMs: Long, speed: Double, gear: Int? = null, powerKw: Double? = null
    ) = AccelerationSample(
        elapsedMs = atMs, utcMs = 1_700_000_000_000L + atMs, speedKmh = speed,
        rpm = if (speed < 2) 850.0 else speed * when (gear) {
            1 -> 114.8; 2 -> 60.4; 3 -> 40.3; 4 -> 28.4; else -> 22.2
        },
        gear = gear, gearSource = if (gear == null) "" else "letta da 01A4",
        pedalPct = if (speed < 2) 0.0 else 96.0,
        powerKw = powerKw, powerCv = powerKw?.times(1.35962),
        wheelPowerKw = powerKw?.times(0.88), torqueNm = powerKw?.times(3.2),
        powerUncertaintyPct = 18.0, powerSource = "test stimato",
        mapKpa = 100.0 + speed, boostRequestedKpa = 105.0 + speed,
        railBar = 400.0 + speed * 8, mafGps = 10.0 + speed / 2,
        egtC = 250.0 + speed * 2, coolantC = 88.0, oilC = 96.0,
        ecuVoltage = 14.1, adapterVoltage = 13.9,
        dpfTriggerPct = 26.0, dpfPmGL = 1.4, dpfDistanceKm = 135.0,
        dpfRegenCount = 348.0, dpfRegenFlag = 0.0, dpfDeltaPKpa = 4.2,
        source = "OBD", profile = "Core rapido", cyclePeriodMs = 250,
        speedLatencyMs = 55
    )

    private fun gearFor(speed: Double): Int = when {
        speed < 36 -> 1; speed < 66 -> 2; speed < 96 -> 3; else -> 4
    }

    @Test fun configUsesTenKmhStepsStandingAndRolling() {
        assertTrue(AccelerationConfig(0, 30).valid)
        assertTrue(AccelerationConfig(0, 100).valid)
        assertTrue(AccelerationConfig(0, 200).valid)
        assertTrue(AccelerationConfig(40, 100).valid)
        assertTrue(AccelerationConfig(60, 120).valid)
        assertFalse(AccelerationConfig(0, 95).valid)
        assertFalse(AccelerationConfig(100, 100).valid)
        assertFalse(AccelerationConfig(120, 100).valid)
        assertEquals(listOf(10, 20, 30), AccelerationConfig(0, 30).splitTargets)
        assertEquals(listOf(50, 60, 70, 80, 90, 100), AccelerationConfig(40, 100).splitTargets)
        assertEquals(AccelerationConfig(40, 100), AccelerationConfig(0, 100).withStart(43))
        assertEquals(AccelerationConfig(60, 70), AccelerationConfig(60, 120).withFinal(20))
    }

    @Test fun standingZeroToHundredInterpolatesSplitsDistancePowerAndGearChanges() {
        val engine = AccelerationEngine()
        assertNull(engine.arm(AccelerationConfig(0, 100), 0, 0.0))
        engine.add(sample(0, 0.0, 1, 4.0))
        var at = 250L
        while (engine.state == AccelerationState.ARMED || engine.state == AccelerationState.RUNNING) {
            val t = at / 1000.0
            val speed = 132.0 * (1.0 - exp(-t / 5.4))
            engine.add(sample(at, speed, gearFor(speed), 20.0 + speed * 0.75))
            at += 250L
            assertTrue(at < 30_000L)
        }
        val report = requireNotNull(engine.report)
        assertEquals(AccelerationState.COMPLETED, report.state)
        assertEquals((10..100 step 10).toList(), report.splits.map { it.targetKmh })
        assertTrue(report.durationSec!! in 6.5..9.5)
        assertTrue(report.distanceM in 120.0..260.0)
        assertTrue(report.meanAccelerationMs2!! > 2.5)
        assertTrue(report.maxAccelerationMs2!! > report.meanAccelerationMs2!!)
        assertTrue(report.maxG!! > 0.3)
        assertTrue(report.peakPowerCv!! > 120.0)
        assertTrue(report.meanPowerKw!! > 40.0)
        assertTrue(report.peakTorqueNm!! > 250.0)
        assertEquals(listOf(1 to 2, 2 to 3, 3 to 4),
            report.gearChanges.map { it.fromGear to it.toGear })
        assertEquals(4.0, report.sampleRateHz!!, 0.01)
        assertTrue(report.timingUncertaintySec in 0.1..0.3)
        assertTrue(report.startMethod.contains("1 km/h"))
        assertEquals(100.0, report.samples.last().speedKmh, 0.001)
        assertTrue(report.samples.last().interpolated)
        report.splits.zipWithNext().forEach { (a, b) ->
            assertTrue(b.cumulativeSec > a.cumulativeSec)
            assertTrue(b.segmentSec > 0.0)
            assertTrue(b.distanceM > a.distanceM)
        }
    }

    @Test fun rollingStartAndFinishUseInterpolatedCrossings() {
        val engine = AccelerationEngine()
        assertNull(engine.arm(AccelerationConfig(40, 100), 0, 35.0))
        engine.add(sample(0, 35.0, 2, 50.0))
        engine.add(sample(1000, 45.0, 2, 70.0)) // 40 km/h exactly at 500 ms
        engine.add(sample(2000, 65.0, 2, 85.0))
        engine.add(sample(3000, 85.0, 3, 95.0))
        engine.add(sample(4000, 105.0, 4, 100.0)) // 100 km/h at 3750 ms
        val report = requireNotNull(engine.report)
        assertEquals(AccelerationState.COMPLETED, report.state)
        assertEquals(3.25, report.durationSec!!, 0.001)
        assertEquals(listOf(50, 60, 70, 80, 90, 100), report.splits.map { it.targetKmh })
        assertEquals(0.75, report.splits.first().cumulativeSec, 0.001)
        assertTrue(report.startMethod.contains("40 km/h"))
    }

    @Test fun armRejectsUnsafeOrImpossibleCurrentSpeed() {
        val engine = AccelerationEngine()
        assertNotNull(engine.arm(AccelerationConfig(0, 100), 0, 12.0))
        assertNotNull(engine.arm(AccelerationConfig(40, 100), 0, 60.0))
        assertNotNull(engine.arm(AccelerationConfig(0, 100), 0, null))
        assertEquals(AccelerationState.IDLE, engine.state)
    }

    @Test fun cancelSlowdownTimeoutAndDisconnectDoNotFabricateTimes() {
        val cancelled = AccelerationEngine()
        assertNull(cancelled.arm(AccelerationConfig(0, 100), 0, 0.0))
        cancelled.add(sample(0, 0.0, 1, 4.0))
        cancelled.add(sample(1000, 20.0, 1, 60.0))
        cancelled.cancel(1500)
        assertEquals(AccelerationState.CANCELLED, cancelled.report!!.state)
        assertFalse(cancelled.report!!.completed)

        val slowed = AccelerationEngine()
        assertNull(slowed.arm(AccelerationConfig(0, 100), 0, 0.0))
        slowed.add(sample(0, 0.0, 1, 4.0))
        slowed.add(sample(1000, 60.0, 2, 80.0))
        slowed.add(sample(2000, 40.0, 2, 20.0))
        slowed.add(sample(4500, 39.0, 2, 20.0))
        assertEquals(AccelerationState.INCOMPLETE, slowed.report!!.state)
        assertTrue(slowed.report!!.reason.contains("scesa"))

        val timedOut = AccelerationEngine(timeoutMs = 3_000)
        assertNull(timedOut.arm(AccelerationConfig(0, 100), 0, 0.0))
        timedOut.add(sample(0, 0.0, 1, 4.0))
        timedOut.add(sample(1000, 20.0, 1, 60.0))
        timedOut.add(sample(5000, 30.0, 1, 60.0))
        assertEquals(AccelerationState.INCOMPLETE, timedOut.report!!.state)
        assertTrue(timedOut.report!!.reason.contains("non raggiunta"))

        val disconnected = AccelerationEngine()
        assertNull(disconnected.arm(AccelerationConfig(40, 100), 0, 30.0))
        disconnected.invalidate(1000, "Connessione interrotta durante il test")
        assertEquals(AccelerationState.INCOMPLETE, disconnected.report!!.state)
    }

    @Test fun csvJsonHistoryAndSessionZipContainReportWithoutGpsOrVin() {
        val engine = AccelerationEngine()
        assertNull(engine.arm(AccelerationConfig(0, 60), 0, 0.0))
        engine.add(sample(0, 0.0, 1, 4.0))
        engine.add(sample(1000, 25.0, 1, 70.0))
        engine.add(sample(2000, 48.0, 2, 88.0))
        engine.add(sample(3000, 65.0, 2, 92.0))
        val report = requireNotNull(engine.report)
        val csv = AccelerationExport.csv(report)
        val json = AccelerationExport.json(report)
        assertTrue(csv.contains("elapsed_s,utc_ms,speed_kmh"))
        assertTrue(csv.contains("split_target_kmh,cumulative_s"))
        assertFalse(csv.lowercase().contains("latitude"))
        assertFalse(json.lowercase().contains("vin_included\": true"))
        val parsed = JSONObject(json)
        assertEquals("sky-d-acceleration", parsed.getString("kind"))
        assertEquals(6, parsed.getJSONArray("splits").length())
        assertFalse(parsed.getJSONObject("privacy").getBoolean("gps_included"))
        assertFalse(parsed.getJSONObject("privacy").getBoolean("vin_included"))

        val dir = Files.createTempDirectory("sky-d-accel-test").toFile()
        try {
            val store = AccelerationHistoryStore(File(dir, "storico.json"))
            val history = store.add(report)
            assertEquals(1, history.size)
            assertEquals(report.id, AccelerationHistoryStore.best(history, report.config, "OBD")!!.id)
            assertNull(AccelerationHistoryStore.best(history, report.config, "SIM"))
            assertEquals(1, AccelerationHistoryStore(File(dir, "storico.json")).load().size)

            val jsonFile = File(dir, report.id + ".json").apply { writeText(json) }
            val csvFile = File(dir, report.id + ".csv").apply { writeText(csv) }
            val logger = SessionLogger.create(File(dir, "sessions"), "1.5.7", 16,
                "test", "abc1234")
            logger.attach("acceleration", jsonFile, "Report accelerazione", "acceleration_completed")
            logger.attach("acceleration", csvFile, "Campioni accelerazione", "acceleration_completed")
            logger.log("acceleration_completed", mapOf("range" to report.config.label))
            val output = ByteArrayOutputStream()
            logger.exportZip(output)
            logger.close()
            val entries = linkedMapOf<String, ByteArray>()
            ZipInputStream(output.toByteArray().inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                }
            }
            assertTrue(entries.keys.any { it.startsWith("accelerazioni/") && it.endsWith(".json") })
            assertTrue(entries.keys.any { it.startsWith("accelerazioni/") && it.endsWith(".csv") })
            val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
            assertTrue(manifest.getJSONObject("presence").getBoolean("acceleration"))
            assertEquals(1, manifest.getJSONObject("presence").getInt("acceleration_reports"))
            assertTrue(entries.getValue("riepilogo.txt").toString(Charsets.UTF_8)
                .contains("Accelerazioni: 1 report"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun simulatorLaunchProfileStartsShiftsAndStops() {
        var time = 0L
        val sim = Simulator(extended = true) { time }
        fun read(pid: Int) = requireNotNull(Obd.decode(pid, sim.query(Obd.command(pid))))
        sim.startAccelerationDemo()
        assertEquals(0.0, read(0x0D), 0.0)
        time = 10_000_000_000L // 8 s after launch start: fast, higher gear
        assertTrue(read(0x0D) > 90.0)
        assertTrue(read(0x0C) > 2_500.0)
        assertTrue(read(0x49) > 90.0)
        val gear = Powertrain.read(0xA4, sim.query("01A4")).values["01A4_gear_actual"]
        assertTrue((gear ?: 0.0) >= 3.0)
        time = 31_000_000_000L
        assertEquals(0.0, read(0x0D), 0.0)
    }

    @Test fun layoutFitsPortraitLandscapeAndLargeFontWithoutScrollWeights() {
        // 393x836 dp approximates the real 1080x2400 HONOR screenshot after
        // the compact fullscreen bar; 836x393 is the same device rotated.
        listOf(
            Triple(393f, 836f, 1f), Triple(836f, 393f, 1f),
            Triple(360f, 760f, 1.5f), Triple(800f, 340f, 2f)
        ).forEach { (width, height, fontScale) ->
            val layout = accelerationLayout(width, height, fontScale)
            assertEquals(1f, layout.totalWeight, 0.001f)
            assertEquals(width > height, layout.landscape)
            assertTrue(layout.graphsWeight >= 0.34f)
            assertTrue(layout.safetyWeight > 0f)
            if (layout.landscape) {
                assertEquals(6, layout.headlineColumns)
                assertEquals(1, layout.headlineRows)
                assertEquals(8, layout.paramsColumns)
            } else {
                assertEquals(3, layout.headlineColumns)
                assertEquals(2, layout.headlineRows)
                assertEquals(4, layout.paramsColumns)
                assertEquals(2, layout.paramsRows)
                // Three headline cells are more than twice as wide as the
                // six-column 1.5.7 cells that truncated rpm/gear in the screenshot.
                val headlineCell = (width - 12f) / layout.headlineColumns
                assertTrue(headlineCell >= 110f)
                assertTrue(accelerationTextWidthDp("1334 · 2", accelerationAutoFitSp("1334 · 2", headlineCell - 8f, 19f, 9f)) <= headlineCell - 8f)
                assertTrue(accelerationTextWidthDp("GIRI · MARCIA", 9f) <= headlineCell - 8f)
                val presetCell = (width - 18f) / 4f
                assertTrue(accelerationTextWidthDp("60–120", 11f) <= presetCell - 8f)
                val legendCell = ((width - 9f) / 2f - 8f) / 2f
                assertTrue(accelerationTextWidthDp("Velocità", 8.5f) <= legendCell)
                assertTrue(accelerationTextWidthDp("1334 rpm", 8.5f) <= legendCell)
            }
        }
    }

    @Test fun autoFitKeepsEssentialLabelsAndLongValuesInsideCells() {
        val cases = listOf(
            Triple("⚠ AREA CHIUSA/LEGALE · PASSEGGERO · NON TOCCARE", 381f, 11f),
            Triple("▶ ARMA TEST", 150f, 12f),
            Triple("60–120", 86f, 11f),
            Triple("GIRI · MARCIA", 119f, 9f),
            Triple("1334 · 2", 119f, 19f),
            Triple("CV stimati · 123 kW", 119f, 8.5f),
            Triple("Core rapido", 84f, 19f),
            Triple("tocca: storico", 84f, 8.5f),
            Triple("Giri → velocità", 88f, 8.5f),
            Triple("123 CV · 90 kW", 88f, 8.5f)
        )
        cases.forEach { (text, width, maxSp) ->
            val fitted = accelerationAutoFitSp(text, width, maxSp, minSp = 7f)
            assertTrue("$text at $fitted sp in $width dp",
                accelerationTextWidthDp(text, fitted) <= width + 0.01f)
            assertTrue(fitted >= 7f)
        }
    }
}
