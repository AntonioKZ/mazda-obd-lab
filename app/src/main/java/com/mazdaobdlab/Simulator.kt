package com.mazdaobdlab

import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Offline ECU fixture. The 60 s speed cycle averages 54 km/h. */
class Simulator(private val nanos: () -> Long = System::nanoTime) {
    private val start = nanos()

    fun query(command: String): String {
        require(Obd.allowed(command)) { "Comando non consentito" }
        val seconds = (nanos() - start) / 1e9
        val omega = Math.PI / 30
        val wave = sin(omega * seconds)
        val speed = 54 + 36 * wave
        val km = (54 * seconds + 36 * (1 - cos(omega * seconds)) / omega) / 3600

        return when (command) {
            "ATZ", "ATI" -> "ELM327 SIM"
            "ATDP" -> "ISO 15765-4 (CAN 11/500)"
            "ATRV" -> "13.9V"
            "0100" -> "41 00 18 18 00 01"
            "0120" -> "41 20 00 02 00 01"
            "0140" -> "41 40 00 00 00 05"
            "0160" -> "41 60 00 00 00 51"
            "0180" -> "41 80 00 00 00 01"
            "01A0" -> "41 A0 04 00 00 00"
            "0104" -> "41 04 " + hex(100 + 50 * wave, 2)
            "0105" -> "41 05 7F"
            "010C" -> "41 0C " + hex(4 * (900 + 18 * speed), 4)
            "010D" -> "41 0D " + hex(speed, 2)
            "012F" -> "41 2F 99"
            "015E" -> "41 5E " + hex(60 + 35 * wave, 4)
            "017A" -> "41 7A 01 " + hex(500 + 200 * wave, 4) + " 00 00 00 00"
            "017C" -> "41 7C 01 " + hex(3000 + 500 * wave, 4) + " 00 00 00 00 00 00"
            "01A6" -> "41 A6 " + hex(1345678 + km * 10, 8)
            "03" -> "43 02 01 33 20 02"
            "07" -> "47 00"
            "0A" -> "4A 00"
            else -> if (command.startsWith("AT")) "OK" else "NO DATA"
        }
    }

    private fun hex(value: Double, width: Int) =
        String.format(Locale.ROOT, "%0${width}X", value.roundToInt()).chunked(2).joinToString(" ")
}
