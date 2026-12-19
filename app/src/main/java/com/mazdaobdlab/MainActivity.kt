package com.mazdaobdlab

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.os.Bundle
import java.io.File
import org.json.JSONObject
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF67E6CE), background = Color(0xFF0B151D)
            )) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Lab() } }
        }
    }

    @SuppressLint("MissingPermission")
    @Composable
    private fun Lab() {
        var devices by remember { mutableStateOf(emptyList<Pair<String,BluetoothDevice>>()) }
        var status by remember { mutableStateOf("Offline • veicolo fermo prima di interagire") }
        var session by remember { mutableStateOf<Job?>(null) }
        var transport by remember { mutableStateOf<Elm?>(null) }
        var source by remember { mutableStateOf("") }
        var values by remember { mutableStateOf(emptyMap<Int,Double>()) }
        var supported by remember { mutableStateOf(emptySet<Int>()) }
        var tick by remember { mutableLongStateOf(0L) }
        var request by remember { mutableStateOf(false) }
        var dtc by remember { mutableStateOf("") }
        var observations by remember { mutableStateOf(emptyMap<Int, PidObservation>()) }
        var benchmark by remember { mutableStateOf(BenchmarkSummary()) }
        var benchmarkSource by remember { mutableStateOf("") }
        var explorer by remember { mutableStateOf(false) }
        var category by remember { mutableStateOf(PidCatalog.ALL) }
        var categoryMenu by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        var rawFile by remember { mutableStateOf<File?>(null) }
        var exportMessage by remember { mutableStateOf("") }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
            val file = rawFile
            if (uri != null && file != null) scope.launch {
                exportMessage = withContext(Dispatchers.IO) { runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
                    "Log esportato"
                }.getOrDefault("Errore esportazione log") }
            }
        }

        fun stop(message: String) {
            session?.cancel()
            transport?.close()
            transport = null
            session = null
            source = ""
            values = emptyMap()
            supported = emptySet()
            tick = 0
            request = false
            dtc = ""
            observations = emptyMap()
            category = PidCatalog.ALL
            status = message
        }
        LifecycleStartEffect(Unit) {
            onStopOrDispose { stop("Sessione chiusa") }
        }
        fun refresh() {
            devices = emptyList()
            status = try {
                val adapter = getSystemService(BluetoothManager::class.java)?.adapter
                if (adapter?.isEnabled != true) "Bluetooth spento o assente"
                else {
                    devices = adapter.bondedDevices.map { (it.name.orEmpty() + " • " + it.address.takeLast(5)) to it }
                    if (devices.isEmpty()) "Associa ELM327 nelle impostazioni Android" else "Seleziona ELM327"
                }
            } catch (_: SecurityException) { "Permesso Bluetooth revocato" }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) refresh() else status = "Accesso Bluetooth negato"
        }
        fun start(device: BluetoothDevice?) {
            stop("Inizializzazione e scansione PID…")
            devices = emptyList()
            val elm = device?.let { Elm(it) }
            transport = elm
            val underlying: (String) -> String = elm?.let { it::query } ?: Simulator()::query
            val log = File(noBackupFilesDir, "diagnostic-${System.currentTimeMillis()}-${if (elm == null) "SIM" else "OBD"}.jsonl")
            rawFile = log
            val stats = mutableMapOf<Int, PidObservation>()
            var measured = BenchmarkSummary()
            benchmark = measured
            benchmarkSource = if (elm == null) "SIM" else "OBD"
            val query: (String) -> String = { cmd ->
                val start = SystemClock.elapsedRealtime()
                fun record(raw: String?, error: String?) {
                    val latency = SystemClock.elapsedRealtime() - start
                    if (cmd.startsWith("01") && cmd.length == 4) measured = measured.add(latency, raw, error)
                    if (log.length() < 20_000_000L) log.appendText(JSONObject().put("utc_ms", System.currentTimeMillis()).put("elapsed_ms", start).put("latency_ms", SystemClock.elapsedRealtime()-start).put("command", cmd).put("raw", raw ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL).toString()+"\n")
                }
                val raw = try { underlying(cmd) } catch (e: Exception) { record(null, e.message ?: "Errore"); throw e }
                record(raw, null)
                if (cmd.startsWith("01") && cmd.length == 4) {
                    val id = cmd.drop(2).toInt(16)
                    stats[id] = (stats[id] ?: PidObservation()).add(id, raw, SystemClock.elapsedRealtime()-start)
                }
                raw
            }
            session = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val ids = withContext(Dispatchers.IO) {
                        elm?.connect { cmd, reply ->
                            log.appendText(JSONObject().put("utc_ms", System.currentTimeMillis()).put("elapsed_ms", SystemClock.elapsedRealtime()).put("command", cmd).put("raw", reply).put("phase", "setup").toString()+"\n")
                        }
                        if (elm != null) { query("ATI"); query("ATRV") }
                        Obd.scan(query).also { if (elm != null) query("ATDP") }
                    }
                    check(ids.isNotEmpty()) { "Nessuna bitmap PID valida" }
                    supported = ids
                    source = if (elm == null) "SIM" else "OBD"
                    status = "Scansione • ${ids.size} PID"
                    val poll = Obd.metrics.keys.intersect(ids)
                    val discovery = ids.minus(poll).sorted()
                    var discoveryIndex = 0
                    while (isActive) {
                        if (request) {
                            dtc = withContext(Dispatchers.IO) {
                                mapOf("03" to "Memorizzati", "07" to "Pendenti", "0A" to "Permanenti")
                                    .entries.joinToString("\n") { (cmd, label) ->
                                        val codes = Obd.dtcs(cmd, query(cmd))
                                        label + " • " + (codes?.joinToString()?.ifEmpty { "nessuno" } ?: "risposta non disponibile")
                                    }
                            }
                            request = false
                        }
                        values = withContext(Dispatchers.IO) {
                            if (elm != null && discovery.isNotEmpty()) {
                                query(Obd.command(discovery[discoveryIndex % discovery.size]))
                                discoveryIndex = (discoveryIndex + 1) % discovery.size
                            }
                            poll.mapNotNull { id ->
                                ensureActive()
                                val cmd = Obd.command(id)
                                val first = query(cmd)
                                val raw = if (first.trim().equals("NO DATA", ignoreCase = true)) query(cmd) else first
                                Obd.decode(id, raw)?.let { id to it }
                            }.toMap()
                        }
                        observations = withContext(Dispatchers.IO) { stats.toMap() }
                        benchmark = measured
                        tick = SystemClock.elapsedRealtime()
                        delay(if (elm == null) 1000L else 500L)
                    }
                } catch (e: Exception) {
                    if (isActive) stop(e.message ?: "Connessione interrotta")
                } finally { elm?.close() }
            }
            session?.start()
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
            Text("Mazda OBD Lab v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.headlineSmall)
            Text("VersionCode ${BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.bodySmall)
            Text(when (source) {
                "SIM" -> "SIMULAZIONE • dati sintetici"
                "OBD" -> "ELM327 • sola lettura"
                else -> "CX-3   /   1.8 SKYACTIV-D   /   2018"
            }, color = MaterialTheme.colorScheme.primary)
            if (session != null) OutlinedButton(onClick = { stop("Disconnesso") }) { Text("Disconnetti") }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(status)
                if (benchmarkSource.isNotEmpty()) {
                    Text("Benchmark $benchmarkSource • richieste Mode 01")
                    Text("Tentativi: ${benchmark.attempts} • NO DATA: ${benchmark.noData} • errori: ${benchmark.errors}")
                    Text("Latenza complessiva media: ${benchmark.meanMs?.let { "%.1f".format(it) } ?: "—"} ms • non latenza ECU")
                }
                if (session == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (Elm.hasPermission(this@MainActivity)) refresh()
                            else permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }) { Text("Bluetooth") }
                        OutlinedButton(onClick = { start(null) }) { Text("Simulatore") }
                    }
                    devices.forEach { (name, device) ->
                        TextButton(onClick = { start(device) }) { Text(name) }
                    }
                }
                if (supported.isNotEmpty()) {
                    OutlinedButton(onClick = { explorer = !explorer }) { Text(if (explorer) "Dashboard" else "PID Explorer (${supported.size})") }
                }
                if (explorer && supported.isNotEmpty()) {
                    val filtered = PidCatalog.filter(supported, category)
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }) { Text("$category • ${filtered.size}/${supported.size}") }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            PidCatalog.categories(supported).forEach { item ->
                                DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryMenu = false })
                            }
                        }
                    }
                    for (id in filtered) {
                        val o = observations[id]
                        val info = PidCatalog.info(id)
                        Text("PID %02X".format(id) + " • " + info.name)
                        Text(info.category, style = MaterialTheme.typography.labelSmall)
                        val metric = Obd.metrics[id]
                        val value = values[id]
                        Text(if (metric == null) "RAW • decoder non disponibile" else if (value == null) "Dato assente / non valido" else "${"%.2f".format(value)} ${metric.second}", style = MaterialTheme.typography.bodyMedium)
                        Text(o?.let { "${it.status} • ${it.replies}/${it.attempts} risposte • ${it.latencyMs} ms\n${it.raw}" } ?: "In attesa", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                } else Dashboard(values, supported)
                if (session == null && rawFile?.exists() == true) {
                    OutlinedButton(onClick = { rawFile?.let { exporter.launch(it.name) } }) { Text("Esporta log diagnostico RAW") }
                }
                if (exportMessage.isNotEmpty()) Text(exportMessage)
                Trips(values, source, tick)
                HorizontalDivider()
                Button(enabled = source.isNotEmpty() && !request, onClick = {
                    dtc = "Lettura in corso…"
                    request = true
                }) { Text("Leggi codici DTC") }
                if (dtc.isNotEmpty()) Text(dtc)
                if (supported.isNotEmpty()) Text("PID 01 • " + supported.sorted().joinToString(" ") { "%02X".format(it) })
            }
        }
    }
}
