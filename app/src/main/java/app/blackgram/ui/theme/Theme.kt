package app.blackgram.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// FaceGram's classic Telegram 3.x visual language, adapted to NeroGram branding.
val BgObsidian = Color(0xFF17212B)
val BgSurface = Color(0xFFFFFFFF)
val BgElevated = Color(0xFFF4F4F5)
val BgHairline = Color(0xFFE5E5E5)
val GoldPrimary = Color(0xFF527DA3)
val GoldMuted = Color(0xFF3F6F98)
val EmeraldOk = Color(0xFF2EBD85)
val CrimsonErr = Color(0xFFE5484D)
val TextPrimary = Color(0xFF212121)
val TextSecondary = Color(0xFF8F8F8F)

private val FaceGramShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(5.dp),
    medium = RoundedCornerShape(7.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

private val FaceGramDarkColors = darkColorScheme(
    primary = Color(0xFF6C9BC1), onPrimary = Color.White,
    secondary = Color(0xFF9BC3E4), onSecondary = BgObsidian,
    primaryContainer = Color(0xFF24435E), onPrimaryContainer = Color(0xFFE0F0FF),
    background = Color(0xFF17212B), onBackground = Color(0xFFF4F6F8),
    surface = Color(0xFF202B36), onSurface = Color(0xFFF4F6F8),
    surfaceVariant = Color(0xFF2B3948), onSurfaceVariant = Color(0xFFB0BAC5),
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
        shapes = FaceGramShapes,
        content = content,
    )
}
