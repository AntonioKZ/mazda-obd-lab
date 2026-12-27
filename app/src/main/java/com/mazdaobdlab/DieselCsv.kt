package com.mazdaobdlab

import java.util.Locale

internal data class ExternalSeries(val name: String, val unit: String, val channel: Diesel?,
                                  val samples: Int, val last: Double, val low: Double, val high: Double)

/** Offline, explicit names and units. No column data is used as a command or persisted. */
internal object DieselCsv {
    const val LIMIT = 4_000_000
    private val units = mapOf("km" to "km", "g/l" to "g/L", "kpa" to "kPa", "mbar" to "mbar",
        "g" to "g", "ml" to "mL", "%" to "%", "mg/str" to "mg/str", "mg/stroke" to "mg/str",
        "mm3/str" to "mm³/str", "mm3/stroke" to "mm³/str", "mm³/stroke" to "mm³/str",
        "mm³/str" to "mm³/str", "mg/ciclo" to "mg/ciclo", "mm3/ciclo" to "mm³/ciclo",
        "count" to "eventi", "events" to "eventi", "eventi" to "eventi", "times" to "eventi", "#" to "eventi")
    private val field = Regex("""^([^()\[\]]+?)(?:\s*[\[(]([^()\[\]]+)[\])])?$""")
    private val space = Regex("""[\s_-]+""")
    private val number = Regex("""[+-]?(?:\d+(?:[.,]\d+)?|[.,]\d+)""")
    private data class Column(val name: String, val unit: String, val channel: Diesel? = null,
                              val signed: Boolean = false)
    private fun column(label: String, explicitUnit: String = ""): Column? {
        if (label.length !in 1..96 || explicitUnit.length > 32) return null
        val match = field.matchEntire(label.trim()) ?: return null
        if ('(' in label && !label.trimEnd().endsWith(')')) return null
        if ('[' in label && !label.trimEnd().endsWith(']')) return null
        val key = match.groupValues[1].trim().uppercase(Locale.ROOT).replace(space, "_")
        val inline = match.groupValues[2].trim()
        fun unit(s: String) = units[s.trim().lowercase(Locale.ROOT)]
        val u = unit(explicitUnit.ifBlank { inline }) ?: return null
        if (inline.isNotBlank() && unit(inline) != u) return null
        fun known(channel: Diesel) = if (u == channel.unit || (channel == Diesel.PRESSURE && u == "mbar"))
            Column(channel.label, u, channel, channel == Diesel.PRESSURE) else null
        return when (key) {
            "ODO", "ODOMETER", "TOTAL_DISTANCE", "ODOMETRO" -> known(Diesel.ODO)
            "DPF_PM_ACC", "PM_ACC", "DPF_PM_ACCUMULATION" -> known(Diesel.PM)
            "DPF_PM_GEN", "PM_GEN", "DPF_PM_GENERATION" -> known(Diesel.PM_GEN)
            "DPF_PM_ACC_DSD", "PM_ACC_DSD" -> known(Diesel.PM_DSD)
            "DPF_DP", "DP_DPF", "DPF_DIFFERENTIAL_PRESSURE" -> known(Diesel.PRESSURE)
            "DPF_REG_DIS", "DPF_REGEN_DIST", "DPF_REGENERATION_DISTANCE" -> known(Diesel.DISTANCE)
            "DPF_REG_CNT", "DPF_REGEN_CNT", "DPF_REGENERATION_COUNT" -> known(Diesel.COUNT)
            "OIL_DIL_CNT" -> known(Diesel.OIL_COUNT)
            "DPF_ASH", "DPF_ASH_MASS", "ASH_ACC", "CENERI_DPF" ->
                if (u in setOf("g", "g/L", "%")) Column("Ceneri DPF", u) else null
            "OIL_DIL", "OIL_DILUTION", "DILUIZIONE_OLIO" ->
                if (u in setOf("g", "mL", "%")) Column("Diluizione olio", u) else null
            "DPF_REG_INT", "DPF_REG_INTERRUPTED", "DPF_INTERRUPTED_REGENERATIONS" ->
                if (u == "eventi") Column("Rigenerazioni interrotte", u) else null
            else -> {
                if (u !in setOf("mg/str", "mm³/str", "mg/ciclo", "mm³/ciclo")) return null
                for (i in 1..4) if (key in setOf("INJ_CMP_$i", "INJ_CMP$i", "INJ_CORR_$i",
                        "INJECTOR_${i}_CORRECTION", "CORREZIONE_INIETTORE_$i"))
                    return Column("Correzione iniettore $i", u, signed = true)
                null
            }
        }
    }

    private fun cells(line: String, delimiter: Char): List<String> {
        require(line.length <= 16384)
        val out = mutableListOf<String>()
        val item = StringBuilder()
        var quote = false
        var ended = false
        var i = 0
        fun add() {
            require(out.size < 256)
            out.add(item.toString().trim())
            item.clear()
            ended = false
        }
        while (i < line.length) {
            val c = line[i++]
            when {
                quote && c == '"' && line.getOrNull(i) == '"' -> { item.append('"'); i++ }
                quote && c == '"' -> { quote = false; ended = true }
                quote -> item.append(c)
                c == delimiter -> add()
                c == '"' -> { require(item.isBlank() && !ended); quote = true }
                ended -> require(c.isWhitespace())
                else -> item.append(c)
            }
        }
        require(!quote)
        add()
        return out
    }

    fun parse(text: String): List<ExternalSeries> {
        require(text.length <= LIMIT)
        val lines = text.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.iterator()
        require(lines.hasNext())
        val head = lines.next()
        val sep = if (';' in head) ';' else if ('\t' in head) '\t' else ','
        val names = cells(head, sep)
        val upper = names.map { it.uppercase(Locale.ROOT) }
        val pid = upper.indexOf("PID")
        val value = upper.indexOf("VALUE")
        val unit = upper.indexOfFirst { it in setOf("UNITS", "UNIT") }
        val longForm = pid >= 0 && value >= 0 && unit >= 0
        if (longForm) require(listOf(pid, value, unit).all { idx -> upper.count { it == upper[idx] } == 1 })
        val columns = if (longForm) emptyList() else names.mapIndexedNotNull { i, name ->
            column(name)?.let { i to it }
        }
        require(longForm || columns.isNotEmpty())
        require(columns.distinctBy { it.second }.size == columns.size)
        val series = linkedMapOf<Column, ExternalSeries>()
        fun record(col: Column, cell: String) {
            if (cell.length !in 1..24 || !number.matches(cell)) return
            val v = cell.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() } ?: return
            if (!col.signed && v < 0 || col.unit == "%" && v > 100 || col.unit == "eventi" && v % 1.0 != 0.0) return
            val current = series[col]
            series[col] = if (current == null) ExternalSeries(col.name, col.unit, col.channel, 1, v, v, v)
                else current.copy(samples = current.samples + 1, last = v, low = minOf(v, current.low), high = maxOf(v, current.high))
        }
        var count = 0
        for (line in lines) {
            require(++count <= 100_000)
            val data = cells(line, sep)
            require(data.size == names.size)
            if (longForm) column(data[pid], data[unit])?.let { record(it, data[value]) }
            else for ((i, col) in columns) record(col, data[i])
        }
        return series.values.toList()
    }
}
