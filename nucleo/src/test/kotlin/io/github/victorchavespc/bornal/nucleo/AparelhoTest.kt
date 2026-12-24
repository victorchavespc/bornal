package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AparelhoTest {
    private fun atitude(vararg valores: Number) = Atitude(FloatArray(9) { valores[it].toFloat() })

    @Test fun rumoDeitadoEEmPe() {
        // Deitado, topo da tela para o norte: x aponta leste, y norte, z para cima.
        val norte = atitude(1, 0, 0, 0, 1, 0, 0, 0, 1)
        assertEquals(0.0, norte.rumo, 0.01); assertEquals(0.0, norte.inclinacao, 0.01); assertEquals(0.0, norte.mira, 0.01)
        // Deitado, topo para o leste: x aponta sul.
        assertEquals(90.0, atitude(0, 1, 0, -1, 0, 0, 0, 0, 1).rumo, 0.01)
        // Em pé, costas para o norte: x leste, y para cima, z (tela) para o sul.
        val emPe = atitude(1, 0, 0, 0, 0, -1, 0, 1, 0)
        assertEquals(0.0, emPe.rumo, 0.01); assertEquals(90.0, emPe.inclinacao, 0.01); assertEquals(90.0, emPe.mira, 0.01)
    }

    @Test fun pontosEGiro() {
        assertEquals(listOf("N", "NE", "L", "S", "O", "N"), listOf(359.0, 45.0, 90.0, 185.0, 270.0, 22.0).map(Atitude::ponto))
        assertEquals(20.0, Atitude.giro(350.0, 10.0), 0.001)
        assertEquals(-20.0, Atitude.giro(10.0, 350.0), 0.001)
    }

    @Test fun respiracaoContaAteCincoNosDoisSentidos() {
        assertEquals(Respiracao.Momento(true, 1, 0f), Respiracao.em(0))
        assertEquals(5, Respiracao.em(4_999).conta)
        assertEquals(Respiracao.Momento(false, 1, 0f), Respiracao.em(5_000))
        assertEquals(Respiracao.Momento(true, 1, 0f), Respiracao.em(10_000))
    }

    @Test fun alertaDeTempestade() {
        val hora = 3_600_000L
        fun serie(vararg pressoes: Double) = pressoes.mapIndexed { i, p -> Barometro.Leitura(i * hora, p) }
        assertTrue(Barometro.alerta(serie(1010.0, 1008.5, 1007.0, 1006.0)))
        assertFalse(Barometro.alerta(serie(1010.0, 1009.5, 1009.0, 1008.0)))
        assertFalse("pouco tempo de leitura", Barometro.alerta(serie(1010.0, 1000.0)))
        val leituras = serie(1010.25, 1009.5)
        assertEquals(leituras, Barometro.ler(Barometro.escrever(leituras) + "\nestragada\n1 x"))
    }

    @Test fun dosesDaTabelaOficial() {
        assertTrue(DoseDeCloro.entries.filter { it.gotas != null }.all { it.gotas == 2 * it.litros })
        assertEquals(listOf(20 to 2, 200 to 15, 1000 to 100), DoseDeCloro.entries.filter { it.mililitros != null }.map { it.litros to it.mililitros })
    }
}
