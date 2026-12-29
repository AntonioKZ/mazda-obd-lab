package com.mazdaobdlab

import kotlin.math.abs

/** Candidate PCM signals only, see docs/SKYACTIV.md for origin, assumptions and units. */
internal enum class Diesel(val request: String, val label: String, val unit: String, val digits: Int,
                           val sample: String) {
    ODO("22DD01", "Odometro PCM", "km", 0, "0186A0"),
    PM("22042C", "Fuliggine stimata · PM_ACC", "g/L", 3, "0800"),
    PM_GEN("22042D", "Particolato generato · PM_GEN", "g/L", 3, "0A00"),
    PM_DSD("22042B", "PM_ACC_DSD", "g/L", 3, "0700"),
    PRESSURE("22F47A", "Pressione differenziale", "kPa", 2, "01007200000000"),
    COUNT("220432", "Contatore rigenerazioni", "eventi", 0, "0140"),
    DISTANCE("220434", "Distanza dall’ultima rigenerazione", "km", 1, "00018000"),
    FLAG("220380", "Indicatore rigenerazione · bit 0/1", "bit", 0, "00000000"),
    OIL_COUNT("220435", "Contatore OIL_DIL_CNT", "eventi", 0, "03");

    companion object {
        private val index = entries.associateBy { it.request }
        fun find(command: String) = index[command]
    }

    fun decode(reply: IsoReply): DieselValue {
        fun missing(reason: String) = DieselValue(this, null, reason)
        val b = reply.bytes ?: return missing(reply.problem.ifEmpty { "Nessuna risposta" })
        if (b.isEmpty() || b.any { it !in 0..255 }) return missing("Dati non validi")
        if (b.all { it == 255 }) return missing("Valore riservato o incerto")
        fun unsigned(from: Int = 0) = b.drop(from).fold(0) { n, byte -> n * 256 + byte }
        val value = when (this) {
            ODO -> if (b.size == 3) unsigned().toDouble() else null
            PM, PM_GEN, PM_DSD -> if (b.size == 2) unsigned() * 100.0 / 65536.0 else null
            COUNT -> if (b.size == 2) unsigned().toDouble() else null
            DISTANCE -> if (b.size == 4 && b[0] == 0 && b.drop(1).any { it != 255 })
                unsigned(1) * 100.0 / 65536.0 else null
            PRESSURE -> {
                if (b.size !in setOf(3, 7)) return missing("Lunghezza pressione inattesa")
                if (b[0] and 1 == 0) return missing("Canale differenziale non dichiarato")
                if (b[0] and 0xF8 != 0 || (b.size == 3 && b[0] != 1)) return missing("Maschera inattesa")
                ((b[1] shl 8) or b[2]).toShort().toInt() / 100.0
            }
            FLAG -> when (b.size) {
                // Physical CX-3 replies with 4 bytes. Only documented low bits are exposed;
                // the full payload remains in RAW/export for later semantic confirmation.
                1 -> (b[0] and 3).toDouble()
                4 -> (b[3] and 3).toDouble()
                else -> null
            }
            OIL_COUNT -> if (b.size == 1) b[0].toDouble() else null
        }
        return if (value == null) missing("Formato non riconosciuto") else DieselValue(this, value)
    }
}

internal data class DieselValue(val channel: Diesel, val value: Double?, val issue: String = "")

internal fun Scan.measure(channel: Diesel): DieselValue {
    val row = rows.singleOrNull { it.step == ReadStep(Station.ENGINE, channel.request) }
    return if (kind in setOf(CheckKind.MAZDA, CheckKind.PCM, CheckKind.ALL) && row != null) channel.decode(row.reply)
        else DieselValue(channel, null, "Lettura assente o ambigua")
}

internal fun Scan.gap(): Double? {
    val km = dashKm ?: return null
    return measure(Diesel.ODO).value?.minus(km)
}

/** A same-vehicle comparison is always chosen by the user. No linking by VIN. */
internal data class DieselChange(val km: Double, val counts: Int?, val interval: Double?)

internal fun compareDiesel(old: Scan, now: Scan): DieselChange? {
    if (old.origin != now.origin || old.time >= now.time || old.note.isNotEmpty() || now.note.isNotEmpty()) return null
    val fromKm = old.dashKm ?: return null
    val toKm = now.dashKm ?: return null
    val fromPcm = old.measure(Diesel.ODO).value ?: return null
    val toPcm = now.measure(Diesel.ODO).value ?: return null
    if (abs(fromPcm - fromKm) > 1 || abs(toPcm - toKm) > 1) return null
    val km = toPcm - fromPcm
    if (km <= 0.0 || toKm <= fromKm) return null
    val c1 = old.measure(Diesel.COUNT).value
    val c2 = now.measure(Diesel.COUNT).value
    val counts = if (c1 != null && c2 != null && c2 >= c1) (c2 - c1).toInt() else null
    val a = old.measure(Diesel.DISTANCE).value
    val b = now.measure(Diesel.DISTANCE).value
    val interval = if (counts == 1 && a != null && b != null &&
        a <= fromKm + 1.0 && b <= km + 1.0 &&
        listOf(old, now).all { it.measure(Diesel.FLAG).value == 0.0 })
        (km + a - b).takeIf { it > 0.0 } else null
    return DieselChange(km, counts, interval)
}
