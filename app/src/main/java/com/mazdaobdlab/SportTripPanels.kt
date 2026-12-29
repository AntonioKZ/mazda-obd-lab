package com.mazdaobdlab

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val panelColor = Color(0xFF172730)
private val trackColor = Color(0xFF31424E)

@Composable
private fun FullCell(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(13.dp), color = panelColor) {
        Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 4.dp), content = content)
    }
}

@Composable
private fun Gauge(
    label: String, value: Double?, min: Double, max: Double, unit: String,
    digits: Int = 0, modifier: Modifier = Modifier, redFrom: Double? = null,
    qualityText: String = "", fontFactor: Float = 1f, showDetails: Boolean = true
) {
    FullCell(modifier) {
        Text(label, color = muted, fontSize = (11f * fontFactor).sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = minOf(11.dp.toPx(), size.minDimension * 0.10f).coerceAtLeast(5.dp.toPx())
                val diameter = (size.minDimension - stroke - 4.dp.toPx()).coerceAtLeast(20f)
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                drawArc(trackColor, 135f, 270f, false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
                val fraction = value?.let { ((it - min) / (max - min)).coerceIn(0.0, 1.0) } ?: 0.0
                val color = if (redFrom != null && (value ?: min) >= redFrom) Color(0xFFFF8A80) else aqua
                if (value != null) drawArc(color, 135f, (270.0 * fraction).toFloat(), false,
                    topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val angle = Math.toRadians(135.0 + 270.0 * fraction)
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = diameter / 2f - stroke * 0.85f
                drawLine(color, center,
                    Offset(center.x + (radius * cos(angle)).toFloat(),
                        center.y + (radius * sin(angle)).toFloat()),
                    strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color, 5.dp.toPx(), center)
            }
        }
        Text("${value?.fmt(digits) ?: "—"} $unit", fontSize = (20f * fontFactor).sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        if (showDetails && qualityText.isNotEmpty()) Text(qualityText, color = muted,
            fontSize = (8.5f * fontFactor).sp, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun MiniMetric(
    label: String, value: String, detail: String = "", modifier: Modifier = Modifier,
    fontFactor: Float = 1f, showDetails: Boolean = true, valueSize: Float = 18f
) {
    FullCell(modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text(label, color = muted, fontSize = (9.5f * fontFactor).sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = (valueSize * fontFactor).sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showDetails && detail.isNotEmpty()) Text(detail, color = muted,
                fontSize = (8.5f * fontFactor).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun quality(timed: TimedValue?, now: Long): String {
    if (timed == null || timed.value == null) return "nessun dato"
    val age = timed.ageMs(now)?.let { "%.1f s".format(Locale.ROOT, it / 1000.0) } ?: "età n/d"
    return "${timed.effectiveQuality(now).name} · $age"
}

@Composable
internal fun SportPanel(
    timedValues: Map<Int, TimedValue>,
    signalTimed: Map<String, TimedValue>,
    dieselTimed: Map<Diesel, TimedValue>,
    adapterVoltage: Double?,
    gearEstimate: GearEstimate,
    actualGear: Int?,
    actualGearFresh: Boolean,
    instantConsumptionL100: Double? = null
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(500L) } }
    val speed = timedValues[0x0D]; val rpm = timedValues[0x0C]
    val coolant = timedValues[0x05]; val oil = timedValues[0x5C]
    val pedal = timedValues[0x49]; val ecuVoltage = timedValues[0x42]
    val map = signalTimed["0187_map_a_kpa"]; val boost = signalTimed["0170_cmd_kpa"]
    val rail = signalTimed["016D_act_kpa"]; val egt = signalTimed["0178_egt1_c"]
    val trigger = signalTimed["018B_regen_trigger_pct"]
    val pm = dieselTimed[Diesel.PM]; val regenDistance = dieselTimed[Diesel.DISTANCE]
    val regenCount = dieselTimed[Diesel.COUNT]
    val gearLabel = when {
        actualGearFresh && actualGear != null -> if (actualGear == 0) "N" else actualGear.toString()
        else -> gearEstimate.label
    }
    val gearSource = when {
        actualGearFresh && actualGear != null -> "letta da 01A4"
        else -> "${gearEstimate.source} · ${gearEstimate.confidencePercent}%"
    }
    val metrics = listOf(
        Triple("MAP", "${map?.value.fmt(0)} kPa", quality(map, now)),
        Triple("Boost richiesto", "${boost?.value.fmt(0)} kPa", quality(boost, now)),
        Triple("Rail", rail?.value?.let { "%.0f bar".format(Locale.ROOT, it / 100.0) } ?: "— bar", quality(rail, now)),
        Triple("Pedale", "${pedal?.value.fmt(0)} %", quality(pedal, now)),
        Triple("EGT1", "${egt?.value.fmt(0)} °C", quality(egt, now)),
        Triple("Consumo ist.", "${instantConsumptionL100.fmt(1)} L/100", "stima"),
        Triple("Tensione ECU", "${ecuVoltage?.value.fmt(2)} V", quality(ecuVoltage, now)),
        Triple("Adattatore", adapterVoltage?.let { "%.1f V".format(Locale.ROOT, it) } ?: "— V", "ATRV"),
        Triple("DPF trigger", "${trigger?.value.fmt(1)} %", quality(trigger, now)),
        Triple("DPF PM_ACC", "${pm?.value.fmt(3)} g/L", quality(pm, now)),
        Triple("Da rigeneraz.", "${regenDistance?.value.fmt(1)} km", quality(regenDistance, now)),
        Triple("Rigenerazioni", regenCount?.value?.fmt(0) ?: "—", quality(regenCount, now))
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = sportFullscreenLayout(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
        val gap = layout.gapDp.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            if (!layout.landscape) {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h", modifier = Modifier.weight(1f).fillMaxHeight(),
                        qualityText = quality(speed, now), fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    FullCell(Modifier.weight(0.82f).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("MARCIA", color = muted, fontSize = (11f * layout.fontFactor).sp, fontWeight = FontWeight.Bold)
                            Text(gearLabel, fontSize = (62f * layout.fontFactor).sp, fontWeight = FontWeight.Bold,
                                color = if (actualGearFresh) aqua else amber, maxLines = 1)
                            Text(gearSource, color = muted, fontSize = (8.5f * layout.fontFactor).sp,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Gauge("Giri", rpm?.value, 0.0, 5000.0, "rpm", modifier = Modifier.weight(1f).fillMaxHeight(),
                        redFrom = 4200.0, qualityText = quality(rpm, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                }
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[1]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Acqua", coolant?.value, 0.0, 130.0, "°C", modifier = Modifier.weight(1f).fillMaxHeight(),
                        redFrom = 105.0, qualityText = quality(coolant, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    Gauge("Olio", oil?.value, 0.0, 150.0, "°C", modifier = Modifier.weight(1f).fillMaxHeight(),
                        redFrom = 120.0, qualityText = quality(oil, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    MiniMetric("Rapporto giri/vel.", gearEstimate.rpmPerKmh?.let {
                        "%.1f".format(Locale.ROOT, it) } ?: "—", "rpm per km/h · stima marcia",
                        Modifier.weight(0.82f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 20f)
                }
                metrics.chunked(4).forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth().weight(layout.rowWeights[index + 2]),
                        horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { (label, value, detail) ->
                            MiniMetric(label, value, detail, Modifier.weight(1f).fillMaxHeight(),
                                layout.fontFactor, layout.showDetails, 17f)
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h", modifier = Modifier.weight(1f).fillMaxHeight(),
                        qualityText = quality(speed, now), fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    FullCell(Modifier.weight(0.72f).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("MARCIA", color = muted, fontSize = (11f * layout.fontFactor).sp, fontWeight = FontWeight.Bold)
                            Text(gearLabel, fontSize = (58f * layout.fontFactor).sp, fontWeight = FontWeight.Bold,
                                color = if (actualGearFresh) aqua else amber, maxLines = 1)
                            Text(gearSource, color = muted, fontSize = (8.5f * layout.fontFactor).sp,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Gauge("Giri", rpm?.value, 0.0, 5000.0, "rpm", modifier = Modifier.weight(1f).fillMaxHeight(),
                        redFrom = 4200.0, qualityText = quality(rpm, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    Gauge("Acqua", coolant?.value, 0.0, 130.0, "°C", modifier = Modifier.weight(0.82f).fillMaxHeight(),
                        redFrom = 105.0, qualityText = quality(coolant, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                    Gauge("Olio", oil?.value, 0.0, 150.0, "°C", modifier = Modifier.weight(0.82f).fillMaxHeight(),
                        redFrom = 120.0, qualityText = quality(oil, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails)
                }
                Column(Modifier.fillMaxWidth().weight(layout.rowWeights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    metrics.chunked(6).forEach { row ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { (label, value, detail) ->
                                MiniMetric(label, value, detail, Modifier.weight(1f).fillMaxHeight(),
                                    layout.fontFactor, layout.showDetails, 16f)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun durationText(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d:%02d".format(Locale.ROOT, totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
}

@Composable
private fun ConsumptionCard(
    title: String, summary: ConsumptionSummary, pricePerLitre: Double?,
    modifier: Modifier = Modifier, fontFactor: Float = 1f, showDetails: Boolean = true,
    columns: Int = 4
) {
    FullCell(modifier) {
        Text(title, fontSize = (14f * fontFactor).sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        val rows = listOf(
            "Km" to "%.2f".format(Locale.ROOT, summary.distanceKm),
            "Consumo medio" to "${summary.averageConsumptionL100.fmt(2)} L/100",
            "Litri stimati" to "%.3f L".format(Locale.ROOT, summary.litresUsed),
            "Costo stimato" to (ConsumptionMath.cost(summary.litresUsed, pricePerLitre)
                ?.let { "%.2f €".format(Locale.ROOT, it) } ?: "— €"),
            "Tempo" to durationText(summary.elapsedMs),
            "In movimento" to durationText(summary.movingMs),
            "Velocità media" to "${summary.averageSpeedKmh.fmt(1)} km/h",
            "Max / soste" to "%.0f km/h · %d".format(Locale.ROOT, summary.maxSpeedKmh, summary.stops)
        )
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (label, value) ->
                        MiniMetric(label, value, modifier = Modifier.weight(1f).fillMaxHeight(),
                            fontFactor = fontFactor, showDetails = showDetails, valueSize = 15f)
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ConsumptionPanel(
    session: ConsumptionSummary,
    trip: ConsumptionSummary,
    refuel: ConsumptionSummary,
    previousTrip: ConsumptionSummary?,
    baselineAverageL100: Double?,
    baselineLabel: String,
    instantL100: Double?,
    flowLph: Double?,
    flowSource: String,
    fuelLevelPercent: Double?,
    pricePerLitre: Double?,
    tankCapacityLitres: Double,
    dpfDistanceKm: Double?,
    dpfRegenCount: Double?,
    onPriceChanged: (Double?) -> Unit,
    onCapacityChanged: (Double) -> Unit,
    onResetSession: () -> Unit,
    onResetTrip: () -> Unit,
    onResetRefuel: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }
    var priceText by remember(pricePerLitre, showSettings) { mutableStateOf(pricePerLitre?.toString().orEmpty()) }
    var capacityText by remember(tankCapacityLitres, showSettings) { mutableStateOf(tankCapacityLitres.toString()) }
    val range = ConsumptionMath.estimatedRangeKm(fuelLevelPercent, tankCapacityLitres,
        trip.averageConsumptionL100 ?: session.averageConsumptionL100 ?: baselineAverageL100)
    val litresInTank = ConsumptionMath.estimatedLitresInTank(fuelLevelPercent, tankCapacityLitres)
    val delta = if (trip.averageConsumptionL100 != null && previousTrip?.averageConsumptionL100 != null)
        trip.averageConsumptionL100!! - previousTrip.averageConsumptionL100!! else null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = consumptionFullscreenLayout(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
        val gap = layout.gapDp.dp
        val topMetrics = listOf(
            Triple("Consumo istantaneo", "${instantL100.fmt(1)} L/100", "stima · >5 km/h"),
            Triple("Portata", "${flowLph.fmt(2)} L/h", flowSource),
            Triple("Livello serbatoio", "${fuelLevelPercent.fmt(0)} %",
                litresInTank?.let { "≈ %.1f L".format(Locale.ROOT, it) } ?: "litri n/d"),
            Triple("Autonomia stimata", range?.let { "%.0f km".format(Locale.ROOT, it) } ?: "— km",
                "livello/capacità/consumo")
        )
        val bottomMetrics = listOf(
            Triple("DPF da rigenerazione", "${dpfDistanceKm.fmt(1)} km", "contatore ${dpfRegenCount.fmt(0)}"),
            Triple("Baseline", "${baselineAverageL100.fmt(2)} L/100", baselineLabel),
            Triple("Viaggio precedente", previousTrip?.let {
                "%.1f km · %s L/100".format(Locale.ROOT, it.distanceKm, it.averageConsumptionL100.fmt(2)) } ?: "—",
                "Δ attuale ${delta?.let { "%+.2f".format(Locale.ROOT, it) } ?: "n/d"} L/100")
        )
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                topMetrics.forEach { (label, value, detail) ->
                    MiniMetric(label, value, detail, Modifier.weight(1f).fillMaxHeight(),
                        layout.fontFactor, layout.showDetails, 19f)
                }
            }
            if (!layout.landscape) {
                Column(Modifier.fillMaxWidth().weight(layout.rowWeights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    ConsumptionCard("Sessione connessione", session, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4)
                    ConsumptionCard("Viaggio", trip, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4)
                    ConsumptionCard("Da ultimo rifornimento", refuel, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4)
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[1]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    ConsumptionCard("Sessione", session, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2)
                    ConsumptionCard("Viaggio", trip, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2)
                    ConsumptionCard("Rifornimento", refuel, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2)
                }
            }
            Row(Modifier.fillMaxWidth().weight(layout.rowWeights[2]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                bottomMetrics.forEach { (label, value, detail) ->
                    MiniMetric(label, value, detail, Modifier.weight(1f).fillMaxHeight(),
                        layout.fontFactor, layout.showDetails, 16f)
                }
                Button(onClick = { showSettings = true }, modifier = Modifier.weight(0.78f).fillMaxHeight(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                    Text("Impostazioni\nreset", textAlign = TextAlign.Center,
                        fontSize = (12f * layout.fontFactor).sp, lineHeight = (14f * layout.fontFactor).sp)
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Consumi · impostazioni e reset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stime da velocità/portata integrate, non misure alla pompa. Il livello 012F può oscillare.",
                        color = muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(priceText, {
                        priceText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8)
                    }, label = { Text("Prezzo gasolio €/L") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(capacityText, {
                        capacityText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                    }, label = { Text("Capacità serbatoio L") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        onPriceChanged(priceText.replace(',', '.').toDoubleOrNull())
                        capacityText.replace(',', '.').toDoubleOrNull()
                            ?.takeIf { it in 10.0..120.0 }?.let(onCapacityChanged)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Salva prezzo e capacità") }
                    HorizontalDivider()
                    OutlinedButton(onClick = { onResetSession(); showSettings = false },
                        modifier = Modifier.fillMaxWidth()) { Text("Reset sessione") }
                    OutlinedButton(onClick = { onResetTrip(); showSettings = false },
                        modifier = Modifier.fillMaxWidth()) { Text("Reset viaggio (conserva precedente)") }
                    OutlinedButton(onClick = { onResetRefuel(); showSettings = false },
                        modifier = Modifier.fillMaxWidth()) { Text("Ho rifornito: reset rifornimento") }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Chiudi") } }
        )
    }
}
