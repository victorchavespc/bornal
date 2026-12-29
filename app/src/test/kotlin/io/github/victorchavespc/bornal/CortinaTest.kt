package io.github.victorchavespc.bornal

import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.mapa.LugarNoMapa
import io.github.victorchavespc.bornal.mapa.MesaDoMapa
import io.github.victorchavespc.bornal.mapa.TipoDeLugar
import io.github.victorchavespc.bornal.mapa.Vista
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.ui.Cortina
import io.github.victorchavespc.bornal.ui.CortinaDoMapa
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** O retrato que cobre o mapa vivo. Aqui o mapa vivo é um fundo verde, e cada retrato sai de uma cor. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h832dp-160dpi")
class CortinaTest {
    @get:Rule val regra = createComposeRule()

    private val mesa = MesaDoMapa(Vista(Lugar(-12.5276, -40.3070), 14.0))
    private var camera: CameraPosition? = olhando(-12.5276)
    private val cores = listOf(Color.Red, Color.Blue, Color.Yellow)
    private var fotos = 0
    /** Nula, a foto fica pronta na hora; senão, quando o teste mandar. */
    private var revelando: MutableList<() -> Unit>? = null
    private var coberto = false
    private lateinit var cortina: CortinaDoMapa
    private var visita by mutableIntStateOf(0)
    private var largura by mutableStateOf(300.dp)

    private fun olhando(latitude: Double, zoom: Double = 14.0) = CameraPosition.Builder().target(LatLng(latitude, -40.3070)).zoom(zoom).tilt(0.0).bearing(0.0).build()

    private fun fotografar(entregar: (ImageBitmap) -> Unit) {
        val figura = ImageBitmap(300, 500).also { Canvas(it).drawRect(0f, 0f, 300f, 500f, Paint().apply { color = cores[fotos % cores.size] }) }
        fotos++
        val pronta = { entregar(figura) }
        revelando?.add(pronta) ?: pronta()
    }

    @Before fun abrir() {
        regra.mainClock.autoAdvance = false
        regra.setContent {
            key(visita) {
                cortina = remember { CortinaDoMapa(mesa, mesa.retrato, { camera }, { coberto }, ::fotografar) }
                Box(Modifier.size(largura, 500.dp).background(Color.Green)) { Cortina(cortina, Modifier.fillMaxSize()) }
            }
        }
        passar(1)
    }

    /** O que o teste acabou de mudar só vale depois do primeiro "waitForIdle". */
    private fun passar(tempo: Long) { regra.waitForIdle(); regra.mainClock.advanceTimeBy(tempo); regra.waitForIdle() }

    /** A cor do meio do mapa agora. */
    private fun cor(): Int {
        regra.onRoot().captureRoboImage("build/telas/cortina.png")
        return BitmapFactory.decodeFile("build/telas/cortina.png").getPixel(150, 250)
    }

    private fun mostra(oQue: String, qual: Color) = assertEquals(oQue, qual.toArgb(), cor())

    /** O mapa apareceu inteiro e parou. */
    private fun mapaPronto() { cortina.pintou(true); cortina.descansou(); passar(1_200) }

    private fun outraVisita() { val antiga = cortina; visita++; passar(32); assertTrue(cortina !== antiga) }

    @Test fun aoSairOMapaNaoSome() {
        cortina.chegou(); mapaPronto()
        mostra("parado, quem aparece é o mapa vivo", Color.Green)
        assertEquals(1, fotos)
        assertFalse("o mapa estava parado", cortina.saiu())
        passar(16)
        mostra("na saída, o retrato", Color.Red)
        assertEquals("e o de antes serve", 1, fotos)
    }

    @Test fun naVoltaORetratoEsperaOMapaVivo() {
        cortina.chegou(); mapaPronto(); cortina.saiu()
        outraVisita()
        mostra("logo no primeiro quadro", Color.Red)
        cortina.chegou(); passar(1_000)
        mostra("o mapa vivo ainda não está pronto", Color.Red)
        cortina.pintou(false); cortina.pintou(true); passar(200)
        mostra("os nomes ainda estão aparecendo", Color.Red)
        passar(400)
        mostra("o mapa vivo", Color.Green)
    }

    /** Um mapa que demora, ou que nunca termina, não fica escondido. */
    @Test fun naoEsperaParaSempre() {
        cortina.chegou(); mapaPronto(); cortina.saiu()
        outraVisita(); cortina.chegou()
        repeat(12) { cortina.pintou(it % 2 == 0); passar(200) }
        mostra("ainda espera", Color.Red)
        passar(400)
        mostra("cansou de esperar", Color.Green)
    }

