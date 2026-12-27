package com.m2rodri.coritos

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colores = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF1B2D60),
    secondaryContainer = Color(0xFF3F4559),
    onSecondaryContainer = Color(0xFFDCE2F9),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E2E9),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLow = Color(0xFF16181E),
    surfaceContainer = Color(0xFF1D1F25),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    outlineVariant = Color(0xFF44464F),
)

@Composable
fun TemaCoritos(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colores, content = contenido)
}
