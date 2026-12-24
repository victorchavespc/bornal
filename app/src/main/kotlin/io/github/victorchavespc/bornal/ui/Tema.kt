package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Verde de mandacaru e couro. No escuro, fundo preto puro: poupa bateria na tela do S26. */
private val Claro = lightColorScheme(
    primary = Color(0xFF1B5A41), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE8D8), onPrimaryContainer = Color(0xFF05291B),
    secondary = Color(0xFF7A4E10), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6DFB8), onSecondaryContainer = Color(0xFF2B1A00),
    error = Color(0xFFA3221A), onError = Color.White,
    errorContainer = Color(0xFFFBDAD5), onErrorContainer = Color(0xFF410603),
    background = Color(0xFFFAF6EE), onBackground = Color(0xFF1C1A15),
    surface = Color(0xFFFAF6EE), onSurface = Color(0xFF1C1A15),
    surfaceVariant = Color(0xFFEBE4D5), onSurfaceVariant = Color(0xFF4A4437),
    surfaceContainer = Color(0xFFF1EBDF), surfaceContainerHigh = Color(0xFFEBE4D5), surfaceContainerHighest = Color(0xFFE5DDCC),
    outline = Color(0xFF7B7363), outlineVariant = Color(0xFFCEC5B2),
)

private val Escuro = darkColorScheme(
    primary = Color(0xFFE8B25E), onPrimary = Color(0xFF2B1A00),
    primaryContainer = Color(0xFF4A3210), onPrimaryContainer = Color(0xFFFFE3B5),
    secondary = Color(0xFF9FD3B6), onSecondary = Color(0xFF05291B),
    secondaryContainer = Color(0xFF17372A), onSecondaryContainer = Color(0xFFCDE8D8),
    error = Color(0xFFFFB4A9), onError = Color(0xFF5F0F08),
    errorContainer = Color(0xFF6E1A12), onErrorContainer = Color(0xFFFFDAD4),
    background = Color.Black, onBackground = Color(0xFFF1EBDF),
    surface = Color.Black, onSurface = Color(0xFFF1EBDF),
    surfaceVariant = Color(0xFF26231C), onSurfaceVariant = Color(0xFFCEC5B2),
    surfaceContainer = Color(0xFF14120E), surfaceContainerHigh = Color(0xFF1D1A15), surfaceContainerHighest = Color(0xFF26231C),
    outline = Color(0xFF968D7B), outlineVariant = Color(0xFF3B362C),
)

@Composable
fun TemaBornal(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (escuro) Escuro else Claro, content = conteudo)
}
