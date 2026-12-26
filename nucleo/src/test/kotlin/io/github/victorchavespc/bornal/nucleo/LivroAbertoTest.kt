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

    @Test fun apelidoLevaDiretoAPagina() {
        assertEquals("Jararaca", livro.destino("")); assertEquals("Jararaca", livro.destino("desvio"))
        for (outro in listOf("Jararaca", "nada")) assertEquals(outro, livro.destino(outro))
        // Livro defeituoso, com um apelido que leva ao outro e volta: desiste, sem prender o app.
        val emRoda = object : Paginas {
            override val precisaDeCodigo get() = false
            override fun responder(caminho: String): Resposta = Resposta.Desvio(if (caminho == "a") "b" else "a")
            override fun tituloDe(caminho: String): String? = null
        }
        assertTrue(emRoda.responder(emRoda.destino("a")) is Resposta.Desvio)
    }

    /** O texto entregue, conferindo que o tamanho anunciado é o de verdade: o Farol depende dele para retomar. */
    private fun Resposta.Pagina.lida() = abrir().use { it.readBytes() }.also { assertEquals(tamanho, it.size.toLong()) }.toString(Charsets.UTF_8)

    private fun pagina(texto: String) = texto.toByteArray().let { Resposta.Pagina("text/html; charset=utf-8", it.size.toLong()) { it.inputStream() } }

    private val largura = "<meta name=\"viewport\" content=\"width=device-width\">"

    @Test fun paginaDeComputadorGanhaALarguraDoCelular() {
        // No fim do cabeçalho, antes do texto, sem mexer em mais nada.
        val vestida = (livro.responder("Água_potável") as Resposta.Pagina).noCelular().lida()
        assertTrue(vestida.contains("$largura</head>")); assertEquals(texto("Água_potável"), vestida.replace(largura, ""))
        // Quem já diz a largura, e o que não é página, passa sem mudança nenhuma.
        for (outra in listOf(pagina("<html><head>${" ".repeat(9_000)}<META NAME=Viewport content='width=600'></head></html>"), livro.responder("estilo.css") as Resposta.Pagina)) assertTrue(outra === outra.noCelular())
        // Falar de "viewport" no texto não é dizer a largura.
        assertEquals("<HEAD>a${largura}</HEAD>O viewport da tela", pagina("<HEAD>a</HEAD>O viewport da tela").noCelular().lida())
    }

    @Test fun paginaRecebeOEstiloNoFimDoCabecalho() {
        val estilo = "<style>p{color:red}</style>"
        assertEquals("<head>é$largura$estilo</head>água", pagina("<head>é</head>água").noCelular(estilo).lida())
        assertEquals("<head><meta name=viewport>$estilo</head>água", pagina("<head><meta name=viewport></head>água").noCelular(estilo).lida())
        // Sem cabeçalho, vai no fim.
        assertEquals("<p>água$largura$estilo", pagina("<p>água").noCelular(estilo).lida())
        // Artigo comprido chega inteiro, também para quem o lê aos poucos.
        val comprida = "<head>x</head>" + "água limpa ".repeat(60_000)
        val pronta = pagina(comprida).noCelular(estilo)
        assertEquals(comprida, pronta.lida().replace(largura + estilo, ""))
        val aosPoucos = pronta.abrir().use { corrente -> generateSequence { ByteArray(7_919).let { parte -> corrente.read(parte).takeIf { it > 0 }?.let(parte::copyOf) } }.fold(ByteArray(0)) { a, b -> a + b } }
        assertEquals(pronta.lida(), aosPoucos.toString(Charsets.UTF_8))
        val folha = livro.responder("estilo.css") as Resposta.Pagina
        assertTrue(folha === folha.noCelular(estilo))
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
