package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

class OuvidoTest {
    @get:Rule val pasta = TemporaryFolder()

    private fun pacote(vararg pecas: Pair<String, ByteArray>, mexer: (ByteArray) -> ByteArray = { it }): File {
        var comeco = 4096L
        val lista = ByteBuffer.allocate(4096).put("BORNALO1".toByteArray()).putInt(pecas.size)
        pecas.forEach { (nome, dados) -> lista.put(nome.length.toByte()).put(nome.toByteArray()).putLong(comeco).putLong(dados.size.toLong()); comeco += dados.size }
        return pasta.newFile().apply { writeBytes(mexer(lista.array() + pecas.fold(ByteArray(0)) { tudo, p -> tudo + p.second })) }
    }
    private val quatro = arrayOf("som" to byteArrayOf(1), "silabas" to "▁a 0\n<blk> 1\n".toByteArray(), "escrita" to byteArrayOf(2, 3), "ouvido" to byteArrayOf(4))
    private fun abrir(arquivo: File) = FileChannel.open(arquivo.toPath()).use(PacoteDeDitado::abrir)

    @Test fun asPecasSaemInteiras() {
        val pecas = abrir(pacote(*quatro))
        assertEquals(setOf("som", "silabas", "escrita", "ouvido"), pecas.keys)
        assertEquals(2, pecas.getValue("escrita").remaining())
        assertEquals(3.toByte(), pecas.getValue("escrita").get(1))
        assertTrue("O motor só aceita memória direta", pecas.values.all { it.isDirect })
    }

    @Test fun pacoteEstragadoEhRecusado() {
        listOf<(ByteArray) -> ByteArray>({ it.copyOf(it.size - 1) }, { it.copyOf(20) }, { it.copyOf(8) }, { ByteArray(0) }, { it.also { d -> d[0] = 'X'.code.toByte() } }, { it.also { d -> d[11] = 0 } }, { it.also { d -> d[16] = -1 } })
            .forEachIndexed { i, estrago -> assertThrows("estrago $i", IOException::class.java) { abrir(pacote(*quatro, mexer = estrago)) } }
        assertThrows(IOException::class.java) { abrir(pacote(*quatro.drop(1).toTypedArray())) }
    }

    @Test fun oDitadoNaoEhModeloNemVoz() {
        FileChannel.open(pacote(*quatro).toPath()).use { canal ->
            val dados = BytesDeArquivo(canal)
            assertTrue(PacoteDeDitado.ehDitado(dados)); assertFalse(ModelosDeIa.ehModelo(dados)); assertFalse(VozGravada.ehVoz(dados))
        }
    }

    @Test fun sabeOsIdiomasDoTradutorQueConhece() {
        listOf("pt-BR", "pt", "en-US", "es", "fr").forEach { assertTrue(it, Ouvido.atende(it)) }
        listOf("zh", "ja-JP", "ar", "qu").forEach { assertFalse(it, Ouvido.atende(it)) }
    }

    @Test fun oQueSobraNoSilencioSai() {
        assertEquals("Eles deixaram a Síria.", Ouvido.semSobra("Eles deixaram a Síria. Uh"))
        assertEquals("São proibidos nos jogos.", Ouvido.semSobra("São proibidos nos jogos. A"))
        assertEquals("Quero água e comida", Ouvido.semSobra("Quero uh, água e comida"))
        // O que foi dito fica, mesmo curto.
        listOf("É.", "E", "Vou a pé. Um dia", "Tipo sanguíneo A", "Uhu, achei!", "Ligue 192.").forEach { assertEquals(it, Ouvido.semSobra(it)) }
        assertEquals("Wait. Uh, no", Ouvido.semSobra("Wait. Uh, no", "en-US"))
    }

    /** O reconhecedor de verdade, com gente de verdade falando. Roda no Actions, em scripts/ci/ditado.sh. */
    @Test fun escreveOQueFoiDito() {
        val pacote = System.getenv("BORNAL_DITADO"); val falas = System.getenv("BORNAL_FALAS")
        assumeTrue(!pacote.isNullOrEmpty() && !falas.isNullOrEmpty())
        val sons = File(falas).listFiles { f -> f.extension == "wav" }!!.sortedBy { it.name }
        assertTrue("Sem falas para ouvir", sons.isNotEmpty())
        var erros = 0; var palavras = 0; var tempo = 0L; var dito = 0L
        Ouvido(FileChannel.open(File(pacote).toPath()).use(PacoteDeDitado::abrir)).use { ouvido ->
            sons.forEach { som ->
                val fala = Falas.ler(som)
                val certo = Falas.palavras(som.resolveSibling(som.nameWithoutExtension + ".txt").readText())
                val inicio = System.nanoTime()
                val texto = ouvido.escrever(fala)
                tempo += System.nanoTime() - inicio; dito += fala.size * 1_000_000_000L / CorteDeFala.TAXA
                val errou = Falas.erros(certo, Falas.palavras(texto))
                erros += errou; palavras += certo.size
                if (errou > 0) println("$errou  ${certo.joinToString(" ")}\n   ${Falas.palavras(texto).joinToString(" ")}")
            }
            assertEquals("Silêncio não vira palavra", "", ouvido.escrever(ShortArray(CorteDeFala.TAXA * 3)))
        }
        val taxa = erros * 100.0 / palavras
        println("Ditado: ${sons.size} falas, %.1f%% de palavras erradas, %.0f vezes mais rápido que a fala".format(taxa, dito.toDouble() / tempo))
        assertTrue("O ditado errou $taxa% das palavras", taxa < 8)
    }
}
