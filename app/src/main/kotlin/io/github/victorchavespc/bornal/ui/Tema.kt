package io.github.victorchavespc.bornal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.CoresDoMapa

/** Verde de mandacaru no papel de cordel; o couro é o segundo destaque. Vermelho cheio, só o de SOCORRO. */
private val Claro = lightColorScheme(
    primary = Color(0xFF1B5A41), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE8D6), onPrimaryContainer = Color(0xFF05291B),
    secondary = Color(0xFF7D4E0F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6DFB5), onSecondaryContainer = Color(0xFF2B1A00),
    tertiary = Color(0xFF7D4E0F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6DFB5), onTertiaryContainer = Color(0xFF2B1A00),
    error = Color(0xFFA3221A), onError = Color.White,
    errorContainer = Color(0xFFFADBD4), onErrorContainer = Color(0xFF410603),
    background = Color(0xFFF6F0E3), onBackground = Color(0xFF1B1D17),
    surface = Color(0xFFF6F0E3), onSurface = Color(0xFF1B1D17),
    surfaceVariant = Color(0xFFE9E1CF), onSurfaceVariant = Color(0xFF4C4A3C),
    surfaceBright = Color(0xFFFFFCF5), surfaceDim = Color(0xFFE2DAC7),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF7EC),
    surfaceContainer = Color(0xFFFFFCF5), surfaceContainerHigh = Color(0xFFECE5D4), surfaceContainerHighest = Color(0xFFE3DBC8),
    inverseSurface = Color(0xFF2F312A), inverseOnSurface = Color(0xFFF6F0E3), inversePrimary = Color(0xFF93D8AC),
    outline = Color(0xFF7A7362), outlineVariant = Color(0xFFD3CAB6),
)

/** Fundo preto puro: poupa bateria e some na borda da tela. */
private val Escuro = darkColorScheme(
    primary = Color(0xFF93D8AC), onPrimary = Color(0xFF05291B),
    primaryContainer = Color(0xFF17402D), onPrimaryContainer = Color(0xFFC6F0D3),
    secondary = Color(0xFFE9B765), onSecondary = Color(0xFF2B1A00),
    secondaryContainer = Color(0xFF40300F), onSecondaryContainer = Color(0xFFFFE0A9),
    tertiary = Color(0xFFE9B765), onTertiary = Color(0xFF2B1A00),
    tertiaryContainer = Color(0xFF40300F), onTertiaryContainer = Color(0xFFFFE0A9),
    error = Color(0xFFFFB4A6), onError = Color(0xFF5F0F08),
    errorContainer = Color(0xFF5C1710), onErrorContainer = Color(0xFFFFDAD3),
    background = Color.Black, onBackground = Color(0xFFF3EEDF),
    surface = Color.Black, onSurface = Color(0xFFF3EEDF),
    surfaceVariant = Color(0xFF222C26), onSurfaceVariant = Color(0xFFB9C0B0),
    surfaceBright = Color(0xFF2B3730), surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B100D),
    surfaceContainer = Color(0xFF111814), surfaceContainerHigh = Color(0xFF1A231E), surfaceContainerHighest = Color(0xFF242F29),
    inverseSurface = Color(0xFFF3EEDF), inverseOnSurface = Color(0xFF1B1D17), inversePrimary = Color(0xFF1B5A41),
    outline = Color(0xFF879283), outlineVariant = Color(0xFF2E3932),
)

/** Para ler sob sol forte: preto no branco, sem meio-tom. */
private val SolForte = lightColorScheme(
    primary = Color(0xFF00331F), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9EBCF), onPrimaryContainer = Color.Black,
    secondary = Color(0xFF3D2500), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2AE), onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF3D2500), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2AE), onTertiaryContainer = Color.Black,
    error = Color(0xFF8A0000), onError = Color.White,
    errorContainer = Color(0xFFFFD3CC), onErrorContainer = Color.Black,
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFF1A1A1A),
    surfaceBright = Color.White, surfaceDim = Color(0xFFDCDCDC),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFE6E6E6), surfaceContainerHighest = Color(0xFFDCDCDC),
    inverseSurface = Color.Black, inverseOnSurface = Color.White, inversePrimary = Color(0xFFB9EBCF),
    outline = Color.Black, outlineVariant = Color(0xFF555555),
)

/** Só luz vermelha: não estraga a visão acostumada ao escuro. */
private val Vermelha = darkColorScheme(
    primary = Color(0xFFE83434), onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A0000), onPrimaryContainer = Color(0xFFFF4A4A),
    secondary = Color(0xFFE04040), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF3A0000), onSecondaryContainer = Color(0xFFFF4A4A),
    tertiary = Color(0xFFE04040), onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF3A0000), onTertiaryContainer = Color(0xFFFF4A4A),
    error = Color(0xFFFF4A4A), onError = Color.Black,
    errorContainer = Color(0xFF520000), onErrorContainer = Color(0xFFFF6060),
    background = Color.Black, onBackground = Color(0xFFE83434),
    surface = Color.Black, onSurface = Color(0xFFE83434),
    surfaceVariant = Color(0xFF240000), onSurfaceVariant = Color(0xFFE04040),
    surfaceBright = Color(0xFF2A0000), surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0E0000),
    surfaceContainer = Color(0xFF170000), surfaceContainerHigh = Color(0xFF200000), surfaceContainerHighest = Color(0xFF2A0000),
    inverseSurface = Color(0xFFE83434), inverseOnSurface = Color.Black, inversePrimary = Color(0xFF3A0000),
    outline = Color(0xFFB83030), outlineVariant = Color(0xFF4A0808),
)

