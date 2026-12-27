package kenzo.xbt.masque.core

/**
 * Separates WARP identity provisioning failures from failures that happen while discovering a tunnel gateway.
 * One instance belongs to one Aether process (connection, scan, or manual registration).
 */
class CoreDiagnostics {
    @Volatile
    private var registrationPending = false

    @Volatile
    private var registrationError = ""

    @Volatile
    private var lastLine = ""

    fun observe(line: String) {
        lastLine = line.take(220)
        val lower = line.lowercase()

        if (
            lower.contains("no masque identity found; provisioning") ||
            lower.contains("no warp identity found; provisioning") ||
            lower.contains("registering a fresh masque account") ||
            lower.contains("registering a fresh wireguard account") ||
            lower.contains("identity needs a certificate; enrolling")
        ) {
            registrationPending = true
            registrationError = ""
        }

        if (registrationPending && (
                lower.contains("[-]") ||
                    lower.contains("error") ||
                    lower.contains("failed") ||
                    lower.contains("could not") ||
                    lower.contains("unreachable")
                )
        ) {
            registrationError = line.take(220)
        }

        if (
            lower.contains("identity ready:") ||
            lower.contains("identities ready:") ||
            lower.contains("provisioned and saved new masque identity") ||
            lower.contains("provisioned and saved new wireguard identity") ||
            lower.contains("registered and saved to")
        ) {
            registrationPending = false
            registrationError = ""
        }
    }

    fun failure(processAlive: Boolean): String {
        if (registrationPending) {
            val detail = registrationError.ifBlank {
                lastLine.takeIf { it.isNotBlank() }
                    ?: "The core could not provision or enroll the required identity."
            }
            return "WARP key registration failed: $detail. Open Menu > WARP Keys and register the required keys."
        }

        return if (processAlive) {
            "Gateway discovery failed: no working gateway was found. Check network reachability, transport, and scan mode."
        } else {
            val detail = lastLine.takeIf { it.isNotBlank() }?.let { " Last core message: $it" }.orEmpty()
            "Gateway discovery failed: Aether exited before selecting a working gateway.$detail"
        }
    }
}
