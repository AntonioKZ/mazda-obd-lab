package com.mazdaobdlab

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal fun Scan.json(): JSONObject {
    val items = JSONArray()
    for (row in rows) {
        val n = row.step.station
        val o = JSONObject().put("station", n.name).put("bus", n.bus).put("tx", n.tx).put("rx", n.rx)
            .put("request", row.step.request).put("latency_ms", row.ms).put("raw", row.raw)
            .put("issue", row.reply.problem)
            .put("pending_responses_nrc78", row.reply.pendingResponses)
        if (row.step.request in setOf(Inspection.SOFTWARE, Inspection.BOOT, Inspection.PART)) {
            o.put("software", row.reply.software() ?: JSONObject.NULL)
            row.reply.bytes?.let { o.put("payload", JSONArray(it)) }
        }
        if (row.step.request == Inspection.DTC) {
            val codes = row.reply.faults()
            o.put("codes", if (codes == null) JSONObject.NULL else JSONArray().also { list ->
                codes.forEach { f ->
                    list.put(JSONObject().put("code", f.code).put("flags", f.flags)
                        .put("flags_hex", "%02X".format(java.util.Locale.ROOT, f.flags))
                        .put("finding", f.finding.name).put("active_like", f.activeLike)
                        .put("state", f.message))
                }
            })
        }
        Diesel.find(row.step.request)?.let { signal ->
            val reading = signal.decode(row.reply)
            o.put("signal", signal.name).put("unit", signal.unit).put("experimental", true)
                .put("value", reading.value ?: JSONObject.NULL).put("issue", reading.issue)
            row.reply.bytes?.let { o.put("payload", JSONArray(it)) }
        }
        items.put(o)
    }
    val inventory = JSONArray()
    Station.entries.forEach { st -> inventory.put(JSONObject().put("station", st.name)
        .put("label", st.nameIt).put("bus", st.bus).put("tx", st.tx).put("rx", st.rx)
        .put("address_status", st.addressStatus)) }
    inventory.put(JSONObject().put("label", "Freno di stazionamento elettrico EPB")
        .put("address_status", "known_not_addressed"))
    inventory.put(JSONObject().put("label", "Multimedia CMU")
        .put("address_status", "known_not_addressed"))
    return JSONObject().put("schema", 3).put("module_inventory", inventory)
        .put("read_only", true).put("source", origin).put("utc_ms", time)
        .put("type", kind.name).put("station", station?.name ?: JSONObject.NULL).put("note", note).put("rows", items).also { json ->
            if (kind in setOf(CheckKind.MAZDA, CheckKind.PCM, CheckKind.ALL)) {
                json.put("dash_km_manual", dashKm ?: JSONObject.NULL)
                json.put("pcm_minus_dash_km", gap() ?: JSONObject.NULL)
            }
        }
}

internal fun readScan(text: String): Scan {
    require(text.length <= 512000)
    val o = JSONObject(text)
    require(o.getInt("schema") in 1..3)
    val source = o.getString("source")
    require(source in setOf("SIM", "OBD"))
    val kind = CheckKind.valueOf(o.getString("type"))
    val station = if (o.isNull("station")) null else Station.valueOf(o.getString("station"))
    val steps = Inspection.plan(kind, station).toSet() + ReadStep(Station.ENGINE, Inspection.SPEED)
    val items = o.getJSONArray("rows")
    require(items.length() <= 80)
    val rows = (0 until items.length()).map { i ->
        val r = items.getJSONObject(i)
        val station = Station.valueOf(r.getString("station"))
        val step = ReadStep(station, r.getString("request"))
        require(step in steps && r.getString("rx") == station.rx && r.getString("tx") == station.tx &&
            r.getString("bus") == station.bus)
        ScanRow(step, r.getString("raw"), r.getLong("latency_ms"))
    }
    val dash = if (o.isNull("dash_km_manual")) null else o.get("dash_km_manual").toString().toInt().also {
        require(kind in setOf(CheckKind.MAZDA, CheckKind.PCM, CheckKind.ALL) && it in 0..9_999_999)
    }
    return Scan(kind, source, o.getLong("utc_ms"), rows, o.getString("note"), dash, station)
}

internal data class ModuleInfo(val title: String, val label: String, val target: Station?,
                               val software: String?, val boot: String?, val noDtc: Boolean,
                               val entries: List<ScannerEntry>)

