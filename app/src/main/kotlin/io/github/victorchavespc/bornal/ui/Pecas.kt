package io.github.victorchavespc.bornal.ui

import android.content.Context
import android.icu.text.BreakIterator
import android.icu.util.ULocale
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import io.github.victorchavespc.bornal.R
import java.text.DecimalFormatSymbols
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Quanto a barra de abas cobre do pé da tela. Zero nas telas de dentro, que não têm barra. */
val LocalEspacoDaBarra = compositionLocalOf { 0.dp }

/** Em tela larga ou deitada, a linha de leitura para aqui. */
val LARGURA_MAXIMA = 640.dp

/** Em tela larga, o conteúdo que se reparte em colunas vai até aqui. */
val LARGURA_LARGA = 1180.dp

/** Até onde a coluna de leitura desta tela se abre. */
val LocalLarguraMaxima = compositionLocalOf { LARGURA_MAXIMA }

/** Quanto o trilho de abas cobre do lado esquerdo. Zero no celular e nas telas de dentro. */
val LocalEspacoDoTrilho = compositionLocalOf { 0.dp }

/** Tablet, dobrável aberto ou janela grande: as abas ficam de pé, ao lado, e não embaixo. */
@Composable
fun telaDeTablet(): Boolean = LocalWindowInfo.current.containerDpSize.let { it.width >= 600.dp && it.height >= 480.dp }

/** Tablet deitado: cabem duas colunas de leitura, ou uma lista e o que ela abre. */
@Composable
fun telaLarga(): Boolean = LocalWindowInfo.current.containerDpSize.let { it.width >= 840.dp && it.height >= 480.dp }

/** Quanto há de largura para esta tela, quando ela divide a janela com uma lista. */
val LocalLarguraLivre = compositionLocalOf { Dp.Unspecified }

/** O mesmo que [EmDuas] decide ao medir, para quem precisa mudar também a ordem das partes. */
@Composable
fun cabemDuas(): Boolean = telaLarga() && LocalLarguraLivre.current.takeOrElse { LocalWindowInfo.current.containerDpSize.width } - LocalEspacoDoTrilho.current - 32.dp >= DUAS_COLUNAS * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

internal val DUAS_COLUNAS = 760.dp

/** A coluna dos botões com o celular deitado. */
private val LARGURA_DO_LADO = 296.dp

/** Celular deitado: sobra largura e falta altura. */
@Composable
fun telaBaixa(): Boolean = LocalWindowInfo.current.containerDpSize.let { it.height < 480.dp && it.width >= 600.dp }

/** Celular em pé e de tela curta, como os de 2019 para trás: o que é de emergência tem de caber sem rolar. */
@Composable
fun telaCurta(): Boolean = LocalWindowInfo.current.containerDpSize.let { it.height < 740.dp && it.height > it.width }

/** Verdadeiro para os botões que estão na coluna do lado, onde dois não cabem um junto do outro. */
val LocalNaColuna = compositionLocalOf { false }

/**
 * Moldura comum. Tela de aba: título grande parado no alto. Tela de dentro: o botão de voltar em cima e o título grande junto do conteúdo;
 * ao rolar, ele passa pequeno para o alto.
 */
@Composable
fun Tela(
    titulo: String,
    aoVoltar: (() -> Unit)? = null,
    acoes: @Composable RowScope.() -> Unit = {},
    rodape: (@Composable ColumnScope.() -> Unit)? = null,
    botoesAoLado: Boolean = true,
    /** O que há de novo no alto. Quando muda, a tela sobe: quem tocou num botão lá embaixo vê o que aconteceu. */
    novidade: Any? = null,
    /** Falso quando a altura faz falta: o título fica só na barra. */
    comTituloGrande: Boolean = true,
    /** Maior que a de leitura só quando o conteúdo se reparte em colunas, com [EmDuas]. */
    largura: Dp = LARGURA_MAXIMA,
    conteudo: @Composable ColumnScope.() -> Unit,
) = CompositionLocalProvider(LocalLarguraMaxima provides largura) {
    val rolagem = rememberScrollState()
    // O que já estava lá quando a tela abriu não é novidade.
    val vista = remember { arrayOf(novidade) }
    LaunchedEffect(novidade) { if (novidade != vista[0]) { vista[0] = novidade; if (novidade != null) rolagem.animateScrollTo(0) } }
    // Deitado, a altura é toda do conteúdo: o título fica só na barra.
    val grande = comTituloGrande && aoVoltar != null && !telaBaixa()
    Moldura(titulo, aoVoltar, acoes, { rolagem.value.toFloat() }, rodape, botoesAoLado, grande) {
        Column(Modifier.fillMaxSize().then(if (rodape != null) Modifier.veuNoPe(MaterialTheme.colorScheme.background, rolagem::resta) else Modifier).verticalScroll(rolagem), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = largura).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (grande) TituloGrande(titulo)
                conteudo()
            }
            FimDaTela(rodape == null)
        }
    }
}

/** A mesma moldura para listas compridas: só existe na memória o que está à vista. */
@Composable
fun TelaLista(
    titulo: String,
    aoVoltar: (() -> Unit)? = null,
    acoes: @Composable RowScope.() -> Unit = {},
    rodape: (@Composable ColumnScope.() -> Unit)? = null,
    estado: LazyListState = rememberLazyListState(),
    entre: Dp = 12.dp,
    /** Falso quando a própria lista já começa com um título maior. */
    grande: Boolean = true,
    largura: Dp = LARGURA_MAXIMA,
    conteudo: LazyListScope.() -> Unit,
) = CompositionLocalProvider(LocalLarguraMaxima provides largura) {
    val comTitulo = aoVoltar != null && grande && !telaBaixa()
    Moldura(titulo, aoVoltar, acoes, { if (estado.firstVisibleItemIndex > 0) Float.MAX_VALUE else estado.firstVisibleItemScrollOffset.toFloat() }, rodape, comTitulo = comTitulo || !grande) {
        LazyColumn(
            Modifier.fillMaxSize().then(if (rodape != null) Modifier.veuNoPe(MaterialTheme.colorScheme.background, estado::resta) else Modifier), estado, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(entre),
        ) {
            if (comTitulo) item(contentType = "titulo") { NaLargura(Modifier.padding(bottom = (12.dp - entre).coerceAtLeast(0.dp))) { TituloGrande(titulo) } }
            conteudo()
            item(contentType = "fim") { FimDaTela(rodape == null) }
        }
    }
}

