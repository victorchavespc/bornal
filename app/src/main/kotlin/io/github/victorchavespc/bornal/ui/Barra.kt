package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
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

/** O que a barra flutuante cobre do pé das telas de aba. */
internal val ESPACO_DA_BARRA = ALTURA + FOLGA

private val LARGURA_DO_TRILHO = 88.dp

/** O que o trilho de abas do tablet cobre do lado esquerdo. */
internal val ESPACO_DO_TRILHO = LARGURA_DO_TRILHO + FOLGA * 2

/**
 * Fica por cima das telas, uma só para as cinco abas: na troca de aba ela não sai do lugar, e o fundo escolhido desliza de uma para a outra.
 * Quando outra tela cobre a aba, a barra é coberta junto, como se fosse parte dela.
 */
@Composable
fun BarraDeAbas(atual: Aba?, passagem: Passagem, controle: ControleDaBarra, modifier: Modifier = Modifier, aoEscolher: (Aba) -> Unit) {
    var ultima by remember { mutableStateOf(atual ?: Aba.KIT) }
    // No gesto de voltar, a aba de baixo já aparece antes de ser a atual.
    val aVista = atual ?: passagem.abas.keys.takeIf { passagem.jeito == Jeito.AVANCAR || passagem.jeito == Jeito.VOLTAR }?.let { if (ultima in it) ultima else it.firstOrNull() }
    if (aVista != null) ultima = aVista
    val recolhida = controle.recolhida && ultima == Aba.MAPA
    // Só desliza sozinha quando não há tela andando com ela: ao abrir um assunto e ao recolher no mapa.
    val memoria = remember { booleanArrayOf(false) }
    val sozinha = recolhida || memoria[0] || passagem.jeito == Jeito.FOLHETO
    SideEffect { memoria[0] = recolhida }
    if (telaDeTablet()) {
        val fora = with(LocalDensity.current) { -ESPACO_DO_TRILHO.roundToPx() }
        AnimatedVisibility(
            aVista != null && !recolhida, Modifier.fillMaxSize().cobertaComA(ultima, atual != null, passagem),
            enter = if (sozinha) slideInHorizontally(tween(340, easing = DESLIZAR)) { fora } else EnterTransition.None,
            exit = if (sozinha) slideOutHorizontally(tween(200, easing = SAIR)) { fora } else ExitTransition.None,
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = FOLGA, top = FOLGA, bottom = FOLGA), contentAlignment = Alignment.CenterStart) { Trilho(ultima, aoEscolher) }
        }
        return
    }
    AnimatedVisibility(
        aVista != null && !recolhida, modifier.cobertaComA(ultima, atual != null, passagem),
        enter = if (sozinha) slideInVertically(tween(340, easing = DESLIZAR)) { it } else EnterTransition.None,
        exit = if (sozinha) slideOutVertically(tween(200, easing = SAIR)) { it } else ExitTransition.None,
    ) {
        val fundo = MaterialTheme.colorScheme.background
        // Sobre o mapa a barra flutua solta; nas listas, o conteúdo some aos poucos atrás dela.
        val veu = animateFloatAsState(if (ultima == Aba.MAPA) 0f else 1f, tween(200), label = "véu da barra")
        val papel = remember(fundo) { Brush.verticalGradient(0f to fundo.copy(alpha = 0f), 0.45f to fundo.copy(alpha = 0.92f), 1f to fundo) }
        Box(
            Modifier.fillMaxWidth().drawBehind { drawRect(papel, alpha = veu.value) }.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = FOLGA),
            contentAlignment = Alignment.Center,
        ) { Abas(ultima, aoEscolher) }
    }
}

