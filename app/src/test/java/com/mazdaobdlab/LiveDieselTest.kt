package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class LiveDieselTest {
    private fun frame(channel: Diesel, payload: String = channel.sample, rx: String = "7E8"): String {
        val data = "62" + channel.request.drop(2) + payload
        val count = data.length / 2
        return if (count <= 7) "$rx 0$count $data"
        else "$rx %04X ".format(0x1000 + count) + data.take(12) +
            data.drop(12).chunked(14).mapIndexed { i, part ->
                "\r$rx %02X $part".format(0x20 + (i + 1) % 16)
            }.joinToString("")
    }

    private fun fake(
        sent: MutableList<String>,
        override: (String) -> String? = { null }
    ): (String) -> String = { command ->
        sent.add(command)
        override(command) ?: when {
            command in LiveDiesel.setupCommands || command in LiveDiesel.restoreCommands -> "OK"
            else -> LiveDiesel.channels.single { it.request == command }.let { frame(it) }
        }
    }

    @Test fun onlyDocumentedReadOnlyChannelsAreAdmittedInLive() {
        assertEquals(
            listOf("22042C", "22042D", "22F47A", "220432", "220434", "220380", "22DD01"),
            LiveDiesel.channels.map { it.request }
        )
        assertEquals(
            listOf(
                "mazda_pm_acc_g_l", "mazda_pm_gen_g_l", "mazda_dpf_dp_kpa",
                "mazda_regen_count", "mazda_regen_distance_km", "mazda_regen_flag",
                "mazda_pcm_odometer_km", "mazda_dpf_poll_ok", "mazda_dpf_values_count"
            ),
            LiveDiesel.columns
        )
        for (bad in listOf(
            "22042B", "220435", "22F469", "22F190", "2E042C0000", "3101042C",
            "ATSH7DF\r22042C", "ATSH720", "ATCRA728", "04", "14FF"
        )) assertFalse(bad, LiveDiesel.permitted(bad))
        assertTrue(columns.containsAll(LiveDiesel.columns))
        assertEquals(columns.size, columns.toSet().size)
    }

    @Test fun pollSwitchesHeaderReadsAllChannelsAndRestoresStandardMode() {
        val sent = mutableListOf<String>()
        var nanos = 0L
        val batch = LiveDiesel.poll(fake(sent)) { nanos += 2_000_000L; nanos }
        assertEquals(
            LiveDiesel.setupCommands + LiveDiesel.channels.map { it.request } + LiveDiesel.restoreCommands,
            sent
        )
        assertTrue(batch.restoreOk)
        assertEquals(LiveDiesel.channels.size, batch.freshValues.size)
        assertEquals(3.125, batch.freshValues.getValue(Diesel.PM), 0.0)
        assertEquals(1.14, batch.freshValues.getValue(Diesel.PRESSURE), 0.00001)
        assertEquals(100000.0, batch.freshValues.getValue(Diesel.ODO), 0.0)
        assertTrue(batch.readings.all { it.latencyMs == 2L && it.raw.isNotEmpty() })
    }

    @Test fun noDataNegativeAndWrongHeaderStayMissingAndRestoreStillRuns() {
        val sent = mutableListOf<String>()
        val batch = LiveDiesel.poll(fake(sent) { command ->
            when (command) {
                Diesel.PM.request -> "NO DATA"
                Diesel.PM_GEN.request -> "7E8 03 7F 22 31"
                Diesel.PRESSURE.request -> frame(Diesel.PRESSURE, rx = "7E9")
                else -> null
            }
        })
        val byChannel = batch.readings.associateBy { it.channel }
        assertNull(byChannel.getValue(Diesel.PM).value)
        assertTrue(byChannel.getValue(Diesel.PM).issue.isNotEmpty())
        assertNull(byChannel.getValue(Diesel.PM_GEN).value)
        assertTrue(byChannel.getValue(Diesel.PM_GEN).issue.contains("NRC 31"))
        assertNull(byChannel.getValue(Diesel.PRESSURE).value)
        assertTrue(byChannel.getValue(Diesel.PRESSURE).issue.contains("Indirizzo"))
        assertEquals(4, batch.freshValues.size)
        assertEquals(LiveDiesel.restoreCommands, sent.takeLast(LiveDiesel.restoreCommands.size))
        assertTrue(batch.restoreOk)
    }

    @Test fun setupFailureSkipsDidsButAttemptsEveryRestoreCommand() {
        val sent = mutableListOf<String>()
        val batch = LiveDiesel.poll(fake(sent) { command ->
            if (command == "ATSH7E0") "?" else null
        })
        assertTrue(batch.readings.all { it.value == null && it.issue.contains("ATSH7E0") })
        assertTrue(sent.none { it in LiveDiesel.channels.map { channel -> channel.request } })
        assertEquals(LiveDiesel.restoreCommands, sent.takeLast(LiveDiesel.restoreCommands.size))
        assertTrue(batch.restoreOk)
    }

    @Test fun transportErrorStillAttemptsRestoreAndIsRethrown() {
        val sent = mutableListOf<String>()
        val failure = assertThrows(IllegalStateException::class.java) {
            LiveDiesel.poll(fake(sent) { command ->
                if (command == Diesel.PRESSURE.request) throw IllegalStateException("socket chiuso")
                null
            })
        }
        assertEquals("socket chiuso", failure.message)
        assertEquals(LiveDiesel.restoreCommands, sent.takeLast(LiveDiesel.restoreCommands.size))
    }

    @Test fun restoreFailureCarriesReadingsAndAttemptsAllRestoreCommands() {
        val sent = mutableListOf<String>()
        val failure = assertThrows(LiveDiesel.RestoreException::class.java) {
            LiveDiesel.poll(fake(sent) { command ->
                if (command == "ATAR") "?" else null
            })
        }
        assertFalse(failure.batch.restoreOk)
        assertEquals(LiveDiesel.channels.size, failure.batch.freshValues.size)
        assertEquals(LiveDiesel.restoreCommands, sent.takeLast(LiveDiesel.restoreCommands.size))
    }

    @Test fun simulatorRequiresMazdaAddressingAndRestoresStandardPolling() {
        val sim = Simulator(extended = true) { 0L }
        assertEquals("NO DATA", sim.query(Diesel.PM.request))
        val batch = LiveDiesel.poll(sim::query)
        assertEquals(LiveDiesel.channels.size, batch.freshValues.size)
        assertTrue(batch.restoreOk)
        assertEquals("NO DATA", sim.query(Diesel.PM.request))
        assertEquals(54.0, Obd.decode(0x0D, sim.query("010D"))!!, 0.0)
    }

    @Test fun mapIsPolledOnlyWhenBitmapDeclaresIt() {
        val extended = Simulator(extended = true) { 0L }
        val extendedIds = Obd.scan(extended::query)
        assertTrue(0x0B in extendedIds)
        assertEquals(140.0, Obd.decode(0x0B, extended.query("010B"))!!, 0.0)
        assertTrue(0x0B in ScanPlan(extendedIds, false).each)
        assertTrue((0 until 40).any { 0x0B in ScanPlan(extendedIds, true).cycle(it) })

        val basic = Simulator { 0L }
        val basicIds = Obd.scan(basic::query)
        assertFalse(0x0B in basicIds)
        assertFalse(0x0B in ScanPlan(basicIds, false).each)
        assertFalse(0x0B in ScanPlan(basicIds, true).each)
    }

    @Test fun tripAnalysisReadsExplicitMazdaColumnsAndMissingPollRows() {
        val csv = "utc_ms,elapsed_ms,source,010D,schema_version,mazda_pm_acc_g_l," +
            "mazda_dpf_dp_kpa,mazda_dpf_poll_ok,mazda_dpf_values_count\n" +
            "1,0,SIM,0,3,3.125,1.14,1,7\n" +
            "2,2000,SIM,54,3,,,,\n"
        val trip = TripAnalysis.read(ByteArrayInputStream(csv.toByteArray()))
        assertEquals(1, trip.count["mazda_pm_acc_g_l"])
        assertEquals(3.125, trip.rows[0]["mazda_pm_acc_g_l"]!!, 0.0)
        assertNull(trip.rows[1]["mazda_pm_acc_g_l"])
        assertEquals(1, trip.count["mazda_dpf_poll_ok"])
    }
}
