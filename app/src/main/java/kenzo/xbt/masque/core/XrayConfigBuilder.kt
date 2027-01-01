package kenzo.xbt.masque.core

import kenzo.xbt.masque.data.ServerConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Builds a standalone Xray configuration. It deliberately has no dependency on Aether settings. */
object XrayConfigBuilder {
    data class MasqueEndpoint(
        val server: String,
        val port: Int,
        val privateKey: String,
        val publicKey: String,
        val host: String,
        val path: String,
        val alpn: String,
        val localAddresses: List<String>,
        val remoteDns: List<String>,
        val headers: JSONObject?,
        val serverName: String,
        val fingerprint: String,
        val cipherSuites: String,
        val curvePreferences: List<String>,
        val enableSessionResumption: Boolean,
        val echConfigList: String,
        val echOutbound: JSONObject?,
        val verifyPeerCertByName: String,
        val pinnedPeerCertSha256: String,
    )

    fun problem(
        uriText: String,
        finalMaskJson: String = "",
        dialMode: String = "",
        tcpUserTimeout: String = "",
    ): String? = try {
        parseMasqueUri(uriText)
        parseFinalMask(finalMaskJson)
        require(isValidDialMode(dialMode)) {
            "Xray dialMode must be empty, or oob/ttl/Decoy222 options such as oob.0;ttl.1,10."
        }
        if (tcpUserTimeout.isNotBlank()) {
            require(tcpUserTimeout.trim().toIntOrNull()?.let { it in 1..Int.MAX_VALUE } == true) {
                "TCP user timeout must be a positive whole number of milliseconds."
            }
        }
        null
    } catch (error: IllegalArgumentException) {
        error.message ?: "Invalid MASQUE URI or advanced Xray setting."
    }

