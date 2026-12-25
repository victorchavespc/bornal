package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigationevent.NavigationEvent
import io.github.victorchavespc.bornal.nucleo.Tema

/** O endereço de um assunto, como o Navigation o conhece. */
const val ROTA_DO_TEMA = "${Rota.TEMA}/{tema}"

/** Quem chega começa depressa e pousa devagar; quem sai só acelera. */
internal val CHEGAR = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
internal val SAIR = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

private typealias Passagem = AnimatedContentTransitionScope<NavBackStackEntry>

/**
 * As passagens entre telas. Entrar numa tela é ir para a direita, voltar é ir para a esquerda; entre abas, um deslize curto para o lado da aba.
 * Todas duram perto de três décimos e aceitam toque no meio. Em SOCORRO não há deslize: a tela aparece.
 */
object Passagens {
    private fun rota(entrada: NavBackStackEntry) = entrada.destination.route.orEmpty()
    private fun urgente(rota: String) = rota.startsWith(Rota.SOCORRO) || rota.startsWith(Rota.PASSOS) || rota == Ferramenta.RCP.rota
    /** Para que lado fica a aba de destino, ou nulo quando a troca não é entre abas. */
    private fun Passagem.lado(): Int? { val de = Aba.de(rota(initialState)); val para = Aba.de(rota(targetState)); return if (de == null || para == null) null else para.compareTo(de).coerceIn(-1, 1) }

    /** Do Início para um assunto, ou de volta: quem se mexe é a capa, e as telas ficam paradas. */
    private fun Passagem.folheto(): Boolean = setOf(rota(initialState), rota(targetState)).let { Rota.INICIO in it && ROTA_DO_TEMA in it }

    val entrar: Passagem.() -> EnterTransition = {
        val lado = lado()
        when {
            urgente(rota(targetState)) -> fadeIn(tween(90))
            // A própria tela aparece aos poucos por trás do papel, que já nasce inteiro: ver PassagemDaCapa.
            folheto() -> EnterTransition.None
            lado != null -> slideInHorizontally(tween(280, easing = CHEGAR)) { lado * it / 12 } + fadeIn(tween(170, delayMillis = 30))
            else -> slideInHorizontally(tween(290, easing = CHEGAR)) { it / 4 } + fadeIn(tween(140))
        }
    }
    val sair: Passagem.() -> ExitTransition = {
        when {
            urgente(rota(targetState)) -> fadeOut(tween(120))
            // Fica inteira por baixo até a outra cobrir: se sumisse junto, o cartão piscaria.
            folheto() -> fadeOut(tween(90, delayMillis = 200))
            lado() != null -> fadeOut(tween(110))
            else -> slideOutHorizontally(tween(290, easing = CHEGAR)) { -it / 10 } + fadeOut(tween(110, delayMillis = 180))
        }
    }
    val voltarEntrando: Passagem.() -> EnterTransition = {
        val lado = lado()
        when {
            folheto() -> EnterTransition.None
            lado != null -> slideInHorizontally(tween(280, easing = CHEGAR)) { lado * it / 12 } + fadeIn(tween(170, delayMillis = 30))
            else -> slideInHorizontally(tween(260, easing = CHEGAR)) { -it / 10 } + fadeIn(tween(120))
        }
    }
    val voltarSaindo: Passagem.() -> ExitTransition = {
        when {
            // A capa some por último, já pousada em cima do cartão.
            folheto() -> fadeOut(tween(100, delayMillis = 200))
            lado() != null -> fadeOut(tween(110))
            else -> slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(170, delayMillis = 40))
        }
    }

    /** No gesto de voltar, a tela de cima encolhe para o lado do dedo e deixa ver a de baixo. */
    val gestoEntrando: Passagem.(Int) -> EnterTransition = { if (folheto()) EnterTransition.None else fadeIn(tween(200, easing = LinearEasing), initialAlpha = 0.5f) }
    val gestoSaindo: Passagem.(Int) -> ExitTransition = { beira ->
        val lado = if (beira == NavigationEvent.EDGE_RIGHT) -1 else 1
        if (folheto()) voltarSaindo(this)
        else scaleOut(tween(300, easing = LinearOutSlowInEasing), 0.86f) + slideOutHorizontally(tween(300, easing = LinearOutSlowInEasing)) { lado * it / 16 } + fadeOut(tween(110, delayMillis = 190))
    }
}

/** Onde as telas se trocam. O mesmo no app e por cima da tela de bloqueio: SOCORRO abre na hora nos dois. */
@Composable
fun Palco(navegacao: NavHostController, inicio: String, telas: NavGraphBuilder.() -> Unit) = NavHost(
    navegacao, startDestination = inicio, modifier = Modifier.fillMaxSize(),
    enterTransition = Passagens.entrar, exitTransition = Passagens.sair, popEnterTransition = Passagens.voltarEntrando, popExitTransition = Passagens.voltarSaindo,
    predictivePopEnterTransition = Passagens.gestoEntrando, predictivePopExitTransition = Passagens.gestoSaindo, builder = telas,
)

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
class PassagemDaCapa(private val origem: CartaoDeOrigem, internal val parte: State<Float>, private val chegada: State<Float>) {
    private var papel: LayoutCoordinates? = null
    private var gravura: LayoutCoordinates? = null

    /** Tudo o que não é a capa aparece e some aos poucos em volta dela. */
    fun resto(): Modifier = Modifier.graphicsLayer { alpha = chegada.value }

    fun fundo(cor: Color): Modifier = Modifier.drawBehind { drawRect(cor, alpha = chegada.value) }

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
    val parte = transition.animateFloat({ tween(300, easing = if (comDedo) LinearOutSlowInEasing else CHEGAR) }, "capa") { navegacao.quantoDaCapa(it, nascendo) }
    val chegada = transition.animateFloat({ tween(if (targetState == EnterExitState.PostExit) 170 else 130, easing = LinearEasing) }, "chegada") { navegacao.quantoDaCapa(it, nascendo) }
    val passagem = remember { if (veioDeCartao) PassagemDaCapa(origem, parte, chegada) else null }
    DisposableEffect(passagem) { origem.passagem = passagem; onDispose { if (origem.passagem === passagem) origem.passagem = null } }
    CompositionLocalProvider(LocalPassagemDaCapa provides passagem, content = conteudo)
}

/** 0 no cartão, 1 na tela. */
private fun NavController.quantoDaCapa(situacao: EnterExitState, nascendo: Boolean): Float = when (situacao) {
    EnterExitState.PreEnter -> if (nascendo) 0f else 1f
    EnterExitState.Visible -> 1f
    EnterExitState.PostExit -> if (voltandoAoInicio()) 0f else 1f
}
