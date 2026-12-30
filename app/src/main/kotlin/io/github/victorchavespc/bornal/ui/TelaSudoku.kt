package io.github.victorchavespc.bornal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.jogos.MesaDeSudoku
import io.github.victorchavespc.bornal.nucleo.jogos.Sudoku
import io.github.victorchavespc.bornal.servicos

private val Sudoku.Nivel.nome: Int @StringRes get() = when (this) { Sudoku.Nivel.FACIL -> R.string.sudoku_facil; Sudoku.Nivel.MEDIO -> R.string.sudoku_medio; Sudoku.Nivel.DIFICIL -> R.string.sudoku_dificil }

@Composable
fun UsarSudoku(aoVoltar: () -> Unit) {
    val ajustes = LocalContext.current.servicos.ajustes
    var jogo by remember { mutableStateOf(Sudoku.ler(ajustes.sudoku) ?: Sudoku.novo(Sudoku.Nivel.FACIL)) }
    val antes = remember { mutableStateListOf<Sudoku>() }
    fun guardar(novo: Sudoku) { jogo = novo; ajustes.sudoku = novo.paraTexto() }
    TelaSudoku(jogo, aoVoltar, if (antes.isEmpty()) null else { { guardar(antes.removeAt(antes.lastIndex)) } }, { antes.clear(); guardar(Sudoku.novo(it)) }) { if (it != jogo) { antes += jogo; guardar(it) } }
}

@Composable
fun TelaSudoku(jogo: Sudoku, aoVoltar: () -> Unit, aoDesfazer: (() -> Unit)?, aoComecar: (Sudoku.Nivel) -> Unit, aoMudar: (Sudoku) -> Unit) {
    var casa by rememberSaveable { mutableStateOf<Int?>(null) }
    var anotando by rememberSaveable { mutableStateOf(false) }
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    // Vale só para o que está à vista agora: qualquer número novo apaga a conferência.
    var conferido by remember(jogo) { mutableStateOf<Set<Int>?>(null) }
    val nivel = stringResource(jogo.nivel.nome)
    TelaDeJogo(
        stringResource(R.string.sudoku_titulo), aoVoltar, stringResource(R.string.sudoku_regras), aoDesfazer.takeIf { !jogo.venceu }, { escolhendo = true }, reserva = 400.dp,
        mesa = { MesaDoSudoku(jogo, casa.takeIf { !jogo.venceu }, conferido.orEmpty()) { casa = if (casa == it) null else it } },
    ) {
        if (jogo.venceu) FimDeJogo(stringResource(R.string.sudoku_venceu), if (jogo.dicas == 0) null else pluralStringResource(R.plurals.sudoku_dicas, jogo.dicas, jogo.dicas)) { escolhendo = true }
        else {
            val aqui = casa
            Teclado(jogo, anotando, aqui != null && !jogo.fixa(aqui)) { numero -> if (aqui != null) aoMudar(if (numero == null) jogo.apagar(aqui) else if (anotando) jogo.anotar(aqui, numero) else jogo.por(aqui, numero)) }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ficha(stringResource(R.string.sudoku_anotar), anotando, icone = R.drawable.ic_editar) { anotando = !anotando }
                Ficha(stringResource(R.string.jogo_dica), false, icone = R.drawable.ic_dica) { jogo.dica(aqui)?.let { (onde, novo) -> casa = onde; aoMudar(novo) } }
                Ficha(stringResource(R.string.sudoku_conferir), false, icone = R.drawable.ic_certo) { conferido = jogo.erradas() }
            }
            Situacao(
                if (jogo.faltam == 0) stringResource(R.string.sudoku_cheio, nivel) else pluralStringResource(R.plurals.sudoku_faltam, jogo.faltam, nivel, jogo.faltam),
                conferido?.let { if (it.isEmpty()) stringResource(R.string.sudoku_tudo_certo) else pluralStringResource(R.plurals.sudoku_errados, it.size, it.size) },
            )
        }
    }
    if (escolhendo) Escolher(
        stringResource(R.string.jogo_novo), if (jogo.venceu || jogo.postos.all { it == 0 }) null else stringResource(R.string.jogo_perde), Sudoku.Nivel.entries.map { stringResource(it.nome) }, { escolhendo = false },
    ) { escolhendo = false; casa = null; anotando = false; aoComecar(Sudoku.Nivel.entries[it]) }
}

