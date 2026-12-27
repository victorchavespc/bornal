package io.github.victorchavespc.bornal.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.victorchavespc.bornal.R
import kotlin.math.hypot
import kotlinx.coroutines.launch

private val FOLHAS = listOf<@Composable ((Offset) -> Unit) -> Unit>({ FolhaAcesa(it) }, { Treino() }, { UmMapa() }, { UmaPergunta() }, { Dentro() }, { Antes() })

/**
 * A primeira abertura: o que o Bornal é, como se avança um passo e o que baixar antes de precisar. Dá para pular, e rever em Ajustes.
 * Começa no escuro, e a luz do lampião descobre o resto. [aoSocorro] nulo quando a pessoa está revendo: aí ela já conhece o caminho.
 */
@Composable
fun TelaApresentacao(aoTerminar: () -> Unit, aoRiscos: () -> Unit, aoSocorro: (() -> Unit)? = null, primeira: Int = 0) {
    val estado = rememberPagerState(primeira) { FOLHAS.size }
    val escopo = rememberCoroutineScope()
    var aceso by rememberSaveable { mutableStateOf(primeira > 0) }
    val luz = remember { Animatable(if (aceso) 1f else 0f) }
    // Onde está o lampião, e onde começa a folha dele: a luz sai do mesmo ponto nas duas camadas.
    val foco = remember { mutableStateOf(Offset.Zero) }; val canto = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(aceso) { if (aceso) luz.animateTo(1f, tween(1_100, easing = FastOutSlowInEasing)) }
    val dourado = MaterialTheme.colorScheme.secondary
    val ultima = estado.targetPage == FOLHAS.lastIndex
    Box(Modifier.fillMaxSize()) {
        // Coberta pelo escuro, esta parte não existe para o leitor de tela.
        Box(if (aceso) Modifier else Modifier.clearAndSetSemantics {}) {
            Moldura(
                titulo = stringResource(R.string.app_nome), aoVoltar = null, acoes = { BotaoLeve(stringResource(R.string.apresentacao_pular), aoTocar = aoTerminar) },
                rodape = {
                    PeDaApresentacao(
                        estado.targetPage, stringResource(if (!ultima) R.string.apresentacao_continuar else if (aoSocorro != null) R.string.apresentacao_comecar else R.string.apresentacao_pronto), aoRiscos, aoSocorro,
                    ) { if (ultima) aoTerminar() else escopo.launch { estado.animateScrollToPage(estado.targetPage + 1, animationSpec = tween(360, easing = DESLIZAR)) } }
                },
            ) {
                HorizontalPager(
                    estado, Modifier.fillMaxSize().onPlaced { canto.value = it.boundsInRoot().topLeft }.drawBehind {
                        val raio = size.minDimension * (0.3f + 0.4f * luz.value); val centro = foco.value - canto.value
                        val perto = 1f - (estado.currentPage + estado.currentPageOffsetFraction).coerceIn(0f, 1f)
                        if (perto > 0f) drawCircle(Brush.radialGradient(listOf(dourado.copy(alpha = 0.32f * luz.value * perto), Color.Transparent), centro, raio), raio, centro)
                    },
                    key = { it }, beyondViewportPageCount = 1,
                ) { i -> FOLHAS[i] { foco.value = it } }
            }
        }
        if (luz.value < 1f) TemaBornal(if (LocalPaleta.current == Paleta.LUZ_VERMELHA) Aparencia.VERMELHA else Aparencia.ESCURA) {
            Box(Modifier.fillMaxSize().then(if (aceso) Modifier.clearAndSetSemantics {} else Modifier).drawWithContent {
                val raio = luz.value * hypot(size.width, size.height)
                clipPath(Path().apply { addOval(Rect(foco.value, raio)) }, ClipOp.Difference) { this@drawWithContent.drawContent() }
            }) { Escuro(!aceso, aoTerminar, aoRiscos, aoSocorro, { foco.value = it }) { aceso = true } }
        }
    }
}

@Composable
private fun PeDaApresentacao(folha: Int, botao: String, aoRiscos: () -> Unit, aoSocorro: (() -> Unit)?, aoSeguir: () -> Unit) {
    val conta = stringResource(R.string.apresentacao_conta, folha + 1, FOLHAS.size)
    Pontos(folha + 1, FOLHAS.size, Modifier.clearAndSetSemantics { contentDescription = conta; liveRegion = LiveRegionMode.Polite })
    BotaoCheio(botao, aoTocar = aoSeguir)
    if (folha == 0 || folha == FOLHAS.lastIndex) AceiteDeRiscos(aoRiscos)
    if (aoSocorro != null) BotaoLeve(stringResource(R.string.riscos_emergencia), Modifier.fillMaxWidth(), perigo = true, icone = R.drawable.ic_socorro, aoTocar = aoSocorro)
}