/** Anda e escurece com a [aba], e some por baixo da folha que a cobre, cantos incluídos. */
@Composable
private fun Modifier.cobertaComA(aba: Aba, emAba: Boolean, passagem: Passagem): Modifier {
    val sombra = LocalPaleta.current.sombra
    val folha = remember { Path() }
    fun lugar() = if (passagem.jeito == Jeito.ABAS) 0f else passagem.abas[aba]?.value ?: 0f
    // A troca de tela e o aviso dela chegam em quadros diferentes: sem nenhuma aba em cena, ou com SOCORRO já aberto, não há barra a mostrar.
    fun coberta() = if (passagem.abas.isEmpty() || !emAba && passagem.jeito == Jeito.URGENTE) 1f else passagem.coberta(lugar())
    return drawWithContent {
        val coberta = coberta()
        if (coberta == 0f) drawContent()
        else if (coberta < 1f) {
            val canto = CornerRadius(raio(1f - coberta, size.width)); val beira = size.width * (1f - coberta) * passagem.lado
            folha.rewind(); folha.addRoundRect(RoundRect(beira, -size.height * 4, beira + size.width, size.height, canto))
            clipPath(folha, ClipOp.Difference) { this@drawWithContent.drawContent() }
        }
    }.graphicsLayer {
        translationX = lugar() * size.width
        if (coberta() > 0f) compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithContent {
        drawContent()
        val coberta = coberta()
        if (coberta > 0f) drawRect(Color.Black, alpha = coberta * sombra, blendMode = BlendMode.SrcAtop)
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

/** As mesmas abas, de pé, para o polegar esquerdo de quem segura o tablet com as duas mãos. */
@Composable
internal fun Trilho(atual: Aba, aoEscolher: (Aba) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val toque = LocalHapticFeedback.current
    // Com letra grande e pouca altura, as cinco dividem o que houver.
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val altura = minOf(76.dp, (maxHeight - 12.dp) / Aba.entries.size)
        Surface(
            Modifier.width(LARGURA_DO_TRILHO), RoundedCornerShape(30.dp), cores.surfaceContainerHigh, shadowElevation = 6.dp,
            border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else BorderStroke(1.dp, cores.outlineVariant),
        ) {
            val nomes = Aba.entries.map { stringResource(it.nome) }
            val letra = medirAbas(nomes, (LARGURA_DO_TRILHO - 12.dp) * nomes.size, iguais = true).first
            val comeco = animateDpAsState(altura * atual.ordinal, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "aba do trilho")
            Column(
                Modifier.padding(6.dp).selectableGroup()
                    .drawBehind { drawRoundRect(cores.primaryContainer, Offset(0f, comeco.value.toPx()), Size(size.width, altura.toPx()), CornerRadius(24.dp.toPx())) },
            ) {
                Aba.entries.forEachIndexed { i, aba ->
                    val escolhida = aba == atual
                    val cor = if (escolhida) cores.onPrimaryContainer else cores.onSurfaceVariant
                    Column(
                        Modifier.fillMaxWidth().height(altura).clip(RoundedCornerShape(24.dp)).selectable(escolhida, role = Role.Tab) { if (!escolhida) { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoEscolher(aba) } },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Icon(painterResource(aba.icone), null, Modifier.size(28.dp), tint = cor)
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
private fun medirAbas(nomes: List<String>, largura: Dp, iguais: Boolean = false): Pair<TextStyle, List<Dp>> {
    val medidor = rememberTextMeasurer()
    val medidas = LocalDensity.current
    val base = MaterialTheme.typography.labelMedium
    return remember(nomes, largura, medidas, base, iguais) {
        with(medidas) {
            val maior = minOf(12.5.sp.toPx(), 13.5.dp.toPx())
            fun ocupam(letra: Float) = nomes.map { medidor.measure(it, base.copy(fontSize = letra.toSp()), softWrap = false, maxLines = 1).size.width.toDp() }
            fun larguras(letra: Float) = ocupam(letra).map { (it + 14.dp).coerceAtLeast(50.dp) }
            var letra = maior
            fun falta(letra: Float) = if (iguais) ocupam(letra).max() > largura / nomes.size else larguras(letra).fold(0.dp, Dp::plus) > largura
            while (letra > maior * 0.7f && falta(letra)) letra *= 0.97f
            val precisam = larguras(letra); val sobra = (largura - precisam.fold(0.dp, Dp::plus)) / nomes.size
            base.copy(fontSize = letra.toSp(), lineHeight = (letra * 1.2f).toSp()) to precisam.map { it + sobra }
        }
    }
}
