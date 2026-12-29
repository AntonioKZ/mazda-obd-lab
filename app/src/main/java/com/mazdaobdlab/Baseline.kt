package com.mazdaobdlab

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

internal data class BaselineSnapshot(
    val id: String,
    val label: String,
    val createdUtcMs: Long,
    val odometerKm: Double?,
    val condition: String,
    val notes: String,
    val source: String,
    val metrics: Map<String, Double>,
    val modules: Map<String, String>,
    val dtc: Map<String, List<String>>,
    val rawScans: List<JSONObject> = emptyList()
) {
    fun json(): JSONObject = JSONObject()
        .put("schema", 2).put("format", "sky-d-baseline")
        .put("id", id).put("label", label).put("created_utc_ms", createdUtcMs)
        .put("odometer_km", odometerKm ?: JSONObject.NULL)
        .put("condition", condition).put("notes", notes).put("source", source)
        .put("metrics", JSONObject(metrics))
        .put("modules", JSONObject(modules))
        .put("dtc", JSONObject().also { o -> dtc.forEach { (k, v) -> o.put(k, JSONArray(v)) } })
        .put("raw_scans", JSONArray(rawScans))
        .put("privacy", JSONObject().put("gps_included", false).put("vin_included", false))

    companion object {
        fun parse(text: String): BaselineSnapshot {
            require(text.length <= 2_000_000) { "Baseline troppo grande" }
            val o = JSONObject(text)
            require(o.optString("format") == "sky-d-baseline" && o.optInt("schema") in 1..2) { "Formato baseline non riconosciuto" }
            fun doubles(name: String): Map<String, Double> {
                val x = o.optJSONObject(name) ?: return emptyMap()
                return x.keys().asSequence().mapNotNull { k ->
                    x.optDouble(k, Double.NaN).takeIf { it.isFinite() }?.let { k to it }
                }.toMap()
            }
            fun strings(name: String): Map<String, String> {
                val x = o.optJSONObject(name) ?: return emptyMap()
                return x.keys().asSequence().associateWith { x.optString(it) }
            }
            val dtcObj = o.optJSONObject("dtc") ?: JSONObject()
            val dtc = dtcObj.keys().asSequence().associateWith { k ->
                val a = dtcObj.optJSONArray(k) ?: JSONArray()
                (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
            }
            val raw = o.optJSONArray("raw_scans") ?: JSONArray()
            val parsedMetrics = doubles("metrics").toMutableMap()
            if (o.optInt("schema") == 1) {
                // 1.5.0 and earlier stored SAE PID 018B byte C (0..255) as if it were percent.
                parsedMetrics["dpf_trigger_percent"]?.let { rawByte ->
                    parsedMetrics["dpf_trigger_raw_byte"] = rawByte
                    parsedMetrics["dpf_trigger_percent"] = rawByte * 100.0 / 255.0
                }
                parsedMetrics["018B_regen_trigger_pct"]?.let { rawByte ->
                    parsedMetrics["018B_regen_trigger_raw_byte"] = rawByte
                    parsedMetrics["018B_regen_trigger_pct"] = rawByte * 100.0 / 255.0
                }
            }
            return BaselineSnapshot(
                id = o.optString("id").ifBlank { "baseline-${o.optLong("created_utc_ms")}" },
                label = o.optString("label").ifBlank { "Baseline" }.take(120),
                createdUtcMs = o.optLong("created_utc_ms"),
                odometerKm = o.optDouble("odometer_km", Double.NaN).takeIf { it.isFinite() },
                condition = o.optString("condition").take(80),
                notes = LogRedaction.text(o.optString("notes")).take(1000),
                source = o.optString("source").take(80),
                metrics = parsedMetrics, modules = strings("modules"), dtc = dtc,
                rawScans = (0 until minOf(raw.length(), 20)).mapNotNull { raw.optJSONObject(it) }
                    .map { LogRedaction.json(it) }
            )
        }

        /** Riferimento iniziale dai log reali 1.4.1 del 29/12/2026: utile, ma non "auto perfetta". */
        fun initial141(): BaselineSnapshot = BaselineSnapshot(
            id = "riferimento-20261229-141",
            label = "Riferimento iniziale 29/12/2026 (log 1.4.1)",
            createdUtcMs = 1798563420000L,
            odometerKm = 127935.0,
            condition = "Caldo, fine secondo viaggio",
            notes = "Dai log 1.4.1: due viaggi reali, nessuna rigenerazione. Non è ancora la baseline dopo meccanico/tagliando.",
            source = "OBD",
            metrics = mapOf(
                "pcm_odometer_km" to 127935.0,
                "dpf_regen_count" to 348.0,
                "dpf_distance_since_regen_km" to 98.10,
                "dpf_pm_acc_g_l" to 0.656,
                "dpf_pm_gen_g_l" to 3.711,
                "dpf_trigger_percent" to 45.0 * 100.0 / 255.0,
                "dpf_trigger_raw_byte" to 45.0,
                "idle_rpm_median" to 801.0,
                "idle_maf_median_gps" to 3.31,
                "idle_rail_median_kpa" to 39800.0,
                "trip_distance_km" to 21.59,
                "trip_fuel_l_100km_estimate" to 4.0,
                "map_max_kpa" to 257.5,
                "egt1_max_c" to 718.0,
                "coolant_max_c" to 93.0,
                "oil_max_c" to 98.0
            ),
            modules = mapOf("PCM" to "letto 7E0→7E8"),
            dtc = emptyMap()
        )
    }
}

internal data class BaselineDiff(
    val key: String, val before: Double?, val after: Double?,
    val delta: Double?, val percent: Double?, val warning: Boolean
)

internal object BaselineCompare {
    fun compare(before: BaselineSnapshot, after: BaselineSnapshot, thresholdPercent: Double): List<BaselineDiff> {
        require(thresholdPercent in 1.0..100.0)
        return (before.metrics.keys + after.metrics.keys).sorted().map { key ->
            val a = before.metrics[key]; val b = after.metrics[key]
            val delta = if (a != null && b != null) b - a else null
            val percent = if (a != null && b != null && abs(a) > 1e-9) delta!! / abs(a) * 100.0 else null
            BaselineDiff(key, a, b, delta, percent,
                warning = percent != null && abs(percent) >= thresholdPercent)
        }
    }

    fun dtcChanges(before: BaselineSnapshot, after: BaselineSnapshot): List<String> {
        val out = mutableListOf<String>()
        (before.dtc.keys + after.dtc.keys).sorted().forEach { module ->
            val old = before.dtc[module].orEmpty().toSet()
            val new = after.dtc[module].orEmpty().toSet()
            (new - old).sorted().forEach { out += "$module: nuovo DTC $it" }
            (old - new).sorted().forEach { out += "$module: DTC non più restituito $it" }
        }
        return out
    }
}

internal data class FuelFilterEvent(
    val utcMs: Long, val odometerKm: Double?, val waterFound: String,
    val filterReplaced: Boolean, val notes: String
) {
    fun json() = JSONObject().put("utc_ms", utcMs)
        .put("odometer_km", odometerKm ?: JSONObject.NULL)
        .put("water_found", waterFound).put("filter_replaced", filterReplaced)
        .put("notes", notes)
    companion object {
        fun parse(o: JSONObject) = FuelFilterEvent(
            o.optLong("utc_ms"),
            o.optDouble("odometer_km", Double.NaN).takeIf { it.isFinite() },
            o.optString("water_found").take(80), o.optBoolean("filter_replaced"),
            LogRedaction.text(o.optString("notes")).take(500)
        )
    }
}

internal class BaselineStore(private val dir: File) {
    private val fuelFile get() = File(dir, "filtro-gasolio.json")
    private val selectedFile get() = File(dir, "selected-baseline.txt")
    fun selectedId(): String = runCatching { selectedFile.readText().trim() }.getOrDefault("")
    fun select(id: String) {
        dir.mkdirs(); selectedFile.writeText(id, Charsets.UTF_8)
    }
    fun fileFor(snapshot: BaselineSnapshot): File =
        File(dir, snapshot.id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json")
    /** Selected, else latest saved, else initial 1.4.1 reference. Origin is explicit. */
    fun autoBaseline(): Triple<BaselineSnapshot, File, String> {
        val all = list()
        val selected = all.firstOrNull { it.id == selectedId() }
        if (selected != null) return Triple(selected, fileFor(selected), "selected_auto")
        val latest = all.firstOrNull()
        if (latest != null) return Triple(latest, fileFor(latest), "latest_saved_auto")
        val initial = BaselineSnapshot.initial141()
        return Triple(initial, save(initial), "initial_reference_auto")
    }
    fun save(snapshot: BaselineSnapshot): File {
        dir.mkdirs()
        val safe = snapshot.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(dir, "$safe.json")
        val part = File(dir, "$safe.json.part")
        part.writeText(snapshot.json().toString(2), Charsets.UTF_8)
        check(part.renameTo(out) || run { out.writeText(part.readText()); part.delete(); true })
        return out
    }
    fun list(): List<BaselineSnapshot> = dir.listFiles().orEmpty()
        .filter { it.extension == "json" && it.name != fuelFile.name }
        .mapNotNull { runCatching { BaselineSnapshot.parse(it.readText()) }.getOrNull() }
        .sortedByDescending { it.createdUtcMs }
    fun fuelEvents(): List<FuelFilterEvent> = runCatching {
        val a = JSONArray(fuelFile.readText())
        (0 until a.length()).map { FuelFilterEvent.parse(a.getJSONObject(it)) }
            .sortedByDescending { it.utcMs }
    }.getOrDefault(emptyList())
    fun addFuelEvent(event: FuelFilterEvent): List<FuelFilterEvent> {
        dir.mkdirs()
        val all = (fuelEvents() + event).sortedByDescending { it.utcMs }.take(200)
        fuelFile.writeText(JSONArray(all.map { it.json() }).toString(2), Charsets.UTF_8)
        return all
    }
}

internal enum class GuideProcedure(val title: String) {
    BASELINE("A · Controllo completo a fermo"),
    TRIP("B · Viaggio"),
    EXPORT_ONLY("C · Solo invio log")
}

internal data class GuideState(
    val connected: Boolean = false,
    val ecuDone: Set<String> = emptySet(),
    val dtcDone: Boolean = false,
    val liveStopped: Boolean = false,
    val tripRecorded: Boolean = false,
    val baselineSaved: Boolean = false,
    val exportedWithoutNewData: Boolean = false
)

internal data class GuideStep(val label: String, val done: Boolean, val action: String)

internal object GuideLogic {
    fun steps(procedure: GuideProcedure, s: GuideState): List<GuideStep> = when (procedure) {
        GuideProcedure.BASELINE -> listOf(
            GuideStep("Veicolo fermo, quadro acceso, altre app OBD chiuse", s.connected, "live"),
            GuideStep("Collegamento Bluetooth o simulatore", s.connected, "live"),
            GuideStep("Lettura ECU Tutte (PCM + HS + MS)", "ALL" in s.ecuDone || ("HS" in s.ecuDone && "MS" in s.ecuDone), "ecu"),
            GuideStep("DTC letti senza cancellarli", s.dtcDone || s.ecuDone.isNotEmpty(), "ecu"),
            GuideStep("Live a veicolo fermo osservato", s.liveStopped, "live"),
            GuideStep("Baseline salvata con etichetta e condizioni", s.baselineSaved, "baseline"),
            GuideStep("Export unico ZIP", s.exportedWithoutNewData, "export")
        )
        GuideProcedure.TRIP -> listOf(
            GuideStep("Collegamento Bluetooth", s.connected, "live"),
            GuideStep("Registra viaggio avviato prima di partire", s.tripRecorded, "live"),
            GuideStep("A fine viaggio: ferma registrazione e disconnetti", s.tripRecorded && !s.connected, "live"),
            GuideStep("Export unico ZIP", s.exportedWithoutNewData, "export")
        )
        GuideProcedure.EXPORT_ONLY -> listOf(
            GuideStep("Nessuna nuova lettura necessaria", true, "export"),
            GuideStep("Export unico ZIP", s.exportedWithoutNewData, "export")
        )
    }
    fun complete(procedure: GuideProcedure, s: GuideState) = steps(procedure, s).all { it.done }
    fun missingBeforeExport(procedure: GuideProcedure, s: GuideState): List<String> =
        steps(procedure, s).filter { it.action != "export" && !it.done }.map { it.label }
    fun readyForFinalExport(procedure: GuideProcedure, s: GuideState): Boolean =
        missingBeforeExport(procedure, s).isEmpty()
}