/** A folha antes da luz, com cada coisa no mesmo lugar da acesa. A chama respira algumas vezes, para convidar ao toque, e para: animação sem fim gastaria bateria. */
@Composable
private fun Escuro(convidando: Boolean, aoPular: () -> Unit, aoRiscos: () -> Unit, aoSocorro: (() -> Unit)?, aoAchar: (Offset) -> Unit, aoAcender: () -> Unit) = Moldura(
    titulo = stringResource(R.string.app_nome), aoVoltar = null, acoes = { BotaoLeve(stringResource(R.string.apresentacao_pular), aoTocar = aoPular) },
    rodape = { PeDaApresentacao(0, stringResource(R.string.apresentacao_lampiao), aoRiscos, aoSocorro, aoAcender) },
) {
    val pulso = remember { Animatable(1f) }
    val acender by rememberUpdatedState(aoAcender)
    LaunchedEffect(convidando) { if (convidando) repeat(CONVITES) { pulso.animateTo(1.07f, tween(900)); pulso.animateTo(1f, tween(900)) } }
    FolhaDoLampiao(
        R.string.apresentacao_escuro, R.string.apresentacao_escuro_texto, MaterialTheme.colorScheme.outline,
        Modifier.onPlaced { aoAchar(it.boundsInRoot().center) }.graphicsLayer { scaleX = pulso.value; scaleY = pulso.value }.pointerInput(Unit) { detectTapGestures { acender() } },
    )
}

@Composable
private fun FolhaAcesa(aoAchar: (Offset) -> Unit) = FolhaDoLampiao(R.string.apresentacao_aceso, R.string.apresentacao_aceso_texto, MaterialTheme.colorScheme.secondary, Modifier.onPlaced { aoAchar(it.boundsInRoot().center) })

@Composable
private fun FolhaDoLampiao(@StringRes titulo: Int, @StringRes texto: Int, chama: Color, lampiao: Modifier) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    Box(lampiao.padding(18.dp)) { Gravura(R.drawable.gravura_lampiao, chama, if (telaBaixa()) 96.dp else 240.dp) }
    Text(stringResource(titulo), Modifier.padding(top = 18.dp).semantics { heading() }, style = estiloDoTitulo(), textAlign = TextAlign.Center, minLines = 2)
    Text(stringResource(texto), Modifier.padding(top = 12.dp).widthIn(max = 420.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, minLines = 3)
}

private const val CONVITES = 6

/** Quem usa o app aceita os riscos, e o texto inteiro está a um toque desde a primeira tela. */
@Composable
private fun AceiteDeRiscos(aoRiscos: () -> Unit) = Text(
    buildAnnotatedString { append(stringResource(R.string.apresentacao_aceite)); append(' '); withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(stringResource(R.string.riscos_titulo)) } },
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = aoRiscos).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
)

@Composable
private fun Folha(titulo: String, texto: String?, conteudo: @Composable ColumnScope.() -> Unit) {
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize().veuNoPe(MaterialTheme.colorScheme.background, rolagem::resta).verticalScroll(rolagem), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Column(Modifier.widthIn(max = LARGURA_MAXIMA).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(titulo, Modifier.semantics { heading() }, style = estiloDoTitulo())
            if (texto != null) Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            conteudo()
        }
    }
}

/** O cartão responde como a tela de SOCORRO: quem treina aqui já sabe avançar lá. */
@Composable
private fun Treino() = Folha(stringResource(R.string.apresentacao_passos), stringResource(R.string.apresentacao_passos_texto)) {
    val passos = stringArrayResource(R.array.apresentacao_treino)
    var passo by rememberSaveable { mutableIntStateOf(0) }
    Parte(stringResource(R.string.apresentacao_treine))
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().tocarNosLados { lado -> passo = (passo + lado).coerceIn(passos.indices) }.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Pontos(passo + 1, passos.size)
            Text(stringResource(R.string.passos_conta, passo + 1, passos.size), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnimatedContent(
                passo, Modifier.heightIn(min = 170.dp), label = "treino",
                transitionSpec = { val lado = if (targetState > initialState) 1 else -1; (slideInHorizontally(tween(320, easing = DESLIZAR)) { it * lado } + fadeIn()) togetherWith (slideOutHorizontally(tween(320, easing = DESLIZAR)) { -it * lado } + fadeOut()) },
            ) { i -> Text(passos[i], Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineMedium) }
        }
    }
    // Quem usa leitor de tela, ou não acerta o lado, tem os botões, como lá.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GrandeBotao(stringResource(R.string.passos_anterior), Modifier.weight(1f), passo > 0, cheio = false) { passo-- }
        GrandeBotao(stringResource(R.string.passos_proximo), Modifier.weight(1f), passo < passos.lastIndex) { passo++ }
    }
}

