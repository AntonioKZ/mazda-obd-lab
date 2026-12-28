package com.mazdaobdlab

import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Offline ECU fixture. The 60 s speed cycle averages 54 km/h. */
class Simulator(private val extended: Boolean = false, private val nanos: () -> Long = System::nanoTime) {
    private val start = nanos()
    private var mazdaHeader = false
    private var mazdaFilter = false

    fun query(command: String): String {
        require(Obd.allowed(command) || LiveDiesel.permitted(command)) { "Comando non consentito" }
        val seconds = (nanos() - start) / 1e9
        val omega = Math.PI / 30
        val wave = sin(omega * seconds)
        val speed = 54 + 36 * wave
        val km = (54 * seconds + 36 * (1 - cos(omega * seconds)) / omega) / 3600

        if (command in LiveDiesel.setupCommands || command in LiveDiesel.restoreCommands) {
            when (command) {
                "ATSH7E0" -> mazdaHeader = true
                "ATCRA7E8" -> mazdaFilter = true
                "ATAR" -> mazdaFilter = false
                "ATSH7DF" -> mazdaHeader = false
            }
            return "OK"
        }
        if (LiveDiesel.channels.any { it.request == command }) {
            if (!extended || !mazdaHeader || !mazdaFilter) return "NO DATA"
            val loadNow = 40 + 28 * wave
            val payload = when (command) {
                Diesel.PM.request -> hex(1800 + 8 * loadNow, 4)
                Diesel.PM_GEN.request -> hex(2200 + 8 * loadNow, 4)
                Diesel.PRESSURE.request -> "01" + hex(80 + 2 * loadNow, 4) + "00000000"
                Diesel.COUNT.request -> "0140"
                Diesel.DISTANCE.request -> "00018000"
                Diesel.FLAG.request -> "00"
                Diesel.ODO.request -> hex(100000 + km, 6)
                else -> return "NO DATA"
            }
            val data = "62" + command.drop(2) + payload.replace(" ", "")
            val count = data.length / 2
            return if (count <= 7) "7E8 0$count $data"
                else "7E8 %04X ".format(Locale.ROOT, 0x1000 + count) + data.take(12) +
                    data.drop(12).chunked(14).mapIndexed { i, part ->
                        "\r7E8 %02X $part".format(Locale.ROOT, 0x20 + (i + 1) % 16)
                    }.joinToString("")
        }

        if (extended) {
            val load = 40 + 28 * wave
            val rail = hex(4200 + 100 * load, 4)
            val requested = hex(32 * (103 + load), 4)
            val measured = hex(32 * (103 + load - 2 * cos(omega * seconds)), 4)
            val position = hex(load * 2, 2)
            val egr = hex(100 - load, 2)
            when (command) {
                "0100" -> return "41 00 18 38 00 01"
                "010B" -> return "41 0B " + hex(100 + load, 2)
                "0120" -> return "41 20 20 02 00 01"
                "0140" -> return "41 40 40 80 00 05"
                "0160" -> return "41 60 E4 89 81 51"
                "0123" -> return "41 23 $rail"
                "0142" -> return "41 42 36 B0"
                "0149" -> return "41 49 $position"
                "0161", "0162" -> return "41 " + command.takeLast(2) + " " + hex(125 + load, 2)
                "0163" -> return "41 63 01 27"
                "0166" -> return "41 66 01 " + hex(32 * load, 4) + " 00 00"
                "0169" -> return "41 69 03 $egr $egr 00 00 00 00"
                "016D" -> return "41 6D 03 $rail $rail 00 00 00 00 00 00"
                "0170" -> return "00C\r0: 41 70 03 $requested ${measured.take(2)}\r1: ${measured.takeLast(2)} 00 00 00 00 00"
                "0171" -> return "41 71 03 $position $position 00 00 00"
                "0178" -> return "41 78 03 0B B8 0A 28 00 00 00 00"
            }
        }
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
