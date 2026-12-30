package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.jogos.CartaDeJogar
import io.github.victorchavespc.bornal.nucleo.jogos.Monte
import io.github.victorchavespc.bornal.nucleo.jogos.Naipe
import io.github.victorchavespc.bornal.nucleo.jogos.Paciencia
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Naipe.nome: Int @StringRes get() = when (this) { Naipe.ESPADAS -> R.string.paciencia_espadas; Naipe.COPAS -> R.string.paciencia_copas; Naipe.PAUS -> R.string.paciencia_paus; Naipe.OUROS -> R.string.paciencia_ouros }
private val Naipe.desenho: Int @DrawableRes get() = when (this) { Naipe.ESPADAS -> R.drawable.ic_naipe_espadas; Naipe.COPAS -> R.drawable.ic_naipe_copas; Naipe.PAUS -> R.drawable.ic_naipe_paus; Naipe.OUROS -> R.drawable.ic_naipe_ouros }

@Composable
private fun CartaDeJogar.porExtenso() = stringResource(R.string.paciencia_carta, when (valor) { 1 -> stringResource(R.string.paciencia_as); 11 -> stringResource(R.string.paciencia_valete); 12 -> stringResource(R.string.paciencia_dama); 13 -> stringResource(R.string.paciencia_rei); else -> "$valor" }, stringResource(naipe.nome))

@Composable
fun UsarPaciencia(aoVoltar: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    var jogo by remember { mutableStateOf(Paciencia.ler(ajustes.paciencia) ?: Paciencia.nova()) }
    val antes = remember { mutableStateListOf<Paciencia>() }
    fun guardar(novo: Paciencia) { jogo = novo; ajustes.paciencia = novo.paraTexto() }
    TelaPaciencia(jogo, aoVoltar, if (antes.isEmpty()) null else { { guardar(antes.removeAt(antes.lastIndex)) } }, { antes.clear(); guardar(Paciencia.nova(it)) }) { antes += jogo; guardar(it) }
}

/** O que a dica respondeu, com as cartas de que ela fala. */
private class Conselho(val texto: String, val cartas: List<CartaDeJogar>)

@Composable
fun TelaPaciencia(jogo: Paciencia, aoVoltar: () -> Unit, aoDesfazer: (() -> Unit)?, aoComecar: (vira: Int) -> Unit, aoMudar: (Paciencia) -> Unit) {
    val toque = LocalHapticFeedback.current
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    var subindo by remember { mutableStateOf(false) }
    var pedindo by remember(jogo) { mutableStateOf(false) }
    val conselho = if (pedindo) jogo.aconselhar() else null
    val mudar by rememberUpdatedState(aoMudar)
    LaunchedEffect(subindo, jogo) { if (subindo) { val seguinte = jogo.subirUma(); if (seguinte == null) subindo = false else { delay(110); mudar(seguinte) } } }
    fun jogar(novo: Paciencia?) { if (novo != null) { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoMudar(novo) } }

    TelaDeJogo(
        stringResource(R.string.paciencia_titulo), aoVoltar, stringResource(R.string.paciencia_regras), aoDesfazer.takeIf { !subindo && !jogo.venceu }, { escolhendo = true }, quadrada = false,
        mesa = { MesaDePaciencia(jogo, conselho?.cartas.orEmpty(), { if (!subindo) jogar(jogo.virar()) }) { de, para, quantas -> val novo = if (subindo) null else jogo.mover(de, para, quantas); jogar(novo); novo != null } },
    ) {
        if (jogo.venceu) FimDeJogo(stringResource(R.string.paciencia_venceu), null) { escolhendo = true }
        else {
            if (jogo.soFaltaSubir) BotaoCheio(stringResource(R.string.paciencia_terminar), habilitado = !subindo) { subindo = true }
            else LadoALado({ BotaoContorno(stringResource(R.string.jogo_dica), icone = R.drawable.ic_dica) { pedindo = true } })
            Situacao(conselho?.texto ?: if (jogo.monte.isEmpty()) stringResource(R.string.paciencia_monte_vazio) else pluralStringResource(R.plurals.paciencia_no_monte, jogo.monte.size, jogo.monte.size))
        }
    }
    if (escolhendo) Escolher(
        stringResource(R.string.jogo_novo), if (jogo.venceu || aoDesfazer == null) null else stringResource(R.string.jogo_perde),
        listOf(stringResource(R.string.paciencia_vira_uma), stringResource(R.string.paciencia_vira_tres)), { escolhendo = false },
    ) { escolhendo = false; subindo = false; aoComecar(if (it == 0) 1 else 3) }
}

