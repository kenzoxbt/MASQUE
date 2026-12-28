package kenzo.xbt.masque.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kenzo.xbt.masque.BuildConfig
import kenzo.xbt.masque.R
import kenzo.xbt.masque.core.UpdateChecker
import kotlinx.coroutines.launch

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    ScreenFrame("About", onBack) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = null,
                modifier = Modifier.size(112.dp).clip(RoundedCornerShape(28.dp)),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MASQUE", color = Palette.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                Text("Version " + BuildConfig.VERSION_NAME, color = Palette.TextMuted, fontSize = 13.sp)
                Text("❰❰❰ KΞNZO ❱❱❱", color = Palette.TextMuted, fontSize = 13.sp)
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "MASQUE is an Android VPN client built on the Aether core. It connects with one tap and lets you configure the protocol, gateway, SNI, scan mode, fingerprint, routing, and optional exits.",
                        color = Palette.TextMuted,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kenzoxbt/MASQUE")),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("MASQUE on GitHub")
                    }
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/patterniha/Aether")),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Aether project")
                    }
                    Button(
                        onClick = {
                            checkingUpdate = true
                            updateStatus = null
                            scope.launch {
                                val update = UpdateChecker.check()
                                checkingUpdate = false
                                if (update == null) {
                                    updateStatus = "MASQUE is up to date."
                                } else {
                                    updateStatus = "MASQUE ${update.version} is available."
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl)),
                                    )
                                }
                            }
                        },
                        enabled = !checkingUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (checkingUpdate) "Checking for updates…" else "Check for updates")
                    }
                    updateStatus?.let { status ->
                        Text(status, color = Palette.TextMuted, fontSize = 13.sp)
                    }
                }
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Background operation", color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "For the most reliable background operation, open Android app settings and set MASQUE battery usage to Unrestricted. Battery restrictions vary by device manufacturer.",
                        color = Palette.TextMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Button(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:" + context.packageName)
                            }
                            context.startActivity(intent)
                        },
                    ) {
                        Text("Open app battery settings")
                    }
                }
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Open-source components", color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "The tunnel uses the Aether core (AGPL-3.0), Psiphon Tunnel Core (GPL-3.0), Lyrebird pluggable transports, Xray/AndroidLibXrayLite, and hev-socks5-tunnel (MIT). MASQUE is free software under the AGPL-3.0 and is not an official product of those projects.",
                        color = Palette.TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