    /** Num celular lento, o MapLibre diz que terminou com o mapa ainda atrás da cor lisa: o retrato fica até ele aparecer, por mais que demore. */
    @Test fun naoAbreParaUmMapaCoberto() {
        cortina.chegou(); mapaPronto(); cortina.saiu()
        coberto = true
        outraVisita(); cortina.chegou(); cortina.pintou(true); passar(3_500)
        mostra("nada a ver ainda", Color.Red)
        coberto = false; passar(300)
        mostra("o mapa vivo", Color.Green)
    }

    /** Quem arrasta durante a troca vê o mapa vivo, e o retrato não volta por cima do dedo. */
    @Test fun oDedoAbreACortina() {
        cortina.chegou(); mapaPronto(); cortina.saiu()
        outraVisita(); cortina.chegou(); cortina.pintou(true); passar(420)
        assertTrue("no meio da troca", cor() !in setOf(Color.Red.toArgb(), Color.Green.toArgb()))
        cortina.andou(); cortina.arrastou()
        repeat(12) { passar(16); mostra("quadro $it", Color.Green) }
    }

    /** O lugar de há pouco não pode aparecer no lugar do novo: o retrato tirado na saída fica para a volta. */
    @Test fun saindoComOMapaAndando() {
        cortina.chegou(); mapaPronto()
        cortina.andou(); camera = olhando(-13.0)
        revelando = mutableListOf()
        assertTrue("o mapa saiu andando", cortina.saiu())
        assertNull("o velho não serve mais", mesa.retrato)
        passar(16)
        mostra("sem retrato certo, nada de cortina", Color.Green)
        revelando!!.single()(); passar(16)
        mostra("chegou tarde para a saída", Color.Green)
        assertEquals(-13.0, mesa.retrato!!.camera.target!!.latitude, 0.0)
        outraVisita()
        mostra("mas a tempo da volta", Color.Blue)
    }

    /** Sair antes de o mapa se pintar não pode deixar guardado um retrato em branco. */
    @Test fun saindoAntesDeOMapaFicarPronto() {
        cortina.chegou(); cortina.pintou(false); passar(100); cortina.saiu()
        assertEquals(0, fotos)
        assertNull(mesa.retrato)
        outraVisita(); cortina.chegou(); mapaPronto(); cortina.saiu()
        outraVisita(); cortina.chegou(); passar(50); cortina.saiu(); passar(16)
        mostra("entrou e saiu depressa: o retrato continua valendo", Color.Red)
        assertEquals(1, fotos)
        assertNotNull(mesa.retrato)
    }

    /** O app foi para trás de outro e voltou: a folha do mapa se perdeu, e a tela é a mesma. */
    @Test fun voltandoDeOutroApp() {
        cortina.chegou(); mapaPronto()
        cortina.andou(); camera = olhando(-13.0)
        revelando = mutableListOf()
        cortina.saiu(); cortina.sumiu(); passar(16)
        revelando!!.single()(); revelando = null
        cortina.chegou(); passar(16)
        mostra("o mapa ainda se pinta", Color.Blue)
        cortina.pintou(true); cortina.descansou(); passar(600)
        mostra("o mapa vivo", Color.Green)
    }

    /** O marcador que a pessoa acabou de pôr precisa estar no retrato. Com o GPS ligado o mapa descansa a cada segundo, e uma foto a cada tanto basta. */
    @Test fun oRetratoAcompanhaOQueMudaNoMapa() {
        cortina.chegou(); mapaPronto()
        repeat(5) { cortina.descansou(); passar(1_000) }
        assertEquals("nada mudou", 1, fotos)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(16)); cortina.descansou(); passar(900)
        assertEquals("a posição da pessoa, de tempos em tempos", 2, fotos)
        cortina.conteudo = 7; cortina.descansou(); passar(900)
        assertEquals("um marcador novo", 3, fotos)
        assertEquals(7, mesa.retrato!!.conteudo)
        cortina.andou(); cortina.descansou(); cortina.andou(); camera = olhando(-13.0); passar(900)
        assertEquals("andando não", 3, fotos)
        cortina.descansou(); passar(900)
        assertEquals("parou noutro lugar", 4, fotos)
        assertTrue(SystemClock.elapsedRealtime() > 0)
    }

    @Test fun viradoOCelularORetratoNaoSaiEsticado() {
        cortina.chegou(); mapaPronto(); cortina.saiu(); passar(16)
        largura = 380.dp; passar(16)
        mostra("de outro tamanho", Color.Green)
    }

    /** De outra tela para ver um lugar: o mapa não mostra antes o de há pouco. */
    @Test fun quemPedeOutroLugarNaoVeORetrato() {
        cortina.chegou(); mapaPronto(); cortina.saiu()
        assertNotNull(mesa.retrato)
        mesa.mostrar(LugarNoMapa("Hospital", TipoDeLugar.HOSPITAL, Lugar(-13.0, -40.0)))
        assertNull(mesa.retrato)
    }
}
