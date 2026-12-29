package com.mazdaobdlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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

private fun chartScale(series: ChartSeries, stats: ChartStats): Pair<Double, Double> {
    var lo = series.fixedMin ?: stats.min ?: 0.0
    var hi = series.fixedMax ?: stats.max ?: 1.0
    if (hi <= lo) hi = lo + 1.0
    if (series.fixedMax == null) hi = max(hi * 1.12, lo + 1.0)
    if (series.fixedMin == null && lo > 0) lo = min(lo * 0.88, hi - 1.0)
    return lo to hi
}

private fun chartSeriesHelp(
    series: ChartSeries, samples: List<ChartSample>
): IndicatorHelpRequest {
    val stats = ChartMath.stats(samples, series.key)
    val last = samples.lastOrNull { it.values[series.key] != null }?.values?.get(series.key)
    val (lo, hi) = chartScale(series, stats)
    val helpId = IndicatorHelpCatalog.chartSeriesIds[series.key] ?: "chart_panel"
    return IndicatorHelpCatalog.request(
        helpId,
        "${last.fmt(series.digits)} ${series.unit}".trim(),
        "campioni validi nella finestra: ${stats.count}",
        "Statistiche finestra: min ${stats.min.fmt(series.digits)} · media ${stats.mean.fmt(series.digits)} · " +
            "max ${stats.max.fmt(series.digits)} ${series.unit}. Scala grafico: ${lo.fmt(series.digits)}–${hi.fmt(series.digits)} ${series.unit}."
    )
}

