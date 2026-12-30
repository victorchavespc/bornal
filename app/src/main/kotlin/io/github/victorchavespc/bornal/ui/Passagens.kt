package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigationevent.NavigationEvent
import io.github.victorchavespc.bornal.nucleo.Tema
import kotlin.math.abs

/** O endereço de um assunto, como o Navigation o conhece. */
const val ROTA_DO_TEMA = "${Rota.TEMA}/{tema}"

/** Para o que vai embora: só acelera. */
internal val SAIR = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * Para o que anda na tela: arranca macio e demora a pousar, como uma folha empurrada com a mão. A curva que chega mais depressa
 * do Material anda metade do caminho no primeiro quadro, e o que era grande parecia saltar.
 */
internal val DESLIZAR = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private typealias Troca = AnimatedContentTransitionScope<NavBackStackEntry>

enum class Jeito { AVANCAR, VOLTAR, ABAS, URGENTE, FOLHETO }

/**
 * As passagens entre telas. Nenhuma mistura as duas: a tela nova chega inteira por cima, vinda da direita, e a antiga recua escurecendo por baixo;
 * voltar é o caminho contrário, no passo do dedo quando é gesto. As abas ficam lado a lado, como páginas. Em SOCORRO ninguém espera: a tela já aparece inteira.
 */
@Stable
class Passagem {
    var jeito by mutableStateOf(Jeito.AVANCAR); private set
    /** 1 quando a tela da frente vai e vem pela direita, -1 pela esquerda. Entre abas, o lado de onde vem a nova. */
    var lado by mutableIntStateOf(1); private set
    private var comDedo by mutableStateOf(false)
    /** Onde está cada aba que existe agora, parada ou de passagem. É por aqui que a barra anda junto. */
    internal val abas = mutableStateMapOf<Aba, State<Float>>()

    private fun rota(entrada: NavBackStackEntry) = entrada.destination.route.orEmpty()
    private fun urgente(rota: String) = rota.startsWith(Rota.SOCORRO) || rota.startsWith(Rota.PASSOS) || rota == Ferramenta.RCP.rota

    private fun Troca.anotar(voltando: Boolean, beira: Int?) {
        val de = rota(initialState); val para = rota(targetState)
        val abas = Aba.de(de)?.let { saindo -> Aba.de(para)?.compareTo(saindo)?.coerceIn(-1, 1) }
        comDedo = beira != null
        jeito = when {
            // Do Início para um assunto, ou de volta: quem se mexe é a capa, e as telas ficam paradas.
            Rota.INICIO in setOf(de, para) && ROTA_DO_TEMA in setOf(de, para) -> Jeito.FOLHETO
            abas != null -> Jeito.ABAS
            voltando -> Jeito.VOLTAR
            urgente(para) -> Jeito.URGENTE
            else -> Jeito.AVANCAR
        }
        val pelaDireita = beira == NavigationEvent.EDGE_RIGHT
        lado = if (jeito == Jeito.ABAS) (if (beira == null) abas!! else if (pelaDireita) 1 else -1) else if (pelaDireita) -1 else 1
    }

    internal val entrar: Troca.() -> EnterTransition = { anotar(voltando = false, null); EnterTransition.None }
    internal val voltarEntrando: Troca.() -> EnterTransition = { anotar(voltando = true, null); EnterTransition.None }
    internal val gestoEntrando: Troca.(Int) -> EnterTransition = { beira -> anotar(voltando = true, beira); EnterTransition.None }

    // O folheto fica inteiro até a outra tela cobrir: se sumisse junto, o cartão piscaria. Nas outras passagens, quem sai espera a que chega pousar.
    internal val sair: Troca.() -> ExitTransition = { if (jeito == Jeito.FOLHETO) fadeOut(tween(90, delayMillis = 310)) else ExitTransition.KeepUntilTransitionsFinished }
    internal val voltarSaindo: Troca.() -> ExitTransition = { if (jeito == Jeito.FOLHETO) fadeOut(tween(100, delayMillis = 300)) else ExitTransition.KeepUntilTransitionsFinished }
    internal val gestoSaindo: Troca.(Int) -> ExitTransition = { voltarSaindo(this) }

