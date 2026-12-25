package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.victorchavespc.bornal.R

/** As cinco telas da barra de baixo, na ordem em que aparecem. */
enum class Aba(val rota: String, @param:StringRes val nome: Int, @param:DrawableRes val icone: Int) {
    KIT(Rota.INICIO, R.string.aba_kit, R.drawable.ic_kit),
    BIBLIOTECA(Rota.BIBLIOTECA, R.string.aba_biblioteca, R.drawable.ic_biblioteca),
    MAPA(Rota.MAPA, R.string.aba_mapa, R.drawable.ic_mapa),
    PERGUNTAR(Rota.PERGUNTAR, R.string.aba_perguntar, R.drawable.ic_perguntar),
    FERRAMENTAS(Rota.FERRAMENTAS, R.string.aba_ferramentas, R.drawable.ic_ferramentas),
    ;

    companion object {
        fun de(rota: String?): Aba? = entries.firstOrNull { it.rota == rota }
    }
}

private val ALTURA = 64.dp
private val FOLGA = 10.dp

/** Uma tela que pode precisar da altura toda, como o mapa durante a navegação, recolhe a barra por aqui. */
class ControleDaBarra { var recolhida by mutableStateOf(false) }

val LocalControleDaBarra = staticCompositionLocalOf { ControleDaBarra() }

/** Tela de aba: sabe quanto a barra flutuante cobre do pé. */
fun NavGraphBuilder.aba(aba: Aba, conteudo: @Composable () -> Unit) = composable(aba.rota) {
    CompositionLocalProvider(LocalEspacoDaBarra provides ALTURA + FOLGA, content = conteudo)
}

/** Fica por cima das telas, uma só para as cinco abas: nada pisca na troca, e o fundo escolhido desliza de uma para a outra. */
@Composable
fun BarraDeAbas(atual: Aba?, recolhida: Boolean, modifier: Modifier = Modifier, aoEscolher: (Aba) -> Unit) {
    var ultima by remember { mutableStateOf(atual ?: Aba.KIT) }
    if (atual != null) ultima = atual
    AnimatedVisibility(
        atual != null && !recolhida, modifier,
        enter = slideInVertically(tween(260, easing = CHEGAR)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(180, easing = SAIR)) { it } + fadeOut(tween(140)),
    ) {
        val fundo = MaterialTheme.colorScheme.background
        // Sobre o mapa a barra flutua solta; nas listas, o conteúdo some aos poucos atrás dela.
        val veu = if (ultima == Aba.MAPA) Modifier else Modifier.background(Brush.verticalGradient(0f to fundo.copy(alpha = 0f), 0.45f to fundo.copy(alpha = 0.92f), 1f to fundo))
        Box(Modifier.fillMaxWidth().then(veu).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = FOLGA), contentAlignment = Alignment.Center) {
            Abas(ultima, aoEscolher)
        }
    }
}

