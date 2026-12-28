package com.mazdaobdlab

import java.util.Locale

/**
 * Read-only Mazda PCM DPF polling for Live.
 *
 * The channel list is deliberately narrower than the parked ECU session:
 * PM_ACC_DSD and OIL_DIL_CNT stay out of Live because their attribution/scale
 * is not sufficiently confirmed for this vehicle. No EGR, EGT or turbo DID is
 * invented here; in particular 22F469 is not promoted without a documented
 * payload layout and a parked-vehicle comparison.
 */
internal object LiveDiesel {
    /** Slow batch cadence. Standard Mode 01 polling remains the fast path. */
    const val INTERVAL_MS = 20_000L

    val channels: List<Diesel> = listOf(
        Diesel.PM,
        Diesel.PM_GEN,
        Diesel.PRESSURE,
        Diesel.COUNT,
        Diesel.DISTANCE,
        Diesel.FLAG,
        Diesel.ODO
    )

    val setupCommands = listOf("ATH1", "ATD0", "ATSH7E0", "ATCRA7E8")

    /**
     * Restore the ordinary functional OBD-II addressing used by Live:
     * clear the receive filter, restore the 7DF header, hide headers and
     * restore the ELM default DLC display. Every command is attempted even
     * if an earlier restore command fails.
     */
    val restoreCommands = listOf("ATAR", "ATSH7DF", "ATH0", "ATD1")

    private val permittedCommands =
        (setupCommands + restoreCommands + channels.map { it.request }).toSet()

    fun permitted(command: String): Boolean = command in permittedCommands

    fun column(channel: Diesel): String = when (channel) {
        Diesel.PM -> "mazda_pm_acc_g_l"
        Diesel.PM_GEN -> "mazda_pm_gen_g_l"
        Diesel.PRESSURE -> "mazda_dpf_dp_kpa"
        Diesel.COUNT -> "mazda_regen_count"
        Diesel.DISTANCE -> "mazda_regen_distance_km"
        Diesel.FLAG -> "mazda_regen_flag"
        Diesel.ODO -> "mazda_pcm_odometer_km"
        else -> error("Canale Mazda non ammesso in Live: ${channel.request}")
    }

    val columns: List<String> = channels.map(::column) +
        listOf("mazda_dpf_poll_ok", "mazda_dpf_values_count")

    data class Reading(
        val channel: Diesel,
        val value: Double?,
        val issue: String,
        val raw: String,
        val latencyMs: Long
    )

    data class Batch(
        val readings: List<Reading>,
        val restoreOk: Boolean,
        val restoreIssue: String = ""
    ) {
        val freshValues: Map<Diesel, Double> =
            readings.mapNotNull { reading -> reading.value?.let { reading.channel to it } }.toMap()
    }

    class RestoreException(val batch: Batch, message: String) : IllegalStateException(message)

    private fun isOk(raw: String): Boolean =
        raw.uppercase(Locale.ROOT).lineSequence().any { it.trim().removeSuffix(">") == "OK" }

    private fun restore(send: (String) -> String): String {
        val failures = mutableListOf<String>()
        for (command in restoreCommands) {
            try {
                val raw = send(command)
                if (!isOk(raw)) failures += "$command non confermato"
            } catch (e: Exception) {
                failures += "$command: ${e.message ?: "errore"}"
            }
        }
        return failures.joinToString("; ")
    }

    /**
     * Runs one slow batch. [send] is the same RAW-logging transport used by
     * standard Live polling, so every AT/DID request, reply, error and latency
     * is recorded by the caller.
     *
     * NO DATA, UDS negative responses and wrong-header frames become missing
     * values for that channel only. A transport exception is rethrown after a
     * restore attempt because the ELM session may no longer be usable. A
     * failed restore throws [RestoreException] carrying the readings, so the
     * caller can show them but must stop rather than continue Mode 01 polling
     * with unknown adapter addressing.
     */
    fun poll(
        send: (String) -> String,
        nanoTime: () -> Long = System::nanoTime
    ): Batch {
        val readings = mutableListOf<Reading>()
        var transportFailure: Exception? = null
        try {
            var setupIssue = ""
            for (command in setupCommands) {
                val raw = send(command)
                if (!isOk(raw)) {
                    setupIssue = "Configurazione Mazda non confermata · $command"
                    break
                }
            }
            if (setupIssue.isNotEmpty()) {
                channels.forEach { channel ->
                    readings += Reading(channel, null, setupIssue, "", 0L)
                }
            } else {
                for (channel in channels) {
                    val started = nanoTime()
                    val raw = send(channel.request)
                    val latency = ((nanoTime() - started) / 1_000_000L).coerceAtLeast(0L)
                    val decoded = channel.decode(IsoReply.parse("7E8", channel.request, raw))
                    readings += Reading(channel, decoded.value, decoded.issue, raw, latency)
                }
            }
        } catch (e: Exception) {
            transportFailure = e
        }

        val restoreIssue = restore(send)
        val batch = Batch(readings, restoreIssue.isEmpty(), restoreIssue)
        if (transportFailure != null) throw transportFailure
        if (!batch.restoreOk) {
            throw RestoreException(
                batch,
                "Ripristino modalità standard non confermato: $restoreIssue"
            )
        }
        return batch
    }
}