@Composable
private fun Paciencia.aconselhar(): Conselho {
    val dica = dica() ?: return Conselho(stringResource(if (temSaida()) R.string.paciencia_dica_monte else R.string.paciencia_dica_nada), if (temSaida()) monte.take(1) else emptyList())
    val cartas = pegar(dica.de, dica.quantas)
    val nome = cartas.first().porExtenso()
    return Conselho(when (val para = dica.para) { is Monte.Coluna -> stringResource(R.string.paciencia_dica_coluna, nome, para.qual + 1); else -> stringResource(R.string.paciencia_dica_naipe, nome) }, cartas)
}

/** Onde uma carta está na mesa. [altura]: a ordem dentro do monte dela, da de baixo para a de cima. */
private class LugarDaCarta(val onde: Offset, val altura: Int, val de: Monte?, val quantas: Int, val aberta: Boolean, val coberta: Boolean)

/** As medidas da mesa, em pixels, para uma largura. Sete colunas; no alto, os quatro naipes, o descarte e o monte. */
private class Medidas(val largura: Float, val vao: Float) {
    val carta = Size((largura - 6 * vao) / 7, (largura - 6 * vao) / 7 * PROPORCAO)
    val topoDasColunas = carta.height + vao * 3
    private val passoFechada = carta.height * 0.13f
    private val passoAberta = carta.height * 0.36f

    fun coluna(i: Int) = Offset(i * (carta.width + vao), topoDasColunas)
    fun naipe(i: Int) = Offset(i * (carta.width + vao), 0f)
    val monte = Offset(6 * (carta.width + vao), 0f)

    /** As três últimas do descarte aparecem em leque; a de cima é a única que se pega. */
    fun descarte(i: Int, total: Int) = Offset(4 * (carta.width + vao) + (i - (total - 3).coerceAtLeast(0)).coerceAtLeast(0) * (carta.width + vao) / 2, 0f)

    fun altura(jogo: Paciencia) = topoDasColunas + maxOf(jogo.colunas.maxOf { it.fechadas.size * passoFechada + (it.abertas.size - 1).coerceAtLeast(0) * passoAberta }, 6 * passoFechada + 3 * passoAberta) + carta.height

    fun lugares(jogo: Paciencia): Map<CartaDeJogar, LugarDaCarta> = buildMap {
        jogo.monte.forEachIndexed { i, c -> put(c, LugarDaCarta(monte, jogo.monte.size - i, null, 0, aberta = false, coberta = i > 0)) }
        jogo.descarte.forEachIndexed { i, c -> put(c, LugarDaCarta(descarte(i, jogo.descarte.size), i, Monte.Descarte.takeIf { i == jogo.descarte.lastIndex }, 1, aberta = true, coberta = i < jogo.descarte.size - 4)) }
        jogo.naipes.forEachIndexed { n, ate -> (1..ate).forEach { v -> put(CartaDeJogar(Naipe.entries[n], v), LugarDaCarta(naipe(n), v, Monte.Naipes(n).takeIf { v == ate }, 1, aberta = true, coberta = v < ate - 1)) } }
        jogo.colunas.forEachIndexed { i, coluna ->
            val topo = coluna(i)
            coluna.fechadas.forEachIndexed { k, c -> put(c, LugarDaCarta(topo + Offset(0f, k * passoFechada), k, null, 0, aberta = false, coberta = false)) }
            coluna.abertas.forEachIndexed { k, c -> put(c, LugarDaCarta(topo + Offset(0f, coluna.fechadas.size * passoFechada + k * passoAberta), coluna.fechadas.size + k, Monte.Coluna(i), coluna.abertas.size - k, aberta = true, coberta = false)) }
        }
    }

