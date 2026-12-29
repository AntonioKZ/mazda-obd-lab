package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PowerChartsTest {
    @Test fun fuelModelKnownScenario() {
        val estimate = PowerModel.estimate(PowerInput(
            fuelGramsPerSecond = 5.0, mafGramsPerSecond = 95.0,
            rpm = 2500.0, pedalPercent = 85.0, coolantC = 90.0,
            speedKmh = 100.0, accelerationMps2 = 1.0, gear = 4))
        assertTrue(estimate.engineKw!! in 68.0..86.0)
        assertTrue(estimate.engineCv!! in 92.0..117.0)
        assertTrue(estimate.wheelKw!! < estimate.engineKw!!)
        assertTrue(estimate.torqueNm!! in 260.0..330.0)
        assertTrue(estimate.uncertaintyPercent!! <= 18.0)
        assertTrue(estimate.source.contains("portata gasolio"))
    }

    @Test fun idleAndMissingDataAreNotInvented() {
        val idle = PowerModel.estimate(PowerInput(
            fuelGramsPerSecond = 0.25, rpm = 800.0, pedalPercent = 0.0,
            coolantC = 88.0, speedKmh = 0.0))
        assertTrue(idle.engineKw!! in 0.5..4.0)
        assertTrue(idle.uncertaintyPercent!! >= 35.0)
        val missing = PowerModel.estimate(PowerInput(rpm = 2000.0, speedKmh = 80.0))
        assertNull(missing.engineKw)
        assertEquals("non disponibile", missing.confidence)
    }

    @Test fun airAndDynamicsFallbacksAndCalibration() {
        val air = PowerModel.estimate(PowerInput(
            mafGramsPerSecond = 80.0, rpm = 2400.0, pedalPercent = 80.0, coolantC = 90.0))
        assertTrue(air.engineKw!! in 50.0..72.0)
        assertTrue(air.source.contains("MAF/AFR"))
        val dynamics = PowerModel.estimate(PowerInput(
            rpm = 2200.0, speedKmh = 72.0, accelerationMps2 = 2.0,
            vehicleMassKg = 1450.0))
        assertTrue(dynamics.engineKw!! in 58.0..78.0)
        val calibrated = PowerModel.estimate(PowerInput(
            fuelGramsPerSecond = 5.0, rpm = 2500.0, pedalPercent = 85.0,
            coolantC = 90.0, calibrationFactor = 1.10))
        val plain = PowerModel.estimate(PowerInput(
            fuelGramsPerSecond = 5.0, rpm = 2500.0, pedalPercent = 85.0, coolantC = 90.0))
        assertEquals(plain.engineKw!! * 1.10, calibrated.engineKw!!, 0.001)
    }

    @Test fun trackerSmoothsAndPeaksResetTripOnly() {
        val tracker = PowerTracker()
        fun estimate(kw: Double) = PowerModel.estimate(PowerInput(
            fuelGramsPerSecond = kw / 15.0, rpm = 2500.0,
            pedalPercent = 80.0, coolantC = 90.0))
        val first = tracker.add(0, estimate(75.0))
        val second = tracker.add(1000, estimate(30.0))
        assertTrue(second.engineKw!! > 30.0)
        assertTrue(second.engineKw!! < first.engineKw!!)
        assertEquals(first.engineKw, tracker.peakSessionKw)
        tracker.resetTripPeak()
        assertNull(tracker.peakTripKw)
        assertNotNull(tracker.peakSessionKw)
    }

    @Test fun chartWindowStatsGapsAndDownsampling() {
        val samples = (0..1000).map { i ->
            ChartSample(i * 1000L, mapOf(
                "power_kw" to if (i == 500) null else (i % 100).toDouble(),
                "speed_kmh" to 50.0))
        }
        assertEquals(31, ChartMath.windowSamples(samples, 30_000, 100_000).size)
        val stats = ChartMath.stats(samples.take(101), "power_kw")
        assertEquals(0.0, stats.min!!, 0.001)
        assertEquals(99.0, stats.max!!, 0.001)
        assertTrue(stats.mean!! in 48.0..51.0)
        val segments = ChartMath.segments(samples, "power_kw", maxPoints = 80)
        assertTrue(segments.sumOf { it.size } <= 100)
        assertTrue(segments.size >= 2) // null at 500 s is a break, not interpolation
        assertEquals(1f, ChartMath.layoutWeights(false).sum(), 0.001f)
        assertEquals(1f, ChartMath.layoutWeights(true).sum(), 0.001f)
        assertEquals("−2m00", ChartMath.relativeTimeLabel(-120_000))
    }

    @Test fun launcherIconResourcesExist() {
        val res = listOf(
            File("app/src/main/res"), File("src/main/res"),
            File(System.getProperty("user.dir"), "app/src/main/res")
        ).firstOrNull { it.exists() } ?: return
        assertTrue(File(res, "mipmap-anydpi-v26/ic_launcher.xml").exists())
        assertTrue(File(res, "drawable/ic_launcher_foreground.xml").exists())
        listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi").forEach { density ->
            val icon = File(res, "mipmap-$density/ic_launcher.png")
            assertTrue(icon.exists() && icon.length() > 1000)
        }
        val manifest = listOf(File("app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml")).firstOrNull { it.exists() }?.readText().orEmpty()
        if (manifest.isNotEmpty()) {
            assertTrue(manifest.contains("@mipmap/ic_launcher"))
            assertTrue(manifest.contains("@mipmap/ic_launcher_round"))
        }
    }
}
