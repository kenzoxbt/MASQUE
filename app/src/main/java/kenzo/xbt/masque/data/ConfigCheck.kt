package kenzo.xbt.masque.data

import java.net.URI
import java.util.Locale

/**
 * Whether what a configuration says is something the core would take, by the rules the core reads its options with;
 * [normalized] writes the text the way the core is given it.
 */
object ConfigCheck {
    private val exitRule = Regex("!?[A-Z]{2}(,[A-Z]{2})*")
    private val domainLabel = Regex("[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?")

    /** The first thing wrong with [config] for the protocol it runs, in words for the person; null when it can run. */
    fun problem(config: ServerConfig): String? {
        if (config.engine == Engine.XRAY) return kenzo.xbt.masque.core.XrayConfigBuilder.problem(
            config.xrayMasqueUri,
            config.xrayFinalMaskJson,
            config.xrayDialMode,
            config.xrayTcpUserTimeout,
        )
        val protocol = config.protocol
        if (config.torMode == TorMode.ONLY && config.psiphonMode != PsiphonMode.OFF) {
            return "Tor-only mode cannot be combined with a Psiphon mode."
        }
        if (config.psiphonMode == PsiphonMode.ONLY && config.torMode != TorMode.OFF) {
            return "Psiphon-only mode cannot be combined with a Tor mode."
        }
        if (config.torMode == TorMode.REVERSE && config.psiphonMode == PsiphonMode.REVERSE) {
            return "Tor reverse and Psiphon reverse cannot both carry the tunnel."
        }
        if (config.torMode == TorMode.REVERSE || config.psiphonMode == PsiphonMode.REVERSE) {
            if (!protocol.overMasque || config.transport == Transport.HTTP3 || protocol == Protocol.WARP_IN_WARP) {
                return "Reverse mode requires MASQUE over HTTP/2 and does not support classic WARP-in-WARP."
            }
        }
        if (config.torMode != TorMode.OFF && config.torBridges == TorBridgeMode.CUSTOM) {
            val bridges = config.torBridgeLines.lines().map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { it.removePrefix("Bridge ").removePrefix("bridge ").trim() }
            if (bridges.isEmpty()) return "Add at least one Tor bridge line or choose another bridge mode."
            if (bridges.any { it.length > 1024 || it.any(Char::isISOControl) }) {
                return "A Tor bridge line is too long or contains control characters."
            }
        }
        if (config.handshakeVia.isNotBlank()) {
            if (!protocol.overMasque || config.transport == Transport.HTTP2 ||
                config.torMode == TorMode.ONLY || config.psiphonMode == PsiphonMode.ONLY
            ) return "Handshake Via requires a MASQUE HTTP/3 tunnel, not a Tor-only or Psiphon-only profile."
            val via = config.handshakeVia.trim()
            if (!Regex("[A-Za-z]{2}").matches(via) && !isUpstreamProxy(via)) {
                return "Handshake Via must be a two-letter country code or a socks5:// or http:// proxy URL."
            }
        }
        if (config.psiphonRegion.isNotBlank() && !Regex("[A-Za-z]{2}").matches(config.psiphonRegion.trim())) {
            return "Psiphon region must be a two-letter country code such as DE."
        }
        if (config.psiphonCdnSni.isNotBlank() && config.psiphonCdnSni.split(Regex("[,\\s]+"))
                .filter { it.isNotEmpty() }.any { !isEchDomain(it) }
        ) {
            return "Psiphon CDN SNI entries must be hostnames separated by commas or spaces."
        }
        if (config.psiphonCdnSets.isNotBlank()) {
            val supported = setOf("cloudflare", "fastly", "cloudfront", "psiphon-akamai", "psiphon-bunny", "vercel", "github", "curated-fronting", "legacy-android-overrides")
            val unknown = config.psiphonCdnSets.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
                .map { it.lowercase(Locale.ROOT) }.filterNot { it in supported }
            if (unknown.isNotEmpty()) return "Unknown Psiphon CDN set: ${unknown.joinToString()}."
        }
        if (config.nat64.isNotBlank() && protocol == Protocol.WIREGUARD_OVER_MASQUE) {
            val value = config.nat64.trim()
            val validCountries = setOf("NL", "GB", "FI", "US")
            val items = value.split(',').map { it.trim() }
            if (!(value.equals("auto", true) || value.equals("off", true)) && items.any { item ->
                    val country = item.uppercase(Locale.ROOT)
                    if (country.length == 2) country !in validCountries
                    else !Regex("[0-9A-Fa-f:]+/96").matches(item) || ':' !in item ||
                        Endpoint.of(item.substringBefore('/'), "443") == null
                }) return "NAT64 accepts auto, off, NL, GB, FI, US, or IPv6 /96 prefixes."
        }
        if (protocol.twoHops) {
            val outer = config.outerHop.trim()
            val inner = config.innerHop.trim()
            if (outer.isNotEmpty() && Endpoint.parse(outer) == null) return "The outer hop must look like 162.159.192.1:2408."
            if (inner.isNotEmpty() && Endpoint.parse(inner) == null) return "The inner hop must look like 162.159.192.1:2408."
            if (protocol.distinctHops && outer.isNotEmpty() && inner.isNotEmpty() &&
                Endpoint.parse(outer)?.host == Endpoint.parse(inner)?.host
            ) {
                return "The two hops must be different addresses."
            }
        } else {
            val host = config.serverHost.trim()
            val port = config.serverPort.trim()
            if ((host.isNotEmpty() || port.isNotEmpty()) && Endpoint.of(host, port) == null) {
                return "The address or the port is not valid. Leave both empty to scan."
            }
        }
        if (protocol.overMasque) {
            val sni = normalizeMasqueSni(config.masqueSni)
            if (sni.isNotEmpty() && !isMasqueSni(sni)) return "MASQUE SNI must be auto, a domain name, or a comma-separated list of domain names."
            if (config.transport != Transport.HTTP3 && config.fragment) {
                if (config.fragmentSize.isNotBlank() && ValueRange.parse(config.fragmentSize, ValueRange.FRAGMENT_SIZE) == null) {
                    return "Fragment size must be 1-4096, or a range such as 100-200."
                }
                if (config.fragmentDelay.isNotBlank() && ValueRange.parse(config.fragmentDelay, ValueRange.FRAGMENT_DELAY) == null) {
                    return "Fragment delay must be 0-1000 ms, or a range such as 1-5."
                }
            }
            if (config.ech) {
                if (config.echDns.isNotBlank() && !isEchDns(config.echDns.trim())) return "ECH DNS must look like udp://1.1.1.1 or https://dns.example/dns-query."
                if (config.echDomain.isNotBlank() && !isEchDomain(config.echDomain.trim())) return "ECH domain must be a domain name."
            }
        }
        if (!dnsList(config.dns).all { Endpoint.parse(it) != null || Endpoint.of(it, "53") != null }) {
            return "DNS must be resolver addresses separated by commas, such as 1.1.1.1, 8.8.8.8."
        }
        val rule = config.exitLoc.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
        if (rule.isNotEmpty() && !exitRule.matches(rule)) return "Exit location must be country codes such as DE,NL, or !IR to refuse a country."
        if (config.upstreamProxy.isNotBlank() && !isUpstreamProxy(config.upstreamProxy.trim())) {
            return "Upstream proxy must be a valid socks5:// or http:// URL with a host and optional port."
        }
        if (!isRouteList(config.routeBlock) || !isRouteList(config.routeDirect)) {
            return "Routing entries must be domains, IP/CIDR, private, keyword:, regexp:, or port: rules."
        }
        return null
    }

