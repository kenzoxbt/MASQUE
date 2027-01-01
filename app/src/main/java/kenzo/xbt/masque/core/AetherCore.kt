package kenzo.xbt.masque.core

import android.content.Context
import android.os.SystemClock
import kenzo.xbt.masque.data.ConfigCheck
import kenzo.xbt.masque.data.Endpoint
import kenzo.xbt.masque.data.Hops
import kenzo.xbt.masque.data.Protocol
import kenzo.xbt.masque.data.ServerConfig
import kenzo.xbt.masque.data.Transport
import kenzo.xbt.masque.data.TorMode
import kenzo.xbt.masque.data.PsiphonMode
import kenzo.xbt.masque.data.TorBridgeMode
import kenzo.xbt.masque.data.TorRelayMode
import kenzo.xbt.masque.data.PsiphonStrategy
import kenzo.xbt.masque.data.Opener
import kenzo.xbt.masque.data.ValueRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.coroutines.coroutineContext

/** Runs the Aether core, which ships as libaether.so, as a child process and tells when its SOCKS5 listener serves. */
object AetherCore {
    const val LOOPBACK = "127.0.0.1"
    /** The listener the VPN session uses. */
    const val SESSION_PORT = 10819
    /** The listener of a connection test or a scan, which run without a session. */
    const val TEST_PORT = 10829
    private const val TOR_PORT_OFFSET = 1

    const val DEFAULT_MASQUE_SNI = "chatgpt.com"
    const val DEFAULT_H2_MASQUE_SNI = "chatgpt.com"
    const val DEFAULT_ECH_DNS = "udp://1.1.1.1"
    const val DEFAULT_ECH_DOMAIN = "cloudflare-ech.com"

    private const val BINARY = "libaether.so"
    private const val PSIPHON_BINARY = "libpsiphon-tunnel-core.so"
    private const val TOR_PT_BINARY = "liblyrebird.so"
    private val TOR_PT_PROTOCOLS = listOf("obfs4", "snowflake", "webtunnel", "meek_lite", "obfs3", "scramblesuit")
    private const val SCAN_LIMIT_MS = 10 * 60_000L
    private const val PINNED_LIMIT_MS = 2 * 60_000L
    private const val PSIPHON_READY_LIMIT_MS = 4 * 60_000L
    private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")