    /** Em larguras de tela: 0 é o lugar dela. */
    internal fun lugar(situacao: EnterExitState): Float = when (situacao) {
        EnterExitState.Visible -> 0f
        EnterExitState.PreEnter -> when (jeito) { Jeito.AVANCAR, Jeito.ABAS -> lado.toFloat(); Jeito.VOLTAR -> -lado * RECUO; else -> 0f }
        EnterExitState.PostExit -> when (jeito) { Jeito.AVANCAR -> -lado * RECUO; Jeito.ABAS -> -lado.toFloat(); Jeito.VOLTAR -> lado.toFloat(); else -> 0f }
    }

    internal fun ritmo(): FiniteAnimationSpec<Float> = when {
        // O dedo já dá o ritmo. Solto, a tela segue na mesma toada até o fim.
        comDedo -> tween(300, easing = LinearEasing)
        jeito == Jeito.URGENTE -> tween(240, easing = DESLIZAR)
        jeito == Jeito.FOLHETO -> tween(CAPA)
        jeito == Jeito.ABAS -> tween(360, easing = DESLIZAR)
        else -> tween(420, easing = DESLIZAR)
    }

    /** A tela da frente, quando [lugar] é dela; a de trás e as abas dão falso. */
    internal fun naFrente(lugar: Float) = jeito != Jeito.ABAS && lugar * lado > 0f

    /** Quanto a tela da frente já cobre a de trás, que está em [lugar]. */
    internal fun coberta(lugar: Float) = if (jeito == Jeito.ABAS || lugar * lado >= 0f) 0f else (abs(lugar) / RECUO).coerceAtMost(1f)

    companion object {
        /** O quanto a tela de trás anda: menos que a da frente, o que dá a impressão de fundo. */
        internal const val RECUO = 0.28f
    }
}

private val LocalPassagem = staticCompositionLocalOf<Passagem> { error("Toda tela mora num Palco") }

/** Onde as telas se trocam. O mesmo no app e por cima da tela de bloqueio: SOCORRO abre na hora nos dois. */
@Composable
fun Palco(navegacao: NavHostController, inicio: String, passagem: Passagem = remember { Passagem() }, telas: NavGraphBuilder.() -> Unit) = CompositionLocalProvider(LocalPassagem provides passagem) {
    NavHost(
        navegacao, startDestination = inicio, modifier = Modifier.fillMaxSize(),
        enterTransition = passagem.entrar, exitTransition = passagem.sair, popEnterTransition = passagem.voltarEntrando, popExitTransition = passagem.voltarSaindo,
        predictivePopEnterTransition = passagem.gestoEntrando, predictivePopExitTransition = passagem.gestoSaindo, builder = telas,
    )
}

/** Toda tela do app entra por aqui, para andar como as outras. */
fun NavGraphBuilder.tela(rota: String, conteudo: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit) =
    composable(rota) { entrada -> Folha(lembrarLugar()) { conteudo(entrada) } }

/** Tela de aba: sabe quanto a barra flutuante cobre do pé e conta à barra onde está. */
fun NavGraphBuilder.aba(aba: Aba, conteudo: @Composable () -> Unit) = composable(aba.rota) {
    val abas = LocalPassagem.current.abas; val lugar = lembrarLugar()
    DisposableEffect(lugar) { abas[aba] = lugar; onDispose { if (abas[aba] === lugar) abas.remove(aba) } }
    val deLado = telaDeTablet()
    Folha(lugar) { CompositionLocalProvider(LocalEspacoDaBarra provides if (deLado) 0.dp else ESPACO_DA_BARRA, LocalEspacoDoTrilho provides if (deLado) ESPACO_DO_TRILHO else 0.dp, content = conteudo) }
}

@Composable
private fun AnimatedVisibilityScope.lembrarLugar(): State<Float> = LocalPassagem.current.let { passagem -> transition.animateFloat({ passagem.ritmo() }, "lugar") { passagem.lugar(it) } }

