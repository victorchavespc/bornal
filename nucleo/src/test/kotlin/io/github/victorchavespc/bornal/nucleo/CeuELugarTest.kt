package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.time.Instant
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CeuELugarTest {
    private fun em(texto: String) = Instant.parse(texto).toEpochMilli()
    private fun separacao(a: Posicao, b: Posicao): Double {
        fun r(g: Double) = Math.toRadians(g)
        return Math.toDegrees(acos((sin(r(a.altura)) * sin(r(b.altura)) + cos(r(a.altura)) * cos(r(b.altura)) * cos(r(a.azimute - b.azimute))).coerceIn(-1.0, 1.0)))
    }

    /** Datas conhecidas: grande conjunção de 2020, trânsito de Vênus de 2012 e oposições de Marte e Júpiter. */
    @Test fun planetasNoLugarCerto() {
        fun p(planeta: Planeta, t: Long) = Ceu.planeta(planeta, t, -13.0, -38.5)
        fun sol(t: Long) = Ceu.sol(t, -13.0, -38.5)
        em("2020-12-21T18:20:00Z").let { assertTrue(separacao(p(Planeta.JUPITER, it), p(Planeta.SATURNO, it)) < 0.35) }
        em("2012-06-06T01:30:00Z").let { assertTrue(separacao(p(Planeta.VENUS, it), sol(it)) < 0.7) }
        em("2020-10-13T23:00:00Z").let { assertTrue(separacao(p(Planeta.MARTE, it), sol(it)) > 174) }
        em("2023-11-03T05:00:00Z").let { assertTrue(separacao(p(Planeta.JUPITER, it), sol(it)) > 177) }
        // Mercúrio nunca se afasta mais de 28 graus do sol, nem Vênus mais de 48.
        for (dia in 0L..700L step 7) {
            val t = em("2026-01-01T00:00:00Z") + dia * 86_400_000
            assertTrue(separacao(p(Planeta.MERCURIO, t), sol(t)) < 28.9)
            assertTrue(separacao(p(Planeta.VENUS, t), sol(t)) < 48)
        }
    }

    @Test fun cruzeiroDoSulPassaAltoEmJunho() {
        // Acrux cruza o meridiano perto das 19h30 do começo de junho em Salvador, a 40 graus de altura no sul.
        val alturas = (0..48).map { Ceu.estrela(186.65, -63.10, em("2026-06-01T18:00:00Z") + it * 600_000L, -12.97, -38.5) }
        val topo = alturas.maxBy { it.altura }
        assertEquals(39.9, topo.altura, 0.3)
        assertEquals(180.0, topo.azimute, 3.0)
    }

    @Test fun cartaDoCeuDoApp() {
        val carta = CartaDoCeu.ler(File(File(System.getProperty("bornal.guias")).parentFile, "ceu.txt").readText())
        assertTrue(carta.estrelas.size > 800)
        assertEquals(88, carta.constelacoes.map { it.nome }.toSet().size)
        assertEquals("Sirius", carta.estrelas.minBy { it.grandeza }.nome)
        // Todo traço começa e termina perto de uma estrela do catálogo: pega erro de conversão de coordenada.
        val cruzeiro = carta.constelacoes.first { it.nome == "Cruzeiro do Sul" }
        cruzeiro.tracos.flatten().forEach { (a, d) ->
            assertTrue("$a $d", carta.estrelas.any { abs(it.ascensao - a) * cos(Math.toRadians(d)) < 0.3 && abs(it.declinacao - d) < 0.3 })
        }
    }

    @Test fun coordenadas() {
        assertEquals("17T 630084 4833438", Lugar(43.642567, -79.387139).utm())
        assertEquals("23N 500000 0", Lugar(0.0, -45.0).utm())
        assertEquals("-12.97140, -38.50140", Lugar(-12.9714, -38.5014).decimal())
        assertEquals("12°58'17,0\"S 38°30'05,0\"O", Lugar(-12.9714, -38.5014).grausMinutosSegundos())
        assertEquals("13°00'00,0\"S 0°00'00,0\"L", Lugar(-12.9999999, 0.0).grausMinutosSegundos())
        assertThrows(IllegalArgumentException::class.java) { Lugar(91.0, 0.0) }
        assertEquals(27, Capital.entries.size)
        // Toda capital cai dentro do Brasil.
        assertTrue(Capital.entries.all { it.lugar.latitude in -33.8..5.3 && it.lugar.longitude in -74.0..-34.7 })
    }
}
