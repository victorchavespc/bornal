package io.github.victorchavespc.bornal.ui

import android.content.res.Resources
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Figura
import io.github.victorchavespc.bornal.nucleo.Tema
import java.time.LocalTime
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    COURO(0xFFEAD6BC to 0xFF5A3417, 0xFF3A2A1C to 0xFFE6BE93),
    FERRO(0xFFD6DBE0 to 0xFF2C3A47, 0xFF29313A to 0xFFB5C6D6),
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
    Tema.SEM_SOCORRO -> Papel.COURO
    Tema.BRASIL -> Papel.MANDACARU
    Tema.AGUA -> Papel.RIO
    Tema.COMIDA -> Papel.MILHO
    Tema.ABRIGO_E_FOGO -> Papel.BRASA
    Tema.DESASTRES -> Papel.TEMPORAL
    Tema.ORIENTACAO -> Papel.RUMO
    Tema.ENERGIA_E_COMUNICACAO -> Papel.SOL
    Tema.OFICIOS -> Papel.FERRO
    Tema.PESSOAS -> Papel.FLOR
}

@DrawableRes
fun Tema.gravura() = when (this) {
    Tema.PRIMEIROS_SOCORROS -> R.drawable.gravura_socorros
    Tema.SEM_SOCORRO -> R.drawable.gravura_sozinho
    Tema.BRASIL -> R.drawable.gravura_brasil
    Tema.AGUA -> R.drawable.gravura_agua
    Tema.COMIDA -> R.drawable.gravura_comida
    Tema.ABRIGO_E_FOGO -> R.drawable.gravura_abrigo
    Tema.DESASTRES -> R.drawable.gravura_desastre
    Tema.ORIENTACAO -> R.drawable.gravura_orientacao
    Tema.ENERGIA_E_COMUNICACAO -> R.drawable.gravura_energia
    Tema.OFICIOS -> R.drawable.gravura_oficios
    Tema.PESSOAS -> R.drawable.gravura_pessoas
}

/** O desenho de um passo, pelo nome escrito no guia. O teste confere que nenhum falta. */
@DrawableRes
fun Figura.desenho(): Int? = when (nome) {
    "rcp" -> R.drawable.figura_rcp
    "rcp_maos" -> R.drawable.figura_rcp_maos
    "rcp_crianca" -> R.drawable.figura_rcp_crianca
    "rcp_bebe" -> R.drawable.figura_rcp_bebe
    "cabeca_para_tras" -> R.drawable.figura_cabeca_para_tras
    "engasgo_tapas" -> R.drawable.figura_engasgo_tapas
    "engasgo_barriga" -> R.drawable.figura_engasgo_barriga
    "engasgo_bebe_costas" -> R.drawable.figura_engasgo_bebe_costas
    "engasgo_bebe_peito" -> R.drawable.figura_engasgo_bebe_peito
    "de_lado" -> R.drawable.figura_de_lado
    "pernas_elevadas" -> R.drawable.figura_pernas_elevadas
    "perna_picada" -> R.drawable.figura_perna_picada
    "pressao" -> R.drawable.figura_pressao
    "torniquete" -> R.drawable.figura_torniquete
    "queimadura" -> R.drawable.figura_queimadura
    "avc" -> R.drawable.figura_avc
    "convulsao" -> R.drawable.figura_convulsao
    "tala" -> R.drawable.figura_tala
    "tipoia" -> R.drawable.figura_tipoia
    "fogo_cone" -> R.drawable.figura_fogo_cone
    "fogo_base" -> R.drawable.figura_fogo_base
    "abrigo_lona" -> R.drawable.figura_abrigo_lona
    "abrigo_mato" -> R.drawable.figura_abrigo_mato
    "cama_de_folhas" -> R.drawable.figura_cama_de_folhas
    "torneira" -> R.drawable.figura_torneira
    "corrente" -> R.drawable.figura_corrente
    "carrapato" -> R.drawable.figura_carrapato
    "carro_na_agua" -> R.drawable.figura_carro_na_agua
    "pontos_de_escara" -> R.drawable.figura_pontos_de_escara
    "luz_do_dia" -> R.drawable.figura_luz_do_dia
    "sombra" -> R.drawable.figura_sombra
    "cruzeiro" -> R.drawable.figura_cruzeiro
    "espelho" -> R.drawable.figura_espelho
    "letras_no_chao" -> R.drawable.figura_letras_no_chao
    "sinal_do_corpo" -> R.drawable.figura_sinal_do_corpo
    "atravessar_rio" -> R.drawable.figura_atravessar_rio
    "curvas_de_nivel" -> R.drawable.figura_curvas_de_nivel
    "coar" -> R.drawable.figura_coar
    "ferver" -> R.drawable.figura_ferver
    "gotas" -> R.drawable.figura_gotas
    "garrafa_ao_sol" -> R.drawable.figura_garrafa_ao_sol
    "lona_de_chuva" -> R.drawable.figura_lona_de_chuva
    "rio_seco" -> R.drawable.figura_rio_seco
    "terremoto" -> R.drawable.figura_terremoto
    "fumaca" -> R.drawable.figura_fumaca
    "tampa" -> R.drawable.figura_tampa
    "garrafa_de_luz" -> R.drawable.figura_garrafa_de_luz
    "no_direito" -> R.drawable.figura_no_direito
    "escota" -> R.drawable.figura_escota
    "volta_do_fiel" -> R.drawable.figura_volta_do_fiel
    "lais_de_guia" -> R.drawable.figura_lais_de_guia
    "oito" -> R.drawable.figura_oito
    else -> null
}

