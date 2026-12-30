package io.github.victorchavespc.bornal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.nucleo.PacoteDePlantas
import io.github.victorchavespc.bornal.nucleo.Parecida
import io.github.victorchavespc.bornal.nucleo.Planta
import io.github.victorchavespc.bornal.nucleo.PlantaVista
import io.github.victorchavespc.bornal.nucleo.Quadro
import io.github.victorchavespc.bornal.nucleo.Veneno
import io.github.victorchavespc.bornal.ui.AcoesPlanta
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosPlanta
import io.github.victorchavespc.bornal.ui.PacoteNaTela
import io.github.victorchavespc.bornal.ui.TelaPlanta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h1300dp-450dpi")
class PlantaTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private fun mostrar(aparencia: Aparencia = Aparencia.AUTOMATICA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)
    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/p-$nome.png")
    private fun conta(texto: String) = regra.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().size
    private fun aparece(texto: String) = assertTrue("Falta: $texto", conta(texto) > 0)
    private fun naoAparece(texto: String) = assertEquals("Sobra: $texto", 0, conta(texto))

    private fun pacote(guardado: Boolean = true, cabe: Boolean = true) = PacoteNaTela(PacoteDePlantas.ATUAL, guardado, null, cabe, false)
    private val folha = Bitmap.createBitmap(900, 700, Bitmap.Config.ARGB_8888).also { imagem ->
        Canvas(imagem).apply { drawColor(0xFF6B8F4E.toInt()); drawOval(250f, 120f, 650f, 580f, Paint().apply { color = 0xFF2F5A2B.toInt() }); drawLine(450f, 120f, 450f, 690f, Paint().apply { color = 0xFFC9D8A8.toInt(); strokeWidth = 14f }) }
    }.asImageBitmap()

    private val espirradeira = Planta("Nerium oleander", "Apocynaceae", listOf("espirradeira", "oleandro"), Veneno(3, "a planta toda", "vômito, diarreia e coração fora do ritmo", "cit"))
    private val mandioca = Planta("Manihot esculenta", "Euphorbiaceae", listOf("mandioca", "aipim", "macaxeira", "mandioca-brava"), Veneno(3, "folha e raiz crua", "falta de ar e convulsão", "cit"))
    private val goiaba = Planta("Psidium guajava", "Myrtaceae", listOf("goiabeira", "goiaba"), null)
    private val sem = Planta("Myrcia splendens", "Myrtaceae", emptyList(), null)

    private fun planta(vararg quais: Parecida, familia: Pair<String, Float>? = null, parente: Planta? = null) =
        PlantaVista(PlantaVista.OQue.PLANTA, quais.toList(), null, familia, quais.filter { it.planta.veneno != null }, parente)

    @Test fun semPacoteOfereceOTamanhoCerto() {
        var baixou = 0
        mostrar { TelaPlanta(DadosPlanta(pacote(guardado = false), false), AcoesPlanta(baixar = { baixou++ })) }
        fotografar("oferta")
        aparece("Baixe o reconhecedor"); naoAparece("Tirar uma foto"); naoAparece("Entendi")
        regra.onNodeWithText("Baixar", substring = true).performClick(); assertEquals(1, baixou)
    }

    @Test fun semEspacoNaoDeixaBaixar() {
        mostrar { TelaPlanta(DadosPlanta(pacote(guardado = false, cabe = false), false), AcoesPlanta()) }
        naoAparece("Tirar uma foto"); assertEquals(0, regra.onAllNodesWithText("Baixar", substring = false).fetchSemanticsNodes().size)
        fotografar("sem-espaco")
    }

    @Test fun primeiroDizOQueElaErra() {
        var aceitou = false
        mostrar { TelaPlanta(DadosPlanta(pacote(), false), AcoesPlanta(aceitar = { aceitou = true })) }
        fotografar("aceite")
        aparece("Nunca coma"); aparece("passou sem ele"); aparece("Cogumelo ele não reconhece"); naoAparece("Tirar uma foto")
        regra.onNodeWithText("Entendi").performScrollTo().performClick(); assertTrue(aceitou)
    }

    @Test fun comecoComLembreteDoRisco() {
        val feito = mutableListOf<String>()
        mostrar { TelaPlanta(DadosPlanta(pacote(), true), AcoesPlanta(tirar = { feito += "tirar" }, escolher = { feito += "escolher" }, apagar = { feito += "apagar" })) }
        fotografar("comeco")
        aparece("Foto engana"); aparece("39 mil espécies")
        regra.onNodeWithText("Tirar uma foto").performClick(); regra.onNodeWithText("Escolher uma foto").performClick()
        regra.onNodeWithText("Apagar o reconhecedor", substring = true).performScrollTo().performClick()
        regra.onNodeWithText("Apagar").performClick()
        assertEquals(listOf("tirar", "escolher", "apagar"), feito)
    }

    @Test fun enquadraComODedoEComOLeitorDeTela() {
        var quadro by mutableStateOf(Quadro.doMeio(folha.width, folha.height)); var viu = false
        mostrar(Aparencia.ESCURA) { TelaPlanta(DadosPlanta(pacote(), true, folha, quadro), AcoesPlanta(mudarQuadro = { quadro = it }, ver = { viu = true })) }
        fotografar("enquadrar")
        val antes = quadro.x
        regra.onNodeWithContentDescription("A parte da foto", substring = true).performTouchInput { swipeLeft() }
        regra.waitForIdle(); assertTrue("Arrastar para a esquerda mostra a direita", quadro.x > antes)
        val acoes = regra.onNodeWithContentDescription("A parte da foto", substring = true).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Mostrar mais à esquerda", "Mostrar mais à direita", "Mostrar mais acima", "Mostrar mais abaixo"), acoes.map { it.label })
        val depois = quadro.x; regra.runOnIdle { acoes.first().action() }; regra.waitForIdle(); assertTrue(quadro.x < depois)
        regra.onNodeWithText("Ver que planta é").performClick(); assertTrue(viu)
    }

    @Test fun venenosaVemAntesDoNomeELigaParaOTelefone() {
        val feito = mutableListOf<String>()
        val vista = planta(Parecida(espirradeira, 0.94f), Parecida(goiaba, 0.02f))
        mostrar { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha), vista = vista), AcoesPlanta(ligar = { feito += it }, abrirGuia = { feito += it })) }
        fotografar("venenosa")
        aparece("É venenosa"); aparece("Quase certo que é"); aparece("Nerium oleander, família Apocynaceae"); aparece("Também chamada de oleandro"); aparece("Centro de Informação Toxicológica")
        naoAparece("Não está na lista")
        regra.onNodeWithText("Disque-Intoxicação 0800\u00A0722\u00A06001").performScrollTo().performClick()
        regra.onNodeWithText("O que fazer no envenenamento").performScrollTo().performClick()
        regra.onNodeWithText("Comer planta do mato: o que saber antes").performScrollTo().performClick()
        assertEquals(listOf("0800 722 6001", "intoxicacao", "coleta"), feito)
    }

    @Test fun naDuvidaAvisaQuePodeSer() {
        val vista = planta(Parecida(goiaba, 0.5f), Parecida(mandioca, 0.3f), Parecida(espirradeira, 0.1f))
        mostrar(Aparencia.ESCURA) { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha, folha), vista = vista), AcoesPlanta()) }
        fotografar("duvida")
        aparece("Pode ser venenosa"); aparece("Mandioca: pode matar."); aparece("Espirradeira: pode matar."); aparece("Não dá para dizer qual é"); aparece("As mais parecidas"); aparece("50%")
        naoAparece("Não está na lista"); naoAparece("Quase certo")
    }

    @Test fun semVenenoNaListaNaoViraSegura() {
        val vista = planta(Parecida(goiaba, 0.8f), Parecida(sem, 0.1f))
        var outra = false
        mostrar { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha), vista = vista), AcoesPlanta(outra = { outra = true })) }
        fotografar("sem-veneno")
        aparece("Parece ser"); aparece("Isso não quer dizer que seja segura"); naoAparece("Disque-Intoxicação"); aparece("Myrcia splendens"); aparece("Família Myrtaceae")
        regra.onNodeWithText("Mais uma foto dela").performClick(); aparece("Outra foto da mesma planta"); aparece("Tirar uma foto")
    }

    @Test fun parenteDeVenenosaAvisaEAFamiliaSaiPeloNome() {
        val vista = planta(Parecida(sem, 0.5f), Parecida(goiaba, 0.4f), familia = "Myrtaceae" to 0.9f, parente = espirradeira)
        mostrar(Aparencia.SOL_FORTE) { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha), vista = vista), AcoesPlanta()) }
        fotografar("parente")
        aparece("É da família Myrtaceae"); aparece("Tem parente venenosa"); aparece("Espirradeira é do mesmo grupo"); naoAparece("Não está na lista")
    }

    @Test fun cogumeloEBichoNaoRecebemNome() {
        var vista by mutableStateOf(PlantaVista(PlantaVista.OQue.COGUMELO, emptyList(), null, null, emptyList(), null))
        mostrar { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha), vista = vista), AcoesPlanta()) }
        fotografar("cogumelo")
        aparece("Isto parece um cogumelo"); aparece("Disque-Intoxicação"); naoAparece("As mais parecidas")
        vista = PlantaVista(PlantaVista.OQue.BICHO, emptyList(), null, null, emptyList(), null); regra.waitForIdle(); aparece("Isto parece um bicho")
        vista = PlantaVista(PlantaVista.OQue.OUTRA_COISA, emptyList(), null, null, emptyList(), null); regra.waitForIdle(); aparece("Não vejo uma planta")
    }

    @Test fun comLetraGrandeNadaSeCorta() {
        val vista = planta(Parecida(mandioca, 0.75f), Parecida(espirradeira, 0.1f))
        mostrar(fonte = 2f) { TelaPlanta(DadosPlanta(pacote(), true, fotos = listOf(folha), vista = vista), AcoesPlanta()) }
        fotografar("letra-grande")
        aparece("Pode ser venenosa"); aparece("Mandioca")
    }
}