    /** [config] with its text written the way the core reads it: addresses in their canonical form, lists with commas. */
    fun normalized(config: ServerConfig): ServerConfig {
        if (config.engine == Engine.XRAY) return config.copy(
            xrayMasqueUri = config.xrayMasqueUri.trim(),
            xrayFinalMaskJson = config.xrayFinalMaskJson.trim(),
            xrayDialMode = config.xrayDialMode.trim(),
            xrayTcpUserTimeout = config.xrayTcpUserTimeout.trim(),
        )
        val single = Endpoint.of(config.serverHost, config.serverPort)
        val outer = Endpoint.parse(config.outerHop)
        val inner = Endpoint.parse(config.innerHop)
        return config.copy(
            serverHost = single?.host ?: config.serverHost.trim(),
            serverPort = single?.port?.toString() ?: config.serverPort.trim(),
            outerHop = outer?.toString() ?: config.outerHop.trim(),
            innerHop = inner?.toString() ?: config.innerHop.trim(),
            masqueSni = normalizeMasqueSni(config.masqueSni),
            fragmentSize = ValueRange.parse(config.fragmentSize, ValueRange.FRAGMENT_SIZE)?.toString() ?: config.fragmentSize.trim(),
            fragmentDelay = ValueRange.parse(config.fragmentDelay, ValueRange.FRAGMENT_DELAY)?.toString() ?: config.fragmentDelay.trim(),
            echDns = config.echDns.trim(),
            echDomain = config.echDomain.trim(),
            dns = dnsList(config.dns).joinToString(","),
            exitLoc = config.exitLoc.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT),
            upstreamProxy = config.upstreamProxy.trim(),
            torBridgeLines = config.torBridgeLines.lines().map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { it.removePrefix("Bridge ").removePrefix("bridge ").trim() }
                .filter { it.isNotEmpty() }.joinToString("\n"),
            handshakeVia = config.handshakeVia.trim().let {
                if (Regex("[A-Za-z]{2}").matches(it)) it.uppercase(Locale.ROOT) else it
            },
            nat64 = config.nat64.trim(),
            psiphonRegion = config.psiphonRegion.trim().uppercase(Locale.ROOT),
            psiphonCdnSni = config.psiphonCdnSni.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }.joinToString(","),
            psiphonCdnSets = config.psiphonCdnSets.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
                .joinToString(",") { it.lowercase(Locale.ROOT) },
            routeBlock = normalizeRouteList(config.routeBlock),
            routeDirect = normalizeRouteList(config.routeDirect),
        )
    }

    private fun dnsList(text: String): List<String> = text.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }

    /** Validate the comma/newline-separated routing syntax accepted by the Aether core. */
    private fun isRouteList(text: String): Boolean {
        if (text.length > 8192 || '\u0000' in text) return false
        return text.split(Regex("[,\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }.all { rule ->
            when {
                rule.equals("private", ignoreCase = true) -> true
                rule.startsWith("keyword:", ignoreCase = true) ->
                    rule.substringAfter(':').isNotBlank() && rule.substringAfter(':').none(Char::isWhitespace)
                rule.startsWith("regexp:", ignoreCase = true) ->
                    runCatching { Regex(rule.substringAfter(':')) }.isSuccess && rule.substringAfter(':').isNotEmpty()
                rule.startsWith("full:", ignoreCase = true) ->
                    isEchDomain(rule.substringAfter(':'))
                rule.startsWith("port:", ignoreCase = true) -> {
                    val range = rule.substringAfter(':').split('-').map { it.toIntOrNull() ?: return@all false }
                    range.size in 1..2 && range.all { it in 1..65535 } && (range.size == 1 || range[0] <= range[1])
                }
                '/' in rule -> {
                    val address = rule.substringBefore('/')
                    val prefix = rule.substringAfter('/', "")
                    val maxPrefix = if (':' in address) 128 else 32
                    Endpoint.of(address, "1") != null && prefix.toIntOrNull()?.let { it in 0..maxPrefix } == true
                }
                Endpoint.of(rule, "1") != null -> true
                else -> isEchDomain(rule)
            }
        }
    }

    private fun normalizeRouteList(text: String): String =
        text.split(Regex("[,\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")

    /** Whether an upstream proxy URL is one the core accepts. */
    fun isUpstreamProxy(value: String): Boolean {
        if (value.any { it.isWhitespace() }) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme !in setOf("socks5", "http")) return false
        if (uri.host.isNullOrBlank()) return false
        if (uri.port != -1 && uri.port !in 1..65535) return false
        return uri.rawPath.isNullOrEmpty() && uri.rawQuery == null && uri.rawFragment == null
    }

    /** Normalize SNI text before validation or passing it to the native core. */
    fun normalizeMasqueSni(value: String): String = value.trim().replace("\\.", ".")
        .split(',').map { it.trim().lowercase(Locale.ROOT).removeSuffix(".") }
        .filter { it.isNotEmpty() }.joinToString(",")

    /** SNI for the MASQUE ClientHello: auto, one domain, or a comma-separated candidate list. */
    fun isMasqueSni(value: String): Boolean {
        val normalized = normalizeMasqueSni(value)
        if (normalized == "auto") return true
        val names = normalized.split(',')
        return names.isNotEmpty() && names.none { it == "auto" } && names.all { name ->
            Endpoint.of(name, "443") == null && isEchDomain(name) && '_' !in name
        }
    }

    /** A domain whose HTTPS record can be asked for; no label starts or ends with '-', so no value reads as an option. */
    fun isEchDomain(value: String): Boolean {
        val name = value.removeSuffix(".")
        return name.isNotEmpty() && name.length <= 253 && name.split('.').all { domainLabel.matches(it) }
    }

    /** The resolver an ECH key is asked of: udp:// or tcp:// with an address, or https:// with a DNS-over-HTTPS server. */
    fun isEchDns(value: String): Boolean {
        if (value.any { it.isWhitespace() || it == '"' || it == '\'' }) return false
        val scheme = value.substringBefore("://", "").lowercase(Locale.ROOT)
        val rest = value.substringAfter("://", "")
        return when (scheme) {
            "https" -> isDohEndpoint(rest)
            "udp", "tcp" -> rest.trimEnd('/').let { address ->
                address.all { it.code < 0x80 } &&
                    !(address.startsWith('[') && ':' !in address.substringBefore(']')) &&
                    (Endpoint.parse(address) ?: Endpoint.of(address, "53")) != null
            }
            else -> false
        }
    }

    /** The address the calls to the WARP API go to: an IP address or a domain, with a port if one is wanted. */
    fun isEnrollAddress(value: String): Boolean =
        Endpoint.parse(value) != null || Endpoint.of(value, "443") != null || isEchDomain(value)

    /** A URL with a host, then optional @address= (an IP or a domain) and @sni= (a domain), each at most once. */
    private fun isDohEndpoint(rest: String): Boolean {
        val pieces = rest.split('@')
        if (pieces.first().takeWhile { it !in "/?#" }.isEmpty()) return false
        val named = mutableSetOf<String>()
        for (piece in pieces.drop(1)) {
            if ('=' !in piece) return false
            val name = piece.substringBefore('=').lowercase(Locale.ROOT)
            val setting = piece.substringAfter('=')
            val isAddress = Endpoint.of(setting, "443") != null
            val fits = when (name) {
                "address" -> isAddress || isEchDomain(setting)
                "sni" -> !isAddress && isEchDomain(setting)
                else -> false
            }
            if (!fits || !named.add(name)) return false
        }
        return true
    }
}
