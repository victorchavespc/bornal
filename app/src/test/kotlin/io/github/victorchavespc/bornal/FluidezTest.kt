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
@Config(sdk = [36], application = Application::class, qualifiers = "pt-rBR")
class FluidezTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val bateria = shadowOf(app.getSystemService(BatteryManager::class.java))

    private fun carga(microampere: Int) = bateria.setIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, microampere)

    @Test fun tamanhoDeArquivoSaiComoOAndroidEscreve() =
        listOf(0L, 1, 900, 901, 950, 999, 1_000, 1_049, 5_400, 9_940, 10_000, 99_400, 99_600, 900_000, 950_000, 5_400_000, 12_345_678, 294_000_000, 7_430_000_000, 25_000_000_000, 1_500_000_000_000)
            .forEach { assertEquals(Formatter.formatShortFileSize(app, it), app.tamanhoLegivel(it)) }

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
