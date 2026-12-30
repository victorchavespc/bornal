package io.github.victorchavespc.bornal

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.os.bundleOf
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import io.github.victorchavespc.bornal.acesso.Atalhos
import io.github.victorchavespc.bornal.acesso.SemDesbloquear
import io.github.victorchavespc.bornal.ui.nomeDoPais
import java.io.File
import kotlinx.coroutines.job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** O app inteiro. No Android o WorkManager já está pronto antes dele; aqui é preciso dizer como criá-lo. */
open class AppDeTeste : BornalApp(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    /** O Robolectric chama isto no fim de cada teste, antes de desmontar o Android. O que o app faz ao fundo termina aqui: solto, um erro dele cairia no teste seguinte. */
    override fun onTerminate() {
        val fundo = servicos.escopo.coroutineContext.job
        fundo.cancel()
        val fim = System.nanoTime() + 5_000_000_000
        while (!fundo.isCompleted) {
            check(System.nanoTime() < fim) { "Tarefa do app não termina quando mandada: ${fundo.children.toList()}" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        super.onTerminate()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [29, 31, 33, 34, 36], application = AppDeTeste::class, qualifiers = "pt-rBR-w412dp-h900dp-420dpi")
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

    /** Do mais baixo e estreito ao de duas fileiras, no claro e no escuro: nada cortado, espremido nem pequeno para o dedo. */
    @Test fun widgetCabeEmTodosOsTamanhos() {
        // Do Android 12 em diante é o sistema que escolhe o desenho para o lugar; antes dele, o app.
        val antigo = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        val aplicar = RemoteViews::class.java.methods.singleOrNull { it.name == "apply" && it.parameterCount == 4 && it.parameterTypes.last() == SizeF::class.java }
        val erros = mutableListOf<String>()
        for ((tema, letra) in listOf("notnight" to 1f, "night" to 1f, "night" to 2f)) for ((largura, altura) in listOf(208 to 64, 208 to 100, 276 to 212, 300 to 64, 372 to 100, 372 to 212)) {
            RuntimeEnvironment.setQualifiers("+$tema"); RuntimeEnvironment.setFontScale(letra)
            val dp = app.resources.displayMetrics.density; val nome = "$largura x $altura $tema, letra $letra"
            val casa = FrameLayout(app)
            val vista = if (antigo) Atalhos.paraOLugar(app, bundleOf(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH to largura, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT to altura)).apply(app, casa) as ViewGroup
                else aplicar!!.invoke(Atalhos.paraTodosOsTamanhos(app), app, casa, null, SizeF(largura.toFloat(), altura.toFloat())) as ViewGroup
            casa.addView(vista)
            val w = (largura * dp).toInt(); val h = (altura * dp).toInt()
            casa.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); casa.layout(0, 0, w, h)
            val foto = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
            casa.draw(Canvas(foto))
            File("build/telas/widget").apply { mkdirs() }.resolve("$largura-$altura-$tema${if (letra > 1) "-grande" else ""}${if (antigo) "-android10" else ""}.png").outputStream().use { foto.compress(Bitmap.CompressFormat.PNG, 100, it) }

            fun conferir(parte: View) {
                if (parte.visibility != View.VISIBLE || parte.id == R.id.cena) return
                val dentro = parte.parent as View
                val medida = "${(parte.width / dp).toInt()} x ${(parte.height / dp).toInt()}"
                if (parte.left < 0 || parte.top < 0 || parte.right > dentro.width || parte.bottom > dentro.height) erros += "$nome: ${parte.javaClass.simpleName} de $medida sai de ${(dentro.width / dp).toInt()} x ${(dentro.height / dp).toInt()}"
                if (parte is TextView && parte.layout.getEllipsisCount(0) > 0) erros += "$nome: ${parte.text} cortado"
                if (parte.hasOnClickListeners() && (parte.contentDescription.isNullOrEmpty() || parte.width < 40 * dp || parte.height < 44 * dp)) erros += "$nome: ${parte.contentDescription} com $medida, pequeno para o dedo"
                if (parte is ViewGroup) (0 until parte.childCount).forEach { conferir(parte.getChildAt(it)) }
            }
            conferir(vista)
            if (altura >= 150 != (vista.findViewById<View>(R.id.cena).visibility == View.VISIBLE)) erros += "$nome: paisagem"
        }
        assertEquals(emptyList<String>(), erros)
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
