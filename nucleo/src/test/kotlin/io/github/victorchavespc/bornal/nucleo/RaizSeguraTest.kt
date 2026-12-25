package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class RaizSeguraTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var fora: File
    private lateinit var raiz: RaizSegura

    @Before fun preparar() {
        fora = temp.newFolder("fora").also { File(it, "segredo.txt").writeText("segredo") }
        raiz = RaizSegura(temp.newFolder("Bornal"))
    }

    @Test fun recusaCaminhosMaliciosos() {
        val maliciosos = listOf(
            "", "/", "/etc/passwd", "..", "../fora/segredo.txt", "mapas/../../fora/segredo.txt", "./a", "a/./b", "a//b",
            "a/", "..\\fora\\segredo.txt", "mapas\\..\\x", "a\u0000.txt", "a\nb", "a/..", "x".repeat(2000),
        )
        maliciosos.forEach { caminho ->
            assertThrows("aceitou: $caminho", CaminhoRecusado::class.java) { raiz.resolver(caminho) }
            assertThrows("gravou: $caminho", CaminhoRecusado::class.java) { raiz.gravarTexto(caminho, "x") }
            assertThrows("apagou: $caminho", CaminhoRecusado::class.java) { raiz.apagar(caminho) }
        }
        assertEquals("segredo", File(fora, "segredo.txt").readText())
    }

    @Test fun naoConfundePastaComNomeParecido() {
        File(raiz.raiz.parentFile, "Bornal-outro").mkdirs()
        assertThrows(CaminhoRecusado::class.java) { raiz.resolver("../Bornal-outro/a") }
    }

    @Test fun atalhoParaForaERecusadoEApagarNaoAtingeOAlvo() {
        Files.createSymbolicLink(File(raiz.raiz, "atalho").toPath(), fora.toPath())
        assertThrows(CaminhoRecusado::class.java) { raiz.abrir("atalho/segredo.txt") }
        assertThrows(CaminhoRecusado::class.java) { raiz.gravarTexto("atalho/novo.txt", "x") }
        assertThrows(CaminhoRecusado::class.java) { raiz.apagar("atalho/segredo.txt") }
        assertTrue(raiz.listar().isEmpty())
        assertTrue(raiz.apagar("atalho"))
        assertTrue(File(fora, "segredo.txt").exists())
    }

    @Test fun apagarTudoNaoSegueAtalho() {
        Files.createSymbolicLink(File(raiz.raiz, "atalho").toPath(), fora.toPath())
        raiz.gravarTexto("mapas/a.txt", "a")
        assertTrue(raiz.apagarTudo())
        assertFalse(raiz.raiz.exists())
        assertTrue(File(fora, "segredo.txt").exists())
    }

    @Test fun gravaLeListaEMede() {
        val gravado = raiz.gravarTexto("mapas/bahia/ruas.txt", "olá")
        assertEquals(4L, gravado.tamanho)
        assertEquals(raiz.sha256("mapas/bahia/ruas.txt"), gravado.sha256)
        assertEquals(listOf("mapas/bahia/ruas.txt"), raiz.listar())
        assertEquals(4L, raiz.tamanhoTotal())
    }

    @Test fun leDoMeioESobreviveATroca() {
        raiz.gravarTexto("a.txt", "0123456789")
        raiz.abrir("a.txt", desde = 7).use { lendo ->
            raiz.gravarTexto("a.txt", "novo")
            assertEquals("789", lendo.readBytes().toString(Charsets.UTF_8))
        }
        assertEquals("novo", raiz.abrir("a.txt").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    /** Duas telas pedindo a mesma lista: as duas gravam, e o arquivo é inteiro de uma delas. Cada uma pode ter a própria raiz para a mesma pasta. */
    @Test fun duasGravacoesDoMesmoArquivoNaoSeAtrapalham() {
        val textos = List(8) { "$it".repeat(200_000) }
        val fila = java.util.concurrent.Executors.newFixedThreadPool(textos.size)
        try {
            repeat(5) {
                textos.map { texto -> fila.submit { RaizSegura(raiz.raiz).gravarTexto("lista.json", texto) } }.forEach { it.get() }
                assertTrue(raiz.abrir("lista.json").use { it.readBytes() }.toString(Charsets.UTF_8) in textos)
                assertEquals(listOf("lista.json"), raiz.listar())
            }
        } finally {
            fila.shutdown()
        }
    }

    @Test fun falhaNoMeioPreservaOArquivoAntigo() {
        raiz.gravarTexto("a.txt", "antigo")
        assertThrows(IllegalStateException::class.java) {
            raiz.gravar("a.txt") { it.write(1); error("queda") }
        }
        assertEquals("antigo", raiz.abrir("a.txt").use { it.readBytes().toString(Charsets.UTF_8) })
        assertEquals(listOf("a.txt"), raiz.listar())
    }
}
