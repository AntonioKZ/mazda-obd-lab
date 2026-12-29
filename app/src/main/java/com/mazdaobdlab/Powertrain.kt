package com.mazdaobdlab

/** Grouped SAE J1979 signals. A value is emitted only when its support bit is set. */
internal data class Signal(val pid: Int, val key: String, val label: String, val unit: String)
internal data class Reading(val values: Map<String, Double> = emptyMap(), val detail: String, val unreliable: Set<String> = emptySet())
internal object Powertrain {
    val signals = listOf(
        Signal(0x67, "0167_ect1_c", "Refrigerante sensore 1", "°C"),
        Signal(0x67, "0167_ect2_c", "Refrigerante sensore 2", "°C"),
        Signal(0x68, "0168_iat_b1s1_c", "Aspirazione B1S1", "°C"),
        Signal(0x68, "0168_iat_b1s2_c", "Aspirazione B1S2", "°C"),
        Signal(0x68, "0168_iat_b1s3_c", "Aspirazione B1S3", "°C"),
        Signal(0x68, "0168_iat_b2s1_c", "Aspirazione B2S1", "°C"),
        Signal(0x68, "0168_iat_b2s2_c", "Aspirazione B2S2", "°C"),
        Signal(0x68, "0168_iat_b2s3_c", "Aspirazione B2S3", "°C"),
        Signal(0x69, "0169_cmd_pct", "EGR A richiesta", "%"),
        Signal(0x69, "0169_act_pct", "EGR A rilevata", "%"),
        Signal(0x69, "0169_a_err_pct", "Errore EGR A (verifica)", "%"),
        Signal(0x69, "0169_b_cmd_pct", "EGR B richiesta", "%"),
        Signal(0x69, "0169_b_act_pct", "EGR B rilevata", "%"),
        Signal(0x69, "0169_b_err_pct", "Errore EGR B (verifica)", "%"),
        Signal(0x6B, "016B_egr_temp_a_c", "Temperatura EGR A", "°C"),
        Signal(0x6B, "016B_egr_temp_c_c", "Temperatura EGR C", "°C"),
        Signal(0x6B, "016B_egr_temp_b_c", "Temperatura EGR B", "°C"),
        Signal(0x6B, "016B_egr_temp_d_c", "Temperatura EGR D", "°C"),
        Signal(0x6C, "016C_throttle_a_cmd_pct", "Farfalla A richiesta", "%"),
        Signal(0x6C, "016C_throttle_a_rel_pct", "Farfalla A relativa", "%"),
        Signal(0x6C, "016C_throttle_b_cmd_pct", "Farfalla B richiesta", "%"),
        Signal(0x6C, "016C_throttle_b_rel_pct", "Farfalla B relativa", "%"),
        Signal(0x66, "0166_maf_gps", "Massa aria A", "g/s"),
        Signal(0x66, "0166_mafb_gps", "Massa aria B", "g/s"),
        Signal(0x6D, "016D_cmd_kpa", "Rail richiesto", "kPa"),
        Signal(0x6D, "016D_act_kpa", "Rail rilevato", "kPa"),
        Signal(0x70, "0170_cmd_kpa", "Turbo A richiesto", "kPa"),
        Signal(0x70, "0170_act_kpa", "Turbo A rilevato", "kPa"),
        Signal(0x70, "0170_b_cmd_kpa", "Turbo B richiesto", "kPa"),
        Signal(0x70, "0170_b_act_kpa", "Turbo B rilevato", "kPa"),
        Signal(0x71, "0171_cmd_pct", "Geometria A richiesta", "%"),
        Signal(0x71, "0171_act_pct", "Geometria A rilevata", "%"),
        Signal(0x71, "0171_b_cmd_pct", "Geometria B richiesta", "%"),
        Signal(0x71, "0171_b_act_pct", "Geometria B rilevata", "%"),
        Signal(0x73, "0173_exhaust_pressure_b1_kpa", "Pressione scarico B1", "kPa"),
        Signal(0x73, "0173_exhaust_pressure_b2_kpa", "Pressione scarico B2", "kPa"),
        Signal(0x77, "0177_cact_b1s1_c", "Intercooler B1S1", "°C"),
        Signal(0x77, "0177_cact_b1s2_c", "Intercooler B1S2", "°C"),
        Signal(0x77, "0177_cact_b2s1_c", "Intercooler B2S1", "°C"),
        Signal(0x77, "0177_cact_b2s2_c", "Intercooler B2S2", "°C"),
        Signal(0x78, "0178_egt1_c", "Gas di scarico 1", "°C"),
        Signal(0x78, "0178_egt2_c", "Gas di scarico 2", "°C"),
        Signal(0x78, "0178_egt3_c", "Gas di scarico 3", "°C"),
        Signal(0x78, "0178_egt4_c", "Gas di scarico 4", "°C"),
        Signal(0x7A, "017A_delta_kpa", "Δp DPF standard", "kPa"),
        Signal(0x7A, "017A_in_kpa", "Ingresso DPF", "kPa"),
        Signal(0x7A, "017A_out_kpa", "Uscita DPF", "kPa"),
        Signal(0x7F, "017F_engine_total_h", "Ore motore totali", "h"),
        Signal(0x7F, "017F_engine_idle_h", "Ore motore al minimo", "h"),
        Signal(0x7F, "017F_engine_pto_h", "Ore motore PTO", "h"),
        Signal(0x83, "0183_nox_b1s1_ppm", "NOx B1S1", "ppm"),
        Signal(0x83, "0183_nox_b1s2_ppm", "NOx B1S2", "ppm"),
        Signal(0x83, "0183_nox_b2s1_ppm", "NOx B2S1", "ppm"),
        Signal(0x83, "0183_nox_b2s2_ppm", "NOx B2S2", "ppm"),
        Signal(0x87, "0187_map_a_kpa", "MAP A", "kPa"),
        Signal(0x87, "0187_map_b_kpa", "MAP B", "kPa"),
        Signal(0x8B, "018B_regen_active", "Rigenerazione attiva standard", "bit"),
        Signal(0x8B, "018B_regen_type", "Tipo rigenerazione standard", "bit"),
        Signal(0x8B, "018B_nox_regen_active", "Rigenerazione NOx attiva", "bit"),
        Signal(0x8B, "018B_nox_desulf_active", "Desolforazione NOx attiva", "bit"),
        Signal(0x8B, "018B_regen_trigger_pct", "Trigger rigenerazione normalizzato", "%"),
        Signal(0x8B, "018B_regen_trigger_raw_byte", "Trigger rigenerazione byte grezzo", "byte"),
        Signal(0x8B, "018B_regen_avg_time_min", "Tempo medio tra rigenerazioni", "min"),
        Signal(0x8B, "018B_regen_avg_distance_km", "Distanza media tra rigenerazioni", "km"),
        Signal(0x9D, "019D_engine_fuel_gps", "Portata carburante motore", "g/s"),
        Signal(0x9D, "019D_vehicle_fuel_gps", "Portata carburante veicolo", "g/s"),
        Signal(0xA1, "01A1_nox_corr_b1s1_ppm", "NOx corretto B1S1", "ppm"),
        Signal(0xA1, "01A1_nox_corr_b1s2_ppm", "NOx corretto B1S2", "ppm"),
        Signal(0xA1, "01A1_nox_corr_b2s1_ppm", "NOx corretto B2S1", "ppm"),
        Signal(0xA1, "01A1_nox_corr_b2s2_ppm", "NOx corretto B2S2", "ppm"),
        Signal(0xA4, "01A4_state_raw", "Stato trasmissione raw", ""),
        Signal(0xA4, "01A4_gear_actual", "Marcia letta 01A4", ""),
        Signal(0xA4, "01A4_gear_ratio", "Rapporto trasmissione", "")
    )
    val groups = signals.groupBy { it.pid }
    /** 8C/92 are polled and kept RAW: public layout/scaling is not certain enough to label values. */
    val rawOnly = setOf(0x8C, 0x92)
    private val lengths = mapOf(
        0x66 to 5, 0x67 to 3, 0x68 to 7, 0x69 to 7, 0x6B to 5, 0x6C to 5,
        0x6D to 11, 0x70 to 10, 0x71 to 6, 0x73 to 5, 0x77 to 5, 0x78 to 9,
        0x7A to 7, 0x7F to 13, 0x83 to 9, 0x87 to 5, 0x8B to 7, 0x8C to 17,
        0x92 to 2, 0x9D to 4, 0xA1 to 9, 0xA4 to 4
    )

