package io.github.victorchavespc.bornal.nucleo.jogos

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuTest {
    /** Exemplo da Wikipédia, com a solução conhecida. */
    private val mesa = "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
    private val pronta = "534678912672195348198342567859761423426853791713924856961537284287419635345286179"
    private fun String.mesa() = map { it.digitToInt() }.toIntArray()

    @Test fun resolve() {
        assertEquals(pronta, MesaDeSudoku.resolver(mesa.mesa())!!.joinToString(""))
        assertEquals(1, MesaDeSudoku.solucoes(mesa.mesa()))
        assertEquals(2, MesaDeSudoku.solucoes(IntArray(81)))
        assertTrue(MesaDeSudoku.saiSemChutar(mesa.mesa()))
        // A primeira casa só aceitaria o 9, que já está na coluna dela.
        assertEquals(0, MesaDeSudoku.solucoes(("012345678" + "9" + "0".repeat(71)).mesa(), 1))
    }

    @Test fun criaComSolucaoUnicaEmTodosOsNiveis() {
        for (nivel in Sudoku.Nivel.entries) repeat(8) { semente ->
            val jogo = Sudoku.novo(nivel, Random(semente))
            val pistas = jogo.pistas.toIntArray()
            assertEquals("$nivel $semente", 1, MesaDeSudoku.solucoes(pistas))
            assertTrue("$nivel ${pistas.count { it != 0 }}", pistas.count { it != 0 } in nivel.pistas..nivel.pistas + 6)
            if (nivel != Sudoku.Nivel.DIFICIL) assertTrue("$nivel $semente", MesaDeSudoku.saiSemChutar(pistas))
        }
    }

    @Test fun jogaAnotaEApaga() {
        val jogo = Sudoku.ler("FACIL;0;$mesa;${"0".repeat(81)};${",".repeat(80)}")!!
        assertEquals(5, jogo[0])
        assertEquals("número da mesa não muda", jogo, jogo.por(0, 9))
        val notas = jogo.anotar(2, 1).anotar(2, 4).anotar(3, 4).anotar(3, 2)
        assertEquals(setOf(1, 4), notas.notas[2])
        assertEquals(setOf(1), notas.anotar(2, 4).notas[2])
        // Pôr o 4 tira o 4 das notas vizinhas.
        val com4 = notas.por(2, 4)
        assertEquals(4, com4[2])
        assertEquals(emptySet<Int>(), com4.notas[2])
        assertEquals(setOf(2), com4.notas[3])
        assertEquals(0, com4.por(2, 4)[2])
        assertEquals(0, com4.apagar(2)[2])
        assertEquals(setOf(0, 2), jogo.por(2, 5).repetidas())
    }

    @Test fun dicaLevaAteOFim() {
        var jogo = Sudoku.novo(Sudoku.Nivel.DIFICIL, Random(4)).let { it.por((0..80).first { casa -> !it.fixa(casa) }, 1) }
        assertFalse(jogo.venceu)
        while (true) { jogo = jogo.dica(null)?.second ?: break }
        assertTrue(jogo.venceu)
        assertTrue(jogo.dicas > 0)
        assertEquals(0, (1..9).sumOf(jogo::faltam))
        val vazia = Sudoku.novo(Sudoku.Nivel.FACIL, Random(4))
        val alvo = (0..80).last { !vazia.fixa(it) }
        assertEquals(alvo, vazia.dica(alvo)!!.first)
    }

    @Test fun guardaEContinua() {
        val jogo = Sudoku.novo(Sudoku.Nivel.MEDIO, Random(2)).let { it.dica(null)!!.second }.let { it.anotar((0..80).last { casa -> it[casa] == 0 }, 7) }
        assertEquals(jogo, Sudoku.ler(jogo.paraTexto()))
        assertNull(Sudoku.ler(null))
        assertNull(Sudoku.ler("lixo;1;2"))
        assertNull("mesa sem solução única", Sudoku.ler("FACIL;0;${"0".repeat(81)};${"0".repeat(81)};${",".repeat(80)}"))
    }
}