/** É só desenho: enquanto a folha anda, nada dentro dela é medido nem montado de novo. */
@Composable
private fun AnimatedVisibilityScope.Folha(lugar: State<Float>, conteudo: @Composable () -> Unit) {
    val passagem = LocalPassagem.current
    val subida = transition.animateFloat({ passagem.ritmo() }, "subida") { if (it == EnterExitState.PreEnter && passagem.jeito == Jeito.URGENTE) 1f else 0f }
    val beira = MaterialTheme.colorScheme.outlineVariant
    val sombra = LocalPaleta.current.sombra
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val onde = lugar.value
            translationX = onde * size.width; translationY = subida.value * SUBIDA.toPx()
            if (passagem.naFrente(onde)) { clip = true; shape = RoundedCornerShape(raio(onde, size.width)) }
        }.drawWithContent {
            drawContent()
            val onde = lugar.value; val coberta = passagem.coberta(onde)
            if (coberta > 0f) drawRect(Color.Black, alpha = coberta * sombra)
            // No preto puro, a folha da frente só se distingue da de trás por esta linha.
            else if (passagem.naFrente(onde)) drawRoundRect(beira, cornerRadius = CornerRadius(raio(onde, size.width)), style = Stroke(1.5.dp.toPx()))
        },
    ) { conteudo() }
}

/** Cantos de folha solta enquanto anda. Nunca maiores do que falta para pousar: assim os do outro lado ficam sempre fora da tela. */
internal fun Density.raio(lugar: Float, largura: Float) = minOf(CANTO.toPx(), abs(lugar) * largura)

private val CANTO = 34.dp
private val SUBIDA = 22.dp

/** O cartão de assunto tocado por último no Início: onde estão o papel e a gravura dele, medidos do canto do app. */
class CartaoDeOrigem {
    internal var tema by mutableStateOf<Tema?>(null)
    internal var recemTocado = false
    /** Só existe enquanto a tela do assunto está aberta. */
    internal var passagem by mutableStateOf<PassagemDaCapa?>(null)
    internal var papel = Rect.Zero
    internal var gravura = Rect.Zero
}

val LocalCartaoDeOrigem = staticCompositionLocalOf { CartaoDeOrigem() }

private fun LayoutCoordinates.noApp(): Rect? = if (isAttached) findRootCoordinates().localBoundingBoxOf(this, clipBounds = false) else null

/** Um cartão de assunto do Início. Guarda onde está sem avisar ninguém: rolar a lista não refaz nada. */
class CartaoDeAssunto(private val tema: Tema, private val origem: CartaoDeOrigem) {
    private var lugarDoPapel: LayoutCoordinates? = null
    private var lugarDaGravura: LayoutCoordinates? = null
    /** Enquanto o papel dele viaja, o cartão deixa o lugar vazio. */
    val papel = Modifier.onPlaced { lugarDoPapel = it; reposto() }.graphicsLayer { alpha = if (origem.tema == tema && (origem.passagem?.parte?.value ?: 0f) > 0.02f) 0f else 1f }
    val gravura = Modifier.onPlaced { lugarDaGravura = it; reposto() }

    fun tocado() { origem.tema = tema; origem.recemTocado = true; reposto() }

    /** Na volta, o Início pode ter mudado por cima: vale o lugar novo. */
    private fun reposto() {
        if (origem.tema != tema) return
        lugarDoPapel?.noApp()?.let { origem.papel = it }; lugarDaGravura?.noApp()?.let { origem.gravura = it }
    }
}

@Composable
fun lembrarCartao(tema: Tema): CartaoDeAssunto = LocalCartaoDeOrigem.current.let { origem -> remember(tema, origem) { CartaoDeAssunto(tema, origem) } }

/**
 * A capa de um assunto nasce do cartão tocado e cresce até o alto da tela; na volta, encolhe até ele, também acompanhando o dedo no gesto de voltar.
 * É só desenho: nada é medido de novo a cada quadro.
 */
class PassagemDaCapa(private val origem: CartaoDeOrigem, internal val parte: State<Float>, private val fundo: State<Float>, private val chegada: State<Float>) {
    private var papel: LayoutCoordinates? = null
    private var gravura: LayoutCoordinates? = null

    /** Tudo o que não é a capa chega e some em volta dela, e só com o fundo já fechado: as letras das duas telas nunca se misturam. */
    fun resto(): Modifier = Modifier.graphicsLayer { alpha = chegada.value; translationY = (1f - chegada.value) * 28.dp.toPx() }

    fun fundo(cor: Color): Modifier = Modifier.drawBehind { drawRect(cor, alpha = fundo.value) }

    /** O papel por trás da capa, desenhado onde ele está agora. */
    fun papel(cor: Color): Modifier = Modifier.onPlaced { papel = it }.drawBehind {
        val agora = onde(size)
        drawRoundRect(cor, agora.topLeft, agora.size, CornerRadius(lerp(26.dp, 32.dp, parte.value).toPx()))
    }

