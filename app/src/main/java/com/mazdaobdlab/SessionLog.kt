package com.mazdaobdlab

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Redazione difensiva per eventi/manifest: il RAW OBD resta, gli identificativi no. */
internal object LogRedaction {
    private val mac = Regex("(?i)\\b(?:[0-9A-F]{2}[:-]){5}[0-9A-F]{2}\\b")
    private val vin = Regex("(?i)\\b[A-HJ-NPR-Z0-9]{17}\\b")
    private val path = Regex("(?i)(?:/storage/|/data/|/home/|C:\\\\Users\\\\|content://)[^\\s\"']*")
    private val secret = Regex("(?i)\\b(password|passwd|token|secret|credential|api[_-]?key)\\b\\s*[:=]\\s*[^\\s,;]+")
    private val sensitiveKeys = setOf(
        "vin", "latitude", "longitude", "lat", "lon", "gps", "accuracy_m",
        "mac", "bluetooth_address", "device_address", "password", "token", "secret", "credential"
    )

    fun text(value: String): String = value
        .replace(mac, "**:**:**:**:**:**")
        .replace(vin, "[VIN-redatto]")
        .replace(path, "[percorso-redatto]")
        .replace(secret, "$1=[redatto]")

    fun value(key: String, value: Any?): Any? {
        val normalized = key.lowercase(Locale.ROOT)
        if (normalized in sensitiveKeys || normalized.contains("password") || normalized.contains("token")) {
            return "[redatto]"
        }
        return when (value) {
            null -> JSONObject.NULL
            is String -> text(value)
            is Number, is Boolean -> value
            is JSONObject -> json(value)
            is JSONArray -> JSONArray().also { out ->
                for (i in 0 until value.length()) out.put(value(key, value.opt(i)))
            }
            is Map<*, *> -> JSONObject().also { out ->
                value.forEach { (k, v) -> out.put(k.toString(), value(k.toString(), v)) }
            }
            is Iterable<*> -> JSONArray().also { out -> value.forEach { out.put(value(key, it)) } }
            is Array<*> -> JSONArray().also { out -> value.forEach { out.put(value(key, it)) } }
            else -> text(value.toString())
        }
    }

    fun json(source: JSONObject): JSONObject = JSONObject().also { out ->
        source.keys().forEach { key -> out.put(key, value(key, source.opt(key))) }
    }

    fun maskDevice(name: String?, address: String?): JSONObject {
        val cleanName = name.orEmpty().trim()
        val label = when {
            cleanName.isEmpty() -> "adattatore Bluetooth"
            cleanName.contains("vlinker", true) || cleanName.contains("v-linker", true) -> "V-Linker"
            cleanName.contains("elm", true) -> "ELM327"
            cleanName.contains("obd", true) -> "OBD Bluetooth"
            else -> "adattatore Bluetooth"
        }
        val suffix = address.orEmpty().filter { it.isLetterOrDigit() }.takeLast(2).uppercase(Locale.ROOT)
        return JSONObject().put("device_label", label)
            .put("device_address_masked", if (suffix.isEmpty()) JSONObject.NULL else "**:**:**:**:**:$suffix")
    }
}

internal data class SessionAttachment(
    val kind: String,
    val relativePath: String,
    val label: String,
    val attachedUtcMs: Long,
    val origin: String = ""
)

internal data class TripCoverageResult(
    val json: JSONObject,
    val snapshotSamples: Int,
    val coveredSnapshots: Int,
    val missingSnapshots: Int,
    val missingSegments: Int,
    val recordedDistanceKm: Double,
    val snapshotDistanceKm: Double,
    val generatedTrip: Pair<String, String>?
)

internal data class SessionSummary(
    val id: String,
    val startedUtcMs: Long,
    val eventCount: Long,
    val errorCount: Long,
    val commandCount: Long,
    val bytes: Long,
    val exported: Boolean,
    val truncated: Boolean
)


