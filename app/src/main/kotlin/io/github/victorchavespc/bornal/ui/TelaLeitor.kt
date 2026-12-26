package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeProvider
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewOutcomeReceiver
import androidx.webkit.WebViewStartUpConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Endereco
import io.github.victorchavespc.bornal.nucleo.Paginas
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.destino
import io.github.victorchavespc.bornal.nucleo.noCelular
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executor
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** Endereço inventado, que não existe na internet: tudo o que a página pede é respondido pelo próprio livro. */
private const val SERVIDOR = "livro.bornal.invalid"

private fun endereco(caminho: String) = "https://$SERVIDOR/${Endereco.codificar(caminho)}"

private const val CAIU = "caiu"

data class PaginaAberta(val caminho: String, val titulo: String)

/** [abrirLivro] é chamado fora da tela, a cada pedido: o livro pode ter sido trocado por uma versão nova. */
@Composable
fun TelaLeitor(
    nomeDoLivro: String, primeira: String, letra: Int, marcadas: Set<String>, abrirLivro: () -> Paginas,
    aoVoltar: () -> Unit, aoMudarLetra: (Int) -> Unit, aoMarcar: ((PaginaAberta) -> Unit)?, aoAbrirFora: (String) -> Unit, aoAbrirArquivo: (String) -> Unit,
) {
    var pagina by remember { mutableStateOf(PaginaAberta(primeira, "")) }
    var tela by remember { mutableStateOf<WebView?>(null) }
    var procurando by rememberSaveable { mutableStateOf(false) }
    var mudandoLetra by rememberSaveable { mutableStateOf(false) }
    var consulta by rememberSaveable { mutableStateOf("") }
    var contagem by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var fora by remember { mutableStateOf<String?>(null) }
    var voltaNoLivro by remember { mutableStateOf(false) }
    val memoria = rememberSaveable { Bundle() }
    // Página pesada demais derruba a peça que a desenha, não o app: tenta de novo e, se insistir em cair, sai do livro.
    var quedas by remember { mutableIntStateOf(0) }
    // A página de wiki segue por trás da barra de gestos e tem folga no fim. A dos outros livros pode ter botões no pé: para acima da barra.
    var ateOFim by remember { mutableStateOf(false) }
    fun fecharBusca() { procurando = false; consulta = ""; contagem = null; tela?.clearMatches() }
    BackHandler(enabled = voltaNoLivro) { tela?.goBack() }
    BackHandler(enabled = procurando) { fecharBusca() }
    val vermelha = LocalLuzVermelha.current
    val paleta = LocalPaleta.current
    val roupa = remember(paleta) { RoupaDoLivro.estilo(paleta) }
    val roupaDeAgora by rememberUpdatedState(roupa)
    val fundo = MaterialTheme.colorScheme.background.toArgb()

    Moldura(
        pagina.titulo.ifEmpty { nomeDoLivro }, aoVoltar,
        acoes = {
            val marcada = pagina.caminho in marcadas
            if (aoMarcar != null) BotaoRedondo(if (marcada) R.drawable.ic_marcado else R.drawable.ic_marcador, stringResource(if (marcada) R.string.leitor_desmarcar else R.string.leitor_marcar), ligado = marcada) { aoMarcar(pagina) }
            BotaoRedondo(R.drawable.ic_letra, stringResource(R.string.leitor_letra), ligado = mudandoLetra) { fecharBusca(); mudandoLetra = !mudandoLetra }
            if (!procurando) BotaoRedondo(R.drawable.ic_buscar, stringResource(R.string.leitor_procurar)) { mudandoLetra = false; procurando = true }
        },
        rodape = when {
            procurando -> ({
                BarraDeProcura(
                    consulta, stringResource(R.string.leitor_procurar), contagem?.let { (atual, total) -> if (total == 0) stringResource(R.string.leitor_nenhum) else stringResource(R.string.leitor_contagem, atual + 1, total) },
                    { consulta = it; if (it.isEmpty()) { contagem = null; tela?.clearMatches() } else tela?.findAllAsync(it) }, { tela?.findNext(it) }, ::fecharBusca,
                )
            })
            mudandoLetra -> ({ ReguaDaLetra(letra, aoMudarLetra) })
            else -> null
        },
        botoesAoLado = false,
    ) {
        Box(if (procurando || mudandoLetra || ateOFim) Modifier.fillMaxSize() else Modifier.fillMaxSize().navigationBarsPadding()) {
            key(quedas) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { contexto ->
                        criarTela(contexto, abrirLivro, { roupaDeAgora }, { caminho, titulo -> pagina = PaginaAberta(caminho, titulo) }, { fora = it }, aoAbrirArquivo, { voltaNoLivro = it }, { memoria.clear(); voltaNoLivro = false; if (quedas < 2) quedas++ else aoVoltar() })?.also { nova ->
                            nova.setFindListener { atual, total, pronto -> if (pronto) contagem = atual to total }
                            tela = nova; ateOFim = !nova.settings.javaScriptEnabled
                            SemSaida.trancar(contexto) { if (tela === nova && (memoria.isEmpty || nova.restoreState(memoria) == null)) nova.loadUrl(endereco(runCatching { abrirLivro().destino(pagina.caminho) }.getOrDefault(pagina.caminho))) }
                        } ?: android.widget.TextView(contexto).apply { setText(R.string.leitor_sem_webview); setPadding(48, 48, 48, 48) }
                    },
                    update = { vista ->
                        (vista as? WebView)?.settings?.textZoom = letra
                        // Sem isto a tela pisca em branco antes de a página chegar. É também o papel da página que não diz a cor do seu.
                        vista.setBackgroundColor(fundo)
                        vista.setLayerType(if (vermelha) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE, if (vermelha) SO_VERMELHO else null)
                    },
                    onRelease = { vista ->
                        if (tela === vista) tela = null
                        (vista as? WebView)?.run { if (tag != CAIU) saveState(memoria); destroy() }
                    },
                )
            }
        }
    }
    fora?.let { link ->
        Confirmar(stringResource(R.string.leitor_fora_titulo), stringResource(R.string.leitor_fora_abrir), { fora = null }, link, perigo = false) { fora = null; aoAbrirFora(link) }
    }
    // A roupa vai escrita na página entregue: ao mudar, é preciso pedir a página de novo.
    var roupaDaPagina by remember { mutableStateOf(roupa) }
    LaunchedEffect(roupa) { if (roupaDaPagina != roupa) { roupaDaPagina = roupa; tela?.reload() } }
}

