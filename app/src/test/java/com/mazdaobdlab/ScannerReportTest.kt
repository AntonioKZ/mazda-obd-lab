package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class ScannerReportTest {
    @Test fun duplicateSectionHeadersAndObdMirrorAreHandled() {
        val old = "P0101(00) &#91;0x010100&#93; Archive (inactive)\nStatus: Test failed since last DTC clear, Test not completed during this operation cycle"
        val report = ScannerReport.parse("""
            ============================
            OBD-IIOBD-II
            DTCs: 2
            -------------------------
            $old
            -------------------------
            P0299(00) [0x029900]
            Status: Test not completed since last DTC clear, Test not completed during this operation cycle
            ============================
            Engine control unitEngine control unit
            DTCs: 1
            -------------------------
            $old
            ============================
            ABS control unit
            No DTC found.
            ============================
            MultimediaMultimedia
            DTCs: 1
            -------------------------
            B1050(16) [0x905016]
            Status: Test failed (current drive cycle), Confirmed
        """.trimIndent())
        assertEquals(1, report.duplicates)
        assertEquals(3, report.entries.size)
        val (missing, history, fail) = report.entries
        assertEquals(Finding.INCOMPLETE, missing.finding)
        assertEquals("Motore", history.module)
        assertTrue(history.incomplete)
        assertEquals(Finding.HISTORY, history.finding)
        assertEquals("B1050:16", fail.code)
        assertEquals("Multimedia", fail.module)
        assertEquals(Finding.CYCLE, fail.finding)
        assertTrue(fail.confirmed)
    }

    @Test fun neverInventACurrentFailureOrMergeTwoModules() {
        val entries = ScannerReport.parse("""
            ======
            ABS
            P0400:00
            Status: Confirmed
            ======
            PCM
            P0400:00
            Status: Confirmed
            P0234
            P0607(00)
            Status: Pending
            P0123(00)
            Status: Test failed since last DTC clear
        """.trimIndent()).entries
        assertEquals(listOf(Finding.CONFIRMED, Finding.CONFIRMED, Finding.UNKNOWN, Finding.PENDING, Finding.HISTORY),
            entries.map { it.finding })
        assertTrue(ScannerReport.parse("No DTC found.").entries.isEmpty())
    }

    @Test fun repeatedAndIncompleteCodesRemainSeparateFromFailures() {
        val status = "Status: Test not completed during this operation cycle"
        val incomplete = (0..51).joinToString("\n") { "P%04X(00)\n%s".format(it + 256, status) }
        val historical = (1..3).joinToString("\n") { "P%04X(00) Archive (inactive)\nStatus: Test failed since last DTC clear".format(it) }
        val report = ScannerReport.parse("=====\nOBD-II\n$incomplete\n$historical\n=====\nPCM\n$historical" +
            "\n=====\nAudio\nB1111(16)\nStatus: Test failed (current drive cycle), Confirmed")
        assertEquals(3, report.duplicates)
        assertEquals(mapOf(Finding.INCOMPLETE to 52, Finding.HISTORY to 3, Finding.CYCLE to 1),
            report.entries.groupingBy { it.finding }.eachCount())
    }
}