@Composable
internal fun Abas(atual: Aba, aoEscolher: (Aba) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val toque = LocalHapticFeedback.current
    Surface(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().height(ALTURA), CircleShape, cores.surfaceContainerHigh, shadowElevation = 6.dp,
        border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else BorderStroke(1.dp, cores.outlineVariant),
    ) {
        BoxWithConstraints(Modifier.padding(5.dp)) {
            val nomes = Aba.entries.map { stringResource(it.nome) }
            val (letra, larguras) = medirAbas(nomes, maxWidth)
            val comeco = animateDpAsState(larguras.take(atual.ordinal).fold(0.dp, Dp::plus), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "começo da aba")
            val largura = animateDpAsState(larguras[atual.ordinal], MaterialTheme.motionScheme.defaultSpatialSpec(), label = "largura da aba")
            Row(
                Modifier.fillMaxWidth().fillMaxHeight().selectableGroup()
                    .drawBehind { drawRoundRect(cores.primaryContainer, Offset(comeco.value.toPx(), 0f), Size(largura.value.toPx(), size.height), CornerRadius(size.height / 2)) },
            ) {
                Aba.entries.forEachIndexed { i, aba ->
                    val escolhida = aba == atual
                    val cor = if (escolhida) cores.onPrimaryContainer else cores.onSurfaceVariant
                    Column(
                        Modifier.width(larguras[i]).fillMaxHeight().clip(CircleShape).selectable(escolhida, role = Role.Tab) { if (!escolhida) { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoEscolher(aba) } },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                    ) {
                        Icon(painterResource(aba.icone), null, Modifier.size(25.dp), tint = cor)
                        Text(nomes[i], style = letra, color = cor, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/**
 * A letra e a largura de cada aba. Nome comprido ganha mais espaço que nome curto, e a folga que sobra é igual para todos;
 * se nem assim couber, em tela estreita ou com letra grande, a letra diminui o necessário.
 */
@Composable
private fun medirAbas(nomes: List<String>, largura: Dp): Pair<TextStyle, List<Dp>> {
    val medidor = rememberTextMeasurer()
    val medidas = LocalDensity.current
    val base = MaterialTheme.typography.labelMedium
    return remember(nomes, largura, medidas, base) {
        with(medidas) {
            val maior = minOf(12.5.sp.toPx(), 13.5.dp.toPx())
            fun ocupam(letra: Float) = nomes.map { medidor.measure(it, base.copy(fontSize = letra.toSp()), softWrap = false, maxLines = 1).size.width.toDp() }
            fun larguras(letra: Float) = ocupam(letra).map { (it + 14.dp).coerceAtLeast(50.dp) }
            var letra = maior
            while (letra > maior * 0.7f && larguras(letra).fold(0.dp, Dp::plus) > largura) letra *= 0.97f
            val precisam = larguras(letra); val sobra = (largura - precisam.fold(0.dp, Dp::plus)) / nomes.size
            base.copy(fontSize = letra.toSp(), lineHeight = (letra * 1.2f).toSp()) to precisam.map { it + sobra }
        }
    }
}

/** Quem chega começa depressa e pousa devagar; quem sai só acelera. */
private val CHEGAR = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val SAIR = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

private typealias Passagem = AnimatedContentTransitionScope<NavBackStackEntry>

/**
 * As passagens entre telas. Entrar numa tela é ir para a direita, voltar é ir para a esquerda; entre abas, um deslize curto para o lado da aba.
 * Todas duram menos de três décimos e aceitam toque no meio. Em SOCORRO não há deslize: a tela aparece.
 */
object Passagens {
    private fun rota(entrada: NavBackStackEntry) = entrada.destination.route.orEmpty()
    private fun urgente(rota: String) = rota.startsWith(Rota.SOCORRO) || rota.startsWith(Rota.PASSOS) || rota == Ferramenta.RCP.rota
    /** Para que lado fica a aba de destino, ou nulo quando a troca não é entre abas. */
    private fun Passagem.lado(): Int? { val de = Aba.de(rota(initialState)); val para = Aba.de(rota(targetState)); return if (de == null || para == null) null else para.compareTo(de).coerceIn(-1, 1) }

    val entrar: Passagem.() -> EnterTransition = {
        val lado = lado()
        when {
            urgente(rota(targetState)) -> fadeIn(tween(90))
            lado != null -> slideInHorizontally(tween(280, easing = CHEGAR)) { lado * it / 12 } + fadeIn(tween(170, delayMillis = 30))
            else -> slideInHorizontally(tween(290, easing = CHEGAR)) { it / 4 } + fadeIn(tween(140))
        }
    }
    val sair: Passagem.() -> ExitTransition = {
        when {
            urgente(rota(targetState)) -> fadeOut(tween(120))
            lado() != null -> fadeOut(tween(110))
            else -> slideOutHorizontally(tween(290, easing = CHEGAR)) { -it / 10 } + fadeOut(tween(110, delayMillis = 180))
        }
    }
    val voltarEntrando: Passagem.() -> EnterTransition = {
        val lado = lado()
        if (lado != null) slideInHorizontally(tween(280, easing = CHEGAR)) { lado * it / 12 } + fadeIn(tween(170, delayMillis = 30))
        else slideInHorizontally(tween(260, easing = CHEGAR)) { -it / 10 } + fadeIn(tween(120))
    }
    val voltarSaindo: Passagem.() -> ExitTransition = {
        if (lado() != null) fadeOut(tween(110))
        else slideOutHorizontally(tween(240)) { it / 4 } + fadeOut(tween(170, delayMillis = 40))
    }
}
