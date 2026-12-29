package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeProvider
import android.webkit.WebView
import android.widget.FrameLayout
import java.io.InputStream
import java.io.SequenceInputStream

/**
 * A página do livro, que só se mostra ao leitor de tela depois de pronta e com a lista do que há nela conferida.
 *
 * O navegador embutido anota quais pedaços da página se leem de uma vez, sem olhar as partes. Anota pelo lugar de cada um na memória, e a anotação fica lá quando a página morre.
 * O pedaço que nasce no lugar de um antigo herda o que estava escrito: um parágrafo com link, tido por inteiriço, fica perfeito na tela e mudo para quem ouve.
 * As anotações só são apagadas quando muda alguma coisa numa lista já montada. É o que [FimDaPagina] provoca. O aviso dessa mudança passa por [CapaDoLivro], e é a prova de que ela aconteceu.
 * O navegador só avisa quando há um leitor de tela instalado e ligado. O robô dos testes não conta como um: com ele, a página se mostra ao fim do prazo [SEM_PROVA].
 */
@SuppressLint("ViewConstructor")
internal class FolhaDoLivro(contexto: Context, antigo: Boolean = RoupaDoLivro.navegadorAntigo(contexto)) : WebView(contexto) {
    private val fim = if (antigo) FimDaPagina.ANTIGO else FimDaPagina.NOVO
    private val acessibilidade = contexto.getSystemService(AccessibilityManager::class.java)
    private var pronta = false
    private var provada = false
    private var comecou = 0L
    /** A página que está na tela foi entregue com o fim que confere a lista. */
    @Volatile private var temFim = false
    private val mostrar = Runnable {
        pronta = true
        if (temFim) Log.i("BornalLeitor", "Página mostrada ao leitor de tela em ${SystemClock.uptimeMillis() - comecou} ms, lista conferida: $provada")
        parent?.notifySubtreeAccessibilityStateChanged(this, this, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
    }

    /** Chamado fora da linha da tela, quando o navegador pede a página. Sem leitor de tela ligado, ela segue como veio. */
    fun comFim(pagina: InputStream): InputStream {
        temFim = acessibilidade.isEnabled
        return if (temFim) SequenceInputStream(pagina, fim.codigo.byteInputStream()) else pagina
    }

    /** O navegador só começa a montar a lista quando alguém a pede: aqui ela é pedida cedo, para já existir quando o fim da página se mexer. */
    fun chegando() {
        pronta = false; provada = false; comecou = SystemClock.uptimeMillis()
        if (acessibilidade.isEnabled) super.getAccessibilityNodeProvider()
        mostrarEm(PRAZO)
    }

    fun chegou() = postVisualStateCallback(0, object : VisualStateCallback() {
        override fun onComplete(pedido: Long) { if (!pronta && !provada) mostrarEm(if (temFim) SEM_PROVA else FOLGA) }
    })

    /** Falso para o que o leitor de tela não precisa ouvir: a página que ainda não está pronta e o vaivém do fim dela. */
    fun avisou(aviso: AccessibilityEvent): Boolean {
        val doFim = temFim && aviso.className == fim.grupo && SystemClock.uptimeMillis() - comecou < VIDA_DO_FIM + PRAZO
        if (doFim && !pronta && !provada) { provada = true; mostrarEm(FOLGA) }
        return pronta && !doFim
    }

    private fun mostrarEm(prazo: Long) { removeCallbacks(mostrar); postDelayed(mostrar, prazo) }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider? {
        val lista = super.getAccessibilityNodeProvider()
        // Leitor de tela ligado com a página já aberta: ela é pedida de novo, agora com o fim que confere.
        if (pronta && !temFim && acessibilidade.isEnabled) { temFim = true; pronta = false; mostrarEm(PRAZO); post { reload() } }
        return lista.takeIf { pronta }
    }

    override fun destroy() { removeCallbacks(mostrar); super.destroy() }

    private companion object {
        const val FOLGA = 150L
        /** Página que chegou inteira e cuja lista não deu sinal é lida do jeito que estiver. */
        const val SEM_PROVA = 3_000L
        /** Página que nunca termina de chegar também. */
        const val PRAZO = 6_000L
    }
}

/** A moldura por onde passam os avisos que a página manda ao leitor de tela. */
@SuppressLint("ViewConstructor")
internal class CapaDoLivro(val folha: FolhaDoLivro) : FrameLayout(folha.context) {
    init { addView(folha, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT) }

    override fun onRequestSendAccessibilityEvent(filha: View, aviso: AccessibilityEvent): Boolean = folha.avisou(aviso) && super.onRequestSendAccessibilityEvent(filha, aviso)
}

/** Em milissegundos. */
internal const val VIDA_DO_FIM = 10_000L

/**
 * O fim que a página ganha para quem usa leitor de tela: um grupo com um traço que entra e sai da lista por alguns segundos, e depois some.
 * Não aparece na tela, não ocupa lugar e não tem nada para ser lido. É só estilo, porque o código da maioria dos livros fica desligado.
 * O item é um traço porque parágrafo vazio nem entra na lista.
 *
 * [grupo] é o nome que o Android dá a esse tipo de grupo. Página de livro quase nenhuma tem um. O de opções não tem nome no navegador de 2019, e o de abas não avisa no de hoje.
 */
internal enum class FimDaPagina(papel: String, val grupo: String) {
    ANTIGO("tablist", "android.widget.TabWidget"), NOVO("radiogroup", "android.widget.RadioGroup");

    val codigo = "<style>@keyframes bornal-fim{0%,to{visibility:visible}}@keyframes bornal-pisca{0%{visibility:visible}50%{visibility:hidden}}" +
        "#bornal-fim{position:absolute;top:0;left:0;opacity:0;pointer-events:none;visibility:hidden;animation:bornal-fim ${VIDA_DO_FIM}ms!important}" +
        "#bornal-fim>hr{margin:0;border:0;visibility:hidden;animation:bornal-pisca .5s step-end 20!important}</style>" +
        """<div role="$papel" id="bornal-fim"><hr></div>"""
}
