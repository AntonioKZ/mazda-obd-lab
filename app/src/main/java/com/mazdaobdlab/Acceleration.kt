package com.mazdaobdlab

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Misura accelerazioni da campioni OBD/simulatore.
 *
 * Non è un cronometro GPS né un banco prova: la velocità OBD è quantizzata
 * (tipicamente 1 km/h) e i timestamp sono quelli delle risposte ELM. Tutti i
 * tempi di attraversamento sono interpolati linearmente fra due campioni e il
 * report dichiara frequenza, latenza e incertezza.
 */
data class AccelerationConfig(val startKmh: Int = 0, val finalKmh: Int = 100) {
    val valid: Boolean get() = startKmh in 0..190 && finalKmh in 10..200 &&
        startKmh % 10 == 0 && finalKmh % 10 == 0 && finalKmh > startKmh
    val rolling: Boolean get() = startKmh > 0
    val label: String get() = "$startKmh–$finalKmh km/h"
    val splitTargets: List<Int> get() = if (!valid) emptyList()
        else (startKmh + 10..finalKmh step 10).toList()

    fun withStart(value: Int): AccelerationConfig {
        val start = value.coerceIn(0, 190).let { (it / 10) * 10 }
        return copy(startKmh = start,
            finalKmh = max(finalKmh, start + 10).coerceAtMost(200))
    }

    fun withFinal(value: Int): AccelerationConfig {
        val final = value.coerceIn(10, 200).let { (it / 10) * 10 }
        return copy(finalKmh = max(final, startKmh + 10).coerceAtMost(200))
    }
}

enum class AccelerationState { IDLE, ARMED, RUNNING, COMPLETED, CANCELLED, INCOMPLETE }

data class AccelerationSample(
    val elapsedMs: Long,
    val utcMs: Long,
    val speedKmh: Double,
    val rpm: Double? = null,
    val gear: Int? = null,
    val gearSource: String = "",
    val pedalPct: Double? = null,
    val powerKw: Double? = null,
    val powerCv: Double? = null,
    val wheelPowerKw: Double? = null,
    val torqueNm: Double? = null,
    val powerUncertaintyPct: Double? = null,
    val powerSource: String = "",
    val mapKpa: Double? = null,
    val boostRequestedKpa: Double? = null,
    val railBar: Double? = null,
    val mafGps: Double? = null,
    val egtC: Double? = null,
    val coolantC: Double? = null,
    val oilC: Double? = null,
    val ecuVoltage: Double? = null,
    val adapterVoltage: Double? = null,
    val dpfTriggerPct: Double? = null,
    val dpfPmGL: Double? = null,
    val dpfDistanceKm: Double? = null,
    val dpfRegenCount: Double? = null,
    val dpfRegenFlag: Double? = null,
    val dpfDeltaPKpa: Double? = null,
    val source: String = "OBD",
    val profile: String = "",
    val cyclePeriodMs: Long? = null,
    val speedLatencyMs: Long? = null,
    val interpolated: Boolean = false
)

data class AccelerationSplit(
    val targetKmh: Int,
    val cumulativeSec: Double,
    val segmentSec: Double,
    val distanceM: Double,
    val rpm: Double?,
    val gear: Int?,
    val powerKw: Double?
)

data class AccelerationGearChange(
    val atSec: Double,
    val fromGear: Int,
    val toGear: Int,
    val speedKmh: Double,
    val rpm: Double?
)

data class AccelerationChannelStats(
    val count: Int,
    val min: Double?,
    val mean: Double?,
    val max: Double?
)

data class AccelerationReport(
    val id: String,
    val config: AccelerationConfig,
    val state: AccelerationState,
    val reason: String,
    val startedUtcMs: Long,
    val finishedUtcMs: Long,
    val durationSec: Double?,
    val distanceM: Double,
    val meanAccelerationMs2: Double?,
    val maxAccelerationMs2: Double?,
    val maxSpeedKmh: Double?,
    val maxRpm: Double?,
    val peakPowerKw: Double?,
    val meanPowerKw: Double?,
    val peakPowerCv: Double?,
    val meanPowerCv: Double?,
    val peakTorqueNm: Double?,
    val meanTorqueNm: Double?,
    val splits: List<AccelerationSplit>,
    val gearChanges: List<AccelerationGearChange>,
    val samples: List<AccelerationSample>,
    val sampleCount: Int,
    val medianIntervalMs: Double?,
    val sampleRateHz: Double?,
    val medianLatencyMs: Double?,
    val timingUncertaintySec: Double,
    val source: String,
    val profile: String,
    val startMethod: String,
    val channels: Map<String, AccelerationChannelStats>
) {
    val meanG: Double? get() = meanAccelerationMs2?.div(9.80665)
    val maxG: Double? get() = maxAccelerationMs2?.div(9.80665)
    val completed: Boolean get() = state == AccelerationState.COMPLETED
}

