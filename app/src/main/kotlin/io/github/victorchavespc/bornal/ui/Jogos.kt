package io.github.victorchavespc.bornal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.jogos.Casa
import io.github.victorchavespc.bornal.nucleo.jogos.coluna
import io.github.victorchavespc.bornal.nucleo.jogos.fila

/** Madeira de dia, mais funda no escuro; preto e branco no sol; só vermelho na visão noturna. */
class CoresDaMesa(val clara: Color, val escura: Color, val branca: Color, val preta: Color, val tracoDaBranca: Color, val tracoDaPreta: Color, val ultimo: Color, val marca: Color)

val coresDaMesa: CoresDaMesa @Composable get() = when (LocalPaleta.current) {
    Paleta.CLARA -> CoresDaMesa(Color(0xFFF1E3C6), Color(0xFFB88D62), Color(0xFFFFFCF3), Color(0xFF2A211B), Color(0xFF2A211B), Color(0xFFF1E3C6), Color(0x80F2B21E), Color(0xFF14432D))
    Paleta.ESCURA -> CoresDaMesa(Color(0xFFA08C70), Color(0xFF5E4934), Color(0xFFFBF4E4), Color(0xFF15110D), Color(0xFF15110D), Color(0xFFDCCBAC), Color(0x73F2C25E), Color(0xFFB9F6CA))
    Paleta.SOL -> CoresDaMesa(Color.White, Color(0xFFA6A6A6), Color.White, Color.Black, Color.Black, Color.White, Color(0x59000000), Color.Black)
    Paleta.LUZ_VERMELHA -> CoresDaMesa(Color(0xFF5C0E0E), Color(0xFF2B0404), Color(0xFFE83434), Color.Black, Color.Black, Color(0xFFE83434), Color(0x59E83434), Color(0xFFFF6B6B))
}

/**
 * A moldura de todo jogo: a mesa em cima e o que se diz e se escolhe embaixo; em tela larga, ao lado.
 * [reserva] é a altura que o resto da tela precisa quando a mesa está sozinha no alto.
 */
@Composable
fun TelaDeJogo(
    titulo: String, aoVoltar: () -> Unit, regras: String, aoDesfazer: (() -> Unit)?, aoRecomecar: () -> Unit, mesa: @Composable () -> Unit, reserva: Dp = 120.dp, quadrada: Boolean = true, resto: @Composable ColumnScope.() -> Unit,
) = Tela(
    titulo, aoVoltar, comTituloGrande = false, largura = LARGURA_LARGA,
    acoes = {
        BotaoRedondo(R.drawable.ic_desfazer, stringResource(R.string.jogo_desfazer), habilitado = aoDesfazer != null) { aoDesfazer?.invoke() }
        BotaoRedondo(R.drawable.ic_atualizar, stringResource(R.string.jogo_novo), aoTocar = aoRecomecar)
    },
) {
    val janela = LocalWindowInfo.current.containerDpSize
    // Em pé, mesmo no tablet, a mesa fica em cima e maior; ao lado, só com a tela deitada.
    val aoLado = janela.width > janela.height && janela.width - LocalEspacoDoTrilho.current - 32.dp >= DUAS_COLUNAS * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val maior = if (quadrada) (janela.height - if (aoLado) 120.dp else reserva).coerceIn(248.dp, LARGURA_DA_MESA) else LARGURA_DA_MESA
    val doJogo: @Composable ColumnScope.() -> Unit = { Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = maior).fillMaxWidth()) { mesa() } }
    val doResto: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = LARGURA_DA_MESA).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            resto()
            Cartao(stringResource(R.string.jogo_como)) { regras.lines().forEach { Marcado(it) } }
        }
    }
    if (aoLado) EmDuas(doJogo, doResto, parteDaPrimeira = 0.55f) else { doJogo(); doResto() }
}

private val LARGURA_DA_MESA = 720.dp

