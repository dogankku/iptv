package com.dogankku.ekran.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFFF5A3C)

private val Colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Color(0xFF8FA3B8),
    background = Color(0xFF0B0E11),
    surface = Color(0xFF14191F),
    surfaceVariant = Color(0xFF1C232B),
    onBackground = Color(0xFFE8ECF0),
    onSurface = Color(0xFFE8ECF0),
    onSurfaceVariant = Color(0xFF9AA7B4),
)

@Composable
fun EkranTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
