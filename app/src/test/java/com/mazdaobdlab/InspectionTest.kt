package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class InspectionTest {
    private fun parse(s: String) = IsoReply.parse("7E8", "22F188", s)
    @Test fun validatesPciAndAllowsPadding() {
        assertEquals("TEST", parse("7E8 07 62 F1 88 54 45 53 54").software())
        assertEquals("SOFTWARE", parse("7E8100B62F188534F46\r7E82154574152450000\r>").software())
        for (invalid in listOf("7E90762F18854455354", "7E80762F18954455354",
            "7E8100B62F188534F46\r7E82254574152450000", "7E8100B62F188534F46",
            "7E80762F188544553", "7E80762F18854455354\r7E80762F18854455354",
            "7E80762F18854455354\rCAN ERROR", "7E8037F2231", "NO DATA", "62F18854455354"))
            assertNull(invalid, parse(invalid).software())
        assertTrue(parse("7E8037F2231").problem.endsWith("31"))
    }

    @Test fun statusRecordIsNotAFailureByDefault() {
        val raw = "7E8 10 0B 59 02 FF 02 99 00\r7E8 21 40 92 38 16 0A 00 00"
        val (test, fault) = IsoReply.parse("7E8", "1902FF", raw).faults()!!
        assertEquals("P0299:00", test.code)
        assertEquals(Finding.INCOMPLETE, test.finding)
        assertEquals("B1238:16", fault.code)
        assertEquals(Finding.CYCLE, fault.finding)
        assertTrue(fault.message.contains("confermato"))
        assertEquals(Finding.HISTORY, Fault("P0001:00", 0x60).finding)
        assertNull(IsoReply(listOf(0xFF, 1, 2)).faults())
        assertNull(IsoReply(listOf(0)).faults())
        assertTrue(IsoReply(listOf(0xFF)).faults()!!.isEmpty())
    }

    @Test fun denyOtherCommandsAndNeverTransmitOnAnUnconfirmedBus() {
        for (s in listOf("04", "14FFFFFF", "3101", "2E123411", "27", "ATSH7DF", "ATCRA123",
            "22F190", "22F188\r04", "1902FF\n", "10FF", "STP52", "010D;04")) {
            assertFalse(s, Inspection.permitted(s))
        }
        for (bad in listOf("ATDPN", "ATH1", "ATD0", "ATCAF1", "ATCFC1", "ATTP6", "ATCRA7E8",
            "ATSH7E0", "010D", "STP53", "STPR")) {
            val demo = ScanDemo()
            val sent = mutableListOf<String>()
            assertThrows(IllegalStateException::class.java) {
                Inspection.run(CheckKind.MS, { cmd ->
                    sent.add(cmd)
                    if (cmd == bad) (if (cmd == "010D") "7E803410D02" else "?") else demo.send(cmd)
                }, {})
            }
            assertFalse(bad, sent.any { it.startsWith("19") || it.startsWith("22") })
        }
    }

    @Test fun simulatorBothBusesAndArchive() {
        for (kind in listOf(CheckKind.HS, CheckKind.MS)) {
            val result = mutableListOf<ScanRow>()
            Inspection.run(kind, ScanDemo()::send, record = { result.add(it) })
            val decoded = readScan(Scan(kind, "SIM", 15L, result).json().toString())
            assertEquals(result, decoded.rows)
            assertEquals(Inspection.plan(kind), result.map { it.step }.filter { it.request != Inspection.SPEED })
            assertTrue(result.filter { it.step.request == Inspection.SOFTWARE }.all { it.reply.software() != null })
            assertTrue(result.filter { it.step.request == Inspection.DTC }.all { it.reply.faults() != null })
        }
    }

    @Test fun scannerInventoryIsIndependentOfLiveAddresses() {
        val example = """
            Engine control unit
            Manufacturer ECU software number: SIM-001
            VIN: DO-NOT-PERSIST
            --------------------
            ABS control unit
            Boot software identification: ABS-TEST
            ECU serial number: PRIVATE
            ========
            Engine control unitEngine control unit
            P0400(00) Archive (inactive)
            Status: Test failed since last DTC clear
            ========
            ABS control unit
            No DTC found.
            ========
            MultimediaMultimedia
            B1000(16)
            Status: Test failed (current drive cycle), Confirmed
        """.trimIndent()
        val r = EcuReport.parse(example)
        assertEquals(3, r.modules.size)
        assertEquals("SIM-001", r.modules.first().software)
        assertTrue(r.modules[1].noDtc)
        assertEquals("ABS-TEST", r.modules[1].boot)
        assertNull(r.modules.last().target)
        assertEquals(Finding.HISTORY, r.modules.first().entries.single().finding)
        assertFalse(r.toString().contains("DO-NOT-PERSIST"))
        assertFalse(r.toString().contains("PRIVATE"))
    }
}