/** De quem é a vez ou como acabou. O leitor de tela anuncia sozinho a cada lance. */
@Composable
fun Situacao(texto: String, detalhe: String? = null, brancas: Boolean? = null) = Row(
    Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val cores = coresDaMesa
    if (brancas != null) Box(Modifier.size(24.dp).background(if (brancas) cores.branca else cores.preta, CircleShape).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
    Column(Modifier.weight(1f)) {
        Text(texto, style = MaterialTheme.typography.titleLarge)
        if (detalhe != null) Fraco(detalhe)
    }
}

/** O fim: o que aconteceu e o convite para outra. */
@Composable
fun FimDeJogo(titulo: String, texto: String?, aoRecomecar: () -> Unit) = Box(Modifier.chega().semantics { liveRegion = LiveRegionMode.Polite }) {
    Cartao(titulo, Tom.AVISO) {
        if (texto != null) Text(texto)
        BotaoCheio(stringResource(R.string.jogo_outro), icone = R.drawable.ic_atualizar, aoTocar = aoRecomecar)
    }
}

/** Uma lista curta de escolhas, em janela. */
@Composable
fun Escolher(titulo: String, texto: String?, opcoes: List<String>, aoDesistir: () -> Unit, aoEscolher: (Int) -> Unit) = AlertDialog(
    onDismissRequest = aoDesistir, title = { Text(titulo) }, confirmButton = {}, dismissButton = { BotaoLeve(stringResource(R.string.cancelar), aoTocar = aoDesistir) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { if (texto != null) Text(texto); opcoes.forEachIndexed { i, nome -> BotaoContorno(nome) { aoEscolher(i) } } } },
)

/** Guarda se a pergunta "começar outro?" está aberta. Jogo que nem começou, ou que já acabou, recomeça sem perguntar. */
@Composable
fun lembrarRecomeco(comecou: Boolean, aoRecomecar: () -> Unit): () -> Unit {
    var perguntando by rememberSaveable { mutableStateOf(false) }
    if (perguntando) Confirmar(stringResource(R.string.jogo_novo), stringResource(R.string.jogo_comecar), { perguntando = false }, stringResource(R.string.jogo_perde), perigo = false) { perguntando = false; aoRecomecar() }
    return { if (comecou) perguntando = true else aoRecomecar() }
}

/** Como duas pessoas dividem o celular. */
enum class Lugares { PARADO, DE_FRENTE, VIRA }

@Composable
fun EscolhaDeLugares(lugares: Lugares, aoMudar: (Lugares) -> Unit) = Cartao(stringResource(R.string.jogo_a_dois)) {
    Seletor(listOf(stringResource(R.string.jogo_parado), stringResource(R.string.jogo_de_frente), stringResource(R.string.jogo_vira)), lugares.ordinal) { aoMudar(Lugares.entries[it]) }
    Fraco(stringResource(when (lugares) { Lugares.PARADO -> R.string.jogo_parado_texto; Lugares.DE_FRENTE -> R.string.jogo_de_frente_texto; Lugares.VIRA -> R.string.jogo_vira_texto }))
}

/** Uma grade de [lado] por [lado], do tamanho que a largura der. [lugar] diz a coluna e a linha de cada casa, contadas do alto à esquerda. */
@Composable
fun GradeDeJogo(lado: Int, lugar: (Int) -> Pair<Int, Int>, modifier: Modifier = Modifier, casa: @Composable (Int) -> Unit) = Layout({ repeat(lado * lado) { casa(it) } }, modifier) { pecas, limites ->
    val cada = limites.maxWidth / lado
    val medidas = pecas.map { it.measure(Constraints.fixed(cada, cada)) }
    layout(cada * lado, cada * lado) { medidas.forEachIndexed { i, medida -> lugar(i).let { (coluna, linha) -> medida.place(coluna * cada, linha * cada) } } }
}

/** O tabuleiro de 64 casas, de xadrez e de damas. [virado]: as pretas ficam embaixo. */
@Composable
fun Tabuleiro(virado: Boolean, casa: @Composable (Casa) -> Unit) = GradeDeJogo(
    8, { casa -> if (virado) 7 - casa.coluna to casa.fila else casa.coluna to 7 - casa.fila },
    Modifier.border(2.dp, coresDaMesa.escura, RoundedCornerShape(10.dp)).padding(2.dp).clip(RoundedCornerShape(8.dp)), casa,
)

/** Como uma casa se apresenta. */
class Marcas(val escolhida: Boolean = false, val alvo: Boolean = false, val doUltimo: Boolean = false, val perigo: Boolean = false, val chamada: Boolean = false)

@Composable
fun CasaDoTabuleiro(casa: Casa, descricao: String, ocupada: Boolean, marcas: Marcas, naFrente: Boolean, aoTocar: () -> Unit, peca: @Composable BoxScope.() -> Unit) {
    val cores = coresDaMesa
    val fundo = if ((casa.coluna + casa.fila) % 2 == 0) cores.escura else cores.clara
    val perigo = MaterialTheme.colorScheme.error
    val podeIr = stringResource(R.string.jogo_pode_ir)
    Box(
        Modifier.zIndex(if (naFrente) 1f else 0f).fillMaxSize()
            .drawBehind {
                drawRect(fundo)
                if (marcas.doUltimo) drawRect(cores.ultimo)
                if (marcas.perigo) drawCircle(perigo, size.minDimension * 0.48f)
                if (marcas.escolhida) moldura(cores.marca, 0.09f) else if (marcas.chamada) moldura(cores.marca, 0.045f)
            }
            .drawWithContent {
                drawContent()
                if (marcas.alvo) {
                    val raio = size.minDimension * if (ocupada) 0.42f else 0.16f
                    if (ocupada) drawCircle(cores.marca, raio, style = Stroke(size.minDimension * 0.09f)) else { drawCircle(cores.marca, raio); drawCircle(cores.clara, raio, style = Stroke(size.minDimension * 0.03f)) }
                }
            }
            .semantics { contentDescription = descricao; selected = marcas.escolhida; if (marcas.alvo) stateDescription = podeIr }.clickable(onClick = aoTocar),
        Alignment.Center, content = peca,
    )
}

private fun DrawScope.moldura(cor: Color, parte: Float) {
    val traco = size.minDimension * parte
    drawRect(cor, Offset(traco / 2, traco / 2), Size(size.width - traco, size.height - traco), style = Stroke(traco))
}

/** A peça chega deslizando de onde saiu. [colunas] e [linhas]: a distância até lá, em casas da tela. */
@Composable
fun Modifier.desliza(chave: Any?, colunas: Int, linhas: Int): Modifier {
    val parte = remember(chave) { Animatable(if (chave == null) 0f else 1f) }
    LaunchedEffect(parte) { parte.animateTo(0f, tween(240, easing = DESLIZAR)) }
    return graphicsLayer { translationX = parte.value * colunas * size.width; translationY = parte.value * linhas * size.height }
}