    fun read(id: Int, raw: String): Reading {
        val n = lengths[id] ?: return Reading(detail = "PID non gestito")
        if (raw.trim().removeSuffix(">").trim().equals("NO DATA", true)) return Reading(detail = "NO DATA")
        if (BenchmarkSummary().add(0, raw, null).errors > 0) return Reading(detail = "Errore adattatore")
        val payloads = Obd.payloads(id, raw).distinct()
        if (payloads.size > 1) return Reading(detail = "Risposte discordanti")
        val data = payloads.singleOrNull()?.takeIf { it.length == n * 2 }
            ?: return Reading(detail = "Risposta assente o incompleta")
        if (id in rawOnly) return Reading(detail = "RAW · layout non decodificato")
        val b = data.chunked(2).map { it.toInt(16) }
        fun flag(bit: Int) = b[0] and (1 shl bit) != 0
        fun word(i: Int) = b[i] * 256 + b[i + 1]
        fun longWord(i: Int) = (0..3).fold(0L) { acc, j -> acc * 256 + b[i + j] }
        fun pct(byte: Int) = byte * 100.0 / 255
        fun temp(byte: Int) = byte - 40.0
        val values = linkedMapOf<String, Double>()
        val unreliable = linkedSetOf<String>()
        fun put(key: String, value: Double?) { if (value != null && value.isFinite()) values[key] = value }
        when (id) {
            0x66 -> {
                if (flag(0)) put("0166_maf_gps", word(1) / 32.0)
                if (flag(1)) put("0166_mafb_gps", word(3) / 32.0)
            }
            0x67 -> {
                if (flag(0)) put("0167_ect1_c", temp(b[1]))
                if (flag(1)) put("0167_ect2_c", temp(b[2]))
            }
            0x68 -> groups.getValue(id).forEachIndexed { i, s -> if (flag(i)) put(s.key, temp(b[1 + i])) }
            0x69 -> {
                val keys = listOf("0169_cmd_pct", "0169_act_pct", "0169_a_err_pct",
                    "0169_b_cmd_pct", "0169_b_act_pct", "0169_b_err_pct")
                keys.forEachIndexed { i, key -> if (flag(i)) put(key,
                    if (i % 3 == 2) (b[1 + i] - 128) * 100.0 / 128 else pct(b[1 + i])) }
                listOf(0 to 2, 3 to 5).forEach { (base, errIndex) ->
                    if (flag(base) && flag(base + 1) && flag(errIndex)) {
                        val cmd = pct(b[1 + base]); val act = pct(b[2 + base])
                        val errByte = b[1 + errIndex]; val err = (errByte - 128) * 100.0 / 128
                        if (errByte == 0 || errByte == 255 || (kotlin.math.abs(err) >= 75.0 && kotlin.math.abs(cmd - act) <= 15.0)) {
                            unreliable += keys[errIndex]
                        }
                    }
                }
            }
            0x6B -> {
                // Bits 0..3 normal range; bits 4..7 wide-range variants are not scaled here.
                val keys = listOf("016B_egr_temp_a_c", "016B_egr_temp_c_c",
                    "016B_egr_temp_b_c", "016B_egr_temp_d_c")
                keys.forEachIndexed { i, key -> if (flag(i)) put(key, temp(b[1 + i])) }
            }
            0x6C -> groups.getValue(id).forEachIndexed { i, s -> if (flag(i)) put(s.key, pct(b[1 + i])) }
            0x6D -> {
                if (flag(0)) put("016D_cmd_kpa", word(1) * 10.0)
                if (flag(1)) put("016D_act_kpa", word(3) * 10.0)
            }
            0x70 -> {
                // Support bits: cmd A, actual A, status A, cmd B, actual B, status B.
                // Mazda mask 0x05 therefore declares commanded A + status A only: no actual/B invented.
                if (flag(2) && (b[9] and 3) == 3) return Reading(detail = "ECU segnala dati turbo A inaffidabili")
                if (flag(0)) put("0170_cmd_kpa", word(1) / 32.0)
                if (flag(1)) put("0170_act_kpa", word(3) / 32.0)
                if (flag(3)) put("0170_b_cmd_kpa", word(5) / 32.0)
                if (flag(4)) put("0170_b_act_kpa", word(7) / 32.0)
            }
            0x71 -> {
                // Support bits: cmd A, actual A, status A, cmd B, actual B, status B.
                if (flag(2) && (b[5] and 3) == 3) return Reading(detail = "ECU segnala dati VGT A inaffidabili")
                if (flag(0)) put("0171_cmd_pct", pct(b[1]))
                if (flag(1)) put("0171_act_pct", pct(b[2]))
                if (flag(3)) put("0171_b_cmd_pct", pct(b[3]))
                if (flag(4)) put("0171_b_act_pct", pct(b[4]))
            }
            0x73 -> {
                if (flag(0)) put("0173_exhaust_pressure_b1_kpa", word(1) / 100.0)
                if (flag(1)) put("0173_exhaust_pressure_b2_kpa", word(3) / 100.0)
            }
            0x77 -> groups.getValue(id).forEachIndexed { i, s -> if (flag(i)) put(s.key, temp(b[1 + i])) }
            0x78 -> groups.getValue(id).forEachIndexed { i, s ->
                if (flag(i)) put(s.key, word(1 + 2 * i) / 10.0 - 40) }
            0x7A -> {
                if (flag(0)) put("017A_delta_kpa", word(1).toShort().toInt() / 100.0)
                if (flag(1)) put("017A_in_kpa", word(3) / 100.0)
                if (flag(2)) put("017A_out_kpa", word(5) / 100.0)
            }
            0x7F -> {
                if (flag(0)) put("017F_engine_total_h", longWord(1) / 3600.0)
                if (flag(1)) put("017F_engine_idle_h", longWord(5) / 3600.0)
                if (flag(2)) put("017F_engine_pto_h", longWord(9) / 3600.0)
            }
            0x83, 0xA1 -> groups.getValue(id).forEachIndexed { i, s ->
                // Upper nibble = no-result flags; FFFF is a sentinel, never a concentration.
                if (flag(i) && !flag(i + 4) && word(1 + 2 * i) != 0xFFFF)
                    put(s.key, word(1 + 2 * i).toDouble()) }
            0x87 -> {
                if (flag(0)) put("0187_map_a_kpa", word(1) / 32.0)
                if (flag(1)) put("0187_map_b_kpa", word(3) / 32.0)
            }
            0x8B -> {
                // Support bits: DPF state/type, NOx regen/desulf state, trigger, avg time, avg distance.
                if (flag(0)) put("018B_regen_active", (b[1] and 1).toDouble())
                if (flag(1)) put("018B_regen_type", ((b[1] shr 1) and 1).toDouble())
                if (flag(2)) put("018B_nox_regen_active", ((b[1] shr 2) and 1).toDouble())
                if (flag(3)) put("018B_nox_desulf_active", ((b[1] shr 3) and 1).toDouble())
                if (flag(4)) {
                    // SAE J1979 PID 8B byte C is 0..255 representing 0..100%.
                    put("018B_regen_trigger_pct", b[2] * 100.0 / 255.0)
                    put("018B_regen_trigger_raw_byte", b[2].toDouble())
                }
                // 0/FFFF exclusion is an app plausibility guard, not a claimed SAE sentinel.
                if (flag(5) && word(3) != 0 && word(3) != 0xFFFF) put("018B_regen_avg_time_min", word(3).toDouble())
                if (flag(6) && word(5) != 0 && word(5) != 0xFFFF) put("018B_regen_avg_distance_km", word(5).toDouble())
            }
            0x9D -> {
                put("019D_engine_fuel_gps", word(0) / 50.0)
                put("019D_vehicle_fuel_gps", word(2) / 50.0)
            }
            0xA4 -> {
                if (flag(0)) {
                    put("01A4_state_raw", b[1].toDouble())
                    // CX-3 real logs: high nibble is gear 0..6, low nibble 0 when engaged;
                    // ratios 3.700/1.947/1.300/0.916/0.717/0.580 match gears 1..6.
                    val gear = b[1] shr 4
                    if ((b[1] and 0x0F) == 0 && gear in 0..6) put("01A4_gear_actual", gear.toDouble())
                }
                if (flag(1) && word(2) != 0xFFFF) put("01A4_gear_ratio", word(2) / 1000.0)
            }
        }
        val total = groups[id]?.size ?: 0
        return Reading(values, when {
            values.isEmpty() -> "Canali assenti, senza risultato o sentinella"
            unreliable.isNotEmpty() -> "${values.size}/$total canali · errore EGR saturo/non affidabile"
            else -> "${values.size}/$total canali"
        }, unreliable)
    }
}

