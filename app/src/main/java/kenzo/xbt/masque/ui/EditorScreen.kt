package kenzo.xbt.masque.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kenzo.xbt.masque.core.Scanner
import kenzo.xbt.masque.core.Keys
import kenzo.xbt.masque.data.ConfigCheck
import kenzo.xbt.masque.data.ConfigRepository
import kenzo.xbt.masque.data.Endpoint
import kenzo.xbt.masque.data.Engine
import kenzo.xbt.masque.data.Fingerprint
import kenzo.xbt.masque.data.Hops
import kenzo.xbt.masque.data.IpVersion
import kenzo.xbt.masque.data.Obfuscation
import kenzo.xbt.masque.data.Protocol
import kenzo.xbt.masque.data.ScanMode
import kenzo.xbt.masque.data.ServerConfig
import kenzo.xbt.masque.data.Transport
import kenzo.xbt.masque.data.TorMode
import kenzo.xbt.masque.data.PsiphonMode
import kenzo.xbt.masque.data.TorBridgeMode
import kenzo.xbt.masque.data.TorRelayMode
import kenzo.xbt.masque.data.PsiphonStrategy
import kenzo.xbt.masque.data.PsiphonTactics
import kenzo.xbt.masque.data.Opener
import kenzo.xbt.masque.data.label
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Creates a configuration, or edits the one with [configId]. */
@Composable
fun EditorScreen(configId: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existing = configId?.let { ConfigRepository.find(it) }
    val newId = rememberSaveable { ConfigRepository.newId() }

    var remark by rememberSaveable { mutableStateOf(existing?.remark.orEmpty()) }
    var protocol by rememberSaveable { mutableStateOf(existing?.protocol ?: Protocol.MASQUE) }
    var engine by rememberSaveable { mutableStateOf(existing?.engine ?: Engine.AETHER) }
    var xrayMasqueUri by rememberSaveable { mutableStateOf(existing?.xrayMasqueUri.orEmpty()) }
    var scanMode by rememberSaveable { mutableStateOf(existing?.scanMode ?: ScanMode.BALANCED) }
    var obfuscation by rememberSaveable { mutableStateOf(existing?.obfuscation ?: Obfuscation.AUTOMATIC) }
    var ipVersion by rememberSaveable { mutableStateOf(existing?.ipVersion ?: IpVersion.V4) }
    var foreignIp by rememberSaveable { mutableStateOf(existing?.foreignIp ?: false) }
    var serverHost by rememberSaveable { mutableStateOf(existing?.serverHost.orEmpty()) }
    var serverPort by rememberSaveable { mutableStateOf(existing?.serverPort.orEmpty()) }
    var outerHop by rememberSaveable { mutableStateOf(existing?.outerHop.orEmpty()) }
    var innerHop by rememberSaveable { mutableStateOf(existing?.innerHop.orEmpty()) }
    var transport by rememberSaveable { mutableStateOf(existing?.transport ?: Transport.HTTP3) }
    var masqueSni by rememberSaveable { mutableStateOf(existing?.masqueSni.orEmpty()) }
    var fragment by rememberSaveable { mutableStateOf(existing?.fragment ?: false) }
    var fragmentSize by rememberSaveable { mutableStateOf(existing?.fragmentSize.orEmpty()) }
    var fragmentDelay by rememberSaveable { mutableStateOf(existing?.fragmentDelay.orEmpty()) }
    var ech by rememberSaveable { mutableStateOf(existing?.ech ?: false) }
    var echDns by rememberSaveable { mutableStateOf(existing?.echDns.orEmpty()) }
    var echDomain by rememberSaveable { mutableStateOf(existing?.echDomain.orEmpty()) }
    var fingerprint by rememberSaveable { mutableStateOf(existing?.fingerprint ?: Fingerprint.CHROME) }
    var dns by rememberSaveable { mutableStateOf(existing?.dns.orEmpty()) }
    var exitLoc by rememberSaveable { mutableStateOf(existing?.exitLoc.orEmpty()) }
    var upstreamProxy by rememberSaveable { mutableStateOf(existing?.upstreamProxy.orEmpty()) }
    var torMode by rememberSaveable { mutableStateOf(existing?.torMode ?: if (existing?.tor == true) TorMode.CHAIN else TorMode.OFF) }
    var torBridges by rememberSaveable { mutableStateOf(existing?.torBridges ?: TorBridgeMode.AUTO) }
    var torBridgeLines by rememberSaveable { mutableStateOf(existing?.torBridgeLines.orEmpty()) }
    var torRelays by rememberSaveable { mutableStateOf(existing?.torRelays ?: TorRelayMode.AUTO) }
    var psiphonMode by rememberSaveable { mutableStateOf(existing?.psiphonMode ?: if (existing?.psiphon == true) PsiphonMode.CHAIN else PsiphonMode.OFF) }
    var psiphonStrategy by rememberSaveable { mutableStateOf(existing?.psiphonStrategy ?: PsiphonStrategy.AUTO) }
    var psiphonTactics by rememberSaveable { mutableStateOf(existing?.psiphonTactics ?: PsiphonTactics.AUTO) }
    var psiphonCdnIps by rememberSaveable { mutableStateOf(existing?.psiphonCdnIps.orEmpty()) }
    var psiphonCdnSni by rememberSaveable { mutableStateOf(existing?.psiphonCdnSni.orEmpty()) }
    var psiphonCdnSets by rememberSaveable { mutableStateOf(existing?.psiphonCdnSets.orEmpty()) }
    var psiphonRegion by rememberSaveable { mutableStateOf(existing?.psiphonRegion.orEmpty()) }
    var opener by rememberSaveable { mutableStateOf(existing?.opener ?: Opener.STUN) }
    var handshakeVia by rememberSaveable { mutableStateOf(existing?.handshakeVia.orEmpty()) }
    var nat64 by rememberSaveable { mutableStateOf(existing?.nat64.orEmpty()) }
    var xrayFinalMaskJson by rememberSaveable { mutableStateOf(existing?.xrayFinalMaskJson.orEmpty()) }
    var xrayDialMode by rememberSaveable { mutableStateOf(existing?.xrayDialMode.orEmpty()) }
    var xrayTcpUserTimeout by rememberSaveable { mutableStateOf(existing?.xrayTcpUserTimeout.orEmpty()) }
    var routeBlock by rememberSaveable { mutableStateOf(existing?.routeBlock.orEmpty()) }
    var routeDirect by rememberSaveable { mutableStateOf(existing?.routeDirect.orEmpty()) }

    var problem by remember { mutableStateOf<String?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanNote by remember { mutableStateOf("") }
    var missingKeys by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(protocol, engine, torMode, psiphonMode) {
        missingKeys = if (engine == Engine.AETHER && torMode != TorMode.ONLY && psiphonMode != PsiphonMode.ONLY) {
            Keys.missingFiles(context, protocol)
        } else {
            emptyList()
        }
    }

    fun build(): ServerConfig = ServerConfig(
        id = existing?.id ?: newId,
        remark = remark.trim(),
        protocol = protocol,
        engine = engine,
        xrayMasqueUri = xrayMasqueUri,
        scanMode = scanMode,
        obfuscation = obfuscation,
        ipVersion = ipVersion,
        foreignIp = foreignIp,
        serverHost = serverHost,
        serverPort = serverPort,
        outerHop = outerHop,
        innerHop = innerHop,
        transport = transport,
        masqueSni = masqueSni,
        fragment = fragment,
        fragmentSize = fragmentSize,
        fragmentDelay = fragmentDelay,
        ech = ech,
        echDns = echDns,
        echDomain = echDomain,
        fingerprint = fingerprint,
        dns = dns,
        exitLoc = exitLoc,
        upstreamProxy = upstreamProxy,
        tor = torMode != TorMode.OFF,
        psiphon = psiphonMode != PsiphonMode.OFF,
        torMode = torMode,
        psiphonMode = psiphonMode,
        torBridges = torBridges,
        torBridgeLines = torBridgeLines,
        torRelays = torRelays,
        psiphonStrategy = psiphonStrategy,
        psiphonTactics = psiphonTactics,
        psiphonCdnIps = psiphonCdnIps,
        psiphonCdnSni = psiphonCdnSni,
        psiphonCdnSets = psiphonCdnSets,
        psiphonRegion = psiphonRegion,
        opener = opener,
        handshakeVia = handshakeVia,
        nat64 = nat64,
        xrayFinalMaskJson = xrayFinalMaskJson,
        xrayDialMode = xrayDialMode,
        xrayTcpUserTimeout = xrayTcpUserTimeout,
        routeBlock = routeBlock,
        routeDirect = routeDirect,
    )

    fun startScan() {
        if (torMode == TorMode.ONLY || psiphonMode == PsiphonMode.ONLY) {
            scanNote = "Gateway scanning is not used in Tor-only or Psiphon-only mode."
            return
        }
        val draft = ConfigCheck.normalized(build())
        // A scan ignores the address, so only the other settings can stop it.
        val blocking = ConfigCheck.problem(draft.copy(serverHost = "", serverPort = "", outerHop = "", innerHop = ""))
        if (blocking != null) {
            problem = blocking
            return
        }
        problem = null
        scanning = true
        scanNote = "Please wait"
        scanJob = scope.launch {
            try {
                val outcome = Scanner.scan(context, draft) { /* Keep the pending state stable until a gateway is validated. */ }
                val found = outcome.result
                if (found == null) {
                    scanNote = "Error: ${outcome.failure ?: "No working gateway was found. Try another scan mode or scan again."}"
                } else if (protocol.hops == Hops.SINGLE) {
                    val endpoint = Endpoint.parse(found.outer)
                    serverHost = endpoint?.host.orEmpty()
                    serverPort = endpoint?.port?.toString().orEmpty()
                    scanNote = "Found and validated ${found.outer}"
                } else {
                    outerHop = found.outer
                    found.inner?.let { innerHop = it }
                    scanNote = "Found and validated ${listOfNotNull(found.outer, found.inner).joinToString("  →  ")}"
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                scanNote = "Scan cancelled"
                throw cancelled
            } catch (error: Exception) {
                scanNote = "Error: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                scanning = false
            }
        }
    }

    ScreenFrame(if (existing == null) "New config" else "Edit config", onDone) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            missingKeys?.takeIf { it.isNotEmpty() }?.let { missing ->
                Section("WARP KEY WARNING") {
                    Hint(
                        "No required WARP key is registered for this protocol: ${missing.joinToString { Keys.FILE_LABELS[it] ?: it }}. " +
                            "Before using this config, open Menu > WARP Keys > Register keys and create the required identity. " +
                            "Without it, this config cannot connect reliably. Saving the config does not create a key. " +
                            "Automatic registration may also fail if the WARP API is unreachable.",
                        Palette.Coral,
                    )
                }
            }

            Section("PROFILE") {
                SettingField("Remarks (config name)", remark, { remark = it.take(40) })
                ChoiceField("Engine", Engine.entries, engine, { it.label }) {
                    engine = it
                    if (it == Engine.XRAY) protocol = Protocol.MASQUE
                }
                ChoiceField("Protocol", if (engine == Engine.XRAY) listOf(Protocol.MASQUE) else Protocol.entries, protocol, { it.label }) { protocol = it }
            }

            if (engine == Engine.AETHER) {
            Section("GATEWAY") {
                if (protocol.hops == Hops.SINGLE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingField("Address", serverHost, { serverHost = it }, Modifier.weight(2f), "162.159.192.1")
                        SettingField("Port", serverPort, { serverPort = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f), "2408")
                    }
                } else {
                    SettingField("Outer hop", outerHop, { outerHop = it }, placeholder = "162.159.192.1:2408")
                    SettingField("Inner hop", innerHop, { innerHop = it }, placeholder = "162.159.193.1:2408")
                }
                Hint("Leave empty and the gateway is scanned automatically each time you connect, or press Scan to find one now and fill these in.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (scanning) {
                        PillButton("Cancel scan", onClick = { scanJob?.cancel() }, color = Palette.Coral)
                    } else {
                        PillButton(
                            "Scan",
                            onClick = { startScan() },
                            color = Palette.Blue,
                            enabled = torMode != TorMode.ONLY && psiphonMode != PsiphonMode.ONLY,
                        )
                    }
                    PillButton(
                        "Clear",
                        onClick = {
                            serverHost = ""
                            serverPort = ""
                            outerHop = ""
                            innerHop = ""
                            scanNote = ""
                        },
                        color = Palette.TextPrimary,
                        enabled = !scanning,
                    )
                }
                if (scanning) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Hint("Please wait", Palette.Blue)
                    }
                } else if (scanNote.isNotEmpty()) {
                    Hint(
                        scanNote,
                        when {
                            scanNote.startsWith("Found") -> Palette.Green
                            scanNote.startsWith("Error") -> Palette.Coral
                            else -> Palette.TextMuted
                        },
                    )
                }
            }

            if (protocol.overMasque) {
                Section("MASQUE HANDSHAKE") {
                    ChoiceField("Transport", Transport.entries, transport, { it.label }) { transport = it }
                    Hint("HTTP/3 is recommended. HTTP/2 is mainly for networks that block QUIC/UDP or for reverse Tor/Psiphon modes.")
                    SettingField("MASQUE SNI", masqueSni, { masqueSni = it }, placeholder = "chatgpt.com")
                    Hint("Enter a hostname only, without https:// or a port. Both www.chatgpt.com and www\\.chatgpt.com are accepted; escaped dots are normalized automatically. Empty uses chatgpt.com. Use auto or a comma-separated list to let the core try several names. SNI changes the TLS ClientHello name, not the gateway address or HTTP authority.")
                    if (transport == Transport.HTTP2) {
                        ToggleRow("Fragment ClientHello", "Splits the TLS ClientHello into pieces (HTTP/2 only).", fragment) { fragment = it }
                        if (fragment) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingField("Size", fragmentSize, { fragmentSize = it }, Modifier.weight(1f), "e.g. 100-200")
                                SettingField("Delay (ms)", fragmentDelay, { fragmentDelay = it }, Modifier.weight(1f), "e.g. 1-5")
                            }
                        }
                    }
                    ToggleRow("Encrypted ClientHello", "Hides the server name of the handshake, using the key of the ECH domain.", ech) { ech = it }
                    if (ech) {
                        SettingField("ECH DNS", echDns, { echDns = it }, placeholder = "udp://1.1.1.1")
                        SettingField("ECH domain", echDomain, { echDomain = it }, placeholder = "cloudflare-ech.com")
                    }
                    ChoiceField("Fingerprint", Fingerprint.entries, fingerprint, { it.label }) { fingerprint = it }
                    if (transport == Transport.HTTP3) {
                        ChoiceField("HTTP/3 opener", Opener.entries, opener, { it.label }) { opener = it }
                        Hint("STUN sends a call-like opener before the HTTP/3 handshake and is the recommended default on filtered UDP networks.")
                    }
                }
            }

            Section("DISCOVERY & OBFUSCATION") {
                ChoiceField("Scan mode", ScanMode.entries, scanMode, { it.label }) { scanMode = it }
                ChoiceField("IP version", IpVersion.entries, ipVersion, { it.label }) { ipVersion = it }
                ChoiceField("Obfuscation", Obfuscation.entries, obfuscation, { it.label }) { obfuscation = it }
                if (protocol.overMasque && transport == Transport.HTTP2) Hint("Obfuscation is not used by MASQUE over HTTP/2.")
            }

            Section("NETWORK & EXIT") {
                SettingField("DNS", dns, { dns = it }, placeholder = "1.1.1.1, 8.8.8.8")
                ToggleRow(
                    "Foreign Country IP",
                    "Refuses a gateway whose exit is in Iran and keeps searching until one exits in another country. " +
                        "It can take a while, and may never succeed; use Cancel to stop.",
                    foreignIp,
                ) { foreignIp = it }
                SettingField("Exit location rule", exitLoc, { exitLoc = it }, placeholder = "!IR or DE,NL")
                Hint("Country codes to accept, or with a leading ! to refuse. A rule written here is used instead of the switch above.")
                SettingField("Upstream proxy", upstreamProxy, { upstreamProxy = it }, placeholder = "socks5://127.0.0.1:1080")
                Hint("Optional existing SOCKS5 or HTTP proxy used by Aether to reach its upstream servers.")
            }

            Section("OPTIONAL EXITS") {
                Hint("Leave Tor and Psiphon off for a direct MASQUE connection. Enable them only when you deliberately want that extra exit path.")
                ChoiceField("Tor mode", TorMode.entries, torMode, { it.label }) { torMode = it }
                if (torMode != TorMode.OFF) {
                    ChoiceField("Tor bridge policy", TorBridgeMode.entries, torBridges, { it.label }) { torBridges = it }
                    if (torBridges == TorBridgeMode.CUSTOM) {
                        MultilineSettingField("Tor bridge lines", torBridgeLines, { torBridgeLines = it }, placeholder = "obfs4 192.0.2.1:443 FINGERPRINT cert=...\nwebtunnel 192.0.2.2:443 FINGERPRINT url=https://...")
                    }
                    if (torBridges == TorBridgeMode.AUTO || torBridges == TorBridgeMode.FIRST) {
                        ChoiceField("Tor relay sources", TorRelayMode.entries, torRelays, { it.label }) { torRelays = it }
                    }
                    Hint("Tor is TCP-only. Bridge policy can try direct Tor first, start with fetched bridges, disable bridges, or use your own bridge lines. Lyrebird transports are packaged for all four ABIs.")
                }
                ChoiceField("Psiphon mode", PsiphonMode.entries, psiphonMode, { it.label }) { psiphonMode = it }
                if (torMode == TorMode.REVERSE || psiphonMode == PsiphonMode.REVERSE) {
                    Hint("Reverse mode requires MASQUE over HTTP/2. Tor reverse and Psiphon reverse cannot both carry the tunnel.")
                }
                if (psiphonMode != PsiphonMode.OFF || handshakeVia.isNotBlank()) {
                    ChoiceField("Psiphon connection strategy", PsiphonStrategy.entries, psiphonStrategy, { it.label }) { psiphonStrategy = it }
                    ChoiceField("Psiphon tactics", PsiphonTactics.entries, psiphonTactics, { it.label }) { psiphonTactics = it }
                    SettingField("Psiphon region", psiphonRegion, { psiphonRegion = it }, placeholder = "DE")
                    SettingField("Psiphon CDN IPs", psiphonCdnIps, { psiphonCdnIps = it }, placeholder = "203.0.113.10, 2001:db8::10")
                    SettingField("Psiphon CDN SNI", psiphonCdnSni, { psiphonCdnSni = it }, placeholder = "front1.example.com,front2.example.com")
                    SettingField("Psiphon CDN sets", psiphonCdnSets, { psiphonCdnSets = it }, placeholder = "cloudflare,fastly,cloudfront")
                    Hint("CDN settings apply to CDN fronting. Supported sets: cloudflare, fastly, cloudfront, psiphon-akamai, psiphon-bunny, vercel, github, curated-fronting, legacy-android-overrides.")
                }
                if (protocol.overMasque && transport == Transport.HTTP3) {
                    SettingField("Handshake Via", handshakeVia, { handshakeVia = it }, placeholder = "DE or socks5://127.0.0.1:1080")
                    Hint("Handshake Via accepts a two-letter region (starts Psiphon there) or a socks5:// / http:// proxy URL. It applies to HTTP/3 only.")
                }
                if (protocol == Protocol.WIREGUARD_OVER_MASQUE) {
                    SettingField("NAT64", nat64, { nat64 = it }, placeholder = "auto, off, NL, GB, FI, US, or IPv6/96")
                    Hint("Controls how the inner WireGuard peer is reached through NAT64. Empty or auto uses the core's automatic public NAT64 selection.")
                }
            }

            Section("ROUTING RULES") {
                SettingField("Route block", routeBlock, { routeBlock = it }, placeholder = "example.com, port:25, private")
                SettingField("Route direct", routeDirect, { routeDirect = it }, placeholder = "full:example.com, 10.0.0.0/8")
                Hint("Comma-separated rules: domain, full:domain, keyword:text, regexp:pattern, IP/CIDR, port:n or port:n-m, private. Block denies traffic; Direct bypasses the tunnel and uses the underlying network.")
            }

            } else {
                Section("XRAY MASQUE") {
                    SettingField("MASQUE URI", xrayMasqueUri, { xrayMasqueUri = it }, placeholder = "masque://PRIVATE_KEY@server.example:443?publickey=PUBLIC_KEY&alpn=h3")
                    MultilineSettingField("FinalMask JSON", xrayFinalMaskJson, { xrayFinalMaskJson = it }, placeholder = """{"tcp":[{"type":"proxy-protocol","settings":{"version":2}}],"udp":[]}""")
                    SettingField("Dial mode", xrayDialMode, { xrayDialMode = it }, placeholder = "native")
                    SettingField("TCP user timeout (ms)", xrayTcpUserTimeout, { xrayTcpUserTimeout = it.filter(Char::isDigit).take(10) }, placeholder = "30000")
                    Hint("FinalMask is passed to Xray streamSettings.finalmask. Dial mode and TCP user timeout are passed to streamSettings.sockopt; TCP user timeout is applied only with ALPN h2. The JSON must use the pinned Xray fork's FinalMask schema. Aether settings do not affect this Xray profile.")
                }
            }

            problem?.let { Hint(it, Palette.Coral) }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            text = "Save",
            filled = true,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(vertical = 14.dp),
            enabled = !scanning,
            onClick = {
                val draft = build()
                val found = ConfigCheck.problem(draft)
                if (found != null) {
                    problem = found
                } else {
                    val name = remark.trim().ifEmpty { "Config ${ConfigRepository.configs.value.size + 1}" }
                    val saved = ConfigCheck.normalized(draft.copy(remark = name))
                    ConfigRepository.save(saved)
                    ConfigRepository.select(saved.id)
                    TestController.forget(saved.id)
                    onDone()
                }
            },
        )
    }
}
