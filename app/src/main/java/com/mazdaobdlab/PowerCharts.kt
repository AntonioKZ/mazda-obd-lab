package com.mazdaobdlab

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Transparent road-power estimate. This is not a dynamometer measurement.
 *
 * Primary model: diesel chemical power (fuel mass flow x lower heating value)
 * multiplied by a load/rpm/temperature dependent brake thermal efficiency.
 * MAF/AFR is a cross-check (or fallback), vehicle dynamics is another check
 * (or last fallback). Calibration is a user multiplier, never hidden.
 */
internal data class PowerInput(
    val fuelGramsPerSecond: Double? = null,
    val mafGramsPerSecond: Double? = null,
    val rpm: Double? = null,
    val pedalPercent: Double? = null,
    val coolantC: Double? = null,
    val speedKmh: Double? = null,
    val accelerationMps2: Double? = null,
    val mapKpa: Double? = null,
    val boostRequestedKpa: Double? = null,
    val railBar: Double? = null,
    val gear: Int? = null,
    val vehicleMassKg: Double = PowerModel.DEFAULT_MASS_KG,
    val calibrationFactor: Double = 1.0
)

internal data class PowerEstimate(
    val engineKw: Double?,
    val wheelKw: Double?,
    val torqueNm: Double?,
    val uncertaintyPercent: Double?,
    val efficiency: Double?,
    val fuelGramsPerSecondUsed: Double?,
    val airFuelRatio: Double?,
    val airModelKw: Double?,
    val dynamicsEngineKw: Double?,
    val source: String,
    val confidence: String
) {
    val engineCv: Double? get() = engineKw?.times(PowerModel.CV_PER_KW)
    val wheelCv: Double? get() = wheelKw?.times(PowerModel.CV_PER_KW)
    val lowKw: Double? get() = if (engineKw != null && uncertaintyPercent != null)
        engineKw * (1.0 - uncertaintyPercent / 100.0) else null
    val highKw: Double? get() = if (engineKw != null && uncertaintyPercent != null)
        engineKw * (1.0 + uncertaintyPercent / 100.0) else null

    fun logFields(): Map<String, Any?> = mapOf(
        "model" to "fuel_lhv_variable_efficiency_v1",
        "engine_kw_estimate" to engineKw,
        "engine_cv_estimate" to engineCv,
        "wheel_kw_estimate" to wheelKw,
        "wheel_cv_estimate" to wheelCv,
        "torque_nm_estimate" to torqueNm,
        "uncertainty_percent" to uncertaintyPercent,
        "low_kw" to lowKw, "high_kw" to highKw,
        "brake_thermal_efficiency_assumed" to efficiency,
        "fuel_gps_used" to fuelGramsPerSecondUsed,
        "air_fuel_ratio" to airFuelRatio,
        "air_model_kw" to airModelKw,
        "dynamics_engine_kw_check" to dynamicsEngineKw,
        "source" to source, "confidence" to confidence,
        "not_dynamometer" to true
    )
}

internal object PowerModel {
    const val DIESEL_LHV_MJ_KG = 42.5 // kJ/g numerically
    const val CV_PER_KW = 1.359621617
    const val DEFAULT_MASS_KG = 1450.0
    const val DRIVETRAIN_EFFICIENCY = 0.88

    private fun valid(value: Double?, min: Double, max: Double): Double? =
        value?.takeIf { it.isFinite() && it in min..max }

    fun loadProxy(input: PowerInput): Double {
        val pedal = valid(input.pedalPercent, 0.0, 100.0)?.div(100.0)
        val fuel = valid(input.fuelGramsPerSecond, 0.0, 30.0)
        val rpm = valid(input.rpm, 300.0, 6000.0)
        val fuelLoad = if (fuel != null && rpm != null)
            (fuel / (rpm / 1000.0) / 2.2).coerceIn(0.0, 1.15) else null
        return max(pedal ?: 0.0, fuelLoad ?: 0.0).coerceIn(0.0, 1.0)
    }

    fun efficiency(input: PowerInput): Double {
        val load = loadProxy(input)
        var eta = 0.17 + 0.19 * load.pow(0.8)
        val rpm = valid(input.rpm, 300.0, 6000.0)
        if (rpm != null) eta -= 0.035 * ((rpm - 2200.0) / 1800.0).pow(2).coerceIn(0.0, 1.6)
        val coolant = valid(input.coolantC, -30.0, 140.0)
        if (coolant != null) eta -= when {
            coolant < 45.0 -> 0.035
            coolant < 65.0 -> 0.022
            coolant < 78.0 -> 0.010
            else -> 0.0
        }
        return eta.coerceIn(0.12, 0.39)
    }

