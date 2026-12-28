package com.mazdaobdlab

import org.json.JSONObject
import org.json.JSONTokener
import java.io.InputStream

internal data class Sample(val ms: Long, val values: DoubleArray) {
    operator fun get(key: String) = TripAnalysis.index[key]?.let { values[it].takeIf(Double::isFinite) }
}

internal data class TripAnalysis(
    val rows: List<Sample>,
    val source: String,
    val stats: TripStats,
    val speedMs: Long,
    val flowMs: Long,
    val pairedMs: Long,
    val gaps: Int,
    val keys: Set<String>
) {
    val duration = rows.last().ms - rows.first().ms
    val markers = rows.indices.filter { rows[it]["event_ms"] != null }
    val highPedal = rows.indices.filter { (rows[it]["0149"] ?: -1.0) >= 80.0 }
    val km = stats.distance.takeIf { speedMs > 0 }
    val litres = stats.litres.takeIf { flowMs > 0 }
    val count = keys.associateWith { key -> rows.count { it[key] != null } }
    val coverage = if (duration > 0) 100.0 * pairedMs / duration else null

    companion object {
        val index = (Obd.metrics.keys.sorted().map(Obd::command) +
            Powertrain.signals.map { it.key } + LiveDiesel.columns + "event_ms").withIndex().associate { it.value to it.index }
        private const val maxBytes = 8 * 1024 * 1024
        private const val maxRows = 20000

        /** Only app exports. Never keep coordinates or copy the original file into the trip archive. */
        fun read(input: InputStream): TripAnalysis {
            val text = input.bufferedReader(Charsets.UTF_8).use { r ->
                val buffer = CharArray(16384)
                val data = StringBuilder()
                while (true) {
                    val read = r.read(buffer)
                    if (read < 0) break
                    require(data.length + read <= maxBytes)
                    data.append(buffer, 0, read)
                }
                data.toString().removePrefix("\uFEFF").trim()
            }
            val rows = ArrayList<Sample>()
            val stats = TripStats()
            var source: String? = null
            var speedMs = 0L
            var flowMs = 0L
            var pairedMs = 0L
            var gaps = 0
            val keys = linkedSetOf<String>()
            fun append(origin: String, ms: Long, get: (String) -> String?) {
                require(rows.size < maxRows && ms >= 0 && (origin == "SIM" || origin == "OBD"))
                require(source == null || source == origin)
                source = origin
                val fields = DoubleArray(index.size) { Double.NaN }
                for (key in keys) {
                    val value = get(key)?.takeIf { it.isNotBlank() } ?: continue
                    require(value.length <= 64)
                    val num = value.toDouble()
                    require(num.isFinite() && num in -1e9..1e9)
                    when (key) {
                        "010D" -> require(num in 0.0..255.0)
                        "015E" -> require(num in 0.0..3276.75)
                        "event_ms" -> require(num >= 0 && num <= ms)
                    }
                    fields[index.getValue(key)] = num
                }
                val sample = Sample(ms, fields)
                val last = rows.lastOrNull()
                if (last != null) {
                    val dt = ms - last.ms
                    require(dt > 0)
                    if (dt <= 15000L) {
                        val speed = last["010D"] != null && sample["010D"] != null
                        val flow = last["015E"] != null && sample["015E"] != null
                        if (speed) speedMs += dt
                        if (flow) flowMs += dt
                        if (speed && flow) pairedMs += dt
                    } else gaps++
                }
                stats.add(ms, sample["010D"], sample["015E"])
                rows.add(sample)
            }
            if (text.startsWith('[')) {
                // Exports are flat numeric objects. Reject nested input before recursive JSON parsing.
                require(text.count { it == '[' } == 1 && text.count { it == ']' } == 1)
                var depth = 0
                for (ch in text) {
                    if (ch == '{') depth++
                    if (ch == '}') depth--
                    require(depth in 0..1)
                }
                require(depth == 0)
                val reader = JSONTokener(text)
                require(reader.nextClean() == '[')
                while (true) {
                    require(reader.nextClean() == '{')
                    reader.back()
                    val obj = reader.nextValue() as JSONObject
                    require(obj.length() <= 120)
                    keys.addAll(obj.keys().asSequence().filter { it in index })
                    append(obj.getString("source"), obj.get("elapsed_ms").toString().toLong()) { key ->
                        if (obj.isNull(key)) null else obj.get(key).toString()
                    }
                    when (reader.nextClean()) {
                        ']' -> break
                        ',' -> Unit
                        else -> error("JSON incompleto")
                    }
                }
                require(reader.nextClean() == '\u0000')
            } else {
                val lines = text.lineSequence().iterator()
                val head = lines.next()
                require(head.length <= 8192)
                val header = head.split(',').map { it.trim() }
                require(header.size <= 120 && header.size == header.distinct().size)
                val pos = header.withIndex().associate { it.value to it.index }
                keys.addAll(header.filter { it in index })
                for (line in lines) {
                    if (line.isBlank()) continue
                    require(line.length <= 8192)
                    val cells = line.split(',')
                    require(cells.size == header.size)
                    fun cell(key: String) = cells[pos.getValue(key)].trim()
                    append(cell("source"), cell("elapsed_ms").toLong(), ::cell)
                }
            }
            require(rows.isNotEmpty() && keys.any { it != "event_ms" })
            return TripAnalysis(rows, requireNotNull(source), stats, speedMs, flowMs, pairedMs, gaps, keys)
        }
    }
}
