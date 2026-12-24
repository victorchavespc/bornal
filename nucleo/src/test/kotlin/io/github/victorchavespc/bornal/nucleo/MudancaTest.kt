package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MudancaTest {
    @get:Rule val pastas = TemporaryFolder()
    private lateinit var celular: PastaBornal
    private lateinit var disco: PastaBornal

    @Before fun preparar() {
        celular = PastaBornal(pastas.newFolder("celular")).apply { preparar("leia") }
        disco = PastaBornal(pastas.newFolder("disco")).apply { preparar("leia") }
        celular.arquivos.gravar("biblioteca/a.zim") { it.write(ByteArray(900_000) { b -> b.toByte() }) }
        celular.registrar("biblioteca/a.zim", TipoItem.BIBLIOTECA, "2026-05", "Livro A")
    }

    @Test fun levaETraz() {
        val passos = mutableListOf<Float>()
        val item = Mudanca(celular, disco).copiar("biblioteca/a.zim") { passos += it }
        assertEquals(item, disco.lerIndice().itens.single()); assertTrue(disco.conferir(completo = true).isEmpty())
        assertEquals(1f, passos.last()); assertEquals(passos.sorted(), passos)
        celular.arquivos.apagar("biblioteca/a.zim"); celular.gravarIndice(Indice())
        Mudanca(disco, celular).copiar("biblioteca/a.zim")
        assertEquals("Livro A", celular.lerIndice().itens.single().nome); assertTrue(celular.conferir(completo = true).isEmpty())
    }

    @Test fun arquivoSemIndiceGanhaUm() {
        celular.arquivos.gravarTexto("biblioteca/documentos/x.pdf", "%PDF")
        assertEquals(TipoItem.DOCUMENTO, Mudanca(celular, disco).copiar("biblioteca/documentos/x.pdf").tipo)
    }

    @Test fun pessoalNaoSaiEArquivoTrocadoERecusado() {
        celular.arquivos.gravarTexto("pessoal/copia.bin", "segredo")
        for (caminho in listOf("pessoal/copia.bin", "Pessoal/copia.bin", "../celular/pessoal/copia.bin", "biblioteca/../pessoal/copia.bin")) assertThrows(caminho, SecurityException::class.java) { Mudanca(celular, disco).copiar(caminho) }
        assertFalse(disco.arquivos.existe("pessoal/copia.bin"))
        // Mudou depois de entrar no índice: não é mais o mesmo pacote.
        celular.arquivos.gravarTexto("biblioteca/a.zim", "outro")
        assertThrows(java.io.IOException::class.java) { Mudanca(celular, disco).copiar("biblioteca/a.zim") }
        assertFalse(disco.arquivos.existe("biblioteca/a.zim")); assertTrue(disco.lerIndice().itens.isEmpty())
        assertThrows(CopiaCancelada::class.java) { Mudanca(celular, disco).copiar("biblioteca/a.zim", cancelar = { true }) }
    }

    @Test fun tipoNovoNoIndiceNaoDerrubaOResto() {
        val sha = "0".repeat(64)
        val lido = Indice.ler("""{"formato":1,"itens":[{"caminho":"x/y","tipo":"HOLOGRAMA","versao":"1","nome":"Y","tamanho":1,"sha256":"$sha"},{"caminho":"biblioteca/a.zim","tipo":"BIBLIOTECA","versao":"1","nome":"A","tamanho":1,"sha256":"$sha"}]}""")
        assertEquals(listOf(TipoItem.OUTRO, TipoItem.BIBLIOTECA), lido.itens.map { it.tipo })
    }
}
