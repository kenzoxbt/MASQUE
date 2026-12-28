package kenzo.xbt.masque.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kenzo.xbt.masque.R
import androidx.compose.ui.unit.dp

/**
 * Material You color roles used by connection indicators and shared labels.
 * Components use MaterialTheme.colorScheme directly wherever possible.
 */
object Palette {
    val Background: Color
        @Composable get() = MaterialTheme.colorScheme.background
    val BackgroundTop: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val Glass: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
    val GlassStrong: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val GlassTint: Color
        @Composable get() = MaterialTheme.colorScheme.secondaryContainer
    val GlassEdge: Color
        @Composable get() = MaterialTheme.colorScheme.outline
    val Drawer: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
    val Stroke: Color
        @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val TextPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onSurface
    val TextMuted: Color
        @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val Orange: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    val Magenta: Color
        @Composable get() = MaterialTheme.colorScheme.tertiary
    val Violet: Color
        @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val Blue: Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    val Teal: Color
        @Composable get() = MaterialTheme.colorScheme.tertiary
    val Coral: Color
        @Composable get() = MaterialTheme.colorScheme.error
    val Green: Color
        @Composable get() = MaterialTheme.colorScheme.tertiary
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB77A),
    onPrimary = Color(0xFF3B2000),
    primaryContainer = Color(0xFF633B12),
    onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFFB8C7E0),
    onSecondary = Color(0xFF233143),
    secondaryContainer = Color(0xFF394961),
    onSecondaryContainer = Color(0xFFD8E3F8),
    tertiary = Color(0xFF9ADBC9),
    onTertiary = Color(0xFF00382D),
    tertiaryContainer = Color(0xFF005143),
    onTertiaryContainer = Color(0xFFB6F5E0),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF414650),
    onSurfaceVariant = Color(0xFFC1C6D0),
    outline = Color(0xFF8B909B),
    outlineVariant = Color(0xFF414650),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF8D4E00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCC0),
    onPrimaryContainer = Color(0xFF2D1600),
    secondary = Color(0xFF4E6078),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E4FC),
    onSecondaryContainer = Color(0xFF0F1D31),
    tertiary = Color(0xFF006B5F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFA3F2E2),
    onTertiaryContainer = Color(0xFF00201B),
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1B1B20),
    surface = Color(0xFFFAF8F5),
    onSurface = Color(0xFF1B1B20),
    surfaceVariant = Color(0xFFE8E3DB),
    onSurfaceVariant = Color(0xFF49454F),
    outline = Color(0xFF79747E),
    outlineVariant = Color(0xFFCAC4D0),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val MasqueShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val VazirmatnFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

val CodeFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
)

private fun typographyWith(fontFamily: FontFamily): Typography {
    val base = Typography()
    fun style(textStyle: TextStyle) = textStyle.copy(fontFamily = fontFamily)
    return Typography(
        displayLarge = style(base.displayLarge),
        displayMedium = style(base.displayMedium),
        displaySmall = style(base.displaySmall),
        headlineLarge = style(base.headlineLarge),
        headlineMedium = style(base.headlineMedium),
        headlineSmall = style(base.headlineSmall),
        titleLarge = style(base.titleLarge),
        titleMedium = style(base.titleMedium),
        titleSmall = style(base.titleSmall),
        bodyLarge = style(base.bodyLarge),
        bodyMedium = style(base.bodyMedium),
        bodySmall = style(base.bodySmall),
        labelLarge = style(base.labelLarge),
        labelMedium = style(base.labelMedium),
        labelSmall = style(base.labelSmall),
    )
}

@Composable
fun MasqueTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isPersian = LocalConfiguration.current.locales[0].language == "fa"
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = if (isPersian) typographyWith(VazirmatnFontFamily) else Typography(),
        shapes = MasqueShapes,
        content = content,
    )
}
