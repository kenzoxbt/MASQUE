package kenzo.xbt.masque.core

import android.content.Context
import kenzo.xbt.masque.data.ConfigRepository
import kenzo.xbt.masque.data.Engine
import kenzo.xbt.masque.service.XrayCoreRuntime
import kenzo.xbt.masque.data.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean

/** Finds out whether a configuration works and how fast it answers. */
object ConnectionTester {
    /** A test cannot search without end as a connection does; this is how long it looks for a foreign exit. */
    private const val FOREIGN_TEST_LIMIT_MS = 150_000L

    suspend fun test(context: Context, config: ServerConfig): Socks5.TestResult {
        val live = VpnState.phase.value == Phase.CONNECTED && ConfigRepository.active()?.id == config.id
        if (live && config.engine == Engine.AETHER) {
            return withContext(Dispatchers.IO) {
                Socks5.test(AetherCore.LOOPBACK, AetherCore.proxyPort(config, AetherCore.SESSION_PORT))
            }
        }
        if (config.engine == Engine.XRAY) {
            if (live) {
                // Xray allows one core instance per process; test the running tunnel
                // instead of starting a second core beside it.
                val controller = XrayCoreRuntime.activeController()
                    ?: return Socks5.TestResult(false, -1, "Xray Core is not running")
                return withContext(Dispatchers.IO) {
                    try {
                        Socks5.TestResult(true, XrayCoreRuntime.measureDelay(controller), "Reachable")
                    } catch (error: Throwable) {
                        Socks5.TestResult(false, -1, error.message ?: "No answer from the tunnel")
                    }
                }
            }
            val port = ServerSocket(0).use { it.localPort }
            val controller = try {
                withContext(Dispatchers.IO) { XrayCoreRuntime.start(context, config, 0, port) }
            } catch (error: Throwable) {
                return Socks5.TestResult(false, -1, error.message ?: "Xray Core could not start")
            }
            return try {
                withContext(Dispatchers.IO) { Socks5.test("127.0.0.1", port) }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { XrayCoreRuntime.stop(controller) }
            }
        }
        val psiphonReady = AtomicBoolean(false)
        val process = try {
            AetherCore.start(context, config, AetherCore.TEST_PORT) { line ->
                if (line.contains("psiphon is ready", ignoreCase = true)) psiphonReady.set(true)
            }
        } catch (e: IOException) {
            return Socks5.TestResult(false, -1, e.message ?: "The core could not start")
        }
        try {
            val limit = AetherCore.readyTimeoutMs(config) ?: FOREIGN_TEST_LIMIT_MS
            val proxyPort = AetherCore.proxyPort(config, AetherCore.TEST_PORT)
            if (!AetherCore.awaitReady(
                    process,
                    proxyPort,
                    limit,
                    extraReady = { !AetherCore.requiresPsiphonReady(config) || psiphonReady.get() },
                )
            ) {
                val reason = if (config.exitRule != null) "No acceptable exit was found in time" else "No working gateway was found"
                return Socks5.TestResult(false, -1, reason)
            }
            return withContext(Dispatchers.IO) { Socks5.test(AetherCore.LOOPBACK, proxyPort) }
        } finally {
            withContext(NonCancellable) { AetherCore.stop(process) }
        }
    }
}
