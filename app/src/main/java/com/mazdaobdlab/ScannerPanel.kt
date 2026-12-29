package com.mazdaobdlab

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
internal fun ScannerPanel() {
    var pasted by remember { mutableStateOf("") }
    var report by remember { mutableStateOf<ScannerReport?>(null) }
    var hint by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showIncomplete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LabCard {
        Text("Report Car Scanner", style = MaterialTheme.typography.titleLarge)
        Text("Incolla il report DTC in inglese. L’analisi resta in memoria su questa scheda.",
            color = muted, style = MaterialTheme.typography.bodySmall)
        if (report == null) {
            OutlinedTextField(
                value = pasted, enabled = !busy, onValueChange = {
                    if (it.length <= 256000) { pasted = it; hint = "" }
                    else { pasted = ""; hint = "Report troppo lungo. Incolla solo la parte DTC." }
                },
                label = { Text("Testo del report") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth()
            )
            Button(enabled = pasted.isNotBlank() && !busy, onClick = {
                AppSessionLog.log("car_scanner_report_analysis_started", mapOf("chars" to pasted.length, "text_included" to false))
                val input = pasted
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.Default) { runCatching { ScannerReport.parse(input) }.getOrNull() }
                    busy = false
                    if (result == null || result.entries.isEmpty())
                        hint = "Nessuna voce riconosciuta. Verifica lingua e formato."
                    else {
                        AppSessionLog.log("car_scanner_report_analysed", mapOf("entries" to result.entries.size,
                            "duplicates" to result.duplicates,
                            "codes" to result.entries.map { it.code + ":" + it.finding.name }))
                        report = result
                        pasted = ""
                        hint = ""
                    }
                }
            }) { Text(if (busy) "Analisi…" else "Analizza report") }
            if (hint.isNotEmpty()) Text(hint, color = amber)
        }
        report?.let { result ->
            Text("${result.entries.size} voci  ·  ${result.duplicates} ripetizioni escluse", color = aqua)
            for (kind in Finding.entries) {
                val group = result.entries.filter { it.finding == kind }
                if (group.isEmpty()) continue
                HorizontalDivider()
                Text("${group.size}  ·  ${kind.title}", fontWeight = FontWeight.Bold,
                    color = if (kind == Finding.CYCLE) amber else ice)
                if (kind == Finding.INCOMPLETE) {
                    Text("Test incompleto. L’esito di guasto non è indicato.", color = muted)
                    TextButton(onClick = { showIncomplete = !showIncomplete; AppSessionLog.log("car_scanner_incomplete_toggle", mapOf("shown" to showIncomplete)) }) {
                        Text(if (showIncomplete) "Riduci elenco" else "Mostra codici")
                    }
                    if (!showIncomplete) continue
                }
                Text(group.joinToString("\n") { entry ->
                    "${entry.code}  ·  ${entry.module}" +
                        (if (entry.confirmed) "  ·  confermato" else "") +
                        (if (kind != Finding.INCOMPLETE && entry.incomplete) "  ·  test incompleto" else "")
                }, style = MaterialTheme.typography.bodyMedium)
            }
            Text("Lo stato si riferisce alla scansione incollata. Conserva il report originale.",
                color = muted, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { report = null; showIncomplete = false; AppSessionLog.log("car_scanner_report_closed") }) { Text("Nuovo report") }
        }
    }
}