    fun assumedAirFuelRatio(input: PowerInput): Double = 26.0 - 8.0 * loadProxy(input)

    fun dynamicsEngineKw(input: PowerInput): Double? {
        val speedKmh = valid(input.speedKmh, 0.0, 260.0) ?: return null
        val accel = valid(input.accelerationMps2, -6.0, 6.0) ?: return null
        val mass = input.vehicleMassKg.takeIf { it.isFinite() && it in 700.0..3500.0 } ?: return null
        val v = speedKmh / 3.6
        if (v < 2.0) return null
        val inertial = mass * accel * v / 1000.0
        val rolling = 0.010 * mass * 9.80665 * v / 1000.0
        val aero = 0.5 * 1.2 * 0.65 * v.pow(3) / 1000.0
        val wheel = inertial + rolling + aero
        // Negative/near-zero road power cannot identify gross engine power (grade unknown).
        if (wheel < 2.0) return null
        return wheel / DRIVETRAIN_EFFICIENCY
    }

    fun estimate(input: PowerInput): PowerEstimate {
        val calibration = input.calibrationFactor.takeIf { it.isFinite() }
            ?.coerceIn(0.5, 1.8) ?: 1.0
        val eta = efficiency(input)
        val fuel = valid(input.fuelGramsPerSecond, 0.0, 30.0)
        val maf = valid(input.mafGramsPerSecond, 0.0, 300.0)
        val afrAssumed = assumedAirFuelRatio(input)
        val fuelFromAir = maf?.div(afrAssumed)
        val airKw = fuelFromAir?.let { it * DIESEL_LHV_MJ_KG * eta }
        val dynamicsKw = dynamicsEngineKw(input)
        val measuredAfr = if (fuel != null && fuel > 0.05 && maf != null) maf / fuel else null

        var rawKw: Double? = null
        var fuelUsed: Double? = null
        var source = "dati insufficienti"
        var uncertainty: Double? = null
        var confidence = "non disponibile"

        if (fuel != null) {
            fuelUsed = fuel
            rawKw = fuel * DIESEL_LHV_MJ_KG * eta
            source = "portata gasolio 019D/015E × LHV × rendimento stimato"
            uncertainty = 18.0
            confidence = "media"
            if (airKw != null && rawKw > 3.0) {
                val ratio = airKw / rawKw
                if (ratio in 0.70..1.40) {
                    rawKw = rawKw * 0.85 + airKw * 0.15
                    source += " · controllo aria/AFR coerente"
                    uncertainty = 14.0
                    confidence = "media-alta"
                } else {
                    source += " · controllo aria/AFR discordante"
                    uncertainty = 28.0
                    confidence = "bassa"
                }
            }
            if (dynamicsKw != null && rawKw > 10.0) {
                val ratio = dynamicsKw / rawKw
                uncertainty = if (ratio in 0.55..1.65) max(11.0, (uncertainty ?: 18.0) - 3.0)
                    else max(uncertainty ?: 18.0, 30.0)
                source += if (ratio in 0.55..1.65) " · dinamica coerente"
                    else " · dinamica discordante (pendenza ignota)"
            }
        } else if (fuelFromAir != null && airKw != null) {
            fuelUsed = fuelFromAir
            rawKw = airKw
            source = "MAF/AFR stimato × LHV × rendimento stimato"
            uncertainty = 30.0
            confidence = "bassa-media"
        } else if (dynamicsKw != null) {
            rawKw = dynamicsKw
            source = "dinamica veicolo: massa/accelerazione/resistenze stimate"
            uncertainty = 38.0
            confidence = "bassa"
        }

        if (rawKw != null && (input.rpm ?: 0.0) < 1000.0 && (input.speedKmh ?: 0.0) < 2.0) {
            uncertainty = max(uncertainty ?: 25.0, 35.0)
            confidence = "bassa (minimo/fermo)"
        }
        val engineKw = rawKw?.times(calibration)?.coerceIn(0.0, 260.0)
        val wheelKw = engineKw?.times(DRIVETRAIN_EFFICIENCY)
        val rpm = valid(input.rpm, 500.0, 6000.0)
        val torque = if (engineKw != null && rpm != null) engineKw * 9549.296 / rpm else null
        return PowerEstimate(
            engineKw = engineKw, wheelKw = wheelKw, torqueNm = torque,
            uncertaintyPercent = uncertainty, efficiency = if (rawKw == null) null else eta,
            fuelGramsPerSecondUsed = fuelUsed,
            airFuelRatio = measuredAfr ?: if (fuelFromAir != null) afrAssumed else null,
            airModelKw = airKw?.times(calibration),
            dynamicsEngineKw = dynamicsKw?.times(calibration),
            source = source + if (calibration != 1.0) " · calibrazione ×%.2f".format(java.util.Locale.ROOT, calibration) else "",
            confidence = confidence
        )
    }
}

