package com.mazdaobdlab

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Single-use SPP session. Call connect/query from a worker, close from any thread. */
class Elm(private val device: BluetoothDevice) : Closeable {
    companion object {
        private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        fun hasPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < 31 ||
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
    }

    private val timer = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    @Volatile private var closed = false
    @Volatile private var socket: BluetoothSocket? = null
    private var ready = false
    private var firstRequest = true

    @SuppressLint("MissingPermission") // Activity checks CONNECT. Revocation propagates to the caller.
    @Synchronized
    fun connect(onSetup: (String, String) -> Unit = { _, _ -> }) {
        check(!closed && socket == null) { "Sessione Bluetooth non disponibile" }
        try {
            val channel = device.createRfcommSocketToServiceRecord(SPP)
            socket = channel
            if (closed) throw IOException("Connessione annullata")
            timed(15) { channel.connect() }
            val reset = exchange("ATZ", 6)
            onSetup("ATZ", reset)
            if (reset.isBlank()) throw IOException("ELM327 assente")
            // Try automatic protocol selection before the first OBD request.
            for (cmd in listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATTP0")) {
                val reply = exchange(cmd, 4)
                onSetup(cmd, reply)
                if (reply.lineSequence().none { it.trim() == "OK" }) {
                    throw IOException("ELM327 non compatibile ($cmd)")
                }
            }
            // Explicitly enable automatic CAN formatting and ISO-TP flow control.
            // Older clones may reject these commands; record the response and retain compatibility.
            for (cmd in listOf("ATCAF1", "ATCFC1")) {
                onSetup(cmd, exchange(cmd, 4))
            }
            ready = true
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    @Synchronized
    fun query(command: String): String {
        check(ready && !closed) { "ELM327 disconnesso" }
        require(!command.startsWith("AT") || command in setOf("ATI", "ATDP", "ATRV") || LiveDiesel.permitted(command))
        val probing = firstRequest && !command.startsWith("AT")
        val response = exchange(command, if (probing) 20 else 8)
        if (probing) firstRequest = false
        return response
    }

    private fun exchange(command: String, seconds: Long): String {
        require(Obd.allowed(command) || LiveDiesel.permitted(command)) { "Comando non consentito" }
        return wire(command, seconds)
    }

    /** Single-use inspection session. Never admit user text to the request path. */
    @Synchronized
    internal fun inspect(kind: CheckKind, record: (ScanRow) -> Unit, station: Station? = null) {
        check(ready && !closed && firstRequest)
        ready = false
        try {
            Inspection.run(kind, { command ->
                require(Inspection.permitted(command))
                wire(command, 5)
            }, record, station)
        } finally {
            if (!closed) runCatching { exchange("ATZ", 5) }
            close()
        }
    }

    private fun wire(command: String, seconds: Long): String {
        check(!closed)
        return timed(seconds) {
            val channel = socket ?: throw IOException("Socket chiuso")
            channel.outputStream.write((command + "\r").toByteArray(Charsets.US_ASCII))
            readElmFrame(channel.inputStream)
        }
    }

    // BluetoothSocket has no read timeout. Closing it also discards late replies.
    private fun <T> timed(seconds: Long, operation: () -> T): T {
        val finished = AtomicBoolean()
        val alarm = timer.schedule({
            if (finished.compareAndSet(false, true)) close()
        }, seconds, TimeUnit.SECONDS)
        try {
            val result = operation()
            if (!finished.compareAndSet(false, true)) throw SocketTimeoutException("Timeout ELM327")
            return result
        } catch (e: Exception) {
            close()
            if (finished.get()) throw SocketTimeoutException("Timeout ELM327").apply { initCause(e) }
            throw e
        } finally {
            alarm.cancel(false)
        }
    }

    // Never acquire the request monitor here: a blocked read holds it.
    override fun close() {
        closed = true
        try {
            socket?.close()
        } catch (_: IOException) {
            // The RFCOMM peer may already have disconnected.
        } finally {
            timer.shutdown()
        }
    }
}

internal fun readElmFrame(input: InputStream): String {
    val frame = StringBuilder()
    while (true) {
        val byte = input.read()
        if (byte < 0) throw EOFException("ELM327 disconnesso prima del prompt")
        if (byte == '>'.code) return frame.toString()
        if (frame.length >= 4096 || (byte !in 32..126 && byte !in 9..10 && byte != 13)) {
            throw IOException("Risposta ELM327 non valida")
        }
        frame.append(byte.toChar())
    }
}
