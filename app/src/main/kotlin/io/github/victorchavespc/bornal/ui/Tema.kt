package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.victorchavespc.bornal.nucleo.CoresDoMapa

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

/** Para ler sob sol forte: preto no branco, sem meio-tom. */
private val SolForte = lightColorScheme(
    primary = Color(0xFF00331F), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9EBCF), onPrimaryContainer = Color.Black,
    secondary = Color(0xFF3D2500), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2AE), onSecondaryContainer = Color.Black,
    error = Color(0xFF8A0000), onError = Color.White,
    errorContainer = Color(0xFFFFD3CC), onErrorContainer = Color.Black,
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFE6E6E6), surfaceContainerHighest = Color(0xFFDCDCDC),
    outline = Color.Black, outlineVariant = Color(0xFF555555),
)

/** Só luz vermelha: não estraga a visão acostumada ao escuro. */
private val Vermelha = darkColorScheme(
    primary = Color(0xFFE83434), onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A0000), onPrimaryContainer = Color(0xFFFF4A4A),
    secondary = Color(0xFFC02020), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF3A0000), onSecondaryContainer = Color(0xFFFF4A4A),
    error = Color(0xFFFF4A4A), onError = Color.Black,
    errorContainer = Color(0xFF520000), onErrorContainer = Color(0xFFFF6060),
    background = Color.Black, onBackground = Color(0xFFE83434),
    surface = Color.Black, onSurface = Color(0xFFE83434),
    surfaceVariant = Color(0xFF240000), onSurfaceVariant = Color(0xFFE04040),
    surfaceContainer = Color(0xFF170000), surfaceContainerHigh = Color(0xFF200000), surfaceContainerHighest = Color(0xFF2A0000),
    outline = Color(0xFFB83030), outlineVariant = Color(0xFF4A0808),
)

class CorDeSocorro(val fundo: Color, val frente: Color)

val LocalCorDeSocorro = staticCompositionLocalOf { CorDeSocorro(Color(0xFFC4211A), Color.White) }

/** As cores do mapa acompanham a aparência do app. */
val LocalCoresDoMapa = staticCompositionLocalOf { CoresDoMapa.CLARO }

/** Verdadeiro na aparência vermelha: desenho com cor própria deve virar vermelho também. */
val LocalLuzVermelha = staticCompositionLocalOf { false }

enum class Aparencia { AUTOMATICA, ESCURA, SOL_FORTE, VERMELHA }

@Composable
fun TemaBornal(aparencia: Aparencia = Aparencia.AUTOMATICA, conteudo: @Composable () -> Unit) {
    val cores = when (aparencia) {
        Aparencia.AUTOMATICA -> if (isSystemInDarkTheme()) Escuro else Claro
        Aparencia.ESCURA -> Escuro
        Aparencia.SOL_FORTE -> SolForte
        Aparencia.VERMELHA -> Vermelha
    }
    val mapa = when (aparencia) {
        Aparencia.AUTOMATICA -> if (isSystemInDarkTheme()) CoresDoMapa.ESCURO else CoresDoMapa.CLARO
        Aparencia.ESCURA -> CoresDoMapa.ESCURO
        Aparencia.SOL_FORTE -> CoresDoMapa.SOL
        Aparencia.VERMELHA -> CoresDoMapa.VERMELHO
    }
    val socorro = when (aparencia) {
        Aparencia.VERMELHA -> CorDeSocorro(Color(0xFFE83434), Color.Black)
        Aparencia.SOL_FORTE -> CorDeSocorro(Color(0xFF9B0000), Color.White)
        else -> CorDeSocorro(Color(0xFFC4211A), Color.White)
    }
    CompositionLocalProvider(LocalCorDeSocorro provides socorro, LocalLuzVermelha provides (aparencia == Aparencia.VERMELHA), LocalCoresDoMapa provides mapa) { MaterialTheme(colorScheme = cores, content = conteudo) }
}