/** EMA smoothing and peaks; raw estimate remains available for logging. */
internal class PowerTracker {
    var smoothed: PowerEstimate? = null
        private set
    var peakSessionKw: Double? = null
        private set
    var peakTripKw: Double? = null
        private set
    private var lastMs: Long? = null

    fun resetTripPeak() { peakTripKw = null }
    fun resetAll() {
        smoothed = null; peakSessionKw = null; peakTripKw = null; lastMs = null
    }

    fun add(elapsedMs: Long, raw: PowerEstimate): PowerEstimate {
        val previous = smoothed
        val dt = lastMs?.let { elapsedMs - it }?.takeIf { it in 1..15000 } ?: 1000L
        val alpha = 1.0 - exp(-dt / 900.0) // about 0.9 s time constant
        val result = if (previous?.engineKw == null || raw.engineKw == null) raw else {
            fun blend(a: Double?, b: Double?): Double? =
                if (a == null || b == null) b ?: a else a + (b - a) * alpha
            raw.copy(
                engineKw = blend(previous.engineKw, raw.engineKw),
                wheelKw = blend(previous.wheelKw, raw.wheelKw),
                torqueNm = blend(previous.torqueNm, raw.torqueNm),
                airModelKw = blend(previous.airModelKw, raw.airModelKw),
                dynamicsEngineKw = blend(previous.dynamicsEngineKw, raw.dynamicsEngineKw)
            )
        }
        smoothed = result
        result.engineKw?.let {
            peakSessionKw = max(peakSessionKw ?: it, it)
            peakTripKw = max(peakTripKw ?: it, it)
        }
        lastMs = elapsedMs
        return result
    }
}

internal data class ChartSample(
    val elapsedMs: Long,
    val values: Map<String, Double?>
)

internal data class ChartMarker(val elapsedMs: Long, val label: String)

internal data class ChartStats(val min: Double?, val max: Double?, val mean: Double?, val count: Int)

internal object ChartMath {
    fun windowSamples(samples: List<ChartSample>, windowMs: Long?, endMs: Long): List<ChartSample> =
        if (windowMs == null) samples.filter { it.elapsedMs <= endMs }
        else samples.filter { it.elapsedMs in (endMs - windowMs)..endMs }

    fun stats(samples: List<ChartSample>, key: String): ChartStats {
        val values = samples.mapNotNull { it.values[key]?.takeIf { v -> v.isFinite() } }
        return ChartStats(values.minOrNull(), values.maxOrNull(),
            if (values.isEmpty()) null else values.average(), values.size)
    }

    /**
     * Bucket downsampling preserving first/min/max/last in each bucket.
     * Nulls and long time gaps remain segment breaks; no false interpolation.
     */
    fun segments(
        samples: List<ChartSample>, key: String, maxPoints: Int = 700,
        gapMs: Long = 6000L
    ): List<List<Pair<Long, Double>>> {
        val points = samples.map { it.elapsedMs to it.values[key]?.takeIf { v -> v.isFinite() } }
        val valid = points.filter { it.second != null }.map { it.first to it.second!! }
        val reduced = if (valid.size <= maxPoints) valid else {
            val buckets = max(1, maxPoints / 4)
            val bucketSize = (valid.size + buckets - 1) / buckets
            valid.chunked(bucketSize).flatMap { bucket ->
                listOf(bucket.first(), bucket.minBy { it.second }, bucket.maxBy { it.second }, bucket.last())
                    .distinct().sortedBy { it.first }
            }
        }
        val nullTimes = points.filter { it.second == null }.map { it.first }
        val result = mutableListOf<MutableList<Pair<Long, Double>>>()
        var previous: Pair<Long, Double>? = null
        for (point in reduced) {
            val gap = previous != null && (point.first - previous.first > gapMs ||
                nullTimes.any { it in previous.first..point.first })
            if (previous == null || gap) result += mutableListOf(point) else result.last() += point
            previous = point
        }
        return result
    }

    fun layoutWeights(landscape: Boolean): List<Float> =
        if (landscape) listOf(0.14f, 0.72f, 0.14f) else listOf(0.16f, 0.70f, 0.14f)

    fun relativeTimeLabel(offsetMs: Long): String {
        val sec = abs(offsetMs) / 1000
        val sign = if (offsetMs < 0) "−" else ""
        return if (sec < 120) "$sign${sec}s" else "$sign${sec / 60}m${(sec % 60).toString().padStart(2, '0')}"
    }
}
