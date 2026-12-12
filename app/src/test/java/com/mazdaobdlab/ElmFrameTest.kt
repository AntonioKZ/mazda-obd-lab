package com.mazdaobdlab

import java.io.EOFException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ElmFrameTest {
    @Test fun promptEndsExactlyOneResponse() {
        val stream = "41 05 7F\r\n>NO DATA\r>".byteInputStream()
        assertEquals("41 05 7F\r\n", readElmFrame(stream))
        assertEquals("NO DATA\r", readElmFrame(stream))
    }

    @Test fun missingPromptDiscardsPartialPayload() {
        assertThrows(EOFException::class.java) { readElmFrame("41 05 7F".byteInputStream()) }
    }

    @Test fun invalidBytesAndOversizedRepliesFailClosed() {
        for (frame in listOf("A".repeat(4097), "41\u0000057F", "é")) {
            assertThrows(IOException::class.java) { readElmFrame("$frame>".byteInputStream()) }
        }
        assertEquals(4096, readElmFrame(("A".repeat(4096) + ">").byteInputStream()).length)
    }
}
