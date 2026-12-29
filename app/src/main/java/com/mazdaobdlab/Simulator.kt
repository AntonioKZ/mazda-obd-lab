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
                Diesel.FLAG.request -> "00000000"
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
            val grouped = mapOf(
                "0166" to "41 66 01 " + hex(32 * load, 4) + " 00 00",
                "0167" to "41 67 01 7F 00",
                "0168" to caf("416807363649000000"),
                "0169" to caf("41693F000080" + egr.replace(" ", "") + egr.replace(" ", "") + "80"),
                "016B" to "41 6B 01 50 00 00 00",
                "016C" to "41 6C 03 $position $position 00 00",
                "016D" to caf("416D03" + rail.replace(" ", "") + rail.replace(" ", "") + "000000000000"),
                "0170" to caf("417005" + requested.replace(" ", "") + "00000000000000"),
                "0171" to caf("417103" + position.replace(" ", "") + position.replace(" ", "") + "000000"),
                "0173" to "41 73 01 27 10 00 00",
                "0177" to "41 77 01 38 00 00 00",
                "0178" to caf("41780F0BB80A2802130211"),
                "017A" to caf("417A01006400000000"),
                "017F" to caf("417F03000F42400003A98000000000"),
                "0183" to caf("41830100C8000000000000"),
                "0187" to "41 87 01 " + measured + " 00 00",
                "018B" to "41 8B 5D 00 0D 00 00 01 42",
                "018C" to caf("418C3300203B7C00000000201CFFFF00000000"),
                "0192" to "41 92 0F 01",
                "019D" to "41 9D 00 32 00 32",
                "01A1" to caf("41A10100B4000000000000"),
                "01A4" to "41 A4 03 20 07 9B"
            )
            grouped[command]?.let { return it }
            when (command) {
                "0100" -> return "41 00 18 3A 80 01"
                "010B" -> return "41 0B " + hex(100 + load, 2)
                "010F" -> return "41 0F 36"
                "0111" -> return "41 11 $position"
                "0120" -> return "41 20 20 02 20 11"
                "0133" -> return "41 33 65"
                "013C" -> return "41 3C 0B B8"
                "0140" -> return "41 40 6C D0 00 1D"
                "0142" -> return "41 42 36 B0"
                "0143" -> return "41 43 00 5D"
                "0145" -> return "41 45 $position"
                "0146" -> return "41 46 34"
                "0149", "014A" -> return "41 " + command.takeLast(2) + " " + position
                "014C" -> return "41 4C $position"
                "015C" -> return "41 5C 6E"
                "015D" -> return "41 5D 67 E4"
                "0160" -> return "41 60 E7 B9 A3 53"
                "0161", "0162" -> return "41 " + command.takeLast(2) + " " + hex(125 + load, 2)
                "0163" -> return "41 63 01 27"
                "0180" -> return "41 80 22 34 40 0D"
                "018E" -> return "41 8E 89"
                "019E" -> return "41 9E 00 6B"
                "01A0" -> return "41 A0 D4 00 00 00"
                "01A2" -> return "41 A2 01 00"
                "0123" -> return "41 23 $rail"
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
            "020200" -> "42 02 00 01 33"
            "020400" -> "42 04 00 66"
            "020500" -> "42 05 00 7F"
            "020C00" -> "42 0C 00 0C 80"
            "020D00" -> "42 0D 00 00"
            "021100" -> "42 11 00 00"
            "022300" -> "42 23 00 0F A0"
            "03" -> "43 02 01 33 20 02"
            "07" -> "47 00"
            "0A" -> "4A 00"
            else -> if (command.startsWith("AT")) "OK" else "NO DATA"
        }
    }

    /** ELM CAF1 segmented format with padded final chunk, as observed on the V-Linker. */
    private fun caf(data: String): String {
        val clean = data.replace(" ", "")
        val count = clean.length / 2
        if (count <= 7) return clean.chunked(2).joinToString(" ")
        val chunks = mutableListOf(clean.take(12))
        var rest = clean.drop(12)
        while (rest.isNotEmpty()) {
            chunks += rest.take(14).padEnd(14, '0')
            rest = rest.drop(14)
        }
        return "%03X\r".format(Locale.ROOT, count) + chunks.mapIndexed { i, part ->
            "$i: " + part.chunked(2).joinToString(" ")
        }.joinToString("\r")
    }

    private fun hex(value: Double, width: Int) =
        String.format(Locale.ROOT, "%0${width}X", value.roundToInt()).chunked(2).joinToString(" ")
}
