package io.github.victorchavespc.bornal.nucleo

import io.github.victorchavespc.bornal.nucleo.CorteDeFala.Fato
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class CorteDeFalaTest {
    private val acaso = Random(7)
    private var hora = 0
    private val corte = CorteDeFala()

    /** [volume] da voz de mentira, um som grave com ondas, por cima de [ruido]. */
    private fun quadro(volume: Double, ruido: Double) = ShortArray(CorteDeFala.QUADRO) {
        val t = hora++ / 16_000.0
        val voz = volume * sin(2 * PI * 180 * t) * (0.7 + 0.3 * sin(2 * PI * 4 * t))
        ((voz + ruido * (acaso.nextDouble() * 2 - 1)) * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
    }

    private fun passar(milesimos: Int, volume: Double = 0.0, ruido: Double = 0.002) = List(milesimos / 20) { corte.ouvir(quadro(volume, ruido)) }.filter { it != Fato.NADA }
    private fun segundos() = (corte.som().size - CorteDeFala.FOLGA_MS * 16) / 16_000.0

    @Test fun silencioNaoViraPedido() {
        assertEquals(emptyList<Fato>(), passar(6_000))
        assertFalse(corte.falou)
        assertEquals(0, corte.som().size)
        assertEquals(6_000, corte.calada)
    }

    @Test fun ruidoConstanteNaoEhFala() {
        assertEquals(emptyList<Fato>(), passar(3_000, ruido = 0.004))
        assertFalse(corte.falou)
    }

    @Test fun estaloNaoEhFala() {
        passar(1_000); passar(40, volume = 0.5); passar(2_000)
        assertFalse(corte.falou)
    }

    /** A primeira sílaba não pode ficar de fora, nem a última. */
    @Test fun guardaAFalaInteira() {
        passar(800); assertEquals(emptyList<Fato>(), passar(2_000, volume = 0.2))
        assertEquals(listOf(Fato.PAUSA), passar(1_500))
        assertTrue("${segundos()}", segundos() in 2.4..3.0)
    }

    @Test fun quemComecaAFalarNaHora() {
        passar(1_500, volume = 0.15); passar(1_000)
        assertTrue(corte.falou)
        assertTrue("${segundos()}", segundos() in 1.4..2.2)
    }

    @Test fun pausaLongaEncolhe() {
        passar(500); passar(1_000, volume = 0.2); passar(5_000); passar(1_000, volume = 0.2); passar(1_000)
        assertTrue("${segundos()}", segundos() in 2.4..3.8)
    }

    @Test fun cadaPausaAvisaUmaVez() {
        passar(500)
        repeat(3) { passar(900, volume = 0.2); assertEquals(listOf(Fato.PAUSA), passar(2_000)) }
    }

    @Test fun pausaCurtaNaoCorta() {
        passar(500); passar(900, volume = 0.2)
        assertEquals(emptyList<Fato>(), passar(450))
    }

    @Test fun blocoGrandeFechaNaPrimeiraPausa() {
        passar(500); assertEquals(emptyList<Fato>(), passar(19_000, volume = 0.2))
        assertEquals(listOf(Fato.CHEIO), passar(1_000))
        corte.novoBloco()
        assertEquals(0, corte.som().size)
        passar(900, volume = 0.2); assertEquals(listOf(Fato.PAUSA), passar(1_000))
    }

    @Test fun quemNuncaPausaTambemFecha() {
        passar(500)
        val fatos = List(1_500) { corte.ouvir(quadro(0.2, 0.002)).also { if (it == Fato.CHEIO) corte.novoBloco() } }.filter { it != Fato.NADA }
        assertEquals(listOf(Fato.CHEIO), fatos)
        assertTrue(segundos() in 1.0..6.0)
    }

    /** Em rua barulhenta a voz ainda se destaca. */
    @Test fun falaNoBarulho() {
        passar(1_000, ruido = 0.03); passar(1_500, volume = 0.2, ruido = 0.03)
        assertEquals(listOf(Fato.PAUSA), passar(1_500, ruido = 0.03))
    }

    @Test fun wavTemCabecalhoCerto() {
        val wav = CorteDeFala.wav(ShortArray(16_000) { 1 })
        assertEquals(44 + 32_000, wav.size)
        assertEquals("RIFF", String(wav, 0, 4)); assertEquals("WAVE", String(wav, 8, 4)); assertEquals("data", String(wav, 36, 4))
        assertEquals(1, wav[44].toInt()); assertEquals(0, wav[45].toInt())
    }

    /** Com uma gravação de verdade, que não vai para o repositório: BORNAL_SOM=arquivo.wav. */
    @Test fun gravacaoDeVerdade() {
        val arquivo = System.getenv("BORNAL_SOM"); assumeTrue(arquivo != null)
        val bytes = File(arquivo!!).readBytes(); val som = ShortArray((bytes.size - 44) / 2) { i -> ((bytes[45 + 2 * i].toInt() shl 8) or (bytes[44 + 2 * i].toInt() and 255)).toShort() }
        for (i in 0..som.size - CorteDeFala.QUADRO step CorteDeFala.QUADRO) {
            val fato = corte.ouvir(som.copyOfRange(i, i + CorteDeFala.QUADRO))
            if (fato == Fato.NADA) continue
            println("%.1f s: %s, bloco de %d ms, %d com voz".format(i / 16_000.0, fato, corte.duracao, corte.comVoz))
            File("$arquivo.${i / 16}.${fato.name}.wav").writeBytes(CorteDeFala.wav(corte.som()))
            if (fato == Fato.CHEIO) corte.novoBloco()
        }
    }
}
