package com.mazdaobdlab

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal fun snapshotFromCurrent(
    label: String, condition: String, notes: String, source: String,
    metrics: Map<String, Double>, scans: List<Scan>
): BaselineSnapshot {
    val modules = linkedMapOf<String, String>()
    val dtc = linkedMapOf<String, List<String>>()
    scans.forEach { scan ->
        scan.rows.groupBy { it.step.station }.forEach { (station, rows) ->
            val key = "${station.bus} ${station.nameIt} ${station.tx}→${station.rx}"
            val sw = rows.firstOrNull { it.step.request == Inspection.SOFTWARE }?.reply?.software()
            val boot = rows.firstOrNull { it.step.request == Inspection.BOOT }?.reply?.software()
            val part = rows.firstOrNull { it.step.request == Inspection.PART }?.reply?.software()
            modules[key] = listOfNotNull(
                sw?.let { "SW $it" }, boot?.let { "Boot $it" }, part?.let { "Ricambio $it" }
            ).joinToString(" · ").ifEmpty { "nessuna identificazione leggibile" }
            rows.firstOrNull { it.step.request == Inspection.DTC }?.reply?.faults()?.let { faults ->
                dtc[key] = faults.map { "${it.code} (${it.message})" }
            }
        }
    }
    val now = System.currentTimeMillis()
    return BaselineSnapshot(
        id = "baseline-$now", label = label.ifBlank { "Baseline ${stamp(now)}" },
        createdUtcMs = now, odometerKm = metrics["pcm_odometer_km"],
        condition = condition, notes = notes, source = source.ifBlank { "manuale" },
        metrics = metrics, modules = modules, dtc = dtc,
        rawScans = scans.map { it.json() }
    )
}

