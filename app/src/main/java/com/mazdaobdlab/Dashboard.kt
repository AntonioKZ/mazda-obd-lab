package com.mazdaobdlab

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import kotlinx.coroutines.delay

private val mint = Color(0xFF67E6CE)
private val quiet = Color(0xFFB7C7CF)
private val panel = Color(0xFF17252E)
private val primaryPanel = Color(0xFF1D3442)
private val order = (listOf(0x0D, 0x0C, 0x42, 0x05, 0x04, 0x5E, 0x23, 0x0B, 0x2F, 0x7A, 0x7C, 0xA6) + Obd.metrics.keys).distinct()
private val presets = linkedMapOf(
    "Guida" to listOf(0x0D, 0x0C, 0x04, 0x42, 0x05, 0x5C, 0x5E, 0x23, 0x11, 0x49, 0x61, 0x62, 0x2F, 0x46),
    "Motore" to listOf(0x0C, 0x04, 0x43, 0x49, 0x61, 0x62, 0x63, 0x23, 0x0B, 0x11, 0x45, 0x4C, 0x0F, 0x5C, 0x5D, 0x9E, 0xA2, 0x42, 0x05),
    "Diesel/DPF" to listOf(0x05, 0x5C, 0x23, 0x04, 0x62, 0x5E, 0x3C, 0x46, 0x8E, 0x2F, 0x42, 0x0C)
)

internal fun dashboardColumns(widthDp: Float, dense: Boolean, fontScale: Float = 1f): Int {
    val usable = widthDp / fontScale.coerceAtLeast(0.85f)
    return when {
        dense && usable >= 760f -> 4
        dense && usable >= 300f -> 3
        !dense && usable >= 640f -> 3
        usable >= 240f -> 2
        else -> 1
    }
}

