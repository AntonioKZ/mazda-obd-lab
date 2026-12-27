package com.mazdaobdlab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

internal val ice = Color(0xFF8AC7FF)
internal val muted = Color(0xFFB4C7D3)
internal val amber = Color(0xFFFFCA82)
internal val aqua = Color(0xFF67E6CE)
internal fun Double?.fmt(digits: Int = 1): String =
    if (this?.isFinite() == true) "%.${digits}f".format(Locale.ITALY, this) else "—"

@Composable
internal fun LabCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color(0xFF172730)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
    }
}

@Composable
internal fun Measure(label: String, value: String, modifier: Modifier, color: Color = aqua) {
    Column(modifier) {
        Text(label, color = muted, style = MaterialTheme.typography.labelMedium)
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun EnginePanel(supported: Set<Int>, values: Map<Int, Double>, extra: Map<String, Double>,
                         info: Map<Int, String>, focus: Boolean) {
    Text("Confronto motore", style = MaterialTheme.typography.titleLarge)
    Text("Canale A  ·  Δ = rilevato − richiesto. Lo scarto può variare durante i transitori.",
        color = muted, style = MaterialTheme.typography.bodySmall)
    fun status(id: Int) = when {
        id !in supported -> "PID non dichiarato"
        id in info -> info.getValue(id)
        focus -> "Lettura a rotazione"
        else -> "In attesa"
    }
    for ((id, title) in listOf(0x70 to "Turbo", 0x6D to "Rail", 0x71 to "Geometria turbo", 0x69 to "EGR")) {
        val group = Powertrain.groups.getValue(id)
        val factor = if (id == 0x6D) 100.0 else 1.0
        val unit = if (id == 0x6D) "bar" else group.first().unit
        val target = extra[group[0].key]?.div(factor)
        val actual = extra[group[1].key]?.div(factor)
        val gap = if (target != null && actual != null) actual - target else null
        LabCard {
            Text("$title  ·  $unit  /  ${Obd.command(id)}", fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Measure("Richiesto", target.fmt(), Modifier.weight(1f), ice)
                Measure("Rilevato", actual.fmt(), Modifier.weight(1f))
                Measure(if (unit == "%") "Δ punti" else "Δ $unit", gap.fmt(), Modifier.weight(0.9f), Color.White)
            }
            if (gap == null) Text(status(id), color = amber, style = MaterialTheme.typography.bodySmall)
            if (id == 0x6D) Text("Rail separato 0123  ·  ${values[0x23]?.div(100.0).fmt()} bar", color = muted)
        }
    }
    LabCard {
        Text("Aria, scarico e filtro", fontWeight = FontWeight.SemiBold)
        for (id in listOf(0x66, 0x78, 0x7A)) {
            HorizontalDivider()
            Text("${Obd.command(id)}  ·  ${status(id)}", color = muted, style = MaterialTheme.typography.labelMedium)
            if (id == 0x7A) Text("Δp DPF  ·  ${values[id].fmt(2)} kPa", color = aqua)
            for (s in Powertrain.groups.getValue(id)) {
                val v = extra[s.key]
                if (v != null) Text("${s.label}  ·  ${v.fmt(2)} ${s.unit}")
            }
        }
        Text("Temperatura DPF 017C  ·  ${values[0x7C].fmt()} °C")
        Text("Le temperature dei gas non identificano una rigenerazione. Una lettura mancante resta vuota.",
            color = muted, style = MaterialTheme.typography.bodySmall)
    }
}