/** O tamanho da letra, numa régua ao alcance do polegar. A página muda junto com o dedo. */
@Composable
private fun ReguaDaLetra(letra: Int, aoMudar: (Int) -> Unit) = Surface(Modifier.fillMaxWidth(), CircleShape, MaterialTheme.colorScheme.surfaceContainerHigh) {
    Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        val nome = stringResource(R.string.leitor_letra)
        Text("A", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleSmall)
        Regua(letra.toFloat(), nome, Modifier.weight(1f).semantics { stateDescription = "$letra%" }, MENOR_LETRA.toFloat()..MAIOR_LETRA.toFloat(), (MAIOR_LETRA - MENOR_LETRA) / PASSO_DA_LETRA - 1) {
            aoMudar(MENOR_LETRA + ((it - MENOR_LETRA) / PASSO_DA_LETRA).roundToInt() * PASSO_DA_LETRA)
        }
        Text("A", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.headlineMedium)
    }
}

private const val MENOR_LETRA = 70
private const val MAIOR_LETRA = 250
private const val PASSO_DA_LETRA = 15

/** Joga toda a luz da página para o vermelho. */
private val SO_VERMELHO = Paint().apply {
    colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0.299f, 0.587f, 0.114f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
}

/** Sem conexão com nada de fora, mesmo que a página tente por código. */
private const val SO_O_LIVRO = "default-src 'self' data: blob: 'unsafe-inline' 'unsafe-eval'; connect-src 'self' data: blob:; form-action 'self'; webrtc 'block'"

/**
 * O filtro de pedidos não vê tudo: o navegador abre conexões por conta própria (preconnect, páginas adiantadas, conversa por voz e vídeo).
 * Aqui elas são mandadas para uma porta do próprio aparelho que nenhum app pode abrir. O que o livro responde não passa por ela.
 */
private object SemSaida {
    private const val LUGAR_NENHUM = "http://127.0.0.1:9"
    /** Voz e vídeo entre navegadores não usam esse desvio: saem de cena antes de a página começar. */
    private const val SEM_CONVERSA = "for (const nome of ['RTCPeerConnection', 'webkitRTCPeerConnection', 'WebTransport']) delete window[nome];"
    private var trancado = false

    val possivel: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    /** Nenhuma página abre antes de a tranca valer. */
    fun trancar(contexto: Context, depois: () -> Unit) {
        if (trancado) return depois()
        val regra = ProxyConfig.Builder().addProxyRule(LUGAR_NENHUM).removeImplicitRules().build()
        ProxyController.getInstance().setProxyOverride(regra, ContextCompat.getMainExecutor(contexto)) { trancado = true; depois() }
    }

    /** Falso no navegador embutido antigo demais: aí o livro abre sem código nenhum. */
    fun semConversa(tela: WebView): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
        WebViewCompat.addDocumentStartJavaScript(tela, SEM_CONVERSA, setOf("*"))
        return true
    }
}