/** O texto que passa para trás dos botões de baixo some aos poucos, em vez de aparecer cortado ao meio. [resta] é quanto ainda há para rolar, lido só ao desenhar. */
fun Modifier.veuNoPe(fundo: Color, resta: () -> Float): Modifier = drawWithCache {
    val alto = 28.dp.toPx().coerceAtMost(size.height); val cima = size.height - alto
    val veu = Brush.verticalGradient(listOf(fundo.copy(alpha = 0f), fundo), cima, size.height)
    onDrawWithContent { drawContent(); val parte = (resta() / alto).coerceIn(0f, 1f); if (parte > 0f) drawRect(veu, Offset(0f, cima), Size(size.width, alto), alpha = parte) }
}

fun ScrollState.resta(): Float = if (maxValue == Int.MAX_VALUE) 0f else (maxValue - value).toFloat()

private fun LazyListState.resta(): Float = layoutInfo.run {
    val ultimo = visibleItemsInfo.lastOrNull() ?: return 0f
    if (ultimo.index < totalItemsCount - 1) Float.MAX_VALUE else (ultimo.offset + ultimo.size - viewportEndOffset).toFloat()
}

/** Título de uma parte, dentro de uma lista. */
fun LazyListScope.parte(@StringRes titulo: Int) = item(contentType = "parte") { NaLargura(Modifier.padding(bottom = 6.dp)) { Parte(stringResource(titulo)) } }

/** Um item de lista na largura de leitura. */
@Composable
fun NaLargura(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) =
    Column(modifier.widthIn(max = LocalLarguraMaxima.current).fillMaxWidth().padding(horizontal = 16.dp), content = conteudo)

/**
 * Duas partes da mesma tela: lado a lado quando cabem, uma embaixo da outra quando não, sempre na mesma ordem para o leitor de tela.
 * Quem decide é a largura que há de verdade, e não o tipo de aparelho. Girar o tablet muda o lugar das partes, mas não refaz nenhuma.
 */
@Composable
fun EmDuas(primeira: @Composable ColumnScope.() -> Unit, segunda: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier, parteDaPrimeira: Float = 0.5f, entre: Dp = 12.dp) = Layout(
    { Column(verticalArrangement = Arrangement.spacedBy(entre), content = primeira); Column(verticalArrangement = Arrangement.spacedBy(entre), content = segunda) }, modifier.fillMaxWidth(),
) { partes, limites ->
    val largura = limites.maxWidth; val vao = ENTRE_COLUNAS.roundToPx()
    if (largura >= DUAS_COLUNAS.toPx() * fontScale.coerceIn(1f, 1.6f)) {
        val daPrimeira = ((largura - vao) * parteDaPrimeira).roundToInt()
        val a = partes[0].measure(Constraints(daPrimeira, daPrimeira)); val b = (largura - vao - daPrimeira).let { partes[1].measure(Constraints(it, it)) }
        layout(largura, maxOf(a.height, b.height)) { a.place(0, 0); b.place(daPrimeira + vao, 0) }
    } else {
        val (a, b) = partes.map { it.measure(Constraints(largura, largura)) }
        val meio = if (a.height > 0 && b.height > 0) entre.roundToPx() else 0
        layout(largura, a.height + meio + b.height) { a.place(0, 0); b.place(0, a.height + meio) }
    }
}

private val ENTRE_COLUNAS = 24.dp

/**
 * Só a moldura: cada tela decide como o miolo rola. [comTitulo] diz que o miolo já traz um título grande: o do alto só aparece quando aquele sai de vista.
 * Com o celular deitado, os botões do [rodape] vão para o lado; com [botoesAoLado] falso ficam embaixo, como todo campo de escrever.
 */
@Composable
fun Moldura(
    titulo: String, aoVoltar: (() -> Unit)?, acoes: @Composable RowScope.() -> Unit = {}, rolado: (() -> Float)? = null,
    rodape: (@Composable ColumnScope.() -> Unit)? = null, botoesAoLado: Boolean = true, comTitulo: Boolean = rolado != null, corpo: @Composable () -> Unit,
) {
    val barra = LocalEspacoDaBarra.current
    val fundo = MaterialTheme.colorScheme.background
    // Vindo de um cartão, só a capa nasce inteira: o resto da tela aparece aos poucos em volta dela.
    val passagem = LocalPassagemDaCapa.current
    Surface(Modifier.fillMaxSize().then(passagem?.fundo(fundo) ?: Modifier), color = if (passagem == null) fundo else Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(start = LocalEspacoDoTrilho.current), horizontalAlignment = Alignment.CenterHorizontally) {
            Alto(titulo, aoVoltar, passagem?.resto() ?: Modifier, rolado, comTitulo, acoes)
            // O teclado empurra o rodapé; sem teclado, ele fica acima da barra de abas.
            val pe = WindowInsets.ime.union(WindowInsets.navigationBars.add(WindowInsets(bottom = barra)))
            CorpoEBotoes(Modifier.weight(1f).fillMaxWidth().then(if (rodape != null) Modifier.windowInsetsPadding(pe.only(WindowInsetsSides.Bottom)) else Modifier.imePadding()), botoesAoLado && telaBaixa(), rodape, corpo)
        }
    }
}