class AccelerationEngine(
    private val timeoutMs: Long = 90_000L,
    private val armedTimeoutMs: Long = 180_000L
) {
    var config: AccelerationConfig = AccelerationConfig()
        private set
    var state: AccelerationState = AccelerationState.IDLE
        private set
    var reason: String = ""
        private set
    var report: AccelerationReport? = null
        private set
    var liveSplits: List<AccelerationSplit> = emptyList()
        private set
    var liveGearChanges: List<AccelerationGearChange> = emptyList()
        private set
    var distanceM: Double = 0.0
        private set
    var currentAccelerationMs2: Double? = null
        private set
    var maxAccelerationMs2: Double? = null
        private set
    var launchDetectedAtMs: Long? = null
        private set

    private val preRoll = mutableListOf<AccelerationSample>()
    private val runSamples = mutableListOf<AccelerationSample>()
    private var armedAtMs: Long = 0L
    private var startAtMs: Double? = null
    private var startUtcMs: Long = 0L
    private var lastSample: AccelerationSample? = null
    private var lastGear: Int? = null
    private var smoothedAcceleration: Double? = null
    private var peakSpeedSinceStart: Double = 0.0
    private var belowSinceMs: Long? = null

    val samples: List<AccelerationSample> get() = runSamples.toList()
    val startElapsedMs: Double? get() = startAtMs
    val active: Boolean get() = state == AccelerationState.ARMED || state == AccelerationState.RUNNING

    fun arm(newConfig: AccelerationConfig, nowMs: Long, currentSpeedKmh: Double?): String? {
        if (!newConfig.valid) return "Intervallo non valido: usa passi di 10 km/h e finale maggiore dell'iniziale."
        if (currentSpeedKmh == null) return "Velocità non disponibile: collega OBD o simulatore prima di armare."
        if (newConfig.startKmh == 0 && currentSpeedKmh > 2.0)
            return "Per partire da fermo la velocità deve essere 0–2 km/h (ora ${fmt(currentSpeedKmh, 0)} km/h)."
        if (newConfig.rolling && currentSpeedKmh > newConfig.startKmh + 5.0)
            return "Sei già sopra ${newConfig.startKmh} km/h: rallenta sotto la soglia e riarma da passeggero/area chiusa."
        config = newConfig
        state = AccelerationState.ARMED
        reason = if (newConfig.rolling)
            "Armato rolling: il cronometro parte all'attraversamento interpolato di ${newConfig.startKmh} km/h."
        else "Armato da fermo: il cronometro parte al primo movimento sostenuto (soglia interpolata 1 km/h)."
        report = null
        liveSplits = emptyList()
        liveGearChanges = emptyList()
        distanceM = 0.0
        currentAccelerationMs2 = null
        maxAccelerationMs2 = null
        launchDetectedAtMs = null
        preRoll.clear()
        runSamples.clear()
        armedAtMs = nowMs
        startAtMs = null
        lastSample = null
        lastGear = null
        smoothedAcceleration = null
        peakSpeedSinceStart = 0.0
        belowSinceMs = null
        return null
    }

    fun cancel(nowMs: Long, why: String = "Annullato dall'utente") {
        if (!active) return
        state = AccelerationState.CANCELLED
        reason = why
        report = buildReport(state, why, nowMs)
    }

    fun invalidate(nowMs: Long, why: String) {
        if (!active) return
        state = AccelerationState.INCOMPLETE
        reason = why
        report = buildReport(state, why, nowMs)
    }

    fun reset() {
        state = AccelerationState.IDLE
        reason = ""
        report = null
        liveSplits = emptyList()
        liveGearChanges = emptyList()
        distanceM = 0.0
        currentAccelerationMs2 = null
        maxAccelerationMs2 = null
        launchDetectedAtMs = null
        preRoll.clear(); runSamples.clear(); lastSample = null; startAtMs = null
    }

    /** Returns true when state/report changed materially. */
    fun add(sample: AccelerationSample): Boolean {
        if (!active) return false
        if (state == AccelerationState.ARMED && sample.elapsedMs - armedAtMs > armedTimeoutMs) {
            invalidate(sample.elapsedMs, "Timeout in attesa della partenza")
            return true
        }
        if (state == AccelerationState.ARMED) return addArmed(sample)
        return addRunning(sample)
    }

    private fun addArmed(sample: AccelerationSample): Boolean {
        val previous = preRoll.lastOrNull()
        preRoll += sample
        while (preRoll.size > 2 && sample.elapsedMs - preRoll.first().elapsedMs > 6_000L) preRoll.removeAt(0)
        val threshold = if (config.rolling) config.startKmh.toDouble() else 1.0
        val pedalLaunch = (sample.pedalPct ?: 0.0) >= 55.0 && (sample.rpm ?: 0.0) >= 1_800.0
        if (launchDetectedAtMs == null && pedalLaunch) launchDetectedAtMs = sample.elapsedMs
        val crossed = previous != null && previous.speedKmh < threshold && sample.speedKmh >= threshold
        val standingJump = !config.rolling && previous != null && previous.speedKmh <= 0.5 &&
            sample.speedKmh >= 3.0 && (pedalLaunch || (sample.rpm ?: 0.0) >= 1_500.0)
        if (!crossed && !standingJump) {
            lastSample = sample
            return launchDetectedAtMs == sample.elapsedMs
        }
        val prev = previous!!
        val startMs = interpolateTime(prev, sample, threshold)
        val startSample = interpolateSample(prev, sample, threshold, startMs)
        startAtMs = startMs
        startUtcMs = startSample.utcMs
        state = AccelerationState.RUNNING
        reason = "Test in corso: nessuna interazione richiesta fino al report automatico."
        runSamples.clear()
        runSamples += startSample
        distanceM = 0.0
        peakSpeedSinceStart = startSample.speedKmh
        lastGear = startSample.gear?.takeIf { it in 1..6 }
        lastSample = startSample
        // The current sample is after the interpolated start: integrate the partial segment too.
        return addRunning(sample, alreadyStarted = true)
    }

    private fun addRunning(sample: AccelerationSample, alreadyStarted: Boolean = false): Boolean {
        val start = startAtMs ?: return false
        if (sample.elapsedMs - start > timeoutMs) {
            invalidate(sample.elapsedMs, "Velocità finale non raggiunta entro ${timeoutMs / 1000} s")
            return true
        }
        val previous = runSamples.lastOrNull()
        if (previous != null && sample.elapsedMs <= previous.elapsedMs) return false
        if (previous != null) {
            val dtSec = (sample.elapsedMs - previous.elapsedMs) / 1000.0
            if (dtSec > 0.0) {
                distanceM += (previous.speedKmh + sample.speedKmh) / 2.0 / 3.6 * dtSec
                val rawAccel = (sample.speedKmh - previous.speedKmh) / 3.6 / dtSec
                // Quantizzazione OBD: smoothing e clamp prudente, dichiarato nel report.
                val clamped = rawAccel.coerceIn(-12.0, 12.0)
                smoothedAcceleration = smoothedAcceleration?.let { it * 0.55 + clamped * 0.45 } ?: clamped
                currentAccelerationMs2 = smoothedAcceleration
                if ((smoothedAcceleration ?: 0.0) > 0.0)
                    maxAccelerationMs2 = max(maxAccelerationMs2 ?: 0.0, smoothedAcceleration!!)
            }
        }
        runSamples += sample
        peakSpeedSinceStart = max(peakSpeedSinceStart, sample.speedKmh)
        updateGearChange(sample)
        updateSplits()

        if (previous != null && previous.speedKmh < config.finalKmh && sample.speedKmh >= config.finalKmh) {
            finishAtTarget(previous, sample)
            return true
        }
        // Material slowdown before target: do not fabricate a time.
        if (peakSpeedSinceStart >= config.startKmh + 20.0 &&
            sample.speedKmh < peakSpeedSinceStart - 15.0) {
            val since = belowSinceMs ?: sample.elapsedMs.also { belowSinceMs = it }
            if (sample.elapsedMs - since >= 2_000L) {
                invalidate(sample.elapsedMs, "Velocità scesa di oltre 15 km/h prima del traguardo")
                return true
            }
        } else belowSinceMs = null
        lastSample = sample
        return true
    }

    private fun updateGearChange(sample: AccelerationSample) {
        val gear = sample.gear?.takeIf { it in 1..6 } ?: return
        val old = lastGear
        if (old != null && old != gear) {
            val start = startAtMs ?: return
            liveGearChanges = liveGearChanges + AccelerationGearChange(
                atSec = (sample.elapsedMs - start) / 1000.0,
                fromGear = old, toGear = gear,
                speedKmh = sample.speedKmh, rpm = sample.rpm
            )
        }
        lastGear = gear
    }

    private fun updateSplits() {
        val start = startAtMs ?: return
        val splits = mutableListOf<AccelerationSplit>()
        var previousTime = 0.0
        var distanceAtPrevious = 0.0
        // Recompute from samples: robust and identical live/final.
        var integrated = 0.0
        val distanceByIndex = DoubleArray(runSamples.size)
        for (i in 1 until runSamples.size) {
            val a = runSamples[i - 1]; val b = runSamples[i]
            integrated += (a.speedKmh + b.speedKmh) / 2.0 / 3.6 *
                ((b.elapsedMs - a.elapsedMs) / 1000.0).coerceAtLeast(0.0)
            distanceByIndex[i] = integrated
        }
        for (target in config.splitTargets) {
            var found: AccelerationSplit? = null
            for (i in 1 until runSamples.size) {
                val a = runSamples[i - 1]; val b = runSamples[i]
                if (a.speedKmh < target && b.speedKmh >= target) {
                    val tMs = interpolateTime(a, b, target.toDouble())
                    val fraction = if (b.elapsedMs == a.elapsedMs) 1.0
                        else ((tMs - a.elapsedMs) / (b.elapsedMs - a.elapsedMs)).coerceIn(0.0, 1.0)
                    val partialDistance = (a.speedKmh + target) / 2.0 / 3.6 *
                        ((tMs - a.elapsedMs) / 1000.0).coerceAtLeast(0.0)
                    val splitDistance = distanceByIndex[i - 1] + partialDistance
                    val cumulative = (tMs - start) / 1000.0
                    val interp = interpolateSample(a, b, target.toDouble(), tMs)
                    found = AccelerationSplit(
                        targetKmh = target,
                        cumulativeSec = cumulative,
                        segmentSec = cumulative - previousTime,
                        distanceM = splitDistance,
                        rpm = interp.rpm, gear = interp.gear, powerKw = interp.powerKw
                    )
                    previousTime = cumulative
                    distanceAtPrevious = splitDistance
                    break
                }
            }
            if (found == null) break
            splits += found
        }
        liveSplits = splits
    }

    private fun finishAtTarget(previous: AccelerationSample, sample: AccelerationSample) {
        val finishMs = interpolateTime(previous, sample, config.finalKmh.toDouble())
        val finishSample = interpolateSample(previous, sample, config.finalKmh.toDouble(), finishMs)
        // Replace the overshoot sample with the exact interpolated finish for report/graphs.
        if (runSamples.lastOrNull() == sample) runSamples.removeAt(runSamples.lastIndex)
        // Distance up to finish (distanceM currently includes overshoot segment).
        val overshootDistance = (previous.speedKmh + sample.speedKmh) / 2.0 / 3.6 *
            ((sample.elapsedMs - previous.elapsedMs) / 1000.0)
        val finishDistance = (previous.speedKmh + config.finalKmh) / 2.0 / 3.6 *
            ((finishMs - previous.elapsedMs) / 1000.0).coerceAtLeast(0.0)
        distanceM = (distanceM - overshootDistance + finishDistance).coerceAtLeast(0.0)
        runSamples += finishSample
        updateGearChange(finishSample)
        updateSplits()
        state = AccelerationState.COMPLETED
        reason = "Velocità finale raggiunta: report automatico completato."
        report = buildReport(state, reason, finishSample.elapsedMs)
    }

    fun elapsedSec(nowMs: Long): Double? = startAtMs?.let { (nowMs - it) / 1000.0 }?.coerceAtLeast(0.0)

    private fun buildReport(finalState: AccelerationState, why: String, finishedMs: Long): AccelerationReport {
        val start = startAtMs
        val duration = if (start != null && finalState == AccelerationState.COMPLETED)
            ((runSamples.lastOrNull()?.elapsedMs ?: finishedMs) - start) / 1000.0
        else if (start != null) (finishedMs - start) / 1000.0 else null
        val intervals = runSamples.zipWithNext { a, b -> (b.elapsedMs - a.elapsedMs).toDouble() }
            .filter { it > 0.0 }
        val medianInterval = median(intervals)
        val latencies = runSamples.mapNotNull { it.speedLatencyMs?.toDouble() }
        val medianLatency = median(latencies)
        val uncertainty = ((medianInterval ?: 500.0) / 2000.0) +
            ((medianLatency ?: 0.0) / 1000.0) + 0.03
        val meanAccel = if (duration != null && duration > 0.0 && finalState == AccelerationState.COMPLETED)
            (config.finalKmh - max(config.startKmh, 1)) / 3.6 / duration else null
        fun stats(selector: (AccelerationSample) -> Double?): AccelerationChannelStats {
            val values = runSamples.mapNotNull(selector).filter { it.isFinite() }
            return AccelerationChannelStats(values.size, values.minOrNull(),
                if (values.isEmpty()) null else values.average(), values.maxOrNull())
        }
        fun timeWeighted(selector: (AccelerationSample) -> Double?): Double? {
            var weighted = 0.0; var total = 0.0
            for (i in 1 until runSamples.size) {
                val a = selector(runSamples[i - 1]); val b = selector(runSamples[i])
                if (a == null || b == null) continue
                val dt = (runSamples[i].elapsedMs - runSamples[i - 1].elapsedMs) / 1000.0
                if (dt <= 0.0) continue
                weighted += (a + b) / 2.0 * dt; total += dt
            }
            return if (total > 0.0) weighted / total else stats(selector).mean
        }
        val channels = linkedMapOf(
            "speed_kmh" to stats { it.speedKmh },
            "rpm" to stats { it.rpm },
            "pedal_pct" to stats { it.pedalPct },
            "power_kw" to stats { it.powerKw },
            "power_cv" to stats { it.powerCv },
            "wheel_power_kw" to stats { it.wheelPowerKw },
            "torque_nm" to stats { it.torqueNm },
            "map_kpa" to stats { it.mapKpa },
            "boost_requested_kpa" to stats { it.boostRequestedKpa },
            "rail_bar" to stats { it.railBar },
            "maf_gps" to stats { it.mafGps },
            "egt_c" to stats { it.egtC },
            "coolant_c" to stats { it.coolantC },
            "oil_c" to stats { it.oilC },
            "ecu_voltage" to stats { it.ecuVoltage },
            "adapter_voltage" to stats { it.adapterVoltage },
            "dpf_trigger_pct" to stats { it.dpfTriggerPct },
            "dpf_pm_g_l" to stats { it.dpfPmGL },
            "dpf_distance_km" to stats { it.dpfDistanceKm },
            "dpf_delta_p_kpa" to stats { it.dpfDeltaPKpa }
        )
        val first = runSamples.firstOrNull()
        return AccelerationReport(
            id = "accel-${(first?.utcMs ?: System.currentTimeMillis())}-${config.startKmh}-${config.finalKmh}",
            config = config,
            state = finalState,
            reason = why,
            startedUtcMs = first?.utcMs ?: startUtcMs,
            finishedUtcMs = runSamples.lastOrNull()?.utcMs ?: System.currentTimeMillis(),
            durationSec = duration,
            distanceM = distanceM,
            meanAccelerationMs2 = meanAccel,
            maxAccelerationMs2 = maxAccelerationMs2,
            maxSpeedKmh = runSamples.maxOfOrNull { it.speedKmh },
            maxRpm = runSamples.mapNotNull { it.rpm }.maxOrNull(),
            peakPowerKw = channels["power_kw"]?.max,
            meanPowerKw = timeWeighted { it.powerKw },
            peakPowerCv = channels["power_cv"]?.max,
            meanPowerCv = timeWeighted { it.powerCv },
            peakTorqueNm = channels["torque_nm"]?.max,
            meanTorqueNm = timeWeighted { it.torqueNm },
            splits = liveSplits,
            gearChanges = liveGearChanges,
            samples = runSamples.toList(),
            sampleCount = runSamples.size,
            medianIntervalMs = medianInterval,
            sampleRateHz = medianInterval?.takeIf { it > 0.0 }?.let { 1000.0 / it },
            medianLatencyMs = medianLatency,
            timingUncertaintySec = uncertainty,
            source = first?.source ?: "",
            profile = first?.profile ?: "",
            startMethod = if (config.rolling)
                "Attraversamento interpolato di ${config.startKmh} km/h"
            else "Primo movimento sostenuto, soglia interpolata 1 km/h (non rollout GPS)",
            channels = channels
        )
    }

    companion object {
        fun interpolateTime(a: AccelerationSample, b: AccelerationSample, targetKmh: Double): Double {
            val dv = b.speedKmh - a.speedKmh
            if (abs(dv) < 1e-9) return b.elapsedMs.toDouble()
            val fraction = ((targetKmh - a.speedKmh) / dv).coerceIn(0.0, 1.0)
            return a.elapsedMs + fraction * (b.elapsedMs - a.elapsedMs)
        }

        fun interpolateSample(a: AccelerationSample, b: AccelerationSample,
                              targetKmh: Double, atMs: Double): AccelerationSample {
            val fraction = if (b.elapsedMs == a.elapsedMs) 1.0
                else ((atMs - a.elapsedMs) / (b.elapsedMs - a.elapsedMs)).coerceIn(0.0, 1.0)
            fun mix(x: Double?, y: Double?): Double? = when {
                x != null && y != null -> x + (y - x) * fraction
                fraction < 0.5 -> x ?: y
                else -> y ?: x
            }
            return b.copy(
                elapsedMs = atMs.toLong(),
                utcMs = a.utcMs + ((b.utcMs - a.utcMs) * fraction).toLong(),
                speedKmh = targetKmh,
                rpm = mix(a.rpm, b.rpm),
                gear = if (fraction < 0.5) a.gear ?: b.gear else b.gear ?: a.gear,
                pedalPct = mix(a.pedalPct, b.pedalPct),
                powerKw = mix(a.powerKw, b.powerKw),
                powerCv = mix(a.powerCv, b.powerCv),
                wheelPowerKw = mix(a.wheelPowerKw, b.wheelPowerKw),
                torqueNm = mix(a.torqueNm, b.torqueNm),
                mapKpa = mix(a.mapKpa, b.mapKpa),
                boostRequestedKpa = mix(a.boostRequestedKpa, b.boostRequestedKpa),
                railBar = mix(a.railBar, b.railBar),
                mafGps = mix(a.mafGps, b.mafGps),
                egtC = mix(a.egtC, b.egtC),
                coolantC = mix(a.coolantC, b.coolantC),
                oilC = mix(a.oilC, b.oilC),
                ecuVoltage = mix(a.ecuVoltage, b.ecuVoltage),
                adapterVoltage = mix(a.adapterVoltage, b.adapterVoltage),
                dpfTriggerPct = mix(a.dpfTriggerPct, b.dpfTriggerPct),
                dpfPmGL = mix(a.dpfPmGL, b.dpfPmGL),
                dpfDistanceKm = mix(a.dpfDistanceKm, b.dpfDistanceKm),
                dpfDeltaPKpa = mix(a.dpfDeltaPKpa, b.dpfDeltaPKpa),
                interpolated = true
            )
        }

        fun median(values: List<Double>): Double? {
            if (values.isEmpty()) return null
            val sorted = values.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[middle]
            else (sorted[middle - 1] + sorted[middle]) / 2.0
        }
    }
}

