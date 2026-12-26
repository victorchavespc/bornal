package io.github.victorchavespc.bornal

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.autonomia.CofreDoApp
import io.github.victorchavespc.bornal.autonomia.Ensaio
import io.github.victorchavespc.bornal.autonomia.Ensaio.Linha
import io.github.victorchavespc.bornal.autonomia.Ensaio.Motivo
import io.github.victorchavespc.bornal.autonomia.Ensaio.Prova
import io.github.victorchavespc.bornal.autonomia.Ensaio.Situacao
import io.github.victorchavespc.bornal.autonomia.ModoPane
import io.github.victorchavespc.bornal.autonomia.Preparacao
import io.github.victorchavespc.bornal.nucleo.Defeito
import io.github.victorchavespc.bornal.nucleo.DocumentoGuardado
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Problema
import io.github.victorchavespc.bornal.nucleo.RoteiroDaPane
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.ui.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class AutonomiaTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val etapas = RoteiroDaPane.ler(app.assets.open("pane.txt").use { it.readBytes() }.toString(Charsets.UTF_8))
    private val agora = 1_800_000_000_000L
    private val hora = 3_600_000L

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia, tela = tela)
        regra.onRoot().captureRoboImage("build/telas/h-$nome.png")
    }
    private fun tocar(texto: String) = regra.onNodeWithText(texto).performScrollTo().performClick()

    @Test fun paneDesligada() {
        val pedidos = mutableListOf<String>()
        mostrar("pane-desligada") { TelaPane(DadosPane(ModoPane.Estado(oferecer = true), etapas, agora, null, true), AcoesPane(ligar = { pedidos += "ligar" }, mudarAvisar = { pedidos += "avisar $it" })) }
        tocar("Ligar o Modo Pane"); tocar("Avisar quando a internet sumir por horas")
        assertEquals(listOf("ligar", "avisar false"), pedidos)
    }

    @Test fun paneLigadaMostraAEtapaDaHora() {
        val pedidos = mutableListOf<String>()
        val feitos = etapas[0].passos.map { it.id }.toSet() + etapas[1].passos.first().id
        mostrar("pane-ligada", Aparencia.ESCURA) {
            TelaPane(DadosPane(ModoPane.Estado(agora - 5 * hora, feitos), etapas, agora, 63.0, true), AcoesPane(marcar = { passo, feito -> pedidos += "${passo.texto.take(5)} $feito" }, abrirGuia = { pedidos += it }, desligar = { pedidos += "desligar" }))
        }
        regra.onNodeWithText("Ligado há 5 horas.").assertIsDisplayed(); regra.onNodeWithText("Neste ritmo, a bateria dura cerca de 2,6 dias.").assertIsDisplayed()
        tocar(etapas[1].passos[1].texto); regra.onAllNodesWithContentDescription("Abrir o guia deste passo")[1].performScrollTo().performClick()
        regra.onNodeWithText("daqui a 7 horas").performScrollTo().assertIsDisplayed()
        // A etapa que passou fica recolhida, com a conta do que foi feito, e se abre com um toque.
        regra.onNodeWithText("${etapas[0].passos.size} de ${etapas[0].passos.size} passos feitos").performScrollTo().performClick()
        regra.onNodeWithText(etapas[0].passos[0].texto).performScrollTo().assertIsDisplayed()
        regra.onNodeWithText("Conteúdo ainda não revisado por profissional.").performScrollTo().assertIsDisplayed()
        tocar("Desligar o Modo Pane")
        assertEquals(listOf("${etapas[1].passos[1].texto.take(5)} true", etapas[1].passos[1].guia, "desligar"), pedidos)
    }

    @Test fun paneComInternetDeVolta() {
        val pedidos = mutableListOf<String>()
        mostrar("pane-voltou", Aparencia.ESCURA) { TelaPane(DadosPane(ModoPane.Estado(agora, voltou = true), etapas, agora, null, true), AcoesPane(dispensar = { pedidos += "continuar" })) }
        regra.onNodeWithText("Ligado há menos de uma hora.").performScrollTo().assertIsDisplayed()
        tocar("Continuar no modo"); assertEquals(listOf("continuar"), pedidos)
    }

    private fun guardiao(preparacao: Preparacao, problemas: List<Problema> = emptyList(), consertos: Int = 0, andamento: Float? = null) =
        DadosGuardiao(preparacao, preparacao.nota(0, agora), 0, 0, problemas, consertos, andamento, "24/12/2026 21:30", emptyList(), emptyList(), true)

    @Test fun guardiaoComecaPeloQueMaisPesa() {
        val pedidos = mutableListOf<String>()
        val ruim = Problema(ItemIndice("ia/a.litertlm", versao = "1", nome = "Gemma 4 E4B", tamanho = 1, sha256 = "", pacote = "ia/a"), Defeito.CONTEUDO)
        mostrar("guardiao") {
            TelaGuardiao(
                guardiao(Preparacao(pastaUnica = true, problemas = 1, ruas = true, livros = setOf("wikipedia_pt_all_maxi"), copia = true, ia = true, voz = true), listOf(ruim), 1),
                AcoesGuardiao(resolver = { pedidos += it.name }, conferir = { pedidos += "conferir" }, baixar = { pedidos += "baixar" }),
            )
        }
        tocar("Água para 3 dias"); tocar("Mapa da sua região"); tocar("Baixar de novo"); tocar("Conferir tudo agora")
        assertEquals(listOf("AGUA", "MAPA", "baixar", "conferir"), pedidos)
        regra.onNodeWithText("Gemma 4 E4B: o arquivo se estragou.").performScrollTo().assertIsDisplayed()
        regra.onRoot().captureRoboImage("build/telas/h-guardiao-fim.png")
    }

    @Test fun guardiaoConferindo() {
        mostrar("guardiao-conferindo", Aparencia.ESCURA) { TelaGuardiao(guardiao(Preparacao(), andamento = 0.42f), AcoesGuardiao()) }
        regra.onNodeWithText("Conferindo, 42%").performScrollTo().assertIsDisplayed(); regra.onNodeWithText("Nenhum arquivo faltando ou estragado.").assertIsDisplayed()
    }

    private val resultado = Ensaio.Resultado(
        agora, listOf(
            Linha(Prova.GUIAS, Situacao.PASSOU), Linha(Prova.LIVROS, Situacao.FALHOU, Motivo.LIVRO_NAO_ABRE, "Wikipédia"), Linha(Prova.MAPA, Situacao.FALTA, Motivo.SEM_MAPA),
            Linha(Prova.BUSSOLA, Situacao.NAO_SE_APLICA, Motivo.SEM_BUSSOLA), Linha(Prova.REDE, Situacao.PASSOU),
        ),
    )

    @Test fun ensaioAntesDuranteEDepois() {
        val estado = androidx.compose.runtime.mutableStateOf(Ensaio.Estado())
        val pedidos = mutableListOf<String>()
        mostrar("ensaio-antes") { TelaEnsaio(estado.value, "24/12/2026 21:30", { it.motivo != Motivo.SEM_BUSSOLA }, AcoesEnsaio(comecar = { pedidos += "comecar" }, parar = { pedidos += "parar" }, resolver = { pedidos += it.prova.name })) }
        tocar("Começar o ensaio")
        estado.value = Ensaio.Estado(null, Prova.MAPA, resultado.linhas.take(2)); regra.waitForIdle()
        regra.onRoot().captureRoboImage("build/telas/h-ensaio-durante.png")
        regra.onNodeWithText("Testando: Mapa").assertIsDisplayed(); tocar("Parar")
        estado.value = Ensaio.Estado(resultado); regra.waitForIdle()
        regra.onRoot().captureRoboImage("build/telas/h-ensaio-depois.png")
        regra.onNodeWithText("2 coisas falhariam numa pane").assertIsDisplayed(); regra.onNodeWithText("Não abre: Wikipédia").assertIsDisplayed()
        regra.onNodeWithContentDescription("Guias e triagem: pronto").assertIsDisplayed()
        tocar("Mapa"); regra.onNodeWithText("Este celular não tem bússola.").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("comecar", "parar", "MAPA"), pedidos)
    }

    @Test fun cofreNovoPedeSenhaBoaERepetida() {
        val pedidos = mutableListOf<String>()
        mostrar("cofre-novo") { TelaCofre(DadosCofre(CofreDoApp.Estado.SemCofre), AcoesCofre(criar = { pedidos += it }, trazer = { pedidos += "trazer $it" })) }
        val campos = regra.onAllNodes(hasSetTextAction())
        campos[0].performTextInput("curta"); regra.onNodeWithText("Use pelo menos 8 letras ou números.").assertIsDisplayed()
        campos[1].performTextInput("curta"); regra.onNodeWithText("Criar o cofre").performScrollTo().assertIsNotEnabled()
        campos[0].performTextInput("comprida"); regra.onNodeWithText("Criar o cofre").assertIsNotEnabled()
        campos[1].performTextInput("comprida"); regra.onNodeWithText("Criar o cofre").assertIsEnabled().performClick()
        tocar("Trazer cópia de segurança"); regra.onAllNodes(hasSetTextAction())[2].performScrollTo().performTextInput("antiga"); tocar("Trazer")
        assertTrue(pedidos.first().length == "curtacomprida".length); assertEquals("trazer antiga", pedidos.last())
    }

    @Test fun cofreFechado() {
        val pedidos = mutableListOf<String>()
        mostrar("cofre-fechado", Aparencia.ESCURA) { TelaCofre(DadosCofre(CofreDoApp.Estado.Fechado(comDigital = true, senhaErrada = true)), AcoesCofre(abrir = { pedidos += it }, usarDigital = { pedidos += "digital" })) }
        regra.onNodeWithText("Esta senha não abre o cofre.").assertIsDisplayed(); tocar("Usar digital ou rosto")
        regra.onNodeWithText("Abrir").assertIsNotEnabled(); regra.onNode(hasSetTextAction()).performTextInput("minha senha"); tocar("Abrir")
        assertEquals(listOf("digital", "minha senha"), pedidos)
    }

    private val documentos = listOf(DocumentoGuardado("a", "Apólice.pdf", "application/pdf", 240_000, agora), DocumentoGuardado("b", "RG", "image/jpeg", 1_900_000, agora), DocumentoGuardado("c", "", "", 9_000, 0, true))

    /** Quem traz a cópia toca num botão lá embaixo, e o resultado sai no alto: a tela tem de subir até ele. */
    @Test fun resultadoDoCofreApareceParaQuemEstavaEmbaixo() {
        val documentos = List(8) { DocumentoGuardado("d$it", "Documento $it.pdf", "application/pdf", 1_000_000, agora) }
        var dados by mutableStateOf(DadosCofre(CofreDoApp.Estado.Aberto(documentos, false, false, 0)))
        vitrine.mostrar(Aparencia.AUTOMATICA) { TelaCofre(dados, AcoesCofre()) }
        val trazer = regra.onNodeWithText("Trazer cópia de segurança").performScrollTo().assertIsDisplayed()
        dados = dados.copy(recado = CofreDoApp.Recado(R.plurals.cofre_trazido, 1)); regra.waitForIdle()
        regra.onNodeWithText("1 documento novo no cofre.").assertIsDisplayed(); trazer.assertIsNotDisplayed()
        // Lido o resultado, quem desce de novo não é trazido de volta.
        trazer.performScrollTo(); dados = dados.copy(copiadoEm = "hoje"); regra.waitForIdle()
        trazer.assertIsDisplayed()
    }

    @Test fun cofreAberto() {
        val pedidos = mutableListOf<String>()
        mostrar("cofre-aberto") {
            TelaCofre(
                DadosCofre(CofreDoApp.Estado.Aberto(documentos, false, true, 1), recado = CofreDoApp.Recado(R.plurals.cofre_guardado, 2), discos = listOf(Disco("SSD", "/x", 1L shl 38))),
                AcoesCofre(ver = { pedidos += it.id }, copiarDisco = { pedidos += it.nome }, mudarDigital = { pedidos += "digital $it" }, juntar = { pedidos += "juntar $it" }, fechar = { pedidos += "fechar" }),
            )
        }
        regra.onNodeWithText("2 documentos guardados.").assertIsDisplayed()
        tocar("RG"); tocar("Documento danificado"); tocar("Copiar para SSD"); tocar("Abrir com digital ou rosto")
        regra.onNode(hasSetTextAction()).performScrollTo().performTextInput("outra"); tocar("Juntar os cofres"); tocar("Fechar o cofre")
        assertEquals(listOf("b", "c", "SSD", "digital true", "juntar outra", "fechar"), pedidos)
        regra.onRoot().captureRoboImage("build/telas/h-cofre-aberto-fim.png")
    }

    @Test fun documentoPerguntaAntesDeSairSemProtecao() {
        val pedidos = mutableListOf<String>()
        mostrar("documento") { Row { TelaSemLeitor(documentos[0], {}, AcoesDocumento({ pedidos += it }, { pedidos += "salvar" }, { pedidos += "apagar" })) } }
        regra.onNodeWithContentDescription("Salvar cópia sem proteção").performClick()
        regra.onNodeWithText("Quem tiver acesso", substring = true).assertIsDisplayed(); assertTrue(pedidos.isEmpty()); regra.onNodeWithText("Salvar").performClick()
        // "Mudar o nome" é provado no emulador (UsaCofre): o Robolectric trava com campo de texto dentro de uma pergunta.
        regra.onNodeWithContentDescription("Apagar documento").performClick(); regra.onNodeWithText("Apagar").performClick()
        assertEquals(listOf("salvar", "apagar"), pedidos)
    }
}
