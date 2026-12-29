package com.mazdaobdlab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun MazdaResults(scan: Scan, files: List<File>, editable: Boolean, saveKm: suspend (Int?) -> Unit) {
    val scope = rememberCoroutineScope()
    val pcm = scan.measure(Diesel.ODO)
    val measurements = Diesel.entries.map { scan.measure(it) }
    var input by remember(scan.dashKm) { mutableStateOf(scan.dashKm?.toString().orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    val entered = input.toIntOrNull()
    val delta = if (entered != null) pcm.value?.minus(entered) else null
    val changed = entered != scan.dashKm
    LabCard {
        Text("Odometro · ${scan.origin}", style = MaterialTheme.typography.titleMedium)
        Text("${pcm.value.fmt(0)} km", color = aqua, style = MaterialTheme.typography.headlineMedium)
        Text("PCM 7E0 → 7E8   /   22DD01", color = ice, style = MaterialTheme.typography.bodySmall)
        if (pcm.value == null) Text(pcm.issue, color = amber)
        if (scan.origin == "SIM") Text("Prova con ${pcm.value.fmt(0)} km nel campo del quadro.", color = muted)
        OutlinedTextField(value = input, onValueChange = { s ->
            if (s.length <= 7 && s.all { it in '0'..'9' }) { input = s; error = false }
        }, label = { Text("Km sul quadro al momento della lettura") },
            modifier = Modifier.fillMaxWidth(), enabled = !saving && editable, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        if (delta != null) Text("PCM − quadro   ${delta.fmt(0)} km", color = if (delta == 0.0) aqua else amber)
        if (changed || saving) {
            Button(onClick = {
                AppSessionLog.log("dash_odometer_save_requested", mapOf("dash_km" to entered, "pcm_km" to pcm.value))
                saving = true
                scope.launch {
                    try {
                        saveKm(entered)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) { error = true }
                    finally { saving = false }
                }
            }, enabled = editable && !saving) {
                Text(if (entered == null) "Rimuovi riferimento" else "Salva nel registro locale")
            }
            if (error) Text("Salvataggio non riuscito", color = amber)
        } else if (scan.dashKm != null) Text("Riferimento salvato anche nel JSON.", color = muted)
        Text("Il confronto è locale. Nessuna modifica al contachilometri.", color = muted,
            style = MaterialTheme.typography.bodySmall)
    }
    LabCard {
        Text("DPF e contatori · ${scan.origin}", style = MaterialTheme.typography.titleMedium)
        Text("${measurements.count { it.value != null }} / ${measurements.size} valori leggibili, incluso l’odometro.",
            color = ice)
        Text("Parametri sperimentali. Confronta le misure con uno strumento di riferimento.", color = amber,
            style = MaterialTheme.typography.bodySmall)
        for (m in measurements.drop(1)) {
            HorizontalDivider()
            Text(m.channel.label, style = MaterialTheme.typography.bodyMedium)
            if (m.value != null) Text(m.value.fmt(m.channel.digits) + " " + m.channel.unit, color = aqua,
                style = MaterialTheme.typography.titleMedium)
            else Text(m.issue, color = amber, style = MaterialTheme.typography.bodySmall)
        }
        Text("Il bit può tornare a zero in sosta. Da solo non documenta la fine o l’interruzione di una rigenerazione. OIL_DIL_CNT è un contatore sperimentale, senza conversione in percentuale.",
            color = muted, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { show = !show; AppSessionLog.log("ecu_raw_toggle", mapOf("shown" to show)) }) { Text(if (show) "Nascondi risposte" else "Mostra richieste e risposte RAW") }
        if (show) for (row in scan.rows) {
            Text("${row.step.request}   ·   ${row.ms} ms\n${row.raw.take(180)}",
                color = ice, style = MaterialTheme.typography.bodySmall)
        }
        Text("Fonti · SKYACTIV-D di ykt.sakura.ne.jp e tabelle adattate da OBDb Mazda (CC BY-SA 4.0). Dettagli in docs/SKYACTIV.md.",
            style = MaterialTheme.typography.labelSmall, color = muted)
    }
    if (!changed && !saving && scan.dashKm != null && scan.note.isEmpty()) PriorReading(scan, files)
}

@Composable
private fun PriorReading(scan: Scan, files: List<File>) {
    val earlier = remember(scan.time, files) {
        files.filter { it.name.endsWith("-MAZDA-${scan.origin}.json") &&
            (it.name.substringBefore('-').toLongOrNull() ?: Long.MAX_VALUE) < scan.time }
    }
    val scope = rememberCoroutineScope()
    var choose by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf<Scan?>(null) }
    var err by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LabCard {
        Text("Intervallo di rigenerazione · ${scan.origin}", style = MaterialTheme.typography.titleMedium)
        Text("Seleziona una lettura precedente della stessa auto. Entrambe devono avere i km del quadro salvati e scarto entro 1 km.", color = muted)
        if (earlier.isEmpty()) Text("Nessuna lettura precedente per questa origine.")
        else Box {
            OutlinedButton(onClick = { choose = true }, enabled = !busy) { Text("Confronta con…") }
            DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                for (file in earlier) DropdownMenuItem(text = {
                    Text(stamp(file.name.substringBefore('-').toLong()))
                }, onClick = {
                    choose = false
                    busy = true
                    old = null
                    scope.launch {
                        old = withContext(Dispatchers.IO) { runCatching { readScan(file.readText()) }.getOrNull() }
                        err = old == null
                        busy = false
                    }
                })
            }
        }
        if (err) Text("Lettura non disponibile", color = amber)
        old?.let { before ->
            Text(stamp(before.time) + "   ·   quadro ${before.dashKm?.toString() ?: "—"} km")
            val diff = compareDiesel(before, scan)
            if (diff == null) Text("Dati incompleti, km incoerenti o nessun avanzamento.", color = amber)
            else {
                Text("Percorsi ${diff.km.fmt(0)} km   ·   Δ contatore ${diff.counts?.toString() ?: "—"}")
                if (diff.interval != null) Text("Intervallo stimato   ${diff.interval.fmt()} km", color = aqua)
                else Text("Stima assente. Servono un solo incremento, distanze coerenti e indicatore a zero nelle due letture.", color = muted)
            }
        }
    }
}
