package com.vera_watt.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = Color.White,
    secondary = SecondaryMint,
    tertiary = TertiaryWarm,
    background = BackgroundLight,
    surface = SurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onBackground = Color(0xFF091411),
    onSurface = Color(0xFF0D221C),
    onSurfaceVariant = Color(0xFF3B594F),
    error = DangerRed
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryGreen,
    onPrimary = Color.White,
    secondary = SecondaryMint,
    tertiary = TertiaryWarm,
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onBackground = Color(0xFFF0FDF4),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFA7F3D0),
    error = DangerRed
)

@Composable
fun VeraWattTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onSurface
        ) {
            content()
        }
    }
}
