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
import androidx.compose.ui.res.stringResource
import kenzo.xbt.masque.core.Scanner
import kenzo.xbt.masque.core.XrayWarpRegistrar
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
import kenzo.xbt.masque.BuildConfig
import kenzo.xbt.masque.R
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
    var protocol by rememberSaveable { mutableStateOf(if (BuildConfig.FULL_EDITION) existing?.protocol ?: Protocol.MASQUE else Protocol.MASQUE) }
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
    var torMode by rememberSaveable { mutableStateOf(if (BuildConfig.FULL_EDITION) existing?.torMode ?: if (existing?.tor == true) TorMode.CHAIN else TorMode.OFF else TorMode.OFF) }
    var torBridges by rememberSaveable { mutableStateOf(existing?.torBridges ?: TorBridgeMode.AUTO) }
    var torBridgeLines by rememberSaveable { mutableStateOf(existing?.torBridgeLines.orEmpty()) }
    var torRelays by rememberSaveable { mutableStateOf(existing?.torRelays ?: TorRelayMode.AUTO) }
    var psiphonMode by rememberSaveable { mutableStateOf(if (BuildConfig.FULL_EDITION) existing?.psiphonMode ?: if (existing?.psiphon == true) PsiphonMode.CHAIN else PsiphonMode.OFF else PsiphonMode.OFF) }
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
    var team by rememberSaveable { mutableStateOf(existing?.team.orEmpty()) }
    var accessId by rememberSaveable { mutableStateOf(existing?.accessId.orEmpty()) }
    var accessSecret by rememberSaveable { mutableStateOf(existing?.accessSecret.orEmpty()) }
    var accessEmail by rememberSaveable { mutableStateOf(existing?.accessEmail.orEmpty()) }
    var accessToken by rememberSaveable { mutableStateOf(existing?.accessToken.orEmpty()) }
    var httpProxy by rememberSaveable { mutableStateOf(existing?.httpProxy.orEmpty()) }
    var torHttp by rememberSaveable { mutableStateOf(existing?.torHttp.orEmpty()) }
    var psiphonHttp by rememberSaveable { mutableStateOf(existing?.psiphonHttp.orEmpty()) }
    var echKey by rememberSaveable { mutableStateOf(existing?.echKey.orEmpty()) }
    var tlsCiphers by rememberSaveable { mutableStateOf(existing?.tlsCiphers.orEmpty()) }
    var tls13Ciphers by rememberSaveable { mutableStateOf(existing?.tls13Ciphers.orEmpty()) }
    var tlsGroups by rememberSaveable { mutableStateOf(existing?.tlsGroups.orEmpty()) }
    var tlsKeyShares by rememberSaveable { mutableStateOf(existing?.tlsKeyShares.orEmpty()) }
    var tlsSigalgs by rememberSaveable { mutableStateOf(existing?.tlsSigalgs.orEmpty()) }
    var tlsCertCompression by rememberSaveable { mutableStateOf(existing?.tlsCertCompression.orEmpty()) }
    var tlsAlps by rememberSaveable { mutableStateOf(existing?.tlsAlps.orEmpty()) }
    var tlsTrustAnchors by rememberSaveable { mutableStateOf(existing?.tlsTrustAnchors.orEmpty()) }
    var tlsServerPadding by rememberSaveable { mutableStateOf(existing?.tlsServerPadding.orEmpty()) }
    var validateSecs by rememberSaveable { mutableStateOf(existing?.validateSecs.orEmpty()) }
    var startupSecs by rememberSaveable { mutableStateOf(existing?.startupSecs.orEmpty()) }
    var reconnectSecs by rememberSaveable { mutableStateOf(existing?.reconnectSecs.orEmpty()) }
    var exitLocSecs by rememberSaveable { mutableStateOf(existing?.exitLocSecs.orEmpty()) }
    var wgKeepalive by rememberSaveable { mutableStateOf(existing?.wgKeepalive.orEmpty()) }
    var h2Peer by rememberSaveable { mutableStateOf(existing?.h2Peer.orEmpty()) }
    var torBridgeFile by rememberSaveable { mutableStateOf(existing?.torBridgeFile.orEmpty()) }
    var torPt by rememberSaveable { mutableStateOf(existing?.torPt.orEmpty()) }
    var torRelayPorts by rememberSaveable { mutableStateOf(existing?.torRelayPorts.orEmpty()) }
    var torRelayCount by rememberSaveable { mutableStateOf(existing?.torRelayCount.orEmpty()) }
    var psiphonConfig by rememberSaveable { mutableStateOf(existing?.psiphonConfig.orEmpty()) }
    var psiphonServerEntries by rememberSaveable { mutableStateOf(existing?.psiphonServerEntries.orEmpty()) }
    var apiAddress by rememberSaveable { mutableStateOf(existing?.apiAddress.orEmpty()) }
    var apiSni by rememberSaveable { mutableStateOf(existing?.apiSni.orEmpty()) }
    var apiHost by rememberSaveable { mutableStateOf(existing?.apiHost.orEmpty()) }
    var mark by rememberSaveable { mutableStateOf(existing?.mark.orEmpty()) }
    var perf by rememberSaveable { mutableStateOf(existing?.perf.orEmpty()) }
    var logLevel by rememberSaveable { mutableStateOf(existing?.logLevel.orEmpty()) }
    var statsSecs by rememberSaveable { mutableStateOf(existing?.statsSecs.orEmpty()) }
    var routesFile by rememberSaveable { mutableStateOf(existing?.routesFile.orEmpty()) }
    var gateway by rememberSaveable { mutableStateOf(existing?.gateway ?: false) }
    var lanSocks by rememberSaveable { mutableStateOf(existing?.lanSocks ?: false) }
    var tlsVerify by rememberSaveable { mutableStateOf(existing?.tlsVerify ?: false) }
    var insecure by rememberSaveable { mutableStateOf(existing?.insecure ?: false) }
    var disableGrease by rememberSaveable { mutableStateOf(existing?.disableGrease ?: false) }
    var echGrease by rememberSaveable { mutableStateOf(existing?.echGrease ?: false) }
    var disableOcsp by rememberSaveable { mutableStateOf(existing?.disableOcsp ?: false) }
    var disableSct by rememberSaveable { mutableStateOf(existing?.disableSct ?: false) }
    var disableSessionTicket by rememberSaveable { mutableStateOf(existing?.disableSessionTicket ?: false) }
    var disableExtensionPermutation by rememberSaveable { mutableStateOf(existing?.disableExtensionPermutation ?: false) }
    var noDataCheck by rememberSaveable { mutableStateOf(existing?.noDataCheck ?: false) }
    var noProfileRetry by rememberSaveable { mutableStateOf(existing?.noProfileRetry ?: false) }
    var noQuicV2 by rememberSaveable { mutableStateOf(existing?.noQuicV2 ?: false) }
    var stats by rememberSaveable { mutableStateOf(existing?.stats ?: false) }

    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanNote by remember { mutableStateOf("") }
    var missingKeys by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(engine) {
        if (engine == Engine.XRAY) {
            protocol = Protocol.MASQUE
            if (xrayMasqueUri.isBlank()) xrayMasqueUri = XrayWarpRegistrar.DEFAULT_URI
            // "native" was an old placeholder, not a dialMode the Xray fork accepts.
            if (xrayDialMode.trim().equals("native", ignoreCase = true)) xrayDialMode = ""
            if (xrayTcpUserTimeout.isBlank()) xrayTcpUserTimeout = "30000"
        }
    }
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
        team = team,
        accessId = accessId,
        accessSecret = accessSecret,
        accessEmail = accessEmail,
        accessToken = accessToken,
        httpProxy = httpProxy,
        torHttp = torHttp,
        psiphonHttp = psiphonHttp,
        echKey = echKey,
        tlsCiphers = tlsCiphers,
        tls13Ciphers = tls13Ciphers,
        tlsGroups = tlsGroups,
        tlsKeyShares = tlsKeyShares,
        tlsSigalgs = tlsSigalgs,
        tlsCertCompression = tlsCertCompression,
        tlsAlps = tlsAlps,
        tlsTrustAnchors = tlsTrustAnchors,
        tlsServerPadding = tlsServerPadding,
        validateSecs = validateSecs,
        startupSecs = startupSecs,
        reconnectSecs = reconnectSecs,
        exitLocSecs = exitLocSecs,
        wgKeepalive = wgKeepalive,
        h2Peer = h2Peer,
        torBridgeFile = torBridgeFile,
        torPt = torPt,
        torRelayPorts = torRelayPorts,
        torRelayCount = torRelayCount,
        psiphonConfig = psiphonConfig,
        psiphonServerEntries = psiphonServerEntries,
        apiAddress = apiAddress,
        apiSni = apiSni,
        apiHost = apiHost,
        mark = mark,
        perf = perf,
        logLevel = logLevel,
        statsSecs = statsSecs,
        routesFile = routesFile,
        gateway = gateway,
        lanSocks = lanSocks,
        tlsVerify = tlsVerify,
        insecure = insecure,
        disableGrease = disableGrease,
        echGrease = echGrease,
        disableOcsp = disableOcsp,
        disableSct = disableSct,
        disableSessionTicket = disableSessionTicket,
        disableExtensionPermutation = disableExtensionPermutation,
        noDataCheck = noDataCheck,
        noProfileRetry = noProfileRetry,
        noQuicV2 = noQuicV2,
        stats = stats,
    )

    var registering by rememberSaveable { mutableStateOf(false) }
    val pleaseWaitText = stringResource(R.string.please_wait)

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
        scanNote = pleaseWaitText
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

    ScreenFrame(if (existing == null) stringResource(R.string.new_config) else stringResource(R.string.edit_config), onDone) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            missingKeys?.takeIf { it.isNotEmpty() }?.let { missing ->
                Section(stringResource(R.string.section_warp_key_warning)) {
                    Hint(
                        stringResource(R.string.warp_key_warning, missing.joinToString { Keys.FILE_LABELS[it] ?: it }),
                        Palette.Coral,
                    )
                }
            }

            Section(stringResource(R.string.section_profile)) {
                Hint(stringResource(R.string.simple_config_hint), Palette.Green)
                SettingField(stringResource(R.string.remarks), remark, { remark = it.take(40) }, placeholder = stringResource(R.string.simple_config_name_placeholder))
                Hint(stringResource(if (engine == Engine.XRAY) R.string.xray_config_defaults else R.string.simple_config_defaults))
            }

            Section(stringResource(R.string.section_advanced_options)) {
                ChoiceField(stringResource(R.string.engine), Engine.entries, engine, { it.label }) {
                    engine = it
                    if (it == Engine.XRAY) protocol = Protocol.MASQUE
                }
                ChoiceField(stringResource(R.string.protocol), if (engine == Engine.XRAY || !BuildConfig.FULL_EDITION) listOf(Protocol.MASQUE) else Protocol.entries, protocol, { it.label }) { protocol = it }
            }

            if (engine == Engine.AETHER) {
            Section(stringResource(R.string.section_gateway)) {
                if (protocol.hops == Hops.SINGLE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingField(stringResource(R.string.address), serverHost, { serverHost = it }, Modifier.weight(2f), "162.159.192.1")
                        SettingField(stringResource(R.string.port), serverPort, { serverPort = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f), "2408")
                    }
                } else {
                    SettingField(stringResource(R.string.outer_hop), outerHop, { outerHop = it }, placeholder = "162.159.192.1:2408")
                    SettingField(stringResource(R.string.inner_hop), innerHop, { innerHop = it }, placeholder = "162.159.193.1:2408")
                }
                Hint(stringResource(R.string.gateway_hint))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (scanning) {
                        PillButton(stringResource(R.string.cancel_scan), onClick = { scanJob?.cancel() }, color = Palette.Coral)
                    } else {
                        PillButton(
                            stringResource(R.string.scan),
                            onClick = { startScan() },
                            color = Palette.Blue,
                            enabled = torMode != TorMode.ONLY && psiphonMode != PsiphonMode.ONLY,
                        )
                    }
                    PillButton(
                        stringResource(R.string.clear),
                        onClick = {
                            serverHost = ""
                            serverPort = ""
                            outerHop = ""
                            innerHop = ""
                            scanNote = ""
                        },
                        color = Palette.TextPrimary,
                        enabled = !scanning && !registering,
                    )
                }
                if (scanning) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Hint(stringResource(R.string.please_wait), Palette.Blue)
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
                Section(stringResource(R.string.section_masque_handshake)) {
                    ChoiceField(stringResource(R.string.transport), Transport.entries, transport, { it.label }) { transport = it }
                    Hint(stringResource(R.string.transport_hint))
                    SettingField(stringResource(R.string.masque_sni), masqueSni, { masqueSni = it }, placeholder = "chatgpt.com")
                    Hint(stringResource(R.string.sni_hint))
                    if (transport == Transport.HTTP2) {
                        ToggleRow(stringResource(R.string.fragment_clienthello), stringResource(R.string.fragment_hint), fragment) { fragment = it }
                        if (fragment) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingField(stringResource(R.string.size), fragmentSize, { fragmentSize = it }, Modifier.weight(1f), "e.g. 100-200")
                                SettingField(stringResource(R.string.delay_ms), fragmentDelay, { fragmentDelay = it }, Modifier.weight(1f), "e.g. 1-5")
                            }
                        }
                    }
                    ToggleRow(stringResource(R.string.encrypted_clienthello), stringResource(R.string.ech_hint), ech) { ech = it }
                    if (ech) {
                        SettingField(stringResource(R.string.ech_dns), echDns, { echDns = it }, placeholder = "udp://1.1.1.1")
                        SettingField(stringResource(R.string.ech_domain), echDomain, { echDomain = it }, placeholder = "cloudflare-ech.com")
                    }
                    ChoiceField(stringResource(R.string.fingerprint), Fingerprint.entries, fingerprint, { it.label }) { fingerprint = it }
                    if (transport == Transport.HTTP3) {
                        ChoiceField(stringResource(R.string.http3_opener), Opener.entries, opener, { it.label }) { opener = it }
                        Hint(stringResource(R.string.opener_hint))
                    }
                }
            }

            Section(stringResource(R.string.section_discovery)) {
                ChoiceField(stringResource(R.string.scan_mode), ScanMode.entries, scanMode, { it.label }) { scanMode = it }
                ChoiceField(stringResource(R.string.ip_version), IpVersion.entries, ipVersion, { it.label }) { ipVersion = it }
                ChoiceField(stringResource(R.string.obfuscation), Obfuscation.entries, obfuscation, { it.label }) { obfuscation = it }
                if (protocol.overMasque && transport == Transport.HTTP2) Hint(stringResource(R.string.obfuscation_h2_hint))
            }

            PillButton(
                text = stringResource(if (showAdvanced) R.string.hide_advanced_options else R.string.show_advanced_options),
                onClick = { showAdvanced = !showAdvanced },
                color = Palette.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
            if (showAdvanced) {
            Section(stringResource(R.string.section_network_exit)) {
                SettingField("DNS", dns, { dns = it }, placeholder = "1.1.1.1, 8.8.8.8")
                ToggleRow(
                    stringResource(R.string.foreign_country_ip),
                    stringResource(R.string.foreign_ip_hint),
                    foreignIp,
                ) { foreignIp = it }
                SettingField(stringResource(R.string.exit_location_rule), exitLoc, { exitLoc = it }, placeholder = "!IR or DE,NL")
                Hint(stringResource(R.string.exit_rule_hint))
                SettingField(stringResource(R.string.upstream_proxy), upstreamProxy, { upstreamProxy = it }, placeholder = "socks5://127.0.0.1:1080")
                Hint(stringResource(R.string.upstream_hint))
            }

            if (BuildConfig.FULL_EDITION) {
            Section(stringResource(R.string.section_optional_exits)) {
                Hint(stringResource(R.string.optional_exits_hint))
                ChoiceField(stringResource(R.string.tor_mode), TorMode.entries, torMode, { it.label }) { torMode = it }
                if (torMode != TorMode.OFF) {
                    ChoiceField(stringResource(R.string.tor_bridge_policy), TorBridgeMode.entries, torBridges, { it.label }) { torBridges = it }
                    if (torBridges == TorBridgeMode.CUSTOM) {
                        MultilineSettingField(stringResource(R.string.tor_bridge_lines), torBridgeLines, { torBridgeLines = it }, placeholder = "obfs4 192.0.2.1:443 FINGERPRINT cert=...\nwebtunnel 192.0.2.2:443 FINGERPRINT url=https://...")
                    }
                    if (torBridges == TorBridgeMode.AUTO || torBridges == TorBridgeMode.FIRST) {
                        ChoiceField(stringResource(R.string.tor_relay_sources), TorRelayMode.entries, torRelays, { it.label }) { torRelays = it }
                    }
                    Hint(stringResource(R.string.tor_hint))
                }
                ChoiceField(stringResource(R.string.psiphon_mode), PsiphonMode.entries, psiphonMode, { it.label }) { psiphonMode = it }
                if (torMode == TorMode.REVERSE || psiphonMode == PsiphonMode.REVERSE) {
                    Hint(stringResource(R.string.reverse_hint))
                }
                if (psiphonMode != PsiphonMode.OFF || handshakeVia.isNotBlank()) {
                    ChoiceField(stringResource(R.string.psiphon_strategy), PsiphonStrategy.entries, psiphonStrategy, { it.label }) { psiphonStrategy = it }
                    ChoiceField(stringResource(R.string.psiphon_tactics), PsiphonTactics.entries, psiphonTactics, { it.label }) { psiphonTactics = it }
                    SettingField(stringResource(R.string.psiphon_region), psiphonRegion, { psiphonRegion = it }, placeholder = "DE")
                    SettingField(stringResource(R.string.psiphon_cdn_ips), psiphonCdnIps, { psiphonCdnIps = it }, placeholder = "203.0.113.10, 2001:db8::10")
                    SettingField(stringResource(R.string.psiphon_cdn_sni), psiphonCdnSni, { psiphonCdnSni = it }, placeholder = "front1.example.com,front2.example.com")
                    SettingField(stringResource(R.string.psiphon_cdn_sets), psiphonCdnSets, { psiphonCdnSets = it }, placeholder = "cloudflare,fastly,cloudfront")
                    Hint(stringResource(R.string.cdn_hint))
                }
                if (protocol.overMasque && transport == Transport.HTTP3) {
                    SettingField(stringResource(R.string.handshake_via), handshakeVia, { handshakeVia = it }, placeholder = "DE or socks5://127.0.0.1:1080")
                    Hint(stringResource(R.string.handshake_via_hint))
                }
                if (protocol == Protocol.WIREGUARD_OVER_MASQUE) {
                    SettingField(stringResource(R.string.nat64), nat64, { nat64 = it }, placeholder = "auto, off, NL, GB, FI, US, or IPv6/96")
                    Hint(stringResource(R.string.nat64_hint))
                }
            }

            }
            Section(stringResource(R.string.section_routing)) {
                SettingField(stringResource(R.string.route_block), routeBlock, { routeBlock = it }, placeholder = "example.com, port:25, private")
                SettingField(stringResource(R.string.route_direct), routeDirect, { routeDirect = it }, placeholder = "full:example.com, 10.0.0.0/8")
                Hint(stringResource(R.string.routing_hint))
            }

            if (BuildConfig.FULL_EDITION) {
            Section("Advanced Aether") {
                Hint("Zero Trust, local proxies, TLS, timing, Tor/Psiphon and core options. Empty fields keep core defaults.")
                SettingField("Zero Trust team", team, { team = it })
                SettingField("Access client ID", accessId, { accessId = it })
                SettingField("Access client secret", accessSecret, { accessSecret = it })
                SettingField("Access email (one-time code)", accessEmail, { accessEmail = it })
                SettingField("Access token (JWT)", accessToken, { accessToken = it })
                SettingField("Local HTTP CONNECT proxy", httpProxy, { httpProxy = it })
                SettingField("Tor HTTP proxy", torHttp, { torHttp = it })
                SettingField("Psiphon HTTP proxy", psiphonHttp, { psiphonHttp = it })
                SettingField("ECH key (Base64, empty = auto)", echKey, { echKey = it })
                SettingField("TLS 1.2 ciphers", tlsCiphers, { tlsCiphers = it })
                SettingField("TLS 1.3 ciphers", tls13Ciphers, { tls13Ciphers = it })
                SettingField("TLS groups", tlsGroups, { tlsGroups = it })
                SettingField("TLS key shares", tlsKeyShares, { tlsKeyShares = it })
                SettingField("TLS signature algorithms", tlsSigalgs, { tlsSigalgs = it })
                SettingField("TLS cert compression", tlsCertCompression, { tlsCertCompression = it })
                SettingField("TLS ALPS (new/old)", tlsAlps, { tlsAlps = it })
                SettingField("TLS trust anchors", tlsTrustAnchors, { tlsTrustAnchors = it })
                SettingField("TLS server padding", tlsServerPadding, { tlsServerPadding = it })
                SettingField("Validate seconds", validateSecs, { validateSecs = it })
                SettingField("Startup seconds", startupSecs, { startupSecs = it })
                SettingField("Reconnect seconds", reconnectSecs, { reconnectSecs = it })
                SettingField("Exit location recheck seconds", exitLocSecs, { exitLocSecs = it })
                SettingField("WireGuard keepalive seconds", wgKeepalive, { wgKeepalive = it })
                SettingField("HTTP/2 peer (ip:port)", h2Peer, { h2Peer = it })
                MultilineSettingField("Tor bridge file content", torBridgeFile, { torBridgeFile = it })
                SettingField("Tor pluggable transport", torPt, { torPt = it })
                SettingField("Tor relay ports (web/any)", torRelayPorts, { torRelayPorts = it })
                SettingField("Tor relay count", torRelayCount, { torRelayCount = it })
                MultilineSettingField("Psiphon config JSON", psiphonConfig, { psiphonConfig = it })
                MultilineSettingField("Psiphon server entries", psiphonServerEntries, { psiphonServerEntries = it })
                SettingField("WARP API address", apiAddress, { apiAddress = it })
                SettingField("WARP API SNI", apiSni, { apiSni = it })
                SettingField("WARP API host", apiHost, { apiHost = it })
                SettingField("Firewall mark (SO_MARK)", mark, { mark = it })
                SettingField("Performance (low/medium/high)", perf, { perf = it })
                SettingField("Log level", logLevel, { logLevel = it })
                SettingField("Stats interval seconds", statsSecs, { statsSecs = it })
                MultilineSettingField("Routes file content", routesFile, { routesFile = it })
                ToggleRow("Zero Trust gateway", "", gateway) { gateway = it }
                ToggleRow("Share SOCKS5 on LAN (0.0.0.0)", "", lanSocks) { lanSocks = it }
                ToggleRow("Verify TLS certificates", "", tlsVerify) { tlsVerify = it }
                ToggleRow("Insecure (skip root checks)", "", insecure) { insecure = it }
                ToggleRow("Disable GREASE", "", disableGrease) { disableGrease = it }
                ToggleRow("ECH GREASE", "", echGrease) { echGrease = it }
                ToggleRow("Disable OCSP stapling", "", disableOcsp) { disableOcsp = it }
                ToggleRow("Disable SCT", "", disableSct) { disableSct = it }
                ToggleRow("Disable session ticket", "", disableSessionTicket) { disableSessionTicket = it }
                ToggleRow("Disable extension permutation", "", disableExtensionPermutation) { disableExtensionPermutation = it }
                ToggleRow("Skip data-plane check", "", noDataCheck) { noDataCheck = it }
                ToggleRow("No WireGuard profile retry", "", noProfileRetry) { noProfileRetry = it }
                ToggleRow("No QUIC v2 opener", "", noQuicV2) { noQuicV2 = it }
                ToggleRow("Log traffic stats", "", stats) { stats = it }
            }
            }
            }
            } else {
                Section(stringResource(R.string.section_xray_masque)) {
                    SettingField(stringResource(R.string.masque_uri), xrayMasqueUri, { xrayMasqueUri = it }, placeholder = "masque://PRIVATE_KEY@server.example:443?publickey=PUBLIC_KEY&alpn=h3")
                    MultilineSettingField(stringResource(R.string.finalmask_json), xrayFinalMaskJson, { xrayFinalMaskJson = it }, placeholder = """{"tcp":[{"type":"proxy-protocol","settings":{"version":2}}],"udp":[]}""")
                    SettingField(stringResource(R.string.dial_mode), xrayDialMode, { xrayDialMode = it }, placeholder = "Empty = default")
                    SettingField(stringResource(R.string.tcp_user_timeout), xrayTcpUserTimeout, { xrayTcpUserTimeout = it.filter(Char::isDigit).take(10) }, placeholder = "30000")
                    Hint(stringResource(R.string.finalmask_hint))
                }
            }

            problem?.let { Hint(it, Palette.Coral) }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            text = stringResource(R.string.save),
            filled = true,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(vertical = 14.dp),
            enabled = !scanning && !registering,
            onClick = {
                scope.launch {
                    try {
                        if (engine == Engine.XRAY && XrayWarpRegistrar.needsRegistration(xrayMasqueUri)) {
                            registering = true
                            problem = null
                            xrayMasqueUri = XrayWarpRegistrar.register()
                        }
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
                    } catch (error: Exception) {
                        problem = "WARP key registration failed: ${error.message ?: error.javaClass.simpleName}"
                    } finally {
                        registering = false
                    }
                }
            },
        )
    }
}
