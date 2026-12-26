package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.EntradaDoZip
import io.github.victorchavespc.bornal.nucleo.LinhaAchada
import io.github.victorchavespc.bornal.nucleo.NoDoZip
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Moldura das telas que cuidam da própria rolagem. */
@Composable
fun TelaLivre(titulo: String, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}, rodape: (@Composable ColumnScope.() -> Unit)? = null, conteudo: @Composable () -> Unit) =
    Moldura(titulo, aoVoltar, acoes, rodape = rodape, botoesAoLado = false) { Box(if (rodape == null) Modifier.fillMaxSize().navigationBarsPadding() else Modifier.fillMaxSize()) { conteudo() } }

/** Procurar dentro do que está aberto: embaixo, logo acima do teclado. [achados] já escrito; nulo enquanto não há busca. */
@Composable
fun BarraDeProcura(consulta: String, dica: String, achados: String?, aoMudar: (String) -> Unit, aoAndar: (paraFrente: Boolean) -> Unit, aoFechar: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    if (achados != null) Text(achados, Modifier.padding(horizontal = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    CampoDeConversa(consulta, dica, Modifier.focusRequester(foco), linhas = 1, aoEnviar = { aoAndar(true) }, aoMudar = aoMudar) {
        IconButton({ aoAndar(false) }, enabled = achados != null) { Icon(painterResource(R.drawable.ic_acima), stringResource(R.string.leitor_anterior)) }
        IconButton({ aoAndar(true) }, enabled = achados != null) { Icon(painterResource(R.drawable.ic_abaixo), stringResource(R.string.leitor_proximo)) }
        IconButton(aoFechar) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.fechar)) }
    }
}

/** Um PDF aberto. O Android só deixa uma página aberta por vez, daí a trava. */
class PdfAberto(descritor: ParcelFileDescriptor) : Closeable {
    private val pdf = PdfRenderer(descritor)
    private val trava = Mutex()
    private val fechado = AtomicBoolean(false)
    val paginas: Int = pdf.pageCount

    /** Altura dividida pela largura. */
    suspend fun formato(numero: Int): Float = trava.withLock { withContext(Dispatchers.IO) { pdf.openPage(numero).use { it.height.toFloat() / it.width.coerceAtLeast(1) } } }

