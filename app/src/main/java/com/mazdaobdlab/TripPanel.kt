package com.mazdaobdlab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlin.math.roundToInt

private data class Plot(val title: String, val unit: String, val key: String, val pair: String? = null,
                        val scale: Double = 1.0, val digits: Int = 1) {
    fun value(row: Sample, second: Boolean = false): Double? {
        val name = if (second) pair ?: return null else key
        return row[name]?.div(scale)
    }
}
private val plots = listOf(
    Plot("Coppia", "%", "0161", "0162"),
    Plot("Turbo", "kPa", "0170_cmd_kpa", "0170_act_kpa"),
    Plot("Rail A", "bar", "016D_cmd_kpa", "016D_act_kpa", 100.0),
    Plot("Geometria", "%", "0171_cmd_pct", "0171_act_pct"),
    Plot("EGR", "%", "0169_cmd_pct", "0169_act_pct"),
    Plot("Rail 0123", "bar", "0123", scale = 100.0),
    Plot("Pedale D", "%", "0149"),
    Plot("Velocità", "km/h", "010D"),
    Plot("Regime", "rpm", "010C", digits = 0),
    Plot("Portata", "L/h", "015E", digits = 2),
    Plot("Tensione", "V", "0142", digits = 3),
    Plot("Olio", "°C", "015C"),
    Plot("Refrigerante", "°C", "0105"),
    Plot("Massa aria", "g/s", "0166_maf_gps"),
    Plot("PM_ACC Mazda", "g/L", "mazda_pm_acc_g_l", digits = 3),
    Plot("PM_GEN Mazda", "g/L", "mazda_pm_gen_g_l", digits = 3),
    Plot("Δp DPF Mazda", "kPa", "mazda_dpf_dp_kpa", digits = 2),
    Plot("Distanza rigenerazione Mazda", "km", "mazda_regen_distance_km"),
    Plot("MAP", "kPa", "010B", digits = 0),
    Plot("Δp DPF standard", "kPa", "017A", digits = 2),
    Plot("T DPF", "°C", "017C"),
    Plot("Gas 1", "°C", "0178_egt1_c"),
    Plot("Gas 2", "°C", "0178_egt2_c"),
    Plot("Gas 3", "°C", "0178_egt3_c"),
    Plot("Gas 4", "°C", "0178_egt4_c")
)
private fun time(ms: Long): String =
    "%02d:%02d,%d".format(Locale.ITALY, ms / 60000, ms / 1000 % 60, ms / 100 % 10)

@Composable
internal fun TripPanel(selected: File?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<TripAnalysis?>(null) }
    var title by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf("") }
    fun open(label: String, stream: () -> InputStream) {
        if (loading) return
        AppSessionLog.log("trip_analysis_open_started", mapOf("label" to label, "path_included" to false))
        loading = true
        warning = ""
        result = null
        scope.launch {
            try {
                result = withContext(Dispatchers.IO) { stream().use { TripAnalysis.read(it) } }
                AppSessionLog.log("trip_analysis_opened", mapOf("label" to label, "source" to result?.source,
                    "samples" to result?.rows?.size, "duration_ms" to result?.duration))
                title = label
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppSessionLog.log("trip_analysis_error", mapOf("error" to (e.message ?: "format")))
                warning = "Verifica il formato Mazda OBD Lab, i tempi crescenti e i limiti del file."
            } finally { loading = false }
        }
    }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) open("File esterno") { requireNotNull(context.contentResolver.openInputStream(uri)) }
    }
    LabCard {
        Text("Analisi viaggio", style = MaterialTheme.typography.titleLarge)
        if (selected != null) {
            Button(enabled = !loading, onClick = { open(selected.name) { selected.inputStream() } }) {
                Text("Analizza il viaggio selezionato")
            }
        }
        OutlinedButton(enabled = !loading, onClick = { AppSessionLog.log("trip_analysis_file_picker"); picker.launch(arrayOf("*/*")) }) {
            Text("Apri CSV o JSON")
        }
        Text("File dell’app, anche 2.2  ·  max 8 MB e 20.000 campioni. Apertura senza copiare il file in archivio.",
            color = muted, style = MaterialTheme.typography.bodySmall)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (warning.isNotEmpty()) Text(warning, color = amber)
    }
    result?.let { trip ->
        key(trip) {
            LabCard {
                Text("${trip.source}  ·  $title", color = if (trip.source == "SIM") amber else ice)
                Text("${trip.rows.size} campioni  ·  ${time(trip.duration)}  ·  ${trip.gaps} pause oltre 15 s")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Measure("km stimati", trip.km.fmt(2), Modifier.weight(1f))
                    Measure("Litri", trip.litres.fmt(3), Modifier.weight(1f))
                    Measure("L/100 km", trip.stats.consumption.fmt(2), Modifier.weight(1f))
                }
                Text("Copertura velocità e portata  ·  ${trip.coverage.fmt()} %", color = muted)
                if (trip.pairedMs < trip.duration) Text("Stime parziali. Media calcolata sui soli intervalli abbinati.", color = amber)
                if (trip.rows.size > 1) Text("Intervallo medio  ·  ${(trip.duration / 1000.0 / (trip.rows.size - 1)).fmt(2)} s")
                val missing = trip.count.filter { (k, n) -> n == 0 && k != "event_ms" }.keys
                if (missing.isNotEmpty()) Text("Colonne senza letture  ·  ${missing.joinToString()}", color = muted,
                    style = MaterialTheme.typography.bodySmall)
            }
            val available = remember(trip) {
                plots.filter { (trip.count[it.key] ?: 0) > 0 || (it.pair != null && (trip.count[it.pair] ?: 0) > 0) }
            }
            if (available.isNotEmpty()) Replay(trip, available)
            TextButton(onClick = { result = null; AppSessionLog.log("trip_analysis_closed") }) { Text("Chiudi analisi") }
        }
    }
}

