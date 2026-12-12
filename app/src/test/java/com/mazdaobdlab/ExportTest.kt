package com.mazdaobdlab

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class ExportTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun csvAndJsonKeepUnitsSourceAndMissingSamples() {
        val file = folder.newFile()
        file.writeText("utc_ms,elapsed_ms,source,latitude,010D,015E\n" +
            "1730000000000,1000,SIM,,54,3.5\n1730000001000,2000,SIM,,0,\n")
        val out = ByteArrayOutputStream()
        exportTrip(file, out, false)
        assertArrayEquals(file.readBytes(), out.toByteArray())
        out.reset()
        exportTrip(file, out, true)
        val rows = JSONArray(out.toString("UTF-8"))
        assertEquals(2, rows.length())
        val first = rows.getJSONObject(0)
        assertEquals(1730000000000L, first.getLong("utc_ms"))
        assertEquals("SIM", first.getString("source"))
        assertTrue(first.isNull("latitude"))
        assertEquals(3.5, first.getDouble("015E"), 0.001)
        assertEquals(0, rows.getJSONObject(1).getInt("010D"))
        assertTrue(rows.getJSONObject(1).isNull("015E"))
    }
}
