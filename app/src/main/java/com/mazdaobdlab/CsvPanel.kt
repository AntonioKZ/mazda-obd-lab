package com.mazdaobdlab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
internal fun CsvPanel(scan: Scan?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var series by remember { mutableStateOf(emptyList<ExternalSeries>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var compare by remember(scan?.time, series) { mutableStateOf(false) }
    val opener = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            series = emptyList()
            compare = false
            busy = true
            message = ""
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val input = requireNotNull(context.contentResolver.openInputStream(uri))
                        DieselCsv.parse(input.limitedText(DieselCsv.LIMIT))
                    }.getOrNull()
                }
                busy = false
                series = result.orEmpty()
                AppSessionLog.log("external_csv_opened", mapOf("series" to series.size,
                    "names" to series.map { it.name }, "file_path_included" to false))
                message = when {
                    result == null -> "CSV non leggibile. Verifica intestazioni, separatore, unità e dimensioni."
                    result.isEmpty() -> "Nessun parametro riconosciuto con valore e unità validi."
                    else -> ""
                }
            }
        }
    }
    LabCard {
        Text("Misure esterne · CSV", style = MaterialTheme.typography.titleMedium)
        Text("Ceneri, diluizione olio, interruzioni e correzioni iniettori richiedono dati esterni. Apri un CSV UTF-8 con unità, fino a 4 milioni di caratteri.",
            color = muted, style = MaterialTheme.typography.bodySmall)
        if (series.isEmpty()) {
            Text("Esempi di colonne  ·  DPF_ASH(g), OIL_DIL(%), INJ_CMP_1(mg/str). Anche PID, VALUE, UNITS.",
                style = MaterialTheme.typography.bodySmall, color = ice)
            OutlinedButton(enabled = !busy, onClick = { AppSessionLog.log("external_csv_picker"); opener.launch(arrayOf("*/*")) }) {
                Text(if (busy) "Apertura…" else "Apri CSV di riferimento")
            }
            if (message.isNotEmpty()) Text(message, color = amber)
        } else {
            Text("FILE ESTERNO  ·  ${series.size} serie valide. Ultimo valore in ordine di riga. I campioni mancanti e le colonne non riconosciute sono esclusi.",
                color = ice, style = MaterialTheme.typography.bodySmall)
            if (scan?.origin == "OBD" && series.any { it.channel?.unit == it.unit }) {
                Row {
                    Checkbox(checked = compare, onCheckedChange = { compare = it; AppSessionLog.log("external_csv_compare_toggle", mapOf("enabled" to it)) })
                    Text("Stessa auto e stessa condizione di misura", Modifier.padding(vertical = 12.dp))
                }
            }
            for (s in series) {
                val digits = if (s.unit == "eventi") 0 else 3
                HorizontalDivider()
                Text(s.name)
                Text("${s.last.fmt(digits)} ${s.unit}   ·   ${s.samples} campioni", color = aqua)
                if (s.samples > 1) Text("Min ${s.low.fmt(digits)}   /   Max ${s.high.fmt(digits)} ${s.unit}",
                    style = MaterialTheme.typography.bodySmall, color = muted)
                if (compare && scan?.origin == "OBD" && s.channel != null && s.channel.unit == s.unit) {
                    scan.measure(s.channel).value?.let { value ->
                        Text("PCM − CSV    ${(value - s.last).fmt(digits)} ${s.unit}", color = ice)
                    }
                }
            }
            Text("Confronto manuale senza allineamento temporale. Il file rimane fuori dall’archivio ECU.",
                color = muted, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { series = emptyList(); AppSessionLog.log("external_csv_closed") }) { Text("Chiudi CSV") }
        }
    }
}
