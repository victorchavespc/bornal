package io.github.victorchavespc.bornal

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.guias.GuiasDoApp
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
import io.github.victorchavespc.bornal.ui.TemaBornal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w412dp-h891dp-420dpi")
class SocorroTelasTest {
    @get:Rule val regra = createComposeRule()

    private val guias by lazy { GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets) }
    private val rcp get() = guias.guia("parada-cardiaca")!!

    private fun mostrar(aparencia: Aparencia = Aparencia.ESCURA, fonte: Float = 1f, tela: @Composable () -> Unit) = regra.setContent {
        val densidade = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(densidade.density, fonte)) { TemaBornal(aparencia, tela) }
    }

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
}