/** Uma peça só, com os botões embaixo ou ao lado: girar o celular muda o lugar das coisas, mas não refaz a tela nem perde o que estava em curso. */
@Composable
private fun CorpoEBotoes(modifier: Modifier, aoLado: Boolean, botoes: (@Composable ColumnScope.() -> Unit)?, corpo: @Composable () -> Unit) = Layout(
    {
        Box(propagateMinConstraints = true) { corpo() }
        if (botoes != null) Column(
            (if (aoLado) Modifier.verticalScroll(rememberScrollState()).padding(end = 16.dp) else Modifier.padding(horizontal = 16.dp)).padding(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { CompositionLocalProvider(LocalNaColuna provides aoLado) { botoes() } }
    }, modifier,
) { pecas, limites ->
    val (largura, altura) = limites.maxWidth to limites.maxHeight
    val doLado = aoLado && pecas.size > 1
    val larguraDosBotoes = if (doLado) LARGURA_DO_LADO.roundToPx() else minOf(largura, LARGURA_MAXIMA.roundToPx())
    val pe = pecas.getOrNull(1)?.measure(Constraints(larguraDosBotoes, larguraDosBotoes, 0, altura))
    val miolo = pecas[0].measure(Constraints.fixed(if (doLado) largura - larguraDosBotoes else largura, if (doLado || pe == null) altura else (altura - pe.height).coerceAtLeast(0)))
    layout(largura, altura) {
        miolo.place(0, 0)
        pe?.place(if (doLado) largura - larguraDosBotoes else (largura - larguraDosBotoes) / 2, altura - pe.height)
    }
}

/** O alto de toda tela. [rolado] é lido só na hora de desenhar: rolar não refaz nada. */
@Composable
fun Alto(titulo: String, aoVoltar: (() -> Unit)?, modifier: Modifier = Modifier, rolado: (() -> Float)? = null, comTitulo: Boolean = rolado != null, acoes: @Composable RowScope.() -> Unit = {}) {
    val quanto = rolado ?: { Float.MAX_VALUE }
    val linha = MaterialTheme.colorScheme.outlineVariant
    // Em tela larga, o título da aba fica em cima do conteúdo dela, e não perdido no canto.
    val alinhado = if (aoVoltar == null && LocalEspacoDoTrilho.current > 0.dp) Modifier.wrapContentWidth().widthIn(max = LocalLarguraMaxima.current) else Modifier
    Row(
        modifier.fillMaxWidth()
            .drawBehind { val parte = (quanto() / 24.dp.toPx()).coerceIn(0f, 1f); if (parte > 0f) costura(linha.copy(alpha = linha.alpha * parte), size.height - 1.dp.toPx()) }
            .statusBarsPadding().then(alinhado).fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (aoVoltar == null) Text(titulo, Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() }, style = estiloDoTitulo())
        else {
            BotaoRedondo(R.drawable.ic_voltar, stringResource(R.string.voltar), aoTocar = aoVoltar)
            // Entre os botões sobra pouco: com letra enorme, o título encolhe um degrau e ganha mais uma linha.
            val enorme = LocalDensity.current.fontScale > 1.5f
            // Quando há título grande no conteúdo, este é só para os olhos: o leitor de tela já anuncia o outro.
            Text(
                titulo, style = (if (enorme) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).run { copy(lineHeight = fontSize * 1.12f) }, maxLines = if (enorme) 3 else 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).then(if (comTitulo) Modifier.clearAndSetSemantics { } else Modifier.semantics { heading() }).graphicsLayer {
                    val parte = if (comTitulo) ((quanto() - 30.dp.toPx()) / 30.dp.toPx()).coerceIn(0f, 1f) else 1f
                    alpha = parte; translationY = (1f - parte) * 10.dp.toPx()
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = acoes)
    }
}

/** Com letra muito aumentada, um tamanho abaixo: título comprido quebraria no meio da palavra. */
@Composable
fun estiloDoTitulo(): TextStyle = if (LocalDensity.current.fontScale > 1.5f) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall

@Composable
fun TituloGrande(titulo: String, modifier: Modifier = Modifier) =
    Text(titulo, modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 4.dp).semantics { heading() }, style = estiloDoTitulo())

/** Folga no fim da rolagem: acima da barra de abas, quando há, e da barra de gestos do Android. O rodapé já traz a dele. */
@Composable
fun FimDaTela(semRodape: Boolean) {
    val barra = LocalEspacoDaBarra.current
    Spacer(if (semRodape) Modifier.navigationBarsPadding().height(28.dp + barra) else Modifier.height(8.dp))
}

/** [ligado]: tingido, para o que está em uso. [cheio]: a ação principal do lugar. */
@Composable
fun BotaoRedondo(@DrawableRes icone: Int, descricao: String, modifier: Modifier = Modifier, habilitado: Boolean = true, ligado: Boolean = false, cheio: Boolean = false, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val (fundo, frente) = when {
        cheio && habilitado -> cores.primary to cores.onPrimary
        ligado -> cores.primaryContainer to cores.onPrimaryContainer
        else -> cores.surfaceContainerHigh to cores.onSurface
    }
    Surface(onClick = aoTocar, enabled = habilitado, shape = CircleShape, modifier = modifier.size(48.dp), color = fundo, contentColor = if (habilitado) frente else frente.copy(alpha = 0.38f)) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(icone), descricao, Modifier.size(24.dp)) }
    }
}

/** Ouvir ou parar de ouvir o texto da tela. [lendo] é nulo quando o aparelho não tem voz em português sem internet, e aí o botão não existe. */
@Composable
fun BotaoDeVoz(lendo: Boolean?, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    if (lendo != null) BotaoRedondo(if (lendo) R.drawable.ic_parar else R.drawable.ic_voz, stringResource(if (lendo) R.string.parar_leitura else R.string.ler_em_voz_alta), modifier, ligado = lendo, aoTocar = aoTocar)
}

/** Espera sem prazo: pontos de costura em roda, acesos um atrás do outro. */
@Composable
fun Costurando(modifier: Modifier = Modifier, tamanho: Dp = 28.dp, cor: Color = MaterialTheme.colorScheme.primary) {
    val volta = rememberInfiniteTransition(label = "espera").animateFloat(0f, 1f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "volta")
    Spacer(
        modifier.size(tamanho).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }.drawBehind {
            val pontos = 9; val traco = size.minDimension * 0.12f; val meio = size.minDimension * 0.10f
            repeat(pontos) { i ->
                val idade = (volta.value * pontos - i).mod(pontos.toFloat()) / pontos
                rotate(360f * i / pontos) { drawLine(cor.copy(alpha = cor.alpha * (1f - 0.86f * idade)), Offset(center.x - meio, traco), Offset(center.x + meio, traco), traco, StrokeCap.Round) }
            }
        },
    )
}

/** A espera com o nome do que está acontecendo. O leitor de tela anuncia sozinho. */
@Composable
fun Trabalhando(texto: String) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
    Costurando()
    Text(texto, Modifier.padding(start = 16.dp))
}

/** Linha pespontada, a marca do bornal. */
fun DrawScope.costura(cor: Color, y: Float, inicio: Float = 0f, fim: Float = size.width) = drawLine(
    cor, Offset(inicio, y), Offset(fim, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx())),
)

enum class Tom { NEUTRO, AVISO, ERRO }

@Composable
fun Cartao(titulo: String? = null, tom: Tom = Tom.NEUTRO, conteudo: @Composable ColumnScope.() -> Unit) {
    val cores = MaterialTheme.colorScheme
    val (fundo, frente) = when (tom) {
        Tom.NEUTRO -> cores.surfaceContainer to cores.onSurface
        Tom.AVISO -> cores.primaryContainer to cores.onPrimaryContainer
        Tom.ERRO -> cores.errorContainer to cores.onErrorContainer
    }
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, fundo, frente) {
        CompositionLocalProvider(LocalCorDeAcao provides if (tom == Tom.NEUTRO) Color.Unspecified else frente) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (titulo != null) Text(titulo, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                conteudo()
            }
        }
    }
}

