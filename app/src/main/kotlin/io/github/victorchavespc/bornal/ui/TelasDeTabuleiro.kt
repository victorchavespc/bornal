package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.jogos.Casa
import io.github.victorchavespc.bornal.nucleo.jogos.Damas
import io.github.victorchavespc.bornal.nucleo.jogos.Figura
import io.github.victorchavespc.bornal.nucleo.jogos.LanceDeDamas
import io.github.victorchavespc.bornal.nucleo.jogos.LanceDeXadrez
import io.github.victorchavespc.bornal.nucleo.jogos.PecaDeXadrez
import io.github.victorchavespc.bornal.nucleo.jogos.Pedra
import io.github.victorchavespc.bornal.nucleo.jogos.PosicaoDeDamas
import io.github.victorchavespc.bornal.nucleo.jogos.PosicaoDeXadrez
import io.github.victorchavespc.bornal.nucleo.jogos.Xadrez
import io.github.victorchavespc.bornal.nucleo.jogos.coluna
import io.github.victorchavespc.bornal.nucleo.jogos.fila
import io.github.victorchavespc.bornal.nucleo.jogos.nome
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.delay

private val Figura.nome: Int @StringRes get() = when (this) {
    Figura.PEAO -> R.string.xadrez_peao; Figura.TORRE -> R.string.xadrez_torre; Figura.CAVALO -> R.string.xadrez_cavalo
    Figura.BISPO -> R.string.xadrez_bispo; Figura.DAMA -> R.string.xadrez_dama; Figura.REI -> R.string.xadrez_rei
}

private val Figura.cheia: Int @DrawableRes get() = when (this) {
    Figura.PEAO -> R.drawable.ic_peao; Figura.TORRE -> R.drawable.ic_torre; Figura.CAVALO -> R.drawable.ic_cavalo
    Figura.BISPO -> R.drawable.ic_bispo; Figura.DAMA -> R.drawable.ic_dama; Figura.REI -> R.drawable.ic_rei
}

private val Figura.traco: Int @DrawableRes get() = when (this) {
    Figura.PEAO -> R.drawable.ic_peao_traco; Figura.TORRE -> R.drawable.ic_torre_traco; Figura.CAVALO -> R.drawable.ic_cavalo_traco
    Figura.BISPO -> R.drawable.ic_bispo_traco; Figura.DAMA -> R.drawable.ic_dama_traco; Figura.REI -> R.drawable.ic_rei_traco
}

@Composable
private fun daCor(peca: String, branca: Boolean) = stringResource(if (branca) R.string.jogo_das_brancas else R.string.jogo_das_pretas, peca)

@Composable
private fun vez(brancas: Boolean) = stringResource(if (brancas) R.string.jogo_vez_brancas else R.string.jogo_vez_pretas)

@Composable
private fun venceram(brancas: Boolean) = stringResource(if (brancas) R.string.jogo_venceram_brancas else R.string.jogo_venceram_pretas)

/** O lado que fica embaixo. No jogo de mão em mão, o tabuleiro só gira depois que a peça chega, para dar tempo de ver o lance. */
@Composable
private fun virado(lugares: Lugares, vezDasBrancas: Boolean): Boolean {
    var virado by remember { mutableStateOf(!vezDasBrancas) }
    LaunchedEffect(vezDasBrancas) { if (virado == vezDasBrancas) { delay(TEMPO_DE_VER); virado = !vezDasBrancas } }
    return lugares == Lugares.VIRA && virado
}

private const val TEMPO_DE_VER = 650L

/** Verdadeiro só quando o jogo avançou: ao desfazer e ao abrir, a peça já aparece no lugar. */
@Composable
private fun avancou(jogo: Any, lances: Int): Boolean {
    val vistos = remember { intArrayOf(lances) }
    return remember(jogo) { (lances > vistos[0]).also { vistos[0] = lances } }
}