    /** O monte em que a carta solta em [canto] caiu: o que ela mais cobre. */
    fun debaixo(canto: Offset, jogo: Paciencia): Monte? {
        val meio = canto + Offset(carta.width / 2, carta.height / 2)
        val i = ((meio.x + vao / 2) / (carta.width + vao)).toInt().coerceIn(0, 6)
        return if (canto.y + carta.height / 2 < topoDasColunas - vao) Monte.Naipes(i).takeIf { i < 4 } else Monte.Coluna(i).takeIf { meio.y < altura(jogo) + carta.height }
    }

    companion object { const val PROPORCAO = 1.42f }
}

/** A posição de cada carta na tela, que anda sozinha até o lugar que o jogo manda ou segue o dedo. */
@Stable
private class MaoDeCartas(inicio: Map<CartaDeJogar, LugarDaCarta>) {
    val posicoes: Map<CartaDeJogar, Animatable<Offset, AnimationVector2D>> = CartaDeJogar.BARALHO.associateWith { Animatable(inicio.getValue(it).onde, Offset.VectorConverter) }
    /** As que estão no ar passam por cima das outras. */
    var noAr by mutableStateOf(emptySet<CartaDeJogar>())
    var naMao by mutableStateOf(emptyList<CartaDeJogar>())

    suspend fun assentar(lugares: Map<CartaDeJogar, LugarDaCarta>) = coroutineScope {
        val saem = posicoes.filter { (carta, posicao) -> posicao.targetValue != lugares.getValue(carta).onde || posicao.value != lugares.getValue(carta).onde }
        noAr = saem.keys
        saem.map { (carta, posicao) -> launch { posicao.animateTo(lugares.getValue(carta).onde, tween(230, easing = DESLIZAR)) } }.forEach { it.join() }
        noAr = emptySet()
    }
}

