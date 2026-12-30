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
import java.io.IOException
import java.nio.file.Files

/** Parte da pasta mora no cartão de memória, e quem lê não percebe. */
class CartaoSdTest {
    @get:Rule val temp = TemporaryFolder()
    private val celular get() = File(temp.root, "celular/Bornal")
    private val cartao get() = File(temp.root, "AAAA-BBBB/Bornal")
    private lateinit var pasta: PastaBornal
    private val semCartao get() = PastaBornal(celular).also { it.preparar("Leia-me") }

    @Before fun preparar() {
        cartao.parentFile!!.mkdirs()
        pasta = PastaBornal(celular, CartaoSd("AAAA-BBBB", cartao)).also { it.preparar("Leia-me") }
    }

    private fun por(caminho: String, texto: String, onde: RaizSegura = pasta.arquivos, pacote: String = "p/$caminho"): ItemIndice {
        val gravado = onde.gravarTexto(caminho, texto)
        return ItemIndice(caminho, Mudanca.tipoPeloCaminho(caminho), "1", caminho, gravado.tamanho, gravado.sha256, pacote).also { item -> pasta.mudarIndice { it.com(item) } }
    }
    private val la get() = pasta.arquivos.anexa!!
    private fun texto(caminho: String) = pasta.arquivos.abrir(caminho).use { it.readBytes().toString(Charsets.UTF_8) }
    private fun lugar(caminho: String) = pasta.lerIndice().itens.single { it.caminho == caminho }.cartao

    @Test fun osDoisLugaresSaoUmSo() {
        por("mapas/a.pmtiles", "aqui"); por("biblioteca/b.zim", "no cartão", la)
        assertEquals("no cartão", texto("biblioteca/b.zim"))
        assertEquals(listOf("biblioteca/b.zim"), pasta.arquivos.listar("biblioteca")); assertEquals(listOf("mapas/a.pmtiles"), pasta.arquivos.listar("mapas"))
        assertTrue(pasta.arquivos.listar().containsAll(listOf("biblioteca/b.zim", "mapas/a.pmtiles")))
        assertEquals("", lugar("mapas/a.pmtiles")); assertEquals("AAAA-BBBB", lugar("biblioteca/b.zim"))
        assertTrue(pasta.conferir(completo = true).isEmpty())
        assertEquals(File(cartao, "biblioteca/b.zim").canonicalFile, pasta.paraEntregar("biblioteca/b.zim").canonicalFile)
    }

    @Test fun oQueNaoDizLugarNasceNoCelular() {
        listOf("biblioteca/novo.zim", "exportados/x.pdf", "pessoal/copia.bin", "rotas/W40_S15.rd5").forEach {
            pasta.arquivos.gravarTexto(it, "x")
            assertTrue(it, File(celular, it).isFile); assertFalse(it, File(cartao, it).exists())
        }
    }

    @Test fun oPessoalNuncaVaiAoCartaoNemVemDele() {
        File(cartao, "pessoal").mkdirs(); File(cartao, "pessoal/copia.bin").writeText("de outro celular"); File(cartao, "exportados").mkdirs(); File(cartao, "exportados/x.pdf").writeText("x")
        assertFalse(pasta.arquivos.existe("pessoal/copia.bin")); assertFalse(pasta.arquivos.existe("exportados/x.pdf"))
        assertTrue(pasta.arquivos.listar().none { it.startsWith("pessoal/") || it.startsWith("exportados/") })
        pasta.arquivos.gravarTexto("pessoal/copia.bin", "meu")
        listOf("pessoal/copia.bin", "Pessoal/copia.bin", "exportados/x.pdf", "rotas/a.rd5", "indice.json", "biblioteca", "").forEach {
            assertThrows(it, CaminhoRecusado::class.java) { pasta.mudarDeLugar(it, paraOCartao = true) }
            assertEquals(it, pasta.arquivos.raiz, pasta.destinoDe(it.ifEmpty { "x" }, 1, noCartao = true).raiz)
        }
        assertEquals("meu", File(celular, "pessoal/copia.bin").readText()); assertEquals("de outro celular", File(cartao, "pessoal/copia.bin").readText())
        pasta.arquivos.apagar("pessoal/copia.bin")
        assertTrue("Apagar o do celular não mexe no do cartão", File(cartao, "pessoal/copia.bin").exists())
    }

