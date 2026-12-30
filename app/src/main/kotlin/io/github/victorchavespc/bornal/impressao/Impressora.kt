package io.github.victorchavespc.bornal.impressao

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintManager
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.victorchavespc.bornal.farol.RoupaDaPagina

/** Entrega a página à tela de impressão do Android, que também salva em PDF onde a pessoa escolher. O Bornal não grava nada. */
internal object Impressora {
    private const val LUGAR = "https://bornal.invalid/"

    /** Quem segura cada página até a impressão acabar. Sem isto o Android pode jogá-la fora enquanto ela carrega, e o botão não faria nada. */
    private val emUso = mutableSetOf<WebView>()

    private fun soltar(pagina: WebView) { if (emUso.remove(pagina)) pagina.destroy() }

    /** Alguns aparelhos vêm sem impressão: neles o botão não aparece. */
    fun existe(contexto: Context): Boolean = contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_PRINTING)

    /** Falso quando o aparelho está sem o componente que mostra páginas. */
    fun imprimir(janela: Activity, impresso: Impresso): Boolean = runCatching {
        val roupa = RoupaDaPagina(janela.applicationContext)
        val pagina = WebView(janela)
        pagina.settings.apply { javaScriptEnabled = false; allowFileAccess = false; allowContentAccess = false; blockNetworkLoads = true }
        pagina.webViewClient = object : WebViewClient() {
            private var pedida = false

            override fun shouldInterceptRequest(vista: WebView, pedido: WebResourceRequest) = resposta(roupa, pedido)

            override fun shouldOverrideUrlLoading(vista: WebView, pedido: WebResourceRequest) = true

            override fun onPageFinished(vista: WebView, url: String) {
                if (pedida) return
                pedida = true
                if (janela.isFinishing || janela.isDestroyed) return soltar(vista)
                val folha = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME).build()
                janela.getSystemService(PrintManager::class.java).print(impresso.nome, ComMargem(vista.createPrintDocumentAdapter(impresso.nome)) { soltar(vista) }, folha)
            }
        }
        emUso += pagina
        pagina.loadDataWithBaseURL(LUGAR, impresso.pagina, "text/html", "utf-8", null)
    }.onFailure { Log.w("Impressora", "Não deu para imprimir", it) }.isSuccess
}

/** Só as letras do app saem daqui; o resto não existe, e nada vai à internet. Nulo deixa passar a própria página: o navegador antigo não pergunta por ela, o novo pergunta. */
internal fun resposta(roupa: RoupaDaPagina, pedido: WebResourceRequest): WebResourceResponse? {
    if (pedido.isForMainFrame) return null
    val letra = pedido.url.path.orEmpty().removePrefix("/letras/").let(roupa::letra) ?: return WebResourceResponse("text/plain", "utf-8", 404, "Nada", emptyMap(), ByteArray(0).inputStream())
    return WebResourceResponse(letra.tipo, null, letra.abrir(0))
}

/** Sem isto o PDF sai sem margem nenhuma, e o texto encostaria na beira da folha. [aoFim] solta a página, que precisa viver até a impressão acabar. */
private class ComMargem(private val pagina: PrintDocumentAdapter, private val aoFim: () -> Unit) : PrintDocumentAdapter() {
    override fun onStart() = pagina.onStart()

    override fun onLayout(antes: PrintAttributes?, agora: PrintAttributes, cancelar: CancellationSignal?, resposta: LayoutResultCallback?, extras: Bundle?) =
        pagina.onLayout(antes, comMargem(agora), cancelar, resposta, extras)

    override fun onWrite(paginas: Array<out PageRange>?, destino: ParcelFileDescriptor?, cancelar: CancellationSignal?, resposta: WriteResultCallback?) = pagina.onWrite(paginas, destino, cancelar, resposta)

    override fun onFinish() { pagina.onFinish(); aoFim() }
}

/** Margem em milésimos de polegada: 16 mm, que também deixam lugar para furar. Se a impressora pede mais, vale a dela. */
private const val MARGEM = 630

/** O navegador novo troca pontos da impressora por pontos de letra (72 por polegada) na conta da margem: a 300, os 16 mm viravam 67. Com 72 as duas contas dão igual, e letra e figura são traço, não foto: nada perde nitidez. */
private const val PONTOS = 72

internal fun comMargem(folha: PrintAttributes): PrintAttributes {
    val medida = folha.mediaSize ?: return folha
    val dela = folha.minMargins ?: PrintAttributes.Margins.NO_MARGINS
    val margem = PrintAttributes.Margins(maxOf(dela.leftMils, MARGEM), maxOf(dela.topMils, MARGEM), maxOf(dela.rightMils, MARGEM), maxOf(dela.bottomMils, MARGEM))
    return PrintAttributes.Builder().setMediaSize(medida).setResolution(PrintAttributes.Resolution("bornal", "bornal", PONTOS, PONTOS)).setMinMargins(margem).apply {
        if (folha.colorMode != 0) setColorMode(folha.colorMode)
        if (folha.duplexMode != 0) setDuplexMode(folha.duplexMode)
    }.build()
}
