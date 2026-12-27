package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class TripAnalysisTest {
    @get:Rule val folder = TemporaryFolder()
    private fun read(text: String) = TripAnalysis.read(text.byteInputStream())

    @Test fun oldCsvMatchesJsonIgnoringGpsAndKeepsMissingPids() {
        val file = folder.newFile()
        file.writeText("utc_ms,elapsed_ms,source,latitude,longitude,010D,015E,0149,017A\n" +
            "10000,500,OBD,0,0,60,3,80,\n20000,10500,OBD,,,84,4.2,0,\n")
        val bytes = ByteArrayOutputStream()
        exportTrip(file, bytes, true)
        val reports = listOf(read(file.readText()), read(bytes.toString("UTF-8")))
        for (r in reports) {
            assertEquals(2, r.rows.size)
            assertEquals(10000L, r.duration)
            assertEquals(0.2, r.km!!, 1e-8)
            assertEquals(0.01, r.litres!!, 1e-8)
            assertEquals(5.0, r.stats.consumption!!, 1e-8)
            assertEquals(100.0, r.coverage!!, 0.01)
            assertEquals(listOf(0), r.highPedal)
            assertNull(r.rows.first()["latitude"])
            assertEquals(0, r.count["017A"])
            assertEquals(0.0, r.rows.last()["0149"]!!, 0.0)
        }
    }

    @Test fun skipsOverlongGapsAndTracksMarkers() {
        val r = read("elapsed_ms,source,010D,015E,event_ms,0170_cmd_kpa,0170_act_kpa\n" +
            "0,SIM,72,3,,150,\n20000,SIM,72,3,,160,155\n25000,SIM,72,,24000,150,151\n")
        assertEquals(1, r.gaps)
        assertEquals(0.1, r.km!!, 1e-8)
        assertEquals(listOf(2), r.markers)
        assertEquals(2, r.count["0170_act_kpa"])
        assertNull(r.litres)
        assertNull(r.stats.consumption)
        assertEquals(0.0, r.coverage!!, 0.0)
    }

    @Test fun rejectsUnexpectedDataAndMixedSessions() {
        for (text in listOf("[]","[{\"a\":[]}]","[{\"source\":\"SIM\"}]",
            "source,elapsed_ms,010D\nSIM,1,1\nOBD,2,2",
            "source,elapsed_ms,010D\nOBD,2,1\nOBD,2,1",
            "source,elapsed_ms,010D\nSIM,2,1\nSIM,1,2",
            "source,elapsed_ms,010D\nOBD,1,NaN",
            "source,elapsed_ms,010D\nOBD,1,-1",
            "source,elapsed_ms,010D,010D\nOBD,1,2,3")) {
            assertThrows(Exception::class.java) { read(text) }
        }
        val single = read("source,elapsed_ms,010D\nSIM,1,0")
        assertNull(single.km)
        assertNull(single.coverage)
    }
}
