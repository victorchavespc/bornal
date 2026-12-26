package io.github.victorchavespc.bornal

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.biblioteca.AchadosNoLivro
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.ResultadoDeLivro
import io.github.victorchavespc.bornal.nucleo.RitmoRcp
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.Vitima
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.AcoesPassos
import io.github.victorchavespc.bornal.ui.AcoesRcp
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.EstadoPassos
import io.github.victorchavespc.bornal.ui.EstadoRcp
import io.github.victorchavespc.bornal.ui.TelaGuia
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaOpcoes
import io.github.victorchavespc.bornal.ui.TelaPassos
import io.github.victorchavespc.bornal.ui.TelaRcp
import io.github.victorchavespc.bornal.ui.TelaSocorro
import io.github.victorchavespc.bornal.ui.TelaTema
import io.github.victorchavespc.bornal.ui.comTelefoneInteiro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-450dpi")
class SocorroTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val guias by lazy { GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets) }
    private val rcp get() = guias.guia("parada-cardiaca")!!

    private fun mostrar(aparencia: Aparencia = Aparencia.ESCURA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/$nome.png")

    @Test fun triagem() {
        var escolhida = -1
        mostrar(Aparencia.AUTOMATICA) { TelaSocorro(guias.triagem, {}, {}, {}, {}) { escolhida = it } }
        fotografar("socorro")
        regra.onNodeWithText("Engasgou").performScrollTo().performClick()
        assertEquals("Engasgou", guias.triagem[escolhida].titulo)
    }

    @Test fun opcoesDePicada() {
        mostrar { TelaOpcoes(guias.triagem.first { it.titulo.startsWith("Picada") }, {}, {}) }
        fotografar("socorro-picada")
    }

    @Test fun passoAPassoAvancaELiga() {
        var destino = -1; var numero = ""
        mostrar { TelaPassos(rcp, EstadoPassos(1, voz = true, escuta = true), AcoesPassos(irPara = { destino = it }, ligar = { numero = it }, rcp = {})) }
        fotografar("passos")
        regra.onNodeWithText("Próximo").performClick()
        assertEquals(2, destino)
        regra.onNodeWithText("192 SAMU").performClick()
        assertEquals("192", numero)
    }

    /** Letra no máximo da One UI: o passo mais comprido rola, e os botões continuam na tela. */
    @Test fun passoComLetraEnorme() {
        val guia = guias.todos.filter { it.emergencia }.maxBy { g -> g.passos.maxOf { it.length } }
        val maior = guia.passos.indices.maxBy { guia.passos[it].length }
        mostrar(Aparencia.AUTOMATICA, fonte = 2f) { TelaPassos(guia, EstadoPassos(maior, voz = null, escuta = null), AcoesPassos()) }
        fotografar("passos-letra-enorme")
        regra.onNodeWithText("Anterior").assertIsDisplayed()
        regra.onNodeWithText("192 SAMU").assertIsDisplayed()
    }

    @Test fun rcpParada() {
        var comecou = false
        mostrar(Aparencia.AUTOMATICA) { TelaRcp(EstadoRcp(), AcoesRcp(comecar = { comecou = true })) }
        fotografar("rcp")
        regra.onNodeWithText("Começar o ritmo").performClick()
        assertTrue(comecou)
    }

    @Test fun rcpAndando() {
        mostrar { TelaRcp(EstadoRcp(Vitima.CRIANCA, true, RitmoRcp.Momento.Comprimir(17), 75), AcoesRcp()) }
        fotografar("rcp-andando")
    }

    /** Celular deitado no chão, ao lado da pessoa: o ritmo, o tempo e os botões aparecem inteiros, sem rolar. */
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun rcpComOCelularDeitado() {
        mostrar { TelaRcp(EstadoRcp(Vitima.ADULTO, false, RitmoRcp.Momento.Comprimir(17), 75), AcoesRcp()) }
        fotografar("rcp-deitada")
        val tela = regra.onRoot().fetchSemanticsNode().boundsInRoot
        for (texto in listOf("Adulto", "Tempo de RCP: 1:15", "192 SAMU", "Parar")) regra.onNodeWithText(texto).fetchSemanticsNode().run { assertTrue("$texto em $boundsInRoot", positionInRoot.y + size.height <= tela.bottom && boundsInRoot.height >= size.height - 1) }
    }

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun passoComOCelularDeitado() {
        var destino = -1
        mostrar { TelaPassos(rcp, EstadoPassos(1, voz = true, escuta = true), AcoesPassos(irPara = { destino = it }, rcp = {})) }
        fotografar("passo-deitado")
        regra.onNodeWithText(rcp.passos[1].comTelefoneInteiro()).fetchSemanticsNode().run { assertTrue("passo em $boundsInRoot, de ${size.height}", boundsInRoot.height >= size.height - 1) }
        regra.onNodeWithText("Próximo").assertIsDisplayed().performClick()
        assertEquals(2, destino)
    }

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun guiaComOCelularDeitado() {
        mostrar { TelaGuia(guias.guia("hemorragia")!!, false, {}, {}, {}, {}, {}) }
        fotografar("guia-deitado")
        regra.onNodeWithText("Seguir passo a passo").assertIsDisplayed()
    }

    @Test fun rcpHoraDeSoprarETrocar() {
        mostrar(Aparencia.SOL_FORTE) { TelaRcp(EstadoRcp(Vitima.BEBE, true, RitmoRcp.Momento.Respirar(2), 124), AcoesRcp()) }
        fotografar("rcp-sopro")
        regra.onNodeWithText("Troque com outra pessoa").performScrollTo().assertIsDisplayed()
    }

    @Test fun guiaInteiro() {
        mostrar { TelaGuia(guias.guia("hemorragia")!!, false, {}, {}, {}, {}, {}) }
        fotografar("guia")
        regra.onNodeWithText("Conteúdo ainda não revisado por profissional.").assertIsDisplayed()
        regra.onNodeWithText("Fontes").performScrollTo()
        fotografar("guia-fontes")
    }

    @Test fun guiaNaLuzVermelha() {
        mostrar(Aparencia.VERMELHA) { TelaGuia(guias.guia("sul-pelo-cruzeiro")!!, false, {}, {}, {}, {}, {}) }
        fotografar("guia-vermelha")
    }

    @Test fun tema() {
        mostrar(Aparencia.AUTOMATICA) { TelaTema(Tema.BRASIL, guias.doTema(Tema.BRASIL), {}, {}) }
        fotografar("tema")
    }

    @Test fun buscaMostraPrimeirosSocorrosAntes() {
        var aberto = ""
        mostrar { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias), AcoesInicio(abrirGuia = { aberto = it.id })) }
        regra.onNode(hasSetTextAction()).performTextInput("engasgo")
        fotografar("busca")
        regra.onNodeWithText(guias.guia("engasgo")!!.titulo).performClick()
        assertEquals("engasgo", aberto)
    }

    /** Quem digita logo depois de pôr um livro na pasta não precisa digitar de novo. */
    @Test fun livroQueChegaDuranteABuscaAparece() {
        val livro = Livro("biblioteca/prova.zim", "Livro de prova", "", 1)
        var dados by mutableStateOf(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias, oQueHa = 0))
        var naPasta = emptyList<AchadosNoLivro>()
        mostrar { TelaInicio(dados, AcoesInicio(procurarLivros = { naPasta })) }
        regra.onNode(hasSetTextAction()).performTextInput("cascav")
        regra.mainClock.advanceTimeBy(2_000)
        regra.onNodeWithText("cascavel").assertDoesNotExist()
        naPasta = listOf(AchadosNoLivro(livro, listOf(ResultadoDeLivro("C/cascavel", "cascavel"))))
        dados = dados.copy(oQueHa = 1)
        regra.mainClock.advanceTimeBy(2_000)
        regra.onNodeWithText("cascavel").assertExists()
    }
}