@Composable
fun UsarXadrez(aoVoltar: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    var jogo by remember { mutableStateOf(Xadrez.ler(ajustes.xadrez)) }
    var lugares by remember { mutableStateOf(Lugares.entries.firstOrNull { it.name == ajustes.lugaresDoJogo } ?: Lugares.PARADO) }
    TelaXadrez(jogo, lugares, aoVoltar, { lugares = it; ajustes.lugaresDoJogo = it.name }) { jogo = it; ajustes.xadrez = it.paraTexto() }
}

@Composable
fun TelaXadrez(jogo: Xadrez, lugares: Lugares, aoVoltar: () -> Unit, aoMudarLugares: (Lugares) -> Unit, aoMudar: (Xadrez) -> Unit) {
    val toque = LocalHapticFeedback.current
    val posicao = jogo.posicao
    val brancas = posicao.vezDasBrancas
    var escolhida by remember(jogo) { mutableStateOf<Casa?>(null) }
    var promovendo by rememberSaveable { mutableStateOf<String?>(null) }
    val alvos = remember(jogo, escolhida) { escolhida?.let(posicao::lancesDe).orEmpty().groupBy { it.para } }
    val ultimo = jogo.lances.lastOrNull(); val desliza = avancou(jogo, jogo.lances.size)
    val virado = virado(lugares, brancas); val sentido = if (virado) -1 else 1
    val novo = lembrarRecomeco(jogo.lances.isNotEmpty() && !jogo.acabou) { aoMudar(Xadrez.NOVO) }
    fun jogar(lance: LanceDeXadrez) { jogo.jogar(lance)?.let { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoMudar(it) } }

    TelaDeJogo(
        stringResource(R.string.xadrez_titulo), aoVoltar, stringResource(R.string.xadrez_regras), if (jogo.lances.isEmpty()) null else { { aoMudar(jogo.desfazer()) } }, novo,
        mesa = {
            Tabuleiro(virado) { casa ->
                val peca = posicao[casa]; val alvo = casa in alvos
                val chega = desliza && casa == ultimo?.para
                val perigo = peca?.figura == Figura.REI && peca.branca == brancas && posicao.emXeque
                CasaDoTabuleiro(
                    casa, stringResource(R.string.jogo_casa, casa.nome, peca?.let { daCor(stringResource(it.figura.nome), it.branca) } ?: stringResource(R.string.jogo_vazia)), peca != null || alvo && posicao.vaiTomar(alvos.getValue(casa)[0]),
                    Marcas(casa == escolhida, alvo, casa == ultimo?.de || casa == ultimo?.para, perigo), chega,
                    {
                        val lances = alvos[casa]
                        if (lances == null) escolhida = casa.takeIf { it != escolhida && !jogo.acabou && peca?.branca == brancas }
                        else if (lances.size == 1) jogar(lances[0]) else promovendo = lances[0].toString().take(4)
                    },
                ) {
                    if (peca != null) DesenhoDaPeca(
                        peca, Modifier.fillMaxSize(0.86f).desliza(if (chega) jogo.lances.size else null, sentido * ((ultimo?.de?.coluna ?: 0) - casa.coluna), sentido * (casa.fila - (ultimo?.de?.fila ?: 0)))
                            .rotate(if (lugares == Lugares.DE_FRENTE && !peca.branca) 180f else 0f),
                    )
                }
            }
        },
    ) {
        if (jogo.acabou) FimDeJogo(
            when (jogo.situacao) { Xadrez.Situacao.MATE -> venceram(!brancas); else -> stringResource(R.string.jogo_empate) },
            stringResource(when (jogo.situacao) {
                Xadrez.Situacao.MATE -> R.string.xadrez_mate; Xadrez.Situacao.AFOGADO -> R.string.xadrez_afogado; Xadrez.Situacao.REPETIU -> R.string.jogo_repetiu
                Xadrez.Situacao.CINQUENTA -> R.string.xadrez_cinquenta; else -> R.string.xadrez_sem_material
            }), novo,
        ) else Situacao(vez(brancas), if (posicao.emXeque) stringResource(R.string.xadrez_xeque) else null, brancas)
        Tomadas(jogo.tomadas(brancas = false), false); Tomadas(jogo.tomadas(brancas = true), true)
        EscolhaDeLugares(lugares, aoMudarLugares)
    }
    promovendo?.let { lance ->
        Escolher(stringResource(R.string.xadrez_promover), null, PosicaoDeXadrez.PROMOCOES.map { stringResource(it.nome) }, { promovendo = null }) { i -> promovendo = null; LanceDeXadrez.ler(lance + PosicaoDeXadrez.PROMOCOES[i].letra)?.let(::jogar) }
    }
}

