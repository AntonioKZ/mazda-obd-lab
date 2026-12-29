package com.mazdaobdlab

import com.antonio.skydcockpit.BuildConfig

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.*
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun stamp(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy  HH:mm:ss"))

private fun archive(dir: File, scan: Scan): File {
    dir.mkdirs()
    val name = "${scan.time}-${scan.kind.name}-${scan.origin}.json"
    val out = File(dir, name)
    val part = File(dir, "$name.part")
    part.writeText(scan.json().put("version", BuildConfig.VERSION_NAME).toString(2))
    check(part.renameTo(out))
    return out
}

@SuppressLint("MissingPermission")
@Composable
internal fun WorkshopPanel(onScanCompleted: (Scan) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dir = remember { File(context.noBackupFilesDir, "inspections") }
    var mode by remember { mutableStateOf(CheckKind.ALL) }
    var station by remember { mutableStateOf(Station.ENGINE) }
    var job by remember { mutableStateOf<Job?>(null) }
    var channel by remember { mutableStateOf<Elm?>(null) }
    var devices by remember { mutableStateOf(emptyList<Pair<String, BluetoothDevice>>()) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var scan by remember { mutableStateOf<Scan?>(null) }
    var report by remember { mutableStateOf<EcuReport?>(null) }
    var saved by remember { mutableStateOf(emptyList<File>()) }
    var current by remember { mutableStateOf<File?>(null) }
    var pending by rememberSaveable { mutableStateOf("") }
    var choose by remember { mutableStateOf(false) }
    var parked by remember { mutableStateOf(false) }
    fun cancel() {
        if (job != null) { status = "Lettura interrotta"; AppSessionLog.log("ecu_cancelled", mapOf("kind" to mode.name)) }
        job?.cancel()
        channel?.close()
        job = null
        channel = null
        parked = false
        devices = emptyList()
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { cancel() } }
    suspend fun refresh() {
        saved = withContext(Dispatchers.IO) {
            dir.listFiles().orEmpty().filter { it.extension == "json" }.sortedByDescending { it.name }
        }
    }
    LaunchedEffect(Unit) { refresh() }
    fun discover() {
        devices = emptyList()
        status = try {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter?.isEnabled != true) "Bluetooth spento o assente"
            else {
                devices = adapter.bondedDevices.map { (it.name.orEmpty() + " · " + it.address.takeLast(5)) to it }
                if (devices.isEmpty()) "Prima associa il dispositivo nelle impostazioni." else "Seleziona l’adattatore associato"
            }
        } catch (_: SecurityException) { "Permesso Bluetooth revocato" }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        AppSessionLog.log("ecu_bluetooth_permission_result", mapOf("granted" to it))
        if (it) discover() else status = "Permesso Bluetooth negato"
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null && pending.isNotEmpty()) scope.launch {
            AppSessionLog.log("export_single_requested", mapOf("kind" to "ecu", "file_name" to pending))
            val file = File(dir, pending)
            status = withContext(Dispatchers.IO) {
                runCatching {
                    file.inputStream().use { src ->
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { src.copyTo(it) }
                    }
                    "JSON salvato"
                }.getOrDefault("Esportazione non riuscita")
            }
        }
    }
    fun start(device: BluetoothDevice?, nextStop: Boolean = false) {
        if (job != null || (device != null && !parked)) return
        val kind = mode
        val selectedStation = if (kind == CheckKind.SINGLE) station else null
        AppSessionLog.log(if (device == null) "ecu_simulator_start_requested" else "ecu_bluetooth_connect_requested",
            if (device == null) mapOf("kind" to kind.name, "source" to "SIM")
            else mapOf("kind" to kind.name, "device" to LogRedaction.maskDevice(device.name, device.address)))
        val origin = if (device == null) "SIM" else "OBD"
        val elm = device?.let { Elm(it) }
        channel = elm
        val time = System.currentTimeMillis()
        status = "$origin · ${kind.title} in corso"
        current = null
        scan = null
        progress = 0
        devices = emptyList()
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = withContext(Dispatchers.IO) {
                    val rows = mutableListOf<ScanRow>()
                    val coroutine = currentCoroutineContext()
                    val collect: (ScanRow) -> Unit = {
                        coroutine.ensureActive()
                        rows.add(it)
                        AppSessionLog.log("ecu_row", mapOf(
                            "kind" to kind.name, "source" to origin, "station" to it.step.station.name,
                            "bus" to it.step.station.bus, "tx" to it.step.station.tx, "rx" to it.step.station.rx,
                            "request" to it.step.request, "raw" to it.raw, "latency_ms" to it.ms,
                            "issue" to it.reply.problem,
                            "software" to if (it.step.request == Inspection.SOFTWARE) it.reply.software() else null,
                            "dtc_codes" to if (it.step.request == Inspection.DTC) it.reply.faults()?.map { f -> f.code } else null
                        ))
                        if (it.step.request != Inspection.SPEED) progress++
                    }
                    var note = ""
                    try {
                        if (elm != null) {
                            elm.connect { cmd, reply ->
                                AppSessionLog.log("obd_command", mapOf("source" to origin, "phase" to "ecu_setup",
                                    "kind" to kind.name, "command" to cmd, "raw" to reply, "error" to null))
                            }
                            coroutine.ensureActive()
                            elm.inspect(kind, collect, selectedStation)
                        } else Inspection.run(kind, ScanDemo(nextStop)::send, collect, selectedStation)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        note = if (e is IllegalStateException) e.message.orEmpty().take(120)
                            else "Collegamento interrotto o timeout"
                    } finally { elm?.close() }
                    coroutine.ensureActive()
                    Scan(kind, origin, time, rows, note, station = selectedStation)
                }
                scan = result
                onScanCompleted(result)
                AppSessionLog.log("ecu_completed", mapOf("kind" to result.kind.name, "source" to result.origin,
                    "rows" to result.rows.size, "note" to result.note))
                status = if (result.note.isEmpty()) "Lettura conclusa · $origin" else "Lettura parziale o non riuscita"
                current = withContext(Dispatchers.IO) { archive(dir, result) }
                current?.let { AppSessionLog.attach("ecu", it, "ECU ${result.kind.name} ${result.origin}") }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppSessionLog.log("ecu_error", mapOf("kind" to kind.name, "error" to (e.message ?: "archive")))
                status = "Impossibile archiviare la lettura"
            } finally {
                elm?.close()
                if (job === coroutineContext[Job]) {
                    job = null
                    channel = null
                    parked = false
                }
            }
        }
        job?.start()
    }

    LabCard {
        Text("ECU Explorer · SKYACTIV-D", style = MaterialTheme.typography.titleLarge)
        Text("Verifica a veicolo fermo  ·  sola lettura", color = aqua)
        if (job == null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (kind in CheckKind.entries) {
                    FilterChip(mode == kind, {
                        AppSessionLog.log("ecu_mode_changed", mapOf("kind" to kind.name))
                        mode = kind
                        devices = emptyList()
                        parked = false
                        status = ""
                        scan = null
                        current = null
                    }, { Text(kind.title) })
                }
            }
            if (mode == CheckKind.SINGLE) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Station.entries.forEach { item ->
                        FilterChip(station == item, { station = item; devices = emptyList(); parked = false },
                            { Text("${item.nameIt} · ${item.caption}") })
                    }
                }
                Text("EPB e multimedia CMU: noti da Car Scanner, indirizzo non accertato (known_not_addressed). Non vengono interrogati.", color = amber)
                if (station.addressStatus == "candidate_unconfirmed_duplicate_hs")
                    Text("Quadro MS 720→728: candidato non confermato, duplicato dell’indirizzo HS; escluso da MS/Tutte. NO DATA qui non significa modulo assente.", color = amber)
            }
            Text(when (mode) {
                CheckKind.PCM -> "Solo motore 7E0→7E8: software/boot/ricambio, DTC e DPF Mazda. Sola lettura."
                CheckKind.MAZDA -> "Solo DPF/odometro PCM. Verifica prima i km con il quadro."
                CheckKind.HS -> "500 kbit/s · motore, quadro, ABS, BCM, servosterzo, accesso e SRS. EPB/CMU non indirizzati."
                CheckKind.MS -> "125 kbit/s · clima confermato. Quadro MS 720 candidato non confermato escluso. Solo con adattatore MS-CAN che conferma STP53."
                CheckKind.SINGLE -> "Una centralina candidata alla volta: identificazione F188/F180/F187 e DTC 19 02 FF, RAW conservato."
                CheckKind.ALL -> "Consigliata per baseline: PCM/DPF + HS, poi MS per ultima. Se MS non è supportata, i dati HS già letti restano. EPB/CMU non indirizzati."
            }, color = muted)
            Text("Accendi il quadro. Chiudi le altre app OBD e rimani su questa scheda. La lettura termina automaticamente.",
                style = MaterialTheme.typography.bodySmall)
            Row {
                Checkbox(checked = parked, onCheckedChange = { parked = it; devices = emptyList(); AppSessionLog.log("ecu_parked_confirmation", mapOf("confirmed" to it)) })
                Text("Veicolo fermo e in sicurezza", Modifier.padding(vertical = 12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(enabled = parked, onClick = {
                    AppSessionLog.log("ecu_bluetooth_button", mapOf("kind" to mode.name))
                    if (Elm.hasPermission(context)) discover()
                    else permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }) { Text("Bluetooth") }
                OutlinedButton(onClick = { start(null) }) { Text("Simula") }
            }
            if (parked) devices.forEach { (name, device) ->
                OutlinedButton(onClick = { start(device) }) { Text(name) }
            }
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("$progress / ${Inspection.plan(mode, if (mode == CheckKind.SINGLE) station else null).size} letture")
            OutlinedButton(onClick = { cancel() }) { Text("Interrompi") }
        }
        if (status.isNotEmpty()) Text(status, color = ice)
    }
    if (job != null) return
    if (saved.isNotEmpty()) Box {
        OutlinedButton(onClick = { choose = true }) { Text("Archivio letture  ·  ${saved.size}") }
        DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
            saved.forEach { file ->
                val t = file.name.substringBefore('-').toLongOrNull() ?: 0L
                DropdownMenuItem(text = { Text(stamp(t) + "  ·  " + file.nameWithoutExtension.substringAfter('-')) }, onClick = {
                    choose = false
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { readScan(file.readText()) }.getOrNull() }
                        if (job == null && result != null) {
                            current = file
                            AppSessionLog.log("ecu_archive_selected", mapOf("file_name" to file.name, "kind" to result.kind.name))
                            scan = result
                onScanCompleted(result)
                            mode = result.kind
                            result.station?.let { station = it }
                            status = "Lettura da archivio"
                            parked = false
                            devices = emptyList()
                        } else if (result == null) status = "File non leggibile"
                    }
                })
            }
        }
    }
    scan?.let { result ->
        LabCard {
            Text("${result.origin}  /  ${result.kind.title}", color = if (result.origin == "SIM") amber else aqua,
                style = MaterialTheme.typography.titleMedium)
            Text(stamp(result.time))
            if (result.origin == "SIM") Text("Dati sintetici", color = amber)
            if (result.note.isNotEmpty()) Text(result.note, color = amber)
            current?.let { file ->
                OutlinedButton(onClick = {
                    pending = file.name
                    export.launch("Mazda-" + file.name)
                }) { Text("Esporta JSON con risposte RAW") }
            }
        }
        if (result.kind in setOf(CheckKind.MAZDA, CheckKind.PCM, CheckKind.ALL)) key(result.time, result.origin) {
            MazdaResults(result, saved, current != null) { km ->
                val updated = result.copy(dashKm = km)
                withContext(Dispatchers.IO) { archive(dir, updated) }
                if (scan === result) scan = updated
            }
            if (result.origin == "SIM" && result.dashKm == 100000 && result.gap() == 0.0) {
                OutlinedButton(onClick = { start(null, nextStop = true) }) { Text("Simula dopo 200 km") }
            }
        }
        if (result.kind != CheckKind.MAZDA) EcuResults(result, report)
    }
    if (mode in setOf(CheckKind.MAZDA, CheckKind.PCM, CheckKind.ALL)) CsvPanel(scan)
    ReportPanel(report) { report = it }
}

