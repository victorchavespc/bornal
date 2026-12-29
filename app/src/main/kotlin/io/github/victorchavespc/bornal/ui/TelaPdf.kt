package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** As folhas de um documento, desenhadas uma a uma. Folha estragada não derruba as outras: sai em branco, sem texto. */
interface Folhas {
    val paginas: Int
    /** Altura dividida pela largura. Antes de medir a folha, vale a da última medida: num documento quase todas são iguais, e a lista não pula. */
    fun formatoProvavel(numero: Int): Float
    suspend fun formato(numero: Int): Float
    /** Só o [pedaco] da folha, que mede 1 por 1, com ela inteira ocupando [largura] pontos. */
    suspend fun desenhar(numero: Int, largura: Float, pedaco: Rect = INTEIRA): Bitmap?
    /** O Android só lê o que está escrito num PDF da versão 15 em diante. Nos outros, a folha aparece igual, sem procura. */
    val leTexto: Boolean get() = true
    /** Onde o texto aparece, com a folha medindo 1 por 1. */
    suspend fun procurar(numero: Int, texto: String): List<Rect>
    suspend fun texto(numero: Int): String
}

private val INTEIRA = Rect(0f, 0f, 1f, 1f)

/** Um PDF aberto. O Android só deixa uma página aberta por vez, daí a trava. */
class PdfAberto(descritor: ParcelFileDescriptor) : Folhas, Closeable {
    private val pdf = PdfRenderer(descritor)
    private val trava = Mutex()
    private val fechado = AtomicBoolean(false)
    private val formatos = ConcurrentHashMap<Int, Float>()
    @Volatile private var ultimo = FOLHA_A4
    override val paginas: Int = pdf.pageCount

    init { if (paginas > 0) runCatching { pdf.openPage(0).use(::medir) } }

    private fun medir(folha: PdfRenderer.Page): Float = (folha.height.toFloat() / folha.width.coerceAtLeast(1)).coerceIn(0.05f, 20f).also { formatos[folha.index] = it; ultimo = it }

    private suspend fun <T> naFolha(numero: Int, acao: (PdfRenderer.Page) -> T): T? = trava.withLock { withContext(Dispatchers.IO) { runCatching { pdf.openPage(numero).use(acao) }.getOrNull() } }

    override fun formatoProvavel(numero: Int): Float = formatos[numero] ?: ultimo
    override suspend fun formato(numero: Int): Float = formatos[numero] ?: naFolha(numero, ::medir) ?: ultimo