object AccelerationExport {
    fun csv(report: AccelerationReport): String = buildString {
        appendLine("# Sky-D Cockpit accelerazione ${report.config.label}; stato=${report.state}; sorgente=${report.source}; profilo=${report.profile}")
        appendLine("# Tempo totale s=${report.durationSec ?: ""}; distanza m=${fmt(report.distanceM, 2)}; incertezza tempo s=±${fmt(report.timingUncertaintySec, 3)}; potenza stimata non banco prova; niente GPS/VIN")
        appendLine("elapsed_s,utc_ms,speed_kmh,rpm,gear,gear_source,pedal_pct,power_kw,power_cv,wheel_power_kw,torque_nm,power_uncertainty_pct,power_source,map_kpa,boost_requested_kpa,rail_bar,maf_gps,egt_c,coolant_c,oil_c,ecu_voltage,adapter_voltage,dpf_trigger_pct,dpf_pm_g_l,dpf_distance_km,dpf_regen_count,dpf_regen_flag,dpf_delta_p_kpa,cycle_period_ms,speed_latency_ms,interpolated")
        val startMs = report.samples.firstOrNull()?.elapsedMs ?: 0L
        report.samples.forEach { s ->
            fun n(v: Double?, digits: Int = 3): String = v?.let { fmt(it, digits) } ?: ""
            appendLine(listOf(
                fmt((s.elapsedMs - startMs) / 1000.0, 3), s.utcMs.toString(), n(s.speedKmh, 2),
                n(s.rpm, 0), s.gear?.toString() ?: "", csvSafe(s.gearSource), n(s.pedalPct, 1),
                n(s.powerKw, 2), n(s.powerCv, 2), n(s.wheelPowerKw, 2), n(s.torqueNm, 1),
                n(s.powerUncertaintyPct, 1), csvSafe(s.powerSource), n(s.mapKpa, 1),
                n(s.boostRequestedKpa, 1), n(s.railBar, 1), n(s.mafGps, 2), n(s.egtC, 1),
                n(s.coolantC, 1), n(s.oilC, 1), n(s.ecuVoltage, 3), n(s.adapterVoltage, 3),
                n(s.dpfTriggerPct, 2), n(s.dpfPmGL, 4), n(s.dpfDistanceKm, 2),
                n(s.dpfRegenCount, 0), n(s.dpfRegenFlag, 0), n(s.dpfDeltaPKpa, 3),
                s.cyclePeriodMs?.toString() ?: "", s.speedLatencyMs?.toString() ?: "",
                if (s.interpolated) "1" else "0"
            ).joinToString(","))
        }
        appendLine()
        appendLine("split_target_kmh,cumulative_s,segment_s,distance_m,rpm,gear,power_kw")
        report.splits.forEach { split ->
            appendLine("${split.targetKmh},${fmt(split.cumulativeSec, 3)},${fmt(split.segmentSec, 3)}," +
                "${fmt(split.distanceM, 2)},${split.rpm?.let { fmt(it, 0) } ?: ""},${split.gear ?: ""}," +
                "${split.powerKw?.let { fmt(it, 2) } ?: ""}")
        }
    }

