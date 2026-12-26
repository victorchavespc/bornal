package io.github.victorchavespc.bornal

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.victorchavespc.bornal.ui.CapaDoLivro
import io.github.victorchavespc.bornal.ui.FimDaPagina
import io.github.victorchavespc.bornal.ui.FolhaDoLivro
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** A página do livro para quem usa leitor de tela. Se o navegador do Android a lê de fato, quem prova é o robô, no emulador. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class FolhaDoLivroTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    /** Lê como o navegador: pede muito e recebe o que houver. */
    private fun InputStream.pedacos() = generateSequence { ByteArray(65_536).let { b -> read(b, 0, b.size).takeIf { it >= 0 }?.let { String(b, 0, it) } } }

    private fun leitorDeTela(ligado: Boolean) = shadowOf(contexto.getSystemService(AccessibilityManager::class.java)).setEnabled(ligado)

    private fun aviso(classe: String) = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED).apply { className = classe }

    @Test fun semRespostaOFimDesiste() {
        val pedacos = FimDaPagina(CountDownLatch(1), pausa = 1).pedacos().toList()
        assertEquals(FimDaPagina.VEZES + 2, pedacos.size)
        assertTrue(pedacos.first(), pedacos.first().startsWith("<div role=\"radiogroup\"")); assertTrue(pedacos.drop(1).dropLast(1).all { it == "<p></p>" })
        // Nada fica para ser lido nem para ser visto.
        assertEquals("</div><style>#bornal-fim{display:none}</style>", pedacos.last())
    }

    @Test fun oFimParaAssimQueALIstaAcusa() {
        val mudou = CountDownLatch(1); val vindos = mutableListOf<String>()
        for (pedaco in FimDaPagina(mudou, pausa = 5).pedacos()) { vindos += pedaco; if (vindos.size == 4) mudou.countDown() }
        assertEquals(5, vindos.size); assertTrue(vindos.last().endsWith("</style>"))
        assertEquals(vindos.joinToString("").length, FimDaPagina(CountDownLatch(0)).readBytes().size + 3 * "<p></p>".length)
    }

    @Test fun semLeitorDeTelaAPaginaSegueComoVeio() {
        leitorDeTela(false)
        val pagina = "<p>Ferva a água.</p>".byteInputStream()
        assertSame(pagina, FolhaDoLivro(contexto).comFim(pagina))
    }

    /** O leitor de tela não ouve nada da página que chega, e a mudança no grupo do fim solta o resto dela. */
    @Test fun aPaginaSoSeMostraDepoisDeConferida() {
        leitorDeTela(true)
        val folha = FolhaDoLivro(contexto); val capa = CapaDoLivro(folha)
        val ouvidos = mutableListOf<CharSequence>()
        val fora = object : FrameLayout(contexto) { override fun onRequestSendAccessibilityEvent(filha: View, aviso: AccessibilityEvent): Boolean { if (filha === capa) ouvidos += aviso.className!!; return false } }
        fora.addView(capa)
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(fora)
        ouvidos.clear()
        val chegou = CountDownLatch(1); var inteira = ""
        val pagina = folha.comFim("<p>Ferva a <a href=\"Fogo\">água</a>.</p>".byteInputStream())
        thread { inteira = pagina.pedacos().joinToString(""); chegou.countDown() }
        folha.chegando()
        capa.requestSendAccessibilityEvent(folha, aviso("android.view.View"))
        assertFalse("a página acabou antes de a lista mudar", chegou.await(400, TimeUnit.MILLISECONDS))
        capa.requestSendAccessibilityEvent(folha, aviso(FimDaPagina.GRUPO))
        assertTrue(chegou.await(2, TimeUnit.SECONDS)); assertTrue(inteira, inteira.startsWith("<p>Ferva a <a") && inteira.endsWith("{display:none}</style>"))
        assertEquals(emptyList<CharSequence>(), ouvidos)
        // Página que nunca termina de chegar também é lida, do jeito que estiver: ela avisa que está pronta, e o que vier dela depois passa.
        ShadowLooper.idleMainLooper(7, TimeUnit.SECONDS)
        assertEquals(listOf<CharSequence>("android.webkit.WebView"), ouvidos)
        capa.requestSendAccessibilityEvent(folha, aviso("android.view.View"))
        assertEquals(listOf<CharSequence>("android.webkit.WebView", "android.view.View"), ouvidos)
    }
}
