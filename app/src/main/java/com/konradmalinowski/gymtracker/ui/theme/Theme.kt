package com.konradmalinowski.gymtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.data.settings.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFFC4124A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF3F0016),
    inversePrimary = Color(0xFFFF7A9F),
    secondary = Color(0xFF4A5362),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE2EB),
    onSecondaryContainer = Color(0xFF1B212B),
    tertiary = Color(0xFF1B7F4B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD8F0E2),
    onTertiaryContainer = Color(0xFF0F5C34),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF16181D),
    surface = Color(0xFFF7F8FA),
    onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFE2E6EC),
    onSurfaceVariant = Color(0xFF4A5362),
    surfaceTint = Color(0xFF4A5362),
    inverseSurface = Color(0xFF2A2E36),
    inverseOnSurface = Color(0xFFF0F2F5),
    outline = Color(0xFF666F7D),
    outlineVariant = Color(0xFFD5DAE2),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDADFE7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F2F5),
    surfaceContainer = Color(0xFFEDEFF3),
    surfaceContainerHigh = Color(0xFFE9ECF1),
    surfaceContainerHighest = Color(0xFFE2E6EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7A9F),
    onPrimary = Color(0xFF4A0019),
    primaryContainer = Color(0xFF6B1230),
    onPrimaryContainer = Color(0xFFFFD9E0),
    inversePrimary = Color(0xFFC4124A),
    secondary = Color(0xFFB9C2D1),
    onSecondary = Color(0xFF232A35),
    secondaryContainer = Color(0xFF39414E),
    onSecondaryContainer = Color(0xFFDDE4F0),
    tertiary = Color(0xFF5FD597),
    onTertiary = Color(0xFF00391D),
    tertiaryContainer = Color(0xFF173527),
    onTertiaryContainer = Color(0xFFA9EBC6),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF121418),
    onBackground = Color(0xFFE9ECF1),
    surface = Color(0xFF121418),
    onSurface = Color(0xFFE9ECF1),
    surfaceVariant = Color(0xFF30363F),
    onSurfaceVariant = Color(0xFFAEB6C3),
    surfaceTint = Color(0xFFAEB6C3),
    inverseSurface = Color(0xFFE2E6EC),
    inverseOnSurface = Color(0xFF1F2329),
    outline = Color(0xFF8C95A3),
    outlineVariant = Color(0xFF30363F),
    surfaceBright = Color(0xFF383E48),
    surfaceDim = Color(0xFF121418),
    surfaceContainerLowest = Color(0xFF0D0F12),
    surfaceContainerLow = Color(0xFF191C21),
    surfaceContainer = Color(0xFF1C2025),
    surfaceContainerHigh = Color(0xFF272C33),
    surfaceContainerHighest = Color(0xFF30363F),
)

private val condensed = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
)

private fun numeral(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = condensed,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.12f).sp,
    fontFeatureSettings = "tnum",
)

/** Condensed tabular figures: the digits line up in columns and stay readable from a rack away. */
object Numerals {
    val hero = numeral(56, FontWeight.Bold)
    val large = numeral(32, FontWeight.Bold)
    val medium = numeral(22, FontWeight.Bold)
    val body = numeral(18, FontWeight.Medium)
    val small = numeral(15, FontWeight.Medium)
}

/** Colours Material has no role for. */
@Immutable
data class GymColors(val record: Color, val recordContainer: Color, val series: List<Color>)

private val LightGym = GymColors(
    record = Color(0xFF8A5A00),
    recordContainer = Color(0xFFFBEBC8),
    series = listOf(Color(0xFFF3C3CF), Color(0xFFE58AA2), Color(0xFFD44A72), Color(0xFFA30D3C)),
)
private val DarkGym = GymColors(
    record = Color(0xFFF2C14E),
    recordContainer = Color(0xFF3A2E10),
    series = listOf(Color(0xFF5A2437), Color(0xFF93405C), Color(0xFFCF5F82), Color(0xFFFF9DB7)),
)

private val LocalGymColors = staticCompositionLocalOf { LightGym }
val LocalSettings = staticCompositionLocalOf { Settings() }

val MaterialTheme.gym: GymColors @Composable get() = LocalGymColors.current

private val base = Typography()
private val GymTypography = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
)

private val GymShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun Settings.isDark() = when (theme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GymTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = settings.isDark()
    CompositionLocalProvider(LocalSettings provides settings, LocalGymColors provides if (dark) DarkGym else LightGym) {
        MaterialTheme(if (dark) DarkColors else LightColors, shapes = GymShapes, typography = GymTypography, content = content)
    }
}
