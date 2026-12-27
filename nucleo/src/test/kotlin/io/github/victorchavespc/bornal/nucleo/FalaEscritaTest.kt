package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FalaEscritaTest {
    @Test fun aceitaOQueFoiDito() {
        assertEquals("Qual a temperatura de Uberlândia hoje?", FalaEscrita.conferir("Qual a temperatura de Uberlândia hoje?", 3_000))
        assertEquals("Oi, sou um teste. Oi, sou um teste. Oi, sou um teste.", FalaEscrita.conferir("Oi, sou um teste. Oi, sou um teste. Oi, sou um teste.", 5_000))
        assertEquals("Socorro", FalaEscrita.conferir("Socorro\n", 400))
        assertEquals("Socorro, socorro, socorro, socorro!", FalaEscrita.conferir("Socorro, socorro, socorro, socorro!", 2_500))
        assertEquals("Não, não, não", FalaEscrita.conferir("Não, não, não", 1_200))
    }

    @Test fun tiraOQueAIaPoeEmVolta() {
        assertEquals("Quanta água guardar", FalaEscrita.conferir("\"Quanta água guardar\"", 2_000))
        assertEquals("Quanta água guardar", FalaEscrita.conferir("A transcrição da fala em português do Brasil é: \"Quanta água guardar\"", 2_000))
    }

    /** Visto com o modelo de verdade, ao receber silêncio. */
    @Test fun recusaOQueAIaInventa() {
        assertNull(FalaEscrita.conferir("A Transcrição: " + "A Transcrição: ".repeat(40), 5_000))
        assertNull(FalaEscrita.conferir("A Transcrição: A Transcrição:", 2_000))
        assertNull(FalaEscrita.conferir("A transcrição da fala em português do Brasil é: \"A gente tem que ter cuidado com o que a gente fala, porque as palavras têm um poder enorme.\"", 2_000))
        assertNull(FalaEscrita.conferir("Desculpe, não consigo ouvir o áudio.", 3_000))
        assertNull(FalaEscrita.conferir("obrigado por assistir ".repeat(9), 12_000))
        assertNull(FalaEscrita.conferir("  ", 3_000)); assertNull(FalaEscrita.conferir("...", 3_000))
    }

    @Test fun pedidoDizOIdioma() {
        assertTrue("Portuguese (Brazil)" in FalaEscrita.pedido("pt-BR")); assertTrue("Spanish" in FalaEscrita.pedido("es"))
        // Os do tradutor também têm microfone.
        Tradutor.Idioma.entries.forEach { assertTrue(it.name, FalaEscrita.atende(it.etiqueta)) }
    }
}
