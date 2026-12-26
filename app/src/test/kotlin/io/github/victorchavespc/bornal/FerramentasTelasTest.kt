package io.github.victorchavespc.bornal

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.ferramentas.Cronometros
import io.github.victorchavespc.bornal.ferramentas.Lanterna
import io.github.victorchavespc.bornal.ferramentas.Localizacao
import io.github.victorchavespc.bornal.nucleo.Apito
import io.github.victorchavespc.bornal.nucleo.Barometro
import io.github.victorchavespc.bornal.nucleo.Capital
import io.github.victorchavespc.bornal.nucleo.CartaDoCeu
import io.github.victorchavespc.bornal.nucleo.Respiracao
import io.github.victorchavespc.bornal.ui.AcoesAgua
import io.github.victorchavespc.bornal.ui.AcoesBarometro
import io.github.victorchavespc.bornal.ui.AcoesMorse
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.EstadoBarometro
import io.github.victorchavespc.bornal.ui.EstadoBussola
import io.github.victorchavespc.bornal.ui.EstadoCeu
import io.github.victorchavespc.bornal.ui.EstadoLanterna
import io.github.victorchavespc.bornal.ui.EstadoLocal
import io.github.victorchavespc.bornal.ui.EstadoNivel
import io.github.victorchavespc.bornal.ui.EstadoSolELua
import io.github.victorchavespc.bornal.ui.TelaAgua
import io.github.victorchavespc.bornal.ui.TelaApito
import io.github.victorchavespc.bornal.ui.TelaBarometro
import io.github.victorchavespc.bornal.ui.TelaBussola
import io.github.victorchavespc.bornal.ui.TelaCeu
import io.github.victorchavespc.bornal.ui.TelaConversor
import io.github.victorchavespc.bornal.ui.TelaLanterna
import io.github.victorchavespc.bornal.ui.TelaMorse
import io.github.victorchavespc.bornal.ui.TelaNivel
import io.github.victorchavespc.bornal.ui.TelaRadiacao
import io.github.victorchavespc.bornal.ui.TelaRaio
import io.github.victorchavespc.bornal.ui.TelaRespiracao
import io.github.victorchavespc.bornal.ui.TelaSolELua
import io.github.victorchavespc.bornal.ui.escrito
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h1300dp-450dpi")
class FerramentasTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private val fuso = TimeZone.getDefault()
    @Before fun naBahia() = TimeZone.setDefault(TimeZone.getTimeZone("America/Bahia"))
    @After fun devolverFuso() = TimeZone.setDefault(fuso)

    private fun mostrar(aparencia: Aparencia = Aparencia.ESCURA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/f-$nome.png")
    private fun aparece(texto: String) = regra.onNodeWithText(texto, substring = true).performScrollTo().assertIsDisplayed()

    /** 24 de dezembro de 2026, 15 h na Bahia. */
    private val tarde = 1_798_135_200_000L
    private val hora = 3_600_000L
    private val semGps = EstadoLocal(permitida = false, ligada = true, posicao = null)
    private val comGps = EstadoLocal(true, true, Localizacao.Posicao(Capital.SALVADOR.lugar, 12.4, 4.2f, tarde))

    @Test fun lanterna() {
        var ligou: Lanterna.Modo? = null
        mostrar { TelaLanterna(EstadoLanterna(true, 5, Lanterna.Modo.FIXA), {}, { ligou = it }, {}, {}, {}) }
        fotografar("lanterna")
        regra.onNodeWithText("SOS em luz").performClick()
        assertEquals(Lanterna.Modo.SOS, ligou)
        aparece("Desligar: Luz")
    }

    @Test fun apito() {
        var tocou: Apito? = null
        mostrar { TelaApito(Apito.SOCORRO, {}, { tocou = it }, {}) }
        fotografar("apito")
        regra.onNodeWithText("Montanha").performClick()
        assertEquals(Apito.MONTANHA, tocou)
    }

    @Test fun morse() {
        var enviado = ""
        mostrar { TelaMorse(transmitindo = false, temLuz = true, AcoesMorse(transmitir = { texto, luz, som, repetir -> enviado = "$texto $luz $som $repetir" })) }
        regra.onNode(hasSetTextAction()).performTextReplacement("Água")
        fotografar("morse")
        regra.onNodeWithText("Repetir até eu parar").performClick()
        regra.onNodeWithText("Transmitir").performClick()
        assertEquals("Água true true false", enviado)
    }

    @Test fun bussolaComPosicao() {
        var copiado = ""
        mostrar { TelaBussola(EstadoBussola(100.0, declinacao = -22f, campo = 25f, local = comGps), {}, {}, { copiado = it }, {}) }
        fotografar("bussola")
        aparece("78° L")
        regra.onNodeWithText("Copiar").performScrollTo().performClick()
        assertEquals(Capital.SALVADOR.lugar.decimal(), copiado)
    }

    @Test fun bussolaComImaESemPermissao() {
        mostrar(Aparencia.AUTOMATICA, fonte = 1.5f) { TelaBussola(EstadoBussola(359.8, campo = 180f, local = semGps), {}, {}, {}, {}) }
        fotografar("bussola-ima")
        aparece("0° N"); aparece("Há ímã ou metal"); aparece("Liberar a posição")
    }

    @Test fun solELua() {
        mostrar { TelaSolELua(EstadoSolELua(tarde, semGps, Capital.SALVADOR), {}, {}, {}) }
        fotografar("sol")
        // Os horários vêm de Ceu.dia, conferido no núcleo; aqui interessa que a tela use o fuso da Bahia.
        aparece("Luz do dia que resta"); aparece("3 h 00 min"); aparece("11:33")
    }

    @Test fun solDeNoite() {
        mostrar { TelaSolELua(EstadoSolELua(tarde + 7 * hora, comGps, Capital.SALVADOR), {}, {}, {}) }
        aparece("O sol está abaixo do horizonte"); aparece("Começa a clarear perto de 04:43.")
    }

    @Test fun numeroSemMenosZero() {
        val portugues = java.util.Locale.forLanguageTag("pt-BR")
        assertEquals(listOf("0", "0", "-0,1", "-10", "1.234,5"), listOf(-0.04, 0.0, -0.1, -10.0, 1234.5).map { it.escrito(1, portugues) })
    }

    /** Antes do amanhecer está escuro: o fim da tarde de hoje não interessa ainda. */
    @Test fun solDeMadrugada() {
        mostrar { TelaSolELua(EstadoSolELua(tarde - 13 * hora, comGps, Capital.SALVADOR), {}, {}, {}) }
        aparece("Começa a clarear perto de")
        regra.onAllNodesWithText("Dá para enxergar", substring = true).assertCountEquals(0)
    }

    private fun carta() = CartaDoCeu.ler(ApplicationProvider.getApplicationContext<Context>().assets.open("ceu.txt").use { it.readBytes().toString(Charsets.UTF_8) })

    @Test fun ceuDeInverno() {
        // Junho, 21 h: o Cruzeiro do Sul está alto, voltado para o sul.
        mostrar { TelaCeu(EstadoCeu(1_781_568_000_000L, Capital.SALVADOR.lugar, carta(), null, semGps, Capital.SALVADOR), {}, {}, {}) }
        fotografar("ceu")
    }

    @Test fun ceuNaLuzVermelha() {
        mostrar(Aparencia.VERMELHA) { TelaCeu(EstadoCeu(tarde + 7 * hora, Capital.PORTO_ALEGRE.lugar, carta(), 180.0, semGps, Capital.PORTO_ALEGRE), {}, {}, {}) }
        fotografar("ceu-vermelho")
    }

    @Test fun agua() {
        var comecou: Pair<Cronometros.Tipo, Int>? = null
        val contagens = mapOf(Cronometros.Tipo.CLORO to Cronometros.Contagem(tarde + 754_000, 1_800_000))
        mostrar { TelaAgua(contagens, tarde, AcoesAgua(comecar = { tipo, minutos -> comecou = tipo to minutos })) }
        fotografar("agua")
        aparece("2 gotas"); aparece("12:34")
        regra.onNodeWithText("20 L").performScrollTo().performClick()
        aparece("1 colher de chá (2 ml)")
        regra.onNodeWithText("Levantou fervura", substring = true).performScrollTo().performClick()
        assertEquals(Cronometros.Tipo.FERVURA to 5, comecou)
    }

    @Test fun radiacao() {
        mostrar { TelaRadiacao(tarde - 7 * hora, tarde, {}, {}, {}) }
        fotografar("radiacao")
        aparece("Resta cerca de 10%"); aparece("Fique dentro")
    }

    @Test fun raio() {
        mostrar { TelaRaio(null, 0, listOf(4.2, 1.7), {}, {}, {}) }
        fotografar("raio")
        aparece("1,7 km"); aparece("está chegando")
    }

    @Test fun barometro() {
        val leituras = (0..18).map { Barometro.Leitura(tarde - (18 - it) * 10 * 60_000L, 1012.0 - it * 0.25) }
        mostrar { TelaBarometro(EstadoBarometro(true, 1007.5, leituras, Barometro.PADRAO_NO_MAR, vigiando = true), AcoesBarometro()) }
        fotografar("barometro")
        aparece("Queda rápida"); aparece("-4,5 hPa"); aparece("48 m")
    }

    @Test fun nivelEAltura() {
        mostrar { TelaNivel(EstadoNivel(true, 6.0, -4.0, 7.2, topo = 45.0, base = 0.0), {}, {}, {}) }
        regra.onNode(hasSetTextAction()).performTextReplacement("12,5")
        fotografar("nivel")
        aparece("Altura: 12,5 m")
    }

    @Test fun conversor() {
        mostrar { TelaConversor {} }
        fotografar("conversor")
        regra.onNode(hasSetTextAction()).performTextReplacement("10")
        aparece("6,214")
    }

    @Test fun respiracao() {
        mostrar { TelaRespiracao(Respiracao.em(2_500), 1, {}, {}) }
        fotografar("respiracao")
        aparece("Puxe o ar"); aparece("1 minuto")
    }

    @Test fun respiracaoAntesDeComecar() {
        mostrar { TelaRespiracao(null, 0, {}, {}) }
        fotografar("respiracao-antes")
        regra.onNodeWithText("Começar").assertIsDisplayed()
    }
}
