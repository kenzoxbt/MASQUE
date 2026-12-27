package kenzo.xbt.masque.core

import android.content.Context
import kenzo.xbt.masque.data.Endpoint
import kenzo.xbt.masque.data.Hops
import kenzo.xbt.masque.data.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/** What a scan found: the gateway, and for a two-hop protocol the inner hop as well. All as host:port. */
data class ScanResult(val outer: String, val inner: String? = null)

/** A scan result or a diagnostic that distinguishes registration from gateway discovery failure. */
data class ScanOutcome(val result: ScanResult? = null, val failure: String? = null)

/**
 * Finds a working gateway the way the core finds one for a session, and reports it so that it can be written into a
 * configuration. The core names the gateway in its log once it has carried real traffic.
 */
object Scanner {
    private const val SCAN_LIMIT_MS = 10 * 60_000L

    private val masqueGateway = Regex("selected MASQUE gateway (\\S+)")
    private val wireguardEndpoint = Regex("selected WireGuard endpoint (\\S+)")
    private val warpInWarpHops = Regex("using cloudflare edge (\\S+) \\(outer\\) and (\\S+) \\(inner\\)")
    private val masqueInMasqueHops = Regex("masque-in-masque ready: (\\S+) \\(outer\\) and (\\S+) \\(inner\\)")
    private val goolReady = Regex("gool ready: masque (\\S+) carries wireguard (\\S+)")
    private val exitAccepted = Regex("exit location \\S+ accepted")
    private val exitRejected = Regex("exit location \\S+ rejected")

    /**
     * Scans with the settings of [config]; every line the core prints goes to [onLine]. The outcome contains either a
     * validated gateway or a diagnostic explaining registration or gateway discovery failure.
     */
    suspend fun scan(context: Context, config: ServerConfig, onLine: (String) -> Unit): ScanOutcome = withContext(Dispatchers.IO) {
        val candidate = AtomicReference<ScanResult?>(null)
        val diagnostics = CoreDiagnostics()
        val matcher = matcher(config)
        var process: Process? = null
        try {
            process = AetherCore.start(context, AetherCore.arguments(config, AetherCore.TEST_PORT, scan = true), null) { line ->
                diagnostics.observe(line)
                onLine(line)
                if (exitRejected.containsMatchIn(line)) candidate.set(null)
                matcher(line)?.let(candidate::set)
            }
            val deadline = System.currentTimeMillis() + SCAN_LIMIT_MS
            while (coroutineContext.isActive && System.currentTimeMillis() < deadline) {
                val found = candidate.get()
                if (found != null && Socks5.greets(AetherCore.LOOPBACK, AetherCore.TEST_PORT)) {
                    return@withContext ScanOutcome(result = found)
                }
                if (!process.isAlive) {
                    delay(500)
                    break
                }
                delay(300)
            }
            ScanOutcome(failure = diagnostics.failure(process?.isAlive == true))
        } finally {
            withContext(NonCancellable) { AetherCore.stop(process) }
        }
    }

    /**
     * Waits for a complete endpoint pair on nested protocols. WARP-in-WARP emits its pair before checking the exit,
     * so an exit rule must also be accepted; MASQUE-in-MASQUE and Gool emit their ready line after that check.
     */
    private fun matcher(config: ServerConfig): (String) -> ScanResult? {
        val ruled = config.exitRule != null
        return when (config.protocol.hops) {
            Hops.WIREGUARD_OVER_MASQUE -> { line ->
                goolReady.find(line)?.let { match ->
                    val outer = endpointOf(match.groupValues[1])
                    val inner = endpointOf(match.groupValues[2])
                    if (outer != null && inner != null) ScanResult(outer, inner) else null
                }
            }
            Hops.MASQUE_IN_MASQUE -> { line ->
                masqueInMasqueHops.find(line)?.let { match ->
                    val outer = endpointOf(match.groupValues[1])
                    val inner = endpointOf(match.groupValues[2])
                    if (outer != null && inner != null) ScanResult(outer, inner) else null
                }
            }
            Hops.WARP_IN_WARP -> {
                var named: ScanResult? = null
                { line ->
                    warpInWarpHops.find(line)?.let { match ->
                        val outer = endpointOf(match.groupValues[1])
                        val inner = endpointOf(match.groupValues[2])
                        named = if (outer != null && inner != null) ScanResult(outer, inner) else null
                    }
                    when {
                        exitAccepted.containsMatchIn(line) -> named
                        exitRejected.containsMatchIn(line) -> {
                            named = null
                            null
                        }
                        !ruled -> named
                        else -> null
                    }
                }
            }
            Hops.SINGLE -> {
                if (!ruled) {
                    { line -> parse(line) }
                } else {
                    var named: ScanResult? = null
                    { line ->
                        parse(line)?.let { named = it }
                        when {
                            exitAccepted.containsMatchIn(line) -> named
                            exitRejected.containsMatchIn(line) -> {
                                named = null
                                null
                            }
                            else -> null
                        }
                    }
                }
            }
        }
    }

    /** The gateway a line of the core's output names, whichever protocol it belongs to; null when it names none. */
    fun parse(line: String): ScanResult? {
        masqueGateway.find(line)?.let { match -> endpointOf(match.groupValues[1])?.let { return ScanResult(it) } }
        wireguardEndpoint.find(line)?.let { match -> endpointOf(match.groupValues[1])?.let { return ScanResult(it) } }
        goolReady.find(line)?.let { match ->
            val outer = endpointOf(match.groupValues[1])
            val inner = endpointOf(match.groupValues[2])
            if (outer != null && inner != null) return ScanResult(outer, inner)
        }
        for (hops in listOf(warpInWarpHops, masqueInMasqueHops)) {
            hops.find(line)?.let { match ->
                val outer = endpointOf(match.groupValues[1])
                val inner = endpointOf(match.groupValues[2])
                if (outer != null && inner != null) return ScanResult(outer, inner)
            }
        }
        return null
    }

    private fun endpointOf(text: String): String? {
        Endpoint.parse(text)?.let { return it.toString() }
        val separator = text.lastIndexOf(':')
        if (separator <= 0) return null
        return Endpoint.of(text.substring(0, separator), text.substring(separator + 1))?.toString()
    }
}
