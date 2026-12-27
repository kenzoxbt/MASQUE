package kenzo.xbt.masque.data

import org.json.JSONObject

/** How a protocol reaches its gateway: one endpoint, or an outer and an inner hop. */
enum class Hops { SINGLE, WARP_IN_WARP, MASQUE_IN_MASQUE, WIREGUARD_OVER_MASQUE }

enum class Engine(val label: String) { AETHER("Aether"), XRAY("Xray Core") }

/** The tunnel protocols the Aether core offers. [core] is the word after --protocol. */
enum class Protocol(
    val label: String,
    val tag: String,
    val core: String,
    val overMasque: Boolean,
    val hops: Hops,
) {
    MASQUE("MASQUE", "MASQUE", "masque", true, Hops.SINGLE),
    WIREGUARD("WireGuard", "WireGuard", "wg", false, Hops.SINGLE),
    WARP_IN_WARP("WARP-in-WARP", "WARP-in-WARP", "gool", false, Hops.WARP_IN_WARP),
    MASQUE_IN_MASQUE("MASQUE-in-MASQUE", "MASQUE-in-MASQUE", "mim", true, Hops.MASQUE_IN_MASQUE),
    WIREGUARD_OVER_MASQUE("WireGuard over MASQUE (Gool)", "Gool", "gool", true, Hops.WIREGUARD_OVER_MASQUE);

    val twoHops: Boolean get() = hops != Hops.SINGLE

    /** Whether the two hops must be different addresses, as the core requires of WARP-in-WARP and MASQUE-in-MASQUE. */
    val distinctHops: Boolean get() = this == WARP_IN_WARP || this == MASQUE_IN_MASQUE
}

/** What carries MASQUE: HTTP/3 over QUIC, or HTTP/2 over TCP. */
enum class Transport(val label: String) {
    HTTP3("HTTP/3"),
    HTTP2("HTTP/2"),
}

enum class ScanMode(val label: String, val value: String) {
    TURBO("Turbo", "turbo"),
    BALANCED("Balanced", "balanced"),
    THOROUGH("Thorough", "thorough"),
    VERIFIED("Verified", "verified"),
    IRONCLAD("IronClad", "ironclad"),
}

/** [value] is null for Automatic: the core then picks the profile that suits the protocol. */
enum class Obfuscation(val label: String, val value: String?) {
    AUTOMATIC("Automatic", null),
    OFF("Off", "off"),
    LIGHT("Light", "light"),
    FIREWALL("FireWall", "firewall"),
    BALANCED("Balanced", "balanced"),
    GFW("GFW", "gfw"),
    AGGRESSIVE("Aggressive", "aggressive"),
}

enum class IpVersion(val label: String, val value: String) {
    V4("IPv4", "v4"),
    V6("IPv6", "v6"),
    BOTH("IPv4 + IPv6", "both"),
}

enum class TorMode(val label: String, val argument: String?) {
    OFF("Off", null),
    CHAIN("Chain (Aether → Tor)", "--tor"),
    REVERSE("Reverse (Tor → Aether)", "--tor-reverse"),
    ONLY("Tor only", "--tor-only"),
}

enum class PsiphonMode(val label: String, val argument: String?) {
    OFF("Off", null),
    CHAIN("Chain (Aether → Psiphon)", "--psiphon"),
    REVERSE("Reverse (Psiphon → Aether)", "--psiphon-reverse"),
    ONLY("Psiphon only", "--psiphon-only"),
}

enum class TorBridgeMode(val label: String, val value: String) {
    AUTO("Automatic", "auto"),
    FIRST("Bridges first", "first"),
    NEVER("Never use bridges", "never"),
    CUSTOM("Custom bridge lines", "custom"),
}

enum class TorRelayMode(val label: String, val value: String) {
    AUTO("BridgeDB + public relays", "auto"),
    ONLY("Public relays only", "only"),
    BRIDGEDB("BridgeDB only", "off"),
}