    fun json(report: AccelerationReport): String {
        fun num(value: Double?): Any = value?.takeIf { it.isFinite() } ?: JSONObject.NULL
        val root = JSONObject()
            .put("schema", 1)
            .put("kind", "sky-d-acceleration")
            .put("id", report.id)
            .put("state", report.state.name)
            .put("reason", report.reason)
            .put("start_kmh", report.config.startKmh)
            .put("final_kmh", report.config.finalKmh)
            .put("started_utc_ms", report.startedUtcMs)
            .put("finished_utc_ms", report.finishedUtcMs)
            .put("duration_s", num(report.durationSec))
            .put("distance_m", report.distanceM)
            .put("mean_acceleration_ms2", num(report.meanAccelerationMs2))
            .put("max_acceleration_ms2", num(report.maxAccelerationMs2))
            .put("mean_g", num(report.meanG))
            .put("max_g", num(report.maxG))
            .put("peak_power_kw_estimated", num(report.peakPowerKw))
            .put("mean_power_kw_estimated", num(report.meanPowerKw))
            .put("peak_power_cv_estimated", num(report.peakPowerCv))
            .put("mean_power_cv_estimated", num(report.meanPowerCv))
            .put("peak_torque_nm_estimated", num(report.peakTorqueNm))
            .put("mean_torque_nm_estimated", num(report.meanTorqueNm))
            .put("sample_count", report.sampleCount)
            .put("median_interval_ms", num(report.medianIntervalMs))
            .put("sample_rate_hz", num(report.sampleRateHz))
            .put("median_speed_latency_ms", num(report.medianLatencyMs))
            .put("timing_uncertainty_s", report.timingUncertaintySec)
            .put("source", report.source)
            .put("profile", report.profile)
            .put("start_method", report.startMethod)
            .put("safety", "Solo area chiusa/legale, passeggero, nessuna interazione in movimento")
            .put("privacy", JSONObject().put("gps_included", false).put("vin_included", false))
        root.put("splits", JSONArray().also { array ->
            report.splits.forEach { split ->
                array.put(JSONObject()
                    .put("target_kmh", split.targetKmh)
                    .put("cumulative_s", split.cumulativeSec)
                    .put("segment_s", split.segmentSec)
                    .put("distance_m", split.distanceM)
                    .put("rpm", num(split.rpm))
                    .put("gear", split.gear ?: JSONObject.NULL)
                    .put("power_kw_estimated", num(split.powerKw)))
            }
        })
        root.put("gear_changes", JSONArray().also { array ->
            report.gearChanges.forEach { change ->
                array.put(JSONObject().put("at_s", change.atSec)
                    .put("from_gear", change.fromGear).put("to_gear", change.toGear)
                    .put("speed_kmh", change.speedKmh).put("rpm", num(change.rpm)))
            }
        })
        root.put("channels", JSONObject().also { channels ->
            report.channels.forEach { (name, stats) ->
                channels.put(name, JSONObject().put("count", stats.count)
                    .put("min", num(stats.min)).put("mean", num(stats.mean)).put("max", num(stats.max)))
            }
        })
        val startMs = report.samples.firstOrNull()?.elapsedMs ?: 0L
        root.put("samples", JSONArray().also { array ->
            report.samples.forEach { s ->
                array.put(JSONObject()
                    .put("elapsed_s", (s.elapsedMs - startMs) / 1000.0)
                    .put("utc_ms", s.utcMs).put("speed_kmh", s.speedKmh)
                    .put("rpm", num(s.rpm)).put("gear", s.gear ?: JSONObject.NULL)
                    .put("gear_source", s.gearSource).put("pedal_pct", num(s.pedalPct))
                    .put("power_kw_estimated", num(s.powerKw))
                    .put("power_cv_estimated", num(s.powerCv))
                    .put("wheel_power_kw_estimated", num(s.wheelPowerKw))
                    .put("torque_nm_estimated", num(s.torqueNm))
                    .put("power_uncertainty_pct", num(s.powerUncertaintyPct))
                    .put("power_source", s.powerSource)
                    .put("map_kpa", num(s.mapKpa))
                    .put("boost_requested_kpa", num(s.boostRequestedKpa))
                    .put("rail_bar", num(s.railBar)).put("maf_gps", num(s.mafGps))
                    .put("egt_c", num(s.egtC)).put("coolant_c", num(s.coolantC))
                    .put("oil_c", num(s.oilC)).put("ecu_voltage", num(s.ecuVoltage))
                    .put("adapter_voltage", num(s.adapterVoltage))
                    .put("dpf_trigger_pct", num(s.dpfTriggerPct))
                    .put("dpf_pm_g_l", num(s.dpfPmGL))
                    .put("dpf_distance_km", num(s.dpfDistanceKm))
                    .put("dpf_regen_count", num(s.dpfRegenCount))
                    .put("dpf_regen_flag", num(s.dpfRegenFlag))
                    .put("dpf_delta_p_kpa", num(s.dpfDeltaPKpa))
                    .put("cycle_period_ms", s.cyclePeriodMs ?: JSONObject.NULL)
                    .put("speed_latency_ms", s.speedLatencyMs ?: JSONObject.NULL)
                    .put("interpolated", s.interpolated))
            }
        })
        return root.toString(2)
    }

