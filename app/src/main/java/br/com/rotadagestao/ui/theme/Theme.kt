package br.com.rotadagestao.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.rotadagestao.data.ThemeMode

object Brand {
    val Navy950 = Color(0xFF02091E)
    val Navy900 = Color(0xFF061331)
    val Navy850 = Color(0xFF0A1B42)
    val Navy800 = Color(0xFF102552)
    val BlueMetal = Color(0xFF2A5DA8)
    val Electric = Color(0xFF1E9BFF)
    val ElectricSoft = Color(0xFF6CC0FF)
    val Graphite = Color(0xFF4A4F57)
    val Silver = Color(0xFFC9D1DB)
    val White = Color(0xFFF5F7FA)
    val Positive = Color(0xFF2ECC71)
    val Negative = Color(0xFFFF5A5F)
    val Warning = Color(0xFFFFB547)

    /** Cores das categorias nos gráficos. */
    val chart = listOf(Color(0xFF1E9BFF), Color(0xFFFFB547), Color(0xFFFF5A5F), Color(0xFF9B7CFF), Color(0xFF8FA6C8), Color(0xFF2ECC71))
}

@Immutable
data class ExtraColors(val positive: Color, val negative: Color, val warning: Color, val cardBorder: Color, val muted: Color)

val LocalExtra = staticCompositionLocalOf {
    ExtraColors(Brand.Positive, Brand.Negative, Brand.Warning, Color(0x332A5DA8), Brand.Silver)
}

private val DarkScheme = darkColorScheme(
    primary = Brand.Electric,
    onPrimary = Color.White,
    primaryContainer = Brand.Navy800,
    onPrimaryContainer = Brand.White,
    secondary = Brand.Silver,
    onSecondary = Brand.Navy950,
    secondaryContainer = Brand.Navy850,
    onSecondaryContainer = Brand.White,
    tertiary = Brand.Positive,
    background = Brand.Navy950,
    onBackground = Brand.White,
    surface = Brand.Navy900,
    onSurface = Brand.White,
    surfaceVariant = Brand.Navy850,
    onSurfaceVariant = Color(0xFFA9B6C8),
    surfaceContainer = Brand.Navy900,
    surfaceContainerHigh = Brand.Navy850,
    surfaceContainerHighest = Brand.Navy800,
    surfaceContainerLow = Brand.Navy900,
    outline = Color(0xFF34466B),
    outlineVariant = Color(0xFF1C2C52),
    error = Brand.Negative,
    onError = Color.White
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0A6FD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E8FF),
    onPrimaryContainer = Color(0xFF02132F),
    secondary = Color(0xFF4A5A73),
    secondaryContainer = Color(0xFFE3E9F2),
    tertiary = Color(0xFF16924A),
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF0A1428),
    surface = Color.White,
    onSurface = Color(0xFF0A1428),
    surfaceVariant = Color(0xFFE8EDF5),
    onSurfaceVariant = Color(0xFF4A5A73),
    outline = Color(0xFFB8C3D4),
    outlineVariant = Color(0xFFDCE3EE),
    error = Color(0xFFD32F2F)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RotaTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val extra = if (dark) {
        ExtraColors(Brand.Positive, Brand.Negative, Brand.Warning, Color(0x402A5DA8), Color(0xFFA9B6C8))
    } else {
        ExtraColors(Color(0xFF16924A), Color(0xFFD32F2F), Color(0xFFB26A00), Color(0xFFDCE3EE), Color(0xFF5B6B84))
    }
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
