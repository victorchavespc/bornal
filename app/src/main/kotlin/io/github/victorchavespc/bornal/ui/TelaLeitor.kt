package io.github.victorchavespc.bornal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Endereco
import io.github.victorchavespc.bornal.nucleo.Paginas
import io.github.victorchavespc.bornal.nucleo.Resposta
import io.github.victorchavespc.bornal.nucleo.noCelular
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream

/** Endereço inventado, que não existe na internet: tudo o que a página pede é respondido pelo próprio livro. */
private const val SERVIDOR = "livro.bornal.invalid"

private fun endereco(caminho: String) = "https://$SERVIDOR/${Endereco.codificar(caminho)}"

private const val CAIU = "caiu"

data class PaginaAberta(val caminho: String, val titulo: String)

/** [abrirLivro] é chamado fora da tela, a cada pedido: o livro pode ter sido trocado por uma versão nova. */
@OptIn(ExperimentalMaterial3Api::class)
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
    fun fecharBusca() { procurando = false; consulta = ""; contagem = null; tela?.clearMatches() }
    BackHandler(enabled = voltaNoLivro) { tela?.goBack() }
    BackHandler(enabled = procurando) { fecharBusca() }
    val escuro = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val vermelha = LocalLuzVermelha.current

    Scaffold(
        topBar = {
            if (procurando) BarraDeBusca(consulta, contagem, { consulta = it; if (it.isEmpty()) { contagem = null; tela?.clearMatches() } else tela?.findAllAsync(it) }, { tela?.findNext(it) }, ::fecharBusca)
            else TopAppBar(
                title = { Text(pagina.titulo.ifEmpty { nomeDoLivro }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = aoVoltar) { Icon(painterResource(R.drawable.ic_voltar), stringResource(R.string.voltar)) } },
                actions = {
                    val marcada = pagina.caminho in marcadas
                    if (aoMarcar != null) IconButton(onClick = { aoMarcar(pagina) }) { Icon(painterResource(if (marcada) R.drawable.ic_marcado else R.drawable.ic_marcador), stringResource(if (marcada) R.string.leitor_desmarcar else R.string.leitor_marcar)) }
                    IconButton(onClick = { mudandoLetra = !mudandoLetra }) { Icon(painterResource(R.drawable.ic_letra), stringResource(R.string.leitor_letra)) }
                    IconButton(onClick = { procurando = true }) { Icon(painterResource(R.drawable.ic_buscar), stringResource(R.string.leitor_procurar)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { margens ->
        Column(Modifier.fillMaxSize().padding(margens).imePadding()) {
            if (mudandoLetra) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { aoMudarLetra((letra - PASSO_DA_LETRA).coerceAtLeast(MENOR_LETRA)) }, enabled = letra > MENOR_LETRA) { Text(stringResource(R.string.leitor_menor)) }
                Text("$letra%", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(onClick = { aoMudarLetra((letra + PASSO_DA_LETRA).coerceAtMost(MAIOR_LETRA)) }, enabled = letra < MAIOR_LETRA) { Text(stringResource(R.string.leitor_maior)) }
            }
            key(quedas) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { contexto ->
                        criarTela(contexto, abrirLivro, { escuro }, { caminho, titulo -> pagina = PaginaAberta(caminho, titulo) }, { fora = it }, aoAbrirArquivo, { voltaNoLivro = it }, { memoria.clear(); voltaNoLivro = false; if (quedas < 2) quedas++ else aoVoltar() })?.also { nova ->
                            nova.setFindListener { atual, total, pronto -> if (pronto) contagem = atual to total }
                            tela = nova
                            SemSaida.trancar(contexto) { if (tela === nova && (memoria.isEmpty || nova.restoreState(memoria) == null)) nova.loadUrl(endereco(pagina.caminho)) }
                        } ?: android.widget.TextView(contexto).apply { setText(R.string.leitor_sem_webview); setPadding(48, 48, 48, 48) }
                    },
                    update = { vista ->
                        (vista as? WebView)?.settings?.textZoom = letra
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
        AlertDialog(
            onDismissRequest = { fora = null }, title = { Text(stringResource(R.string.leitor_fora_titulo)) }, text = { Text(link) },
            confirmButton = { TextButton(onClick = { fora = null; aoAbrirFora(link) }) { Text(stringResource(R.string.leitor_fora_abrir)) } },
            dismissButton = { TextButton(onClick = { fora = null }) { Text(stringResource(R.string.cancelar)) } },
        )
    }
    // A aparência faz parte da página entregue: ao mudar, é preciso pedir de novo.
    var aparenciaDaPagina by remember { mutableStateOf(escuro) }
    LaunchedEffect(escuro) { if (aparenciaDaPagina != escuro) { aparenciaDaPagina = escuro; tela?.reload() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarraDeBusca(consulta: String, contagem: Pair<Int, Int>?, aoMudar: (String) -> Unit, aoAndar: (Boolean) -> Unit, aoFechar: () -> Unit) = TopAppBar(
    title = {
        OutlinedTextField(
            value = consulta, onValueChange = aoMudar, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.leitor_procurar)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { aoAndar(true) }),
        )
    },
    navigationIcon = { IconButton(onClick = aoFechar) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.fechar)) } },
    actions = {
        contagem?.let { (atual, total) -> Text(if (total == 0) stringResource(R.string.leitor_nenhum) else stringResource(R.string.leitor_contagem, atual + 1, total), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall) }
        IconButton(onClick = { aoAndar(false) }) { Icon(painterResource(R.drawable.ic_acima), stringResource(R.string.leitor_anterior)) }
        IconButton(onClick = { aoAndar(true) }) { Icon(painterResource(R.drawable.ic_abaixo), stringResource(R.string.leitor_proximo)) }
    },
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
)

private const val MENOR_LETRA = 70
private const val MAIOR_LETRA = 250
private const val PASSO_DA_LETRA = 15

/** Joga toda a luz da página para o vermelho. */
private val SO_VERMELHO = Paint().apply {
    colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0.299f, 0.587f, 0.114f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
}

/** Página escura sem depender do livro: inverte as cores e desinverte as figuras. */
private const val ESTILO_ESCURO = "<style>html{filter:invert(1) hue-rotate(180deg);background:#fff}img,video,svg image,.mwe-math-element{filter:invert(1) hue-rotate(180deg)}</style>"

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

/** Nulo quando o aparelho está sem o componente que mostra páginas, ou com um que não dá para trancar. */
@SuppressLint("SetJavaScriptEnabled")
private fun criarTela(
    contexto: Context, abrirLivro: () -> Paginas, escuro: () -> Boolean, aoMudarPagina: (String, String) -> Unit,
    aoSairDoLivro: (String) -> Unit, aoAbrirArquivo: (String) -> Unit, aoAndar: (Boolean) -> Unit, aoCair: () -> Unit,
): WebView? {
    val tela = try {
        WebView(contexto)
    } catch (_: RuntimeException) {
        return null
    }
    if (!SemSaida.possivel) return null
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
            override fun shouldInterceptRequest(pedido: WebResourceRequest): WebResourceResponse = responder(contexto, pedido, abrirLivro, false)
        })
    }
    tela.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(vista: WebView, pedido: WebResourceRequest): WebResourceResponse = responder(contexto, pedido, abrirLivro, escuro())

        override fun shouldOverrideUrlLoading(vista: WebView, pedido: WebResourceRequest): Boolean {
            val link = pedido.url
            if (link.host != SERVIDOR) {
                if (link.scheme == "https" || link.scheme == "http") aoSairDoLivro(link.toString())
                return true
            }
            // A tela de páginas não sabe mostrar PDF: ele abre no leitor próprio.
            val caminho = Endereco.decodificar(link.encodedPath.orEmpty())
            val tipo = (runCatching { abrirLivro().responder(caminho) }.getOrNull() as? Resposta.Pagina)?.tipo.orEmpty()
            if (tipo.startsWith("application/pdf")) { aoAbrirArquivo(caminho); return true }
            return false
        }

        override fun doUpdateVisitedHistory(vista: WebView, url: String, recarga: Boolean) {
            aoAndar(vista.canGoBack())
        }

        override fun onPageFinished(vista: WebView, url: String) {
            val caminho = Endereco.decodificar(android.net.Uri.parse(url).encodedPath.orEmpty())
            val titulo = runCatching { abrirLivro().tituloDe(caminho) }.getOrNull() ?: vista.title.orEmpty().takeUnless { it.startsWith(SERVIDOR) }.orEmpty()
            aoMudarPagina(caminho, titulo)
            aoAndar(vista.canGoBack())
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
private fun responder(contexto: Context, pedido: WebResourceRequest, abrirLivro: () -> Paginas, escuro: Boolean): WebResourceResponse {
    if (pedido.url.host != SERVIDOR) return semPagina(contexto, pedido)
    return try {
        val livro = abrirLivro()
        var caminho = Endereco.decodificar(pedido.url.encodedPath.orEmpty())
        var resposta = livro.responder(caminho)
        if (resposta is Resposta.Desvio && pedido.isForMainFrame) {
            // A tela não aceita desvio na resposta; a própria página leva ao endereço certo, para os links dela funcionarem.
            return pagina("text/html", "<meta http-equiv=\"refresh\" content=\"0;url=${endereco(resposta.caminho)}\">".toByteArray())
        }
        repeat(4) { (resposta as? Resposta.Desvio)?.let { caminho = it.caminho; resposta = livro.responder(caminho) } }
        val achada = (resposta as? Resposta.Pagina ?: return semPagina(contexto, pedido)).let { if (pedido.isForMainFrame) it.noCelular() else it }
        val tipo = achada.tipo.substringBefore(';').trim()
        val corpo = if (escuro && tipo == "text/html") SequenceInputStream(achada.abrir(), ESTILO_ESCURO.byteInputStream()) else achada.abrir()
        WebResourceResponse(tipo, "UTF-8", 200, "OK", CABECALHOS, corpo)
    } catch (_: IOException) {
        semPagina(contexto, pedido)
    }
}

private val CABECALHOS = mapOf("Content-Security-Policy" to SO_O_LIVRO, "Referrer-Policy" to "no-referrer")

private fun pagina(tipo: String, corpo: ByteArray, codigo: Int = 200, motivo: String = "OK") = WebResourceResponse(tipo, "UTF-8", codigo, motivo, CABECALHOS, ByteArrayInputStream(corpo) as InputStream)

private fun semPagina(contexto: Context, pedido: WebResourceRequest): WebResourceResponse {
    val texto = if (pedido.isForMainFrame) "<meta name=\"viewport\" content=\"width=device-width\"><p style=\"font:20px sans-serif;margin:2em\">${contexto.getString(R.string.leitor_sem_pagina)}</p>" else ""
    return pagina("text/html", texto.toByteArray(), 404, "Not Found")
}
