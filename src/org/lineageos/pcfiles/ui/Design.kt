package org.lineageos.pcfiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The look shared by the PC apps (Network manager, Task Manager, Diagnostics): tonal accents on rounded
// tiles, pill rows, big rounded dialogs. Copied from their Design.kt, trimmed to what Files draws.

val TILE_SHAPE = RoundedCornerShape(12.dp)
val PILL_SHAPE = RoundedCornerShape(percent = 50)
val MENU_SHAPE = RoundedCornerShape(16.dp)
val DIALOG_SHAPE = RoundedCornerShape(28.dp)

/** The tonal role an icon tile is drawn with. */
enum class Accent { PRIMARY, SECONDARY, TERTIARY, ERROR, NEUTRAL }

/** A tonal container, the color drawn on it, and the strong color for lines and bars. */
data class AccentColors(val container: Color, val onContainer: Color, val strong: Color)

private val ACCENT_COLORS: Map<Accent, (ColorScheme) -> AccentColors> = mapOf(
    Accent.PRIMARY to { AccentColors(it.primaryContainer, it.onPrimaryContainer, it.primary) },
    Accent.SECONDARY to { AccentColors(it.secondaryContainer, it.onSecondaryContainer, it.secondary) },
    Accent.TERTIARY to { AccentColors(it.tertiaryContainer, it.onTertiaryContainer, it.tertiary) },
    Accent.ERROR to { AccentColors(it.errorContainer, it.onErrorContainer, it.error) },
    Accent.NEUTRAL to { AccentColors(it.surfaceContainerHighest, it.onSurfaceVariant, it.outline) },
)

@Composable
fun Accent.colors(): AccentColors = ACCENT_COLORS.getValue(this)(MaterialTheme.colorScheme)

/** An icon on a tonal rounded square. */
@Composable
fun IconTile(icon: ImageVector, accent: Accent = Accent.PRIMARY, size: Dp = 40.dp, shape: Shape = TILE_SHAPE) {
    val colors = accent.colors()
    Box(Modifier.size(size).clip(shape).background(colors.container), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = colors.onContainer, modifier = Modifier.size(size * 0.55f))
    }
}

/** Every dialog of the app: a big rounded sheet with a tonal icon over the title. */
@Composable
fun DialogFrame(
    onDismissRequest: () -> Unit,
    icon: ImageVector,
    accent: Accent = Accent.PRIMARY,
    title: @Composable () -> Unit,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = DIALOG_SHAPE,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = { IconTile(icon, accent, size = 48.dp, shape = RoundedCornerShape(16.dp)) },
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}