    private fun csvSafe(value: String): String = value.replace(',', ';').replace('\n', ' ')
}

data class AccelerationHistoryEntry(
    val id: String,
    val startKmh: Int,
    val finalKmh: Int,
    val durationSec: Double,
    val distanceM: Double,
    val peakPowerCv: Double?,
    val source: String,
    val profile: String,
    val finishedUtcMs: Long,
    val sampleRateHz: Double?
) {
    val label: String get() = "$startKmh–$finalKmh km/h"
}

class AccelerationHistoryStore(private val file: File) {
    fun load(): List<AccelerationHistoryEntry> = runCatching {
        if (!file.isFile) return emptyList()
        val array = JSONArray(file.readText(Charsets.UTF_8))
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            AccelerationHistoryEntry(
                id = item.optString("id"),
                startKmh = item.optInt("start_kmh"),
                finalKmh = item.optInt("final_kmh"),
                durationSec = item.optDouble("duration_s"),
                distanceM = item.optDouble("distance_m"),
                peakPowerCv = if (item.isNull("peak_power_cv")) null else item.optDouble("peak_power_cv"),
                source = item.optString("source"),
                profile = item.optString("profile"),
                finishedUtcMs = item.optLong("finished_utc_ms"),
                sampleRateHz = if (item.isNull("sample_rate_hz")) null else item.optDouble("sample_rate_hz")
            )
        }.filter { it.durationSec > 0.0 }
    }.getOrDefault(emptyList())

    fun add(report: AccelerationReport): List<AccelerationHistoryEntry> {
        if (!report.completed || report.durationSec == null) return load()
        val entry = AccelerationHistoryEntry(
            report.id, report.config.startKmh, report.config.finalKmh,
            report.durationSec, report.distanceM, report.peakPowerCv,
            report.source, report.profile, report.finishedUtcMs, report.sampleRateHz
        )
        val updated = (listOf(entry) + load().filterNot { it.id == entry.id }).take(100)
        runCatching {
            file.parentFile?.mkdirs()
            val array = JSONArray()
            updated.forEach { item ->
                array.put(JSONObject()
                    .put("id", item.id).put("start_kmh", item.startKmh)
                    .put("final_kmh", item.finalKmh).put("duration_s", item.durationSec)
                    .put("distance_m", item.distanceM)
                    .put("peak_power_cv", item.peakPowerCv ?: JSONObject.NULL)
                    .put("source", item.source).put("profile", item.profile)
                    .put("finished_utc_ms", item.finishedUtcMs)
                    .put("sample_rate_hz", item.sampleRateHz ?: JSONObject.NULL))
            }
            val part = File(file.parentFile, file.name + ".part")
            part.writeText(array.toString(2), Charsets.UTF_8)
            if (!part.renameTo(file)) {
                file.writeText(array.toString(2), Charsets.UTF_8)
                part.delete()
            }
        }
        return updated
    }

    companion object {
        fun best(entries: List<AccelerationHistoryEntry>, config: AccelerationConfig,
                 source: String? = null): AccelerationHistoryEntry? = entries
            .filter { it.startKmh == config.startKmh && it.finalKmh == config.finalKmh }
            .filter { source == null || it.source == source }
            .minByOrNull { it.durationSec }
    }
}

