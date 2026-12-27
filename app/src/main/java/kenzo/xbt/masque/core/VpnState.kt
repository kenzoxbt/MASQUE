package kenzo.xbt.masque.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kenzo.xbt.masque.data.ServerConfig

enum class Phase { IDLE, CONNECTING, CONNECTED, RECONNECTING, ERROR }

/** True while a session exists, whether it is still searching, up, or searching again. */
val Phase.isRunning: Boolean
    get() = this == Phase.CONNECTING || this == Phase.CONNECTED || this == Phase.RECONNECTING

/** What the core reported about the countries its tunnels exit in; it only reports them in Foreign Country IP mode. */
data class SessionConfigInfo(
    val id: String,
    val name: String,
    val foreign: Boolean,
    val foreignOnly: Boolean,
    val psiphon: Boolean,
    val tor: Boolean,
)

data class ExitInfo(
    val rejected: Int = 0,
    val lastRejected: String = "",
    val acceptedCount: Int = 0,
    val accepted: String = "",
)

/** What the VPN service is doing, shared with the screens. */
object VpnState {
    private const val MAX_DETAIL = 120
    private val REJECTED = Regex("exit location ([A-Za-z]{2}) rejected")
    private val CHANGED = Regex("exit location changed to ([A-Za-z]{2})")
    private val ACCEPTED = Regex("exit location ([A-Za-z]{2}) accepted")

    private val _phase = MutableStateFlow(Phase.IDLE)
    private val _detail = MutableStateFlow("")
    private val _connectedSince = MutableStateFlow(0L)
    private val _exit = MutableStateFlow(ExitInfo())
    private val _gateway = MutableStateFlow("")
    private val _sessionConfig = MutableStateFlow<SessionConfigInfo?>(null)

    val phase: StateFlow<Phase> = _phase
    /** The latest status line from the core, or the reason a connection failed. */
    val detail: StateFlow<String> = _detail
    /** Elapsed-realtime milliseconds at which the tunnel came up; 0 while it is not up. */
    val connectedSince: StateFlow<Long> = _connectedSince
    val exit: StateFlow<ExitInfo> = _exit
    /** The gateway the core named last as the one it carries traffic through, as host:port; empty until it names one. */
    val gateway: StateFlow<String> = _gateway
    /** Immutable identity of the configuration captured for the current connection attempt. */
    val sessionConfig: StateFlow<SessionConfigInfo?> = _sessionConfig

    fun setSessionConfig(config: ServerConfig?) {
        _sessionConfig.value = config?.let {
            SessionConfigInfo(
                id = it.id,
                name = it.remark.trim().ifBlank { "VPN" },
                foreign = it.exitRule != null,
                foreignOnly = it.foreignOnly,
                psiphon = it.psiphon,
                tor = it.tor,
            )
        }
    }

    fun update(phase: Phase, detail: String = "", connectedSince: Long = 0L) {
        if (phase == Phase.IDLE) _sessionConfig.value = null
        _phase.value = phase
        _detail.value = detail
        _connectedSince.value = connectedSince
    }

    fun resetExit() {
        _exit.value = ExitInfo()
        _gateway.value = ""
    }

    /** Takes one line of the core's output: it becomes the status line, and exit verdicts are counted. */
    fun observeLine(line: String) {
        Scanner.parse(line)?.let { found ->
            _gateway.value = listOfNotNull(found.outer, found.inner).joinToString("  →  ")
        }
        REJECTED.find(line)?.let { match -> noteRejected(match.groupValues[1]) }
        CHANGED.find(line)?.let { match -> noteRejected(match.groupValues[1]) }
        ACCEPTED.find(line)?.let { match ->
            _exit.update { it.copy(acceptedCount = it.acceptedCount + 1, accepted = match.groupValues[1].uppercase()) }
        }
        _detail.value = line.take(MAX_DETAIL)
    }

    private fun noteRejected(country: String) {
        _gateway.value = ""
        _exit.update { it.copy(rejected = it.rejected + 1, lastRejected = country.uppercase()) }
    }
}
