package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class DieselTest {
    private fun demo(): Scan {
        val rows = mutableListOf<ScanRow>()
        Inspection.run(CheckKind.MAZDA, ScanDemo()::send, record = { rows.add(it) })
        return Scan(CheckKind.MAZDA, "SIM", 100, rows, dashKm = 100000)
    }

    private fun replace(scan: Scan, ch: Diesel, body: String): Scan {
        return scan.copy(rows = scan.rows.map {
            if (it.step.request == ch.request) it.copy(raw = "7E8 0${3 + body.length / 2} 62" + ch.request.drop(2) + body) else it
        })
    }

    @Test fun demoUsesRealParserAndPreservesReference() {
        val s = demo()
        assertTrue(s.rows.all { it.step.station == Station.ENGINE })
        assertEquals(2, s.rows.count { it.step.request == Inspection.SPEED })
        assertEquals(9, Diesel.entries.size)
        assertTrue(Diesel.entries.all { s.measure(it).value != null })
        assertEquals(100000.0, s.measure(Diesel.ODO).value!!, 0.0)
        assertEquals(3.125, s.measure(Diesel.PM).value!!, 0.0)
        assertEquals(1.14, s.measure(Diesel.PRESSURE).value!!, 0.00001)
        assertEquals(150.0, s.measure(Diesel.DISTANCE).value!!, 0.0)
        assertEquals(320.0, s.measure(Diesel.COUNT).value!!, 0.0)
        assertEquals(0.0, s.measure(Diesel.FLAG).value!!, 0.0)
        assertEquals(3.0, s.measure(Diesel.OIL_COUNT).value!!, 0.0)
        assertEquals(0.0, s.gap()!!, 0.0)
        val json = s.json()
        assertEquals(s, readScan(json.toString()))
        assertEquals(-1.0, s.copy(dashKm = 100001).json().getDouble("pcm_minus_dash_km"), 0.0)
        assertTrue(s.copy(dashKm = null).json().isNull("dash_km_manual"))
        val odometer = json.getJSONArray("rows").getJSONObject(1)
        assertEquals("km", odometer.getString("unit"))
        assertTrue(odometer.getBoolean("experimental"))
        odometer.put("value", 3)
        assertEquals(100000.0, readScan(json.toString()).measure(Diesel.ODO).value!!, 0.0)
        odometer.put("request", "22F190")
        assertThrows(IllegalArgumentException::class.java) { readScan(json.toString()) }
    }

    @Test fun rejectBadLengthsMasksReservedAndNegativeRepliesForAllChannels() {
        for (c in Diesel.entries) {
            for (p in listOf("7E8037F2231", "NO DATA", "7E803620001", "7E9 06 62DD01000001")) {
                assertNull(c.decode(IsoReply.parse("7E8", c.request, p)).value)
            }
            assertNull(c.decode(IsoReply(List(c.sample.length / 2) { 255 })).value)
            assertNull(c.decode(IsoReply(List(8) { 0 })).value)
            assertNull(c.decode(IsoReply(emptyList())).value)
            assertFalse(Inspection.permitted(c.request + "\r04"))
            assertFalse(Obd.allowed(c.request))
        }
        fun read(ch: Diesel, vararg bytes: Int) = ch.decode(IsoReply(bytes.toList())).value
        assertNull(read(Diesel.ODO, 0, 0))
        assertEquals(0.0, read(Diesel.ODO, 0, 0, 0)!!, 0.0)
        assertNull(read(Diesel.DISTANCE, 1, 0, 0, 1))
        assertNull(read(Diesel.DISTANCE, 0, 255, 255, 255))
        assertNull(read(Diesel.PRESSURE, 0, 0, 0))
        assertNull(read(Diesel.PRESSURE, 3, 0, 0))
        assertNull(read(Diesel.PRESSURE, 9, 0, 0, 0, 0, 0, 0))
        assertEquals(-0.2, read(Diesel.PRESSURE, 1, 255, 236)!!, 0.00001)
        assertEquals(2.0, read(Diesel.FLAG, 2)!!, 0.0)
        assertEquals(0.0, read(Diesel.FLAG, 0, 0, 0, 0)!!, 0.0)
        assertEquals(3.0, read(Diesel.FLAG, 0, 0, 0, 3)!!, 0.0)
        assertNull(read(Diesel.FLAG, 0, 0, 0))
        assertNull(read(Diesel.OIL_COUNT, 0, 1))
        val bad = replace(demo(), Diesel.ODO, "FF")
        assertTrue(bad.json().getJSONArray("rows").getJSONObject(1).isNull("value"))
        assertNull(bad.gap())
    }

    @Test fun noWritesNoBroadcastAndSpeedGateBeforeAndDuring() {
        val requests = setOf("22DD01", "22042C", "22042B", "22042D", "220432", "220434", "22F47A", "220380", "220435")
        assertEquals(requests, Inspection.plan(CheckKind.MAZDA).map { it.request }.toSet())
        for (bad in listOf("220436", "22DD02", "22DD010434", "22F190", "2EDD01000000", "3101", "ATSH7DF"))
            assertFalse(Inspection.permitted(bad))
        for (stop in 1..2) for (speed in listOf("7E803410D01", "NO DATA", "7E903410D00")) {
            val demo = ScanDemo()
            val sent = mutableListOf<String>()
            var n = 0
            assertThrows(IllegalStateException::class.java) {
                Inspection.run(CheckKind.MAZDA, {
                    sent.add(it)
                    if (it == "010D" && ++n == stop) speed else demo.send(it)
                }, {})
            }
            assertEquals("010D", sent.last())
            assertFalse(sent.contains("220432"))
            assertEquals(if (stop == 1) 0 else 5, sent.count { it in requests })
            assertTrue(sent.filter { it.startsWith("ATSH") }.all { it == "ATSH7E0" })
        }
    }

    @Test fun intervalRequiresSameSourceManualOdometersAndOneCounterStep() {
        val old = demo()
        val next = replace(replace(replace(old, Diesel.ODO, "018768"), Diesel.COUNT, "0141"),
            Diesel.DISTANCE, "00008000").copy(time = 200L, dashKm = 100200)
        val simulated = mutableListOf<ScanRow>()
        Inspection.run(CheckKind.MAZDA, ScanDemo(true)::send, record = { simulated.add(it) })
        assertEquals(300.0, compareDiesel(old, next.copy(rows = simulated))!!.interval!!, 0.0)
        val diff = compareDiesel(old, next)!!
        assertEquals(200.0, diff.km, 0.0)
        assertEquals(300.0, diff.interval!!, 0.0)
        assertNull(compareDiesel(old, next.copy(origin = "OBD")))
        assertNull(compareDiesel(old, next.copy(note = "timeout")))
        assertNull(compareDiesel(old, next.copy(dashKm = null)))
        assertNull(compareDiesel(old, next.copy(dashKm = 100100)))
        assertNull(compareDiesel(next, old))
        for (count in listOf("0142", "0140", "0111", "FFFF"))
            assertNull(compareDiesel(old, replace(next, Diesel.COUNT, count))!!.interval)
        assertNull(compareDiesel(old, replace(next, Diesel.FLAG, "02"))!!.interval)
        assertNull(compareDiesel(old, replace(next, Diesel.DISTANCE, "00030000"))!!.interval)
    }

    @Test fun wideCsvHasSignedCorrectionsAndSeparateUnits() {
        val file = "\uFEFFtime;DPF_ASH(g);OIL_DIL(%);INJ_CMP_1(mg/str);INJ_CMP_2[mm3/str];DPF_REG_INT(count);NOISE\n" +
            "1;2,1;3,2;\"-0,21\";0.4;2;private\n" +
            "2;2,2;;-0,12;0,2;2;private\n"
        val values = DieselCsv.parse(file)
        assertEquals(5, values.size)
        assertEquals(-0.21, values[2].low, 0.001)
        assertEquals(-0.12, values[2].last, 0.001)
        assertEquals(1, values[1].samples)
        assertEquals("mm³/str", values[3].unit)
        assertFalse(values.toString().contains("private"))
        assertEquals("g/L", DieselCsv.parse("time,PM_ACC(g/L)\n1,0.5").single().unit)
    }

    @Test fun longCsvRejectsInvalidUnitsBadSamplesAndMalformedRows() {
        val file = "SECONDS;PID;VALUE;UNITS;LATITUDE;LONGTITUDE\n" +
            "0;OIL_DIL;101;%;hidden;hidden\n1;OIL_DIL;4,2;%;hidden;hidden\n" +
            "2;OIL_DIL;5;g;hidden;hidden\n3;OIL_DIL;50;psi;hidden;hidden\n" +
            "4;DPF_REG_CNT;2.5;count;hidden;hidden\n5;PM_ACC;0;g/L;hidden;hidden\n" +
            "6;PM_ACC;NaN;g/L;hidden;hidden\n7;OIL_DIL(%);10;g;hidden;hidden"
        val s = DieselCsv.parse(file)
        assertEquals(3, s.size)
        assertTrue(s.all { it.samples == 1 })
        assertEquals(Diesel.PM, s.last().channel)
        assertEquals(0.0, s.last().last, 0.0)
        assertFalse(s.toString().contains("hidden"))
        for (bad in listOf("time,PM_ACC\n1,4", "PM_ACC(g/L),PM_ACC(g/L)\n1,2",
            "time;PM_ACC(g/L)\n1;4;3", "time;PM_ACC(g/L)\n1;\"4", "x".repeat(DieselCsv.LIMIT + 1)))
            assertThrows(IllegalArgumentException::class.java) { DieselCsv.parse(bad) }
    }
}
