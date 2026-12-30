package com.mazdaobdlab

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val accCarbonA = Color(0xFF101A22)
private val accCarbonB = Color(0xFF1B2A35)
private val accEdge = Color(0xFF385263)
private val accGreen = Color(0xFF2EE6A8)
private val accCyan = Color(0xFF42C8FF)
private val accYellow = Color(0xFFFFC400)
private val accOrange = Color(0xFFFF8A3D)
private val accRed = Color(0xFFFF3B30)
private val accViolet = Color(0xFFB388FF)

@Composable
private fun AccCell(
    modifier: Modifier = Modifier,
    accent: Color = accEdge,
    helpId: String? = null,
    helpValue: String = "",
    helpQuality: String = "",
    onHelp: (IndicatorHelpRequest) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    val click = if (helpId == null) modifier else modifier
        .semantics {
            role = Role.Button
            contentDescription = "Spiega ${IndicatorHelpCatalog.require(helpId).title}"
        }
        .clickable {
            onHelp(IndicatorHelpCatalog.request(helpId, helpValue, helpQuality,
                "Apri i dettagli solo da fermo o da passeggero."))
        }
    Surface(
        click.background(Brush.linearGradient(listOf(accCarbonB, accCarbonA, Color(0xFF0B141C))), shape)
            .border(0.8.dp, accent.copy(alpha = 0.62f), shape),
        shape = shape, color = Color.Transparent
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp), content = content)
    }
}

