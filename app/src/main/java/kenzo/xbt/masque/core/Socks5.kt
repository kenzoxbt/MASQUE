package kenzo.xbt.masque.core

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocketFactory

/** The little of SOCKS5 the app needs: a readiness greeting and a timed request through a listener. */
object Socks5 {
    private const val PROBE_HOST = "1.1.1.1"
    private val PROBE_ADDRESS = byteArrayOf(1, 1, 1, 1)

    data class TestResult(val ok: Boolean, val pingMs: Long, val detail: String)

    fun greets(host: String, port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 250)
            socket.soTimeout = 500
            socket.getOutputStream().apply { write(byteArrayOf(5, 1, 0)); flush() }
            val reply = ByteArray(2)
            socket.getInputStream().readFully(reply)
            reply[0] == 5.toByte() && reply[1] == 0.toByte()
        }
    } catch (ignored: IOException) {
        false
    }

    /**
     * Asks Cloudflare's trace page through the listener three times and reports the fastest round trip, which is
     * the ping of the tunnel. A page that says warp=on or warp=plus shows the traffic left through WARP.
     */
    fun test(host: String, port: Int): TestResult {
        var best = Long.MAX_VALUE
        var warp = false
        var failure = "No answer from the tunnel"
        repeat(3) {
            try {
                val started = System.nanoTime()
                val body = fetchTrace(host, port)
                val elapsed = (System.nanoTime() - started) / 1_000_000
                if (body.contains("colo=")) {
                    best = minOf(best, elapsed)
                    warp = warp || body.contains("warp=on") || body.contains("warp=plus")
                } else {
                    failure = "Unexpected answer from the tunnel"
                }
            } catch (e: IOException) {
                failure = e.message ?: failure
            }
        }
        return if (best == Long.MAX_VALUE) {
            TestResult(false, -1, failure)
        } else {
            TestResult(true, best, if (warp) "WARP is on" else "Reachable")
        }
    }

    /**
     * One real request through the listener, to either Cloudflare trace address. A greeting
     * alone does not prove the tunnel carries traffic, so readiness and health checks use this.
     */
    fun probe(host: String, port: Int): Boolean =
        listOf(byteArrayOf(1, 1, 1, 1), byteArrayOf(1, 0, 0, 1)).any { address ->
            try {
                fetchTrace(host, port, address, connectMs = 2_000, readMs = 5_000).contains("colo=")
            } catch (ignored: IOException) {
                false
            }
        }

    /**
     * Download and upload through the listener. Some filtered networks let the handshake and a
     * small download through while severely limiting upload ("grey" connection), which looked
     * Connected but carried nothing useful; a 16 KiB upload that gets any HTTP answer back
     * proves both directions. Manual ping is never the criterion.
     */
    fun probeBidirectional(host: String, port: Int): Boolean {
        if (!probe(host, port)) return false
        return try {
            socksConnect(host, port, "speed.cloudflare.com", 443, connectMs = 3_000, readMs = 8_000).use { raw ->
                val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, "speed.cloudflare.com", 443, true)
                tls.soTimeout = 8_000
                val body = ByteArray(16 * 1024) { 'a'.code.toByte() }
                tls.getOutputStream().apply {
                    write(
                        ("POST /__up HTTP/1.1\r\nHost: speed.cloudflare.com\r\n" +
                            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(),
                    )
                    write(body)
                    flush()
                }
                val status = tls.getInputStream().bufferedReader().readLine().orEmpty()
                status.startsWith("HTTP/")
            }
        } catch (ignored: IOException) {
            false
        } catch (ignored: RuntimeException) {
            false
        }
    }

    /** Opens a SOCKS5 CONNECT to [targetHost]:[targetPort] (domain form) through the listener. */
    private fun socksConnect(
        host: String,
        port: Int,
        targetHost: String,
        targetPort: Int,
        connectMs: Int,
        readMs: Int,
    ): Socket {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), connectMs)
            socket.soTimeout = readMs
            val out = socket.getOutputStream()
            val input = socket.getInputStream()
            out.write(byteArrayOf(5, 1, 0)); out.flush()
            val method = ByteArray(2)
            input.readFully(method)
            if (method[0] != 5.toByte() || method[1] != 0.toByte()) throw IOException("The listener refused the greeting")
            val name = targetHost.toByteArray(Charsets.US_ASCII)
            out.write(
                byteArrayOf(5, 1, 0, 3, name.size.toByte()) + name +
                    byteArrayOf((targetPort shr 8).toByte(), targetPort.toByte()),
            )
            out.flush()
            val head = ByteArray(4)
            input.readFully(head)
            if (head[1] != 0.toByte()) throw IOException("The tunnel could not reach the test server")
            val skip = when (head[3].toInt()) {
                1 -> 6
                4 -> 18
                3 -> input.read() + 2
                else -> throw IOException("Unexpected SOCKS5 reply")
            }
            input.readFully(ByteArray(skip))
            return socket
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw e
        }
    }

    private fun fetchTrace(
        host: String,
        port: Int,
        address: ByteArray = PROBE_ADDRESS,
        connectMs: Int = 3000,
        readMs: Int = 8000,
    ): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), connectMs)
            socket.soTimeout = readMs
            val out = socket.getOutputStream()
            val input = socket.getInputStream()

            out.write(byteArrayOf(5, 1, 0)); out.flush()
            val method = ByteArray(2)
            input.readFully(method)
            if (method[0] != 5.toByte() || method[1] != 0.toByte()) throw IOException("The listener refused the greeting")

            out.write(byteArrayOf(5, 1, 0, 1) + address + byteArrayOf(0, 80)); out.flush()
            val head = ByteArray(4)
            input.readFully(head)
            if (head[1] != 0.toByte()) throw IOException("The tunnel could not reach the test server")
            val skip = when (head[3].toInt()) {
                1 -> 6
                4 -> 18
                3 -> input.read() + 2
                else -> throw IOException("Unexpected SOCKS5 reply")
            }
            input.readFully(ByteArray(skip))

            val probeHost = address.joinToString(".") { (it.toInt() and 0xff).toString() }
            out.write("GET /cdn-cgi/trace HTTP/1.1\r\nHost: $probeHost\r\nConnection: close\r\n\r\n".toByteArray()); out.flush()
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(1024)
            while (buffer.size() < 8192) {
                val read = input.read(chunk)
                if (read < 0) break
                buffer.write(chunk, 0, read)
            }
            return buffer.toString(Charsets.UTF_8.name())
        }
    }

    private fun java.io.InputStream.readFully(target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val read = read(target, offset, target.size - offset)
            if (read < 0) throw IOException("The connection closed early")
            offset += read
        }
    }
}
