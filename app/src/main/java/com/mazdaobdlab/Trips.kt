package com.mazdaobdlab

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.*
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal val columns = listOf("utc_ms", "elapsed_ms", "source", "segment_index", "latitude", "longitude", "accuracy_m") +
    Obd.metrics.keys.sorted().map { Obd.command(it) } +
    listOf("schema_version", "session_utc_ms", "focus", "event_ms") + Powertrain.signals.map { it.key } + LiveDiesel.columns

// Only numeric values and fixed source tokens are written. No free text in CSV.
internal fun exportTrip(file: File, output: OutputStream, json: Boolean) {
    if (!json) {
        file.inputStream().use { it.copyTo(output) }
        return
    }
    val writer = output.bufferedWriter()
    file.bufferedReader().use { reader ->
        val keys = requireNotNull(reader.readLine()).split(',')
        writer.write("[")
        var first = true
        reader.forEachLine { row ->
            val cells = row.split(',')
            require(cells.size == keys.size)
            val record = JSONObject()
            keys.forEachIndexed { index, key ->
                val cell = cells[index]
                record.put(key, when {
                    cell.isEmpty() -> JSONObject.NULL
                    key == "source" || key == "trip_source" -> cell
                    key.endsWith("_ms") -> cell.toLong()
                    else -> cell.toDouble()
                })
            }
            if (!first) writer.write(",\n")
            first = false
            writer.write(record.toString())
        }
        writer.write("]")
        writer.flush()
    }
}

