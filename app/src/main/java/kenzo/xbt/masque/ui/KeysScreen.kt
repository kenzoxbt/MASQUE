package kenzo.xbt.masque.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kenzo.xbt.masque.core.Identity
import kenzo.xbt.masque.core.KeyKind
import kenzo.xbt.masque.core.Keys
import kenzo.xbt.masque.core.KeysSettings
import kenzo.xbt.masque.core.KeysStore
import kenzo.xbt.masque.data.Fingerprint
import kenzo.xbt.masque.data.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The WARP keys the core needs before it can find a gateway. The core registers them by itself on its first run, but
 * where the WARP API is blocked that fails; here the calls to the API can be sent to another address, given another
 * server name, fragmented or hidden with Encrypted ClientHello.
 */
@Composable
fun KeysScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(KeysStore.load(context)) }
    var status by remember { mutableStateOf<List<Pair<String, Identity?>>>(emptyList()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var running by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf("") }
    var lastLine by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch { status = Keys.status(context) }
    }
    LaunchedEffect(Unit) { status = Keys.status(context) }

    ScreenFrame("WARP Keys", onBack) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Section("KEYS IN USE") {
                if (status.isEmpty()) {
                    Hint("No keys yet. The core registers them on the first connection or scan; register them here if that fails.")
                } else {
                    status.forEach { (file, identity) ->
                        Column {
                            Text(Keys.FILE_LABELS[file] ?: file, color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Hint(identity?.let { "Device ${it.deviceId.take(12)}…  ${it.ipv4}" } ?: "Present")
                        }
                    }
                }
            }

            Section("REGISTER NEW KEYS") {
                ChoiceField("Keys", KeyKind.entries, settings.kind, { it.label }) { settings = settings.copy(kind = it) }
                SettingField("Enrollment address", settings.enrollAddress, { settings = settings.copy(enrollAddress = it) }, placeholder = "empty: the core's own")
                SettingField("API SNI", settings.apiSni, { settings = settings.copy(apiSni = it) }, placeholder = "empty: the core's own")
                SettingField("API host", settings.apiHost, { settings = settings.copy(apiHost = it) }, placeholder = "empty: the core's own")
                ToggleRow("Fragment ClientHello", "Splits the TLS ClientHello of the calls to the WARP API.", settings.fragment) {
                    settings = settings.copy(fragment = it)
                }
                if (settings.fragment) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingField("Size", settings.fragmentSize, { settings = settings.copy(fragmentSize = it) }, Modifier.weight(1f), "e.g. 100-200")
                        SettingField("Delay (ms)", settings.fragmentDelay, { settings = settings.copy(fragmentDelay = it) }, Modifier.weight(1f), "e.g. 1-5")
                    }
                }
                ToggleRow("Encrypted ClientHello", "Hides the server name of the calls to the WARP API.", settings.ech) {
                    settings = settings.copy(ech = it)
                }
                if (settings.ech) {
                    SettingField("ECH DNS", settings.echDns, { settings = settings.copy(echDns = it) }, placeholder = "udp://1.1.1.1")
                    SettingField("ECH domain", settings.echDomain, { settings = settings.copy(echDomain = it) }, placeholder = "cloudflare-ech.com")
                }
                ChoiceField("Fingerprint", Fingerprint.entries, settings.fingerprint, { it.label }) {
                    settings = settings.copy(fingerprint = it)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (running) {
                        PillButton("Cancel", onClick = { job?.cancel() }, color = Palette.Coral)
                    } else {
                        PillButton("Register keys", filled = true, onClick = {
                            val problem = Keys.problem(settings)
                            if (problem != null) {
                                outcome = problem
                            } else {
                                KeysStore.save(context, settings)
                                running = true
                                outcome = "Registering. This can take a few minutes."
                                lastLine = ""
                                job = scope.launch {
                                    try {
                                        val done = Keys.register(context, settings) { line -> lastLine = line.take(140) }
                                        outcome = if (done) {
                                            "Registration completed. New keys are in place."
                                        } else {
                                            "WARP key registration failed. No new keys were installed; existing keys were preserved. Check the last core message and WARP API reachability."
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        outcome = "WARP key registration failed: ${error.message ?: error.javaClass.simpleName}"
                                    } finally {
                                        running = false
                                        refresh()
                                    }
                                }
                            }
                        })
                        PillButton("Delete keys", color = Palette.Coral, enabled = status.isNotEmpty(), onClick = {
                            scope.launch {
                                Keys.clear(context)
                                outcome = "The keys were deleted; the core registers new ones when it needs them."
                                refresh()
                            }
                        })
                    }
                }
                if (running && lastLine.isNotEmpty()) Hint(lastLine)
                if (!running && outcome.contains("failed", ignoreCase = true) && lastLine.isNotEmpty()) {
                    Hint("Last core message: $lastLine", Palette.TextMuted)
                }
                if (outcome.isNotEmpty()) {
                    val success = outcome.startsWith("Registration completed")
                    Hint(outcome, if (success) Palette.Green else Palette.Coral)
                }
            }
        }
    }
}