@Composable
private fun TimeChart(
    spec: ChartPanelSpec,
    samples: List<ChartSample>,
    markers: List<ChartMarker>,
    startMs: Long,
    endMs: Long,
    modifier: Modifier = Modifier,
    fontFactor: Float = 1f,
    onHelp: (IndicatorHelpRequest) -> Unit = {}
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier.background(
            Brush.linearGradient(listOf(Color(0xFF1B2A35), Color(0xFF0B141C))), shape
        ).border(1.dp, Color(0xFF385263), shape),
        shape = shape, color = Color.Transparent
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
          val legendLayout = chartLegendLayout(maxWidth.value - 12f, maxHeight.value - 8f,
              spec.series.size, LocalDensity.current.fontScale)
          Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("ⓘ ${spec.title}", color = Color.White, fontWeight = FontWeight.Black,
                    fontSize = (12f * fontFactor).sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                        .semantics { role = Role.Button; contentDescription = "Spiega pannello grafico ${spec.title}" }
                        .clickable {
                            onHelp(IndicatorHelpCatalog.request("chart_panel", spec.title,
                                "campioni finestra: ${samples.size}",
                                spec.series.joinToString("\n") { series ->
                                    val stats = ChartMath.stats(samples, series.key)
                                    val last = samples.lastOrNull { it.values[series.key] != null }
                                        ?.values?.get(series.key)
                                    "• ${series.label}: ora ${last.fmt(series.digits)} ${series.unit} · " +
                                        "min ${stats.min.fmt(series.digits)} · media ${stats.mean.fmt(series.digits)} · " +
                                        "max ${stats.max.fmt(series.digits)}"
                                }))
                        })
                Text("tempo →", color = muted, fontSize = (9f * fontFactor).sp, maxLines = 1)
            }
            Column(
                Modifier.fillMaxWidth().height(legendLayout.legendHeightDp.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                spec.series.chunked(legendLayout.columns).forEach { rowSeries ->
                    Row(Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        rowSeries.forEach { series ->
                            val stats = ChartMath.stats(samples, series.key)
                            val last = samples.lastOrNull { it.values[series.key] != null }
                                ?.values?.get(series.key)
                            val (lo, hi) = chartScale(series, stats)
                            Surface(
                                Modifier.weight(1f).fillMaxHeight()
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Spiega serie ${series.label} ${series.unit}"
                                    }
                                    .clickable { onHelp(chartSeriesHelp(series, samples)) },
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFF16232D),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp, series.color.copy(alpha = 0.55f))
                            ) {
                                Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalArrangement = Arrangement.Center) {
                                    Text("■ ${series.label} ${last.fmt(series.digits)} ${series.unit}",
                                        color = series.color,
                                        fontSize = (9f * legendLayout.fontFactor).sp,
                                        lineHeight = (10f * legendLayout.fontFactor).sp,
                                        fontWeight = FontWeight.Black, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(
                                        chartLegendStatsText(stats.min, stats.mean, stats.max,
                                            series.digits, legendLayout.compactStats) +
                                            " · ${lo.fmt(series.digits)}–${hi.fmt(series.digits)}",
                                        color = Color(0xFFB9CFDD),
                                        fontSize = (8f * legendLayout.fontFactor).sp,
                                        lineHeight = (9f * legendLayout.fontFactor).sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        repeat(legendLayout.columns - rowSeries.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val measurer = rememberTextMeasurer()
            Canvas(Modifier.fillMaxWidth().weight(1f)
                .semantics { role = Role.Button; contentDescription = "Spiega grafico ${spec.title}" }
                .clickable {
                    onHelp(IndicatorHelpCatalog.request("chart_panel", spec.title,
                        "campioni finestra: ${samples.size}",
                        "Tocca una legenda colorata per la spiegazione dettagliata della singola serie."))
                }) {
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
                markers.filter { it.elapsedMs in startMs..endMs }.forEachIndexed { markerIndex, marker ->
                    val mx = x(marker.elapsedMs)
                    val color = if (marker.label.contains("rigener", true)) Color(0xFFFF3B30)
                        else Color(0xFFFFC400)
                    drawLine(color.copy(alpha = 0.85f), Offset(mx, top), Offset(mx, top + height), 2f)
                    val style = TextStyle(color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    val measured = measurer.measure(marker.label, style)
                    drawText(measured, topLeft = Offset(
                        (mx + 2.dp.toPx()).coerceIn(0f, max(0f, size.width - measured.size.width)),
                        top + (markerIndex % 3) * 10.dp.toPx()))
                }
                spec.series.forEach { series ->
                    val stats = ChartMath.stats(samples, series.key)
                    val (lo, hi) = chartScale(series, stats)
                    fun y(value: Double): Float =
                        top + ((hi - value.coerceIn(lo, hi)) / (hi - lo) * height).toFloat()
                    // Scale range is in the legend cell: drawing every series maximum
                    // at the same canvas corner caused the overlapping labels.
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
    var selectedHelp by remember { mutableStateOf<IndicatorHelpRequest?>(null) }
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
                Row(Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    listOf(30_000L to "30 s", 120_000L to "2 min", 600_000L to "10 min")
                        .forEach { (value, label) ->
                            FilterChip(selected = windowMs == value, onClick = { windowMs = value },
                                label = { Text(label, fontSize = (11f * fontFactor).sp, maxLines = 1) },
                                modifier = Modifier.weight(1f))
                        }
                    FilterChip(selected = windowMs == null, onClick = { windowMs = null },
                        label = { Text("Sessione", fontSize = (11f * fontFactor).sp, maxLines = 1) },
                        modifier = Modifier.weight(1.25f))
                    FilterChip(selected = paused, onClick = {
                        if (!paused) pausedEnd = latest
                        paused = !paused
                    }, label = { Text(if (paused) "▶ Live" else "⏸ Pausa",
                        fontSize = (11f * fontFactor).sp, maxLines = 1) },
                        modifier = Modifier.weight(1.15f))
                    OutlinedButton(onClick = onMarker, modifier = Modifier.weight(1.15f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                        Text("⚑ Marker", fontSize = (11f * fontFactor).sp, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    chartPresets.keys.forEach { name ->
                        FilterChip(selected = preset == name, onClick = { preset = name },
                            label = { Text(name, fontSize = (11f * fontFactor).sp, maxLines = 1) })
                    }
                    Text(
                        "Potenza stimata ${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV" +
                            " ±${power?.uncertaintyPercent.fmt(0)}% · picco sessione ${peakSessionKw.fmt(0)} kW" +
                            " · viaggio ${peakTripKw.fmt(0)} kW · non banco prova",
                        color = Color(0xFFFFC400), fontSize = (10f * fontFactor).sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                            .semantics { role = Role.Button; contentDescription = "Spiega potenza stimata" }
                            .clickable {
                                selectedHelp = IndicatorHelpCatalog.request("power",
                                    "${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV",
                                    "incertezza ±${power?.uncertaintyPercent.fmt(0)}% · confidenza ${power?.confidence ?: "n/d"}",
                                    "Picco sessione ${peakSessionKw.fmt(0)} kW · picco viaggio ${peakTripKw.fmt(0)} kW · " +
                                        "ruote ${power?.wheelKw.fmt(0)} kW · coppia ${power?.torqueNm.fmt(0)} Nm")
                            }
                    )
                }
            }
            if (!landscape) {
                Column(Modifier.fillMaxWidth().weight(weights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    specs.forEach { spec ->
                        TimeChart(spec, visible, markers, startMs, endMs,
                            Modifier.fillMaxWidth().weight(1f), fontFactor,
                            onHelp = { selectedHelp = it })
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(weights[1]),
                    horizontalArrangement = Arrangement.spacedBy(gap)) {
                    specs.forEach { spec ->
                        TimeChart(spec, visible, markers, startMs, endMs,
                            Modifier.weight(1f).fillMaxHeight(), fontFactor,
                            onHelp = { selectedHelp = it })
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().weight(weights[2])
                .semantics { role = Role.Button; contentDescription = "Spiega modello potenza e note grafico" }
                .clickable {
                    selectedHelp = IndicatorHelpCatalog.request("chart_model",
                        "${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV",
                        "confidenza ${power?.confidence ?: "n/d"} · incertezza ±${power?.uncertaintyPercent.fmt(0)}%",
                        "Fonte modello: ${power?.source ?: "in attesa dati"}. Rendimento " +
                            "${(power?.efficiency?.times(100)).fmt(0)}% · AFR ${power?.airFuelRatio.fmt(1)} · " +
                            "campioni finestra ${visible.size}.")
                },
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
    IndicatorHelpDialog(selectedHelp) { selectedHelp = null }
}
