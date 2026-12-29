package com.mazdaobdlab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.InputStream

internal fun InputStream.limitedText(limit: Int): String = bufferedReader(Charsets.UTF_8).use { r ->
    val text = StringBuilder()
    val buffer = CharArray(4096)
    while (true) {
        val n = r.read(buffer)
        if (n < 0) break
        require(text.length + n <= limit)
        text.append(buffer, 0, n)
    }
    text.toString().removePrefix("\uFEFF")
}

@Composable
internal fun ReportPanel(report: EcuReport?, change: (EcuReport?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load(read: () -> String) {
        busy = true
        scope.launch {
            val parsed = withContext(Dispatchers.IO) { runCatching { EcuReport.parse(read()) }.getOrNull() }
            busy = false
            if (parsed == null || parsed.modules.isEmpty()) {
                message = "Nessun modulo riconosciuto. Usa il report in inglese."
                AppSessionLog.log("ecu_report_analysis_failed")
            } else {
                AppSessionLog.log("ecu_report_analysed", mapOf("modules" to parsed.modules.map { it.label },
                    "entries" to parsed.scan.entries.size, "text_included" to false))
                input = ""
                message = ""
                change(parsed)
            }
        }
    }
    val opener = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) load { requireNotNull(context.contentResolver.openInputStream(uri)).limitedText(256000) }
    }
    LabCard {
        Text("Inventario Car Scanner", style = MaterialTheme.typography.titleMedium)
        if (report == null) {
            Text("Incolla identificazione e DTC in inglese o apri un TXT. L’inventario rimane in memoria finché resti nella scheda ECU.",
                color = muted, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value = input, onValueChange = {
                if (it.length <= 256000) { input = it; message = "" }
                else { input = ""; message = "Massimo 256.000 caratteri" }
            }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                enabled = !busy, label = { Text("Report ECU") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(enabled = !busy && input.isNotBlank(), onClick = {
                    AppSessionLog.log("ecu_report_paste_analysis_started", mapOf("chars" to input.length))
                    val text = input
                    load { text }
                }) { Text("Analizza") }
                OutlinedButton(enabled = !busy, onClick = { AppSessionLog.log("ecu_report_file_picker"); opener.launch(arrayOf("*/*")) }) { Text("Apri TXT") }
            }
            if (message.isNotEmpty()) Text(message, color = amber)
        } else {
            Text("REPORT  ·  ${report.modules.size} moduli  ·  ${report.scan.duplicates} ripetizioni escluse", color = ice)
            Text("Origine esterna. Gli indirizzi proposti richiedono riscontro diretto.", color = muted)
            val generic = report.scan.entries.filter { it.module == "OBD-II" }
            if (generic.isNotEmpty()) Text("OBD-II  ·  ${generic.size} voci, di cui ${generic.count { it.finding == Finding.INCOMPLETE }} solo incomplete.")
            for (m in report.modules) {
                HorizontalDivider()
                Text(m.label, style = MaterialTheme.typography.titleMedium)
                Text(m.target?.caption?.let { "Profilo  ·  $it" } ?: "Solo report  ·  indirizzo da verificare", color = ice)
                m.software?.let { Text("Software  ·  $it") }
                m.boot?.let { Text("Boot  ·  $it", style = MaterialTheme.typography.bodySmall) }
                if (m.entries.isEmpty()) Text(if (m.noDtc) "Nessun DTC nel report" else "Stato DTC non indicato", color = muted)
                for ((finding, items) in m.entries.groupBy { it.finding }) {
                    Text(finding.title + "  ·  " + items.joinToString { it.code + (if (it.confirmed) " confermato" else "") },
                        color = if (finding == Finding.CYCLE) amber else muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { change(null); AppSessionLog.log("ecu_report_closed") }) { Text("Chiudi inventario") }
        }
    }
}
