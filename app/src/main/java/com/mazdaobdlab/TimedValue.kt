package com.mazdaobdlab

import java.util.Locale

enum class ValueQuality { FRESH, STALE, NO_DATA, ERROR, INVALID, NOT_READ }

data class TimedValue(
    val value: Double? = null,
    val sampledAtMs: Long? = null,
    val attemptedAtMs: Long? = null,
    val quality: ValueQuality = ValueQuality.NOT_READ
) {
    fun ageMs(nowMs: Long): Long? = sampledAtMs?.let { (nowMs - it).coerceAtLeast(0L) }

    fun effectiveQuality(nowMs: Long, freshMs: Long = 5_000L): ValueQuality =
        if (quality == ValueQuality.FRESH && (ageMs(nowMs) ?: Long.MAX_VALUE) > freshMs) ValueQuality.STALE else quality

    fun qualityLabel(nowMs: Long, freshMs: Long = 5_000L): String {
        val age = ageMs(nowMs)
        val ageText = when {
            age == null -> "mai letto"
            age < 1_500L -> "aggiornato ora"
            else -> String.format(Locale.ITALY, "%.1f s fa", age / 1000.0)
        }
        return when (effectiveQuality(nowMs, freshMs)) {
            ValueQuality.FRESH -> ageText
            ValueQuality.STALE -> "vecchio · $ageText"
            ValueQuality.NO_DATA -> "NO DATA · ultimo $ageText"
            ValueQuality.ERROR -> "errore · ultimo $ageText"
            ValueQuality.INVALID -> "non valido · ultimo $ageText"
            ValueQuality.NOT_READ -> "in attesa"
        }
    }

    companion object {
        fun merge(previous: TimedValue?, decoded: Double?, raw: String, nowMs: Long): TimedValue {
            if (decoded?.isFinite() == true) {
                return TimedValue(decoded, nowMs, nowMs, ValueQuality.FRESH)
            }
            val upper = raw.uppercase(Locale.ROOT)
            val quality = when {
                "NO DATA" in upper -> ValueQuality.NO_DATA
                BenchmarkSummary().add(0, raw, null).errors > 0 -> ValueQuality.ERROR
                else -> ValueQuality.INVALID
            }
            return TimedValue(previous?.value, previous?.sampledAtMs, nowMs, quality)
        }
    }
}

fun parseAdapterVoltage(raw: String): Double? =
    Regex("""(\d+(?:[.,]\d+)?)\s*V""", RegexOption.IGNORE_CASE)
        .find(raw)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 0.0..30.0 }
