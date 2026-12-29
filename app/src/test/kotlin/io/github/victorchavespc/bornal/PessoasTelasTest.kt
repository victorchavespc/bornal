package io.github.victorchavespc.bornal

import android.graphics.BitmapFactory
import android.nfc.NdefRecord
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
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
import io.github.victorchavespc.bornal.dados.Contato
import io.github.victorchavespc.bornal.dados.Ficha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Mensagem
import io.github.victorchavespc.bornal.dados.Pessoa
import io.github.victorchavespc.bornal.nucleo.Aproximacao
import io.github.victorchavespc.bornal.nucleo.Cartao
import io.github.victorchavespc.bornal.nucleo.Etiqueta
import io.github.victorchavespc.bornal.nucleo.Identidade
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.SinalDeSocorro
import io.github.victorchavespc.bornal.pessoas.EstadoDaBusca
import io.github.victorchavespc.bornal.pessoas.EstadoDaConversa
import io.github.victorchavespc.bornal.pessoas.EtiquetaNfc
import io.github.victorchavespc.bornal.pessoas.MedidaUwb
import io.github.victorchavespc.bornal.pessoas.RadioBluetooth.Situacao
import io.github.victorchavespc.bornal.pessoas.SinalOuvido
import io.github.victorchavespc.bornal.ui.*
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class PessoasTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)
    private val ana = Identidade.ler(SEGREDO_DE_PROVA)
    private val cartao get() = ana.cartao
    private val agora = System.currentTimeMillis()
    private val ponto = Ponto(-12.97111, -38.51083, 8, agora - 300_000)
    private fun pessoa(nome: String, situacao: Pessoa.Situacao = Pessoa.Situacao.ACEITA) = Pessoa(Identidade.nova().cartao.paraTexto(), nome, situacao)

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia, tela = tela)
        regra.onRoot().captureRoboImage("build/telas/g-$nome.png")
    }

    @Test fun conversasDesligada() {
        val pedidos = mutableListOf<String>()
        mostrar("conversas-desligada") { TelaConversas(DadosConversas(EstadoDaConversa(), Situacao.SEM_PERMISSAO, "Ana", emptyList()), AcoesConversas(ligar = { pedidos += "ligar" }, meuCodigo = { pedidos += "meu" }, lerCodigo = { pedidos += "ler" })) }
        // Quem escreveu o nome e tocou no botão terminou de escrever: o teclado não fica na frente da lista.
        val nome = regra.onNode(hasSetTextAction()); nome.performScrollTo().performClick(); nome.assertIsFocused()
        regra.onNodeWithText("Ligar a conversa").performScrollTo().performClick(); nome.assertIsNotFocused()
        regra.onNodeWithText("Meu código").performScrollTo().performClick(); regra.onNodeWithText("Ler código de alguém").performScrollTo().performClick()
        assertEquals(listOf("ligar", "meu", "ler"), pedidos)
        regra.onNodeWithText("Desligada: nada é enviado nem recebido.").performScrollTo().assertIsDisplayed()
    }

    @Test fun conversasLigadaComPedidos() {
        val pedidos = mutableListOf<String>()
        val pessoas = listOf(Guardado("a", pessoa("Bia").copy(naoLidas = 2), 0), Guardado("b", pessoa("Mãe").copy(daFamilia = true), 0), Guardado("c", pessoa("Caio", Pessoa.Situacao.PEDIU), 0), Guardado("d", pessoa("Chato", Pessoa.Situacao.BLOQUEADA), 0))
        mostrar("conversas-ligada", Aparencia.ESCURA) {
            TelaConversas(DadosConversas(EstadoDaConversa(true, 3, true), Situacao.PRONTO, "Ana", pessoas, "Bia: Água na praça", querAchar = "Bia"), AcoesConversas(aceitar = { pedidos += "aceitar $it" }, recusar = { pedidos += "recusar $it" }, abrir = { pedidos += "abrir $it" }, permitirBusca = { pedidos += "permitir" }))
        }
        regra.onNodeWithText("3 Bornais ao alcance").assertIsDisplayed(); regra.onNodeWithText("2 mensagens novas").performScrollTo().performClick()
        regra.onNodeWithText("Aceitar").performScrollTo().performClick(); regra.onNodeWithText("Permitir").performScrollTo().performClick(); regra.onNodeWithText("Chato").performScrollTo().performClick()
        assertEquals(listOf("abrir a", "aceitar c", "permitir", "abrir d"), pedidos)
    }

    @Test fun conversasSemRadioNemRedeAvisa() {
        var liberou = 0
        mostrar("conversas-sem-radio") { TelaConversas(DadosConversas(EstadoDaConversa(true), Situacao.SEM_PERMISSAO, "", emptyList(), androidAntigo = true), AcoesConversas(liberar = { liberou++ })) }
        regra.onNodeWithText("Liberar").performScrollTo().performClick(); assertEquals(1, liberou)
        regra.onNodeWithText("Também sem Wi-Fi agora: ninguém consegue alcançar este celular.").performScrollTo().assertIsDisplayed()
    }

    @Test fun conversaParticular() {
        val mandadas = mutableListOf<String>()
        val baloes = listOf(
            Balao("1", "Bia", "Você está bem?", null, agora - 86_400_000, false), Balao("2", "Bia", "Estou no abrigo da escola. Tem água e comida.", null, agora - 60_000, true, Mensagem.Estado.ENTREGUE),
            Balao("3", "Bia", "", ponto, agora - 50_000, false), Balao("4", "Bia", "Chego em uma hora", null, agora, true, Mensagem.Estado.GUARDADA),
        )
        mostrar("conversa") { TelaConversa(DadosConversa("Bia", baloes), AcoesConversa(mandar = { mandadas += it }, mandarPosicao = { mandadas += "posição" }, verNoMapa = { mandadas += "mapa ${it.id}" }, verPessoa = {})) }
        regra.onNodeWithContentDescription("Mandar").assertIsNotEnabled()
        regra.onNode(hasSetTextAction()).performTextInput(" Levo pilhas "); regra.onNodeWithContentDescription("Mandar").performClick()
        regra.onNodeWithContentDescription("Mandar").assertIsNotEnabled()
        regra.onNodeWithContentDescription("Mandar minha posição").performClick(); regra.onNodeWithText("Ver no mapa").performClick()
        assertEquals(listOf("Levo pilhas", "posição", "mapa 3"), mandadas)
        regra.onNodeWithText("Guardada: segue quando alguém passar perto", substring = true).assertIsDisplayed()
    }

    @Test fun salaDeixaBloquearEChamar() {
        val pedidos = mutableListOf<String>()
        val baloes = listOf(Balao("1", "Bia", "Água na praça até as 18h", null, agora, false, de = cartao), Balao("2", "Ana", "Obrigada", null, agora, true, de = cartao))
        mostrar("sala", Aparencia.VERMELHA) { TelaConversa(DadosConversa("Sala aberta", baloes, ligada = false, sala = true), AcoesConversa(bloquear = { pedidos += "bloquear ${it.id}" }, chamar = { pedidos += "chamar ${it.id}" }, apagar = { pedidos += "apagar ${it.id}" }, ligar = { pedidos += "ligar" })) }
        regra.onNodeWithContentDescription("Opções da mensagem de Bia").performClick(); regra.onNodeWithText("Bloquear").performClick()
        regra.onNodeWithContentDescription("Opções da mensagem de Bia").performClick(); regra.onNodeWithText("Conversar em particular").performClick()
        regra.onNodeWithContentDescription("Opções da sua mensagem").performClick(); regra.onAllNodesWithContentDescription("Bloquear").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        regra.onNodeWithText("Apagar deste celular").performClick(); regra.onNodeWithText("Ligar a conversa").performClick()
        assertEquals(listOf("bloquear 1", "chamar 1", "apagar 2", "ligar"), pedidos)
    }

    @Test fun umaPessoa() {
        val pedidos = mutableListOf<String>()
        mostrar("pessoa") { TelaPessoa(pessoa("Bia").copy(cartao = cartao.paraTexto(), ponto = ponto), AcoesPessoa(conferir = { pedidos += "conferir" }, darPosicao = { pedidos += "posição $it" }, bloquear = { pedidos += "bloquear" }, apagar = { pedidos += "apagar" }, encontrar = { pedidos += "encontrar" })) }
        regra.onNodeWithText(cartao.codigo).performScrollTo().assertIsDisplayed()
        regra.onNodeWithText("Encontrar esta pessoa").performScrollTo().performClick(); regra.onNodeWithText("Mandar minha posição sempre").performScrollTo().performClick(); regra.onNodeWithText("Os números são iguais").performScrollTo().performClick()
        // Bloquear e apagar perguntam antes.
        regra.onNodeWithText("Bloquear").performScrollTo().performClick(); regra.onNodeWithText("Cancelar").performClick()
        regra.onNodeWithText("Apagar contato e conversa").performScrollTo().performClick(); regra.onNodeWithText("Apagar").performClick()
        assertEquals(listOf("encontrar", "posição true", "conferir", "apagar"), pedidos)
    }

    /** O código da tela, fotografado, volta a ser o mesmo contato pelo mesmo leitor que a câmera usa. */
    @Test fun codigoDaTelaELidoPelaCamera() {
        mostrar("meu-codigo") { TelaMeuCodigo(cartao, "Ana Conceição da Silva 🌵", {}, {}) }
        val arquivo = File("build/telas/g-codigo.png")
        regra.onNodeWithContentDescription("Código QR do seu contato").captureRoboImage(arquivo.path)
        val figura = BitmapFactory.decodeFile(arquivo.path)
        // Como a câmera entrega: só o brilho, com sobra no fim de cada linha e sem ela na última.
        val passo = figura.width + 13
        val brilho = ByteArray(passo * figura.height - 13)
        for (y in 0 until figura.height) for (x in 0 until figura.width) brilho[y * passo + x] = figura.getPixel(x, y).let { Color(it).green * 255 }.toInt().toByte()
        assertEquals(cartao to "Ana Conceição da Silva 🌵", Cartao.lerQr(acharQr(brilho, passo, figura.width, figura.height)!!))
        assertNull(acharQr(ByteArray(640 * 480), 640, 640, 480))
    }

    @Test fun lerCodigoSemCameraAceitaColado() {
        val usados = mutableListOf<String>()
        mostrar("ler-codigo") { TelaLerCodigo(R.string.codigo_ruim, {}, { usados += it }, { usados += "liberar" }, null) }
        regra.onNodeWithText("Usar a câmera").performClick(); regra.onNodeWithText("Usar este código").assertIsNotEnabled()
        regra.onNode(hasSetTextAction()).performTextInput("BORNAL1:abc"); regra.onNodeWithText("Usar este código").performScrollTo().performClick()
        assertEquals(listOf("liberar", "BORNAL1:abc"), usados)
    }

    @Test fun lerCodigoComCamera() = mostrar("ler-codigo-camera", Aparencia.ESCURA) { TelaLerCodigo(null, {}, {}, {}) { Box(it.background(Color.Gray)) } }

    @Test fun encontrarPeloBluetooth() {
        mostrar("encontrar-bluetooth") { TelaEncontrar(DadosEncontrar("Bia", EstadoDaBusca.Achando("a", Aproximacao.Leitura(-62.0, Aproximacao.Distancia.PERTO, Aproximacao.Rumo.CHEGANDO), 9_000), true, 10_000), {}, {}, {}, {}) }
        regra.onNodeWithText("Perto").assertIsDisplayed(); regra.onNodeWithText("Você está chegando").assertIsDisplayed()
    }

    @Test fun encontrarPeloUwb() {
        mostrar("encontrar-uwb", Aparencia.ESCURA) { TelaEncontrar(DadosEncontrar("Bia", EstadoDaBusca.Achando("a", uwb = MedidaUwb(4.27, 38.0, 9_500), temUwb = true), true, 10_000), {}, {}, {}, {}) }
        regra.onNodeWithText("4,3\u00A0m").assertIsDisplayed(); regra.onNodeWithText("À direita").assertIsDisplayed()
    }

    @Test fun encontrarPerdeuOSinal() {
        mostrar("encontrar-sumiu") { TelaEncontrar(DadosEncontrar("Bia", EstadoDaBusca.Achando("a", Aproximacao.Leitura(-62.0, Aproximacao.Distancia.PERTO, Aproximacao.Rumo.IGUAL), 1_000), true, 60_000), {}, {}, {}, {}) }
        regra.onNodeWithText("Sinal perdido. Volte alguns passos.").assertIsDisplayed()
    }

    @Test fun socorroParado() {
        var pediu = 0
        mostrar("sinal-parado") { TelaSinal(DadosSinal(null, Situacao.PRONTO, emptyList(), 0), AcoesSinal(pedir = { pediu++ })) }
        regra.onNodeWithText("Pedir socorro por Bluetooth").performScrollTo().performClick(); assertEquals(1, pediu)
        regra.onNodeWithText("Se o telefone tiver sinal, ligue primeiro: 193 bombeiros, 192 SAMU, 190 polícia.").assertIsDisplayed()
    }

    @Test fun socorroPedindoEOuvindo() {
        val ido = mutableListOf<SinalDeSocorro>()
        val outro = SinalOuvido(SinalDeSocorro(5, 41, -12.9801, -38.4602, 15, 6), -80, 58_000, 1_000)
        mostrar("sinal-pedindo", Aparencia.ESCURA) {
            TelaSinal(DadosSinal(SinalDeSocorro(1, 63, -12.97, -38.51, 10), Situacao.PRONTO, listOf(outro to Aproximacao.Leitura(-80.0, Aproximacao.Distancia.LONGE, Aproximacao.Rumo.IGUAL)), 60_000, conversaLigada = true), AcoesSinal(ir = { ido += it }))
        }
        regra.onNodeWithText("Bateria: 63%").assertIsDisplayed(); regra.onNodeWithText("Ir até lá").performScrollTo().performClick(); assertEquals(5, ido.single().numero)
    }

    @Test fun etiqueta() {
        val pedidos = mutableListOf<EtiquetaNfc.Acao?>()
        val ficha = Ficha("Ana Souza", "01/02/1980", "O-", "dipirona", "losartana 50 mg", "hipertensão", "usa marca-passo", listOf(Contato("Bia", "71 90000-0000"), Contato("Caio")))
        val partes = partesDaEtiqueta(ficha, ApplicationProvider.getApplicationContext<android.app.Application>().resources)
        assertEquals(listOf("FICHA MÉDICA", "Ana Souza", "Alergias: dipirona", "Sangue: O-", "Avisar: Bia 71 90000-0000", "Remédios: losartana 50 mg", "Doenças: hipertensão", "Nascimento: 01/02/1980", "Avisar: Caio", "usa marca-passo"), partes)
        assertTrue(partesDaEtiqueta(Ficha(), ApplicationProvider.getApplicationContext<android.app.Application>().resources).isEmpty())
        mostrar("etiqueta") { TelaEtiqueta(DadosEtiqueta(listOf(Guardado("a", ficha, 0)), "a", partes, SituacaoDoNfc.PRONTO, resultado = EtiquetaNfc.Resultado.Gravada(Etiqueta.montar(partes, 80), false)), AcoesEtiqueta(agir = { pedidos += it })) }
        regra.onNodeWithText("Gravar").performScrollTo().performClick(); regra.onNodeWithText("Ler").performScrollTo().performClick(); regra.onNodeWithText("Limpar").performScrollTo().performClick()
        assertEquals(EtiquetaNfc.Acao.entries, pedidos)
    }

    @Test fun etiquetaEsperandoEncostar() {
        mostrar("etiqueta-encoste") { TelaEtiqueta(DadosEtiqueta(emptyList(), null, emptyList(), SituacaoDoNfc.PRONTO, EtiquetaNfc.Acao.LER, EtiquetaNfc.Resultado.Afastou), AcoesEtiqueta()) }
        regra.onNodeWithText("Encoste a etiqueta nas costas do celular para ler.").assertIsDisplayed(); regra.onNodeWithText("Preencha uma ficha médica primeiro.").assertIsDisplayed()
    }

    @Test fun textoDaEtiquetaVaiEVolta() {
        assertEquals("Sangue: O-\nação", EtiquetaNfc.textoDe(NdefRecord.createTextRecord("pt", "Sangue: O-\nação")))
        assertEquals("https://exemplo.org/a", EtiquetaNfc.textoDe(NdefRecord.createUri("https://exemplo.org/a")))
        assertNull(EtiquetaNfc.textoDe(NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, ByteArray(0), byteArrayOf(40, 1))))
    }

    @Test fun avisoSoAbreAsTelasDele() {
        assertTrue(Rota.temAviso(Rota.conversaCom(cartao.id))); assertTrue(Rota.temAviso(Ferramenta.SINAL_RADIO.rota))
        listOf("", "ajustes", "conversa", "conversa?id=../x", "conversa?id=${cartao.id}/x", "pessoa?id=${cartao.id}").forEach { assertFalse(it, Rota.temAviso(it)) }
    }

    private companion object { val SEGREDO_DE_PROVA = Identidade.nova().segredo }
}