/** O que resultou do que a pessoa pediu. O leitor de tela anuncia sozinho. */
@Composable
fun Resultado(texto: String, tom: Tom = Tom.NEUTRO) = Box(Modifier.chega()) { Cartao(tom = tom) { Text(texto, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }

/** A cor dos botões sem fundo próprio. Num cartão colorido, é a do texto dele; fora, a principal do tema. */
private val LocalCorDeAcao = compositionLocalOf { Color.Unspecified }

@Composable
private fun corDeAcao(perigo: Boolean) = LocalCorDeAcao.current.takeOrElse { if (perigo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary }

/** Botões leves no pé de um cartão: o texto deles fica no prumo do texto de cima, e a sobra em volta entra na margem do cartão. */
@Composable
fun PeDoCartao(conteudo: @Composable FlowRowScope.() -> Unit) = FlowRow(
    Modifier.layout { medivel, limites ->
        val lado = 12.dp.roundToPx()
        val botoes = medivel.measure(limites.copy(minWidth = 0, maxWidth = limites.maxWidth + 2 * lado))
        layout(limites.maxWidth, (botoes.height - 10.dp.roundToPx()).coerceAtLeast(0)) { botoes.place(-lado, 0) }
    }, content = conteudo,
)

/** O botão encolhe os cantos quando é apertado: a resposta ao toque aparece antes de qualquer outra coisa. */
val FORMA_DO_BOTAO = ButtonShapes(RoundedCornerShape(20.dp), RoundedCornerShape(11.dp))
val FORMA_DO_BOTAO_GRANDE = ButtonShapes(RoundedCornerShape(26.dp), RoundedCornerShape(14.dp))

/** A ação principal do lugar. Tocar nela termina o que se escrevia: o teclado sai da frente do resultado. */
@Composable
fun BotaoCheio(texto: String, habilitado: Boolean = true, @DrawableRes icone: Int? = null, altura: Dp = 56.dp, aoTocar: () -> Unit) {
    val foco = LocalFocusManager.current
    val entrada = LocalInputModeManager.current
    Button(
        // Com teclado de mesa, o foco está no próprio botão, e tirá-lo faria a pessoa se perder.
        onClick = { if (entrada.inputMode == InputMode.Touch) foco.clearFocus(); aoTocar() }, shapes = FORMA_DO_BOTAO, enabled = habilitado, modifier = Modifier.fillMaxWidth().heightIn(min = altura),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) { ComIcone(texto, icone) }
}

/** Vermelho em todas as aparências: só para SOCORRO e para ligar. */
@Composable
fun BotaoSocorro(texto: String, modifier: Modifier = Modifier.fillMaxWidth(), @DrawableRes icone: Int? = R.drawable.ic_ligar, aoTocar: () -> Unit) {
    val cores = LocalCorDeSocorro.current
    Button(
        onClick = aoTocar, shapes = FORMA_DO_BOTAO, modifier = modifier.heightIn(min = 60.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = cores.fundo, contentColor = cores.frente),
    ) { ComIcone(texto, icone, MaterialTheme.typography.titleLarge) }
}

@Composable
private fun ComIcone(texto: String, @DrawableRes icone: Int?, estilo: TextStyle = MaterialTheme.typography.titleMedium) {
    // Com letra muito grande, a largura toda é do texto: com o desenho ao lado, palavra comprida quebraria no meio.
    if (icone != null && LocalDensity.current.fontScale < 1.6f) {
        Icon(painterResource(icone), null, Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
    }
    TextoJusto(texto, estilo)
}

/** Texto de duas linhas pede a largura toda, mesmo sem usar, e o desenho ao lado ficaria longe dele. Este ocupa só o que a linha mais comprida pede. */
@Composable
private fun TextoJusto(texto: String, estilo: TextStyle) {
    val medidor = rememberTextMeasurer(1)
    Text(
        texto,
        Modifier.layout { peca, limites ->
            val numaLinha = !limites.hasBoundedWidth || peca.maxIntrinsicWidth(Constraints.Infinity) <= limites.maxWidth
            val largura = if (numaLinha) limites.maxWidth else medidor.measure(texto, estilo, constraints = Constraints(maxWidth = limites.maxWidth)).run {
                (0 until lineCount).maxOf { ceil(getLineRight(it) - getLineLeft(it)).toInt() + 1 }.coerceIn(limites.minWidth, limites.maxWidth)
            }
            val justo = peca.measure(limites.copy(maxWidth = largura))
            layout(justo.width, justo.height) { justo.place(0, 0) }
        },
        style = estilo, textAlign = TextAlign.Center,
    )
}

private val TELEFONE = Regex("""0800 \d{3} \d{4}|\(\d{2}\) \d{4,5}-\d{4}""")

/** Número de telefone não se parte no fim da linha: quem disca precisa ler de uma vez. */
fun String.comTelefoneInteiro() = replace(TELEFONE) { it.value.replace(' ', '\u00A0') }

/** Botão de segunda opção. O fundo é um véu da cor do texto em volta, e por isso combina com qualquer cartão. No sol forte ganha borda: ali a diferença de fundo some. */
@Composable
fun BotaoContorno(texto: String, perigo: Boolean = false, @DrawableRes icone: Int? = null, habilitado: Boolean = true, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    Button(
        onClick = aoTocar, shapes = FORMA_DO_BOTAO, enabled = habilitado, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else null,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LocalContentColor.current.copy(alpha = 0.09f), contentColor = corDeAcao(perigo)),
    ) { ComIcone(texto, icone) }
}

/** Botões lado a lado, todos da altura do maior. Com letra muito grande ou na coluna estreita, um embaixo do outro: palavra comprida não caberia na metade. */
@Composable
fun LadoALado(vararg botoes: (@Composable () -> Unit)?) {
    if (LocalNaColuna.current || LocalDensity.current.fontScale >= 1.6f) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { botoes.filterNotNull().forEach { it() } }
    else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        botoes.filterNotNull().forEach { botao -> Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) { botao() } }
    }
}

/** Ação miúda, sem fundo, para o pé de um cartão. */
@Composable
fun BotaoLeve(texto: String, modifier: Modifier = Modifier, perigo: Boolean = false, @DrawableRes icone: Int? = null, habilitado: Boolean = true, aoTocar: () -> Unit) = TextButton(
    aoTocar, FORMA_DO_BOTAO, modifier.heightIn(min = 48.dp), habilitado, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    colors = ButtonDefaults.textButtonColors(contentColor = corDeAcao(perigo)),
) {
    if (icone != null) { Icon(painterResource(icone), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
    TextoJusto(texto, MaterialTheme.typography.titleSmall)
}

/** Botão alto, para usar sem olhar direito. */
@Composable
fun GrandeBotao(texto: String, modifier: Modifier = Modifier.fillMaxWidth(), habilitado: Boolean = true, cheio: Boolean = true, @DrawableRes icone: Int? = null, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    Button(
        onClick = aoTocar, shapes = FORMA_DO_BOTAO_GRANDE, enabled = habilitado, modifier = modifier.heightIn(min = 76.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = if (!cheio && LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else null,
        colors = if (cheio) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = cores.surfaceContainerHigh, contentColor = cores.onSurface),
    ) { ComIcone(texto, icone, MaterialTheme.typography.headlineSmall) }
}

/** Junta linhas num cartão só, com um filete entre elas. */
@Composable
fun Grupo(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) =
    CompositionLocalProvider(LocalNoGrupo provides true) {
        Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large), verticalArrangement = Arrangement.spacedBy(3.dp), content = conteudo)
    }

private val LocalNoGrupo = compositionLocalOf { false }

/** O canto de uma linha: pequeno no meio de um grupo, que já arredonda as pontas; grande quando ela está sozinha. */
val formaDaLinha: Shape @Composable get() = if (LocalNoGrupo.current) RoundedCornerShape(6.dp) else MaterialTheme.shapes.medium

/** O mesmo desenho do [Grupo] para as linhas de uma lista comprida, em que cada uma existe sozinha. */
fun formaNaLista(posicao: Int, total: Int): Shape = formaEntre(posicao == 0, posicao == total - 1)

/** [comeca] e [acaba]: a linha é a ponta de cima ou a de baixo do grupo. */
fun formaEntre(comeca: Boolean, acaba: Boolean): Shape {
    val alto = if (comeca) 26.dp else 6.dp; val pe = if (acaba) 26.dp else 6.dp
    return RoundedCornerShape(alto, alto, pe, pe)
}

/** Linha que abre outra tela: ícone, título e, se couber, uma explicação curta. Com [papel], o ícone vai num selo da cor do assunto. */
@Composable
fun Linha(
    titulo: String, texto: String? = null, @DrawableRes icone: Int? = null, papel: Papel? = null, forma: Shape = formaDaLinha,
    /** Na lista que fica ao lado do que ela abre, diz qual está aberto. Nulo onde tocar leva a outra tela. */
    aberta: Boolean? = null,
    aoTocar: () -> Unit,
) {
    val cores = MaterialTheme.colorScheme
    val fundo = if (aberta == true) cores.primaryContainer else cores.surfaceContainer
    Surface(onClick = aoTocar, shape = forma, color = fundo, contentColor = if (aberta == true) cores.onPrimaryContainer else cores.onSurface, modifier = Modifier.fillMaxWidth().then(if (aberta != null) Modifier.semantics { selected = aberta } else Modifier)) {
        Row(Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 10.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icone != null) {
                if (papel != null) Selo(icone, papel) else Icon(painterResource(icone), null, Modifier.size(26.dp), tint = cores.secondary)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                if (texto != null) Text(texto, style = MaterialTheme.typography.bodyMedium, color = if (aberta == true) cores.onPrimaryContainer else cores.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_abrir), null, Modifier.padding(start = 6.dp).size(24.dp), tint = cores.outline)
        }
    }
}

/** Liga e desliga: a linha inteira responde ao toque. Num [Grupo], tem o desenho das outras linhas; num cartão, só o texto. */
@Composable
fun Chave(titulo: String, texto: String?, ligada: Boolean, aoMudar: (Boolean) -> Unit) {
    val toque = LocalHapticFeedback.current
    val mudar: (Boolean) -> Unit = { toque.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff); aoMudar(it) }
    val noGrupo = LocalNoGrupo.current
    val lugar = if (noGrupo) Modifier.clip(formaDaLinha).background(MaterialTheme.colorScheme.surfaceContainer) else Modifier.clip(MaterialTheme.shapes.small)
    Row(
        Modifier.fillMaxWidth().then(lugar).toggleable(ligada, role = Role.Switch, onValueChange = mudar).then(if (noGrupo) Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 11.dp) else Modifier.padding(vertical = 6.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            if (texto != null) Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = ligada, onCheckedChange = null)
    }
}

