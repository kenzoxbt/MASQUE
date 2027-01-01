package kenzo.xbt.masque.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import kenzo.xbt.masque.core.AetherCore
import kenzo.xbt.masque.core.Phase
import kenzo.xbt.masque.core.Socks5
import kenzo.xbt.masque.core.TProxyService
import kenzo.xbt.masque.core.VpnState
import kenzo.xbt.masque.data.AppBypassRepository
import kenzo.xbt.masque.data.ConfigRepository
import kenzo.xbt.masque.data.ConfigCheck
import kenzo.xbt.masque.data.Engine
import kenzo.xbt.masque.data.PsiphonMode
import kenzo.xbt.masque.data.ServerConfig
import kenzo.xbt.masque.data.TorMode
import libv2ray.CoreController
import kenzo.xbt.masque.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin

private data class NetworkSnapshot(
    val network: Network?,
    val validated: Boolean,
    val generation: Long,
)

class MasqueVpnService : VpnService() {

    private val notificationSmallIcon: Icon by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        createNotificationSmallIcon()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkState = MutableStateFlow(NetworkSnapshot(null, false, 0L))
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallbackRegistered = false
    private var session: Job? = null
    private var core: Process? = null
    private var xrayController: CoreController? = null
    private var xrayRunning = false
    private var tun: ParcelFileDescriptor? = null
    private var tunnelRunning = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val capabilities = connectivityManager?.getNetworkCapabilities(network)
            // registerDefaultNetworkCallback also reports our own VPN once it becomes the
            // default network. Treating that as an underlying-network change tears the
            // tunnel down immediately after Connected and creates a reconnect loop.
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return
            // With a request callback every underlying network reports in; do not flap
            // between Wi-Fi and cellular while the current one is still usable.
            val current = networkState.value
            if (current.network != null && current.network != network && current.validated) return
            updateNetwork(
                network,
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            )
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return
            // Capability changes arrive for every underlying network (Wi-Fi and each SIM),
            // not only the one in use. Letting a bystander network replace the current one
            // flapped the session between networks and tore the tunnel down on cellular.
            val current = networkState.value
            if (current.network != null && current.network != network && current.validated) return
            // Do not require Android validation: on filtered networks the captive-portal probe can fail
            // while QUIC to the gateway still works. Tunnel readiness is the real validation.
            val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            updateNetwork(network, validated)
        }

        override fun onLost(network: Network) {
            if (networkState.value.network != network) return
            val manager = connectivityManager
            val fallback = manager?.allNetworks?.firstOrNull { candidate ->
                candidate != network && manager.getNetworkCapabilities(candidate)?.let { caps ->
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                } == true
            }
            updateNetwork(fallback, fallback != null)
        }

        override fun onUnavailable() {
            updateNetwork(null, false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerNetworkMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            setAutoResume(false)
            endByRequest()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_RESTART) {
            setAutoResume(true)
            scope.launch {
                session?.cancelAndJoin()
                session = null
                startSession()
            }
            return START_STICKY
        }
        if (intent == null && !shouldAutoResume()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        setAutoResume(true)
        if (session?.isActive != true) startSession()
        return START_STICKY
    }

    private fun startSession() {
        val config = ConfigRepository.active()
        val configName = config?.remark?.trim().orEmpty().ifBlank { "VPN" }
        VpnState.setSessionConfig(config)
        val status = if (networkState.value.validated) "Connecting…" else "Waiting for internet…"
        // Show the tap took effect immediately. Without this the home screen stayed on
        // "Tap to connect" while the session waited for a network, so the power button
        // looked dead and the next tap repeated Start instead of acting as Stop.
        VpnState.update(Phase.CONNECTING, status)
        startForeground(NOTIFICATION_ID, notification(configName, status, withStop = true))
        session = scope.launch { runSession(config) }
    }

    override fun onRevoke() {
        setAutoResume(false)
        endByRequest()
    }

    private fun registerNetworkMonitor() {
        val manager = getSystemService(ConnectivityManager::class.java)
        connectivityManager = manager
        val active = manager.activeNetwork?.takeUnless { network ->
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        } ?: manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network)
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true &&
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
        val capabilities = active?.let(manager::getNetworkCapabilities)
        val validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        networkState.value = NetworkSnapshot(active, validated, if (active != null) 1L else 0L)
        try {
            // Track the underlying (non-VPN) internet networks, not only the default
            // network: when another VPN is the default, the default callback never
            // reports Wi-Fi/cellular and the session waited for internet forever.
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            manager.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        } catch (_: RuntimeException) {
            // The foreground service and retry loop remain available without callback delivery.
        }
    }

    private fun updateNetwork(network: Network?, validated: Boolean) {
        val previous = networkState.value
        val nextValidated = network != null && validated
        // Validation-only toggles must not kill a handshake; only a real network identity change does.
        val changed = previous.network != network
        val next = NetworkSnapshot(
            network,
            nextValidated,
            previous.generation + if (changed) 1L else 0L,
        )
        if (changed || previous.validated != nextValidated) networkState.value = next
        if (tun != null) {
            runCatching { setUnderlyingNetworks(if (network != null) arrayOf(network) else null) }
        }
    }

    private fun shouldAutoResume(): Boolean =
        getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_RESUME, false)

    private fun setAutoResume(enabled: Boolean) {
        getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_RESUME, enabled)
            .apply()
    }

    private fun endByRequest() {
        // Reflect Stop immediately; a wedged core must not keep the button looking dead.
        VpnState.update(Phase.IDLE, "")
        val current = session
        session = null
        scope.launch {
            if (current != null) withTimeoutOrNull(3_000) { current.cancelAndJoin() }
            finishSession(Phase.IDLE, "")
        }
    }

    override fun onDestroy() {
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        scope.cancel()
        releaseNow()
        if (VpnState.phase.value != Phase.ERROR) VpnState.update(Phase.IDLE)
        super.onDestroy()
    }

    private suspend fun runSession(config: ServerConfig?) {
        if (config == null) {
            setAutoResume(false)
            finishSession(Phase.ERROR, "No configuration is selected")
            return
        }
        if (config.engine == Engine.XRAY) {
            ConfigCheck.problem(config)?.let { problem ->
                setAutoResume(false)
                finishSession(Phase.ERROR, problem)
                return
            }
        }

        var retryDelayMs = INITIAL_RETRY_DELAY_MS
        try {
            while (currentCoroutineContext().isActive && shouldAutoResume()) {
                val network = networkState.first { it.validated || !shouldAutoResume() }
                if (!shouldAutoResume()) break

                val reason = runConnectionAttempt(config, network.generation)
                if (!shouldAutoResume()) break

                val waitingForInternet = !networkState.value.validated
                val status = if (waitingForInternet) "Waiting for internet…" else "Reconnecting…"
                VpnState.update(Phase.RECONNECTING, if (waitingForInternet) status else reason)
                notify(notification(config.remark.trim().ifBlank { "VPN" }, status, withStop = true))

                if (waitingForInternet) {
                    networkState.first { it.validated || !shouldAutoResume() }
                } else {
                    delay(retryDelayMs)
                }
                retryDelayMs = if (reason.contains("restoring the tunnel")) {
                    INITIAL_RETRY_DELAY_MS
                } else {
                    (retryDelayMs * 2L).coerceAtMost(MAX_RETRY_DELAY_MS)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            setAutoResume(false)
            finishSession(Phase.ERROR, "Native tunnel library failed to load: " + (e.message ?: e.javaClass.simpleName))
        } catch (e: Exception) {
            setAutoResume(false)
            finishSession(Phase.ERROR, e.message ?: "The VPN service failed (" + e.javaClass.simpleName + ")")
        }
    }

    private suspend fun runConnectionAttempt(config: ServerConfig, networkGeneration: Long): String {
        if (config.engine == Engine.XRAY) return runXrayConnectionAttempt(config, networkGeneration)
        var process: Process? = null
        try {
            VpnState.resetExit()
            VpnState.update(Phase.CONNECTING, "Starting the core…")
            val diagnostics = kenzo.xbt.masque.core.CoreDiagnostics()
            val psiphonReady = AtomicBoolean(false)
            process = AetherCore.start(this, config, AetherCore.SESSION_PORT) { line ->
                diagnostics.observe(line)
                VpnState.observeLine(line)
                if (line.contains("psiphon is ready", ignoreCase = true)) psiphonReady.set(true)
            }
            core = process

            val ready = awaitReadyOrNetworkChange(
                process,
                AetherCore.proxyPort(config, AetherCore.SESSION_PORT),
                AetherCore.readyTimeoutMs(config),
                networkGeneration,
            ) { !AetherCore.requiresPsiphonReady(config) || psiphonReady.get() }

            if (!ready) {
                return when {
                    !process.isAlive -> diagnostics.failure(false)
                    networkState.value.generation != networkGeneration -> "Network changed while connecting"
                    else -> "Connection timed out before the tunnel carried traffic"
                }
            }
            val currentNetwork = networkState.value
            if (!currentNetwork.validated || currentNetwork.generation != networkGeneration) {
                return "Network changed while connecting"
            }
            // A SOCKS greeting is not traffic. On some carriers the gateway answered the
            // handshake and the app showed Connected while nothing passed, so require one
            // real request through the core before the TUN opens.
            if (healthCheckable(config) && !awaitTraffic(process, config, networkGeneration)) {
                return when {
                    !process.isAlive -> diagnostics.failure(false)
                    networkState.value.generation != networkGeneration -> "Network changed while connecting"
                    else -> "Tunnel connected but carried no traffic; reconnecting"
                }
            }

            openTunnel(config)
            currentNetwork.network?.let { setUnderlyingNetworks(arrayOf(it)) }
            val connectedSince = SystemClock.elapsedRealtime()
            val configName = config.remark.trim().ifBlank { "VPN" }
            VpnState.update(Phase.CONNECTED, "Connected", connectedSince)
            notify(notification(configName, "Connected", withStop = true))
            return watchConnection(process, config, connectedSince, configName, networkGeneration)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            throw e
        } catch (e: Exception) {
            return e.message ?: "The connection failed (" + e.javaClass.simpleName + ")"
        } finally {
            withContext(NonCancellable) {
                releaseTunnel()
                if (core === process) core = null
                AetherCore.stop(process)
            }
        }
    }

    private suspend fun runXrayConnectionAttempt(config: ServerConfig, networkGeneration: Long): String {
        try {
            VpnState.resetExit()
            VpnState.update(Phase.CONNECTING, "Starting Xray Core…")
            val network = networkState.value
            if (!network.validated || network.generation != networkGeneration) {
                return "Network changed while connecting"
            }

            openTunnel(config)
            network.network?.let { setUnderlyingNetworks(arrayOf(it)) }
            // startLoop only proves the core loaded its config; a bad outbound (for
            // example the old "native" dialMode) still showed Connected with no traffic.
            val controller = xrayController
                ?: return "Xray Core did not start"
            VpnState.update(Phase.CONNECTING, "Checking the Xray tunnel…")
            val carried = withContext(Dispatchers.IO) {
                runCatching { XrayCoreRuntime.measureDelay(controller) }.isSuccess
            }
            if (!carried) return "Xray tunnel carried no traffic; reconnecting"
            if (!shouldAutoResume()) return "Stopped"
            val connectedSince = SystemClock.elapsedRealtime()
            val configName = config.remark.trim().ifBlank { "VPN" }
            VpnState.update(Phase.CONNECTED, "Connected · Xray Core", connectedSince)
            notify(notification(configName, "Connected · Xray Core", withStop = true))

            var healthFailures = 0
            var nextHealthCheck = connectedSince + HEALTH_INTERVAL_MS
            while (xrayController?.isRunning == true) {
                val current = networkState.value
                if (!current.validated || current.generation != networkGeneration) {
                    return "Network changed; restoring the Xray tunnel"
                }
                if (SystemClock.elapsedRealtime() >= nextHealthCheck) {
                    val alive = withContext(Dispatchers.IO) {
                        runCatching { XrayCoreRuntime.measureDelay(controller) }.isSuccess
                    }
                    healthFailures = if (alive) 0 else healthFailures + 1
                    if (healthFailures >= HEALTH_FAILURE_LIMIT) {
                        return "Xray tunnel stopped carrying traffic; reconnecting"
                    }
                    nextHealthCheck = SystemClock.elapsedRealtime() + HEALTH_INTERVAL_MS
                }
                delay(500)
            }
            return "Xray Core stopped unexpectedly"
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            throw e
        } catch (e: Exception) {
            return e.message ?: "Xray connection failed (" + e.javaClass.simpleName + ")"
        } finally {
            withContext(NonCancellable) {
                releaseTunnel()
            }
        }
    }

    private suspend fun awaitReadyOrNetworkChange(
        process: Process,
        port: Int,
        timeoutMs: Long?,
        networkGeneration: Long,
        extraReady: () -> Boolean,
    ): Boolean = coroutineScope {
        val ready = async { AetherCore.awaitReady(process, port, timeoutMs, extraReady) }
        val networkChanged = async {
            networkState.first { !it.validated || it.generation != networkGeneration }
            false
        }
        try {
            select {
                ready.onAwait { it }
                networkChanged.onAwait { it }
            }
        } finally {
            // coroutineScope waits for both children; cancel the loser so readiness cannot hang
            // waiting for a network change that may never come.
            ready.cancel()
            networkChanged.cancel()
        }
    }

    /** Plain tunnels can be probed cheaply; Tor/Psiphon exits are slow and flaky to probe. */
    private fun healthCheckable(config: ServerConfig): Boolean =
        config.torMode == TorMode.OFF && config.psiphonMode == PsiphonMode.OFF &&
            !Regex("[A-Za-z]{2}").matches(config.handshakeVia.trim())

    private suspend fun awaitTraffic(
        process: Process,
        config: ServerConfig,
        networkGeneration: Long,
    ): Boolean {
        val port = AetherCore.proxyPort(config, AetherCore.SESSION_PORT)
        val deadline = SystemClock.elapsedRealtime() + TRAFFIC_CHECK_LIMIT_MS
        while (process.isAlive && SystemClock.elapsedRealtime() < deadline) {
            val network = networkState.value
            if (!network.validated || network.generation != networkGeneration) return false
            if (withContext(Dispatchers.IO) { Socks5.probe(AetherCore.LOOPBACK, port) }) return true
            delay(1_500)
        }
        return false
    }

    private suspend fun watchConnection(
        process: Process,
        config: ServerConfig,
        connectedSince: Long,
        configName: String,
        networkGeneration: Long,
    ): String {
        var rejectedSeen = VpnState.exit.value.rejected
        var acceptedSeen = VpnState.exit.value.acceptedCount
        var healthFailures = 0
        var nextHealthCheck = connectedSince + HEALTH_INTERVAL_MS
        while (process.isAlive) {
            val network = networkState.value
            if (!network.validated || network.generation != networkGeneration) {
                return "Network changed; restoring the tunnel"
            }
            if (healthCheckable(config) && SystemClock.elapsedRealtime() >= nextHealthCheck) {
                val port = AetherCore.proxyPort(config, AetherCore.SESSION_PORT)
                val alive = withContext(Dispatchers.IO) { Socks5.probe(AetherCore.LOOPBACK, port) }
                healthFailures = if (alive) 0 else healthFailures + 1
                if (healthFailures >= HEALTH_FAILURE_LIMIT) {
                    return "Tunnel stopped carrying traffic; reconnecting"
                }
                nextHealthCheck = SystemClock.elapsedRealtime() + HEALTH_INTERVAL_MS
            }
            delay(500)
            val info = VpnState.exit.value
            if (info.rejected != rejectedSeen) {
                rejectedSeen = info.rejected
                VpnState.update(Phase.RECONNECTING, "Exit in " + info.lastRejected + " refused", connectedSince)
                notify(notification(configName, "Searching for an allowed exit…", withStop = true))
            }
            if (info.acceptedCount != acceptedSeen) {
                acceptedSeen = info.acceptedCount
                if (VpnState.phase.value == Phase.RECONNECTING) {
                    VpnState.update(Phase.CONNECTED, "Connected", connectedSince)
                    notify(notification(configName, "Connected", withStop = true))
                }
            }
        }
        return "The core stopped unexpectedly"
    }

    private fun openTunnel(config: ServerConfig) {
        val builder = Builder()
            .setSession("MASQUE")
            .setMtu(MTU)
            .addAddress(TUN_IPV4, 32)
            .addAddress(TUN_IPV6, 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            // IPv4 DNS servers only: AAAA answers still arrive over them, while an IPv6
            // DNS server stalls resolution when the tunnel's IPv6 path is not carrying.
            .addDnsServer("1.1.1.1")
            .addDnsServer("1.0.0.1")
            .setMetered(false)
        builder.addDisallowedApplication(packageName)
        AppBypassRepository.excludedPackages(this)
            .asSequence()
            .filter { it != packageName }
            .forEach { excludedPackage ->
                try {
                    builder.addDisallowedApplication(excludedPackage)
                } catch (_: PackageManager.NameNotFoundException) {
                    // Ignore apps that were uninstalled after the exclusion list was saved.
                }
            }
        val fd = builder.establish() ?: throw IllegalStateException("The VPN permission was not granted")
        tun = fd
        if (config.engine == Engine.XRAY) {
            // Xray duplicates the descriptor for itself but also sets O_NONBLOCK on, and
            // on failure closes, the descriptor it is handed. Hand it a duplicate so the
            // service's own TUN descriptor is never closed from under it.
            val xrayFd = fd.dup()
            try {
                xrayController = XrayCoreRuntime.start(this, config, xrayFd.fd)
            } finally {
                runCatching { xrayFd.close() }
            }
            xrayRunning = true
        } else {
            val configFile = File(filesDir, "hev-socks5-tunnel.yaml")
            configFile.writeText(tunnelConfig(config))
            TProxyService.TProxyStartService(configFile.absolutePath, fd.fd)
            tunnelRunning = true
        }
    }

    private fun tunnelConfig(config: ServerConfig): String = listOf(
        "tunnel:",
        "  mtu: " + MTU,
        "  ipv4: " + TUN_IPV4,
        "  ipv6: '" + TUN_IPV6 + "'",
        "socks5:",
        "  port: " + AetherCore.proxyPort(config, AetherCore.SESSION_PORT),
        "  address: " + AetherCore.LOOPBACK,
        "  udp: 'udp'",
        "misc:",
        "  read-write-timeout: 60000",
        "  log-level: warn",
    ).joinToString("\n") + "\n"

    private suspend fun finishSession(phase: Phase, detail: String) {
        withContext(NonCancellable) {
            val process = core
            core = null
            releaseTunnel()
            AetherCore.stop(process)
            VpnState.resetExit()
            VpnState.update(phase, detail)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun releaseNow() {
        releaseTunnel()
        core?.destroyForcibly()
        core = null
    }

    private fun releaseTunnel() {
        if (xrayRunning || xrayController != null) {
            xrayController?.let { controller -> runCatching { XrayCoreRuntime.stop(controller) } }
            xrayController = null
            xrayRunning = false
        }
        if (tunnelRunning) {
            TProxyService.TProxyStopService()
            tunnelRunning = false
        }
        try {
            tun?.close()
        } catch (_: IOException) {
            // Nothing is left to release.
        }
        tun = null
    }

    private fun createNotificationSmallIcon(): Icon {
        val size = 72
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val center = size / 2f
        val scale = size / 24f
        val innerRadius = 4.4f * scale
        val outerRadius = 10.7f * scale
        val outerBounds = RectF(center - outerRadius, center - outerRadius, center + outerRadius, center + outerRadius)
        val innerBounds = RectF(center - innerRadius, center - innerRadius, center + innerRadius, center + innerRadius)

        repeat(3) { index ->
            val start = -117f + index * 120f
            val sweep = 54f
            val startRadians = Math.toRadians(start.toDouble())
            val path = Path().apply {
                moveTo(
                    center + innerRadius * cos(startRadians).toFloat(),
                    center + innerRadius * sin(startRadians).toFloat(),
                )
                arcTo(outerBounds, start, sweep, false)
                val endRadians = Math.toRadians((start + sweep).toDouble())
                lineTo(
                    center + innerRadius * cos(endRadians).toFloat(),
                    center + innerRadius * sin(endRadians).toFloat(),
                )
                arcTo(innerBounds, start + sweep, -sweep, false)
                close()
            }
            canvas.drawPath(path, paint)
        }
        canvas.drawCircle(center, center, 2.35f * scale, paint)
        return Icon.createWithBitmap(bitmap)
    }

    private fun notification(title: String, status: String, withStop: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Connection status", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(notificationSmallIcon)
            .setContentTitle(title)
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (withStop) {
            val stop = PendingIntent.getService(
                this, 1, stopIntent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val restart = PendingIntent.getService(
                this, 2, restartIntent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(Notification.Action.Builder(null, "Disconnect", stop).build())
            builder.addAction(Notification.Action.Builder(null, "Restart", restart).build())
        }
        return builder.build()
    }

    private fun notify(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val ACTION_STOP = "kenzo.xbt.masque.STOP"
        private const val ACTION_RESTART = "kenzo.xbt.masque.RESTART"
        private const val CHANNEL_ID = "masque_status"
        private const val NOTIFICATION_ID = 1
        // 1280 is the inner MTU the Aether netstack and CONNECT-IP carry; a 1500 TUN
        // black-holed large UDP/QUIC packets, worst on cellular paths.
        private const val MTU = 1280
        private const val TRAFFIC_CHECK_LIMIT_MS = 25_000L
        private const val HEALTH_INTERVAL_MS = 60_000L
        private const val HEALTH_FAILURE_LIMIT = 3
        private const val TUN_IPV4 = "198.18.0.1"
        private const val TUN_IPV6 = "fc00::1"
        private const val PREFERENCES = "masque_service"
        private const val KEY_AUTO_RESUME = "auto_resume"
        private const val INITIAL_RETRY_DELAY_MS = 1_000L
        private const val MAX_RETRY_DELAY_MS = 15_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, MasqueVpnService::class.java))
        }

        fun stop(context: Context) {
            context.startService(stopIntent(context))
        }

        private fun stopIntent(context: Context) =
            Intent(context, MasqueVpnService::class.java).setAction(ACTION_STOP)

        private fun restartIntent(context: Context) =
            Intent(context, MasqueVpnService::class.java).setAction(ACTION_RESTART)
    }
}
