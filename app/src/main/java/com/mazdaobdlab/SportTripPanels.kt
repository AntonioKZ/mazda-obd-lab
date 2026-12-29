package com.mazdaobdlab

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val carbonA = Color(0xFF101A22)
private val carbonB = Color(0xFF1B2A35)
private val panelEdge = Color(0xFF385263)
private val gaugeCold = Color(0xFF42A5FF)
private val gaugeNormal = Color(0xFF2EE6A8)
private val gaugeCaution = Color(0xFFFFC400)
private val gaugeDanger = Color(0xFFFF3B30)
private val gaugeNeutral = Color(0xFF8FA6B5)

private fun levelColor(level: GaugeLevel): Color = when (level) {
    GaugeLevel.COLD -> gaugeCold
    GaugeLevel.NORMAL -> gaugeNormal
    GaugeLevel.CAUTION -> gaugeCaution
    GaugeLevel.DANGER -> gaugeDanger
    GaugeLevel.NEUTRAL -> gaugeNeutral
}

@Composable
private fun FullCell(
    modifier: Modifier = Modifier,
    accent: Color = panelEdge,
    onClick: (() -> Unit)? = null,
    clickDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(13.dp)
    val clickModifier = if (onClick == null) modifier else modifier
        .semantics {
            role = Role.Button
            if (clickDescription != null) contentDescription = clickDescription
        }
        .clickable(onClick = onClick)
    Surface(
        clickModifier.background(
            Brush.linearGradient(listOf(carbonB, carbonA, Color(0xFF0B141C))), shape
        ).border(1.dp, accent.copy(alpha = 0.72f), shape),
        shape = shape, color = Color.Transparent
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 4.dp), content = content)
    }
}

