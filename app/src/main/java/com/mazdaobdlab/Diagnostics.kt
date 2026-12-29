package com.mazdaobdlab

import kotlin.math.abs

/** One decoded response with its own monotonic timestamp; never a cycle timestamp. */
internal data class TimedSample(
    val command: String,
    val elapsedMs: Long,
    val utcMs: Long,
    val values: Map<String, Double>,
    /** Keys actually refreshed by this response; context values are not new samples. */
    val freshKeys: Set<String> = values.keys
)

internal data class SustainedError(
    val samples: Int,
    val meanError: Double?,
    val worstError: Double?,
    val longestBelowThresholdMs: Long,
    val interpolatedSamples: Int
)

internal data class MetricStats(
    val count: Int,
    val median: Double?,
    val p10: Double?,
    val p90: Double?,
    val min: Double?,
    val max: Double?
)

internal data class DpfCurvePoint(
    val mafBinGps: Int,
    val count: Int,
    val deltaMedianKpa: Double,
    val egtMedianC: Double?,
    val coolantMedianC: Double?
)

internal object Diagnostics {
    fun percentile(values: List<Double>, fraction: Double): Double? {
        val clean = values.filter { it.isFinite() }.sorted()
        if (clean.isEmpty()) return null
        require(fraction in 0.0..1.0)
        val pos = fraction * (clean.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, clean.lastIndex)
        return clean[lo] + (clean[hi] - clean[lo]) * (pos - lo)
    }

    fun stats(values: List<Double>): MetricStats {
        val clean = values.filter { it.isFinite() }
        return MetricStats(clean.size, percentile(clean, 0.5), percentile(clean, 0.1),
            percentile(clean, 0.9), clean.minOrNull(), clean.maxOrNull())
    }

    /** Linear interpolation only between neighbouring responses no more than maxGapMs apart. */
    fun interpolate(series: List<Pair<Long, Double>>, atMs: Long, maxGapMs: Long = 3_000): Double? {
        val clean = series.filter { it.second.isFinite() }.sortedBy { it.first }
        clean.firstOrNull { it.first == atMs }?.let { return it.second }
        val before = clean.lastOrNull { it.first < atMs } ?: return null
        val after = clean.firstOrNull { it.first > atMs } ?: return null
        val gap = after.first - before.first
        if (gap <= 0 || gap > maxGapMs) return null
        val f = (atMs - before.first).toDouble() / gap
        return before.second + (after.second - before.second) * f
    }

    /**
     * Compares requested vs actual at request timestamps, interpolating actual.
     * A sustained interval needs consecutive qualifying request samples; isolated
     * transients therefore do not become a multi-second fault claim.
     */
    fun sustainedError(
        samples: List<TimedSample>,
        requestedKey: String,
        actualKey: String,
        threshold: Double,
        minPedalPercent: Double = 0.0,
        minRpm: Double = 0.0
    ): SustainedError {
        val requests = samples.filter { requestedKey in it.freshKeys }
            .mapNotNull { s -> s.values[requestedKey]?.let { s to it } }
            .filter { (s, _) ->
                (s.values["0149"] ?: s.values["pedal_percent"] ?: 100.0) >= minPedalPercent &&
                    (s.values["010C"] ?: s.values["rpm"] ?: Double.MAX_VALUE) >= minRpm
            }.sortedBy { it.first.elapsedMs }
        val actual = samples.filter { actualKey in it.freshKeys }
            .mapNotNull { s -> s.values[actualKey]?.let { s.elapsedMs to it } }
        val errors = requests.mapNotNull { (s, requested) ->
            interpolate(actual, s.elapsedMs)?.let { s.elapsedMs to (it - requested) }
        }
        var longest = 0L
        var runStart: Long? = null
        var previous: Long? = null
        for ((time, error) in errors) {
            if (error <= -abs(threshold)) {
                if (runStart == null || previous == null || time - previous > 3_000) runStart = time
                longest = maxOf(longest, time - runStart!!)
            } else runStart = null
            previous = time
        }
        return SustainedError(
            samples = requests.size,
            meanError = errors.map { it.second }.takeIf { it.isNotEmpty() }?.average(),
            worstError = errors.minOfOrNull { it.second },
            longestBelowThresholdMs = longest,
            interpolatedSamples = errors.size
        )
    }

