package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CopiaDePastaTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var origem: PastaBornal
    private lateinit var destino: RaizSegura

    @Before fun preparar() {
        origem = PastaBornal(File(temp.root, "Bornal")).apply {
            preparar("Leia-me")
            arquivos.gravarTexto("mapas/a.txt", "mapa a")
            registrar("mapas/a.txt", TipoItem.MAPA, "1", "A")
            arquivos.gravarTexto("pessoal/copia.bin", "cifrado")
        }
        destino = RaizSegura(File(temp.root, "disco/Bornal").apply { mkdirs() })
    }

    @Test fun outroAparelhoReconheceAPastaCopiada() {
        CopiaDePasta(origem.arquivos, destino).executar()
        val copiada = PastaBornal(destino.raiz)
        assertEquals(origem.arquivos.listar(), destino.listar())
        assertEquals(1, copiada.lerIndice().itens.size)
        assertTrue(copiada.conferir(completo = true).isEmpty())
    }

    @Test fun copiaInterrompidaNaoPareceCompletaEPodeSerRetomada() {
        var chamadas = 0
        assertThrows(CopiaCancelada::class.java) { CopiaDePasta(origem.arquivos, destino).executar(cancelar = { ++chamadas > 3 }) }
        assertFalse(destino.existe("indice.json"))
        CopiaDePasta(origem.arquivos, destino).executar()
        assertEquals(origem.arquivos.listar(), destino.listar())
    }

    @Test fun trocaArquivoDiferenteNoDestino() {
        destino.gravarTexto("mapas/a.txt", "mapa b")
        CopiaDePasta(origem.arquivos, destino).executar()
        assertEquals("mapa a", destino.abrir("mapas/a.txt").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    /** Roda só quando há um disco FAT32 de prova montado (variável BORNAL_FAT32). */
    @Test fun percebeFat32() {
        val fat = System.getenv("BORNAL_FAT32")
        assumeTrue(!fat.isNullOrEmpty())
        assertTrue("não há disco montado em $fat", File("/proc/mounts").readLines().any { it.split(" ").let { p -> p[1] == fat && p[2] == "vfat" } })
        assertFalse(CopiaDePasta.aceitaArquivoGrande(RaizSegura(File(fat!!))))
    }

    @Test fun discoDesconectadoNaoEConfundidoComFat32() {
        assertThrows(java.io.IOException::class.java) { CopiaDePasta.aceitaArquivoGrande(RaizSegura(File(temp.root, "ausente"))) }
    }

    @Test fun discoComumAceitaArquivoGrande() {
        assertTrue(CopiaDePasta.aceitaArquivoGrande(destino))
        assertTrue(destino.listar().isEmpty())
    }
}