/** Linha que se marca e desmarca, dentro de [Grupo]. O que já foi [riscado] continua legível. */
@Composable
fun Marcavel(titulo: String, texto: String?, marcada: Boolean, habilitado: Boolean = true, riscado: Boolean = false, forma: Shape = formaDaLinha, aoLado: (@Composable () -> Unit)? = null, aoMudar: (Boolean) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val toque = LocalHapticFeedback.current
    Surface(Modifier.fillMaxWidth(), shape = forma, color = cores.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(marcada, enabled = habilitado, role = Role.Checkbox, onValueChange = { toque.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff); aoMudar(it) })
                    .heightIn(min = 64.dp).padding(start = 16.dp, top = 10.dp, end = if (aoLado == null) 16.dp else 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(marcada, null, enabled = habilitado)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(titulo, style = if (texto == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium, color = if (riscado) cores.onSurfaceVariant else cores.onSurface, textDecoration = if (riscado) TextDecoration.LineThrough else null)
                    if (texto != null) Text(texto, style = MaterialTheme.typography.bodyMedium, color = cores.onSurfaceVariant)
                }
            }
            aoLado?.invoke()
        }
    }
}

/** Régua para escolher um valor com o dedo. O trilho por andar fica neutro, para o que já foi escolhido saltar aos olhos. */
@Composable
fun Regua(valor: Float, nome: String, modifier: Modifier = Modifier, faixa: ClosedFloatingPointRange<Float> = 0f..1f, passos: Int = 0, aoMudar: (Float) -> Unit) = Slider(
    valor, aoMudar, modifier.semantics { contentDescription = nome }, valueRange = faixa, steps = passos,
    colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest, inactiveTickColor = MaterialTheme.colorScheme.outline),
)

