package io.github.victorchavespc.bornal.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.EntradaDoZip
import io.github.victorchavespc.bornal.nucleo.LinhaAchada
import io.github.victorchavespc.bornal.nucleo.NoDoZip
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Moldura das telas que cuidam da própria rolagem. Sem [rodape], o conteúdo vai até o fim da tela, por trás da barra de gestos: ver [alturaDosGestos]. */
@Composable
fun TelaLivre(titulo: String, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}, rodape: (@Composable ColumnScope.() -> Unit)? = null, conteudo: @Composable () -> Unit) =
    Moldura(titulo, aoVoltar, acoes, rodape = rodape, botoesAoLado = false) { Box(Modifier.fillMaxSize()) { conteudo() } }

/** A folga no fim do que rola até o pé da tela: sem ela, a última linha para atrás da barra de gestos do Android. */
@Composable
internal fun alturaDosGestos(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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

/** Fundo escuro ou vermelho também no papel branco do PDF e da imagem. */
@Composable
internal fun filtroDaAparencia(inverter: Boolean): ColorFilter? {
    val escuro = MaterialTheme.colorScheme.background.red < 0.5f
    return when {
        LocalLuzVermelha.current -> (if (inverter) -1f to 255f else 1f to 0f).let { (s, d) -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(0.299f * s, 0.587f * s, 0.114f * s, 0f, d, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
        escuro && inverter -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        else -> null
    }
}

@Composable
fun TelaTexto(titulo: String, texto: String, aviso: String?, linha: Int, deCodigo: Boolean, letra: Int, aoVoltar: () -> Unit, acoes: @Composable RowScope.() -> Unit = {}) {
    val linhas = remember(texto) { texto.lines() }
    val lista = rememberLazyListState((linha - 3).coerceIn(0, linhas.size))
    val estilo = MaterialTheme.typography.bodyLarge.let { if (deCodigo) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else it }.let { it.copy(fontSize = it.fontSize * letra / 100, lineHeight = it.lineHeight * letra / 100) }
    TelaLivre(titulo, aoVoltar, acoes) {
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), lista, contentPadding = PaddingValues(bottom = 16.dp + alturaDosGestos())) {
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
    // Foto de câmera leva décimos de segundo para abrir: fora da linha que desenha a tela, para a passagem não travar.
    val imagem by produceState<Result<Bitmap>?>(null, conteudo) { value = withContext(Dispatchers.IO) { runCatching { abrirImagem(conteudo) } } }
    TelaLivre(titulo, aoVoltar, acoes) { imagem?.fold({ Figura(it, stringResource(R.string.imagem_de, titulo)) }) { SemConteudo(stringResource(R.string.arquivo_falhou)) } ?: Abrindo() }
}

/** Inteira na tela, e com dois dedos ou dois toques se vê de perto. */
@Composable
private fun Figura(imagem: Bitmap, nome: String) {
    val lupa = remember(imagem) { Lupa(proporcao = imagem.width.toFloat() / imagem.height) }
    Box(Modifier.fillMaxSize().comLupa(lupa)) {
        Image(
            imagem.asImageBitmap(), nome, Modifier.fillMaxSize().graphicsLayer { lupa.run { esticar() } }, contentScale = ContentScale.Fit,
            colorFilter = filtroDaAparencia(inverter = false), filterQuality = FilterQuality.Medium,
        )
    }
}

@Composable
fun Abrindo() = Box(Modifier.fillMaxSize(), Alignment.Center) { Costurando(Modifier.nomeado(stringResource(R.string.arquivo_abrindo)), 56.dp) }

/** No lugar do arquivo, quando ele não abre. */
@Composable
fun SemConteudo(motivo: String) = Box(Modifier.fillMaxSize(), Alignment.Center) { Vazio(R.drawable.gravura_livros, motivo) }

/** Do lado certo, como a câmera gravou. Foto de 200 megapixels não cabe na memória: reduz na leitura. */
internal fun abrirImagem(conteudo: ByteArray): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(conteudo))) { decodificador, medida, _ ->
    decodificador.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    var reducao = 1
    while (medida.size.width.toLong() * medida.size.height / (reducao * reducao) > MAIOR_FIGURA) reducao++
    decodificador.setTargetSampleSize(reducao)
}.apply { prepareToDraw() }

/** Em pontos: 64 MB na memória. */
private const val MAIOR_FIGURA = 16_000_000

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
