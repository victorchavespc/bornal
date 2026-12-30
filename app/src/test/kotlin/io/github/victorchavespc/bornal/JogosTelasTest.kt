package io.github.victorchavespc.bornal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.nucleo.jogos.CartaDeJogar
import io.github.victorchavespc.bornal.nucleo.jogos.ColunaDeCartas
import io.github.victorchavespc.bornal.nucleo.jogos.Damas
import io.github.victorchavespc.bornal.nucleo.jogos.Figura
import io.github.victorchavespc.bornal.nucleo.jogos.MesaDeSudoku
import io.github.victorchavespc.bornal.nucleo.jogos.Paciencia
import io.github.victorchavespc.bornal.nucleo.jogos.PecaDeXadrez
import io.github.victorchavespc.bornal.nucleo.jogos.Sudoku
import io.github.victorchavespc.bornal.nucleo.jogos.Xadrez
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.Lugares
import io.github.victorchavespc.bornal.ui.TelaDamas
import io.github.victorchavespc.bornal.ui.TelaPaciencia
import io.github.victorchavespc.bornal.ui.TelaSudoku
import io.github.victorchavespc.bornal.ui.TelaXadrez
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class JogosTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/j-$nome.png")
    private fun aparece(texto: String) = regra.onNodeWithText(texto, substring = true).performScrollTo().assertIsDisplayed()
    private fun tocar(descricao: String) = regra.onNodeWithContentDescription(descricao, substring = true).performClick()
    private fun ha(descricao: String) = regra.onAllNodes(hasContentDescription(descricao, substring = true)).fetchSemanticsNodes().size
    private fun podeIr() = regra.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pode ir aqui")).fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].first().take(2) }.toSet()

    private var xadrez by mutableStateOf(Xadrez.NOVO)
    private var damas by mutableStateOf(Damas.NOVO)
    private var paciencia by mutableStateOf(Paciencia.nova(1, Random(3)))
    private var sudoku by mutableStateOf(Sudoku.novo(Sudoku.Nivel.FACIL, Random(1)))
    private var lugares by mutableStateOf(Lugares.PARADO)

    private fun jogarXadrez(aparencia: Aparencia = Aparencia.AUTOMATICA) = vitrine.mostrar(aparencia) { TelaXadrez(xadrez, lugares, {}, { lugares = it }) { xadrez = it } }
    private fun jogarDamas(aparencia: Aparencia = Aparencia.AUTOMATICA) = vitrine.mostrar(aparencia) { TelaDamas(damas, lugares, {}, { lugares = it }) { damas = it } }
    private fun jogarPaciencia(aparencia: Aparencia = Aparencia.AUTOMATICA, recomecou: (Int) -> Unit = {}) = vitrine.mostrar(aparencia) { TelaPaciencia(paciencia, {}, {}, recomecou) { paciencia = it } }
    private fun jogarSudoku(aparencia: Aparencia = Aparencia.AUTOMATICA, comecou: (Sudoku.Nivel) -> Unit = {}) = vitrine.mostrar(aparencia) { TelaSudoku(sudoku, {}, {}, comecou) { sudoku = it } }

    @Test fun xadrezLanceALance() {
        jogarXadrez()
        regra.onNodeWithContentDescription("Desfazer").assertIsNotEnabled()
        tocar("g1, Cavalo das brancas"); assertEquals(setOf("f3", "h3"), podeIr())
        // Tocar noutra peça troca a escolha; numa casa que não vale, desiste.
        tocar("e2, Peão das brancas"); assertEquals(setOf("e3", "e4"), podeIr())
        tocar("e5, vazia"); assertEquals(emptySet<String>(), podeIr())
        tocar("e2, Peão das brancas"); tocar("e4, vazia")
        assertEquals("e2e4", xadrez.paraTexto()); aparece("Vez das pretas")
        tocar("d7, Peão das pretas"); tocar("d5, vazia"); tocar("e4, Peão das brancas"); fotografar("xadrez")
        tocar("d5, Peão das pretas")
        assertEquals(listOf(Figura.PEAO), xadrez.tomadas(brancas = false))
        regra.onNodeWithContentDescription("Peças pretas tomadas: Peão").assertExists()
        tocar("Desfazer"); assertEquals("e2e4 d7d5", xadrez.paraTexto())
        tocar("Novo jogo"); regra.onNodeWithText("O jogo de agora se perde.").assertIsDisplayed(); regra.onNodeWithText("Começar").performClick()
        assertEquals("", xadrez.paraTexto())
    }

    @Test fun xadrezXequeMate() {
        xadrez = Xadrez.ler("e2e4 e7e5 f1c4 b8c6 d1h5 g8f6"); lugares = Lugares.DE_FRENTE
        jogarXadrez(Aparencia.ESCURA)
        tocar("h5, Dama das brancas"); tocar("f7, Peão das pretas")
        fotografar("xadrez-mate")
        aparece("As brancas venceram"); aparece("Xeque-mate.")
        tocar("e8, Rei das pretas"); assertEquals(emptySet<String>(), podeIr())
        regra.onNodeWithText("Jogar outra vez").performScrollTo().performClick(); assertEquals("", xadrez.paraTexto())
    }

    @Test fun xadrezPromocao() {
        xadrez = Xadrez.ler("a2a4 b7b5 a4b5 a7a6 b5a6 c8b7 a6b7 g8f6")
        jogarXadrez(Aparencia.SOL_FORTE)
        tocar("b7, Peão das brancas"); fotografar("xadrez-sol"); tocar("a8, Torre das pretas")
        regra.onNodeWithText("Cavalo").performClick()
        assertEquals(PecaDeXadrez(Figura.CAVALO, true), xadrez.posicao[56])
    }

    @Test fun xadrezDeMaoEmMao() {
        lugares = Lugares.VIRA
        jogarXadrez(Aparencia.VERMELHA)
        fun alto(casa: String) = regra.onNodeWithContentDescription("$casa,", substring = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(alto("a1") > alto("a8"))
        tocar("e2, Peão das brancas"); tocar("e4, vazia"); regra.waitForIdle(); regra.mainClock.advanceTimeBy(1_500); regra.waitForIdle()
        fotografar("xadrez-vira")
        assertTrue("o tabuleiro não girou para as pretas", alto("a1") < alto("a8"))
    }

    @Test fun damasTomaEmCadeia() {
        jogarDamas()
        tocar("c3, Pedra das brancas"); assertEquals(setOf("b4", "d4"), podeIr()); fotografar("damas")
        tocar("d4, vazia"); aparece("Vez das pretas")
        // Até aqui, qualquer pedra; agora só vale a que toma.
        damas = Damas.ler("c3-d4 b6-c5"); regra.waitForIdle()
        aparece("É obrigado a tomar")
        tocar("a3, Pedra das brancas"); assertEquals(emptySet<String>(), podeIr())
        tocar("d4, Pedra das brancas"); assertEquals(setOf("b6"), podeIr()); tocar("b6, vazia")
        assertEquals("c3-d4 b6-c5 d4-b6", damas.paraTexto()); aparece("Brancas: 12. Pretas: 11.")
    }

    @Test fun damasParaEmCadaPulo() {
        // Partida sorteada até aparecer uma tomada de duas pedras: a pessoa toca em cada parada.
        var partida = Damas.NOVO; var semente = 0
        while (partida.acabou || partida.posicao.lances().singleOrNull()?.tomadas?.size != 2) partida = if (partida.acabou || partida.lances.size > 40) { semente++; Damas.NOVO } else partida.jogar(partida.posicao.lances().random(Random(semente * 100 + partida.lances.size)))!!
        damas = partida; lugares = Lugares.DE_FRENTE
        val lance = partida.posicao.lances().single()
        fun nome(casa: Int) = "${'a' + casa % 8}${casa / 8 + 1},"
        jogarDamas(Aparencia.ESCURA)
        tocar(nome(lance.caminho[0])); tocar(nome(lance.caminho[1])); assertEquals(partida.lances.size, damas.lances.size); fotografar("damas-cadeia")
        tocar(nome(lance.caminho[2])); assertEquals(partida.lances + lance, damas.lances)
    }

    @Test fun pacienciaTocaEVaiSozinha() {
        jogarPaciencia()
        fotografar("paciencia")
        val antes = paciencia
        tocar("Monte com 24 cartas"); assertEquals(antes.virar(), paciencia); aparece("23 cartas no monte")
        regra.onNodeWithText("Dica").performScrollTo().performClick(); fotografar("paciencia-dica")
        repeat(40) {
            val dica = paciencia.dica()
            val esperado = if (dica == null) paciencia.virar() else paciencia.mover(dica.de, dica.para, dica.quantas)
            if (dica == null) tocar("Monte ") else paciencia = esperado!!
            regra.waitForIdle(); assertEquals(esperado, paciencia)
        }
        fotografar("paciencia-no-meio")
    }

    private fun c(texto: String) = CartaDeJogar.ler(texto)!!

    /** Baralho inteiro, com as colunas dadas e o resto no monte. */
    private fun mesa(vararg colunas: String): Paciencia {
        val abertas = colunas.map { it.split(" ").map(::c) }
        return Paciencia(CartaDeJogar.BARALHO - abertas.flatten().toSet(), emptyList(), listOf(0, 0, 0, 0), abertas.map { ColunaDeCartas(emptyList(), it) } + List(7 - colunas.size) { ColunaDeCartas() })
    }

    @Test fun pacienciaArrasta() {
        paciencia = mesa("9e 8c 7p", "9p", "1o", "5c")
        jogarPaciencia(Aparencia.ESCURA)
        fun meio(nome: String) = regra.onNodeWithContentDescription(nome, substring = true).fetchSemanticsNode().boundsInRoot.let { it.topCenter.copy(y = it.top + 20f) }
        fun arrastar(de: String, para: String) { val (a, b) = meio(de) to meio(para); regra.onRoot().performTouchInput { swipe(a, b.copy(y = b.y + 90f), 400) }; regra.waitForIdle() }
        // O 8 leva o 7 junto; em cima do 5, não cabe e volta.
        arrastar("8 de copas", "5 de copas"); assertEquals("9e 8c 7p", paciencia.colunas[0].abertas.joinToString(" "))
        arrastar("8 de copas", "9 de paus"); assertEquals("9p 8c 7p", paciencia.colunas[1].abertas.joinToString(" "))
        fotografar("paciencia-escura")
        tocar("Ás de ouros"); assertEquals(1, paciencia.naipes[3]); assertEquals(1, ha("Coluna 3, vazia"))
        // Quem usa leitor de tela escolhe o destino pelo nome.
        val acoes = regra.onNodeWithContentDescription("8 de copas", substring = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!
        assertEquals(listOf("Levar para a coluna 1"), acoes.map { it.label })
        regra.runOnIdle { acoes[0].action() }; assertEquals("9e 8c 7p", paciencia.colunas[0].abertas.joinToString(" "))
    }

    @Test fun pacienciaTermina() {
        paciencia = Paciencia(emptyList(), emptyList(), listOf(11, 11, 11, 11), listOf("13e 12c", "13c 12e", "13p 12o", "13o 12p").map { coluna -> ColunaDeCartas(emptyList(), coluna.split(" ").map(::c)) } + List(3) { ColunaDeCartas() })
        var vira = 0
        jogarPaciencia(Aparencia.VERMELHA) { vira = it }
        fotografar("paciencia-vermelha")
        regra.onNodeWithText("Subir o que falta").performScrollTo().performClick()
        regra.waitUntil(8_000) { paciencia.venceu }
        aparece("Você venceu!"); fotografar("paciencia-venceu")
        regra.onNodeWithText("Jogar outra vez").performClick(); regra.onNodeWithText("Virar três", substring = true).performClick(); assertEquals(3, vira)
    }

    @Test fun sudokuJogaEAnota() {
        jogarSudoku()
        val vazias = (0..80).filter { !sudoku.fixa(it) }; val certa = MesaDeSudoku.resolver(sudoku.pistas.toIntArray())!!
        fun casa(i: Int) = "Linha ${i / 9 + 1}, coluna ${i % 9 + 1},"
        tocar(casa(vazias[0])); tocar("Pôr ${certa[vazias[0]]}"); assertEquals(certa[vazias[0]], sudoku[vazias[0]])
        tocar(casa(vazias[1])); regra.onNodeWithText("Anotar").performClick(); tocar("Anotar 2"); tocar("Anotar 7")
        assertEquals(setOf(2, 7), sudoku.notas[vazias[1]]); assertEquals(1, ha("${casa(vazias[1])} anotados: 2, 7")); fotografar("sudoku")
        regra.onNodeWithText("Anotar").performClick()
        val errado = (1..9).first { it != certa[vazias[1]] && sudoku.faltam(it) > 0 }
        tocar("Pôr $errado"); regra.onNodeWithText("Conferir").performScrollTo().performClick(); aparece("1 número errado"); fotografar("sudoku-errado")
        tocar("Apagar"); regra.onNodeWithText("Dica").performScrollTo().performClick(); assertEquals(certa[vazias[1]], sudoku[vazias[1]])
    }

    @Test fun sudokuTermina() {
        while (sudoku.faltam > 1) sudoku = sudoku.dica(null)!!.second
        var nivel: Sudoku.Nivel? = null
        jogarSudoku(Aparencia.ESCURA) { nivel = it }
        aparece("Fácil: falta 1 casa"); fotografar("sudoku-escuro")
        regra.onNodeWithText("Dica").performScrollTo().performClick(); aparece("Pronto, tudo certo!")
        regra.onNodeWithText("Jogar outra vez").performScrollTo().performClick(); regra.onNodeWithText("Difícil").performClick(); assertEquals(Sudoku.Nivel.DIFICIL, nivel)
    }

    @Test @Config(qualifiers = CURTA) fun sudokuEmTelaCurta() { jogarSudoku(Aparencia.VERMELHA); fotografar("sudoku-curta") }
    @Test @Config(qualifiers = CURTA) fun pacienciaEmTelaCurta() { jogarPaciencia(Aparencia.SOL_FORTE); fotografar("paciencia-curta") }
    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi") fun xadrezDeitado() { jogarXadrez(); fotografar("xadrez-deitado") }
    @Test @Config(qualifiers = "pt-rBR-w832dp-h384dp-land-450dpi") fun pacienciaDeitada() { jogarPaciencia(); fotografar("paciencia-deitada") }
    @Test @Config(qualifiers = "pt-rBR-w1280dp-h800dp-land-320dpi") fun sudokuEmTablet() { jogarSudoku(); fotografar("sudoku-tablet") }
    @Test @Config(qualifiers = "pt-rBR-w800dp-h1280dp-320dpi") fun damasEmTablet() { jogarDamas(); fotografar("damas-tablet") }
}
