package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

class FerramentasTest {
    private fun em(texto: String) = Instant.parse(texto).toEpochMilli()
    private fun minutosDe(esperado: String, obtido: Long?) = abs(em(esperado) - obtido!!) / 60_000.0

    @Test fun morseVaiEVolta() {
        assertEquals("... --- ...", Morse.codificar("SOS"))
        assertEquals("AGUA AQUI 24", Morse.decodificar(Morse.codificar("água aqui 24")))
        // 15 unidades de sinal, 8 de pausa entre sinais e 7 até repetir.
        assertEquals(15 + 8 + 7, Morse.SOS.sumOf { it.unidades })
        // PARIS com a pausa final é a palavra-padrão de 50 unidades.
        assertEquals(43, Morse.pulsos("PARIS").sumOf { it.unidades })
    }

    @Test fun leToquesLentosERapidos() {
        for (ponto in listOf(90L, 200L, 400L)) {
            val leitor = LeitorDeToques()
            var t = 0L
            // Um traço e um ponto de aquecimento deixam o leitor na velocidade da pessoa.
            repeat(12) { leitor.toque(t, t + ponto); t += ponto * 2 }
            t += ponto * 8
            Morse.pulsos("SOS BAHIA").forEach { if (it.ligado) leitor.toque(t, t + it.unidades * ponto); t += it.unidades * ponto }
            assertTrue("ponto de $ponto ms: ${leitor.texto()}", leitor.texto().endsWith("SOS BAHIA"))
        }
    }

    /** Conferido com a calculadora solar da NOAA; tolerância de 2 minutos. */
    @Test fun solEmSalvador() {
        val fuso = -3 * 3_600_000L
        val equinocio = Ceu.dia(em("2026-03-20T15:00:00Z"), -12.97, -38.50, fuso)
        // No equinócio o dia tem 12 horas e alguns minutos em qualquer lugar.
        val duracao = (equinocio.por!! - equinocio.nascer!!) / 3_600_000.0
        assertEquals(12.12, duracao, 0.05)
        // Meio-dia solar: 12h + 38,5/15 h em UTC, mais 7,4 minutos da equação do tempo.
        assertTrue(minutosDe("2026-03-20T14:41:25Z", equinocio.meioDia) < 2)
        val aoMeioDia = Ceu.sol(equinocio.meioDia, -12.97, -38.50)
        assertEquals(90 - 12.97, aoMeioDia.altura, 0.4)
        assertTrue("no equinócio, ao meio-dia, o sol fica ao norte de Salvador", aoMeioDia.azimute < 5 || aoMeioDia.azimute > 355)
    }

    /** Conta à parte, pelo ângulo horário: em 24 de dezembro, em Salvador, o sol cruza 6 graus abaixo do horizonte 23,4 minutos antes de nascer. */
    @Test fun quandoComecaAClarear() {
        val fuso = -3 * 3_600_000L
        fun clareia(texto: String) = Ceu.quandoClareia(em(texto), -12.97, -38.50, fuso)
        val dia = Ceu.dia(em("2026-12-24T15:00:00Z"), -12.97, -38.50, fuso)
        assertEquals(23.4, (dia.nascer!! - dia.crepusculoInicio!!) / 60_000.0, 0.5)
        // Às 2 da manhã vale o amanhecer de hoje; às 10 da noite, o de amanhã.
        assertEquals(0.0, (clareia("2026-12-24T05:00:00Z")!! - dia.crepusculoInicio) / 60_000.0, 0.1)
        assertEquals(24.0, (clareia("2026-12-25T01:00:00Z")!! - dia.crepusculoInicio) / 3_600_000.0, 0.05)
        assertNull("às 5 da manhã já dá para ver", clareia("2026-12-24T08:00:00Z"))
        assertNull("no meio da tarde não há o que esperar", clareia("2026-12-24T18:00:00Z"))
        assertNull("sol da meia-noite", Ceu.quandoClareia(em("2026-06-21T00:00:00Z"), 80.0, 0.0, 0))
        assertNull("noite polar", Ceu.quandoClareia(em("2026-12-21T12:00:00Z"), 85.0, 0.0, 0))
    }

    @Test fun solQueNaoSePoe() {
        val verao = Ceu.dia(em("2026-06-21T12:00:00Z"), 80.0, 0.0, 0)
        assertNull(verao.por)
        assertNull(verao.nascer)
    }

