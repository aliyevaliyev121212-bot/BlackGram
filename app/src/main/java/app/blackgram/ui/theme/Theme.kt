package app.blackgram.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgObsidian = Color(0xFF0A0A0D)
val BgSurface = Color(0xFF141418)
val BgElevated = Color(0xFF1D1D24)
val BgHairline = Color(0xFF282832)
val GoldPrimary = Color(0xFFD4AF37)
val GoldMuted = Color(0xFF8C7220)
val EmeraldOk = Color(0xFF2EBD85)
val CrimsonErr = Color(0xFFE5484D)
val TextPrimary = Color(0xFFF4F4F6)
val TextSecondary = Color(0xFF9C9CA8)

private val BlackgramColors = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = BgObsidian,
    secondary = GoldMuted,
    onSecondary = TextPrimary,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgElevated,
    onSurfaceVariant = TextSecondary,
    outline = BgHairline,
    error = CrimsonErr,
)

@Composable
fun BlackgramTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BlackgramColors, content = content)
}