@Composable
internal fun Dashboard(
    timedValues: Map<Int, TimedValue>,
    supported: Set<Int>,
    focus: Boolean = false,
    source: String = "",
    periodMs: Long = 0L,
    benchmark: BenchmarkSummary = BenchmarkSummary(),
    adapterVoltage: Double? = null,
    dieselTimed: Map<Diesel, TimedValue> = emptyMap(),
    dieselIssues: Map<Diesel, String> = emptyMap(),
    signalTimed: Map<String, TimedValue> = emptyMap(),
    signalDetail: Map<Int, String> = emptyMap()
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("sky_d_cockpit_dashboard", 0) }
    var selected by remember(prefs) {
        mutableStateOf(prefs.getStringSet("favorites_v100", null)
            ?.mapNotNull { it.toIntOrNull() }?.intersect(order.toSet())
            ?.ifEmpty { presets.getValue("Guida").toSet() }
            ?: presets.getValue("Guida").toSet())
    }
    fun save(ids: Set<Int>) {
        selected = ids
        prefs.edit().putStringSet("favorites_v100", ids.map { it.toString() }.toSet()).apply()
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var dense by rememberSaveable { mutableStateOf(true) }
    var view by rememberSaveable { mutableStateOf("Guida") }
    var nowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ConnectionBar(source, periodMs, benchmark, adapterVoltage)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Cockpit", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FilterChip(selected = dense, onClick = { dense = !dense; AppSessionLog.log("dashboard_density_changed", mapOf("dense" to dense)) },
                label = { Text("Più dati") })
            TextButton(onClick = { editing = !editing; AppSessionLog.log("dashboard_favorites_edit_toggle", mapOf("editing" to editing)) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) { Text(if (editing) "Fine" else "Preferiti") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (presets.keys + listOf("Preferiti", "Tutti")).forEach { name ->
                FilterChip(selected = view == name, onClick = { view = name; AppSessionLog.log("dashboard_preset_changed", mapOf("preset" to name)) }, label = { Text(name) })
            }
        }
        Text("PID ${order.count { it in supported }}/${order.size} · valori ${order.count { timedValues[it]?.value?.isFinite() == true }} · ${if (dense) "densità alta" else "densità normale"}",
            style = MaterialTheme.typography.labelSmall, color = quiet)
        if (editing) {
            Text("Scegli i preferiti. Restano salvati solo in Sky-D Cockpit.", style = MaterialTheme.typography.bodySmall)
            for (id in order) {
                val checked = id in selected
                FilterChip(selected = checked, enabled = !checked || selected.size > 1,
                    onClick = { save(if (checked) selected - id else selected + id) },
                    label = { Text((if (checked) "✓  " else "+  ") + displayLabel(id)) },
                    modifier = Modifier.fillMaxWidth())
            }
        }
        val visible = when (view) {
            "Preferiti" -> order.filter { it in selected }
            "Tutti" -> order
            else -> presets.getValue(view).filter { it != 0x0B || it in supported }
        }
        if (view == "Diesel/DPF") {
            Text("DPF Mazda · PCM 7E0 → 7E8 · ogni 20 s", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            DieselGrid(dieselTimed, dieselIssues, nowMs, dense)
            Text("Motore · supporto", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (visible.isNotEmpty()) {
            InstrumentGrid(visible, timedValues, supported, focus, nowMs, true, dense)
        }
        val signalPids = when (view) {
            "Guida" -> listOf(0x87, 0x70, 0x71, 0x69, 0x78, 0x7A, 0x66, 0x6D)
            "Diesel/DPF" -> listOf(0x69, 0x70, 0x71, 0x73, 0x77, 0x78, 0x7A, 0x87, 0x66, 0x8B, 0x83, 0xA1, 0x6D)
            "Motore" -> listOf(0x67, 0x68, 0x6B, 0x6C, 0x9D, 0xA4, 0x66, 0x6D, 0x70, 0x71)
            "Tutti" -> Powertrain.groups.keys.sorted()
            else -> listOf(0x87, 0x70, 0x71, 0x78)
        }.filter { it in supported }
        if (signalPids.isNotEmpty()) {
            Text("Canali raggruppati SAE", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            SignalGrid(signalPids, signalTimed, signalDetail, nowMs, dense)
        }
        if (view != "Diesel/DPF" && (0x7A in visible || 0x7C in visible)) Text("DPF · Pressione e temperatura da PID standard. Da sole non confermano una rigenerazione né il livello di fuliggine.", style = MaterialTheme.typography.bodySmall, color = quiet)
        if (0xA6 in visible) Text("Odometro · PID 01 A6 da confrontare con il quadro. La distanza del viaggio è separata.", style = MaterialTheme.typography.bodySmall, color = quiet)
    }
}

@Composable
private fun DieselGrid(timed: Map<Diesel, TimedValue>, issues: Map<Diesel, String>, nowMs: Long, dense: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = dashboardColumns(maxWidth.value, dense, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (pair in LiveDiesel.channels.chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (channel in pair) DieselInstrument(channel, timed[channel], issues[channel], nowMs, dense,
                        Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun DieselInstrument(channel: Diesel, timed: TimedValue?, issue: String?, nowMs: Long, dense: Boolean, modifier: Modifier) {
    val value = timed?.value?.takeIf { it.isFinite() }
    val age = timed?.ageMs(nowMs)
    val stale = timed?.effectiveQuality(nowMs, LiveDiesel.INTERVAL_MS + 5_000L) == ValueQuality.STALE
    val accent = when {
        timed?.quality == ValueQuality.ERROR -> Color(0xFFFF9E9E)
        timed?.quality == ValueQuality.NO_DATA || timed?.quality == ValueQuality.INVALID || stale -> Color(0xFFFFCB86)
        else -> mint
    }
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = panel, contentColor = Color.White) {
        Column(Modifier.padding(if (dense) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(channel.label, color = quiet, style = MaterialTheme.typography.labelMedium, maxLines = 2)
            Text("Mazda ${channel.request}", color = quiet, style = MaterialTheme.typography.labelSmall)
            if (value != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(String.format(Locale.ITALY, "%,.${channel.digits}f", value),
                        fontWeight = FontWeight.Bold,
                        fontSize = if (dense) 23.sp else 30.sp,
                        lineHeight = if (dense) 27.sp else 34.sp,
                        color = if (stale) quiet else Color.White, maxLines = 1)
                    Spacer(Modifier.width(3.dp))
                    Text(channel.unit, color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Text(timed?.qualityLabel(nowMs, LiveDiesel.INTERVAL_MS + 5_000L) ?: "in attesa", color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                if (!issue.isNullOrEmpty()) Text(issue, color = accent, style = MaterialTheme.typography.bodySmall)
            } else {
                Text("—", fontSize = 26.sp, color = quiet)
                Text(issue ?: timed?.qualityLabel(nowMs, LiveDiesel.INTERVAL_MS + 5_000L) ?: "In attesa lettura lenta",
                    color = accent, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ConnectionBar(source: String, periodMs: Long, benchmark: BenchmarkSummary, adapterVoltage: Double?) {
    val hz = if (periodMs > 0) 1000.0 / periodMs else null
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = primaryPanel) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(listOfNotNull(source.ifEmpty { "Live" },
                if (periodMs > 0) "ciclo $periodMs ms" else null,
                hz?.let { String.format(Locale.ITALY, "%.2f Hz", it) },
                adapterVoltage?.let { String.format(Locale.ITALY, "adattatore %.1f V", it) }).joinToString(" · "),
                color = mint, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Text("Richieste ${benchmark.attempts} · NO DATA ${benchmark.noData} · errori ${benchmark.errors}" +
                (benchmark.meanMs?.let { String.format(Locale.ITALY, " · media %.0f ms", it) } ?: ""),
                color = quiet, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun InstrumentGrid(ids: List<Int>, timedValues: Map<Int, TimedValue>, supported: Set<Int>,
    focus: Boolean, nowMs: Long, primary: Boolean, dense: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = dashboardColumns(maxWidth.value, dense, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in ids.chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in row) Instrument(id, timedValues[id], supported, focus, nowMs, primary, dense,
                        Modifier.weight(1f).fillMaxHeight())
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun displayLabel(id: Int) = if (id == 0x23) "Pressione rail" else Obd.metrics.getValue(id).first
private fun displayUnit(id: Int) = if (id == 0x23) "bar" else Obd.metrics.getValue(id).second
private fun displayValue(id: Int, raw: Double) = if (id == 0x23) raw / 100.0 else raw

@Composable
private fun Instrument(id: Int, timed: TimedValue?, supported: Set<Int>, focus: Boolean,
    nowMs: Long, primary: Boolean, dense: Boolean, modifier: Modifier) {
    val value = timed?.value?.takeIf { it.isFinite() }
    val age = timed?.ageMs(nowMs)
    val stale = timed?.effectiveQuality(nowMs) == ValueQuality.STALE
    val decimals = when (id) { 0x0C, 0x0D, 0x05, 0x23 -> 0; 0x7A, 0x5E -> 2; else -> 1 }
    val accent = when {
        timed?.quality == ValueQuality.ERROR -> Color(0xFFFF9E9E)
        timed?.quality == ValueQuality.NO_DATA || stale -> Color(0xFFFFCB86)
        id == 0x7A || id == 0x7C -> Color(0xFFFFCB86)
        else -> mint
    }
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = if (primary) primaryPanel else panel, contentColor = Color.White) {
        Column(Modifier.padding(if (dense) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(displayLabel(id), color = quiet, style = MaterialTheme.typography.labelMedium, maxLines = 2)
            Text("PID %02X".format(id), color = quiet, style = MaterialTheme.typography.labelSmall)
            if (value != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(String.format(Locale.ITALY, "%,.${decimals}f", displayValue(id, value)),
                        fontWeight = FontWeight.Bold,
                        fontSize = when { dense -> 24.sp; primary -> 34.sp; else -> 30.sp },
                        lineHeight = if (dense) 28.sp else 38.sp,
                        color = if (stale) quiet else Color.White, maxLines = 1)
                    Spacer(Modifier.width(3.dp))
                    Text(displayUnit(id), color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Text(timed?.qualityLabel(nowMs) ?: "in attesa", color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            } else {
                Text("—", fontSize = 26.sp, color = quiet)
                Text(when {
                    supported.isEmpty() -> "In attesa"
                    id !in supported -> "PID non rilevato"
                    timed != null -> timed.qualityLabel(nowMs)
                    focus && id !in ScanPlan(supported, true).each -> "Non ancora letto nel ciclo"
                    else -> "Dato assente / non valido"
                }, color = accent, style = MaterialTheme.typography.bodySmall)
            }
            if ((id == 0x04 || id == 0x2F) && value != null) {
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    drawRect(quiet.copy(alpha = 0.22f))
                    drawRect(accent, size = size.copy(width = size.width * (value.toFloat() / 100f).coerceIn(0f, 1f)))
                }
            }
        }
    }
}

@Composable
private fun SignalGrid(pids: List<Int>, timed: Map<String, TimedValue>, detail: Map<Int, String>, nowMs: Long, dense: Boolean) {
    val signals = pids.flatMap { pid -> Powertrain.groups.getValue(pid).map { pid to it } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = dashboardColumns(maxWidth.value, dense, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in signals.chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((pid, signal) in row) {
                        val tv = timed[signal.key]
                        val value = tv?.value?.takeIf { it.isFinite() }
                        val unreliable = tv?.quality == ValueQuality.INVALID && value != null
                        val stale = tv?.effectiveQuality(nowMs) == ValueQuality.STALE
                        val accent = when {
                            unreliable -> Color(0xFFFFCB86)
                            stale -> Color(0xFFFFCB86)
                            else -> mint
                        }
                        Surface(Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(12.dp), color = panel, contentColor = Color.White) {
                            Column(Modifier.padding(if (dense) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(signal.label, color = quiet, style = MaterialTheme.typography.labelMedium, maxLines = 2)
                                Text("PID %02X".format(pid), color = quiet, style = MaterialTheme.typography.labelSmall)
                                if (value == null) {
                                    Text("—", fontSize = 22.sp, color = quiet)
                                    Text(detail[pid] ?: "in attesa", color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                } else {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(String.format(Locale.ITALY, "%,.2f", value),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (dense) 21.sp else 27.sp,
                                            lineHeight = if (dense) 25.sp else 31.sp,
                                            color = if (stale || unreliable) quiet else Color.White, maxLines = 1)
                                        Spacer(Modifier.width(3.dp))
                                        Text(signal.unit, color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    Text(if (unreliable) "saturo · non affidabile" else tv.qualityLabel(nowMs),
                                        color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
