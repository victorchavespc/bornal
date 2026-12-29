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
        val pagina = FolhaDoLivro(contexto).comFim("<p>Ferva a água.</p>".byteInputStream()).reader().readText()
        assertEquals("<p>Ferva a água.</p>" + FimDaPagina.CODIGO, pagina)
        assertEquals("", FimDaPagina.CODIGO.replace(Regex("<style>.*?</style>|<[^>]+>"), ""))
        assertTrue(FimDaPagina.CODIGO, "position:absolute" in FimDaPagina.CODIGO && "opacity:0" in FimDaPagina.CODIGO && "animation:bornal-fim ${FimDaPagina.VIDA}ms" in FimDaPagina.CODIGO)
    }

    /** O leitor de tela não ouve nada da página que chega; a mudança no grupo do fim é a senha para ela se mostrar, e esse vaivém ele nunca ouve. */
    @Test fun aPaginaSoSeMostraDepoisDeConferida() {
        leitorDeTela(true)
        val (folha, capa, ouvidos) = naJanela()
        folha.comFim("<p>Ferva a água.</p>".byteInputStream()); folha.chegando()
        capa.requestSendAccessibilityEvent(folha, aviso("android.view.View")); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals("mostrou antes da prova", emptyList<CharSequence>(), ouvidos)
        capa.requestSendAccessibilityEvent(folha, aviso(FimDaPagina.GRUPO)); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals(listOf<CharSequence>("android.webkit.WebView"), ouvidos)
        capa.requestSendAccessibilityEvent(folha, aviso(FimDaPagina.GRUPO)); capa.requestSendAccessibilityEvent(folha, aviso("android.view.View"))
        assertEquals(listOf<CharSequence>("android.webkit.WebView", "android.view.View"), ouvidos)
        // Passado o tempo do fim, um grupo de opções é do próprio livro.
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS)
        capa.requestSendAccessibilityEvent(folha, aviso(FimDaPagina.GRUPO))
        assertEquals(FimDaPagina.GRUPO, ouvidos.last())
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
    private fun naJanela(): Triple<FolhaDoLivro, CapaDoLivro, List<CharSequence>> {
        val folha = FolhaDoLivro(contexto); val capa = CapaDoLivro(folha); val ouvidos = mutableListOf<CharSequence>()
        val fora = object : FrameLayout(contexto) { override fun onRequestSendAccessibilityEvent(filha: View, aviso: AccessibilityEvent): Boolean { if (filha === capa) ouvidos += aviso.className!!; return false } }
        fora.addView(capa)
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(fora)
        ouvidos.clear()
        return Triple(folha, capa, ouvidos)
    }
}
