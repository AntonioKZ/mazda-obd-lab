package com.mazdaobdlab

import kotlin.math.abs
import kotlin.math.ln

internal data class GearEstimate(
    val gear: Int?,
    val label: String,
    val confidencePercent: Int,
    val rpmPerKmh: Double?,
    val source: String
)

/**
 * Gear estimate from rpm/speed only when the real 01A4 gear is stale/absent.
 * Initial centres are calibrated from Antonio's real CX-3 logs (gears 1..6);
 * learning updates a centre only from a fresh read gear at stable speed.
 */
internal class GearEstimator(
    centers: Map<Int, Double> = DEFAULT_CENTERS
) {
    private val centers = centers.toMutableMap()
    fun centers(): Map<Int, Double> = centers.toMap()

    fun learn(actualGear: Int, rpm: Double?, speedKmh: Double?) {
        if (actualGear !in 1..6 || rpm == null || speedKmh == null) return
        if (speedKmh < 12.0 || rpm < 900.0) return
        val ratio = rpm / speedKmh
        val old = centers[actualGear] ?: return
        if (abs(ln(ratio / old)) > 0.18) return // clutch/shift/transient: do not learn
        centers[actualGear] = old * 0.85 + ratio * 0.15
    }

    fun estimate(rpm: Double?, speedKmh: Double?, pedalPercent: Double? = null): GearEstimate {
        if (rpm == null || speedKmh == null) return GearEstimate(null, "—", 0, null, "stima non disponibile")
        if (speedKmh < 4.0) return GearEstimate(0, "N / fermo", 70, null, "stimata da velocità")
        if (rpm < 750.0) return GearEstimate(null, "?", 20, rpm / speedKmh, "incerta: giri bassi")
        val ratio = rpm / speedKmh
        val ranked = centers.entries.map { it.key to abs(ln(ratio / it.value)) }.sortedBy { it.second }
        val best = ranked.first()
        val second = ranked.getOrNull(1)?.second ?: 1.0
        val confidence = when {
            best.second <= 0.05 && second - best.second >= 0.08 -> 90
            best.second <= 0.10 -> 75
            best.second <= 0.16 -> 55
            else -> 30
        }
        if (confidence < 55) {
            return GearEstimate(null, "?", confidence, ratio,
                "incerta: folle/frizione/cambio marcia possibile")
        }
        return GearEstimate(best.first, best.first.toString(), confidence, ratio,
            "stimata da giri/velocità, non letta")
    }

    companion object {
        val DEFAULT_CENTERS = mapOf(
            1 to 114.8, 2 to 60.4, 3 to 40.3, 4 to 28.4, 5 to 22.2, 6 to 18.0
        )
    }
}

internal data class ConsumptionSummary(
    val distanceKm: Double = 0.0,
    val elapsedMs: Long = 0,
    val movingMs: Long = 0,
    val maxSpeedKmh: Double = 0.0,
    val litresUsed: Double = 0.0,
    val pairedDistanceKm: Double = 0.0,
    val pairedLitres: Double = 0.0,
    val stops: Int = 0,
    val samples: Int = 0
) {
    val averageSpeedKmh: Double? get() =
        if (elapsedMs > 0) distanceKm * 3_600_000.0 / elapsedMs else null
    val movingAverageSpeedKmh: Double? get() =
        if (movingMs > 0) distanceKm * 3_600_000.0 / movingMs else null
    val averageConsumptionL100: Double? get() =
        if (pairedDistanceKm >= 0.1) pairedLitres * 100.0 / pairedDistanceKm else null
}

/** One accumulator; MainActivity keeps separate session/trip/refuel instances. */
internal class ConsumptionAccumulator(initial: ConsumptionSummary = ConsumptionSummary()) {
    private var summary = initial
    private var lastMs: Long? = null
    private var lastSpeed: Double? = null
    private var lastFlowLph: Double? = null
    private var stoppedSinceMs: Long? = null
    private var wasMoving = false
    private var stopCounted = false

    fun current(): ConsumptionSummary = summary
    fun reset() {
        summary = ConsumptionSummary()
        lastMs = null; lastSpeed = null; lastFlowLph = null
        stoppedSinceMs = null; wasMoving = false; stopCounted = false
    }
    fun restore(value: ConsumptionSummary) { summary = value; lastMs = null }

