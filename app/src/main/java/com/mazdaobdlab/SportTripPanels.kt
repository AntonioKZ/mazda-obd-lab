package com.mazdaobdlab

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun Gauge(
    label: String, value: Double?, min: Double, max: Double, unit: String,
    digits: Int = 0, modifier: Modifier = Modifier, redFrom: Double? = null,
    qualityText: String = ""
) {
    LabCard {
        Box(modifier.height(168.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                val stroke = 14.dp.toPx()
                val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                val topLeft = Offset((size.width - arcSize.width) / 2, (size.height - arcSize.height) / 2)
                drawArc(Color(0xFF31424E), 135f, 270f, false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round))
                val fraction = value?.let { ((it - min) / (max - min)).coerceIn(0.0, 1.0) } ?: 0.0
                val color = if (redFrom != null && (value ?: min) >= redFrom) Color(0xFFFF8A80) else aqua
                if (value != null) drawArc(color, 135f, (270.0 * fraction).toFloat(), false,
                    topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val angle = Math.toRadians(135.0 + 270.0 * fraction)
                val center = Offset(size.width / 2, size.height / 2)
                val radius = arcSize.minDimension / 2 - stroke
                drawLine(color, center,
                    Offset(center.x + (radius * cos(angle)).toFloat(),
                        center.y + (radius * sin(angle)).toFloat()),
                    strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color, 6.dp.toPx(), center)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 54.dp)) {
                Text(value?.fmt(digits) ?: "—", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, maxLines = 1)
                Text(unit, color = muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(), maxLines = 1)
        if (qualityText.isNotEmpty()) Text(qualityText, color = muted,
            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(), maxLines = 1)
    }
}

@Composable
private fun MiniMetric(label: String, value: String, detail: String = "", modifier: Modifier = Modifier) {
    LabCard {
        Column(modifier.height(74.dp), verticalArrangement = Arrangement.Center) {
            Text(label, color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (detail.isNotEmpty()) Text(detail, color = muted,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
    actualGearFresh: Boolean
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(500L) } }
    val speed = timedValues[0x0D]
    val rpm = timedValues[0x0C]
    val coolant = timedValues[0x05]
    val oil = timedValues[0x5C]
    val pedal = timedValues[0x49]
    val ecuVoltage = timedValues[0x42]
    val map = signalTimed["0187_map_a_kpa"]
    val boost = signalTimed["0170_cmd_kpa"]
    val rail = signalTimed["016D_act_kpa"]
    val egt = signalTimed["0178_egt1_c"]
    val trigger = signalTimed["018B_regen_trigger_pct"]
    val pm = dieselTimed[Diesel.PM]
    val regenDistance = dieselTimed[Diesel.DISTANCE]
    val regenCount = dieselTimed[Diesel.COUNT]
    val gearLabel = when {
        actualGearFresh && actualGear != null -> if (actualGear == 0) "N" else actualGear.toString()
        else -> gearEstimate.label
    }
    val gearSource = when {
        actualGearFresh && actualGear != null -> "letta da 01A4"
        else -> "${gearEstimate.source} · confidenza ${gearEstimate.confidencePercent}%"
    }

    Text("Sport · quadro strumenti", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text("Solo lettura. In marcia guarda la strada: valori grandi, niente interazioni necessarie.",
        color = amber, style = MaterialTheme.typography.bodySmall)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val landscape = maxWidth > 640.dp
        if (landscape) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h",
                    qualityText = quality(speed, now)) }
                Column(Modifier.weight(0.72f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabCard {
                        Column(Modifier.fillMaxWidth().height(168.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("MARCIA", color = muted, style = MaterialTheme.typography.labelMedium)
                            Text(gearLabel, fontSize = 72.sp, fontWeight = FontWeight.Bold,
                                color = if (actualGearFresh) aqua else amber, maxLines = 1)
                            Text(gearSource, color = muted, style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                    MiniMetric("Pedale", "${pedal?.value.fmt(0)} %", quality(pedal, now), Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f)) { Gauge("Giri motore", rpm?.value, 0.0, 5000.0, "rpm",
                    redFrom = 4200.0, qualityText = quality(rpm, now)) }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h",
                    qualityText = quality(speed, now)) }
                Box(Modifier.weight(1f)) { Gauge("Giri", rpm?.value, 0.0, 5000.0, "rpm",
                    redFrom = 4200.0, qualityText = quality(rpm, now)) }
            }
            LabCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("MARCIA", color = muted, style = MaterialTheme.typography.labelMedium)
                        Text(gearSource, color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                    }
                    Text(gearLabel, fontSize = 64.sp, fontWeight = FontWeight.Bold,
                        color = if (actualGearFresh) aqua else amber, maxLines = 1)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { Gauge("Acqua / refrigerante", coolant?.value, 0.0, 130.0, "°C",
            redFrom = 105.0, qualityText = quality(coolant, now)) }
        Box(Modifier.weight(1f)) { Gauge("Olio", oil?.value, 0.0, 150.0, "°C",
            redFrom = 120.0, qualityText = quality(oil, now)) }
    }
    val metrics = listOf(
        Triple("MAP", "${map?.value.fmt(0)} kPa", quality(map, now)),
        Triple("Boost richiesto", "${boost?.value.fmt(0)} kPa", quality(boost, now)),
        Triple("Rail", rail?.value?.let { "%.0f bar".format(Locale.ROOT, it / 100.0) } ?: "— bar", quality(rail, now)),
        Triple("Pedale", "${pedal?.value.fmt(0)} %", quality(pedal, now)),
        Triple("EGT1", "${egt?.value.fmt(0)} °C", quality(egt, now)),
        Triple("Tensione ECU", "${ecuVoltage?.value.fmt(2)} V", quality(ecuVoltage, now)),
        Triple("Tensione adattatore", adapterVoltage?.let { "%.1f V".format(Locale.ROOT, it) } ?: "— V", "ATRV periodico"),
        Triple("DPF PM_ACC", "${pm?.value.fmt(3)} g/L", quality(pm, now)),
        Triple("Trigger DPF", "${trigger?.value.fmt(1)} %", quality(trigger, now)),
        Triple("Da rigenerazione", "${regenDistance?.value.fmt(1)} km", quality(regenDistance, now)),
        Triple("Rigenerazioni", regenCount?.value?.fmt(0) ?: "—", quality(regenCount, now)),
        Triple("Rapporto giri/vel.", gearEstimate.rpmPerKmh?.let { "%.1f rpm/km/h".format(Locale.ROOT, it) } ?: "—", "per stima marcia")
    )
    metrics.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, value, detail) ->
                Box(Modifier.weight(1f)) { MiniMetric(label, value, detail, Modifier.fillMaxWidth()) }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Marcia: se fresca è letta da 01A4 (nibble alto 0–6, validata sui log reali). Se vecchia/assente è stimata da giri/velocità con calibrazione appresa solo da marce lette stabili; “?” = folle/frizione/cambio possibile, mai presentata come letta.",
        color = muted, style = MaterialTheme.typography.bodySmall)
}

private fun durationText(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d:%02d".format(Locale.ROOT, totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
}

@Composable
private fun ConsumptionCard(
    title: String, summary: ConsumptionSummary, pricePerLitre: Double?,
    resetLabel: String, onReset: () -> Unit
) {
    LabCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f), maxLines = 1)
            TextButton(onClick = onReset) { Text(resetLabel) }
        }
        val rows = listOf(
            "Km percorsi" to "%.2f km".format(Locale.ROOT, summary.distanceKm),
            "Tempo / in movimento" to "${durationText(summary.elapsedMs)} / ${durationText(summary.movingMs)}",
            "Velocità media / in movimento" to "${summary.averageSpeedKmh.fmt(1)} / ${summary.movingAverageSpeedKmh.fmt(1)} km/h",
            "Velocità massima" to "%.0f km/h".format(Locale.ROOT, summary.maxSpeedKmh),
            "Consumo medio stimato" to "${summary.averageConsumptionL100.fmt(2)} L/100 km",
            "Carburante usato stimato" to "%.3f L".format(Locale.ROOT, summary.litresUsed),
            "Costo stimato" to (ConsumptionMath.cost(summary.litresUsed, pricePerLitre)
                ?.let { "%.2f €".format(Locale.ROOT, it) } ?: "imposta prezzo €/L"),
            "Soste >5 s" to summary.stops.toString()
        )
        rows.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value) ->
                    Box(Modifier.weight(1f)) { MiniMetric(label, value, modifier = Modifier.fillMaxWidth()) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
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
    var priceText by remember(pricePerLitre) { mutableStateOf(pricePerLitre?.toString().orEmpty()) }
    var capacityText by remember(tankCapacityLitres) { mutableStateOf(tankCapacityLitres.toString()) }
    val range = ConsumptionMath.estimatedRangeKm(fuelLevelPercent, tankCapacityLitres,
        trip.averageConsumptionL100 ?: session.averageConsumptionL100 ?: baselineAverageL100)
    val litresInTank = ConsumptionMath.estimatedLitresInTank(fuelLevelPercent, tankCapacityLitres)

    Text("Viaggio / Consumi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text("Stime da velocità e portata carburante integrate; non sono misure alla pompa. Livello 012F può oscillare in marcia.",
        color = amber, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { MiniMetric("Consumo istantaneo",
            "${instantL100.fmt(1)} L/100 km", "solo sopra 5 km/h", Modifier.fillMaxWidth()) }
        Box(Modifier.weight(1f)) { MiniMetric("Portata",
            "${flowLph.fmt(2)} L/h", flowSource, Modifier.fillMaxWidth()) }
        Box(Modifier.weight(1f)) { MiniMetric("Livello serbatoio",
            "${fuelLevelPercent.fmt(0)} %", litresInTank?.let { "≈ %.1f L stimati".format(Locale.ROOT, it) } ?: "capacità da impostare",
            Modifier.fillMaxWidth()) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { MiniMetric("Autonomia stimata",
            range?.let { "%.0f km".format(Locale.ROOT, it) } ?: "— km",
            "livello × capacità / consumo medio", Modifier.fillMaxWidth()) }
        Box(Modifier.weight(1f)) { MiniMetric("DPF da rigenerazione",
            "${dpfDistanceKm.fmt(1)} km", "contatore ${dpfRegenCount.fmt(0)}", Modifier.fillMaxWidth()) }
        Box(Modifier.weight(1f)) { MiniMetric("Baseline consumo",
            "${baselineAverageL100.fmt(2)} L/100 km", baselineLabel, Modifier.fillMaxWidth()) }
    }
    ConsumptionCard("Sessione connessione", session, pricePerLitre, "Reset sessione", onResetSession)
    ConsumptionCard("Viaggio (reset manuale)", trip, pricePerLitre, "Reset viaggio", onResetTrip)
    ConsumptionCard("Da ultimo rifornimento", refuel, pricePerLitre, "Ho rifornito: reset", onResetRefuel)
    if (previousTrip != null) {
        LabCard {
            Text("Confronto viaggio precedente", fontWeight = FontWeight.Bold)
            Text("Precedente: %.2f km · %s L/100 km · %.3f L · media %s km/h".format(Locale.ROOT,
                previousTrip.distanceKm, previousTrip.averageConsumptionL100.fmt(2),
                previousTrip.litresUsed, previousTrip.averageSpeedKmh.fmt(1)), color = ice)
            val delta = if (trip.averageConsumptionL100 != null && previousTrip.averageConsumptionL100 != null)
                trip.averageConsumptionL100!! - previousTrip.averageConsumptionL100!! else null
            Text("Differenza attuale − precedente: ${delta?.let { "%+.2f L/100 km".format(Locale.ROOT, it) } ?: "n/d"}",
                color = muted)
        }
    }
    LabCard {
        Text("Impostazioni stime", fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(priceText, { priceText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8) },
                label = { Text("Prezzo gasolio €/L") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(capacityText, { capacityText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                label = { Text("Capacità serbatoio L") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Button(onClick = {
            onPriceChanged(priceText.replace(',', '.').toDoubleOrNull())
            capacityText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 10.0..120.0 }
                ?.let(onCapacityChanged)
        }, modifier = Modifier.fillMaxWidth()) { Text("Salva prezzo e capacità") }
        Text("Reset separati: sessione = questa connessione; viaggio = percorso scelto da te (il precedente viene conservato per confronto); rifornimento = da quando premi “Ho rifornito”. La registrazione viaggio a segmenti resta nella scheda Viaggi e nello ZIP.",
            color = muted, style = MaterialTheme.typography.bodySmall)
    }
}
