package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/** Com livros de verdade: BORNAL_ZIM aponta a pasta com as amostras do Kiwix que o Actions baixa. */
class ZimTest {
    private fun livro(inicio: String): Zim {
        val pasta = System.getenv("BORNAL_ZIM")
        assumeTrue("Sem amostras de livros nesta máquina", pasta != null)
        val arquivo = File(pasta!!).listFiles().orEmpty().first { it.name.startsWith(inicio) && it.name.endsWith(".zim") }
        return Zim(BytesDeArquivo(FileChannel.open(arquivo.toPath(), StandardOpenOption.READ)))
    }

    @Test fun abreArtigoPorCaminhoTituloEDesvio() = livro("wikivoyage_pt").use { zim ->
        assertEquals("por", zim.metadado("Language"))
        val salvador = zim.procurar("C/Salvador")!!
        assertTrue("Bahia" in zim.conteudo(zim.destino(salvador)).toString(Charsets.UTF_8))
        assertEquals("C/Aalborg", zim.procurar("C/Aalborg")!!.caminho)
        assertNull(zim.procurar("C/Isto não existe"))
        val desvio = zim.procurar("C/ABC_Paulista")!!
        assertNull(desvio.tipo); assertEquals("text/html", zim.destino(desvio).tipo)
        assertEquals("text/html", zim.paginaInicial()!!.tipo)
        assertTrue(zim.capa()!!.size > 100)
        assertNotNull(zim.indiceDeBusca())
    }

    @Test fun completaTitulos() = livro("wikivoyage_pt").use { zim ->
        assertTrue(zim.artigos > 1000)
        val nomes = zim.porTitulo("salv").map { it.titulo }
        assertTrue(nomes.toString(), "Salvador" in nomes)
        assertTrue(zim.porTitulo("São Pa").any { it.titulo == "São Paulo" })
        assertTrue(zim.porTitulo("zzzz").isEmpty())
    }

    @Test fun todoItemAbre() = listOf("wikipedia_pt_chemistry", "zimgit-water").forEach { nome ->
        livro(nome).use { zim ->
            var anterior = ByteArray(0)
            for (i in 0 until zim.quantos) {
                val item = zim.item(i)
                val caminho = item.caminho.toByteArray()
                assertTrue(item.caminho, comparar(anterior, caminho) < 0)
                anterior = caminho
                if (item.tipo != null) zim.conteudo(item)
            }
            assertTrue(zim.integro())
        }
    }

    private val guias = javaClass.getResourceAsStream("/livro/guias.glass")!!.use { it.readBytes() }
    private val prova = LivroDeProva.montar(linkedMapOf("Água_potável" to "Ferva a água.", "Abrigo" to "Folhas secas.", "Zebra" to "Um animal."), guias)

    @Test fun livroDeProvaAbreInteiro() = Zim(BytesNaMemoria(prova)).use { zim ->
        assertTrue(zim.integro())
        assertEquals("Livro de prova", zim.metadado("Title"))
        assertEquals("C/Água_potável", zim.paginaInicial()!!.caminho)
        assertEquals("C/Água_potável", zim.destino(zim.procurar("C/desvio")!!).caminho)
        assertTrue("Ferva a água." in zim.conteudo(zim.procurar("C/Água_potável")!!).toString(Charsets.UTF_8))
        assertEquals("body{}", zim.conteudo(zim.procurar("C/estilo.css")!!).toString(Charsets.UTF_8))
        assertEquals(listOf("Abrigo"), zim.porTitulo("abr").map { it.titulo })
        assertEquals("C/cascavel", IndiceDoLivro(zim.indiceDeBusca()!!).procurar("picada de cobra").first().caminho)
    }

    /** Livro de origem desconhecida: qualquer byte trocado dá erro claro, sem travar nem encher a memória. */
    @Test fun livroAdulteradoNuncaTrava() {
        val sorteio = java.util.Random(5)
        repeat(300) {
            val ruim = prova.copyOf().also { b -> repeat(12) { b[sorteio.nextInt(b.size)] = sorteio.nextInt().toByte() }; b[sorteio.nextInt(80)] = -1 }
            runCatching {
                Zim(BytesNaMemoria(ruim)).use { zim ->
                    zim.porTitulo("Abr"); zim.paginaInicial()
                    for (i in 0 until minOf(zim.quantos, 50)) zim.conteudo(zim.destino(zim.item(i)))
                }
            }.exceptionOrNull()?.let { erro -> assertTrue(erro.toString(), erro is java.io.IOException || erro is IndexOutOfBoundsException) }
        }
    }

    @Test fun livroEstragadoDaErroClaro() {
        val memoria = BytesNaMemoria(ByteArray(200))
        assertTrue(runCatching { Zim(memoria) }.exceptionOrNull() is LivroInvalido)
        memoria.bytes = ByteArray(10)
        assertTrue(runCatching { Zim(memoria) }.exceptionOrNull() is LivroInvalido)
        // Marca certa e endereços absurdos: nada é lido fora do arquivo.
        memoria.bytes = ByteArray(200) { -1 }.also { byteArrayOf(0x5a, 0x49, 0x4d, 0x04, 6, 0, 1, 0).copyInto(it); byteArrayOf(9, 0, 0, 0, 9, 0, 0, 0).copyInto(it, 24) }
        assertTrue(runCatching { Zim(memoria) }.exceptionOrNull() is LivroInvalido)
    }
}