    /**
     * The command line of the core for [config], by the settings the config holds. With [scan] the core looks for
     * gateways afresh and does not reuse the last one, so that a scan ends on a new answer, whatever the config pins.
     */
    fun arguments(config: ServerConfig, port: Int, scan: Boolean = false): List<String> = buildList {
        val protocol = config.protocol
        val overHttp2 = protocol.overMasque && config.transport != Transport.HTTP3
        val torMode = config.torMode.takeUnless { scan && it != TorMode.REVERSE } ?: TorMode.OFF
        val psiphonMode = config.psiphonMode.takeUnless { scan && it != PsiphonMode.REVERSE } ?: PsiphonMode.OFF
        val dialsPsiphon = psiphonMode == PsiphonMode.CHAIN
        val dialsTor = torMode == TorMode.CHAIN && !dialsPsiphon
        var nextPort = port + 1
        val corePort = if (dialsPsiphon || dialsTor) nextPort++ else port
        val torBind = when (torMode) {
            TorMode.CHAIN -> if (dialsTor) port else nextPort++
            TorMode.REVERSE -> nextPort++
            TorMode.OFF, TorMode.ONLY -> null
        }
        val psiphonBind = when (psiphonMode) {
            PsiphonMode.CHAIN -> if (dialsPsiphon) port else nextPort++
            PsiphonMode.REVERSE -> 0
            PsiphonMode.OFF, PsiphonMode.ONLY -> null
        }
        val onlyExit = torMode == TorMode.ONLY || psiphonMode == PsiphonMode.ONLY
        val rawHandshakeVia = config.handshakeVia.trim()
        val handshakeVia = rawHandshakeVia.takeIf {
            protocol.overMasque && !overHttp2 && torMode != TorMode.ONLY && psiphonMode != PsiphonMode.ONLY &&
                (Regex("[A-Za-z]{2}").matches(it) || ConfigCheck.isUpstreamProxy(it))
        }
        val handshakeViaUsesPsiphon = handshakeVia?.let { Regex("[A-Za-z]{2}").matches(it) } == true
        val handshakeViaArgument = handshakeVia?.let {
            if (handshakeViaUsesPsiphon) it.uppercase() else it
        }

        add("--bind"); add("${if (config.lanSocks) "0.0.0.0" else LOOPBACK}:$corePort")
        config.httpProxy.trim().takeIf { it.isNotEmpty() }?.let { add("--http-proxy"); add(it) }
        config.torHttp.trim().takeIf { it.isNotEmpty() && torMode != TorMode.OFF }?.let { add("--tor-http"); add(it) }
        config.psiphonHttp.trim().takeIf { it.isNotEmpty() && psiphonMode != PsiphonMode.OFF }?.let { add("--psiphon-http"); add(it) }
        if (!onlyExit) {
            add("--protocol"); add(protocol.core)
            if (protocol == Protocol.WARP_IN_WARP) add("--gool-classic")
            // Match PattNG: always tell the core the scan profile, even when a gateway is pinned.
            add("--scan"); add(config.scanMode.value)
            config.obfuscation.value?.takeUnless { overHttp2 }?.let { add("--noize"); add(it) }
            add("--ip"); add(config.ipVersion.value)
            config.dns.trim().takeIf { it.isNotEmpty() && !it.startsWith('-') }?.let { add("--dns"); add(it) }
            config.exitRule?.let { add("--exit-loc"); add(it) }
            config.upstreamProxy.trim().takeIf { it.isNotEmpty() }?.let { add("--upstream"); add(it) }
            config.routeBlock.trim().takeIf { it.isNotEmpty() }?.let { add("--route-block"); add(it) }
            config.routeDirect.trim().takeIf { it.isNotEmpty() }?.let { add("--route-direct"); add(it) }
            // Zero Trust / advanced Aether options
            config.team.trim().takeIf { it.isNotEmpty() }?.let { add("--team"); add(it) }
            config.accessId.trim().takeIf { it.isNotEmpty() }?.let { add("--access-id"); add(it) }
            config.accessSecret.trim().takeIf { it.isNotEmpty() }?.let { add("--access-secret"); add(it) }
            config.accessEmail.trim().takeIf { it.isNotEmpty() }?.let { add("--access-email"); add(it) }
            config.accessToken.trim().takeIf { it.isNotEmpty() }?.let { add("--access-token"); add(it) }
            if (config.gateway) add("--gateway")
            config.apiAddress.trim().takeIf { it.isNotEmpty() }?.let { add("--api-address"); add(it) }
            config.apiSni.trim().takeIf { it.isNotEmpty() }?.let { add("--api-sni"); add(it) }
            config.apiHost.trim().takeIf { it.isNotEmpty() }?.let { add("--api-host"); add(it) }
            config.mark.trim().takeIf { it.isNotEmpty() }?.let { add("--mark"); add(it) }
            config.perf.trim().takeIf { it.isNotEmpty() }?.let { add("--perf"); add(it.lowercase()) }
            if (config.stats) { add("--stats"); config.statsSecs.trim().takeIf { it.isNotEmpty() }?.let { add("--stats-secs"); add(it) } }
            config.exitLocSecs.trim().takeIf { it.isNotEmpty() }?.let { add("--exit-loc-secs"); add(it) }
            if (config.noDataCheck) add("--no-data-check")
            config.validateSecs.trim().takeIf { it.isNotEmpty() }?.let { add("--validate-secs"); add(it) }
            config.startupSecs.trim().takeIf { it.isNotEmpty() }?.let { add("--startup-secs"); add(it) }
            config.reconnectSecs.trim().takeIf { it.isNotEmpty() }?.let { add("--reconnect-secs"); add(it) }
            config.wgKeepalive.trim().takeIf { it.isNotEmpty() }?.let { add("--keepalive"); add(it) }
            if (config.noProfileRetry) add("--no-profile-retry")
            if (config.noQuicV2) add("--no-quic-v2")
            config.h2Peer.trim().takeIf { it.isNotEmpty() }?.let { add("--h2-peer"); add(it) }
            config.routesFile.trim().takeIf { it.isNotEmpty() }?.let { add("--routes"); add(it) }
            if (config.tlsVerify) add("--tls-verify")
            if (config.insecure) add("--insecure")
            config.tlsCiphers.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-ciphers"); add(it) }
            config.tls13Ciphers.trim().takeIf { it.isNotEmpty() }?.let { add("--tls13-ciphers"); add(it) }
            config.tlsGroups.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-groups"); add(it) }
            config.tlsKeyShares.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-key-shares"); add(it) }
            config.tlsSigalgs.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-sigalgs"); add(it) }
            config.tlsCertCompression.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-cert-compression"); add(it) }
            config.tlsAlps.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-alps"); add(it.lowercase()) }
            config.tlsTrustAnchors.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-trust-anchors"); add(it) }
            config.tlsServerPadding.trim().takeIf { it.isNotEmpty() }?.let { add("--tls-server-padding"); add(it) }
            if (config.disableGrease) add("--disable-grease")
            if (config.echGrease) add("--enable-ech-grease")
            if (config.disableOcsp) add("--disable-ocsp-stapling")
            if (config.disableSct) add("--disable-sct")
            if (config.disableSessionTicket) add("--disable-session-ticket")
            if (config.disableExtensionPermutation) add("--disable-extension-permutation")

            if (protocol.overMasque) {
                val defaultMasqueSni = if (overHttp2) DEFAULT_H2_MASQUE_SNI else DEFAULT_MASQUE_SNI
                add("--masque-sni"); add(ConfigCheck.normalizeMasqueSni(config.masqueSni).ifEmpty { defaultMasqueSni })
            }
            if (protocol.overMasque && !overHttp2) {
                add("--h3")
            }
            if (overHttp2) {
                add("--h2")
                if (config.fragment) {
                    add("--fragment")
                    ValueRange.parse(config.fragmentSize, ValueRange.FRAGMENT_SIZE)?.let { add("--fragment-size"); add(it.toString()) }
                    ValueRange.parse(config.fragmentDelay, ValueRange.FRAGMENT_DELAY)?.let { add("--fragment-delay"); add(it.toString()) }
                }
            }
            if (protocol.overMasque && config.ech) {
                add("--ech"); add(config.echKey.trim().ifEmpty { "auto" })
                add("--ech-dns"); add(config.echDns.trim().ifEmpty { DEFAULT_ECH_DNS })
                add("--ech-domain"); add(config.echDomain.trim().ifEmpty { DEFAULT_ECH_DOMAIN })
            }
            if (protocol.overMasque) {
                addAll(config.fingerprint.arguments)
                if (!overHttp2 && config.opener != Opener.AUTO) {
                    add("--opener"); add(config.opener.value)
                }
                handshakeViaArgument?.let { add("--handshake-via"); add(it) }
            }

            val outer = Endpoint.parse(config.outerHop)
            val inner = Endpoint.parse(config.innerHop)
            when (protocol.hops) {
                Hops.WIREGUARD_OVER_MASQUE -> {
                    outer?.takeUnless { scan }?.let { add("--peer"); add(it.toString()) }
                    inner?.let { add("--gool-peer"); add(it.toString()) }
                    config.nat64.trim().takeIf { it.isNotEmpty() && !it.equals("auto", true) }?.let {
                        add("--nat64"); add(it)
                    }
                }
                Hops.WARP_IN_WARP, Hops.MASQUE_IN_MASQUE -> {
                    val hop = if (protocol == Protocol.MASQUE_IN_MASQUE) "--mim" else "--wiw"
                    val fixedOuter = outer.takeUnless { scan }
                    val fixedInner = inner.takeUnless { scan }
                    fixedOuter?.let { add("$hop-outer"); add(it.toString()) }
                    fixedInner?.let { add("$hop-inner"); add(it.toString()) }
                    if (fixedOuter == null && fixedInner == null) add("$hop-scan")
                }
                Hops.SINGLE -> if (!scan) {
                    Endpoint.of(config.serverHost, config.serverPort)?.let { add("--peer"); add(it.toString()) }
                }
            }
            add(if (scan) "--no-quick-reconnect" else "--quick-reconnect")
        }

        torMode.argument?.let { add(it) }
        torBind?.let { add("--tor-bind"); add("$LOOPBACK:$it") }
        if (torMode != TorMode.OFF) {
            when (config.torBridges) {
                TorBridgeMode.AUTO -> Unit
                TorBridgeMode.FIRST -> add("--tor-bridges")
                TorBridgeMode.NEVER -> add("--no-tor-bridges")
                TorBridgeMode.CUSTOM -> config.torBridgeLines.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { it.removePrefix("Bridge ").removePrefix("bridge ").trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { add("--tor-bridge"); add(it) }
            }
            if (config.torBridges == TorBridgeMode.AUTO || config.torBridges == TorBridgeMode.FIRST) {
                when (config.torRelays) {
                    TorRelayMode.AUTO -> Unit
                    TorRelayMode.ONLY -> { add("--tor-relays"); add("only") }
                    TorRelayMode.BRIDGEDB -> { add("--tor-relays"); add("off") }
                }
            }
        }

        psiphonMode.argument?.let { add(it) }
        psiphonBind?.let { add("--psiphon-bind"); add("$LOOPBACK:$it") }
        if (psiphonMode != PsiphonMode.OFF || handshakeViaUsesPsiphon) {
            add("--psiphon-mode"); add(config.psiphonStrategy.value)
            val cdnIps = config.psiphonCdnIps.trim().takeIf {
                it.isNotEmpty() && config.psiphonStrategy != PsiphonStrategy.DIRECT
            }
            cdnIps?.let { add("--psiphon-cdn-ips"); add(it) }
            if (cdnIps != null) config.psiphonCdnSni.split(Regex("[,\\s]+"))
                .filter { it.isNotEmpty() }.joinToString(",").takeIf { it.isNotEmpty() }?.let {
                    add("--psiphon-cdn-sni"); add(it)
                }
            if (config.psiphonStrategy != PsiphonStrategy.DIRECT) {
                config.psiphonCdnSets.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
                    .joinToString(",") { it.lowercase() }.takeIf { it.isNotEmpty() }
                    ?.let { add("--psiphon-cdn-sets"); add(it) }
            }
            if (psiphonMode != PsiphonMode.OFF) {
                config.psiphonRegion.trim().takeIf { it.isNotEmpty() }?.let { add("--psiphon-region"); add(it.uppercase()) }
            }
            config.psiphonTactics.argument?.let { add("--psiphon-tactics"); add(it) }
        }
        config.torBridgeFile.trim().takeIf { it.isNotEmpty() && torMode != TorMode.OFF }?.let { add("--tor-bridge-file"); add(it) }
        config.torPt.trim().takeIf { it.isNotEmpty() && torMode != TorMode.OFF }?.let { add("--tor-pt"); add(it) }
        config.torRelayPorts.trim().takeIf { it.isNotEmpty() && torMode != TorMode.OFF }?.let { add("--tor-relay-ports"); add(it.lowercase()) }
        config.torRelayCount.trim().takeIf { it.isNotEmpty() && torMode != TorMode.OFF }?.let { add("--tor-relays"); add(it) }
        config.psiphonConfig.trim().takeIf { it.isNotEmpty() && psiphonMode != PsiphonMode.OFF }?.let { add("--psiphon-config"); add(it) }
        config.psiphonServerEntries.trim().takeIf { it.isNotEmpty() && psiphonMode != PsiphonMode.OFF }?.let { add("--psiphon-server-entries"); add(it) }
        add("--log-level"); add(config.logLevel.trim().lowercase().ifEmpty { "info" })
    }

    /** Whether every gateway the selected protocol needs to discover has been pinned. */
    private fun hasPinnedGateway(config: ServerConfig): Boolean {
        val outer = Endpoint.parse(config.outerHop)
        val inner = Endpoint.parse(config.innerHop)
        return when (config.protocol.hops) {
            Hops.SINGLE -> Endpoint.of(config.serverHost, config.serverPort) != null
            Hops.WIREGUARD_OVER_MASQUE -> outer != null
            Hops.WARP_IN_WARP, Hops.MASQUE_IN_MASQUE -> outer != null && inner != null
        }
    }

    /** Whether the config names its gateway, so that the core has nothing to scan for. */
    fun isPinned(config: ServerConfig): Boolean = hasPinnedGateway(config)

    /**
     * How long a connection may search before it gives up. Unpinned scans get ten minutes; an exit-country search
     * may run until cancelled, while Tor bootstrap keeps a ten-minute readiness budget even with an exit rule.
     */
    fun readyTimeoutMs(config: ServerConfig): Long? = when {
        config.torMode != TorMode.OFF -> SCAN_LIMIT_MS
        requiresPsiphonReady(config) && isPinned(config) -> PSIPHON_READY_LIMIT_MS
        requiresPsiphonReady(config) -> SCAN_LIMIT_MS
        config.exitRule != null -> null
        isPinned(config) -> PINNED_LIMIT_MS
        else -> SCAN_LIMIT_MS
    }

    /** Tor exposes a second SOCKS5 listener; device traffic must use that listener for a Tor exit. */
    fun requiresPsiphonReady(config: ServerConfig): Boolean =
        config.psiphonMode != PsiphonMode.OFF || Regex("[A-Za-z]{2}").matches(config.handshakeVia.trim())

    fun proxyPort(config: ServerConfig, basePort: Int): Int = basePort

    /** Port on which the selected exit path is expected to answer SOCKS5. */
    fun torPort(basePort: Int): Int = basePort + TOR_PORT_OFFSET

    /**
     * Starts the core on [arguments]; every line it prints, ANSI colours removed, goes to [onLine]. The identity
     * keys are read from, and written to, [keysDir], the app's key folder unless another is named.
     */
    fun start(context: Context, arguments: List<String>, keysDir: File? = null, onLine: (String) -> Unit): Process {
        val binary = File(context.applicationInfo.nativeLibraryDir, BINARY)
        if (!binary.canExecute()) throw IOException("The Aether core is missing from this build for this device")
        val psiphonBinary = File(context.applicationInfo.nativeLibraryDir, PSIPHON_BINARY)
        val handshakeIndex = arguments.indexOf("--handshake-via")
        val handshakeUsesPsiphon = handshakeIndex >= 0 &&
            arguments.getOrNull(handshakeIndex + 1)?.let { Regex("[A-Z]{2}").matches(it) } == true
        val usesPsiphon = handshakeUsesPsiphon || arguments.any {
            it == "--psiphon" || it == "--psiphon-reverse" || it == "--psiphon-only"
        }
        if (usesPsiphon && !psiphonBinary.canExecute()) {
            throw IOException("Psiphon transport is not included in this build for this device")
        }
        val workDir = workDir(context)
        val keys = (keysDir ?: workDir).apply { mkdirs() }
        val commandArguments = arguments.toMutableList()
        // File-based options accept pasted content in the app; write it to a private file for the core.
        listOf("--tor-bridge-file" to "tor-bridges.txt", "--psiphon-config" to "psiphon-config.json", "--psiphon-server-entries" to "psiphon-entries.txt", "--routes" to "routes.txt").forEach { (flag, name) ->
            val i = commandArguments.indexOf(flag)
            if (i >= 0 && i + 1 < commandArguments.size) {
                val v = commandArguments[i + 1]
                if (v.contains('\n') || v.trimStart().startsWith("{") || v.trimStart().startsWith("[")) {
                    val f = File(workDir, name); f.writeText(v); commandArguments[i + 1] = f.absolutePath
                }
            }
        }
        val upstreamIndex = commandArguments.indexOf("--upstream")
        val upstreamProxy = if (upstreamIndex >= 0 && upstreamIndex + 1 < commandArguments.size) {
            commandArguments.removeAt(upstreamIndex + 1).also { commandArguments.removeAt(upstreamIndex) }
        } else {
            null
        }
        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        if ("--native-lib-dir" !in commandArguments) {
            commandArguments.addAll(listOf("--native-lib-dir", nativeLibDir))
        }
        val builder = ProcessBuilder(listOf(binary.absolutePath) + commandArguments)
            .directory(workDir)
            .redirectErrorStream(true)
        builder.environment().apply {
            // Do not let inherited AETHER_* variables silently change carrier, SNI, or identity behavior.
            this.keys.removeAll { it.startsWith("AETHER_") }
            put("HOME", workDir.absolutePath)
            put("TMPDIR", context.cacheDir.absolutePath)
            put("AETHER_CONFIG", File(workDir, Keys.BASE_FILE).absolutePath)
            put("AETHER_MASQUE_CONFIG", File(keys, Keys.MASQUE_FILE).absolutePath)
            put("AETHER_WG_CONFIG", File(keys, Keys.WIREGUARD_FILE).absolutePath)
            upstreamProxy?.let { put("AETHER_UPSTREAM", it) }
            if (arguments.any { it == "--tor" || it == "--tor-reverse" || it == "--tor-only" }) {
                put("AETHER_TOR_DIR", File(workDir, "tor").apply { mkdirs() }.absolutePath)
            }
            if (usesPsiphon) {
                put("AETHER_PSIPHON_BIN", psiphonBinary.absolutePath)
                put("AETHER_PSIPHON_DIR", File(workDir, "psiphon").apply { mkdirs() }.absolutePath)
            }
            val torPt = File(nativeLibDir, TOR_PT_BINARY)
            val usesTor = arguments.any { it == "--tor" || it == "--tor-reverse" || it == "--tor-only" }
            if (usesTor && "--no-tor-bridges" !in arguments && !torPt.canExecute()) {
                throw IOException("Tor pluggable transport is not included in this build for this device")
            }
            if (torPt.canExecute()) {
                put("AETHER_TOR_PT", TOR_PT_PROTOCOLS.joinToString(";") { "$it=${torPt.absolutePath}" })
            }
            val certificateDirectories = listOf(
                "/apex/com.android.conscrypt/cacerts",
                "/system/etc/security/cacerts",
            ).filter { File(it).isDirectory }
            if (certificateDirectories.isNotEmpty()) {
                put("SSL_CERT_DIR", certificateDirectories.joinToString(":"))
            }
        }
        val process = builder.start()
        thread(name = "aether-output", isDaemon = true) {
            try {
                process.inputStream.bufferedReader().forEachLine { raw ->
                    val line = ANSI.replace(raw, "").trim()
                    if (line.isNotEmpty()) onLine(line)
                }
            } catch (ignored: IOException) {
                // The stream closes when the process ends.
            }
        }
        return process
    }

    fun start(context: Context, config: ServerConfig, port: Int, onLine: (String) -> Unit): Process =
        start(context, arguments(config, port), null, onLine)

    fun workDir(context: Context): File = File(context.filesDir, "aether").apply { mkdirs() }

    /** Ends the core, forcing it if it does not leave on its own. */
    suspend fun stop(process: Process?) {
        if (process == null) return
        withContext(Dispatchers.IO) {
            process.destroy()
            repeat(20) {
                if (!process.isAlive) return@withContext
                delay(100)
            }
            process.destroyForcibly()
        }
    }

    /**
     * Waits until the listener on [port] answers a SOCKS5 greeting. The core only serves once a gateway has been
     * found and has carried real traffic, so an answer means the tunnel works. False when the core ends first or
     * [timeoutMs] runs out; without a limit it waits until the caller cancels.
     */
    suspend fun awaitReady(
        process: Process,
        port: Int,
        timeoutMs: Long?,
        extraReady: () -> Boolean = { true },
    ): Boolean = withContext(Dispatchers.IO) {
        val deadline = timeoutMs?.let { SystemClock.elapsedRealtime() + it } ?: Long.MAX_VALUE
        while (coroutineContext.isActive && SystemClock.elapsedRealtime() < deadline) {
            if (!process.isAlive) return@withContext false
            if (extraReady() && Socks5.greets(LOOPBACK, port)) return@withContext true
            delay(100)
        }
        false
    }
}
