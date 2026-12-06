package com.dogankku.ekran.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Profil temasında seçilebilen vurgu renkleri (ilk renk ücretsiz). */
val ACCENTS = listOf(
    "Mercan" to Color(0xFFFF5A3C),
    "Gök" to Color(0xFF3D9BFF),
    "Zümrüt" to Color(0xFF22C55E),
    "Mor" to Color(0xFFA855F7),
    "Altın" to Color(0xFFF5B301),
    "Pembe" to Color(0xFFEC4899),
)

@Composable
fun EkranTheme(accent: Int = 0, amoled: Boolean = false, content: @Composable () -> Unit) {
    val primary = ACCENTS.getOrElse(accent) { ACCENTS[0] }.second
    val colors = darkColorScheme(
        primary = primary,
        onPrimary = Color.White,
        secondary = Color(0xFF8FA3B8),
        background = if (amoled) Color.Black else Color(0xFF0B0E11),
        surface = if (amoled) Color(0xFF0A0A0A) else Color(0xFF14191F),
        surfaceVariant = if (amoled) Color(0xFF161616) else Color(0xFF1C232B),
        onBackground = Color(0xFFE8ECF0),
        onSurface = Color(0xFFE8ECF0),
        onSurfaceVariant = Color(0xFF9AA7B4),
    )
    MaterialTheme(colorScheme = colors, content = content)
}