@Composable
private fun MesaDePaciencia(jogo: Paciencia, chamadas: List<CartaDeJogar>, aoVirar: () -> Unit, aoMover: (de: Monte, para: Monte, quantas: Int) -> Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val densidade = LocalDensity.current
    val medidas = remember(constraints.maxWidth, densidade) { Medidas(constraints.maxWidth.toFloat(), with(densidade) { 5.dp.toPx() }) }
    val lugares = remember(jogo, medidas) { medidas.lugares(jogo) }
    val mao = remember(medidas) { MaoDeCartas(lugares) }
    val escopo = rememberCoroutineScope()
    LaunchedEffect(lugares) { mao.assentar(lugares) }
    val (largura, altura) = with(densidade) { medidas.carta.width.toDp() to medidas.carta.height.toDp() }
    val forma = RoundedCornerShape(largura * 0.14f)
    fun Modifier.em(onde: Offset) = absoluteOffset { onde.round() }.size(largura, altura)
    fun mover(de: Monte, para: Monte?, quantas: Int) = para != null && aoMover(de, para, quantas)

    Box(Modifier.fillMaxWidth().height(with(densidade) { medidas.altura(jogo).toDp() })) {
        Naipe.entries.forEachIndexed { i, naipe -> Vaga(Modifier.em(medidas.naipe(i)), forma, stringResource(R.string.paciencia_lugar, stringResource(naipe.nome)).takeIf { jogo.naipes[i] == 0 }, naipe.desenho) }
        jogo.colunas.forEachIndexed { i, coluna -> Vaga(Modifier.em(medidas.coluna(i)), forma, stringResource(R.string.paciencia_coluna_vazia, i + 1).takeIf { coluna.abertas.isEmpty() }) }
        if (jogo.monte.isEmpty()) Vaga(Modifier.em(medidas.monte).then(if (jogo.descarte.isEmpty()) Modifier else Modifier.clickable(onClick = aoVirar)), forma, stringResource(if (jogo.descarte.isEmpty()) R.string.paciencia_monte_vazio else R.string.paciencia_monte_volta), R.drawable.ic_atualizar.takeIf { jogo.descarte.isNotEmpty() })

        CartaDeJogar.BARALHO.forEach { carta ->
            key(carta) {
                val lugar = lugares.getValue(carta)
                val solta = carta in mao.noAr || carta in mao.naMao
                if (!lugar.coberta || solta) {
                    val doMonte = !lugar.aberta && jogo.monte.firstOrNull() == carta
                    val atual by rememberUpdatedState(lugar); val jogoAtual by rememberUpdatedState(jogo); val lugaresAtuais by rememberUpdatedState(lugares); val levar by rememberUpdatedState(::mover)
                    val nome = when {
                        doMonte -> pluralStringResource(R.plurals.paciencia_monte, jogo.monte.size, jogo.monte.size)
                        lugar.de is Monte.Coluna -> jogo.colunas[lugar.de.qual].let { coluna ->
                            if (coluna.fechadas.isNotEmpty() && coluna.abertas.first() == carta) pluralStringResource(R.plurals.paciencia_fechadas, coluna.fechadas.size, carta.porExtenso(), lugar.de.qual + 1, coluna.fechadas.size)
                            else stringResource(R.string.paciencia_na_coluna, carta.porExtenso(), lugar.de.qual + 1)
                        }
                        lugar.de is Monte.Naipes -> stringResource(R.string.paciencia_no_lugar, carta.porExtenso())
                        lugar.de != null -> stringResource(R.string.paciencia_descarte, carta.porExtenso())
                        else -> null
                    }
                    val acoes = lugar.de?.let { de -> jogo.destinos(de, lugar.quantas).map { para -> CustomAccessibilityAction(if (para is Monte.Coluna) stringResource(R.string.paciencia_para_coluna, para.qual + 1) else stringResource(R.string.paciencia_para_naipe)) { mover(de, para, lugar.quantas) } } }.orEmpty()
                    val tocavel = if (nome == null) Modifier.clearAndSetSemantics { } else Modifier.semantics { contentDescription = nome; if (acoes.isNotEmpty()) customActions = acoes }
                        .clickable { if (doMonte) aoVirar() else lugar.de?.let { mover(it, jogo.destino(it, lugar.quantas), lugar.quantas) } }
                    val arrastavel = if (lugar.de == null) Modifier else Modifier.pointerInput(medidas, carta) {
                        fun soltar(vale: Boolean) {
                            val cartas = mao.naMao; mao.naMao = emptyList()
                            val foi = vale && cartas.isNotEmpty() && atual.de?.let { levar(it, medidas.debaixo(mao.posicoes.getValue(carta).value, jogoAtual), cartas.size) } == true
                            // Não coube: volta para onde estava.
                            if (!foi) escopo.launch { mao.assentar(lugaresAtuais) }
                        }
                        detectDragGestures(
                            onDragStart = { atual.de?.let { mao.naMao = jogoAtual.pegar(it, atual.quantas) } }, onDragEnd = { soltar(true) }, onDragCancel = { soltar(false) },
                        ) { mudanca, quanto -> mudanca.consume(); mao.naMao.forEach { levada -> mao.posicoes.getValue(levada).let { posicao -> escopo.launch { posicao.snapTo(posicao.value + quanto) } } } }
                    }
                    Box(
                        Modifier.zIndex(lugar.altura + if (solta) 100f else 1f).absoluteOffset { mao.posicoes.getValue(carta).value.round() }.size(largura, altura).then(arrastavel).clip(forma).then(tocavel),
                    ) { if (lugar.aberta) Frente(carta, largura, forma, carta in chamadas) else Verso(forma, doMonte && carta in chamadas) }
                }
            }
        }
    }
}