private class Lugar(@param:StringRes val nome: Int, @param:StringRes val caminho: Int, @param:DrawableRes val icone: Int, val rota: List<Offset>)

private fun linha(vararg pontos: Double) = pontos.toList().chunked(2).map { (x, y) -> Offset(x.toFloat(), y.toFloat()) }

/** Uma vila inventada, em partes da largura e da altura do cartão. */
private object Vila {
    val eu = Offset(0.20f, 0.84f)
    val ruas = listOf(
        linha(0.18, 1.0, 0.20, 0.84, 0.24, 0.62, 0.22, 0.42, 0.28, 0.20, 0.26, 0.0), linha(0.0, 0.66, 0.24, 0.62, 0.50, 0.58, 0.84, 0.70, 1.0, 0.72), linha(0.50, 0.58, 0.54, 0.34, 0.80, 0.20, 1.0, 0.14),
        linha(0.0, 0.26, 0.28, 0.20, 0.54, 0.34), linha(0.46, 1.0, 0.50, 0.58), linha(0.80, 0.20, 0.84, 0.70, 0.78, 1.0), linha(0.54, 0.34, 0.58, 0.0),
    )
    val lugares = listOf(
        Lugar(R.string.apresentacao_hospital, R.string.apresentacao_ate_hospital, R.drawable.ic_hospital, linha(0.20, 0.84, 0.24, 0.62, 0.50, 0.58, 0.54, 0.34, 0.80, 0.20)),
        Lugar(R.string.apresentacao_agua, R.string.apresentacao_ate_agua, R.drawable.ic_agua, linha(0.20, 0.84, 0.24, 0.62, 0.22, 0.42, 0.28, 0.20)),
        Lugar(R.string.apresentacao_abrigo, R.string.apresentacao_ate_abrigo, R.drawable.ic_abrigo, linha(0.20, 0.84, 0.24, 0.62, 0.50, 0.58, 0.84, 0.70)),
    )
}

private fun List<Offset>.caminho(tamanho: Size) = Path().also { p -> forEachIndexed { i, ponto -> if (i == 0) p.moveTo(ponto.x * tamanho.width, ponto.y * tamanho.height) else p.lineTo(ponto.x * tamanho.width, ponto.y * tamanho.height) } }

/** A pessoa toca num lugar, e o caminho é costurado até lá, como no mapa de verdade. */
@Composable
private fun UmMapa() = Folha(stringResource(R.string.apresentacao_mapa), stringResource(R.string.apresentacao_mapa_texto)) {
    var escolhido by rememberSaveable { mutableIntStateOf(-1) }
    val feito = remember { Animatable(1f) }
    LaunchedEffect(escolhido) { if (escolhido >= 0) { feito.snapTo(0f); feito.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) } }
    val rio = Papel.RIO.cores.papel; val rua = MaterialTheme.colorScheme.outlineVariant; val ponto = MaterialTheme.colorScheme.primary; val costura = MaterialTheme.colorScheme.secondary
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.18f).drawWithCache {
                val agua = Path().apply { moveTo(0f, size.height * 0.47f); cubicTo(size.width * 0.3f, size.height * 0.38f, size.width * 0.6f, size.height * 0.56f, size.width, size.height * 0.42f) }
                val ruas = Vila.ruas.map { it.caminho(size) }
                val rota = Vila.lugares.getOrNull(escolhido)?.rota?.caminho(size); val medida = PathMeasure().apply { rota?.let { setPath(it, false) } }
                val curva = PathEffect.cornerPathEffect(14.dp.toPx())
                onDrawBehind {
                    drawPath(agua, rio, style = Stroke(26.dp.toPx()))
                    ruas.forEach { drawPath(it, rua, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, pathEffect = curva)) }
                    if (rota != null) {
                        val trecho = Path(); medida.getSegment(0f, medida.length * feito.value, trecho)
                        drawPath(trecho, costura, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(11.dp.toPx(), 11.dp.toPx()))))
                    }
                    val eu = Offset(Vila.eu.x * size.width, Vila.eu.y * size.height)
                    drawCircle(ponto.copy(alpha = 0.25f), 20.dp.toPx(), eu); drawCircle(ponto, 9.dp.toPx(), eu)
                }
            }) {
                Vila.lugares.forEachIndexed { i, lugar ->
                    val onde = lugar.rota.last(); val nome = stringResource(lugar.nome); val este = i == escolhido
                    Surface(
                        selected = este, onClick = { escolhido = i }, modifier = Modifier.offset(maxWidth * onde.x - 26.dp, maxHeight * onde.y - 26.dp).size(52.dp).semantics { contentDescription = nome; role = Role.Button }, shape = CircleShape,
                        color = if (este) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = if (este) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                    ) { Box(contentAlignment = Alignment.Center) { Icon(painterResource(lugar.icone), null, Modifier.size(28.dp)) } }
                }
            }
            Text(
                stringResource(Vila.lugares.getOrNull(escolhido)?.caminho ?: R.string.apresentacao_toque_lugar), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 18.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
    Miudo(stringResource(R.string.apresentacao_mapa_exemplo))
}