/**
 * A página só se mostra ao leitor de tela depois de pronta. O navegador embutido só monta a lista do que há nela quando alguém a pede,
 * e o que vem com o Android 15 guarda cópia de cada pedaço que entrega: quem perguntava no meio da montagem recebia a página sem as palavras,
 * e assim ela ficava, perfeita na tela e muda. Aqui a lista é pedida assim que a página começa a chegar, e entregue só no fim.
 */
private class Folha(contexto: Context) : WebView(contexto) {
    private val acessibilidade = contexto.getSystemService(AccessibilityManager::class.java)
    private var pedida = false
    private var pronta = false
    private val mostrar = Runnable { pronta = true; parent?.notifySubtreeAccessibilityStateChanged(this, this, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) }

    fun chegando() { pronta = false; if (acessibilidade.isEnabled) getAccessibilityNodeProvider(); mostrarEm(PRAZO) }

    /** Chegou, mas falta desenhar, e a lista vai atrás do desenho. */
    fun chegou() = postVisualStateCallback(0, object : VisualStateCallback() {
        override fun onComplete(pedido: Long) { if (!pronta) mostrarEm(FOLGA) }
    })

    private fun mostrarEm(prazo: Long) { removeCallbacks(mostrar); postDelayed(mostrar, prazo) }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider? {
        val lista = super.getAccessibilityNodeProvider()
        // Leitor de tela ligado com a página já aberta: a montagem começa só agora.
        if (!pedida) { pedida = true; if (pronta) { pronta = false; mostrarEm(FOLGA) } }
        return lista.takeIf { pronta }
    }

    override fun destroy() { removeCallbacks(mostrar); super.destroy() }

    private companion object {
        const val FOLGA = 500L
        /** Página que nunca termina de chegar é lida do jeito que estiver. */
        const val PRAZO = 6_000L
    }
}

private var ligado = false

/**
 * Liga o navegador embutido do Android antes da hora, em pedaços e já com a tranca.
 * Ligado só quando a página abre, ele seguraria a passagem de tela por uma fração de segundo que se nota.
 */
fun ligarLeitor(contexto: Context) {
    if (ligado) return
    ligado = true
    val aplicacao = contexto.applicationContext
    // Aparelho sem esse componente: o erro fica para a tela do livro, que sabe explicar.
    val aoLado = Executor { tarefa -> thread(name = "leitor") { runCatching { tarefa.run() }.onFailure { Log.w("Leitor", "O navegador embutido não ligou antes da hora", it) } } }
    WebViewCompat.startUpWebView(aplicacao, WebViewStartUpConfig.Builder(aoLado).build(), WebViewOutcomeReceiver { if (SemSaida.possivel) SemSaida.trancar(aplicacao) {} })
}