/** Fallback RAM: usato solo se il log su file non può partire. Non deve mai bloccare l'app. */
internal class MemorySessionLog(
    val startedUtcMs: Long,
    private val startedElapsedMs: Long,
    val startupError: String,
    private val appVersion: String,
    private val appVersionCode: Int,
    private val build: String,
    private val commit: String,
    private val maxEvents: Int = 5_000,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val elapsedClock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val events = ArrayDeque<String>()
    private var sequence = 0L
    private var dropped = 0L
    private var meaningfulCount = 0L
    private var exportedMeaningfulCount = 0L
    private var exported = false
    @Synchronized fun hasNewDataSinceExport(): Boolean =
        !exported || meaningfulCount > exportedMeaningfulCount

    @Synchronized
    fun log(type: String, fields: Map<String, Any?> = emptyMap()): Boolean = runCatching {
        val nowElapsed = elapsedClock()
        val event = JSONObject()
            .put("schema", 1).put("session_id", "memory-fallback").put("type", type)
            .put("sequence", ++sequence).put("utc_ms", wallClock()).put("elapsed_ms", nowElapsed)
            .put("session_elapsed_ms", (nowElapsed - startedElapsedMs).coerceAtLeast(0))
            .put("storage", "memory")
        if (type in setOf("obd_command", "decoded_snapshot", "ecu_row", "ecu_completed",
                "trip_started", "trip_stopped", "trip_segment_started", "baseline_saved",
                "baseline_auto_attached", "dtc_read_completed", "fuel_filter_event",
                "symptom_marker", "live_start", "file_attached", "supported_pids")) meaningfulCount++
        fields.forEach { (key, value) -> event.put(key, LogRedaction.value(key, value)) }
        if (events.size >= maxEvents) { events.removeFirst(); dropped++ }
        events.addLast(event.toString())
        true
    }.getOrDefault(false)

    @Synchronized fun eventCount(): Long = sequence
    @Synchronized fun droppedCount(): Long = dropped
    fun durationMs(): Long = (elapsedClock() - startedElapsedMs).coerceAtLeast(0)

    @Synchronized
    fun exportZip(outputStream: OutputStream, baselineFallback: Pair<String, ByteArray>? = null,
                  baselineOrigin: String = "") {
        log("export_all_requested", mapOf("format" to "zip", "storage" to "memory"))
        val eventBytes = (events.joinToString("\n") + if (events.isEmpty()) "" else "\n")
            .toByteArray(Charsets.UTF_8)
        val generatedTrip = SessionLogger.generatedTrip(eventBytes)
        val coverage = SessionLogger.tripCoverage(eventBytes, emptyList())
        val exportedAt = wallClock()
        val manifest = JSONObject()
            .put("schema", 1).put("format", "sky-d-session-zip")
            .put("session_id", "memory-fallback").put("started_utc_ms", startedUtcMs)
            .put("exported_utc_ms", exportedAt).put("storage", "memory")
            .put("startup_error", LogRedaction.text(startupError))
            .put("app", JSONObject().put("name", "Sky-D Cockpit").put("version", appVersion)
                .put("version_code", appVersionCode).put("build", build).put("commit", commit))
            .put("counts", JSONObject().put("events", sequence).put("dropped", dropped))
            .put("presence", JSONObject().put("raw", false).put("trip", generatedTrip != null).put("ecu", false)
                .put("baseline", baselineFallback != null).put("acceleration", false)
                .put("trip_source", if (generatedTrip != null) "generated_from_session_snapshots" else "absent"))
            .put("trip_coverage", coverage.json)
            .put("baseline_origin", baselineOrigin.ifEmpty { if (baselineFallback != null) "auto_at_export" else "absent" })
            .put("privacy", JSONObject().put("gps_included", false).put("vin_included", false)
                .put("bluetooth_mac_included", false))
            .put("files", JSONArray().also { files ->
                fun listed(path: String, bytes: ByteArray) {
                    files.put(JSONObject().put("path", path).put("bytes", bytes.size)
                        .put("sha256", SessionLogger.sha256(bytes)))
                }
                listed("eventi.jsonl", eventBytes)
                if (generatedTrip != null) {
                    listed("viaggio/viaggio-sessione.csv", generatedTrip.first.toByteArray(Charsets.UTF_8))
                    listed("viaggio/viaggio-sessione.json", generatedTrip.second.toByteArray(Charsets.UTF_8))
                }
                if (baselineFallback != null) listed("baseline/" + baselineFallback.first, baselineFallback.second)
            })
        val summary = "Sky-D Cockpit · log in memoria\n" +
            "Il log su file non è partito: ${LogRedaction.text(startupError)}\n" +
            "Eventi: $sequence; scartati per limite RAM: $dropped\n" +
            "RAW/ECU/accelerazioni-file non sono inclusi in questo fallback; viaggio ${if (generatedTrip != null) "generato dagli snapshot" else "assente"}. Gli eventi accelerazione restano in eventi.jsonl.\n"
        ZipOutputStream(outputStream.buffered()).use { zip ->
            fun add(name: String, bytes: ByteArray) {
                val entry = ZipEntry(name); entry.time = exportedAt
                zip.putNextEntry(entry); zip.write(bytes); zip.closeEntry()
            }
            add("manifest.json", manifest.toString(2).toByteArray(Charsets.UTF_8))
            add("riepilogo.txt", summary.toByteArray(Charsets.UTF_8))
            add("eventi.jsonl", eventBytes)
            if (generatedTrip != null) {
                add("viaggio/viaggio-sessione.csv", generatedTrip.first.toByteArray(Charsets.UTF_8))
                add("viaggio/viaggio-sessione.json", generatedTrip.second.toByteArray(Charsets.UTF_8))
            }
            if (baselineFallback != null) add("baseline/" + baselineFallback.first, baselineFallback.second)
        }
        exported = true
        exportedMeaningfulCount = meaningfulCount
    }
}

/**
 * Log di sessione append-only. Una coda dedicata serializza gli eventi: polling e UI
 * non scrivono mai direttamente su disco. Ogni evento viene flush-ato; export e
 * background chiedono una barriera alla coda e poi leggono uno snapshot coerente.
 */
