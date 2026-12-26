package my.edu.um.floodwatch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FloodWatchLightColorScheme = lightColorScheme(
    primary = UmNavyPrimary,
    onPrimary = Color.White,
    primaryContainer = UmNavyContainer,
    onPrimaryContainer = UmNavyDark,
    secondary = UmBlueAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF92400E),
    onTertiary = Color.White,
    tertiaryContainer = CautionAmberBg,
    onTertiaryContainer = CautionAmberText,
    error = UnsafeRedBorder,
    onError = Color.White,
    errorContainer = UnsafeRedBg,
    onErrorContainer = UnsafeRedText,
    background = EmergencyBgLight,
    onBackground = EmergencyTextPrimary,
    surface = EmergencyCardLight,
    onSurface = EmergencyTextPrimary,
    surfaceVariant = Color(0xFFE8EEF6),
    onSurfaceVariant = EmergencyTextSecondary,
    outline = Color(0xFF94A3B8)
)

@Composable
fun UMFloodWatchTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FloodWatchLightColorScheme,
        typography = EmergencyTypography,
        content = content
    )
}