/** Bricolage Grotesque, estreita e pesada como letra de capa de cordel: nome do app, títulos de tela e números grandes. */
val LetraDeCartaz = FontFamily(Font(R.font.cartaz, FontWeight.Black))
private val LetraDeTitulo = FontFamily(Font(R.font.titulo, FontWeight.Bold))

/** Atkinson Hyperlegible Next, desenhada para quem enxerga pouco: 1, l e I, 0 e O não se confundem. */
private val LetraDeTexto = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { peso ->
    Font(R.font.texto, peso, variationSettings = FontVariation.Settings(FontVariation.weight(peso.weight)))
})

private fun letra(familia: FontFamily, peso: FontWeight, tamanho: Int, linha: Int, entre: Double = 0.0) = TextStyle(
    fontFamily = familia, fontWeight = peso, fontSize = tamanho.sp, lineHeight = linha.sp, letterSpacing = entre.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    // Título e botão quebram em linhas de tamanho parecido: não sobra uma palavra sozinha, nem telefone cortado no meio.
    lineBreak = if (peso.weight >= FontWeight.SemiBold.weight) LineBreak.Heading else LineBreak.Simple,
)

private val Letras = Typography(
    displayLarge = letra(LetraDeCartaz, FontWeight.Black, 60, 62, -0.6),
    displayMedium = letra(LetraDeCartaz, FontWeight.Black, 46, 48, -0.4),
    displaySmall = letra(LetraDeCartaz, FontWeight.Black, 36, 38, -0.2),
    headlineLarge = letra(LetraDeTitulo, FontWeight.Bold, 31, 37),
    headlineMedium = letra(LetraDeTitulo, FontWeight.Bold, 27, 32),
    headlineSmall = letra(LetraDeTitulo, FontWeight.Bold, 24, 29),
    titleLarge = letra(LetraDeTitulo, FontWeight.Bold, 20, 25),
    titleMedium = letra(LetraDeTexto, FontWeight.SemiBold, 17, 22),
    titleSmall = letra(LetraDeTexto, FontWeight.SemiBold, 15, 20),
    bodyLarge = letra(LetraDeTexto, FontWeight.Normal, 17, 25),
    bodyMedium = letra(LetraDeTexto, FontWeight.Normal, 15, 21),
    bodySmall = letra(LetraDeTexto, FontWeight.Normal, 13, 18),
    labelLarge = letra(LetraDeTexto, FontWeight.SemiBold, 15, 20),
    labelMedium = letra(LetraDeTexto, FontWeight.SemiBold, 13, 17),
    labelSmall = letra(LetraDeTexto, FontWeight.Medium, 12, 16),
)

/** Cantos bem redondos em cartão e janela; médios em campo, menu e etiqueta. */
private val Formas = Shapes(
    extraSmall = RoundedCornerShape(16.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp),
)

class CorDeSocorro(val fundo: Color, val frente: Color)

val LocalCorDeSocorro = staticCompositionLocalOf { CorDeSocorro(Color(0xFFC4211A), Color.White) }

/** As cores do mapa acompanham a aparência do app. */
val LocalCoresDoMapa = staticCompositionLocalOf { CoresDoMapa.CLARO }

/** Verdadeiro na aparência vermelha: desenho com cor própria deve virar vermelho também. */
val LocalLuzVermelha = staticCompositionLocalOf { false }

enum class Aparencia { AUTOMATICA, ESCURA, SOL_FORTE, VERMELHA }

/** A aparência já decidida, sem "automática". */
enum class Paleta(val esquema: ColorScheme, val mapa: CoresDoMapa, val socorro: CorDeSocorro) {
    CLARA(Claro, CoresDoMapa.CLARO, CorDeSocorro(Color(0xFFC4211A), Color.White)),
    ESCURA(Escuro, CoresDoMapa.ESCURO, CorDeSocorro(Color(0xFFC4211A), Color.White)),
    SOL(SolForte, CoresDoMapa.SOL, CorDeSocorro(Color(0xFF9B0000), Color.White)),
    LUZ_VERMELHA(Vermelha, CoresDoMapa.VERMELHO, CorDeSocorro(Color(0xFFE83434), Color.Black)),
    ;

    /** Quanto escurece a tela que fica por baixo de outra. No papel claro, pouco já se nota. */
    val sombra get() = if (esquema.background == Color.Black) 0.6f else 0.2f
}

val LocalPaleta = staticCompositionLocalOf { Paleta.CLARA }

@Composable
fun TemaBornal(aparencia: Aparencia = Aparencia.AUTOMATICA, conteudo: @Composable () -> Unit) {
    val paleta = when (aparencia) {
        Aparencia.AUTOMATICA -> if (isSystemInDarkTheme()) Paleta.ESCURA else Paleta.CLARA
        Aparencia.ESCURA -> Paleta.ESCURA
        Aparencia.SOL_FORTE -> Paleta.SOL
        Aparencia.VERMELHA -> Paleta.LUZ_VERMELHA
    }
    CompositionLocalProvider(
        LocalPaleta provides paleta, LocalCorDeSocorro provides paleta.socorro, LocalCoresDoMapa provides paleta.mapa,
        LocalLuzVermelha provides (paleta == Paleta.LUZ_VERMELHA),
    ) { MaterialTheme(colorScheme = paleta.esquema, motionScheme = MotionScheme.expressive(), shapes = Formas, typography = Letras, content = conteudo) }
}
