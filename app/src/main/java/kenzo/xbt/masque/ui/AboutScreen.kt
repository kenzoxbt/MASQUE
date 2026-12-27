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

private val FEATURES = listOf(
    "MASQUE (HTTP/3 & HTTP/2), with optional TLS ClientHello fragmentation on HTTP/2",
    "WireGuard support",
    "WireGuard over MASQUE (--gool), a WireGuard tunnel inside a MASQUE one for a different exit address",
    "Nested WireGuard mode (--gool-classic), with both hops discovered by the scan or given by hand",
    "Nested MASQUE mode (--mim), a MASQUE tunnel inside another one for a different exit address",
    "Traffic obfuscation",
    "Psiphon Exit, routing device traffic through Psiphon after the Aether tunnel",
    "Routing rules by domain, address, or port",
    "Upstream proxy support",
    "Optional Tor exit",
    "Network-aware automatic recovery after Wi-Fi/mobile-data changes and temporary internet loss",
    "Local SOCKS5 proxy",
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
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
                    Text("Aether", color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "A censorship circumvention client designed for heavily restricted networks. It discovers reachable routes, establishes an encrypted tunnel, and exposes a local SOCKS5 proxy.",
                        color = Palette.TextMuted,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Text(
                        "It is built for environments where Deep Packet Inspection (DPI), protocol fingerprinting, UDP throttling, and endpoint blocking are common.",
                        color = Palette.TextMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Text("Features", color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Automatic endpoint discovery with data-plane validation, so a gateway is trusted only after it carries traffic.",
                        color = Palette.TextMuted,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    FEATURES.forEach { feature ->
                        Row {
                            Text("•", color = Palette.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, end = 8.dp))
                            Text(feature, color = Palette.TextMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
                        }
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