    fun warmIdle(samples: List<TimedSample>): List<TimedSample> = samples.filter { s ->
        val v = s.values
        (v["010D"] ?: -1.0) == 0.0 &&
            (v["0149"] ?: 100.0) <= 1.0 &&
            (v["010C"] ?: 0.0) >= 680.0 &&
            (v["0105"] ?: 0.0) >= 80.0 &&
            ((v["015C"] ?: 60.0) >= 60.0)
    }

    fun warmIdleStats(samples: List<TimedSample>): Map<String, MetricStats> {
        val idle = warmIdle(samples)
        val keys = listOf(
            "010C", "0166_maf_gps", "016D_cmd_kpa", "016D_act_kpa",
            "0170_cmd_kpa", "0187_map_a_kpa", "0169_cmd_pct", "0169_act_pct",
            "0169_b_cmd_pct", "0169_b_act_pct", "0171_cmd_pct", "0171_act_pct",
            "017A_delta_kpa", "0105", "015C"
        )
        return keys.associateWith { key ->
            stats(idle.filter { key in it.freshKeys }.mapNotNull { it.values[key] })
        }
            .filterValues { it.count > 0 }
    }

    /**
     * Δp binned by fresh-air MAF. Each fresh Δp response is counted once and
     * paired with the nearest fresh MAF response within 1.5 s; stale context
     * copies in other command samples never inflate the count.
     */
    fun dpfCurve(samples: List<TimedSample>, binWidthGps: Int = 10): List<DpfCurvePoint> {
        require(binWidthGps > 0)
        val maf = samples.filter { "0166_maf_gps" in it.freshKeys }
            .mapNotNull { s -> s.values["0166_maf_gps"]?.takeIf { it.isFinite() && it >= 0 }?.let { s.elapsedMs to it } }
            .sortedBy { it.first }
        if (maf.isEmpty()) return emptyList()
        data class Pairing(val bin: Int, val delta: Double, val egt: Double?, val coolant: Double?)
        val pairings = samples.filter { "017A_delta_kpa" in it.freshKeys }.mapNotNull { s ->
            val delta = s.values["017A_delta_kpa"]?.takeIf { it.isFinite() } ?: return@mapNotNull null
            val nearest = maf.minByOrNull { kotlin.math.abs(it.first - s.elapsedMs) } ?: return@mapNotNull null
            if (kotlin.math.abs(nearest.first - s.elapsedMs) > 1_500) return@mapNotNull null
            Pairing((nearest.second / binWidthGps).toInt() * binWidthGps, delta,
                s.values["0178_egt1_c"], s.values["0105"])
        }
        return pairings.groupBy { it.bin }.map { (bin, rows) ->
            DpfCurvePoint(
                mafBinGps = bin,
                count = rows.size,
                deltaMedianKpa = percentile(rows.map { it.delta }, 0.5)!!,
                egtMedianC = percentile(rows.mapNotNull { it.egt }, 0.5),
                coolantMedianC = percentile(rows.mapNotNull { it.coolant }, 0.5)
            )
        }.sortedBy { it.mafBinGps }
    }

    fun conditionWarnings(before: BaselineSnapshot, afterCondition: String,
                          afterMetrics: Map<String, Double>): List<String> {
        val warnings = mutableListOf<String>()
        fun thermal(text: String) = when {
            text.contains("freddo", true) -> "freddo"
            text.contains("caldo", true) || text.contains("viaggio", true) -> "caldo"
            else -> "non dichiarato"
        }
        val a = thermal(before.condition); val b = thermal(afterCondition)
        if (a != "non dichiarato" && b != "non dichiarato" && a != b)
            warnings += "Condizioni termiche diverse: baseline $a, attuale $b."
        val coolantBefore = before.metrics["0105"] ?: before.metrics["coolant_max_c"]
        val coolantAfter = afterMetrics["0105"]
        if (coolantBefore != null && coolantAfter != null && abs(coolantBefore - coolantAfter) >= 15)
            warnings += "Refrigerante diverso di almeno 15 °C: confronto solo indicativo."
        val distanceBefore = before.metrics["dpf_distance_since_regen_km"]
        val distanceAfter = afterMetrics["dpf_distance_since_regen_km"]
        if (distanceBefore != null && distanceAfter != null && abs(distanceBefore - distanceAfter) >= 50)
            warnings += "Distanza dall'ultima rigenerazione molto diversa: DPF/trigger non direttamente confrontabili."
        if (before.source == "SIM" || afterCondition.contains("simul", true))
            warnings += "Almeno un riferimento è simulato: non usarlo come baseline veicolo."
        return warnings
    }
}