@Composable
private fun Replay(trip: TripAnalysis, available: List<Plot>) {
    var plot by remember { mutableStateOf(available.first()) }
    var cursor by remember { mutableIntStateOf(trip.markers.firstOrNull() ?: trip.highPedal.firstOrNull() ?: 0) }
    val row = trip.rows[cursor]
    val range = remember(plot) {
        val all = trip.rows.flatMap { listOfNotNull(plot.value(it), plot.value(it, true)) }
        all.min() to all.max()
    }
    fun jump(indices: List<Int>) { cursor = indices.firstOrNull { it > cursor } ?: indices.first() }
    LabCard {
        Text("Andamento  ·  ${plot.title} (${plot.unit})", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (p in available) FilterChip(selected = p == plot, onClick = { plot = p; AppSessionLog.log("trip_plot_changed", mapOf("plot" to p.key)) }, label = { Text(p.title) })
        }
        Text("Scala  ${range.first.fmt(plot.digits)} – ${range.second.fmt(plot.digits)} ${plot.unit}", color = muted)
        Canvas(Modifier.fillMaxWidth().height(135.dp).padding(vertical = 5.dp)) {
            val width = size.width
            val height = size.height
            fun x(sample: Sample) = width * ((sample.ms - trip.rows.first().ms).toDouble() / trip.duration.coerceAtLeast(1L)).toFloat()
            repeat(5) {
                val y = height * it / 4
                drawLine(muted.copy(alpha = 0.18f), Offset(0f, y), Offset(width, y))
            }
            for (i in trip.markers) {
                val at = x(trip.rows[i])
                drawLine(amber.copy(alpha = 0.55f), Offset(at, 0f), Offset(at, height), 2.dp.toPx())
            }
            for (second in listOf(false, true)) {
                if (second && plot.pair == null) continue
                val color = if (second || plot.pair == null) aqua else ice
                val path = Path()
                var previous: Offset? = null
                var last = 0L
                for (s in trip.rows) {
                    val value = plot.value(s, second)
                    if (value == null) { previous = null; continue }
                    val y = if (range.first == range.second) height * 0.5f
                        else height * ((range.second - value) / (range.second - range.first)).toFloat()
                    val at = Offset(x(s), y)
                    if (previous != null && s.ms - last <= 15000L) path.lineTo(at.x, at.y)
                    else { path.moveTo(at.x, at.y); drawCircle(color, 1.6.dp.toPx(), at) }
                    last = s.ms
                    previous = at
                    if (s === row) drawCircle(color, 4.dp.toPx(), at)
                }
                drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(1.7.dp.toPx()))
            }
            drawLine(Color.White, Offset(x(row), 0f), Offset(x(row), height), 1.dp.toPx())
        }
        if (trip.rows.size > 1) Slider(value = cursor.toFloat(), onValueChange = { cursor = it.roundToInt() },
            valueRange = 0f..trip.rows.lastIndex.toFloat())
        Text("Tempo registrazione  ·  ${time(row.ms)}  ·  ${cursor + 1}/${trip.rows.size}", color = muted)
        if (plot.pair != null) {
            Row {
                Measure("Richiesto", plot.value(row).fmt(plot.digits), Modifier.weight(1f), ice)
                Measure("Rilevato ECU", plot.value(row, true).fmt(plot.digits), Modifier.weight(1f))
            }
        } else Text("${plot.value(row).fmt(plot.digits)} ${plot.unit}", color = aqua, style = MaterialTheme.typography.titleLarge)
        Text("${row["010D"].fmt(0)} km/h  ·  ${row["010C"].fmt(0)} rpm  ·  pedale D ${row["0149"].fmt()} %")
        row["event_ms"]?.let { Text("Segnalibro a ${time(it.toLong())}", color = amber) }
        if (trip.markers.isNotEmpty()) OutlinedButton(onClick = { jump(trip.markers) }) {
            Text("Prossimo segnalibro  ·  ${trip.markers.size}")
        }
        if (trip.highPedal.isNotEmpty()) OutlinedButton(onClick = { jump(trip.highPedal) }) {
            Text("Prossimo campione ≥ 80%  ·  ${trip.highPedal.size}")
        }
        Text("I PID dello stesso ciclo sono letti in sequenza. La soglia del pedale serve a navigare tra i campioni.",
            color = muted, style = MaterialTheme.typography.bodySmall)
    }
}