@Composable
private fun Gauge(
    label: String, value: Double?, min: Double, max: Double, unit: String,
    digits: Int = 0, modifier: Modifier = Modifier,
    zones: List<GaugeZone> = listOf(GaugeZone(min, max, GaugeLevel.NORMAL)),
    minorStep: Double, majorStep: Double, labelStep: Double,
    labelScale: Double = 1.0,
    qualityText: String = "", fontFactor: Float = 1f, showDetails: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val level = gaugeLevel(value, zones)
    val active = levelColor(level)
    val measurer = rememberTextMeasurer()
    FullCell(modifier, accent = if (level == GaugeLevel.NEUTRAL) panelEdge else active,
        onClick = onClick, clickDescription = "Spiega indicatore $label") {
        Text(label.uppercase(Locale.ROOT), color = Color(0xFFD7E6EF),
            fontSize = (11f * fontFactor).sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth())
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val gaugeDiameterDp = (minOf(maxWidth.value, maxHeight.value) - 26f).coerceAtLeast(42f)
            Canvas(Modifier.fillMaxSize().padding(1.dp)) {
                val labelReserve = 13.dp.toPx()
                val diameter = (size.minDimension - labelReserve * 2f).coerceAtLeast(42f)
                val center = Offset(size.width / 2f, size.height / 2f)
                val topLeft = Offset(center.x - diameter / 2f, center.y - diameter / 2f)
                val arcSize = Size(diameter, diameter)
                val stroke = (diameter * 0.115f).coerceIn(7.dp.toPx(), 15.dp.toPx())
                // Bezel and restrained carbon-like inner disc.
                drawCircle(Color(0xFF050B10), diameter * 0.505f, center)
                drawCircle(Color(0xFF16232D), diameter * 0.475f, center)
                for (i in -4..4) {
                    val y = center.y + i * diameter * 0.105f
                    drawLine(Color.White.copy(alpha = 0.025f),
                        Offset(center.x - diameter * 0.42f, y),
                        Offset(center.x + diameter * 0.42f, y - diameter * 0.16f), 2.dp.toPx())
                }
                // Coloured scale zones: dim full scale, bright travelled portion, soft glow.
                zones.forEach { zone ->
                    val start = 135f + 270f * gaugeFraction(zone.start, min, max).toFloat()
                    val sweep = 270f * ((zone.end - zone.start) / (max - min)).toFloat()
                    val color = levelColor(zone.level)
                    drawArc(color.copy(alpha = 0.20f), start, sweep, false, topLeft, arcSize,
                        style = Stroke(stroke * 1.55f, cap = StrokeCap.Butt))
                    drawArc(color.copy(alpha = 0.62f), start, sweep, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Butt))
                }
                val fraction = gaugeFraction(value, min, max)
                if (value != null) {
                    drawArc(active.copy(alpha = 0.28f), 135f, (270.0 * fraction).toFloat(), false,
                        topLeft, arcSize, style = Stroke(stroke * 1.45f, cap = StrokeCap.Round))
                    drawArc(Color.White.copy(alpha = 0.92f), 135f, (270.0 * fraction).toFloat(), false,
                        Offset(topLeft.x + stroke * 0.72f, topLeft.y + stroke * 0.72f),
                        Size(diameter - stroke * 1.44f, diameter - stroke * 1.44f),
                        style = Stroke((stroke * 0.20f).coerceAtLeast(1.5.dp.toPx()), cap = StrokeCap.Round))
                }
                // Graduated ticks and scale numbers, all inside the reserved cell.
                val steps = ((max - min) / minorStep).roundToInt()
                for (i in 0..steps) {
                    val tickValue = min + i * minorStep
                    val angle = Math.toRadians(135.0 + 270.0 * gaugeFraction(tickValue, min, max))
                    val major = ((tickValue - min) / majorStep).let { kotlin.math.abs(it - it.roundToInt()) < 0.001 }
                    val outer = diameter / 2f + stroke * 0.18f
                    val inner = outer - if (major) stroke * 0.95f else stroke * 0.55f
                    val tickColor = levelColor(gaugeLevel(tickValue, zones))
                    drawLine(if (major) Color.White else tickColor.copy(alpha = 0.82f),
                        Offset(center.x + (inner * cos(angle)).toFloat(), center.y + (inner * sin(angle)).toFloat()),
                        Offset(center.x + (outer * cos(angle)).toFloat(), center.y + (outer * sin(angle)).toFloat()),
                        strokeWidth = if (major) 2.dp.toPx() else 1.2.dp.toPx(), cap = StrokeCap.Round)
                    val labelled = ((tickValue - min) / labelStep).let { kotlin.math.abs(it - it.roundToInt()) < 0.001 }
                    if (labelled) {
                        val text = (tickValue * labelScale).roundToInt().toString()
                        val style = TextStyle(color = Color(0xFFE8F2F8),
                            fontSize = (diameter * 0.098f / density).sp, fontWeight = FontWeight.Bold)
                        val measured = measurer.measure(text, style)
                        val labelRadius = diameter / 2f - stroke * 1.28f
                        drawText(measured, topLeft = Offset(
                            center.x + (labelRadius * cos(angle)).toFloat() - measured.size.width / 2f,
                            center.y + (labelRadius * sin(angle)).toFloat() - measured.size.height / 2f))
                    }
                }
                // Tapered luminous needle with short tail and machined hub.
                val angle = Math.toRadians(135.0 + 270.0 * fraction)
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val perpendicular = Offset(-direction.y, direction.x)
                val tip = center + direction * (diameter * 0.405f)
                val tail = center - direction * (diameter * 0.13f)
                val halfWidth = diameter * 0.026f
                val needle = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(center.x + perpendicular.x * halfWidth, center.y + perpendicular.y * halfWidth)
                    lineTo(tail.x, tail.y)
                    lineTo(center.x - perpendicular.x * halfWidth, center.y - perpendicular.y * halfWidth)
                    close()
                }
                drawPath(needle, active.copy(alpha = 0.30f))
                drawLine(active, tail, tip, strokeWidth = (diameter * 0.035f).coerceIn(3.dp.toPx(), 6.dp.toPx()),
                    cap = StrokeCap.Round)
                drawLine(Color.White, center, tip, strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Color(0xFF050B10), diameter * 0.075f, center)
                drawCircle(active, diameter * 0.052f, center)
                drawCircle(Color.White, diameter * 0.018f, center)
            }
            Column(
                Modifier.align(Alignment.Center).offset(y = (gaugeDiameterDp * 0.31f).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(value?.fmt(digits) ?: "—", color = Color.White,
                    fontSize = (25f * fontFactor).sp, lineHeight = (25f * fontFactor).sp,
                    fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1)
                Text(unit, color = active, fontSize = (10f * fontFactor).sp,
                    lineHeight = (10f * fontFactor).sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        if (showDetails && qualityText.isNotEmpty()) Text(qualityText, color = muted,
            fontSize = (8.5f * fontFactor).sp, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SegmentedBar(fraction: Double?, level: GaugeLevel, modifier: Modifier = Modifier, reverseGradient: Boolean = false) {
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        val segments = 18
        val gap = 2.dp.toPx()
        val segmentWidth = (size.width - gap * (segments - 1)) / segments
        val lit = if (fraction == null) 0 else (fraction.coerceIn(0.0, 1.0) * segments).roundToInt()
        for (i in 0 until segments) {
            val segmentLevel = if (reverseGradient) when {
                i < 3 -> GaugeLevel.DANGER
                i < 6 -> GaugeLevel.CAUTION
                else -> GaugeLevel.NORMAL
            } else when {
                i >= 15 -> GaugeLevel.DANGER
                i >= 12 -> GaugeLevel.CAUTION
                else -> GaugeLevel.NORMAL
            }
            val color = if (i < lit) levelColor(segmentLevel) else Color(0xFF2B3D49)
            drawRoundRect(color.copy(alpha = if (i < lit) 0.96f else 0.72f),
                topLeft = Offset(i * (segmentWidth + gap), 0f),
                size = Size(segmentWidth, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()))
        }
        if (level == GaugeLevel.DANGER && lit > 0) {
            drawRoundRect(gaugeDanger.copy(alpha = 0.22f), size = size,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()))
        }
    }
}

@Composable
private fun MiniMetric(
    label: String, value: String, detail: String = "", modifier: Modifier = Modifier,
    fontFactor: Float = 1f, showDetails: Boolean = true, valueSize: Float = 18f,
    barFraction: Double? = null, level: GaugeLevel = GaugeLevel.NEUTRAL,
    barReverseGradient: Boolean = false, onClick: (() -> Unit)? = null
) {
    FullCell(modifier, accent = if (level == GaugeLevel.NEUTRAL) panelEdge else levelColor(level),
        onClick = onClick, clickDescription = "Spiega indicatore $label") {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Text(label.uppercase(Locale.ROOT), color = Color(0xFFB9CFDD),
                fontSize = (9.5f * fontFactor).sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(value, color = Color.White, fontSize = (valueSize * fontFactor).sp,
                fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (barFraction != null || level != GaugeLevel.NEUTRAL) {
                SegmentedBar(barFraction, level, Modifier.padding(top = 2.dp), barReverseGradient)
            }
            if (showDetails && detail.isNotEmpty()) Text(detail, color = muted,
                fontSize = (8.5f * fontFactor).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GearCell(
    gearLabel: String, gearSource: String, actualGearFresh: Boolean, rpm: Double?,
    modifier: Modifier = Modifier, fontFactor: Float = 1f, onClick: (() -> Unit)? = null
) {
    val rpmLevel = gaugeLevel(rpm, SportGaugeZones.rpm)
    FullCell(modifier, accent = if (actualGearFresh) gaugeNormal else gaugeCaution,
        onClick = onClick, clickDescription = "Spiega indicatore marcia") {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { index ->
                    val threshold = 1800.0 + index * 400.0
                    val lit = (rpm ?: 0.0) >= threshold
                    val color = when {
                        index >= 6 -> gaugeDanger
                        index >= 4 -> gaugeCaution
                        else -> gaugeNormal
                    }
                    Canvas(Modifier.size((9f * fontFactor).dp)) {
                        drawCircle(if (lit) color else Color(0xFF2B3D49), size.minDimension / 2f)
                        if (lit) drawCircle(color.copy(alpha = 0.25f), size.minDimension * 0.72f)
                    }
                }
            }
            Text("MARCIA", color = Color(0xFFD7E6EF), fontSize = (11f * fontFactor).sp,
                fontWeight = FontWeight.Black)
            Text(gearLabel, fontSize = (62f * fontFactor).sp, lineHeight = (62f * fontFactor).sp,
                fontWeight = FontWeight.Black,
                color = if (rpmLevel == GaugeLevel.DANGER) gaugeDanger
                    else if (actualGearFresh) Color.White else amber, maxLines = 1)
            Text(gearSource, color = muted, fontSize = (8.5f * fontFactor).sp,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("zone visive indicative", color = gaugeNeutral,
                fontSize = (7.5f * fontFactor).sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

private data class SportMetric(
    val helpId: String,
    val label: String, val value: String, val detail: String,
    val barFraction: Double? = null, val level: GaugeLevel = GaugeLevel.NEUTRAL,
    val barReverseGradient: Boolean = false
)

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
    instantConsumptionL100: Double? = null,
    power: PowerEstimate? = null,
    peakPowerKw: Double? = null
) {
    var selectedHelp by remember { mutableStateOf<IndicatorHelpRequest?>(null) }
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
    val railBar = rail?.value?.div(100.0)
    val metrics = listOf(
        SportMetric("power", "Potenza stimata", "${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV",
            "±${power?.uncertaintyPercent.fmt(0)}% · picco ${peakPowerKw.fmt(0)} kW · non banco",
            gaugeFraction(power?.engineKw, 0.0, 130.0), SportGaugeZones.barLevel(power?.engineKw, 75.0, 105.0)),
        SportMetric("map", "MAP", "${map?.value.fmt(0)} kPa", quality(map, now),
            gaugeFraction(map?.value, 0.0, 300.0), SportGaugeZones.barLevel(map?.value, 230.0, 270.0)),
        SportMetric("boost", "Boost richiesto", "${boost?.value.fmt(0)} kPa", quality(boost, now),
            gaugeFraction(boost?.value, 0.0, 300.0), SportGaugeZones.barLevel(boost?.value, 230.0, 270.0)),
        SportMetric("rail", "Rail", railBar?.let { "%.0f bar".format(Locale.ROOT, it) } ?: "— bar", quality(rail, now),
            gaugeFraction(railBar, 0.0, 2200.0), SportGaugeZones.barLevel(railBar, 1900.0, 2050.0)),
        SportMetric("pedal", "Pedale", "${pedal?.value.fmt(0)} %", quality(pedal, now),
            gaugeFraction(pedal?.value, 0.0, 100.0), SportGaugeZones.barLevel(pedal?.value, 70.0, 92.0)),
        SportMetric("egt", "EGT1", "${egt?.value.fmt(0)} °C", quality(egt, now),
            gaugeFraction(egt?.value, 0.0, 850.0), SportGaugeZones.barLevel(egt?.value, 650.0, 760.0)),
        SportMetric("instant_consumption", "Consumo ist.", "${instantConsumptionL100.fmt(1)} L/100", "stima",
            gaugeFraction(instantConsumptionL100, 0.0, 20.0),
            SportGaugeZones.barLevel(instantConsumptionL100, 10.0, 15.0)),
        SportMetric("ecu_voltage", "Tensione ECU", "${ecuVoltage?.value.fmt(2)} V", quality(ecuVoltage, now),
            gaugeFraction(ecuVoltage?.value, 0.0, 16.0), SportGaugeZones.voltageLevel(ecuVoltage?.value)),
        SportMetric("adapter_voltage", "Adattatore", adapterVoltage?.let { "%.1f V".format(Locale.ROOT, it) } ?: "— V", "ATRV",
            gaugeFraction(adapterVoltage, 0.0, 16.0), SportGaugeZones.voltageLevel(adapterVoltage)),
        SportMetric("dpf_trigger", "DPF trigger", "${trigger?.value.fmt(1)} %", quality(trigger, now),
            gaugeFraction(trigger?.value, 0.0, 100.0), SportGaugeZones.barLevel(trigger?.value, 60.0, 85.0)),
        SportMetric("dpf_pm", "DPF PM_ACC", "${pm?.value.fmt(3)} g/L", quality(pm, now),
            gaugeFraction(pm?.value, 0.0, 6.0), SportGaugeZones.barLevel(pm?.value, 3.0, 5.0)),
        SportMetric("dpf_distance", "Da rigeneraz.", "${regenDistance?.value.fmt(1)} km", quality(regenDistance, now),
            gaugeFraction(regenDistance?.value, 0.0, 500.0),
            SportGaugeZones.barLevel(regenDistance?.value, 350.0, 450.0))
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = sportFullscreenLayout(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
        val gap = layout.gapDp.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            if (!layout.landscape) {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.speed, minorStep = 10.0, majorStep = 20.0, labelStep = 40.0,
                        qualityText = quality(speed, now), fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("speed", "${speed?.value.fmt(0)} km/h", quality(speed, now)) })
                    GearCell(gearLabel, gearSource, actualGearFresh, rpm?.value,
                        Modifier.weight(0.82f).fillMaxHeight(), layout.fontFactor,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("gear", gearLabel, gearSource,
                            "Giri attuali: ${rpm?.value.fmt(0)} rpm · rapporto: ${gearEstimate.rpmPerKmh.fmt(1)} rpm/(km/h)") })
                    Gauge("Giri x1000", rpm?.value, 0.0, 5000.0, "rpm", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.rpm, minorStep = 250.0, majorStep = 500.0, labelStep = 1000.0, labelScale = 0.001,
                        qualityText = quality(rpm, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("rpm", "${rpm?.value.fmt(0)} rpm", quality(rpm, now)) })
                }
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[1]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Acqua", coolant?.value, 0.0, 130.0, "°C", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.coolant, minorStep = 10.0, majorStep = 20.0, labelStep = 20.0,
                        qualityText = quality(coolant, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("coolant", "${coolant?.value.fmt(0)} °C", quality(coolant, now)) })
                    Gauge("Olio", oil?.value, 0.0, 150.0, "°C", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.oil, minorStep = 10.0, majorStep = 25.0, labelStep = 50.0,
                        qualityText = quality(oil, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("oil", "${oil?.value.fmt(0)} °C", quality(oil, now)) })
                    MiniMetric("Rapporto giri/vel.", gearEstimate.rpmPerKmh?.let {
                        "%.1f".format(Locale.ROOT, it) } ?: "—", "rpm per km/h · stima marcia",
                        Modifier.weight(0.82f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 20f,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("ratio",
                            "${gearEstimate.rpmPerKmh.fmt(1)} rpm/(km/h)", gearEstimate.source,
                            "Marcia mostrata: $gearLabel · confidenza stima ${gearEstimate.confidencePercent}%") })
                }
                metrics.chunked(4).forEachIndexed { index, row ->
                    Row(Modifier.fillMaxWidth().weight(layout.rowWeights[index + 2]),
                        horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { metric ->
                            MiniMetric(metric.label, metric.value, metric.detail,
                                Modifier.weight(1f).fillMaxHeight(), layout.fontFactor,
                                layout.showDetails, 17f, metric.barFraction, metric.level,
                                onClick = { selectedHelp = IndicatorHelpCatalog.request(metric.helpId, metric.value, metric.detail) })
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Gauge("Velocità", speed?.value, 0.0, 220.0, "km/h", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.speed, minorStep = 10.0, majorStep = 20.0, labelStep = 40.0,
                        qualityText = quality(speed, now), fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("speed", "${speed?.value.fmt(0)} km/h", quality(speed, now)) })
                    GearCell(gearLabel, gearSource, actualGearFresh, rpm?.value,
                        Modifier.weight(0.72f).fillMaxHeight(), layout.fontFactor,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("gear", gearLabel, gearSource,
                            "Giri attuali: ${rpm?.value.fmt(0)} rpm · rapporto: ${gearEstimate.rpmPerKmh.fmt(1)} rpm/(km/h)") })
                    Gauge("Giri x1000", rpm?.value, 0.0, 5000.0, "rpm", modifier = Modifier.weight(1f).fillMaxHeight(),
                        zones = SportGaugeZones.rpm, minorStep = 250.0, majorStep = 500.0, labelStep = 1000.0, labelScale = 0.001,
                        qualityText = quality(rpm, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("rpm", "${rpm?.value.fmt(0)} rpm", quality(rpm, now)) })
                    Gauge("Acqua", coolant?.value, 0.0, 130.0, "°C", modifier = Modifier.weight(0.82f).fillMaxHeight(),
                        zones = SportGaugeZones.coolant, minorStep = 10.0, majorStep = 20.0, labelStep = 20.0,
                        qualityText = quality(coolant, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("coolant", "${coolant?.value.fmt(0)} °C", quality(coolant, now)) })
                    Gauge("Olio", oil?.value, 0.0, 150.0, "°C", modifier = Modifier.weight(0.82f).fillMaxHeight(),
                        zones = SportGaugeZones.oil, minorStep = 10.0, majorStep = 25.0, labelStep = 50.0,
                        qualityText = quality(oil, now),
                        fontFactor = layout.fontFactor, showDetails = layout.showDetails,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request("oil", "${oil?.value.fmt(0)} °C", quality(oil, now)) })
                }
                Column(Modifier.fillMaxWidth().weight(layout.rowWeights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    metrics.chunked(6).forEach { row ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { metric ->
                                MiniMetric(metric.label, metric.value, metric.detail,
                                    Modifier.weight(1f).fillMaxHeight(), layout.fontFactor,
                                    layout.showDetails, 16f, metric.barFraction, metric.level,
                                    onClick = { selectedHelp = IndicatorHelpCatalog.request(metric.helpId, metric.value, metric.detail) })
                            }
                        }
                    }
                }
            }
        }
    }
    IndicatorHelpDialog(selectedHelp) { selectedHelp = null }
}

private fun durationText(ms: Long): String {
    val totalSec = ms / 1000
    return "%d:%02d:%02d".format(Locale.ROOT, totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
}

@Composable
private fun ConsumptionCard(
    title: String, scopeHelpId: String, summary: ConsumptionSummary, pricePerLitre: Double?,
    modifier: Modifier = Modifier, fontFactor: Float = 1f, showDetails: Boolean = true,
    columns: Int = 4, onHelp: (IndicatorHelpRequest) -> Unit = {}
) {
    FullCell(modifier) {
        Text("ⓘ $title", fontSize = (14f * fontFactor).sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
                .semantics { role = Role.Button; contentDescription = "Spiega accumulatore $title" }
                .clickable {
                    onHelp(IndicatorHelpCatalog.request(scopeHelpId,
                        "%.2f km · %s L/100 · %.3f L".format(Locale.ROOT, summary.distanceKm,
                            summary.averageConsumptionL100.fmt(2), summary.litresUsed),
                        "campioni ${summary.samples}"))
                })
        val rows = listOf(
            Triple("distance", "Km", "%.2f".format(Locale.ROOT, summary.distanceKm)),
            Triple("average_consumption", "Consumo medio", "${summary.averageConsumptionL100.fmt(2)} L/100"),
            Triple("litres", "Litri stimati", "%.3f L".format(Locale.ROOT, summary.litresUsed)),
            Triple("cost", "Costo stimato", (ConsumptionMath.cost(summary.litresUsed, pricePerLitre)
                ?.let { "%.2f €".format(Locale.ROOT, it) } ?: "— €")),
            Triple("elapsed", "Tempo", durationText(summary.elapsedMs)),
            Triple("moving", "In movimento", durationText(summary.movingMs)),
            Triple("average_speed", "Velocità media", "${summary.averageSpeedKmh.fmt(1)} km/h"),
            Triple("max_stops", "Max / soste", "%.0f km/h · %d".format(Locale.ROOT, summary.maxSpeedKmh, summary.stops))
        )
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (helpId, label, value) ->
                        MiniMetric(label, value, modifier = Modifier.weight(1f).fillMaxHeight(),
                            fontFactor = fontFactor, showDetails = showDetails, valueSize = 15f,
                            onClick = {
                                onHelp(IndicatorHelpCatalog.request(helpId, value,
                                    "accumulatore: $title · campioni ${summary.samples}"))
                            })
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
    onResetRefuel: () -> Unit,
    power: PowerEstimate? = null,
    peakSessionKw: Double? = null,
    peakTripKw: Double? = null,
    vehicleMassKg: Double = PowerModel.DEFAULT_MASS_KG,
    powerCalibration: Double = 1.0,
    onPowerSettingsChanged: (Double, Double) -> Unit = { _, _ -> }
) {
    var selectedHelp by remember { mutableStateOf<IndicatorHelpRequest?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var priceText by remember(pricePerLitre, showSettings) { mutableStateOf(pricePerLitre?.toString().orEmpty()) }
    var capacityText by remember(tankCapacityLitres, showSettings) { mutableStateOf(tankCapacityLitres.toString()) }
    var massText by remember(vehicleMassKg, showSettings) { mutableStateOf(vehicleMassKg.toString()) }
    var calibrationText by remember(powerCalibration, showSettings) { mutableStateOf(powerCalibration.toString()) }
    val range = ConsumptionMath.estimatedRangeKm(fuelLevelPercent, tankCapacityLitres,
        trip.averageConsumptionL100 ?: session.averageConsumptionL100 ?: baselineAverageL100)
    val litresInTank = ConsumptionMath.estimatedLitresInTank(fuelLevelPercent, tankCapacityLitres)
    val delta = if (trip.averageConsumptionL100 != null && previousTrip?.averageConsumptionL100 != null)
        trip.averageConsumptionL100!! - previousTrip.averageConsumptionL100!! else null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = consumptionFullscreenLayout(maxWidth.value, maxHeight.value, LocalDensity.current.fontScale)
        val gap = layout.gapDp.dp
        val topMetrics = listOf(
            SportMetric("instant_consumption", "Consumo istantaneo", "${instantL100.fmt(1)} L/100", "stima · >5 km/h",
                gaugeFraction(instantL100, 0.0, 20.0), SportGaugeZones.barLevel(instantL100, 10.0, 15.0)),
            SportMetric("flow", "Portata", "${flowLph.fmt(2)} L/h", flowSource,
                gaugeFraction(flowLph, 0.0, 15.0), SportGaugeZones.barLevel(flowLph, 9.0, 12.0)),
            SportMetric("fuel_level", "Livello serbatoio", "${fuelLevelPercent.fmt(0)} %",
                litresInTank?.let { "≈ %.1f L".format(Locale.ROOT, it) } ?: "litri n/d",
                gaugeFraction(fuelLevelPercent, 0.0, 100.0), when {
                    fuelLevelPercent == null -> GaugeLevel.NEUTRAL
                    fuelLevelPercent < 15.0 -> GaugeLevel.DANGER
                    fuelLevelPercent < 30.0 -> GaugeLevel.CAUTION
                    else -> GaugeLevel.NORMAL
                }, barReverseGradient = true),
            SportMetric("range", "Autonomia stimata", range?.let { "%.0f km".format(Locale.ROOT, it) } ?: "— km",
                "livello/capacità/consumo", gaugeFraction(range, 0.0, 800.0), when {
                    range == null -> GaugeLevel.NEUTRAL
                    range < 80.0 -> GaugeLevel.DANGER
                    range < 150.0 -> GaugeLevel.CAUTION
                    else -> GaugeLevel.NORMAL
                }, barReverseGradient = true)
        )
        val bottomMetrics = listOf(
            SportMetric("power", "Potenza stimata", "${power?.engineKw.fmt(0)} kW · ${power?.engineCv.fmt(0)} CV",
                "±${power?.uncertaintyPercent.fmt(0)}% · picchi S ${peakSessionKw.fmt(0)} / V ${peakTripKw.fmt(0)} kW",
                gaugeFraction(power?.engineKw, 0.0, 130.0), SportGaugeZones.barLevel(power?.engineKw, 75.0, 105.0)),
            SportMetric("dpf_distance_count", "DPF da rigenerazione", "${dpfDistanceKm.fmt(1)} km", "contatore ${dpfRegenCount.fmt(0)}",
                gaugeFraction(dpfDistanceKm, 0.0, 500.0),
                SportGaugeZones.barLevel(dpfDistanceKm, 350.0, 450.0)),
            SportMetric("baseline", "Baseline", "${baselineAverageL100.fmt(2)} L/100", baselineLabel,
                gaugeFraction(baselineAverageL100, 0.0, 12.0),
                SportGaugeZones.barLevel(baselineAverageL100, 7.0, 9.0)),
            SportMetric("previous_trip", "Viaggio precedente", previousTrip?.let {
                "%.1f km · %s L/100".format(Locale.ROOT, it.distanceKm, it.averageConsumptionL100.fmt(2)) } ?: "—",
                "Δ attuale ${delta?.let { "%+.2f".format(Locale.ROOT, it) } ?: "n/d"} L/100",
                gaugeFraction(previousTrip?.averageConsumptionL100, 0.0, 12.0),
                SportGaugeZones.barLevel(previousTrip?.averageConsumptionL100, 7.0, 9.0))
        )
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().weight(layout.rowWeights[0]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                topMetrics.forEach { metric ->
                    MiniMetric(metric.label, metric.value, metric.detail,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor,
                        layout.showDetails, 19f, metric.barFraction, metric.level,
                        metric.barReverseGradient,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request(metric.helpId, metric.value, metric.detail) })
                }
            }
            if (!layout.landscape) {
                Column(Modifier.fillMaxWidth().weight(layout.rowWeights[1]),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    ConsumptionCard("Sessione connessione", "session_scope", session, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4,
                        onHelp = { selectedHelp = it })
                    ConsumptionCard("Viaggio", "trip_scope", trip, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4,
                        onHelp = { selectedHelp = it })
                    ConsumptionCard("Da ultimo rifornimento", "refuel_scope", refuel, pricePerLitre,
                        Modifier.fillMaxWidth().weight(1f), layout.fontFactor, layout.showDetails, 4,
                        onHelp = { selectedHelp = it })
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(layout.rowWeights[1]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    ConsumptionCard("Sessione", "session_scope", session, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2,
                        onHelp = { selectedHelp = it })
                    ConsumptionCard("Viaggio", "trip_scope", trip, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2,
                        onHelp = { selectedHelp = it })
                    ConsumptionCard("Rifornimento", "refuel_scope", refuel, pricePerLitre,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor, layout.showDetails, 2,
                        onHelp = { selectedHelp = it })
                }
            }
            Row(Modifier.fillMaxWidth().weight(layout.rowWeights[2]), horizontalArrangement = Arrangement.spacedBy(gap)) {
                bottomMetrics.forEach { metric ->
                    MiniMetric(metric.label, metric.value, metric.detail,
                        Modifier.weight(1f).fillMaxHeight(), layout.fontFactor,
                        layout.showDetails, 16f, metric.barFraction, metric.level,
                        metric.barReverseGradient,
                        onClick = { selectedHelp = IndicatorHelpCatalog.request(metric.helpId, metric.value, metric.detail) })
                }
                Column(Modifier.weight(0.78f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = { showSettings = true }, modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                        Text("Impostazioni\nreset", textAlign = TextAlign.Center,
                            fontSize = (12f * layout.fontFactor).sp, lineHeight = (14f * layout.fontFactor).sp)
                    }
                    OutlinedButton(onClick = {
                        selectedHelp = IndicatorHelpCatalog.request("settings",
                            "prezzo ${pricePerLitre.fmt(3)} €/L · serbatoio ${tankCapacityLitres.fmt(1)} L",
                            "massa ${vehicleMassKg.fmt(0)} kg · calibrazione ×${powerCalibration.fmt(2)}")
                    }, modifier = Modifier.fillMaxWidth().weight(0.62f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                        Text("ⓘ Spiega", textAlign = TextAlign.Center,
                            fontSize = (11f * layout.fontFactor).sp, maxLines = 1)
                    }
                }
            }
        }
    }

    IndicatorHelpDialog(selectedHelp) { selectedHelp = null }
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
                    OutlinedTextField(massText, {
                        massText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8)
                    }, label = { Text("Massa veicolo con occupanti kg") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(calibrationText, {
                        calibrationText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)
                    }, label = { Text("Calibrazione potenza × (1 = nessuna)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    Text("Potenza stimata da portata/AFR/dinamica, con incertezza: non è una prova al banco. " +
                        "Usa la calibrazione solo con un riferimento affidabile.",
                        color = muted, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        onPriceChanged(priceText.replace(',', '.').toDoubleOrNull())
                        capacityText.replace(',', '.').toDoubleOrNull()
                            ?.takeIf { it in 10.0..120.0 }?.let(onCapacityChanged)
                        val mass = massText.replace(',', '.').toDoubleOrNull()
                            ?.takeIf { it in 700.0..3500.0 } ?: vehicleMassKg
                        val calibration = calibrationText.replace(',', '.').toDoubleOrNull()
                            ?.takeIf { it in 0.5..1.8 } ?: powerCalibration
                        onPowerSettingsChanged(mass, calibration)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Salva impostazioni") }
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
