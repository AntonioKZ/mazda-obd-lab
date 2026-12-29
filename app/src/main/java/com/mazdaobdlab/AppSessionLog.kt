package com.mazdaobdlab

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.antonio.skydcockpit.BuildConfig
import org.json.JSONObject
import java.io.File

/** Singleton di processo: rotazione Activity non crea una nuova sessione. */
internal object AppSessionLog {
    @Volatile private var logger: SessionLogger? = null
    @Volatile private var root: File? = null

    fun start(context: Context): SessionLogger {
        logger?.let {
            it.log("activity_recreated")
            return it
        }
        synchronized(this) {
            logger?.let { return it }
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
            val deleted = SessionLogger.retention(dir, created.id)
            if (deleted.isNotEmpty()) created.log("retention_applied", mapOf("deleted_sessions" to deleted.size))
            return created
        }
    }

    fun current(): SessionLogger? = logger
    fun log(type: String, fields: Map<String, Any?> = emptyMap()) { logger?.log(type, fields) }
    fun attach(kind: String, file: File, label: String = file.name) { logger?.attach(kind, file, label) }
    fun flush(sync: Boolean = false) { logger?.flush(sync) }

    fun previousDirectory(): File? {
        val dir = root ?: return null
        val active = logger?.id
        return SessionLogger.sessionDirectories(dir).firstOrNull { it.name != active }
    }

    fun openPrevious(): SessionLogger? {
        val dir = root ?: return null
        val previous = previousDirectory() ?: return null
        return SessionLogger.openExisting(
            dir, previous, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
            BuildConfig.BUILD_NUMBER, BuildConfig.COMMIT,
            elapsedClock = SystemClock::elapsedRealtime
        )
    }

    fun deleteOld(): Int {
        val dir = root ?: return 0
        val deleted = SessionLogger.deleteOld(dir, logger?.id)
        log("old_session_logs_deleted", mapOf("deleted_sessions" to deleted))
        return deleted
    }

    fun totalBytes(): Long = root?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    fun sessionCount(): Int = root?.let { SessionLogger.sessionDirectories(it).size } ?: 0
}
