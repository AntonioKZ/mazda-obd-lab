package com.mazdaobdlab

/** Grouped SAE J1979 signals. Keep a single response per request, including its support bits. */
internal data class Signal(val pid: Int, val key: String, val label: String, val unit: String)
internal data class Reading(val values: Map<String, Double> = emptyMap(), val detail: String)
internal object Powertrain {
    val signals = listOf(
        Signal(0x70, "0170_cmd_kpa", "Turbo richiesto", "kPa"),
        Signal(0x70, "0170_act_kpa", "Turbo rilevato", "kPa"),
        Signal(0x6D, "016D_cmd_kpa", "Rail richiesto", "kPa"),
        Signal(0x6D, "016D_act_kpa", "Rail rilevato", "kPa"),
        Signal(0x71, "0171_cmd_pct", "Geometria richiesta", "%"),
        Signal(0x71, "0171_act_pct", "Geometria rilevata", "%"),
        Signal(0x69, "0169_cmd_pct", "EGR richiesta", "%"),
        Signal(0x69, "0169_act_pct", "EGR rilevata", "%"),
        Signal(0x66, "0166_maf_gps", "Massa aria A", "g/s"),
        Signal(0x66, "0166_mafb_gps", "Massa aria B", "g/s"),
        Signal(0x78, "0178_egt1_c", "Gas di scarico 1", "°C"),
        Signal(0x78, "0178_egt2_c", "Gas di scarico 2", "°C"),
        Signal(0x78, "0178_egt3_c", "Gas di scarico 3", "°C"),
        Signal(0x78, "0178_egt4_c", "Gas di scarico 4", "°C"),
        Signal(0x7A, "017A_in_kpa", "Ingresso DPF", "kPa"),
        Signal(0x7A, "017A_out_kpa", "Uscita DPF", "kPa")
    )
    val groups = signals.groupBy { it.pid }
    private val lengths = mapOf(0x66 to 5, 0x69 to 7, 0x6D to 11, 0x70 to 10,
        0x71 to 6, 0x78 to 9, 0x7A to 7)

    fun read(id: Int, raw: String): Reading {
        val n = lengths[id] ?: return Reading(detail = "PID non gestito")
        if (raw.trim().removeSuffix(">").trim().equals("NO DATA", true)) return Reading(detail = "NO DATA")
        if (BenchmarkSummary().add(0, raw, null).errors > 0) return Reading(detail = "Errore adattatore")
        val payloads = Obd.payloads(id, raw).distinct()
        if (payloads.size > 1) return Reading(detail = "Risposte discordanti")
        val data = payloads.singleOrNull()?.takeIf { it.length == n * 2 }
            ?: return Reading(detail = "Risposta assente o incompleta")
        val bytes = data.chunked(2).map { it.toInt(16) }
        fun flag(bit: Int) = bytes[0] and (1 shl bit) != 0
        fun word(i: Int) = bytes[i] * 256 + bytes[i + 1]
        if ((id == 0x70 || id == 0x71) && flag(2) && (bytes.last() and 3) == 3)
            return Reading(detail = "ECU segnala dati A inaffidabili")
        val values = linkedMapOf<String, Double>()
        groups.getValue(id).forEachIndexed { index, signal ->
            val bit = if (id == 0x7A) index + 1 else index
            if (flag(bit)) values[signal.key] = when (id) {
                0x66, 0x70 -> word(1 + 2 * index) / 32.0
                0x6D -> word(1 + 2 * index) * 10.0
                0x71, 0x69 -> bytes[1 + index] * 100.0 / 255
                0x78 -> word(1 + 2 * index) / 10.0 - 40
                else -> word(3 + 2 * index) / 100.0
            }
        }
        val detail = when {
            id == 0x7A && !flag(0) -> "Δp non indicata dalla maschera"
            id == 0x7A -> "Δp disponibile"
            values.isEmpty() -> "Canali assenti nella maschera"
            else -> "${values.size}/${groups.getValue(id).size} canali"
        }
        return Reading(values, detail)
    }
}

/** Regular scan or reduced request list. Only use PIDs advertised in the bitmap. */
internal class ScanPlan(supported: Set<Int>, val focus: Boolean) {
    private val priority = listOf(0x0C, 0x0D, 0x49, 0x61, 0x62, 0x70, 0x71, 0x6D,
        0x23, 0x66, 0x5E, 0x42, 0x0B)
    private val known = Obd.metrics.keys + Powertrain.groups.keys
    val each = (if (focus) priority else known.toList()).filter { it in supported }
    private val rotating = (supported - each.toSet()).sorted()
    fun cycle(index: Int): List<Int> =
        if (rotating.isEmpty()) each else each + rotating[index % rotating.size]
    val delayMs = if (focus) 200L else 500L
}