@Composable
private fun FitText(
    text: String,
    maxSp: Float,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Bold,
    minSp: Float = 7f,
    textAlign: TextAlign = TextAlign.Center
) {
    BoxWithConstraints(modifier) {
        val fitted = accelerationAutoFitSp(text, maxWidth.value, maxSp, minSp,
            bold = fontWeight >= FontWeight.Bold)
        Text(text, color = color, fontSize = fitted.sp, lineHeight = (fitted * 1.08f).sp,
            fontWeight = fontWeight, textAlign = textAlign, maxLines = 1,
            softWrap = false, overflow = TextOverflow.Visible,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AccMetric(
    label: String, value: String, unit: String = "", helpId: String,
    modifier: Modifier = Modifier, accent: Color = accEdge,
    fontFactor: Float = 1f, onHelp: (IndicatorHelpRequest) -> Unit
) {
    AccCell(modifier, accent, helpId, "$value $unit".trim(), onHelp = onHelp) {
        FitText(label.uppercase(Locale.ROOT), 9f * fontFactor, muted,
            Modifier.fillMaxWidth(), FontWeight.Black, minSp = 7f)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            FitText(value, 19f * fontFactor, Color.White, Modifier.fillMaxWidth(),
                FontWeight.Black, minSp = 9f)
        }
        if (unit.isNotEmpty()) FitText(unit, 8.5f * fontFactor, accent,
            Modifier.fillMaxWidth(), FontWeight.Bold, minSp = 7f)
    }
}

private data class AccSeries(
    val label: String,
    val color: Color,
    val points: List<Pair<Double, Double?>>,
    val helpId: String,
    val valueText: String
)

@Composable
private fun AccGraph(
    title: String,
    helpId: String,
    series: List<AccSeries>,
    markerX: List<Double> = emptyList(),
    scatter: Boolean = false,
    modifier: Modifier = Modifier,
    fontFactor: Float = 1f,
    onHelp: (IndicatorHelpRequest) -> Unit
) {
    val allPoints = series.flatMap { it.points }.filter { it.second != null }
    val xMin = allPoints.minOfOrNull { it.first } ?: 0.0
    val xMax = max(allPoints.maxOfOrNull { it.first } ?: 1.0, xMin + 0.001)
    AccCell(modifier, accEdge, helpId,
        series.joinToString(" · ") { "${it.label} ${it.valueText}" }, onHelp = onHelp) {
        FitText(title.uppercase(Locale.ROOT), 9.5f * fontFactor, Color(0xFFD7E6EF),
            Modifier.fillMaxWidth(), FontWeight.Black, minSp = 7.5f)
        Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 2.dp, vertical = 1.dp)) {
            val left = 3f; val right = size.width - 3f
            val top = 3f; val bottom = size.height - 3f
            // Grid
            for (i in 0..4) {
                val y = top + (bottom - top) * i / 4f
                drawLine(Color.White.copy(alpha = 0.09f), Offset(left, y), Offset(right, y), 1f)
                val x = left + (right - left) * i / 4f
                drawLine(Color.White.copy(alpha = 0.06f), Offset(x, top), Offset(x, bottom), 1f)
            }
            drawLine(Color.White.copy(alpha = 0.28f), Offset(left, bottom), Offset(right, bottom), 1.2f)
            drawLine(Color.White.copy(alpha = 0.28f), Offset(left, top), Offset(left, bottom), 1.2f)
            markerX.forEach { marker ->
                if (marker in xMin..xMax) {
                    val x = left + ((marker - xMin) / (xMax - xMin)).toFloat() * (right - left)
                    drawLine(accYellow.copy(alpha = 0.45f), Offset(x, top), Offset(x, bottom), 1.2f)
                }
            }
            series.forEach { item ->
                val values = item.points.mapNotNull { it.second }
                if (values.isEmpty()) return@forEach
                var yMin = values.min()
                var yMax = values.max()
                if (yMax - yMin < 0.001) { yMax += 0.5; yMin -= 0.5 }
                val pad = (yMax - yMin) * 0.08
                yMin -= pad; yMax += pad
                fun point(p: Pair<Double, Double>): Offset = Offset(
                    left + ((p.first - xMin) / (xMax - xMin)).toFloat() * (right - left),
                    bottom - ((p.second - yMin) / (yMax - yMin)).toFloat() * (bottom - top)
                )
                if (scatter) {
                    item.points.forEach { p ->
                        val value = p.second ?: return@forEach
                        drawCircle(item.color.copy(alpha = 0.78f), 2.2f, point(p.first to value))
                    }
                    // Binned maximum envelope: characteristic curve without hiding raw points.
                    val bins = item.points.mapNotNull { p -> p.second?.let { p.first to it } }
                        .groupBy { ((it.first - xMin) / (xMax - xMin) * 12).toInt().coerceIn(0, 11) }
                        .toSortedMap().values.map { bin -> bin.maxBy { it.second } }
                    if (bins.size > 1) {
                        val path = Path()
                        bins.forEachIndexed { index, p ->
                            val offset = point(p)
                            if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
                        }
                        drawPath(path, Color.White.copy(alpha = 0.85f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f, cap = StrokeCap.Round))
                    }
                } else {
                    var previous: Offset? = null
                    item.points.forEach { p ->
                        val value = p.second
                        if (value == null) {
                            previous = null
                        } else {
                            val current = point(p.first to value)
                            previous?.let {
                                drawLine(item.color, it, current, 2.2f, cap = StrokeCap.Round)
                            }
                            previous = current
                        }
                    }
                }
            }
            if (allPoints.isEmpty()) {
                drawCircle(accEdge, min(size.width, size.height) * 0.08f, center)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            series.forEach { item ->
                Column(Modifier.weight(1f)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Spiega ${item.label}"
                    }
                    .clickable {
                        onHelp(IndicatorHelpCatalog.request(item.helpId, item.valueText, "",
                            "Legenda grafico Accelerazioni; apri solo da fermo o da passeggero."))
                    }
                    .padding(vertical = 1.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    FitText(item.label, 8.5f * fontFactor, item.color,
                        Modifier.fillMaxWidth(), FontWeight.Black, minSp = 7f)
                    FitText(item.valueText, 8.5f * fontFactor, Color.White,
                        Modifier.fillMaxWidth(), FontWeight.Bold, minSp = 7f)
                }
            }
        }
    }
}

@Composable
internal fun AccelerationPanel(
    config: AccelerationConfig,
    onConfig: (AccelerationConfig) -> Unit,
    engine: AccelerationEngine,
    refresh: Int,
    currentSpeedKmh: Double?,
    currentRpm: Double?,
    currentGear: Int?,
    currentGearSource: String,
    currentPowerKw: Double?,
    currentPowerCv: Double?,
    currentTorqueNm: Double?,
    sourceLabel: String,
    profileLabel: String,
    connected: Boolean,
    coreActiveOrNext: Boolean,
    message: String,
    history: List<AccelerationHistoryEntry>,
    onArm: () -> Unit,
    onCancel: () -> Unit,
    onRepeat: () -> Unit,
    onUseCoreNext: () -> Unit
) {
    var selectedHelp by remember { mutableStateOf<IndicatorHelpRequest?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(engine.state, refresh) {
        while (engine.state == AccelerationState.RUNNING || engine.state == AccelerationState.ARMED) {
            nowMs = SystemClock.elapsedRealtime()
            delay(100)
        }
        nowMs = SystemClock.elapsedRealtime()
    }
    val report = engine.report
    val samples = report?.samples ?: engine.samples
    val startMs = samples.firstOrNull()?.elapsedMs
    fun elapsedOf(sample: AccelerationSample): Double =
        if (startMs == null) 0.0 else (sample.elapsedMs - startMs) / 1000.0
    val latest = samples.lastOrNull()
    val displaySpeed = latest?.speedKmh ?: currentSpeedKmh
    val displayRpm = latest?.rpm ?: currentRpm
    val displayGear = latest?.gear ?: currentGear
    val displayPowerKw = report?.peakPowerKw ?: latest?.powerKw ?: currentPowerKw
    val displayPowerCv = report?.peakPowerCv ?: latest?.powerCv ?: currentPowerCv
    val displayTorque = report?.peakTorqueNm ?: latest?.torqueNm ?: currentTorqueNm
    val elapsed = report?.durationSec ?: engine.elapsedSec(nowMs)
    val best = AccelerationHistoryStore.best(history, config,
        sourceLabel.substringBefore(" ").uppercase(Locale.ROOT).takeIf { it == "OBD" || it == "SIM" })
    val stateText = when (engine.state) {
        AccelerationState.IDLE -> "PRONTO"
        AccelerationState.ARMED -> "ARMATO"
        AccelerationState.RUNNING -> "IN CORSO"
        AccelerationState.COMPLETED -> "REPORT"
        AccelerationState.CANCELLED -> "ANNULLATO"
        AccelerationState.INCOMPLETE -> "INCOMPLETO"
    }
    val qualityText = report?.let {
        "${it.sampleRateHz.fmt(1)} Hz · ±${it.timingUncertaintySec.fmt(2)} s"
    } ?: if (coreActiveOrNext) "Core rapido" else "Core consigliato"

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF08111A)).padding(3.dp)) {
        val fontScale = LocalDensity.current.fontScale
        val layout = accelerationLayout(maxWidth.value, maxHeight.value, fontScale)
        val fontFactor = fullscreenFontFactor(fontScale)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Safety: one complete short line, always visible.
            AccCell(Modifier.fillMaxWidth().weight(layout.safetyWeight), accRed,
                "accel_safety", "Area chiusa/legale · passeggero · nessuna interazione in movimento",
                onHelp = { selectedHelp = it }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FitText("⚠ AREA CHIUSA/LEGALE · PASSEGGERO · NON TOCCARE",
                        11f * fontFactor, Color.White, Modifier.fillMaxWidth(),
                        FontWeight.Black, minSp = 8f)
                }
            }

            // Controls get dedicated rows in portrait: range, presets, actions.
            AccCell(Modifier.fillMaxWidth().weight(layout.controlsWeight), accCyan,
                "accel_range", config.label, qualityText, onHelp = { selectedHelp = it }) {
                val statusText = when {
                    message.isNotEmpty() -> message
                    !connected -> "Collega OBD Core rapido o avvia SIM"
                    !coreActiveOrNext -> "Core rapido consigliato da fermo"
                    else -> "$sourceLabel · $profileLabel · ${engine.reason.ifEmpty { "Pronto ad armare" }}"
                }
                if (layout.landscape) {
                    Row(Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Stepper("INIZIO", config.startKmh, !engine.active, fontFactor,
                            onMinus = { onConfig(config.withStart(config.startKmh - 10)) },
                            onPlus = { onConfig(config.withStart(config.startKmh + 10)) },
                            modifier = Modifier.weight(1.15f))
                        Stepper("FINALE", config.finalKmh, !engine.active, fontFactor,
                            onMinus = { onConfig(config.withFinal(config.finalKmh - 10)) },
                            onPlus = { onConfig(config.withFinal(config.finalKmh + 10)) },
                            modifier = Modifier.weight(1.15f))
                        Column(Modifier.weight(1.7f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Preset("0–60", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(0, 60)) }
                                Preset("0–100", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(0, 100)) }
                                Preset("40–100", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(40, 100)) }
                                Preset("60–120", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(60, 120)) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (engine.active) {
                                    Button(onClick = onCancel, modifier = Modifier.weight(1f).height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accRed),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)) {
                                        FitText("ANNULLA", 11f * fontFactor, Color.White,
                                            Modifier.fillMaxWidth(), FontWeight.Black, minSp = 8f)
                                    }
                                } else {
                                    Button(onClick = onArm, enabled = connected,
                                        modifier = Modifier.weight(1.25f).height(32.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accGreen,
                                            contentColor = Color(0xFF062016)),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)) {
                                        FitText("▶ ARMA TEST", 11f * fontFactor, Color(0xFF062016),
                                            Modifier.fillMaxWidth(), FontWeight.Black, minSp = 8f)
                                    }
                                    OutlinedButton(onClick = onRepeat, modifier = Modifier.weight(0.75f).height(32.dp),
                                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 1.dp)) {
                                        FitText("RIPETI", 10f * fontFactor, accCyan,
                                            Modifier.fillMaxWidth(), FontWeight.Bold, minSp = 8f)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().weight(0.42f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Stepper("INIZIO", config.startKmh, !engine.active, fontFactor,
                            onMinus = { onConfig(config.withStart(config.startKmh - 10)) },
                            onPlus = { onConfig(config.withStart(config.startKmh + 10)) },
                            modifier = Modifier.weight(1f))
                        Stepper("FINALE", config.finalKmh, !engine.active, fontFactor,
                            onMinus = { onConfig(config.withFinal(config.finalKmh - 10)) },
                            onPlus = { onConfig(config.withFinal(config.finalKmh + 10)) },
                            modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().weight(0.25f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Preset("0–60", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(0, 60)) }
                        Preset("0–100", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(0, 100)) }
                        Preset("40–100", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(40, 100)) }
                        Preset("60–120", !engine.active, fontFactor, Modifier.weight(1f)) { onConfig(AccelerationConfig(60, 120)) }
                    }
                    Row(Modifier.fillMaxWidth().weight(0.33f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (engine.active) {
                            Button(onClick = onCancel, modifier = Modifier.weight(1.35f).fillMaxHeight(),
                                colors = ButtonDefaults.buttonColors(containerColor = accRed),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)) {
                                FitText("ANNULLA", 12f * fontFactor, Color.White,
                                    Modifier.fillMaxWidth(), FontWeight.Black, minSp = 9f)
                            }
                        } else {
                            Button(onClick = onArm, enabled = connected,
                                modifier = Modifier.weight(1.35f).fillMaxHeight(),
                                colors = ButtonDefaults.buttonColors(containerColor = accGreen,
                                    contentColor = Color(0xFF062016)),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)) {
                                FitText("▶ ARMA TEST", 12f * fontFactor, Color(0xFF062016),
                                    Modifier.fillMaxWidth(), FontWeight.Black, minSp = 9f)
                            }
                            OutlinedButton(onClick = onRepeat,
                                modifier = Modifier.weight(0.75f).fillMaxHeight(),
                                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 1.dp)) {
                                FitText("RIPETI", 11f * fontFactor, accCyan,
                                    Modifier.fillMaxWidth(), FontWeight.Bold, minSp = 8f)
                            }
                        }
                    }
                }
                Text(statusText,
                    color = if (coreActiveOrNext) muted else accYellow,
                    fontSize = (8.5f * fontFactor).sp, lineHeight = (9.5f * fontFactor).sp,
                    textAlign = TextAlign.Center, maxLines = 2, softWrap = true,
                    overflow = TextOverflow.Visible, modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = !connected || !coreActiveOrNext) { onUseCoreNext() })
            }

            // Headline metrics: 3x2 portrait, 6x1 landscape. No essential ellipsis.
            val headline: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> AccMetric(stateText, elapsed?.let { it.fmt(2) } ?: "—", "secondi · ${config.label}",
                    "accel_time", m, if (engine.state == AccelerationState.COMPLETED) accGreen else accYellow,
                    fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Velocità", displaySpeed.fmt(0), "km/h → ${config.finalKmh}",
                    "speed", m, accCyan, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Giri · marcia", "${displayRpm.fmt(0)} · ${displayGear?.toString() ?: "—"}",
                    currentGearSource.ifEmpty { "rpm · marcia" }, "gear", m, accViolet,
                    fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Distanza", (report?.distanceM ?: engine.distanceM).fmt(0), "metri",
                    "accel_distance", m, accOrange, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Accel. max", (report?.maxAccelerationMs2 ?: engine.maxAccelerationMs2).fmt(2),
                    "m/s² · ${(report?.maxG ?: engine.maxAccelerationMs2?.div(9.80665)).fmt(2)} g",
                    "accel_g", m, accRed, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Potenza", displayPowerCv.fmt(0), "CV stimati · ${displayPowerKw.fmt(0)} kW",
                    "power", m, accGreen, fontFactor) { selectedHelp = it } }
            )
            if (layout.landscape) {
                Row(Modifier.fillMaxWidth().weight(layout.headlineWeight),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    headline.forEach { metric -> metric(Modifier.weight(1f).fillMaxHeight()) }
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(layout.headlineWeight),
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        headline.take(3).forEach { metric -> metric(Modifier.weight(1f).fillMaxHeight()) }
                    }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        headline.drop(3).forEach { metric -> metric(Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }

            // Splits every 10 km/h.
            AccCell(Modifier.fillMaxWidth().weight(layout.splitsWeight), accYellow,
                "accel_split", engine.liveSplits.joinToString(" · ") {
                    "${it.targetKmh}: ${it.cumulativeSec.fmt(2)} s"
                }.ifEmpty { "Nessuno split ancora" }, onHelp = { selectedHelp = it }) {
                FitText("SPLIT OGNI 10 KM/H · CUMULATIVO / TRATTO", 8.5f * fontFactor,
                    muted, Modifier.fillMaxWidth(), FontWeight.Black, minSp = 7f)
                val targets = config.splitTargets
                val rows = if (targets.size > 10) 2 else 1
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in 0 until rows) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            val rowTargets = targets.filterIndexed { index, _ -> index % rows == row }
                            rowTargets.forEach { target ->
                                val split = engine.liveSplits.firstOrNull { it.targetKmh == target }
                                Surface(Modifier.weight(1f).fillMaxHeight(),
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (split == null) Color(0xFF16232D) else Color(0xFF123B2A),
                                    border = androidx.compose.foundation.BorderStroke(1.dp,
                                        if (split == null) accEdge else accGreen)) {
                                    Column(Modifier.fillMaxSize().padding(1.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center) {
                                        Text("$target", color = Color.White,
                                            fontSize = (10f * fontFactor).sp, lineHeight = (10f * fontFactor).sp,
                                            fontWeight = FontWeight.Black, maxLines = 1)
                                        Text(split?.let { "${it.cumulativeSec.fmt(2)}s" } ?: "—",
                                            color = if (split == null) muted else accGreen,
                                            fontSize = (8.5f * fontFactor).sp, lineHeight = (9f * fontFactor).sp,
                                            fontWeight = FontWeight.Bold, maxLines = 1)
                                        if (rows == 1) Text(split?.let { "+${it.segmentSec.fmt(2)}" } ?: "",
                                            color = muted, fontSize = (7.5f * fontFactor).sp,
                                            lineHeight = (8f * fontFactor).sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Four graphs: 2x2 portrait, 4 across landscape.
            val splitMarkers = engine.liveSplits.map { it.cumulativeSec }
            val gearMarkers = engine.liveGearChanges.map { it.atSec }
            val timeMarkers = (splitMarkers + gearMarkers).distinct()
            val graphs: List<@Composable (Modifier) -> Unit> = listOf(
                { modifier ->
                    AccGraph("Tempo–velocità", "accel_curve_time_speed", listOf(
                        AccSeries("Velocità", accCyan,
                            samples.map { elapsedOf(it) to it.speedKmh }, "speed",
                            "${displaySpeed.fmt(0)} km/h"),
                        AccSeries("Giri/100", accViolet,
                            samples.map { elapsedOf(it) to it.rpm?.div(100.0) }, "rpm",
                            "${displayRpm.fmt(0)} rpm")
                    ), timeMarkers, modifier = modifier, fontFactor = fontFactor) { selectedHelp = it }
                },
                { modifier ->
                    AccGraph("Tempo–potenza", "accel_curve_time_power", listOf(
                        AccSeries("Potenza", accGreen,
                            samples.map { elapsedOf(it) to it.powerKw }, "power",
                            "${displayPowerKw.fmt(0)} kW"),
                        AccSeries("Coppia", accOrange,
                            samples.map { elapsedOf(it) to it.torqueNm }, "torque",
                            "${displayTorque.fmt(0)} Nm")
                    ), timeMarkers, modifier = modifier, fontFactor = fontFactor) { selectedHelp = it }
                },
                { modifier ->
                    AccGraph("Giri–velocità", "accel_curve_rpm_speed", listOf(
                        AccSeries("Giri → velocità", accCyan,
                            samples.mapNotNull { sample -> sample.rpm?.let { it to sample.speedKmh } },
                            "accel_curve_rpm_speed", "${displayRpm.fmt(0)} rpm")
                    ), modifier = modifier, fontFactor = fontFactor) { selectedHelp = it }
                },
                { modifier ->
                    AccGraph("Potenza–giri", "accel_curve_power_rpm", listOf(
                        AccSeries("Potenza", accGreen,
                            samples.mapNotNull { sample ->
                                val rpm = sample.rpm; val power = sample.powerKw
                                if (rpm == null || power == null) null else rpm to power
                            }, "accel_curve_power_rpm", "${displayPowerCv.fmt(0)} CV · ${displayPowerKw.fmt(0)} kW"),
                        AccSeries("Coppia", accOrange,
                            samples.mapNotNull { sample ->
                                val rpm = sample.rpm; val torque = sample.torqueNm
                                if (rpm == null || torque == null) null else rpm to torque
                            }, "torque", "${displayTorque.fmt(0)} Nm")
                    ), scatter = true, modifier = modifier, fontFactor = fontFactor) { selectedHelp = it }
                }
            )
            if (layout.landscape) {
                Row(Modifier.fillMaxWidth().weight(layout.graphsWeight),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    graphs.forEach { graph -> graph(Modifier.weight(1f).fillMaxHeight()) }
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(layout.graphsWeight),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        graphs[0](Modifier.weight(1f).fillMaxHeight())
                        graphs[1](Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        graphs[2](Modifier.weight(1f).fillMaxHeight())
                        graphs[3](Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            // Parameters/report summary. Every cell is tappable.
            val params: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> AccMetric("MAP/Boost", "${latest?.mapKpa.fmt(0)}/${latest?.boostRequestedKpa.fmt(0)}",
                    "kPa", "map", m, accCyan, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Rail/Pedale", "${latest?.railBar.fmt(0)} · ${latest?.pedalPct.fmt(0)}%",
                    "bar · %", "rail", m, accOrange, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("MAF/EGT", "${latest?.mafGps.fmt(1)} · ${latest?.egtC.fmt(0)}°",
                    "g/s · °C", "maf", m, accViolet, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Acqua/Olio", "${latest?.coolantC.fmt(0)}°/${latest?.oilC.fmt(0)}°",
                    "°C", "coolant", m, accCyan, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Tensioni", "${latest?.ecuVoltage.fmt(1)}/${latest?.adapterVoltage.fmt(1)}",
                    "V ECU/adattatore", "ecu_voltage", m, accYellow, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("DPF", "${latest?.dpfTriggerPct.fmt(0)}% · ${latest?.dpfPmGL.fmt(2)}",
                    "trigger · g/L", "dpf_trigger", m, accOrange, fontFactor) { selectedHelp = it } },
                { m -> AccMetric("Qualità", qualityText, "${report?.sampleCount ?: samples.size} campioni",
                    "accel_quality", m, accGreen, fontFactor) { selectedHelp = it } },
                { m ->
                    AccCell(m, accYellow, "accel_history",
                        best?.let { "Migliore ${it.label}: ${it.durationSec.fmt(2)} s (${it.source})" }
                            ?: "Nessun migliore salvato per ${config.label}",
                        onHelp = { selectedHelp = it }) {
                        FitText("MIGLIORE", 9f * fontFactor, muted,
                            Modifier.fillMaxWidth(), FontWeight.Black, minSp = 7f)
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            FitText(best?.let { "${it.durationSec.fmt(2)} s" } ?: "—",
                                19f * fontFactor, Color.White, Modifier.fillMaxWidth(),
                                FontWeight.Black, minSp = 9f)
                        }
                        FitText("tocca: storico", 8.5f * fontFactor, accYellow,
                            Modifier.fillMaxWidth().clickable { showDetails = true },
                            FontWeight.Bold, minSp = 7f)
                    }
                }
            )
            if (layout.landscape) {
                Row(Modifier.fillMaxWidth().weight(layout.paramsWeight),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    params.forEach { param -> param(Modifier.weight(1f).fillMaxHeight()) }
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(layout.paramsWeight),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        params.take(4).forEach { param -> param(Modifier.weight(1f).fillMaxHeight()) }
                    }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        params.drop(4).forEach { param -> param(Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }

    IndicatorHelpDialog(selectedHelp) { selectedHelp = null }
    if (showDetails) {
        AccelerationDetailsDialog(
            config = config, engine = engine, report = report, history = history,
            onDismiss = { showDetails = false }
        )
    }
}

@Composable
private fun Stepper(
    label: String, value: Int, enabled: Boolean, fontFactor: Float,
    onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FitText(label, 9f * fontFactor, muted, Modifier.fillMaxWidth(),
            FontWeight.Black, minSp = 7.5f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            OutlinedButton(onClick = onMinus, enabled = enabled,
                modifier = Modifier.weight(0.55f).height(34.dp),
                contentPadding = PaddingValues(0.dp)) {
                FitText("−10", 12f * fontFactor, accCyan, Modifier.fillMaxWidth(), FontWeight.Black, minSp = 9f)
            }
            FitText("$value", 22f * fontFactor, Color.White, Modifier.weight(0.75f),
                FontWeight.Black, minSp = 12f)
            OutlinedButton(onClick = onPlus, enabled = enabled,
                modifier = Modifier.weight(0.55f).height(34.dp),
                contentPadding = PaddingValues(0.dp)) {
                FitText("+10", 12f * fontFactor, accCyan, Modifier.fillMaxWidth(), FontWeight.Black, minSp = 9f)
            }
        }
        FitText("km/h", 8.5f * fontFactor, accCyan, Modifier.fillMaxWidth(),
            FontWeight.Bold, minSp = 7f)
    }
}

@Composable
private fun Preset(
    label: String, enabled: Boolean, fontFactor: Float,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxHeight(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 1.dp)) {
        FitText(label, 11f * fontFactor, accCyan, Modifier.fillMaxWidth(), FontWeight.Black, minSp = 8f)
    }
}

@Composable
private fun AccelerationDetailsDialog(
    config: AccelerationConfig,
    engine: AccelerationEngine,
    report: AccelerationReport?,
    history: List<AccelerationHistoryEntry>,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report accelerazione ${config.label}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sicurezza: solo area chiusa/legale, passeggero, nessuna interazione in movimento.",
                    color = accRed, fontWeight = FontWeight.Bold)
                if (report == null) {
                    Text(engine.reason.ifEmpty { "Nessun report completato. Arma un test da fermo o da passeggero." })
                } else {
                    Text("Stato: ${report.state} · ${report.reason}")
                    Text("Tempo: ${report.durationSec.fmt(3)} s ±${report.timingUncertaintySec.fmt(3)} s · " +
                        "distanza ${report.distanceM.fmt(1)} m · sorgente ${report.source} · profilo ${report.profile}")
                    Text("Partenza: ${report.startMethod}")
                    Text("Accelerazione media ${report.meanAccelerationMs2.fmt(2)} m/s² (${report.meanG.fmt(2)} g); " +
                        "massima filtrata ${report.maxAccelerationMs2.fmt(2)} m/s² (${report.maxG.fmt(2)} g).")
                    Text("Potenza stimata: picco ${report.peakPowerCv.fmt(1)} CV (${report.peakPowerKw.fmt(1)} kW), " +
                        "media ${report.meanPowerCv.fmt(1)} CV (${report.meanPowerKw.fmt(1)} kW). " +
                        "Coppia stimata: picco ${report.peakTorqueNm.fmt(0)} Nm, media ${report.meanTorqueNm.fmt(0)} Nm. Non è banco prova.")
                    Text("Qualità: ${report.sampleCount} campioni, ${report.sampleRateHz.fmt(2)} Hz, " +
                        "intervallo mediano ${report.medianIntervalMs.fmt(0)} ms, latenza velocità mediana " +
                        "${report.medianLatencyMs.fmt(0)} ms.")
                    Text("Split ogni 10 km/h", fontWeight = FontWeight.Black)
                    report.splits.forEach { split ->
                        Text("${split.targetKmh} km/h · cumulativo ${split.cumulativeSec.fmt(3)} s · " +
                            "tratto ${split.segmentSec.fmt(3)} s · ${split.distanceM.fmt(1)} m · " +
                            "giri ${split.rpm.fmt(0)} · marcia ${split.gear ?: "—"} · potenza ${split.powerKw.fmt(1)} kW")
                    }
                    Text("Cambi marcia", fontWeight = FontWeight.Black)
                    if (report.gearChanges.isEmpty()) Text("Nessun cambio rilevato (o marcia non disponibile).")
                    report.gearChanges.forEach { change ->
                        Text("${change.atSec.fmt(2)} s · ${change.fromGear}→${change.toGear} · " +
                            "${change.speedKmh.fmt(0)} km/h · ${change.rpm.fmt(0)} rpm")
                    }
                    Text("Parametri min/media/max", fontWeight = FontWeight.Black)
                    report.channels.forEach { (name, stats) ->
                        if (stats.count > 0) Text("$name: ${stats.min.fmt(2)} / ${stats.mean.fmt(2)} / " +
                            "${stats.max.fmt(2)} (${stats.count} campioni)")
                    }
                    Text("Export: usa ⇪ Esporta nella barra fullscreen; lo ZIP contiene accelerazioni/*.json e *.csv, senza GPS/VIN.")
                }
                Text("Storico locale", fontWeight = FontWeight.Black)
                if (history.isEmpty()) Text("Nessun test completato salvato.")
                history.take(20).forEach { entry ->
                    Text("${dateFormat.format(Date(entry.finishedUtcMs))} · ${entry.label} · " +
                        "${entry.durationSec.fmt(2)} s · ${entry.distanceM.fmt(0)} m · " +
                        "picco ${entry.peakPowerCv.fmt(0)} CV · ${entry.source} ${entry.profile} · " +
                        "${entry.sampleRateHz.fmt(1)} Hz")
                }
                val best = AccelerationHistoryStore.best(history, config)
                if (best != null) Text("Migliore ${config.label}: ${best.durationSec.fmt(2)} s " +
                    "(${best.source}, ${best.profile}). Confronta solo condizioni e qualità simili.",
                    fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } }
    )
}
