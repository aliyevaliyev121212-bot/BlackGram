package app.blackgram.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// NeroGram: Telegram-inspired blue accent with black and white appearance modes.
val BgObsidian = Color(0xFF0B0E12)
val BgSurface = Color(0xFF151A21)
val BgElevated = Color(0xFF202833)
val BgHairline = Color(0xFF2A3440)
val GoldPrimary = Color(0xFF3390EC)
val GoldMuted = Color(0xFF2B5278)
val EmeraldOk = Color(0xFF2EBD85)
val CrimsonErr = Color(0xFFE5484D)
val TextPrimary = Color(0xFFF4F6F8)
val TextSecondary = Color(0xFF7A8491)

private val NeroDarkColors = darkColorScheme(
    primary = GoldPrimary, onPrimary = Color.White,
    secondary = Color(0xFF70B7FF), onSecondary = BgObsidian,
    primaryContainer = Color(0xFF173B5C), onPrimaryContainer = Color(0xFFD5E9FF),
    background = BgObsidian, onBackground = TextPrimary,
    surface = BgSurface, onSurface = TextPrimary,
    surfaceVariant = BgElevated, onSurfaceVariant = Color(0xFFB0BAC5),
    outline = BgHairline, error = CrimsonErr,
)

private val NeroLightColors = lightColorScheme(
    primary = Color(0xFF2486DF), onPrimary = Color.White,
    secondary = Color(0xFF276CA8), onSecondary = Color.White,
    primaryContainer = Color(0xFFDCEEFF), onPrimaryContainer = Color(0xFF123B61),
    background = Color(0xFFFFFFFF), onBackground = Color(0xFF17212B),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF17212B),
    surfaceVariant = Color(0xFFF1F3F5), onSurfaceVariant = Color(0xFF647180),
    outline = Color(0xFFE0E5EA), error = Color(0xFFBA1A1A),
)

@Composable
fun BlackgramTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) NeroDarkColors else NeroLightColors, content = content)
}
