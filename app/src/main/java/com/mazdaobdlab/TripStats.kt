package com.mazdaobdlab

/** Integrate adjacent samples only. Exclude long gaps and incomplete pairs. */
internal class TripStats {
    private var last: Long? = null
    private var speed: Double? = null
    private var flow: Double? = null
    var distance = 0.0
        private set
    var litres = 0.0
        private set
    private var pairedDistance = 0.0
    private var pairedLitres = 0.0
    val consumption: Double? get() =
        if (pairedDistance >= 0.1) pairedLitres * 100 / pairedDistance else null

    fun add(ms: Long, kmh: Double?, lph: Double?) {
        val delta = ms - (last ?: ms)
        if (delta in 1L..15000L) {
            fun area(a: Double?, b: Double?): Double? =
                if (a == null || b == null) null else (a + b) * delta / 7200000.0
            val km = area(speed, kmh)
            val fuel = area(flow, lph)
            distance += km ?: 0.0
            litres += fuel ?: 0.0
            if (km != null && fuel != null) {
                pairedDistance += km
                pairedLitres += fuel
            }
        }
        last = ms
        speed = kmh
        flow = lph
    }
}