    @Test fun caminhoMaliciosoEhRecusadoComCartao() {
        File(temp.root, "fora.txt").writeText("fora"); por("biblioteca/b.zim", "b", la)
        listOf("biblioteca/../../fora.txt", "biblioteca/../pessoal/x", "../x", "/etc/passwd", "biblioteca//b.zim", "biblioteca\\b.zim").forEach { caminho ->
            assertThrows(caminho, CaminhoRecusado::class.java) { pasta.arquivos.resolver(caminho) }
            assertThrows(caminho, CaminhoRecusado::class.java) { pasta.arquivos.apagar(caminho) }
            assertThrows(caminho, CaminhoRecusado::class.java) { pasta.paraEntregar(caminho) }
            assertThrows(caminho, CaminhoRecusado::class.java) { pasta.mudarDeLugar(caminho, true) }
        }
        Files.createSymbolicLink(File(cartao, "biblioteca/atalho.zim").toPath(), File(temp.root, "fora.txt").toPath())
        assertThrows(CaminhoRecusado::class.java) { pasta.arquivos.abrir("biblioteca/atalho.zim") }
        assertFalse(pasta.arquivos.semAtalho("biblioteca/atalho.zim")); assertTrue(pasta.arquivos.semAtalho("biblioteca/b.zim"))
    }

