package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class PastaBornalTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var pasta: PastaBornal

    @Before fun preparar() {
        pasta = PastaBornal(File(temp.root, "Bornal"))
        pasta.preparar("Leia-me")
    }

    @Test fun criaEstruturaEPreservaOQueExiste() {
        PastaBornal.SUBPASTAS.forEach { assertTrue(File(pasta.arquivos.raiz, it).isDirectory) }
        pasta.arquivos.gravarTexto("mapas/a.txt", "a")
        pasta.registrar("mapas/a.txt", TipoItem.MAPA, "1", "Mapa")
        pasta.preparar("Leia-me novo")
        assertEquals(1, pasta.lerIndice().itens.size)
        assertEquals("Leia-me novo", pasta.arquivos.abrir("LEIA-ME.txt").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    @Test fun confereArquivos() {
        listOf("a", "b", "c", "d").forEach {
            pasta.arquivos.gravarTexto("mapas/$it.txt", "1234")
            pasta.registrar("mapas/$it.txt", TipoItem.MAPA, "1", it)
        }
        pasta.arquivos.apagar("mapas/a.txt")
        pasta.arquivos.gravarTexto("mapas/b.txt", "12345")
        pasta.arquivos.gravarTexto("mapas/c.txt", "4321")
        assertEquals(listOf(Defeito.AUSENTE, Defeito.TAMANHO), pasta.conferir(completo = false).map { it.defeito })
        assertEquals(listOf(Defeito.AUSENTE, Defeito.TAMANHO, Defeito.CONTEUDO), pasta.conferir(completo = true).map { it.defeito })
    }

    @Test fun soEntregaOQueEstaNoIndice() {
        pasta.arquivos.gravarTexto("mapas/a.txt", "a")
        assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar("mapas/a.txt") }
        pasta.registrar("mapas/a.txt", TipoItem.MAPA, "1", "Mapa")
        assertEquals("a", pasta.paraEntregar("mapas/a.txt").readText())
        listOf("mapas/../pessoal/copia.bin", "../x", "/etc/passwd", "indice.json").forEach {
            assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar(it) }
        }
    }

    @Test fun nuncaEntregaDadosPessoaisNemComIndiceAdulterado() {
        pasta.arquivos.gravarTexto("pessoal/copia.bin", "x")
        listOf("pessoal/copia.bin", "Pessoal/copia.bin", "PESSOAL/copia.bin").forEach { caminho ->
            assertThrows(CaminhoRecusado::class.java) { pasta.registrar(caminho, TipoItem.OUTRO, "1", "x") }
            pasta.gravarIndice(Indice(itens = listOf(ItemIndice(caminho, TipoItem.OUTRO, "1", "x", 1, "0".repeat(64)))))
            assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar(caminho) }
        }
    }

    @Test fun nuncaEntregaDadosPessoaisPorAtalhoInterno() {
        pasta.arquivos.gravarTexto("pessoal/copia.bin", "x")
        Files.createSymbolicLink(File(pasta.arquivos.raiz, "mapas/a.txt").toPath(), File(pasta.arquivos.raiz, "pessoal/copia.bin").toPath())
        pasta.gravarIndice(Indice(itens = listOf(ItemIndice("mapas/a.txt", TipoItem.MAPA, "1", "x", 1, "0".repeat(64)))))
        assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar("mapas/a.txt") }
    }

    @Test fun indiceEstragadoNaoImpedeAbrir() {
        pasta.arquivos.gravarTexto("indice.json", "{ quebrado")
        assertEquals(Indice(), pasta.lerIndice())
    }
}
