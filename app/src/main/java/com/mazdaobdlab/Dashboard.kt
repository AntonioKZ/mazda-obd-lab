package com.mazdaobdlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val mint = Color(0xFF67E6CE)
private val quiet = Color(0xFFB7C7CF)
private val panel = Color(0xFF17252E)
private val order = listOf(0x0D, 0x0C, 0x05, 0x5E, 0x7A, 0x7C, 0xA6, 0x04, 0x2F)
private val standard = order.dropLast(2).toSet()

@Composable
fun Dashboard(values: Map<Int, Double>, supported: Set<Int>) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("dashboard", 0) }
    var selected by remember(prefs) {
        mutableStateOf(prefs.getStringSet("visible", null)
            ?.mapNotNull { it.toIntOrNull() }?.intersect(order.toSet())
            ?.ifEmpty { standard } ?: standard)
    }
    fun save(ids: Set<Int>) {
        selected = ids
        prefs.edit().putStringSet("visible", ids.map { it.toString() }.toSet()).apply()
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Strumenti", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { editing = !editing }) {
                Text(if (editing) "Fine" else "Personalizza")
            }
        }
        if (editing) {
            Text("Scegli almeno uno strumento. Le preferenze restano sul telefono.",
                style = MaterialTheme.typography.bodySmall)
            for (id in order) {
                val checked = id in selected
                FilterChip(
                    selected = checked,
                    enabled = !checked || selected.size > 1,
                    onClick = { save(if (checked) selected - id else selected + id) },
                    label = {
                        Text((if (checked) "✓  " else "+  ") + Obd.metrics.getValue(id).first)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            TextButton(onClick = { save(standard) }) { Text("Ripristina strumenti iniziali") }
        }
        val visible = order.filter { it in selected }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 304.dp * LocalDensity.current.fontScale) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (pair in visible.chunked(columns)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (id in pair) {
                            Instrument(id, values[id], supported,
                                Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
        if (0x7A in selected || 0x7C in selected) {
            Text("DPF · Pressione e temperatura da PID standard. Da sole non confermano una rigenerazione né il livello di fuliggine.",
                style = MaterialTheme.typography.bodySmall, color = quiet)
        }
        if (0xA6 in selected) {
            Text("Odometro · PID 01 A6 da confrontare con il quadro della CX-3. La distanza del viaggio è separata.",
                style = MaterialTheme.typography.bodySmall, color = quiet)
        }
    }
}

@Composable
private fun Instrument(id: Int, raw: Double?, supported: Set<Int>, modifier: Modifier) {
    val (label, unit) = Obd.metrics.getValue(id)
    val value = raw?.takeIf { it.isFinite() }
    val decimals = when (id) {
        0x0C, 0x0D, 0x05 -> 0
        0x7A, 0x5E -> 2
        else -> 1
    }
    val accent = if (id == 0x7A || id == 0x7C) Color(0xFFFFCB86) else mint
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = panel, contentColor = Color.White) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = quiet, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            if (value != null) {
                Text(String.format(Locale.ITALY, "%,.${decimals}f", value),
                    fontWeight = FontWeight.Bold, fontSize = if (id == 0xA6) 24.sp else 32.sp,
                    lineHeight = 38.sp)
                Text(unit, color = accent, style = MaterialTheme.typography.labelLarge)
            } else {
                Text("—", fontSize = 26.sp, color = quiet)
                Text(when {
                    supported.isEmpty() -> "In attesa"
                    id !in supported -> "PID non rilevato"
                    else -> "Dato assente"
                }, color = quiet, style = MaterialTheme.typography.bodySmall)
            }
            if (id == 0x04 || id == 0x2F) {
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    drawRect(quiet.copy(alpha = 0.22f))
                    if (value != null) drawRect(accent, size = size.copy(
                        width = size.width * (value.toFloat() / 100f).coerceIn(0f, 1f)))
                }
            }
        }
    }
}
