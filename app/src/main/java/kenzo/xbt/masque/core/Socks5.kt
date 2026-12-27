package kenzo.xbt.masque.core

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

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

    private fun fetchTrace(host: String, port: Int): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 3000)
            socket.soTimeout = 8000
            val out = socket.getOutputStream()
            val input = socket.getInputStream()

            out.write(byteArrayOf(5, 1, 0)); out.flush()
            val method = ByteArray(2)
            input.readFully(method)
            if (method[0] != 5.toByte() || method[1] != 0.toByte()) throw IOException("The listener refused the greeting")

            out.write(byteArrayOf(5, 1, 0, 1) + PROBE_ADDRESS + byteArrayOf(0, 80)); out.flush()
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

            out.write("GET /cdn-cgi/trace HTTP/1.1\r\nHost: $PROBE_HOST\r\nConnection: close\r\n\r\n".toByteArray()); out.flush()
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
