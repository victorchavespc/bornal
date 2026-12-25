package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Tema
import java.time.LocalTime
import kotlin.math.roundToInt

/** O papel, a tinta do desenho e a cor do texto comum de uma capa de folheto de cordel. */
class CoresDoPapel(val papel: Color, val tinta: Color, val texto: Color)

/** Cada assunto tem a sua cor. No sol forte e na luz vermelha, todos ficam iguais: ali o que importa é ler. */
enum class Papel(private val claro: Pair<Long, Long>, private val escuro: Pair<Long, Long>) {
    BARRO(0xFFF6CFC4 to 0xFF7A2417, 0xFF4A1E1A to 0xFFFFB4A3),
    MANDACARU(0xFFCDE8CF to 0xFF14432D, 0xFF173B2A to 0xFF8FD9A8),
    RIO(0xFFC9E3F0 to 0xFF0F4460, 0xFF12354A to 0xFF8CCBEF),
    MILHO(0xFFF6E0A8 to 0xFF5E3F00, 0xFF45310A to 0xFFF2C25E),
    BRASA(0xFFFAD6B8 to 0xFF7A3606, 0xFF4B2710 to 0xFFFFB27A),
    TEMPORAL(0xFFDDD6F2 to 0xFF3F3272, 0xFF322A52 to 0xFFC3B4FF),
    RUMO(0xFFC4E6E0 to 0xFF0B4A46, 0xFF0F3B3A to 0xFF7FD8CF),
    SOL(0xFFECE7A6 to 0xFF4C4600, 0xFF3E3A0C to 0xFFE6DC6A),
    FLOR(0xFFF4D0E0 to 0xFF74214F, 0xFF4A1D38 to 0xFFFFAFD4),
    ;

    fun cores(paleta: Paleta): CoresDoPapel = when (paleta) {
        Paleta.CLARA -> CoresDoPapel(Color(claro.first), Color(claro.second), Color(0xFF1B1D17))
        Paleta.ESCURA -> CoresDoPapel(Color(escuro.first), Color(escuro.second), Color(0xFFF3EEDF))
        Paleta.SOL -> CoresDoPapel(Color(0xFFE6E6E6), Color.Black, Color.Black)
        Paleta.LUZ_VERMELHA -> CoresDoPapel(Color(0xFF200000), Color(0xFFE83434), Color(0xFFE83434))
    }

    val cores: CoresDoPapel @Composable get() = cores(LocalPaleta.current)
}

val Tema.papel: Papel get() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> Papel.BARRO
    Tema.BRASIL -> Papel.MANDACARU
    Tema.AGUA -> Papel.RIO
    Tema.COMIDA -> Papel.MILHO
    Tema.ABRIGO_E_FOGO -> Papel.BRASA
    Tema.DESASTRES -> Papel.TEMPORAL
    Tema.ORIENTACAO -> Papel.RUMO
    Tema.ENERGIA_E_COMUNICACAO -> Papel.SOL
    Tema.PESSOAS -> Papel.FLOR
}

@DrawableRes
fun Tema.gravura() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> R.drawable.gravura_socorros
    Tema.BRASIL -> R.drawable.gravura_brasil
    Tema.AGUA -> R.drawable.gravura_agua
    Tema.COMIDA -> R.drawable.gravura_comida
    Tema.ABRIGO_E_FOGO -> R.drawable.gravura_abrigo
    Tema.DESASTRES -> R.drawable.gravura_desastre
    Tema.ORIENTACAO -> R.drawable.gravura_orientacao
    Tema.ENERGIA_E_COMUNICACAO -> R.drawable.gravura_energia
    Tema.PESSOAS -> R.drawable.gravura_pessoas
}

/** Uma gravura de cordel, só enfeite: o leitor de tela passa direto. */
@Composable
fun Gravura(@DrawableRes desenho: Int, cor: Color, tamanho: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(desenho), null, modifier.size(tamanho), colorFilter = ColorFilter.tint(cor))

/** Ícone no quadradinho de papel da cor do assunto. */
@Composable
fun Selo(@DrawableRes icone: Int, papel: Papel, lado: Dp = 44.dp) {
    val cores = papel.cores
    Box(Modifier.size(lado).background(cores.papel, RoundedCornerShape(lado / 3.2f)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icone), null, Modifier.size(lado * 0.56f), tint = cores.tinta)
    }
}

private class CoresDaCena(val sol: Color, val lua: Color, val aves: Color, val longe: Color, val chao: Color, val mandacaru: Color, val flor: Color)