    override suspend fun desenhar(numero: Int, largura: Float, pedaco: Rect): Bitmap? = naFolha(numero) { folha ->
        val altura = largura * medir(folha)
        val imagem = Bitmap.createBitmap((pedaco.width * largura).roundToInt().coerceAtLeast(1), (pedaco.height * altura).roundToInt().coerceIn(1, MAIOR_ALTURA), Bitmap.Config.ARGB_8888)
        imagem.eraseColor(android.graphics.Color.WHITE)
        val lugar = Matrix().apply { setScale(largura / folha.width, altura / folha.height); postTranslate(-pedaco.left * largura, -pedaco.top * altura) }
        folha.render(imagem, null, lugar, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        // Vai para a placa de vídeo já aqui, fora da linha que desenha a tela.
        imagem.apply { prepareToDraw() }
    }

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override val leTexto get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    override suspend fun procurar(numero: Int, texto: String): List<Rect> = if (!leTexto) emptyList() else naFolha(numero) { folha ->
        val largura = folha.width.toFloat(); val altura = folha.height.toFloat()
        folha.searchText(texto).flatMap { it.bounds }.map { Rect(it.left / largura, it.top / altura, it.right / largura, it.bottom / altura) }
    }.orEmpty()

    override suspend fun texto(numero: Int): String = if (!leTexto) "" else naFolha(numero) { folha -> folha.textContents.joinToString("\n") { it.text } }.orEmpty()

    /** Espera a folha que está sendo desenhada: fechar no meio derruba o app. */
    @OptIn(DelicateCoroutinesApi::class)
    override fun close() {
        if (fechado.compareAndSet(false, true)) GlobalScope.launch(Dispatchers.IO) { trava.withLock { pdf.close() } }
    }

    private companion object {
        const val FOLHA_A4 = 1.414f
        /** Folha em tira muito comprida não cabe inteira na memória. */
        const val MAIOR_ALTURA = 12_000
    }
}

/** O que está à vista de uma folha aumentada, e quantos pontos ela ocuparia inteira. */
private data class DePerto(val pedaco: Rect, val largura: Float)

/** Milissegundos com a folha aumentada parada até o que está à vista ser desenhado de novo, nítido. */
private const val PARADA = 180L

/** Milissegundos até a régua das páginas se recolher sozinha. */
private const val RECOLHER = 3_000L

/** Milissegundos numa página para ela valer como a que a pessoa está lendo. */
private const val LENDO = 800L

/** Com poucas folhas, rolar é mais rápido que a régua. */
private const val POUCAS = 5

@Composable
fun TelaPdf(titulo: String, pdf: Folhas, primeira: Int, aoVoltar: () -> Unit, aoParar: (pagina: Int) -> Unit = {}, acoes: @Composable RowScope.() -> Unit = {}) {
    val lista = rememberLazyListState(primeira.coerceIn(0, (pdf.paginas - 1).coerceAtLeast(0)))
    val lupa = remember(lista) { Lupa(lista) }
    var procurando by rememberSaveable { mutableStateOf(false) }
    var consulta by rememberSaveable { mutableStateOf("") }
    // Da folha à vista em diante, e depois as de antes: em documento comprido, o achado mais perto aparece primeiro, sem esperar pelo resto.
    val achadas by produceState<Map<Int, List<Rect>>?>(null, consulta) {
        value = null
        val texto = consulta.trim()
        if (texto.length > 1) {
            delay(ESPERA_DA_DIGITACAO)
            val daqui = lista.firstVisibleItemIndex
            for (numero in (daqui until pdf.paginas) + (0 until daqui)) pdf.procurar(numero, texto).let { if (it.isNotEmpty()) value = value.orEmpty() + (numero to it) }
            if (value == null) value = emptyMap()
        }
    }
    val escopo = rememberCoroutineScope()
    var naVez by remember(consulta) { mutableIntStateOf(-1) }
    fun irPara(paraFrente: Boolean) {
        val paginas = achadas.orEmpty().keys.sorted()
        // Folha do fim do documento nunca chega ao alto da tela: com a última achada ainda à vista, conta a partir dela.
        val daqui = if (lista.layoutInfo.visibleItemsInfo.any { it.index == naVez }) naVez else lista.firstVisibleItemIndex
        naVez = (if (paraFrente) paginas.firstOrNull { it > daqui } ?: paginas.firstOrNull() else paginas.lastOrNull { it < daqui } ?: paginas.lastOrNull()) ?: return
        // Achado que ficaria abaixo da tela, com o celular deitado ou a folha aumentada, sobe para o terço de cima.
        val vista = lista.layoutInfo.viewportSize
        val primeiro = achadas.orEmpty().getValue(naVez).minBy { it.top }
        val marca = (primeiro.top * vista.width * pdf.formatoProvavel(naVez)).roundToInt()
        escopo.launch { lista.scrollToItem(naVez, if (marca > vista.height * 2 / 3) marca - vista.height / 3 else 0); lupa.mirar(primeiro.center.x) }
    }
    LaunchedEffect(consulta, achadas.isNullOrEmpty()) { achadas?.keys?.let { if (it.isNotEmpty() && lista.firstVisibleItemIndex !in it) irPara(true) } }
    TelaLivre(
        titulo, aoVoltar,
        acoes = {
            if (!procurando && pdf.leTexto) BotaoRedondo(R.drawable.ic_buscar, stringResource(R.string.pdf_procurar)) { procurando = true }
            acoes()
        },
        rodape = if (!procurando) null else ({
            BarraDeProcura(
                consulta, stringResource(R.string.pdf_procurar), achadas?.let { if (it.isEmpty()) stringResource(R.string.pdf_sem_texto) else pluralStringResource(R.plurals.pdf_achou, it.size, it.size) },
                { consulta = it }, ::irPara,
            ) { procurando = false; consulta = "" }
        }),
    ) {
        BackHandler(enabled = procurando) { procurando = false; consulta = "" }
        val aumentada by remember(lupa) { derivedStateOf { lupa.escala > 1f } }
        // Enquanto os dedos andam, a folha pronta estica. Quando param, o que está à vista é desenhado de novo, no tamanho em que aparece.
        val dePerto by produceState(emptyMap<Int, DePerto>(), lupa) {
            snapshotFlow { Triple(lupa.escala, lupa.canto.x, lista.layoutInfo.takeIf { lupa.escala > 1f }) }.collectLatest { (escala, canto, folhas) ->
                if (folhas == null) { value = emptyMap(); return@collectLatest }
                delay(PARADA)
                val largura = folhas.viewportSize.width * escala; val esquerda = -canto / largura
                value = buildMap {
                    for (folha in folhas.visibleItemsInfo) {
                        val alto = (-folha.offset.toFloat() / folha.size).coerceAtLeast(0f); val pe = ((folhas.viewportSize.height - folha.offset).toFloat() / folha.size).coerceAtMost(1f)
                        if (pe > alto) put(folha.index, DePerto(Rect(esquerda, alto, esquerda + 1 / escala, pe), largura))
                    }
                }
            }
        }
        // A que mais aparece. Com várias inteiras na tela, a primeira delas.
        val atual by remember { derivedStateOf { lista.layoutInfo.run { visibleItemsInfo.maxByOrNull { minOf(it.offset + it.size, viewportEndOffset) - maxOf(it.offset, viewportStartOffset) }?.index ?: lista.firstVisibleItemIndex } + 1 } }
        LaunchedEffect(atual) { delay(LENDO); aoParar(atual) }
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest).comLupa(lupa)) {
            val largura = constraints.maxWidth.toFloat()
            LazyColumn(
                // O papel vai até o fim da tela, mas a última folha para acima da barra de gestos. O rodapé da busca já traz essa folga.
                Modifier.listaNaLupa(lupa), lista, PaddingValues(bottom = if (procurando) 0.dp else alturaDosGestos()), verticalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = !aumentada,
                // As folhas vizinhas ficam prontas antes de aparecer.
                cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = 0.5f) },
            ) { items(pdf.paginas, { it }) { numero -> Folha(pdf, numero, largura, dePerto[numero], achadas?.get(numero).orEmpty()) } }
            // Fica bem onde o polegar cai: o arrasto que começa nela também rola as folhas.
            LugarNoPdf(atual, pdf.paginas, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp).scrollable(lista, Orientation.Vertical, !aumentada, reverseDirection = true)) {
                escopo.launch { lista.scrollToItem(it - 1) }
            }
        }
    }
}

