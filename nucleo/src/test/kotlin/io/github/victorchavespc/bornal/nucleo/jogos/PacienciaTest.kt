package io.github.victorchavespc.bornal.nucleo.jogos

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacienciaTest {
    private fun c(texto: String) = CartaDeJogar.ler(texto)!!
    private fun coluna(abertas: String = "", fechadas: String = "") = ColunaDeCartas(fechadas.split(" ").filter { it.isNotEmpty() }.map(::c), abertas.split(" ").filter { it.isNotEmpty() }.map(::c))
    private fun mesa(vararg colunas: ColunaDeCartas, monte: String = "", descarte: String = "", naipes: List<Int> = listOf(0, 0, 0, 0)) =
        Paciencia(coluna(monte).abertas, coluna(descarte).abertas, naipes, colunas.toList() + List(7 - colunas.size) { ColunaDeCartas() })

    private fun Paciencia.todas() = monte + descarte + colunas.flatMap { it.fechadas + it.abertas } + naipes.flatMapIndexed { i, ate -> (1..ate).map { CartaDeJogar(Naipe.entries[i], it) } }

    @Test fun distribui() {
        val jogo = Paciencia.nova(sorte = Random(1))
        assertEquals((0..6).toList(), jogo.colunas.map { it.fechadas.size })
        assertTrue(jogo.colunas.all { it.abertas.size == 1 })
        assertEquals(24, jogo.monte.size)
        assertEquals(CartaDeJogar.BARALHO.toSet(), jogo.todas().toSet())
    }

    @Test fun desceAlternandoCor() {
        val jogo = mesa(coluna("9e"), coluna("8c", "2o"), coluna("8p"), coluna("13c 12e", "5p"))
        val depois = jogo.mover(Monte.Coluna(1), Monte.Coluna(0))!!
        assertEquals("9e 8c", depois.colunas[0].abertas.joinToString(" "))
        // A carta fechada que ficou por cima se abre sozinha.
        assertEquals(ColunaDeCartas(emptyList(), listOf(c("2o"))), depois.colunas[1])
        assertNull(jogo.mover(Monte.Coluna(2), Monte.Coluna(0)))
        // Só rei, com o que vier junto, ocupa coluna vazia.
        assertNull(jogo.mover(Monte.Coluna(0), Monte.Coluna(4)))
        assertEquals("13c 12e", jogo.mover(Monte.Coluna(3), Monte.Coluna(4), 2)!!.colunas[4].abertas.joinToString(" "))
        assertNull(jogo.mover(Monte.Coluna(3), Monte.Coluna(4), 3))
    }

    @Test fun sobeNaOrdemEPodeVoltar() {
        val jogo = mesa(coluna("2c"), coluna("3p"), descarte = "1c")
        assertNull(jogo.mover(Monte.Coluna(0), Monte.Naipes(1)))
        val as1 = jogo.mover(Monte.Descarte, Monte.Naipes(1))!!
        val dois = as1.mover(Monte.Coluna(0), Monte.Naipes(1))!!
        assertEquals(2, dois.naipes[1])
        assertEquals("3p 2c", dois.mover(Monte.Naipes(1), Monte.Coluna(1))!!.colunas[1].abertas.joinToString(" "))
        assertNull(jogo.mover(Monte.Descarte, Monte.Naipes(0)))
    }

    @Test fun viraUmaOuTres() {
        val jogo = mesa(monte = "1e 2e 3e 4e").copy(vira = 3)
        val uma = jogo.virar()!!
        assertEquals("1e 2e 3e", uma.descarte.joinToString(" "))
        assertEquals("1e 2e 3e 4e", uma.virar()!!.descarte.joinToString(" "))
        // O descarte volta a ser o monte, na mesma ordem.
        assertEquals(jogo, uma.virar()!!.virar())
        assertNull(mesa(coluna("1e")).virar())
    }

    @Test fun toqueMandaAoMelhorLugar() {
        val jogo = mesa(coluna("13e"), coluna("2c"), coluna("3p"), naipes = listOf(0, 1, 0, 0))
        assertEquals(Monte.Naipes(1), jogo.destino(Monte.Coluna(1)))
        assertNull("rei de uma coluna vazia para outra não muda nada", jogo.destino(Monte.Coluna(0)))
        assertEquals(Monte.Coluna(2), jogo.copy(naipes = listOf(0, 0, 0, 0)).destino(Monte.Coluna(1)))
    }

    @Test fun dicaSempreVale() {
        repeat(60) { semente ->
            var jogo = Paciencia.nova(if (semente % 2 == 0) 1 else 3, Random(semente))
            var semAndar = 0
            while (!jogo.venceu && semAndar < 60) {
                val dica = jogo.dica()
                jogo = if (dica != null) (jogo.mover(dica.de, dica.para, dica.quantas) ?: error("$dica")).also { semAndar = 0 } else { semAndar++; jogo.virar() ?: break }
                assertEquals(52, jogo.todas().toSet().size)
            }
        }
    }

    @Test fun terminaSozinhaQuandoSoFaltaSubir() {
        var jogo = mesa(coluna("13e 12c 11e 10c"), coluna("13c 12e 11c 10e"), coluna("13p 12o 11p 10o"), coluna("13o 12p 11o 10p"), naipes = listOf(9, 9, 9, 9))
        assertTrue(jogo.soFaltaSubir)
        var vezes = 0
        while (!jogo.venceu) { jogo = jogo.subirUma()!!; vezes++ }
        assertEquals(16, vezes)
        assertTrue(!jogo.soFaltaSubir)
    }

    @Test fun guardaEContinua() {
        val jogo = Paciencia.nova(3, Random(7)).virar()!!
        assertEquals(jogo, Paciencia.ler(jogo.paraTexto()))
        assertNull(Paciencia.ler(null))
        assertNull(Paciencia.ler("lixo"))
        val texto = jogo.paraTexto()
        assertNull("carta repetida", Paciencia.ler(texto.replaceFirst("${jogo.monte[0]},", "${jogo.monte[1]},")))
    }
}
