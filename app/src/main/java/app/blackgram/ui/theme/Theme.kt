package app.blackgram.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// FaceGram's classic Telegram 3.x visual language, adapted to NeroGram branding.
val BgObsidian = Color(0xFF0B0E12)
val BgSurface = Color(0xFF151A21)
val BgElevated = Color(0xFF202833)
val BgHairline = Color(0xFF2A3440)
val GoldPrimary = Color(0xFF527DA3)
val GoldMuted = Color(0xFF2B5278)
val EmeraldOk = Color(0xFF2EBD85)
val CrimsonErr = Color(0xFFE5484D)
val TextPrimary = Color(0xFF212121)
val TextSecondary = Color(0xFF8F8F8F)

private val FaceGramDarkColors = darkColorScheme(
    primary = Color(0xFF6C9BC1), onPrimary = Color.White,
    secondary = Color(0xFF9BC3E4), onSecondary = BgObsidian,
    primaryContainer = Color(0xFF24435E), onPrimaryContainer = Color(0xFFE0F0FF),
    background = BgObsidian, onBackground = Color(0xFFF4F6F8),
    surface = BgSurface, onSurface = Color(0xFFF4F6F8),
    surfaceVariant = BgElevated, onSurfaceVariant = Color(0xFFB0BAC5),
    outline = BgHairline, error = CrimsonErr,
)

private val FaceGramLightColors = lightColorScheme(
    primary = Color(0xFF527DA3), onPrimary = Color.White,
    secondary = Color(0xFF4D83B3), onSecondary = Color.White,
    primaryContainer = Color(0xFFDCEAF5), onPrimaryContainer = Color(0xFF23415B),
    background = Color(0xFFF1F1F1), onBackground = Color(0xFF212121),
    surface = Color.White, onSurface = Color(0xFF212121),
    surfaceVariant = Color(0xFFF5F5F5), onSurfaceVariant = Color(0xFF8F8F8F),
    outline = Color(0xFFE5E5E5), error = Color(0xFFBA1A1A),
)

@Composable
fun BlackgramTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) FaceGramDarkColors else FaceGramLightColors,
        content = content,
    )
}
