package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class ObdTest {
    @Test fun automaticCanSetupDoesNotPermitArbitraryCommands() {
        assertTrue(Obd.allowed("ATCAF1"))
        assertTrue(Obd.allowed("ATCFC1"))
        for (cmd in listOf("ATCAF0", "ATCFC0", "ATSH7E0", "ATFCSD300000", "04", "2E123400", "3101")) {
            assertFalse(cmd, Obd.allowed(cmd))
        }
    }

    @Test fun incompleteDpfFrameIsNotDecoded() {
        assertNull(Obd.decode(0x7A, "009\r0: 41 7A 01 00 24 00\r>"))
        assertNull(Obd.decode(0x7A, "0: 41 7A 01 00 24 00\r>"))
    }

    @Test fun segmentedDpfMustBeCompleteAndOrdered() {
        val raw = "00B\r0: 41 7C 01 0B B8 00\r1: 00 00 00 00 00\r>"
        assertEquals(260.0, requireNotNull(Obd.decode(0x7C, raw)), 0.001)
        assertNull(Obd.decode(0x7C, raw.replace("1:", "2:")))
        assertNull(Obd.decode(0x7C, raw.replace("00B", "00A")))
    }

    @Test fun cafRejectsWrongCountSequenceAndPrefix() {
        val raw = "009\r0: 41 7A 01 FF EE 00\r1: 00 00 00 00 00 00 00"
        assertEquals(-0.18, Obd.decode(0x7A, raw)!!, 0.001)
        assertNull(Obd.decode(0x7A, raw.replace("009", "00A")))
        assertNull(Obd.decode(0x7A, raw.replace("1:", "2:")))
        assertNull(Obd.decode(0x7A, raw.replace("41 7A", "41 7B")))
        assertNull(Obd.decode(0x7A, raw.substringBefore("1:")))
    }

    @Test fun multipleControllersAreMergedOnlyForSupportAndCodes() {
        assertEquals(setOf(5, 12), Obd.scan { "410008000000\r410000100000" })
        assertNull(Obd.decode(5, "410580\r410581"))
        assertEquals(listOf("C1234", "U0123", "B0011"), Obd.dtcs("03", "43015234\r4302C1238011"))
    }

    @Test fun odometerIsUnsignedAndRejectsSentinel() {
        assertEquals(214748364.8, requireNotNull(Obd.decode(166, "41A680000000")), 0.01)
        assertNull(Obd.decode(166, "41A6FFFFFFFF"))
    }
}