/** Uma escolha entre poucas opções, com o fundo que desliza até a escolhida. Com letra muito grande, uma embaixo da outra. Com [icones], só o desenho aparece e o nome fica para o leitor de tela. */
@Composable
fun Seletor(opcoes: List<String>, escolhida: Int, modifier: Modifier = Modifier, icones: List<Int>? = null, aoEscolher: (Int) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(20.dp)
    val empilhado = icones == null && LocalDensity.current.fontScale > 1.3f
    val toque = LocalHapticFeedback.current
    val lugar by animateFloatAsState(escolhida.toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "escolha")
    val opcao: @Composable (Int, Modifier) -> Unit = { i, largura ->
        Box(largura.clip(RoundedCornerShape(16.dp)).selectable(i == escolhida, role = Role.RadioButton) { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoEscolher(i) }.heightIn(min = 50.dp).padding(6.dp), contentAlignment = Alignment.Center) {
            val cor = if (i == escolhida) cores.onPrimaryContainer else cores.onSurfaceVariant
            if (icones != null) Icon(painterResource(icones[i]), opcoes[i], Modifier.size(26.dp), tint = cor)
            else Text(opcoes[i], style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = cor)
        }
    }
    val fundo = modifier.fillMaxWidth().background(cores.surfaceContainerHigh, forma).selectableGroup()
    if (empilhado) Column(fundo.padding(4.dp).drawBehind { val passo = size.height / opcoes.size; drawRoundRect(cores.primaryContainer, Offset(0f, lugar * passo), Size(size.width, passo), CornerRadius(16.dp.toPx())) }) {
        opcoes.indices.forEach { opcao(it, Modifier.fillMaxWidth()) }
    } else Row(fundo.padding(4.dp).drawBehind { val passo = size.width / opcoes.size; drawRoundRect(cores.primaryContainer, Offset(lugar * passo, 0f), Size(passo, size.height), CornerRadius(16.dp.toPx())) }) {
        opcoes.indices.forEach { opcao(it, Modifier.weight(1f)) }
    }
}

/** Filtro ou opção em pílula. [solta]: com sombra, para ficar por cima do mapa. [tinta]: uma bolinha dessa cor no lugar do ícone. */
/** Ao lado do nome do app até a versão 1.0. */
@Composable
fun EtiquetaBeta(modifier: Modifier = Modifier) = Text(
    stringResource(R.string.beta), modifier.background(MaterialTheme.colorScheme.background, CircleShape).border(1.5.dp, MaterialTheme.colorScheme.secondary, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge,
)

@Composable
fun Ficha(texto: String, ligada: Boolean, modifier: Modifier = Modifier, @DrawableRes icone: Int? = null, tinta: Color? = null, solta: Boolean = false, aoTocar: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val toque = LocalHapticFeedback.current
    FilterChip(
        ligada, { toque.performHapticFeedback(HapticFeedbackType.SegmentTick); aoTocar() }, { Text(texto, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleSmall) }, modifier,
        leadingIcon = icone?.let { { Icon(painterResource(it), null, Modifier.size(20.dp)) } } ?: tinta?.let { { Spacer(Modifier.size(20.dp).background(it, CircleShape)) } }, shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = if (solta) cores.background else cores.surfaceContainerHigh, labelColor = cores.onSurface, iconColor = cores.secondary,
            selectedContainerColor = cores.primary, selectedLabelColor = cores.onPrimary, selectedLeadingIconColor = cores.onPrimary,
        ),
        elevation = if (solta) FilterChipDefaults.filterChipElevation(elevation = 3.dp, pressedElevation = 3.dp, focusedElevation = 3.dp, hoveredElevation = 3.dp) else FilterChipDefaults.filterChipElevation(),
        border = if (LocalPaleta.current == Paleta.SOL) BorderStroke(1.5.dp, cores.outline) else if (solta) BorderStroke(1.dp, cores.outlineVariant) else null,
    )
}

/** Fileira de fichas que corre para o lado e encosta nas bordas da tela, em vez de sumir antes delas. */
@Composable
fun FichasQueCorrem(modifier: Modifier = Modifier, margem: Dp = 16.dp, conteudo: @Composable RowScope.() -> Unit) = Row(
    modifier.layout { medivel, limites ->
        val sobra = margem.roundToPx() * 2
        val peca = medivel.measure(if (limites.hasBoundedWidth) limites.copy(minWidth = limites.maxWidth + sobra, maxWidth = limites.maxWidth + sobra) else limites)
        layout(peca.width - sobra, peca.height) { peca.place(-sobra / 2, 0) }
    }.horizontalScroll(rememberScrollState()).padding(horizontal = margem),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = conteudo,
)

/** Andamento em pontos de costura: cada passo é um ponto, e o feito fica aceso. */
@Composable
fun Pontos(feitos: Int, total: Int, modifier: Modifier = Modifier) {
    val aceso = MaterialTheme.colorScheme.primary; val apagado = MaterialTheme.colorScheme.surfaceContainerHighest
    val ate by animateFloatAsState(feitos.toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "pontos")
    Spacer(modifier.fillMaxWidth().height(8.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(feitos.toFloat(), 0f..total.toFloat(), total) }.drawBehind {
        val folga = minOf(6.dp.toPx(), size.width / total / 3); val ponto = (size.width - folga * (total - 1)) / total; val canto = CornerRadius(size.height / 2)
        repeat(total) { i ->
            val x = i * (ponto + folga)
            drawRoundRect(apagado, Offset(x, 0f), Size(ponto, size.height), canto)
            val parte = (ate - i).coerceIn(0f, 1f)
            if (parte > 0f) drawRoundRect(aceso, Offset(x, 0f), Size(ponto * parte, size.height), canto)
        }
    })
}

/** Barra de andamento contínua. [parte] vai de 0 a 1. */
@Composable
fun Andamento(parte: Float, modifier: Modifier = Modifier, cor: Color = MaterialTheme.colorScheme.primary) {
    val fundo = MaterialTheme.colorScheme.surfaceContainerHighest
    val ate by animateFloatAsState(parte.coerceIn(0f, 1f), MaterialTheme.motionScheme.slowEffectsSpec(), label = "andamento")
    Spacer(modifier.fillMaxWidth().height(10.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(parte.coerceIn(0f, 1f), 0f..1f) }.drawBehind {
        val canto = CornerRadius(size.height / 2)
        drawRoundRect(fundo, cornerRadius = canto)
        if (ate > 0f) drawRoundRect(cor, size = Size(maxOf(size.width * ate, size.height), size.height), cornerRadius = canto)
    })
}

