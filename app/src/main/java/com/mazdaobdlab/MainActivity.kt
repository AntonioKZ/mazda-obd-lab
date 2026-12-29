package com.mazdaobdlab

import com.antonio.skydcockpit.BuildConfig

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.os.Bundle
import java.io.File
import org.json.JSONObject
import android.os.SystemClock
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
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
        runCatching { AppSessionLog.start(this) }
        runCatching {
            setContent {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Color(0xFF67E6CE), background = Color(0xFF0B151D)
                )) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Lab() } }
            }
        }.onFailure { error ->
            runCatching { AppSessionLog.log("startup_ui_error", mapOf("error" to (error.message ?: error.javaClass.simpleName))) }
            setContentView(TextView(this).apply {
                text = "Sky-D Cockpit v${BuildConfig.VERSION_NAME}\n\nErrore di avvio interfaccia:\n${error.javaClass.simpleName}: ${error.message ?: "errore sconosciuto"}\n\nChiudi e riapri l'app; se persiste, invia questo messaggio a Giacomina."
                textSize = 18f
                setPadding(48, 64, 48, 48)
            })
        }
    }

    override fun onStart() { super.onStart(); runCatching { AppSessionLog.log("app_foreground") } }
    override fun onStop() { runCatching { AppSessionLog.log("app_background"); AppSessionLog.flush(sync = true) }; super.onStop() }
    override fun onDestroy() { runCatching { AppSessionLog.log("activity_destroyed", mapOf("finishing" to isFinishing)); AppSessionLog.flush(sync = true) }; super.onDestroy() }

    @SuppressLint("MissingPermission")
    @Composable
    private fun Lab() {
        var devices by remember { mutableStateOf(emptyList<Pair<String,BluetoothDevice>>()) }
        var status by remember { mutableStateOf("Offline • veicolo fermo prima di interagire") }
        var session by remember { mutableStateOf<Job?>(null) }
        var transport by remember { mutableStateOf<Elm?>(null) }
        var source by remember { mutableStateOf("") }
        var values by remember { mutableStateOf(emptyMap<Int,Double>()) }
        var timedValues by remember { mutableStateOf(emptyMap<Int,TimedValue>()) }
        var adapterVoltage by remember { mutableStateOf<Double?>(null) }
        var adapterVoltageAt by remember { mutableLongStateOf(0L) }
        var showLogDetails by rememberSaveable { mutableStateOf(false) }
        var supported by remember { mutableStateOf(emptySet<Int>()) }
        var signals by remember { mutableStateOf(emptyMap<String, Double>()) }
        var signalTimed by remember { mutableStateOf(emptyMap<String, TimedValue>()) }
        var dieselTimed by remember { mutableStateOf(emptyMap<Diesel, TimedValue>()) }
        var dieselIssues by remember { mutableStateOf(emptyMap<Diesel, String>()) }
        var dieselFresh by remember { mutableStateOf(emptyMap<Diesel, Double>()) }
        var dieselFreshTick by remember { mutableLongStateOf(0L) }
        var dieselPollOk by remember { mutableStateOf(false) }
        var detail by remember { mutableStateOf(emptyMap<Int, String>()) }
        var tab by rememberSaveable { mutableIntStateOf(6) }
        var focus by rememberSaveable { mutableStateOf(false) }
        var period by remember { mutableLongStateOf(0L) }
        var sessionStamp by remember { mutableLongStateOf(0L) }
        var tick by remember { mutableLongStateOf(0L) }
        var request by remember { mutableStateOf(false) }
        var dtc by remember { mutableStateOf("") }
        var observations by remember { mutableStateOf(emptyMap<Int, PidObservation>()) }
        var benchmark by remember { mutableStateOf(BenchmarkSummary()) }
        var benchmarkSource by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(PidCatalog.ALL) }
        var categoryMenu by remember { mutableStateOf(false) }
        var sessionScans by remember { mutableStateOf(emptyList<Scan>()) }
        var guideDtcDone by remember { mutableStateOf(false) }
        var guideTripRecorded by remember { mutableStateOf(false) }
        var guideTripActive by remember { mutableStateOf(false) }
        var guideBaselineSaved by remember { mutableStateOf(false) }
        var diagnosticSamples by remember { mutableStateOf(emptyList<TimedSample>()) }
        var diagnosticSummary by remember { mutableStateOf("") }
        var duplicateExportWarning by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        var rawFile by remember { mutableStateOf<File?>(null) }
        var logs by remember { mutableStateOf(emptyList<File>()) }
        var logMenu by remember { mutableStateOf(false) }
        var pendingLog by rememberSaveable { mutableStateOf("") }
        LaunchedEffect(session) {
            if (session == null) {
                logs = withContext(Dispatchers.IO) {
                    noBackupFilesDir.listFiles().orEmpty().filter {
                        it.name.startsWith("diagnostic-") && it.extension == "jsonl"
                    }.sortedByDescending { it.name }
                }
                rawFile = logs.firstOrNull()
            }
        }
        var exportMessage by remember { mutableStateOf("") }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
            val file = File(noBackupFilesDir, pendingLog)
            if (uri != null && pendingLog.isNotEmpty()) scope.launch {
                exportMessage = withContext(Dispatchers.IO) { runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
                    "Log esportato"
                }.getOrDefault("Errore esportazione log") }
            }
        }

        var sessionLogTick by remember { mutableLongStateOf(0L) }
        var pendingSessionExport by rememberSaveable { mutableStateOf("current") }
        var sessionExportMessage by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { while (true) { sessionLogTick++; delay(1000L) } }
        val allExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri == null) {
                AppSessionLog.log("export_all_cancelled", mapOf("target" to pendingSessionExport))
            } else scope.launch {
                sessionExportMessage = withContext(Dispatchers.IO) { runCatching {
                    if (pendingSessionExport == "memory") {
                        val memory = requireNotNull(AppSessionLog.memoryFallback()) { "Log in memoria non disponibile" }
                        requireNotNull(contentResolver.openOutputStream(uri, "wt")).use { memory.exportZip(it) }
                    } else {
                        val target = if (pendingSessionExport == "previous") AppSessionLog.openPrevious() else AppSessionLog.current()
                        requireNotNull(target) { "Sessione non disponibile" }
                        try {
                            requireNotNull(contentResolver.openOutputStream(uri, "wt")).use { target.exportZip(it) }
                        } finally {
                            if (pendingSessionExport == "previous") target.close()
                        }
                    }
                    "ZIP completo esportato"
                }.getOrElse { error ->
                    AppSessionLog.log("ui_error", mapOf("action" to "export_all", "error" to (error.message ?: "export failed")))
                    "Errore esportazione ZIP"
                } }
            }
        }
        fun stop(message: String) {
            AppSessionLog.log("live_disconnect_requested", mapOf("message" to message, "source" to source))
            session?.cancel()
            transport?.close()
            transport = null
            session = null
            source = ""
            values = emptyMap()
            timedValues = emptyMap()
            adapterVoltage = null
            adapterVoltageAt = 0L
            supported = emptySet()
            signals = emptyMap()
            signalTimed = emptyMap()
            dieselTimed = emptyMap()
            dieselIssues = emptyMap()
            dieselFresh = emptyMap()
            dieselFreshTick = 0L
            dieselPollOk = false
            detail = emptyMap()
            period = 0
            tick = 0
            request = false
            dtc = ""
            observations = emptyMap()
            category = PidCatalog.ALL
            diagnosticSamples = emptyList()
            diagnosticSummary = ""
            status = message
        }
        LifecycleStartEffect(Unit) {
            onStopOrDispose { AppSessionLog.log("live_lifecycle_stop"); stop("Sessione chiusa") }
        }
        DisposableEffect(session, tab) {
            if (session != null && tab == 0) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        fun refresh() {
            AppSessionLog.log("bluetooth_device_list_requested")
            devices = emptyList()
            status = try {
                val adapter = getSystemService(BluetoothManager::class.java)?.adapter
                if (adapter?.isEnabled != true) "Bluetooth spento o assente"
                else {
                    devices = adapter.bondedDevices.map { (it.name.orEmpty() + " • " + it.address.takeLast(5)) to it }
                    AppSessionLog.log("bluetooth_bonded_devices", mapOf("count" to devices.size, "adapter_enabled" to true))
                    if (devices.isEmpty()) "Associa ELM327 nelle impostazioni Android" else "Seleziona ELM327"
                }
            } catch (_: SecurityException) {
                AppSessionLog.log("ui_error", mapOf("action" to "bluetooth_list", "error" to "permission_revoked"))
                "Permesso Bluetooth revocato"
            }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            AppSessionLog.log("bluetooth_permission_result", mapOf("granted" to it))
            if (it) refresh() else status = "Accesso Bluetooth negato"
        }
        fun start(device: BluetoothDevice?) {
            AppSessionLog.log(if (device == null) "simulator_start_requested" else "bluetooth_connect_requested",
                if (device == null) mapOf("source" to "SIM") else mapOf("device" to LogRedaction.maskDevice(device.name, device.address)))
            stop("Inizializzazione e scansione PID…")
            devices = emptyList()
            val elm = device?.let { Elm(it) }
            transport = elm
            val underlying: (String) -> String = elm?.let { it::query } ?: Simulator(extended = true)::query
            val stamp = System.currentTimeMillis()
            sessionStamp = stamp
            val origin = if (elm == null) "SIM" else "OBD"
            val fast = focus
            val log = File(noBackupFilesDir, "diagnostic-$stamp-$origin.jsonl")
            fun rawRow() = JSONObject().put("source", origin).put("version", BuildConfig.VERSION_NAME)
                .put("session_utc_ms", stamp).put("profile", if (fast) "diagnostic_fast" else "full")
                .put("utc_ms", System.currentTimeMillis())
            rawFile = log
            AppSessionLog.attach("raw", log, "RAW connessione $origin")
            AppSessionLog.log("live_start", mapOf("source" to origin, "profile" to if (fast) "diagnostic_fast" else "full", "raw_file" to log.name))
            val stats = mutableMapOf<Int, PidObservation>()
            var measured = BenchmarkSummary()
            benchmark = measured
            benchmarkSource = if (elm == null) "SIM" else "OBD"
            val query: (String) -> String = { cmd ->
                val start = SystemClock.elapsedRealtime()
                fun record(raw: String?, error: String?) {
                    val latency = SystemClock.elapsedRealtime() - start
                    if (cmd.startsWith("01") && cmd.length == 4) measured = measured.add(latency, raw, error)
                    AppSessionLog.log("obd_command", mapOf(
                        "source" to origin, "phase" to if (LiveDiesel.permitted(cmd)) "mazda_dpf_live" else "live",
                        "command" to cmd, "raw" to raw, "error" to error, "latency_ms" to latency,
                        "command_elapsed_ms" to start
                    ))
                    if (log.length() < 20_000_000L) log.appendText(rawRow().put("elapsed_ms", start).put("latency_ms", latency).put("command", cmd).put("raw", raw ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL).also { if (LiveDiesel.permitted(cmd)) it.put("phase", "mazda_dpf_live") }.toString()+"\n")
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
                    val (ids, voltage) = withContext(Dispatchers.IO) {
                        elm?.connect { cmd, reply ->
                            AppSessionLog.log("obd_command", mapOf("source" to origin, "phase" to "setup",
                                "command" to cmd, "raw" to reply, "error" to null))
                            log.appendText(rawRow().put("elapsed_ms", SystemClock.elapsedRealtime()).put("command", cmd).put("raw", reply).put("phase", "setup").toString()+"\n")
                        }
                        if (elm != null) query("ATI")
                        val voltage = parseAdapterVoltage(query("ATRV"))
                        val found = Obd.scan(query).also { if (elm != null) query("ATDP") }
                        found to voltage
                    }
                    adapterVoltage = voltage
                    adapterVoltageAt = SystemClock.elapsedRealtime()
                    check(ids.isNotEmpty()) { "Nessuna bitmap PID valida" }
                    supported = ids
                    AppSessionLog.log("supported_pids", mapOf("source" to origin, "count" to ids.size,
                        "pids" to ids.sorted().map { "%02X".format(it) }, "adapter_voltage" to voltage))
                    source = if (elm == null) "SIM" else "OBD"
                    status = "Scansione • ${ids.size} PID"
                    val plan = ScanPlan(ids, fast)
                    var cycle = 0
                    var nextDieselAt = 0L
                    while (isActive) {
                        if (request) {
                            AppSessionLog.log("dtc_read_started")
                            dtc = withContext(Dispatchers.IO) {
                                val lines = mutableListOf<String>()
                                val allCodes = mutableListOf<String>()
                                mapOf("03" to "Memorizzati", "07" to "Pendenti", "0A" to "Permanenti")
                                    .forEach { (cmd, label) ->
                                        val codes = Obd.dtcs(cmd, query(cmd))
                                        if (codes != null) allCodes += codes
                                        lines += label + " • " + (codes?.joinToString()?.ifEmpty { "nessuno" } ?: "risposta non disponibile (NO DATA non prova assenza)")
                                    }
                                if (allCodes.any { it == "P1140" }) lines += "⚠ P1140: acqua nel filtro/separatore gasolio (sedimentor switch). Non cancellarlo prima di registrarlo/scaricare campione."
                                val freezeCode = Obd.freezeDtc(query("020200"))
                                when {
                                    freezeCode == null -> lines += "Freeze frame 02 • risposta non disponibile"
                                    freezeCode.isEmpty() -> lines += "Freeze frame 02 • nessun DTC associato"
                                    else -> {
                                        lines += "Freeze frame 02 • DTC $freezeCode"
                                        listOf(0x04 to "Carico %", 0x05 to "Refrigerante °C", 0x0C to "Regime rpm",
                                            0x0D to "Velocità km/h", 0x11 to "Farfalla %", 0x23 to "Rail kPa")
                                            .forEach { (pid, label) ->
                                                val cmd = "02%02X00".format(pid)
                                                Obd.freezeValue(pid, query(cmd))?.let { lines += "  $label • ${it.fmt(1)}" }
                                            }
                                    }
                                }
                                lines.joinToString("\n")
                            }
                            AppSessionLog.log("dtc_read_completed", mapOf("result" to dtc))
                            guideDtcDone = true
                            request = false
                        }
                        val batch = withContext(Dispatchers.IO) {
                            val basic = mutableMapOf<Int, Double>()
                            val timed = timedValues.toMutableMap()
                            val advanced = mutableMapOf<String, Double>()
                            val unreliableSignals = mutableSetOf<String>()
                            val details = mutableMapOf<Int, String>()
                            val cycleSamples = mutableListOf<TimedSample>()
                            val responseTimes = linkedMapOf<String, Long>()
                            val contextValues = linkedMapOf<String, Double>()
                            timed.forEach { (id, timedValue) -> timedValue.value?.let { contextValues[Obd.command(id)] = it } }
                            signalTimed.forEach { (key, timedValue) -> timedValue.value?.let { contextValues[key] = it } }
                            for (id in plan.cycle(cycle++)) {
                                ensureActive()
                                val raw = query(Obd.command(id))
                                val responseElapsed = SystemClock.elapsedRealtime()
                                val responseUtc = System.currentTimeMillis()
                                responseTimes[Obd.command(id)] = responseElapsed
                                if (id in Obd.metrics) {
                                    val decoded = Obd.decode(id, raw)
                                    decoded?.let { basic[id] = it }
                                    timed[id] = TimedValue.merge(timed[id], decoded, raw, SystemClock.elapsedRealtime())
                                }
                                val sampleValues = contextValues.toMutableMap()
                                if (id in Powertrain.groups) {
                                    val reading = Powertrain.read(id, raw)
                                    advanced.putAll(reading.values)
                                    unreliableSignals += reading.unreliable
                                    details[id] = reading.detail
                                    sampleValues.putAll(reading.values)
                                    contextValues.putAll(reading.values)
                                }
                                basic[id]?.let { sampleValues[Obd.command(id)] = it; contextValues[Obd.command(id)] = it }
                                cycleSamples += TimedSample(Obd.command(id), responseElapsed, responseUtc, sampleValues)
                            }
                            var refreshedAdapterVoltage: Double? = null
                            var atrvAttempted = false
                            if (elm != null && SystemClock.elapsedRealtime() - adapterVoltageAt >= 30_000L) {
                                atrvAttempted = true
                                refreshedAdapterVoltage = parseAdapterVoltage(query("ATRV"))
                            }
                            var dieselNext = dieselTimed
                            var dieselIssueNext = dieselIssues
                            var fresh = emptyMap<Diesel, Double>()
                            var polled = false
                            var pollOk = false
                            var restoreIssue = ""
                            val dieselNow = SystemClock.elapsedRealtime()
                            if (dieselNow >= nextDieselAt) {
                                polled = true
                                nextDieselAt = dieselNow + LiveDiesel.INTERVAL_MS
                                val batchDiesel = try {
                                    LiveDiesel.poll(query)
                                } catch (e: LiveDiesel.RestoreException) {
                                    restoreIssue = e.message ?: "Ripristino non confermato"
                                    e.batch
                                }
                                pollOk = batchDiesel.restoreOk
                                fresh = batchDiesel.freshValues
                                val timedDiesel = dieselTimed.toMutableMap()
                                val issues = dieselIssues.toMutableMap()
                                for (reading in batchDiesel.readings) {
                                    timedDiesel[reading.channel] = TimedValue.merge(
                                        timedDiesel[reading.channel], reading.value,
                                        reading.raw.ifEmpty { reading.issue }, SystemClock.elapsedRealtime()
                                    )
                                    if (reading.issue.isEmpty()) issues.remove(reading.channel)
                                    else issues[reading.channel] = reading.issue
                                }
                                dieselNext = timedDiesel.toMap()
                                dieselIssueNext = issues.toMap()
                            }
                            listOf<Any>(basic, timed.toMap(), advanced, details, dieselNext,
                                dieselIssueNext, fresh, polled, pollOk, restoreIssue, unreliableSignals.toSet(), refreshedAdapterVoltage ?: -1.0, atrvAttempted,
                                cycleSamples.toList(), responseTimes.toMap())
                        }
                        @Suppress("UNCHECKED_CAST")
                        values = batch[0] as Map<Int, Double>
                        @Suppress("UNCHECKED_CAST")
                        timedValues = batch[1] as Map<Int, TimedValue>
                        @Suppress("UNCHECKED_CAST")
                        signals = batch[2] as Map<String, Double>
                        @Suppress("UNCHECKED_CAST")
                        val unreliableSignals = batch[10] as Set<String>
                        val refreshedVoltage = batch[11] as Double
                        if (batch[12] as Boolean) adapterVoltageAt = SystemClock.elapsedRealtime()
                        if (refreshedVoltage >= 0.0) adapterVoltage = refreshedVoltage
                        val signalNow = SystemClock.elapsedRealtime()
                        signalTimed = signalTimed + signals.mapValues { (key, v) ->
                            TimedValue(v, signalNow, signalNow,
                                if (key in unreliableSignals) ValueQuality.INVALID else ValueQuality.FRESH)
                        }
                        @Suppress("UNCHECKED_CAST")
                        val cycleSamples = batch[13] as List<TimedSample>
                        @Suppress("UNCHECKED_CAST")
                        val responseTimes = batch[14] as Map<String, Long>
                        diagnosticSamples = (diagnosticSamples + cycleSamples).takeLast(6000)
                        val boostError = Diagnostics.sustainedError(diagnosticSamples, "0170_cmd_kpa", "0187_map_a_kpa", 20.0, minPedalPercent = 20.0)
                        val railError = Diagnostics.sustainedError(diagnosticSamples, "016D_cmd_kpa", "016D_act_kpa", 20000.0, minPedalPercent = 20.0)
                        val idleStats = Diagnostics.warmIdleStats(diagnosticSamples)
                        val dpfCurve = Diagnostics.dpfCurve(diagnosticSamples)
                        diagnosticSummary = buildString {
                            append("Turbo/MAP interpolato: ${boostError.interpolatedSamples} campioni, scarto medio ${boostError.meanError?.fmt(1) ?: "n/d"} kPa, peggiore ${boostError.worstError?.fmt(1) ?: "n/d"} kPa, sotto −20 kPa per max ${boostError.longestBelowThresholdMs} ms consecutivi. ")
                            append("Rail interpolato: scarto medio ${railError.meanError?.div(100)?.fmt(1) ?: "n/d"} bar, peggiore ${railError.worstError?.div(100)?.fmt(1) ?: "n/d"} bar, sotto −200 bar per max ${railError.longestBelowThresholdMs} ms. ")
                            idleStats["0166_maf_gps"]?.let { append("Minimo caldo MAF mediana ${it.median?.fmt(2)} g/s (p10 ${it.p10?.fmt(2)}, p90 ${it.p90?.fmt(2)}, n=${it.count}). ") }
                            if (dpfCurve.isNotEmpty()) append("Curva Δp DPF/MAF: " + dpfCurve.joinToString("; ") {
                                "${it.mafBinGps} g/s→${it.deltaMedianKpa.fmt(2)} kPa (n=${it.count}, EGT ${it.egtMedianC?.fmt(0) ?: "n/d"}°C)"
                            })
                        }
                        @Suppress("UNCHECKED_CAST")
                        detail = batch[3] as Map<Int, String>
                        @Suppress("UNCHECKED_CAST")
                        dieselTimed = batch[4] as Map<Diesel, TimedValue>
                        @Suppress("UNCHECKED_CAST")
                        dieselIssues = batch[5] as Map<Diesel, String>
                        @Suppress("UNCHECKED_CAST")
                        dieselFresh = batch[6] as Map<Diesel, Double>
                        dieselPollOk = batch[8] as Boolean
                        val now = SystemClock.elapsedRealtime()
                        AppSessionLog.log("decoded_snapshot", mapOf(
                            "source" to source, "cycle" to cycle,
                            "values" to values.mapKeys { Obd.command(it.key) },
                            "signals" to signals,
                            "diesel_fresh" to dieselFresh.mapKeys { it.key.name },
                            "diesel_issues" to dieselIssues.mapKeys { it.key.name },
                            "diesel_poll_ok" to dieselPollOk,
                            "period_ms" to period, "adapter_voltage" to adapterVoltage,
                            "adapter_voltage_age_ms" to if (adapterVoltageAt > 0) now - adapterVoltageAt else null,
                            "quality" to timedValues.mapKeys { Obd.command(it.key) }.mapValues { it.value.effectiveQuality(now).name },
                            "age_ms" to timedValues.mapKeys { Obd.command(it.key) }.mapValues { it.value.ageMs(now) },
                            "signal_quality" to signalTimed.mapValues { it.value.effectiveQuality(now).name },
                            "signal_age_ms" to signalTimed.mapValues { it.value.ageMs(now) },
                            "unreliable_signals" to unreliableSignals.toList(),
                            "profile" to if (fast) "diagnostic_fast" else "full",
                            "response_elapsed_ms" to responseTimes,
                            "diagnostic_summary" to diagnosticSummary
                        ))
                        observations = stats.toMap()
                        benchmark = measured
                        dieselFreshTick = if (batch[7] as Boolean) now else 0L
                        val restoreIssue = batch[9] as String
                        if (restoreIssue.isNotEmpty()) throw IllegalStateException(restoreIssue)
                        if (tick != 0L) period = now - tick
                        tick = now
                        delay(if (elm == null) 1000L else plan.delayMs)
                    }
                } catch (e: Exception) {
                    if (isActive) {
                        AppSessionLog.log("live_error", mapOf("error" to (e.message ?: "Connessione interrotta")))
                        stop(e.message ?: "Connessione interrotta")
                    }
                } finally { elm?.close() }
            }
            session?.start()
        }
        fun requestExport(force: Boolean = false) {
            val logger = AppSessionLog.current()
            if (!force && logger != null && !logger.hasNewDataSinceExport()) {
                duplicateExportWarning = true
                AppSessionLog.log("export_duplicate_warning")
                return
            }
            when {
                logger != null -> {
                    pendingSessionExport = "current"
                    AppSessionLog.log("export_all_button", mapOf("target" to "current", "forced" to force))
                    allExporter.launch(SessionLogger.exportFileName(logger.startedUtcMs))
                }
                AppSessionLog.memoryFallback() != null -> {
                    val memory = AppSessionLog.memoryFallback()!!
                    pendingSessionExport = "memory"
                    AppSessionLog.log("export_all_button", mapOf("target" to "memory", "forced" to force))
                    allExporter.launch(SessionLogger.exportFileName(memory.startedUtcMs))
                }
                else -> showLogDetails = true
            }
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal = 10.dp)) {
            val sessionLogger = AppSessionLog.current()
            val memoryLogger = if (sessionLogger == null) AppSessionLog.memoryFallback() else null
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Sky-D Cockpit v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                    Text(when {
                        sessionLogger != null -> "Log attivo · ${sessionLogger.durationMs() / 60000}:${((sessionLogger.durationMs() / 1000) % 60).toString().padStart(2, '0')} · codice ${BuildConfig.VERSION_CODE}"
                        memoryLogger != null -> "Log in memoria · codice ${BuildConfig.VERSION_CODE}"
                        else -> "Log non disponibile · codice ${BuildConfig.VERSION_CODE}"
                    }, color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Button(onClick = { requestExport() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Text("⇪ Esporta") }
                OutlinedButton(onClick = { showLogDetails = !showLogDetails },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(if (showLogDetails) "Log ▴" else "Log ▾")
                }
            }
            if (sessionExportMessage.isNotEmpty()) Text(sessionExportMessage, color = muted,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
            if (showLogDetails) {
                if (sessionLogger != null) {
                    val summary = remember(sessionLogTick) { sessionLogger.summary() }
                    val durationSec = sessionLogger.durationMs() / 1000
                    LabCard {
                        Text("Dettagli log sessione", style = MaterialTheme.typography.titleMedium)
                        Text("Build ${BuildConfig.BUILD_NUMBER} · ${BuildConfig.COMMIT} · codice ${BuildConfig.VERSION_CODE}",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        Text("Durata ${durationSec / 60}:${(durationSec % 60).toString().padStart(2, '0')} · ${summary.eventCount} eventi · ${summary.bytes / 1024} KB · ${AppSessionLog.sessionCount()} sessioni (${AppSessionLog.totalBytes() / 1024} KB)",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            pendingSessionExport = "current"
                            AppSessionLog.log("export_all_button", mapOf("target" to "current", "from" to "details"))
                            allExporter.launch(SessionLogger.exportFileName(sessionLogger.startedUtcMs))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Esporta tutto per Giacomina") }
                        if (AppSessionLog.previousDirectory() != null) {
                            OutlinedButton(onClick = {
                                pendingSessionExport = "previous"
                                AppSessionLog.log("export_all_button", mapOf("target" to "previous"))
                                allExporter.launch("SkyD-Sessione-precedente.zip")
                            }, modifier = Modifier.fillMaxWidth()) { Text("Esporta ultima sessione precedente") }
                        }
                        TextButton(onClick = {
                            val deleted = AppSessionLog.deleteOld()
                            sessionExportMessage = if (deleted > 0) "Eliminate $deleted sessioni vecchie" else "Nessuna sessione vecchia da eliminare"
                        }) { Text("Cancella log vecchi") }
                        Text("ZIP con eventi, RAW, viaggio registrato o generato dagli snapshot ed ECU se presente. Niente GPS/VIN/MAC completo; il RAW contiene dati del veicolo.",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    LabCard {
                        Text("Log su file non disponibile", style = MaterialTheme.typography.titleMedium)
                        Text("L'app resta utilizzabile. Errore: ${AppSessionLog.startupError ?: "sconosciuto"}",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        if (memoryLogger != null) {
                            Text("Fallback in memoria: ${memoryLogger.eventCount()} eventi · ${memoryLogger.durationMs() / 1000} s",
                                color = muted, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                pendingSessionExport = "memory"
                                AppSessionLog.log("export_all_button", mapOf("target" to "memory", "from" to "details"))
                                allExporter.launch(SessionLogger.exportFileName(memoryLogger.startedUtcMs))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Esporta log in memoria") }
                        }
                    }
                }
            }
            Text(when (source) {
                "SIM" -> "SIMULAZIONE • dati sintetici"
                "OBD" -> "OBD  ·  sola lettura"
                else -> "CX-3   /   1.8 SKYACTIV-D   /   2018"
            }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            if (session != null) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text((if (focus) "Diagnostico rapido" else "Completo") + (if (period > 0) "  ·  $period ms/ciclo" else ""),
                    Modifier.weight(1f), color = muted, style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = { AppSessionLog.log("disconnect_button"); stop("Disconnesso") }) { Text("Disconnetti") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6 to "Guida", 0 to "Live", 5 to "ECU", 1 to "Motore", 2 to "Viaggi", 3 to "Diagnosi", 4 to "PID").forEach { (i, name) ->
                    FilterChip(selected = tab == i, onClick = { AppSessionLog.log("tab_changed", mapOf("from" to tab, "to" to i, "name" to name)); tab = i }, label = { Text(name) })
                }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(tab) { scroll.scrollTo(0) }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (tab == 0 || (session == null && tab in listOf(1, 4))) {
                    Text(status)
                }
                if (session == null && tab == 0) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        FilterChip(selected = !focus, onClick = { focus = false; AppSessionLog.log("live_profile_changed", mapOf("profile" to "full")) }, label = { Text("Completo") })
                        FilterChip(selected = focus, onClick = { focus = true; AppSessionLog.log("live_profile_changed", mapOf("profile" to "diagnostic_fast")) }, label = { Text("Diagnostico rapido") })
                        Button(onClick = {
                            AppSessionLog.log("bluetooth_button", mapOf("permission" to Elm.hasPermission(this@MainActivity)))
                            if (Elm.hasPermission(this@MainActivity)) refresh()
                            else permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("Bluetooth") }
                        OutlinedButton(onClick = { start(null) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("Simulatore") }
                    }
                    Text(if (focus) "Diagnostico rapido: 0170→0187→016D→010C→0149→010D→0105 ogni ciclo; altri PID a rotazione ridotta."
                        else "Completo: tutti i canali decodificabili, uno extra a rotazione.",
                        color = muted, style = MaterialTheme.typography.labelSmall)
                    devices.forEach { (name, device) ->
                        TextButton(onClick = { start(device) }) { Text(name) }
                    }
                }
                if (tab == 5) {
                    if (session == null) WorkshopPanel { scan ->
                        sessionScans = (sessionScans + scan).takeLast(12)
                        if (scan.rows.any { it.step.request == Inspection.DTC && it.reply.faults() != null }) guideDtcDone = true
                    }
                    else Text("Termina il viaggio e disconnetti Live per accedere alle letture ECU.")
                }
                if (tab == 6) {
                    val metrics = linkedMapOf<String, Double>()
                    values.forEach { (id, value) -> metrics[Obd.command(id)] = value }
                    signals.forEach { (key, value) -> metrics[key] = value }
                    signals["018B_regen_trigger_pct"]?.let { metrics["dpf_trigger_percent"] = it }
                    signals["018B_regen_trigger_raw_byte"]?.let { metrics["dpf_trigger_raw_byte"] = it }
                    val idle = Diagnostics.warmIdleStats(diagnosticSamples)
                    idle["010C"]?.median?.let { metrics["idle_rpm_median"] = it }
                    idle["0166_maf_gps"]?.let { st ->
                        st.median?.let { metrics["idle_maf_median_gps"] = it }
                        st.p10?.let { metrics["idle_maf_p10_gps"] = it }
                        st.p90?.let { metrics["idle_maf_p90_gps"] = it }
                    }
                    idle["016D_act_kpa"]?.median?.let { metrics["idle_rail_median_kpa"] = it }
                    idle["0187_map_a_kpa"]?.median?.let { metrics["idle_map_median_kpa"] = it }
                    idle["0169_act_pct"]?.median?.let { metrics["idle_egr_a_median_pct"] = it }
                    idle["0171_act_pct"]?.median?.let { metrics["idle_vgt_median_pct"] = it }
                    Diagnostics.dpfCurve(diagnosticSamples).forEach { point ->
                        metrics["dpf_delta_median_maf_${point.mafBinGps}_kpa"] = point.deltaMedianKpa
                    }
                    dieselTimed.forEach { (channel, timed) -> timed.value?.let { metrics["diesel_" + channel.name.lowercase()] = it } }
                    dieselTimed[Diesel.ODO]?.value?.let { metrics["pcm_odometer_km"] = it }
                    dieselTimed[Diesel.PM]?.value?.let { metrics["dpf_pm_acc_g_l"] = it }
                    dieselTimed[Diesel.PM_GEN]?.value?.let { metrics["dpf_pm_gen_g_l"] = it }
                    dieselTimed[Diesel.COUNT]?.value?.let { metrics["dpf_regen_count"] = it }
                    dieselTimed[Diesel.DISTANCE]?.value?.let { metrics["dpf_distance_since_regen_km"] = it }
                    sessionScans.lastOrNull()?.let { scan ->
                        scan.measure(Diesel.ODO).value?.let { metrics["pcm_odometer_km"] = it }
                        scan.measure(Diesel.PM).value?.let { metrics["dpf_pm_acc_g_l"] = it }
                        scan.measure(Diesel.PM_GEN).value?.let { metrics["dpf_pm_gen_g_l"] = it }
                        scan.measure(Diesel.COUNT).value?.let { metrics["dpf_regen_count"] = it }
                        scan.measure(Diesel.DISTANCE).value?.let { metrics["dpf_distance_since_regen_km"] = it }
                    }
                    val logger = AppSessionLog.current()
                    HealthPanel(
                        guideState = GuideState(
                            connected = source.isNotEmpty() || sessionScans.isNotEmpty(),
                            ecuDone = sessionScans.map { it.kind.name }.toSet(),
                            dtcDone = guideDtcDone,
                            liveStopped = source.isNotEmpty() && (values[0x0D] ?: -1.0) == 0.0,
                            tripRecorded = guideTripRecorded || guideTripActive,
                            baselineSaved = guideBaselineSaved,
                            exportedWithoutNewData = logger != null && !logger.hasNewDataSinceExport()
                        ),
                        currentMetrics = metrics,
                        scans = sessionScans,
                        source = source.ifBlank { sessionScans.lastOrNull()?.origin.orEmpty() },
                        exportFileName = logger?.let { SessionLogger.exportFileName(it.startedUtcMs) } ?: "SkyD-Sessione.zip",
                        onGoTab = { tab = it },
                        onExport = { requestExport() },
                        onBaselineSaved = { guideBaselineSaved = true }, diagnosticSummary = diagnosticSummary
                    )
                }
                Trips(values, signals, source, tick, sessionStamp, focus, tab == 2, dieselFresh, dieselFreshTick, dieselPollOk,
                    compactControl = tab == 0 && source.isNotEmpty(),
                    onTripState = { active, recorded ->
                        guideTripActive = active
                        if (recorded) guideTripRecorded = true
                    })
                if (tab == 0 && supported.isNotEmpty()) Dashboard(timedValues, supported, focus, source, period, benchmark, adapterVoltage, dieselTimed, dieselIssues, signalTimed, detail)
                if (session == null && (tab == 1 || tab == 4)) Text("Seleziona Bluetooth o Simulatore in Live.")
                if (tab == 1 && supported.isNotEmpty()) EnginePanel(supported, values, signals, detail, focus)
                if (tab == 4 && supported.isNotEmpty()) {
                    val filtered = PidCatalog.filter(supported, category)
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }) { Text("$category • ${filtered.size}/${supported.size}") }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            PidCatalog.categories(supported).forEach { item ->
                                DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryMenu = false; AppSessionLog.log("pid_category_changed", mapOf("category" to item)) })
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
                        Text(when {
                            id in detail -> detail.getValue(id)
                            id in Powertrain.rawOnly -> detail[id] ?: "RAW · layout non decodificato"
                            id in Powertrain.groups -> detail[id] ?: "Canali raggruppati in dashboard/Motore"
                            metric == null -> "RAW • decoder non disponibile"
                            value == null -> "Nessun dato in questo ciclo"
                            else -> "${value.fmt(2)} ${metric.second}"
                        }, style = MaterialTheme.typography.bodyMedium)
                        Text(o?.let { "${it.status} • ${it.replies}/${it.attempts} risposte • ${it.latencyMs} ms\n${it.raw}" } ?: "In attesa", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                }
                if (tab == 3) {
                    if (session == null) ScannerPanel()
                    else Text("Disconnettiti per analizzare il testo di Car Scanner.", color = muted)
                    if (benchmarkSource.isNotEmpty()) LabCard {
                        Text("Comunicazione $benchmarkSource  ·  Mode 01")
                        Text("${benchmark.attempts} richieste  ·  ${benchmark.noData} NO DATA  ·  ${benchmark.errors} errori")
                        Text("Tempo medio per richiesta  ·  ${benchmark.meanMs.fmt()} ms", color = muted)
                    }
                    if (session == null && logs.isNotEmpty()) {
                        LabCard {
                            Text("Archivio RAW  ·  ${logs.size} sessioni")
                            Box {
                                OutlinedButton(onClick = { logMenu = true }) { Text(rawFile?.name ?: "Scegli sessione") }
                                DropdownMenu(expanded = logMenu, onDismissRequest = { logMenu = false }) {
                                    logs.forEach { log ->
                                        DropdownMenuItem(text = { Text(log.name) }, onClick = {
                                            rawFile = log
                                            logMenu = false
                                            exportMessage = ""
                                        })
                                    }
                                }
                            }
                            Button(onClick = { rawFile?.let { AppSessionLog.log("export_single_requested", mapOf("kind" to "raw", "file_name" to it.name)); pendingLog = it.name; exporter.launch(it.name) } }) { Text("Esporta RAW JSONL") }
                            Text("Può includere dati diagnostici identificativi. Limite 20 MB per sessione.",
                                color = muted, style = MaterialTheme.typography.bodySmall)
                            if (exportMessage.isNotEmpty()) Text(exportMessage)
                        }
                    }
                    Text("DTC standard  ·  03 / 07 / 0A", style = MaterialTheme.typography.titleMedium)
                    Button(enabled = source.isNotEmpty() && !request, onClick = {
                        AppSessionLog.log("dtc_button")
                        dtc = "Lettura in corso…"
                        request = true
                    }) { Text("Leggi codici DTC") }
                    if (dtc.isNotEmpty()) Text(dtc)
                }
                if (tab == 4 && supported.isNotEmpty()) Text("PID 01 • " + supported.sorted().joinToString(" ") { "%02X".format(it) })
                if (duplicateExportWarning) {
                    AlertDialog(
                        onDismissRequest = { duplicateExportWarning = false },
                        title = { Text("ZIP già esportato") },
                        text = { Text("Non risultano nuovi dati rilevanti dall'ultimo export. Un altro ZIP sarebbe quasi identico. Vuoi esportarlo comunque?") },
                        confirmButton = {
                            Button(onClick = { duplicateExportWarning = false; requestExport(force = true) }) { Text("Esporta comunque") }
                        },
                        dismissButton = {
                            TextButton(onClick = { duplicateExportWarning = false }) { Text("Annulla") }
                        }
                    )
                }
            }
        }
    }
}