/** Duas perguntas com a resposta que está mesmo no guia citado: `ApresentacaoTest` confere. */
@Composable
private fun UmaPergunta() = Folha(stringResource(R.string.apresentacao_pergunte), stringResource(R.string.apresentacao_pergunte_texto)) {
    val perguntas = stringArrayResource(R.array.apresentacao_perguntas); val respostas = stringArrayResource(R.array.apresentacao_respostas); val fontes = stringArrayResource(R.array.apresentacao_fontes)
    var qual by rememberSaveable { mutableIntStateOf(-1) }
    perguntas.forEachIndexed { i, pergunta ->
        val esta = i == qual
        Surface(
            { qual = i }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = if (esta) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (esta) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ) {
            Row(Modifier.heightIn(min = 60.dp).padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(pergunta, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_mandar), null, Modifier.padding(start = 10.dp).size(24.dp))
            }
        }
    }
    // O lugar da resposta já existe antes dela: a folha não pula quando a pessoa toca.
    Box(Modifier.fillMaxWidth().heightIn(min = 210.dp)) {
        AnimatedContent(qual, label = "resposta", transitionSpec = { (slideInVertically(tween(320, easing = DESLIZAR)) { it / 5 } + fadeIn(tween(320))) togetherWith fadeOut(tween(120)) }) { i ->
            if (i >= 0) Cartao(tom = Tom.AVISO) {
                Text(respostas[i], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)
                Miudo(stringResource(R.string.apresentacao_fonte, fontes[i]), R.drawable.ic_biblioteca)
            } else Miudo(stringResource(R.string.apresentacao_toque_pergunta))
        }
    }
}

private class Item(@param:StringRes val nome: Int, @param:DrawableRes val gravura: Int, val papel: Papel)

private val ITENS = listOf(
    Item(R.string.apresentacao_guias, R.drawable.gravura_socorros, Papel.BARRO), Item(R.string.apresentacao_livros, R.drawable.gravura_livros, Papel.COURO),
    Item(R.string.apresentacao_ferramentas, R.drawable.gravura_chave, Papel.MILHO), Item(R.string.apresentacao_conversa, R.drawable.gravura_pombo, Papel.RIO),
)

@Composable
private fun Dentro() = Folha(stringResource(R.string.apresentacao_dentro), stringResource(R.string.apresentacao_dentro_texto)) {
    ITENS.chunked(if (LocalDensity.current.fontScale > 1.3f) 1 else 2).forEach { fila ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fila.forEach { item ->
                val cores = item.papel.cores
                Surface(Modifier.weight(1f).fillMaxHeight(), MaterialTheme.shapes.large, cores.papel, cores.texto) {
                    Column(Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Gravura(item.gravura, cores.tinta, 64.dp)
                        Text(stringResource(item.nome), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
    listOf(R.string.apresentacao_sem_conta, R.string.apresentacao_cifrado).forEach { Marcado(stringResource(it)) }
}

@Composable
private fun Antes() = Folha(stringResource(R.string.apresentacao_antes), stringResource(R.string.apresentacao_antes_texto)) {
    listOf(
        R.string.apresentacao_kit to R.string.apresentacao_kit_texto, R.string.apresentacao_baixe_ia to R.string.apresentacao_baixe_ia_texto, R.string.apresentacao_fichas to R.string.apresentacao_fichas_texto,
    ).forEachIndexed { i, (nome, texto) -> Cartao { Numerado(i + 1, stringResource(nome), estilo = MaterialTheme.typography.titleLarge, explicacao = stringResource(texto)) } }
    Miudo(stringResource(R.string.apresentacao_guardiao), R.drawable.ic_guardiao)
}
