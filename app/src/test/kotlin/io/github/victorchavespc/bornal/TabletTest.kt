package io.github.victorchavespc.bornal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Livro
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.nucleo.Vitima
import io.github.victorchavespc.bornal.ui.Aba
import io.github.victorchavespc.bornal.ui.AcoesAjustes
import io.github.victorchavespc.bornal.ui.AcoesBiblioteca
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.AcoesMapa
import io.github.victorchavespc.bornal.ui.AcoesPassos
import io.github.victorchavespc.bornal.ui.AcoesRcp
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosAjustes
import io.github.victorchavespc.bornal.ui.DadosBiblioteca
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.DadosMapa
import io.github.victorchavespc.bornal.ui.ESPACO_DO_TRILHO
import io.github.victorchavespc.bornal.ui.EstadoPassos
import io.github.victorchavespc.bornal.ui.EstadoRcp
import io.github.victorchavespc.bornal.ui.ListaAoLado
import io.github.victorchavespc.bornal.ui.LocalEspacoDoTrilho
import io.github.victorchavespc.bornal.ui.ResumoPasta
import io.github.victorchavespc.bornal.ui.TelaAjustes
import io.github.victorchavespc.bornal.ui.TelaBiblioteca
import io.github.victorchavespc.bornal.ui.TelaFerramentas
import io.github.victorchavespc.bornal.ui.TelaGuia
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaMapa
import io.github.victorchavespc.bornal.ui.TelaPassos
import io.github.victorchavespc.bornal.ui.TelaRcp
import io.github.victorchavespc.bornal.ui.TelaSocorro
import io.github.victorchavespc.bornal.ui.TelaTema
import io.github.victorchavespc.bornal.ui.Trilho
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tablet de 11 polegadas, deitado e em pé, e celular dobrável aberto: a largura que sobra vira segunda coluna, lista ao lado e mais folhetos por linha. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = DEITADO)
class TabletTest {
    private companion object {
        val GUIAS by lazy { GuiasDoApp.ler(ApplicationProvider.getApplicationContext<android.content.Context>().assets) }
    }

    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val inicio = DadosInicio("0.1.0", ResumoPasta(true, 5_400_000, mapOf(TipoItem.APP to 5_390_000L), 0), EstadoAtualizacao.EmDia, GUIAS)
    private val livros = listOf("Medicina, da Wikipédia", "Wikipédia", "Guia de viagem, do Wikivoyage").mapIndexed { i, nome -> Livro("biblioteca/$i.zim", nome, "2026-05", 294_000_000L * (i + 1), "wiki/$i") }
    private val hospital = LugarNoMapa("Hospital Regional de Exemplo", TipoDeLugar.HOSPITAL, Lugar(-12.5350, -40.2990), "Itaberaba", "Rua do Exemplo, 100, Centro", "(75) 0000-0000")

    private fun mostrar(nome: String, aparencia: Aparencia = Aparencia.AUTOMATICA, tela: @Composable () -> Unit) {
        vitrine.mostrar(aparencia, 1f, tela); regra.onRoot().captureRoboImage("build/telas/tab-$nome.png")
    }

