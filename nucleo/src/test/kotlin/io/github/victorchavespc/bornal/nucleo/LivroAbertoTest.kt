package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivroAbertoTest {
    private val livro = LivroAberto(BytesNaMemoria(LivroDeProva.montar(mapOf("Jararaca" to "Cobra comum.", "Água_potável" to "Ferva a água.", "A/B?c#d" to "Endereço difícil."))))

    private fun texto(caminho: String) = (livro.responder(caminho) as Resposta.Pagina).abrir().use { it.readBytes() }.toString(Charsets.UTF_8)

    @Test fun entregaPaginaDesvioEAusente() {
        assertEquals("Jararaca", livro.inicio()); assertEquals("Livro de prova", livro.titulo); assertEquals("por", livro.idioma)
        val pagina = livro.responder("Jararaca") as Resposta.Pagina
        assertEquals("text/html", pagina.tipo); assertTrue(texto("Jararaca").contains("Cobra comum.")); assertEquals(pagina.tamanho.toInt(), texto("Jararaca").length)
        assertEquals("text/css", (livro.responder("estilo.css") as Resposta.Pagina).tipo)
        assertEquals(Resposta.Desvio("Jararaca"), livro.responder("desvio")); assertEquals(Resposta.Desvio("Jararaca"), livro.responder(""))
        assertEquals(Resposta.NaoTem, livro.responder("nada")); assertEquals(Resposta.NaoTem, livro.responder("../M/Title"))
        assertEquals("Água potável", livro.tituloDe("Água_potável")); assertNull(livro.tituloDe("nada"))
        assertTrue(livro.precisaDeCodigo); assertFalse(livro.buscaNoTexto)
    }

    @Test fun paginaDeComputadorGanhaALarguraDoCelular() {
        val sem = (livro.responder("Jararaca") as Resposta.Pagina).noCelular()
        val conteudo = sem.abrir().use { it.readBytes() }
        assertTrue(conteudo.toString(Charsets.UTF_8).startsWith(texto("Jararaca") + "<meta name=\"viewport\"")); assertEquals(sem.tamanho, conteudo.size.toLong())
        // Quem já diz a largura, e o que não é página, passa sem mudança nenhuma.
        val com = "<html><head>${" ".repeat(9_000)}<META NAME=Viewport content='width=600'></head></html>".toByteArray()
        for (outra in listOf(Resposta.Pagina("text/html; charset=utf-8", com.size.toLong()) { com.inputStream() }, livro.responder("estilo.css") as Resposta.Pagina)) assertTrue(outra === outra.noCelular())
    }

    @Test fun procuraPorTituloSemRepetir() {
        assertEquals(listOf("Jararaca"), livro.procurar("jararaca").map { it.caminho })
        assertEquals(listOf("Água_potável"), livro.procurar("Água").map { it.caminho })
        assertEquals(emptyList<ResultadoDeLivro>(), livro.procurar("  "))
    }

    @Test fun enderecoVaiEVolta() {
        for (caminho in listOf("Jararaca", "Água_potável", "A/B?c#d", "100%", "C++", "a b", "../x")) assertEquals(caminho, Endereco.decodificar("/" + Endereco.codificar(caminho)))
        assertTrue(texto(Endereco.decodificar(Endereco.codificar("A/B?c#d"))).contains("difícil"))
        assertEquals("Foo", Endereco.decodificar("/Foo?x=1#parte")); assertEquals("", Endereco.decodificar("/%zz"))
    }
}