private fun coresDaCena(paleta: Paleta) = when (paleta) {
    Paleta.CLARA -> CoresDaCena(Color(0xFFC9862B), Color(0xFF17372A), Color(0xFF17372A), Color(0xFFA9C8B1), Color(0xFF1B5A41), Color(0xFF17372A), Color(0xFFC9862B))
    Paleta.ESCURA -> CoresDaCena(Color(0xFFE9B765), Color(0xFFF3E2B8), Color(0xFFF3EEDF), Color(0xFF1F4F3A), Color(0xFF2F7354), Color(0xFF93D8AC), Color(0xFFE9B765))
    Paleta.SOL -> CoresDaCena(Color.Black, Color.Black, Color.Black, Color(0xFFBDBDBD), Color.Black, Color.Black, Color.Black)
    Paleta.LUZ_VERMELHA -> CoresDaCena(Color(0xFFB82828), Color(0xFFB82828), Color(0xFF8F1A1A), Color(0xFF260000), Color(0xFF3D0505), Color(0xFF8F1A1A), Color(0xFFE83434))
}

/**
 * O sertão do alto do Início: sol de dia, lua e estrelas de noite, pela hora do celular. Ao rolar, cada camada anda num passo, como paisagem vista da estrada.
 * O astro nasce atrás da serra uma vez, quando o app abre; depois nada se mexe sozinho, para não gastar bateria. [rolado] é lido só na hora de desenhar.
 */
@Composable
fun BoxScope.Cena(modifier: Modifier = Modifier, rolado: () -> Float) {
    val cores = coresDaCena(LocalPaleta.current)
    val noite = remember { LocalTime.now().hour }.let { it < 6 || it >= 18 }
    val subida = remember { Animatable(if (jaNasceu) 0f else 1f) }
    LaunchedEffect(Unit) { jaNasceu = true; if (subida.value > 0f) subida.animateTo(0f, tween(1100, delayMillis = 150, easing = LinearOutSlowInEasing)) }
    BoxWithConstraints(modifier.matchParentSize().clipToBounds(), contentAlignment = Alignment.BottomCenter) {
        // Em tela larga ou deitada, a serra estica e o resto fica no canto direito, do tamanho de sempre.
        val altura = minOf(maxHeight, maxWidth * PROPORCAO)
        val descida = with(LocalDensity.current) { altura.toPx() }
        val astro = Modifier.graphicsLayer { translationY = rolado() * 0.62f + subida.value * descida * 0.7f; alpha = 1f - subida.value }
        val quadro = Modifier.fillMaxWidth().height(altura)
        if (noite) Camada(R.drawable.cena_lua, cores.lua, quadro.then(astro)) else {
            Camada(R.drawable.cena_sol, cores.sol, quadro.then(astro))
            Camada(R.drawable.cena_aves, cores.aves, quadro.graphicsLayer { translationY = rolado() * 0.5f })
        }
        Camada(R.drawable.cena_longe, cores.longe, quadro.graphicsLayer { translationY = rolado() * 0.3f }, estica = true)
        Camada(R.drawable.cena_chao, cores.chao, quadro, estica = true)
        Camada(R.drawable.cena_mandacarus, cores.mandacaru, quadro)
        Camada(R.drawable.cena_flores, cores.flor, quadro)
    }
}

/** Altura do desenho dividida pela largura. */
private const val PROPORCAO = 176f / 412f

private var jaNasceu = false

@Composable
private fun Camada(@DrawableRes desenho: Int, cor: Color, modifier: Modifier, estica: Boolean = false) = Image(
    painterResource(desenho), null, modifier, alignment = Alignment.BottomEnd, contentScale = if (estica) ContentScale.FillBounds else ContentScale.Fit, colorFilter = ColorFilter.tint(cor),
)

/** Um aro de pontos de costura em volta de um desenho: os pontos feitos ficam acesos. */
@Composable
fun AroDeCostura(parte: Float, tamanho: Dp, modifier: Modifier = Modifier, pontos: Int = 20, conteudo: @Composable () -> Unit) {
    val aceso = MaterialTheme.colorScheme.secondary; val apagado = MaterialTheme.colorScheme.surfaceContainerHighest
    val ate by animateFloatAsState(parte.coerceIn(0f, 1f), MaterialTheme.motionScheme.slowSpatialSpec(), label = "aro")
    Box(
        modifier.size(tamanho).drawBehind {
            val grosso = 4.5.dp.toPx(); val lado = size.minDimension - grosso
            val volta = 360f / pontos; val ponto = volta * 0.5f
            repeat(pontos) { i ->
                drawArc(if (i < (ate * pontos).roundToInt()) aceso else apagado, -90f + i * volta + (volta - ponto) / 2, ponto, false, Offset(grosso / 2, grosso / 2), Size(lado, lado), style = Stroke(grosso, cap = StrokeCap.Round))
            }
        },
        contentAlignment = Alignment.Center,
    ) { conteudo() }
}
