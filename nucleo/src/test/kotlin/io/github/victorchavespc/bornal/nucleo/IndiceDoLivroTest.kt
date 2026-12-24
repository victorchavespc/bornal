package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

class IndiceDoLivroTest {
    private fun arquivo(nome: String): File {
        val pasta = System.getenv("BORNAL_ZIM")
        assumeTrue("Sem amostras de livros nesta máquina", pasta != null)
        return File(pasta!!).listFiles().orEmpty().firstOrNull { it.name.startsWith(nome) }.also { assumeTrue("Sem $nome", it != null) }!!
    }

    private fun abrir(arquivo: File) = BytesDeArquivo(FileChannel.open(arquivo.toPath(), StandardOpenOption.READ))

    @Test fun mesmaRespostaDoXapian() = Zim(abrir(arquivo("wikivoyage_pt"))).use { zim ->
        val indice = IndiceDoLivro(zim.indiceDeBusca()!!)
        assertEquals("por", indice.idioma); assertEquals(4114, indice.documentos)
        val achados = indice.procurar("praia, Farol e Salvador".replace(" e ", " "), 4)
        // Ordem e pesos calculados com o Xapian 1.4 oficial para este mesmo livro.
        assertEquals(listOf("C/Morro_de_São_Paulo", "C/Salvador", "C/Sergipe", "C/Aracaju"), achados.map { it.caminho })
        assertEquals(14.591, achados[0].peso, 0.001); assertEquals(11.552, achados[3].peso, 0.001)
        assertEquals("C/Parque_Nacional_da_Chapada_Diamantina", indice.procurar("trilhas na Chapada Diamantina").first().caminho)
        assertEquals("C/Salvador", indice.procurar("acarajé").first().caminho)
        assertTrue(indice.procurar("xyzxyz").isEmpty()); assertTrue(indice.procurar("").isEmpty())
    }

    private fun amostra(nome: String) = javaClass.getResourceAsStream("/livro/$nome")!!.use { it.readBytes() }

    /** Amostra feita com os guias do Bornal e o Xapian 1.4 oficial, que também calculou as respostas. */
    @Test fun amostraTemAsMesmasRespostasDoXapian() {
        val indice = IndiceDoLivro(BytesNaMemoria(amostra("guias.glass")))
        amostra("guias.respostas").toString(Charsets.UTF_8).trim().lines().forEach { linha ->
            val partes = linha.split('\t')
            assertEquals(partes[0], partes.drop(1), indice.procurar(partes[0], 5).map { "%s=%.4f".format(java.util.Locale.ROOT, it.caminho, it.peso) })
        }
    }

    @Test fun numerosGrandesDeDocumento() {
        for (n in listOf(1, 127, 32767, 32768, 4194303, 4194304, 500_000_000)) assertEquals(n.toLong(), IndiceDoLivro.desordenado(IndiceDoLivro.ordenado(n), 0))
        assertArrayEquals(byteArrayOf(0x04, 0x6d), IndiceDoLivro.ordenado(1133))
        val indice = IndiceDoLivro(BytesNaMemoria(amostra("numeros.glass")))
        assertEquals(14, indice.procurar("todos").size)
        assertEquals("C/doc4194304", indice.procurar("t4194304").single().caminho)
        assertEquals("C/doc500000000", indice.procurar("t500000000").single().caminho)
    }

    @Test fun indiceEstragadoDaErroClaro() {
        val certo = amostra("guias.glass")
        val sorteio = java.util.Random(3)
        repeat(300) {
            val ruim = certo.copyOf().also { b -> repeat(20) { b[sorteio.nextInt(b.size)] = sorteio.nextInt().toByte() } }
            // Pode errar a resposta, mas nunca travar, nem dar erro que o app não espera.
            runCatching { IndiceDoLivro(BytesNaMemoria(ruim)).procurar("água queimadura cobra") }.exceptionOrNull()?.let { erro ->
                assertTrue(erro.toString(), erro is LivroInvalido || erro is IndexOutOfBoundsException || erro is IllegalArgumentException)
            }
        }
    }

    /** O índice é feito sem acentos, e é aí que o radical precisa ser igual ao oficial. */
    @Test fun radicalIgualAoOficial() {
        val erros = amostra("radicais.tsv").toString(Charsets.UTF_8).trim().lines().map { it.split('\t') }.filter { (palavra, certo) -> Radical.portugues(palavra) != certo }
        assertTrue(erros.take(30).joinToString { (p, c) -> "$p→${Radical.portugues(p)} (certo $c)" }, erros.isEmpty())
    }

    @Test fun radicalEmPortugues() {
        val certos = mapOf("queimaduras" to "queimadur", "queimadura" to "queimadur", "respiração" to "respir", "medicina" to "medicin", "picadas" to "pic", "cobra" to "cobr", "cobras" to "cobr", "praia" to "pra", "água" to "águ", "hemorragia" to "hemorrag")
        certos.forEach { (palavra, radical) -> assertEquals(palavra, radical, Radical.portugues(palavra)) }
    }
}