    fun add(elapsedMs: Long, speedKmh: Double?, flowLph: Double?) {
        val previousMs = lastMs
        var distance = summary.distanceKm
        var litres = summary.litresUsed
        var pairedDistance = summary.pairedDistanceKm
        var pairedLitres = summary.pairedLitres
        var moving = summary.movingMs
        var elapsed = summary.elapsedMs
        var stops = summary.stops
        if (previousMs != null) {
            val delta = elapsedMs - previousMs
            if (delta in 1..15_000) {
                elapsed += delta
                fun area(a: Double?, b: Double?): Double? =
                    if (a == null || b == null || !a.isFinite() || !b.isFinite()) null
                    else (a + b) * delta / 7_200_000.0
                val km = area(lastSpeed, speedKmh)
                val fuel = area(lastFlowLph, flowLph)
                distance += km ?: 0.0
                litres += fuel ?: 0.0
                if (km != null && fuel != null) {
                    pairedDistance += km
                    pairedLitres += fuel
                }
                if ((speedKmh ?: 0.0) > 3.0 || (lastSpeed ?: 0.0) > 3.0) moving += delta
            }
        }
        val speed = speedKmh ?: 0.0
        if (speed > 5.0) {
            wasMoving = true; stoppedSinceMs = null; stopCounted = false
        } else if (wasMoving && speed < 1.0) {
            if (stoppedSinceMs == null) stoppedSinceMs = elapsedMs
            if (!stopCounted && elapsedMs - (stoppedSinceMs ?: elapsedMs) >= 5_000) {
                stops++; stopCounted = true
            }
        }
        summary = summary.copy(
            distanceKm = distance, elapsedMs = elapsed, movingMs = moving,
            maxSpeedKmh = maxOf(summary.maxSpeedKmh, speed),
            litresUsed = litres, pairedDistanceKm = pairedDistance,
            pairedLitres = pairedLitres, stops = stops,
            samples = summary.samples + 1
        )
        lastMs = elapsedMs; lastSpeed = speedKmh; lastFlowLph = flowLph
    }
}

internal object ConsumptionMath {
    /** Diesel density assumption, declared in UI; only for 019D g/s fallback. */
    const val DIESEL_DENSITY_KG_L = 0.835
    fun litresPerHourFromGramsPerSecond(gps: Double?): Double? =
        gps?.takeIf { it.isFinite() && it >= 0 }?.let { it * 3.6 / DIESEL_DENSITY_KG_L }

    fun instantL100(flowLph: Double?, speedKmh: Double?): Double? =
        if (flowLph != null && speedKmh != null && speedKmh >= 5.0 && flowLph.isFinite())
            flowLph * 100.0 / speedKmh else null

    fun estimatedLitresInTank(levelPercent: Double?, tankCapacityLitres: Double): Double? =
        levelPercent?.takeIf { it.isFinite() && it in 0.0..100.0 && tankCapacityLitres > 0 }
            ?.let { it * tankCapacityLitres / 100.0 }

    fun estimatedRangeKm(levelPercent: Double?, tankCapacityLitres: Double,
                         averageL100: Double?): Double? {
        val litres = estimatedLitresInTank(levelPercent, tankCapacityLitres) ?: return null
        val avg = averageL100?.takeIf { it.isFinite() && it > 0 } ?: return null
        return litres * 100.0 / avg
    }

    fun cost(litres: Double, pricePerLitre: Double?): Double? =
        pricePerLitre?.takeIf { it.isFinite() && it > 0 }?.let { litres * it }
}

/** Pure fullscreen layout arithmetic: every row weight sums to 1, so panels never need scroll. */
internal data class FullscreenPanelLayout(
    val landscape: Boolean,
    val rowWeights: List<Float>,
    val fontFactor: Float,
    val showDetails: Boolean,
    val gapDp: Float
) {
    fun rowHeightsDp(availableHeightDp: Float): List<Float> {
        val gaps = gapDp * (rowWeights.size - 1).coerceAtLeast(0)
        val usable = (availableHeightDp - gaps).coerceAtLeast(0f)
        return rowWeights.map { usable * it }
    }
    fun fitsHeight(availableHeightDp: Float): Boolean =
        rowHeightsDp(availableHeightDp).sum() + gapDp * (rowWeights.size - 1).coerceAtLeast(0) <=
            availableHeightDp + 0.01f
}

internal fun fullscreenFontFactor(fontScale: Float): Float =
    (1f / kotlin.math.sqrt(fontScale.coerceIn(0.85f, 2f))).coerceIn(0.72f, 1.08f)

