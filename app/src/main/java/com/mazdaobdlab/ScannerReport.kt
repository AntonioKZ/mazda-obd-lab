package com.mazdaobdlab

import java.util.Locale

internal enum class Finding(val title: String) {
    CYCLE("Test fallito nel ciclo del report"),
    CONFIRMED("Confermati senza esito del ciclo"),
    PENDING("Pendenti"),
    HISTORY("Archiviati o storici"),
    INCOMPLETE("Solo test incompleti"),
    UNKNOWN("Stato da verificare")
}

internal data class ScannerEntry(
    val module: String,
    val code: String,
    val finding: Finding,
    val confirmed: Boolean,
    val incomplete: Boolean
)

internal data class ScannerReport(val entries: List<ScannerEntry>, val duplicates: Int) {
    companion object {
        private val codeLine = Regex("""^([PCBU][0-3][0-9A-F]{3})(?:\(([0-9A-F]{2})\)|:([0-9A-F]{2}))?(?=\s|$|\[|&)""", RegexOption.IGNORE_CASE)
        private val titleLine = Regex("""^[\p{L}\p{N} ()/._-]{1,70}$""")
        private val vin = Regex("""[A-HJ-NPR-Z0-9]{16,17}""", RegexOption.IGNORE_CASE)
        private fun module(raw: String): String {
            val label = raw.trim()
            if (!label.matches(titleLine) || vin.containsMatchIn(label)) return "Modulo"
            val half = label.length / 2
            val single = if (half > 0 && label.take(half) == label.drop(half)) label.take(half) else label
            return when (single.lowercase(Locale.ROOT)) {
                "obd-ii", "obd2", "obd-ii obd-ii" -> "OBD-II"
                "engine control unit", "engine control unit engine control unit", "pcm" -> "Motore"
                else -> single
            }
        }

        /** Parse English Car Scanner text, never infer a failed test from the code alone. */
        fun parse(text: String): ScannerReport {
            require(text.length <= 256_000)
            val rows = mutableListOf<ScannerEntry>()
            var group = "OBD-II"
            var title = false
            var code: String? = null
            var archived = false
            var status = ""
            fun finish() {
                val id = code ?: return
                val flags = status.lowercase(Locale.ROOT).split(',').map { it.trim().trimEnd('.') }
                val confirmed = "confirmed" in flags
                val incomplete = flags.any { it.startsWith("test not completed") }
                val history = "test failed since last dtc clear" in flags
                val cycle = flags.any { it == "test failed" || it == "test failed (current drive cycle)" ||
                    it == "test failed during this operation cycle" || it == "test failed this operation cycle" }
                val finding = when {
                    cycle -> Finding.CYCLE
                    archived -> Finding.HISTORY
                    confirmed -> Finding.CONFIRMED
                    flags.any { it == "pending" || it == "pending dtc" } -> Finding.PENDING
                    history -> Finding.HISTORY
                    incomplete && flags.all { it.startsWith("test not completed") } -> Finding.INCOMPLETE
                    else -> Finding.UNKNOWN
                }
                rows.add(ScannerEntry(group, id, finding, confirmed, incomplete))
                require(rows.size <= 1000)
                code = null
                status = ""
            }
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("====") -> { finish(); title = true }
                    line.startsWith("----") -> { finish(); title = false }
                    line.startsWith("Status:", true) -> status = line.substringAfter(':').trim()
                    line.startsWith("DTCs:", true) -> title = false
                    else -> {
                        val match = codeLine.find(line)
                        if (match != null) {
                            finish()
                            title = false
                            val (id, suffix, alt) = match.destructured
                            val sub = suffix.ifEmpty { alt }
                            code = (id + if (sub.isEmpty()) "" else ":$sub").uppercase(Locale.ROOT)
                            archived = line.contains("Archive (inactive)", true)
                        } else if (title) {
                            group = module(line)
                            title = false
                        } else if (status.endsWith(',')) {
                            status += " $line"
                        }
                    }
                }
            }
            finish()
            val unique = rows.distinct()
            val specific = unique.filter { it.module != "OBD-II" }.map { it.copy(module = "OBD-II") }.toSet()
            val kept = unique.filterNot { it in specific }
            return ScannerReport(kept, rows.size - kept.size)
        }
    }
}