/** Tomada de passagem: a casa de chegada está vazia, mas o lance toma. */
private fun PosicaoDeXadrez.vaiTomar(lance: LanceDeXadrez) = this[lance.para] != null || this[lance.de]?.figura == Figura.PEAO && lance.de.coluna != lance.para.coluna

@Composable
private fun DesenhoDaPeca(peca: PecaDeXadrez, modifier: Modifier) {
    val cores = coresDaMesa
    Box(modifier) {
        Icon(painterResource(peca.figura.cheia), null, Modifier.fillMaxSize(), tint = if (peca.branca) cores.branca else cores.preta)
        Icon(painterResource(peca.figura.traco), null, Modifier.fillMaxSize(), tint = if (peca.branca) cores.tracoDaBranca else cores.tracoDaPreta)
    }
}

@Composable
private fun Tomadas(figuras: List<Figura>, brancas: Boolean) {
    if (figuras.isEmpty()) return
    val nomes = figuras.map { stringResource(it.nome) }.groupingBy { it }.eachCount().entries.joinToString { if (it.value == 1) it.key else "${it.value} × ${it.key}" }
    val rotulo = stringResource(if (brancas) R.string.xadrez_tomadas_das_brancas else R.string.xadrez_tomadas_das_pretas)
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$rotulo: $nomes" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        figuras.forEach { DesenhoDaPeca(PecaDeXadrez(it, brancas), Modifier.size(28.dp)) }
    }
}

@Composable
fun UsarDamas(aoVoltar: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    var jogo by remember { mutableStateOf(Damas.ler(ajustes.damas)) }
    var lugares by remember { mutableStateOf(Lugares.entries.firstOrNull { it.name == ajustes.lugaresDoJogo } ?: Lugares.PARADO) }
    TelaDamas(jogo, lugares, aoVoltar, { lugares = it; ajustes.lugaresDoJogo = it.name }) { jogo = it; ajustes.damas = it.paraTexto() }
}