@Composable
private fun Folha(pdf: Folhas, numero: Int, largura: Float, dePerto: DePerto?, marcas: List<Rect>) {
    val nome = stringResource(R.string.pdf_pagina, numero + 1, pdf.paginas)
    val contexto = LocalContext.current
    val formato by produceState(pdf.formatoProvavel(numero), numero) { value = pdf.formato(numero) }
    val imagem by produceState<Bitmap?>(null, numero, largura) { value = pdf.desenhar(numero, largura) }
    // O pedaço nítido de antes continua valendo no lugar dele até o novo ficar pronto.
    val nitido by produceState<Pair<Rect, Bitmap>?>(null, numero, dePerto) { value = dePerto?.let { pedido -> pdf.desenhar(numero, pedido.largura, pedido.pedaco)?.let { pedido.pedaco to it } } }
    // A folha é um desenho: sem o texto dela, o leitor de tela só diria o número.
    val lido by produceState("", numero) { if (contexto.leitorDeTelaLigado()) value = pdf.texto(numero) }
    val filtro = filtroDaAparencia(inverter = true)
    val marcador = Papel.MILHO.cores
    val escuro = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f / formato).background(MaterialTheme.colorScheme.surfaceContainer)
            .semantics { role = Role.Image; contentDescription = if (lido.isBlank()) nome else "$nome. $lido" }
            .drawWithContent {
                drawContent()
                nitido?.let { (pedaco, figura) ->
                    withTransform({ translate(pedaco.left * size.width, pedaco.top * size.height); scale(pedaco.width * size.width / figura.width, pedaco.height * size.height / figura.height, Offset.Zero) }) { drawImage(figura.asImageBitmap(), colorFilter = filtro) }
                }
                // Marca-texto: a cor entra por baixo das letras, no papel branco e no preto, e o contorno a mostra também no sol e na luz vermelha.
                val folga = 2.dp.toPx(); val canto = CornerRadius(2 * folga)
                for (marca in marcas) {
                    val onde = Offset(marca.left * size.width - folga, marca.top * size.height - folga); val quanto = Size(marca.width * size.width + 2 * folga, marca.height * size.height + 2 * folga)
                    drawRoundRect(marcador.papel, onde, quanto, canto, blendMode = if (escuro) BlendMode.Lighten else BlendMode.Darken)
                    drawRoundRect(marcador.tinta, onde, quanto, canto, Stroke(1.dp.toPx()))
                }
            },
    ) { imagem?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = filtro) } }
}