    /** As letras viajam com o papel e só aparecem quando já cabem nele. */
    fun letras(): Modifier = Modifier.graphicsLayer {
        val quanto = parte.value
        if (quanto < 1f) onde(Size.Zero).let { translationX = it.left; translationY = it.top; alpha = ((quanto - 0.6f) / 0.4f).coerceIn(0f, 1f) }
    }

    fun gravura(): Modifier = Modifier.onPlaced { gravura = it }.graphicsLayer {
        val quanto = parte.value; val aqui = gravura?.noApp() ?: return@graphicsLayer
        if (quanto >= 1f) return@graphicsLayer
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = lerp(origem.gravura.width / aqui.width, 1f, quanto); scaleY = scaleX
        translationX = (origem.gravura.left - aqui.left) * (1f - quanto); translationY = (origem.gravura.top - aqui.top) * (1f - quanto)
    }

    private fun onde(tamanho: Size): Rect {
        val inteira = Rect(Offset.Zero, tamanho); val aqui = papel?.noApp()
        return if (aqui == null || parte.value >= 1f) inteira else lerp(origem.papel.translate(-aqui.topLeft), inteira, parte.value)
    }
}

/** Nulo quando a capa não vem de um cartão: ela já aparece no lugar. */
val LocalPassagemDaCapa = staticCompositionLocalOf<PassagemDaCapa?> { null }

/** Quem sai do assunto volta ao Início, em vez de seguir para um guia. No gesto de voltar, a tela atual ainda é o próprio assunto. */
private fun NavController.voltandoAoInicio(): Boolean {
    val atual = currentDestination?.route
    return atual == Rota.INICIO || atual == ROTA_DO_TEMA && previousBackStackEntry?.destination?.route == Rota.INICIO
}

@Composable
fun AnimatedVisibilityScope.CapaQueCresce(tema: Tema, navegacao: NavController, conteudo: @Composable () -> Unit) {
    val origem = LocalCartaoDeOrigem.current
    val veioDeCartao = remember { origem.tema == tema && !origem.papel.isEmpty && !origem.gravura.isEmpty }
    // Só o toque faz a capa nascer do cartão: na volta de um guia, ela já está no lugar.
    val nascendo = remember { (veioDeCartao && origem.recemTocado).also { origem.recemTocado = false } }
    val comDedo = remember(transition.targetState) { transition.targetState == EnterExitState.PostExit && navegacao.currentDestination?.route == ROTA_DO_TEMA }
    // Com o dedo, a capa anda no passo dele; sem ele, sai depressa e pousa devagar.
    val parte = transition.animateFloat({ tween(CAPA, easing = if (comDedo) LinearOutSlowInEasing else DESLIZAR) }, "capa") { navegacao.quantoDaCapa(it, nascendo) }
    val fundo = transition.animateFloat({ if (targetState == EnterExitState.PostExit) tween(110, delayMillis = 75, easing = LinearEasing) else tween(80, easing = LinearEasing) }, "fundo") { navegacao.quantoDaCapa(it, nascendo) }
    val chegada = transition.animateFloat({ if (targetState == EnterExitState.PostExit) tween(70, easing = LinearEasing) else tween(310, delayMillis = 70, easing = DESLIZAR) }, "chegada") { navegacao.quantoDaCapa(it, nascendo) }
    val passagem = remember { if (veioDeCartao) PassagemDaCapa(origem, parte, fundo, chegada) else null }
    DisposableEffect(passagem) { origem.passagem = passagem; onDispose { if (origem.passagem === passagem) origem.passagem = null } }
    CompositionLocalProvider(LocalPassagemDaCapa provides passagem, content = conteudo)
}

/** Quanto dura o cartão que cresce e vira a tela, em milissegundos. */
private const val CAPA = 400

/** 0 no cartão, 1 na tela. */
private fun NavController.quantoDaCapa(situacao: EnterExitState, nascendo: Boolean): Float = when (situacao) {
    EnterExitState.PreEnter -> if (nascendo) 0f else 1f
    EnterExitState.Visible -> 1f
    EnterExitState.PostExit -> if (voltandoAoInicio()) 0f else 1f
}