@SuppressLint("MissingPermission")
@Composable
internal fun Trips(values: Map<Int, Double>, extra: Map<String, Double>, source: String, tick: Long,
          sessionStamp: Long, focus: Boolean, visible: Boolean,
          dieselFresh: Map<Diesel, Double> = emptyMap(), dieselFreshTick: Long = 0L,
          dieselPollOk: Boolean = false, compactControl: Boolean = false,
          onTripState: (Boolean, Boolean) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val folder = remember { File(context.noBackupFilesDir, "trips") }
    val lock = remember { Mutex() }
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf<File?>(null) }
    var selected by rememberSaveable { mutableStateOf("") }
    var history by remember { mutableStateOf(emptyList<File>()) }
    var message by remember { mutableStateOf("") }
    var gps by remember { mutableStateOf(false) }
    var fix by remember { mutableStateOf<Location?>(null) }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf("") }
    var marker by remember(active) { mutableStateOf<Long?>(null) }
    var markers by remember(active) { mutableIntStateOf(0) }
    val stats = remember(active) { TripStats() }
    var summary by remember { mutableStateOf("") }
    var markerNote by rememberSaveable { mutableStateOf("") }
    var markerNoteSaved by remember { mutableStateOf(false) }
    var start by remember { mutableLongStateOf(0L) }
    val prefs = remember { context.getSharedPreferences("sky-d-trip", android.content.Context.MODE_PRIVATE) }
    var armed by remember { mutableStateOf(prefs.getBoolean("trip_armed", false)) }
    var activeSegment by remember { mutableIntStateOf(-1) }
    var activeSamples by remember { mutableIntStateOf(0) }
    fun setArmed(value: Boolean) {
        armed = value
        prefs.edit().putBoolean("trip_armed", value).apply()
    }
    fun closeSegment(reason: String, disarm: Boolean) {
        val file = active ?: run {
            if (disarm) setArmed(false)
            return
        }
        AppSessionLog.log("trip_stopped", mapOf(
            "file_name" to file.name, "summary" to summary, "markers" to markers,
            "segment_index" to activeSegment, "samples" to activeSamples,
            "reason" to reason, "armed_for_resume" to (armed && !disarm)))
        AppSessionLog.attach("trip", file, "Viaggio segmento ${activeSegment + 1} · ${file.name}", "recorded_segment")
        active = null
        activeSegment = -1
        activeSamples = 0
        if (disarm) setArmed(false)
        onTripState(false, true)
    }
    fun startSegment(resumed: Boolean) {
        if (active != null || source.isEmpty()) return
        val segment = prefs.getInt("trip_segment_index", 0)
        prefs.edit().putInt("trip_segment_index", segment + 1).apply()
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))
        selected = "$stamp-$source.csv"
        start = SystemClock.elapsedRealtime()
        activeSegment = segment
        activeSamples = 0
        active = File(folder, selected)
        AppSessionLog.attach("trip", active!!, "Viaggio segmento ${segment + 1} · $selected", "recorded_segment")
        AppSessionLog.log(if (resumed) "trip_segment_started" else "trip_started", mapOf(
            "source" to source, "file_name" to selected, "gps_enabled" to gps,
            "segment_index" to segment, "resumed_automatically" to resumed, "schema_version" to 6))
        message = if (resumed) "Registrazione ripresa automaticamente · segmento ${segment + 1}" else ""
        summary = ""
        onTripState(true, false)
    }

    fun refresh() {
        scope.launch {
            history = withContext(Dispatchers.IO) {
                lock.withLock {
                    folder.listFiles().orEmpty().filter { it.extension == "csv" }
                        .sortedByDescending { it.name }
                }
            }
            if (history.none { it.name == selected }) selected = history.firstOrNull()?.name.orEmpty()
        }
    }
    LaunchedEffect(active) { if (active == null) refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { closeSegment("app_background", disarm = false) }
    val permission = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        gps = it[ACCESS_FINE_LOCATION] == true
        AppSessionLog.log("gps_permission_result", mapOf("granted" to gps))
        if (!gps) message = "Posizione precisa non concessa. GPS disattivato."
    }
    DisposableEffect(active, gps, source) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) { fix = location }
            override fun onProviderDisabled(provider: String) { fix = null }
            override fun onProviderEnabled(provider: String) {}
            @Deprecated("Legacy Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (active != null && gps && source == "OBD") {
            runCatching {
                require(context.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                require(manager != null && manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
            }.onFailure { gps = false; message = "GPS non disponibile"; AppSessionLog.log("ui_error", mapOf("action" to "gps", "error" to "unavailable")) }
        }
        onDispose {
            runCatching { manager?.removeUpdates(listener) }
            fix = null
        }
    }

    LaunchedEffect(source, tick, active) {
        if (active == null && armed && source.isNotEmpty() && tick != 0L) {
            startSegment(resumed = true)
            return@LaunchedEffect
        }
        val file = active ?: return@LaunchedEffect
        if (source.isEmpty() || !file.name.endsWith("-$source.csv")) {
            closeSegment(if (source.isEmpty()) "source_disconnected" else "source_changed", disarm = false)
            return@LaunchedEffect
        }
        if (tick < start) return@LaunchedEffect
        val point = fix?.takeIf {
            gps && source == "OBD" && (tick - it.elapsedRealtimeNanos / 1000000) in 0L..5000L
        }
        val at = marker?.takeIf { it <= tick - start }
        val dieselNow = dieselFreshTick == tick && tick != 0L
        val fields = listOf(System.currentTimeMillis(), tick - start, source, activeSegment, point?.latitude,
            point?.longitude, point?.accuracy) + Obd.metrics.keys.sorted().map { values[it] } +
            listOf(6, sessionStamp, if (focus) 1 else 0, at) + Powertrain.signals.map { extra[it.key] } +
            LiveDiesel.channels.map { if (dieselNow) dieselFresh[it] else null } +
            listOf(if (dieselNow) if (dieselPollOk) 1 else 0 else null,
                if (dieselNow) dieselFresh.size else null)
        try {
            withContext(Dispatchers.IO) {
                lock.withLock {
                    folder.mkdirs()
                    val header = if (file.length() == 0L) columns.joinToString(",") + "\n" else ""
                    file.appendText(header + fields.joinToString(",") { it?.toString().orEmpty() } + "\n")
                }
            }
            if (at != null) {
                marker = null
                markers++
                AppSessionLog.log("symptom_marker", mapOf(
                    "count" to markers, "trip_elapsed_ms" to at,
                    "utc_ms" to System.currentTimeMillis(), "source" to source,
                    "note" to "preventive_generic_marker"))
            }
            activeSamples++
            stats.add(tick, values[13], values[94])
            val avg = stats.consumption?.let { "%.1f".format(it) } ?: "—"
            val km = if (values[13] == null) "—" else "%.2f".format(stats.distance)
            val fuel = if (values[94] == null) "—" else "%.3f".format(stats.litres)
            summary = "$km km  ·  $fuel L  ·  $avg L/100 km"
        } catch (e: java.io.IOException) {
            closeSegment("write_error", disarm = false)
            message = "Scrittura non riuscita. Segmento chiuso; ripresa armata."
            AppSessionLog.log("trip_write_error", mapOf("error" to (e.message ?: "io")))
        }
    }

    @Composable
    fun exportButton(json: Boolean) {
        val ext = if (json) "json" else "csv"
        val launcher = rememberLauncherForActivityResult(
            CreateDocument(if (json) "application/json" else "text/csv")
        ) { uri ->
            val file = File(folder, pending)
            if (uri != null) scope.launch {
                AppSessionLog.log("export_single_requested", mapOf("kind" to "trip", "format" to ext, "file_name" to pending))
                message = runCatching {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                            exportTrip(file, it, json)
                        }
                    }
                    "Esportazione riuscita"
                }.getOrDefault("Errore di esportazione")
            }
        }
        TextButton(onClick = {
            pending = selected
            launcher.launch(selected.removeSuffix(".csv") + "." + ext)
        }) { Text(ext.uppercase()) }
    }


    if (!visible && !compactControl) return

    fun toggleRecording() {
        if (active != null || armed) {
            closeSegment("manual_stop", disarm = true)
            message = "Registrazione terminata. Ora puoi esportare l’unico ZIP."
        } else {
            setArmed(true)
            startSegment(resumed = false)
        }
    }

    if (compactControl && !visible) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Button(enabled = (source.isNotEmpty() || armed) && marker == null, onClick = { toggleRecording() },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                Text(if (active != null || armed) "■ Termina viaggio" else "● Registra viaggio")
            }
            Text(when {
                active != null && summary.isNotEmpty() -> "Registrazione attiva · $summary"
                active != null -> "Registrazione attiva · segmento ${activeSegment + 1}"
                armed -> "Registrazione armata: riprende automaticamente alla riconnessione"
                else -> "Consigliato prima di partire"
            }, color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 2,
                modifier = Modifier.weight(1f))
            if (active != null) Button(enabled = marker == null,
                onClick = { marker = SystemClock.elapsedRealtime() - start; markerNoteSaved = false },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                Text(if (marker == null) "⚑ Segna evento" else "Salvataggio…")
            }
        }
        if (active != null) Text("Marker preventivo generico: un solo tap solo a veicolo fermo o da passeggero. Nota dopo, a fermo.",
            color = amber, style = MaterialTheme.typography.labelSmall)
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Viaggi", style = MaterialTheme.typography.titleLarge)
        if (source == "OBD") Row {
            Switch(checked = gps, onCheckedChange = {
                AppSessionLog.log("gps_toggle", mapOf("enabled" to it, "coordinates_in_session_zip" to false))
                if (it) permission.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
                else gps = false
            })
            Text("Salva coordinate GPS", Modifier.padding(12.dp))
        }
        if (source.isEmpty()) Text("Per registrare, apri Live e collegati oppure avvia il simulatore.")
        Button(enabled = (source.isNotEmpty() || armed) && marker == null, onClick = { toggleRecording() }) {
            Text(if (active != null || armed) "Termina viaggio" else "Registra viaggio")
        }
        if (armed && active == null) Text("Registrazione armata: alla prossima connessione partirà automaticamente un nuovo segmento.", color = amber)
        if (summary.isNotEmpty()) Text("Stime ultima sessione · $summary")
        if (active != null) {
            Text("Registrazione in primo piano · $source")
            Button(enabled = marker == null, onClick = { marker = SystemClock.elapsedRealtime() - start; markerNoteSaved = false },
                modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp)) {
                Text(if (marker == null) "⚑ Segna evento / sintomo  ·  $markers" else "Salvataggio al prossimo ciclo…")
            }
            Text("Marker preventivo generico, non presuppone un sintomo: un solo tap solo a veicolo fermo o da passeggero. La nota si aggiunge dopo, a fermo. Mantieni l’app visibile.",
                color = amber, style = MaterialTheme.typography.bodySmall)
        } else if (markers > 0 && !markerNoteSaved) {
            Text("Nota marker (a veicolo fermo): cosa hai notato, marcia/regime/spie/condizioni.", color = ice)
            OutlinedTextField(markerNote, { markerNote = it.take(500) },
                label = { Text("Nota evento/sintomo") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                AppSessionLog.log("symptom_marker_note", mapOf("count" to markers, "note" to markerNote))
                markerNoteSaved = true
                message = "Nota marker salvata nel log sessione."
            }, modifier = Modifier.fillMaxWidth()) { Text("Salva nota marker") }
        } else if (selected.isNotEmpty()) {
            Box {
                OutlinedButton(onClick = { menu = true }) { Text(selected) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    history.forEach { file ->
                        DropdownMenuItem(text = { Text(file.name) }, onClick = {
                            selected = file.name
                            menu = false
                            AppSessionLog.log("trip_selected", mapOf("file_name" to file.name))
                        })
                    }
                }
            }
            Text("I file esportati possono contenere coordinate GPS.")
            Row {
                exportButton(false)
                exportButton(true)
                TextButton(onClick = { deleting = true; AppSessionLog.log("trip_delete_requested", mapOf("file_name" to selected)) }) { Text("Elimina") }
            }
        }
        if (message.isNotEmpty()) Text(message)
        if (active == null && source.isEmpty()) {
            TripPanel(history.firstOrNull { it.name == selected })
        } else if (active == null) {
            Text("Disconnettiti per aprire i grafici e i file esterni.", color = muted)
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Eliminare $selected?") },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annulla") } },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                val file = File(folder, selected)
                scope.launch {
                    val deleted = withContext(Dispatchers.IO) { lock.withLock { file.delete() } }
                    AppSessionLog.log("trip_deleted", mapOf("file_name" to file.name, "deleted" to deleted))
                    message = if (deleted) "Viaggio eliminato" else "Eliminazione non riuscita"
                    refresh()
                }
            }) { Text("Elimina") }
        }
    )
}
