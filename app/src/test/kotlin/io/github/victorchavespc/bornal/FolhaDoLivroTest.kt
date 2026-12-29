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
import io.github.victorchavespc.bornal.ui.VIDA_DO_FIM
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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
@Config(sdk = [29, 36], application = android.app.Application::class)
class FolhaDoLivroTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    private fun leitorDeTela(ligado: Boolean) = shadowOf(contexto.getSystemService(AccessibilityManager::class.java)).setEnabled(ligado)

    @Suppress("DEPRECATION") // O construtor só existe do Android 11 em diante.
    private fun aviso(classe: String) = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED).apply { className = classe }

    @Test fun semLeitorDeTelaAPaginaSegueComoVeio() {
        leitorDeTela(false)
        val pagina = "<p>Ferva a água.</p>".byteInputStream()
        assertSame(pagina, FolhaDoLivro(contexto).comFim(pagina))
    }

    /** O fim entra e sai da lista, mas não se vê, não ocupa lugar e não tem nada para ser lido. */
    @Test fun oFimNaoSeVeNemSeLe() {
        leitorDeTela(true)
        for ((antigo, fim) in listOf(true to FimDaPagina.ANTIGO, false to FimDaPagina.NOVO)) {
            assertEquals("<p>Ferva a água.</p>" + fim.codigo, FolhaDoLivro(contexto, antigo).comFim("<p>Ferva a água.</p>".byteInputStream()).reader().readText())
            assertEquals("", fim.codigo.replace(Regex("<style>.*?</style>|<[^>]+>"), ""))
            assertTrue(fim.codigo, "position:absolute" in fim.codigo && "opacity:0" in fim.codigo && "animation:bornal-fim ${VIDA_DO_FIM}ms" in fim.codigo)
        }
    }

    /** O leitor de tela não ouve nada da página que chega; a mudança no grupo do fim é a senha para ela se mostrar, e esse vaivém ele nunca ouve. */
    @Test fun aPaginaSoSeMostraDepoisDeConferida() = conferir(FimDaPagina.NOVO)

    /** No navegador antigo, a senha tem outro nome. */
    @Test fun noNavegadorAntigoTambem() = conferir(FimDaPagina.ANTIGO)

    private fun conferir(fim: FimDaPagina) {
        leitorDeTela(true)
        val (folha, capa, ouvidos) = naJanela(antigo = fim == FimDaPagina.ANTIGO)
        folha.comFim("<p>Ferva a água.</p>".byteInputStream()); folha.chegando()
        capa.requestSendAccessibilityEvent(folha, aviso("android.view.View")); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals("mostrou antes da prova", emptyList<CharSequence>(), ouvidos)
        capa.requestSendAccessibilityEvent(folha, aviso(fim.grupo)); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals(listOf<CharSequence>("android.webkit.WebView"), ouvidos)
        capa.requestSendAccessibilityEvent(folha, aviso(fim.grupo)); capa.requestSendAccessibilityEvent(folha, aviso("android.view.View"))
        assertEquals(listOf<CharSequence>("android.webkit.WebView", "android.view.View"), ouvidos)
        // Passado o tempo do fim, um grupo de opções é do próprio livro.
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS)
        capa.requestSendAccessibilityEvent(folha, aviso(fim.grupo))
        assertEquals(fim.grupo, ouvidos.last())
    }

    /** Página que nunca termina de chegar também é lida, do jeito que estiver. */
    @Test fun semProvaAPaginaTambemSeMostra() {
        leitorDeTela(true)
        val (folha, _, ouvidos) = naJanela()
        folha.comFim("<p>Ferva a água.</p>".byteInputStream()); folha.chegando()
        ShadowLooper.idleMainLooper(7, TimeUnit.SECONDS)
        assertEquals(listOf<CharSequence>("android.webkit.WebView"), ouvidos)
    }

    /** A página dentro da moldura, numa janela, e o que passa da moldura para fora. */
    private fun naJanela(antigo: Boolean = false): Triple<FolhaDoLivro, CapaDoLivro, List<CharSequence>> {
        val folha = FolhaDoLivro(contexto, antigo); val capa = CapaDoLivro(folha); val ouvidos = mutableListOf<CharSequence>()
        val fora = object : FrameLayout(contexto) { override fun onRequestSendAccessibilityEvent(filha: View, aviso: AccessibilityEvent): Boolean { if (filha === capa) ouvidos += aviso.className!!; return false } }
        fora.addView(capa)
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(fora)
        ouvidos.clear()
        return Triple(folha, capa, ouvidos)
    }
}
