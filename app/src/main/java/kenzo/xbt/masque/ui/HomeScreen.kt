package kenzo.xbt.masque.ui

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kenzo.xbt.masque.R
import kenzo.xbt.masque.core.ExitInfo
import kenzo.xbt.masque.core.Phase
import kenzo.xbt.masque.core.VpnState
import kenzo.xbt.masque.data.ConfigRepository
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val LegacyBackground = Color(0xFF0A0C1B)
private val LegacyMagenta = Color(0xFFD62B9A)
private val LegacyBlue = Color(0xFF1E7FD6)
private val LegacyOrange = Color(0xFFFF8A1F)
private val LegacyViolet = Color(0xFF3B3FB0)
private val LegacyTeal = Color(0xFF12C2B8)
private val LegacyGreen = Color(0xFF3DDC97)
private val LegacyCoral = Color(0xFFEF5A5F)
private val LegacyText = Color(0xFFF4F5FB)
private val LegacyMuted = Color(0xFF9EA3BD)
private val LegacyStroke = Color(0x29FFFFFF)
private val LegacyGlass = Color(0x14FFFFFF)
private val LegacyGlassStrong = Color(0x24FFFFFF)

@Composable
fun HomeScreen(
    onOpenMenu: () -> Unit,
    onToggle: () -> Unit,
) {
    val phase by VpnState.phase.collectAsState()
    val detail by VpnState.detail.collectAsState()
    val since by VpnState.connectedSince.collectAsState()
    val configs by ConfigRepository.configs.collectAsState()
    val activeId by ConfigRepository.activeId.collectAsState()
    val exit by VpnState.exit.collectAsState()
    val gateway by VpnState.gateway.collectAsState()
    val sessionConfig by VpnState.sessionConfig.collectAsState()
    val active = configs.firstOrNull { it.id == activeId }
    val sessionIsVisible = phase == Phase.CONNECTING || phase == Phase.CONNECTED ||
        phase == Phase.RECONNECTING || phase == Phase.ERROR
    val currentSession = sessionConfig.takeIf { sessionIsVisible }
    val displayedConfigName = currentSession?.name ?: active?.remark.orEmpty()
    val nextConfigName = active?.takeIf { currentSession != null && it.id != currentSession.id }
        ?.remark.orEmpty()

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = LegacyOrange,
            onPrimary = Color(0xFF1A1000),
            primaryContainer = LegacyViolet,
            onPrimaryContainer = LegacyText,
            secondary = LegacyBlue,
            onSecondary = Color.White,
            secondaryContainer = LegacyGlassStrong,
            onSecondaryContainer = LegacyText,
            tertiary = LegacyTeal,
            onTertiary = Color(0xFF00201B),
            background = LegacyBackground,
            onBackground = LegacyText,
            surface = LegacyBackground,
            onSurface = LegacyText,
            surfaceVariant = LegacyGlassStrong,
            onSurfaceVariant = LegacyMuted,
            surfaceContainerLow = LegacyGlass,
            surfaceContainerHigh = LegacyGlassStrong,
            outline = LegacyStroke,
            outlineVariant = LegacyStroke,
            error = LegacyCoral,
            onError = Color.White,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            LegacyAuroraBackground(phase)
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Header(onOpenMenu)
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val containerWidth = maxWidth
                    val containerHeight = maxHeight
                    val landscape = containerWidth > containerHeight
                    if (landscape) {
                        Row(
                            Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            PowerButton(phase, onToggle, buttonSize = minOf(190.dp, containerHeight * 0.72f, containerWidth * 0.38f))
                            Spacer(Modifier.size(24.dp))
                            StatusBlock(
                                phase = phase, detail = detail, since = since,
                                foreign = currentSession?.foreign ?: (active?.exitRule != null),
                                foreignOnly = currentSession?.foreignOnly ?: (active?.foreignOnly == true),
                                psiphon = currentSession?.psiphon ?: (active?.psiphon == true),
                                tor = currentSession?.tor ?: (active?.tor == true),
                                configName = displayedConfigName, nextConfigName = nextConfigName,
                                gateway = gateway, exit = exit, onCancel = onToggle,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.weight(1f))
                            PowerButton(phase, onToggle, buttonSize = minOf(236.dp, containerWidth * 0.72f, containerHeight * 0.42f))
                            Spacer(Modifier.height(20.dp))
                            StatusBlock(
                                phase = phase, detail = detail, since = since,
                                foreign = currentSession?.foreign ?: (active?.exitRule != null),
                                foreignOnly = currentSession?.foreignOnly ?: (active?.foreignOnly == true),
                                psiphon = currentSession?.psiphon ?: (active?.psiphon == true),
                                tor = currentSession?.tor ?: (active?.tor == true),
                                configName = displayedConfigName, nextConfigName = nextConfigName,
                                gateway = gateway, exit = exit, onCancel = onToggle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.weight(1.2f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacyAuroraBackground(phase: Phase) {
    val t = if (phase == Phase.CONNECTING || phase == Phase.RECONNECTING) {
        val transition = rememberInfiniteTransition(label = "aurora")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart),
            label = "aurora-phase",
        )
        value
    } else {
        0f
    }
    val connected = phase == Phase.CONNECTED
    val colors = if (connected) {
        listOf(LegacyTeal, LegacyBlue, LegacyGreen, LegacyViolet)
    } else {
        listOf(LegacyMagenta, LegacyBlue, LegacyOrange, LegacyViolet)
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(LegacyBackground)
        val w = size.width
        val h = size.height
        val radius = maxOf(w, h) * 0.62f
        val anchors = listOf(
            Offset(0.15f, 0.12f),
            Offset(0.95f, 0.30f),
            Offset(0.20f, 0.92f),
            Offset(0.88f, 0.98f),
        )
        anchors.forEachIndexed { index, anchor ->
            val shift = t + index * 1.7f
            val center = Offset(
                w * (anchor.x + 0.09f * sin(shift.toDouble()).toFloat()),
                h * (anchor.y + 0.07f * cos((shift * 0.8f).toDouble()).toFloat()),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors[index].copy(alpha = 0.42f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

@Composable
private fun Header(onOpenMenu: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onOpenMenu, description = "Open menu") { MenuIcon() }
        Spacer(Modifier.size(14.dp))
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Spacer(Modifier.size(12.dp))
        Column {
            Text("MASQUE", color = LegacyText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Text("One tap. Open gateway.", color = LegacyMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PowerButton(phase: Phase, onToggle: () -> Unit, modifier: Modifier = Modifier, buttonSize: Dp = 236.dp) {
    val searching = phase == Phase.CONNECTING || phase == Phase.RECONNECTING
    val spin = if (searching) {
        val transition = rememberInfiniteTransition(label = "power-spin")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
            label = "spin",
        )
        value
    } else {
        0f
    }
    val pulse = if (phase == Phase.CONNECTED) {
        val transition = rememberInfiniteTransition(label = "power-pulse")
        val value by transition.animateFloat(
            initialValue = 0.82f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
            label = "pulse",
        )
        value
    } else {
        1f
    }
    val label = when (phase) {
        Phase.IDLE, Phase.ERROR -> "Connect"
        Phase.CONNECTING, Phase.RECONNECTING -> "Cancel connecting"
        Phase.CONNECTED -> "Disconnect"
    }
    val glyphColor = when (phase) {
        Phase.CONNECTED -> LegacyGreen
        Phase.CONNECTING, Phase.RECONNECTING -> LegacyOrange
        else -> LegacyText
    }
    Box(
        modifier
            .size(buttonSize)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val ringWidth = 7.dp.toPx()
            val ringRadius = size.minDimension / 2 - ringWidth * 1.6f

            if (phase == Phase.CONNECTED) {
                val halo = size.minDimension / 2
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(LegacyGreen.copy(alpha = 0.40f * pulse), Color.Transparent),
                        center = center,
                        radius = halo,
                    ),
                    radius = halo,
                    center = center,
                )
            }

            val ringColors = when (phase) {
                Phase.CONNECTED -> listOf(LegacyGreen, LegacyTeal, LegacyBlue, LegacyGreen)
                Phase.CONNECTING, Phase.RECONNECTING -> listOf(LegacyMagenta, LegacyBlue, LegacyTeal, LegacyOrange, LegacyMagenta)
                else -> listOf(LegacyStroke, LegacyGlassStrong, LegacyStroke)
            }
            rotate(if (searching) spin else 0f, center) {
                drawArc(
                    brush = Brush.sweepGradient(ringColors, center),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2, ringRadius * 2),
                    style = Stroke(ringWidth, cap = StrokeCap.Round),
                )
            }

            val discRadius = ringRadius - ringWidth * 1.8f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF232849), Color(0xFF11142B)),
                    center = center,
                    radius = discRadius,
                ),
                radius = discRadius,
                center = center,
            )
        }
        PowerGlyph(color = glyphColor, glyphSize = 78.dp)
    }
}

@Composable
private fun StatusBlock(
    phase: Phase,
    detail: String,
    since: Long,
    foreign: Boolean,
    foreignOnly: Boolean,
    psiphon: Boolean,
    tor: Boolean,
    configName: String,
    nextConfigName: String,
    gateway: String,
    exit: ExitInfo,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(phase, since) {
        while ((phase == Phase.CONNECTED || phase == Phase.RECONNECTING) && since > 0) {
            elapsed = SystemClock.elapsedRealtime() - since
            delay(1000)
        }
    }
    val searching = phase == Phase.CONNECTING || phase == Phase.RECONNECTING
    val target = if (foreignOnly) "a foreign IP" else "an allowed exit"
    val title = when (phase) {
        Phase.IDLE -> "Tap to connect"
        Phase.CONNECTING -> when {
            tor -> "Connecting to AeTOR"
            psiphon -> "Connecting to AePhon"
            else -> "Connecting to Aether"
        }
        Phase.RECONNECTING -> "Searching for $target…"
        Phase.CONNECTED -> "Connected"
        Phase.ERROR -> "Connection failed"
    }
    val titleColor = when (phase) {
        Phase.CONNECTED -> LegacyGreen
        Phase.ERROR -> LegacyCoral
        else -> LegacyText
    }
    val note = when {
        phase == Phase.CONNECTED -> listOfNotNull(
            exit.accepted.takeIf { it.isNotEmpty() }?.let { "Exit country: $it" },
            gateway.takeIf { it.isNotEmpty() }?.let { "Gateway $it" },
        ).joinToString("\n")
        searching && foreign && exit.rejected > 0 ->
            "Refused ${exit.rejected} exit${if (exit.rejected == 1) "" else "s"} in ${exit.lastRejected} so far"
        phase == Phase.CONNECTING || phase == Phase.ERROR -> detail
        else -> ""
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = titleColor, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = CodeFontFamily, textAlign = TextAlign.Center)
        if (configName.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(configName, color = LegacyMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (nextConfigName.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                "Selected for next connection: $nextConfigName",
                color = LegacyOrange,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (phase == Phase.CONNECTED || phase == Phase.RECONNECTING) {
            Text(formatElapsed(elapsed), color = LegacyMuted, fontSize = 16.sp, fontFamily = CodeFontFamily, letterSpacing = 2.sp)
        }
        if (note.isNotBlank()) {
            Text(
                note,
                color = LegacyMuted,
                fontSize = 12.sp,
                fontFamily = CodeFontFamily,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
        }
        if (searching) {
            Spacer(Modifier.height(14.dp))
            PillButton("Cancel", onClick = onCancel, color = LegacyCoral)
        }
    }
}

private fun formatElapsed(millis: Long): String {
    val total = millis / 1000
    return String.format(Locale.US, "%02d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
}
