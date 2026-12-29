package com.mazdaobdlab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun IndicatorHelpDialog(request: IndicatorHelpRequest?, onDismiss: () -> Unit) {
    if (request == null) return
    val help = request.help
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(help.title, fontWeight = FontWeight.Black)
                Text("Tocca Chiudi per tornare agli indicatori", color = muted, fontSize = 12.sp)
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Valore attuale", color = Color(0xFF2EE6A8),
                    fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text(request.currentValue.ifBlank { "—" },
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                if (request.quality.isNotBlank()) {
                    Text("Età / qualità: ${request.quality}", color = muted,
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (request.extra.isNotBlank()) {
                    Text(request.extra, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
                HelpSection("Cosa misura", help.measures)
                HelpSection("Unità", help.unit)
                HelpSection("Sorgente / calcolo", help.source)
                HelpSection("A cosa serve", help.practical)
                HelpSection("Valori tipici / lettura", help.typical)
                HelpSection("Attenzione", help.warning)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Chiudi", fontWeight = FontWeight.Black) }
        }
    )
}

@Composable
private fun HelpSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = Color(0xFFFFC400), fontWeight = FontWeight.Black, fontSize = 13.sp)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