    suspend fun desenhar(numero: Int, largura: Int): Bitmap = trava.withLock {
        withContext(Dispatchers.IO) {
            pdf.openPage(numero).use { pagina ->
                val l = largura.coerceIn(1, MAIOR_LARGURA)
                val imagem = Bitmap.createBitmap(l, (l.toLong() * pagina.height / pagina.width.coerceAtLeast(1)).toInt().coerceIn(1, MAIOR_ALTURA), Bitmap.Config.ARGB_8888)
                imagem.eraseColor(android.graphics.Color.WHITE)
                pagina.render(imagem, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                imagem
            }
        }
    }

    suspend fun contem(numero: Int, texto: String): Boolean = trava.withLock { withContext(Dispatchers.IO) { pdf.openPage(numero).use { it.searchText(texto).isNotEmpty() } } }

    /** Espera a folha que está sendo desenhada: fechar no meio derruba o app. */
    @OptIn(DelicateCoroutinesApi::class)
    override fun close() {
        if (fechado.compareAndSet(false, true)) GlobalScope.launch(Dispatchers.IO) { trava.withLock { pdf.close() } }
    }

    private companion object {
        const val MAIOR_LARGURA = 2400
        const val MAIOR_ALTURA = 6000
    }
}

/** Fundo escuro ou vermelho também no papel branco do PDF e da imagem. */
@Composable
private fun filtroDaAparencia(inverter: Boolean): ColorFilter? {
    val escuro = MaterialTheme.colorScheme.background.red < 0.5f
    return when {
        LocalLuzVermelha.current -> (if (inverter) -1f to 255f else 1f to 0f).let { (s, d) -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(0.299f * s, 0.587f * s, 0.114f * s, 0f, d, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
        escuro && inverter -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        else -> null
    }
}

/** Dois dedos aumentam; um dedo continua rolando. */
private fun Modifier.beliscar(aoMudar: (Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val evento = awaitPointerEvent(PointerEventPass.Initial)
            if (evento.changes.count { it.pressed } > 1) { aoMudar(evento.calculateZoom()); evento.changes.forEach { it.consume() } }
        } while (evento.changes.any { it.pressed })
    }
}

@Composable
fun TelaPdf(titulo: String, pdf: PdfAberto, primeira: Int, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}) {
    val lista = rememberLazyListState(primeira.coerceIn(0, (pdf.paginas - 1).coerceAtLeast(0)))
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var procurando by rememberSaveable { mutableStateOf(false) }
    var consulta by rememberSaveable { mutableStateOf("") }
    val achadas by produceState<List<Int>?>(null, consulta) {
        value = null
        if (consulta.trim().length > 1) {
            kotlinx.coroutines.delay(ESPERA_DA_DIGITACAO)
            value = (0 until pdf.paginas).filter { pdf.contem(it, consulta.trim()) }
        }
    }
    val escopo = rememberCoroutineScope()
    val atual by remember { derivedStateOf { lista.firstVisibleItemIndex + 1 } }
    fun irPara(paraFrente: Boolean) {
        val paginas = achadas.orEmpty()
        val alvo = if (paraFrente) paginas.firstOrNull { it > lista.firstVisibleItemIndex } ?: paginas.firstOrNull() else paginas.lastOrNull { it < lista.firstVisibleItemIndex } ?: paginas.lastOrNull()
        if (alvo != null) escopo.launch { lista.scrollToItem(alvo) }
    }
    LaunchedEffect(achadas) { achadas?.let { paginas -> if (paginas.isNotEmpty() && lista.firstVisibleItemIndex !in paginas) irPara(true) } }
    TelaLivre(
        titulo, aoVoltar,
        acoes = {
            if (!procurando) BotaoRedondo(R.drawable.ic_buscar, stringResource(R.string.pdf_procurar)) { procurando = true }
            acoes()
        },
        rodape = if (!procurando) null else ({
            BarraDeProcura(
                consulta, stringResource(R.string.pdf_procurar), achadas?.let { if (it.isEmpty()) stringResource(R.string.pdf_sem_texto) else stringResource(R.string.pdf_achou, it.size) },
                { consulta = it }, ::irPara,
            ) { procurando = false; consulta = "" }
        }),
    ) {
        BackHandler(enabled = procurando) { procurando = false; consulta = "" }
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().beliscar { zoom = (zoom * it).coerceIn(1f, 4f) }.horizontalScroll(rememberScrollState(), enabled = zoom > 1f)) {
                // Dentro da rolagem lateral a largura não tem limite: a da tela vem daqui.
                val largura = (if (constraints.hasBoundedWidth) maxWidth else LARGURA_PADRAO) * zoom
                LazyColumn(Modifier.width(largura), lista, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pdf.paginas) { numero -> PaginaDoPdf(pdf, numero, largura) }
                }
            }
            Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), CircleShape, MaterialTheme.colorScheme.inverseSurface, MaterialTheme.colorScheme.inverseOnSurface) {
                Text(stringResource(R.string.pdf_pagina, atual, pdf.paginas), Modifier.padding(horizontal = 16.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private val LARGURA_PADRAO = 400.dp

@Composable
private fun PaginaDoPdf(pdf: PdfAberto, numero: Int, largura: androidx.compose.ui.unit.Dp) {
    val pontos = with(LocalDensity.current) { largura.roundToPx() }
    val formato by produceState(1.414f, numero) { value = runCatching { pdf.formato(numero) }.getOrDefault(1.414f) }
    val imagem by produceState<Bitmap?>(null, numero, pontos) { value = runCatching { pdf.desenhar(numero, pontos) }.getOrNull() ?: value }
    val filtro = filtroDaAparencia(inverter = true)
    Box(Modifier.fillMaxWidth().aspectRatio(1f / formato.coerceIn(0.05f, 20f)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        imagem?.let { Image(it.asImageBitmap(), stringResource(R.string.pdf_pagina, numero + 1, pdf.paginas), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = filtro) }
    }
}

@Composable
fun TelaTexto(titulo: String, texto: String, aviso: String?, linha: Int, deCodigo: Boolean, letra: Int, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}) {
    val linhas = remember(texto) { texto.lines() }
    val lista = rememberLazyListState((linha - 3).coerceIn(0, linhas.size))
    val estilo = MaterialTheme.typography.bodyLarge.let { if (deCodigo) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else it }.let { it.copy(fontSize = it.fontSize * letra / 100, lineHeight = it.lineHeight * letra / 100) }
    TelaLivre(titulo, aoVoltar, acoes) {
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), lista) {
                if (aviso != null) item { Miudo(aviso, modifier = Modifier.padding(bottom = 8.dp)) }
                itemsIndexed(linhas) { i, uma ->
                    val achada = i + 1 == linha
                    Row(Modifier.fillMaxWidth().then(if (achada) Modifier.background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small).padding(horizontal = 4.dp) else Modifier)) {
                        if (deCodigo) Text("${i + 1}", Modifier.widthIn(min = 44.dp).padding(end = 8.dp), style = estilo, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(uma, style = estilo, color = if (achada) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
    }
}

@Composable
fun TelaImagem(titulo: String, conteudo: ByteArray, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}) {
    val imagem = remember(conteudo) { abrirImagem(conteudo) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    TelaLivre(titulo, aoVoltar, acoes) {
        if (imagem == null) { SemConteudo(stringResource(R.string.arquivo_falhou)); return@TelaLivre }
        BoxWithConstraints(Modifier.fillMaxSize().beliscar { zoom = (zoom * it).coerceIn(1f, 6f) }) {
            val largura = maxWidth * zoom
            LazyColumn(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                item { Image(imagem.asImageBitmap(), stringResource(R.string.imagem_de, titulo), Modifier.width(largura).aspectRatio(imagem.width.toFloat() / imagem.height), contentScale = ContentScale.FillBounds, colorFilter = filtroDaAparencia(inverter = false)) }
            }
        }
    }
}

/** No lugar do arquivo, quando ele não abre. */
@Composable
fun SemConteudo(motivo: String) = Box(Modifier.fillMaxSize(), Alignment.Center) { Vazio(R.drawable.gravura_livros, motivo) }

/** Foto de 200 megapixels não cabe na memória: reduz na leitura. */
private fun abrirImagem(conteudo: ByteArray): Bitmap? {
    val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(conteudo, 0, conteudo.size, medida)
    if (medida.outWidth <= 0 || medida.outHeight <= 0) return null
    var reducao = 1
    while (medida.outWidth / reducao > 4096 || medida.outHeight / reducao > 4096) reducao *= 2
    return BitmapFactory.decodeByteArray(conteudo, 0, conteudo.size, BitmapFactory.Options().apply { inSampleSize = reducao })
}

data class DadosZip(
    val titulo: String, val nos: List<NoDoZip>, val consulta: String = "", val porNome: List<EntradaDoZip> = emptyList(),
    val noTexto: List<LinhaAchada> = emptyList(), val procurando: Boolean = false, val haMais: Boolean = false, val raiz: String = "",
)

/** Pasta de um ZIP ou projeto de código, com busca por nome e por texto. */
@Composable
fun TelaZip(dados: DadosZip, aoVoltar: () -> Unit, aoProcurar: (String) -> Unit, aoAbrir: (caminho: String, linha: Int) -> Unit, acoes: @Composable RowScope.() -> Unit = {}) {
    val contexto = androidx.compose.ui.platform.LocalContext.current
    TelaLista(dados.titulo, aoVoltar, acoes, entre = 3.dp) {
        item { NaLargura(Modifier.padding(bottom = 12.dp)) { CampoDeBusca(dados.consulta, stringResource(R.string.zip_procurar_dica), aoMudar = aoProcurar) } }
        if (dados.consulta.isBlank()) {
            if (dados.nos.isEmpty()) item { NaLargura { Vazio(R.drawable.gravura_livros, stringResource(R.string.zip_vazia)) } }
            itemsIndexed(dados.nos, { _, no -> no.caminho }) { i, no ->
                NaLargura { Linha(no.nome, no.entrada?.let { contexto.tamanhoLegivel(it.tamanho) }, if (no.entrada == null) R.drawable.ic_pasta else R.drawable.ic_documento, if (no.entrada == null) Papel.MILHO else Papel.RIO, formaNaLista(i, dados.nos.size)) { aoAbrir(no.caminho, 0) } }
            }
        } else {
            val total = dados.porNome.size + dados.noTexto.size
            itemsIndexed(dados.porNome) { i, achado -> NaLargura { Linha(achado.nome.substringAfterLast('/'), achado.nome.removePrefix(dados.raiz).substringBeforeLast('/', ""), R.drawable.ic_documento, Papel.RIO, formaNaLista(i, total)) { aoAbrir(achado.nome, 0) } } }
            itemsIndexed(dados.noTexto) { i, achada ->
                NaLargura { Linha(achada.texto, stringResource(R.string.zip_linha, achada.arquivo.removePrefix(dados.raiz), achada.linha), R.drawable.ic_codigo, Papel.TEMPORAL, formaNaLista(dados.porNome.size + i, total)) { aoAbrir(achada.arquivo, achada.linha) } }
            }
            item {
                NaLargura(Modifier.padding(top = 8.dp)) {
                    when {
                        dados.procurando -> Trabalhando(stringResource(R.string.zip_procurando))
                        dados.haMais -> Miudo(stringResource(R.string.zip_muitas))
                        total == 0 -> Vazio(R.drawable.gravura_livros, stringResource(R.string.busca_nada_simples))
                    }
                }
            }
        }
    }
}