    /** Como no app: a tela da aba por baixo e o trilho por cima, à esquerda. */
    private fun aba(nome: String, aba: Aba, aparencia: Aparencia = Aparencia.AUTOMATICA, aoEscolher: (Aba) -> Unit = {}, tela: @Composable () -> Unit) = mostrar(nome, aparencia) {
        Box { CompositionLocalProvider(LocalEspacoDoTrilho provides ESPACO_DO_TRILHO, content = tela); Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) { Trilho(aba, aoEscolher) } }
    }

    private fun lugar(texto: String) = regra.onAllNodes(hasText(texto)).onFirst().fetchSemanticsNode().boundsInRoot
    private fun largura() = regra.onRoot().fetchSemanticsNode().boundsInRoot.width

    @Test fun inicioTemDuasColunas() {
        var foiPara: Aba? = null
        aba("inicio", Aba.KIT, Aparencia.ESCURA, { foiPara = it }) { TelaInicio(inicio, AcoesInicio()) }
        assertTrue("os guias não estão ao lado de SOCORRO", lugar("Guias").left > lugar("SOCORRO").right && lugar("Primeiros socorros").top < largura() / 3)
        regra.onNodeWithText("Mapa").performClick(); assertEquals(Aba.MAPA, foiPara)
        regra.onNodeWithText("Kit").assertIsSelected()
    }

    /** O que a busca acha sai ao lado do campo, que não se mexe. */
    @Test fun buscaRespondeAoLado() {
        aba("busca", Aba.KIT) { TelaInicio(inicio, AcoesInicio()) }
        regra.onNode(hasSetTextAction()).performTextInput("queimadura"); regra.waitForIdle()
        assertTrue(lugar("Queimadura").left > regra.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.right)
    }

    @Test @Config(qualifiers = EM_PE) fun inicioEmPe() = aba("inicio-em-pe", Aba.KIT) { TelaInicio(inicio, AcoesInicio()) }
    @Test @Config(qualifiers = DOBRAVEL) fun inicioNoDobravel() = aba("inicio-dobravel", Aba.KIT, Aparencia.ESCURA) { TelaInicio(inicio, AcoesInicio()) }
    @Test fun ferramentas() { aba("ferramentas", Aba.FERRAMENTAS) { TelaFerramentas {} }; assertEquals("quatro por linha", 1, listOf("RCP", "Hospital mais perto").map { lugar(it).center.y.toInt() / 20 }.toSet().size) }
    @Test @Config(qualifiers = EM_PE) fun ferramentasEmPe() = aba("ferramentas-em-pe", Aba.FERRAMENTAS, Aparencia.ESCURA) { TelaFerramentas {} }
    @Test fun biblioteca() = aba("biblioteca", Aba.BIBLIOTECA) { TelaBiblioteca(DadosBiblioteca(livros, listOf(Baixa(Pacote("nos", "Nós e amarrações", TipoItem.BIBLIOTECA, "2026-05", "", 90_000_000, "biblioteca/nos.zim"), Situacao.BAIXANDO, 40_000_000)), true), AcoesBiblioteca()) }
    @Test fun ajustes() = mostrar("ajustes") { TelaAjustes(DadosAjustes("0.5.1", true, EstadoAtualizacao.EmDia, false, true, null, "/storage/emulated/0/Bornal", 5_400_000, true), AcoesAjustes(porBloco = {})) }
    @Test fun rcp() = mostrar("rcp", Aparencia.ESCURA) { TelaRcp(EstadoRcp(Vitima.ADULTO, false, null, 0), AcoesRcp()) }

    @Test fun socorroMostraTudoDeUmaVez() {
        mostrar("socorro") { TelaSocorro(GUIAS.triagem, {}, {}, {}, {}, {}) {} }
        assertTrue(lugar("RCP: não respira").left > lugar("192").right)
    }

    @Test fun passos() = mostrar("passos", Aparencia.ESCURA) { TelaPassos(GUIAS.guia("hemorragia")!!, EstadoPassos(1, true, false), AcoesPassos()) }

    /** Tocar noutro guia troca só a direita, e a lista diz qual está aberto. */
    @Test fun listaFicaAoLadoDoGuia() {
        val doTema = GUIAS.doTema(Tema.PRIMEIROS_SOCORROS)
        var aberto by mutableStateOf(doTema.first())
        mostrar("tema") { ListaAoLado({ TelaTema(Tema.PRIMEIROS_SOCORROS, doTema, {}, aberto.id) { aberto = it } }) { UmGuia(aberto, aoVoltar = null) } }
        regra.onNodeWithText(doTema[1].titulo).performClick(); regra.waitForIdle()
        assertEquals(doTema[1].id, aberto.id)
        regra.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).assertIsDisplayed()
        assertEquals("o título na lista e no guia", 2, regra.onAllNodes(hasText(doTema[1].titulo)).fetchSemanticsNodes().size)
    }

    /** O que não fazer aparece ao lado dos passos, sem rolar. */
    @Test fun guiaPoeOProibidoAoLado() {
        val guia = GUIAS.guia("queimadura")!!
        mostrar("guia", Aparencia.ESCURA) { UmGuia(guia, {}) }
        regra.onNodeWithText(guia.secoes.first { it.titulo.startsWith("Não") }.titulo).assertIsDisplayed()
    }

    @Test @Config(qualifiers = EM_PE) fun guiaEmPe() = mostrar("guia-em-pe") { UmGuia(GUIAS.guia("queimadura")!!, {}) }

    @Composable private fun UmGuia(guia: Guia, aoVoltar: (() -> Unit)?) = TelaGuia(guia, false, aoVoltar, {}, {}, {}, {}, veja = GUIAS.ligados(guia), salvo = false)

    private fun mapa(nome: String, dados: DadosMapa) = aba(nome, Aba.MAPA) { TelaMapa(dados, AcoesMapa()) { Box(it.background(Color(0xFFE3EAD2))) } }

    /** O cartão do lugar e a busca ficam num painel à esquerda, e o mapa, livre do alto ao pé. */
    @Test fun mapaComPainel() { mapa("mapa", DadosMapa(escolhido = hospital, posicao = Lugar(-12.52, -40.30))); assertTrue(lugar(hospital.nome).right < largura() * 0.45f) }
    @Test fun buscaDoMapaDeixaOMapaAVista() { mapa("mapa-busca", DadosMapa(consulta = "hospital", achados = listOf(hospital))); assertTrue(lugar(hospital.nome).right < largura() * 0.45f) }
    @Test @Config(qualifiers = EM_PE) fun mapaEmPe() = mapa("mapa-em-pe", DadosMapa(escolhido = hospital))
}

private const val DEITADO = "pt-rBR-w1280dp-h800dp-land-160dpi"
private const val EM_PE = "pt-rBR-w800dp-h1280dp-port-160dpi"
private const val DOBRAVEL = "pt-rBR-w690dp-h780dp-port-160dpi"
