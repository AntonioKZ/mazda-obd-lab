package com.mazdaobdlab
import org.junit.Assert.*
import org.junit.Test
class PidObservationTest {
    @Test fun zeroAndMissingAreDistinct() {
        val a = PidObservation().add(4, "41 04 00", 30)
        assertEquals("Dato valido", a.status)
        val b = a.add(4, "NO DATA", 100)
        assertEquals(2, b.attempts)
        assertEquals(1, b.replies)
        assertEquals("NO DATA", b.status)
    }
    @Test fun partialAndUnknownAreNotValidated() {
        assertEquals("Dato incompleto o non valido", PidObservation().add(0x7A, "0: 41 7A 01 00 24 00", 30).status)
        assertEquals("RAW non validato", PidObservation().add(0x70, "0: 41 70 01 00 24 00", 30).status)
    }
}