@Composable
private fun EcuResults(scan: Scan, report: EcuReport?) {
    val grouped = scan.rows.filter { it.step.request != Inspection.SPEED }.groupBy { it.step.station }
    if (grouped.isEmpty()) return
    val answers = grouped.count { (_, rows) -> rows.any {
        if (it.step.request == Inspection.SOFTWARE) it.reply.software() != null else it.reply.faults() != null
    } }
    Text("$answers / ${grouped.size} indirizzi con dati leggibili", color = aqua)
    Text("I nomi dei moduli sono ipotesi basate sull’indirizzo. Gli esiti DTC si riferiscono al momento della lettura.",
        color = muted, style = MaterialTheme.typography.bodySmall)
    for ((station, rows) in grouped) key(scan.time, station) {
        var expand by remember { mutableStateOf(false) }
        val sw = rows.firstOrNull { it.step.request == Inspection.SOFTWARE }?.reply
        val reply = rows.firstOrNull { it.step.request == Inspection.DTC }?.reply
        val codes = reply?.faults()
        val software = sw?.software()
        val old = report?.modules?.firstOrNull { it.target == station }?.software
        LabCard {
            Text(station.nameIt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(station.caption, color = ice)
            Text("Software  ·  " + (software ?: sw?.problem?.ifEmpty { "Formato non valido" } ?: "Non letto"))
            rows.firstOrNull { it.step.request == Inspection.BOOT }?.let {
                Text("Boot  ·  " + (it.reply.software() ?: it.reply.problem.ifEmpty { "Formato non valido" }), color = muted)
            }
            rows.firstOrNull { it.step.request == Inspection.PART }?.let {
                Text("Ricambio  ·  " + (it.reply.software() ?: it.reply.problem.ifEmpty { "Formato non valido" }), color = muted)
            }
            if (scan.origin == "OBD" && old != null && software != null) {
                Text(if (old == software) "Software coincidente con il report" else "Software diverso dal report · $old",
                    color = if (old == software) aqua else amber)
            }
            if (codes == null) Text("DTC  ·  " + (reply?.problem?.ifEmpty { "Formato non valido" } ?: "Non letti"), color = amber)
            else if (codes.isEmpty()) Text("Nessun DTC restituito", color = aqua)
            else {
                val incomplete = codes.count { it.finding == Finding.INCOMPLETE }
                val activeLike = codes.count { it.activeLike }
                val confirmed = codes.count { it.finding == Finding.CONFIRMED }
                val pending = codes.count { it.finding == Finding.PENDING }
                val history = codes.count { it.finding == Finding.HISTORY }
                Text("${codes.size} voci · attivi/confermati/pendenti $activeLike (confermati $confirmed, pendenti $pending) · storici $history · solo test incompleti $incomplete")
                if (station == Station.ENGINE && codes.any { it.code.startsWith("P1140:") })
                    Text("⚠ P1140 PCM: acqua nel filtro/separatore gasolio. Non cancellare prima di registrarlo/scaricare campione.", color = amber, fontWeight = FontWeight.Bold)
                val ordered = codes.sortedBy { it.finding.ordinal }
                val visible = if (expand) ordered else ordered.filter { it.finding != Finding.INCOMPLETE }.take(4)
                Text(visible.joinToString("\n") { "${it.code}  ·  ${it.message}" }, style = MaterialTheme.typography.bodySmall)
                if (visible.size < codes.size || expand) TextButton(onClick = { expand = !expand }) {
                    Text(if (expand) "Riduci" else "Tutti gli stati")
                }
            }
        }
    }
}