/** Capa de folheto: título grande, uma frase e a gravura, no papel da cor do assunto. */
@Composable
fun Capa(titulo: String, texto: String, @DrawableRes gravura: Int, papel: Papel, conteudo: (@Composable ColumnScope.() -> Unit)? = null) {
    val cores = papel.cores
    val passagem = LocalPassagemDaCapa.current
    CompositionLocalProvider(LocalContentColor provides cores.texto) {
        Column(
            Modifier.fillMaxWidth().then(passagem?.papel(cores.papel) ?: Modifier.background(cores.papel, MaterialTheme.shapes.extraLarge)).padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.heightIn(min = 108.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp).then(passagem?.letras() ?: Modifier)) {
                    Text(titulo, Modifier.semantics { heading() }, style = if (conteudo == null) estiloDoTitulo() else MaterialTheme.typography.headlineMedium)
                    if (conteudo == null) Text(texto, style = MaterialTheme.typography.titleMedium, color = cores.tinta)
                }
                Gravura(gravura, cores.tinta, 108.dp, passagem?.gravura() ?: Modifier)
            }
            if (conteudo != null) {
                Text(texto, style = MaterialTheme.typography.bodyLarge)
                conteudo()
            }
        }
    }
}

/** Lista ainda vazia: uma gravura, o que vai aparecer ali e o que fazer. */
@Composable
fun Vazio(@DrawableRes gravura: Int, texto: String, modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit = {}) = Column(
    modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Gravura(gravura, MaterialTheme.colorScheme.secondary, 128.dp)
    Text(texto, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    conteudo()
}

/** Busca em pílula, a mesma no Início, na Biblioteca e nos livros. */
@Composable
fun CampoDeBusca(consulta: String, dica: String, modifier: Modifier = Modifier, aoMudar: (String) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val foco = LocalFocusManager.current
    TextField(
        value = consulta, onValueChange = aoMudar, singleLine = true, modifier = modifier.fillMaxWidth().heightIn(min = 60.dp), shape = CircleShape,
        placeholder = { Text(dica, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), null, Modifier.padding(start = 6.dp).size(24.dp), tint = cores.primary) },
        trailingIcon = { if (consulta.isNotEmpty()) IconButton(onClick = { aoMudar("") }) { Icon(painterResource(R.drawable.ic_fechar), stringResource(R.string.busca_limpar)) } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
        colors = semMoldura(cores.surfaceContainerHigh),
    )
}

/** Pergunta antes do que não tem volta. O botão que não muda nada diz [manter] quando "Cancelar" deixaria dúvida sobre o que se cancela. */
@Composable
fun Confirmar(pergunta: String, botao: String, aoDesistir: () -> Unit, texto: String? = null, perigo: Boolean = true, manter: String = stringResource(R.string.cancelar), aoConfirmar: () -> Unit) = AlertDialog(
    onDismissRequest = aoDesistir, title = { Text(pergunta) }, text = texto?.let { { Text(it) } },
    confirmButton = { BotaoLeve(botao, perigo = perigo, aoTocar = aoConfirmar) },
    dismissButton = { BotaoLeve(manter, aoTocar = aoDesistir) },
)

/** Campo de conversa: cresce até quatro linhas e leva os botões dentro, ao alcance do polegar. */
@Composable
fun CampoDeConversa(texto: String, dica: String, modifier: Modifier = Modifier, linhas: Int = 4, aoEnviar: (() -> Unit)? = null, aoMudar: (String) -> Unit, botoes: @Composable RowScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), RoundedCornerShape(30.dp), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface,
) {
    Row(Modifier.padding(end = 6.dp), verticalAlignment = Alignment.Bottom) {
        TextField(
            value = texto, onValueChange = aoMudar, modifier = Modifier.weight(1f).heightIn(min = 60.dp), maxLines = linhas, shape = RoundedCornerShape(30.dp), placeholder = { Text(dica) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (aoEnviar != null) ImeAction.Send else ImeAction.Default),
            keyboardActions = if (aoEnviar != null) KeyboardActions(onSend = { aoEnviar() }) else KeyboardActions.Default, colors = semMoldura(),
        )
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), content = botoes)
    }
}

@Composable
private fun semMoldura(fundo: Color = Color.Transparent) = MaterialTheme.colorScheme.onSurfaceVariant.let { dica ->
    TextFieldDefaults.colors(
        focusedContainerColor = fundo, unfocusedContainerColor = fundo, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent, errorContainerColor = fundo,
        unfocusedPlaceholderColor = dica, focusedPlaceholderColor = dica,
    )
}

/**
 * O maior tamanho em que o texto cabe inteiro no espaço, sem partir palavra. Não segue a letra do celular: já é a maior possível.
 * Texto que nem na menor cabe, rola. [idioma] escolhe a forma certa das letras: chinês e japonês desenham o mesmo sinal de jeitos diferentes.
 */
@Composable
fun TextoEnorme(texto: String, idioma: String, modifier: Modifier = Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
    val medidor = rememberTextMeasurer(0)
    val densidade = LocalDensity.current
    val base = MaterialTheme.typography.displayLarge.deQualquerLado(idioma)
    val largura = constraints.maxWidth; val altura = constraints.maxHeight
    val escrito = if (idioma == "ko") texto.semPartirPalavra() else texto
    val estilo = remember(texto, base, largura, altura, densidade) {
        fun de(tamanho: Int) = with(densidade) { tamanho.dp.toSp() }.let { base.copy(fontSize = it, lineHeight = it * 1.25f, letterSpacing = 0.sp) }
        val maior = texto.inseparaveis(idioma).maxOfOrNull { medidor.measure(it, de(100), softWrap = false).size.width } ?: 0
        (152 downTo 24 step 4).firstOrNull { maior * it / 100 < largura * 98 / 100 && medidor.measure(escrito, de(it), constraints = Constraints(maxWidth = largura)).size.height <= altura }.let { de(it ?: 24) }
    }
    Text(escrito, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), style = estilo)
}

/** O coreano põe espaço entre as palavras, mas o Android antigo muda a linha em qualquer sílaba. O sinal invisível entre as letras mantém cada palavra inteira. */
private fun String.semPartirPalavra() = split(' ').joinToString(" ") { it.toList().joinToString("\u2060") }

/** Árabe e hebraico começam pela direita, seja qual for o idioma do celular. */
fun TextStyle.deQualquerLado(idioma: String) = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start, localeList = LocaleList(idioma))

/** O que não pode mudar de linha no meio: as palavras e o que o Android mantém junto, como "secours !" e "appelez-vous ?" em francês, com espaço, hífen e tudo. */
private fun String.inseparaveis(idioma: String): List<String> {
    val corte = BreakIterator.getLineInstance(ULocale.forLanguageTag(idioma)).also { it.setText(this) }
    val pedacos = generateSequence(corte.first()) { corte.next().takeIf { fim -> fim != BreakIterator.DONE } }.zipWithNext { inicio, fim -> substring(inicio, fim) }.toList()
    if (idioma.substringBefore('-') in SEM_ESPACOS) return pedacos.map { it.trim() }
    // Onde há espaço entre as palavras, só depois dele a linha muda: a regra também cortaria no hífen, e o Android, não.
    return pedacos.fold(emptyList<String>()) { feitos, pedaco -> if (feitos.isEmpty() || feitos.last().last().isWhitespace()) feitos + pedaco else feitos.dropLast(1) + (feitos.last() + pedaco) }.map { it.trim() }
}