data class AccelerationLayout(
    val landscape: Boolean,
    val safetyWeight: Float,
    val controlsWeight: Float,
    val headlineWeight: Float,
    val splitsWeight: Float,
    val graphsWeight: Float,
    val paramsWeight: Float,
    val compact: Boolean,
    val headlineColumns: Int,
    val headlineRows: Int,
    val paramsColumns: Int,
    val paramsRows: Int
) {
    val totalWeight: Float get() = safetyWeight + controlsWeight + headlineWeight +
        splitsWeight + graphsWeight + paramsWeight
}

fun accelerationLayout(widthDp: Float, heightDp: Float, fontScale: Float): AccelerationLayout {
    val landscape = widthDp > heightDp
    val compact = fontScale >= 1.5f || min(widthDp, heightDp) < 340f
    // Screenshot HONOR 1.5.7 (~393x873 dp): safety/controls/headline were
    // over-weighted while six headline cells were only ~58 dp wide. Portrait
    // now gives controls three dedicated rows and headline metrics a 3x2 grid.
    return if (landscape) AccelerationLayout(
        landscape = true, safetyWeight = 0.065f, controlsWeight = 0.185f,
        headlineWeight = 0.155f, splitsWeight = 0.095f, graphsWeight = 0.35f,
        paramsWeight = 0.15f, compact = compact,
        headlineColumns = 6, headlineRows = 1, paramsColumns = 8, paramsRows = 1
    ) else AccelerationLayout(
        landscape = false, safetyWeight = 0.042f, controlsWeight = 0.175f,
        headlineWeight = 0.158f, splitsWeight = 0.088f, graphsWeight = 0.362f,
        paramsWeight = 0.175f, compact = compact,
        headlineColumns = 3, headlineRows = 2, paramsColumns = 4, paramsRows = 2
    )
}

internal fun fmt(value: Double, digits: Int): String =
    String.format(Locale.ROOT, "%.${digits}f", value)


/** Conservative average glyph advance used to auto-fit essential labels/values. */
fun accelerationTextWidthDp(text: String, fontSp: Float, bold: Boolean = true): Float {
    val factor = if (bold) 0.64f else 0.56f
    return text.length * fontSp * factor
}

fun accelerationAutoFitSp(
    text: String,
    availableWidthDp: Float,
    maxSp: Float,
    minSp: Float = 7f,
    bold: Boolean = true
): Float {
    if (text.isEmpty() || availableWidthDp <= 0f) return minSp
    val factor = if (bold) 0.64f else 0.56f
    return min(maxSp, availableWidthDp / (text.length * factor)).coerceAtLeast(minSp)
}
