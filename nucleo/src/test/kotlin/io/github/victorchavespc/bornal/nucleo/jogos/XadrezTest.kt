package io.github.victorchavespc.bornal.nucleo.jogos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XadrezTest {
    private fun PosicaoDeXadrez.contar(fundo: Int): Long = if (fundo == 0) 1 else if (fundo == 1) lances().size.toLong() else lances().sumOf { depois(it).contar(fundo - 1) }

    private fun jogar(lances: String) = lances.split(" ").fold(Xadrez.NOVO) { jogo, lance -> jogo.jogar(LanceDeXadrez.ler(lance)!!) ?: error("não aceitou $lance") }

    /** Quantas posições há a tantos lances: números conhecidos, que só saem certos se todas as regras de movimento estiverem certas. */
    @Test fun contaTodasAsPosicoesPossiveis() {
        assertEquals(listOf(20L, 400L, 8_902L, 197_281L), (1..4).map { PosicaoDeXadrez.INICIAL.contar(it) })
        // Posições escolhidas para apertar roque, tomada de passagem, promoção e peça cravada.
        mapOf(
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -" to listOf(48L, 2_039L, 97_862L),
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - -" to listOf(14L, 191L, 2_812L, 43_238L),
            "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq -" to listOf(6L, 264L, 9_467L),
            "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ -" to listOf(44L, 1_486L, 62_379L),
        ).forEach { (fen, conta) -> assertEquals(fen, conta, (1..conta.size).map { PosicaoDeXadrez.daFen(fen).contar(it) }) }
    }

    @Test fun mateDoPastor() {
        val jogo = jogar("e2e4 e7e5 f1c4 b8c6 d1h5 g8f6 h5f7")
        assertEquals(Xadrez.Situacao.MATE, jogo.situacao)
        assertTrue(jogo.acabou)
        assertFalse(jogo.posicao.vezDasBrancas)
        assertNull(jogo.jogar(LanceDeXadrez.ler("e8f7")!!))
        assertEquals(Xadrez.Situacao.EM_JOGO, jogo.desfazer().situacao)
    }

    @Test fun xequeObrigaASair() {
        val jogo = jogar("e2e4 f7f6 d1h5")
        assertEquals(Xadrez.Situacao.XEQUE, jogo.situacao)
        assertEquals(listOf("g7g6"), jogo.posicao.lances().map { "$it" })
    }

    @Test fun empates() {
        assertEquals(Xadrez.Situacao.REPETIU, jogar("g1f3 g8f6 f3g1 f6g8 g1f3 g8f6 f3g1 f6g8").situacao)
        assertTrue(PosicaoDeXadrez.daFen("7k/5Q2/6K1/8/8/8/8/8 b - -").let { it.lances().isEmpty() && !it.emXeque })
        assertTrue(PosicaoDeXadrez.daFen("7k/8/6K1/8/8/8/8/2B5 w - -").semMaterial)
        assertTrue(PosicaoDeXadrez.daFen("5b1k/8/6K1/8/8/8/8/2B5 w - -").semMaterial)
        assertFalse(PosicaoDeXadrez.daFen("2b4k/8/6K1/8/8/8/8/2B5 w - -").semMaterial)
        assertFalse(PosicaoDeXadrez.daFen("7k/8/6K1/8/8/8/P7/8 w - -").semMaterial)
        assertFalse(PosicaoDeXadrez.daFen("7k/8/6K1/8/8/8/8/1NN5 w - -").semMaterial)
    }

    @Test fun cinquentaLancesSemProgresso() {
        // Cavalos e torres passeiam ao acaso; os lances que dariam xeque, tomada ou empate antes da hora ficam de fora.
        var jogo = jogar("a2a4 a7a5 h2h4 h7h5")
        val sorte = kotlin.random.Random(3)
        while (jogo.situacao == Xadrez.Situacao.EM_JOGO) {
            val calmos = jogo.posicao.lances().filter { jogo.posicao[it.para] == null && jogo.posicao[it.de]!!.figura != Figura.PEAO }.shuffled(sorte)
            jogo = calmos.firstNotNullOf { lance -> jogo.jogar(lance)?.takeIf { it.situacao == Xadrez.Situacao.EM_JOGO || it.situacao == Xadrez.Situacao.CINQUENTA } }
        }
        assertEquals(Xadrez.Situacao.CINQUENTA, jogo.situacao)
    }

    @Test fun mostraOQueFoiTomado() {
        val jogo = jogar("e2e4 d7d5 e4d5 d8d5 b1c3 d5a5")
        assertEquals(listOf(Figura.PEAO), jogo.tomadas(brancas = true))
        assertEquals(listOf(Figura.PEAO), jogo.tomadas(brancas = false))
        // Na tomada de passagem, a casa de chegada está vazia.
        assertEquals(listOf(Figura.PEAO), jogar("e2e4 a7a6 e4e5 d7d5 e5d6").tomadas(brancas = false))
    }

    @Test fun guardaEContinua() {
        val jogo = jogar("e2e4 e7e5 g1f3 b8c6 f1b5 a7a6")
        assertEquals(jogo.posicao.chave, Xadrez.ler(jogo.paraTexto()).posicao.chave)
        assertEquals(2, Xadrez.ler("e2e4 e7e5 e4e5 g1f3").lances.size)
        assertEquals(0, Xadrez.ler("lixo").lances.size)
        assertEquals(0, Xadrez.ler(null).lances.size)
        val promove = Xadrez.ler("a2a4 b7b5 a4b5 a7a6 b5a6 c8b7 a6b7 g8f6 b7a8q")
        assertEquals(PecaDeXadrez(Figura.DAMA, true), promove.posicao[56])
        assertEquals("b7a8q", "${promove.lances.last()}")
    }
}