/** Chinês, japonês e tailandês não põem espaço entre as palavras: lá, a linha muda no meio da frase. */
private val SEM_ESPACOS = setOf("zh", "ja", "th")

/** Item solto de uma lista de texto, com um ponto de costura na frente. */
@Composable
fun Marcado(texto: String, modifier: Modifier = Modifier, cor: Color = MaterialTheme.colorScheme.secondary, estilo: TextStyle = MaterialTheme.typography.bodyLarge, explicacao: String? = null) = Row(modifier.fillMaxWidth()) {
    val meia = with(LocalDensity.current) { estilo.lineHeight.toDp() / 2 }
    Spacer(Modifier.padding(top = meia - 2.dp).size(12.dp, 4.dp).background(cor, CircleShape))
    ComExplicacao(texto, explicacao, Modifier.padding(start = 12.dp), estilo)
}

/** O que fazer e, embaixo, o porquê ou o como, em letra menor: quem tem pressa lê só a primeira linha. */
@Composable
internal fun ComExplicacao(texto: String, explicacao: String?, modifier: Modifier, estilo: TextStyle, cor: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Column(modifier) {
    Text(texto.comTelefoneInteiro(), style = estilo)
    if (explicacao != null) Text(explicacao.comTelefoneInteiro(), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = cor)
}

/** Passo numerado: o número num quadradinho, para achar de relance onde parou. */
@Composable
fun Numerado(numero: Int, texto: String, modifier: Modifier = Modifier, estilo: TextStyle = MaterialTheme.typography.bodyLarge, explicacao: String? = null) = Row(modifier.fillMaxWidth()) {
    val cores = MaterialTheme.colorScheme
    val lado = with(LocalDensity.current) { estilo.lineHeight.toDp() } + 8.dp
    Box(Modifier.size(lado).background(cores.primaryContainer, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Text("$numero", style = MaterialTheme.typography.titleMedium, color = cores.onPrimaryContainer)
    }
    ComExplicacao(texto, explicacao, Modifier.padding(start = 14.dp, top = 4.dp), estilo)
}

/** Um endereço ou uma saída do app, no meio de um cartão. */
@Composable
fun Ligacao(texto: String, aoTocar: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = aoTocar).heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Icon(painterResource(R.drawable.ic_abrir), null, Modifier.padding(start = 6.dp).size(20.dp), tint = MaterialTheme.colorScheme.outline)
}

/** Aviso miúdo, com um ícone: informa sem gritar. */
@Composable
fun Miudo(texto: String, @DrawableRes icone: Int = R.drawable.ic_info, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Icon(painterResource(icone), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(texto, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Explicação de segundo plano. */
@Composable
fun Fraco(texto: String, modifier: Modifier = Modifier) = Text(texto, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Título de uma parte da tela. */
@Composable
fun Parte(texto: String) = Text(
    texto, style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.padding(start = 2.dp, top = 14.dp).semantics { heading() },
)

/** Teclado para nome de gente. */
val NOMES = KeyboardOptions(capitalization = KeyboardCapitalization.Words)

/** Campo dos formulários: cheio e de canto redondo, do mesmo tom da busca. A borda só aparece onde se escreve, no erro e em Sol forte. [naPergunta]: dentro de uma janela, que já tem o tom da busca. */
@Composable
fun Campo(
    valor: String, aoMudar: (String) -> Unit, modifier: Modifier = Modifier, rotulo: String? = null, dica: String? = null, apoio: String? = null, erro: Boolean = false,
    linhas: IntRange = 1..1, teclas: KeyboardOptions = KeyboardOptions.Default, escondido: Boolean = false, naPergunta: Boolean = false,
) {
    val cores = MaterialTheme.colorScheme
    val toques = remember { MutableInteractionSource() }
    val escrevendo by toques.collectIsFocusedAsState()
    val forma = RoundedCornerShape(20.dp)
    val borda = when {
        erro -> cores.error
        escrevendo -> cores.primary
        LocalPaleta.current == Paleta.SOL -> cores.outline
        else -> Color.Transparent
    }
    Column(modifier.fillMaxWidth()) {
        TextField(
            valor, aoMudar, Modifier.fillMaxWidth().border(2.dp, borda, forma), label = rotulo?.let { { Text(it) } }, placeholder = dica?.let { { Text(it) } }, isError = erro, interactionSource = toques, shape = forma,
            singleLine = linhas.last == 1, minLines = linhas.first, maxLines = linhas.last, visualTransformation = if (escondido) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = teclas, colors = semMoldura(if (naPergunta) cores.surfaceContainerHighest else cores.surfaceContainerHigh),
        )
        // Fora do campo de propósito: dentro, a cor de fundo iria até embaixo do recado.
        if (apoio != null) Text(apoio, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp).semantics { if (erro) liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = if (erro) cores.error else cores.onSurfaceVariant)
    }
}

@Composable
fun CampoSenha(valor: String, rotulo: String, erro: String? = null, naPergunta: Boolean = false, aoMudar: (String) -> Unit) =
    Campo(valor, aoMudar, rotulo = rotulo, apoio = erro, erro = erro != null, teclas = KeyboardOptions(keyboardType = KeyboardType.Password), escondido = true, naPergunta = naPergunta)

private val UNIDADES = listOf("B", "kB", "MB", "GB", "TB")

/** Tamanho curto de arquivo, como "5,4 MB". Sai igual ao do Android, que monta um formatador novo a cada chamada e pesava em cada linha de lista. */
fun Context.tamanhoLegivel(bytes: Long): String {
    var valor = bytes.toDouble(); var unidade = 0
    while (valor > 900 && unidade < UNIDADES.lastIndex) { valor /= 1000; unidade++ }
    val casas = if (unidade == 0 || valor >= 10) 0 else if (valor < 1) 2 else 1
    var inteiro = valor; repeat(casas) { inteiro *= 10 }
    val numero = inteiro.roundToLong().toString()
    val virgula = DecimalFormatSymbols.getInstance(resources.configuration.locales[0]).decimalSeparator
    return (if (casas == 0) numero else numero.padStart(casas + 1, '0').let { it.dropLast(casas) + virgula + it.takeLast(casas) }) + " " + UNIDADES[unidade]
}