/**
 * Os desenhos já pintados, cada um uma vez por tamanho, guardados com o app aberto. O jeito comum pinta tudo do zero a cada volta à tela,
 * antes do primeiro quadro: só a paisagem do Início custava mais que um quadro inteiro a 120 Hz.
 */
internal object Prontos {
    private val guardados = object : LruCache<List<Any>, ImageBitmap>(24 * 1024) {
        override fun sizeOf(chave: List<Any>, figura: ImageBitmap) = figura.width * figura.height / if (figura.config == ImageBitmapConfig.Alpha8) 1024 else 256
    }

    fun pegar(chave: List<Any>, tamanho: IntSize, tipo: ImageBitmapConfig, pintar: DrawScope.() -> Unit): ImageBitmap = (chave + tamanho).let { inteira ->
        guardados[inteira] ?: ImageBitmap(tamanho.width.coerceAtLeast(1), tamanho.height.coerceAtLeast(1), tipo).also {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), tamanho.toSize(), pintar)
            it.prepareToDraw(); guardados.put(inteira, it)
        }
    }

    /** O que está na tela continua nela; o resto é pintado de novo quando fizer falta. */
    fun largar() = guardados.evictAll()

    /** Nulo se ainda não foi pintada. */
    fun guardada(@DrawableRes desenho: Int, tamanho: IntSize): ImageBitmap? = guardados[listOf(desenho, tamanho)]

    /** Só a forma: a cor entra na hora de mostrar. */
    fun silhueta(recursos: Resources, @DrawableRes desenho: Int, tamanho: IntSize) = pegar(listOf(desenho), tamanho, ImageBitmapConfig.Alpha8) { desenhar(recursos, desenho, Color.Black) }
}

/** Pinta um desenho nosso, que é sempre feito de caminhos cheios. Sem [estica], ele guarda a proporção e encosta no canto direito de baixo. */
private fun DrawScope.desenhar(recursos: Resources, @DrawableRes desenho: Int, cor: Color, estica: Boolean = false) {
    val vetor = ImageVector.vectorResource(null, recursos, desenho)
    val justa = minOf(size.width / vetor.viewportWidth, size.height / vetor.viewportHeight)
    val (deLado, deAlto) = if (estica) size.width / vetor.viewportWidth to size.height / vetor.viewportHeight else justa to justa
    withTransform({ translate(size.width - vetor.viewportWidth * deLado, size.height - vetor.viewportHeight * deAlto); scale(deLado, deAlto, Offset.Zero) }) {
        for (forma in vetor.root) if (forma is VectorPath) drawPath(forma.pathData.toPath().apply { fillType = forma.pathFillType }, cor, forma.fillAlpha)
    }
}

