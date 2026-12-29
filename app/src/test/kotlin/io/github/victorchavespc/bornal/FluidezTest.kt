package io.github.victorchavespc.bornal

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import android.text.format.Formatter
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.desempenho.Fluidez
import io.github.victorchavespc.bornal.ui.tamanhoLegivel
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 36], application = Application::class, qualifiers = "pt-rBR")
class FluidezTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bateria = shadowOf(app.getSystemService(BatteryManager::class.java))

    private fun carga(microampere: Int) = bateria.setIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, microampere)

    /** No Android 10 saía "KB"; o app escreve sempre "kB", como os mais novos. */
    @Test fun tamanhoDeArquivoSaiComoOAndroidEscreve() =
        listOf(0L, 1, 900, 901, 950, 999, 1_000, 1_049, 5_400, 9_940, 10_000, 99_400, 99_600, 900_000, 950_000, 5_400_000, 12_345_678, 294_000_000, 7_430_000_000, 25_000_000_000, 1_500_000_000_000)
            .forEach { assertEquals(Formatter.formatShortFileSize(app, it).replace("KB", "kB"), app.tamanhoLegivel(it)) }

    @Test fun semUsoNaoInventaMedida() = assertEquals("", Fluidez(app).texto())

    @Test fun contaAtrasoPelaTaxaMaisAltaDaTela() {
        val fluidez = Fluidez(app)
        listOf(24f, 120f, 60f).forEach(fluidez::taxa)
        repeat(998) { fluidez.quadroDoMapa(0.004) }
        fluidez.quadroDoMapa(0.010)
        fluidez.quadroDoMapa(0.0305)
        fluidez.tela.contar(20_000_000, prazo = 25_000_000)
        assertEquals("Tela a 120 Hz: 1 quadros, 0,0% atrasados, o pior com 20 ms\nMapa a 120 Hz: 1.000 quadros, 0,2% atrasados, o pior com 30 ms", fluidez.texto())
    }

    /** Sem computador por perto, é este texto que diz onde o app engasga: a tela certa, e se foi ao abrir ou depois. */
    @Test fun dizEmQueTelaAtrasou() {
        val fluidez = Fluidez(app)
        fun quadro(ms: Long, em: Long) = fluidez.quadroDaTela(ms * 1_000_000, 8_000_000, em * 1_000_000)
        fluidez.foiPara("inicio", 0)
        repeat(10) { quadro(4, 600L + it) }
        fluidez.foiPara("guia/{id}?parte={parte}", 1_000_000_000)
        quadro(30, 995); quadro(12, 1_016); quadro(5, 1_499); quadro(9, 1_500); quadro(7, 1_900)
        fluidez.foiPara("mapa", 2_000_000_000)
        quadro(45, 2_008); quadro(4, 2_600)
        assertEquals(
            "Tela a 60 Hz: 17 quadros, 23,5% atrasados, o pior com 45 ms\n" +
                "Guia: 2 de 3 ao abrir, o pior com 30 ms; 1 de 2 depois, o pior com 9 ms\n" +
                "Mapa: 1 de 1 ao abrir, o pior com 45 ms; 0 de 1 depois, o pior com 4 ms",
            fluidez.texto(),
        )
    }

    @Test fun esperaDoMapaMostraAComumEAPior() {
        val fluidez = Fluidez(app)
        listOf(900L, 210, 180, 250, 200).forEach(fluidez::mapaInteiro)
        assertEquals("Mapa inteiro em 210 ms, na pior vez 900 ms", fluidez.texto())
    }

    @Test fun bateriaSoDepoisDeDezMinutosEForaDaTomada() {
        carga(4_000_000)
        val fluidez = Fluidez(app)
        carga(3_950_000)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(9))
        assertEquals("", fluidez.texto())
        ShadowSystemClock.advanceBy(Duration.ofMinutes(21))
        assertEquals("Bateria do celular: 50 mAh em 30 min fora da tomada", fluidez.texto())
        app.sendBroadcast(Intent(Intent.ACTION_POWER_CONNECTED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("na tomada a conta recomeça", "", fluidez.texto())
    }
}
