package kenzo.xbt.masque.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import kenzo.xbt.masque.R
import kenzo.xbt.masque.core.AppUpdate
import kenzo.xbt.masque.core.UpdateChecker
import kenzo.xbt.masque.core.UpdateInstaller
import kenzo.xbt.masque.core.Phase
import kenzo.xbt.masque.core.VpnState
import kenzo.xbt.masque.core.isRunning
import kenzo.xbt.masque.service.MasqueVpnService
import kotlinx.coroutines.launch

private const val HOME = "home"
private const val CONFIGS = "configs"
private const val SPLIT_TUNNELING = "split-tunneling"
private const val ABOUT = "about"
private const val KEYS = "keys"
private const val EDITOR_PREFIX = "editor:"
private const val NEW_CONFIG = "new"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MasqueTheme { MasqueApp() } }
    }
}

@Composable
private fun MasqueApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val phase by VpnState.phase.collectAsState()
    var route by rememberSaveable { mutableStateOf(HOME) }
    var availableUpdate by androidx.compose.runtime.remember { mutableStateOf<AppUpdate?>(null) }

    LaunchedEffect(Unit) {
        availableUpdate = UpdateChecker.check()
    }

    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) MasqueVpnService.start(context)
    }
    val launchVpn: () -> Unit = {
        try {
            val intent = VpnService.prepare(context)
            if (intent == null) MasqueVpnService.start(context) else vpnPermission.launch(intent)
        } catch (e: Exception) {
            // Never fail silently: a dead-looking power button is worse than an error.
            VpnState.update(Phase.ERROR, e.message ?: "Could not start the VPN service")
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The connection works without the notification, so it goes on whatever the answer was.
        launchVpn()
    }
    val toggle: () -> Unit = {
        if (phase.isRunning) {
            VpnState.update(Phase.IDLE, "")
            MasqueVpnService.stop(context)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchVpn()
        }
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = route != HOME && !drawer.isOpen) {
        route = when {
            route.startsWith(EDITOR_PREFIX) -> CONFIGS
            route == SPLIT_TUNNELING || route == KEYS || route == ABOUT || route == CONFIGS -> HOME
            else -> HOME
        }
    }

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text(stringResource(R.string.update_available)) },
            text = { Text(stringResource(R.string.update_available_body, update.version)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { UpdateInstaller.downloadAndInstall(context, update) }
                        availableUpdate = null
                    },
                ) { Text(stringResource(R.string.download)) }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) { Text(stringResource(R.string.later)) }
            },
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        ModalNavigationDrawer(
            drawerState = drawer,
            gesturesEnabled = route == HOME,
            drawerContent = {
                MenuSheet(
                    onProtocolSettings = { route = CONFIGS; scope.launch { drawer.close() } },
                    onSplitTunneling = { route = SPLIT_TUNNELING; scope.launch { drawer.close() } },
                    onKeys = { route = KEYS; scope.launch { drawer.close() } },
                    onAbout = { route = ABOUT; scope.launch { drawer.close() } },
                )
            },
            scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        ) {
            when {
                route == HOME -> HomeScreen(
                    onOpenMenu = { scope.launch { drawer.open() } },
                    onToggle = toggle,
                )
                route == CONFIGS -> ConfigsScreen(
                    context = context,
                    onBack = { route = HOME },
                    onEdit = { id -> route = EDITOR_PREFIX + (id ?: NEW_CONFIG) },
                )
                route == SPLIT_TUNNELING -> SplitTunnelingScreen()
                route == KEYS -> KeysScreen(onBack = { route = HOME })
                route == ABOUT -> AboutScreen(onBack = { route = HOME })
                route.startsWith(EDITOR_PREFIX) -> EditorScreen(
                    configId = route.removePrefix(EDITOR_PREFIX).takeIf { it != NEW_CONFIG },
                    onDone = { route = CONFIGS },
                )
            }
        }
    }
}

@Composable
private fun MenuSheet(
    onProtocolSettings: () -> Unit,
    onSplitTunneling: () -> Unit,
    onKeys: () -> Unit,
    onAbout: () -> Unit,
) {
    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 26.dp)) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text("MASQUE", style = MaterialTheme.typography.headlineSmall)
        }
        val colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            unselectedContainerColor = Color.Transparent,
            selectedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NavigationDrawerItem(
            label = { Text(stringResource(R.string.protocol_settings), style = MaterialTheme.typography.labelLarge) },
            selected = false,
            onClick = onProtocolSettings,
            colors = colors,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text(stringResource(R.string.split_tunneling), style = MaterialTheme.typography.labelLarge) },
            selected = false,
            onClick = onSplitTunneling,
            colors = colors,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text(stringResource(R.string.warp_keys), style = MaterialTheme.typography.labelLarge) },
            selected = false,
            onClick = onKeys,
            colors = colors,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text(stringResource(R.string.about), style = MaterialTheme.typography.labelLarge) },
            selected = false,
            onClick = onAbout,
            colors = colors,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}
