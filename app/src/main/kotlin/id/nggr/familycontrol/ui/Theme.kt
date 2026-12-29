package id.nggr.familycontrol.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B57C4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FB),
    onPrimaryContainer = Color(0xFF14305C),
    secondaryContainer = Color(0xFFDCE7FB),
    onSecondaryContainer = Color(0xFF14305C),
    tertiaryContainer = Color(0xFFFCEFC9),
    onTertiaryContainer = Color(0xFF4A3800),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF14233B),
    surface = Color(0xFFF3F6FA),
    onSurface = Color(0xFF14233B),
    onSurfaceVariant = Color(0xFF4C5B73),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceVariant = Color(0xFFE4EAF2),
    outline = Color(0xFF74839A),
    outlineVariant = Color(0xFFD5DDE8),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DC0FF),
    onPrimary = Color(0xFF0B2A5B),
    primaryContainer = Color(0xFF1F3F75),
    onPrimaryContainer = Color(0xFFDCE7FB),
    secondaryContainer = Color(0xFF1F3F75),
    onSecondaryContainer = Color(0xFFDCE7FB),
    tertiaryContainer = Color(0xFF4A3B0C),
    onTertiaryContainer = Color(0xFFFCEFC9),
    background = Color(0xFF0D1626),
    onBackground = Color(0xFFE6ECF5),
    surface = Color(0xFF0D1626),
    onSurface = Color(0xFFE6ECF5),
    onSurfaceVariant = Color(0xFFABB9CE),
    surfaceContainerLow = Color(0xFF162338),
    surfaceContainer = Color(0xFF162338),
    surfaceContainerHigh = Color(0xFF1B2A42),
    surfaceVariant = Color(0xFF26364F),
    outline = Color(0xFF8594AB),
    outlineVariant = Color(0xFF2C3C56),
    error = Color(0xFFFFB4AB),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun FamilyGuardTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
