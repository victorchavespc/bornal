package io.github.victorchavespc.bornal.nucleo.jogos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DamasTest {
    private fun casa(nome: String) = (nome[1] - '1') * 8 + (nome[0] - 'a')

    /** "b3" pedra branca, "Bb3" dama branca, "pc5" pedra preta, "Pc5" dama preta. */
    private fun mesa(vararg pedras: String, brancas: Boolean = true) = PosicaoDeDamas(
        MutableList<Pedra?>(64) { null }.also { casas -> pedras.forEach { p -> casas[casa(p.takeLast(2))] = Pedra(p[0].lowercaseChar() == 'b' && p.length == 3, p.length == 3 && p[0].isUpperCase()) } }, brancas,
    )

    private fun PosicaoDeDamas.contar(fundo: Int): Long = if (fundo == 1) lances().size.toLong() else lances().sumOf { depois(it).contar(fundo - 1) }

    @Test fun comeca() {
        assertEquals(12, Damas.NOVO.restam(true))
        assertEquals(12, Damas.NOVO.restam(false))
        assertTrue((0..63).all { Damas.NOVO.posicao[it] == null || PosicaoDeDamas.escura(it) })
        assertEquals(Pedra(true), Damas.NOVO.posicao[0])
        // Os mesmos números que dá a biblioteca pydraughts, na variante brasileira.
        assertEquals(listOf(7L, 49L, 302L, 1_469L, 7_473L, 37_628L), (1..6).map { PosicaoDeDamas.INICIAL.contar(it) })
    }

    /** Posições de partidas sorteadas, com damas, e quantos lances e respostas a pydraughts conta em cada uma. */
    @Test fun contaIgualEmPosicoesSoltas() {
        mapOf(
            "B:Wa1,c3,e3,g3,e1,g1,d2,f2:Be5,b6,d6,f6,h6,b8,d8,f8,h8,Kc1" to (16L to 114L),
            "W:Wc3:Bd6,h6,g7,b8,h8,f2,Kg1" to (2L to 16L),
            "B:Wa1,d4,h4,c1,e1,g1,b2,d2,a3,Kb8:Bh6,a7,e7,g7,d8,h8" to (6L to 55L),
            "W:Wg5:Ba5,d6,a7,c7,e7,Ka1,Ke1" to (2L to 22L),
            "W:Wa1,e3,d4,a5,f6,d2,h2,Kf8:Ba7,b2" to (1L to 1L),
            "W:Wa1,h2:Bf4,h4,h6,a7,e7,b8,d8,h8,Kg3" to (1L to 10L),
            "W:Wa1,c3,e3,h6,d2,Ka3:Bh4,c7,h8" to (13L to 46L),
            "W:Wh4,h6:Bb6,f6,f8,h8,Ke3" to (2L to 2L),
            "W:Wd4,g1,b2,d2,f2,h2,a3,Kb8:Ba5,e5,h8" to (3L to 6L),
            "W:We1,b2,h2:Bf4,a5,f6,a7,c7,d8,f8,h8,Kf2" to (1L to 2L),
            "W:Wa1,g3,f4,c1,g1,b2,d2,Kd8:Bb4,g5,a7,b8,h8" to (2L to 10L),
            "B:Wf6:Bb4,c7,h8,Kg1" to (12L to 23L),
            "W:Wf2:Be3,d4,b6,f6,h6,a7,b8,d8,Kg1" to (1L to 13L),
            "B:Wa1,f4,d6,b2,h2,Kc3:Bh6" to (1L to 1L),
            "B:Wf6:BKa3" to (7L to 13L),
            "B:Wa1,d4,h4,g1,d2,h2,a3:Ba5,b6,f6,h6,e7,g7,b8,d8,h8,Kc1" to (1L to 5L),
            "W:Wc1,h6:Bf6,e7,b8,a3,Ka1" to (3L to 15L),
            "B:Wa1,f4,h4:Bc3,d6,a7,e7,g7,b8,d8,h8,Kb6" to (16L to 55L),
            "W:Wa1,d4:Bg3,d6,c7,e7,d8,h8,Kh6" to (3L to 16L),
            "B:Wd4,b2:Bb6,g7,d8,f8,h8,Kh2" to (14L to 50L),
        ).forEach { (fen, conta) ->
            val (vez, brancas, pretas) = fen.split(":")
            fun pedras(de: String, letra: Char) = de.drop(1).split(",").filter { it.isNotEmpty() }.map { if (it[0] == 'K') "${letra.uppercaseChar()}${it.drop(1)}" else "$letra$it" }
            val mesa = mesa(*(pedras(brancas, 'b') + pedras(pretas, 'p')).toTypedArray(), brancas = vez == "W")
            assertEquals(fen, conta, mesa.contar(1) to mesa.contar(2))
        }
    }

    @Test fun tomarEObrigatorioInclusiveParaTras() {
        assertEquals(listOf("d4-b6"), mesa("bd4", "pc5", "ba1").lances().map { "$it" })
        assertEquals(listOf("d4-b2"), mesa("bd4", "pc3", "bh2").lances().map { "$it" })
    }

    @Test fun valeATomadaQueLevaMais() {
        // De um lado uma pedra; do outro, duas.
        val lances = mesa("bd4", "pc5", "pe5", "pg7").lances()
        assertEquals(listOf("d4-f6-h8"), lances.map { "$it" })
        assertEquals(2, lances.single().tomadas.size)
    }

    @Test fun damaVoaEEscolheOndeParar() {
        assertEquals(13, mesa("Bd4").lances().size)
        assertEquals(setOf("a1-e5", "a1-f6", "a1-g7", "a1-h8"), mesa("Ba1", "pd4").lances().map { "$it" }.toSet())
        // Duas pedras coladas não se pulam.
        assertTrue(mesa("Ba1", "pd4", "pe5").lances().none { it.tomadas.isNotEmpty() })
    }

    @Test fun pedraQuePassaPelaUltimaFilaTomandoContinuaPedra() {
        val antes = mesa("bb6", "pc7", "pe7")
        val lance = antes.lances().single()
        assertEquals("b6-d8-f6", "$lance")
        assertEquals(Pedra(true, dama = false), antes.depois(lance)[casa("f6")])
        val coroa = mesa("ba7", "pf2").lances().single()
        assertEquals(Pedra(true, dama = true), mesa("ba7", "pf2").depois(coroa)[casa("b8")])
    }

    /** As tomadas só saem no fim: a mesma pedra barra o caminho e não é pulada de novo. */
    @Test fun naoPulaAMesmaPedraDuasVezes() {
        mesa("Ba1", "pb2", "pe5", "pc5", "pg5", "pe3").lances().forEach { lance -> assertEquals("$lance", lance.tomadas.size, lance.tomadas.toSet().size) }
    }

    @Test fun perdeQuemFicaSemLance() {
        assertEquals(0, mesa("ba3", "pb4", "pc5", brancas = true).lances().size)
        var jogo = Damas.NOVO
        val sorte = kotlin.random.Random(5)
        while (!jogo.acabou) jogo = jogo.jogar(jogo.posicao.lances().random(sorte))!!
        assertNull(jogo.posicao.lances().firstOrNull()?.let(jogo::jogar))
        assertEquals(jogo.lances.size - 1, jogo.desfazer().lances.size)
    }

    @Test fun empataSeSoDamasPasseiam() {
        val fim = (1..40).fold(mesa("Ba1", "Ph8", "bh2", "pa7", "bb4", "pg5")) { p, _ -> PosicaoDeDamas(List(64) { p[it] }, !p.vezDasBrancas, p.semProgresso + 1) }
        assertEquals(40, fim.semProgresso)
        val vai = mesa("Bd4", "Ph2")
        assertEquals(1, vai.depois(vai.lances().first()).semProgresso)
        val pedra = mesa("Bd4", "ba3", "ph6")
        assertEquals(0, pedra.depois(pedra.lances().first { it.de == casa("a3") }).semProgresso)
    }

    /** Dama contra dama e outros finais iguais: cinco lances de cada lado e está empatado. */
    @Test fun finalSemVencedorEmpataEmCinco() {
        assertTrue(mesa("Bd4", "Ph2").finalIgual)
        assertTrue(mesa("Bd4", "Bf6", "Ph2", "pa7").finalIgual)
        assertTrue(!mesa("Bd4", "Bf6", "Bb2", "Ph2").finalIgual)
        assertTrue(!mesa("Bd4", "ph2").finalIgual)
        var fim = mesa("Bb2", "Pb8")
        repeat(10) { n -> fim = fim.depois(fim.lances().first { it.tomadas.isEmpty() && it.para in listOf(casa("a1"), casa("b8"), casa("b2"), casa("a7")) }.also { assertTrue("$n", !fim.deveTomar) }) }
        assertEquals(10, fim.noFinal)
    }

    @Test fun guardaEContinua() {
        var jogo = Damas.NOVO
        val sorte = kotlin.random.Random(9)
        repeat(30) { if (!jogo.acabou) jogo = jogo.jogar(jogo.posicao.lances().random(sorte))!! }
        assertEquals(jogo.posicao.chave, Damas.ler(jogo.paraTexto()).posicao.chave)
        assertEquals(1, Damas.ler("c3-d4 lixo f6-e5").lances.size)
        assertEquals(0, Damas.ler(null).lances.size)
    }
}