internal data class EcuReport(val modules: List<ModuleInfo>, val scan: ScannerReport) {
    companion object {
        private val names = linkedMapOf(
            "Engine control unit" to ("Motore" to Station.ENGINE),
            "ABS control unit" to ("ABS / DSC" to Station.ABS),
            "Dashboard" to ("Quadro strumenti" to Station.IC),
            "BCM" to ("Carrozzeria" to Station.BODY),
            "Steering" to ("Servosterzo" to Station.EPS),
            "Access system" to ("Accesso / SSU" to Station.ACCESS),
            "SRS/Airbag" to ("Airbag / SRS" to Station.SRS),
            "Parking brake" to ("Freno di stazionamento" to null),
            "Multimedia" to ("Multimedia" to null)
        )
        fun parse(text: String): EcuReport {
            val scan = ScannerReport.parse(text)
            val found = linkedSetOf<String>()
            val sw = mutableMapOf<String, String>()
            val boot = mutableMapOf<String, String>()
            val clean = mutableSetOf<String>()
            var current = ""
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                val key = names.keys.firstOrNull { line.equals(it, true) || line.equals(it + it, true) }
                if (key != null) {
                    current = key
                    found.add(key)
                } else if (line.startsWith("===") || line.startsWith("OBD-II", true)) current = ""
                else if (current.isNotEmpty()) {
                    val v = line.substringAfter(':', "").trim()
                    if (line.startsWith("No DTC found", true)) clean.add(current)
                    if (v.length in 1..64 && v.matches(Regex("[a-zA-Z0-9._ /-]+"))) {
                        if (line.startsWith("Manufacturer ECU software number:", true)) sw[current] = v
                        if (line.startsWith("Boot software identification:", true)) boot[current] = v
                    }
                }
            }
            return EcuReport(found.map { title ->
                val (label, station) = names.getValue(title)
                val module = if (station == Station.ENGINE) "Motore" else title
                val codes = scan.entries.filter { it.module.equals(module, true) }
                ModuleInfo(title, label, station, sw[title], boot[title], title in clean && codes.isEmpty(), codes)
            }, scan)
        }
    }
}

/** Produces actual PCI segments so the offline preview uses the same decoder. */
internal class ScanDemo(private val nextStop: Boolean = false) {
    private var rx = "7E8"
    fun send(cmd: String): String {
        require(Inspection.permitted(cmd))
        if (cmd.startsWith("ATCRA")) rx = cmd.takeLast(3)
        Diesel.find(cmd)?.let { signal ->
            val bytes = if (nextStop) when (signal) {
                Diesel.ODO -> "018768"
                Diesel.COUNT -> "0141"
                Diesel.DISTANCE -> "00008000"
                Diesel.PM -> "0280"
                Diesel.PM_DSD -> "0250"
                Diesel.PM_GEN -> "0300"
                else -> signal.sample
            } else signal.sample
            return pack("62" + cmd.drop(2) + bytes)
        }
        return when (cmd) {
            "ATDPN" -> "6"
            "STPR" -> "53"
            Inspection.SPEED -> pack("410D00")
            Inspection.SOFTWARE -> pack("62F188" + ("SIM-" + rx + "-A").toByteArray().joinToString("") {
                "%02X".format(Locale.ROOT, it)
            })
            Inspection.BOOT, Inspection.PART -> pack("62" + cmd.drop(2) + ("SIM-" + cmd.drop(4) + "-" + rx).toByteArray().joinToString("") { "%02X".format(Locale.ROOT, it) })
            Inspection.DTC -> when (rx) {
                // Real CX-3 PCM/SRS send NRC 78 before the positive multi-frame reply.
                "7E8" -> "$rx 03 7F 19 78\r" + pack("5902FF0101002023450040")
                "73F" -> "$rx 03 7F 19 78\r" + pack("5902CA01010049")
                "768" -> pack("5902FF5234000B")
                else -> pack("5902FF")
            }
            else -> "OK"
        }
    }
    private fun pack(data: String): String {
        val n = data.length / 2
        if (n <= 7) return "$rx 0$n $data"
        return buildString {
            append("$rx %04X ".format(Locale.ROOT, 0x1000 + n))
            append(data.take(12))
            data.drop(12).chunked(14).forEachIndexed { i, s ->
                append("\r$rx %02X $s".format(Locale.ROOT, 0x20 + (i + 1) % 16))
            }
        }
    }
}
