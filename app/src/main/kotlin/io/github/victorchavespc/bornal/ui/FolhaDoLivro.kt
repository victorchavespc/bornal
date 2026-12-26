package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeProvider
import android.webkit.WebView
import android.widget.FrameLayout
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A página do livro, que só se mostra ao leitor de tela depois de pronta e com a lista do que há nela conferida.
 *
 * O navegador embutido anota quais pedaços da página se leem de uma vez, sem olhar as partes. Anota pelo lugar de cada um na memória, e a anotação fica lá quando a página morre.
 * O pedaço que nasce no lugar de um antigo herda o que estava escrito: um parágrafo com link, tido por inteiriço, fica perfeito na tela e mudo para quem ouve.
 * As anotações só são apagadas quando muda alguma coisa numa lista já montada. É o que [FimDaPagina] provoca. O aviso dessa mudança passa por [CapaDoLivro], e é a prova de que ela aconteceu.
 */
@SuppressLint("ViewConstructor")
internal class FolhaDoLivro(contexto: Context) : WebView(contexto) {
    private val acessibilidade = contexto.getSystemService(AccessibilityManager::class.java)
    private var pronta = false
    /** A página que está na tela foi entregue com o fim que confere a lista. */
    @Volatile private var conferida = false
    @Volatile private var mudou = CountDownLatch(0)
    private val mostrar = Runnable { pronta = true; parent?.notifySubtreeAccessibilityStateChanged(this, this, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) }

    /** Chamado fora da linha da tela, quando o navegador pede a página. Sem leitor de tela ligado, ela segue como veio. */
    fun comFim(pagina: InputStream): InputStream {
        conferida = acessibilidade.isEnabled
        if (!conferida) return pagina
        mudou = CountDownLatch(1)
        return SequenceInputStream(pagina, FimDaPagina(mudou))
    }

    /** O navegador só começa a montar a lista quando alguém a pede: aqui ela é pedida cedo, para já existir quando o fim da página chegar. */
    fun chegando() { pronta = false; if (acessibilidade.isEnabled) super.getAccessibilityNodeProvider(); mostrarEm(PRAZO) }

    fun chegou() = postVisualStateCallback(0, object : VisualStateCallback() {
        override fun onComplete(pedido: Long) { if (!pronta) mostrarEm(FOLGA) }
    })

    /** Falso enquanto não é hora de o leitor de tela ouvir falar da página. */
    fun avisou(aviso: AccessibilityEvent): Boolean {
        if (aviso.className == FimDaPagina.GRUPO) mudou.countDown()
        return pronta
    }

    private fun mostrarEm(prazo: Long) { removeCallbacks(mostrar); postDelayed(mostrar, prazo) }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider? {
        val lista = super.getAccessibilityNodeProvider()
        // Leitor de tela ligado com a página já aberta: ela é pedida de novo, agora com o fim que confere.
        if (pronta && !conferida && acessibilidade.isEnabled) { conferida = true; pronta = false; mostrarEm(PRAZO); post { reload() } }
        return lista.takeIf { pronta }
    }

    override fun destroy() { mudou.countDown(); removeCallbacks(mostrar); super.destroy() }

    private companion object {
        const val FOLGA = 300L
        /** Página que nunca termina de chegar é lida do jeito que estiver. */
        const val PRAZO = 6_000L
    }
}

/** A moldura por onde passam os avisos que a página manda ao leitor de tela. */
@SuppressLint("ViewConstructor")
internal class CapaDoLivro(val folha: FolhaDoLivro) : FrameLayout(folha.context) {
    init { addView(folha, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT) }

    override fun onRequestSendAccessibilityEvent(filha: View, aviso: AccessibilityEvent): Boolean = folha.avisou(aviso) && super.onRequestSendAccessibilityEvent(filha, aviso)
}

/**
 * O fim que a página ganha para quem usa leitor de tela: um grupo vazio, que recebe pedaços vazios, um de cada vez, até a lista acusar a chegada de um deles.
 * Aí ele some, sem deixar nada para ser lido. A página não muda na tela.
 */
internal class FimDaPagina(private val mudou: CountDownLatch, private val pausa: Long = 250) : InputStream() {
    private val pedacos = iterator {
        yield("""<div role="radiogroup" id="bornal-fim" style="position:absolute;top:0;left:0">""")
        repeat(VEZES) { if (!mudou.await(pausa, TimeUnit.MILLISECONDS)) yield("<p></p>") }
        yield("</div><style>#bornal-fim{display:none}</style>")
    }
    private var pedaco = "".byteInputStream()

    /** Um pedaço por leitura: juntos, eles chegariam à página de uma vez só, no fim da espera. */
    override fun read(destino: ByteArray, inicio: Int, quantos: Int): Int {
        while (pedaco.available() == 0) pedaco = if (pedacos.hasNext()) pedacos.next().byteInputStream() else return -1
        return pedaco.read(destino, inicio, quantos)
    }

    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }

    companion object {
        /** O nome que o Android dá a esse tipo de grupo. Página de livro quase nenhuma tem um. */
        const val GRUPO = "android.widget.RadioGroup"
        /** Quatro segundos ao todo. */
        const val VEZES = 16
    }
}
