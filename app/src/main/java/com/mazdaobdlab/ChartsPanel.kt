package com.mazdaobdlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private data class ChartSeries(
    val key: String, val label: String, val unit: String, val color: Color,
    val fixedMin: Double? = null, val fixedMax: Double? = null, val digits: Int = 0
)

private data class ChartPanelSpec(val title: String, val series: List<ChartSeries>)

private val chartPresets: Map<String, List<ChartPanelSpec>> = mapOf(
    "Potenza" to listOf(
        ChartPanelSpec("Potenza stimata", listOf(
            ChartSeries("power_kw", "Motore", "kW", Color(0xFFFFC400), 0.0, null, 0),
            ChartSeries("power_cv", "Motore", "CV", Color(0xFFFF3B30), 0.0, null, 0),
            ChartSeries("wheel_kw", "Ruote", "kW", Color(0xFF2EE6A8), 0.0, null, 0),
            ChartSeries("torque_nm", "Coppia", "Nm", Color(0xFF42A5FF), 0.0, null, 0)
        )),
        ChartPanelSpec("Velocità · giri · pedale", listOf(
            ChartSeries("speed_kmh", "Velocità", "km/h", Color(0xFF2EE6A8), 0.0, 220.0),
            ChartSeries("rpm", "Giri", "rpm", Color(0xFFFFC400), 0.0, 5000.0),
            ChartSeries("pedal_pct", "Pedale", "%", Color(0xFFFF7A45), 0.0, 100.0),
            ChartSeries("gear", "Marcia", "", Color(0xFFD7E6EF), 0.0, 6.0)
        )),
        ChartPanelSpec("Turbo · rail · EGT", listOf(
            ChartSeries("map_kpa", "MAP", "kPa", Color(0xFF42A5FF), 0.0, 300.0),
            ChartSeries("boost_kpa", "Boost ric.", "kPa", Color(0xFF9B7BFF), 0.0, 300.0),
            ChartSeries("rail_bar", "Rail", "bar", Color(0xFFFFC400), 0.0, 2200.0),
            ChartSeries("egt_c", "EGT1", "°C", Color(0xFFFF3B30), 0.0, 850.0)
        ))
    ),
    "Motore" to listOf(
        ChartPanelSpec("Aria · carburante · potenza", listOf(
            ChartSeries("maf_gps", "MAF", "g/s", Color(0xFF42A5FF), 0.0, null, 1),
            ChartSeries("fuel_gps", "Gasolio", "g/s", Color(0xFFFFC400), 0.0, null, 2),
            ChartSeries("power_kw", "Potenza", "kW", Color(0xFFFF3B30), 0.0, null, 0)
        )),
        ChartPanelSpec("Pressioni", listOf(
            ChartSeries("map_kpa", "MAP", "kPa", Color(0xFF42A5FF), 0.0, 300.0),
            ChartSeries("boost_kpa", "Boost ric.", "kPa", Color(0xFF9B7BFF), 0.0, 300.0),
            ChartSeries("rail_bar", "Rail", "bar", Color(0xFFFFC400), 0.0, 2200.0)
        )),
        ChartPanelSpec("Regime · carico", listOf(
            ChartSeries("rpm", "Giri", "rpm", Color(0xFFFFC400), 0.0, 5000.0),
            ChartSeries("pedal_pct", "Pedale", "%", Color(0xFFFF7A45), 0.0, 100.0),
            ChartSeries("speed_kmh", "Velocità", "km/h", Color(0xFF2EE6A8), 0.0, 220.0)
        ))
    ),
    "Temperature/DPF" to listOf(
        ChartPanelSpec("Temperature", listOf(
            ChartSeries("coolant_c", "Acqua", "°C", Color(0xFF42A5FF), 0.0, 130.0),
            ChartSeries("oil_c", "Olio", "°C", Color(0xFFFFC400), 0.0, 150.0),
            ChartSeries("egt_c", "EGT1", "°C", Color(0xFFFF3B30), 0.0, 850.0)
        )),
        ChartPanelSpec("DPF", listOf(
            ChartSeries("dpf_trigger_pct", "Trigger", "%", Color(0xFFFFC400), 0.0, 100.0, 1),
            ChartSeries("dpf_pm_g_l", "PM_ACC", "g/L", Color(0xFFFF7A45), 0.0, null, 2),
            ChartSeries("dpf_distance_km", "Da rigeneraz.", "km", Color(0xFF2EE6A8), 0.0, null, 0)
        )),
        ChartPanelSpec("Potenza · velocità", listOf(
            ChartSeries("power_kw", "Potenza", "kW", Color(0xFFFFC400), 0.0, null, 0),
            ChartSeries("power_cv", "Potenza", "CV", Color(0xFFFF3B30), 0.0, null, 0),
            ChartSeries("speed_kmh", "Velocità", "km/h", Color(0xFF2EE6A8), 0.0, 220.0)
        ))
    )
)

