package kenzo.xbt.masque.core

import android.content.Context
import kenzo.xbt.masque.data.ConfigCheck
import kenzo.xbt.masque.data.Fingerprint
import kenzo.xbt.masque.data.ValueRange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.coroutineContext

/** Which keys a registration asks for; [word] follows --register. */
enum class KeyKind(val label: String, val word: String, val files: List<String>) {
    ALL("All keys", "all", Keys.ALL_FILES),
    WIREGUARD("WireGuard", "wg", listOf(Keys.WIREGUARD_FILE)),
    MASQUE("MASQUE", "masque", listOf(Keys.MASQUE_FILE)),
    WARP_IN_WARP("WARP-in-WARP", "gool-classic", listOf(Keys.WIREGUARD_FILE, Keys.WIREGUARD_INNER_FILE)),
    MASQUE_IN_MASQUE("MASQUE-in-MASQUE", "mim", listOf(Keys.MASQUE_FILE, Keys.MASQUE_INNER_FILE)),
    WIREGUARD_OVER_MASQUE("WireGuard over MASQUE (Gool)", "gool", listOf(Keys.MASQUE_FILE, Keys.MASQUE_GOOL_FILE)),
}

/** The settings of the page that gets new WARP keys; they are that page's alone and reach no configuration. */
data class KeysSettings(
    val kind: KeyKind = KeyKind.ALL,
    /** --api-address: where the calls to the WARP API go; empty for the core's own. */
    val enrollAddress: String = "",
    /** --api-sni: the server name of their ClientHello; empty for the core's own. */
    val apiSni: String = "",
    /** --api-host: their HTTP host; empty for the core's own. */
    val apiHost: String = "",
    val fragment: Boolean = false,
    val fragmentSize: String = "",
    val fragmentDelay: String = "",
    val ech: Boolean = false,
    val echDns: String = "",
    val echDomain: String = "",
    val fingerprint: Fingerprint = Fingerprint.CHROME,
    val registerVia: String = "",
    val team: String = "",
    val accessId: String = "",
    val accessSecret: String = "",
    val accessEmail: String = "",
    val accessToken: String = "",
    val gateway: Boolean = false,
    val echKey: String = "",
    val tlsVerify: Boolean = false,
    val insecure: Boolean = false,
)

data class Identity(val deviceId: String, val ipv4: String, val ipv6: String)

/** The WARP keys the core keeps in the app's key folder, and the run of the core that gets new ones. */
object Keys {
    const val BASE_FILE = "aether.toml"
    const val MASQUE_FILE = "aether-masque.toml"
    const val MASQUE_INNER_FILE = "aether-masque-secondary.toml"
    const val WIREGUARD_FILE = "aether-wg.toml"
    const val WIREGUARD_INNER_FILE = "aether-wg-secondary.toml"
    const val MASQUE_GOOL_FILE = "aether-masque-gool.toml"
    val ALL_FILES = listOf(WIREGUARD_FILE, WIREGUARD_INNER_FILE, MASQUE_FILE, MASQUE_INNER_FILE, MASQUE_GOOL_FILE)

    /** How the key files are named for the person. */
    val FILE_LABELS = mapOf(
        WIREGUARD_FILE to "WireGuard",
        WIREGUARD_INNER_FILE to "WireGuard (inner hop)",
        MASQUE_FILE to "MASQUE",
        MASQUE_INNER_FILE to "MASQUE (inner hop)",
        MASQUE_GOOL_FILE to "WireGuard over MASQUE (Gool)",
    )

    private const val RENEWAL_DIR = "aether-renewal"
    private const val RENEW_LIMIT_MS = 4 * 60_000L
    private val READY = Regex("identities ready: \\S")
    private val IDENTITY_FIELD = Regex("^(device_id|ipv4|ipv6)\\s*=\\s*\"([^\"]*)\"$")

    /** The command line that registers the keys [settings] ask for, then ends without opening a tunnel. */
    fun arguments(settings: KeysSettings): List<String> = buildList {
        add("--register"); add(settings.kind.word)
        settings.enrollAddress.trim().takeIf { it.isNotEmpty() }?.let { add("--api-address"); add(it) }
        settings.apiSni.trim().takeIf { it.isNotEmpty() }?.let { add("--api-sni"); add(it) }
        settings.apiHost.trim().takeIf { it.isNotEmpty() }?.let { add("--api-host"); add(it) }
        if (settings.fragment) {
            add("--fragment")
            ValueRange.parse(settings.fragmentSize, ValueRange.FRAGMENT_SIZE)?.let { add("--fragment-size"); add(it.toString()) }
            ValueRange.parse(settings.fragmentDelay, ValueRange.FRAGMENT_DELAY)?.let { add("--fragment-delay"); add(it.toString()) }
        }
        if (settings.ech) {
            add("--ech"); add(settings.echKey.trim().ifEmpty { "auto" })
            add("--ech-dns"); add(settings.echDns.trim().ifEmpty { AetherCore.DEFAULT_ECH_DNS })
            add("--ech-domain"); add(settings.echDomain.trim().ifEmpty { AetherCore.DEFAULT_ECH_DOMAIN })
        }
        when (settings.registerVia.trim().lowercase()) {
            "tor" -> add("--tor-reverse")
            "psiphon" -> add("--psiphon-reverse")
        }
        settings.team.trim().takeIf { it.isNotEmpty() }?.let { add("--team"); add(it) }
        settings.accessId.trim().takeIf { it.isNotEmpty() }?.let { add("--access-id"); add(it) }
        settings.accessSecret.trim().takeIf { it.isNotEmpty() }?.let { add("--access-secret"); add(it) }
        settings.accessEmail.trim().takeIf { it.isNotEmpty() }?.let { add("--access-email"); add(it) }
        settings.accessToken.trim().takeIf { it.isNotEmpty() }?.let { add("--access-token"); add(it) }
        if (settings.gateway) add("--gateway")
        if (settings.tlsVerify) add("--tls-verify")
        if (settings.insecure) add("--insecure")
        addAll(settings.fingerprint.arguments)
        // The word that the keys are saved is written at the info level.
        add("--log-level"); add("info")
    }

