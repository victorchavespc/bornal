package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscricaoTest {
    @Test fun pausaNaoApagaOQueJaFoiDito() {
        val fala = Transcricao()
        fala.ouvir("quanta"); fala.ouvir("quanta água"); assertEquals("Quanta água", fala.texto)
        fala.firmar("quanta água guardar")
        fala.ouvir("para"); assertEquals("Quanta água guardar para", fala.texto)
        fala.firmar("para quatro pessoas"); assertEquals("Quanta água guardar para quatro pessoas", fala.texto)
    }

    @Test fun semTextoFinalValeOParcial() {
        val fala = Transcricao()
        fala.ouvir("como achar o sul"); fala.firmar()
        assertEquals("Como achar o sul", fala.firme)
        fala.firmar(); assertEquals("Como achar o sul", fala.texto)
    }

    /** Quem escreveu um pedaço e continuou falando não perde o que escreveu. */
    @Test fun continuaOQueEstavaEscrito() {
        val fala = Transcricao("Picada de cobra. ")
        fala.firmar("o que fazer"); assertEquals("Picada de cobra. O que fazer", fala.texto)
    }

    @Test fun aparelhoQueRepeteTudoNaoDuplica() {
        val fala = Transcricao()
        fala.firmar("a luz acabou"); fala.firmar("a luz acabou o que faço")
        assertEquals("A luz acabou o que faço", fala.texto)
    }

    @Test fun silencioNaoMudaNada() {
        val fala = Transcricao("Oi"); fala.ouvir("  "); fala.firmar(" "); assertEquals("Oi", fala.texto)
    }
}
