package com.mazdaobdlab

import java.util.Locale

/** Fixed workshop routes. Addresses are candidates until a matching physical response arrives. */
internal enum class Station(val bus: String, val tx: String, val nameIt: String) {
    ENGINE("HS", "7E0", "Motore"),
    IC("HS", "720", "Quadro strumenti"),
    ABS("HS", "760", "ABS / DSC"),
    BODY("HS", "726", "Carrozzeria"),
    EPS("HS", "730", "Servosterzo"),
    ACCESS("HS", "731", "Accesso / SSU"),
    SRS("HS", "737", "Airbag / SRS"),
    MS_IC("MS", "720", "Quadro strumenti"),
    CLIMATE("MS", "733", "Climatizzatore");

    val rx = (tx.toInt(16) + 8).toString(16).uppercase(Locale.ROOT)
    val caption = "$bus  $tx → $rx"
}

internal enum class CheckKind(val title: String) {
    PCM("Motore PCM"),
    MAZDA("Mazda · DPF"),
    HS("HS-CAN"),
    MS("MS-CAN"),
    SINGLE("Singola centralina"),
    ALL("Tutte")
}

internal data class ReadStep(val station: Station, val request: String)
internal data class ScanRow(val step: ReadStep, val raw: String, val ms: Long) {
    val reply = IsoReply.parse(step.station.rx, step.request, raw)
}
internal data class Scan(val kind: CheckKind, val origin: String, val time: Long, val rows: List<ScanRow>,
                         val note: String = "", val dashKm: Int? = null, val station: Station? = null)

internal data class IsoReply(val bytes: List<Int>?, val problem: String = "") {
    companion object {
        private fun error(message: String) = IsoReply(null, message)

        /** ATH1, D0, CAF1: one CAN header and explicit PCI per line. Reject ambiguous framing. */
        fun parse(rx: String, request: String, raw: String): IsoReply {
            if (raw.length > 4096) return error("Risposta troppo lunga")
            val lines = raw.uppercase(Locale.ROOT).trim().removeSuffix(">").lineSequence()
                .map { it.trim().replace(" ", "").replace("\t", "").removePrefix("SEARCHING...") }
                .filter { it.isNotEmpty() }.toList()
            if (lines.isEmpty() || lines == listOf("NODATA")) return error("Nessuna risposta")
            var count = -1
            var seq = 1
            val joined = mutableListOf<Int>()
            for ((i, line) in lines.withIndex()) {
                if (line.contains("ERROR") || line == "STOPPED" || line == "?") return error("Errore adattatore")
                if (!line.startsWith(rx)) return error("Indirizzo inatteso")
                val body = line.drop(3)
                if (body.length !in 4..16 || body.length % 2 != 0 || !body.all { it in "0123456789ABCDEF" })
                    return error("Frame non valido")
                val data = body.chunked(2).map { it.toInt(16) }
                when (data[0] shr 4) {
                    0 -> {
                        count = data[0] and 15
                        if (lines.size != 1 || count !in 1..7 || data.size <= count)
                            return error("Lunghezza non valida")
                        joined.addAll(data.drop(1).take(count))
                    }
                    1 -> {
                        if (i != 0 || data.size != 8) return error("Primo frame non valido")
                        count = ((data[0] and 15) shl 8) + data[1]
                        if (count !in 8..1024) return error("Lunghezza non valida")
                        joined.addAll(data.drop(2))
                    }
                    2 -> {
                        if (joined.size >= count || (data[0] and 15) != seq) return error("Sequenza ISO-TP errata")
                        val need = minOf(7, count - joined.size)
                        if (data.size <= need) return error("Frame troncato")
                        joined.addAll(data.drop(1).take(need))
                        seq = (seq + 1) and 15
                    }
                    else -> return error("PCI non riconosciuto")
                }
            }
            if (joined.size != count) return error("Risposta incompleta")
            val req = request.chunked(2).map { it.toInt(16) }
            if (joined.size == 3 && joined[0] == 0x7F && joined[1] == req[0])
                return error("Risposta negativa · NRC %02X".format(Locale.ROOT, joined[2]))
            val prefix = listOf(req[0] + 0x40) + if (req[0] == 0x19) listOf(2) else req.drop(1)
            if (joined.take(prefix.size) != prefix) return error("Servizio o identificativo inatteso")
            return IsoReply(joined.drop(prefix.size))
        }
    }
}

internal data class Fault(val code: String, val flags: Int) {
    val finding: Finding get() = when {
        flags and 3 != 0 -> Finding.CYCLE
        flags and 8 != 0 -> Finding.CONFIRMED
        flags and 4 != 0 -> Finding.PENDING
        flags and 32 != 0 -> Finding.HISTORY
        flags and 128 != 0 -> Finding.UNKNOWN
        flags and 80 != 0 -> Finding.INCOMPLETE
        else -> Finding.UNKNOWN
    }
    val message: String get() = buildList {
        if (flags and 1 != 0) add("ultimo test fallito")
        if (flags and 2 != 0) add("fallito nel ciclo")
        if (flags and 4 != 0) add("pendente")
        if (flags and 8 != 0) add("confermato")
        if (flags and 16 != 0) add("incompleto da azzeramento")
        if (flags and 32 != 0) add("fallito da azzeramento")
        if (flags and 64 != 0) add("incompleto nel ciclo")
        if (flags and 128 != 0) add("spia richiesta")
    }.joinToString(" · ").ifEmpty { "stato ignoto" }
}

