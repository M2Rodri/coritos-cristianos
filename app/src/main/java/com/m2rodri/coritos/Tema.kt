package com.m2rodri.coritos

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class Tema(val nombre: String) {
    CLARO("Blanco"),
    OSCURO("Oscuro"),
    AUTOMATICO("Automático, como el celular"),
}

@Composable
fun Tema.esOscuro(): Boolean = when (this) {
    Tema.CLARO -> false
    Tema.OSCURO -> true
    Tema.AUTOMATICO -> isSystemInDarkTheme()
}

private val Claro = lightColorScheme(
    primary = Color(0xFF3650B0),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFDDE3FA),
    onSecondaryContainer = Color(0xFF1B2560),
    background = Color.White,
    onBackground = Color(0xFF1A1C22),
    surface = Color.White,
    onSurface = Color(0xFF1A1C22),
    onSurfaceVariant = Color(0xFF5A5E6E),
    surfaceBright = Color.White,
    surfaceContainerLow = Color(0xFFF8F9FE),
    surfaceContainer = Color(0xFFF1F3FB),
    surfaceContainerHigh = Color(0xFFECEFF8),
    surfaceContainerHighest = Color(0xFFE6E9F4),
    outlineVariant = Color(0xFFDCE0EC),
)

private val Oscuro = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF1B2D60),
    secondaryContainer = Color(0xFF3F4559),
    onSecondaryContainer = Color(0xFFDCE2F9),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E2E9),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceBright = Color(0xFF282B35),
    surfaceContainerLow = Color(0xFF16181E),
    surfaceContainer = Color(0xFF1D1F25),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    outlineVariant = Color(0xFF44464F),
)

@Composable
fun TemaCoritos(oscuro: Boolean, contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (oscuro) Oscuro else Claro, content = contenido)
}
