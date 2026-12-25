package io.github.victorchavespc.bornal

import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.BotaoCheio
import io.github.victorchavespc.bornal.ui.CapaQueCresce
import io.github.victorchavespc.bornal.ui.CartaoDeOrigem
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.LocalCartaoDeOrigem
import io.github.victorchavespc.bornal.ui.LocalPassagemDaCapa
import io.github.victorchavespc.bornal.ui.Palco
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.ROTA_DO_TEMA
import io.github.victorchavespc.bornal.ui.Rota
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Anda pelas passagens entre telas quadro a quadro, com o relógio parado. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-160dpi")
class PassagensTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    /** Quanto da passagem já andou: 0 é o cartão, 1 é a capa no lugar. */
    private var parte: State<Float>? = null
    private lateinit var voltar: OnBackPressedDispatcher

    private fun mostrar() {
        val guias = GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets)
        vitrine.mostrar(Aparencia.ESCURA) {
            val navegacao = rememberNavController()
            voltar = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            CompositionLocalProvider(LocalCartaoDeOrigem provides remember { CartaoDeOrigem() }) {
                Palco(navegacao, Rota.INICIO) {
                    composable(Rota.INICIO) { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias), AcoesInicio(abrirTema = { navegacao.navigate("${Rota.TEMA}/${it.pasta}") })) }
                    composable(ROTA_DO_TEMA) {
                        CapaQueCresce(Tema.AGUA, navegacao) {
                            LocalPassagemDaCapa.current?.let { parte = it.parte }
                            TelaTema(Tema.AGUA, guias.doTema(Tema.AGUA), { navegacao.popBackStack() }) { navegacao.navigate(Rota.GUIA) }
                        }
                    }
                    composable(Rota.GUIA) { BotaoCheio("Volte ao assunto") { navegacao.popBackStack() } }
                }
            }
        }
    }

    /** O cartão do assunto cresce até virar a capa e, na volta, encolhe até ele: em nenhum quadro o papel some ou fica desbotado. */
    @Test fun capaCresceDoCartaoEVolta() {
        mostrar()
        val papel = Papel.RIO.cores(Paleta.ESCURA).papel.toArgb()
        val antes = quantos("inicio", papel)
        regra.mainClock.autoAdvance = false
        regra.onNode(hasText("Água") and hasText("guias", substring = true)).performClick()
        val ida = quadros("ida", papel)
        regra.mainClock.autoAdvance = true
        val capa = quantos("capa", papel)
        regra.mainClock.autoAdvance = false
        regra.onNodeWithContentDescription("Voltar").performClick()
        val volta = quadros("volta", papel)
        regra.mainClock.autoAdvance = true
        val depois = quantos("depois", papel)
        assertTrue("o cartão não voltou ao lugar: $antes e $depois", antes > 0 && antes == depois)
        val piso = minOf(antes, capa) * 0.8
        assertTrue("o papel piscou na ida: $ida", ida.all { it > piso })
        assertTrue("o papel piscou na volta: $volta", volta.all { it > piso })
    }

    /** Do assunto para um guia, e de volta, a capa anda com a tela dela, sem ir ao cartão nem nascer dele outra vez. */
    @Test fun capaFicaNoLugarQuandoOCaminhoEOutro() {
        mostrar()
        regra.onNode(hasText("Água") and hasText("guias", substring = true)).performClick()
        regra.waitForIdle()
        regra.mainClock.autoAdvance = false
        fun partes() = (0..26).map { regra.mainClock.advanceTimeByFrame(); parte!!.value }.toSet()
        regra.onNodeWithText("Achar água no mato").performClick()
        assertEquals("indo para o guia", setOf(1f), partes())
        regra.onNodeWithText("Volte ao assunto").performClick()
        assertEquals("voltando do guia", setOf(1f), partes())
        regra.onNodeWithContentDescription("Voltar").performClick()
        assertEquals("voltando ao Início", 0f, partes().last(), 0f)
    }

    /** No gesto de voltar, a capa acompanha o dedo até o cartão; desistindo, ela volta ao lugar. */
    @Test fun capaAcompanhaODedo() {
        mostrar()
        regra.onNode(hasText("Água") and hasText("guias", substring = true)).performClick()
        regra.waitForIdle()
        fun dedo(quanto: Float): Float {
            regra.runOnUiThread { voltar.dispatchOnBackProgressed(BackEventCompat(300f, 400f, quanto, BackEventCompat.EDGE_LEFT)) }
            regra.waitForIdle()
            return parte!!.value
        }
        regra.runOnUiThread { voltar.dispatchOnBackStarted(BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        val pouco = dedo(0.1f); val meio = dedo(0.4f)
        regra.onRoot().captureRoboImage("build/telas/passagem/dedo.png")
        assertTrue("a capa anda com o dedo: $pouco e $meio", pouco < 1f && meio < pouco && meio > 0f)
        assertEquals("e volta com ele", pouco, dedo(0.1f), 0.01f)
        regra.runOnUiThread { voltar.dispatchOnBackCancelled() }
        regra.waitForIdle()
        assertEquals("desistiu", 1f, parte!!.value, 0f)
        regra.onNodeWithText("Achar água no mato").assertIsDisplayed()
        regra.runOnUiThread { voltar.dispatchOnBackStarted(BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        dedo(0.4f)
        regra.runOnUiThread { voltar.onBackPressed() }
        regra.waitForIdle()
        assertEquals("chegou ao cartão", 0f, parte!!.value, 0f)
        regra.onNodeWithText("SOCORRO").assertIsDisplayed()
    }

    private fun quadros(nome: String, cor: Int): List<Int> = (0..26).map { quadro -> regra.mainClock.advanceTimeByFrame(); quantos("$nome-%02d".format(quadro), cor) }

    /** Quantos pontos da tela têm exatamente esta cor. */
    private fun quantos(nome: String, cor: Int): Int {
        val arquivo = "build/telas/passagem/$nome.png"
        regra.onRoot().captureRoboImage(arquivo)
        val foto = BitmapFactory.decodeFile(arquivo)
        val pontos = IntArray(foto.width * foto.height)
        foto.getPixels(pontos, 0, foto.width, 0, 0, foto.width, foto.height)
        return pontos.count { it == cor }
    }
}
