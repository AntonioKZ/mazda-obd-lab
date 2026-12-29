package com.mazdaobdlab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class SessionLogTest {
    @get:Rule val folder = TemporaryFolder()

    private fun logger(root: File, max: Long = 1_000_000): SessionLogger {
        var wall = 1_767_000_000_000L
        var elapsed = 10_000L
        return SessionLogger.create(root, "1.4.1", 8, "70", "abc1234",
            JSONObject().put("model", "Telefono prova").put("sdk", 35), max,
            wallClock = { wall += 1000; wall }, elapsedClock = { elapsed += 100; elapsed })
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
                zip.closeEntry()
            }
        }
        return entries
    }

    @Test fun completeSessionZipHasManifestChecksumsAndNoGpsVinMac() {
        val base = folder.newFolder("files")
        val root = File(base, "session-logs")
        val log = logger(root)
        val raw = File(base, "diagnostic-1-OBD.jsonl").apply {
            writeText("{\"command\":\"010C\",\"raw\":\"41 0C 0A\",\"vin\":\"VF1RFB00G57250363\",\"mac\":\"AA:BB:CC:DD:EE:FF\"}\n")
        }
        val trip = File(base, "trips/20261229-120000-OBD.csv").apply {
            parentFile.mkdirs()
            writeText("utc_ms,elapsed_ms,source,latitude,longitude,accuracy_m,010D\n1,0,OBD,37.1,15.1,4,0\n")
        }
        val ecu = File(base, "inspections/1-HS-OBD.json").apply {
            parentFile.mkdirs()
            writeText("{\"schema\":2,\"vin\":\"VF1RFB00G57250363\",\"rows\":[]}")
        }
        log.attach("raw", raw); log.attach("trip", trip); log.attach("ecu", ecu)
        log.log("obd_command", mapOf("command" to "010C", "raw" to "41 0C 0A", "latency_ms" to 12,
            "device" to LogRedaction.maskDevice("V-Linker", "AA:BB:CC:DD:EE:FF")))
        val out = ByteArrayOutputStream()
        log.exportZip(out)
        val entries = unzip(out.toByteArray())
        assertTrue(entries.keys.containsAll(listOf("manifest.json", "riepilogo.txt", "eventi.jsonl",
            "raw/diagnostic-1-OBD.jsonl", "viaggio/20261229-120000-OBD.csv",
            "viaggio/20261229-120000-OBD.json", "ecu/1-HS-OBD.json")))
        val all = entries.values.joinToString("\n") { it.toString(Charsets.UTF_8) }
        assertFalse(all.contains("37.1")); assertFalse(all.contains("VF1RFB00G57250363"))
        assertFalse(all.contains("AA:BB:CC:DD:EE:FF"))
        val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        assertTrue(manifest.getJSONObject("presence").getBoolean("trip"))
        val files = manifest.getJSONArray("files")
        for (i in 0 until files.length()) {
            val item = files.getJSONObject(i)
            val bytes = entries.getValue(item.getString("path"))
            assertEquals(bytes.size, item.getInt("bytes"))
            assertEquals(SessionLogger.sha256(bytes), item.getString("sha256"))
        }
        val sequences = entries.getValue("eventi.jsonl").toString(Charsets.UTF_8).lineSequence()
            .filter { it.isNotBlank() }.map { JSONObject(it).getLong("sequence") }.toList()
        assertEquals(sequences.sorted(), sequences)
        assertEquals(sequences.distinct(), sequences)
        log.close()
    }

    @Test fun exportWithoutTripOrEcuDeclaresAbsence() {
        val base = folder.newFolder("empty"); val log = logger(File(base, "session-logs"))
        val out = ByteArrayOutputStream(); log.exportZip(out)
        val entries = unzip(out.toByteArray())
        val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        assertFalse(manifest.getJSONObject("presence").getBoolean("raw"))
        assertFalse(manifest.getJSONObject("presence").getBoolean("trip"))
        assertFalse(manifest.getJSONObject("presence").getBoolean("ecu"))
        assertTrue(entries.getValue("riepilogo.txt").toString(Charsets.UTF_8).contains("non presente"))
        log.close()
    }

    @Test fun exportGeneratesTripFromSnapshotsWhenRecordingWasNotStarted() {
        val base = folder.newFolder("generated"); val log = logger(File(base, "session-logs"))
        log.log("decoded_snapshot", mapOf(
            "source" to "OBD", "cycle" to 1, "period_ms" to 1800,
            "values" to mapOf("010D" to 42.0, "010C" to 1750.0),
            "signals" to mapOf("0187_map_a_kpa" to 160.0),
            "diesel_fresh" to mapOf("PM_ACC" to 0.25), "diesel_poll_ok" to true
        ))
        val out = ByteArrayOutputStream(); log.exportZip(out)
        val entries = unzip(out.toByteArray())
        assertTrue(entries.containsKey("viaggio/viaggio-sessione.csv"))
        assertTrue(entries.containsKey("viaggio/viaggio-sessione.json"))
        val csv = entries.getValue("viaggio/viaggio-sessione.csv").toString(Charsets.UTF_8)
        assertTrue(csv.contains("generated_from_session_snapshots"))
        assertTrue(csv.contains("010D")); assertFalse(csv.contains("latitude"))
        val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        assertTrue(manifest.getJSONObject("presence").getBoolean("trip"))
        assertEquals("generated_from_session_snapshots",
            manifest.getJSONObject("presence").getString("trip_source"))
        log.close()
    }

    @Test fun reopenPreviousAfterCrashKeepsEventsAndAttachments() {
        val base = folder.newFolder("crash"); val root = File(base, "session-logs")
        val first = logger(root)
        val raw = File(base, "diagnostic-2-SIM.jsonl").apply { writeText("{}\n") }
        first.attach("raw", raw); first.log("simulator_start_requested"); first.flush(sync = true)
        // Niente close(): simula processo terminato dopo flush.
        val reopened = SessionLogger.openExisting(root, first.directory, "1.4.1", 8, "70", "abc1234")!!
        assertEquals(first.id, reopened.id)
        assertTrue(reopened.summary().eventCount >= 3)
        val out = ByteArrayOutputStream(); reopened.exportZip(out)
        assertTrue(unzip(out.toByteArray()).containsKey("raw/diagnostic-2-SIM.jsonl"))
        reopened.close()
    }

    @Test fun truncationMarkerAndRetentionProtectActiveAndPrevious() {
        val base = folder.newFolder("limits"); val root = File(base, "session-logs")
        val log = logger(root, max = 900)
        repeat(30) { log.log("decoded_snapshot", mapOf("values" to mapOf("010C" to 800.0 + it))) }
        log.flush(sync = true)
        assertTrue(log.summary().truncated)
        assertTrue(File(log.directory, "eventi.jsonl").readText().contains("log_truncated"))
        log.close()

        val manyRoot = File(folder.newFolder("many"), "session-logs")
        val created = (1..13).map {
            logger(manyRoot).also { item ->
                item.log("x"); item.flush(); item.close(); Thread.sleep(2)
            }
        }
        val active = created.last().id
        SessionLogger.retention(manyRoot, active, maxSessions = 10, maxTotalBytes = Long.MAX_VALUE)
        val remaining = SessionLogger.sessionDirectories(manyRoot).map { it.name }
        assertEquals(10, remaining.size)
        assertTrue(active in remaining)
        assertTrue(created[created.lastIndex - 1].id in remaining)
    }

    @Test fun redactionMasksIdentifiersButKeepsObdRaw() {
        val event = LogRedaction.json(JSONObject()
            .put("raw", "41 0C 0A").put("vin", "VF1RFB00G57250363")
            .put("note", "MAC AA:BB:CC:DD:EE:FF path /storage/emulated/0/x password=abc"))
        assertEquals("41 0C 0A", event.getString("raw"))
        assertEquals("[redatto]", event.getString("vin"))
        assertFalse(event.getString("note").contains("AA:BB"))
        assertFalse(event.getString("note").contains("/storage"))
        assertFalse(event.getString("note").contains("password=abc"))
    }

    @Test fun memoryFallbackExportsRedactedEventsAndDeclaresMissingAttachments() {
        var wall = 1_767_000_000_000L
        var elapsed = 1_000L
        val memory = MemorySessionLog(wall, elapsed, "directory /storage/emulated/0 non scrivibile",
            "1.4.1", 8, "locale", "abc1234", maxEvents = 3,
            wallClock = { wall += 1000; wall }, elapsedClock = { elapsed += 100; elapsed })
        repeat(5) { memory.log("ui_action", mapOf("index" to it, "vin" to "VF1RFB00G57250363")) }
        val out = ByteArrayOutputStream(); memory.exportZip(out)
        val entries = unzip(out.toByteArray())
        assertTrue(entries.keys.containsAll(listOf("manifest.json", "riepilogo.txt", "eventi.jsonl")))
        val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        assertEquals("memory", manifest.getString("storage"))
        assertFalse(manifest.getJSONObject("presence").getBoolean("raw"))
        assertTrue(manifest.getJSONObject("counts").getLong("dropped") > 0)
        val all = entries.values.joinToString("\n") { it.toString(Charsets.UTF_8) }
        assertFalse(all.contains("VF1RFB00G57250363"))
        assertFalse(all.contains("/storage/emulated"))
    }

    @Test fun fileLoggerFailureIsDetectableWithoutCrashingFallback() {
        val notDirectory = folder.newFile("session-logs-is-a-file")
        assertThrows(Exception::class.java) {
            SessionLogger.create(File(notDirectory, "child"), "1.4.1", 8, "locale", "abc1234")
        }
        val memory = MemorySessionLog(1L, 1L, "simulated", "1.4.1", 8, "locale", "abc1234")
        assertTrue(memory.log("app_open_memory_fallback"))
        assertEquals(1L, memory.eventCount())
    }
}
