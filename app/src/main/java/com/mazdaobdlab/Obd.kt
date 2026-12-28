package com.mazdaobdlab

import java.util.Locale

/** ELM327 in automatic CAN formatting mode, headers off. */
object Obd {
    val initCommands = listOf("ATZ", "ATE0", "ATL0", "ATS1", "ATH0", "ATTP0")
    val metrics = linkedMapOf(
        0x04 to ("Carico" to "%"),
        0x0B to ("Pressione collettore MAP" to "kPa"),
        0x0F to ("Temperatura aspirazione" to "°C"),
        0x11 to ("Farfalla" to "%"),
        0x23 to ("Pressione rail" to "kPa"),
        0x33 to ("Pressione atmosferica" to "kPa"),
        0x42 to ("Tensione ECU" to "V"),
        0x49 to ("Acceleratore D" to "%"),
        0x4A to ("Acceleratore E" to "%"),
        0x5C to ("Temperatura olio" to "°C"),
        0x61 to ("Coppia richiesta" to "%"),
        0x62 to ("Coppia effettiva" to "%"),
        0x63 to ("Coppia riferimento" to "Nm"),
        0x05 to ("Refrigerante" to "°C"),
        0x0C to ("Regime" to "rpm"),
        0x0D to ("Velocità" to "km/h"),
        0x2F to ("Serbatoio" to "%"),
        0x5E to ("Consumo" to "L/h"),
        0x7A to ("Δp DPF · sperimentale" to "kPa"),
        0x7C to ("T DPF · sperimentale" to "°C"),
        0xA6 to ("Odometro ECU" to "km")
    )
    private val diagnostic = mapOf("03" to "43", "07" to "47", "0A" to "4A")
    private val pages = 0..224 step 32
    private fun hex(pid: Int) = "%02X".format(Locale.ROOT, pid)
    fun command(pid: Int): String {
        require(pid in 0..255)
        return "01" + hex(pid)
    }
    private val permitted = initCommands.toSet() + listOf("ATI", "ATDP", "ATRV", "ATCAF1", "ATCFC1") +
        diagnostic.keys + (0..255).map(::command)

    fun allowed(command: String) = command in permitted

    // CAF1 may print a 3-digit byte count followed by numbered chunks.
    private fun frames(raw: String): List<String> {
        val result = mutableListOf<String>()
        var frame = ""
        var next = 0
        var size: Int? = null
        fun flush() {
            if (frame.isNotEmpty() && (size == null || size == frame.length / 2)) result.add(frame)
            frame = ""
            size = null
            next = 0
        }
        for (line in raw.uppercase(Locale.ROOT).substringBefore('>').lines()) {
            val s = line.trim().removePrefix("SEARCHING...").replace(" ", "")
            if (s.isEmpty()) continue
            if (s.length >= 2 && s[1] == ':') {
                val index = s[0].digitToIntOrNull(16) ?: return emptyList()
                if (index == 0 && next != 0) flush()
                val part = s.drop(2)
                if (index != next || part.length !in 2..14 || part.length % 2 != 0 ||
                    !part.all { it.digitToIntOrNull(16) != null }) return emptyList()
                frame += part
                next++
            } else {
                flush()
                if (!s.all { it.digitToIntOrNull(16) != null }) continue
                if (s.length == 3) size = s.toInt(16)
                else if (s.length % 2 == 0) result.add(s)
            }
        }
        flush()
        return result
    }

    internal fun payloads(pid: Int, raw: String) = frames(raw)
        .filter { it.startsWith("41" + hex(pid)) }.map { it.drop(4) }

    fun scan(query: (String) -> String): Set<Int> {
        val found = sortedSetOf<Int>()
        for (base in pages) {
            val mask = payloads(base, query(command(base))).filter { it.length == 8 }
                .fold(0L) { acc, data -> acc or data.toLong(16) }
            for (i in 1..31) {
                if (mask and (1L shl (32 - i)) != 0L) found.add(base + i)
            }
            if (mask and 1L == 0L) break
        }
        return found
    }

    fun decode(pid: Int, response: String): Double? {
        val n = when (pid) {
            0x04, 0x05, 0x0B, 0x0D, 0x2F, 0x0F, 0x11, 0x33, 0x49, 0x4A, 0x5C, 0x61, 0x62 -> 1
            0x0C, 0x5E, 0x23, 0x42, 0x63 -> 2
            0x7A -> 7
            0x7C -> 9
            0xA6 -> 4
            else -> return null
        }
        // Avoid silently choosing a controller when ECUs disagree.
        if (BenchmarkSummary().add(0, response, null).errors > 0) return null
        val data = payloads(pid, response).distinct().singleOrNull()?.takeIf { it.length == n * 2 }
            ?: return null
        if (pid == 0x7A || pid == 0x7C) {
            if (data.take(2).toInt(16) and 1 == 0) return null
            val sensor = data.substring(2, 6).toInt(16)
            return if (pid == 0x7A) sensor.toShort() / 100.0 else sensor / 10.0 - 40
        }
        val value = data.toLong(16)
        return when (pid) {
            0x04, 0x2F, 0x11, 0x49, 0x4A -> value * 100.0 / 255
            0x05, 0x0F, 0x5C -> value - 40.0
            0x23 -> value * 10.0
            0x0B, 0x33, 0x63 -> value.toDouble()
            0x42 -> value / 1000.0
            0x61, 0x62 -> value - 125.0
            0x0D -> value.toDouble()
            0x0C -> value / 4.0
            0x5E -> value / 20.0
            0xA6 -> if (value == 0xFFFFFFFFL) null else value / 10.0
            else -> null
        }
    }

    /** null means unavailable or malformed. Only an explicit empty reply returns []. */
    fun dtcs(command: String, response: String): List<String>? {
        val prefix = diagnostic[command] ?: return null
        val replies = frames(response).filter { it.startsWith(prefix) }
        if (replies.isEmpty()) return null
        val codes = linkedSetOf<String>()
        for (reply in replies) {
            val body = reply.drop(2)
            if (body.isEmpty()) return null
            val counted = body.length % 4 == 2
            val pairs = (if (counted) body.drop(2) else body).chunked(4)
            val actual = pairs.takeWhile { it != "0000" }
            if (pairs.drop(actual.size).any { it != "0000" }) return null
            if (counted && body.take(2).toInt(16) != actual.size) return null
            for (pair in actual) {
                val high = pair.first().digitToInt(16)
                codes.add("PCBU"[high / 4].toString() + (high % 4) + pair.drop(1))
            }
        }
        return codes.toList()
    }
}
