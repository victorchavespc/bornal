package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Collections
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipTest {
    private val grande = ByteArray(300_000) { (it % 251).toByte() }

    private fun montar(vararg itens: Pair<String, ByteArray>, guardado: Boolean = false): ByteArray = ByteArrayOutputStream().also { saida ->
        ZipOutputStream(saida).use { zip ->
            for ((nome, conteudo) in itens) {
                val e = ZipEntry(nome)
                if (guardado) { e.method = ZipEntry.STORED; e.size = conteudo.size.toLong(); e.compressedSize = e.size; e.crc = CRC32().apply { update(conteudo) }.value }
                zip.putNextEntry(e); zip.write(conteudo); zip.closeEntry()
            }
        }
    }.toByteArray()

    private val projeto = montar(
        "proj-abc/" to ByteArray(0), "proj-abc/LEIA.md" to "Olá\nágua potável\n".toByteArray(), "proj-abc/src/main.c" to "int main() {\n  return Bornal();\n}\n".toByteArray(),
        "proj-abc/src/lib/bornal.h" to "// bornal\n".toByteArray(), "proj-abc/foto.bin" to grande,
    )

    @Test fun listaELeComEApertado() {
        for (guardado in listOf(false, true)) {
            val zip = Zip(BytesNaMemoria(montar("a.txt" to "oi".toByteArray(), "b/c.bin" to grande, guardado = guardado)))
            assertArrayEquals(grande, zip.ler(zip.entrada("b/c.bin")!!)); assertEquals("oi", zip.ler(zip.entrada("a.txt")!!).toString(Charsets.UTF_8))
            assertThrows(IOException::class.java) { zip.ler(zip.entrada("b/c.bin")!!, limite = 1000) }
        }
    }

    @Test fun navegaPorPastas() {
        val zip = Zip(BytesNaMemoria(projeto))
        assertEquals("proj-abc/", zip.raiz())
        assertEquals(listOf("src", "foto.bin", "LEIA.md"), zip.listar(zip.raiz()).map { it.nome })
        assertEquals(listOf("lib", "main.c"), zip.listar("proj-abc/src/").map { it.nome })
        assertEquals("", Zip(BytesNaMemoria(montar("a" to ByteArray(1), "b/c" to ByteArray(1)))).raiz())
    }

    @Test fun procuraNomeETexto() {
        val zip = Zip(BytesNaMemoria(projeto))
        assertEquals(listOf("proj-abc/src/lib/bornal.h"), zip.porNome("BORNAL").map { it.nome })
        val achadas = Collections.synchronizedList(mutableListOf<LinhaAchada>())
        zip.procurarTexto("bornal") { achadas += it }
        assertEquals(setOf(LinhaAchada("proj-abc/src/main.c", 2, "return Bornal();"), LinhaAchada("proj-abc/src/lib/bornal.h", 1, "// bornal")), achadas.toSet())
        achadas.clear(); zip.procurarTexto("ÁGUA potável") { achadas += it }; assertTrue(achadas.isEmpty())
        zip.procurarTexto("água", maximo = 1) { achadas += it }; assertEquals(2, achadas.single().linha)
    }

    @Test fun zipEstragadoDaErroMasNaoTrava() {
        assertThrows(IOException::class.java) { Zip(BytesNaMemoria("não é zip".toByteArray())) }
        val acaso = java.util.Random(7)
        repeat(3000) {
            val copia = projeto.copyOf(if (acaso.nextInt(4) == 0) acaso.nextInt(projeto.size) else projeto.size)
            repeat(1 + acaso.nextInt(8)) { if (copia.isNotEmpty()) copia[if (acaso.nextBoolean()) copia.size - 1 - acaso.nextInt(minOf(copia.size, 400)) else acaso.nextInt(copia.size)] = acaso.nextInt(256).toByte() }
            try {
                val zip = Zip(BytesNaMemoria(copia))
                zip.listar(zip.raiz()); zip.entradas.forEach { e -> runCatching { zip.ler(e) }.onFailure { if (it !is IOException) throw it } }
            } catch (_: IOException) {
            }
        }
    }

    @Test fun reconheceOTipoPeloConteudo() {
        fun tipo(bytes: ByteArray, nome: String = "x") = TipoDeArquivo.de(BytesNaMemoria(bytes), nome)
        assertEquals(TipoDeArquivo.ZIM, tipo(LivroDeProva.montar(mapOf("A" to "b")))); assertEquals(TipoDeArquivo.ZIP, tipo(projeto)); assertEquals(TipoDeArquivo.PDF, tipo("%PDF-1.7\n".toByteArray()))
        assertEquals(TipoDeArquivo.IMAGEM, tipo(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0, 0))); assertEquals(TipoDeArquivo.PAGINA, tipo("<p>oi".toByteArray(), "a.HTML"))
        assertEquals(TipoDeArquivo.TEXTO, tipo("oi".toByteArray(), "a.txt")); assertEquals(TipoDeArquivo.DESCONHECIDO, tipo(byteArrayOf(1, 0, 2))); assertEquals(TipoDeArquivo.TEXTO, tipo(ByteArray(0)))
    }

    @Test fun zipRealGrande() {
        val caminho = System.getenv("BORNAL_ZIP"); org.junit.Assume.assumeTrue(caminho != null)
        val zip = java.io.FileInputStream(caminho).let { Zip(BytesDeArquivo(it.channel, it)) }
        java.util.zip.ZipFile(caminho).use { oficial ->
            assertEquals(oficial.size(), zip.entradas.size)
            zip.entradas.filterNot { it.ehPasta }.shuffled(java.util.Random(1)).take(300).forEach { assertArrayEquals(it.nome, oficial.getInputStream(oficial.getEntry(it.nome)).use { e -> e.readBytes() }, zip.ler(it, 64 shl 20)) }
        }
        val quantas = java.util.concurrent.atomic.AtomicInteger(); val antes = System.nanoTime()
        zip.procurarTexto("zzz-nao-existe-zzz") { quantas.incrementAndGet() }
        println("MEDIDA ${zip.entradas.size} entradas, busca completa em ${(System.nanoTime() - antes) / 1_000_000} ms")
    }
}
