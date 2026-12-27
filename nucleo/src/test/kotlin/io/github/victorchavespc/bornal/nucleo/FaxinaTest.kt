package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class FaxinaTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var pasta: PastaBornal
    private val agora = System.currentTimeMillis()

    @Before fun preparar() {
        pasta = PastaBornal(File(temp.root, "Bornal"))
        pasta.preparar("Leia-me")
    }

    private fun por(caminho: String, pacote: String = "", versao: String = "1", tipo: TipoItem = TipoItem.BIBLIOTECA, dias: Int = 0) {
        pasta.arquivos.gravarTexto(caminho, "conteúdo de $caminho")
        pasta.arquivos.resolver(caminho).setLastModified(agora - dias * DIA)
        pasta.gravarIndice(pasta.lerIndice().com(ItemIndice(caminho, tipo, versao, caminho, pasta.arquivos.tamanho(caminho), pasta.arquivos.sha256(caminho), pacote)))
    }

    private fun pacote(id: String, vararg substitui: String) = Pacote(id, id, TipoItem.IA, "1", "https://x", 1, "ia/$id", substitui = substitui.toList())

    private fun sobras(conhecidos: List<Pacote> = emptyList(), esperados: Set<String> = emptySet(), aposentados: Set<String> = emptySet()) =
        Faxina.sobras(pasta, conhecidos, esperados, agora, aposentados).run { itens.map { it.caminho } + pedacos }

    @Test fun pastaEmDiaNaoTemSobra() {
        por("biblioteca/wiki_2026-05.zim", "wiki"); por("mapas/ba.pmtiles", "ba", tipo = TipoItem.MAPA); por("ia/a.litertlm", "ia/a", tipo = TipoItem.IA); por("biblioteca/documentos/meu.pdf")
        assertEquals(emptyList<String>(), sobras(listOf(pacote("ia/a"))))
    }

    @Test fun versaoAntigaSaiSeANovaEstaInteira() {
        por("biblioteca/wiki_2026-05.zim", "wiki", "2026-05"); por("biblioteca/wiki_2026-11.zim", "wiki", "2026-11")
        assertEquals(listOf("biblioteca/wiki_2026-05.zim"), sobras())
        pasta.arquivos.gravarTexto("biblioteca/wiki_2026-11.zim", "pela metade")
        assertEquals("A nova se estragou: a antiga é a que serve", listOf("biblioteca/wiki_2026-11.zim"), sobras())
        pasta.arquivos.gravarTexto("biblioteca/wiki_2026-05.zim", "também")
        assertEquals("Nenhuma inteira: quem resolve é o Guardião", emptyList<String>(), sobras())
    }

    @Test fun substituidoSoSaiDepoisDeONovoChegar() {
        por("ia/velho.litertlm", "ia/velho", tipo = TipoItem.IA)
        val conhecidos = listOf(pacote("ia/novo", "ia/velho"))
        assertEquals(emptyList<String>(), sobras(conhecidos))
        por("ia/novo.litertlm", "ia/novo", tipo = TipoItem.IA)
        assertEquals(listOf("ia/velho.litertlm"), sobras(conhecidos))
    }

    @Test fun aposentadoSaiPeloNomeDoPacoteOuPeloFormato() {
        por("mapas/ba.antigo", "ba", tipo = TipoItem.MAPA); por("ia/x.litertlm", "ia/x", tipo = TipoItem.IA); por("ia/y.litertlm", "ia/y", tipo = TipoItem.IA)
        por("mapas/meu.antigo", tipo = TipoItem.MAPA)
        assertEquals(listOf("ia/x.litertlm", "mapas/ba.antigo"), sobras(aposentados = setOf(".antigo", "ia/x")).sorted())
    }

    @Test fun pedacoDeDownloadSaiSoSeFoiAbandonado() {
        fun pedaco(caminho: String, dias: Int) { pasta.arquivos.gravarTexto("$caminho.parcial", "x"); pasta.arquivos.resolver("$caminho.parcial").setLastModified(agora - dias * DIA) }
        pedaco("biblioteca/largado.zim", 9); pedaco("mapas/na-fila.pmtiles", 9); pedaco("ia/recente.litertlm", 1); pedaco("biblioteca/documentos/copia.pdf", 9); pedaco("pessoal/copia.bin", 9); pedaco("exportados/x", 9)
        assertEquals(listOf("biblioteca/documentos/copia.pdf.parcial", "biblioteca/largado.zim.parcial"), sobras(esperados = setOf("mapas/na-fila.pmtiles")))
    }

    /** A pasta pode ter vindo de outro aparelho, com um índice feito para apagar o que é da pessoa. */
    @Test fun indiceAdulteradoNaoFazApagarOQueEDaPessoa() {
        val alvos = listOf("pessoal/copia.bin", "Pessoal/copia.bin", "exportados/rota.gpx", "biblioteca/documentos/meu.pdf", "biblioteca/documentos/livro.zim", "Instalar-Bornal.apk", "indice.json", "LEIA-ME.txt", "../fora.txt", "mapas/../pessoal/copia.bin", "/etc/passwd", "ia/pasta/arquivo")
        File(temp.root, "fora.txt").writeText("x")
        listOf("pessoal/copia.bin", "exportados/rota.gpx", "biblioteca/documentos/meu.pdf", "biblioteca/documentos/livro.zim", "ia/pasta/arquivo").forEach { pasta.arquivos.gravarTexto(it, "x") }
        por("ia/novo", "x", "9", TipoItem.IA)
        pasta.gravarIndice(alvos.fold(pasta.lerIndice()) { indice, alvo -> indice.com(ItemIndice(alvo, TipoItem.IA, "1", alvo, 1, "0".repeat(64), "x")) })
        assertEquals(emptyList<String>(), sobras(aposentados = setOf("y")))
        assertEquals("Nem dizendo que tudo está aposentado", listOf("ia/novo"), sobras(aposentados = setOf("x", ".bin", ".gpx", ".pdf", ".apk", ".json", ".txt")))
    }

    @Test fun atalhoNaoLevaAosDadosPessoais() {
        pasta.arquivos.gravarTexto("pessoal/a", "x")
        File(pasta.arquivos.raiz, "rotas").delete()
        Files.createSymbolicLink(File(pasta.arquivos.raiz, "rotas").toPath(), File(pasta.arquivos.raiz, "pessoal").toPath())
        pasta.gravarIndice(Indice(itens = listOf(ItemIndice("rotas/a", TipoItem.ROTA, "1", "a", 1, "0".repeat(64), "x"))))
        assertEquals(emptyList<String>(), sobras(aposentados = setOf("x")))
    }

    /** No armazenamento do Android "A.zim" e "a.zim" são o mesmo arquivo. */
    @Test fun mesmoArquivoComOutraLetraNaoSai() {
        por("biblioteca/Wiki.zim", "wiki", "2026-05"); por("biblioteca/wiki.zim", "wiki", "2026-11")
        assertEquals(emptyList<String>(), sobras())
    }

    @Test fun paradosSaoSoSugestao() {
        por("ia/a.litertlm", "ia/a", tipo = TipoItem.IA); por("ia/b.litertlm", "ia/b", tipo = TipoItem.IA); por("ia/meu.litertlm", tipo = TipoItem.IA); por(VozGravada.CAMINHO, "ia/voz-natural", tipo = TipoItem.IA)
        por("mapas/ba.pmtiles", "ba", tipo = TipoItem.MAPA); por("mapas/velho.pmtiles", "velho", tipo = TipoItem.MAPA); por("biblioteca/w.zim", "w")
        val indice = pasta.lerIndice()
        assertEquals(mapOf("ia/b.litertlm" to Faxina.Parado.OUTRO_MODELO_EM_USO, "mapas/velho.pmtiles" to Faxina.Parado.SAIU_DA_LISTA), Faxina.parados(indice, "ia/a.litertlm", listOf(pacote("ba"))))
        assertEquals("Sem a lista e sem IA, nada se afirma", emptyMap<String, Faxina.Parado>(), Faxina.parados(indice, null, emptyList()))
    }

    /**
     * Tudo o que alguma versão publicada já baixou. Ao tirar um pacote ou trocar um formato, o antigo precisa ir para
     * [Pacote.substitui] ou [Faxina.APOSENTADOS]: sem isso ele ficaria para sempre no celular de quem atualiza.
     */
    @Test fun nadaQueJaFoiBaixadoFicaEsquecido() {
        val modelos = ModelosDeIa.TODOS
        val cobertos = modelos.map { it.id } + modelos.flatMap { it.substitui } + Faxina.APOSENTADOS
        listOf("ia/gemma-4-e4b", "ia/gemma-4-e2b").forEach { assertTrue("$it saiu do app e ninguém o apaga", it in cobertos) }
        listOf("mapas/a.pmtiles", "mapas/a.db", "rotas/a.rd5").forEach { caminho ->
            val pacote = Pacote("a", "a", if (caminho.startsWith("rotas")) TipoItem.ROTA else TipoItem.MAPA, "1", "https://github.com/victorchavespc/bornal/releases/download/mapas/a", 1, caminho, sha256 = "0".repeat(64))
            assertTrue("$caminho não é mais lido e ninguém o apaga", ListaDeMapas.ler(ListaDeMapas(pacotes = listOf(pacote)).paraTexto()).pacotes.isNotEmpty() || Faxina.APOSENTADOS.any { it.startsWith(".") && caminho.endsWith(it) })
        }
    }

    private companion object { const val DIA = 86_400_000L }
}
