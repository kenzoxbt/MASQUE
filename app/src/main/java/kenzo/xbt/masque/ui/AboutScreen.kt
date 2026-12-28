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
import androidx.compose.ui.res.stringResource
import kenzo.xbt.masque.BuildConfig
import kenzo.xbt.masque.R
import kenzo.xbt.masque.core.UpdateChecker
import kenzo.xbt.masque.core.UpdateInstaller
import kotlinx.coroutines.launch

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    val upToDateText = stringResource(R.string.update_up_to_date)
    val updateAvailableFormat = stringResource(R.string.update_version_available, "%1\$s")
    ScreenFrame(stringResource(R.string.about), onBack) {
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
                Text(stringResource(R.string.version_label, BuildConfig.VERSION_NAME), color = Palette.TextMuted, fontSize = 13.sp)
                Text("❰❰❰ KΞNZO ❱❱❱", color = Palette.TextMuted, fontSize = 13.sp)
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.about_description),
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
                        Text(stringResource(R.string.masque_on_github))
                    }
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/patterniha/Aether")),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.aether_project))
                    }
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/ReleasebyKENZO")),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Telegram channel")
                    }
                    Button(
                        onClick = {
                            checkingUpdate = true
                            updateStatus = null
                            scope.launch {
                                val update = UpdateChecker.check()
                                checkingUpdate = false
                                if (update == null) {
                                    updateStatus = upToDateText
                                } else {
                                    updateStatus = updateAvailableFormat.replace("%1\$s", update.version)
                                    UpdateInstaller.downloadAndInstall(context, update)
                                }
                            }
                        },
                        enabled = !checkingUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (checkingUpdate) stringResource(R.string.checking_updates) else stringResource(R.string.check_updates))
                    }
                    updateStatus?.let { status ->
                        Text(status, color = Palette.TextMuted, fontSize = 13.sp)
                    }
                }
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.background_operation), color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.about_battery_hint),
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
                        Text(stringResource(R.string.open_battery_settings))
                    }
                }
            }
            MaterialCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.open_source_components), color = Palette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.about_oss),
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
