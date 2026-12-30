package io.github.victorchavespc.bornal

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Catalogo
import io.github.victorchavespc.bornal.biblioteca.EstadoCatalogo
import io.github.victorchavespc.bornal.biblioteca.Guardador
import io.github.victorchavespc.bornal.biblioteca.Guardando
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.nucleo.CartaoSd
import io.github.victorchavespc.bornal.nucleo.EstadoNoMapa
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.Faxina
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Kit
import io.github.victorchavespc.bornal.nucleo.LinhaAchada
import io.github.victorchavespc.bornal.nucleo.ListaDeMapas
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.NoDoZip
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.CartaoPresente
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.UltimaLimpeza
import io.github.victorchavespc.bornal.ui.AcoesBiblioteca
import io.github.victorchavespc.bornal.ui.AcoesDoCartao
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosBiblioteca
import io.github.victorchavespc.bornal.ui.DadosDoCartao
import io.github.victorchavespc.bornal.ui.DadosEspaco
import io.github.victorchavespc.bornal.ui.DadosLivro
import io.github.victorchavespc.bornal.ui.DadosZip
import io.github.victorchavespc.bornal.ui.NoDisco
import io.github.victorchavespc.bornal.ui.TelaBaixarCodigo
import io.github.victorchavespc.bornal.ui.TelaBiblioteca
import io.github.victorchavespc.bornal.ui.TelaCatalogo
import io.github.victorchavespc.bornal.ui.TelaEspaco
import io.github.victorchavespc.bornal.ui.TelaKit
import io.github.victorchavespc.bornal.ui.TelaLivro
import io.github.victorchavespc.bornal.ui.TelaTexto
import io.github.victorchavespc.bornal.ui.TelaZip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class BibliotecaTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia, tela = tela)
        regra.onRoot().captureRoboImage("build/telas/b-$nome.png")
    }

    private fun pacote(id: String, nome: String, tamanho: Long, idioma: String = "por", versao: String = "2026-05") =
        Pacote(id, nome, TipoItem.BIBLIOTECA, versao, "https://a.org/$id.zim", tamanho, "biblioteca/${id.replace('/', '_')}.zim", "Um resumo curto do que há no livro.", idioma)

    private val medicina = pacote("wikipedia_pt_medicine/maxi", "Medicina, da Wikipédia", 294_411_815)
    private val medicinaLeve = pacote("wikipedia_pt_medicine/nopic", "Medicina, da Wikipédia", 122_000_000)
    private val wikipedia = pacote("wikipedia_pt_all/nopic", "Wikipédia", 7_072_000_000)
    private val viagens = pacote("wikivoyage_pt_all/maxi", "Guia de viagem, do Wikivoyage", 56_000_000)
    private val nos = pacote("zimgit-knots_en", "Nós e amarrações", 28_000_000, "eng")
    private val catalogo = EstadoCatalogo.Pronto(listOf(medicina, medicinaLeve, wikipedia, viagens, nos), 1_766_600_000_000)
    private val livro = Livro("biblioteca/m.zim", "Medicina, da Wikipédia", "2026-05", 294_411_815, "wikipedia_pt_medicine/maxi")

    @Test fun bibliotecaVazia() = mostrar("vazia") { TelaBiblioteca(DadosBiblioteca(emptyList(), emptyList(), true), AcoesBiblioteca()) }

    @Test fun bibliotecaCheia() {
        val pedidos = mutableListOf<String>()
        mostrar("cheia", Aparencia.ESCURA) {
            TelaBiblioteca(
                DadosBiblioteca(
                    listOf(livro, Livro("biblioteca/documentos/a.pdf", "Manual do rádio.pdf", "", 3_000_000, tipo = TipoItem.DOCUMENTO), Livro("biblioteca/codigo/git-git.zip", "git/git", "2026-12-24", 15_000_000, "codigo/git-git", TipoItem.CODIGO)),
                    listOf(Baixa(wikipedia, Situacao.BAIXANDO, 2_100_000_000), Baixa(viagens), Baixa(nos, Situacao.FALHOU, 0, falha = FalhaDeDownload.SEM_ESPACO)), true,
                ),
                AcoesBiblioteca(abrirLivro = { pedidos += it.nome }, pausar = { pedidos += "pausar $it" }, continuar = { pedidos += "continuar $it" }),
            )
        }
        regra.onNodeWithText("Continuar").performScrollTo().performClick()
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("git/git")); regra.onNodeWithText("git/git").performClick()
        assertEquals(listOf("continuar zimgit-knots_en", "git/git"), pedidos)
    }

    @Test fun desistirDoDownloadPergunta() {
        val pedidos = mutableListOf<String>()
        mostrar("desistir") {
            val fila = listOf(Baixa(wikipedia, Situacao.BAIXANDO, 2_100_000_000), Baixa(viagens), Baixa(nos, Situacao.FALHOU, falha = FalhaDeDownload.NAO_CONFERE))
            TelaBiblioteca(DadosBiblioteca(emptyList(), fila, true), AcoesBiblioteca(desistir = { pedidos += it }))
        }
        val aviso = hasAnyAncestor(isDialog())
        fun tocar(ordem: Int) = regra.onAllNodes(hasText("Desistir") and !aviso)[ordem].performScrollTo().performClick()
        // Um toque sem querer não apaga nada: a pergunta diz o que se perde, e "Manter" deixa como estava.
        tocar(0)
        regra.onNodeWithText("Wikipédia: o que já chegou, 2,1 GB, será apagado.").assertExists()
        regra.onNode(isDialog()).captureRoboImage("build/telas/b-desistir-pergunta.png")
        regra.onNodeWithText("Manter").performClick()
        regra.onNode(isDialog()).assertDoesNotExist(); assertEquals(emptyList<String>(), pedidos)
        // Sem nada guardado, a pergunta não fala em apagar.
        for ((ordem, nome) in listOf(1 to "Guia de viagem, do Wikivoyage", 2 to "Nós e amarrações")) {
            tocar(ordem)
            regra.onNodeWithText("$nome sai da lista de downloads.").assertExists(); regra.onNodeWithText("será apagado", substring = true).assertDoesNotExist()
            regra.onNode(hasText("Desistir") and aviso).performClick()
        }
        regra.onNode(isDialog()).assertDoesNotExist(); assertEquals(listOf(viagens.id, nos.id), pedidos)
    }

    @Test fun kitMudaComOEspaco() {
        var pedido = emptyList<Pacote>()
        mostrar("kit") { TelaKit(catalogo, 300_000_000_000, setOf(viagens.id), {}, {}) { pedido = it } }
        regra.onNodeWithText("Baixar 7,4 GB").assertExists()
        regra.onNodeWithText("1,0 GB").performClick()
        regra.onNodeWithText("Baixar 294 MB").performClick()
        assertEquals(listOf(medicina), pedido)
    }

    @Test fun kitLevaOMapaDoEstado() {
        fun pacote(id: String, parte: String, tamanho: Long) = Pacote(id, id, TipoItem.MAPA, "2026-12", "https://exemplo.invalid/$id", tamanho, "mapas/$id", parte = parte)
        val mapas = ListaDeMapas(1, listOf(EstadoNoMapa("BA", "Bahia", listOf(-46.7, -18.5, -37.2, -8.4), listOf("ruas-ba", "quadro")), EstadoNoMapa("SE", "Sergipe", listOf(-38.4, -11.7, -36.2, -9.4), listOf("ruas-se", "quadro"))), listOf(pacote("ruas-ba", "base", 156_000_000), pacote("ruas-se", "base", 16_000_000), pacote("quadro", "rotas", 34_000_000)))
        var pedido = emptyList<Pacote>()
        val voz = Pacote("ia/voz-natural", "Voz natural", TipoItem.IA, "1", "https://exemplo.invalid/v", 49_000_000, "ia/voz-natural.voz")
        // A posição já liberada sugere a Bahia; a pessoa acrescenta Sergipe, e o quadro de caminhos dos dois entra uma vez só.
        mostrar("kit-mapas") { TelaKit(catalogo, 300_000_000_000, emptySet(), {}, {}, mapas, Lugar(-12.5, -40.3), voz) { pedido = it } }
        regra.onNodeWithText("Mapas: Bahia").assertExists(); regra.onNodeWithText("Companheira, a voz que lê os guias").assertExists()
        regra.onNodeWithContentDescription("Sergipe").performScrollTo().performClick()
        regra.onNodeWithText("Mapas: Bahia, Sergipe").assertExists()
        regra.onNodeWithText("Baixar", substring = true).performClick()
        assertEquals(listOf(voz.id, medicina.id, "ruas-ba", "quadro", "ruas-se"), pedido.map { it.id }.take(5))
    }

    @Test fun kitSemInternet() {
        var tentou = false
        mostrar("kit-sem-internet") { TelaKit(EstadoCatalogo.SemInternet, 5_000_000_000, emptySet(), {}, { tentou = true }) {} }
        regra.onNodeWithText("Tentar de novo").performClick()
        assertEquals(true, tentou)
    }

    @Test fun catalogoProcura() {
        val pedidos = mutableListOf<String>()
        mostrar("catalogo") { TelaCatalogo(catalogo, setOf(medicina.id), setOf(viagens.id), {}, {}) { pedidos += it.id } }
        regra.onNode(hasSetTextAction()).performTextInput("nos amarracoes")
        regra.onNodeWithContentDescription("Baixar Nós e amarrações").performClick()
        assertEquals(listOf("zimgit-knots_en"), pedidos)
    }

    /** Futebol e palestra ficam em "Todos": o que aparece primeiro é o que ajuda a sobreviver. */
    @Test fun catalogoAbreNoQueAjudaASobreviver() {
        val futebol = pacote("wikipedia_pt_football/maxi", "Futebol", 400_000_000)
        mostrar("catalogo-escuro", Aparencia.ESCURA) { TelaCatalogo(catalogo.copy(pacotes = catalogo.pacotes + futebol), emptySet(), emptySet(), {}, {}) {} }
        regra.onNodeWithText("Medicina, da Wikipédia").assertExists(); regra.onNodeWithText("Manuais em inglês").assertExists(); regra.onNodeWithText("Nós e amarrações").assertExists()
        regra.onNodeWithText("Futebol").assertDoesNotExist()
        regra.onNodeWithText("Todos").performClick()
        regra.onNodeWithText("Futebol").assertExists()
    }

    /** Todo livro que o app indica tem nome e resumo em português, curtos. */
    @Test fun livrosIndicadosTemNomeEResumo() {
        val nomes = Catalogo.indicados(ApplicationProvider.getApplicationContext())
        Kit.MANUAIS.forEach { id -> assertTrue(id, id.substringBefore('/') in nomes) }
        assertEquals(Kit.MANUAIS.size + 7, nomes.size)
        nomes.forEach { (id, livro) -> assertTrue(id, livro.first.length in 4..32 && livro.second.length in 20..90 && livro.second.endsWith(".")) }
    }

    @Test fun frenteDoLivro() {
        val abertos = mutableListOf<String?>()
        mostrar("livro") { TelaLivro(DadosLivro(livro, 32_706, marcadas = listOf(ResultadoDeLivro("Dengue", "Dengue"))), "", {}, {}, { abertos += it }, {}, {}) }
        regra.onNodeWithText("Dengue").performClick(); regra.onNodeWithText("Abrir a página inicial").performClick()
        assertEquals(listOf("Dengue", null), abertos)
    }

    @Test fun codigoRecusaEnderecoErrado() {
        val pedidos = mutableListOf<String>()
        mostrar("codigo") { TelaBaixarCodigo({}) { pedidos += it } }
        regra.onNode(hasSetTextAction()).performScrollTo().performTextInput("só um nome")
        regra.onNodeWithText("Baixar").performScrollTo().performClick()
        regra.onNodeWithText("Escreva como dono/projeto, por exemplo git/git.").assertExists()
        regra.onNodeWithText("git/git").performScrollTo().performClick()
        assertEquals(listOf("git/git"), pedidos)
    }

    @Test fun zipETexto() {
        val abertos = mutableListOf<Pair<String, Int>>()
        mostrar("zip", Aparencia.ESCURA) {
            TelaZip(DadosZip("git/git", listOf(NoDoZip("src", "g/src/", null)), "bornal", noTexto = listOf(LinhaAchada("g/src/main.c", 12, "int bornal(void);")), raiz = "g/"), {}, {}, { c, l -> abertos += c to l })
        }
        regra.onNodeWithText("int bornal(void);").performClick()
        assertEquals(listOf("g/src/main.c" to 12), abertos)
    }

    @Test fun textoComLinhaMarcada() = mostrar("texto", Aparencia.VERMELHA) { TelaTexto("main.c", "int main() {\n  return 0;\n}\n", null, 2, true, 100, {}) }

    @Test fun espacoComDisco() {
        val disco = Disco("Pendrive", "/storage/A", 60_000_000_000)
        val pedidos = mutableListOf<String>()
        fun item(nome: String, tipo: TipoItem, tamanho: Long) = ItemIndice("biblioteca/$nome", tipo, "2026-05", nome, tamanho, "")
        mostrar("espaco") {
            TelaEspaco(
                DadosEspaco(7_400_000_000, 200_000_000_000, listOf(item("Wikipédia", TipoItem.BIBLIOTECA, 7_072_000_000), item("Manual.pdf", TipoItem.DOCUMENTO, 3_000_000)), listOf(NoDisco(disco, listOf(item("Clássicos", TipoItem.BIBLIOTECA, 532_000_000)))), Guardando("biblioteca/Wikipédia", erro = R.string.espaco_fat32), mapOf("biblioteca/Wikipédia" to Faxina.Parado.SAIU_DA_LISTA), UltimaLimpeza(1_800_000_000_000, 1_270_000_000)),
                {}, { pedidos += "apagar ${it.nome}" }, { i, d -> pedidos += "levar ${i.nome} ${d.nome}" }, { i, d -> pedidos += "trazer ${i.nome} ${d.nome}" }, {},
            )
        }
        regra.onNodeWithText("Última limpeza em 15 de janeiro de 2027", substring = true).assertExists()
        regra.onNodeWithText("Saiu da lista de mapas", substring = true).assertExists()
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Trazer para o celular"))
        regra.onNodeWithText("Trazer para o celular").performClick()
        assertEquals(listOf("trazer Clássicos Pendrive"), pedidos)
    }

    private fun comCartao(nome: String, tipo: TipoItem, tamanho: Long, cartao: String = "") = ItemIndice((if (tipo == TipoItem.IA) "ia/" else if (tipo == TipoItem.MAPA) "mapas/" else if (tipo == TipoItem.ROTA) "rotas/" else "biblioteca/") + nome, tipo, "2026-05", nome, tamanho, "", cartao = cartao)
    private val presente = CartaoPresente(CartaoSd("1A2B-3C4D", java.io.File("/storage/1A2B-3C4D/Bornal")), "Cartão SD", 96_000_000_000)

    private fun espacoComCartao(nome: String, aparencia: Aparencia) = mostrar(nome, aparencia) {
        TelaEspaco(
            DadosEspaco(
                7_400_000_000, 21_000_000_000,
                listOf(comCartao("Wikipédia", TipoItem.BIBLIOTECA, 7_072_000_000, "1A2B-3C4D"), comCartao("Bahia", TipoItem.MAPA, 1_100_000_000), comCartao("Rotas do Nordeste", TipoItem.ROTA, 210_000_000)),
                cartao = DadosDoCartao(presente, escolhido = true),
            ), {}, {}, { _, _ -> }, { _, _ -> }, {},
        )
    }
    @Test fun espacoComCartaoEscura() = espacoComCartao("espaco-cartao", Aparencia.ESCURA)
    @Test fun espacoComCartaoSol() = espacoComCartao("espaco-cartao-sol", Aparencia.SOL_FORTE)
    @Test @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi", sdk = [29]) fun espacoComCartaoAndroid10() = espacoComCartao("espaco-cartao-10", Aparencia.AUTOMATICA)

    @Test fun cartaoEscolheEPassa() {
        val pedidos = mutableListOf<String>()
        val mapa = comCartao("Bahia", TipoItem.MAPA, 1_100_000_000); val rota = comCartao("Rotas do Nordeste", TipoItem.ROTA, 210_000_000); val livro = comCartao("Wikipédia", TipoItem.BIBLIOTECA, 7_072_000_000, "1A2B-3C4D")
        mostrar("espaco-cartao-celular") {
            TelaEspaco(
                DadosEspaco(7_400_000_000, 21_000_000_000, listOf(livro, mapa, rota), cartao = DadosDoCartao(presente, escolhido = false)), {}, {}, { _, _ -> }, { _, _ -> }, {},
                AcoesDoCartao({ pedidos += "guardar $it" }, { itens, la -> pedidos += itens.joinToString { it.nome } + if (la) " vai" else " volta" }, { pedidos += "esquecer" }),
            )
        }
        regra.onNodeWithText("No cartão").performClick()
        regra.onNodeWithText("Passar tudo para o cartão", substring = true).performClick(); regra.onNodeWithText("Passar tudo para o celular", substring = true).performClick()
        assertEquals("A rota não vai", listOf("guardar true", "Bahia vai", "Wikipédia volta"), pedidos); pedidos.clear()
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Passar para o celular")); regra.onNodeWithText("Passar para o celular").performClick()
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Passar para o cartão")); regra.onAllNodesWithText("Passar para o cartão").assertCountEquals(1)[0].performClick()
        assertEquals(listOf("Wikipédia volta", "Bahia vai"), pedidos)
    }

    @Test fun cartaoForaDoCelular() {
        val pedidos = mutableListOf<String>()
        mostrar("espaco-cartao-fora", Aparencia.ESCURA) {
            TelaEspaco(DadosEspaco(300_000_000, 21_000_000_000, listOf(comCartao("Rotas do Nordeste", TipoItem.ROTA, 210_000_000)), cartao = DadosDoCartao(null, true, listOf(comCartao("Wikipédia", TipoItem.BIBLIOTECA, 7_072_000_000, "1A2B-3C4D")))), {}, {}, { _, _ -> }, { _, _ -> }, {}, AcoesDoCartao(esquecer = { pedidos += "esquecer" }))
        }
        regra.onNodeWithText("1 arquivo (", substring = true).assertExists(); regra.onNodeWithText("Passar para o cartão").assertDoesNotExist()
        regra.onNodeWithText("Não usar mais esse cartão").performClick(); assertTrue("Pergunta antes", pedidos.isEmpty())
        regra.onAllNodesWithText("Não usar mais esse cartão")[1].performClick()
        assertEquals(listOf("esquecer"), pedidos)
    }

    @Test fun passandoTudoParaOCartao() = mostrar("espaco-cartao-passando") {
        TelaEspaco(DadosEspaco(7_400_000_000, 21_000_000_000, listOf(comCartao("Bahia", TipoItem.MAPA, 1_100_000_000)), copiando = Guardando(Guardador.TODOS, 0.4f), cartao = DadosDoCartao(presente, true)), {}, {}, { _, _ -> }, { _, _ -> }, {})
    }
}
