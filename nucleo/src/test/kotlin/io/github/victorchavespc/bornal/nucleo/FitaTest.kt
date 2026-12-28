package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitaTest {
    private val porSegundo = 1000 / CorteDeFala.QUADRO_MS
    private fun Fita.segundos(quantos: Double, forca: Int) = repeat((quantos * porSegundo).toInt()) { gravar(ShortArray(CorteDeFala.QUADRO) { i -> (if (i % 2 == 0) forca else -forca).toShort() }) }

    @Test fun guardaTudoAteOSussurro() {
        val fita = Fita()
        fita.segundos(1.0, 3); fita.segundos(1.0, 40); fita.segundos(1.0, 9000)
        val som = fita.ler()
        assertEquals(CorteDeFala.TAXA / 2 + CorteDeFala.TAXA * 3, som.size)
        assertTrue("Meio segundo de silêncio antes", som.take(CorteDeFala.TAXA / 2).all { it == 0.toShort() })
        assertEquals(listOf(3, 40, 9000), listOf(0, 1, 2).map { som[CorteDeFala.TAXA / 2 + CorteDeFala.TAXA * it].toInt() })
    }

    @Test fun naoCortaCedo() { val fita = Fita(); fita.segundos(5.0, 5000); fita.segundos(3.0, 5); assertNull(fita.corte()) }

    @Test fun cortaNoMeioDaPausa() {
        val fita = Fita()
        fita.segundos(13.0, 5000); fita.segundos(1.0, 5); fita.segundos(3.0, 5000)
        val corte = fita.corte()!!
        assertTrue("cortou em $corte", corte in 13 * porSegundo + 5..14 * porSegundo - 5)
        fita.soltar(corte)
        assertEquals(17 * porSegundo - corte, fita.guardados); assertEquals(17 * porSegundo, fita.total)
        assertEquals(5000, fita.ler().last { it > 0 }.toInt())
    }

    @Test fun semPausaEsperaOLimite() {
        val fita = Fita()
        fita.segundos(20.0, 5000); assertNull(fita.corte())
        fita.segundos(3.0, 2500); fita.segundos(4.0, 5000)
        assertTrue("${fita.corte()}", fita.corte()!! in 20 * porSegundo..23 * porSegundo)
    }

    /** Quem fala sem respirar ainda deixa um instante entre as palavras: é ali que se corta. */
    @Test fun semPausaCortaEntreAsPalavras() {
        val fita = Fita()
        repeat(28) { fita.segundos(0.84, 5000); fita.segundos(0.16, 30) }
        val corte = fita.corte()!! % porSegundo
        assertTrue("cortou no quadro $corte da palavra", corte in 43..49)
    }

    @Test fun duasHorasNaoEnchemAMemoria() {
        val fita = Fita()
        repeat(7200) { fita.segundos(1.0, if (it % 15 < 13) 4000 else 4); fita.corte()?.let(fita::soltar) }
        assertTrue("${fita.guardados}", fita.guardados < 30 * porSegundo)
    }
}