    @Test fun atalhoNoCartaoNaoLevaAoPessoal() {
        File(celular, "pessoal/copia.bin").writeText("segredo"); File(cartao, "pessoal").mkdirs(); File(cartao, "pessoal/copia.bin").writeText("segredo do outro")
        Files.createSymbolicLink(File(cartao, "biblioteca/a.zim").toPath(), File(cartao, "pessoal/copia.bin").toPath())
        Files.createSymbolicLink(File(cartao, "biblioteca/b.zim").toPath(), File(celular, "pessoal/copia.bin").toPath())
        pasta.arquivos.gravarTexto(PastaBornal.INDICE, Indice(itens = listOf("a", "b").map { ItemIndice("biblioteca/$it.zim", TipoItem.BIBLIOTECA, "1", it, 7, "0".repeat(64), cartao = "AAAA-BBBB") }).paraTexto())
        assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar("biblioteca/a.zim") }
        assertThrows(CaminhoRecusado::class.java) { pasta.paraEntregar("biblioteca/b.zim") }
    }

    @Test fun indiceDeCartaoAlheioNaoTrazCaminhoProibido() {
        File(cartao, "pessoal").mkdirs(); File(cartao, "pessoal/x").writeText("x"); File(cartao, "biblioteca/bom.zim").writeText("bom"); File(cartao, "biblioteca/cortado.zim").writeText("cort")
        val soma = "0".repeat(64)
        val itens = listOf("pessoal/x" to 1L, "Pessoal/x" to 1L, "biblioteca/../pessoal/x" to 1L, "../x" to 1L, "exportados/x" to 1L, "biblioteca/nao-existe.zim" to 1L, "biblioteca/cortado.zim" to 9L, "biblioteca/bom.zim" to 3L)
        File(cartao, "indice.json").writeText(Indice(itens = itens.map { (caminho, tamanho) -> ItemIndice(caminho, TipoItem.OUTRO, "1", caminho, tamanho, soma) }).paraTexto())
        pasta.preparar("Leia-me")
        assertEquals(listOf("biblioteca/bom.zim" to "AAAA-BBBB"), pasta.lerIndice().itens.map { it.caminho to it.cartao })
        File(cartao, "indice.json").writeText("estragado"); pasta.preparar("Leia-me")
        assertEquals(1, pasta.lerIndice().itens.size)
    }

    @Test fun mudaDeLugarConferindo() {
        por("ia/m.litertlm", "modelo"); var andou = 0f
        pasta.mudarDeLugar("ia/m.litertlm", paraOCartao = true) { andou = it }
        assertEquals(1f, andou, 0.001f)
        assertFalse(File(celular, "ia/m.litertlm").exists()); assertEquals("modelo", texto("ia/m.litertlm")); assertEquals("AAAA-BBBB", lugar("ia/m.litertlm"))
        assertEquals("O cartão leva a lista dele", listOf("ia/m.litertlm"), PastaBornal(cartao).lerIndice().itens.map { it.caminho })
        pasta.mudarDeLugar("ia/m.litertlm", paraOCartao = false)
        assertFalse(File(cartao, "ia/m.litertlm").exists()); assertEquals("modelo", texto("ia/m.litertlm")); assertEquals("", lugar("ia/m.litertlm"))
        assertEquals("p/ia/m.litertlm", pasta.lerIndice().itens.single().pacote); assertTrue(pasta.conferir(completo = true).isEmpty()); assertTrue(PastaBornal(cartao).lerIndice().itens.isEmpty())
    }

    @Test fun oQueAPessoaPosAMaoContinuaSendoDela() {
        pasta.arquivos.gravarTexto("biblioteca/meu.zim", "meu")
        listOf(true, false).forEach { la ->
            pasta.mudarDeLugar("biblioteca/meu.zim", paraOCartao = la)
            assertEquals("meu", texto("biblioteca/meu.zim")); assertEquals(la, pasta.arquivos.noAnexo("biblioteca/meu.zim"))
            assertTrue(pasta.lerIndice().itens.isEmpty()); assertTrue(PastaBornal(cartao).lerIndice().itens.isEmpty())
        }
    }

    @Test fun oIndicePerdidoDoCartaoNaoEmpobreceODoCelular() {
        por("ia/m.litertlm", "modelo", la); File(cartao, "indice.json").delete()
        pasta.mudarDeLugar("ia/m.litertlm", paraOCartao = false)
        assertEquals("p/ia/m.litertlm", pasta.lerIndice().itens.single().pacote); assertEquals("", lugar("ia/m.litertlm"))
    }

    @Test fun mudancaInterrompidaNaoPerdeNada() {
        por("ia/m.litertlm", "modelo")
        assertThrows(CopiaCancelada::class.java) { pasta.mudarDeLugar("ia/m.litertlm", true, cancelar = { true }) }
        assertEquals("modelo", File(celular, "ia/m.litertlm").readText()); assertEquals("", lugar("ia/m.litertlm")); assertFalse(File(cartao, "ia/m.litertlm").exists())
        assertThrows(IOException::class.java) { semCartao.mudarDeLugar("ia/m.litertlm", true) }
    }

    @Test fun arquivoEstragadoNaoVai() {
        val item = por("biblioteca/b.zim", "certo"); File(celular, "biblioteca/b.zim").writeText("errad")
        assertThrows(IOException::class.java) { pasta.mudarDeLugar(item.caminho, true) }
        assertTrue(File(celular, "biblioteca/b.zim").exists()); assertFalse(File(cartao, "biblioteca/b.zim").exists())
    }

    @Test fun semOCartaoNadaFaltaEQuandoVoltaTudoVolta() {
        por("mapas/a.pmtiles", "a"); por("biblioteca/b.zim", "b", la)
        val fora = semCartao
        assertTrue(fora.conferir(completo = true).isEmpty()); assertEquals(listOf("mapas/a.pmtiles"), fora.aoAlcance().itens.map { it.caminho })
        assertTrue(fora.fora(fora.lerIndice().itens.single { it.caminho == "biblioteca/b.zim" }))
        assertThrows(CaminhoRecusado::class.java) { fora.paraEntregar("biblioteca/b.zim") }
        fora.mudarIndice { it.com(ItemIndice("mapas/c.pmtiles", TipoItem.MAPA, "1", "c", 1, "0".repeat(64))) }
        assertEquals("AAAA-BBBB", fora.lerIndice().itens.single { it.caminho == "biblioteca/b.zim" }.cartao)
        assertTrue(Faxina.sobras(fora, emptyList(), emptySet(), 0, setOf(".zim")).itens.isEmpty())
        assertEquals("b", texto("biblioteca/b.zim")); assertFalse(pasta.fora(pasta.lerIndice().itens.single { it.caminho == "biblioteca/b.zim" }))
    }

    @Test fun outroCartaoNaoEhOMesmo() {
        por("biblioteca/b.zim", "b", la)
        val outro = File(temp.root, "CCCC-DDDD/Bornal").also { it.parentFile!!.mkdirs() }
        val trocado = PastaBornal(celular, CartaoSd("CCCC-DDDD", outro)).also { it.preparar("Leia-me") }
        assertTrue(trocado.fora(trocado.lerIndice().itens.single())); assertTrue(trocado.conferir(completo = true).isEmpty())
        assertTrue(File(cartao, "biblioteca/b.zim").exists())
    }

    @Test fun arquivoApagadoDoCartaoPresenteEhDefeito() {
        por("biblioteca/b.zim", "b", la); File(cartao, "biblioteca/b.zim").delete()
        assertEquals(listOf(Defeito.AUSENTE), pasta.conferir(completo = false).map { it.defeito })
    }

    @Test fun existindoNosDoisValeODoCelularEApagarTiraDosDois() {
        por("biblioteca/b.zim", "do cartão", la); File(celular, "biblioteca/b.zim").writeText("do celular")
        assertEquals("do celular", texto("biblioteca/b.zim")); assertEquals(listOf("biblioteca/b.zim"), pasta.arquivos.listar("biblioteca"))
        assertTrue(pasta.arquivos.apagar("biblioteca/b.zim")); assertFalse(pasta.arquivos.existe("biblioteca/b.zim"))
        assertFalse(pasta.arquivos.apagar("biblioteca/b.zim"))
    }

    @Test fun downloadContinuaOndeComecou() {
        assertEquals(la.raiz, pasta.destinoDe("ia/m.litertlm", 10, noCartao = true).raiz); assertEquals(pasta.arquivos.raiz, pasta.destinoDe("ia/m.litertlm", 10, noCartao = false).raiz)
        la.acrescentar("ia/m.litertlm", true).use { it.write("mod".toByteArray()) }
        assertEquals("A pessoa mudou de ideia no meio: o pedaço continua onde está", la.raiz, pasta.destinoDe("ia/m.litertlm", 10, noCartao = false).raiz)
        assertEquals(3, pasta.arquivos.tamanhoParcial("ia/m.litertlm"))
        la.acrescentar("ia/m.litertlm", false).use { it.write("elo".toByteArray()) }; la.concluirParcial("ia/m.litertlm")
        assertEquals("modelo", texto("ia/m.litertlm")); assertTrue(pasta.arquivos.noAnexo("ia/m.litertlm"))
        assertEquals("Versão nova vai para o lugar da antiga", la.raiz, pasta.destinoDe("ia/m.litertlm", 10, noCartao = false).raiz)
        assertEquals("Sem espaço no cartão, fica no celular", pasta.arquivos.raiz, pasta.destinoDe("ia/outro.litertlm", Long.MAX_VALUE, noCartao = true).raiz)
    }

    @Test fun pedacoDeDownloadNoCartaoSeApaga() {
        la.acrescentar("ia/m.litertlm", true).use { it.write(1) }
        assertTrue(pasta.arquivos.apagarParcial("ia/m.litertlm")); assertEquals(0, pasta.arquivos.tamanhoParcial("ia/m.litertlm"))
    }

    @Test fun faxinaTiraOVelhoDoCartao() {
        por("ia/velho.litertlm", "v", la, pacote = "ia/x"); val novo = por("ia/novo.litertlm", "n", pacote = "ia/x").copy(versao = "2"); pasta.mudarIndice { it.com(novo) }
        assertEquals(listOf("ia/velho.litertlm"), Faxina.sobras(pasta, emptyList(), emptySet(), System.currentTimeMillis()).itens.map { it.caminho })
    }

    @Test fun deixarDeUsarNaoApagaDoCartao() {
        por("mapas/a.pmtiles", "a"); por("biblioteca/b.zim", "b", la)
        pasta.esquecerCartao("AAAA-BBBB")
        assertEquals(listOf("mapas/a.pmtiles"), pasta.lerIndice().itens.map { it.caminho }); assertEquals("b", File(cartao, "biblioteca/b.zim").readText())
        assertEquals(listOf("biblioteca/b.zim"), PastaBornal(cartao).lerIndice().itens.map { it.caminho })
        // Escolhido de novo, o que está nele volta.
        PastaBornal(celular, CartaoSd("AAAA-BBBB", cartao)).preparar("Leia-me")
        assertEquals("AAAA-BBBB", lugar("biblioteca/b.zim"))
    }

    @Test fun cartaoComUmaCopiaInteiraNaoAPerde() {
        val item = por("mapas/a.pmtiles", "a")
        CopiaDePasta(RaizSegura(celular), RaizSegura(cartao)).executar()
        File(cartao, "pessoal").mkdirs(); File(cartao, "pessoal/copia.bin").writeText("cópia")
        pasta.preparar("Leia-me"); por("biblioteca/b.zim", "b", la)
        assertEquals(setOf("mapas/a.pmtiles", "biblioteca/b.zim"), PastaBornal(cartao).lerIndice().itens.map { it.caminho }.toSet()); assertEquals(item.sha256, PastaBornal(cartao).lerIndice().itens.first { it.caminho == item.caminho }.sha256)
        pasta.apagarTudo()
        assertFalse(celular.exists()); assertFalse(File(cartao, "biblioteca/b.zim").exists())
        assertEquals("a", File(cartao, "mapas/a.pmtiles").readText()); assertEquals("cópia", File(cartao, "pessoal/copia.bin").readText())
    }

    @Test fun removerTudoLimpaTambemOCartao() {
        por("biblioteca/b.zim", "b", la); la.acrescentar("ia/m.litertlm", true).use { it.write(1) }
        pasta.apagarTudo()
        assertFalse(celular.exists()); assertFalse(cartao.exists())
    }

    @Test fun indiceAntigoSemLugarContinuaValendo() {
        assertEquals("", Indice.ler("""{"itens":[{"caminho":"mapas/a","tipo":"MAPA","versao":"1","nome":"a","tamanho":1,"sha256":"${"0".repeat(64)}"}]}""").itens.single().cartao)
    }
}
