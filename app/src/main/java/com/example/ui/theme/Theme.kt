package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = SonyOrange,
    onPrimary = TextPrimary,
    primaryContainer = SonyOrangeDark,
    onPrimaryContainer = TextPrimary,
    secondary = PeakingCyan,
    onSecondary = CameraBgDark,
    background = CameraBgDark,
    onBackground = TextPrimary,
    surface = CameraSurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = CameraSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = CameraBorderDark
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