@Composable
fun TelaDamas(jogo: Damas, lugares: Lugares, aoVoltar: () -> Unit, aoMudarLugares: (Lugares) -> Unit, aoMudar: (Damas) -> Unit) {
    val toque = LocalHapticFeedback.current
    val posicao = jogo.posicao
    val brancas = posicao.vezDasBrancas
    // As casas por onde a pedra já passou neste lance, a começar da dela. Numa tomada em cadeia, a pessoa toca em cada parada ou direto na última.
    var caminho by remember(jogo) { mutableStateOf(emptyList<Casa>()) }
    val possiveis = remember(jogo, caminho) { if (caminho.isEmpty()) emptyList() else posicao.lances().filter { it.caminho.take(caminho.size) == caminho } }
    val alvos = remember(possiveis) { possiveis.map { it.caminho[caminho.size] }.toSet() + possiveis.groupBy { it.para }.filterValues { it.size == 1 }.keys }
    val obrigadas = remember(jogo) { if (posicao.deveTomar) posicao.lances().map { it.de }.toSet() else emptySet() }
    val ultimo = jogo.lances.lastOrNull(); val desliza = avancou(jogo, jogo.lances.size)
    val virado = virado(lugares, brancas); val sentido = if (virado) -1 else 1
    val novo = lembrarRecomeco(jogo.lances.isNotEmpty() && !jogo.acabou) { aoMudar(Damas.NOVO) }
    fun jogar(lance: LanceDeDamas) { jogo.jogar(lance)?.let { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoMudar(it) } }
    fun tocar(casa: Casa) {
        val seguindo = possiveis.filter { it.caminho[caminho.size] == casa }
        val inteiro = seguindo.firstOrNull { it.caminho.size == caminho.size + 1 } ?: possiveis.singleOrNull { it.para == casa }
        when {
            inteiro != null -> jogar(inteiro)
            seguindo.isNotEmpty() -> caminho = caminho + casa
            else -> caminho = if (caminho.firstOrNull() != casa && !jogo.acabou && posicao[casa]?.branca == brancas) listOf(casa) else emptyList()
        }
    }

    TelaDeJogo(
        stringResource(R.string.damas_titulo), aoVoltar, stringResource(R.string.damas_regras), if (jogo.lances.isEmpty()) null else { { aoMudar(jogo.desfazer()) } }, novo,
        mesa = {
            Tabuleiro(virado) { casa ->
                // No meio da tomada, a pedra já aparece onde parou.
                val pedra = if (caminho.size > 1 && casa == caminho.last()) posicao[caminho.first()] else if (caminho.size > 1 && casa == caminho.first()) null else posicao[casa]
                val chega = desliza && casa == ultimo?.para
                if (!PosicaoDeDamas.escura(casa)) CasaMuda(casa) else CasaDoTabuleiro(
                    casa, stringResource(R.string.jogo_casa, casa.nome, pedra?.let { daCor(stringResource(if (it.dama) R.string.damas_dama else R.string.damas_pedra), it.branca) } ?: stringResource(R.string.jogo_vazia)), false,
                    Marcas(casa == caminho.lastOrNull(), casa in alvos, ultimo?.caminho?.contains(casa) == true, chamada = caminho.isEmpty() && casa in obrigadas), chega, { tocar(casa) },
                ) {
                    if (pedra != null) DesenhoDaPedra(
                        pedra, Modifier.fillMaxSize(0.8f).desliza(if (chega) jogo.lances.size else null, sentido * ((ultimo?.de?.coluna ?: 0) - casa.coluna), sentido * (casa.fila - (ultimo?.de?.fila ?: 0)))
                            .rotate(if (lugares == Lugares.DE_FRENTE && !pedra.branca) 180f else 0f),
                    )
                }
            }
        },
    ) {
        if (jogo.acabou) FimDeJogo(
            if (jogo.situacao == Damas.Situacao.VENCEU) venceram(!brancas) else stringResource(R.string.jogo_empate),
            when (jogo.situacao) { Damas.Situacao.REPETIU -> stringResource(R.string.jogo_repetiu); Damas.Situacao.VINTE -> stringResource(R.string.damas_vinte); Damas.Situacao.FINAL -> stringResource(R.string.damas_final); else -> null }, novo,
        ) else Situacao(vez(brancas), if (posicao.deveTomar) stringResource(R.string.damas_tomar) else null, brancas)
        Fraco(stringResource(R.string.damas_restam, jogo.restam(true), jogo.restam(false)))
        EscolhaDeLugares(lugares, aoMudarLugares)
    }
}

/** Casa clara, em que as damas nunca pisam: só o desenho. */
@Composable
private fun CasaMuda(casa: Casa) {
    val cores = coresDaMesa
    Box(Modifier.fillMaxSize().drawBehind { drawRect(if (PosicaoDeDamas.escura(casa)) cores.escura else cores.clara) })
}

@Composable
private fun DesenhoDaPedra(pedra: Pedra, modifier: Modifier) {
    val cores = coresDaMesa
    val (fundo, traco) = if (pedra.branca) cores.branca to cores.tracoDaBranca else cores.preta to cores.tracoDaPreta
    Box(
        modifier.drawBehind {
            val raio = size.minDimension / 2
            drawCircle(fundo, raio)
            drawCircle(traco, raio * 0.95f, style = Stroke(raio * 0.1f))
            if (!pedra.dama) drawCircle(traco.copy(alpha = 0.55f), raio * 0.58f, style = Stroke(raio * 0.09f))
        }, Alignment.Center,
    ) { if (pedra.dama) Icon(painterResource(R.drawable.ic_dama), null, Modifier.fillMaxSize(0.66f), tint = traco) }
}
