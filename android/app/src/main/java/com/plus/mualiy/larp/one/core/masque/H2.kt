package com.plus.mualiy.larp.one.core.masque

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Minimal HTTP/2 client connection (RFC 9113) — just enough for a MASQUE
 * extended CONNECT (RFC 8441) session: preface, SETTINGS, HEADERS, DATA,
 * WINDOW_UPDATE, PING and GOAWAY. One request stream at a time.
 */
class H2Connection(
    private val input: DataInputStream,
    private val output: OutputStream,
) {
    companion object {
        const val PREFACE = "PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n"
        const val TYPE_DATA = 0x0
        const val TYPE_HEADERS = 0x1
        const val TYPE_RST_STREAM = 0x3
        const val TYPE_SETTINGS = 0x4
        const val TYPE_PING = 0x6
        const val TYPE_GOAWAY = 0x7
        const val TYPE_WINDOW_UPDATE = 0x8

        const val FLAG_END_STREAM = 0x1
        const val FLAG_END_HEADERS = 0x4
        const val FLAG_ACK = 0x1

        const val SETTINGS_ENABLE_CONNECT_PROTOCOL = 0x8

        /** Frame builder: length(24) type(8) flags(8) stream(31) payload. */
        fun frame(type: Int, flags: Int, streamId: Int, payload: ByteArray): ByteArray {
            val out = ByteArray(9 + payload.size)
            out[0] = ((payload.size ushr 16) and 0xFF).toByte()
            out[1] = ((payload.size ushr 8) and 0xFF).toByte()
            out[2] = (payload.size and 0xFF).toByte()
            out[3] = type.toByte()
            out[4] = flags.toByte()
            out[5] = ((streamId ushr 24) and 0xFF).toByte()
            out[6] = ((streamId ushr 16) and 0xFF).toByte()
            out[7] = ((streamId ushr 8) and 0xFF).toByte()
            out[8] = (streamId and 0xFF).toByte()
            System.arraycopy(payload, 0, out, 9, payload.size)
            return out
        }
    }

    data class Frame(val type: Int, val flags: Int, val streamId: Int, val payload: ByteArray)

    val closed = AtomicBoolean(false)
    private val writeLock = Any()

    // stream 1 state (the CONNECT-IP session)
    private val headerQueue = ArrayBlockingQueue<List<Pair<String, String>>>(4)
    private val dataListener = ConcurrentHashMap<Int, (ByteArray) -> Unit>()
    @Volatile var onStreamClose: ((Int) -> Unit)? = null

    fun start() {
        // client preface + initial SETTINGS (large windows so IP flows freely)
        val settings = ByteArray(6)
        // SETTINGS_INITIAL_WINDOW_SIZE = 0x4, value 2^30
        settings[0] = 0; settings[1] = 0; settings[2] = 0x4
        settings[3] = 0x40; settings[4] = 0; settings[5] = 0
        val payload = settings + byteArrayOf(0, 0, 0x8, 0, 0, 0, 1) // ENABLE_CONNECT_PROTOCOL=1
        synchronized(writeLock) {
            output.write(PREFACE.toByteArray(Charsets.US_ASCII))
            output.write(frame(TYPE_SETTINGS, 0, 0, payload))
            output.flush()
        }
        Thread({ readerLoop() }, "h2-reader").apply { isDaemon = true; start() }
    }

    private fun readerLoop() {
        try {
            val header = ByteArray(9)
            while (!closed.get()) {
                input.readFully(header)
                val len = ((header[0].toInt() and 0xFF) shl 16) or
                    ((header[1].toInt() and 0xFF) shl 8) or (header[2].toInt() and 0xFF)
                val type = header[3].toInt() and 0xFF
                val flags = header[4].toInt() and 0xFF
                val streamId = ((header[5].toInt() and 0x7F) shl 24) or
                    ((header[6].toInt() and 0xFF) shl 16) or
                    ((header[7].toInt() and 0xFF) shl 8) or (header[8].toInt() and 0xFF)
                val payload = ByteArray(len)
                if (len > 0) input.readFully(payload)
                handle(Frame(type, flags, streamId, payload))
            }
        } catch (_: Exception) {
            close()
        }
    }

    private fun handle(f: Frame) {
        when (f.type) {
            TYPE_SETTINGS -> if (f.flags and FLAG_ACK == 0) {
                // acknowledge; also consume values (we accept defaults)
                send(TYPE_SETTINGS, FLAG_ACK, 0, ByteArray(0))
            }
            TYPE_PING -> if (f.flags and FLAG_ACK == 0) {
                send(TYPE_PING, FLAG_ACK, 0, f.payload)
            }
            TYPE_HEADERS -> {
                val block = if (f.flags and FLAG_END_HEADERS != 0) f.payload else readContinuation(f.payload)
                headerQueue.offer(Hpack.decode(block))
            }
            TYPE_DATA -> {
                dataListener[f.streamId]?.invoke(f.payload)
                // replenish flow control generously
                send(TYPE_WINDOW_UPDATE, 0, 0, windowUpdate(f.payload.size))
                send(TYPE_WINDOW_UPDATE, 0, f.streamId, windowUpdate(f.payload.size))
            }
            TYPE_RST_STREAM -> {
                onStreamClose?.invoke(f.streamId)
            }
            TYPE_GOAWAY -> close()
            TYPE_WINDOW_UPDATE -> { /* plenty of window */ }
        }
    }

    private fun readContinuation(first: ByteArray): ByteArray {
        var block = first
        while (true) {
            val h = ByteArray(9)
            input.readFully(h)
            val len = ((h[0].toInt() and 0xFF) shl 16) or
                ((h[1].toInt() and 0xFF) shl 8) or (h[2].toInt() and 0xFF)
            val type = h[3].toInt() and 0xFF
            val flags = h[4].toInt() and 0xFF
            val payload = ByteArray(len)
            if (len > 0) input.readFully(payload)
            if (type != TYPE_HEADERS) continue
            block += payload
            if (flags and FLAG_END_HEADERS != 0) return block
        }
    }

    private fun windowUpdate(delta: Int): ByteArray {
        val d = delta.coerceAtLeast(1)
        return byteArrayOf(
            ((d ushr 24) and 0xFF).toByte(),
            ((d ushr 16) and 0xFF).toByte(),
            ((d ushr 8) and 0xFF).toByte(),
            (d and 0xFF).toByte(),
        )
    }

    fun send(type: Int, flags: Int, streamId: Int, payload: ByteArray) {
        if (closed.get()) throw IOException("h2 connection closed")
        synchronized(writeLock) {
            output.write(frame(type, flags, streamId, payload))
            output.flush()
        }
    }

    /** Send request HEADERS on `streamId` (no END_STREAM — stream stays open). */
    fun sendHeaders(streamId: Int, headers: List<Pair<String, String>>) {
        send(TYPE_HEADERS, FLAG_END_HEADERS, streamId, Hpack.encode(headers))
    }

    /** Await response HEADERS (optionally split across CONTINUATIONs). */
    fun awaitHeaders(timeoutMs: Long): List<Pair<String, String>> =
        headerQueue.poll(timeoutMs, TimeUnit.MILLISECONDS)
            ?: throw IOException("h2 response headers timed out")

    fun sendData(streamId: Int, payload: ByteArray) {
        send(TYPE_DATA, 0, streamId, payload)
    }

    fun onData(streamId: Int, listener: (ByteArray) -> Unit) {
        dataListener[streamId] = listener
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { input.close() }
            runCatching { output.close() }
        }
    }
}