/** Uma gravura de cordel, só enfeite: o leitor de tela passa direto. */
@Composable
fun Gravura(@DrawableRes desenho: Int, cor: Color, tamanho: Dp, modifier: Modifier = Modifier) {
    val recursos = LocalResources.current
    Spacer(modifier.size(tamanho).drawWithCache {
        val figura = Prontos.silhueta(recursos, desenho, size.toIntSize())
        onDrawBehind { drawImage(figura, colorFilter = ColorFilter.tint(cor)) }
    })
}

/** Onde se pintam os desenhos grandes: ao lado, para a tela não esperar. Os testes pintam na hora. */
val LocalPintor = staticCompositionLocalOf<CoroutineContext> { Dispatchers.Default }

/**
 * O desenho que mostra como se faz, no papel do assunto. Tinta cheia: quem ajuda. Tinta clara: quem é socorrido.
 * Um guia pode ter cinco destes, de alguns milissegundos cada: pintados todos antes do primeiro quadro, a passagem de tela engasgaria.
 */
@Composable
fun Quadro(@DrawableRes desenho: Int, descricao: String?, papel: Papel, modifier: Modifier = Modifier, ate: Dp = 400.dp) {
    val cores = papel.cores; val recursos = LocalResources.current; val pintor = LocalPintor.current
    var tamanho by remember { mutableStateOf(IntSize.Zero) }
    val figura by produceState<ImageBitmap?>(null, desenho, tamanho) {
        if (tamanho != IntSize.Zero) value = Prontos.guardada(desenho, tamanho) ?: withContext(pintor) { Prontos.silhueta(recursos, desenho, tamanho) }
    }
    val lido = if (descricao == null) Modifier else Modifier.semantics { contentDescription = descricao; role = Role.Image }
    Spacer(
        modifier.widthIn(max = ate).fillMaxWidth().aspectRatio(PROPORCAO_DO_QUADRO).clip(MaterialTheme.shapes.large).background(cores.papel).then(lido)
            .onSizeChanged { tamanho = it }.drawBehind { figura?.let { drawImage(it, colorFilter = ColorFilter.tint(cores.tinta)) } },
    )
}

@Composable
fun Quadro(figura: Figura, papel: Papel, modifier: Modifier = Modifier, ate: Dp = 400.dp) = figura.desenho()?.let { Quadro(it, figura.descricao, papel, modifier, ate) } ?: Unit

/** Ícone no quadradinho de papel da cor do assunto. */
@Composable
fun Selo(@DrawableRes icone: Int, papel: Papel, lado: Dp = 44.dp) {
    val cores = papel.cores
    Box(Modifier.size(lado).background(cores.papel, RoundedCornerShape(lado / 3.2f)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icone), null, Modifier.size(lado * 0.56f), tint = cores.tinta)
    }
}

internal class CoresDaCena(val sol: Color, val lua: Color, val aves: Color, val longe: Color, val chao: Color, val mandacaru: Color, val flor: Color)

internal fun coresDaCena(paleta: Paleta) = when (paleta) {
    Paleta.CLARA -> CoresDaCena(Color(0xFFC9862B), Color(0xFF17372A), Color(0xFF17372A), Color(0xFFA9C8B1), Color(0xFF1B5A41), Color(0xFF17372A), Color(0xFFC9862B))
    Paleta.ESCURA -> CoresDaCena(Color(0xFFE9B765), Color(0xFFF3E2B8), Color(0xFFF3EEDF), Color(0xFF1F4F3A), Color(0xFF2F7354), Color(0xFF93D8AC), Color(0xFFE9B765))
    Paleta.SOL -> CoresDaCena(Color.Black, Color.Black, Color.Black, Color(0xFFBDBDBD), Color.Black, Color.Black, Color.Black)
    Paleta.LUZ_VERMELHA -> CoresDaCena(Color(0xFFB82828), Color(0xFFB82828), Color(0xFF8F1A1A), Color(0xFF260000), Color(0xFF3D0505), Color(0xFF8F1A1A), Color(0xFFE83434))
}