    /** Luas de 2026: cheia com eclipse total em 3 de março, 11h38 UTC; eclipse solar em 12 de agosto, 17h37 UTC. */
    @Test fun faseDaLua() {
        assertTrue(Ceu.fase(em("2026-03-03T11:38:00Z")).first > 0.998)
        assertTrue(Ceu.fase(em("2026-08-12T17:37:00Z")).first < 0.002)
        assertTrue("crescente depois da nova", Ceu.fase(em("2026-08-17T12:00:00Z")).second)
    }

    /** No eclipse de 12/08/2026, lua e sol estão no mesmo lugar do céu para quem está em Burgos, Espanha. */
    @Test fun luaCobreOSolNoEclipse() {
        val instante = em("2026-08-12T18:29:00Z")
        val sol = Ceu.sol(instante, 42.34, -3.70)
        val lua = Ceu.lua(instante, 42.34, -3.70)
        assertEquals(sol.altura, lua.altura, 0.5)
        assertEquals(sol.azimute, lua.azimute, 0.5)
    }

    @Test fun contasSimples() {
        assertEquals(1.04, Raio.distanciaKm(3.0), 0.01)
        assertEquals(0.0, Barometro.altitude(1013.25), 0.01)
        assertEquals(988.0, Barometro.altitude(900.0), 2.0)
        assertEquals(1013.25, Barometro.noNivelDoMar(900.0, Barometro.altitude(900.0)), 0.01)
        assertEquals(10.0, Medidas.altura(10.0, 45.0, 0.0), 1e-9)
        assertEquals(1.6, Medidas.distancia(1.6, -45.0), 1e-9)
    }

    /** Regra 7-10: a cada tempo sete vezes maior, a radiação cai a um décimo. */
    @Test fun precipitacaoSeteDez() {
        assertEquals(0.1, Precipitacao.fracao(1.0, 7.0), 0.005)
        assertEquals(0.01, Precipitacao.fracao(1.0, 49.0), 0.001)
        assertEquals(49.0, Precipitacao.horasAte(0.01), 3.0)
        assertTrue(Precipitacao.dose(1.0, 48.0) > Precipitacao.dose(48.0, 336.0))
    }

    @Test fun tendenciaDaPressao() {
        val h = 3_600_000L
        val caindo = (0..3).map { Barometro.Leitura(it * h, 1012.0 - it) }
        assertEquals(-3.0, Barometro.tendencia(caindo)!!, 1e-6)
        assertNull(Barometro.tendencia(caindo.take(2)))
    }

    @Test fun unidadesVaoEVoltam() {
        assertEquals(212.0, Unidade.CELSIUS.converter(100.0, Unidade.FAHRENHEIT), 1e-9)
        assertEquals(-40.0, Unidade.FAHRENHEIT.converter(-40.0, Unidade.CELSIUS), 1e-9)
        assertEquals(1.609344, Unidade.MILHA.converter(1.0, Unidade.QUILOMETRO), 1e-9)
        for (a in Unidade.entries) for (b in Unidade.entries.filter { it.grandeza == a.grandeza }) {
            assertEquals("$a em $b", 7.0, b.converter(a.converter(7.0, b), a), 1e-6)
        }
        assertThrows(IllegalArgumentException::class.java) { Unidade.METRO.converter(1.0, Unidade.LITRO) }
    }

    @Test fun ritmoDaRcp() {
        val continuo = RitmoRcp(comRespiracoes = false)
        assertEquals(RitmoRcp.Momento.Comprimir(110), continuo.em(59_999))
        val ciclos = RitmoRcp(comRespiracoes = true)
        assertEquals(RitmoRcp.Momento.Comprimir(30), ciclos.em((29.5 * RitmoRcp.INTERVALO).toLong()))
        assertEquals(RitmoRcp.Momento.Respirar(1), ciclos.em((30.1 * RitmoRcp.INTERVALO).toLong()))
        assertEquals(RitmoRcp.Momento.Comprimir(1), ciclos.em((30 * RitmoRcp.INTERVALO + 4_010).toLong()))
    }

    @Test fun bateriaPelaQueda() {
        val h = 3_600_000L
        assertEquals(40.0, Bateria.horasRestantes(listOf(Bateria.Amostra(0, 90.0), Bateria.Amostra(5 * h, 80.0)))!!, 1e-6)
        assertNull(Bateria.horasRestantes(listOf(Bateria.Amostra(0, 80.0), Bateria.Amostra(h, 90.0))))
    }
}