    /** Why [settings] cannot run, in words for the person; null when they can. */
    fun problem(settings: KeysSettings): String? {
        val address = settings.enrollAddress.trim()
        if (address.isNotEmpty() && !ConfigCheck.isEnrollAddress(address)) return "The enrollment address must be an IP address or a domain."
        if (settings.apiSni.isNotBlank() && !ConfigCheck.isMasqueSni(settings.apiSni.trim())) return "API SNI must be a domain name."
        if (settings.apiHost.isNotBlank() && !ConfigCheck.isMasqueSni(settings.apiHost.trim())) return "API host must be a domain name."
        if (settings.fragment) {
            if (settings.fragmentSize.isNotBlank() && ValueRange.parse(settings.fragmentSize, ValueRange.FRAGMENT_SIZE) == null) return "Fragment size must be 1-4096, or a range."
            if (settings.fragmentDelay.isNotBlank() && ValueRange.parse(settings.fragmentDelay, ValueRange.FRAGMENT_DELAY) == null) return "Fragment delay must be 0-1000 ms, or a range."
        }
        if (settings.ech) {
            if (settings.echDns.isNotBlank() && !ConfigCheck.isEchDns(settings.echDns.trim())) return "ECH DNS must look like udp://1.1.1.1."
            if (settings.echDomain.isNotBlank() && !ConfigCheck.isEchDomain(settings.echDomain.trim())) return "ECH domain must be a domain name."
        }
        return null
    }

    /** Key files required by each protocol, in the same order used by Aether registration. */
    fun requiredFiles(protocol: kenzo.xbt.masque.data.Protocol): List<String> = when (protocol) {
        kenzo.xbt.masque.data.Protocol.MASQUE -> listOf(MASQUE_FILE)
        kenzo.xbt.masque.data.Protocol.WIREGUARD -> listOf(WIREGUARD_FILE)
        kenzo.xbt.masque.data.Protocol.WARP_IN_WARP -> listOf(WIREGUARD_FILE, WIREGUARD_INNER_FILE)
        kenzo.xbt.masque.data.Protocol.MASQUE_IN_MASQUE -> listOf(MASQUE_FILE, MASQUE_INNER_FILE)
        kenzo.xbt.masque.data.Protocol.WIREGUARD_OVER_MASQUE -> listOf(MASQUE_FILE, MASQUE_GOOL_FILE)
    }

    /** Returns the required key files that are not present yet. */
    suspend fun missingFiles(context: Context, protocol: kenzo.xbt.masque.data.Protocol): List<String> {
        val present = status(context).mapTo(mutableSetOf()) { it.first }
        return requiredFiles(protocol).filterNot(present::contains)
    }

    /** The key files that exist now, each with the identity it holds. */
    suspend fun status(context: Context): List<Pair<String, Identity?>> = withContext(Dispatchers.IO) {
        val dir = AetherCore.workDir(context)
        ALL_FILES.filter { File(dir, it).isFile }.map { it to read(File(dir, it)) }
    }

    /** Deletes every key, so that the core registers new ones on its next run. */
    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val dir = AetherCore.workDir(context)
        ALL_FILES.forEach { File(dir, it).delete() }
    }

    private fun read(file: File): Identity? = try {
        val fields = file.readLines().mapNotNull { IDENTITY_FIELD.find(it.trim()) }.associate { it.groupValues[1] to it.groupValues[2] }
        fields["device_id"]?.let { Identity(it, fields["ipv4"].orEmpty(), fields["ipv6"].orEmpty()) }
    } catch (ignored: IOException) {
        null
    }

    /**
     * Runs the core to register the keys [settings] ask for into a folder of their own, and puts them in place of the
     * keys in use only once all of them are there; a failure or a cancel leaves the keys in use as they were.
     * Every line the core prints goes to [onLine]. True when new keys are in place.
     */
    suspend fun register(context: Context, settings: KeysSettings, onLine: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val workDir = AetherCore.workDir(context)
        val renewal = File(context.filesDir, RENEWAL_DIR)
        renewal.deleteRecursively()
        renewal.mkdirs()
        val done = CompletableDeferred<Boolean>()
        var process: Process? = null
        var registered = false
        try {
            process = AetherCore.start(context, arguments(settings), renewal) { line ->
                onLine(line)
                if (READY.containsMatchIn(line)) done.complete(true)
            }
            val deadline = System.currentTimeMillis() + RENEW_LIMIT_MS
            while (coroutineContext.isActive && System.currentTimeMillis() < deadline) {
                if (done.isCompleted) {
                    registered = true
                    break
                }
                if (!process.isAlive) {
                    delay(500)
                    registered = done.isCompleted
                    break
                }
                delay(300)
            }
            if (registered) {
                settings.kind.files.forEach { name ->
                    val fresh = File(renewal, name)
                    if (fresh.isFile) {
                        Files.move(fresh.toPath(), File(workDir, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                }
            }
        } finally {
            withContext(NonCancellable) {
                AetherCore.stop(process)
                renewal.deleteRecursively()
            }
        }
        registered
    }
}