/**
 * O sertão do alto do Início: sol de dia, lua e estrelas de noite, pela hora do celular. Ao rolar, cada figura anda num passo, como paisagem vista da estrada.
 * O astro nasce atrás da serra uma vez, quando o app abre; depois nada se mexe sozinho, para não gastar bateria. [rolado] é lido só na hora de desenhar.
 * [cheia] é a altura com a paisagem toda aberta: enquanto ela se recolhe, as figuras são só cortadas, sem se pintarem de novo.
 */
@Composable
fun BoxScope.Cena(cheia: Dp, modifier: Modifier = Modifier, rolado: () -> Float) {
    val cores = coresDaCena(LocalPaleta.current); val papel = MaterialTheme.colorScheme.background
    val noite = remember { LocalTime.now().hour }.let { it < 6 || it >= 18 }
    val subida = remember { Animatable(if (jaNasceu) 0f else 1f) }
    LaunchedEffect(Unit) { jaNasceu = true; if (subida.value > 0f) subida.animateTo(0f, tween(1100, delayMillis = 150, easing = LinearOutSlowInEasing)) }
    val recursos = LocalResources.current
    Spacer(modifier.matchParentSize().clipToBounds().drawWithCache {
        // Em tela larga ou deitada, a serra estica e o resto fica no canto direito, do tamanho de sempre.
        val quadro = IntSize(size.width.roundToInt(), minOf(cheia.toPx(), size.width * PROPORCAO).roundToInt())
        val astro = Prontos.silhueta(recursos, if (noite) R.drawable.cena_lua else R.drawable.cena_sol, quadro)
        val aves = if (noite) null else Prontos.silhueta(recursos, R.drawable.cena_aves, quadro)
        // Cada camada tapa com papel o que passa por trás dela: ao rolar, nada aparece furado.
        val serra = Prontos.pegar(listOf("serra", papel, cores.longe), quadro, ImageBitmapConfig.Argb8888) {
            desenhar(recursos, R.drawable.cena_papel_longe, papel, estica = true); desenhar(recursos, R.drawable.cena_longe, cores.longe, estica = true)
        }
        val chao = Prontos.pegar(listOf("chão", papel, cores.chao, cores.mandacaru, cores.flor), quadro, ImageBitmapConfig.Argb8888) {
            desenhar(recursos, R.drawable.cena_papel_chao, papel, estica = true); desenhar(recursos, R.drawable.cena_chao, cores.chao, estica = true)
            desenhar(recursos, R.drawable.cena_papel_mandacarus, papel); desenhar(recursos, R.drawable.cena_mandacarus, cores.mandacaru); desenhar(recursos, R.drawable.cena_flores, cores.flor)
        }
        onDrawBehind {
            val andou = rolado(); val falta = subida.value
            translate(top = size.height - quadro.height) {
                drawImage(astro, Offset(0f, andou * 0.62f + falta * quadro.height * 0.7f), alpha = 1f - falta, colorFilter = ColorFilter.tint(if (noite) cores.lua else cores.sol))
                if (aves != null) drawImage(aves, Offset(0f, andou * 0.5f), colorFilter = ColorFilter.tint(cores.aves))
                drawImage(serra, Offset(0f, andou * 0.3f)); drawImage(chao)
            }
        }
    })
}

/** Altura do desenho dividida pela largura. */
private const val PROPORCAO = 176f / 412f

/** Largura do desenho de um passo dividida pela altura. */
private const val PROPORCAO_DO_QUADRO = 168f / 100f

private var jaNasceu = false

private fun Size.toIntSize() = IntSize(width.roundToInt(), height.roundToInt())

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