@Composable
private fun TimeChart(
    spec: ChartPanelSpec,
    samples: List<ChartSample>,
    markers: List<ChartMarker>,
    startMs: Long,
    endMs: Long,
    modifier: Modifier = Modifier,
    fontFactor: Float = 1f
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier.background(
            Brush.linearGradient(listOf(Color(0xFF1B2A35), Color(0xFF0B141C))), shape
        ).border(1.dp, Color(0xFF385263), shape),
        shape = shape, color = Color.Transparent
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(spec.title, color = Color.White, fontWeight = FontWeight.Black,
                    fontSize = (12f * fontFactor).sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("tempo →", color = muted, fontSize = (9f * fontFactor).sp, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                spec.series.forEach { series ->
                    val stats = ChartMath.stats(samples, series.key)
                    val last = samples.lastOrNull { it.values[series.key] != null }?.values?.get(series.key)
                    Text(
                        "■ ${series.label} ${last.fmt(series.digits)} ${series.unit}" +
                            "  min ${stats.min.fmt(series.digits)} · media ${stats.mean.fmt(series.digits)} · max ${stats.max.fmt(series.digits)}",
                        color = series.color, fontSize = (9f * fontFactor).sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                }
            }
            val measurer = rememberTextMeasurer()
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                val left = 34.dp.toPx(); val right = 6.dp.toPx()
                val top = 5.dp.toPx(); val bottom = 17.dp.toPx()
                val width = max(10f, size.width - left - right)
                val height = max(10f, size.height - top - bottom)
                val span = max(1000L, endMs - startMs).toDouble()
                fun x(time: Long): Float = left + ((time - startMs).toDouble() / span * width).toFloat()
                // Grid and time axis.
                for (i in 0..4) {
                    val gx = left + width * i / 4f
                    drawLine(Color.White.copy(alpha = 0.10f), Offset(gx, top), Offset(gx, top + height), 1f)
                    val label = ChartMath.relativeTimeLabel(
                        (startMs + span * i / 4.0).toLong() - endMs)
                    val style = TextStyle(color = Color(0xFF8FA6B5), fontSize = 8.sp)
                    val measured = measurer.measure(label, style)
                    drawText(measured, topLeft = Offset(
                        (gx - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                        top + height + 3.dp.toPx()))
                }
                for (i in 0..3) {
                    val gy = top + height * i / 3f
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(left, gy), Offset(left + width, gy), 1f)
                }
                markers.filter { it.elapsedMs in startMs..endMs }.forEach { marker ->
                    val mx = x(marker.elapsedMs)
                    val color = if (marker.label.contains("rigener", true)) Color(0xFFFF3B30)
                        else Color(0xFFFFC400)
                    drawLine(color.copy(alpha = 0.85f), Offset(mx, top), Offset(mx, top + height), 2f)
                    val style = TextStyle(color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    val measured = measurer.measure(marker.label, style)
                    drawText(measured, topLeft = Offset(
                        (mx + 2.dp.toPx()).coerceAtMost(size.width - measured.size.width), top))
                }
                spec.series.forEach { series ->
                    val stats = ChartMath.stats(samples, series.key)
                    var lo = series.fixedMin ?: stats.min ?: 0.0
                    var hi = series.fixedMax ?: stats.max ?: 1.0
                    if (hi <= lo) hi = lo + 1.0
                    if (series.fixedMax == null) hi = max(hi * 1.12, lo + 1.0)
                    if (series.fixedMin == null && lo > 0) lo = min(lo * 0.88, hi - 1.0)
                    fun y(value: Double): Float =
                        top + ((hi - value.coerceIn(lo, hi)) / (hi - lo) * height).toFloat()
                    // Each series is normalized to its own declared/observed scale.
                    val scaleStyle = TextStyle(color = series.color.copy(alpha = 0.9f), fontSize = 7.5.sp)
                    val maxText = measurer.measure(hi.fmt(series.digits), scaleStyle)
                    drawText(maxText, topLeft = Offset(0f, top))
                    ChartMath.segments(samples, series.key,
                        maxPoints = max(200, (width / 1.5f).toInt())).forEach { segment ->
                        if (segment.size == 1) {
                            drawCircle(series.color, 2.5f, Offset(x(segment[0].first), y(segment[0].second)))
                        } else {
                            val path = Path()
                            segment.forEachIndexed { index, point ->
                                val px = x(point.first); val py = y(point.second)
                                if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, series.color.copy(alpha = 0.22f),
                                style = Stroke(width = 5f))
                            drawPath(path, series.color, style = Stroke(width = 2.2f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChartsPanel(
    samples: List<ChartSample>,
    markers: List<ChartMarker>,
    power: PowerEstimate?,
    peakSessionKw: Double?,
    peakTripKw: Double?,
    onMarker: () -> Unit
) {
    var preset by remember { mutableStateOf("Potenza") }
    var windowMs by remember { mutableStateOf<Long?>(120_000L) }
    var paused by remember { mutableStateOf(false) }
    var pausedEnd by remember { mutableLongStateOf(0L) }
    val latest = samples.lastOrNull()?.elapsedMs ?: 0L
    val endMs = if (paused && pausedEnd > 0) pausedEnd else latest
    val startMs = if (windowMs == null) samples.firstOrNull()?.elapsedMs ?: endMs
        else endMs - (windowMs ?: 120_000L)
    val visible = remember(samples, windowMs, endMs) {
        ChartMath.windowSamples(samples, windowMs, endMs)
    }
    val specs = chartPresets[preset] ?: chartPresets.getValue("Potenza")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val weights = ChartMath.layoutWeights(landscape)
        val fontFactor = fullscreenFontFactor(LocalDensity.current.fontScale)
        val gap = 5.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Column(Modifier.fillMaxWidth().weight(weights[0]),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    listOf(30_000L to "30 s", 120_000L to "2 min", 600_000L to "10 min")
                        .forEach { (value, label) ->
                            FilterChip(selected = windowMs == value, onClick = { windowMs = value },
                                label = { Text(label, fontSize = (11f * fontFactor).sp) })
                        }
                    FilterChip(selected = windowMs == null, onClick = { windowMs = null },
                        label = { Text("Sessione", fontSize = (11f * fontFactor).sp) })
                    FilterChip(selected = paused, onClick = {
                        if (!paused) pausedEnd = latest
                        paused = !paused
                    }, label = { Text(if (paused) "▶ Live" else "⏸ Pausa",
                        fontSize = (11f * fontFactor).sp) })
                    OutlinedButton(onClick = onMarker,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("⚑ Marker", fontSize = (11f * fontFactor).sp, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    chartPresets.keys.forEach { name ->
                        FilterChip(selected = preset == name, onClick = { preset = name },
                            label = { Text(name, fontSize = (11f * fontFactor).sp) })
                    }
                    Text(
                        "Potenza stimata ${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV" +
                            " ±${power?.uncertaintyPercent.fmt(0)}% · picco sessione ${peakSessionKw.fmt(0)} kW" +
                            " · viaggio ${peakTripKw.fmt(0)} kW · non banco prova",
                        color = Color(0xFFFFC400), fontSize = (10f * fontFactor).sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                }
            }
            if (!landscape) {
                Column(Modifier.fillMaxWidth().weight(weights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    specs.forEach { spec ->
                        TimeChart(spec, visible, markers, startMs, endMs,
                            Modifier.fillMaxWidth().weight(1f), fontFactor)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(weights[1]),
                    horizontalArrangement = Arrangement.spacedBy(gap)) {
                    specs.forEach { spec ->
                        TimeChart(spec, visible, markers, startMs, endMs,
                            Modifier.weight(1f).fillMaxHeight(), fontFactor)
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().weight(weights[2]),
                shape = RoundedCornerShape(12.dp), color = Color(0xFF101A22)) {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.Center) {
                    Text(
                        "Modello: ${power?.source ?: "in attesa dati"} · confidenza ${power?.confidence ?: "n/d"}" +
                            " · rendimento ${(power?.efficiency?.times(100)).fmt(0)}%" +
                            " · AFR ${power?.airFuelRatio.fmt(1)} · ruote ${power?.wheelKw.fmt(0)} kW/${power?.wheelCv.fmt(0)} CV",
                        color = Color.White, fontSize = (10f * fontFactor).sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Serie normalizzate ciascuna sulla propria scala; interruzioni = dati mancanti, non interpolati. " +
                            "Marker gialli evento, rossi rigenerazione. Campioni finestra: ${visible.size}.",
                        color = muted, fontSize = (9f * fontFactor).sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