/** O lugar vazio de um monte. */
@Composable
private fun Vaga(modifier: Modifier, forma: RoundedCornerShape, nome: String?, @DrawableRes desenho: Int? = null) {
    val cor = MaterialTheme.colorScheme.outlineVariant
    Box((if (nome == null) modifier.clearAndSetSemantics { } else modifier.semantics { contentDescription = nome }).border(1.5.dp, cor, forma), Alignment.Center) {
        if (desenho != null) Icon(painterResource(desenho), null, Modifier.fillMaxSize(0.44f), tint = cor)
    }
}

private class CoresDaCarta(val fundo: Color, val tinta: Color, val borda: Color)

/** De noite a carta é escura, para não ofuscar. Na luz vermelha não há como separar as cores: copas e ouros vêm em negativo. */
@Composable
private fun coresDaCarta(vermelha: Boolean) = when (LocalPaleta.current) {
    Paleta.CLARA -> CoresDaCarta(Color(0xFFFFFDF6), if (vermelha) Color(0xFFB3261E) else Color(0xFF1B1D17), Color(0xFFB9AE97))
    Paleta.ESCURA -> CoresDaCarta(Color(0xFF2B2721), if (vermelha) Color(0xFFFF8A75) else Color(0xFFF3EEDF), Color(0xFF6A6152))
    Paleta.SOL -> CoresDaCarta(Color.White, if (vermelha) Color(0xFFB00000) else Color.Black, Color.Black)
    Paleta.LUZ_VERMELHA -> if (vermelha) CoresDaCarta(Color(0xFFC22A2A), Color.Black, Color.Black) else CoresDaCarta(Color(0xFF200000), Color(0xFFE83434), Color(0xFF8A1C1C))
}

@Composable
private fun Frente(carta: CartaDeJogar, largura: Dp, forma: RoundedCornerShape, chamada: Boolean) {
    val cores = coresDaCarta(carta.naipe.vermelho)
    val letra = with(LocalDensity.current) { (largura * 0.42f).toSp() }
    Box(Modifier.fillMaxSize().background(cores.fundo, forma).border(if (chamada) 3.dp else 1.dp, if (chamada) MaterialTheme.colorScheme.primary else cores.borda, forma)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = largura * 0.09f, vertical = largura * 0.05f), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(carta.sigla, Modifier.clearAndSetSemantics { }, color = cores.tinta, style = TextStyle(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontWeight = FontWeight.Bold, fontSize = letra, lineHeight = letra), softWrap = false)
            Icon(painterResource(carta.naipe.desenho), null, Modifier.size(largura * 0.3f), tint = cores.tinta)
        }
        Icon(painterResource(carta.naipe.desenho), null, Modifier.align(Alignment.BottomCenter).padding(bottom = largura * 0.14f).size(largura * 0.62f), tint = cores.tinta)
    }
}

/** As costas da carta: lona pespontada, como o bornal. */
@Composable
private fun Verso(forma: RoundedCornerShape, chamada: Boolean) {
    val papel = Papel.MANDACARU.cores
    val borda = if (chamada) MaterialTheme.colorScheme.primary else coresDaCarta(false).borda
    Box(Modifier.fillMaxSize().background(papel.papel, forma).border(if (chamada) 3.dp else 1.dp, borda, forma).drawBehind {
        val margem = size.width * 0.13f; val traco = size.width * 0.035f
        drawRoundRect(papel.tinta, Offset(margem, margem), Size(size.width - 2 * margem, size.height - 2 * margem), CornerRadius(size.width * 0.08f), Stroke(traco, pathEffect = PathEffect.dashPathEffect(floatArrayOf(size.width * 0.1f, size.width * 0.07f))))
    })
}