@Composable
internal fun HealthPanel(
    guideState: GuideState,
    currentMetrics: Map<String, Double>,
    scans: List<Scan>,
    source: String,
    exportFileName: String,
    onGoTab: (Int) -> Unit,
    onExport: () -> Unit,
    onBaselineSaved: () -> Unit,
    diagnosticSummary: String = "",
    procedure: GuideProcedure = GuideProcedure.BASELINE,
    procedureChosen: Boolean = false,
    onProcedureChanged: (GuideProcedure) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { BaselineStore(File(context.noBackupFilesDir, "baselines")) }
    var baselines by remember { mutableStateOf(emptyList<BaselineSnapshot>()) }
    var selectedId by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("Dopo tagliando/meccanico") }
    var condition by rememberSaveable { mutableStateOf("Caldo, veicolo fermo") }
    var notes by rememberSaveable { mutableStateOf("") }
    var threshold by rememberSaveable { mutableDoubleStateOf(20.0) }
    var message by remember { mutableStateOf("") }
    var fuelEvents by remember { mutableStateOf(emptyList<FuelFilterEvent>()) }
    var fuelKm by rememberSaveable { mutableStateOf("") }
    var water by rememberSaveable { mutableStateOf("Non controllata") }
    var filterReplaced by rememberSaveable { mutableStateOf(false) }
    var fuelNotes by rememberSaveable { mutableStateOf("") }
    var pendingExport by rememberSaveable { mutableStateOf("") }

    suspend fun refresh() {
        val loaded = withContext(Dispatchers.IO) { store.list() to store.fuelEvents() }
        baselines = loaded.first
        fuelEvents = loaded.second
        val persisted = store.selectedId()
        selectedId = when {
            baselines.any { it.id == persisted } -> persisted
            baselines.any { it.id == selectedId } -> selectedId
            else -> baselines.firstOrNull()?.id.orEmpty()
        }
    }
    LaunchedEffect(Unit) { refresh() }

    val exportBaseline = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        val snapshot = baselines.firstOrNull { it.id == pendingExport }
        if (uri != null && snapshot != null) scope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out ->
                        ZipOutputStream(out.buffered()).use { zip ->
                            zip.putNextEntry(java.util.zip.ZipEntry("baseline.json"))
                            zip.write(snapshot.json().toString(2).toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                            zip.putNextEntry(java.util.zip.ZipEntry("filtro-gasolio.json"))
                            zip.write(org.json.JSONArray(store.fuelEvents().map { it.json() }).toString(2).toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                        }
                    }
                    "Baseline esportata in ZIP (JSON + storico filtro). Niente GPS/VIN."
                }.getOrDefault("Esportazione baseline non riuscita")
            }
        }
    }
    val importBaseline = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            message = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
                    require(bytes.size <= 3_000_000) { "File troppo grande" }
                    val text = if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                        var found: String? = null
                        ZipInputStream(bytes.inputStream()).use { zip ->
                            var entry = zip.nextEntry
                            while (entry != null) {
                                if (entry.name.endsWith("baseline.json")) found = zip.readBytes().toString(Charsets.UTF_8)
                                entry = zip.nextEntry
                            }
                        }
                        requireNotNull(found) { "baseline.json assente nello ZIP" }
                    } else bytes.toString(Charsets.UTF_8)
                    val snapshot = BaselineSnapshot.parse(text)
                    val file = store.save(snapshot)
                    store.select(snapshot.id)
                    AppSessionLog.attach("baseline", file, "Baseline ${snapshot.label}", "imported_selected")
                    snapshot
                }.fold(
                    onSuccess = { "Baseline importata: ${it.label}" },
                    onFailure = { "Import non riuscito: ${it.message ?: "formato non valido"}" }
                )
            }
            refresh()
        }
    }

    LabCard {
        Text("Cosa devo fare?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Scegli una procedura. Alla fine invia a Giacomina solo lo ZIP indicato: non servono log separati.", color = muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GuideProcedure.entries.forEach { item ->
                FilterChip(procedure == item, {
                    onProcedureChanged(item)
                    AppSessionLog.log("guide_procedure_changed", mapOf("procedure" to item.name))
                }, { Text(item.title) })
            }
        }
        if (!procedureChosen) Text("Scegli esplicitamente A, B o C: l’export avviserà se mancano passaggi.", color = amber, fontWeight = FontWeight.Bold)
        val missing = GuideLogic.missingBeforeExport(procedure, guideState)
        Text(if (missing.isEmpty()) "Stato procedura: pronta per l’unico ZIP finale."
            else "Stato procedura: mancano ${missing.size} passaggi prima dell’unico ZIP finale.",
            color = if (missing.isEmpty()) aqua else amber, fontWeight = FontWeight.Bold)
        GuideLogic.steps(procedure, guideState).forEach { step ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (step.done) "✓" else "○", color = if (step.done) aqua else amber)
                Text(step.label, Modifier.weight(1f))
                if (!step.done) TextButton(onClick = {
                    when (step.action) {
                        "live" -> onGoTab(0)
                        "ecu" -> onGoTab(5)
                        "baseline" -> message = "Compila etichetta/condizioni qui sotto e premi Salva baseline."
                        "export" -> onExport()
                    }
                }) { Text("Vai") }
            }
        }
        if (GuideLogic.complete(procedure, guideState)) {
            Text("Procedura completa. Invia a Giacomina solo questo ZIP: $exportFileName", color = aqua, fontWeight = FontWeight.Bold)
        } else {
            Text("Non esportare ancora se puoi completare i passaggi mancanti. Alla fine invia solo: $exportFileName", color = ice)
        }
        if (guideState.exportedWithoutNewData) {
            Text("Già esportato senza nuovi dati rilevanti: un altro ZIP sarebbe quasi identico.", color = amber)
        }
        Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("⇪ Esporta unico ZIP per Giacomina") }
    }

    LabCard {
        Text("Baseline · riferimento auto sana", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Dopo meccanico/tagliando, a veicolo fermo: ECU Tutte + Live, poi salva qui. Conserverà metriche, moduli, DTC e RAW ECU. Confronto prudente, non diagnosi.", color = muted)
        OutlinedTextField(label, { label = it.take(120) }, label = { Text("Etichetta") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Freddo, veicolo fermo", "Caldo, veicolo fermo", "Dopo viaggio", "Dopo meccanico/tagliando").forEach {
                FilterChip(condition == it, { condition = it }, { Text(it) })
            }
        }
        OutlinedTextField(notes, { notes = it.take(1000) }, label = { Text("Note (lavori fatti, sintomi, carburante…)") }, modifier = Modifier.fillMaxWidth())
        Text("Dati pronti ora: ${currentMetrics.size} metriche · ${scans.size} letture ECU in sessione · sorgente ${source.ifBlank { "nessuna" }}", color = ice)
        if (diagnosticSummary.isNotBlank()) Text("Diagnostica sessione: $diagnosticSummary", color = ice, style = MaterialTheme.typography.bodySmall)
        if (scans.any { scan -> scan.rows.any { row -> row.step.station == Station.ENGINE &&
            row.reply.faults()?.any { f -> f.code.startsWith("P1140:") } == true } })
            Text("⚠ P1140 rilevato: acqua nel filtro/separatore gasolio. Registra DTC, spia e ml scaricati; non cancellare prima.", color = amber, fontWeight = FontWeight.Bold)
        Button(onClick = {
            scope.launch {
                val snapshot = snapshotFromCurrent(label, condition, notes, source, currentMetrics, scans)
                val file = withContext(Dispatchers.IO) { store.save(snapshot).also { store.select(snapshot.id) } }
                AppSessionLog.attach("baseline", file, "Baseline ${snapshot.label}", "saved_current_session")
                AppSessionLog.log("baseline_saved", mapOf("label" to snapshot.label, "metrics" to snapshot.metrics.size,
                    "modules" to snapshot.modules.size, "source" to snapshot.source))
                selectedId = snapshot.id
                onBaselineSaved()
                refresh()
                message = "Baseline salvata: ${snapshot.label}. Sarà inclusa nel prossimo ZIP unico."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Salva baseline attuale") }
        OutlinedButton(onClick = {
            scope.launch {
                val snapshot = BaselineSnapshot.initial141()
                val file = withContext(Dispatchers.IO) { store.save(snapshot).also { store.select(snapshot.id) } }
                AppSessionLog.attach("baseline", file, snapshot.label, "initial_reference_saved")
                selectedId = snapshot.id
                onBaselineSaved()
                refresh()
                message = "Riferimento iniziale dai log 1.4.1 salvato. Non sostituisce la baseline dopo meccanico."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Usa riferimento iniziale 29/12/2026 (log 1.4.1)") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { importBaseline.launch(arrayOf("application/zip", "application/json", "*/*")) }) { Text("Importa JSON/ZIP") }
            OutlinedButton(enabled = selectedId.isNotEmpty(), onClick = {
                pendingExport = selectedId
                exportBaseline.launch("SkyD-Baseline-$selectedId.zip")
            }) { Text("Esporta baseline") }
        }
        if (baselines.isEmpty()) Text("Nessuna baseline salvata.", color = amber)
        baselines.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selectedId == item.id, {
                    selectedId = item.id
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { store.select(item.id); store.fileFor(item) }
                        AppSessionLog.attach("baseline", file, "Baseline ${item.label}", "selected_auto")
                        AppSessionLog.log("baseline_selected", mapOf("label" to item.label, "baseline_id" to item.id))
                        message = "Baseline selezionata e allegata automaticamente allo ZIP: ${item.label}"
                    }
                }, { Text(item.label) })
            }
            Text("${stamp(item.createdUtcMs)} · ${item.condition} · ${item.odometerKm?.let { "%.0f km".format(it) } ?: "km n/d"} · ${item.metrics.size} metriche · ${item.modules.size} moduli",
                color = muted, style = MaterialTheme.typography.bodySmall)
        }
        val selected = baselines.firstOrNull { it.id == selectedId }
        if (selected != null) {
            Text("Confronto con dati attuali · soglia avviso", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10.0, 20.0, 30.0).forEach { value ->
                    FilterChip(threshold == value, { threshold = value }, { Text("${value.toInt()}%") })
                }
            }
            Diagnostics.conditionWarnings(selected, condition, currentMetrics).forEach {
                Text("Confrontabilità: $it", color = amber, style = MaterialTheme.typography.bodySmall)
            }
            val current = snapshotFromCurrent("Attuale", condition, "", source, currentMetrics, scans)
            val diffs = BaselineCompare.compare(selected, current, threshold)
                .filter { it.before != null && it.after != null }
            if (diffs.isEmpty()) Text("Servono metriche attuali: collega Live/ECU e torna qui.", color = amber)
            diffs.take(40).forEach { diff ->
                Text("${diff.key}: ${diff.before?.fmt(3)} → ${diff.after?.fmt(3)}" +
                    (diff.percent?.let { " (${if (it >= 0) "+" else ""}${it.fmt(1)}%)" } ?: "") +
                    if (diff.warning) "  ⚠ oltre soglia" else "",
                    color = if (diff.warning) amber else ice, style = MaterialTheme.typography.bodySmall)
            }
            BaselineCompare.dtcChanges(selected, current).forEach { Text(it, color = amber) }
            Text("⚠ significa solo “cambiato oltre soglia”, non guasto certo: condizioni, temperatura, rigenerazione e stile di guida influenzano i valori.", color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }

    LabCard {
        Text("Acqua nel filtro gasolio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Stato acqua OBD: non disponibile — DID sedimentor switch non verificato. Il filtro ha un galleggiante on/off (sedimentor switch), non un livello percentuale: se l’acqua separata raggiunge la soglia, la PCM registra P1140:00 e accende la spia chiave inglese; la spia motore normalmente resta spenta. Nessun PID/DID inventato viene interrogato.", color = amber)
        Text("La chiave inglese da sola può indicare manutenzione/olio: serve DTC P1140:00 in lettura PCM (scheda ECU → Motore PCM/Tutte) oppure scarico campione. Non cancellare P1140 prima di averlo registrato. Segnali da annotare: chiave fissa/lampeggiante, avviamento lungo, vuoti/strattoni, calo potenza, spegnimenti, fumo bianco. Filtro sotto l’auto vicino al serbatoio: scarico solo con auto in piano, motore spento/freddo, contenitore trasparente graduato, tappo inferiore richiuso a mano ben serrato, controllo perdite; mai solo cric, non aprire linee ad alta pressione, smaltire come rifiuto speciale. Nel dubbio meccanico.", color = muted)
        Text("Un po’ d’acqua al tagliando può essere normale: è il lavoro del separatore. Filtro spesso pieno, spia che ritorna presto o quantità elevata non vanno ignorati. Fai registrare ml di acqua libera, km/mesi dall’ultimo scarico, aspetto (strato sotto il gasolio, lattiginoso, sedimenti/melma), connettore/galleggiante, stato serbatoio e distributore. Cause da cercare: condensa da serbatoio spesso basso, gasolio contaminato, acqua nel serbatoio, guarnizione tappo/sfiato, galleggiante bloccato o corto a massa. Se nessuna acqua ma P1140 resta: sospettare galleggiante/connettore/cablaggio, poi PCM.", color = ice)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Non controllata", "Nessuna acqua", "Poca acqua", "Molto acqua / filtro pieno").forEach {
                FilterChip(water == it, { water = it }, { Text(it) })
            }
        }
        OutlinedTextField(fuelKm, { fuelKm = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) },
            label = { Text("Km odometro") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row {
            Checkbox(filterReplaced, { filterReplaced = it })
            Text("Filtro sostituito", Modifier.padding(vertical = 12.dp))
        }
        OutlinedTextField(fuelNotes, { fuelNotes = it.take(500) },
            label = { Text("Note: ml acqua, spia, P1140, distributore, sintomi") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            scope.launch {
                val event = FuelFilterEvent(
                    System.currentTimeMillis(), fuelKm.replace(',', '.').toDoubleOrNull(),
                    water, filterReplaced, fuelNotes
                )
                fuelEvents = withContext(Dispatchers.IO) { store.addFuelEvent(event) }
                AppSessionLog.log("fuel_filter_event", mapOf("water_found" to water,
                    "filter_replaced" to filterReplaced, "odometer_km" to event.odometerKm, "notes" to fuelNotes))
                message = "Evento filtro gasolio registrato nello storico locale e nel log sessione."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Registra controllo filtro") }
        fuelEvents.take(10).forEach { event ->
            Text("${stamp(event.utcMs)} · ${event.odometerKm?.let { "%.0f km".format(it) } ?: "km n/d"} · ${event.waterFound}" +
                if (event.filterReplaced) " · filtro sostituito" else "" +
                if (event.notes.isNotBlank()) "\n${event.notes}" else "",
                color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (message.isNotEmpty()) Text(message, color = aqua)
}
