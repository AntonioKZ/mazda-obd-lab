package com.mazdaobdlab

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.antonio.skydcockpit.BuildConfig
import org.json.JSONObject
import java.io.File

/** Singleton di processo. Il log è ausiliario: nessun suo errore deve chiudere l'app. */
internal object AppSessionLog {
    @Volatile private var logger: SessionLogger? = null
    @Volatile private var memory: MemorySessionLog? = null
    @Volatile private var root: File? = null
    @Volatile private var filesDir: File? = null
    @Volatile var startupError: String? = null
        private set

    fun start(context: Context): SessionLogger? {
        filesDir = context.noBackupFilesDir
        logger?.let { runCatching { it.log("activity_recreated") }; return it }
        memory?.let { it.log("activity_recreated", mapOf("storage" to "memory")); return null }
        synchronized(this) {
            logger?.let { return it }
            memory?.let { return null }
            return runCatching {
                val dir = File(context.noBackupFilesDir, "session-logs")
                root = dir
                val android = JSONObject()
                    .put("manufacturer", Build.MANUFACTURER.orEmpty())
                    .put("model", Build.MODEL.orEmpty())
                    .put("sdk", Build.VERSION.SDK_INT)
                    .put("release", Build.VERSION.RELEASE.orEmpty())
                val created = SessionLogger.create(
                    dir, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
                    BuildConfig.BUILD_NUMBER, BuildConfig.COMMIT, android,
                    elapsedClock = SystemClock::elapsedRealtime
                )
                logger = created
                runCatching {
                    val deleted = SessionLogger.retention(dir, created.id)
                    if (deleted.isNotEmpty()) created.log("retention_applied", mapOf("deleted_sessions" to deleted.size))
                }
                created
            }.getOrElse { error ->
                val message = error.message ?: error.javaClass.simpleName
                startupError = message
                val fallback = MemorySessionLog(
                    System.currentTimeMillis(), SystemClock.elapsedRealtime(), message,
                    BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
                    BuildConfig.BUILD_NUMBER, BuildConfig.COMMIT,
                    elapsedClock = SystemClock::elapsedRealtime
                )
                memory = fallback
                fallback.log("app_open_memory_fallback", mapOf(
                    "error" to message,
                    "app_version" to BuildConfig.VERSION_NAME,
                    "app_version_code" to BuildConfig.VERSION_CODE,
                    "automatic_vehicle_connection" to false
                ))
                null
            }
        }
    }

    fun current(): SessionLogger? = logger
    fun memoryFallback(): MemorySessionLog? = memory

    fun log(type: String, fields: Map<String, Any?> = emptyMap()) {
        val active = logger
        if (active != null) {
            val ok = runCatching { active.log(type, fields) }.getOrDefault(false)
            if (!ok) memory?.log(type, fields)
        } else memory?.log(type, fields)
    }

    fun attach(kind: String, file: File, label: String = file.name, origin: String = "") {
        val active = logger
        if (active == null) {
            memory?.log("file_attach_memory_only", mapOf("kind" to kind, "file_name" to file.name, "label" to label, "origin" to origin))
            return
        }
        runCatching { active.attach(kind, file, label, origin) }.onFailure { error ->
            memory?.log("file_attach_error", mapOf(
                "kind" to kind, "file_name" to file.name,
                "error" to (error.message ?: error.javaClass.simpleName)
            ))
        }
    }

    /** Baseline bytes for export fallback, with explicit origin. */
    fun baselineFallback(): Pair<Pair<String, ByteArray>, String>? = runCatching {
        val dir = filesDir ?: return null
        val (snapshot, file, origin) = BaselineStore(File(dir, "baselines")).autoBaseline()
        (file.name to file.readBytes()) to origin
    }.getOrNull()

    /** Attach selected/latest/initial baseline once to the current session. */
    fun prepareBaselineForCurrent(): String {
        val active = logger
        val fallback = baselineFallback() ?: return "absent"
        if (active == null) {
            memory?.log("baseline_auto_attached", mapOf(
                "origin" to fallback.second, "file_name" to fallback.first.first, "storage" to "memory"))
            return fallback.second
        }
        if (active.attachments().any { it.kind == "baseline" }) {
            return active.attachments().last { it.kind == "baseline" }.origin.ifEmpty { "attached_in_session" }
        }
        val dir = filesDir ?: return "absent"
        val (snapshot, file, origin) = BaselineStore(File(dir, "baselines")).autoBaseline()
        active.attach("baseline", file, "Baseline ${snapshot.label}", origin)
        active.log("baseline_auto_attached", mapOf(
            "origin" to origin, "label" to snapshot.label, "baseline_id" to snapshot.id))
        return origin
    }

    fun flush(sync: Boolean = false) { runCatching { logger?.flush(sync) } }

    fun previousDirectory(): File? = runCatching {
        val dir = root ?: return null
        val active = logger?.id
        SessionLogger.sessionDirectories(dir).firstOrNull { it.name != active }
    }.getOrNull()

    fun openPrevious(): SessionLogger? = runCatching {
        val dir = root ?: return null
        val previous = previousDirectory() ?: return null
        SessionLogger.openExisting(
            dir, previous, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
            BuildConfig.BUILD_NUMBER, BuildConfig.COMMIT,
            elapsedClock = SystemClock::elapsedRealtime
        )
    }.getOrNull()

    fun deleteOld(): Int = runCatching {
        val dir = root ?: return 0
        val deleted = SessionLogger.deleteOld(dir, logger?.id)
        log("old_session_logs_deleted", mapOf("deleted_sessions" to deleted))
        deleted
    }.getOrDefault(0)

    fun totalBytes(): Long = runCatching {
        root?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    fun sessionCount(): Int = runCatching {
        root?.let { SessionLogger.sessionDirectories(it).size } ?: 0
    }.getOrDefault(0)
}