@Composable
private fun MesaDoSudoku(jogo: Sudoku, escolhida: Int?, erradas: Set<Int>, aoTocar: (Int) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val repetidas = remember(jogo) { jogo.repetidas() }
    val vizinhas = remember(escolhida) { escolhida?.let { MesaDeSudoku.VIZINHAS[it].toSet() }.orEmpty() }
    val igual = escolhida?.let { jogo[it] } ?: 0
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cada = maxWidth / 9
        GradeDeJogo(
            9, { it % 9 to it / 9 },
            Modifier.border(2.dp, cores.onSurface, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).drawWithContent {
                drawContent()
                for (i in 1..8) {
                    val onde = size.width * i / 9; val grossa = i % 3 == 0
                    val cor = if (grossa) cores.onSurface else cores.outlineVariant; val traco = (if (grossa) 2.dp else 1.dp).toPx()
                    drawLine(cor, Offset(onde, 0f), Offset(onde, size.height), traco); drawLine(cor, Offset(0f, onde), Offset(size.width, onde), traco)
                }
            },
        ) { casa ->
            val numero = jogo[casa]
            val ruim = casa in repetidas || casa in erradas
            val (fundo, frente) = when {
                casa == escolhida -> cores.primary to cores.onPrimary
                ruim -> cores.errorContainer to cores.onErrorContainer
                numero != 0 && numero == igual -> cores.primaryContainer to cores.onPrimaryContainer
                casa in vizinhas -> cores.surfaceContainerHigh to cores.onSurface
                else -> cores.surfaceContainerLow to cores.onSurface
            }
            val oQueHa = when { numero == 0 && jogo.notas[casa].isEmpty() -> stringResource(R.string.jogo_vazia); numero == 0 -> stringResource(R.string.sudoku_anotados, jogo.notas[casa].sorted().joinToString()); jogo.fixa(casa) -> stringResource(R.string.sudoku_da_mesa, numero); else -> "$numero" }
            val nome = stringResource(R.string.sudoku_casa, casa / 9 + 1, casa % 9 + 1, oQueHa)
            val aviso = if (casa in erradas) stringResource(R.string.sudoku_errado) else if (casa in repetidas) stringResource(R.string.sudoku_repetido) else null
            Box(Modifier.fillMaxSize().drawBehind { drawRect(fundo) }.semantics { contentDescription = nome; selected = casa == escolhida; if (aviso != null) stateDescription = aviso }.clickable { aoTocar(casa) }, Alignment.Center) {
                if (numero != 0) Algarismo(numero, cada * 0.62f, frente, if (jogo.fixa(casa)) FontWeight.ExtraBold else FontWeight.Normal)
                else if (jogo.notas[casa].isNotEmpty()) GradeDeJogo(3, { it % 3 to it / 3 }, Modifier.fillMaxSize(0.92f)) { i -> Box(contentAlignment = Alignment.Center) { if (i + 1 in jogo.notas[casa]) Algarismo(i + 1, cada * 0.27f, frente, FontWeight.Medium) } }
            }
        }
    }
}

/** Algarismo do tamanho da casa, e não da letra do Android: quem precisa de letra grande já tem a mesa inteira na largura da tela. */
@Composable
private fun Algarismo(numero: Int, altura: Dp, cor: Color, peso: FontWeight) {
    val tamanho = with(LocalDensity.current) { altura.toSp() }
    Text("$numero", Modifier.clearAndSetSemantics { }, color = cor, style = TextStyle(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontWeight = peso, fontSize = tamanho, lineHeight = tamanho * 1.15f), softWrap = false)
}

/** Os números em duas fileiras, ao alcance do polegar. O que já foi posto nove vezes se apaga. */
@Composable
private fun Teclado(jogo: Sudoku, anotando: Boolean, habilitado: Boolean, aoTocar: (Int?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    (1..10).chunked(5).forEach { fileira ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fileira.forEach { n ->
                val cores = MaterialTheme.colorScheme
                val pode = habilitado && (n == 10 || anotando || jogo.faltam(n) > 0)
                val nome = when { n == 10 -> stringResource(R.string.sudoku_apagar); anotando -> stringResource(R.string.sudoku_anotar_numero, n); else -> stringResource(R.string.sudoku_por, n) }
                Surface({ aoTocar(n.takeIf { it <= 9 }) }, Modifier.weight(1f).heightIn(min = 56.dp).semantics { contentDescription = nome }, pode, RoundedCornerShape(16.dp), if (anotando && n <= 9) cores.primaryContainer else cores.surfaceContainerHigh, if (anotando && n <= 9) cores.onPrimaryContainer else cores.onSurface) {
                    Box(contentAlignment = Alignment.Center) {
                        val forca = if (pode) 1f else 0.38f
                        if (n == 10) Icon(painterResource(R.drawable.ic_apagar), null, tint = cores.onSurface.copy(alpha = forca))
                        else Algarismo(n, 30.dp, (if (anotando) cores.onPrimaryContainer else cores.onSurface).copy(alpha = forca), FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