/** Nulo quando o aparelho está sem o componente que mostra páginas, ou com um que não dá para trancar. */
@SuppressLint("SetJavaScriptEnabled")
private fun criarTela(
    contexto: Context, abrirLivro: () -> Paginas, roupa: () -> String, aoMudarPagina: (String, String) -> Unit,
    aoSairDoLivro: (String) -> Unit, aoAbrirArquivo: (String) -> Unit, aoAndar: (Boolean) -> Unit, aoCair: () -> Unit,
): WebView? {
    val tela = try {
        // Tema claro sempre: livro que tem modo escuro próprio o ligaria sozinho, e RoupaDoLivro o deixaria claro de novo.
        Folha(ContextThemeWrapper(contexto, android.R.style.Theme_Material_Light_NoActionBar))
    } catch (_: RuntimeException) {
        return null
    }
    if (!SemSaida.possivel) return null
    // Sem dizer que ocupa a tela, ela informa altura zero à página: à noite, o que sobrava abaixo do texto ficava branco.
    tela.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    val codigo = SemSaida.semConversa(tela) && runCatching { abrirLivro().precisaDeCodigo }.getOrDefault(false)
    tela.settings.apply {
        javaScriptEnabled = codigo
        domStorageEnabled = codigo
        allowFileAccess = false
        allowContentAccess = false
        blockNetworkLoads = true
        safeBrowsingEnabled = false
        cacheMode = WebSettings.LOAD_NO_CACHE
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        setGeolocationEnabled(false)
    }
    // O código de um livro também não pode deixar um ajudante trabalhando por fora destas regras.
    ServiceWorkerController.getInstance().run {
        serviceWorkerWebSettings.blockNetworkLoads = true
        setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(pedido: WebResourceRequest): WebResourceResponse = responder(contexto, pedido, abrirLivro, "")
        })
    }
    tela.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(vista: WebView, pedido: WebResourceRequest): WebResourceResponse = responder(contexto, pedido, abrirLivro, roupa())

        override fun shouldOverrideUrlLoading(vista: WebView, pedido: WebResourceRequest): Boolean {
            val link = pedido.url
            if (link.host != SERVIDOR) {
                if (link.scheme == "https" || link.scheme == "http") aoSairDoLivro(link.toString())
                return true
            }
            val pedida = Endereco.decodificar(link.encodedPath.orEmpty())
            val caminho = runCatching { abrirLivro().destino(pedida) }.getOrDefault(pedida)
            // A tela de páginas não sabe mostrar PDF: ele abre no leitor próprio.
            val tipo = (runCatching { abrirLivro().responder(caminho) }.getOrNull() as? Resposta.Pagina)?.tipo.orEmpty()
            if (tipo.startsWith("application/pdf")) { aoAbrirArquivo(caminho); return true }
            if (caminho == pedida || !pedido.isForMainFrame) return false
            // Vai direto à página do apelido. Uma página vazia só para levar à outra pisca, e no Android 15 a segunda às vezes chega muda ao leitor de tela.
            vista.loadUrl(link.buildUpon().encodedPath("/" + Endereco.codificar(caminho)).build().toString())
            return true
        }

        override fun onPageStarted(vista: WebView, url: String, figura: Bitmap?) = tela.chegando()

        override fun doUpdateVisitedHistory(vista: WebView, url: String, recarga: Boolean) {
            aoAndar(vista.canGoBack())
        }

        override fun onPageFinished(vista: WebView, url: String) {
            val caminho = Endereco.decodificar(android.net.Uri.parse(url).encodedPath.orEmpty())
            val titulo = runCatching { abrirLivro().tituloDe(caminho) }.getOrNull() ?: vista.title.orEmpty().takeUnless { it.startsWith(SERVIDOR) }.orEmpty()
            aoMudarPagina(caminho, titulo)
            aoAndar(vista.canGoBack())
            tela.chegou()
        }

        override fun onRenderProcessGone(vista: WebView, detalhe: RenderProcessGoneDetail): Boolean {
            Log.w("BornalLeitor", "A página parou de ser desenhada; travou: ${detalhe.didCrash()}")
            vista.tag = CAIU
            aoCair()
            return true
        }
    }
    return tela
}

/** Responde sempre: nenhum pedido segue para a rede. */
private fun responder(contexto: Context, pedido: WebResourceRequest, abrirLivro: () -> Paginas, roupa: String): WebResourceResponse {
    if (pedido.url.host != SERVIDOR) return semPagina(contexto, pedido, roupa)
    return try {
        val caminho = Endereco.decodificar(pedido.url.encodedPath.orEmpty())
        RoupaDoLivro.letra(contexto, caminho)?.let { return it }
        val livro = abrirLivro()
        var resposta = livro.responder(caminho)
        if (resposta is Resposta.Desvio) {
            val destino = livro.destino(resposta.caminho)
            resposta = livro.responder(destino)
            // A tela não aceita desvio na resposta. Quem ainda chega aqui por um apelido é levado ao endereço certo, para os links da página funcionarem.
            if (pedido.isForMainFrame && resposta is Resposta.Pagina) return pagina("text/html", "<meta http-equiv=\"refresh\" content=\"0;url=${endereco(destino)}\">".toByteArray())
        }
        // Página dentro de página já é vestida pela de fora.
        val achada = (resposta as? Resposta.Pagina ?: return semPagina(contexto, pedido, roupa)).let { if (pedido.isForMainFrame) it.noCelular(roupa) else it }
        WebResourceResponse(achada.tipo.substringBefore(';').trim(), "UTF-8", 200, "OK", CABECALHOS, achada.abrir())
    } catch (_: IOException) {
        semPagina(contexto, pedido, roupa)
    }
}

private val CABECALHOS = mapOf("Content-Security-Policy" to SO_O_LIVRO, "Referrer-Policy" to "no-referrer")

private fun pagina(tipo: String, corpo: ByteArray, codigo: Int = 200, motivo: String = "OK") = WebResourceResponse(tipo, "UTF-8", codigo, motivo, CABECALHOS, ByteArrayInputStream(corpo) as InputStream)

private fun semPagina(contexto: Context, pedido: WebResourceRequest, roupa: String): WebResourceResponse {
    val texto = if (pedido.isForMainFrame) "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width\">$roupa</head><body class=\"mediawiki\"><p style=\"font-size:20px;line-height:1.5;margin:1.2em 0\">${contexto.getString(R.string.leitor_sem_pagina)}</p></body></html>" else ""
    return pagina("text/html", texto.toByteArray(), 404, "Not Found")
}
