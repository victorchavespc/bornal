package io.github.victorchavespc.bornal

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import io.github.victorchavespc.bornal.acesso.Atalhos
import io.github.victorchavespc.bornal.acesso.SemDesbloquear
import io.github.victorchavespc.bornal.ui.nomeDoPais
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** O app inteiro. No Android o WorkManager já está pronto antes dele; aqui é preciso dizer como criá-lo. */
class AppDeTeste : BornalApp(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35, 36], application = AppDeTeste::class, qualifiers = "pt-rBR-w412dp-h900dp-420dpi")
class AcessoTest {
    @get:Rule val regra = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun widgetAbreSocorroEFichaPorCimaDoBloqueio() {
        val gerente = shadowOf(AppWidgetManager.getInstance(app))
        val vista = gerente.getViewFor(gerente.createWidget(Atalhos::class.java, R.layout.atalhos))
        listOf(R.id.socorro to "SOCORRO", R.id.ficha to "FICHA").forEach { (botao, destino) ->
            vista.findViewById<View>(botao).performClick()
            val pedido = shadowOf(app).nextStartedActivity
            assertEquals(SemDesbloquear::class.java.name, pedido.component?.className)
            assertEquals(destino, pedido.getStringExtra("destino"))
        }
    }

    @Test @Config(qualifiers = "en-rUS-w412dp-h900dp-night-420dpi") fun celularEmInglesNaoMudaDatasNemPaises() {
        ActivityScenario.launch<SemDesbloquear>(SemDesbloquear.tela(app, SemDesbloquear.Destino.SOCORRO)).use { cena ->
            regra.onNodeWithText("RCP: não respira").assertIsDisplayed()
            cena.onActivity { janela ->
                assertEquals("Alemanha", nomeDoPais("DE", janela.resources.configuration.locales[0]))
                // O tema, a letra e o tamanho da tela continuam os do celular.
                val tela = janela.resources.configuration
                assertEquals(android.content.res.Configuration.UI_MODE_NIGHT_YES, tela.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                assertEquals(1f, tela.fontScale)
                assertEquals(420, tela.densityDpi)
            }
            // Assim o Android avisa que o idioma do celular mudou com o app aberto.
            java.util.Locale.setDefault(java.util.Locale.US)
            app.onConfigurationChanged(android.content.res.Configuration(app.resources.configuration))
            assertEquals("25/12/2026", java.text.SimpleDateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.GregorianCalendar(2026, 11, 25).time))
        }
    }

    /** A janela não tem fundo próprio: o que o app não pintasse sairia com lixo da memória, também antes de os dados chegarem. */
    @Test fun aJanelaSaiPintadaInteira() = SemDesbloquear.Destino.entries.forEach { destino ->
        ActivityScenario.launch<SemDesbloquear>(SemDesbloquear.tela(app, destino)).use { cena ->
            regra.waitForIdle()
            cena.onActivity { janela ->
                val vista = janela.window.decorView
                assertNull(vista.background)
                val foto = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
                vista.draw(Canvas(foto))
                val furos = (0 until foto.height step 7).sumOf { y -> (0 until foto.width step 7).count { x -> foto.getPixel(x, y) == Color.MAGENTA } }
                assertEquals("$destino: pontos sem pintura", 0, furos)
            }
        }
    }

    @Test fun janelaDeSocorroNaoLevaAoRestoDoApp() {
        ActivityScenario.launch<SemDesbloquear>(SemDesbloquear.tela(app, SemDesbloquear.Destino.SOCORRO)).use {
            regra.onNodeWithText("RCP: não respira").assertIsDisplayed()
            listOf("Ferramentas", "Ajustes", "Notas").forEach { nome -> assertTrue(nome, regra.onAllNodesWithText(nome).fetchSemanticsNodes().isEmpty()) }
            regra.onNodeWithText("RCP: não respira").performClick()
            regra.onNodeWithText("Adulto").assertIsDisplayed()
        }
    }
}
