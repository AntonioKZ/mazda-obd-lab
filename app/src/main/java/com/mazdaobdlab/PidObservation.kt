package com.mazdaobdlab

data class PidObservation(
    val attempts: Int = 0,
    val replies: Int = 0,
    val latencyMs: Long = 0,
    val raw: String = "",
    val status: String = "In attesa"
) {
    fun add(id: Int, response: String, latency: Long): PidObservation {
        val prefix = "41%02X".format(id)
        val matching = response.uppercase(java.util.Locale.ROOT).lineSequence().any {
            it.trim().removePrefix("SEARCHING...").trim().removePrefix("0:").replace(" ", "").startsWith(prefix)
        }
        val state = when {
            response.trim().equals("NO DATA", true) -> "NO DATA"
            !matching -> "Risposta non riconosciuta"
            id in Powertrain.groups && id !in Obd.metrics -> Powertrain.read(id, response).detail
            id !in Obd.metrics -> "RAW non validato"
            Obd.decode(id, response) != null -> "Dato valido"
            else -> "Dato incompleto o non valido"
        }
        return PidObservation(attempts + 1, replies + if (matching) 1 else 0,
            latency, response.take(4096), state)
    }
}