internal fun sportFullscreenLayout(widthDp: Float, heightDp: Float, fontScale: Float = 1f): FullscreenPanelLayout {
    val landscape = widthDp > heightDp
    return FullscreenPanelLayout(
        landscape = landscape,
        rowWeights = if (landscape) listOf(0.58f, 0.42f)
            else listOf(0.31f, 0.19f, 0.17f, 0.17f, 0.16f),
        fontFactor = fullscreenFontFactor(fontScale),
        showDetails = fontScale <= 1.18f && heightDp >= 520f,
        gapDp = if (heightDp < 430f) 4f else 5f
    )
}

internal fun consumptionFullscreenLayout(widthDp: Float, heightDp: Float, fontScale: Float = 1f): FullscreenPanelLayout {
    val landscape = widthDp > heightDp
    return FullscreenPanelLayout(
        landscape = landscape,
        rowWeights = if (landscape) listOf(0.20f, 0.64f, 0.16f)
            else listOf(0.20f, 0.60f, 0.20f),
        fontFactor = fullscreenFontFactor(fontScale),
        showDetails = fontScale <= 1.18f && heightDp >= 520f,
        gapDp = if (heightDp < 430f) 4f else 5f
    )
}

/** Diameter kept inside both cell axes after stroke/padding, preventing clipped gauges. */
internal fun gaugeDiameterDp(cellWidthDp: Float, cellHeightDp: Float, reservedTextDp: Float): Float =
    minOf(cellWidthDp - 10f, cellHeightDp - reservedTextDp).coerceAtLeast(36f)

/** Visual-only gauge zones. Thresholds are indicative display bands, not official engine limits or diagnosis. */
internal enum class GaugeLevel { COLD, NORMAL, CAUTION, DANGER, NEUTRAL }
internal data class GaugeZone(val start: Double, val end: Double, val level: GaugeLevel) {
    init { require(end > start) }
}
internal fun gaugeFraction(value: Double?, min: Double, max: Double): Double =
    value?.takeIf { it.isFinite() }?.let { ((it - min) / (max - min)).coerceIn(0.0, 1.0) } ?: 0.0
internal fun gaugeLevel(value: Double?, zones: List<GaugeZone>): GaugeLevel {
    if (value == null || !value.isFinite()) return GaugeLevel.NEUTRAL
    return zones.firstOrNull { value >= it.start && value < it.end }?.level
        ?: zones.lastOrNull()?.takeIf { value >= it.end }?.level
        ?: GaugeLevel.NEUTRAL
}
internal object SportGaugeZones {
    val speed = listOf(
        GaugeZone(0.0, 140.0, GaugeLevel.NORMAL),
        GaugeZone(140.0, 180.0, GaugeLevel.CAUTION),
        GaugeZone(180.0, 220.0, GaugeLevel.DANGER)
    )
    val rpm = listOf(
        GaugeZone(0.0, 3500.0, GaugeLevel.NORMAL),
        GaugeZone(3500.0, 4200.0, GaugeLevel.CAUTION),
        GaugeZone(4200.0, 5000.0, GaugeLevel.DANGER)
    )
    val coolant = listOf(
        GaugeZone(0.0, 70.0, GaugeLevel.COLD),
        GaugeZone(70.0, 100.0, GaugeLevel.NORMAL),
        GaugeZone(100.0, 108.0, GaugeLevel.CAUTION),
        GaugeZone(108.0, 130.0, GaugeLevel.DANGER)
    )
    val oil = listOf(
        GaugeZone(0.0, 70.0, GaugeLevel.COLD),
        GaugeZone(70.0, 115.0, GaugeLevel.NORMAL),
        GaugeZone(115.0, 128.0, GaugeLevel.CAUTION),
        GaugeZone(128.0, 150.0, GaugeLevel.DANGER)
    )
    fun barLevel(value: Double?, cautionFrom: Double, dangerFrom: Double): GaugeLevel = when {
        value == null || !value.isFinite() -> GaugeLevel.NEUTRAL
        value >= dangerFrom -> GaugeLevel.DANGER
        value >= cautionFrom -> GaugeLevel.CAUTION
        else -> GaugeLevel.NORMAL
    }
    fun voltageLevel(value: Double?): GaugeLevel = when {
        value == null || !value.isFinite() -> GaugeLevel.NEUTRAL
        value < 12.0 || value > 15.2 -> GaugeLevel.DANGER
        value < 13.2 || value > 14.8 -> GaugeLevel.CAUTION
        else -> GaugeLevel.NORMAL
    }
}
