package io.github.victorchavespc.bornal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.atualizacao.EstadoAtualizacao
import io.github.victorchavespc.bornal.guias.GuiasDoApp
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.ui.Aba
import io.github.victorchavespc.bornal.ui.AcoesAjustes
import io.github.victorchavespc.bornal.ui.AcoesInicio
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.BarraDeAbas
import io.github.victorchavespc.bornal.ui.BotaoCheio
import io.github.victorchavespc.bornal.ui.CapaQueCresce
import io.github.victorchavespc.bornal.ui.CartaoDeOrigem
import io.github.victorchavespc.bornal.ui.ControleDaBarra
import io.github.victorchavespc.bornal.ui.DadosAjustes
import io.github.victorchavespc.bornal.ui.DadosInicio
import io.github.victorchavespc.bornal.ui.LocalCartaoDeOrigem
import io.github.victorchavespc.bornal.ui.LocalPassagemDaCapa
import io.github.victorchavespc.bornal.ui.Palco
import io.github.victorchavespc.bornal.ui.Paleta
import io.github.victorchavespc.bornal.ui.Papel
import io.github.victorchavespc.bornal.ui.Passagem
import io.github.victorchavespc.bornal.ui.ROTA_DO_TEMA
import io.github.victorchavespc.bornal.ui.RodaDeCores
import io.github.victorchavespc.bornal.ui.Rota
import io.github.victorchavespc.bornal.ui.TelaAjustes
import io.github.victorchavespc.bornal.ui.TelaFerramentas
import io.github.victorchavespc.bornal.ui.TelaInicio
import io.github.victorchavespc.bornal.ui.TelaTema
import io.github.victorchavespc.bornal.ui.aba
import io.github.victorchavespc.bornal.ui.tela
import kotlin.math.abs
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
                    tela(Rota.INICIO) { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias), AcoesInicio(abrirTema = { navegacao.navigate("${Rota.TEMA}/${it.pasta}") })) }
                    tela(ROTA_DO_TEMA) {
                        CapaQueCresce(Tema.AGUA, navegacao) {
                            LocalPassagemDaCapa.current?.let { parte = it.parte }
                            TelaTema(Tema.AGUA, guias.doTema(Tema.AGUA), { navegacao.popBackStack() }) { navegacao.navigate(Rota.GUIA) }
                        }
                    }
                    tela(Rota.GUIA) { BotaoCheio("Volte ao assunto") { navegacao.popBackStack() } }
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
        fun partes() = (0..32).map { regra.mainClock.advanceTimeByFrame(); parte!!.value }.toSet()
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

    /** Duas telas de uma cor só e a barra por cima: qualquer mistura entre elas aparece na conta das cores. */
    private lateinit var navegacao: NavHostController

    private fun mostrarCores(inicio: String = Aba.KIT.rota) = vitrine.mostrar(Aparencia.ESCURA) {
        navegacao = rememberNavController()
        voltar = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
        val passagem = remember { Passagem() }; val controle = remember { ControleDaBarra() }
        val entrada by navegacao.currentBackStackEntryAsState()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Palco(navegacao, inicio, passagem) {
                aba(Aba.KIT) { Box(Modifier.fillMaxSize().background(VERMELHO)) }
                aba(Aba.FERRAMENTAS) { Box(Modifier.fillMaxSize().background(AZUL)) }
                tela(Rota.AJUSTES) { Box(Modifier.fillMaxSize().background(AZUL)) }
                tela(Rota.SOCORRO) { Box(Modifier.fillMaxSize().background(AZUL)) }
            }
            BarraDeAbas(Aba.de(entrada?.destination?.route), passagem, controle, Modifier.align(Alignment.BottomCenter)) {}
        }
    }

    private class Cores(val antiga: Int, val nova: Int, val misturada: Int, val total: Int, val comecoDaNova: Int)

    /** Conta só acima da barra. A coluna da emenda, que cai no meio de um ponto, sai com as duas cores: por isso as folgas de um centésimo. */
    private fun cores(nome: String): Cores {
        val foto = fotografar(nome); val altura = foto.height * 3 / 4
        val pontos = IntArray(foto.width * altura); foto.getPixels(pontos, 0, foto.width, 0, 0, foto.width, altura)
        val meio = IntArray(foto.width); foto.getPixels(meio, 0, foto.width, 0, altura / 2, foto.width, 1)
        // Vermelho escurecido ainda é a tela antiga; vermelho com azul no mesmo ponto são as duas.
        return Cores(
            pontos.count { AndroidColor.red(it) > 60 && AndroidColor.blue(it) <= 60 }, pontos.count { it == AZUL.toArgb() },
            pontos.count { AndroidColor.red(it) > 60 && AndroidColor.blue(it) > 60 }, pontos.size, meio.indexOfFirst { it == AZUL.toArgb() },
        )
    }

    private fun andar(nome: String, quadros: Int = 28, ir: () -> Unit): List<Cores> {
        regra.mainClock.autoAdvance = false
        regra.runOnUiThread(ir)
        return (0..quadros).map { regra.mainClock.advanceTimeByFrame(); cores("$nome-%02d".format(it)) }.also { regra.mainClock.autoAdvance = true; regra.waitForIdle() }
    }

    private fun conferirSemMistura(nome: String, quadros: List<Cores>) {
        assertEquals("$nome: pontos com as duas telas", emptyList<Int>(), quadros.mapIndexedNotNull { i, q -> i.takeIf { q.misturada > q.total / 100 } })
        // Nem um instante de tela vazia: o que não é de uma é da outra.
        assertEquals("$nome: quadros com vazio", emptyList<Int>(), quadros.mapIndexedNotNull { i, q -> i.takeIf { q.antiga + q.nova < q.total * 0.97 } })
    }

    @Test fun umaTelaCobreAOutraSemMisturar() {
        mostrarCores()
        val ida = andar("cobre") { navegacao.navigate(Rota.AJUSTES) }
        conferirSemMistura("ida", ida)
        assertTrue("a tela nova só avança: ${ida.map { it.nova }}", ida.zipWithNext().all { (a, b) -> b.nova >= a.nova - a.total / 100 })
        assertEquals("e chega inteira", ida.last().total, ida.last().nova)
        val volta = andar("descobre") { navegacao.popBackStack() }
        conferirSemMistura("volta", volta)
        assertTrue("a que sai só recua: ${volta.map { it.nova }}", volta.zipWithNext().all { (a, b) -> b.nova <= a.nova + a.total / 100 })
        assertEquals("e some de todo", 0, volta.last().nova)
    }

    @Test fun abasFicamLadoALado() {
        mostrarCores()
        val ida = andar("aba", 24) { navegacao.navigate(Aba.FERRAMENTAS.rota) }
        conferirSemMistura("abas", ida)
        assertEquals(ida.last().total, ida.last().nova)
        // De uma aba para a outra, a barra não sai do lugar.
        assertEquals(1, regra.onAllNodes(hasText("Biblioteca")).fetchSemanticsNodes().size)
    }

    @Test fun socorroApareceInteiroNoPrimeiroQuadro() {
        mostrarCores()
        val ida = andar("socorro", 14) { navegacao.navigate(Rota.SOCORRO) }
        conferirSemMistura("socorro", ida)
        val primeira = ida.first { it.nova > 0 }
        assertTrue("faltou tela: ${primeira.nova} de ${primeira.total}", primeira.nova > primeira.total * 0.93)
    }

    /** Olha o pé da tela, onde mora a barra. Devolve os quadros em que ela passa por cima da folha da frente e os em que algo de trás aparece por baixo dela. */
    private fun peDaTela(nome: String, quadros: Int, ir: () -> Unit): Pair<List<Int>, List<Int>> {
        val porCima = mutableListOf<Int>(); val vazando = mutableListOf<Int>()
        andar(nome, quadros, ir).forEachIndexed { i, q ->
            val foto = BitmapFactory.decodeFile("build/telas/passagem/$nome-%02d.png".format(i))
            val pe = foto.height * 7 / 8 until foto.height - 40
            if (q.comecoDaNova >= 0 && pe.any { y -> (q.comecoDaNova + 4 until foto.width - 4).any { x -> foto.getPixel(x, y) != AZUL.toArgb() } }) porCima += i
            // No último ponto da tela o véu da barra já fechou: vermelho ali é a lista de trás a descoberto, fora a coluna da emenda.
            if ((0 until foto.width).count { x -> AndroidColor.red(foto.getPixel(x, foto.height - 2)) > 60 } > 1) vazando += i
        }
        return porCima to vazando
    }

    /** A barra é da tela de trás: nem por um quadro aparece sobre a que chega, e nada fica a descoberto no canto da folha. */
    @Test fun barraNuncaFicaPorCimaDaTelaNova() {
        mostrarCores()
        val nada = emptyList<Int>() to emptyList<Int>()
        assertEquals("ida", nada, peDaTela("pe-ida", 32) { navegacao.navigate(Rota.AJUSTES) })
        assertEquals("volta", nada, peDaTela("pe-volta", 32) { navegacao.popBackStack() })
        assertEquals("socorro", nada, peDaTela("pe-socorro", 20) { navegacao.navigate(Rota.SOCORRO) })
        assertEquals("volta do socorro", nada, peDaTela("pe-fim", 32) { navegacao.popBackStack() })
        regra.onNodeWithText("Biblioteca").assertIsDisplayed()
    }

    /** No gesto, a beira da tela da frente está onde o dedo está. */
    @Test fun telaDaFrenteSegueODedo() {
        mostrarCores()
        regra.runOnUiThread { navegacao.navigate(Rota.AJUSTES) }
        regra.waitForIdle()
        regra.onNodeWithText("Biblioteca").assertDoesNotExist()
        fun dedo(quanto: Float): Int {
            regra.runOnUiThread { voltar.dispatchOnBackProgressed(BackEventCompat(384 * quanto, 400f, quanto, BackEventCompat.EDGE_LEFT)) }
            regra.waitForIdle()
            return cores("segue-${(quanto * 100).toInt()}").comecoDaNova
        }
        regra.runOnUiThread { voltar.dispatchOnBackStarted(BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_LEFT)) }
        listOf(0.1f, 0.35f, 0.6f, 0.2f).forEach { assertEquals("dedo em $it", 384 * it, dedo(it).toFloat(), 4f) }
        // A barra da tela de baixo já está lá, com ela.
        regra.onNodeWithText("Biblioteca").assertExists()
        regra.runOnUiThread { voltar.dispatchOnBackCancelled() }
        regra.waitForIdle()
        assertEquals("desistiu", cores("desistiu").run { total }, cores("desistiu").nova)
        regra.onNodeWithText("Biblioteca").assertDoesNotExist()
    }

    /** As telas de verdade, para olhar: abrir Ajustes a partir do Início. */
    @Test fun ajustesPorCimaDoInicio() {
        val guias = GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets)
        vitrine.mostrar(Aparencia.ESCURA) {
            navegacao = rememberNavController()
            val passagem = remember { Passagem() }; val controle = remember { ControleDaBarra() }
            val entrada by navegacao.currentBackStackEntryAsState()
            Box(Modifier.fillMaxSize()) {
                Palco(navegacao, Aba.KIT.rota, passagem) {
                    aba(Aba.KIT) { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias), AcoesInicio()) }
                    aba(Aba.FERRAMENTAS) { TelaFerramentas {} }
                    tela(Rota.AJUSTES) { TelaAjustes(DadosAjustes("0.5.1", true, EstadoAtualizacao.EmDia, true, false, null, "/Bornal", 0, true, Aparencia.ESCURA), AcoesAjustes()) }
                }
                BarraDeAbas(Aba.de(entrada?.destination?.route), passagem, controle, Modifier.align(Alignment.BottomCenter)) {}
            }
        }
        andar("real-ajustes", 20) { navegacao.navigate(Rota.AJUSTES) }
        regra.onNodeWithText("Sol forte").assertIsDisplayed()
        andar("real-volta", 20) { navegacao.popBackStack() }
        andar("real-aba", 20) { navegacao.navigate(Aba.FERRAMENTAS.rota) }
        regra.onNodeWithText("Lanterna").assertIsDisplayed()
    }

    /** Fechar as novidades recolhe o cartão e leva ao alto da tela, sem pulo: nunca ao fim da lista, onde a rolagem antiga cairia. */
    @Test fun novidadesRecolhemEmVezDeSumir() {
        val guias = GuiasDoApp.ler(ApplicationProvider.getApplicationContext<Context>().assets)
        var novidades by mutableStateOf(List(9) { "Novidade número $it, com uma frase comprida o bastante para ocupar duas linhas do cartão." })
        vitrine.mostrar(Aparencia.ESCURA) { TelaInicio(DadosInicio("0.1.0", null, EstadoAtualizacao.EmDia, guias, novidades), AcoesInicio(fecharNovidades = { novidades = emptyList() })) }
        regra.onNodeWithText("Ver mais", substring = true).performScrollTo().performClick()
        regra.waitForIdle()
        fun alturaDosGuias() = regra.onNodeWithText("Primeiros socorros").fetchSemanticsNode().boundsInRoot.top
        regra.onNodeWithText("Fechar").performScrollTo()
        regra.waitForIdle()
        val antes = alturaDosGuias()
        regra.mainClock.autoAdvance = false
        regra.onNodeWithText("Fechar").performClick()
        val alturas = (0..32).map { regra.mainClock.advanceTimeByFrame(); if (it % 3 == 0) fotografar("novidades-%02d".format(it)); regra.onNodeWithText("Guias").fetchSemanticsNode().positionInRoot.y }
        regra.mainClock.autoAdvance = true; regra.waitForIdle()
        regra.onNodeWithText("SOCORRO").assertIsDisplayed()
        assertEquals("o alto da tela", 0f, regra.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
        assertTrue("pulou de um quadro para o outro, a partir de $antes: $alturas", alturas.zipWithNext().all { (a, b) -> abs(a - b) < 120 })
    }

    /** As cores novas se abrem em roda: antes da roda chegar, cada ponto ainda é o da tela antiga. */
    @Test fun aparenciaMudaEmRoda() {
        lateinit var roda: RodaDeCores
        val antiga = Bitmap.createBitmap(384, 832, Bitmap.Config.ARGB_8888).apply { eraseColor(VERMELHO.toArgb()) }.asImageBitmap()
        var cor by mutableStateOf(VERMELHO)
        vitrine.mostrar {
            val escopo = rememberCoroutineScope()
            roda = remember { RodaDeCores(escopo) { antiga } }
            Box(Modifier.fillMaxSize().then(roda.desenho).background(cor))
        }
        val quadros = andar("roda", 44) { roda.trocar(Offset(100f, 200f)) { cor = AZUL } }
        assertEquals("sem clarão: no começo quase tudo ainda é a tela antiga", 0, quadros[1].nova)
        assertTrue("a roda só cresce", quadros.zipWithNext().all { (a, b) -> b.nova >= a.nova })
        assertTrue("aos poucos", quadros.count { it.nova in it.total / 20..it.total * 19 / 20 } > 8)
        assertEquals(quadros.last().total, quadros.last().nova)
    }

    /** Quem volta duas vezes depressa chega ao Início, sem ficar presa no meio nem ver as telas embaralhadas. */
    @Test fun voltarDuasVezesDepressa() {
        mostrarCores()
        regra.runOnUiThread { navegacao.navigate(Rota.AJUSTES) }; regra.waitForIdle()
        regra.runOnUiThread { navegacao.navigate(Rota.SOCORRO) }; regra.waitForIdle()
        regra.mainClock.autoAdvance = false
        regra.runOnUiThread { navegacao.popBackStack() }
        repeat(8) { regra.mainClock.advanceTimeByFrame() }
        val resto = andar("depressa", 40) { navegacao.popBackStack() }
        assertEquals(emptyList<Int>(), resto.mapIndexedNotNull { i, q -> i.takeIf { q.misturada > q.total / 100 } })
        assertEquals("chegou", resto.last().total, resto.last().antiga)
        regra.onNodeWithText("Biblioteca").assertIsDisplayed()
    }

    private fun quadros(nome: String, cor: Int): List<Int> = (0..26).map { quadro -> regra.mainClock.advanceTimeByFrame(); quantos("$nome-%02d".format(quadro), cor) }

    /** Quantos pontos da tela têm exatamente esta cor. */
    private fun quantos(nome: String, cor: Int): Int {
        val foto = fotografar(nome)
        val pontos = IntArray(foto.width * foto.height)
        foto.getPixels(pontos, 0, foto.width, 0, 0, foto.width, foto.height)
        return pontos.count { it == cor }
    }

    private fun fotografar(nome: String): Bitmap {
        val arquivo = "build/telas/passagem/$nome.png"
        regra.onRoot().captureRoboImage(arquivo)
        return BitmapFactory.decodeFile(arquivo)
    }

    private companion object { val VERMELHO = Color(0xFFFF0000); val AZUL = Color(0xFF0000FF) }
}
