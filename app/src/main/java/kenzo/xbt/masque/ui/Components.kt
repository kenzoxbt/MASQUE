package kenzo.xbt.masque.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A Material 3 protocol label using the active theme's secondary container. */
@Composable
fun ProtocolTag(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** A Material 3 card; it remains clickable when [onClick] is supplied. */
@Composable
fun MaterialCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    val elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

    if (onClick == null) {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
        ) {
            content()
        }
    } else {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
        ) {
            content()
        }
    }
}

/** Filled and outlined Material 3 actions with consistent sizing and shape. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Palette.Orange,
    filled: Boolean = false,
    enabled: Boolean = true,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
) {
    val shape = MaterialTheme.shapes.extraLarge
    if (filled) {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ),
            contentPadding = padding,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = color,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ),
            border = BorderStroke(
                1.dp,
                if (enabled) color.copy(alpha = 0.70f) else MaterialTheme.colorScheme.outlineVariant,
            ),
            contentPadding = padding,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A tonal Material 3 icon button for app navigation. */
@Composable
fun IconButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = description },
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        icon()
    }
}

@Composable
fun MenuIcon(iconSize: Dp = 22.dp) {
    val iconColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(iconSize)) {
        val stroke = 2.2.dp.toPx()
        val gap = size.height / 4f
        for (i in 1..3) {
            val y = gap * i
            drawLine(iconColor, Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
        }
    }
}

@Composable
fun BackIcon(iconSize: Dp = 22.dp) {
    val iconColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(iconSize)) {
        val stroke = 2.2.dp.toPx()
        val width = size.width
        val height = size.height
        drawLine(iconColor, Offset(width * 0.92f, height / 2), Offset(width * 0.08f, height / 2), stroke, StrokeCap.Round)
        drawLine(iconColor, Offset(width * 0.08f, height / 2), Offset(width * 0.46f, height * 0.12f), stroke, StrokeCap.Round)
        drawLine(iconColor, Offset(width * 0.08f, height / 2), Offset(width * 0.46f, height * 0.88f), stroke, StrokeCap.Round)
    }
}

@Composable
fun PowerGlyph(color: Color, glyphSize: Dp) {
    Canvas(Modifier.size(glyphSize)) {
        val stroke = glyphSize.toPx() * 0.09f
        val inset = stroke
        val diameter = size.width - 2 * inset
        drawArc(
            color = color,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(inset, inset + size.height * 0.04f),
            size = Size(diameter, diameter),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(size.width / 2, stroke), Offset(size.width / 2, size.height * 0.48f), stroke, StrokeCap.Round)
    }
}