/**
 * Tiered polling: fast every cycle, medium/slow rotating subsets, unknown PIDs
 * one at a time. Only bitmap-advertised PIDs are ever requested.
 */
internal class ScanPlan(supported: Set<Int>, val focus: Boolean, val coreOnly: Boolean = false) {
    // Diagnostic profile: adjacent request/actual pairs first, then rpm/pedal/speed/coolant.
    private val diagnosticIds = listOf(0x70, 0x87, 0x6D, 0x0C, 0x49, 0x0D, 0x05)
    private val fastIds = if (focus) diagnosticIds else listOf(0x0C, 0x0D, 0x49, 0x4A, 0x61, 0x62, 0x70, 0x71,
        0x6D, 0x23, 0x66, 0x69, 0x5E, 0x42, 0x0B, 0x87, 0x04, 0x11)
    private val mediumIds = listOf(0x05, 0x0F, 0x5C, 0x33, 0x78, 0x7A, 0x73, 0x77,
        0x67, 0x68, 0x6B, 0x6C, 0x43, 0x45, 0x4C, 0x5D, 0x9D, 0x9E, 0xA2, 0xA4, 0x3C)
    private val slowIds = listOf(0x2F, 0x46, 0x63, 0x7C, 0x7F, 0x83, 0x8B, 0x8C,
        0x8E, 0x92, 0xA1, 0xA6)
    private val known = Obd.metrics.keys + Powertrain.groups.keys + Powertrain.rawOnly
    val each = fastIds.filter { it in supported }
    private val medium = mediumIds.filter { it in supported && it !in each }
    private val slow = slowIds.filter { it in supported && it !in each && it !in medium }
    private val rotating = (supported - each.toSet() - medium.toSet() - slow.toSet()).sorted()
    private fun subset(ids: List<Int>, index: Int, count: Int): List<Int> {
        if (ids.isEmpty()) return emptyList()
        val start = (index * count) % ids.size
        return (0 until minOf(count, ids.size)).map { ids[(start + it) % ids.size] }
    }
    fun cycle(index: Int): List<Int> {
        if (focus && coreOnly) {
            // Core-only while moving: no rotating extras. Coolant is slow, so
            // refresh it every tenth cycle; DPF Mazda remains on its 20 s batch.
            return each.filter { it != 0x05 || index % 10 == 0 }
        }
        val result = each.toMutableList()
        if (focus) {
            // Keep complete logging/dashboard coverage, but only two reduced-rate
            // extras per diagnostic cycle, rotating through every other supported PID.
            val extras = (medium + slow + rotating).distinct()
            result += subset(extras, index, 2)
        } else {
            result += subset(medium, index, 5)
            if (index % 4 == 0) result += subset(slow, index / 4, 3)
            if (rotating.isNotEmpty()) result += rotating[index % rotating.size]
        }
        return result.distinct()
    }
    val delayMs = if (coreOnly) 0L else if (focus) 50L else 350L
}