/** Em que página a pessoa está. Em documento comprido, tocar nela abre a régua para ir a qualquer outra. */
@Composable
private fun LugarNoPdf(atual: Int, paginas: Int, modifier: Modifier, aoIr: (Int) -> Unit) {
    var aberta by remember { mutableStateOf(false) }
    var escolhida by remember { mutableFloatStateOf(1f) }
    val toque = LocalHapticFeedback.current
    val contexto = LocalContext.current
    val dedo = remember { MutableInteractionSource() }
    val arrastando by dedo.collectIsDraggedAsState()
    val numero = if (arrastando) escolhida.roundToInt() else atual
    LaunchedEffect(aberta, atual, arrastando) { if (aberta && !arrastando && !contexto.leitorDeTelaLigado()) { delay(RECOLHER); aberta = false } }
    Surface(modifier, RoundedCornerShape(24.dp), MaterialTheme.colorScheme.inverseSurface, MaterialTheme.colorScheme.inverseOnSurface) {
        Column(
            Modifier.then(if (paginas > POUCAS && !aberta) Modifier.clickable(onClickLabel = stringResource(R.string.pdf_ir)) { aberta = true } else Modifier).animateContentSize().padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.pdf_pagina, numero, paginas), style = MaterialTheme.typography.labelLarge)
            if (aberta) Slider(
                if (arrastando) escolhida else atual.toFloat(),
                { novo ->
                    val antes = numero; escolhida = novo
                    if (novo.roundToInt() != antes) { toque.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); aoIr(novo.roundToInt()) }
                },
                Modifier.widthIn(max = 420.dp).nomeado(stringResource(R.string.pdf_ir)), valueRange = 1f..paginas.toFloat(), interactionSource = dedo,
                colors = MaterialTheme.colorScheme.run { SliderDefaults.colors(thumbColor = inversePrimary, activeTrackColor = inversePrimary, inactiveTrackColor = inverseOnSurface.copy(alpha = 0.3f)) },
            )
        }
    }
}