internal fun IsoReply.software(): String? {
    val data = bytes?.dropLastWhile { it == 0 || it == 255 } ?: return null
    if (data.size !in 1..64 || !data.all { it in 32..126 }) return null
    return data.map { it.toChar() }.joinToString("").trim().ifEmpty { null }
}

internal fun IsoReply.faults(): List<Fault>? {
    val data = bytes ?: return null
    if (data.isEmpty() || data[0] == 0 || data.size % 4 != 1) return null
    return data.drop(1).chunked(4).map { part ->
        val code = "%c%02X%02X:%02X".format(Locale.ROOT, "PCBU"[part[0] shr 6], part[0] and 63, part[1], part[2])
        Fault(code, part[3] and data[0])
    }
}

/** No free-form diagnostic requests, address ranges, VIN reads or programming sessions. */
internal object Inspection {
    const val SOFTWARE = "22F188"
    const val BOOT = "22F180"
    const val PART = "22F187"
    const val DTC = "1902FF"
    const val SPEED = "010D"
    private val controls = setOf("ATTP6", "ATDPN", "ATH1", "ATD0", "ATCAF1", "ATCFC1",
        "STP53", "STPR", "ATZ") + Station.entries.flatMap { listOf("ATSH" + it.tx, "ATCRA" + it.rx) }
    fun permitted(command: String) = command in controls || command in setOf(SPEED, SOFTWARE, BOOT, PART, DTC) ||
        Diesel.find(command) != null

    fun plan(kind: CheckKind, station: Station? = null): List<ReadStep> = when (kind) {
        CheckKind.PCM -> listOf(ReadStep(Station.ENGINE, SOFTWARE), ReadStep(Station.ENGINE, BOOT), ReadStep(Station.ENGINE, PART), ReadStep(Station.ENGINE, DTC)) +
            Diesel.entries.map { ReadStep(Station.ENGINE, it.request) }
        CheckKind.MAZDA -> Diesel.entries.map { ReadStep(Station.ENGINE, it.request) }
        CheckKind.HS, CheckKind.MS -> Station.entries.filter { it.bus == kind.name }.flatMap {
            listOf(ReadStep(it, SOFTWARE), ReadStep(it, BOOT), ReadStep(it, PART), ReadStep(it, DTC))
        }
        CheckKind.SINGLE -> {
            val target = requireNotNull(station) { "Centralina non selezionata" }
            listOf(ReadStep(target, SOFTWARE), ReadStep(target, BOOT), ReadStep(target, PART), ReadStep(target, DTC))
        }
        // HS/PCM prima, MS per ultima: se l'adattatore non supporta MS, i dati HS restano già raccolti.
        CheckKind.ALL -> plan(CheckKind.PCM) +
            Station.entries.filter { it.bus == "HS" && it != Station.ENGINE }.flatMap {
                listOf(ReadStep(it, SOFTWARE), ReadStep(it, BOOT), ReadStep(it, PART), ReadStep(it, DTC))
            } + plan(CheckKind.MS)
    }

    /** Caller owns a dedicated adapter connection and resets it at the end. */
    fun run(kind: CheckKind, send: (String) -> String, record: (ScanRow) -> Unit, station: Station? = null) {
        fun ask(command: String): String {
            check(permitted(command))
            return send(command)
        }
        fun ok(command: String) {
            check(ask(command).trim().equals("OK", true)) { "Comando adattatore non confermato · $command" }
        }
        fun configure() {
            listOf("ATH1", "ATD0", "ATCAF1", "ATCFC1").forEach { ok(it) }
        }
        var target: Station? = null
        fun read(step: ReadStep): ScanRow {
            if (target != step.station) {
                ok("ATSH" + step.station.tx)
                ok("ATCRA" + step.station.rx)
                target = step.station
            }
            val start = System.nanoTime()
            val raw = ask(step.request)
            val row = ScanRow(step, raw, (System.nanoTime() - start) / 1_000_000)
            record(row)
            return row
        }
        fun stopped() {
            val speed = read(ReadStep(Station.ENGINE, SPEED)).reply.bytes?.singleOrNull()
            check(speed == 0) { if (speed == null) "Velocità non verificabile. Lettura sospesa."
                else "Velocità diversa da zero. Lettura sospesa." }
        }
        ok("ATTP6")
        check(ask("ATDPN").trim().uppercase(Locale.ROOT) in setOf("6", "A6")) {
            "Richiesto CAN 11 bit a 500 kbit/s"
        }
        configure()
        stopped()
        var msActive = false
        fun activateMs() {
            if (msActive) return
            ok("STP53")
            check(ask("STPR").trim() == "53") { "MS-CAN non confermato dall’adattatore" }
            configure()
            target = null
            msActive = true
        }
        if (kind == CheckKind.MS || (kind == CheckKind.SINGLE && station?.bus == "MS")) activateMs()
        for (step in plan(kind, station)) {
            if (step.station.bus == "MS") activateMs()
            if ((kind == CheckKind.HS || kind == CheckKind.ALL) &&
                step.request == SOFTWARE && step.station != Station.ENGINE) {
                if (!msActive) stopped()
            }
            if ((kind == CheckKind.MAZDA || kind == CheckKind.PCM || kind == CheckKind.ALL) &&
                step.request == Diesel.COUNT.request) stopped()
            read(step)
        }
    }
}