internal class SessionLogger private constructor(
    private val root: File,
    val directory: File,
    val id: String,
    val startedUtcMs: Long,
    private val startedElapsedMs: Long,
    private val appVersion: String,
    private val appVersionCode: Int,
    private val build: String,
    private val commit: String,
    private val androidInfo: JSONObject,
    private val maxSessionBytes: Long,
    private val wallClock: () -> Long,
    private val elapsedClock: () -> Long
) {
    private val eventsFile = File(directory, "eventi.jsonl")
    private val metaFile = File(directory, "session.json")
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sky-d-session-log").apply { isDaemon = true }
    }
    private val sequence = AtomicLong(0)
    private val eventCount = AtomicLong(0)
    private val errorCount = AtomicLong(0)
    private val commandCount = AtomicLong(0)
    private val droppedCount = AtomicLong(0)
    private val meaningfulCount = AtomicLong(0)
    @Volatile private var truncated = false
    @Volatile private var exported = false
    @Volatile private var exportedEventCount = 0L
    @Volatile private var exportedMeaningfulCount = 0L
    @Volatile private var closed = false
    private val attachments = linkedMapOf<String, SessionAttachment>()
    private var output: java.io.BufferedWriter? = null
    private var stream: java.io.FileOutputStream? = null

    init {
        directory.mkdirs()
        readMeta()
        scanExistingEvents()
        reconcileExportedMeaningful()
        openWriter()
    }

    private fun openWriter() {
        stream = java.io.FileOutputStream(eventsFile, true)
        output = stream!!.bufferedWriter(Charsets.UTF_8)
    }

    private fun readMeta() {
        if (!metaFile.isFile) return
        runCatching {
            val meta = JSONObject(metaFile.readText(Charsets.UTF_8))
            exported = meta.optBoolean("exported", false)
            exportedEventCount = meta.optLong("exported_event_count", 0L)
            exportedMeaningfulCount = meta.optLong("exported_meaningful_count", 0L)
            truncated = meta.optBoolean("truncated", false)
            val items = meta.optJSONArray("attachments") ?: JSONArray()
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val attachment = SessionAttachment(
                    item.getString("kind"), item.getString("relative_path"),
                    item.optString("label"), item.optLong("attached_utc_ms"),
                    item.optString("origin")
                )
                attachments[attachment.kind + "|" + attachment.relativePath] = attachment
            }
        }
    }

    private fun scanExistingEvents() {
        if (!eventsFile.isFile) return
        eventsFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                if (line.isBlank()) return@forEach
                runCatching {
                    val event = JSONObject(line)
                    sequence.set(maxOf(sequence.get(), event.optLong("sequence", 0)))
                    eventCount.incrementAndGet()
                    if (event.optString("type").contains("error") || !event.isNull("error")) errorCount.incrementAndGet()
                    if (event.optString("type") == "obd_command") commandCount.incrementAndGet()
                    if (event.optString("type") in MEANINGFUL_TYPES) meaningfulCount.incrementAndGet()
                    if (event.optString("type") == "log_truncated") truncated = true
                }
            }
        }
    }

    private fun reconcileExportedMeaningful() {
        if (exported && exportedMeaningfulCount == 0L) exportedMeaningfulCount = meaningfulCount.get()
    }

    @Synchronized
    private fun writeMeta() {
        directory.mkdirs()
        val meta = JSONObject()
            .put("schema", 1).put("session_id", id).put("started_utc_ms", startedUtcMs)
            .put("app_version", appVersion).put("app_version_code", appVersionCode)
            .put("build", build).put("commit", commit).put("exported", exported)
            .put("exported_event_count", exportedEventCount)
            .put("exported_meaningful_count", exportedMeaningfulCount)
            .put("truncated", truncated)
            .put("attachments", JSONArray().also { array ->
                attachments.values.forEach { item ->
                    array.put(JSONObject().put("kind", item.kind)
                        .put("relative_path", item.relativePath).put("label", item.label)
                        .put("attached_utc_ms", item.attachedUtcMs).put("origin", item.origin))
                }
            })
        val part = File(directory, "session.json.part")
        part.writeText(meta.toString(2), Charsets.UTF_8)
        if (!part.renameTo(metaFile)) {
            metaFile.writeText(meta.toString(2), Charsets.UTF_8)
            part.delete()
        }
    }

    fun log(type: String, fields: Map<String, Any?> = emptyMap()): Boolean {
        if (closed) return false
        if (truncated && type != "log_truncated") {
            droppedCount.incrementAndGet()
            return false
        }
        val nowWall = wallClock()
        val nowElapsed = elapsedClock()
        val event = JSONObject()
            .put("schema", 1).put("session_id", id).put("type", type)
            .put("utc_ms", nowWall).put("elapsed_ms", nowElapsed)
            .put("session_elapsed_ms", (nowElapsed - startedElapsedMs).coerceAtLeast(0))
        fields.forEach { (key, value) -> event.put(key, LogRedaction.value(key, value)) }
        if (type in MEANINGFUL_TYPES) meaningfulCount.incrementAndGet()
        runCatching { writer.execute {
            val line = event.put("sequence", sequence.incrementAndGet()).toString() + "\n"
            val bytes = line.toByteArray(Charsets.UTF_8).size.toLong()
            if (!truncated && eventsFile.length() + bytes > maxSessionBytes && type != "log_truncated") {
                truncated = true
                droppedCount.incrementAndGet()
                val marker = JSONObject()
                    .put("schema", 1).put("session_id", id).put("type", "log_truncated")
                    .put("sequence", sequence.incrementAndGet()).put("utc_ms", wallClock())
                    .put("elapsed_ms", elapsedClock())
                    .put("session_elapsed_ms", (elapsedClock() - startedElapsedMs).coerceAtLeast(0))
                    .put("limit_bytes", maxSessionBytes)
                    .put("message", "Limite sessione raggiunto: eventi successivi non registrati")
                writeLine(marker.toString() + "\n", "log_truncated", false)
                writeMeta()
                return@execute
            }
            writeLine(line, type, fields["error"] != null)
        } }.getOrElse { return false }
        return true
    }

    private fun writeLine(line: String, type: String, hasError: Boolean) {
        runCatching {
            output?.write(line)
            output?.flush()
            eventCount.incrementAndGet()
            if (type.contains("error") || hasError) errorCount.incrementAndGet()
            if (type == "obd_command") commandCount.incrementAndGet()
        }
    }

    fun flush(sync: Boolean = false) {
        if (closed) return
        val latch = CountDownLatch(1)
        runCatching {
            writer.execute {
                runCatching {
                    output?.flush()
                    if (sync) stream?.fd?.sync()
                }
                latch.countDown()
            }
            latch.await(10, TimeUnit.SECONDS)
        }
    }

    @Synchronized
    fun attach(kind: String, file: File, label: String = file.name, origin: String = ""): SessionAttachment? {
        val base = root.parentFile ?: root
        val canonicalBase = base.canonicalFile
        val canonicalFile = file.canonicalFile
        val stored = if (canonicalFile.path.startsWith(canonicalBase.path + File.separator)) canonicalFile else {
            val copyDir = File(directory, "attachments").apply { mkdirs() }
            val copy = File(copyDir, kind + "-" + file.name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            if (file.isFile) file.inputStream().use { input -> copy.outputStream().use { input.copyTo(it) } }
            copy
        }
        val relative = stored.canonicalFile.relativeTo(canonicalBase).path
        val attachment = SessionAttachment(kind, relative, LogRedaction.text(label), wallClock(), origin)
        attachments[kind + "|" + relative] = attachment
        writeMeta()
        log("file_attached", mapOf("kind" to kind, "file_name" to stored.name, "label" to label, "origin" to origin))
        return attachment
    }

    fun attachments(): List<SessionAttachment> = synchronized(this) { attachments.values.toList() }

    fun hasNewDataSinceExport(): Boolean =
        !exported || meaningfulCount.get() > exportedMeaningfulCount

    fun summary(): SessionSummary {
        val bytes = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() } +
            attachments().sumOf { attachmentFile(it)?.length() ?: 0L }
        return SessionSummary(id, startedUtcMs, eventCount.get(), errorCount.get(), commandCount.get(),
            bytes, exported, truncated)
    }

    fun durationMs(): Long = (elapsedClock() - startedElapsedMs).coerceAtLeast(0)

    private fun attachmentFile(attachment: SessionAttachment): File? {
        val base = (root.parentFile ?: root).canonicalFile
        val file = File(base, attachment.relativePath).canonicalFile
        return file.takeIf { it.path.startsWith(base.path + File.separator) && it.isFile }
    }

    fun exportZip(outputStream: OutputStream, baselineFallback: Pair<String, ByteArray>? = null,
                  baselineOrigin: String = "") {
        log("export_all_requested", mapOf("format" to "zip"))
        flush(sync = true)
        val eventBytes = if (eventsFile.isFile) eventsFile.readBytes() else ByteArray(0)
        val entries = linkedMapOf<String, ByteArray>()
        entries["eventi.jsonl"] = eventBytes
        val included = mutableListOf<JSONObject>()
        var hasRaw = false
        var hasTrip = false
        var hasEcu = false
        var hasBaseline = false
        var accelerationFiles = 0
        var accelerationReports = 0
        var attachedBaselineOrigin = ""
        var attachedBaselineLabel = ""
        var attachedBaselineJson: JSONObject? = null
        val recordedTripCsvs = mutableListOf<Pair<String, String>>()
        attachments().forEach { attachment ->
            val file = attachmentFile(attachment) ?: return@forEach
            when (attachment.kind) {
                "raw" -> {
                    hasRaw = true
                    entries["raw/" + safeName(file.name)] = sanitizeText(file.readBytes())
                }
                "trip" -> {
                    hasTrip = true
                    val csv = sanitizeTripCsv(file.readText(Charsets.UTF_8))
                    val baseName = safeName(file.nameWithoutExtension)
                    entries["viaggio/$baseName.csv"] = csv.toByteArray(Charsets.UTF_8)
                    entries["viaggio/$baseName.json"] = tripJsonFromCsv(csv).toByteArray(Charsets.UTF_8)
                    recordedTripCsvs += file.name to csv
                }
                "ecu" -> {
                    hasEcu = true
                    entries["ecu/" + safeName(file.name)] = sanitizeJson(file.readBytes())
                }
                "acceleration" -> {
                    accelerationFiles++
                    if (file.extension.equals("json", ignoreCase = true)) accelerationReports++
                    val clean = if (file.extension.equals("json", ignoreCase = true))
                        sanitizeJson(file.readBytes()) else sanitizeText(file.readBytes())
                    entries["accelerazioni/" + safeName(file.name)] = clean
                }
                "baseline" -> {
                    hasBaseline = true
                    attachedBaselineOrigin = attachment.origin.ifEmpty { "attached_in_session" }
                    attachedBaselineLabel = attachment.label
                    val clean = sanitizeJson(file.readBytes())
                    attachedBaselineJson = runCatching { JSONObject(clean.toString(Charsets.UTF_8)) }.getOrNull()
                    entries["baseline/" + safeName(file.name)] = clean
                }
                else -> entries["altri/" + safeName(file.name)] = sanitizeText(file.readBytes())
            }
            included += JSONObject().put("kind", attachment.kind).put("file_name", file.name)
                .put("label", attachment.label).put("origin", attachment.origin)
        }
        if (!hasBaseline && baselineFallback != null) {
            hasBaseline = true
            attachedBaselineOrigin = baselineOrigin.ifEmpty { "auto_at_export" }
            attachedBaselineLabel = baselineFallback.first
            val clean = sanitizeJson(baselineFallback.second)
            attachedBaselineJson = runCatching { JSONObject(clean.toString(Charsets.UTF_8)) }.getOrNull()
            entries["baseline/" + safeName(baselineFallback.first)] = clean
            included += JSONObject().put("kind", "baseline").put("file_name", baselineFallback.first)
                .put("label", attachedBaselineLabel).put("origin", attachedBaselineOrigin)
        }
        val coverage = tripCoverage(eventBytes, recordedTripCsvs)
        var tripSource = when {
            hasTrip && coverage.missingSnapshots > 0 -> "recorded+generated_missing_segments"
            hasTrip -> "recorded"
            coverage.snapshotSamples > 0 -> "generated_from_session_snapshots"
            else -> "absent"
        }
        if (coverage.generatedTrip != null) {
            hasTrip = true
            val generatedName = if (recordedTripCsvs.isEmpty()) "viaggio-sessione" else "tratti-snapshot-mancanti"
            entries["viaggio/$generatedName.csv"] = coverage.generatedTrip.first.toByteArray(Charsets.UTF_8)
            entries["viaggio/$generatedName.json"] = coverage.generatedTrip.second.toByteArray(Charsets.UTF_8)
            included += JSONObject().put("kind", "trip_generated").put("file_name", "$generatedName.csv")
                .put("label", if (recordedTripCsvs.isEmpty()) "Viaggio generato dagli snapshot di sessione"
                    else "Tratti snapshot non coperti dal viaggio registrato")
                .put("origin", "generated_without_duplicates")
        }
        val exportedAt = wallClock()
        val summary = summary()
        val manifestFiles = JSONArray()
        entries.forEach { (name, bytes) ->
            manifestFiles.put(JSONObject().put("path", name).put("bytes", bytes.size)
                .put("sha256", sha256(bytes)))
        }
        val manifest = JSONObject()
            .put("schema", 1).put("format", "sky-d-session-zip")
            .put("session_id", id).put("started_utc_ms", startedUtcMs)
            .put("exported_utc_ms", exportedAt)
            .put("app", JSONObject().put("name", "Sky-D Cockpit").put("version", appVersion)
                .put("version_code", appVersionCode).put("build", build).put("commit", commit))
            .put("android", LogRedaction.json(androidInfo))
            .put("counts", JSONObject().put("events", summary.eventCount)
                .put("errors", summary.errorCount).put("obd_commands", summary.commandCount)
                .put("dropped_after_truncation", droppedCount.get()))
            .put("truncated", truncated).put("session_limit_bytes", maxSessionBytes)
            .put("attachments", JSONArray(included))
            .put("presence", JSONObject().put("raw", hasRaw).put("trip", hasTrip).put("ecu", hasEcu)
                .put("baseline", hasBaseline).put("acceleration", accelerationFiles > 0)
                .put("acceleration_files", accelerationFiles)
                .put("acceleration_reports", accelerationReports).put("trip_source", tripSource)
                .put("generated_missing_trip", recordedTripCsvs.isNotEmpty() && coverage.missingSnapshots > 0))
            .put("trip_coverage", coverage.json)
            .put("baseline_origin", if (hasBaseline) attachedBaselineOrigin.ifEmpty { "attached_in_session" } else "absent")
            .put("baseline", JSONObject()
                .put("origin", if (hasBaseline) attachedBaselineOrigin.ifEmpty { "attached_in_session" } else "absent")
                .put("label", attachedBaselineJson?.optString("label") ?: attachedBaselineLabel)
                .put("id", attachedBaselineJson?.optString("id") ?: JSONObject.NULL)
                .put("created_utc_ms", attachedBaselineJson?.optLong("created_utc_ms") ?: JSONObject.NULL)
                .put("odometer_km", attachedBaselineJson?.opt("odometer_km") ?: JSONObject.NULL))
            .put("privacy", JSONObject().put("gps_included", false).put("vin_included", false)
                .put("bluetooth_mac_included", false)
                .put("warning", "Il RAW contiene dati diagnostici del veicolo: condividere solo con chi deve analizzarli"))
            .put("files", manifestFiles)
            .put("manifest_checksum_note", "SHA-256 calcolati per tutti i file elencati; manifest.json non include il proprio checksum")
        val summaryText = buildString {
            appendLine("Sky-D Cockpit · sessione $id")
            appendLine("Inizio: ${iso(startedUtcMs)}")
            appendLine("Export: ${iso(exportedAt)}")
            appendLine("App: $appVersion (codice $appVersionCode), build $build, commit $commit")
            appendLine("Eventi: ${summary.eventCount}; comandi OBD: ${summary.commandCount}; errori: ${summary.errorCount}")
            appendLine("RAW: ${if (hasRaw) "presente" else "non presente"}")
            appendLine("Viaggio JSON/CSV: ${when (tripSource) { "recorded" -> "registrato, senza coordinate GPS"; "recorded+generated_missing_segments" -> "registrato + tratti snapshot mancanti generati senza duplicati, senza GPS"; "generated_from_session_snapshots" -> "generato dagli snapshot di sessione, senza coordinate GPS"; else -> "non presente: nessuno snapshot Live" }}")
            appendLine("Copertura viaggio: snapshot ${coverage.snapshotSamples}, coperti da registrato ${coverage.coveredSnapshots}, tratti mancanti generati ${coverage.missingSnapshots} (${coverage.missingSegments} segmenti); distanza registrata ${"%.2f".format(Locale.ROOT, coverage.recordedDistanceKm)} km, distanza snapshot totale ${"%.2f".format(Locale.ROOT, coverage.snapshotDistanceKm)} km")
            appendLine("ECU HS/MS/Mazda: ${if (hasEcu) "presente" else "non registrata in questa sessione"}")
            appendLine("Baseline: ${if (hasBaseline) "presente · origine ${attachedBaselineOrigin.ifEmpty { "attached_in_session" }} · ${attachedBaselineJson?.optString("label") ?: attachedBaselineLabel}" else "assente"}")
            appendLine("Accelerazioni: ${if (accelerationFiles > 0) "$accelerationReports report JSON/CSV in accelerazioni/ (tempi OBD interpolati, potenza stimata, niente GPS/VIN)" else "nessun test completato in questa sessione"}")
            if (truncated) appendLine("ATTENZIONE: log troncato al limite di ${maxSessionBytes} byte")
            appendLine("Privacy: niente GPS, VIN o MAC Bluetooth completo. Il RAW contiene dati del veicolo.")
            appendLine("Per Antonio: invia questo ZIP a Giacomina; non servono altri export separati.")
        }
        ZipOutputStream(outputStream.buffered()).use { zip ->
            fun add(name: String, bytes: ByteArray) {
                val entry = ZipEntry(name)
                entry.time = exportedAt
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
            add("manifest.json", manifest.toString(2).toByteArray(Charsets.UTF_8))
            add("riepilogo.txt", summaryText.toByteArray(Charsets.UTF_8))
            entries.forEach { (name, bytes) -> add(name, bytes) }
        }
        synchronized(this) {
            exported = true
            exportedEventCount = eventCount.get()
            exportedMeaningfulCount = meaningfulCount.get()
            writeMeta()
        }
        log("export_all_completed", mapOf("bytes" to summary.bytes, "has_raw" to hasRaw,
            "has_trip" to hasTrip, "trip_source" to tripSource, "has_ecu" to hasEcu,
            "has_baseline" to hasBaseline, "baseline_origin" to attachedBaselineOrigin,
            "acceleration_files" to accelerationFiles, "acceleration_reports" to accelerationReports,
            "trip_missing_snapshots" to coverage.missingSnapshots))
        flush()
    }

    fun close() {
        if (closed) return
        runCatching { flush(sync = true) }
        closed = true
        runCatching { writer.shutdown() }
        runCatching { writer.awaitTermination(5, TimeUnit.SECONDS) }
        runCatching { output?.close() }
        runCatching { stream?.close() }
    }

    companion object {
        private val MEANINGFUL_TYPES = setOf(
            "obd_command", "decoded_snapshot", "ecu_row", "ecu_completed", "trip_started",
            "trip_stopped", "trip_segment_started", "baseline_saved", "baseline_auto_attached",
            "dtc_read_completed", "fuel_filter_event", "symptom_marker", "symptom_marker_note",
            "live_start", "file_attached", "supported_pids",
            "acceleration_armed", "acceleration_started", "acceleration_completed",
            "acceleration_cancelled", "acceleration_incomplete", "acceleration_report_saved"
        )
        private val processCounter = AtomicLong(0)
        const val DEFAULT_MAX_SESSION_BYTES = 25L * 1024 * 1024
        const val DEFAULT_MAX_TOTAL_BYTES = 100L * 1024 * 1024
        const val DEFAULT_MAX_SESSIONS = 10

        fun create(
            root: File, appVersion: String, appVersionCode: Int, build: String, commit: String,
            androidInfo: JSONObject = JSONObject(),
            maxSessionBytes: Long = DEFAULT_MAX_SESSION_BYTES,
            wallClock: () -> Long = System::currentTimeMillis,
            elapsedClock: () -> Long = { System.nanoTime() / 1_000_000 }
        ): SessionLogger {
            root.mkdirs()
            val started = wallClock()
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).apply {
                timeZone = TimeZone.getDefault()
            }.format(Date(started))
            val id = stamp + "-%06d-".format(Locale.ROOT, processCounter.incrementAndGet()) +
                UUID.randomUUID().toString().take(8)
            val logger = SessionLogger(root, File(root, id), id, started, elapsedClock(), appVersion,
                appVersionCode, build, commit, androidInfo, maxSessionBytes, wallClock, elapsedClock)
            logger.writeMeta()
            logger.log("app_open", mapOf(
                "app_version" to appVersion, "app_version_code" to appVersionCode,
                "build" to build, "commit" to commit, "android" to androidInfo,
                "automatic_vehicle_connection" to false
            ))
            logger.flush()
            return logger
        }

        fun openExisting(
            root: File, directory: File, appVersion: String, appVersionCode: Int,
            build: String, commit: String, androidInfo: JSONObject = JSONObject(),
            maxSessionBytes: Long = DEFAULT_MAX_SESSION_BYTES,
            wallClock: () -> Long = System::currentTimeMillis,
            elapsedClock: () -> Long = { System.nanoTime() / 1_000_000 }
        ): SessionLogger? {
            val metaFile = File(directory, "session.json")
            if (!metaFile.isFile) return null
            val meta = runCatching { JSONObject(metaFile.readText(Charsets.UTF_8)) }.getOrNull() ?: return null
            return SessionLogger(root, directory, meta.optString("session_id", directory.name),
                meta.optLong("started_utc_ms", directory.lastModified()), elapsedClock(),
                meta.optString("app_version", appVersion), meta.optInt("app_version_code", appVersionCode),
                meta.optString("build", build), meta.optString("commit", commit), androidInfo,
                maxSessionBytes, wallClock, elapsedClock)
        }

        fun sessionDirectories(root: File): List<File> = root.listFiles().orEmpty()
            .filter { it.isDirectory && File(it, "session.json").isFile }
            .sortedByDescending { it.name }

        fun retention(
            root: File, activeId: String?, maxSessions: Int = DEFAULT_MAX_SESSIONS,
            maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES
        ): List<String> {
            val dirs = sessionDirectories(root).toMutableList()
            val deleted = mutableListOf<String>()
            fun total() = dirs.sumOf { dir -> dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
            fun exported(dir: File) = runCatching {
                JSONObject(File(dir, "session.json").readText()).optBoolean("exported", false)
            }.getOrDefault(false)
            while (dirs.size > maxSessions || total() > maxTotalBytes) {
                val protectedIds = setOfNotNull(activeId, dirs.firstOrNull { it.name != activeId }?.name)
                val candidate = dirs.asReversed().firstOrNull { it.name !in protectedIds && exported(it) }
                    ?: dirs.asReversed().firstOrNull { it.name !in protectedIds }
                    ?: break
                if (candidate.deleteRecursively()) {
                    deleted += candidate.name
                    dirs.remove(candidate)
                } else break
            }
            return deleted
        }

        fun deleteOld(root: File, activeId: String?): Int {
            val dirs = sessionDirectories(root)
            val keep = setOfNotNull(activeId, dirs.firstOrNull { it.name != activeId }?.name)
            return dirs.count { it.name !in keep && it.deleteRecursively() }
        }

        fun exportFileName(startedUtcMs: Long): String {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date(startedUtcMs))
            return "SkyD-Sessione-$stamp.zip"
        }

        internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }

        private fun iso(ms: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.ROOT)
            .format(Date(ms))

        private fun safeName(name: String): String = name.replace(Regex("[^A-Za-z0-9._-]"), "_")

        private fun sanitizeText(bytes: ByteArray): ByteArray =
            LogRedaction.text(bytes.toString(Charsets.UTF_8)).toByteArray(Charsets.UTF_8)

        private fun sanitizeJson(bytes: ByteArray): ByteArray = runCatching {
            LogRedaction.json(JSONObject(bytes.toString(Charsets.UTF_8))).toString(2)
        }.getOrElse { LogRedaction.text(bytes.toString(Charsets.UTF_8)) }.toByteArray(Charsets.UTF_8)

        /** Builds a GPS-free trip table from decoded_snapshot events when explicit trip recording was not started. */
        internal fun snapshotsFromEvents(eventBytes: ByteArray): List<JSONObject> {
            val snapshots = mutableListOf<JSONObject>()
            eventBytes.toString(Charsets.UTF_8).lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                val event = runCatching { JSONObject(line) }.getOrNull() ?: return@forEach
                if (event.optString("type") == "decoded_snapshot") snapshots += event
            }
            return snapshots.sortedBy { it.optLong("utc_ms") }
        }

        private fun segmentIndices(snapshots: List<JSONObject>): List<Int> {
            var segment = 0
            var previousUtc: Long? = null
            var previousSource: String? = null
            return snapshots.map { event ->
                val utc = event.optLong("utc_ms")
                val source = event.optString("source")
                if (previousUtc != null && (utc - previousUtc!! > 15_000 || source != previousSource)) segment++
                previousUtc = utc; previousSource = source
                segment
            }
        }

        internal fun generatedTrip(eventBytes: ByteArray): Pair<String, String>? =
            generatedTripFromSnapshots(snapshotsFromEvents(eventBytes), "generated_from_session_snapshots")

        internal fun generatedTripFromSnapshots(
            snapshots: List<JSONObject>, tripSourceValue: String
        ): Pair<String, String>? {
            if (snapshots.isEmpty()) return null
            val segments = segmentIndices(snapshots)
            val valueKeys = linkedSetOf<String>()
            val signalKeys = linkedSetOf<String>()
            val dieselKeys = linkedSetOf<String>()
            snapshots.forEach { event ->
                event.optJSONObject("values")?.keys()?.forEach { valueKeys += it }
                event.optJSONObject("signals")?.keys()?.forEach { signalKeys += it }
                event.optJSONObject("diesel_fresh")?.keys()?.forEach { dieselKeys += it }
            }
            val columns = listOf("utc_ms", "session_elapsed_ms", "source", "segment_index", "schema_version", "trip_source", "cycle", "period_ms", "adapter_voltage", "diesel_poll_ok") +
                valueKeys.sorted() + signalKeys.sorted() + dieselKeys.sorted().map { "diesel_$it" }
            fun cell(index: Int, event: JSONObject, column: String): String = when {
                column == "segment_index" -> segments[index].toString()
                column == "schema_version" -> "6"
                column == "trip_source" -> tripSourceValue
                column.startsWith("diesel_") && column != "diesel_poll_ok" ->
                    event.optJSONObject("diesel_fresh")?.opt(column.removePrefix("diesel_"))?.takeIf { it != JSONObject.NULL }?.toString().orEmpty()
                column in valueKeys -> event.optJSONObject("values")?.opt(column)?.takeIf { it != JSONObject.NULL }?.toString().orEmpty()
                column in signalKeys -> event.optJSONObject("signals")?.opt(column)?.takeIf { it != JSONObject.NULL }?.toString().orEmpty()
                event.has(column) && !event.isNull(column) -> event.opt(column).toString()
                else -> ""
            }
            val csv = buildString {
                appendLine(columns.joinToString(","))
                snapshots.forEachIndexed { index, event ->
                    appendLine(columns.joinToString(",") { cell(index, event, it) })
                }
            }
            val json = JSONArray().also { array ->
                snapshots.forEachIndexed { index, event ->
                    val row = JSONObject()
                    columns.forEach { column ->
                        val raw = cell(index, event, column)
                        row.put(column, when {
                            raw.isEmpty() -> JSONObject.NULL
                            column == "source" || column == "trip_source" -> raw
                            column.endsWith("_ms") || column == "cycle" || column == "schema_version" ||
                                column == "segment_index" -> raw.toLongOrNull() ?: raw
                            column == "diesel_poll_ok" -> raw.toBooleanStrictOrNull() ?: raw
                            else -> raw.toDoubleOrNull() ?: raw
                        })
                    }
                    array.put(row)
                }
            }.toString(2)
            return csv to json
        }

        private fun distanceKm(points: List<Pair<Long, Double?>>): Double {
            var km = 0.0
            for (i in 1 until points.size) {
                val dtMs = points[i].first - points[i - 1].first
                val a = points[i - 1].second; val b = points[i].second
                if (dtMs in 1..15_000 && a != null && b != null && a.isFinite() && b.isFinite()) {
                    km += (a + b) / 2.0 * (dtMs / 3_600_000.0)
                }
            }
            return km
        }

        internal fun tripCoverage(
            eventBytes: ByteArray, recordedCsvs: List<Pair<String, String>>
        ): TripCoverageResult {
            data class Range(val file: String, val start: Long, val end: Long,
                             val samples: Int, val distanceKm: Double)
            val recordedRanges = recordedCsvs.mapNotNull { (name, csv) ->
                val lines = csv.lineSequence().filter { it.isNotEmpty() }.toList()
                if (lines.size < 2) return@mapNotNull null
                val header = lines.first().split(',')
                val utcIndex = header.indexOf("utc_ms")
                if (utcIndex < 0) return@mapNotNull null
                val speedIndex = header.indexOf("010D")
                val points = lines.drop(1).mapNotNull { line ->
                    val cells = line.split(',')
                    val utc = cells.getOrNull(utcIndex)?.toLongOrNull() ?: return@mapNotNull null
                    utc to cells.getOrNull(speedIndex)?.toDoubleOrNull()
                }.sortedBy { it.first }
                if (points.isEmpty()) null else Range(name, points.first().first, points.last().first,
                    points.size, distanceKm(points))
            }
            val snapshots = snapshotsFromEvents(eventBytes)
            fun covered(event: JSONObject): Boolean {
                val utc = event.optLong("utc_ms")
                return recordedRanges.any { utc in (it.start - 2_000)..(it.end + 2_000) }
            }
            val missing = snapshots.filterNot { covered(it) }
            val missingSegments = if (missing.isEmpty()) 0 else segmentIndices(missing).max() + 1
            val snapshotPoints = snapshots.map { event ->
                event.optLong("utc_ms") to event.optJSONObject("values")
                    ?.opt("010D")?.takeIf { it != JSONObject.NULL }?.toString()?.toDoubleOrNull()
            }
            val recordedDistance = recordedRanges.sumOf { it.distanceKm }
            val snapshotDistance = distanceKm(snapshotPoints)
            val generated = when {
                missing.isEmpty() -> null
                recordedRanges.isEmpty() -> generatedTripFromSnapshots(missing, "generated_from_session_snapshots")
                else -> generatedTripFromSnapshots(missing, "generated_missing_snapshot_segments")
            }
            val json = JSONObject()
                .put("recorded_files", JSONArray().also { array -> recordedRanges.forEach { range ->
                    array.put(JSONObject().put("file", range.file).put("start_utc_ms", range.start)
                        .put("end_utc_ms", range.end).put("samples", range.samples)
                        .put("distance_km", range.distanceKm))
                } })
                .put("recorded_samples", recordedRanges.sumOf { it.samples })
                .put("recorded_distance_km", recordedDistance)
                .put("snapshot_samples", snapshots.size)
                .put("snapshot_start_utc_ms", snapshots.firstOrNull()?.optLong("utc_ms") ?: JSONObject.NULL)
                .put("snapshot_end_utc_ms", snapshots.lastOrNull()?.optLong("utc_ms") ?: JSONObject.NULL)
                .put("snapshot_distance_km", snapshotDistance)
                .put("covered_snapshot_samples", snapshots.size - missing.size)
                .put("missing_snapshot_samples", missing.size)
                .put("missing_segments", missingSegments)
                .put("coverage_percent", if (snapshots.isEmpty()) JSONObject.NULL
                    else (snapshots.size - missing.size) * 100.0 / snapshots.size)
                .put("generated_missing_without_duplicates", missing.isNotEmpty() && recordedRanges.isNotEmpty())
            return TripCoverageResult(json, snapshots.size, snapshots.size - missing.size,
                missing.size, missingSegments, recordedDistance, snapshotDistance, generated)
        }

        internal fun sanitizeTripCsv(csv: String): String {
            val lines = csv.lineSequence().filter { it.isNotEmpty() }.toList()
            if (lines.isEmpty()) return ""
            val header = lines.first().split(',')
            val keep = header.indices.filter { header[it] !in setOf("latitude", "longitude", "accuracy_m") }
            return lines.joinToString("\n") { line ->
                val cells = line.split(',')
                keep.joinToString(",") { index -> cells.getOrElse(index) { "" } }
            } + "\n"
        }

        internal fun tripJsonFromCsv(csv: String): String {
            val out = ByteArrayOutputStream()
            val temp = File.createTempFile("sky-d-trip", ".csv")
            try {
                temp.writeText(csv, Charsets.UTF_8)
                exportTrip(temp, out, true)
                return out.toString("UTF-8")
            } finally {
                temp.delete()
            }
        }
    }
}
