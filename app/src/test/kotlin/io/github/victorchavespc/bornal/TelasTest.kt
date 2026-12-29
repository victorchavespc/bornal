package io.github.victorchavespc.bornal

import android.graphics.Insets
import android.view.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.atualizacao.Falha
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.Nota
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.Disco
import io.github.victorchavespc.bornal.pasta.EstadoCopia
import io.github.victorchavespc.bornal.ui.Aba
import io.github.victorchavespc.bornal.ui.Abas
import io.github.victorchavespc.bornal.ui.AcoesAjustes
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosAjustes
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.EstadoVelocidade
import io.github.victorchavespc.bornal.ui.ResumoPasta
import io.github.victorchavespc.bornal.ui.TelaAjustes
import io.github.victorchavespc.bornal.ui.TelaCopiar
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaNota
import io.github.victorchavespc.bornal.ui.TelaNotas
import io.github.victorchavespc.bornal.ui.TelaPreparar
import io.github.victorchavespc.bornal.ui.TelaVelocidade
import io.github.victorchavespc.bornal.ui.comTelefoneInteiro
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Desenha cada tela sem o app real por trás e guarda a imagem em build/telas. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class TelasTest {
    private companion object {
        val GUIAS by lazy { GuiasDoApp.ler(ApplicationProvider.getApplicationContext<android.content.Context>().assets) }
    }

    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val pasta = ResumoPasta(true, 5_400_000, mapOf(TipoItem.APP to 5_390_000L), 0)
    private val inicio = DadosInicio("0.1.0", pasta, EstadoAtualizacao.EmDia, GUIAS)
    private val ajustes = DadosAjustes("0.5.1", true, EstadoAtualizacao.EmDia, false, true, "24/12/2026 14:30", "/storage/emulated/0/Bornal", 5_400_000, true)

    private fun mostrar(nome: String, escuro: Boolean = true, fonte: Float = 1f, aparencia: Aparencia? = null, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia ?: if (escuro) Aparencia.ESCURA else Aparencia.AUTOMATICA, fonte, tela)
        regra.onRoot().captureRoboImage("build/telas/$nome.png")
    }

    @Test fun abas() = mostrar("abas", escuro = false) { Column { Abas(Aba.KIT) {}; Abas(Aba.FERRAMENTAS) {} } }

    /** Com o "zoom da tela" do Android no máximo, sobra ainda menos largura. */
    @Test @Config(qualifiers = "w320dp-h693dp-540dpi") fun abasComZoom() = mostrar("abas-zoom", escuro = false) { Abas(Aba.MAPA) {} }

    @Test fun prepararVazio() = mostrar("preparar", escuro = false) { TelaPreparar(false, false, {}, {}, {}) }

    /** Lá o pedido da pasta tem outro nome, e cada atualização pede um toque: o app diz as duas coisas antes. */
    @Test @Config(sdk = [29]) fun prepararNoAndroid10() {
        mostrar("preparar-android10", escuro = false) { TelaPreparar(false, false, {}, {}, {}) }
        regra.onNodeWithText("fotos, mídia e arquivos", substring = true).assertExists(); regra.onNodeWithText("confirma com um toque", substring = true).assertExists()
    }

    /** Sem como oferecer os blocos, o app ensina a pôr. */
    @Test @Config(sdk = [29]) fun ajustesNoAndroid10() {
        mostrar("ajustes-android10") { TelaAjustes(ajustes, AcoesAjustes(porBloco = null)) }
        regra.onNodeWithText("arraste os do Bornal", substring = true).assertExists(); regra.onNodeWithText("Pôr o bloco", substring = true).assertDoesNotExist()
        regra.onNodeWithText("você confirma com um toque", substring = true).assertExists()
    }

    @Test fun prepararMeioFeito() = mostrar("preparar-meio") { TelaPreparar(true, false, {}, {}, {}) }

    @Test fun inicioEmDia() = mostrar("inicio") { TelaInicio(inicio, AcoesInicio()) }

    /** Os guias que a pessoa guardou ficam logo antes da banca de assuntos. */
    @Test fun inicioComGuiasSalvos() {
        var aberto = ""
        val salvos = listOf("ferida-infectada", "tornar-potavel").map { GUIAS.guia(it)!! }
        vitrine.mostrar(Aparencia.ESCURA) { TelaInicio(inicio.copy(salvos = salvos), AcoesInicio(abrirGuia = { aberto = it.id })) }
        regra.onNodeWithText(salvos[1].titulo).performScrollTo().performClick()
        assertEquals("tornar-potavel", aberto)
        regra.onNodeWithText("Guias salvos").assertIsDisplayed()
        regra.onRoot().captureRoboImage("build/telas/inicio-salvos.png")
    }

    /** Ao rolar, a serra anda por trás dos mandacarus: o recorte deles na serra não pode aparecer fora do lugar. */
    @Test fun inicioRolado() {
        vitrine.mostrar(Aparencia.AUTOMATICA) { TelaInicio(inicio, AcoesInicio()) }
        regra.onAllNodes(hasScrollAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 230f) }
        regra.onRoot().captureRoboImage("build/telas/inicio-rolado.png")
    }

    /** Com o cartão vermelho por trás da hora e da bateria, o véu devolve a cor do fundo a elas. */
    @Test fun inicioRoladoDeixaLerAHora() {
        vitrine.mostrar(Aparencia.AUTOMATICA) { TelaInicio(inicio, AcoesInicio()) }
        val vista = (regra.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        regra.runOnUiThread { vista.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 110, 0, 0)).build()) }
        regra.onAllNodes(hasScrollAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 700f) }
        val arquivo = File("build/telas/inicio-com-hora.png")
        regra.onRoot().captureRoboImage(arquivo.path)
        val foto = ImageIO.read(arquivo)
        /** A maior diferença entre a cor daquela altura e a do fundo, de 0 a 255. */
        fun longeDoFundo(y: Int) = foto.getRGB(foto.width / 2, y).let { cor -> listOf(16, 8, 0).maxOf { abs((cor shr it and 255) - (0xF6F0E3 shr it and 255)) } }
        assertTrue("fundo atrás da hora", (0..70).all { longeDoFundo(it) <= 12 })
        assertTrue("o cartão precisa estar passando por ali", longeDoFundo(195) > 40)
    }

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun inicioDeitado() = mostrar("inicio-deitado", escuro = false) { TelaInicio(inicio, AcoesInicio()) }

    @Test fun inicioClaroComTudo() = mostrar("inicio-claro", escuro = false) {
        TelaInicio(inicio.copy(novidades = listOf("Primeira novidade.", "Segunda novidade."), haCopia = true, senhaErrada = true, atualizacao = EstadoAtualizacao.Pronta("0.2.0")), AcoesInicio())
    }

    /** Lista comprida não empurra o Início para baixo: abre com três, e o resto só se a pessoa pedir. */
    @Test fun novidadesMuitas() {
        val novidades = File("../novidades.txt").readLines().filter(String::isNotBlank).ifEmpty { listOf("") }.let { reais -> List(12) { reais[it % reais.size] + " $it" } }
        var fechou = false
        mostrar("inicio-novidades", escuro = false) { TelaInicio(inicio.copy(novidades = novidades), AcoesInicio(fecharNovidades = { fechou = true })) }
        regra.onNodeWithText(novidades[2]).assertExists(); regra.onNodeWithText(novidades[3]).assertDoesNotExist()
        regra.onNodeWithText("Ver mais 9").performScrollTo().performClick()
        regra.onNodeWithText(novidades.last()).assertExists(); regra.onNodeWithText("Ver mais", substring = true).assertDoesNotExist()
        regra.onNodeWithText("Fechar").performScrollTo().performClick(); assertTrue(fechou)
    }

    @Test fun inicioSemPastaEComFalha() = mostrar("inicio-falha") {
        TelaInicio(inicio.copy(pasta = pasta.copy(unica = false), atualizacao = EstadoAtualizacao.Falhou(Falha.BLOQUEADA)), AcoesInicio())
    }

    @Test fun inicioLetraGrande() = mostrar("inicio-letra-grande", fonte = 1.8f) { TelaInicio(inicio.copy(atualizacao = EstadoAtualizacao.Pronta("0.2.0")), AcoesInicio()) }

    @Test fun notas() = mostrar("notas") {
        TelaNotas(listOf(Guardado("1", Nota("Ponto de encontro: praça da matriz"), 1_798_000_000_000), Guardado("2", Nota("Água: 3 galões na despensa"), 1_797_000_000_000)), {}, {})
    }

    @Test fun ajustesInteiro() = mostrar("ajustes") { TelaAjustes(ajustes, AcoesAjustes()) }

    @Test fun ajustesFim() {
        vitrine.mostrar { TelaAjustes(ajustes, AcoesAjustes()) }
        regra.onNodeWithText("Remover tudo").performScrollTo()
        regra.onRoot().captureRoboImage("build/telas/ajustes-fim.png")
    }

    @Test fun copiarComDisco() = mostrar("copiar") { TelaCopiar(listOf(Disco("Pendrive", "/x", 64_000_000_000)), EstadoCopia.DiscoFat32, {}, {}, {}, {}) }

    @Test fun velocidade() = mostrar("velocidade") { TelaVelocidade(EstadoVelocidade.Parado, {}, {}, {}) }

    /** O resultado de verdade é comprido: mandar e medir de novo continuam à vista, sem rolar. */
    @Test fun velocidadeMedida() {
        val medida = listOf(
            "Bornal 0.2.2, samsung SM-S948B, Android 17", "Pasta única ativa", "IA (MB/s): pasta 1800, área interna 1900 (95%)", "Busca (leituras de 4 KB/s): pasta 21000, área interna 22000 (95%)",
            "Mapa (leituras de 64 KB/s): pasta 9000, área interna 9400 (96%)", "Leitura direta do armazenamento", "Abriu em 780 ms", "Tela a 120 Hz: 12.300 quadros, 0,4% atrasados, o pior com 21 ms",
            "Mapa: 5 de 62 ao abrir, o pior com 21 ms; 3 de 840 depois, o pior com 12 ms", "Kit: 4 de 60 ao abrir, o pior com 18 ms; 2 de 900 depois, o pior com 14 ms",
            "Biblioteca: 3 de 61 ao abrir, o pior com 19 ms; 0 de 700 depois, o pior com 9 ms", "Bateria: 35 mAh em 22 minutos",
        ).joinToString("\n")
        var enviado = ""; var medidas = 0
        mostrar("velocidade-medida") { TelaVelocidade(EstadoVelocidade.Pronto(medida), {}, { medidas++ }, { enviado = it }) }
        regra.onNodeWithText("Enviar resultado").assertIsDisplayed().performClick()
        regra.onNodeWithText("Medir de novo").assertIsDisplayed().performClick()
        assertEquals(medida to 1, enviado to medidas)
    }

    @Test fun salvarNotaEntregaOTexto() {
        var salvo = ""
        vitrine.mostrar { TelaNota("", true, {}, { salvo = it }, {}) }
        regra.onNode(hasSetTextAction()).performTextInput("teste")
        regra.onNodeWithText("Salvar").performClick()
        assertEquals("teste", salvo)
    }

    @Test fun telefoneNaoSeParteNoFimDaLinha() {
        assertEquals("Ligue 192 ou 0800\u00A0722\u00A06001 agora", "Ligue 192 ou 0800 722 6001 agora".comTelefoneInteiro())
        assertEquals("(75)\u00A03251-0000 / 3251-0001", "(75) 3251-0000 / 3251-0001".comTelefoneInteiro())
        assertEquals("Beba 800 ml por hora", "Beba 800 ml por hora".comTelefoneInteiro())
    }

    @Test fun removerTudoSoDepoisDeConfirmar() {
        var removeu = false
        vitrine.mostrar { TelaAjustes(ajustes, AcoesAjustes(removerTudo = { removeu = true })) }
        regra.onNodeWithText("Remover tudo").performScrollTo().performClick()
        assertEquals(false, removeu)
        regra.onNodeWithText("Apagar tudo").performClick()
        assertTrue(removeu)
    }
}