enum class PsiphonStrategy(val label: String, val value: String) {
    AUTO("Automatic", "auto"),
    CDN("CDN fronting", "cdn"),
    DIRECT("Direct", "direct"),
}

enum class PsiphonTactics(val label: String, val argument: String?) {
    AUTO("Automatic", null),
    OFF("Disabled", "0"),
    ON("Enabled", "1"),
}

enum class Opener(val label: String, val value: String) {
    AUTO("Automatic", "auto"),
    STUN("STUN", "stun"),
    QUIC_V2("QUIC v2", "quic-v2"),
    OFF("Off", "off"),
}

val Fingerprint.label: String
    get() = when (this) {
        Fingerprint.CORE_DEFAULT -> "Core default"
        Fingerprint.CHROME -> "Chrome"
        Fingerprint.CHROME_120 -> "Chrome 120"
        Fingerprint.FIREFOX -> "Firefox"
        Fingerprint.SEMI_PYTHON -> "Python (semi)"
        Fingerprint.GO -> "Go"
    }

/**
 * One configuration. Text settings are kept as written; the empty string means "not set", and [ConfigCheck] says
 * whether what is written can run.
 */
data class ServerConfig(
    val id: String,
    val remark: String,
    val protocol: Protocol = Protocol.MASQUE,
    val engine: Engine = Engine.AETHER,
    /** A standalone Xray MASQUE URI; never passed to or interpreted by Aether. */
    val xrayMasqueUri: String = "",
    val scanMode: ScanMode = ScanMode.BALANCED,
    val obfuscation: Obfuscation = Obfuscation.AUTOMATIC,
    val ipVersion: IpVersion = IpVersion.V4,
    /** Refuses a tunnel that exits in Iran and keeps searching until one exits elsewhere. */
    val foreignIp: Boolean = false,
    /** The gateway of a one-endpoint protocol; empty to let the scan find one. */
    val serverHost: String = "",
    val serverPort: String = "",
    /** The outer and inner hop of a two-hop protocol, as host:port; empty to let the scan find them. */
    val outerHop: String = "",
    val innerHop: String = "",
    val transport: Transport = Transport.HTTP3,
    /** The server name of the MASQUE ClientHello; empty for the default. */
    val masqueSni: String = "",
    val fragment: Boolean = false,
    val fragmentSize: String = "",
    val fragmentDelay: String = "",
    val ech: Boolean = false,
    val echDns: String = "",
    val echDomain: String = "",
    val fingerprint: Fingerprint = Fingerprint.CHROME,
    /** Resolvers for the core's own lookups, separated by commas; empty for the core's own. */
    val dns: String = "",
    /** An exit-country rule such as "!IR" or "DE,NL"; empty for none, or for the Foreign Country IP rule. */
    val exitLoc: String = "",
    /** Optional upstream SOCKS5 or HTTP proxy used by the core when dialing out. */
    val upstreamProxy: String = "",
    /** Route the device through the Tor exit exposed by the Aether core. */
    val tor: Boolean = false,
    /** Route device traffic through Psiphon after the Aether tunnel. */
    val psiphon: Boolean = false,
    val torMode: TorMode = if (tor) TorMode.CHAIN else TorMode.OFF,
    val psiphonMode: PsiphonMode = if (psiphon) PsiphonMode.CHAIN else PsiphonMode.OFF,
    val torBridges: TorBridgeMode = TorBridgeMode.AUTO,
    val torBridgeLines: String = "",
    val torRelays: TorRelayMode = TorRelayMode.AUTO,
    val psiphonStrategy: PsiphonStrategy = PsiphonStrategy.AUTO,
    val psiphonTactics: PsiphonTactics = PsiphonTactics.AUTO,
    val psiphonCdnIps: String = "",
    val psiphonCdnSni: String = "",
    val psiphonCdnSets: String = "",
    val psiphonRegion: String = "",
    val opener: Opener = Opener.STUN,
    val handshakeVia: String = "",
    val nat64: String = "",
    val xrayFinalMaskJson: String = "",
    val xrayDialMode: String = "",
    val xrayTcpUserTimeout: String = "",
    /** Destinations blocked by the core, comma-separated. */
    val routeBlock: String = "",
    /** Destinations sent directly outside the tunnel, comma-separated. */
    val routeDirect: String = "",
) {
    /** The rule the core is given for the countries of the exit, or null for none. */
    val exitRule: String?
        get() = exitLoc.filterNot { it.isWhitespace() }.uppercase().ifEmpty { null } ?: if (foreignIp) FOREIGN_RULE else null

    /** True while the only thing asked of the exit is that it is not in Iran. */
    val foreignOnly: Boolean get() = exitRule == FOREIGN_RULE

    /** One line that sums up the settings of the configuration. */
    fun summary(): String = if (engine == Engine.XRAY) "Xray Core · MASQUE" else buildList {
        if (protocol.overMasque) add(transport.label)
        add("${scanMode.label} scan")
        add("${obfuscation.label} obfuscation")
        add(ipVersion.label)
        if (foreignOnly) add("Foreign IP") else exitRule?.let { add("Exit $it") }
        if (torMode != TorMode.OFF) add("Tor ${torMode.label}")
        if (psiphonMode != PsiphonMode.OFF) add("Psiphon ${psiphonMode.label}")
        if (upstreamProxy.isNotBlank()) add("Upstream proxy")
        if (routeBlock.isNotBlank() || routeDirect.isNotBlank()) add("Routing rules")
    }.joinToString(" · ")

    /** The address line of the card: the fixed gateway, or that it is searched for. */
    fun addressLine(): String = if (engine == Engine.XRAY) "Xray MASQUE endpoint" else when (protocol.hops) {
        Hops.SINGLE -> Endpoint.of(serverHost, serverPort)?.toString() ?: "Scanned automatically"
        else -> if (outerHop.isNotBlank() || innerHop.isNotBlank()) {
            listOf(outerHop, innerHop).filter { it.isNotBlank() }.joinToString("  →  ") { it.trim() }
        } else {
            "Scanned automatically"
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("remark", remark)
        .put("protocol", protocol.name)
        .put("engine", engine.name)
        .put("xrayMasqueUri", xrayMasqueUri)
        .put("scan", scanMode.name)
        .put("obfuscation", obfuscation.name)
        .put("ip", ipVersion.name)
        .put("foreign", foreignIp)
        .put("host", serverHost)
        .put("port", serverPort)
        .put("outer", outerHop)
        .put("inner", innerHop)
        .put("transport", transport.name)
        .put("sni", masqueSni)
        .put("fragment", fragment)
        .put("fragmentSize", fragmentSize)
        .put("fragmentDelay", fragmentDelay)
        .put("ech", ech)
        .put("echDns", echDns)
        .put("echDomain", echDomain)
        .put("fingerprint", fingerprint.name)
        .put("dns", dns)
        .put("exitLoc", exitLoc)
        .put("upstreamProxy", upstreamProxy)
        .put("tor", torMode != TorMode.OFF)
        .put("psiphon", psiphonMode != PsiphonMode.OFF)
        .put("torMode", torMode.name)
        .put("psiphonMode", psiphonMode.name)
        .put("torBridges", torBridges.name)
        .put("torBridgeLines", torBridgeLines)
        .put("torRelays", torRelays.name)
        .put("psiphonStrategy", psiphonStrategy.name)
        .put("psiphonTactics", psiphonTactics.name)
        .put("psiphonCdnIps", psiphonCdnIps)
        .put("psiphonCdnSni", psiphonCdnSni)
        .put("psiphonCdnSets", psiphonCdnSets)
        .put("psiphonRegion", psiphonRegion)
        .put("opener", opener.name)
        .put("handshakeVia", handshakeVia)
        .put("nat64", nat64)
        .put("xrayFinalMaskJson", xrayFinalMaskJson)
        .put("xrayDialMode", xrayDialMode)
        .put("xrayTcpUserTimeout", xrayTcpUserTimeout)
        .put("routeBlock", routeBlock)
        .put("routeDirect", routeDirect)

    companion object {
        const val FOREIGN_RULE = "!IR"

        fun fromJson(json: JSONObject): ServerConfig = ServerConfig(
            id = json.getString("id"),
            remark = json.getString("remark"),
            protocol = enumOrDefault(json.optString("protocol"), Protocol.MASQUE),
            engine = enumOrDefault(json.optString("engine"), Engine.AETHER),
            xrayMasqueUri = json.optString("xrayMasqueUri"),
            scanMode = enumOrDefault(json.optString("scan"), ScanMode.BALANCED),
            obfuscation = enumOrDefault(json.optString("obfuscation"), Obfuscation.AUTOMATIC),
            ipVersion = enumOrDefault(json.optString("ip"), IpVersion.V4),
            foreignIp = json.optBoolean("foreign", false),
            serverHost = json.optString("host"),
            serverPort = json.optString("port"),
            outerHop = json.optString("outer"),
            innerHop = json.optString("inner"),
            transport = enumOrDefault(json.optString("transport"), Transport.HTTP3),
            masqueSni = json.optString("sni"),
            fragment = json.optBoolean("fragment", false),
            fragmentSize = json.optString("fragmentSize"),
            fragmentDelay = json.optString("fragmentDelay"),
            ech = json.optBoolean("ech", false),
            echDns = json.optString("echDns"),
            echDomain = json.optString("echDomain"),
            fingerprint = enumOrDefault(json.optString("fingerprint"), Fingerprint.CHROME),
            dns = json.optString("dns"),
            exitLoc = json.optString("exitLoc"),
            upstreamProxy = json.optString("upstreamProxy"),
            tor = enumOrDefault(json.optString("torMode"), if (json.optBoolean("tor", false)) TorMode.CHAIN else TorMode.OFF) != TorMode.OFF,
            psiphon = enumOrDefault(json.optString("psiphonMode"), if (json.optBoolean("psiphon", false)) PsiphonMode.CHAIN else PsiphonMode.OFF) != PsiphonMode.OFF,
            torMode = enumOrDefault(json.optString("torMode"), if (json.optBoolean("tor", false)) TorMode.CHAIN else TorMode.OFF),
            psiphonMode = enumOrDefault(json.optString("psiphonMode"), if (json.optBoolean("psiphon", false)) PsiphonMode.CHAIN else PsiphonMode.OFF),
            torBridges = enumOrDefault(json.optString("torBridges"), TorBridgeMode.AUTO),
            torBridgeLines = json.optString("torBridgeLines"),
            torRelays = enumOrDefault(json.optString("torRelays"), TorRelayMode.AUTO),
            psiphonStrategy = enumOrDefault(json.optString("psiphonStrategy"), PsiphonStrategy.AUTO),
            psiphonTactics = enumOrDefault(json.optString("psiphonTactics"), PsiphonTactics.AUTO),
            psiphonCdnIps = json.optString("psiphonCdnIps"),
            psiphonCdnSni = json.optString("psiphonCdnSni"),
            psiphonCdnSets = json.optString("psiphonCdnSets"),
            psiphonRegion = json.optString("psiphonRegion"),
            opener = enumOrDefault(json.optString("opener"), Opener.STUN),
            handshakeVia = json.optString("handshakeVia"),
            nat64 = json.optString("nat64"),
            xrayFinalMaskJson = json.optString("xrayFinalMaskJson"),
            xrayDialMode = json.optString("xrayDialMode"),
            xrayTcpUserTimeout = json.optString("xrayTcpUserTimeout"),
            routeBlock = json.optString("routeBlock"),
            routeDirect = json.optString("routeDirect"),
        )

        private inline fun <reified E : Enum<E>> enumOrDefault(name: String, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