    fun parseMasqueUri(uriText: String): MasqueEndpoint {
        require(uriText.isNotBlank()) { "Enter an Xray MASQUE URI." }
        val uri = runCatching { URI(uriText.trim()) }.getOrElse {
            throw IllegalArgumentException("The MASQUE URI is malformed.")
        }
        require(uri.scheme.equals("masque", ignoreCase = true)) { "The URI scheme must be masque://." }
        val server = uri.host?.removePrefix("[")?.removeSuffix("]")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("The MASQUE URI must contain a server hostname.")
        require(uri.port in 1..65535) { "The MASQUE URI must contain a valid server port." }

        val query = linkedMapOf<String, String>()
        uri.rawQuery.orEmpty().split('&').filter { it.isNotBlank() }.forEach { item ->
            val key = decode(item.substringBefore('=')).lowercase()
            val value = decode(item.substringAfter('=', ""))
            if (key.isNotBlank()) query[key] = value
        }
        val privateKey = uri.rawUserInfo?.let(::decode).orEmpty()
        val publicKey = query["publickey"].orEmpty()
        require(privateKey.isEmpty() == publicKey.isEmpty()) {
            "Provide both the private key in URI user-info and publickey in the query, or leave both empty."
        }
        val alpn = query["alpn"]?.trim()?.lowercase().takeUnless { it.isNullOrEmpty() } ?: "h3"
        require(alpn == "h2" || alpn == "h3") { "MASQUE ALPN must be h2 or h3." }

        val addresses = query["address"]?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("172.16.0.2/32", "2606:4700:110:8a36::2/128")
        require(addresses.all(::isCidrAddress)) { "The address parameter must contain valid local IP/CIDR addresses." }

        val dns = query["dns"]?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")
        require(dns.all(::isIpLiteral)) { "The dns parameter accepts IP addresses only, separated by commas." }

        val headers = query["headers"]?.takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = runCatching { JSONObject(raw) }.getOrElse {
                throw IllegalArgumentException("The headers parameter must be a JSON object of string values.")
            }
            val iterator = parsed.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                require(parsed.opt(key) is String) { "Every MASQUE header value must be a string." }
            }
            parsed
        }

        val echOutbound = query["echoutbound"]?.takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = runCatching { JSONObject(raw) }.getOrElse {
                throw IllegalArgumentException("The echOutbound parameter must be a JSON outbound object.")
            }
            val tag = parsed.optString("tag")
            require(tag.isNotBlank() && tag != "direct" && tag != "block" && !tag.startsWith("proxy")) {
                "The ECH outbound must have a unique tag other than proxy, direct, or block."
            }
            parsed
        }
        val echConfigList = query["ech"].orEmpty()
        require(echOutbound == null || echConfigList.isNotBlank()) {
            "The ech parameter is required when echOutbound is provided."
        }

        val serverName = query["sni"]?.trim().orEmpty().ifBlank {
            server.takeUnless(::isIpLiteral).orEmpty()
        }
        val curvePreferences = query["cp"]?.split(',')?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()

        return MasqueEndpoint(
            server = server,
            port = uri.port,
            privateKey = privateKey,
            publicKey = publicKey,
            host = query["host"].orEmpty(),
            path = query["path"].orEmpty(),
            alpn = alpn,
            localAddresses = addresses,
            remoteDns = dns,
            headers = headers,
            serverName = serverName,
            fingerprint = query["fp"].orEmpty(),
            cipherSuites = query["cs"].orEmpty(),
            curvePreferences = curvePreferences,
            enableSessionResumption = query["esr"] == "1",
            echConfigList = echConfigList,
            echOutbound = echOutbound,
            verifyPeerCertByName = query["vcn"].orEmpty(),
            pinnedPeerCertSha256 = query["pcs"].orEmpty(),
        )
    }

    fun build(config: ServerConfig, socksPort: Int? = null): String {
        val endpoint = parseMasqueUri(config.xrayMasqueUri)
        val finalMask = parseFinalMask(config.xrayFinalMaskJson)
        val tcpUserTimeout = config.xrayTcpUserTimeout.trim().takeIf { it.isNotEmpty() }?.toInt()
        val masqueSettings = JSONObject()
        if (endpoint.host.isNotBlank()) masqueSettings.put("host", endpoint.host)
        if (endpoint.path.isNotBlank()) masqueSettings.put("path", endpoint.path)
        if (endpoint.privateKey.isNotEmpty()) {
            masqueSettings.put("warp", JSONObject()
                .put("privateKey", endpoint.privateKey)
                .put("publicKey", endpoint.publicKey)
                .put("address", JSONArray(endpoint.localAddresses)))
        }
        endpoint.headers?.let { masqueSettings.put("headers", it) }

        val tls = JSONObject()
            .put("allowInsecure", false)
            .put("alpn", JSONArray().put(endpoint.alpn))
        if (endpoint.serverName.isNotBlank()) tls.put("serverName", endpoint.serverName)
        if (endpoint.alpn == "h2" && endpoint.fingerprint.isNotBlank()) {
            tls.put("fingerprint", endpoint.fingerprint)
        }
        if (endpoint.alpn == "h2" && endpoint.cipherSuites.isNotBlank()) {
            tls.put("cipherSuites", endpoint.cipherSuites)
        }
        if (endpoint.curvePreferences.isNotEmpty()) {
            tls.put("curvePreferences", JSONArray(endpoint.curvePreferences))
        }
        if (endpoint.enableSessionResumption) tls.put("enableSessionResumption", true)
        if (endpoint.echConfigList.isNotBlank()) tls.put("echConfigList", endpoint.echConfigList)
        if (endpoint.verifyPeerCertByName.isNotBlank()) {
            tls.put("verifyPeerCertByName", endpoint.verifyPeerCertByName)
        }
        if (endpoint.pinnedPeerCertSha256.isNotBlank()) {
            tls.put("pinnedPeerCertSha256", endpoint.pinnedPeerCertSha256)
        }
        endpoint.echOutbound?.let { ech ->
            tls.put("echSockopt", JSONObject().put("dialerProxy", ech.getString("tag")))
        }

        val streamSettings = JSONObject()
            .put("network", "masque")
            .put("security", "tls")
            .put("tlsSettings", tls)
            .put("masqueSettings", masqueSettings)
        finalMask?.let { streamSettings.put("finalmask", it) }
        val sockopt = JSONObject()
        // Older builds saved the placeholder word "native" as the default dialMode. The pinned
        // Xray fork has no such option and refuses every dial with it ("unsupported dialMode"),
        // so the core started and showed Connected while carrying no traffic at all.
        normalizeDialMode(config.xrayDialMode).takeIf { it.isNotEmpty() }
            ?.let { sockopt.put("dialMode", it) }
        if (endpoint.alpn == "h2") tcpUserTimeout?.let { sockopt.put("tcpUserTimeout", it) }
        if (sockopt.length() > 0) streamSettings.put("sockopt", sockopt)

        val outbound = JSONObject()
            .put("tag", "proxy")
            .put("protocol", "masque")
            .put("settings", JSONObject()
                .put("address", endpoint.server)
                .put("port", endpoint.port)
                .put("remoteDNS", JSONArray(endpoint.remoteDns)))
            .put("streamSettings", streamSettings)

        val inboundTag = if (socksPort == null) "tun" else "socks"
        val inbound = if (socksPort == null) {
            JSONObject()
                .put("tag", inboundTag)
                .put("protocol", "tun")
                .put("settings", JSONObject().put("name", "xray0").put("mtu", 1280))
                .put("sniffing", JSONObject()
                    .put("enabled", true)
                    .put("destOverride", JSONArray().put("http").put("tls").put("quic")))
        } else {
            JSONObject()
                .put("tag", inboundTag)
                .put("listen", "127.0.0.1")
                .put("port", socksPort)
                .put("protocol", "socks")
                .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
                .put("sniffing", JSONObject()
                    .put("enabled", true)
                    .put("destOverride", JSONArray().put("http").put("tls").put("quic")))
        }

        val outbounds = JSONArray()
            .put(outbound)
            .put(JSONObject().put("tag", "dns").put("protocol", "dns"))
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
        endpoint.echOutbound?.let { outbounds.put(it) }

        val root = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("dns", JSONObject().put("servers", JSONArray(endpoint.remoteDns)))
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", outbounds)
            .put("routing", JSONObject()
                .put("domainStrategy", "AsIs")
                .put("rules", routingRules(inboundTag, socksPort == null)))
        return root.toString()
    }

    /** Port 53 from the TUN goes to Xray's DNS outbound, which resolves through the proxy. */
    private fun routingRules(inboundTag: String, tunInbound: Boolean): JSONArray {
        val rules = JSONArray()
        if (tunInbound) {
            rules.put(JSONObject()
                .put("type", "field")
                .put("inboundTag", JSONArray().put(inboundTag))
                .put("port", 53)
                .put("outboundTag", "dns"))
        }
        rules.put(JSONObject()
            .put("type", "field")
            .put("inboundTag", JSONArray().put(inboundTag))
            .put("outboundTag", "proxy"))
        return rules
    }

    /** The dialMode the core is given; the legacy placeholder "native" means no dialMode. */
    fun normalizeDialMode(dialMode: String): String =
        dialMode.trim().takeUnless { it.equals("native", ignoreCase = true) }.orEmpty()

    /**
     * Whether [dialMode] is a value the pinned Xray fork accepts: empty (or the legacy
     * "native" placeholder), or ";"-separated oob/ttl step lists and Decoy222 options.
     * Anything else is only refused at dial time, after the core has already started.
     */
    fun isValidDialMode(dialMode: String): Boolean {
        val value = normalizeDialMode(dialMode)
        if (value.isEmpty()) return true
        if (value.length > 256 || value.any { it.isWhitespace() || it.isISOControl() }) return false
        val seen = mutableSetOf<String>()
        for (entry in value.split(';')) {
            if (entry.startsWith("Decoy222.")) {
                if (!seen.add("Decoy222") || entry.length <= "Decoy222.".length) return false
                continue
            }
            val match = Regex("(oob|ttl)([46])?\\.(.+)").matchEntire(entry) ?: return false
            val (name, family, list) = match.destructured
            if (!seen.add(name + family)) return false
            val minimum = if (name == "ttl") 1 else 0
            val stepsOk = list.split(',').all { step ->
                step == "_" || step.toIntOrNull()?.let { it in minimum..255 } == true
            }
            if (!stepsOk) return false
        }
        if ("Decoy222" in seen && seen.size > 1) return false
        return true
    }

    private fun parseFinalMask(text: String): JSONObject? {
        if (text.isBlank()) return null
        val parsed = runCatching { JSONObject(text) }.getOrElse {
            throw IllegalArgumentException("FinalMask must be a JSON object.")
        }
        val allowed = setOf("tcp", "tcp4", "tcp6", "udp", "udp4", "udp6", "quicParams")
        require(parsed.length() > 0) { "FinalMask JSON must contain at least one supported property." }
        val tcpTypes = setOf("filter", "header-custom", "proxy-protocol", "fragment", "borrow", "merge", "sudoku", "xmc")
        val udpTypes = setOf("filter", "header-custom", "mkcp-legacy", "noise", "salamander", "sudoku", "xdns", "xicmp", "realm", "udphop", "turn")
        val keys = parsed.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            require(key in allowed) { "Unsupported FinalMask property: $key." }
            if (key == "quicParams") {
                require(parsed.opt(key) is JSONObject) { "FinalMask quicParams must be a JSON object." }
            } else {
                val masks = parsed.opt(key)
                require(masks is JSONArray) { "FinalMask $key must be an array." }
                val allowedTypes = if (key.startsWith("tcp")) tcpTypes else udpTypes
                for (index in 0 until masks.length()) {
                    val mask = masks.optJSONObject(index)
                    require(mask != null && mask.optString("type") in allowedTypes) {
                        "FinalMask $key contains an unsupported or missing mask type."
                    }
                    val settings = mask.opt("settings")
                    require(settings == null || settings is JSONObject) {
                        "FinalMask mask settings must be a JSON object."
                    }
                }
            }
        }
        require(!(parsed.optJSONArray("tcp")?.length()?.let { it > 0 } == true &&
            ((parsed.optJSONArray("tcp4")?.length() ?: 0) > 0 || (parsed.optJSONArray("tcp6")?.length() ?: 0) > 0))) {
            "FinalMask tcp cannot be combined with tcp4 or tcp6."
        }
        require(!((parsed.optJSONArray("udp")?.length() ?: 0) > 0 &&
            ((parsed.optJSONArray("udp4")?.length() ?: 0) > 0 || (parsed.optJSONArray("udp6")?.length() ?: 0) > 0))) {
            "FinalMask udp cannot be combined with udp4 or udp6."
        }
        return parsed
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun isIpLiteral(value: String): Boolean {
        if (value.contains(':')) return value.matches(Regex("[0-9A-Fa-f:.]+"))
        return value.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) &&
            value.split('.').all { it.toIntOrNull()?.let { octet -> octet in 0..255 } == true }
    }

    private fun isCidrAddress(value: String): Boolean {
        val address = value.substringBefore('/')
        val prefix = value.substringAfter('/', "")
        if (!isIpLiteral(address) || prefix.isBlank()) return false
        val max = if (address.contains(':')) 128 else 32
        return prefix.toIntOrNull()?.let { it in 0..max } == true
    }
}
