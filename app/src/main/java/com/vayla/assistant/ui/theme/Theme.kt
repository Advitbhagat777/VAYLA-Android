package com.vayla.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vayla.assistant.data.ThemeMode

val VaylaNavyDeep = Color(0xFF050A14)
val VaylaNavySurface = Color(0xFF0C1529)
val VaylaNavyElevated = Color(0xFF13203B)
val VaylaCyan = Color(0xFF00E5FF)
val VaylaBlue = Color(0xFF2563EB)
val VaylaTextLight = Color(0xFFEBF4FF)
val VaylaTextMuted = Color(0xFF94A8C7)

private val DarkColorScheme = darkColorScheme(
    primary = VaylaCyan,
    onPrimary = Color(0xFF021622),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = Color(0xFFB8F5FF),
    secondary = VaylaBlue,
    onSecondary = Color.White,
    background = VaylaNavyDeep,
    onBackground = VaylaTextLight,
    surface = VaylaNavySurface,
    onSurface = VaylaTextLight,
    surfaceVariant = VaylaNavyElevated,
    onSurfaceVariant = VaylaTextMuted,
    outline = Color(0xFF24375A),
    error = Color(0xFFFF6B6B)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F5FF),
    onPrimaryContainer = Color(0xFF062C42),
    secondary = Color(0xFF1D4ED8),
    onSecondary = Color.White,
    background = Color(0xFFF4F8FC),
    onBackground = Color(0xFF0B1528),
    surface = Color.White,
    onSurface = Color(0xFF0B1528),
    surfaceVariant = Color(0xFFE8F0FA),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

private val VaylaTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun VaylaTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
        typography = VaylaTypography,
        content = content
    )
}
