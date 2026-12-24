package io.github.victorchavespc.bornal.nucleo

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SocorroTest {
    @Test fun entendeOsComandosDeVoz() {
        assertEquals(Comando.PROXIMO, Comando.de("próximo"))
        assertEquals(Comando.PROXIMO, Comando.de("Pode avançar, por favor."))
        assertEquals(Comando.ANTERIOR, Comando.de("volta"))
        assertEquals(Comando.REPETIR, Comando.de("fala de novo"))
        assertEquals("vale o último", Comando.ANTERIOR, Comando.de("próximo não volta"))
        assertNull(Comando.de("a pessoa está respirando"))
        assertNull("parte de palavra não vale", Comando.de("aproximou-se"))
        assertNull(Comando.de(""))
    }

    @Test fun triagemMalEscritaViraErro() {
        assertEquals(listOf(Situacao("A", listOf(Opcao("x", "Y")))), Triagem.ler("# A\nx | Y\n"))
        assertThrows(IllegalArgumentException::class.java) { Triagem.ler("x | Y") }
        assertThrows(IllegalArgumentException::class.java) { Triagem.ler("# A\nx") }
        assertThrows(IllegalArgumentException::class.java) { Triagem.ler("# A\n# B\nx | Y") }
    }

    /** Conta as batidas do som e mede o espaço entre elas: é o que a pessoa segue na RCP. */
    @Test fun somDaRcpTem110PorMinuto() {
        val som = Sons.rcp(RitmoRcp(comRespiracoes = false))
        assertEquals(60.0, som.size.toDouble() / Sons.TAXA, 0.001)
        val inicios = inicios(som)
        assertEquals(110, inicios.size)
        inicios.zipWithNext { a, b -> assertEquals(60_000.0 / 110, (b - a) * 1000.0 / Sons.TAXA, 1.0) }
    }

    @Test fun somDaRcpComSoprosAcompanhaATela() {
        val ritmo = RitmoRcp(comRespiracoes = true)
        val som = Sons.rcp(ritmo)
        val inicios = inicios(som)
        assertEquals(32, inicios.size)
        inicios.forEachIndexed { i, quadro ->
            val esperado = if (i < 30) RitmoRcp.Momento.Comprimir(i + 1) else RitmoRcp.Momento.Respirar(i - 29)
            assertEquals(esperado, ritmo.em(quadro * 1000L / Sons.TAXA + 5))
        }
    }

    @Test fun apitosComecamETerminamSemEstalo() = Apito.entries.forEach { tipo ->
        val som = Sons.apito(tipo)
        assertTrue("$tipo fraco", som.maxOf { abs(it.toInt()) } > 30_000)
        assertTrue("$tipo com estalo", abs(som.first().toInt()) < 3_000 && abs(som.last().toInt()) < 3_000)
    }

    @Test fun morseSoaNoTempoCerto() {
        val pulsos = Morse.pulsos("SOS A")
        val som = Sons.morse(pulsos, 100)
        assertEquals(pulsos.sumOf { it.unidades } * 100.0, som.size * 1000.0 / Sons.TAXA, 1.0)
        assertEquals(pulsos.count { it.ligado }, inicios(som).size)
        assertArrayEquals(ShortArray(0), Sons.morse(emptyList(), 100))
    }

    /** Quadros em que o som volta depois de pelo menos 20 ms de silêncio. */
    private fun inicios(som: ShortArray): List<Int> = buildList {
        var silencio = Sons.TAXA
        som.forEachIndexed { i, amostra ->
            if (amostra.toInt() == 0) silencio++ else { if (silencio > Sons.TAXA / 50) add(i); silencio = 0 }
        }
    }
}
