package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = SasPrimary,
    onPrimary = Color.White,
    primaryContainer = SasPrimaryLight,
    onPrimaryContainer = SasOnPrimaryContainer,
    secondary = SasCyanAccent,
    onSecondary = Color.White,
    secondaryContainer = SasCyanLight,
    onSecondaryContainer = SasCyanDark,
    tertiary = SasSuccess,
    onTertiary = Color.White,
    tertiaryContainer = SasSuccessLight,
    onTertiaryContainer = Color(0xFF14532D),
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate300,
    outlineVariant = Slate200,
    error = SasError,
    onError = Color.White,
    errorContainer = SasErrorLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF002A54),
    primaryContainer = Color(0xFF003B73),
    onPrimaryContainer = Color(0xFFD6E9FA),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF003554),
    secondaryContainer = Color(0xFF0369A1),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF064E3B),
    background = Slate900,
    onBackground = Slate50,
    surface = Slate800,
    onSurface = Slate50,
    surfaceVariant = Slate700,
    onSurfaceVariant = Slate300,
    outline = Slate600,
    outlineVariant = Slate700,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Composable
fun AbsensiSasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
